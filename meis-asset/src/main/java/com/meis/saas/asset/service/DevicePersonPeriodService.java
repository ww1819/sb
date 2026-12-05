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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * AST-PERSON-01：临床责任人 / 资产管理员 / 领用人区间（真变更、纠错、补录）。
 */
@Service
@RequiredArgsConstructor
public class DevicePersonPeriodService {
    private static final String TABLE = "device_person_period";
    private static final Set<String> ROLES = Set.of("clinical_owner", "asset_manager", "receiver");
    private static final Set<String> UUID_COLS = Set.of(
            "id", "device_id", "user_id", "confirmed_by", "created_by", "updated_by", "deleted_by", "source_biz_id");

    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;

    public List<Map<String, Object>> listByDevice(UUID deviceId, boolean includeDraft) {
        ensureInitialForDevice(deviceId);
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM device_person_period
                WHERE device_id = ?::uuid
                """);
        sql.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null));
        List<Object> args = new ArrayList<>();
        args.add(deviceId);
        if (!includeDraft) {
            sql.append(" AND confirm_status = 'confirmed'");
        }
        sql.append(" ORDER BY person_role ASC, effective_from DESC NULLS LAST, created_at DESC");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    @Transactional
    public void changePerson(UUID deviceId, String role, UUID userId, boolean realTransfer) {
        String personRole = normalizeRole(role);
        requireDevice(deviceId);
        String userName = null;
        if (userId != null) {
            userName = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
            if (userName == null || userName.isBlank()) {
                throw new BizException(400, "人员不存在或已停用");
            }
        }
        writeLedgerPerson(deviceId, personRole, userId, userName);
        Map<String, Object> device = requireDevice(deviceId);
        if (realTransfer) {
            Instant now = Instant.now();
            closeOpen(deviceId, personRole, now);
            Map<String, Object> body = newOpenRow(device, personRole, userId, userName, now,
                    "manual_transfer", "manual_transfer", "confirmed");
            SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, body);
            insert(body);
            changeLog.recordCreate(TABLE, body.get("id"), changeLog.loadRow(TABLE, body.get("id")),
                    OpsClientChannel.of(body));
        } else {
            var open = findOpen(deviceId, personRole);
            if (open.isEmpty()) {
                Instant now = Instant.now();
                Map<String, Object> body = newOpenRow(device, personRole, userId, userName, now,
                        "manual_correct", "manual_transfer", "confirmed");
                SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, body);
                insert(body);
                changeLog.recordCreate(TABLE, body.get("id"), changeLog.loadRow(TABLE, body.get("id")),
                        OpsClientChannel.of(body));
            } else {
                UUID periodId = UUID.fromString(open.get(0).get("id").toString());
                Map<String, Object> before = changeLog.loadRow(TABLE, periodId);
                List<String> sets = new ArrayList<>();
                List<Object> args = new ArrayList<>();
                sets.add("user_id = ?::uuid");
                args.add(userId);
                sets.add("user_name = ?");
                args.add(userName);
                SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
                args.add(periodId);
                jdbc.update("UPDATE device_person_period SET " + String.join(", ", sets)
                        + " WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
                changeLog.recordUpdate(TABLE, periodId, before, changeLog.loadRow(TABLE, periodId));
            }
        }
    }

    @Transactional
    public Map<String, Object> createBackfill(Map<String, Object> body) {
        UUID deviceId = parseUuid(body.get("device_id"));
        if (deviceId == null) throw new BizException(400, "缺少 device_id");
        String role = normalizeRole(String.valueOf(body.get("person_role")));
        Map<String, Object> device = requireDevice(deviceId);
        Instant from = parseInstant(body.get("effective_from"));
        Instant to = parseInstant(body.get("effective_to"));
        if (from == null || to == null) throw new BizException(400, "补录须填写起止时间");
        if (!to.isAfter(from)) throw new BizException(400, "结束时间须晚于开始时间");
        UUID userId = parseUuid(body.get("user_id"));
        String userName = body.get("user_name") == null ? null : String.valueOf(body.get("user_name")).trim();
        if (userId != null && (userName == null || userName.isBlank())) {
            userName = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", UUID.randomUUID());
        row.put("device_id", deviceId);
        row.put("device_code", device.get("device_code"));
        row.put("device_name", device.get("device_name"));
        row.put("person_role", role);
        row.put("user_id", userId);
        row.put("user_name", blankToNull(userName));
        row.put("effective_from", Timestamp.from(from));
        row.put("effective_to", Timestamp.from(to));
        row.put("change_reason", "manual_backfill");
        row.put("source_mode", "manual_backfill");
        row.put("confirm_status", "draft");
        row.put("remark", blankToNull(body.get("remark") == null ? null : String.valueOf(body.get("remark"))));
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, row);
        insert(row);
        changeLog.recordCreate(TABLE, row.get("id"), changeLog.loadRow(TABLE, row.get("id")),
                OpsClientChannel.of(body));
        return loadById(UUID.fromString(row.get("id").toString()));
    }

    @Transactional
    public Map<String, Object> updateDraft(UUID id, Map<String, Object> body) {
        Map<String, Object> existing = requireDraft(id);
        String role = body.containsKey("person_role")
                ? normalizeRole(String.valueOf(body.get("person_role")))
                : String.valueOf(existing.get("person_role"));
        Instant from = body.containsKey("effective_from") ? parseInstant(body.get("effective_from"))
                : toInstant(existing.get("effective_from"));
        Instant to = body.containsKey("effective_to") ? parseInstant(body.get("effective_to"))
                : toInstant(existing.get("effective_to"));
        if (from == null || to == null) throw new BizException(400, "补录须填写起止时间");
        if (!to.isAfter(from)) throw new BizException(400, "结束时间须晚于开始时间");
        UUID userId = body.containsKey("user_id") ? parseUuid(body.get("user_id")) : parseUuid(existing.get("user_id"));
        String userName = body.containsKey("user_name")
                ? blankToNull(body.get("user_name") == null ? null : String.valueOf(body.get("user_name")))
                : (existing.get("user_name") == null ? null : String.valueOf(existing.get("user_name")));
        if (userId != null && (userName == null || userName.isBlank())) {
            userName = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
        }
        Map<String, Object> before = changeLog.loadRow(TABLE, id);
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("person_role = ?");
        args.add(role);
        sets.add("user_id = ?::uuid");
        args.add(userId);
        sets.add("user_name = ?");
        args.add(userName);
        sets.add("effective_from = ?");
        args.add(Timestamp.from(from));
        sets.add("effective_to = ?");
        args.add(Timestamp.from(to));
        if (body.containsKey("remark")) {
            sets.add("remark = ?");
            args.add(blankToNull(body.get("remark") == null ? null : String.valueOf(body.get("remark"))));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE device_person_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        Map<String, Object> after = loadById(id);
        changeLog.recordUpdate(TABLE, id, before, after);
        return after;
    }

    @Transactional
    public void deleteDraft(UUID id) {
        requireDraft(id);
        Map<String, Object> before = changeLog.loadRow(TABLE, id);
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString());
        changeLog.recordDelete(TABLE, id, before);
    }

    @Transactional
    public Map<String, Object> confirm(UUID id) {
        Map<String, Object> existing = requireDraft(id);
        Instant from = toInstant(existing.get("effective_from"));
        Instant to = toInstant(existing.get("effective_to"));
        if (from == null || to == null) throw new BizException(400, "补录区间不完整");
        String role = String.valueOf(existing.get("person_role"));
        UUID deviceId = UUID.fromString(existing.get("device_id").toString());
        assertNoOverlap(deviceId, role, from, to, id);

        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("confirm_status = 'confirmed'");
        sets.add("confirmed_at = NOW()");
        UUID userId = currentUserUuid();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
        sets.add("confirmed_by = ?::uuid");
        args.add(userId);
        sets.add("confirmed_by_name = ?");
        args.add(userName);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        Map<String, Object> before = changeLog.loadRow(TABLE, id);
        jdbc.update("UPDATE device_person_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        Map<String, Object> after = loadById(id);
        changeLog.recordAction(TABLE, id, "confirm", before, after, null);
        return after;
    }

    private void ensureInitialForDevice(UUID deviceId) {
        Map<String, Object> device = requireDevice(deviceId);
        for (String role : ROLES) {
            ensureInitial(deviceId, role, device);
        }
    }

    private void ensureInitial(UUID deviceId, String role, Map<String, Object> device) {
        if (!findOpen(deviceId, role).isEmpty()) return;
        UUID userId = parseUuid(device.get(ledgerUserCol(role)));
        Object nameObj = device.get(ledgerNameCol(role));
        String userName = nameObj == null ? null : String.valueOf(nameObj);
        if (userId == null && (userName == null || userName.isBlank())) return;
        Instant now = Instant.now();
        Map<String, Object> body = newOpenRow(device, role, userId, userName, now,
                "system", "system", "confirmed");
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, body);
        insert(body);
        changeLog.recordCreate(TABLE, body.get("id"), changeLog.loadRow(TABLE, body.get("id")), "web");
    }

    private void writeLedgerPerson(UUID deviceId, String role, UUID userId, String userName) {
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add(ledgerUserCol(role) + " = ?::uuid");
        args.add(userId);
        sets.add(ledgerNameCol(role) + " = ?");
        args.add(userName);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "medical_device"), sets, args);
        args.add(deviceId);
        jdbc.update("UPDATE medical_device SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), args.toArray());
    }

    private Map<String, Object> newOpenRow(Map<String, Object> device, String role, UUID userId, String userName,
                                          Instant from, String changeReason, String sourceMode, String confirmStatus) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", UUID.randomUUID());
        body.put("device_id", device.get("id"));
        body.put("device_code", device.get("device_code"));
        body.put("device_name", device.get("device_name"));
        body.put("person_role", role);
        body.put("user_id", userId);
        body.put("user_name", blankToNull(userName));
        body.put("effective_from", Timestamp.from(from));
        body.put("effective_to", null);
        body.put("change_reason", changeReason);
        body.put("source_mode", sourceMode);
        body.put("confirm_status", confirmStatus);
        if ("confirmed".equals(confirmStatus)) {
            body.put("confirmed_at", Timestamp.from(from));
            fillConfirmActor(body);
        }
        return body;
    }

    private void fillConfirmActor(Map<String, Object> body) {
        UUID userId = currentUserUuid();
        body.put("confirmed_by", userId);
        body.put("confirmed_by_name", SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
    }

    private void closeOpen(UUID deviceId, String role, Instant at) {
        var open = findOpen(deviceId, role);
        if (open.isEmpty()) return;
        UUID id = UUID.fromString(open.get(0).get("id").toString());
        Map<String, Object> before = changeLog.loadRow(TABLE, id);
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("effective_to = ?");
        args.add(Timestamp.from(at));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE device_person_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        changeLog.recordUpdate(TABLE, id, before, changeLog.loadRow(TABLE, id));
    }

    private void assertNoOverlap(UUID deviceId, String role, Instant from, Instant to, UUID excludeId) {
        String sql = """
                SELECT COUNT(*) FROM device_person_period
                WHERE device_id = ?::uuid AND person_role = ?
                  AND confirm_status = 'confirmed'
                  AND id <> ?::uuid
                  AND effective_from < ? AND (effective_to IS NULL OR effective_to > ?)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null);
        Integer cnt = jdbc.queryForObject(sql, Integer.class,
                deviceId, role, excludeId, Timestamp.from(to), Timestamp.from(from));
        if (cnt != null && cnt > 0) {
            throw new BizException(400, "与已确认责任人历史区间重叠");
        }
    }

    private List<Map<String, Object>> findOpen(UUID deviceId, String role) {
        String sql = """
                SELECT * FROM device_person_period
                WHERE device_id = ?::uuid AND person_role = ?
                  AND effective_to IS NULL AND confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null)
                + " ORDER BY effective_from DESC LIMIT 1";
        return jdbc.queryForList(sql, deviceId, role);
    }

    private Map<String, Object> requireDraft(UUID id) {
        Map<String, Object> row = loadById(id);
        if (!"draft".equals(String.valueOf(row.get("confirm_status")))) {
            throw new BizException(400, "仅待确认草稿可操作");
        }
        return row;
    }

    private Map<String, Object> loadById(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM device_person_period WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "责任人历史不存在");
        return rows.get(0);
    }

    private Map<String, Object> requireDevice(UUID deviceId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM medical_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), deviceId);
        if (rows.isEmpty()) throw new BizException(404, "设备不存在");
        return rows.get(0);
    }

    private void insert(Map<String, Object> body) {
        List<String> cols = new ArrayList<>(body.keySet());
        List<String> ph = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        for (String c : cols) {
            ph.add(UUID_COLS.contains(c) ? "?::uuid" : "?");
            args.add(body.get(c));
        }
        jdbc.update("INSERT INTO device_person_period (" + String.join(", ", cols) + ") VALUES ("
                + String.join(", ", ph) + ")", args.toArray());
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

    private static String ledgerUserCol(String role) {
        return switch (role) {
            case "clinical_owner" -> "clinical_owner_user_id";
            case "asset_manager" -> "asset_manager_user_id";
            case "receiver" -> "receiver_user_id";
            default -> throw new BizException(400, "未知人员角色");
        };
    }

    private static String ledgerNameCol(String role) {
        return switch (role) {
            case "clinical_owner" -> "clinical_owner_name";
            case "asset_manager" -> "asset_manager_name";
            case "receiver" -> "receiver_name";
            default -> throw new BizException(400, "未知人员角色");
        };
    }

    private static String normalizeRole(String role) {
        if (role == null) throw new BizException(400, "请指定人员角色");
        String r = role.trim();
        if (!ROLES.contains(r)) throw new BizException(400, "人员角色须为 clinical_owner/asset_manager/receiver");
        return r;
    }

    private static UUID parseUuid(Object v) {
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

    private static Instant parseInstant(Object v) {
        if (v == null) return null;
        if (v instanceof Instant i) return i;
        if (v instanceof Timestamp ts) return ts.toInstant();
        String s = String.valueOf(v).trim();
        if (s.isEmpty()) return null;
        try {
            if (s.length() == 19 && s.contains(" ")) s = s.replace(' ', 'T');
            if (s.length() == 19) {
                return Timestamp.valueOf(s.replace('T', ' ')).toInstant();
            }
            return Instant.parse(s.endsWith("Z") || s.contains("+") ? s : s + "Z");
        } catch (Exception e) {
            try {
                return Timestamp.valueOf(s.replace('T', ' ').substring(0, Math.min(19, s.length()))).toInstant();
            } catch (Exception e2) {
                throw new BizException(400, "时间格式无效");
            }
        }
    }

    private static Instant toInstant(Object v) {
        if (v == null) return null;
        if (v instanceof Instant i) return i;
        if (v instanceof Timestamp ts) return ts.toInstant();
        return parseInstant(v);
    }

    private static String blankToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
