package com.meis.saas.system.service;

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
 * SYS-MASTER-ORG-PERIOD-01：科室/仓库主数据组织区间。六条独立时间线，禁止万能字段表。
 */
@Service
@RequiredArgsConstructor
public class MasterOrgPeriodService {
    public enum Axis {
        DEPT_CAMPUS("department_campus_period", "department", "dept_id", "dept_code", "dept_name",
                "campus_id", "campus_code", "campus_name", "campus", "campus_code", "campus_name",
                "所属院区"),
        DEPT_PARENT("department_parent_period", "department", "dept_id", "dept_code", "dept_name",
                "parent_id", "parent_code", "parent_name", "department", "dept_code", "dept_name",
                "上级科室"),
        DEPT_MANAGER("department_manager_period", "department", "dept_id", "dept_code", "dept_name",
                "manager_id", null, "manager_name", "sys_user", null, "real_name",
                "负责人"),
        WH_CAMPUS("warehouse_campus_period", "warehouse", "warehouse_id", "warehouse_code", "warehouse_name",
                "campus_id", "campus_code", "campus_name", "campus", "campus_code", "campus_name",
                "所属院区"),
        WH_DEPT("warehouse_dept_period", "warehouse", "warehouse_id", "warehouse_code", "warehouse_name",
                "dept_id", "dept_code", "dept_name", "department", "dept_code", "dept_name",
                "所属科室"),
        WH_MANAGER("warehouse_manager_period", "warehouse", "warehouse_id", "warehouse_code", "warehouse_name",
                "manager_id", null, "manager_name", "sys_user", null, "real_name",
                "负责人");

        final String table;
        final String ownerTable;
        final String ownerIdCol;
        final String ownerCodeCol;
        final String ownerNameCol;
        final String targetIdCol;
        final String targetCodeCol;
        final String targetNameCol;
        final String targetTable;
        final String targetLookupCodeCol;
        final String targetLookupNameCol;
        final String label;

        Axis(String table, String ownerTable, String ownerIdCol, String ownerCodeCol, String ownerNameCol,
             String targetIdCol, String targetCodeCol, String targetNameCol, String targetTable,
             String targetLookupCodeCol, String targetLookupNameCol, String label) {
            this.table = table;
            this.ownerTable = ownerTable;
            this.ownerIdCol = ownerIdCol;
            this.ownerCodeCol = ownerCodeCol;
            this.ownerNameCol = ownerNameCol;
            this.targetIdCol = targetIdCol;
            this.targetCodeCol = targetCodeCol;
            this.targetNameCol = targetNameCol;
            this.targetTable = targetTable;
            this.targetLookupCodeCol = targetLookupCodeCol;
            this.targetLookupNameCol = targetLookupNameCol;
            this.label = label;
        }
    }

    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;

    public List<Map<String, Object>> list(Axis axis, UUID ownerId, boolean includeDraft) {
        requireOwner(axis, ownerId);
        ensureInitialPeriodIfMissing(axis, ownerId);
        StringBuilder sql = new StringBuilder("SELECT * FROM " + axis.table + " WHERE " + axis.ownerIdCol + " = ?::uuid ");
        sql.append(SoftDeleteSupport.notDeletedClause(jdbc, axis.table, null));
        if (!includeDraft) {
            sql.append(" AND confirm_status = 'confirmed' ");
        }
        sql.append(" ORDER BY effective_from DESC NULLS LAST, created_at DESC NULLS LAST");
        return jdbc.queryForList(sql.toString(), ownerId);
    }

    @Transactional
    public void ensureInitialPeriodsIfMissing(String ownerTable, UUID ownerId) {
        for (Axis axis : Axis.values()) {
            if (axis.ownerTable.equals(ownerTable)) {
                ensureInitialPeriodIfMissing(axis, ownerId);
            }
        }
    }

