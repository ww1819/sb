package com.meis.saas.repair.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.doc.BizWordTemplateSupport;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.file.RepairHighDocArchiveService;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.result.Result;
import com.meis.saas.common.tenant.TenantContext;
import com.meis.saas.repair.support.RepairHighCompletenessSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * DEV-BATCH-01 / REP-HIGH-01：高额维修申请。
 */
@RestController
@RequestMapping("/api/repair/high-apply")
@RequiredArgsConstructor
public class RepairHighApplyController {
    private static final String TABLE = "repair_high_apply";
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final JdbcTemplate jdbc;
    private final RepairHighDocArchiveService archiveService;

    /** REP-UI-02：申请单号/设备编码/状态多选筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String device_id,
            @RequestParam(required = false) String apply_no,
            @RequestParam(required = false) String device_code) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "t"));
        List<Object> args = new ArrayList<>();
        FilterCsvSupport.appendStrIn(where, args, "t.status", status);
        if (device_id != null && !device_id.isBlank()) {
            where.append(" AND t.device_id = ?::uuid ");
            args.add(device_id.trim());
        }
        if (apply_no != null && !apply_no.isBlank()) {
            where.append(" AND t.apply_no ILIKE ? ");
            args.add("%" + apply_no.trim() + "%");
        }
        if (device_code != null && !device_code.isBlank()) {
            where.append(" AND t.device_code ILIKE ? ");
            args.add("%" + device_code.trim() + "%");
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (t.apply_no ILIKE ? OR t.device_code ILIKE ? OR t.device_name ILIKE ? OR t.wo_no ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        String from = " FROM repair_high_apply t ";
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        int offset = (query.getPage() - 1) * query.getSize();
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.getSize());
        pageArgs.add(offset);
        var rows = jdbc.queryForList(
                "SELECT t.* " + from + where
                        + " ORDER BY t.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return Result.ok(new PageResult<>(rows, total != null ? total : 0L, query.getPage(), query.getSize()));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(load(id));
    }

    /** REP-HIGH-03：材料齐套检查（预警级）。 */
    @GetMapping("/{id:" + UUID_PATH + "}/material-check")
    public Result<Map<String, Object>> materialCheck(@PathVariable UUID id) {
        return Result.ok(RepairHighCompletenessSupport.materialCheck(jdbc, load(id)));
    }

