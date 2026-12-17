package com.meis.saas.common.audit;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 业务单据事件与明细字段变更（附录 OPS.6 / 约定包 §6.7），与 {@link EntityChangeLogService} 分离。
 * PUR-BACKFILL-01：实时折叠三时；补录草稿须确认锁定。
 */
@Service
@RequiredArgsConstructor
public class DocChangeLogService {
    private final JdbcTemplate jdbc;

    public void event(String module, String docType, UUID docId, String docNo,
                      String eventType, String client, String remark) {
        insert(module, docType, docId, docNo, eventType, null, null, null, null, null, client, remark,
                null, false);
    }

    /**
     * 业务事件并挂关联实体（PLT-BIZ-EVENT-01：会签进程行 id 等）。
     * {@code entityType}/{@code entityId} 写入 L2，便于历程按 ref 去重。
     */
    public void eventRef(String module, String docType, UUID docId, String docNo,
                         String eventType, String entityType, UUID entityId,
                         String client, String remark) {
        insert(module, docType, docId, docNo, eventType, entityType, entityId,
                null, null, null, client, remark, null, false);
    }

    public void fieldChange(String module, String docType, UUID docId, String docNo,
                            String entityType, UUID entityId, String field,
                            Object oldValue, Object newValue, String client) {
        if (Objects.equals(stringify(oldValue), stringify(newValue))) return;
        insert(module, docType, docId, docNo, "field_change", entityType, entityId,
                field, stringify(oldValue), stringify(newValue), client, null, null, false);
    }

    /**
     * 补录草稿事件（entry_mode=backfill, confirm_status=draft）。
     * @return 新事件 id
     */
    public UUID insertBackfillDraft(String module, String docType, UUID docId, String docNo,
                                    String eventType, Instant occurredAt,
                                    UUID occurredBy, String occurredByName,
                                    String client, String remark) {
        return insert(module, docType, docId, docNo, eventType, null, null,
                null, null, null, client, remark,
                new BackfillParams(occurredAt, occurredBy, occurredByName), true);
    }

    public List<Map<String, Object>> list(String module, String docType, UUID docId) {
        return jdbc.queryForList("""
                SELECT * FROM sys_doc_change_log
                WHERE module=? AND doc_type=? AND doc_id=?::uuid
                ORDER BY created_at DESC
                """, module, docType, docId);
    }

