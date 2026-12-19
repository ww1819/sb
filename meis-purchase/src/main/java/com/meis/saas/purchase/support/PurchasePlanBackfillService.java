package com.meis.saas.purchase.support;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * PUR-BACKFILL-01 路径 A：申请单补录历史节点（L2 草稿→确认锁）。
 */
@Service
@RequiredArgsConstructor
public class PurchasePlanBackfillService {
    private static final Set<String> ALLOWED = Set.of(
            "created", "submit", "withdraw", "accept", "return", "reject",
            "audit_complete", "suspend", "resume", "confirm", "void",
            "phase_bargaining", "phase_packaged", "phase_bidding", "phase_awarded",
            "phase_contracted", "phase_accepting", "phase_closed", "phase_aborted",
            "manual_audit_confirm", "manual_audit_abort");

    private final JdbcTemplate jdbc;
    private final DocChangeLogService docChangeLog;
    private final PurchaseUnitSlotService unitSlotService;

    public List<Map<String, Object>> listDrafts(UUID planId) {
        assertPlan(planId);
        return jdbc.queryForList("""
                SELECT * FROM sys_doc_change_log
                WHERE module = 'purchase' AND doc_type = 'purchase_plan' AND doc_id = ?::uuid
                  AND COALESCE(entry_mode, 'realtime') = 'backfill'
                ORDER BY created_at DESC NULLS LAST, id DESC
                """, planId);
    }

    @Transactional
    public Map<String, Object> create(UUID planId, Map<String, Object> body) {
        Map<String, Object> plan = assertPlan(planId);
        String eventType = requireEventType(body.get("event_type"));
        Instant occurredAt = parseInstant(body.get("occurred_at"));
        if (occurredAt == null) throw new BizException(400, "请填写事件实际发生时间");
        UUID occurredBy = parseUuid(body.get("occurred_by"));
        String occurredName = str(body.get("occurred_by_name"));
        if (occurredBy != null && (occurredName == null || occurredName.isBlank())) {
            occurredName = SoftDeleteSupport.resolveUserDisplayName(jdbc, occurredBy);
        }
        String remark = str(body.get("remark"));
        if (remark == null || remark.isBlank()) remark = "补录";
        else if (!remark.contains("补录")) remark = "补录 · " + remark;
        UUID id = docChangeLog.insertBackfillDraft(
                "purchase", "purchase_plan", planId, str(plan.get("plan_code")),
                eventType, occurredAt, occurredBy, occurredName,
                OpsClientChannel.of(body), remark);
        return load(id, planId);
    }

    @Transactional
    public Map<String, Object> updateDraft(UUID planId, UUID logId, Map<String, Object> body) {
        Map<String, Object> row = load(logId, planId);
        assertDraft(row);
        Instant occurredAt = parseInstant(body.get("occurred_at"));
        if (occurredAt == null) throw new BizException(400, "请填写事件实际发生时间");
        UUID occurredBy = body.containsKey("occurred_by")
                ? parseUuid(body.get("occurred_by"))
                : parseUuid(row.get("occurred_by"));
        String occurredName = body.containsKey("occurred_by_name")
                ? str(body.get("occurred_by_name"))
                : str(row.get("occurred_by_name"));
        if (occurredBy != null && (occurredName == null || occurredName.isBlank())) {
            occurredName = SoftDeleteSupport.resolveUserDisplayName(jdbc, occurredBy);
        }
        String remark = body.containsKey("remark") ? str(body.get("remark")) : str(row.get("remark"));
        String eventType = body.containsKey("event_type")
                ? requireEventType(body.get("event_type"))
                : str(row.get("event_type"));
        jdbc.update("""
                UPDATE sys_doc_change_log SET
                  event_type = ?,
                  occurred_at = ?::timestamptz,
                  occurred_by = ?::uuid,
                  occurred_by_name = ?,
                  remark = ?
                WHERE id = ?::uuid AND doc_id = ?::uuid
                  AND COALESCE(entry_mode, '') = 'backfill'
                  AND COALESCE(confirm_status, '') = 'draft'
                """,
                eventType, Timestamp.from(occurredAt), occurredBy, occurredName, remark, logId, planId);
        return load(logId, planId);
    }