    /** REP-HIGH-03：成本回溯列表。 */
    @GetMapping("/cost-trace")
    public Result<PageResult<Map<String, Object>>> costTrace(
            PageQuery query,
            @RequestParam(required = false) String status) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "t"));
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            where.append(" AND t.status = ? ");
            args.add(status.trim());
        } else {
            where.append(" AND t.status = 'confirmed' ");
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (t.apply_no ILIKE ? OR t.device_code ILIKE ? OR t.device_name ILIKE ? OR t.plan_code ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        String from = " FROM repair_high_apply t ";
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        int offset = (query.getPage() - 1) * query.getSize();
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.getSize());
        pageArgs.add(offset);
        var rows = jdbc.queryForList(
                "SELECT t.* " + from + where
                        + " ORDER BY t.confirmed_at DESC NULLS LAST, t.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        List<Map<String, Object>> enriched = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            enriched.add(RepairHighCompletenessSupport.enrichCost(jdbc, row));
        }
        return Result.ok(new PageResult<>(enriched, total != null ? total : 0L, query.getPage(), query.getSize()));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "repair", description = "新增高额维修申请")
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        UUID id = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, row);
        fillDeviceSnapshot(row, body);
        fillWorkorderSnapshot(row, body);
        fillDeptSnapshot(row, body);
        String applyNo = str(body.get("apply_no"));
        if (applyNo == null || applyNo.isBlank()) applyNo = nextApplyNo();
        jdbc.update("""
                INSERT INTO repair_high_apply (
                  id, apply_no, device_id, device_code, device_name,
                  workorder_id, wo_no, estimated_amount, fault_scope, repair_goal,
                  economy_assess, purchase_method, sole_source_reason, status,
                  remark, campus_id, dept_id, dept_name,
                  created_by, created_by_name, is_deleted
                ) VALUES (
                  ?::uuid, ?, ?::uuid, ?, ?,
                  ?::uuid, ?, ?, ?, ?,
                  ?, ?, ?, 'draft',
                  ?, ?::uuid, ?::uuid, ?,
                  ?::uuid, ?, 0
                )
                """,
                id, applyNo, row.get("device_id"), row.get("device_code"), row.get("device_name"),
                row.get("workorder_id"), row.get("wo_no"),
                parseAmount(body.get("estimated_amount")),
                body.get("fault_scope"), body.get("repair_goal"),
                str(body.get("economy_assess")), str(body.get("purchase_method")),
                body.get("sole_source_reason"),
                body.get("remark"), row.get("campus_id"), row.get("dept_id"), row.get("dept_name"),
                row.get("created_by"), row.get("created_by_name"));
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "create_channel");
        return Result.ok(load(id));
    }

    @PutMapping("/{id:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "repair", description = "修改高额维修申请草稿")
    public Result<Map<String, Object>> update(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Map<String, Object> existing = load(id);
        assertDraft(existing);
        SoftDeleteSupport.stripClientUpdateFields(body);
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (body.containsKey("device_id") || body.containsKey("device_code") || body.containsKey("device_name")) {
            Map<String, Object> snap = new LinkedHashMap<>();
            fillDeviceSnapshot(snap, body);
            sets.add("device_id = ?::uuid");
            args.add(snap.get("device_id"));
            sets.add("device_code = ?");
            args.add(snap.get("device_code"));
            sets.add("device_name = ?");
            args.add(snap.get("device_name"));
        }
        if (body.containsKey("workorder_id") || body.containsKey("wo_no")) {
            Map<String, Object> snap = new LinkedHashMap<>();
            fillWorkorderSnapshot(snap, body);
            sets.add("workorder_id = ?::uuid");
            args.add(snap.get("workorder_id"));
            sets.add("wo_no = ?");
            args.add(snap.get("wo_no"));
        }
        if (body.containsKey("estimated_amount")) {
            sets.add("estimated_amount = ?");
            args.add(parseAmount(body.get("estimated_amount")));
        }
        if (body.containsKey("fault_scope")) {
            sets.add("fault_scope = ?");
            args.add(body.get("fault_scope"));
        }
        if (body.containsKey("repair_goal")) {
            sets.add("repair_goal = ?");
            args.add(body.get("repair_goal"));
        }
        if (body.containsKey("economy_assess")) {
            sets.add("economy_assess = ?");
            args.add(str(body.get("economy_assess")));
        }
        if (body.containsKey("purchase_method")) {
            sets.add("purchase_method = ?");
            args.add(str(body.get("purchase_method")));
        }
        if (body.containsKey("sole_source_reason")) {
            sets.add("sole_source_reason = ?");
            args.add(body.get("sole_source_reason"));
        }
        if (body.containsKey("remark")) {
            sets.add("remark = ?");
            args.add(body.get("remark"));
        }
        if (body.containsKey("campus_id") || body.containsKey("dept_id") || body.containsKey("dept_name")) {
            Map<String, Object> snap = new LinkedHashMap<>();
            fillDeptSnapshot(snap, body);
            sets.add("campus_id = ?::uuid");
            args.add(snap.get("campus_id"));
            sets.add("dept_id = ?::uuid");
            args.add(snap.get("dept_id"));
            sets.add("dept_name = ?");
            args.add(snap.get("dept_name"));
        }
        if (sets.isEmpty()) return Result.ok(existing);
        SoftDeleteSupport.appendUpdateChannelFromBody(jdbc, TABLE, sets, args, body);
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE repair_high_apply SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        return Result.ok(load(id));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/confirm")
    @Transactional
    @OperationLog(module = "repair", description = "确认高额维修申请")
    public Result<Map<String, Object>> confirm(@PathVariable UUID id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> existing = load(id);
        assertDraft(existing);
        UUID userId = currentUserUuid();
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("status = 'confirmed'");
        sets.add("confirmed_at = NOW()");
        sets.add("confirmed_by = ?::uuid");
        args.add(userId);
        sets.add("confirmed_by_name = ?");
        args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE repair_high_apply SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "confirm_channel", "update_channel");
        Map<String, Object> row = load(id);
        // REP-HIGH-02：确认后归档申请附件到设备履历（失败不阻断确认）
        try {
            archiveService.archiveApply(row, OpsClientChannel.of(body));
        } catch (Exception ignored) {
            // ignore
        }
        return Result.ok(row);
    }

    /** REP-HIGH-02：手动将申请/关联招采材料归档到设备档案。 */
    @PostMapping("/{id:" + UUID_PATH + "}/archive-to-device")
    @Transactional
    @OperationLog(module = "repair", description = "高额维修材料归档设备履历")
    public Result<Map<String, Object>> archiveToDevice(@PathVariable UUID id,
                                                       @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(archiveService.archiveByApplyId(id, OpsClientChannel.of(body)));
    }

    @DeleteMapping("/{id:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "repair", description = "删除高额维修申请草稿")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> existing = load(id);
        assertDraft(existing);
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(), OpsClientChannel.of(body));
        return Result.ok();
    }

    @GetMapping("/{id:" + UUID_PATH + "}/export-word")
    @OperationLog(module = "repair", description = "导出高额维修申请 Word")
    public ResponseEntity<byte[]> exportWord(@PathVariable UUID id) {
        Map<String, Object> row = load(id);
        List<Map.Entry<String, String>> fields = new ArrayList<>();
        fields.add(entry("申请单号", str(row.get("apply_no"))));
        fields.add(entry("设备编码", str(row.get("device_code"))));
        fields.add(entry("设备名称", str(row.get("device_name"))));
        fields.add(entry("工单号", str(row.get("wo_no"))));
        fields.add(entry("预估金额", str(row.get("estimated_amount"))));
        fields.add(entry("故障范围", str(row.get("fault_scope"))));
        fields.add(entry("维修目标", str(row.get("repair_goal"))));
        fields.add(entry("经济性评估", str(row.get("economy_assess"))));
        fields.add(entry("拟采购方式", str(row.get("purchase_method"))));
        fields.add(entry("单一来源说明", str(row.get("sole_source_reason"))));
        fields.add(entry("科室", str(row.get("dept_name"))));
        fields.add(entry("状态", str(row.get("status"))));
        fields.add(entry("备注", str(row.get("remark"))));
        fields.add(entry("采购计划单号", str(row.get("plan_code"))));
        byte[] bytes = BizWordTemplateSupport.exportOrFallback(jdbc, "repair_high_apply", "高额维修申请单", fields);
        String filename = "高额维修申请_" + Objects.toString(row.get("apply_no"), id.toString()) + ".docx";
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(bytes);
    }

    private void fillDeviceSnapshot(Map<String, Object> row, Map<String, Object> body) {
        UUID deviceId = parseUuid(body.get("device_id"));
        row.put("device_id", deviceId);
        if (deviceId != null) {
            var devices = jdbc.queryForList(
                    "SELECT device_code, device_name, campus_id, dept_id FROM medical_device WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                    deviceId);
            if (!devices.isEmpty()) {
                Map<String, Object> d = devices.get(0);
                row.put("device_code", firstNonBlank(str(body.get("device_code")), str(d.get("device_code"))));
                row.put("device_name", firstNonBlank(str(body.get("device_name")), str(d.get("device_name"))));
                if (!body.containsKey("campus_id") && row.get("campus_id") == null) {
                    row.put("campus_id", d.get("campus_id"));
                }
                if (!body.containsKey("dept_id") && row.get("dept_id") == null) {
                    row.put("dept_id", d.get("dept_id"));
                }
                return;
            }
        }
        row.put("device_code", str(body.get("device_code")));
        row.put("device_name", str(body.get("device_name")));
    }

    private void fillWorkorderSnapshot(Map<String, Object> row, Map<String, Object> body) {
        UUID woId = parseUuid(body.get("workorder_id"));
        row.put("workorder_id", woId);
        if (woId != null) {
            var wos = jdbc.queryForList(
                    "SELECT wo_no, device_id, device_code, device_name FROM repair_workorder WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "repair_workorder", null),
                    woId);
            if (!wos.isEmpty()) {
                Map<String, Object> w = wos.get(0);
                row.put("wo_no", firstNonBlank(str(body.get("wo_no")), str(w.get("wo_no"))));
                if (row.get("device_id") == null && w.get("device_id") != null) {
                    Map<String, Object> deviceBody = new LinkedHashMap<>();
                    deviceBody.put("device_id", w.get("device_id"));
                    fillDeviceSnapshot(row, deviceBody);
                }
                return;
            }
        }
        row.put("wo_no", str(body.get("wo_no")));
    }

    private void fillDeptSnapshot(Map<String, Object> row, Map<String, Object> body) {
        UUID campusId = parseUuid(body.get("campus_id"));
        UUID deptId = parseUuid(body.get("dept_id"));
        if (campusId != null) row.put("campus_id", campusId);
        else if (!row.containsKey("campus_id")) row.put("campus_id", null);
        row.put("dept_id", deptId != null ? deptId : row.get("dept_id"));
        if (deptId != null && (body.get("dept_name") == null || String.valueOf(body.get("dept_name")).isBlank())) {
            var depts = jdbc.queryForList(
                    "SELECT dept_name FROM department WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "department", null),
                    deptId);
            row.put("dept_name", depts.isEmpty() ? null : depts.get(0).get("dept_name"));
        } else if (body.containsKey("dept_name")) {
            row.put("dept_name", str(body.get("dept_name")));
        } else if (!row.containsKey("dept_name")) {
            row.put("dept_name", null);
        }
    }

    private String nextApplyNo() {
        String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String prefix = "RH-" + day;
        Integer maxSeq = jdbc.queryForObject("""
                SELECT MAX(CAST(RIGHT(apply_no, 4) AS INTEGER))
                FROM repair_high_apply
                WHERE apply_no LIKE ? AND LENGTH(apply_no) = ?
                """, Integer.class, prefix + "%", prefix.length() + 4);
        int next = (maxSeq == null ? 0 : maxSeq) + 1;
        if (next > 9999) throw new BizException(400, "当日申请单号已用尽");
        return prefix + String.format("%04d", next);
    }

    private static void assertDraft(Map<String, Object> row) {
        if (!"draft".equals(String.valueOf(row.get("status")))) {
            throw new BizException(400, "仅草稿可修改或删除");
        }
    }

    private Map<String, Object> load(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM repair_high_apply WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "高额维修申请不存在");
        return rows.get(0);
    }

    private static Map.Entry<String, String> entry(String k, String v) {
        return Map.entry(k, v == null ? "" : v);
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

    private static BigDecimal parseAmount(Object v) {
        if (v == null || String.valueOf(v).isBlank()) return null;
        try {
            return new BigDecimal(String.valueOf(v).trim());
        } catch (Exception e) {
            throw new BizException(400, "预估金额格式无效");
        }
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

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b;
    }
}
