package com.meis.saas.system.service;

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

class MasterOrgPeriodServiceTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void createBackfill_requiresClosedRange() {
        UUID deptId = UUID.fromString("a1000001-0000-4000-8000-000000000011");
        JdbcTemplate jdbc = mockJdbc(sql -> {
            if (sql.contains("FROM department")) {
                return List.of(Map.of("id", deptId, "dept_code", "D01", "dept_name", "内科"));
            }
            return List.of();
        });
        MasterOrgPeriodService svc = new MasterOrgPeriodService(jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException missingTo = assertThrows(BizException.class,
                () -> svc.createBackfill(MasterOrgPeriodService.Axis.DEPT_CAMPUS, deptId,
                        Map.of("effective_from", "2025-01-01T00:00:00")));
        assertEquals(400, missingTo.getCode());
        BizException reversed = assertThrows(BizException.class, () -> svc.createBackfill(
                MasterOrgPeriodService.Axis.DEPT_CAMPUS, deptId, Map.of(
                        "effective_from", "2025-02-01T00:00:00",
                        "effective_to", "2025-01-01T00:00:00")));
        assertEquals(400, reversed.getCode());
    }

    @Test
    void updateAndConfirm_rejectConfirmedRow() {
        UUID deptId = UUID.fromString("a1000001-0000-4000-8000-000000000011");
        UUID periodId = UUID.fromString("a1000001-0000-4000-8000-000000000099");
        JdbcTemplate jdbc = mockJdbc(sql -> {
            if (sql.contains("FROM department_campus_period WHERE id")) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", periodId);
                row.put("dept_id", deptId);
                row.put("confirm_status", "confirmed");
                row.put("effective_from", "2025-01-01T00:00:00Z");
                row.put("effective_to", "2025-02-01T00:00:00Z");
                return List.of(row);
            }
            if (sql.contains("FROM department")) {
                return List.of(Map.of("id", deptId, "dept_code", "D01", "dept_name", "内科"));
            }
            return List.of();
        });
        MasterOrgPeriodService svc = new MasterOrgPeriodService(jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException update = assertThrows(BizException.class,
                () -> svc.updateDraft(MasterOrgPeriodService.Axis.DEPT_CAMPUS, deptId, periodId, Map.of("remark", "x")));
        assertEquals(400, update.getCode());
        BizException confirm = assertThrows(BizException.class,
                () -> svc.confirm(MasterOrgPeriodService.Axis.DEPT_CAMPUS, deptId, periodId, Map.of("client", "web")));
        assertEquals(400, confirm.getCode());
        BizException delete = assertThrows(BizException.class,
                () -> svc.deleteDraft(MasterOrgPeriodService.Axis.DEPT_CAMPUS, deptId, periodId, "web"));
        assertEquals(400, delete.getCode());
    }

    @Test
    void change_rejectsUnchangedAndSelfParent() {
        UUID deptId = UUID.fromString("a1000001-0000-4000-8000-000000000011");
        UUID campusId = UUID.fromString("a1000001-0000-4000-8000-000000000021");
        JdbcTemplate jdbc = mockJdbc(sql -> {
            if (sql.contains("FROM department")) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", deptId);
                row.put("dept_code", "D01");
                row.put("dept_name", "内科");
                row.put("campus_id", campusId);
                row.put("parent_id", null);
                return List.of(row);
            }
            return List.of();
        });
        when(jdbc.queryForObject(contains("FROM campus"), eq(Integer.class), eq(campusId))).thenReturn(1);
        MasterOrgPeriodService svc = new MasterOrgPeriodService(jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException missingMode = assertThrows(BizException.class,
                () -> svc.change(MasterOrgPeriodService.Axis.DEPT_CAMPUS, deptId, campusId.toString(), null,
                        Map.of("client", "web")));
        assertEquals(400, missingMode.getCode());
        BizException unchanged = assertThrows(BizException.class,
                () -> svc.change(MasterOrgPeriodService.Axis.DEPT_CAMPUS, deptId, campusId.toString(), "transfer",
                        Map.of("client", "web")));
        assertEquals(400, unchanged.getCode());
        assertEquals("所属院区未变化", unchanged.getMessage());
        BizException selfParent = assertThrows(BizException.class,
                () -> svc.change(MasterOrgPeriodService.Axis.DEPT_PARENT, deptId, deptId.toString(), "correct",
                        Map.of("client", "web")));
        assertEquals(400, selfParent.getCode());
        assertEquals("上级科室不能是自身", selfParent.getMessage());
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
