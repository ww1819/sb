package com.meis.saas.purchase.controller;

import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/purchase/approval")
@RequiredArgsConstructor
public class PurchaseApprovalController {
    private static final List<String> PURCHASE_TYPES = List.of(
            "purchase_plan", "purchase_project", "purchase_contract",
            "purchase_acceptance", "contract_payment");

    private final JdbcTemplate jdbc;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String businessType,
            @RequestParam(required = false) String plan_code,
            @RequestParam(required = false) String dept_id,
            @RequestParam(required = false) String campus_id,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            @RequestParam(required = false) String plan_type) {
        // PUR-APPROVAL-01：申请类以 purchase_plan 表头为准（手工会签+审核完成），不再依赖系统审批实例
        if (businessType != null && "purchase_plan".equals(businessType.trim())) {
            return Result.ok(planApprovalPage(query, status, plan_code, dept_id, campus_id, dateFrom, dateTo, plan_type));
        }
        return Result.ok(instanceApprovalPage(query, status, businessType, plan_code, dept_id, campus_id, dateFrom, dateTo, plan_type));
    }

    /**
     * 采购申请：按单据列表，审批状态/完成时间取自 purchase_plan。
     * 行 id = plan.id（前端审核走 /purchase/plan/{id}/complete-audit|reject-audit）。
     */
    private PageResult<Map<String, Object>> planApprovalPage(
            PageQuery query, String status, String planCode, String deptId, String campusId,
            String dateFrom, String dateTo, String planType) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"));
        FilterCsvSupport.appendStrIn(where, args, "p.approval_status", status);
        if (planCode != null && !planCode.isBlank()) {
            where.append(" AND p.plan_code ILIKE ? ");
            args.add("%" + planCode.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "p.dept_id", deptId);
        FilterCsvSupport.appendUuidIn(where, args, "p.campus_id", campusId);
        FilterCsvSupport.appendStrIn(where, args, "p.plan_type", planType);
        if (dateFrom != null && !dateFrom.isBlank()) {
            where.append(" AND COALESCE(p.fill_date, p.created_at::date) >= ?::date ");
            args.add(dateFrom.trim());
        }
        if (dateTo != null && !dateTo.isBlank()) {
            where.append(" AND COALESCE(p.fill_date, p.created_at::date) <= ?::date ");
            args.add(dateTo.trim());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            // 基线：purchase_plan 无 applicant_name，关键词搜 sys_user.real_name（同 PurchasePageQueries）
            where.append("""
                     AND (p.plan_code ILIKE ? OR u.real_name ILIKE ?
                      OR d.dept_name ILIKE ? OR c.campus_name ILIKE ?)
                    """);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        com.meis.saas.common.rbac.DataScopeHelper.append(where, args, jdbc, "p.applicant_id", "p.dept_id");

        String from = """
                FROM purchase_plan p
                LEFT JOIN campus c ON c.id = p.campus_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "campus", "c") + """
                LEFT JOIN department d ON d.id = p.dept_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "department", "d") + """
                LEFT JOIN sys_user u ON u.id = p.applicant_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", "u") + """
                LEFT JOIN sys_user au ON au.id = p.approved_by
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", "au") + """
                """;

        long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT p.id,
                       'purchase_plan' AS business_type,
                       p.id AS business_id,
                       p.plan_code AS business_no,
                       COALESCE(p.plan_code, '') AS title,
                       p.approval_status AS status,
                       COALESCE(p.fill_date::timestamptz, p.created_at) AS submitted_at,
                       p.applicant_id,
                       COALESCE(NULLIF(TRIM(p.applicant_name), ''), u.real_name) AS applicant_name,
                       p.plan_code,
                       p.campus_id, c.campus_name,
                       p.dept_id, d.dept_name,
                       p.total_budget, p.plan_year, p.plan_type,
                       p.approved_by,
                       COALESCE(p.approved_by_name, au.real_name) AS approved_by_name,
                       p.approved_at,
                       p.approval_status,
                       COALESCE(NULLIF(TRIM(p.reject_reason), ''), CAST(NULL AS text)) AS approval_comment,
                       p.reject_reason,
                       p.rejected_at,
                       p.rejected_by_name,
                       p.benefit_analysis_url, p.dept_argument_url,
                       p.apply_confirm_status, p.void_status
                """ + from + where + """
                 ORDER BY COALESCE(p.fill_date::timestamptz, p.created_at) DESC NULLS LAST
                 LIMIT ? OFFSET ?
                """, pageArgs.toArray());
        return PageResult.of(rows, total, query.getPage(), query.getSize());
    }

    private PageResult<Map<String, Object>> instanceApprovalPage(
            PageQuery query, String status, String businessType, String planCode, String deptId, String campusId,
            String dateFrom, String dateTo, String planType) {
        // 同一业务单据可能有多条审批实例（撤回重提等），列表按单据去重只保留最新一条
        StringBuilder instWhere = new StringBuilder(" WHERE i0.business_type IN (");
        List<Object> args = new ArrayList<>();
        for (int i = 0; i < PURCHASE_TYPES.size(); i++) {
            if (i > 0) instWhere.append(",");
            instWhere.append("?");
            args.add(PURCHASE_TYPES.get(i));
        }
        instWhere.append(") ");
        instWhere.append(SoftDeleteSupport.notDeletedClause(jdbc, "sys_approval_instance", "i0"));
        // 申请类已改手工会签，实例列表中排除 purchase_plan，避免双轨混显
        instWhere.append(" AND i0.business_type <> 'purchase_plan' ");
        FilterCsvSupport.appendStrIn(instWhere, args, "i0.status", status);
        FilterCsvSupport.appendStrIn(instWhere, args, "i0.business_type", businessType);

        StringBuilder outerWhere = new StringBuilder(" WHERE 1=1 ");
        if (planCode != null && !planCode.isBlank()) {
            outerWhere.append(" AND COALESCE(p.plan_code, i.business_no) ILIKE ? ");
            args.add("%" + planCode.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(outerWhere, args, "p.dept_id", deptId);
        FilterCsvSupport.appendUuidIn(outerWhere, args, "p.campus_id", campusId);
        FilterCsvSupport.appendStrIn(outerWhere, args, "p.plan_type", planType);
        if (dateFrom != null && !dateFrom.isBlank()) {
            outerWhere.append(" AND COALESCE(p.fill_date, i.created_at::date) >= ?::date ");
            args.add(dateFrom.trim());
        }
        if (dateTo != null && !dateTo.isBlank()) {
            outerWhere.append(" AND COALESCE(p.fill_date, i.created_at::date) <= ?::date ");
            args.add(dateTo.trim());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            outerWhere.append("""
                     AND (i.business_no ILIKE ? OR i.title ILIKE ?
                      OR p.plan_code ILIKE ? OR d.dept_name ILIKE ? OR c.campus_name ILIKE ?
                      OR u.real_name ILIKE ?)
                    """);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        com.meis.saas.common.rbac.DataScopeHelper.append(outerWhere, args, jdbc, "i.applicant_id", "p.dept_id");

        String from = """
                FROM (
                    SELECT DISTINCT ON (i0.business_type, i0.business_id)
                           i0.id, i0.business_type, i0.business_id, i0.business_no, i0.title,
                           i0.status, i0.created_at, i0.applicant_id, i0.flow_id, i0.current_node_order
                    FROM sys_approval_instance i0
                    """ + instWhere + """
                    ORDER BY i0.business_type, i0.business_id, i0.created_at DESC NULLS LAST
                ) i
                LEFT JOIN sys_user u ON u.id = i.applicant_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", "u") + """
                LEFT JOIN purchase_plan p ON i.business_type = 'purchase_plan' AND p.id = i.business_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p") + """
                LEFT JOIN campus c ON c.id = p.campus_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "campus", "c") + """
                LEFT JOIN department d ON d.id = p.dept_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "department", "d") + """
                LEFT JOIN sys_user au ON au.id = p.approved_by
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", "au") + """
                LEFT JOIN LATERAL (
                    SELECT r.comment
                    FROM sys_approval_record r
                    WHERE r.instance_id = i.id
                    ORDER BY r.acted_at DESC NULLS LAST
                    LIMIT 1
                ) last_rec ON TRUE
                """;

        long total = jdbc.queryForObject("SELECT COUNT(*) " + from + outerWhere, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT i.id, i.business_type, i.business_id, i.business_no, i.title, i.status,
                       i.created_at AS submitted_at,
                       i.applicant_id, u.real_name AS applicant_name,
                       COALESCE(p.plan_code, i.business_no) AS plan_code,
                       p.campus_id, c.campus_name,
                       p.dept_id, d.dept_name,
                       p.total_budget, p.plan_year, p.plan_type,
                       p.approved_by, COALESCE(p.approved_by_name, au.real_name) AS approved_by_name, p.approved_at,
                       COALESCE(p.approval_status, i.status) AS approval_status,
                       last_rec.comment AS approval_comment,
                       p.benefit_analysis_url, p.dept_argument_url
                """ + from + outerWhere + " ORDER BY i.created_at DESC LIMIT ? OFFSET ?", pageArgs.toArray());
        return PageResult.of(rows, total, query.getPage(), query.getSize());
    }

    @GetMapping("/summary")
    public Result<Map<String, Object>> summary() {
        Map<String, Object> result = new LinkedHashMap<>();
        long totalPending = 0;
        for (String type : PURCHASE_TYPES) {
            long n;
            if ("purchase_plan".equals(type)) {
                StringBuilder where = new StringBuilder(
                        " WHERE approval_status IN ('draft','pending','in_review') ");
                where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null));
                List<Object> args = new ArrayList<>();
                com.meis.saas.common.rbac.DataScopeHelper.append(where, args, jdbc, "applicant_id", "dept_id");
                Long pending = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM purchase_plan" + where, Long.class, args.toArray());
                n = pending != null ? pending : 0;
            } else {
                StringBuilder where = new StringBuilder(
                        " WHERE business_type=? AND status='pending' ");
                where.append(SoftDeleteSupport.notDeletedClause(jdbc, "sys_approval_instance", null));
                List<Object> args = new ArrayList<>();
                args.add(type);
                com.meis.saas.common.rbac.DataScopeHelper.append(where, args, jdbc, "applicant_id", null);
                Long pending = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM sys_approval_instance" + where, Long.class, args.toArray());
                n = pending != null ? pending : 0;
            }
            result.put(type, n);
            totalPending += n;
        }
        result.put("totalPending", totalPending);
        return Result.ok(result);
    }
}
