package com.meis.saas.purchase.support;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * PUR-APPLY-SUSPEND-01：采购申请挂起/恢复（正交于 approval_status）。
 */
@Component
@RequiredArgsConstructor
public class PurchasePlanSuspendSupport {
    private static final Set<String> SUSPENDABLE = Set.of("pending", "in_review", "approved");

    private final JdbcTemplate jdbc;
    private final DocChangeLogService docChangeLog;

    public static boolean isSuspended(Map<String, Object> plan) {
        return plan != null && "suspended".equals(String.valueOf(plan.get("suspend_status")));
    }

    public void assertNotSuspended(Map<String, Object> plan) {
        if (isSuspended(plan)) {
            throw new BizException(400, "申请单已挂起，请先恢复");
        }
    }

    public void suspend(UUID planId, Map<String, Object> body) {
        Map<String, Object> existing = loadPlan(planId);
        if ("voided".equals(String.valueOf(existing.get("void_status")))) {
            throw new BizException(400, "已作废不可挂起");
        }
        if ("rejected".equals(String.valueOf(existing.get("approval_status")))) {
            throw new BizException(400, "已驳回不可挂起");
        }
        String approval = String.valueOf(existing.get("approval_status"));
        if (!SUSPENDABLE.contains(approval)) {
            throw new BizException(400, "当前审批状态不可挂起");
        }
        if (isSuspended(existing)) {
            return;
        }
        String reason = body == null ? null : (body.get("comment") != null
                ? String.valueOf(body.get("comment")).trim()
                : (body.get("suspend_reason") != null ? String.valueOf(body.get("suspend_reason")).trim() : null));
        if (reason == null || reason.isBlank() || "null".equalsIgnoreCase(reason)) {
            throw new BizException(400, "挂起须填写原因");
        }
        UUID userId = currentUserUuid();
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("suspend_status = 'suspended'");
        sets.add("suspended_at = NOW()");
        sets.add("suspend_reason = ?");
        args.add(reason);
        if (userId != null) {
            sets.add("suspended_by = ?::uuid");
            args.add(userId);
            sets.add("suspended_by_name = ?");
            args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "purchase_plan"), sets, args);
        args.add(planId);
        jdbc.update("UPDATE purchase_plan SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan", planId, body, "suspend_channel", "update_channel");
        docChangeLog.event("purchase", "purchase_plan", planId,
                existing.get("plan_code") != null ? String.valueOf(existing.get("plan_code")) : null,
                "suspend", OpsClientChannel.of(body), reason);
    }

    public void resume(UUID planId, Map<String, Object> body) {
        Map<String, Object> existing = loadPlan(planId);
        if (!isSuspended(existing)) {
            return;
        }
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("suspend_status = 'none'");
        sets.add("suspended_at = NULL");
        sets.add("suspended_by = NULL");
        sets.add("suspended_by_name = NULL");
        sets.add("suspend_reason = NULL");
        sets.add("suspend_channel = NULL");
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "purchase_plan"), sets, args);
        args.add(planId);
        jdbc.update("UPDATE purchase_plan SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan", planId, body, "update_channel");
        docChangeLog.event("purchase", "purchase_plan", planId,
                existing.get("plan_code") != null ? String.valueOf(existing.get("plan_code")) : null,
                "resume", OpsClientChannel.of(body), "恢复挂起");
    }

    private Map<String, Object> loadPlan(UUID planId) {
        List<Map<String, Object>> plans = jdbc.queryForList(
                "SELECT * FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                planId);
        if (plans.isEmpty()) throw new BizException(404, "plan not found");
        return plans.get(0);
    }

    private static UUID currentUserUuid() {
        String uid = com.meis.saas.common.tenant.TenantContext.getUserId();
        if (uid == null || uid.isBlank()) return null;
        try {
            return UUID.fromString(uid);
        } catch (Exception e) {
            return null;
        }
    }
}
