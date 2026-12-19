package com.meis.saas.purchase.support;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.UUID;

/**
 * PUR-APPLY-TIMELINE-UI-01：采购申请历程聚合（DocChangeLog + 时间戳回补 + 会签进程）。
 */
@Component
@RequiredArgsConstructor
public class PurchasePlanTimelineSupport {
    private static final Map<String, String> EVENT_LABELS = Map.ofEntries(
            Map.entry("created", "创建"),
            Map.entry("draft", "草稿"),
            Map.entry("submit", "提交"),
            Map.entry("resubmit", "重新提交"),
            Map.entry("withdraw", "撤回"),
            Map.entry("accept", "受理"),
            Map.entry("return", "打回"),
            Map.entry("reject", "整单不通过"),
            Map.entry("audit_complete", "审核完成"),
            Map.entry("manual_audit", "会签进程"),
            Map.entry("manual_audit_confirm", "会签确认"),
            Map.entry("manual_audit_abort", "会签中止"),
            Map.entry("manual_audit_supersede", "会签取代"),
            Map.entry("suspend", "挂起"),
            Map.entry("resume", "恢复挂起"),
            Map.entry("confirm", "确认"),
            Map.entry("void", "作废"),
            Map.entry("phase_bargaining", "进入议价"),
            Map.entry("phase_packaged", "已组包"),
            Map.entry("phase_bidding", "进入招标"),
            Map.entry("phase_awarded", "已定标"),
            Map.entry("phase_contracted", "已签合同"),
            Map.entry("phase_accepting", "验收中"),
            Map.entry("phase_closed", "采购闭环"),
            Map.entry("phase_aborted", "采购中止")
    );

    private static final Map<String, String> PHASE_LABELS = Map.ofEntries(
            Map.entry("bargaining", "议价中"),
            Map.entry("packaged", "已组包"),
            Map.entry("bidding", "招标中"),
            Map.entry("awarded", "已定标"),
            Map.entry("contracted", "已签合同"),
            Map.entry("accepting", "验收中"),
            Map.entry("closed", "采购闭环"),
            Map.entry("aborted", "采购中止")
    );

    private final JdbcTemplate jdbc;
    private final DocChangeLogService docChangeLog;

