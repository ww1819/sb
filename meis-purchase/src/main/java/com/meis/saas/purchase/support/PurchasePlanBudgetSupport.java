package com.meis.saas.purchase.support;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * AST-LC-DURATION-FILL-03：申请预算来源/核验/占用历程打点（只写 Doc，不改金额/不建池）。
 */
@Service
@RequiredArgsConstructor
public class PurchasePlanBudgetSupport {
    private static final String TABLE = "purchase_plan";
    private static final Set<String> EVENTS = Set.of("budget_source", "budget_verify", "budget_occupy");

    private final JdbcTemplate jdbc;
    private final DocChangeLogService docChangeLog;

    @Transactional
    public Map<String, Object> write(UUID id, String eventType, Map<String, Object> body) {
        String et = eventType == null ? "" : eventType.trim();
        if (!EVENTS.contains(et)) {
            throw new BizException(400, "不支持的预算历程事件：" + et);
        }
        Map<String, Object> plan = load(id);
        if ("voided".equals(str(plan.get("void_status")))) {
            throw new BizException(400, "已作废不可记预算历程");
        }
        String client = OpsClientChannel.of(body);
        String remark = remarkOf(et, plan, body);
        docChangeLog.event("purchase", TABLE, id, str(plan.get("plan_code")), et, client, remark);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(), "update_channel");
        return load(id);
    }

    private String remarkOf(String et, Map<String, Object> plan, Map<String, Object> body) {
        if (body != null && body.get("remark") != null && !String.valueOf(body.get("remark")).isBlank()) {
            return String.valueOf(body.get("remark")).trim();
        }
        String annual = str(plan.get("in_annual_budget"));
        String year = str(plan.get("budget_year"));
        String subject = str(plan.get("budget_subject"));
        String occupied = str(plan.get("budget_occupied_amount"));
        String total = str(plan.get("total_budget"));
        String snap = "年度内=" + nz(annual)
                + " 预算年=" + nz(year)
                + " 科目=" + nz(subject)
                + " 占用=" + nz(occupied)
                + " 总额=" + nz(total);
        return switch (et) {
            case "budget_source" -> "预算来源 " + snap;
            case "budget_verify" -> "预算核验 " + snap;
            case "budget_occupy" -> "预算占用 " + snap;
            default -> et + " " + snap;
        };
    }

    private Map<String, Object> load(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "申请单不存在");
        return rows.get(0);
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String nz(String s) {
        return s == null || s.isBlank() || "null".equalsIgnoreCase(s) ? "—" : s;
    }
}
