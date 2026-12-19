package com.meis.saas.common.persistence;

import java.util.List;
import java.util.Map;

/**
 * PLT-LIST-AUDIT-01：列表操作快照。只读本行已落库列，禁止再查事件表。
 */
public final class ListAuditSupport {
    private ListAuditSupport() {}

    public static void enrichAll(List<Map<String, Object>> rows) {
        if (rows == null) return;
        for (Map<String, Object> row : rows) enrich(row);
    }

    public static void enrich(Map<String, Object> row) {
        if (row == null) return;
        if (blank(row.get("record_mode"))) {
            row.put("record_mode", "realtime");
        }
        Object operator = firstNonBlank(row.get("updated_by_name"), row.get("created_by_name"));
        if (operator != null) row.put("operate_by_name", operator);
        Object at = row.get("updated_at") != null ? row.get("updated_at") : row.get("created_at");
        if (at != null) row.put("operate_at", at);
        Object channel = firstNonBlank(row.get("update_channel"), row.get("create_channel"));
        if (channel != null) row.put("operate_channel", channel);
        if (row.containsKey("has_backfill") && row.get("has_backfill") == null) {
            row.put("has_backfill", 0);
        }
    }

    private static Object firstNonBlank(Object a, Object b) {
        if (!blank(a)) return a;
        if (!blank(b)) return b;
        return null;
    }

    private static boolean blank(Object v) {
        if (v == null) return true;
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s);
    }
}