    @Transactional
    public Map<String, Object> confirm(UUID planId, UUID logId, Map<String, Object> body) {
        Map<String, Object> row = load(logId, planId);
        if ("confirmed".equals(str(row.get("confirm_status")))) {
            return row; // 幂等
        }
        assertDraft(row);
        UUID userId = currentUserUuid();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
        jdbc.update("""
                UPDATE sys_doc_change_log SET
                  confirm_status = 'confirmed',
                  confirmed_at = NOW(),
                  confirmed_by = ?::uuid,
                  confirmed_by_name = ?
                WHERE id = ?::uuid AND doc_id = ?::uuid
                  AND COALESCE(entry_mode, '') = 'backfill'
                  AND COALESCE(confirm_status, '') = 'draft'
                """,
                userId, userName, logId, planId);
        unitSlotService.ensureChainOnBackfillConfirm(planId, OpsClientChannel.of(body));
        com.meis.saas.common.persistence.RecordModeSupport.markPlanHasBackfill(jdbc, planId);
        return load(logId, planId);
    }

    @Transactional
    public void deleteDraft(UUID planId, UUID logId) {
        Map<String, Object> row = load(logId, planId);
        assertDraft(row);
        jdbc.update("""
                DELETE FROM sys_doc_change_log
                WHERE id = ?::uuid AND doc_id = ?::uuid
                  AND COALESCE(entry_mode, '') = 'backfill'
                  AND COALESCE(confirm_status, '') = 'draft'
                """, logId, planId);
    }

    private Map<String, Object> load(UUID logId, UUID planId) {
        var rows = jdbc.queryForList("""
                SELECT * FROM sys_doc_change_log
                WHERE id = ?::uuid AND module = 'purchase' AND doc_type = 'purchase_plan'
                  AND doc_id = ?::uuid
                """, logId, planId);
        if (rows.isEmpty()) throw new BizException(404, "补录事件不存在");
        return rows.get(0);
    }

    private Map<String, Object> assertPlan(UUID planId) {
        var rows = jdbc.queryForList(
                "SELECT id, plan_code, void_status FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                planId);
        if (rows.isEmpty()) throw new BizException(404, "申请单不存在");
        if ("voided".equals(str(rows.get(0).get("void_status")))) {
            throw new BizException(400, "已作废申请不可补录");
        }
        return rows.get(0);
    }

    private static void assertDraft(Map<String, Object> row) {
        if (!"backfill".equals(str(row.get("entry_mode")))) {
            throw new BizException(400, "仅补录事件可操作");
        }
        if (!"draft".equals(str(row.get("confirm_status")))) {
            throw new BizException(400, "已确认的补录不可改删");
        }
    }

    private static String requireEventType(Object raw) {
        String s = str(raw);
        if (s == null || s.isBlank()) throw new BizException(400, "请选择事件类型");
        if (!ALLOWED.contains(s)) throw new BizException(400, "不支持的补录事件类型: " + s);
        return s;
    }

    private static UUID currentUserUuid() {
        String uid = TenantContext.getUserId();
        if (uid == null || uid.isBlank()) return null;
        try {
            return UUID.fromString(uid);
        } catch (Exception e) {
            return null;
        }
    }

    private static Instant parseInstant(Object v) {
        if (v == null || String.valueOf(v).isBlank()) return null;
        if (v instanceof Instant i) return i;
        if (v instanceof Timestamp ts) return ts.toInstant();
        if (v instanceof java.util.Date d) return d.toInstant();
        if (v instanceof OffsetDateTime odt) return odt.toInstant();
        String s = String.valueOf(v).trim();
        try {
            return Instant.parse(s);
        } catch (Exception ignored) {
        }
        try {
            return OffsetDateTime.parse(s).toInstant();
        } catch (Exception ignored) {
        }
        try {
            String norm = s.replace('T', ' ');
            if (norm.length() >= 19) norm = norm.substring(0, 19);
            return Timestamp.valueOf(norm).toInstant();
        } catch (Exception e) {
            throw new BizException(400, "发生时间格式无效");
        }
    }

    private static UUID parseUuid(Object raw) {
        if (raw == null) return null;
        if (raw instanceof UUID u) return u;
        String s = String.valueOf(raw).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        try {
            return UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }

    private static String str(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }
}
