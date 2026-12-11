package com.meis.saas.repair.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.result.Result;
import com.meis.saas.repair.support.SparePartStockSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/repair/spare")
@RequiredArgsConstructor
public class SparePartController {
    private final JdbcTemplate jdbc;

    /** REP-UI-02：配件编码/名称/分类/厂家/启用筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String part_code,
            @RequestParam(required = false) String part_name,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String manufacturer_id,
            @RequestParam(required = false) String is_active) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "spare_part", "p"));
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (p.part_code ILIKE ? OR p.part_name ILIKE ? OR COALESCE(p.pinyin_code,'') ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        if (part_code != null && !part_code.isBlank()) {
            where.append(" AND p.part_code ILIKE ? ");
            args.add("%" + part_code.trim() + "%");
        }
        if (part_name != null && !part_name.isBlank()) {
            where.append(" AND p.part_name ILIKE ? ");
            args.add("%" + part_name.trim() + "%");
        }
        if (category != null && !category.isBlank()) {
            where.append(" AND p.category ILIKE ? ");
            args.add("%" + category.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "p.manufacturer_id", manufacturer_id);
        if (is_active != null && !is_active.isBlank()) {
            if ("true".equalsIgnoreCase(is_active.trim())) {
                where.append(" AND COALESCE(p.is_active, TRUE) = TRUE ");
            } else if ("false".equalsIgnoreCase(is_active.trim())) {
                where.append(" AND COALESCE(p.is_active, TRUE) = FALSE ");
            }
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM spare_part p" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList(
                "SELECT p.* FROM spare_part p" + where + " ORDER BY p.part_code LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return Result.ok(PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize()));
    }

    @GetMapping("/alerts")
    public Result<List<Map<String, Object>>> alerts() {
        return Result.ok(jdbc.queryForList(
                "SELECT * FROM spare_part WHERE stock_quantity <= min_stock"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "spare_part", null)
                        + " ORDER BY stock_quantity"));
    }

    /**
     * 配件流水（U.15.3 / LINK-U152-01：维修相关出库须可查）。
     * 可选 spare_part_id / workorder_id 过滤。
     */
    @GetMapping("/transactions")
    public Result<List<Map<String, Object>>> transactions(
            @RequestParam(required = false) UUID sparePartId,
            @RequestParam(required = false) UUID workorderId) {
        StringBuilder sql = new StringBuilder(
                "SELECT t.*, p.part_code, p.part_name, w.wo_no"
                        + " FROM spare_part_transaction t"
                        + " LEFT JOIN spare_part p ON p.id = t.spare_part_id"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "spare_part", "p")
                        + " LEFT JOIN repair_workorder w ON w.id = t.workorder_id"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "repair_workorder", "w")
                        + " WHERE 1=1"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "spare_part_transaction", "t"));
        List<Object> args = new ArrayList<>();
        if (sparePartId != null) {
            sql.append(" AND t.spare_part_id = ?::uuid");
            args.add(sparePartId);
        }
        if (workorderId != null) {
            sql.append(" AND t.workorder_id = ?::uuid");
            args.add(workorderId);
        }
        sql.append(" ORDER BY t.created_at DESC LIMIT 200");
        return Result.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    @PostMapping("/stock-in")
    @Transactional
    @OperationLog(module = "repair", description = "备件入库")
    public Result<Map<String, Object>> stockIn(@RequestBody Map<String, Object> body) {
        UUID partId = UUID.fromString(body.get("spare_part_id").toString());
        int qty = SparePartStockSupport.requirePositiveQty(body.get("quantity"));
        jdbc.update("UPDATE spare_part SET stock_quantity = COALESCE(stock_quantity,0) + ?, updated_at = NOW() WHERE id = ?::uuid", qty, partId);
        jdbc.update("INSERT INTO spare_part_transaction (id, spare_part_id, txn_type, quantity, remark) VALUES (?::uuid,?::uuid,'in',?,?)",
                UUID.randomUUID(), partId, qty, body.get("remark"));
        return Result.ok(jdbc.queryForList(
                "SELECT * FROM spare_part WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "spare_part", null), partId).get(0));
    }

    @PostMapping("/stock-out")
    @Transactional
    @OperationLog(module = "repair", description = "备件出库")
    public Result<Map<String, Object>> stockOut(@RequestBody Map<String, Object> body) {
        UUID partId = UUID.fromString(body.get("spare_part_id").toString());
        int qty = SparePartStockSupport.requirePositiveQty(body.get("quantity"));
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT part_code, stock_quantity FROM spare_part WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "spare_part", null), partId);
        if (rows.isEmpty()) throw new BizException(404, "配件档案不存在");
        int stock = SparePartStockSupport.toInt(rows.get(0).get("stock_quantity"), 0);
        SparePartStockSupport.assertStockSufficient(stock, qty, String.valueOf(rows.get(0).get("part_code")));
        int updated = jdbc.update(
                "UPDATE spare_part SET stock_quantity = COALESCE(stock_quantity,0) - ?, updated_at = NOW() WHERE id = ?::uuid AND COALESCE(stock_quantity,0) >= ?",
                qty, partId, qty);
        if (updated == 0) throw new BizException(400, "配件库存不足，无法出库");
        jdbc.update("INSERT INTO spare_part_transaction (id, spare_part_id, txn_type, quantity, workorder_id, remark) VALUES (?::uuid,?::uuid,'out',?,?::uuid,?)",
                UUID.randomUUID(), partId, qty, body.get("workorder_id"), body.get("remark"));
        return Result.ok(jdbc.queryForList(
                "SELECT * FROM spare_part WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "spare_part", null), partId).get(0));
    }
}
