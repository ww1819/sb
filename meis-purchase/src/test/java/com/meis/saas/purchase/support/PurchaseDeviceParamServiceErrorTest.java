package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.TableColumnCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** PUR-PARAM-MOB-01：参数单读/撤回错误处理。 */
class PurchaseDeviceParamServiceErrorTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void get_missing_returns404() {
        PurchaseDeviceParamService service = new PurchaseDeviceParamService(mockParamJdbc(sql -> List.of()));
        BizException ex = assertThrows(BizException.class,
                () -> service.get(UUID.fromString("a1000020-0000-4000-8000-000000000088")));
        assertEquals(404, ex.getCode());
        assertEquals("设备参数单不存在", ex.getMessage());
    }

    @Test
    void revertDraft_rejectsNonSubmitted() {
        UUID id = UUID.fromString("a1000020-0000-4000-8000-000000000077");
        PurchaseDeviceParamService service = new PurchaseDeviceParamService(mockParamJdbc(sql -> {
            if (sql.contains("FROM purchase_device_param WHERE id")) {
                return List.of(Map.of("id", id, "status", "draft"));
            }
            return List.of();
        }));
        BizException ex = assertThrows(BizException.class, () -> service.revertDraft(id, Map.of("client", "app")));
        assertEquals(400, ex.getCode());
        assertEquals("仅已提交单据可撤回为草稿", ex.getMessage());
    }

    private static JdbcTemplate mockParamJdbc(java.util.function.Function<String, List<Map<String, Object>>> bySql) {
        TableColumnCache.invalidate();
        JdbcTemplate jdbc = mock(JdbcTemplate.class, (InvocationOnMock inv) -> {
            String method = inv.getMethod().getName();
            if ("queryForObject".equals(method)) {
                Object[] args = inv.getArguments();
                if (args.length >= 1 && String.valueOf(args[0]).contains("current_schema")) {
                    return "public";
                }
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
        return jdbc;
    }
}
