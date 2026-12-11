package com.meis.saas.maintenancecontract.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/maintenance-contract")
@RequiredArgsConstructor
public class MaintenanceContractController {
    private final JdbcTemplate jdbc;

    /** MC-UI-01：维保合同列表筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String contract_code,
            @RequestParam(required = false) String contract_name,
            @RequestParam(required = false) String supplier_id,
            @RequestParam(required = false) String start_dateFrom,
            @RequestParam(required = false) String start_dateTo,
            @RequestParam(required = false) String end_dateFrom,
            @RequestParam(required = false) String end_dateTo,
            @RequestParam(required = false) String status) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_contract", null));
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (contract_code ILIKE ? OR contract_name ILIKE ? OR remark ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        if (contract_code != null && !contract_code.isBlank()) {
            where.append(" AND contract_code ILIKE ? ");
            args.add("%" + contract_code.trim() + "%");
        }
        if (contract_name != null && !contract_name.isBlank()) {
            where.append(" AND contract_name ILIKE ? ");
            args.add("%" + contract_name.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "supplier_id", supplier_id);
        if (start_dateFrom != null && !start_dateFrom.isBlank()) {
            where.append(" AND start_date >= ?::date ");
            args.add(start_dateFrom.trim());
        }
        if (start_dateTo != null && !start_dateTo.isBlank()) {
            where.append(" AND start_date <= ?::date ");
            args.add(start_dateTo.trim());
        }
        if (end_dateFrom != null && !end_dateFrom.isBlank()) {
            where.append(" AND end_date >= ?::date ");
            args.add(end_dateFrom.trim());
        }
        if (end_dateTo != null && !end_dateTo.isBlank()) {
            where.append(" AND end_date <= ?::date ");
            args.add(end_dateTo.trim());
        }
        FilterCsvSupport.appendStrIn(where, args, "status", status);
        DataScopeHelper.append(where, args, jdbc, "created_by", null);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM maintenance_contract" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList(
                "SELECT * FROM maintenance_contract" + where
                        + " ORDER BY created_at DESC NULLS LAST, end_date DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return Result.ok(PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize()));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM maintenance_contract WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_contract", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        Map<String, Object> c = rows.get(0);
        c.put("fulfillments", jdbc.queryForList(
                "SELECT * FROM maintenance_contract_fulfillment WHERE contract_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_contract_fulfillment", null), id));
        c.put("payments", jdbc.queryForList(
                "SELECT * FROM maintenance_contract_payment WHERE contract_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_contract_payment", null), id));
        return Result.ok(c);
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "mcontract", description = "保存维保合同")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        UUID id = body.containsKey("id") ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        boolean exists = !jdbc.queryForList(
                "SELECT 1 FROM maintenance_contract WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_contract", null), id).isEmpty();
        if (!exists) {
            Object code = body.getOrDefault("contract_code", body.getOrDefault("contract_no", "MC" + System.currentTimeMillis()));
            Object supplier = body.get("supplier_id") != null ? body.get("supplier_id") : body.get("vendor_id");
            jdbc.update("""
                    INSERT INTO maintenance_contract
                    (id, contract_code, contract_name, supplier_id, start_date, end_date, contract_amount, coverage_type, status, remark)
                    VALUES (?::uuid,?,?,?::uuid,?,?,?,?,?,?)
                    """,
                    id, code, body.get("contract_name"), supplier,
                    body.get("start_date"), body.get("end_date"), body.get("contract_amount"),
                    body.get("coverage_type"), body.getOrDefault("status", "active"), body.get("remark"));
        }
        return get(id);
    }

    @PostMapping("/{id}/renew")
    @OperationLog(module = "mcontract", description = "续约")
    public Result<Map<String, Object>> renew(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        int n = jdbc.update(
                "UPDATE maintenance_contract SET end_date = ?, updated_at = NOW() WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_contract", null),
                body.get("end_date"), id);
        if (n == 0) throw new BizException(404, "not found");
        return get(id);
    }
}
