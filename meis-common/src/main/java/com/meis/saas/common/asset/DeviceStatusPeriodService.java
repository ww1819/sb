package com.meis.saas.common.asset;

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
import java.util.Set;
import java.util.UUID;

/**
 * AST-DEVICE-STATUS-PERIOD-01：设备状态区间。修改=纠错，变更=真变更；补录草稿确认后锁定。
 * 业务写回按真变更开段。
 */
@Service
@RequiredArgsConstructor
public class DeviceStatusPeriodService {
    private static final String TABLE = "device_status_period";
    static final Set<String> ALLOWED_STATUS = Set.of(
            "normal", "in_use", "maintenance", "scrap", "pending_verify",
            "returned", "idle", "borrowed", "inventory_loss");

    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;

    public static DeviceStatusPeriodService jdbcOnly(JdbcTemplate jdbc) {
        return new DeviceStatusPeriodService(jdbc, null);
    }

    public List<Map<String, Object>> listByDevice(UUID deviceId, boolean includeDraft) {
        requireDevice(deviceId);
        ensureInitialPeriodIfMissing(deviceId);
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM device_status_period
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
        if (!TableColumnCache.hasTable(jdbc, TABLE)) return;
        Integer cnt = jdbc.queryForObject("""
                SELECT COUNT(*) FROM device_status_period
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
    public Map<String, Object> changeStatus(UUID deviceId, Object newStatusRaw, String mode, Map<String, Object> body) {
        String resolved = resolveMode(mode);
        Map<String, Object> device = requireDevice(deviceId);
        String newStatus = requireStatus(newStatusRaw);
        String current = str(device.get("device_status"));
        if (sameStatus(current, newStatus)) {
            throw new BizException(400, "设备状态未变化");
        }
        String client = OpsClientChannel.of(body);
        applyLedgerStatus(deviceId, newStatus, client);
        Map<String, Object> refreshed = requireDevice(deviceId);
        if ("transfer".equals(resolved)) {
            Instant now = Instant.now();
            closeOpenPeriod(deviceId, now, client);
            openConfirmedPeriod(refreshed, now, "manual_transfer", "manual_transfer", client);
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

    /**
     * 业务写回：状态变化则更新台账并按真变更开段；未变化则不开新段。
     */
    @Transactional
    public void applyBizStatus(Object deviceIdRaw, String newStatus, String sourceMode, String changeReason, String client) {
        UUID deviceId = parseUuid(deviceIdRaw);
        if (deviceId == null) return;
        String status = requireStatus(newStatus);
        Map<String, Object> device;
        try {
            device = requireDevice(deviceId);
        } catch (BizException e) {
            return;
        }
        ensureInitialPeriodIfMissing(deviceId);
        String current = str(device.get("device_status"));
        if (sameStatus(current, status)) return;
        String resolvedClient = client == null || client.isBlank() ? "web" : client;
        String resolvedSource = firstNonBlank(sourceMode, "biz_doc");
        String resolvedReason = firstNonBlank(changeReason, resolvedSource);
        applyLedgerStatus(deviceId, status, resolvedClient);
        Map<String, Object> refreshed = requireDevice(deviceId);
        Instant now = Instant.now();
        closeOpenPeriod(deviceId, now, resolvedClient);
        openConfirmedPeriod(refreshed, now, resolvedReason, resolvedSource, resolvedClient);
    }

    @Transactional
    public Map<String, Object> createBackfill(Map<String, Object> body) {
        UUID deviceId = parseUuid(body.get("device_id"));
        if (deviceId == null) throw new BizException(400, "请指定设备");
        requireDevice(deviceId);
        Instant from = parseInstant(body.get("effective_from"));
        Instant to = parseInstant(body.get("effective_to"));
        if (from == null || to == null) {
            throw new BizException(400, "补录设备状态历史须填写闭合起止时间");
        }
        if (!to.isAfter(from)) {
            throw new BizException(400, "结束时间必须晚于开始时间");
        }
        assertNoConfirmedOverlap(deviceId, from, to, null);

        String status = requireStatus(body.get("device_status"));
        Map<String, Object> device = requireDevice(deviceId);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", UUID.randomUUID());
        fillFromDevice(row, device);
        row.put("device_status", status);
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
            throw new BizException(400, "补录设备状态历史须填写闭合起止时间");
        }
        if (!to.isAfter(from)) {
            throw new BizException(400, "结束时间必须晚于开始时间");
        }
        assertNoConfirmedOverlap(deviceId, from, to, periodId);

        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (body.containsKey("device_status")) {
            sets.add("device_status = ?");
            args.add(requireStatus(body.get("device_status")));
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
        Map<String, Object> before = loadRowSafe(periodId);
        jdbc.update("UPDATE device_status_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, periodId, body, "update_channel");
        Map<String, Object> after = loadPeriod(periodId);
        recordUpdate(periodId, before, after, OpsClientChannel.of(body));
        return after;
    }

    @Transactional
    public void deleteDraft(UUID periodId, String client) {
        Map<String, Object> existing = loadPeriod(periodId);
        if (!"draft".equals(String.valueOf(existing.get("confirm_status")))) {
            throw new BizException(400, "仅待确认草稿可删除");
        }
        Map<String, Object> before = loadRowSafe(periodId);
        SoftDeleteSupport.softDelete(jdbc, TABLE, periodId.toString(), client);
        if (changeLog != null) {
            changeLog.recordDelete(TABLE, periodId, before, client);
        }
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
        Map<String, Object> before = loadRowSafe(periodId);
        jdbc.update("UPDATE device_status_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, periodId, body, "confirm_channel", "update_channel");
        Map<String, Object> after = loadPeriod(periodId);
        if (changeLog != null) {
            changeLog.recordAction(TABLE, periodId, "confirm", before, after, null, OpsClientChannel.of(body));
        }
        return after;
    }

    private void applyLedgerStatus(UUID deviceId, String status, String client) {
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("device_status = ?");
        args.add(status);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "medical_device"), sets, args);
        args.add(deviceId);
        Map<String, Object> before = loadDeviceRowSafe(deviceId);
        jdbc.update("UPDATE medical_device SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), args.toArray());
        if (changeLog != null) {
            changeLog.recordUpdate("medical_device", deviceId, before, changeLog.loadRow("medical_device", deviceId), client);
        }
    }

    private void openConfirmedPeriod(Map<String, Object> device, Instant from, String changeReason,
                                     String sourceMode, String client) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", UUID.randomUUID());
        fillFromDevice(row, device);
        row.put("effective_from", Timestamp.from(from));
        row.put("effective_to", null);
        row.put("change_reason", changeReason);
        row.put("source_mode", sourceMode);
        row.put("confirm_status", "confirmed");
        row.put("confirmed_at", Timestamp.from(from));
        fillConfirmActor(row);
        row.put("client", client);
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, row);
        insertPeriod(row);
    }

    private void fillFromDevice(Map<String, Object> body, Map<String, Object> device) {
        body.put("device_id", device.get("id"));
        body.put("device_code", device.get("device_code"));
        body.put("device_name", device.get("device_name"));
        body.put("device_status", device.get("device_status"));
    }

    private void insertPeriod(Map<String, Object> body) {
        jdbc.update("""
                INSERT INTO device_status_period (
                  id, device_id, device_code, device_name, device_status,
                  effective_from, effective_to, change_reason, source_mode,
                  confirm_status, confirmed_at, confirmed_by, confirmed_by_name, remark,
                  created_by, updated_by, created_by_name, updated_by_name, is_deleted
                ) VALUES (
                  ?::uuid, ?::uuid, ?, ?, ?,
                  ?::timestamptz, ?::timestamptz, ?, ?,
                  ?, ?::timestamptz, ?::uuid, ?, ?,
                  ?::uuid, ?::uuid, ?, ?, COALESCE(?::smallint, 0)
                )
                """,
                body.get("id"), body.get("device_id"), body.get("device_code"), body.get("device_name"),
                body.get("device_status"),
                body.get("effective_from"), body.get("effective_to"),
                body.get("change_reason"), body.get("source_mode"),
                body.get("confirm_status"), body.get("confirmed_at"),
                body.get("confirmed_by"), body.get("confirmed_by_name"), body.get("remark"),
                body.get("created_by"), body.get("updated_by"),
                body.get("created_by_name"), body.get("updated_by_name"),
                body.get("is_deleted") != null ? body.get("is_deleted") : 0);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, String.valueOf(body.get("id")), body, "create_channel");
        if (changeLog != null) {
            changeLog.recordCreate(TABLE, body.get("id"), changeLog.loadRow(TABLE, body.get("id")),
                    OpsClientChannel.of(body));
        }
    }

    private void closeOpenPeriod(UUID deviceId, Instant at, String client) {
        var opens = jdbc.queryForList("""
                SELECT id FROM device_status_period
                WHERE device_id = ?::uuid AND effective_to IS NULL AND confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), deviceId);
        List<Map<String, Object>> befores = new ArrayList<>();
        for (Map<String, Object> o : opens) {
            befores.add(loadRowSafe(o.get("id")));
        }
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("effective_to = ?::timestamptz");
        args.add(Timestamp.from(at));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(deviceId);
        jdbc.update("UPDATE device_status_period SET " + String.join(", ", sets)
                + " WHERE device_id = ?::uuid AND effective_to IS NULL AND confirm_status = 'confirmed'"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        for (Map<String, Object> before : befores) {
            if (before == null || before.get("id") == null) continue;
            Object id = before.get("id");
            recordUpdate(id, before, loadRowSafe(id), client);
        }
    }

