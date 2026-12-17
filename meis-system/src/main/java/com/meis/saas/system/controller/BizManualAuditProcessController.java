package com.meis.saas.system.controller;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.tenant.TenantContext;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * DEV-BATCH-01 / PLT-APPLY-02：申请单手工审核进程（确认后锁定）。
 * PLT-BIZ-EVENT-01 P1：确认/中止/取代同事务双写 L2 Doc 事件。
 */
@RestController
@RequestMapping("/api/system/biz-manual-audit")
@RequiredArgsConstructor
public class BizManualAuditProcessController {
    private static final String TABLE = "biz_manual_audit_process";

    private final JdbcTemplate jdbc;
    private final DocChangeLogService docChangeLog;

    @GetMapping
    public Result<List<Map<String, Object>>> list(
            @RequestParam String entity_type,
            @RequestParam String entity_id,
            @RequestParam(required = false) String acceptance_device_id,
            @RequestParam(required = false, defaultValue = "false") boolean header_only) {
        UUID entityId = requireUuid(entity_id, "entity_id");
        String type = requireText(entity_type, "entity_type");
        UUID deviceId = parseUuid(acceptance_device_id);
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM biz_manual_audit_process
                WHERE entity_type = ? AND entity_id = ?::uuid
                """);
        sql.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null));
        List<Object> args = new ArrayList<>();
        args.add(type);
        args.add(entityId);
        if (deviceId != null) {
            sql.append(" AND acceptance_device_id = ?::uuid ");
            args.add(deviceId);
        } else if (header_only) {
            sql.append(" AND acceptance_device_id IS NULL ");
        }
        sql.append(" ORDER BY signed_at ASC NULLS LAST, created_at ASC NULLS LAST, id");
        return Result.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "system", description = "新增手工审核进程")
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        String entityType = requireText(body.get("entity_type"), "entity_type");
        UUID entityId = requireUuid(body.get("entity_id"), "entity_id");
        assertParentWritable(entityType, entityId);
        UUID id = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, row);
        Instant signedAt = parseInstant(body.get("signed_at"));
        UUID auditorId = parseUuid(body.get("auditor_id"));
        String auditorName = str(body.get("auditor_name"));
        if (auditorId == null) {
            throw new BizException(400, "请选择审核人");
        }
        if (auditorName == null || auditorName.isBlank()) {
            auditorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, auditorId);
        }
        if (auditorName == null || auditorName.isBlank()) {
            throw new BizException(400, "审核人姓名无效");
        }
        String auditResult = normalizeAuditResult(body.get("audit_result"));
        if ("rejected".equals(auditResult) && blank(body.get("opinion"))) {
            throw new BizException(400, "结果为不通过时须填写意见");
        }
        UUID acceptanceDeviceId = parseUuid(body.get("acceptance_device_id"));
        if (acceptanceDeviceId != null) {
            if (!"purchase_acceptance".equals(entityType)) {
                throw new BizException(400, "明细进程仅能挂在验收单");
            }
            var dev = jdbc.queryForList("""
                    SELECT 1 FROM purchase_acceptance_device
                    WHERE id = ?::uuid AND acceptance_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", null),
                    acceptanceDeviceId, entityId);
            if (dev.isEmpty()) throw new BizException(400, "验收明细不存在或不属于本验收单");
        }
        jdbc.update("""
                INSERT INTO biz_manual_audit_process (
                  id, entity_type, entity_id, biz_no, audit_level, auditor_id, auditor_name,
                  signed_at, opinion, signature_file_url, audit_result, confirm_status,
                  acceptance_device_id,
                  created_by, created_by_name, is_deleted
                ) VALUES (
                  ?::uuid, ?, ?::uuid, ?, ?, ?::uuid, ?,
                  ?::timestamptz, ?, ?, ?, 'draft',
                  ?::uuid,
                  ?::uuid, ?, 0
                )
                """,
                id, entityType, entityId, str(body.get("biz_no")),
                str(body.get("audit_level")), auditorId, auditorName,
                signedAt == null ? null : Timestamp.from(signedAt),
                body.get("opinion"), str(body.get("signature_file_url")), auditResult,
                acceptanceDeviceId,
                row.get("created_by"), row.get("created_by_name"));
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "create_channel");
        markPurchasePlanInReview(entityType, entityId);
        return Result.ok(load(id));
    }

    @PutMapping("/{id}")
    @Transactional
    @OperationLog(module = "system", description = "修改手工审核进程草稿")
    public Result<Map<String, Object>> update(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Map<String, Object> existing = load(id);
        assertDraft(existing);
        assertParentWritable(String.valueOf(existing.get("entity_type")), parseUuid(existing.get("entity_id")));
        SoftDeleteSupport.stripClientUpdateFields(body);
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (body.containsKey("biz_no")) {
            sets.add("biz_no = ?");
            args.add(str(body.get("biz_no")));
        }
        if (body.containsKey("audit_level")) {
            sets.add("audit_level = ?");
            args.add(str(body.get("audit_level")));
        }
        if (body.containsKey("auditor_id")) {
            UUID auditorId = parseUuid(body.get("auditor_id"));
            if (auditorId == null) throw new BizException(400, "请选择审核人");
            sets.add("auditor_id = ?::uuid");
            args.add(auditorId);
            String name = str(body.get("auditor_name"));
            if (name == null || name.isBlank()) {
                name = SoftDeleteSupport.resolveUserDisplayName(jdbc, auditorId);
            }
            sets.add("auditor_name = ?");
            args.add(name);
        } else if (body.containsKey("auditor_name")) {
            sets.add("auditor_name = ?");
            args.add(str(body.get("auditor_name")));
        }
        if (body.containsKey("signed_at")) {
            Instant signedAt = parseInstant(body.get("signed_at"));
            sets.add("signed_at = ?::timestamptz");
            args.add(signedAt == null ? null : Timestamp.from(signedAt));
        }
        if (body.containsKey("opinion")) {
            sets.add("opinion = ?");
            args.add(body.get("opinion"));
        }
        if (body.containsKey("signature_file_url")) {
            sets.add("signature_file_url = ?");
            args.add(str(body.get("signature_file_url")));
        }
        if (body.containsKey("audit_result")) {
            String auditResult = normalizeAuditResult(body.get("audit_result"));
            sets.add("audit_result = ?");
            args.add(auditResult);
        }
        if (sets.isEmpty()) return Result.ok(existing);
        String nextResult = body.containsKey("audit_result")
                ? normalizeAuditResult(body.get("audit_result"))
                : String.valueOf(existing.getOrDefault("audit_result", "passed"));
        Object nextOpinion = body.containsKey("opinion") ? body.get("opinion") : existing.get("opinion");
        if ("rejected".equals(nextResult) && blank(nextOpinion)) {
            throw new BizException(400, "结果为不通过时须填写意见");
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE biz_manual_audit_process SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "update_channel");
        return Result.ok(load(id));
    }

    @PostMapping("/{id}/confirm")
    @Transactional
    @OperationLog(module = "system", description = "确认手工审核进程")
    public Result<Map<String, Object>> confirm(@PathVariable UUID id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> existing = load(id);
        assertDraft(existing);
        assertParentWritable(String.valueOf(existing.get("entity_type")), parseUuid(existing.get("entity_id")));
        String auditResult = normalizeAuditResult(existing.get("audit_result"));
        if ("rejected".equals(auditResult) && blank(existing.get("opinion"))) {
            throw new BizException(400, "结果为不通过时须填写意见后再确认");
        }
        UUID userId = currentUserUuid();
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("confirm_status = 'confirmed'");
        sets.add("confirmed_at = NOW()");
        sets.add("confirmed_by = ?::uuid");
        args.add(userId);
        sets.add("confirmed_by_name = ?");
        args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE biz_manual_audit_process SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "confirm_channel", "update_channel");
        writeDocEvent(existing, id, "manual_audit_confirm",
                OpsClientChannel.of(body),
                buildAuditRemark(existing, "确认会签"));
        return Result.ok(load(id));
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "system", description = "删除手工审核进程草稿")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> existing = load(id);
        assertDraft(existing);
        assertParentWritable(String.valueOf(existing.get("entity_type")), parseUuid(existing.get("entity_id")));
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(), OpsClientChannel.of(body));
        return Result.ok();
    }

    /**
     * PUR-PROC-ABORT-01：中止进程（草稿或已确认均可）。
     * body.mode = aborted（默认，人工中止）| superseded（驳回重提消解）。
     */
    @PostMapping("/{id}/abort")
    @Transactional
    @OperationLog(module = "system", description = "中止手工审核进程")
    public Result<Map<String, Object>> abort(@PathVariable UUID id,
                                             @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> existing = load(id);
        String st = String.valueOf(existing.get("confirm_status"));
        if ("aborted".equals(st) || "superseded".equals(st)) {
            return Result.ok(existing);
        }
        if (!"draft".equals(st) && !"confirmed".equals(st)) {
            throw new BizException(400, "当前进程状态不可中止");
        }
        assertParentWritable(String.valueOf(existing.get("entity_type")), parseUuid(existing.get("entity_id")));
        String mode = body != null && body.get("mode") != null
                ? String.valueOf(body.get("mode")).trim() : "aborted";
        if (!"aborted".equals(mode) && !"superseded".equals(mode)) {
            throw new BizException(400, "中止模式无效（aborted/superseded）");
        }
        String reason = body != null ? str(body.get("reason") != null ? body.get("reason") : body.get("abort_reason")) : null;
        if ("aborted".equals(mode) && (reason == null || reason.isBlank())) {
            throw new BizException(400, "中止须填写原因");
        }
        if (reason == null || reason.isBlank()) {
            reason = "superseded".equals(mode) ? "驳回重提后被取代" : null;
        }
        UUID userId = currentUserUuid();
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("confirm_status = ?");
        args.add(mode);
        sets.add("abort_reason = ?");
        args.add(reason);
        sets.add("aborted_at = NOW()");
        if (userId != null) {
            sets.add("aborted_by = ?::uuid");
            args.add(userId);
            sets.add("aborted_by_name = ?");
            args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE biz_manual_audit_process SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "update_channel");
        String eventType = "superseded".equals(mode) ? "manual_audit_supersede" : "manual_audit_abort";
        String remarkPrefix = "superseded".equals(mode) ? "会签进程被取代" : "中止会签";
        writeDocEvent(existing, id, eventType,
                OpsClientChannel.of(body),
                reason == null || reason.isBlank()
                        ? buildAuditRemark(existing, remarkPrefix)
                        : buildAuditRemark(existing, remarkPrefix) + " · " + reason);
        return Result.ok(load(id));
    }

    /** PLT-BIZ-EVENT-01：L3 确认/中止同事务写 L2；entity_id=进程行。 */
    private void writeDocEvent(Map<String, Object> processRow, UUID processId,
                               String eventType, String client, String remark) {
        String entityType = str(processRow.get("entity_type"));
        UUID docId = parseUuid(processRow.get("entity_id"));
        if (entityType == null || docId == null) return;
        String module;
        String docType = entityType;
        String docNo = str(processRow.get("biz_no"));
        switch (entityType) {
            case "purchase_plan" -> {
                module = "purchase";
                if (docNo == null || docNo.isBlank()) {
                    var rows = jdbc.queryForList(
                            "SELECT plan_code FROM purchase_plan WHERE id = ?::uuid"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                            docId);
                    if (!rows.isEmpty()) docNo = str(rows.get(0).get("plan_code"));
                }
            }
            case "purchase_acceptance" -> {
                module = "purchase";
                if (docNo == null || docNo.isBlank()) {
                    var rows = jdbc.queryForList(
                            "SELECT acceptance_no FROM purchase_acceptance WHERE id = ?::uuid"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null),
                            docId);
                    if (!rows.isEmpty()) docNo = str(rows.get(0).get("acceptance_no"));
                }
            }
            case "repair_high_apply" -> {
                module = "repair";
                if (docNo == null || docNo.isBlank()) {
                    var rows = jdbc.queryForList(
                            "SELECT apply_no FROM repair_high_apply WHERE id = ?::uuid"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, "repair_high_apply", null),
                            docId);
                    if (!rows.isEmpty()) docNo = str(rows.get(0).get("apply_no"));
                }
            }
            default -> {
                module = "biz";
            }
        }
        docChangeLog.eventRef(module, docType, docId, docNo, eventType,
                TABLE, processId, client, remark);
    }

    private static String buildAuditRemark(Map<String, Object> row, String prefix) {
        String level = str(row.get("audit_level"));
        String result = str(row.get("audit_result"));
        String auditor = str(row.get("auditor_name"));
        StringBuilder sb = new StringBuilder(prefix == null ? "" : prefix);
        if (auditor != null) sb.append(sb.isEmpty() ? "" : " · ").append(auditor);
        if (level != null) sb.append(sb.isEmpty() ? "" : " · ").append("级别：").append(level);
        if (result != null) {
            sb.append(sb.isEmpty() ? "" : " · ").append("结果：").append(auditResultLabel(result));
        }
        return sb.toString();
    }

    /** 历程备注禁裸码（PLT-STATUS-CN-01）。 */
    static String auditResultLabel(String result) {
        return switch (result == null ? "" : result) {
            case "passed" -> "通过";
            case "rejected" -> "不通过";
            case "record_only" -> "仅记录";
            default -> result == null || result.isBlank() ? "" : result;
        };
    }

    private static void assertDraft(Map<String, Object> row) {
        if (!"draft".equals(String.valueOf(row.get("confirm_status")))) {
            throw new BizException(400, "已确认的审核进程不可改删");
        }
    }

    /** 有效进程：非中止、非被取代 */
    public static String activeProcessClause(String alias) {
        String a = alias == null || alias.isBlank() ? "" : alias + ".";
        return " AND COALESCE(" + a + "confirm_status, 'draft') NOT IN ('aborted', 'superseded') ";
    }

    /** 申请单已确认固化 / 高额申请已确认后，禁止再改手工会签进程 */
    private void assertParentWritable(String entityType, UUID entityId) {
        if (entityId == null || entityType == null || entityType.isBlank()) return;
        if ("purchase_plan".equals(entityType)) {
            var rows = jdbc.queryForList(
                    "SELECT apply_confirm_status, void_status, approval_status, accept_status FROM purchase_plan WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                    entityId);
            if (!rows.isEmpty()) {
                if ("voided".equals(String.valueOf(rows.get(0).get("void_status")))) {
                    throw new BizException(400, "申请单已作废，不可再改审核进程");
                }
                if ("confirmed".equals(String.valueOf(rows.get(0).get("apply_confirm_status")))) {
                    throw new BizException(400, "申请单已确认，不可再改审核进程");
                }
                if ("approved".equals(String.valueOf(rows.get(0).get("approval_status")))) {
                    throw new BizException(400, "申请单已审核完成，不可再改审核进程");
                }
                if (!"accepted".equals(String.valueOf(rows.get(0).get("accept_status")))) {
                    throw new BizException(400, "请先受理");
                }
            }
            return;
        }
        if ("repair_high_apply".equals(entityType)) {
            var rows = jdbc.queryForList(
                    "SELECT status FROM repair_high_apply WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "repair_high_apply", null),
                    entityId);
            if (!rows.isEmpty() && "confirmed".equals(String.valueOf(rows.get(0).get("status")))) {
                throw new BizException(400, "申请单已确认，不可再改审核进程");
            }
        }
        if ("purchase_acceptance".equals(entityType)) {
            var rows = jdbc.queryForList(
                    "SELECT approval_status FROM purchase_acceptance WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null),
                    entityId);
            if (!rows.isEmpty() && "approved".equals(String.valueOf(rows.get(0).get("approval_status")))) {
                throw new BizException(400, "验收单已审核，不可再改审核进程");
            }
        }
    }

    private Map<String, Object> load(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM biz_manual_audit_process WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "审核进程不存在");
        return rows.get(0);
    }

    private static UUID currentUserUuid() {
        String uid = TenantContext.getUserId();
        if (uid == null || uid.isBlank()) return null;
        try {
            return UUID.fromString(uid);
        } catch (Exception e) {
            return null;
        }
    }

    private static Instant parseInstant(Object v) {
        if (v == null || String.valueOf(v).isBlank()) return null;
        if (v instanceof Instant i) return i;
        if (v instanceof Timestamp ts) return ts.toInstant();
        if (v instanceof java.util.Date d) return d.toInstant();
        if (v instanceof OffsetDateTime odt) return odt.toInstant();
        String s = String.valueOf(v).trim();
        try {
            return Instant.parse(s);
        } catch (Exception ignored) {
        }
        try {
            return OffsetDateTime.parse(s).toInstant();
        } catch (Exception ignored) {
        }
        try {
            return Timestamp.valueOf(s.replace('T', ' ').substring(0, Math.min(s.length(), 19))).toInstant();
        } catch (Exception e) {
            throw new BizException(400, "签字时间格式无效");
        }
    }

    private static String requireText(Object raw, String label) {
        String s = str(raw);
        if (s == null || s.isBlank()) throw new BizException(400, "缺少 " + label);
        return s.trim();
    }

    private static UUID requireUuid(Object raw, String label) {
        UUID id = parseUuid(raw);
        if (id == null) throw new BizException(400, label + " 无效");
        return id;
    }

    private static UUID parseUuid(Object raw) {
        if (raw == null) return null;
        if (raw instanceof UUID u) return u;
        String s = String.valueOf(raw).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        try {
            return UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }

    private static String str(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }

    private static boolean blank(Object v) {
        return str(v) == null;
    }

    /** PUR-APPLY-REJECT-01：进程结果 passed|rejected|record_only，缺省 passed 兼容旧数据 */
    private static String normalizeAuditResult(Object raw) {
        String s = str(raw);
        if (s == null) return "passed";
        if ("passed".equals(s) || "rejected".equals(s) || "record_only".equals(s)) return s;
        throw new BizException(400, "审核结果无效（通过/不通过/仅记录）");
    }

    /** 首次添加进程时，头表 draft → in_review（手工会签口径） */
    private void markPurchasePlanInReview(String entityType, UUID entityId) {
        if (!"purchase_plan".equals(entityType) || entityId == null) return;
        jdbc.update("""
                UPDATE purchase_plan SET approval_status = 'in_review', updated_at = NOW()
                WHERE id = ?::uuid AND COALESCE(approval_status, 'draft') IN ('draft', 'pending')
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), entityId);
    }
}
