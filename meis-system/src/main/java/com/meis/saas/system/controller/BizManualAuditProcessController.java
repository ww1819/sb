package com.meis.saas.system.controller;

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
 */
@RestController
@RequestMapping("/api/system/biz-manual-audit")
@RequiredArgsConstructor
public class BizManualAuditProcessController {
    private static final String TABLE = "biz_manual_audit_process";

    private final JdbcTemplate jdbc;

    @GetMapping
    public Result<List<Map<String, Object>>> list(
            @RequestParam String entity_type,
            @RequestParam String entity_id) {
        UUID entityId = requireUuid(entity_id, "entity_id");
        String type = requireText(entity_type, "entity_type");
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT * FROM biz_manual_audit_process
                WHERE entity_type = ? AND entity_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null)
                + " ORDER BY signed_at ASC NULLS LAST, created_at ASC NULLS LAST, id",
                type, entityId);
        return Result.ok(rows);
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
        jdbc.update("""
                INSERT INTO biz_manual_audit_process (
                  id, entity_type, entity_id, biz_no, audit_level, auditor_id, auditor_name,
                  signed_at, opinion, signature_file_url, confirm_status,
                  created_by, created_by_name, is_deleted
                ) VALUES (
                  ?::uuid, ?, ?::uuid, ?, ?, ?::uuid, ?,
                  ?::timestamptz, ?, ?, 'draft',
                  ?::uuid, ?, 0
                )
                """,
                id, entityType, entityId, str(body.get("biz_no")),
                str(body.get("audit_level")), auditorId, auditorName,
                signedAt == null ? null : Timestamp.from(signedAt),
                body.get("opinion"), str(body.get("signature_file_url")),
                row.get("created_by"), row.get("created_by_name"));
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
        if (sets.isEmpty()) return Result.ok(existing);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE biz_manual_audit_process SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        return Result.ok(load(id));
    }

    @PostMapping("/{id}/confirm")
    @Transactional
    @OperationLog(module = "system", description = "确认手工审核进程")
    public Result<Map<String, Object>> confirm(@PathVariable UUID id) {
        Map<String, Object> existing = load(id);
        assertDraft(existing);
        assertParentWritable(String.valueOf(existing.get("entity_type")), parseUuid(existing.get("entity_id")));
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

    private static void assertDraft(Map<String, Object> row) {
        if (!"draft".equals(String.valueOf(row.get("confirm_status")))) {
            throw new BizException(400, "已确认的审核进程不可改删");
        }
    }

    /** 申请单已确认固化 / 高额申请已确认后，禁止再改手工会签进程 */
    private void assertParentWritable(String entityType, UUID entityId) {
        if (entityId == null || entityType == null || entityType.isBlank()) return;
        if ("purchase_plan".equals(entityType)) {
            var rows = jdbc.queryForList(
                    "SELECT apply_confirm_status, void_status FROM purchase_plan WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                    entityId);
            if (!rows.isEmpty()) {
                if ("voided".equals(String.valueOf(rows.get(0).get("void_status")))) {
                    throw new BizException(400, "申请单已作废，不可再改审核进程");
                }
                if ("confirmed".equals(String.valueOf(rows.get(0).get("apply_confirm_status")))) {
                    throw new BizException(400, "申请单已确认，不可再改审核进程");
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
}
