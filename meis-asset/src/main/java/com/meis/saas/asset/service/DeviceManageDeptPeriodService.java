package com.meis.saas.asset.service;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AST-MANAGE-DEPT-PERIOD-01：设备管理科室区间。修改=纠错，变更=真变更；补录草稿确认后锁定。
 */
@Service
@RequiredArgsConstructor
public class DeviceManageDeptPeriodService {
    private static final String TABLE = "device_manage_dept_period";

    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;

    public List<Map<String, Object>> listByDevice(UUID deviceId, boolean includeDraft) {
        requireDevice(deviceId);
        ensureInitialPeriodIfMissing(deviceId);
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM device_manage_dept_period
                WHERE device_id = ?::uuid
                """);
        sql.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null));
        if (!includeDraft) {
            sql.append(" AND confirm_status = 'confirmed' ");
        }
        sql.append(" ORDER BY effective_from DESC NULLS LAST, created_at DESC NULLS LAST");
        return jdbc.queryForList(sql.toString(), deviceId);
    }

    @Transactional
    public void ensureInitialPeriodIfMissing(UUID deviceId) {
        if (deviceId == null) return;
        Integer cnt = jdbc.queryForObject("""
                SELECT COUNT(*) FROM device_manage_dept_period
                WHERE device_id = ?::uuid AND confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), Integer.class, deviceId);
        if (cnt != null && cnt > 0) return;
        Map<String, Object> device;
        try {
            device = requireDevice(deviceId);
        } catch (BizException e) {
            return;
        }
        Instant from = parseInstant(device.get("created_at"));
        if (from == null) from = Instant.now();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", UUID.randomUUID());
        fillFromDevice(body, device);
        body.put("effective_from", Timestamp.from(from));
        body.put("effective_to", null);
        body.put("change_reason", null);
        body.put("source_mode", "system");
        body.put("confirm_status", "confirmed");
        body.put("confirmed_at", Timestamp.from(Instant.now()));
        fillConfirmActor(body);
        body.put("client", "web");
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, body);
        insertPeriod(body);
    }

    @Transactional
    public Map<String, Object> changeManageDept(UUID deviceId, Object newDeptIdRaw, String mode, Map<String, Object> body) {
        String resolved = resolveMode(mode);
        Map<String, Object> device = requireDevice(deviceId);
        UUID newDeptId = parseUuid(newDeptIdRaw);
        if (newDeptId != null) {
            requireDept(newDeptId);
        }
        UUID current = parseUuid(device.get("manage_dept_id"));
        if (sameUuid(current, newDeptId)) {
            throw new BizException(400, "管理科室未变化");
        }
        String client = OpsClientChannel.of(body);
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("manage_dept_id = ?::uuid");
        args.add(newDeptId);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "medical_device"), sets, args);
        args.add(deviceId);
        Map<String, Object> before = changeLog.loadRow("medical_device", deviceId);
        jdbc.update("UPDATE medical_device SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), args.toArray());
        changeLog.recordUpdate("medical_device", deviceId, before, changeLog.loadRow("medical_device", deviceId), client);

        Map<String, Object> refreshed = requireDevice(deviceId);
        if ("transfer".equals(resolved)) {
            Instant now = Instant.now();
            closeOpenPeriod(deviceId, now, client);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", UUID.randomUUID());
            fillFromDevice(row, refreshed);
            row.put("effective_from", Timestamp.from(now));
            row.put("effective_to", null);
            row.put("change_reason", "manual_transfer");
            row.put("source_mode", "manual_transfer");
            row.put("confirm_status", "confirmed");
            row.put("confirmed_at", Timestamp.from(now));
            fillConfirmActor(row);
            row.put("client", client);
            SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, row);
            insertPeriod(row);
        } else {
            var open = findOpenPeriod(deviceId);
            if (open.isEmpty()) {
                ensureInitialPeriodIfMissing(deviceId);
                open = findOpenPeriod(deviceId);
            }
            if (!open.isEmpty()) {
                patchOpenSnapshot(UUID.fromString(open.get(0).get("id").toString()), refreshed, "manual_correct", client);
            }
        }
        return requireDevice(deviceId);
    }

    @Transactional
    public Map<String, Object> createBackfill(Map<String, Object> body) {
        UUID deviceId = parseUuid(body.get("device_id"));
        if (deviceId == null) throw new BizException(400, "请指定设备");
        requireDevice(deviceId);
        Instant from = parseInstant(body.get("effective_from"));
        Instant to = parseInstant(body.get("effective_to"));
        if (from == null || to == null) {
            throw new BizException(400, "补录管理科室历史须填写闭合起止时间");
        }
        if (!to.isAfter(from)) {
            throw new BizException(400, "结束时间必须晚于开始时间");
        }
        assertNoConfirmedOverlap(deviceId, from, to, null);

        UUID manageDeptId = parseUuid(body.get("manage_dept_id"));
        if (manageDeptId != null) requireDept(manageDeptId);
        Map<String, Object> device = requireDevice(deviceId);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", UUID.randomUUID());
        fillFromDevice(row, device);
        applyManageDept(row, manageDeptId);
        row.put("effective_from", Timestamp.from(from));
        row.put("effective_to", Timestamp.from(to));
        row.put("change_reason", firstNonBlank(str(body.get("change_reason")), "manual_backfill"));
        row.put("source_mode", firstNonBlank(str(body.get("source_mode")), "manual_backfill"));
        row.put("confirm_status", "draft");
        row.put("confirmed_at", null);
        row.put("confirmed_by", null);
        row.put("confirmed_by_name", null);
        row.put("remark", body.get("remark"));
        row.put("client", OpsClientChannel.of(body));
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, row);
        insertPeriod(row);
        return loadPeriod(UUID.fromString(row.get("id").toString()));
    }

    @Transactional
    public Map<String, Object> updateDraft(UUID periodId, Map<String, Object> body) {
        Map<String, Object> existing = loadPeriod(periodId);
        if (!"draft".equals(String.valueOf(existing.get("confirm_status")))) {
            throw new BizException(400, "仅待确认草稿可修改");
        }
        UUID deviceId = parseUuid(existing.get("device_id"));
        Instant from = body.containsKey("effective_from")
                ? parseInstant(body.get("effective_from")) : parseInstant(existing.get("effective_from"));
        Instant to = body.containsKey("effective_to")
                ? parseInstant(body.get("effective_to")) : parseInstant(existing.get("effective_to"));
        if (from == null || to == null) {
            throw new BizException(400, "补录管理科室历史须填写闭合起止时间");
        }
        if (!to.isAfter(from)) {
            throw new BizException(400, "结束时间必须晚于开始时间");
        }
        assertNoConfirmedOverlap(deviceId, from, to, periodId);

        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (body.containsKey("manage_dept_id")) {
            UUID manageDeptId = parseUuid(body.get("manage_dept_id"));
            if (manageDeptId != null) requireDept(manageDeptId);
            Map<String, String> snap = resolveDeptSnap(manageDeptId);
            sets.add("manage_dept_id = ?::uuid");
            args.add(manageDeptId);
            sets.add("manage_dept_code = ?");
            args.add(snap.get("dept_code"));
            sets.add("manage_dept_name = ?");
            args.add(snap.get("dept_name"));
        }
        sets.add("effective_from = ?::timestamptz");
        args.add(Timestamp.from(from));
        sets.add("effective_to = ?::timestamptz");
        args.add(Timestamp.from(to));
        if (body.containsKey("remark")) {
            sets.add("remark = ?");
            args.add(body.get("remark"));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(periodId);
        Map<String, Object> before = changeLog.loadRow(TABLE, periodId);
        jdbc.update("UPDATE device_manage_dept_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, periodId, body, "update_channel");
        Map<String, Object> after = loadPeriod(periodId);
        changeLog.recordUpdate(TABLE, periodId, before, after, OpsClientChannel.of(body));
        return after;
    }

    @Transactional
    public void deleteDraft(UUID periodId, String client) {
        Map<String, Object> existing = loadPeriod(periodId);
        if (!"draft".equals(String.valueOf(existing.get("confirm_status")))) {
            throw new BizException(400, "仅待确认草稿可删除");
        }
        Map<String, Object> before = changeLog.loadRow(TABLE, periodId);
        SoftDeleteSupport.softDelete(jdbc, TABLE, periodId.toString(), client);
        changeLog.recordDelete(TABLE, periodId, before, client);
    }

    @Transactional
    public Map<String, Object> confirm(UUID periodId, Map<String, Object> body) {
        Map<String, Object> existing = loadPeriod(periodId);
        if (!"draft".equals(String.valueOf(existing.get("confirm_status")))) {
            throw new BizException(400, "仅待确认草稿可确认生效");
        }
        UUID deviceId = parseUuid(existing.get("device_id"));
        Instant from = parseInstant(existing.get("effective_from"));
        Instant to = parseInstant(existing.get("effective_to"));
        if (from == null || to == null) {
            throw new BizException(400, "补录区间须为闭合区间才能确认");
        }
        assertNoConfirmedOverlap(deviceId, from, to, periodId);

        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("confirm_status = 'confirmed'");
        sets.add("confirmed_at = NOW()");
        UUID actor = currentUserUuid();
        sets.add("confirmed_by = ?::uuid");
        args.add(actor);
        sets.add("confirmed_by_name = ?");
        args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, actor));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(periodId);
        Map<String, Object> before = changeLog.loadRow(TABLE, periodId);
        jdbc.update("UPDATE device_manage_dept_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, periodId, body, "confirm_channel", "update_channel");
        Map<String, Object> after = loadPeriod(periodId);
        changeLog.recordAction(TABLE, periodId, "confirm", before, after, null, OpsClientChannel.of(body));
        return after;
    }

    private void fillFromDevice(Map<String, Object> body, Map<String, Object> device) {
        body.put("device_id", device.get("id"));
        body.put("device_code", device.get("device_code"));
        body.put("device_name", device.get("device_name"));
        applyManageDept(body, parseUuid(device.get("manage_dept_id")));
    }

    private void applyManageDept(Map<String, Object> body, UUID manageDeptId) {
        Map<String, String> snap = resolveDeptSnap(manageDeptId);
        body.put("manage_dept_id", manageDeptId);
        body.put("manage_dept_code", snap.get("dept_code"));
        body.put("manage_dept_name", snap.get("dept_name"));
    }

    private void insertPeriod(Map<String, Object> body) {
        jdbc.update("""
                INSERT INTO device_manage_dept_period (
                  id, device_id, device_code, device_name, manage_dept_id, manage_dept_code, manage_dept_name,
                  effective_from, effective_to, change_reason, source_mode,
                  confirm_status, confirmed_at, confirmed_by, confirmed_by_name, remark,
                  created_by, updated_by, created_by_name, updated_by_name, is_deleted
                ) VALUES (
                  ?::uuid, ?::uuid, ?, ?, ?::uuid, ?, ?,
                  ?::timestamptz, ?::timestamptz, ?, ?,
                  ?, ?::timestamptz, ?::uuid, ?, ?,
                  ?::uuid, ?::uuid, ?, ?, COALESCE(?::smallint, 0)
                )
                """,
                body.get("id"), body.get("device_id"), body.get("device_code"), body.get("device_name"),
                body.get("manage_dept_id"), body.get("manage_dept_code"), body.get("manage_dept_name"),
                body.get("effective_from"), body.get("effective_to"),
                body.get("change_reason"), body.get("source_mode"),
                body.get("confirm_status"), body.get("confirmed_at"),
                body.get("confirmed_by"), body.get("confirmed_by_name"), body.get("remark"),
                body.get("created_by"), body.get("updated_by"),
                body.get("created_by_name"), body.get("updated_by_name"),
                body.get("is_deleted") != null ? body.get("is_deleted") : 0);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, String.valueOf(body.get("id")), body, "create_channel");
        changeLog.recordCreate(TABLE, body.get("id"), changeLog.loadRow(TABLE, body.get("id")),
                OpsClientChannel.of(body));
    }

    private void closeOpenPeriod(UUID deviceId, Instant at, String client) {
        var opens = jdbc.queryForList("""
                SELECT id FROM device_manage_dept_period
                WHERE device_id = ?::uuid AND effective_to IS NULL AND confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), deviceId);
        List<Map<String, Object>> befores = new ArrayList<>();
        for (Map<String, Object> o : opens) {
            befores.add(changeLog.loadRow(TABLE, o.get("id")));
        }
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("effective_to = ?::timestamptz");
        args.add(Timestamp.from(at));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(deviceId);
        jdbc.update("""
                UPDATE device_manage_dept_period SET
                """ + String.join(", ", sets) + """
                WHERE device_id = ?::uuid
                  AND effective_to IS NULL
                  AND confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        for (Map<String, Object> before : befores) {
            if (before == null || before.get("id") == null) continue;
            Object id = before.get("id");
            changeLog.recordUpdate(TABLE, id, before, changeLog.loadRow(TABLE, id), client);
        }
    }

    private void patchOpenSnapshot(UUID periodId, Map<String, Object> device, String changeReason, String client) {
        Map<String, Object> before = changeLog.loadRow(TABLE, periodId);
        Map<String, String> snap = resolveDeptSnap(parseUuid(device.get("manage_dept_id")));
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("device_code = ?");
        args.add(device.get("device_code"));
        sets.add("device_name = ?");
        args.add(device.get("device_name"));
        sets.add("manage_dept_id = ?::uuid");
        args.add(device.get("manage_dept_id"));
        sets.add("manage_dept_code = ?");
        args.add(snap.get("dept_code"));
        sets.add("manage_dept_name = ?");
        args.add(snap.get("dept_name"));
        sets.add("change_reason = ?");
        args.add(changeReason);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(periodId);
        jdbc.update("UPDATE device_manage_dept_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        changeLog.recordUpdate(TABLE, periodId, before, changeLog.loadRow(TABLE, periodId), client);
    }

    private List<Map<String, Object>> findOpenPeriod(UUID deviceId) {
        return jdbc.queryForList("""
                SELECT * FROM device_manage_dept_period
                WHERE device_id = ?::uuid AND effective_to IS NULL AND confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                ORDER BY effective_from DESC LIMIT 1
                """, deviceId);
    }

    private void assertNoConfirmedOverlap(UUID deviceId, Instant from, Instant to, UUID excludeId) {
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
                SELECT id, effective_to FROM device_manage_dept_period
                WHERE device_id = ?::uuid AND confirm_status = 'confirmed'
                """);
        args.add(deviceId);
        sql.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null));
        sql.append("""
                 AND effective_from < ?::timestamptz
                 AND ?::timestamptz < COALESCE(effective_to, 'infinity'::timestamptz)
                """);
        args.add(Timestamp.from(to));
        args.add(Timestamp.from(from));
        if (excludeId != null) {
            sql.append(" AND id <> ?::uuid ");
            args.add(excludeId);
        }
        sql.append(" LIMIT 1");
        var rows = jdbc.queryForList(sql.toString(), args.toArray());
        if (!rows.isEmpty()) {
            if (rows.get(0).get("effective_to") == null) {
                throw new BizException(400, "补录不可覆盖当前开放管理科室段，请使用「变更管理科室」");
            }
            throw new BizException(400, "补录区间与已确认管理科室历史重叠，请调整起止时间");
        }
    }

    private Map<String, Object> loadPeriod(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM device_manage_dept_period WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "管理科室区间不存在");
        return rows.get(0);
    }

    private Map<String, Object> requireDevice(UUID deviceId) {
        var rows = jdbc.queryForList(
                "SELECT * FROM medical_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), deviceId);
        if (rows.isEmpty()) throw new BizException(404, "设备不存在");
        return rows.get(0);
    }

    private void requireDept(UUID deptId) {
        Integer cnt = jdbc.queryForObject(
                "SELECT COUNT(*) FROM department WHERE id = ?::uuid AND COALESCE(is_active, TRUE) = TRUE"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "department", null),
                Integer.class, deptId);
        if (cnt == null || cnt == 0) throw new BizException(400, "科室不存在或已停用");
    }

    private Map<String, String> resolveDeptSnap(UUID deptId) {
        Map<String, String> snap = new LinkedHashMap<>();
        snap.put("dept_code", null);
        snap.put("dept_name", null);
        if (deptId == null) return snap;
        var rows = jdbc.queryForList("SELECT dept_code, dept_name FROM department WHERE id = ?::uuid", deptId);
        if (!rows.isEmpty()) {
            snap.put("dept_code", str(rows.get(0).get("dept_code")));
            snap.put("dept_name", str(rows.get(0).get("dept_name")));
        }
        return snap;
    }

    private void fillConfirmActor(Map<String, Object> body) {
        UUID userId = currentUserUuid();
        body.put("confirmed_by", userId);
        body.put("confirmed_by_name", SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
    }

    private UUID currentUserUuid() {
        String uid = TenantContext.getUserId();
        if (uid == null || uid.isBlank()) return null;
        try {
            return UUID.fromString(uid);
        } catch (Exception e) {
            return null;
        }
    }

    public static String resolveMode(String mode) {
        if (mode == null || mode.isBlank()) {
            throw new BizException(400, "请选择修改或变更");
        }
        String m = mode.trim().toLowerCase();
        if ("transfer".equals(m) || "real".equals(m) || "manual_transfer".equals(m)) return "transfer";
        if ("correct".equals(m) || "manual_correct".equals(m)) return "correct";
        throw new BizException(400, "变更性质须为修改或变更");
    }

    static UUID parseUuid(Object v) {
        if (v == null) return null;
        if (v instanceof UUID u) return u;
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        try {
            return UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }

    static Instant parseInstant(Object v) {
        if (v == null) return null;
        if (v instanceof Instant i) return i;
        if (v instanceof Timestamp ts) return ts.toInstant();
        if (v instanceof java.util.Date d) return d.toInstant();
        if (v instanceof OffsetDateTime odt) return odt.toInstant();
        String s = String.valueOf(v).trim();
        if (s.isEmpty()) return null;
        try {
            return Instant.parse(s);
        } catch (Exception ignored) {
        }
        try {
            return OffsetDateTime.parse(s).toInstant();
        } catch (Exception ignored) {
        }
        try {
            String n = s.replace('T', ' ');
            if (n.length() >= 19) n = n.substring(0, 19);
            return Timestamp.valueOf(n).toInstant();
        } catch (Exception e) {
            throw new BizException(400, "时间格式无效: " + s);
        }
    }

    private static boolean sameUuid(UUID a, UUID b) {
        if (a == null && b == null) return true;
        return a != null && a.equals(b);
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b;
    }
}
