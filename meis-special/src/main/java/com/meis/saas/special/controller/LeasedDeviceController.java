package com.meis.saas.special.controller;

import com.meis.saas.common.audit.OperationLog;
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
@RequestMapping("/api/special/leased")
@RequiredArgsConstructor
public class LeasedDeviceController {
    private final JdbcTemplate jdbc;

    /** SPC-UI-03：编码/合同编号/出租方/到期日/状态筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean expiringOnly,
            @RequestParam(required = false) String device_code,
            @RequestParam(required = false) String contract_no,
            @RequestParam(required = false) String lessor_id,
            @RequestParam(required = false) String dept_id,
            @RequestParam(required = false) String lease_end_dateFrom,
            @RequestParam(required = false) String lease_end_dateTo) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "leased_device", "l"));
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            where.append(" AND (l.device_code ILIKE ? OR l.device_name ILIKE ? OR l.contract_no ILIKE ?) ");
            String kw = "%" + query.getKeyword().trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        if (device_code != null && !device_code.isBlank()) {
            where.append(" AND l.device_code ILIKE ? ");
            args.add("%" + device_code.trim() + "%");
        }
        if (contract_no != null && !contract_no.isBlank()) {
            where.append(" AND l.contract_no ILIKE ? ");
            args.add("%" + contract_no.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "l.lessor_id", lessor_id);
        FilterCsvSupport.appendUuidIn(where, args, "d.dept_id", dept_id);
        if (lease_end_dateFrom != null && !lease_end_dateFrom.isBlank()) {
            where.append(" AND l.lease_end_date >= ?::date ");
            args.add(lease_end_dateFrom.trim());
        }
        if (lease_end_dateTo != null && !lease_end_dateTo.isBlank()) {
            where.append(" AND l.lease_end_date <= ?::date ");
            args.add(lease_end_dateTo.trim());
        }
        FilterCsvSupport.appendStrIn(where, args, "l.status", status);
        if (Boolean.TRUE.equals(expiringOnly)) {
            where.append(" AND l.lease_end_date IS NOT NULL AND l.lease_end_date <= CURRENT_DATE + INTERVAL '30 days' ");
        }
        DataScopeHelper.append(where, args, jdbc, "l.created_by",
                "(SELECT dept_id FROM medical_device md WHERE md.id = l.device_id)");
        String from = """
            FROM leased_device l
            LEFT JOIN supplier s ON s.id = l.lessor_id
            LEFT JOIN medical_device d ON d.id = l.device_id
            LEFT JOIN department dept ON dept.id = d.dept_id
            """;
        long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList(
                "SELECT l.*, s.supplier_name AS lessor_name, dept.dept_name " + from + where
                        + " ORDER BY l.lease_end_date NULLS LAST, l.device_code LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return Result.ok(PageResult.of(rows, total, query.getPage(), query.getSize()));
    }

    @PostMapping("/{id}/renew")
    @OperationLog(module = "special", description = "租赁续租")
    public Result<Map<String, Object>> renew(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        jdbc.update("""
            UPDATE leased_device SET lease_end_date=?, monthly_rent=?, status='active', updated_at=NOW()
            WHERE id=?::uuid
            """, body.get("lease_end_date"), body.get("monthly_rent"), id);
        return Result.ok(jdbc.queryForList("SELECT * FROM leased_device WHERE id = ?::uuid", id).get(0));
    }

    @PostMapping("/{id}/return")
    @OperationLog(module = "special", description = "租赁退租")
    public Result<Map<String, Object>> returnDevice(@PathVariable UUID id) {
        jdbc.update("UPDATE leased_device SET status = 'returned', updated_at = NOW() WHERE id = ?::uuid", id);
        return Result.ok(jdbc.queryForList("SELECT * FROM leased_device WHERE id = ?::uuid", id).get(0));
    }
}
