package com.meis.saas.asset.controller;

import com.meis.saas.common.asset.DeviceStatusPeriodService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.DetailLineUpsertSupport;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import com.meis.saas.common.tenant.TenantContext;
import com.meis.saas.common.workflow.ApprovalInstanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/asset/scrap")
@RequiredArgsConstructor
public class DeviceScrapController {
    private final JdbcTemplate jdbc;
    private final ApprovalInstanceService approvalService;
    private final DeviceStatusPeriodService statusPeriodService;

    /** WH-UI-32：报废申请列表筛选（单号/科室/编码/申请日期） */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String approval_status,
            @RequestParam(required = false) String scrap_type,
            @RequestParam(required = false) String scrap_no,
            @RequestParam(required = false) String device_code,
            @RequestParam(required = false) String device_name,
            @RequestParam(required = false) String dept_id,
            @RequestParam(required = false) String application_dateFrom,
            @RequestParam(required = false) String application_dateTo) {
        FilterWhere fw = buildFilter(query, null, status, approval_status, scrap_type, scrap_no, device_code,
                device_name, dept_id, application_dateFrom, application_dateTo);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM device_scrap" + fw.where, Long.class, fw.args.toArray());
        List<Object> pageArgs = new ArrayList<>(fw.args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList(
                "SELECT * FROM device_scrap" + fw.where + " ORDER BY created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        enrichScrapListRows(rows);
        com.meis.saas.common.persistence.ListAuditSupport.enrichAll(rows);
        return Result.ok(PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize()));
    }

    /** AST-UI-32：报废汇总按使用科室聚合台数与账面原值（头表科室 + 明细原值合计） */
    @GetMapping("/dept-summary/page")
    public Result<PageResult<Map<String, Object>>> deptSummaryPage(PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String approval_status,
            @RequestParam(required = false) String scrap_type,
            @RequestParam(required = false) String scrap_no,
            @RequestParam(required = false) String device_code,
            @RequestParam(required = false) String device_name,
            @RequestParam(required = false) String dept_id,
            @RequestParam(required = false) String application_dateFrom,
            @RequestParam(required = false) String application_dateTo) {
        FilterWhere fw = buildFilter(query, "s", status, approval_status, scrap_type, scrap_no, device_code,
                device_name, dept_id, application_dateFrom, application_dateTo);
        String itemNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap_item", "i");
        // 台数=明细设备数；无明细时回落头表首台（与 WH-UI-35 / dispose 口径一致）
        String deviceCntExpr = "CASE WHEN (SELECT COUNT(*) FROM device_scrap_item i"
                + " WHERE i.scrap_id = s.id" + itemNotDel + ") > 0"
                + " THEN (SELECT COUNT(*) FROM device_scrap_item i"
                + " WHERE i.scrap_id = s.id" + itemNotDel + ")"
                + " WHEN s.device_id IS NOT NULL THEN 1 ELSE 0 END";
        String from = " FROM device_scrap s LEFT JOIN department dept ON dept.id = s.dept_id ";
        String groupSql = "SELECT s.dept_id " + from + fw.where + " GROUP BY s.dept_id ";
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + groupSql + ") t", Long.class, fw.args.toArray());
        List<Object> pageArgs = new ArrayList<>(fw.args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        String select = "SELECT COALESCE(s.dept_id::text, '__none__') AS id,"
                + " s.dept_id,"
                + " COALESCE(MAX(dept.dept_code), '') AS dept_code,"
                + " COALESCE(MAX(dept.dept_name), MAX(s.dept_name), '未分配科室') AS dept_name,"
                + " COALESCE(SUM(" + deviceCntExpr + "), 0)::bigint AS scrap_count,"
                + " COALESCE(SUM(s.original_value), 0) AS total_original_value";
        List<Map<String, Object>> rows = jdbc.queryForList(
                select + from + fw.where
                        + " GROUP BY s.dept_id "
                        + " ORDER BY MAX(dept.dept_code) NULLS LAST, MAX(dept.dept_name) NULLS LAST "
                        + " LIMIT ? OFFSET ?",
                pageArgs.toArray());
        Map<String, Object> sum = jdbc.queryForMap(
                "SELECT COALESCE(SUM(" + deviceCntExpr + "), 0)::bigint AS scrap_count, "
                        + "COALESCE(SUM(s.original_value), 0) AS sum_original_value "
                        + from + fw.where,
                fw.args.toArray());
        Map<String, Object> aggregates = new LinkedHashMap<>();
        aggregates.put("scrap_count", sum.get("scrap_count"));
        aggregates.put("sum_original_value", sum.get("sum_original_value"));
        return Result.ok(PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize())
                .withAggregates(aggregates));
    }

    /** @param alias 表别名；null 表示无别名（明细列表） */
    private FilterWhere buildFilter(PageQuery query,
            String alias,
            String status,
            String approval_status,
            String scrap_type,
            String scrap_no,
            String device_code,
            String device_name,
            String dept_id,
            String application_dateFrom,
            String application_dateTo) {
        String p = alias != null && !alias.isBlank() ? alias + "." : "";
        String scrapIdExpr = p + "id";
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            where.append(" AND (").append(p).append("scrap_no ILIKE ? OR ")
                    .append(p).append("device_code ILIKE ? OR ")
                    .append(p).append("device_name ILIKE ? OR EXISTS (")
                    .append("SELECT 1 FROM device_scrap_item i WHERE i.scrap_id = ").append(scrapIdExpr)
                    .append(SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap_item", "i"))
                    .append(" AND (i.device_code ILIKE ? OR i.device_name ILIKE ?))) ");
            String kw = "%" + query.getKeyword().trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        if (scrap_no != null && !scrap_no.isBlank()) {
            where.append(" AND ").append(p).append("scrap_no ILIKE ? ");
            args.add("%" + scrap_no.trim() + "%");
        }
        if (device_code != null && !device_code.isBlank()) {
            where.append(" AND (").append(p).append("device_code ILIKE ? OR EXISTS (")
                    .append("SELECT 1 FROM device_scrap_item i WHERE i.scrap_id = ").append(scrapIdExpr)
                    .append(SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap_item", "i"))
                    .append(" AND i.device_code ILIKE ?)) ");
            String code = "%" + device_code.trim() + "%";
            args.add(code);
            args.add(code);
        }
        if (device_name != null && !device_name.isBlank()) {
            where.append(" AND (").append(p).append("device_name ILIKE ? OR EXISTS (")
                    .append("SELECT 1 FROM device_scrap_item i WHERE i.scrap_id = ").append(scrapIdExpr)
                    .append(SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap_item", "i"))
                    .append(" AND i.device_name ILIKE ?)) ");
            String name = "%" + device_name.trim() + "%";
            args.add(name);
            args.add(name);
        }
        FilterCsvSupport.appendUuidIn(where, args, p + "dept_id", dept_id);
        if (application_dateFrom != null && !application_dateFrom.isBlank()) {
            where.append(" AND ").append(p).append("application_date >= ?::date ");
            args.add(application_dateFrom.trim());
        }
        if (application_dateTo != null && !application_dateTo.isBlank()) {
            where.append(" AND ").append(p).append("application_date <= ?::date ");
            args.add(application_dateTo.trim());
        }
        FilterCsvSupport.appendStrIn(where, args, p + "status", status);
        FilterCsvSupport.appendStrIn(where, args, p + "approval_status", approval_status);
        FilterCsvSupport.appendStrIn(where, args, p + "scrap_type", scrap_type);
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", alias));
        DataScopeHelper.append(where, args, jdbc, p + "applicant_id", p + "dept_id");
        return new FilterWhere(where, args);
    }

    private record FilterWhere(StringBuilder where, List<Object> args) {}

    /** MOB-16：按设备只读报废进度。 */
    @GetMapping("/by-device/{deviceId}")
    public Result<List<Map<String, Object>>> byDevice(@PathVariable UUID deviceId) {
        String itemNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap_item", "i");
        String scrapNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", "s");
        return Result.ok(jdbc.queryForList("""
                SELECT s.id, s.scrap_no, s.status, s.approval_status, s.scrap_type,
                       s.application_date, s.created_at, s.updated_at, s.approved_at,
                       s.scrap_date, s.disposal_date,
                       s.device_id, s.device_code, s.device_name
                FROM device_scrap s
                WHERE (s.device_id = ?::uuid OR EXISTS (
                    SELECT 1 FROM device_scrap_item i
                    WHERE i.scrap_id = s.id AND i.device_id = ?::uuid
                """ + itemNotDel + """
                ))
                """ + scrapNotDel + """
                ORDER BY COALESCE(s.application_date, s.created_at) DESC NULLS LAST
                """, deviceId, deviceId));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(loadWithItems(id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "asset", description = "保存报废单")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        UUID id = body.containsKey("id") && body.get("id") != null && !String.valueOf(body.get("id")).isBlank()
                ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        boolean exists = !jdbc.queryForList(
                "SELECT 1 FROM device_scrap WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null), id).isEmpty();

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) body.getOrDefault("items", List.of());
        List<Map<String, Object>> normalized = normalizeItems(items, body);
        if (normalized.isEmpty()) {
            throw new BizException(400, "请在明细中添加至少一台设备");
        }

        String scrapReason = body.get("scrap_reason") == null ? "" : String.valueOf(body.get("scrap_reason")).trim();
        if (scrapReason.isEmpty() || "null".equalsIgnoreCase(scrapReason)) {
            throw new BizException(400, "请填写报废原因");
        }
        body.put("scrap_reason", scrapReason);
        if (body.get("scrap_type") == null || String.valueOf(body.get("scrap_type")).isBlank()) {
            throw new BizException(400, "请选择报废类型");
        }

        Map<String, Object> first = normalized.get(0);
        Object deptId = firstNonNull(body.get("dept_id"), first.get("dept_id"));
        Object deptName = firstNonNull(body.get("dept_name"), resolveDeptName(deptId));
        double sumOriginal = 0;
        for (Map<String, Object> it : normalized) {
            Double price = toDouble(it.get("unit_price"));
            if (price == null) price = toDouble(it.get("original_value"));
            Double qty = toDouble(it.get("quantity"));
            if (qty == null) qty = 1d;
            if (price != null) sumOriginal += price * qty;
        }

        String scrapNo;
        if (exists) {
            assertMutable(id);
            scrapNo = String.valueOf(load(id).get("scrap_no"));
            String applicantName = resolveName(body.get("applicant_id"));
            String evaluatorName = resolveName(body.get("evaluator_id"));
            List<String> sets = new ArrayList<>();
            List<Object> args = new ArrayList<>();
            sets.add("device_id=?::uuid");
            args.add(first.get("device_id"));
            sets.add("device_code=?");
            args.add(first.get("device_code"));
            sets.add("device_name=?");
            args.add(first.get("device_name"));
            sets.add("dept_id=?::uuid");
            args.add(deptId);
            sets.add("dept_name=?");
            args.add(deptName);
            sets.add("original_value=?");
            args.add(sumOriginal);
            sets.add("net_value=?");
            args.add(sumOriginal);
            sets.add("scrap_reason=?");
            args.add(body.get("scrap_reason"));
            sets.add("scrap_type=?");
            args.add(body.get("scrap_type"));
            sets.add("application_date=?");
            args.add(body.get("application_date"));
            sets.add("evaluator_id=?::uuid");
            args.add(body.get("evaluator_id"));
            sets.add("evaluator_name=COALESCE(?, evaluator_name)");
            args.add(evaluatorName);
            sets.add("evaluation_date=?");
            args.add(body.get("evaluation_date"));
            sets.add("evaluation_result=?");
            args.add(body.get("evaluation_result"));
            sets.add("residual_value=?");
            args.add(body.get("residual_value"));
            sets.add("disposal_method=?");
            args.add(body.get("disposal_method"));
            sets.add("disposal_destination=?");
            args.add(body.get("disposal_destination"));
            sets.add("disposal_proof_url=?");
            args.add(body.get("disposal_proof_url"));
            sets.add("disposal_date=?");
            args.add(body.get("disposal_date"));
            sets.add("remark=?");
            args.add(body.get("remark"));
            sets.add("applicant_name=COALESCE(?, applicant_name)");
            args.add(applicantName);
            SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "device_scrap"), sets, args);
            SoftDeleteSupport.appendUpdateChannelFromBody(jdbc, "device_scrap", sets, args, body);
            args.add(id);
            jdbc.update("UPDATE device_scrap SET " + String.join(", ", sets)
                    + " WHERE id=?::uuid"
                    + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null), args.toArray());
        } else {
            scrapNo = blankToNull(body.get("scrap_no"));
            if (scrapNo == null) scrapNo = "SC" + System.currentTimeMillis();
            String userId = TenantContext.getUserId();
            Object applicantId = body.get("applicant_id") != null ? body.get("applicant_id") : userId;
            String applicantName = resolveName(applicantId);
            Map<String, Object> audit = new LinkedHashMap<>(body);
            SoftDeleteSupport.applyInsertAudit(jdbc, "device_scrap", audit);
            jdbc.update("""
                INSERT INTO device_scrap (id, scrap_no, device_id, device_code, device_name,
                dept_id, dept_name, original_value, net_value,
                scrap_reason, scrap_type,
                applicant_id, applicant_name, application_date, status, approval_status,
                created_by, created_by_name, is_deleted)
                VALUES (?::uuid,?,?::uuid,?,?,?::uuid,?,?,?,?,?,?::uuid,?,?,?,?,?::uuid,?,0)
                """, id, scrapNo, first.get("device_id"),
                    first.get("device_code"), first.get("device_name"),
                    deptId, deptName, sumOriginal, sumOriginal,
                    body.get("scrap_reason"), body.get("scrap_type"),
                    applicantId, applicantName, body.get("application_date"), "draft", "draft",
                    audit.get("created_by"), audit.get("created_by_name"));
            SoftDeleteSupport.applyChannels(jdbc, "device_scrap", id, body, "create_channel", "update_channel");
        }
        upsertItems(id, scrapNo, normalized);
        return get(id);
    }

    private List<Map<String, Object>> normalizeItems(List<Map<String, Object>> items, Map<String, Object> body) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (items != null) {
            for (Map<String, Object> raw : items) {
                if (raw == null) continue;
                Object deviceId = raw.get("device_id");
                if (deviceId == null || String.valueOf(deviceId).isBlank()) continue;
                Map<String, Object> snap = resolveDeviceSnap(deviceId, raw.get("device_code"), raw.get("device_name"));
                Map<String, Object> row = new LinkedHashMap<>(raw);
                row.put("device_id", deviceId);
                row.put("device_code", snap.get("device_code"));
                row.put("device_name", snap.get("device_name"));
                row.put("unit_price", firstNonNull(raw.get("unit_price"), snap.get("unit_price")));
                row.put("original_value", row.get("unit_price"));
                row.put("unit", firstNonNull(raw.get("unit"), snap.get("unit")));
                Object qty = raw.get("quantity") != null ? raw.get("quantity") : 1;
                row.put("quantity", qty);
                row.put("brand", firstNonNull(raw.get("brand"), snap.get("brand")));
                row.put("specification", firstNonNull(raw.get("specification"), snap.get("specification")));
                row.put("model", firstNonNull(raw.get("model"), snap.get("model")));
                row.put("serial_number", firstNonNull(raw.get("serial_number"), snap.get("serial_number")));
                row.put("manufacturer_name", firstNonNull(raw.get("manufacturer_name"), snap.get("manufacturer_name")));
                row.put("supplier_name", firstNonNull(raw.get("supplier_name"), snap.get("supplier_name")));
                row.put("enable_date", firstNonNull(raw.get("enable_date"), snap.get("enable_date")));
                row.put("dept_id", snap.get("dept_id"));
                out.add(row);
            }
        }
        // 兼容旧前端：无 items 时回退头表单设备
        if (out.isEmpty() && body.get("device_id") != null && !String.valueOf(body.get("device_id")).isBlank()) {
            Map<String, Object> snap = resolveDeviceSnap(body.get("device_id"), body.get("device_code"), body.get("device_name"));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("device_id", body.get("device_id"));
            row.put("device_code", snap.get("device_code"));
            row.put("device_name", snap.get("device_name"));
            row.put("unit_price", snap.get("unit_price"));
            row.put("quantity", 1);
            row.put("unit", snap.get("unit"));
            row.put("brand", snap.get("brand"));
            row.put("specification", snap.get("specification"));
            row.put("model", snap.get("model"));
            row.put("serial_number", snap.get("serial_number"));
            row.put("manufacturer_name", snap.get("manufacturer_name"));
            row.put("supplier_name", snap.get("supplier_name"));
            row.put("enable_date", snap.get("enable_date"));
            row.put("dept_id", snap.get("dept_id"));
            out.add(row);
        }
        return out;
    }

    private void upsertItems(UUID scrapId, String scrapNo, List<Map<String, Object>> items) {
        Set<UUID> keep = new LinkedHashSet<>();
        for (Map<String, Object> item : items) {
            UUID itemId = DetailLineUpsertSupport.resolveLineId(
                    jdbc, "device_scrap_item", "scrap_id", scrapId, item.get("id"), item.get("device_id"));
            keep.add(itemId);
            boolean exists = DetailLineUpsertSupport.existsUnderParent(
                    jdbc, "device_scrap_item", "scrap_id", scrapId, itemId);
            if (exists) {
                List<String> sets = new ArrayList<>();
                List<Object> args = new ArrayList<>();
                sets.add("scrap_no=?");
                args.add(scrapNo);
                sets.add("device_id=?::uuid");
                args.add(item.get("device_id"));
                sets.add("device_code=?");
                args.add(item.get("device_code"));
                sets.add("device_name=?");
                args.add(item.get("device_name"));
                sets.add("brand=?");
                args.add(blankToNull(item.get("brand")));
                sets.add("specification=?");
                args.add(blankToNull(item.get("specification")));
                sets.add("model=?");
                args.add(blankToNull(item.get("model")));
                sets.add("serial_number=?");
                args.add(blankToNull(item.get("serial_number")));
                sets.add("unit=?");
                args.add(blankToNull(item.get("unit")));
                sets.add("quantity=?");
                args.add(item.get("quantity") != null ? item.get("quantity") : 1);
                sets.add("unit_price=?");
                args.add(item.get("unit_price"));
                sets.add("manufacturer_name=?");
                args.add(blankToNull(item.get("manufacturer_name")));
                sets.add("supplier_name=?");
                args.add(blankToNull(item.get("supplier_name")));
                sets.add("enable_date=?");
                args.add(item.get("enable_date"));
                sets.add("original_value=?");
                args.add(item.get("unit_price"));
                sets.add("net_value=?");
                args.add(item.get("unit_price"));
                DetailLineUpsertSupport.appendRestoreIfNeeded(jdbc, "device_scrap_item", itemId, sets);
                SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "device_scrap_item"), sets, args);
                args.add(itemId);
                jdbc.update("UPDATE device_scrap_item SET " + String.join(", ", sets) + " WHERE id=?::uuid", args.toArray());
            } else {
                Map<String, Object> audit = new HashMap<>();
                SoftDeleteSupport.applyInsertAudit(jdbc, "device_scrap_item", audit);
                jdbc.update("""
                    INSERT INTO device_scrap_item (
                        id, scrap_id, scrap_no, device_id, device_code, device_name,
                        brand, specification, model, serial_number,
                        unit, quantity, unit_price, manufacturer_name, supplier_name, enable_date,
                        original_value, net_value,
                        created_at, created_by, created_by_name, is_deleted
                    ) VALUES (
                        ?::uuid, ?::uuid, ?, ?::uuid, ?, ?,
                        ?, ?, ?, ?,
                        ?, ?, ?, ?, ?, ?,
                        ?, ?,
                        NOW(), ?::uuid, ?, 0
                    )
                    """,
                        itemId, scrapId, scrapNo, item.get("device_id"), item.get("device_code"), item.get("device_name"),
                        blankToNull(item.get("brand")), blankToNull(item.get("specification")),
                        blankToNull(item.get("model")), blankToNull(item.get("serial_number")),
                        blankToNull(item.get("unit")), item.get("quantity") != null ? item.get("quantity") : 1,
                        item.get("unit_price"), blankToNull(item.get("manufacturer_name")),
                        blankToNull(item.get("supplier_name")), item.get("enable_date"),
                        item.get("unit_price"), item.get("unit_price"),
                        audit.get("created_by"), audit.get("created_by_name"));
            }
        }
        DetailLineUpsertSupport.softDeleteNotIn(jdbc, "device_scrap_item", "scrap_id", scrapId, keep);
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "删除报废单")
    public Result<Void> delete(@PathVariable UUID id, @RequestParam(required = false) String client) {
        assertMutable(id);
        DetailLineUpsertSupport.softDeleteNotIn(jdbc, "device_scrap_item", "scrap_id", id, Set.of());
        int n = SoftDeleteSupport.softDelete(jdbc, "device_scrap", id.toString(), client);
        if (n == 0) throw new BizException(404, "not found");
        return Result.ok();
    }

    @PostMapping("/{id}/evaluate")
    @OperationLog(module = "asset", description = "报废评估")
    public Result<Map<String, Object>> evaluate(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        assertMutable(id);
        Object evaluatorId = body.get("evaluator_id");
        if (evaluatorId == null || evaluatorId.toString().isBlank()) {
            String userId = TenantContext.getUserId();
            evaluatorId = userId;
        }
        String evaluatorName = resolveName(evaluatorId);
        jdbc.update("""
                UPDATE device_scrap SET evaluator_id=?::uuid, evaluator_name=?, evaluation_date=COALESCE(?, evaluation_date),
                evaluation_result=?, residual_value=?,
                updated_at=NOW() WHERE id=?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null),
                evaluatorId, evaluatorName, body.get("evaluation_date"),
                body.get("evaluation_result"), body.get("residual_value"), id);
        return get(id);
    }

    @PostMapping("/{id}/submit")
    @OperationLog(module = "asset", description = "提交报废审批")
    public Result<Map<String, Object>> submit(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        var row = loadWithItems(id);
        String status = String.valueOf(row.get("status"));
        if (!"draft".equals(status) && !"rejected".equals(status)) {
            throw new BizException(400, "仅草稿或已驳回单据可提交审批");
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) row.getOrDefault("items", List.of());
        if (items == null || items.isEmpty()) throw new BizException(400, "请先添加报废设备明细");
        if (row.get("scrap_reason") == null || String.valueOf(row.get("scrap_reason")).isBlank()) {
            throw new BizException(400, "请填写报废原因");
        }
        UUID applicantId = body.get("applicantId") != null
                ? UUID.fromString(body.get("applicantId").toString())
                : (TenantContext.getUserId() != null ? UUID.fromString(TenantContext.getUserId()) : null);
        if (applicantId == null) throw new BizException(400, "缺少申请人");
        String applicantName = SoftDeleteSupport.resolveUserDisplayName(jdbc, applicantId);
        jdbc.update("UPDATE device_scrap SET applicant_id=?::uuid, applicant_name=?, updated_at=NOW() WHERE id=?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null),
                applicantId, applicantName, id);
        SoftDeleteSupport.applyChannels(jdbc, "device_scrap", id, body, "submit_channel", "update_channel");
        approvalService.submit("device_scrap", id, row.get("scrap_no").toString(),
                "设备报废 " + row.get("scrap_no"), applicantId, 0);
        return get(id);
    }

    @PostMapping("/{id}/dispose")
    @Transactional
    @OperationLog(module = "asset", description = "报废处置")
    public Result<Map<String, Object>> dispose(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        var row = loadWithItems(id);
        String status = String.valueOf(row.get("status"));
        if (!"approved".equals(status)) {
            throw new BizException(400, "仅已批准的报废单可处置归档");
        }
        Object method = body.get("disposal_method");
        if (method == null || method.toString().isBlank()) {
            throw new BizException(400, "请填写处置方式");
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) row.getOrDefault("items", List.of());
        Set<Object> deviceIds = new LinkedHashSet<>();
        if (items != null) {
            for (Map<String, Object> it : items) {
                if (it.get("device_id") != null) deviceIds.add(it.get("device_id"));
            }
        }
        if (deviceIds.isEmpty() && row.get("device_id") != null) {
            deviceIds.add(row.get("device_id"));
        }
        for (Object deviceId : deviceIds) {
            statusPeriodService.applyBizStatus(deviceId, "scrap", "biz_doc", "device_scrap", "web");
        }
        jdbc.update("""
                UPDATE device_scrap SET disposal_method=?, disposal_destination=?, disposal_proof_url=?,
                disposal_date=?, status='disposed', updated_at=NOW() WHERE id=?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null),
                method, body.get("disposal_destination"), body.get("disposal_proof_url"),
                body.get("disposal_date"), id);
        return get(id);
    }

    /**
     * WH-UI-35：列表充实明细台数与设备摘要（禁止行级 N+1，约定包 §5.20）。
     * 无明细时回落头表首台快照。
     */
    private void enrichScrapListRows(List<Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty()) return;
        List<Object> ids = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (row.get("id") != null) ids.add(row.get("id"));
        }
        if (ids.isEmpty()) return;
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?::uuid"));
        String itemNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap_item", "i");
        Map<String, Map<String, Object>> byScrap = new HashMap<>();
        var stats = jdbc.queryForList(
                "SELECT i.scrap_id, COUNT(*)::bigint AS item_count, "
                        + "string_agg(NULLIF(TRIM(COALESCE(i.device_code,'')), ''), ',' "
                        + "ORDER BY i.device_code) AS device_codes, "
                        + "string_agg(NULLIF(TRIM(COALESCE(i.device_name,'')), ''), ',' "
                        + "ORDER BY i.device_code) AS device_names "
                        + "FROM device_scrap_item i WHERE i.scrap_id IN (" + placeholders + ")"
                        + itemNotDel + " GROUP BY i.scrap_id",
                ids.toArray());
        for (Map<String, Object> s : stats) {
            byScrap.put(String.valueOf(s.get("scrap_id")), s);
        }
        for (Map<String, Object> row : rows) {
            String sid = String.valueOf(row.get("id"));
            Map<String, Object> st = byScrap.get(sid);
            long count = 0L;
            if (st != null && st.get("item_count") != null) {
                count = ((Number) st.get("item_count")).longValue();
            }
            String codes = st == null || st.get("device_codes") == null ? "" : String.valueOf(st.get("device_codes"));
            String names = st == null || st.get("device_names") == null ? "" : String.valueOf(st.get("device_names"));
            var summarized = com.meis.saas.asset.support.DeviceScrapListSummary.summarize(
                    count,
                    codes,
                    names,
                    row.get("device_id"),
                    blankToNull(row.get("device_code")),
                    blankToNull(row.get("device_name")));
            row.put("item_count", summarized.itemCount());
            row.put("device_summary", summarized.deviceSummary());
        }
    }

    private Map<String, Object> load(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM device_scrap WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        return rows.get(0);
    }

    private Map<String, Object> loadWithItems(UUID id) {
        Map<String, Object> row = load(id);
        row.put("items", jdbc.queryForList(
                "SELECT * FROM device_scrap_item WHERE scrap_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap_item", null)
                        + " ORDER BY created_at ASC NULLS LAST", id));
        return row;
    }

    private void assertMutable(UUID id) {
        var row = load(id);
        String status = String.valueOf(row.get("status"));
        if ("approved".equals(status) || "disposed".equals(status) || "pending".equals(status)) {
            throw new BizException(400, "审批中或已完结的报废单不可修改");
        }
    }

    private Map<String, Object> resolveDeviceSnap(Object deviceId, Object codeHint, Object nameHint) {
        Map<String, Object> snap = new LinkedHashMap<>();
        String code = blankToNull(codeHint);
        String name = blankToNull(nameHint);
        if (deviceId != null && !String.valueOf(deviceId).isBlank()) {
            var rows = jdbc.queryForList("""
                    SELECT d.device_code, d.device_name, d.dept_id, d.original_value, d.net_value,
                           d.contract_price, d.brand, d.specification, d.model, d.serial_number,
                           d.enable_date, dept.dept_name, u.unit_name,
                           mf.manufacturer_name, sp.supplier_name
                    FROM medical_device d
                    LEFT JOIN department dept ON dept.id = d.dept_id
                    LEFT JOIN unit_dict u ON u.id = d.unit_id
                    LEFT JOIN manufacturer mf ON mf.id = d.manufacturer_id
                    LEFT JOIN supplier sp ON sp.id = d.supplier_id
                    WHERE d.id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "d"),
                    deviceId);
            if (!rows.isEmpty()) {
                Map<String, Object> d = rows.get(0);
                if (code == null) code = blankToNull(d.get("device_code"));
                if (name == null) name = blankToNull(d.get("device_name"));
                snap.put("dept_id", d.get("dept_id"));
                snap.put("dept_name", d.get("dept_name"));
                Object price = d.get("contract_price") != null ? d.get("contract_price") : d.get("original_value");
                snap.put("unit_price", price);
                snap.put("original_value", price);
                snap.put("unit", d.get("unit_name"));
                snap.put("brand", d.get("brand"));
                snap.put("specification", d.get("specification"));
                snap.put("model", d.get("model"));
                snap.put("serial_number", d.get("serial_number"));
                snap.put("manufacturer_name", d.get("manufacturer_name"));
                snap.put("supplier_name", d.get("supplier_name"));
                snap.put("enable_date", d.get("enable_date"));
            }
        }
        snap.put("device_code", code);
        snap.put("device_name", name);
        return snap;
    }

    private Object resolveDeptName(Object deptId) {
        if (deptId == null || String.valueOf(deptId).isBlank()) return null;
        var rows = jdbc.queryForList(
                "SELECT dept_name FROM department WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "department", null), deptId);
        return rows.isEmpty() ? null : rows.get(0).get("dept_name");
    }

    private static Object firstNonNull(Object a, Object b) {
        return a != null && !String.valueOf(a).isBlank() && !"null".equalsIgnoreCase(String.valueOf(a)) ? a : b;
    }

    private String resolveName(Object userId) {
        if (userId == null || userId.toString().isBlank()) return null;
        try {
            return SoftDeleteSupport.resolveUserDisplayName(jdbc, UUID.fromString(userId.toString()));
        } catch (Exception e) {
            return null;
        }
    }

    private static String blankToNull(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }

    private static Double toDouble(Object v) {
        if (v == null || String.valueOf(v).isBlank() || "null".equalsIgnoreCase(String.valueOf(v))) return null;
        try {
            return Double.parseDouble(String.valueOf(v));
        } catch (Exception e) {
            return null;
        }
    }
}
