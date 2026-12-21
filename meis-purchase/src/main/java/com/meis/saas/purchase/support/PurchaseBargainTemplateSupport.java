package com.meis.saas.purchase.support;

import com.meis.saas.common.doc.BizWordTemplateSupport;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.master.SupplierResolveSupport;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;

/** PUR-BARGAIN-TPL-01 / PUR-BARGAIN-SUP-01：议价供应商补录 + Word 套打。 */
@Component
@RequiredArgsConstructor
public class PurchaseBargainTemplateSupport {
    private static final String SUP_TABLE = "purchase_plan_item_bargain_supplier";

    private final JdbcTemplate jdbc;
    private final SupplierResolveSupport supplierResolveSupport;

    public List<Map<String, Object>> listSuppliers(UUID planItemId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT * FROM purchase_plan_item_bargain_supplier
                WHERE plan_item_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, SUP_TABLE, null)
                + " ORDER BY sort_order ASC, created_at ASC", planItemId);
        for (Map<String, Object> row : rows) {
            if (row.get("supplier_id") != null) continue;
            String name = PurchaseBargainSupplierRules.normalizeName(row.get("supplier_name"));
            if (name == null) continue;
            Map<String, Object> hit = supplierResolveSupport.findActiveSupplierByName(name);
            if (hit != null) row.put("supplier_id", hit.get("id"));
        }
        return rows;
    }

    public Map<String, Object> loadBargainBundle(UUID planItemId) {
        var rows = jdbc.queryForList("""
                SELECT i.id, i.plan_id, i.order_no, i.device_name, i.specification, i.unit, i.quantity,
                       i.estimated_price, i.bargain_meeting_location, i.bargain_meeting_time,
                       i.bargain_participant_depts, i.bargain_dept_opinion, i.bargain_meeting_content,
                       i.bargain_meeting_conclusion, i.bargain_at, i.bargain_by_name,
                       i.bargain_record_url, i.bargain_review_result, i.bargain_review_comment,
                       i.bargain_reviewed_at, i.bargain_reviewed_by_name,
                       i.bargain_lock_status, i.bargain_locked_at, i.bargain_locked_by_name,
                       p.plan_code, d.dept_name
                FROM purchase_plan_item i
                JOIN purchase_plan p ON p.id = i.plan_id
                LEFT JOIN department d ON d.id = p.dept_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "department", "d") + """
                WHERE i.id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"), planItemId);
        if (rows.isEmpty()) throw new BizException(404, "明细不存在");
        Map<String, Object> out = new LinkedHashMap<>(rows.get(0));
        out.put("suppliers", listSuppliers(planItemId));
        return out;
    }

    @SuppressWarnings("unchecked")
    public void replaceSuppliers(UUID planItemId, Map<String, Object> itemMeta, Object suppliersRaw, String client) {
        String ch = client != null && !client.isBlank() ? client : "web";
        var oldRows = jdbc.queryForList(
                "SELECT id FROM purchase_plan_item_bargain_supplier WHERE plan_item_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, SUP_TABLE, null),
                planItemId);
        for (Map<String, Object> old : oldRows) {
            if (old.get("id") == null) continue;
            SoftDeleteSupport.softDelete(jdbc, SUP_TABLE, String.valueOf(old.get("id")), ch);
        }
        if (!(suppliersRaw instanceof List<?> list) || list.isEmpty()) return;
        String planCode = str(itemMeta.get("plan_code"));
        String orderNo = str(itemMeta.get("order_no"));
        UUID planId = uuidOrNull(itemMeta.get("plan_id"));
        int order = 1;
        int kept = 0;
        Map<String, SupplierResolveSupport.Resolved> cache = new LinkedHashMap<>();
        for (Object raw : list) {
            if (!(raw instanceof Map<?, ?> m)) continue;
            Map<String, Object> row = (Map<String, Object>) m;
            String name = PurchaseBargainSupplierRules.normalizeName(row.get("supplier_name"));
            if (name == null) continue;
            if (name.length() > 200) throw new BizException(400, "供应商名称不能超过 200 字");
            if (kept >= 5) throw new BizException(400, "供应商补录最多 5 家");
            SupplierResolveSupport.Resolved cached = cache.get(name);
            SupplierResolveSupport.Resolved resolved = cached != null ? cached : supplierResolveSupport.resolveOrCreate(
                    uuidOrNullQuiet(row.get("supplier_id")),
                    name,
                    str(row.get("contact_name")),
                    str(row.get("contact_phone")),
                    ch);
            cache.put(name, resolved);
            UUID id = UUID.randomUUID();
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, SUP_TABLE, audit);
            jdbc.update("""
                    INSERT INTO purchase_plan_item_bargain_supplier (
                      id, plan_item_id, plan_id, plan_code, order_no, sort_order,
                      supplier_id, supplier_name, contact_name, contact_phone, quoted_price, brand_model, remark,
                      created_by, created_by_name, is_deleted
                    ) VALUES (
                      ?::uuid, ?::uuid, ?::uuid, ?, ?, ?,
                      ?::uuid, ?, ?, ?, ?, ?, ?,
                      ?::uuid, ?, 0
                    )
                    """,
                    id, planItemId, planId, planCode, orderNo, order++,
                    resolved.id(),
                    resolved.name(),
                    str(row.get("contact_name")),
                    str(row.get("contact_phone")),
                    toDecimal(row.get("quoted_price")),
                    str(row.get("brand_model")),
                    str(row.get("remark")),
                    audit.get("created_by"), audit.get("created_by_name"));
            SoftDeleteSupport.applyChannels(jdbc, SUP_TABLE, id,
                    Map.of("client", client != null ? client : "web"), "create_channel");
            kept++;
        }
    }

    public byte[] exportWord(UUID planItemId) {
        Map<String, Object> row = loadBargainBundle(planItemId);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> suppliers = row.get("suppliers") instanceof List<?> list
                ? (List<Map<String, Object>>) list : List.of();
        List<Map.Entry<String, String>> fields = new ArrayList<>();
        fields.add(Map.entry("计划编号", Objects.toString(row.get("plan_code"), "")));
        fields.add(Map.entry("订单号", Objects.toString(row.get("order_no"), "")));
        fields.add(Map.entry("申请科室", Objects.toString(row.get("dept_name"), "")));
        fields.add(Map.entry("设备名称", Objects.toString(row.get("device_name"), "")));
        fields.add(Map.entry("规格型号", Objects.toString(row.get("specification"), "")));
        fields.add(Map.entry("数量", Objects.toString(row.get("quantity"), "")));
        fields.add(Map.entry("单位", Objects.toString(row.get("unit"), "")));
        fields.add(Map.entry("预计单价", Objects.toString(row.get("estimated_price"), "")));
        fields.add(Map.entry("会议地点", Objects.toString(row.get("bargain_meeting_location"), "")));
        fields.add(Map.entry("会议时间", Objects.toString(row.get("bargain_meeting_time"), "")));
        fields.add(Map.entry("参与部门", Objects.toString(row.get("bargain_participant_depts"), "")));
        fields.add(Map.entry("设备科意见", Objects.toString(row.get("bargain_dept_opinion"), "")));
        fields.add(Map.entry("会议内容", Objects.toString(row.get("bargain_meeting_content"), "")));
        fields.add(Map.entry("会议结论", Objects.toString(row.get("bargain_meeting_conclusion"), "")));
        StringBuilder supplierText = new StringBuilder();
        int i = 1;
        for (Map<String, Object> s : suppliers) {
            if (supplierText.length() > 0) supplierText.append("\n");
            supplierText.append(i++).append(". ")
                    .append(Objects.toString(s.get("supplier_name"), ""))
                    .append(" / ")
                    .append(Objects.toString(s.get("brand_model"), ""))
                    .append(" / 报价 ")
                    .append(Objects.toString(s.get("quoted_price"), ""))
                    .append(" / ")
                    .append(Objects.toString(s.get("contact_name"), ""))
                    .append(" ")
                    .append(Objects.toString(s.get("contact_phone"), ""));
        }
        fields.add(Map.entry("供应商明细", supplierText.toString()));
        return BizWordTemplateSupport.exportOrFallback(jdbc, "purchase_bargain", "设备购置询价议价会议记录", fields);
    }

    public static String channelOf(Map<String, Object> body) {
        return OpsClientChannel.of(body != null ? body : Map.of());
    }

    private static BigDecimal toDecimal(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        try {
            return new BigDecimal(s);
        } catch (Exception e) {
            throw new BizException(400, "报价须为数字");
        }
    }

    private static UUID uuidOrNull(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        return UUID.fromString(s);
    }

    private static UUID uuidOrNullQuiet(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String str(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }
}