    @Transactional
    public void ensureInitialPeriodIfMissing(Axis axis, UUID ownerId) {
        if (ownerId == null) return;
        Integer cnt = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + axis.table + " WHERE " + axis.ownerIdCol
                        + " = ?::uuid AND confirm_status = 'confirmed'"
                        + SoftDeleteSupport.notDeletedClause(jdbc, axis.table, null),
                Integer.class, ownerId);
        if (cnt != null && cnt > 0) return;
        Map<String, Object> owner;
        try {
            owner = requireOwner(axis, ownerId);
        } catch (BizException e) {
            return;
        }
        Instant from = parseInstant(owner.get("created_at"));
        if (from == null) from = Instant.now();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", UUID.randomUUID());
        fillFromOwner(axis, body, owner);
        body.put("effective_from", Timestamp.from(from));
        body.put("effective_to", null);
        body.put("change_reason", null);
        body.put("source_mode", "system");
        body.put("confirm_status", "confirmed");
        body.put("confirmed_at", Timestamp.from(Instant.now()));
        fillConfirmActor(body);
        body.put("client", "web");
        SoftDeleteSupport.applyInsertAudit(jdbc, axis.table, body);
        insertPeriod(axis, body);
    }

    @Transactional
    public Map<String, Object> change(Axis axis, UUID ownerId, Object newTargetRaw, String mode, Map<String, Object> body) {
        String resolved = UserDeptPeriodService.resolveMode(mode);
        Map<String, Object> owner = requireOwner(axis, ownerId);
        UUID newTarget = parseUuid(newTargetRaw);
        if (newTarget != null) {
            requireTarget(axis, ownerId, newTarget);
        }
        UUID current = parseUuid(owner.get(axis.targetIdCol));
        if (sameUuid(current, newTarget)) {
            throw new BizException(400, axis.label + "未变化");
        }
        String client = OpsClientChannel.of(body);
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add(axis.targetIdCol + " = ?::uuid");
        args.add(newTarget);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, axis.ownerTable), sets, args);
        args.add(ownerId);
        Map<String, Object> before = changeLog.loadRow(axis.ownerTable, ownerId);
        jdbc.update("UPDATE " + axis.ownerTable + " SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, axis.ownerTable, null), args.toArray());
        changeLog.recordUpdate(axis.ownerTable, ownerId, before, changeLog.loadRow(axis.ownerTable, ownerId), client);

        Map<String, Object> refreshed = requireOwner(axis, ownerId);
        if ("transfer".equals(resolved)) {
            Instant now = Instant.now();
            closeOpenPeriod(axis, ownerId, now, client);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", UUID.randomUUID());
            fillFromOwner(axis, row, refreshed);
            row.put("effective_from", Timestamp.from(now));
            row.put("effective_to", null);
            row.put("change_reason", "manual_transfer");
            row.put("source_mode", "manual_transfer");
            row.put("confirm_status", "confirmed");
            row.put("confirmed_at", Timestamp.from(now));
            fillConfirmActor(row);
            row.put("client", client);
            SoftDeleteSupport.applyInsertAudit(jdbc, axis.table, row);
            insertPeriod(axis, row);
        } else {
            var open = findOpenPeriod(axis, ownerId);
            if (open.isEmpty()) {
                ensureInitialPeriodIfMissing(axis, ownerId);
                open = findOpenPeriod(axis, ownerId);
            }
            if (!open.isEmpty()) {
                patchOpenSnapshot(axis, UUID.fromString(open.get(0).get("id").toString()), refreshed, "manual_correct", client);
            }
        }
        return requireOwner(axis, ownerId);
    }

    @Transactional
    public Map<String, Object> createBackfill(Axis axis, UUID ownerId, Map<String, Object> body) {
        requireOwner(axis, ownerId);
        Instant from = parseInstant(body.get("effective_from"));
        Instant to = parseInstant(body.get("effective_to"));
        if (from == null || to == null) {
            throw new BizException(400, "补录" + axis.label + "历史须填写闭合起止时间");
        }
        if (!to.isAfter(from)) {
            throw new BizException(400, "结束时间必须晚于开始时间");
        }
        assertNoConfirmedOverlap(axis, ownerId, from, to, null);
        UUID targetId = parseUuid(body.get(axis.targetIdCol));
        if (targetId != null) requireTarget(axis, ownerId, targetId);
        Map<String, Object> owner = requireOwner(axis, ownerId);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", UUID.randomUUID());
        fillFromOwner(axis, row, owner);
        applyTarget(axis, row, targetId);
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
        SoftDeleteSupport.applyInsertAudit(jdbc, axis.table, row);
        insertPeriod(axis, row);
        return loadPeriod(axis, UUID.fromString(row.get("id").toString()));
    }

    @Transactional
    public Map<String, Object> updateDraft(Axis axis, UUID ownerId, UUID periodId, Map<String, Object> body) {
        requireOwner(axis, ownerId);
        Map<String, Object> existing = requirePeriodOfOwner(axis, ownerId, periodId);
        if (!"draft".equals(String.valueOf(existing.get("confirm_status")))) {
            throw new BizException(400, "仅待确认草稿可修改");
        }
        Instant from = body.containsKey("effective_from")
                ? parseInstant(body.get("effective_from")) : parseInstant(existing.get("effective_from"));
        Instant to = body.containsKey("effective_to")
                ? parseInstant(body.get("effective_to")) : parseInstant(existing.get("effective_to"));
        if (from == null || to == null) {
            throw new BizException(400, "补录" + axis.label + "历史须填写闭合起止时间");
        }
        if (!to.isAfter(from)) {
            throw new BizException(400, "结束时间必须晚于开始时间");
        }
        assertNoConfirmedOverlap(axis, ownerId, from, to, periodId);

        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (body.containsKey(axis.targetIdCol)) {
            UUID targetId = parseUuid(body.get(axis.targetIdCol));
            if (targetId != null) requireTarget(axis, ownerId, targetId);
            Map<String, String> snap = resolveTargetSnap(axis, targetId);
            sets.add(axis.targetIdCol + " = ?::uuid");
            args.add(targetId);
            if (axis.targetCodeCol != null) {
                sets.add(axis.targetCodeCol + " = ?");
                args.add(snap.get("code"));
            }
            sets.add(axis.targetNameCol + " = ?");
            args.add(snap.get("name"));
        }
        sets.add("effective_from = ?::timestamptz");
        args.add(Timestamp.from(from));
        sets.add("effective_to = ?::timestamptz");
        args.add(Timestamp.from(to));
        if (body.containsKey("remark")) {
            sets.add("remark = ?");
            args.add(body.get("remark"));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, axis.table), sets, args);
        args.add(periodId);
        Map<String, Object> before = changeLog.loadRow(axis.table, periodId);
        jdbc.update("UPDATE " + axis.table + " SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, axis.table, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, axis.table, periodId, body, "update_channel");
        Map<String, Object> after = loadPeriod(axis, periodId);
        changeLog.recordUpdate(axis.table, periodId, before, after, OpsClientChannel.of(body));
        return after;
    }

    @Transactional
    public void deleteDraft(Axis axis, UUID ownerId, UUID periodId, String client) {
        requireOwner(axis, ownerId);
        Map<String, Object> existing = requirePeriodOfOwner(axis, ownerId, periodId);
        if (!"draft".equals(String.valueOf(existing.get("confirm_status")))) {
            throw new BizException(400, "仅待确认草稿可删除");
        }
        Map<String, Object> before = changeLog.loadRow(axis.table, periodId);
        SoftDeleteSupport.softDelete(jdbc, axis.table, periodId.toString(), client);
        changeLog.recordDelete(axis.table, periodId, before, client);
    }

    @Transactional
    public Map<String, Object> confirm(Axis axis, UUID ownerId, UUID periodId, Map<String, Object> body) {
        requireOwner(axis, ownerId);
        Map<String, Object> existing = requirePeriodOfOwner(axis, ownerId, periodId);
        if (!"draft".equals(String.valueOf(existing.get("confirm_status")))) {
            throw new BizException(400, "仅待确认草稿可确认生效");
        }
        Instant from = parseInstant(existing.get("effective_from"));
        Instant to = parseInstant(existing.get("effective_to"));
        if (from == null || to == null) {
            throw new BizException(400, "补录区间须为闭合区间才能确认");
        }
        assertNoConfirmedOverlap(axis, ownerId, from, to, periodId);

        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("confirm_status = 'confirmed'");
        sets.add("confirmed_at = NOW()");
        UUID actor = currentUserUuid();
        sets.add("confirmed_by = ?::uuid");
        args.add(actor);
        sets.add("confirmed_by_name = ?");
        args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, actor));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, axis.table), sets, args);
        args.add(periodId);
        Map<String, Object> before = changeLog.loadRow(axis.table, periodId);
        jdbc.update("UPDATE " + axis.table + " SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, axis.table, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, axis.table, periodId, body, "confirm_channel", "update_channel");
        Map<String, Object> after = loadPeriod(axis, periodId);
        changeLog.recordAction(axis.table, periodId, "confirm", before, after, null, OpsClientChannel.of(body));
        return after;
    }

    private void fillFromOwner(Axis axis, Map<String, Object> body, Map<String, Object> owner) {
        body.put(axis.ownerIdCol, owner.get("id"));
        body.put(axis.ownerCodeCol, owner.get(axis.ownerCodeCol));
        body.put(axis.ownerNameCol, owner.get(axis.ownerNameCol));
        applyTarget(axis, body, parseUuid(owner.get(axis.targetIdCol)));
    }

    private void applyTarget(Axis axis, Map<String, Object> body, UUID targetId) {
        Map<String, String> snap = resolveTargetSnap(axis, targetId);
        body.put(axis.targetIdCol, targetId);
        if (axis.targetCodeCol != null) {
            body.put(axis.targetCodeCol, snap.get("code"));
        }
        body.put(axis.targetNameCol, snap.get("name"));
    }

    private void insertPeriod(Axis axis, Map<String, Object> body) {
        if (axis.targetCodeCol != null) {
            jdbc.update("INSERT INTO " + axis.table + " (id, " + axis.ownerIdCol + ", " + axis.ownerCodeCol + ", "
                            + axis.ownerNameCol + ", " + axis.targetIdCol + ", " + axis.targetCodeCol + ", "
                            + axis.targetNameCol + ", effective_from, effective_to, change_reason, source_mode, "
                            + "confirm_status, confirmed_at, confirmed_by, confirmed_by_name, remark, "
                            + "created_by, updated_by, created_by_name, updated_by_name, is_deleted) VALUES ("
                            + "?::uuid, ?::uuid, ?, ?, ?::uuid, ?, ?, ?::timestamptz, ?::timestamptz, ?, ?, "
                            + "?, ?::timestamptz, ?::uuid, ?, ?, ?::uuid, ?::uuid, ?, ?, COALESCE(?::smallint, 0))",
                    body.get("id"), body.get(axis.ownerIdCol), body.get(axis.ownerCodeCol), body.get(axis.ownerNameCol),
                    body.get(axis.targetIdCol), body.get(axis.targetCodeCol), body.get(axis.targetNameCol),
                    body.get("effective_from"), body.get("effective_to"),
                    body.get("change_reason"), body.get("source_mode"),
                    body.get("confirm_status"), body.get("confirmed_at"),
                    body.get("confirmed_by"), body.get("confirmed_by_name"), body.get("remark"),
                    body.get("created_by"), body.get("updated_by"),
                    body.get("created_by_name"), body.get("updated_by_name"),
                    body.get("is_deleted") != null ? body.get("is_deleted") : 0);
        } else {
            jdbc.update("INSERT INTO " + axis.table + " (id, " + axis.ownerIdCol + ", " + axis.ownerCodeCol + ", "
                            + axis.ownerNameCol + ", " + axis.targetIdCol + ", " + axis.targetNameCol
                            + ", effective_from, effective_to, change_reason, source_mode, "
                            + "confirm_status, confirmed_at, confirmed_by, confirmed_by_name, remark, "
                            + "created_by, updated_by, created_by_name, updated_by_name, is_deleted) VALUES ("
                            + "?::uuid, ?::uuid, ?, ?, ?::uuid, ?, ?::timestamptz, ?::timestamptz, ?, ?, "
                            + "?, ?::timestamptz, ?::uuid, ?, ?, ?::uuid, ?::uuid, ?, ?, COALESCE(?::smallint, 0))",
                    body.get("id"), body.get(axis.ownerIdCol), body.get(axis.ownerCodeCol), body.get(axis.ownerNameCol),
                    body.get(axis.targetIdCol), body.get(axis.targetNameCol),
                    body.get("effective_from"), body.get("effective_to"),
                    body.get("change_reason"), body.get("source_mode"),
                    body.get("confirm_status"), body.get("confirmed_at"),
                    body.get("confirmed_by"), body.get("confirmed_by_name"), body.get("remark"),
                    body.get("created_by"), body.get("updated_by"),
                    body.get("created_by_name"), body.get("updated_by_name"),
                    body.get("is_deleted") != null ? body.get("is_deleted") : 0);
        }
        SoftDeleteSupport.applyChannels(jdbc, axis.table, String.valueOf(body.get("id")), body, "create_channel");
        changeLog.recordCreate(axis.table, body.get("id"), changeLog.loadRow(axis.table, body.get("id")),
                OpsClientChannel.of(body));
    }

    private void closeOpenPeriod(Axis axis, UUID ownerId, Instant at, String client) {
        var opens = jdbc.queryForList(
                "SELECT id FROM " + axis.table + " WHERE " + axis.ownerIdCol
                        + " = ?::uuid AND effective_to IS NULL AND confirm_status = 'confirmed'"
                        + SoftDeleteSupport.notDeletedClause(jdbc, axis.table, null), ownerId);
        List<Map<String, Object>> befores = new ArrayList<>();
        for (Map<String, Object> o : opens) {
            befores.add(changeLog.loadRow(axis.table, o.get("id")));
        }
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("effective_to = ?::timestamptz");
        args.add(Timestamp.from(at));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, axis.table), sets, args);
        args.add(ownerId);
        jdbc.update("UPDATE " + axis.table + " SET " + String.join(", ", sets)
                + " WHERE " + axis.ownerIdCol + " = ?::uuid AND effective_to IS NULL AND confirm_status = 'confirmed'"
                + SoftDeleteSupport.notDeletedClause(jdbc, axis.table, null), args.toArray());
        for (Map<String, Object> before : befores) {
            if (before == null || before.get("id") == null) continue;
            Object id = before.get("id");
            changeLog.recordUpdate(axis.table, id, before, changeLog.loadRow(axis.table, id), client);
        }
    }

    private void patchOpenSnapshot(Axis axis, UUID periodId, Map<String, Object> owner, String changeReason, String client) {
        Map<String, Object> before = changeLog.loadRow(axis.table, periodId);
        Map<String, String> snap = resolveTargetSnap(axis, parseUuid(owner.get(axis.targetIdCol)));
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add(axis.ownerCodeCol + " = ?");
        args.add(owner.get(axis.ownerCodeCol));
        sets.add(axis.ownerNameCol + " = ?");
        args.add(owner.get(axis.ownerNameCol));
        sets.add(axis.targetIdCol + " = ?::uuid");
        args.add(owner.get(axis.targetIdCol));
        if (axis.targetCodeCol != null) {
            sets.add(axis.targetCodeCol + " = ?");
            args.add(snap.get("code"));
        }
        sets.add(axis.targetNameCol + " = ?");
        args.add(snap.get("name"));
        sets.add("change_reason = ?");
        args.add(changeReason);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, axis.table), sets, args);
        args.add(periodId);
        jdbc.update("UPDATE " + axis.table + " SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, axis.table, null), args.toArray());
        changeLog.recordUpdate(axis.table, periodId, before, changeLog.loadRow(axis.table, periodId), client);
    }

    private List<Map<String, Object>> findOpenPeriod(Axis axis, UUID ownerId) {
        return jdbc.queryForList(
                "SELECT * FROM " + axis.table + " WHERE " + axis.ownerIdCol
                        + " = ?::uuid AND effective_to IS NULL AND confirm_status = 'confirmed'"
                        + SoftDeleteSupport.notDeletedClause(jdbc, axis.table, null)
                        + " ORDER BY effective_from DESC LIMIT 1",
                ownerId);
    }

    private void assertNoConfirmedOverlap(Axis axis, UUID ownerId, Instant from, Instant to, UUID excludeId) {
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT id, effective_to FROM " + axis.table + " WHERE " + axis.ownerIdCol
                        + " = ?::uuid AND confirm_status = 'confirmed' ");
        args.add(ownerId);
        sql.append(SoftDeleteSupport.notDeletedClause(jdbc, axis.table, null));
        sql.append(" AND effective_from < ?::timestamptz AND ?::timestamptz < COALESCE(effective_to, 'infinity'::timestamptz) ");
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
                throw new BizException(400, "补录不可覆盖当前开放" + axis.label + "段，请使用「变更" + axis.label + "」");
            }
            throw new BizException(400, "补录区间与已确认" + axis.label + "历史重叠，请调整起止时间");
        }
    }

    private Map<String, Object> requireOwner(Axis axis, UUID ownerId) {
        var rows = jdbc.queryForList(
                "SELECT * FROM " + axis.ownerTable + " WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, axis.ownerTable, null), ownerId);
        if (rows.isEmpty()) {
            throw new BizException(404, "department".equals(axis.ownerTable) ? "科室不存在" : "仓库不存在");
        }
        return rows.get(0);
    }

    private void requireTarget(Axis axis, UUID ownerId, UUID targetId) {
        if (axis == Axis.DEPT_PARENT && ownerId.equals(targetId)) {
            throw new BizException(400, "上级科室不能是自身");
        }
        String extra = "sys_user".equals(axis.targetTable)
                ? " AND COALESCE(is_active, TRUE) = TRUE"
                : ("campus".equals(axis.targetTable) ? "" : " AND COALESCE(is_active, TRUE) = TRUE");
        Integer cnt = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + axis.targetTable + " WHERE id = ?::uuid" + extra
                        + SoftDeleteSupport.notDeletedClause(jdbc, axis.targetTable, null),
                Integer.class, targetId);
        if (cnt == null || cnt == 0) {
            throw new BizException(400, axis.label + "不存在或已停用");
        }
    }

    private Map<String, String> resolveTargetSnap(Axis axis, UUID targetId) {
        Map<String, String> snap = new LinkedHashMap<>();
        snap.put("code", null);
        snap.put("name", null);
        if (targetId == null) return snap;
        String sql = axis.targetLookupCodeCol == null
                ? "SELECT " + axis.targetLookupNameCol + " AS name FROM " + axis.targetTable + " WHERE id = ?::uuid"
                : "SELECT " + axis.targetLookupCodeCol + " AS code, " + axis.targetLookupNameCol
                + " AS name FROM " + axis.targetTable + " WHERE id = ?::uuid";
        var rows = jdbc.queryForList(sql, targetId);
        if (!rows.isEmpty()) {
            snap.put("code", str(rows.get(0).get("code")));
            snap.put("name", str(rows.get(0).get("name")));
        }
        return snap;
    }

    private Map<String, Object> loadPeriod(Axis axis, UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM " + axis.table + " WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, axis.table, null), id);
        if (rows.isEmpty()) throw new BizException(404, axis.label + "区间不存在");
        return rows.get(0);
    }

    private Map<String, Object> requirePeriodOfOwner(Axis axis, UUID ownerId, UUID periodId) {
        Map<String, Object> row = loadPeriod(axis, periodId);
        UUID owner = parseUuid(row.get(axis.ownerIdCol));
        if (owner == null || !owner.equals(ownerId)) {
            throw new BizException(404, axis.label + "区间不存在");
        }
        return row;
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

    static UUID parseUuid(Object v) {
        return UserDeptPeriodService.parseUuid(v);
    }

    static Instant parseInstant(Object v) {
        return UserDeptPeriodService.parseInstant(v);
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
