package com.meis.saas.common.persistence;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** PLT-LIST-AUDIT-01：发生方式 realtime / backfill。 */
public final class RecordModeSupport {
    public static final String REALTIME = "realtime";
    public static final String BACKFILL = "backfill";

    private RecordModeSupport() {}

    public static String resolve(Map<String, Object> body) {
        if (body == null) return REALTIME;
        Object raw = body.get("record_mode");
        if (raw != null && BACKFILL.equalsIgnoreCase(String.valueOf(raw).trim())) return BACKFILL;
        Object fromHistory = body.get("fromHistory");
        if (fromHistory == null) fromHistory = body.get("from_history");
        if (truthy(fromHistory) || truthy(body.get("backfill_mode"))) return BACKFILL;
        return REALTIME;
    }

    public static void applyInsert(Set<String> cols, Map<String, Object> body) {
        if (cols == null || body == null || !cols.contains("record_mode")) return;
        body.put("record_mode", resolve(body));
    }

    public static void stamp(JdbcTemplate jdbc, String table, UUID id, Map<String, Object> body) {
        if (jdbc == null || table == null || id == null) return;
        Set<String> cols = TableColumnCache.columns(jdbc, table);
        if (!cols.contains("record_mode")) return;
        jdbc.update("UPDATE " + table + " SET record_mode = ? WHERE id = ?::uuid", resolve(body), id);
    }

    public static void markPlanHasBackfill(JdbcTemplate jdbc, UUID planId) {
        if (jdbc == null || planId == null) return;
        Set<String> cols = TableColumnCache.columns(jdbc, "purchase_plan");
        if (!cols.contains("has_backfill")) return;
        jdbc.update("UPDATE purchase_plan SET has_backfill = 1 WHERE id = ?::uuid", planId);
    }

    private static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        String s = String.valueOf(v).trim();
        return "1".equals(s) || "true".equalsIgnoreCase(s) || "yes".equalsIgnoreCase(s);
    }
}
