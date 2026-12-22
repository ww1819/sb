package com.meis.saas.system.service;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.TableColumnCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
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

class UserDeptPeriodServiceTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void resolveMode_requiresTransferOrCorrect() {
        BizException missing = assertThrows(BizException.class, () -> UserDeptPeriodService.resolveMode(null));
        assertEquals(400, missing.getCode());
        BizException bad = assertThrows(BizException.class, () -> UserDeptPeriodService.resolveMode("silent"));
        assertEquals(400, bad.getCode());
        assertEquals("transfer", UserDeptPeriodService.resolveMode("transfer"));
        assertEquals("correct", UserDeptPeriodService.resolveMode("CORRECT"));
    }

    @Test
    void parseInstant_rejectsInvalid() {
        BizException ex = assertThrows(BizException.class, () -> UserDeptPeriodService.parseInstant("not-a-time"));
        assertEquals(400, ex.getCode());
        Instant parsed = UserDeptPeriodService.parseInstant("2026-01-02T03:04:05Z");
        assertEquals("2026-01-02T03:04:05Z", parsed.toString());
    }

    @Test
    void createBackfill_requiresClosedRange() {
        UUID userId = UUID.fromString("a1000001-0000-4000-8000-000000000001");
        JdbcTemplate jdbc = mockJdbc(sql -> {
            if (sql.contains("FROM sys_user_dept_period")) {
                return List.of();
            }
            if (sql.contains("FROM sys_user")) {
                return List.of(Map.of("id", userId, "username", "u1", "real_name", "用户一"));
            }
            return List.of();
        });
        UserDeptPeriodService svc = new UserDeptPeriodService(jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException missingTo = assertThrows(BizException.class,
                () -> svc.createBackfill(userId, Map.of("effective_from", "2025-01-01T00:00:00")));
        assertEquals(400, missingTo.getCode());
        BizException reversed = assertThrows(BizException.class, () -> svc.createBackfill(userId, Map.of(
                "effective_from", "2025-02-01T00:00:00",
                "effective_to", "2025-01-01T00:00:00")));
        assertEquals(400, reversed.getCode());
    }

    @Test
    void updateAndConfirm_rejectConfirmedRow() {
        UUID userId = UUID.fromString("a1000001-0000-4000-8000-000000000001");
        UUID periodId = UUID.fromString("a1000001-0000-4000-8000-000000000099");
        JdbcTemplate jdbc = mockJdbc(sql -> {
            if (sql.contains("FROM sys_user_dept_period WHERE id")) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", periodId);
                row.put("user_id", userId);
                row.put("confirm_status", "confirmed");
                row.put("effective_from", "2025-01-01T00:00:00Z");
                row.put("effective_to", "2025-02-01T00:00:00Z");
                return List.of(row);
            }
            if (sql.contains("FROM sys_user")) {
                return List.of(Map.of("id", userId, "username", "u1", "real_name", "用户一"));
            }
            return List.of();
        });
        UserDeptPeriodService svc = new UserDeptPeriodService(jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException update = assertThrows(BizException.class,
                () -> svc.updateDraft(userId, periodId, Map.of("remark", "x")));
        assertEquals(400, update.getCode());
        BizException confirm = assertThrows(BizException.class,
                () -> svc.confirm(userId, periodId, Map.of("client", "web")));
        assertEquals(400, confirm.getCode());
        BizException delete = assertThrows(BizException.class,
                () -> svc.deleteDraft(userId, periodId, "web"));
        assertEquals(400, delete.getCode());
    }

    @Test
    void changeDept_rejectsUnchanged() {
        UUID userId = UUID.fromString("a1000001-0000-4000-8000-000000000001");
        UUID deptId = UUID.fromString("a1000001-0000-4000-8000-000000000010");
        JdbcTemplate jdbc = mockJdbc(sql -> {
            if (sql.contains("FROM sys_user")) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", userId);
                row.put("username", "u1");
                row.put("real_name", "用户一");
                row.put("dept_id", deptId);
                return List.of(row);
            }
            if (sql.contains("FROM department")) {
                return List.of(Map.of("dept_code", "D01", "dept_name", "内科"));
            }
            return List.of();
        });
        when(jdbc.queryForObject(contains("FROM department"), eq(Integer.class), eq(deptId))).thenReturn(1);
        UserDeptPeriodService svc = new UserDeptPeriodService(jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException ex = assertThrows(BizException.class,
                () -> svc.changeDept(userId, deptId.toString(), "transfer", Map.of("client", "web")));
        assertEquals(400, ex.getCode());
        assertEquals("所属科室未变化", ex.getMessage());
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