    public Map<String, Object> build(UUID planId, Map<String, Object> plan) {
        List<Map<String, Object>> events = new ArrayList<>();
        Set<String> seenTypes = new HashSet<>();

        Set<String> dualWrittenAuditIds = new HashSet<>();
        for (Map<String, Object> row : docChangeLog.list("purchase", "purchase_plan", planId)) {
            String type = str(row.get("event_type"));
            if (type.isBlank() || "field_change".equals(type)) continue;
            // PUR-BACKFILL-01：补录草稿不进历程主轴
            if ("backfill".equals(str(row.get("entry_mode")))
                    && !"confirmed".equals(str(row.get("confirm_status")))) {
                continue;
            }
            seenTypes.add(type);
            if (type.startsWith("manual_audit_") && row.get("entity_id") != null) {
                dualWrittenAuditIds.add(str(row.get("entity_id")));
            }
            Object at = row.get("occurred_at") != null ? row.get("occurred_at") : row.get("created_at");
            String operator = firstNonBlank(str(row.get("occurred_by_name")), str(row.get("operator_name")));
            Map<String, Object> payload = new LinkedHashMap<>();
            if ("backfill".equals(str(row.get("entry_mode")))) {
                payload.put("entry_mode", "backfill");
                payload.put("recorded_at", row.get("recorded_at"));
                payload.put("confirmed_at", row.get("confirmed_at"));
            }
            events.add(event(
                    str(row.get("id")),
                    type,
                    labelOf(type),
                    at,
                    operator,
                    str(row.get("client")),
                    str(row.get("remark")),
                    "doc_log",
                    str(row.get("entity_id") != null ? row.get("entity_id") : row.get("id")),
                    payload.isEmpty() ? null : payload));
        }

        // 会签进程（逐条）：已有 L2 双写的确认/中止/取代不再叠 L3 投影，避免双条
        List<Map<String, Object>> audits = jdbc.queryForList("""
                SELECT id, auditor_name, audit_level, audit_result, opinion,
                       confirm_status, confirmed_at, created_at, created_by_name, create_channel,
                       aborted_at
                FROM biz_manual_audit_process
                WHERE entity_type = 'purchase_plan' AND entity_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", null) + """
                ORDER BY created_at ASC NULLS LAST, id ASC
                """, planId);
        for (Map<String, Object> a : audits) {
            String auditId = str(a.get("id"));
            String confirmStatus = str(a.get("confirm_status"));
            if (dualWrittenAuditIds.contains(auditId)
                    && ("confirmed".equals(confirmStatus)
                    || "aborted".equals(confirmStatus)
                    || "superseded".equals(confirmStatus))) {
                continue;
            }
            String level = str(a.get("audit_level"));
            String result = str(a.get("audit_result"));
            String remark = str(a.get("opinion"));
            String bits = "";
            if (!level.isBlank()) bits += "级别：" + level;
            if (!result.isBlank()) bits += (bits.isEmpty() ? "" : " · ") + "结果：" + resultLabel(result);
            if ("confirmed".equals(confirmStatus)) {
                bits += (bits.isEmpty() ? "" : " · ") + "已确认";
            } else if ("aborted".equals(confirmStatus)) {
                bits += (bits.isEmpty() ? "" : " · ") + "已中止";
            } else if ("superseded".equals(confirmStatus)) {
                bits += (bits.isEmpty() ? "" : " · ") + "已取代";
            }
            if (!bits.isBlank()) {
                remark = remark.isBlank() ? bits : bits + " · " + remark;
            }
            Object at = a.get("confirmed_at") != null ? a.get("confirmed_at")
                    : (a.get("aborted_at") != null ? a.get("aborted_at") : a.get("created_at"));
            events.add(event(
                    "audit-" + auditId,
                    "manual_audit",
                    "会签进程",
                    at,
                    firstNonBlank(str(a.get("auditor_name")), str(a.get("created_by_name"))),
                    str(a.get("create_channel")),
                    remark,
                    "manual_audit",
                    auditId,
                    null));
        }

        // 历史回补：有时间戳但无对应 DocChangeLog
        synthesize(events, seenTypes, "created", "创建", plan.get("created_at"),
                str(plan.get("created_by_name")), null, "创建申请单");
        if ("submitted".equals(str(plan.get("submit_status"))) || "withdrawn".equals(str(plan.get("submit_status")))
                || List.of("pending", "in_review", "approved", "rejected").contains(str(plan.get("approval_status")))) {
            // 无 submitted_at：用受理/驳回/通过/更新时间近似仅当完全无 submit 日志
            if (!seenTypes.contains("submit")) {
                Object approx = firstNonNull(plan.get("accepted_at"), plan.get("approved_at"),
                        plan.get("rejected_at"), plan.get("updated_at"), plan.get("created_at"));
                synthesize(events, seenTypes, "submit", "提交", approx,
                        str(plan.get("applicant_name")), null, "历史回补（无提交日志）");
            }
        }
        synthesize(events, seenTypes, "accept", "受理", plan.get("accepted_at"),
                str(plan.get("accepted_by_name")), str(plan.get("accept_channel")), null);
        synthesize(events, seenTypes, "audit_complete", "审核完成", plan.get("approved_at"),
                str(plan.get("approved_by_name")), null, null);
        if ("rejected".equals(str(plan.get("approval_status")))) {
            synthesize(events, seenTypes, "reject", "整单不通过/驳回", plan.get("rejected_at"),
                    str(plan.get("rejected_by_name")), null, str(plan.get("reject_reason")));
        }
        synthesize(events, seenTypes, "suspend", "挂起", plan.get("suspended_at"),
                str(plan.get("suspended_by_name")), str(plan.get("suspend_channel")),
                str(plan.get("suspend_reason")));
        synthesize(events, seenTypes, "confirm", "确认", plan.get("confirmed_at"),
                str(plan.get("confirmed_by_name")), str(plan.get("confirm_channel")), null);
        synthesize(events, seenTypes, "void", "作废", plan.get("voided_at"),
                str(plan.get("voided_by_name")), str(plan.get("void_channel")), null);

        String phase = str(plan.get("purchase_phase"));
        if (!phase.isBlank() && !"none".equals(phase) && !seenTypes.contains("phase_" + phase)) {
            synthesize(events, seenTypes, "phase_" + phase, "进入" + PHASE_LABELS.getOrDefault(phase, phase),
                    plan.get("updated_at"), null, null, "当前采购阶段（历史回补）");
        }

        events.sort(Comparator
                .comparing((Map<String, Object> e) -> String.valueOf(e.getOrDefault("occurred_at", "")),
                        Comparator.nullsLast(String::compareTo))
                .thenComparing(e -> str(e.get("id"))));

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("plan_code", plan.get("plan_code"));
        summary.put("flow_stage_label", null);
        PurchasePageQueries.enrichFlowStageLabel(plan);
        summary.put("flow_stage_label", plan.get("flow_stage_label"));
        summary.put("submit_status", plan.get("submit_status"));
        summary.put("accept_status", plan.get("accept_status"));
        summary.put("approval_status", plan.get("approval_status"));
        summary.put("purchase_phase", phase);
        summary.put("purchase_phase_label", PHASE_LABELS.getOrDefault(phase, "未进入采购"));
        summary.put("suspend_status", plan.get("suspend_status"));
        summary.put("void_status", plan.get("void_status"));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("summary", summary);
        data.put("events", events);
        return data;
    }

    /** 写 DocChangeLog（写路径调用）；phase 变更用 phase_* */
    public void logEvent(UUID planId, String planCode, String eventType, String client, String remark) {
        docChangeLog.event("purchase", "purchase_plan", planId, planCode, eventType, client, remark);
    }

    /** 会签双写：挂进程行 entity_id（PLT-BIZ-EVENT-01）。 */
    public void logEventRef(UUID planId, String planCode, String eventType,
                            UUID processId, String client, String remark) {
        docChangeLog.eventRef("purchase", "purchase_plan", planId, planCode, eventType,
                "biz_manual_audit_process", processId, client, remark);
    }

    public static String phaseEventType(String phase) {
        return "phase_" + phase;
    }

    public static String phaseRemark(String phase) {
        return "采购阶段 → " + PHASE_LABELS.getOrDefault(phase, phase);
    }

    private void synthesize(List<Map<String, Object>> events, Set<String> seenTypes,
                            String type, String label, Object at, String operator,
                            String client, String remark) {
        if (at == null || seenTypes.contains(type)) return;
        seenTypes.add(type);
        events.add(event("syn-" + type, type, label, at, operator, client,
                remark == null || remark.isBlank() ? "历史回补" : remark,
                "synthesized", null, null));
    }

    private static Map<String, Object> event(String id, String type, String label, Object at,
                                             String operator, String client, String remark,
                                             String refType, String refId, Map<String, Object> payload) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("event_type", type);
        m.put("event_type_label", label);
        m.put("occurred_at", at);
        m.put("operator_name", blankToNull(operator));
        m.put("client", blankToNull(client));
        m.put("remark", blankToNull(remark));
        m.put("ref_type", refType);
        m.put("ref_id", blankToNull(refId));
        m.put("payload", payload);
        m.put("synthesized", "synthesized".equals(refType));
        boolean backfill = payload != null && "backfill".equals(String.valueOf(payload.get("entry_mode")));
        m.put("backfill", backfill);
        return m;
    }

    private static String labelOf(String type) {
        return EVENT_LABELS.getOrDefault(type, type);
    }

    private static String resultLabel(String result) {
        return switch (result) {
            case "passed" -> "通过";
            case "rejected" -> "不通过";
            case "record_only" -> "仅记录";
            default -> result;
        };
    }

    private static String str(Object v) {
        return v == null || "null".equalsIgnoreCase(String.valueOf(v)) ? "" : String.valueOf(v).trim();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b;
    }

    private static Object firstNonNull(Object... vals) {
        for (Object v : vals) if (v != null) return v;
        return null;
    }
}
