package com.meis.saas.asset.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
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
        return Result.ok(PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize()));
    }

    /** AST-UI-32：报废汇总按使用科室聚合台数与账面原值 */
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
        String from = " FROM device_scrap s LEFT JOIN department dept ON dept.id = s.dept_id ";
        String groupSql = "SELECT s.dept_id " + from + fw.where + " GROUP BY s.dept_id ";
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + groupSql + ") t", Long.class, fw.args.toArray());
        List<Object> pageArgs = new ArrayList<>(fw.args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        String select = """
                SELECT COALESCE(s.dept_id::text, '__none__') AS id,
                       s.dept_id,
                       COALESCE(MAX(dept.dept_code), '') AS dept_code,
                       COALESCE(MAX(dept.dept_name), MAX(s.dept_name), '未分配科室') AS dept_name,
                       COUNT(*)::bigint AS scrap_count,
                       COALESCE(SUM(s.original_value), 0) AS total_original_value
                """;
        List<Map<String, Object>> rows = jdbc.queryForList(
                select + from + fw.where
                        + " GROUP BY s.dept_id "
                        + " ORDER BY MAX(dept.dept_code) NULLS LAST, MAX(dept.dept_name) NULLS LAST "
                        + " LIMIT ? OFFSET ?",
                pageArgs.toArray());
        Map<String, Object> sum = jdbc.queryForMap(
                "SELECT COUNT(*)::bigint AS scrap_count, COALESCE(SUM(s.original_value), 0) AS sum_original_value "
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
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            where.append(" AND (").append(p).append("scrap_no ILIKE ? OR ")
                    .append(p).append("device_code ILIKE ? OR ")
                    .append(p).append("device_name ILIKE ?) ");
            String kw = "%" + query.getKeyword().trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        if (scrap_no != null && !scrap_no.isBlank()) {
            where.append(" AND ").append(p).append("scrap_no ILIKE ? ");
            args.add("%" + scrap_no.trim() + "%");
        }
        if (device_code != null && !device_code.isBlank()) {
            where.append(" AND ").append(p).append("device_code ILIKE ? ");
            args.add("%" + device_code.trim() + "%");
        }
        if (device_name != null && !device_name.isBlank()) {
            where.append(" AND ").append(p).append("device_name ILIKE ? ");
            args.add("%" + device_name.trim() + "%");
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
        String deviceIdExpr = p + "device_id";
        DataScopeHelper.append(where, args, jdbc, p + "applicant_id",
                "(SELECT d.dept_id FROM medical_device d WHERE d.id = " + deviceIdExpr + ")");
        return new FilterWhere(where, args);
    }

    private record FilterWhere(StringBuilder where, List<Object> args) {}

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM device_scrap WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        return Result.ok(rows.get(0));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "asset", description = "保存报废单")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        UUID id = body.containsKey("id") ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        boolean exists = !jdbc.queryForList(
                "SELECT 1 FROM device_scrap WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null), id).isEmpty();
        if (body.get("device_id") == null || String.valueOf(body.get("device_id")).isBlank()) {
            throw new BizException(400, "请选择设备");
        }
        String scrapReason = body.get("scrap_reason") == null ? "" : String.valueOf(body.get("scrap_reason")).trim();
        if (scrapReason.isEmpty() || "null".equalsIgnoreCase(scrapReason)) {
            throw new BizException(400, "请填写报废原因");
        }
        body.put("scrap_reason", scrapReason);
        if (body.get("scrap_type") == null || String.valueOf(body.get("scrap_type")).isBlank()) {
            throw new BizException(400, "请选择报废类型");
        }
        Map<String, Object> deviceSnap = resolveDeviceSnap(body.get("device_id"), body.get("device_code"), body.get("device_name"));
        if (exists) {
            assertMutable(id);
            String applicantName = resolveName(body.get("applicant_id"));
            String evaluatorName = resolveName(body.get("evaluator_id"));
            List<String> sets = new ArrayList<>();
            List<Object> args = new ArrayList<>();
            sets.add("device_id=?::uuid");
            args.add(body.get("device_id"));
            sets.add("device_code=?");
            args.add(deviceSnap.get("device_code"));
            sets.add("device_name=?");
            args.add(deviceSnap.get("device_name"));
            sets.add("dept_id=?::uuid");
            args.add(firstNonNull(body.get("dept_id"), deviceSnap.get("dept_id")));
            sets.add("dept_name=?");
            args.add(firstNonNull(body.get("dept_name"), deviceSnap.get("dept_name")));
            sets.add("original_value=?");
            args.add(firstNonNull(body.get("original_value"), deviceSnap.get("original_value")));
            sets.add("net_value=?");
            args.add(firstNonNull(body.get("net_value"), deviceSnap.get("net_value")));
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
                """, id, body.getOrDefault("scrap_no", "SC" + System.currentTimeMillis()), body.get("device_id"),
                    deviceSnap.get("device_code"), deviceSnap.get("device_name"),
                    firstNonNull(body.get("dept_id"), deviceSnap.get("dept_id")),
                    firstNonNull(body.get("dept_name"), deviceSnap.get("dept_name")),
                    firstNonNull(body.get("original_value"), deviceSnap.get("original_value")),
                    firstNonNull(body.get("net_value"), deviceSnap.get("net_value")),
                    body.get("scrap_reason"), body.get("scrap_type"),
                    applicantId, applicantName, body.get("application_date"), "draft", "draft",
                    audit.get("created_by"), audit.get("created_by_name"));
            SoftDeleteSupport.applyChannels(jdbc, "device_scrap", id, body, "create_channel", "update_channel");
        }
        return get(id);
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "删除报废单")
    public Result<Void> delete(@PathVariable UUID id, @RequestParam(required = false) String client) {
        assertMutable(id);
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
        var row = load(id);
        String status = String.valueOf(row.get("status"));
        if (!"draft".equals(status) && !"rejected".equals(status)) {
            throw new BizException(400, "仅草稿或已驳回单据可提交审批");
        }
        if (row.get("device_id") == null) throw new BizException(400, "请先选择设备");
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
        var row = load(id);
        String status = String.valueOf(row.get("status"));
        if (!"approved".equals(status)) {
            throw new BizException(400, "仅已批准的报废单可处置归档");
        }
        Object method = body.get("disposal_method");
        if (method == null || method.toString().isBlank()) {
            throw new BizException(400, "请填写处置方式");
        }
        if (row.get("device_id") != null) {
            jdbc.update("UPDATE medical_device SET device_status = 'scrap', updated_at = NOW() WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                    row.get("device_id"));
        }
        jdbc.update("""
                UPDATE device_scrap SET disposal_method=?, disposal_destination=?, disposal_proof_url=?,
                disposal_date=?, status='disposed', updated_at=NOW() WHERE id=?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null),
                method, body.get("disposal_destination"), body.get("disposal_proof_url"),
                body.get("disposal_date"), id);
        return get(id);
    }

    private Map<String, Object> load(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM device_scrap WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        return rows.get(0);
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
                           dept.dept_name
                    FROM medical_device d
                    LEFT JOIN department dept ON dept.id = d.dept_id
                    WHERE d.id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "d"),
                    deviceId);
            if (!rows.isEmpty()) {
                Map<String, Object> d = rows.get(0);
                if (code == null) code = blankToNull(d.get("device_code"));
                if (name == null) name = blankToNull(d.get("device_name"));
                snap.put("dept_id", d.get("dept_id"));
                snap.put("dept_name", d.get("dept_name"));
                snap.put("original_value", d.get("original_value"));
                snap.put("net_value", d.get("net_value"));
            }
        }
        snap.put("device_code", code);
        snap.put("device_name", name);
        return snap;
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
}