    private void patchOpenSnapshot(UUID periodId, Map<String, Object> device, String changeReason, String client) {
        Map<String, Object> before = loadRowSafe(periodId);
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("device_code = ?");
        args.add(device.get("device_code"));
        sets.add("device_name = ?");
        args.add(device.get("device_name"));
        sets.add("device_status = ?");
        args.add(device.get("device_status"));
        sets.add("change_reason = ?");
        args.add(changeReason);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(periodId);
        jdbc.update("UPDATE device_status_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        recordUpdate(periodId, before, loadRowSafe(periodId), client);
    }

    private List<Map<String, Object>> findOpenPeriod(UUID deviceId) {
        return jdbc.queryForList("""
                SELECT * FROM device_status_period
                WHERE device_id = ?::uuid AND effective_to IS NULL AND confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                ORDER BY effective_from DESC LIMIT 1
                """, deviceId);
    }

    private void assertNoConfirmedOverlap(UUID deviceId, Instant from, Instant to, UUID excludeId) {
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
                SELECT id, effective_to FROM device_status_period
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
                throw new BizException(400, "补录不可覆盖当前开放设备状态段，请使用「变更设备状态」");
            }
            throw new BizException(400, "补录区间与已确认设备状态历史重叠，请调整起止时间");
        }
    }

    private Map<String, Object> loadPeriod(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM device_status_period WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "设备状态区间不存在");
        return rows.get(0);
    }

    private Map<String, Object> requireDevice(UUID deviceId) {
        var rows = jdbc.queryForList(
                "SELECT * FROM medical_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), deviceId);
        if (rows.isEmpty()) throw new BizException(404, "设备不存在");
        return rows.get(0);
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

    private Map<String, Object> loadRowSafe(Object id) {
        if (changeLog == null || id == null) return null;
        return changeLog.loadRow(TABLE, id);
    }

    private Map<String, Object> loadDeviceRowSafe(UUID deviceId) {
        if (changeLog == null) return null;
        return changeLog.loadRow("medical_device", deviceId);
    }

    private void recordUpdate(Object id, Map<String, Object> before, Map<String, Object> after, String client) {
        if (changeLog == null || id == null) return;
        changeLog.recordUpdate(TABLE, id, before, after, client);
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

    static String requireStatus(Object raw) {
        String s = str(raw);
        if (s == null || s.isBlank()) {
            throw new BizException(400, "请选择设备状态");
        }
        String v = s.trim();
        if (!ALLOWED_STATUS.contains(v)) {
            throw new BizException(400, "设备状态无效");
        }
        return v;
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

    private static boolean sameStatus(String a, String b) {
        String x = a == null ? "" : a.trim();
        String y = b == null ? "" : b.trim();
        return x.equals(y);
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b;
    }
}
