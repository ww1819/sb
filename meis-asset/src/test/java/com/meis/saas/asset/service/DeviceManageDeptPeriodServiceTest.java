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

class DeviceManageDeptPeriodServiceTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void createBackfill_requiresClosedRange() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        JdbcTemplate jdbc = mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of("id", deviceId, "device_code", "D1", "device_name", "设备一"));
            }
            return List.of();
        });
        DeviceManageDeptPeriodService svc = new DeviceManageDeptPeriodService(
                jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException missingTo = assertThrows(BizException.class,
                () -> svc.createBackfill(Map.of(
                        "device_id", deviceId.toString(),
                        "effective_from", "2025-01-01T00:00:00")));
        assertEquals(400, missingTo.getCode());
        BizException reversed = assertThrows(BizException.class, () -> svc.createBackfill(Map.of(
                "device_id", deviceId.toString(),
                "effective_from", "2025-02-01T00:00:00",
                "effective_to", "2025-01-01T00:00:00")));
        assertEquals(400, reversed.getCode());
    }

    @Test
    void updateAndConfirm_rejectConfirmedRow() {
        UUID periodId = UUID.fromString("a1000020-0000-4000-8000-000000000099");
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        JdbcTemplate jdbc = mockJdbc(sql -> {
            if (sql.contains("FROM device_manage_dept_period WHERE id")) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", periodId);
                row.put("device_id", deviceId);
                row.put("confirm_status", "confirmed");
                row.put("effective_from", "2025-01-01T00:00:00Z");
                row.put("effective_to", "2025-02-01T00:00:00Z");
                return List.of(row);
            }
            return List.of();
        });
        DeviceManageDeptPeriodService svc = new DeviceManageDeptPeriodService(
                jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException update = assertThrows(BizException.class,
                () -> svc.updateDraft(periodId, Map.of("remark", "x")));
        assertEquals(400, update.getCode());
        BizException confirm = assertThrows(BizException.class,
                () -> svc.confirm(periodId, Map.of("client", "web")));
        assertEquals(400, confirm.getCode());
        BizException delete = assertThrows(BizException.class,
                () -> svc.deleteDraft(periodId, "web"));
        assertEquals(400, delete.getCode());
    }

    @Test
    void changeManageDept_rejectsUnchangedAndMissingMode() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID deptId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        JdbcTemplate jdbc = mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", deviceId);
                row.put("device_code", "D1");
                row.put("device_name", "设备一");
                row.put("manage_dept_id", deptId);
                return List.of(row);
            }
            return List.of();
        });
        when(jdbc.queryForObject(contains("FROM department"), eq(Integer.class), eq(deptId))).thenReturn(1);
        DeviceManageDeptPeriodService svc = new DeviceManageDeptPeriodService(
                jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException missingMode = assertThrows(BizException.class,
                () -> svc.changeManageDept(deviceId, deptId.toString(), null, Map.of("client", "web")));
        assertEquals(400, missingMode.getCode());
        BizException unchanged = assertThrows(BizException.class,
                () -> svc.changeManageDept(deviceId, deptId.toString(), "transfer", Map.of("client", "web")));
        assertEquals(400, unchanged.getCode());
        assertEquals("管理科室未变化", unchanged.getMessage());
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