    private UUID insert(String module, String docType, UUID docId, String docNo, String eventType,
                        String entityType, UUID entityId, String field,
                        String oldValue, String newValue, String client, String remark,
                        BackfillParams backfill, boolean asBackfillDraft) {
        String userId = TenantContext.getUserId();
        String name = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
        if ((name == null || name.isBlank()) && TenantContext.get() != null) {
            name = TenantContext.get().getUsername();
        }
        String wxOpenid = com.meis.saas.common.ops.WxOperatorContext.getOpenid();
        if ((wxOpenid == null || wxOpenid.isBlank()) && userId != null) {
            try {
                var cols = com.meis.saas.common.persistence.TableColumnCache.columns(jdbc, "sys_user_wx_bind");
                if (cols.contains("wx_openid")) {
                    List<Map<String, Object>> rows = jdbc.queryForList("""
                            SELECT wx_openid FROM sys_user_wx_bind
                            WHERE user_id = ?::uuid AND effective_to IS NULL
                              AND COALESCE(is_deleted, 0) = 0
                            ORDER BY effective_from DESC NULLS LAST LIMIT 1
                            """, userId);
                    if (!rows.isEmpty() && rows.get(0).get("wx_openid") != null) {
                        wxOpenid = String.valueOf(rows.get(0).get("wx_openid"));
                    }
                }
            } catch (Exception ignored) { /* optional */ }
        }
        String channel = com.meis.saas.common.ops.OpsClientChannel.normalize(client);
        String appPlatform = com.meis.saas.common.ops.AppPlatformContext.resolveForClient(channel, null);
        var logCols = com.meis.saas.common.persistence.TableColumnCache.columns(jdbc, "sys_doc_change_log");
        UUID id = UUID.randomUUID();
        List<String> colNames = new ArrayList<>(List.of(
                "id", "module", "doc_type", "doc_id", "doc_no", "event_type", "entity_type", "entity_id",
                "field_name", "old_value", "new_value", "client", "operator_id", "operator_name", "remark"));
        List<Object> vals = new ArrayList<>();
        vals.add(id);
        vals.add(module);
        vals.add(docType);
        vals.add(docId);
        vals.add(docNo);
        vals.add(eventType);
        vals.add(entityType);
        vals.add(entityId);
        vals.add(field);
        vals.add(oldValue);
        vals.add(newValue);
        vals.add(channel);
        vals.add(userId);
        vals.add(name);
        vals.add(remark);
        if (logCols.contains("operator_wx_openid")) {
            colNames.add("operator_wx_openid");
            vals.add(wxOpenid);
        }
        if (logCols.contains("app_platform") && appPlatform != null) {
            colNames.add("app_platform");
            vals.add(appPlatform);
        }
        Instant now = Instant.now();
        UUID actorUuid = parseUuid(userId);
        if (logCols.contains("entry_mode")) {
            colNames.add("entry_mode");
            vals.add(asBackfillDraft ? "backfill" : "realtime");
        }
        if (logCols.contains("confirm_status")) {
            colNames.add("confirm_status");
            vals.add(asBackfillDraft ? "draft" : "confirmed");
        }
        if (asBackfillDraft && backfill != null) {
            Instant occurredAt = backfill.occurredAt() != null ? backfill.occurredAt() : now;
            UUID occurredBy = backfill.occurredBy() != null ? backfill.occurredBy() : actorUuid;
            String occurredName = blankTo(backfill.occurredByName(), name);
            appendTriple(logCols, colNames, vals, "occurred", occurredAt, occurredBy, occurredName);
            appendTriple(logCols, colNames, vals, "recorded", now, actorUuid, name);
            // confirmed_* 留空至确认
        } else if (!asBackfillDraft) {
            // 实时：三时折叠为当前操作者/时间
            appendTriple(logCols, colNames, vals, "occurred", now, actorUuid, name);
            appendTriple(logCols, colNames, vals, "recorded", now, actorUuid, name);
            appendTriple(logCols, colNames, vals, "confirmed", now, actorUuid, name);
        }
        String placeholders = colNames.stream().map(c -> switch (c) {
            case "id", "doc_id", "entity_id", "operator_id",
                 "occurred_by", "recorded_by", "confirmed_by" -> "?::uuid";
            case "occurred_at", "recorded_at", "confirmed_at" -> "?::timestamptz";
            default -> "?";
        }).reduce((a, b) -> a + ", " + b).orElse("?");
        jdbc.update("INSERT INTO sys_doc_change_log (" + String.join(", ", colNames)
                + ") VALUES (" + placeholders + ")", vals.toArray());
        return id;
    }

    private static void appendTriple(java.util.Set<String> logCols, List<String> colNames, List<Object> vals,
                                     String prefix, Instant at, UUID by, String byName) {
        String atCol = prefix + "_at";
        String byCol = prefix + "_by";
        String nameCol = prefix + "_by_name";
        if (logCols.contains(atCol)) {
            colNames.add(atCol);
            vals.add(at == null ? null : Timestamp.from(at));
        }
        if (logCols.contains(byCol)) {
            colNames.add(byCol);
            vals.add(by);
        }
        if (logCols.contains(nameCol)) {
            colNames.add(nameCol);
            vals.add(byName);
        }
    }

    private static String blankTo(String v, String fallback) {
        return v == null || v.isBlank() ? fallback : v;
    }

    private static UUID parseUuid(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }

    private static String stringify(Object v) {
        return v == null ? null : v.toString();
    }

    private record BackfillParams(Instant occurredAt, UUID occurredBy, String occurredByName) {}
}
