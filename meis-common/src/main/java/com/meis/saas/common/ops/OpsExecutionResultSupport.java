package com.meis.saas.common.ops;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

/**
 * OPS-PERF-01 / 约定包 §5.20：执行明细 results 本单批量装载，禁止行级 N+1。
 */
public final class OpsExecutionResultSupport {
    private OpsExecutionResultSupport() {}

    /**
     * @param resultTable 如 maintenance_execution_result
     * @param items       明细行（须含 id）；写入 key {@code results}
     */
    public static void attachResults(JdbcTemplate jdbc, String resultTable, List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) return;
        List<UUID> ids = new ArrayList<>();
        Map<String, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> item : items) {
            if (item == null || item.get("id") == null) {
                item.put("results", List.of());
                continue;
            }
            UUID id;
            try {
                id = item.get("id") instanceof UUID u ? u : UUID.fromString(item.get("id").toString());
            } catch (IllegalArgumentException e) {
                item.put("results", List.of());
                continue;
            }
            String key = id.toString();
            if (!byId.containsKey(key)) {
                ids.add(id);
                byId.put(key, item);
            }
            item.put("results", List.of()); // 先占位，下面批量覆盖
        }
        if (ids.isEmpty()) return;

        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?::uuid"));
        String orderBy = hasSortOrder(jdbc, resultTable)
                ? " ORDER BY sort_order NULLS LAST, created_at"
                : " ORDER BY created_at";
        List<Map<String, Object>> all;
        try {
            all = jdbc.queryForList(
                    "SELECT * FROM " + resultTable + " WHERE execution_item_id IN (" + placeholders + ")"
                            + SoftDeleteSupport.notDeletedClause(jdbc, resultTable, null)
                            + orderBy,
                    ids.toArray());
        } catch (Exception e) {
            return;
        }

        Map<String, List<Map<String, Object>>> grouped = new HashMap<>();
        for (Map<String, Object> r : all) {
            if (r.get("execution_item_id") == null) continue;
            String iid = UUID.fromString(r.get("execution_item_id").toString()).toString();
            grouped.computeIfAbsent(iid, k -> new ArrayList<>()).add(r);
        }
        for (Map.Entry<String, Map<String, Object>> e : byId.entrySet()) {
            e.getValue().put("results", grouped.getOrDefault(e.getKey(), List.of()));
        }
    }

    private static boolean hasSortOrder(JdbcTemplate jdbc, String table) {
        try {
            return com.meis.saas.common.persistence.TableColumnCache.hasColumn(jdbc, table, "sort_order");
        } catch (Exception e) {
            return false;
        }
    }
}
