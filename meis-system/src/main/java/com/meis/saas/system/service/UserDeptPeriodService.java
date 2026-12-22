package com.meis.saas.system.service;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.rbac.DataScopeHelper;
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
 * SYS-USER-DEPT-PERIOD-01：工作人员所属科室区间。修改=纠错，变更=真变更；补录草稿确认后锁定。
 */
@Service
@RequiredArgsConstructor
public class UserDeptPeriodService {
    private static final String TABLE = "sys_user_dept_period";

    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;

    public List<Map<String, Object>> listByUser(UUID userId, boolean includeDraft) {
        requireUser(userId);
        ensureInitialPeriodIfMissing(userId);
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM sys_user_dept_period
                WHERE user_id = ?::uuid
                """);
        sql.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null));
        if (!includeDraft) {
            sql.append(" AND confirm_status = 'confirmed' ");
        }
        sql.append(" ORDER BY effective_from DESC NULLS LAST, created_at DESC NULLS LAST");
        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), userId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> copy = new LinkedHashMap<>(row);
            normalize(copy);
            out.add(copy);
        }
        return out;
    }

    @Transactional
    public void ensureInitialPeriodIfMissing(UUID userId) {
        if (userId == null) return;
        Integer cnt = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_user_dept_period
                WHERE user_id = ?::uuid AND confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), Integer.class, userId);
        if (cnt != null && cnt > 0) return;
        Map<String, Object> user;
        try {
            user = loadUserRow(userId);
        } catch (BizException e) {
            return;
        }
        Instant from = parseInstant(user.get("created_at"));
        if (from == null) from = Instant.now();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", UUID.randomUUID());
        fillFromUser(body, user);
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
    public Map<String, Object> changeDept(UUID userId, Object newDeptIdRaw, String mode, Map<String, Object> body) {
        String resolved = resolveMode(mode);
        Map<String, Object> user = requireUser(userId);
        UUID newDeptId = parseUuid(newDeptIdRaw);
        if (newDeptId != null) {
            requireDept(newDeptId);
        }
        UUID currentDeptId = parseUuid(user.get("dept_id"));
        if (sameUuid(currentDeptId, newDeptId)) {
            throw new BizException(400, "所属科室未变化");
        }
        String client = OpsClientChannel.of(body);
        Map<String, Object> clientBody = body == null ? new LinkedHashMap<>() : new LinkedHashMap<>(body);
        clientBody.put("client", client);

        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("dept_id = ?::uuid");
        args.add(newDeptId);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "sys_user"), sets, args);
        args.add(userId);
        Map<String, Object> userBefore = changeLog.loadRow("sys_user", userId);
        jdbc.update("UPDATE sys_user SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null), args.toArray());
        changeLog.recordUpdate("sys_user", userId, userBefore, changeLog.loadRow("sys_user", userId), client);

        Map<String, Object> refreshed = loadUserRow(userId);
        if ("transfer".equals(resolved)) {
            Instant now = Instant.now();
            closeOpenPeriod(userId, now, client);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", UUID.randomUUID());
            fillFromUser(row, refreshed);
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
            var open = findOpenPeriod(userId);
            if (open.isEmpty()) {
                ensureInitialPeriodIfMissing(userId);
                open = findOpenPeriod(userId);
            }
            if (!open.isEmpty()) {
                patchOpenSnapshot(UUID.fromString(open.get(0).get("id").toString()), refreshed, "manual_correct", client);
            }
        }
        return loadUserRow(userId);
    }

    @Transactional
    public Map<String, Object> createBackfill(UUID userId, Map<String, Object> body) {
        requireUser(userId);
        Instant from = parseInstant(body.get("effective_from"));
        Instant to = parseInstant(body.get("effective_to"));
        if (from == null || to == null) {
            throw new BizException(400, "补录科室历史须填写闭合起止时间");
        }
        if (!to.isAfter(from)) {
            throw new BizException(400, "结束时间必须晚于开始时间");
        }
        assertNoConfirmedOverlap(userId, from, to, null);

        UUID deptId = parseUuid(body.get("dept_id"));
        if (deptId != null) {
            requireDept(deptId);
        }
        Map<String, Object> user = loadUserRow(userId);
        Map<String, Object> row = new LinkedHashMap<>();
        UUID id = UUID.randomUUID();
        row.put("id", id);
        fillFromUser(row, user);
        applyDept(row, deptId);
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
        return loadPeriod(id);
    }

    @Transactional
    public Map<String, Object> updateDraft(UUID userId, UUID periodId, Map<String, Object> body) {
        requireUser(userId);
        Map<String, Object> existing = requirePeriodOfUser(userId, periodId);
        if (!"draft".equals(String.valueOf(existing.get("confirm_status")))) {
            throw new BizException(400, "仅待确认草稿可修改");
        }
        Instant from = body.containsKey("effective_from")
                ? parseInstant(body.get("effective_from")) : parseInstant(existing.get("effective_from"));
        Instant to = body.containsKey("effective_to")
                ? parseInstant(body.get("effective_to")) : parseInstant(existing.get("effective_to"));
        if (from == null || to == null) {
            throw new BizException(400, "补录科室历史须填写闭合起止时间");
        }
        if (!to.isAfter(from)) {
            throw new BizException(400, "结束时间必须晚于开始时间");
        }
        assertNoConfirmedOverlap(userId, from, to, periodId);

        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (body.containsKey("dept_id")) {
            UUID deptId = parseUuid(body.get("dept_id"));
            if (deptId != null) requireDept(deptId);
            Map<String, String> snap = resolveDeptSnap(deptId);
            sets.add("dept_id = ?::uuid");
            args.add(deptId);
            sets.add("dept_code = ?");
            args.add(snap.get("dept_code"));
            sets.add("dept_name = ?");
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
        jdbc.update("UPDATE sys_user_dept_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, periodId, body, "update_channel");
        Map<String, Object> after = loadPeriod(periodId);
        changeLog.recordUpdate(TABLE, periodId, before, after, OpsClientChannel.of(body));
        return after;
    }

    @Transactional
    public void deleteDraft(UUID userId, UUID periodId, String client) {
        requireUser(userId);
        Map<String, Object> existing = requirePeriodOfUser(userId, periodId);
        if (!"draft".equals(String.valueOf(existing.get("confirm_status")))) {
            throw new BizException(400, "仅待确认草稿可删除");
        }
        Map<String, Object> before = changeLog.loadRow(TABLE, periodId);
        SoftDeleteSupport.softDelete(jdbc, TABLE, periodId.toString(), client);
        changeLog.recordDelete(TABLE, periodId, before, client);
    }

    @Transactional
    public Map<String, Object> confirm(UUID userId, UUID periodId, Map<String, Object> body) {
        requireUser(userId);
        Map<String, Object> existing = requirePeriodOfUser(userId, periodId);
        if (!"draft".equals(String.valueOf(existing.get("confirm_status")))) {
            throw new BizException(400, "仅待确认草稿可确认生效");
        }
        Instant from = parseInstant(existing.get("effective_from"));
        Instant to = parseInstant(existing.get("effective_to"));
        if (from == null || to == null) {
            throw new BizException(400, "补录区间须为闭合区间才能确认");
        }
        assertNoConfirmedOverlap(userId, from, to, periodId);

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
        jdbc.update("UPDATE sys_user_dept_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, periodId, body, "confirm_channel", "update_channel");
        Map<String, Object> after = loadPeriod(periodId);
        changeLog.recordAction(TABLE, periodId, "confirm", before, after, null, OpsClientChannel.of(body));
        return after;
    }

    public Map<String, Object> requireUser(UUID userId) {
        StringBuilder where = new StringBuilder(" WHERE u.id = ?::uuid ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", "u"));
        List<Object> args = new ArrayList<>();
        args.add(userId);
        DataScopeHelper.append(where, args, jdbc, "u.id", "u.dept_id");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT u.* FROM sys_user u " + where, args.toArray());
        if (rows.isEmpty()) {
            throw new BizException(404, "用户不存在");
        }
        return rows.get(0);
    }

    private Map<String, Object> loadUserRow(UUID userId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_user WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null),
                userId);
        if (rows.isEmpty()) {
            throw new BizException(404, "用户不存在");
        }
        return rows.get(0);
    }

    private Map<String, Object> loadPeriod(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM sys_user_dept_period WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "科室区间不存在");
        Map<String, Object> row = new LinkedHashMap<>(rows.get(0));
        normalize(row);
        return row;
    }

    private Map<String, Object> requirePeriodOfUser(UUID userId, UUID periodId) {
        Map<String, Object> row = loadPeriod(periodId);
        UUID owner = parseUuid(row.get("user_id"));
        if (owner == null || !owner.equals(userId)) {
            throw new BizException(404, "科室区间不存在");
        }
        return row;
    }

    private void insertPeriod(Map<String, Object> body) {
        jdbc.update("""
                INSERT INTO sys_user_dept_period (
                  id, user_id, username, real_name, dept_id, dept_code, dept_name,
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
                body.get("id"), body.get("user_id"), body.get("username"), body.get("real_name"),
                body.get("dept_id"), body.get("dept_code"), body.get("dept_name"),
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

    private void fillFromUser(Map<String, Object> body, Map<String, Object> user) {
        body.put("user_id", user.get("id"));
        body.put("username", user.get("username"));
        body.put("real_name", user.get("real_name"));
        applyDept(body, parseUuid(user.get("dept_id")));
    }

    private void applyDept(Map<String, Object> body, UUID deptId) {
        body.put("dept_id", deptId);
        Map<String, String> snap = resolveDeptSnap(deptId);
        body.put("dept_code", snap.get("dept_code"));
        body.put("dept_name", snap.get("dept_name"));
    }

    private Map<String, String> resolveDeptSnap(UUID deptId) {
        Map<String, String> snap = new LinkedHashMap<>();
        snap.put("dept_code", null);
        snap.put("dept_name", null);
        if (deptId == null) return snap;
        var rows = jdbc.queryForList(
                "SELECT dept_code, dept_name FROM department WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "department", null),
                deptId);
        if (!rows.isEmpty()) {
            snap.put("dept_code", str(rows.get(0).get("dept_code")));
            snap.put("dept_name", str(rows.get(0).get("dept_name")));
        }
        return snap;
    }

    private void requireDept(UUID deptId) {
        Integer cnt = jdbc.queryForObject(
                "SELECT COUNT(*) FROM department WHERE id = ?::uuid AND COALESCE(is_active, TRUE) = TRUE"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "department", null),
                Integer.class, deptId);
        if (cnt == null || cnt == 0) throw new BizException(400, "科室不存在或已停用");
    }

    private List<Map<String, Object>> findOpenPeriod(UUID userId) {
        return jdbc.queryForList("""
                SELECT * FROM sys_user_dept_period
                WHERE user_id = ?::uuid AND effective_to IS NULL AND confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                ORDER BY effective_from DESC LIMIT 1
                """, userId);
    }

    private void closeOpenPeriod(UUID userId, Instant at, String client) {
        var opens = jdbc.queryForList("""
                SELECT id FROM sys_user_dept_period
                WHERE user_id = ?::uuid AND effective_to IS NULL AND confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), userId);
        List<Map<String, Object>> befores = new ArrayList<>();
        for (Map<String, Object> o : opens) {
            befores.add(changeLog.loadRow(TABLE, o.get("id")));
        }
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("effective_to = ?::timestamptz");
        args.add(Timestamp.from(at));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(userId);
        jdbc.update("UPDATE sys_user_dept_period SET " + String.join(", ", sets)
                + " WHERE user_id = ?::uuid AND effective_to IS NULL AND confirm_status = 'confirmed'"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        for (Map<String, Object> before : befores) {
            if (before == null || before.get("id") == null) continue;
            Object id = before.get("id");
            SoftDeleteSupport.applyChannels(jdbc, TABLE, String.valueOf(id), Map.of("client", client), "update_channel");
            changeLog.recordUpdate(TABLE, id, before, changeLog.loadRow(TABLE, id), client);
        }
    }

    private void patchOpenSnapshot(UUID periodId, Map<String, Object> user, String changeReason, String client) {
        Map<String, Object> before = changeLog.loadRow(TABLE, periodId);
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("username = ?");
        args.add(user.get("username"));
        sets.add("real_name = ?");
        args.add(user.get("real_name"));
        UUID deptId = parseUuid(user.get("dept_id"));
        Map<String, String> snap = resolveDeptSnap(deptId);
        sets.add("dept_id = ?::uuid");
        args.add(deptId);
        sets.add("dept_code = ?");
        args.add(snap.get("dept_code"));
        sets.add("dept_name = ?");
        args.add(snap.get("dept_name"));
        sets.add("change_reason = ?");
        args.add(changeReason);
        sets.add("source_mode = ?");
        args.add(changeReason);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(periodId);
        jdbc.update("UPDATE sys_user_dept_period SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, periodId, Map.of("client", client), "update_channel");
        changeLog.recordUpdate(TABLE, periodId, before, changeLog.loadRow(TABLE, periodId), client);
    }

    private void assertNoConfirmedOverlap(UUID userId, Instant from, Instant to, UUID excludeId) {
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
                SELECT id, effective_to FROM sys_user_dept_period
                WHERE user_id = ?::uuid AND confirm_status = 'confirmed'
                """);
        args.add(userId);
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
                throw new BizException(400, "补录不可覆盖当前开放科室段，请使用「变更所属科室」");
            }
            throw new BizException(400, "补录区间与已确认科室历史重叠，请调整起止时间");
        }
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
        if ("transfer".equals(m) || "correct".equals(m)) return m;
        throw new BizException(400, "变更性质须为修改或变更");
    }

    private static void normalize(Map<String, Object> row) {
        stringify(row, "id");
        stringify(row, "user_id");
        stringify(row, "dept_id");
        stringify(row, "confirmed_by");
        stringify(row, "created_by");
        stringify(row, "updated_by");
        stringify(row, "deleted_by");
    }

    private static void stringify(Map<String, Object> row, String key) {
        if (row.get(key) instanceof UUID id) {
            row.put(key, id.toString());
        }
    }

    private static boolean sameUuid(UUID a, UUID b) {
        if (a == null && b == null) return true;
        return a != null && a.equals(b);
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

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b;
    }
}
