package com.meis.saas.repair.service;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.tenant.TenantContext;
import com.meis.saas.repair.support.SparePartStockSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REP-F-02：维修换件确认 → 备件出库扣库存 + 写 spare_part_transaction（幂等）。
 */
@Service
@RequiredArgsConstructor
public class SparePartStockService {

    private final JdbcTemplate jdbc;

    /** 对已确认进程段上尚未出库的配件明细执行出库。 */
    @Transactional
    public void stockOutConfirmedSegment(UUID workorderId, UUID segmentId) {
        if (workorderId == null || segmentId == null) return;
        if (!TableColumnCache.hasTable(jdbc, "repair_workorder_segment_part")) return;
        if (!TableColumnCache.hasTable(jdbc, "spare_part_transaction")) return;

        Map<String, Object> wo = loadWorkorder(workorderId);
        String partClause = SoftDeleteSupport.notDeletedClause(jdbc, "repair_workorder_segment_part", null);
        boolean hasTxnCol = TableColumnCache.hasColumn(jdbc, "repair_workorder_segment_part", "stock_out_txn_id");
        String sql = "SELECT * FROM repair_workorder_segment_part WHERE segment_id = ?::uuid" + partClause;
        if (hasTxnCol) {
            sql += " AND stock_out_txn_id IS NULL";
        }
        List<Map<String, Object>> parts = jdbc.queryForList(sql, segmentId);
        for (Map<String, Object> part : parts) {
            stockOutSegmentPart(part, wo);
        }
    }

    /** 幂等出库单条进程配件。已写出库 txn 则跳过。 */
    @Transactional
    public void stockOutSegmentPart(Map<String, Object> part, Map<String, Object> wo) {
        if (part == null || part.isEmpty()) return;
        Object existingTxn = part.get("stock_out_txn_id");
        if (existingTxn != null && !String.valueOf(existingTxn).isBlank()) {
            return;
        }
        Object sparePartIdObj = part.get("spare_part_id");
        if (sparePartIdObj == null || String.valueOf(sparePartIdObj).isBlank()) {
            throw new BizException(400, "配件明细未关联配件档案，无法出库");
        }
        UUID sparePartId = UUID.fromString(String.valueOf(sparePartIdObj));
        int qty = SparePartStockSupport.requirePositiveQty(part.get("quantity"));
        UUID partRowId = UUID.fromString(String.valueOf(part.get("id")));

        if (TableColumnCache.hasColumn(jdbc, "repair_workorder_segment_part", "stock_out_txn_id")) {
            List<Map<String, Object>> fresh = jdbc.queryForList(
                    "SELECT stock_out_txn_id FROM repair_workorder_segment_part WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "repair_workorder_segment_part", null),
                    partRowId);
            if (!fresh.isEmpty() && fresh.get(0).get("stock_out_txn_id") != null) {
                return;
            }
        }

        Map<String, Object> spare = jdbc.queryForList(
                "SELECT id, part_code, part_name, stock_quantity FROM spare_part WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "spare_part", null),
                sparePartId).stream().findFirst()
                .orElseThrow(() -> new BizException(404, "配件档案不存在或已删除"));

        int stock = SparePartStockSupport.toInt(spare.get("stock_quantity"), 0);
        SparePartStockSupport.assertStockSufficient(stock, qty, String.valueOf(spare.get("part_code")));

        String operator = TenantContext.getUserId();
        String operatorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, operator);
        UUID txnId = UUID.randomUUID();
        String refNo = SparePartStockSupport.buildRefNo(wo != null ? wo.get("wo_no") : part.get("wo_no"), partRowId);
        Object unitPrice = part.get("unit_price");
        Object workorderId = wo != null ? wo.get("id") : null;
        Object deviceId = firstNonNull(part.get("device_id"), wo != null ? wo.get("device_id") : null);
        Object deviceCode = firstNonNull(part.get("device_code"), wo != null ? wo.get("device_code") : null);
        Object deviceName = firstNonNull(part.get("device_name"), wo != null ? wo.get("device_name") : null);

        int updated = jdbc.update(
                "UPDATE spare_part SET stock_quantity = COALESCE(stock_quantity,0) - ?, updated_at = NOW()"
                        + " WHERE id = ?::uuid AND COALESCE(stock_quantity,0) >= ?",
                qty, sparePartId, qty);
        if (updated == 0) {
            throw new BizException(400, "配件库存不足或已被占用，无法出库（编码 "
                    + spare.get("part_code") + "，需 " + qty + "）");
        }

