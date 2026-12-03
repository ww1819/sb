package com.meis.saas.special.controller;

import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/shared/record")
@RequiredArgsConstructor
public class SharedRecordController {
    private final JdbcTemplate jdbc;

    @GetMapping("/summary")
    public Result<Map<String, Object>> summary() {
        Map<String, Object> result = new LinkedHashMap<>();

        StringBuilder deviceWhere = new StringBuilder(" WHERE is_shared_device = TRUE ");
        deviceWhere.append(SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null));
        List<Object> deviceArgs = new ArrayList<>();
        DataScopeHelper.append(deviceWhere, deviceArgs, jdbc, null, "dept_id");
        result.put("device_count", jdbc.queryForObject(
                "SELECT COUNT(*) FROM medical_device" + deviceWhere, Long.class, deviceArgs.toArray()));

        StringBuilder loanWhere = new StringBuilder(" WHERE 1=1 ");
        List<Object> loanArgs = new ArrayList<>();
        DataScopeHelper.append(loanWhere, loanArgs, jdbc, "applicant_id", "from_dept_id");
        Object[] la = loanArgs.toArray();
        result.put("loan_total", jdbc.queryForObject(
                "SELECT COUNT(*) FROM shared_device_loan" + loanWhere, Long.class, la));
        result.put("on_loan_count", jdbc.queryForObject(
                "SELECT COUNT(*) FROM shared_device_loan" + loanWhere + " AND status = 'on_loan'", Long.class, la));
        result.put("pending_loan", jdbc.queryForObject(
                "SELECT COUNT(*) FROM shared_device_loan" + loanWhere + " AND status = 'pending'", Long.class, la));

        StringBuilder returnWhere = new StringBuilder("""
                WHERE EXISTS (
                  SELECT 1 FROM shared_device_loan l
                  WHERE l.id = shared_device_return.loan_id
                """);
        List<Object> returnArgs = new ArrayList<>();
        DataScopeHelper.append(returnWhere, returnArgs, jdbc, "l.applicant_id", "l.from_dept_id");
        returnWhere.append(")");
        result.put("pending_return", jdbc.queryForObject(
                "SELECT COUNT(*) FROM shared_device_return" + returnWhere + " AND status = 'pending'",
                Long.class, returnArgs.toArray()));

        StringBuilder feeWhere = new StringBuilder("""
                WHERE EXISTS (
                  SELECT 1 FROM shared_device_loan l
                  WHERE l.id = shared_device_fee.loan_id
                """);
        List<Object> feeArgs = new ArrayList<>();
        DataScopeHelper.append(feeWhere, feeArgs, jdbc, "l.applicant_id", "l.from_dept_id");
        feeWhere.append(")");
        Object[] fa = feeArgs.toArray();
        result.put("unpaid_fee", jdbc.queryForObject(
                "SELECT COUNT(*) FROM shared_device_fee" + feeWhere + " AND paid_status = 'unpaid'",
                Long.class, fa));
        result.put("fee_total", jdbc.queryForObject(
                "SELECT COALESCE(SUM(fee_amount),0) FROM shared_device_fee" + feeWhere + " AND paid_status = 'paid'",
                java.math.BigDecimal.class, fa));

        StringBuilder recentWhere = new StringBuilder(" WHERE 1=1 ");
        List<Object> recentArgs = new ArrayList<>();
        DataScopeHelper.append(recentWhere, recentArgs, jdbc, "l.applicant_id", "l.from_dept_id");
        result.put("recent_loans", jdbc.queryForList("""
            SELECT l.id, l.loan_no, l.device_code, l.device_name, l.status, l.loan_start, l.loan_end,
                   fd.dept_name AS from_dept_name, td.dept_name AS to_dept_name
            FROM shared_device_loan l
            LEFT JOIN department fd ON fd.id = l.from_dept_id
            LEFT JOIN department td ON td.id = l.to_dept_id
            """ + recentWhere + " ORDER BY l.created_at DESC LIMIT 20", recentArgs.toArray()));
        return Result.ok(result);
    }

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID deviceId) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            where.append(" AND (l.loan_no ILIKE ? OR l.device_name ILIKE ?) ");
            String kw = "%" + query.getKeyword().trim() + "%";
            args.add(kw);
            args.add(kw);
        }
        FilterCsvSupport.appendStrIn(where, args, "l.status", status);
        if (deviceId != null) {
            where.append(" AND l.device_id = ?::uuid ");
            args.add(deviceId);
        }
        // SYS-B-02
        DataScopeHelper.append(where, args, jdbc, "l.applicant_id", "l.from_dept_id");
        String from = """
            FROM shared_device_loan l
            LEFT JOIN department fd ON fd.id = l.from_dept_id
            LEFT JOIN department td ON td.id = l.to_dept_id
            """;
        long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
            SELECT l.*, fd.dept_name AS from_dept_name, td.dept_name AS to_dept_name,
                   (SELECT COUNT(*) FROM shared_device_fee f WHERE f.loan_id = l.id) AS fee_count,
                   (SELECT COALESCE(SUM(f.fee_amount),0) FROM shared_device_fee f WHERE f.loan_id = l.id) AS fee_total
            """ + from + where + " ORDER BY l.created_at DESC LIMIT ? OFFSET ?", pageArgs.toArray());
        return Result.ok(PageResult.of(rows, total, query.getPage(), query.getSize()));
    }
}
