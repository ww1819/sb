package com.meis.saas.purchase.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * PUR-APPLY-ACCEPT-01：受理固化与打回/受理填报快照。
 */
@Component
@RequiredArgsConstructor
public class PurchasePlanAcceptSupport {
    private final JdbcTemplate jdbc;
    private final DocChangeLogService docChangeLog;
    private final ObjectMapper objectMapper;

    public static boolean isAccepted(Map<String, Object> plan) {
        return plan != null && "accepted".equals(String.valueOf(plan.get("accept_status")));
    }

    /** 已提交（审批中）且未受理 */
    public static boolean isSubmittedUnaccepted(Map<String, Object> plan) {
        if (plan == null) return false;
        if ("voided".equals(String.valueOf(plan.get("void_status")))) return false;
        if ("confirmed".equals(String.valueOf(plan.get("apply_confirm_status")))) return false;
        if (isAccepted(plan)) return false;
        return "pending".equals(String.valueOf(plan.get("approval_status")));
    }

    public void assertAccepted(Map<String, Object> plan) {
        if (!isAccepted(plan)) {
            throw new BizException(400, "请先受理");
        }
    }

    public void assertSubmittedUnaccepted(Map<String, Object> plan, String actionLabel) {
        if (isAccepted(plan)) {
            throw new BizException(400, "申请单已受理，不可" + actionLabel);
        }
        if (!isSubmittedUnaccepted(plan)) {
            throw new BizException(400, "仅已提交且未受理的申请单可" + actionLabel);
        }
    }

    public void insertSnapshot(UUID planId, String snapshotType, Map<String, Object> body) {
        Map<String, Object> plan = loadPlan(planId);
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT * FROM purchase_plan_item WHERE plan_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null),
                planId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("master", plan);
        payload.put("items", items);
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new BizException(500, "生成填报快照失败");
        }
        UUID id = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, "purchase_plan_fill_snapshot", row);
        String channel = OpsClientChannel.of(body);
        jdbc.update("""
                INSERT INTO purchase_plan_fill_snapshot
                (id, plan_id, plan_code, snapshot_type, payload, create_channel,
                 created_by, created_by_name, is_deleted)
                VALUES (?::uuid, ?::uuid, ?, ?, ?::jsonb, ?, ?::uuid, ?, 0)
                """,
                id,
                planId,
                plan.get("plan_code"),
                snapshotType,
                json,
                channel,
                row.get("created_by"),
                row.get("created_by_name"));
        docChangeLog.event("purchase", "purchase_plan", planId,
                plan.get("plan_code") != null ? String.valueOf(plan.get("plan_code")) : null,
                snapshotType, channel, "accept".equals(snapshotType) ? "受理固化填报" : "打回保留填报快照");
    }

    public void accept(UUID planId, Map<String, Object> body) {
        Map<String, Object> existing = loadPlan(planId);
        if (isAccepted(existing)) {
            return;
        }
        assertSubmittedUnaccepted(existing, "受理");
        insertSnapshot(planId, "accept", body);
        UUID userId = currentUserUuid();
        List<String> sets = new java.util.ArrayList<>();
        List<Object> args = new java.util.ArrayList<>();
        sets.add("accept_status = 'accepted'");
        sets.add("accepted_at = NOW()");
        if (userId != null) {
            sets.add("accepted_by = ?::uuid");
            args.add(userId);
            sets.add("accepted_by_name = ?");
            args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "purchase_plan"), sets, args);
        args.add(planId);
        jdbc.update("UPDATE purchase_plan SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan", planId, body, "accept_channel", "update_channel");
    }

    /** 打回：清空受理态（快照由调用方先写入） */
    public void clearAcceptOnReturn(UUID planId, List<String> sets, List<Object> args) {
        sets.add("accept_status = 'none'");
        sets.add("accepted_at = NULL");
        sets.add("accepted_by = NULL");
        sets.add("accepted_by_name = NULL");
        sets.add("accept_channel = NULL");
    }

    public List<Map<String, Object>> listSnapshots(UUID planId) {
        return jdbc.queryForList("""
                SELECT id, plan_id, plan_code, snapshot_type, created_at, created_by, created_by_name, create_channel
                FROM purchase_plan_fill_snapshot
                WHERE plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_fill_snapshot", null) + """
                 ORDER BY created_at DESC NULLS LAST
                """, planId);
    }

    public Map<String, Object> getSnapshot(UUID planId, UUID snapshotId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, plan_id, plan_code, snapshot_type, payload, created_at, created_by, created_by_name, create_channel
                FROM purchase_plan_fill_snapshot
                WHERE id = ?::uuid AND plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_fill_snapshot", null),
                snapshotId, planId);
        if (rows.isEmpty()) throw new BizException(404, "快照不存在");
        Map<String, Object> row = rows.get(0);
        Object payload = row.get("payload");
        if (payload instanceof Map<?, ?>) {
            // already parsed
        } else if (payload != null) {
            try {
                String raw = payload instanceof String s ? s : String.valueOf(payload);
                // PGobject / jsonb 字符串
                if (payload.getClass().getName().contains("PGobject")) {
                    var m = payload.getClass().getMethod("getValue");
                    Object val = m.invoke(payload);
                    raw = val != null ? String.valueOf(val) : raw;
                }
                row.put("payload", objectMapper.readValue(raw, Map.class));
            } catch (Exception ignored) {
                // keep raw
            }
        }
        return row;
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
