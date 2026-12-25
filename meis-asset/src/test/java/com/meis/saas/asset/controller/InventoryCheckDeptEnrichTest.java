package com.meis.saas.asset.controller;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.result.Result;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** MOB-17：盘点列表批量补科室编码/名称；详情缺失返回 404。 */
class InventoryCheckDeptEnrichTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void page_enrichesDeptCodeAndName() {
        UUID deptId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        JdbcTemplate jdbc = mockInventoryJdbc(sql -> {
            if (sql.contains("FROM inventory_check") && sql.contains("LIMIT")) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", "c1");
                row.put("check_no", "IC-1");
                row.put("check_type", "dept");
                row.put("dept_id", deptId);
                return List.of(row);
            }
            if (sql.contains("FROM department WHERE id IN")) {
                return List.of(Map.of("id", deptId, "dept_code", "001", "dept_name", "设备科"));
            }
            return List.of();
        }, 1L);
        InventoryCheckController controller = new InventoryCheckController(jdbc, mock(DocChangeLogService.class));
        PageQuery query = new PageQuery();
        Result<PageResult<Map<String, Object>>> result = controller.page(
                query, null, null, null, null, null, null, "dept", null);
        assertEquals(0, result.getCode());
        Map<String, Object> row = result.getData().getRecords().get(0);
        assertEquals("001", row.get("dept_code"));
        assertEquals("设备科", row.get("dept_name"));
    }

    @Test
    void get_missing_returns404() {
        JdbcTemplate jdbc = mockInventoryJdbc(sql -> List.of(), 0L);
        InventoryCheckController controller = new InventoryCheckController(jdbc, mock(DocChangeLogService.class));
        BizException ex = assertThrows(BizException.class,
                () -> controller.get(UUID.fromString("a1000020-0000-4000-8000-000000000099")));
        assertEquals(404, ex.getCode());
    }

    private static JdbcTemplate mockInventoryJdbc(
            java.util.function.Function<String, List<Map<String, Object>>> bySql, Long total) {
        TableColumnCache.invalidate();
        JdbcTemplate jdbc = mock(JdbcTemplate.class, (InvocationOnMock inv) -> {
            String method = inv.getMethod().getName();
            if ("queryForObject".equals(method)) {
                Object[] args = inv.getArguments();
                String sql = String.valueOf(args[0]);
                if (sql.contains("current_schema")) return "public";
                if (sql.contains("COUNT(*)")) return total;
                return null;
            }
            if ("queryForList".equals(method)) {
                Object[] args = inv.getArguments();
                String sql = String.valueOf(args[0]);
                if (sql.contains("information_schema.columns")) {
                    return List.of(Map.of("column_name", "is_deleted"));
                }
                List<Map<String, Object>> rows = bySql.apply(sql);
                return rows == null ? List.of() : rows;
            }
            return Mockito.RETURNS_DEFAULTS.answer(inv);
        });
        when(jdbc.queryForList(contains("information_schema.columns"), eq(String.class), anyString()))
                .thenReturn(List.of("is_deleted"));
        when(jdbc.queryForObject(eq("SELECT current_schema()"), eq(String.class))).thenReturn("public");
        when(jdbc.queryForObject(contains("COUNT(*)"), eq(Long.class), any())).thenReturn(total);
        return jdbc;
    }
}