        StringBuilder cols = new StringBuilder("id, spare_part_id, txn_type, quantity, workorder_id, remark, ref_no");
        StringBuilder ph = new StringBuilder("?::uuid,?::uuid,'out',?,?::uuid,?,?");
        List<Object> args = new ArrayList<>();
        args.add(txnId);
        args.add(sparePartId);
        args.add(qty);
        args.add(blankToNull(workorderId));
        args.add("维修换件出库");
        args.add(refNo);
        if (TableColumnCache.hasColumn(jdbc, "spare_part_transaction", "unit_price") && unitPrice != null) {
            cols.append(", unit_price");
            ph.append(",?");
            args.add(unitPrice);
        }
        if (TableColumnCache.hasColumn(jdbc, "spare_part_transaction", "operator_id") && operator != null && !operator.isBlank()) {
            cols.append(", operator_id");
            ph.append(",?::uuid");
            args.add(operator);
        }
        if (TableColumnCache.hasColumn(jdbc, "spare_part_transaction", "segment_part_id")) {
            cols.append(", segment_part_id");
            ph.append(",?::uuid");
            args.add(partRowId);
        }
        if (TableColumnCache.hasColumn(jdbc, "spare_part_transaction", "device_id") && blankToNull(deviceId) != null) {
            cols.append(", device_id");
            ph.append(",?::uuid");
            args.add(blankToNull(deviceId));
        }
        if (TableColumnCache.hasColumn(jdbc, "spare_part_transaction", "device_code") && blankToNull(deviceCode) != null) {
            cols.append(", device_code");
            ph.append(",?");
            args.add(blankToNull(deviceCode));
        }
        if (TableColumnCache.hasColumn(jdbc, "spare_part_transaction", "device_name") && blankToNull(deviceName) != null) {
            cols.append(", device_name");
            ph.append(",?");
            args.add(blankToNull(deviceName));
        }
        if (TableColumnCache.hasColumn(jdbc, "spare_part_transaction", "created_by") && operator != null && !operator.isBlank()) {
            cols.append(", created_by");
            ph.append(",?::uuid");
            args.add(operator);
            if (TableColumnCache.hasColumn(jdbc, "spare_part_transaction", "updated_by")) {
                cols.append(", updated_by");
                ph.append(",?::uuid");
                args.add(operator);
            }
        }
        if (TableColumnCache.hasColumn(jdbc, "spare_part_transaction", "created_by_name") && operatorName != null) {
            cols.append(", created_by_name");
            ph.append(",?");
            args.add(operatorName);
            if (TableColumnCache.hasColumn(jdbc, "spare_part_transaction", "updated_by_name")) {
                cols.append(", updated_by_name");
                ph.append(",?");
                args.add(operatorName);
            }
        }
        jdbc.update("INSERT INTO spare_part_transaction (" + cols + ") VALUES (" + ph + ")", args.toArray());

        if (TableColumnCache.hasColumn(jdbc, "repair_workorder_segment_part", "stock_out_txn_id")) {
            if (TableColumnCache.hasColumn(jdbc, "repair_workorder_segment_part", "stock_out_ref")) {
                jdbc.update(
                        "UPDATE repair_workorder_segment_part SET stock_out_txn_id = ?::uuid, stock_out_ref = ? WHERE id = ?::uuid",
                        txnId, refNo, partRowId);
            } else {
                jdbc.update(
                        "UPDATE repair_workorder_segment_part SET stock_out_txn_id = ?::uuid WHERE id = ?::uuid",
                        txnId, partRowId);
            }
        }
    }

    /** 完工接口 legacy spareParts：扣库存+写流水（无 segment_part 时）。 */
    @Transactional
    public void stockOutLegacyCompletePart(UUID workorderId, Map<String, Object> p, Map<String, Object> wo) {
        Object sparePartIdObj = p.get("spare_part_id") != null ? p.get("spare_part_id") : p.get("part_id");
        if (sparePartIdObj == null) {
            throw new BizException(400, "完工配件缺少 spare_part_id");
        }
        UUID sparePartId = UUID.fromString(String.valueOf(sparePartIdObj));
        int qty = SparePartStockSupport.requirePositiveQty(p.get("quantity"));
        Map<String, Object> spare = jdbc.queryForList(
                "SELECT id, part_code, stock_quantity FROM spare_part WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "spare_part", null),
                sparePartId).stream().findFirst()
                .orElseThrow(() -> new BizException(404, "配件档案不存在或已删除"));
        int stock = SparePartStockSupport.toInt(spare.get("stock_quantity"), 0);
        SparePartStockSupport.assertStockSufficient(stock, qty, String.valueOf(spare.get("part_code")));

        String operator = TenantContext.getUserId();
        String refNo = SparePartStockSupport.buildRefNo(wo != null ? wo.get("wo_no") : null, UUID.randomUUID());
        int updated = jdbc.update(
                "UPDATE spare_part SET stock_quantity = COALESCE(stock_quantity,0) - ?, updated_at = NOW() WHERE id = ?::uuid AND COALESCE(stock_quantity,0) >= ?",
                qty, sparePartId, qty);
        if (updated == 0) {
            throw new BizException(400, "配件库存不足，无法出库（编码 " + spare.get("part_code") + "）");
        }
        jdbc.update("""
                INSERT INTO spare_part_transaction
                (id, spare_part_id, txn_type, quantity, workorder_id, remark, ref_no, unit_price, operator_id, device_id, device_code, device_name)
                VALUES (?::uuid,?::uuid,'out',?,?::uuid,?,?,?,?,?::uuid,?,?)
                """,
                UUID.randomUUID(), sparePartId, qty, workorderId, "维修完工配件出库", refNo,
                p.get("unit_price"),
                blankToNull(operator),
                blankToNull(wo != null ? wo.get("device_id") : null),
                blankToNull(wo != null ? wo.get("device_code") : null),
                blankToNull(wo != null ? wo.get("device_name") : null));
    }

    private Map<String, Object> loadWorkorder(UUID workorderId) {
        return jdbc.queryForList(
                "SELECT * FROM repair_workorder WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "repair_workorder", null), workorderId)
                .stream().findFirst().orElse(Map.of());
    }

    private static Object blankToNull(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : v;
    }

    private static Object firstNonNull(Object a, Object b) {
        return blankToNull(a) != null ? a : b;
    }
}
