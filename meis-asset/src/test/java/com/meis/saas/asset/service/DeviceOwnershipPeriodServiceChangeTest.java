package com.meis.saas.asset.service;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.TableColumnCache;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class DeviceOwnershipPeriodServiceChangeTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void changeOwnership_rejectsWarehouseAndDeptTogether() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID warehouseId = UUID.fromString("a1000020-0000-4000-8000-000000000020");
        UUID deptId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        JdbcTemplate jdbc = mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", deviceId);
                row.put("campus_id", null);
                row.put("warehouse_id", null);
                row.put("dept_id", deptId);
                return List.of(row);
            }
            return List.of();
        });
        DeviceOwnershipPeriodService svc = new DeviceOwnershipPeriodService(
                jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException ex = assertThrows(BizException.class, () -> svc.changeOwnership(
                deviceId, null, warehouseId, deptId, true, false, true, true));
        assertEquals(400, ex.getCode());
        assertEquals("仓库与使用科室不能同时指定", ex.getMessage());
    }

    @Test
    void changeOwnership_rejectsUnchanged() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID campusId = UUID.fromString("a1000020-0000-4000-8000-000000000030");
        UUID deptId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        JdbcTemplate jdbc = mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", deviceId);
                row.put("campus_id", campusId);
                row.put("warehouse_id", null);
                row.put("dept_id", deptId);
                return List.of(row);
            }
            return List.of();
        });
        when(jdbc.queryForObject(contains("FROM campus"), eq(Integer.class), eq(campusId))).thenReturn(1);
        when(jdbc.queryForObject(contains("FROM department"), eq(Integer.class), eq(deptId))).thenReturn(1);
        DeviceOwnershipPeriodService svc = new DeviceOwnershipPeriodService(
                jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException ex = assertThrows(BizException.class, () -> svc.changeOwnership(
                deviceId, campusId, null, deptId, false, true, false, true));
        assertEquals(400, ex.getCode());
        assertEquals("归属未变化", ex.getMessage());
    }

    private static JdbcTemplate mockJdbc(java.util.function.Function<String, List<Map<String, Object>>> bySql) {
        TableColumnCache.invalidate();
        JdbcTemplate jdbc = Mockito.mock(JdbcTemplate.class, (InvocationOnMock inv) -> {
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
            if ("update".equals(method)) {
                return 1;
            }
            return Mockito.RETURNS_DEFAULTS.answer(inv);
        });
        when(jdbc.queryForList(
                contains("information_schema.columns"),
                eq(String.class),
                anyString()
        )).thenReturn(List.of("is_deleted"));
        when(jdbc.queryForObject(eq("SELECT current_schema()"), eq(String.class))).thenReturn("public");
        return jdbc;
    }
}
