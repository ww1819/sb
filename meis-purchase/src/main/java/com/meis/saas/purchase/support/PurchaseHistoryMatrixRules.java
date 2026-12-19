package com.meis.saas.purchase.support;

import java.util.List;
import java.util.Map;

/** PUR-HIST-PERF-01：台份矩阵格子文案。 */
public final class PurchaseHistoryMatrixRules {
    private PurchaseHistoryMatrixRules() {}

    public static String stageCell(String stage, Map<String, Object> slot, List<Map<String, Object>> docs) {
        if ("pre_ledger".equals(stage)) {
            String preNo = str(slot == null ? null : slot.get("pre_no"));
            return preNo == null ? "—" : preNo;
        }
        if ("entry".equals(stage)) {
            String label = deviceLabel(slot);
            return label == null ? "—" : label;
        }
        if (docs == null || docs.isEmpty()) return "缺失";
        String docNo = str(docs.get(0).get("doc_no"));
        if (docNo == null) docNo = str(docs.get(0).get("label"));
        if (docs.size() == 1) return docNo == null ? "已有单据" : docNo;
        return (docNo == null ? "已有单据" : docNo) + " 等" + docs.size() + "张";
    }

    public static String deviceLabel(Map<String, Object> slot) {
        if (slot == null) return null;
        String code = str(slot.get("device_code"));
        String name = str(slot.get("device_name"));
        if (code == null && name == null) return null;
        return ((code == null ? "" : code) + " " + (name == null ? "" : name)).trim();
    }

    public static boolean skeletonDetail(String detail) {
        return detail != null && "skeleton".equalsIgnoreCase(detail.trim());
    }

    /** 按台份编号、序列号、资产编码或预台账单号命中时，打开后直接展开该台。 */
    public static boolean autoExpandSlot(String keyword, Map<String, Object> slot) {
        if (keyword == null || keyword.isBlank() || slot == null) return false;
        String kw = keyword.trim();
        return eqIgnore(kw, slot.get("slot_no"))
                || eqIgnore(kw, slot.get("serial_number"))
                || eqIgnore(kw, slot.get("device_code"))
                || eqIgnore(kw, slot.get("pre_no"));
    }

    private static boolean eqIgnore(String kw, Object v) {
        String s = str(v);
        return s != null && s.equalsIgnoreCase(kw);
    }

    private static String str(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }
}
