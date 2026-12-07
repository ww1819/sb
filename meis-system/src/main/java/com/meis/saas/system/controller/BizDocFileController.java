package com.meis.saas.system.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * DEV-BATCH-01 / PLT-APPLY：通用业务附件（上传/预览旋转）。
 */
@RestController
@RequestMapping("/api/system/biz-doc-file")
@RequiredArgsConstructor
public class BizDocFileController {
    private static final String TABLE = "biz_doc_file";
    private static final Set<Integer> ROTATE_ANGLES = Set.of(0, 90, 180, 270);

    private final JdbcTemplate jdbc;

    @GetMapping
    public Result<List<Map<String, Object>>> list(
            @RequestParam String entity_type,
            @RequestParam String entity_id) {
        UUID entityId = requireUuid(entity_id, "entity_id");
        String type = requireText(entity_type, "entity_type");
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT * FROM biz_doc_file
                WHERE entity_type = ? AND entity_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null)
                + " ORDER BY sort_order ASC NULLS LAST, created_at DESC NULLS LAST, id",
                type, entityId);
        return Result.ok(rows);
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "system", description = "新增业务附件")
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        String entityType = requireText(body.get("entity_type"), "entity_type");
        UUID entityId = requireUuid(body.get("entity_id"), "entity_id");
        assertParentWritable(entityType, entityId);
        String fileUrl = requireText(body.get("file_url"), "file_url");
        UUID id = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, row);
        int sortOrder = body.containsKey("sort_order")
                ? parseInt(body.get("sort_order"), 0)
                : nextSortOrder(entityType, entityId);
        jdbc.update("""
                INSERT INTO biz_doc_file (
                  id, entity_type, entity_id, biz_no, title,
                  file_url, file_name, content_type, file_size,
                  rotate_angle, sort_order, remark,
                  created_by, created_by_name, is_deleted
                ) VALUES (
                  ?::uuid, ?, ?::uuid, ?, ?,
                  ?, ?, ?, ?,
                  ?, ?, ?,
                  ?::uuid, ?, 0
                )
                """,
                id, entityType, entityId, str(body.get("biz_no")), str(body.get("title")),
                fileUrl, str(body.get("file_name")), str(body.get("content_type")),
                parseLong(body.get("file_size")),
                normalizeRotate(body.get("rotate_angle")), sortOrder, body.get("remark"),
                row.get("created_by"), row.get("created_by_name"));
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "create_channel");
        return Result.ok(load(id));
    }

    @PutMapping("/{id}")
    @Transactional
    @OperationLog(module = "system", description = "修改业务附件")
    public Result<Map<String, Object>> update(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Map<String, Object> existing = load(id);
        assertParentWritable(String.valueOf(existing.get("entity_type")), parseUuid(existing.get("entity_id")));
        SoftDeleteSupport.stripClientUpdateFields(body);
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        putIfPresent(body, "biz_no", sets, args, false);
        putIfPresent(body, "title", sets, args, false);
        if (body.containsKey("file_url")) {
            String fileUrl = requireText(body.get("file_url"), "file_url");
            sets.add("file_url = ?");
            args.add(fileUrl);
        }
        putIfPresent(body, "file_name", sets, args, false);
        putIfPresent(body, "content_type", sets, args, false);
        if (body.containsKey("file_size")) {
            sets.add("file_size = ?");
            args.add(parseLong(body.get("file_size")));
        }
        if (body.containsKey("rotate_angle")) {
            sets.add("rotate_angle = ?");
            args.add(normalizeRotate(body.get("rotate_angle")));
        }
        if (body.containsKey("sort_order")) {
            sets.add("sort_order = ?");
            args.add(parseInt(body.get("sort_order"), 0));
        }
        if (body.containsKey("remark")) {
            sets.add("remark = ?");
            args.add(body.get("remark"));
        }
        if (sets.isEmpty()) return Result.ok(load(id));
        SoftDeleteSupport.appendUpdateChannelFromBody(jdbc, TABLE, sets, args, body);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE biz_doc_file SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        return Result.ok(load(id));
    }

    @PostMapping("/{id}/rotate")
    @Transactional
    @OperationLog(module = "system", description = "旋转业务附件预览角")
    public Result<Map<String, Object>> rotate(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> before = load(id);
        assertParentWritable(String.valueOf(before.get("entity_type")), parseUuid(before.get("entity_id")));
        int next;
        if (body != null && body.containsKey("rotate_angle")) {
            next = normalizeRotate(body.get("rotate_angle"));
        } else {
            int cur = before.get("rotate_angle") instanceof Number n ? n.intValue() : 0;
            next = (cur + 90) % 360;
        }
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("rotate_angle = ?");
        args.add(next);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE biz_doc_file SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        return Result.ok(load(id));
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "system", description = "删除业务附件")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> existing = load(id);
        assertParentWritable(String.valueOf(existing.get("entity_type")), parseUuid(existing.get("entity_id")));
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(), OpsClientChannel.of(body));
        return Result.ok();
    }

    private void assertParentWritable(String entityType, UUID entityId) {
        if (entityId == null || entityType == null || entityType.isBlank()) return;
        if ("purchase_plan".equals(entityType)) {
            var rows = jdbc.queryForList(
                    "SELECT apply_confirm_status FROM purchase_plan WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                    entityId);
            if (!rows.isEmpty() && "confirmed".equals(String.valueOf(rows.get(0).get("apply_confirm_status")))) {
                throw new BizException(400, "申请单已确认，不可再改附件");
            }
            return;
        }
        if ("purchase_plan_item".equals(entityType)) {
            var rows = jdbc.queryForList("""
                    SELECT p.apply_confirm_status
                    FROM purchase_plan_item i
                    JOIN purchase_plan p ON p.id = i.plan_id
                    WHERE i.id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"),
                    entityId);
            if (rows.isEmpty()) {
                throw new BizException(404, "明细不存在或未保存，请先保存申请单后再上传证照");
            }
            if ("confirmed".equals(String.valueOf(rows.get(0).get("apply_confirm_status")))) {
                throw new BizException(400, "申请单已确认，不可再改附件");
            }
            return;
        }
        if ("repair_high_apply".equals(entityType)) {
            var rows = jdbc.queryForList(
                    "SELECT status FROM repair_high_apply WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "repair_high_apply", null),
                    entityId);
            if (!rows.isEmpty() && "confirmed".equals(String.valueOf(rows.get(0).get("status")))) {
                throw new BizException(400, "申请单已确认，不可再改附件");
            }
        }
    }

    private int nextSortOrder(String entityType, UUID entityId) {
        Integer max = jdbc.queryForObject("""
                SELECT COALESCE(MAX(sort_order), -1) FROM biz_doc_file
                WHERE entity_type = ? AND entity_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                Integer.class, entityType, entityId);
        return (max == null ? -1 : max) + 1;
    }

    private Map<String, Object> load(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM biz_doc_file WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "业务附件不存在");
        return rows.get(0);
    }

    private static void putIfPresent(Map<String, Object> body, String key,
                                     List<String> sets, List<Object> args, boolean uuid) {
        if (!body.containsKey(key)) return;
        sets.add(key + (uuid ? " = ?::uuid" : " = ?"));
        args.add(str(body.get(key)));
    }

    private static int normalizeRotate(Object raw) {
        if (raw == null) return 0;
        int v;
        if (raw instanceof Number n) v = n.intValue();
        else {
            try {
                v = Integer.parseInt(String.valueOf(raw).trim());
            } catch (NumberFormatException e) {
                throw new BizException(400, "旋转角无效");
            }
        }
        v = ((v % 360) + 360) % 360;
        if (!ROTATE_ANGLES.contains(v)) throw new BizException(400, "旋转角仅支持 0/90/180/270");
        return v;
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

    private static int parseInt(Object raw, int def) {
        if (raw == null || String.valueOf(raw).isBlank()) return def;
        if (raw instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static Long parseLong(Object raw) {
        if (raw == null || String.valueOf(raw).isBlank()) return null;
        if (raw instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
