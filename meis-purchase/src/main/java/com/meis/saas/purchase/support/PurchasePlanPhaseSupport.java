package com.meis.saas.purchase.support;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * PUR-APPLY-STATUS-FIELDS-01：采购下游阶段（仅系统写路径推进，防悬空默认 none）。
 */
@Component
@RequiredArgsConstructor
public class PurchasePlanPhaseSupport {
    /** 阶段序：只允许前进或同级刷新，aborted/closed 为终态旁路 */
    private static final Map<String, Integer> ORDER = Map.ofEntries(
            Map.entry("none", 0),
            Map.entry("bargaining", 1),
            Map.entry("packaged", 2),
            Map.entry("bidding", 3),
            Map.entry("awarded", 4),
            Map.entry("contracted", 5),
            Map.entry("accepting", 6),
            Map.entry("closed", 7),
            Map.entry("aborted", 8)
    );

    private final JdbcTemplate jdbc;
    private final PurchasePlanTimelineSupport timelineSupport;

    public void advance(UUID planId, String phase) {
        if (planId == null || phase == null || phase.isBlank()) return;
        String target = phase.trim();
        if (!ORDER.containsKey(target)) return;
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT purchase_phase, plan_code FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                planId);
        if (rows.isEmpty()) return;
        String current = String.valueOf(rows.get(0).getOrDefault("purchase_phase", "none"));
        if ("aborted".equals(current) || "closed".equals(current)) {
            if (!"aborted".equals(target) && !"closed".equals(target)) return;
        }
        int cur = ORDER.getOrDefault(current, 0);
        int next = ORDER.getOrDefault(target, 0);
        // aborted 可随时写入；其余仅前进；同级不重复写日志
        if (!"aborted".equals(target) && next < cur) return;
        if (target.equals(current)) return;
        jdbc.update("UPDATE purchase_plan SET purchase_phase = ?, updated_at = NOW() WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                target, planId);
        // PUR-APPLY-TIMELINE-UI-01：下游阶段写入历程
        String planCode = rows.get(0).get("plan_code") != null
                ? String.valueOf(rows.get(0).get("plan_code")) : null;
        timelineSupport.logEvent(planId, planCode,
                PurchasePlanTimelineSupport.phaseEventType(target),
                "web",
                PurchasePlanTimelineSupport.phaseRemark(target));
    }
}
