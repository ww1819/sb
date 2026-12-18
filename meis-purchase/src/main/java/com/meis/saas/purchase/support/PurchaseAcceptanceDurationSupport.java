package com.meis.saas.purchase.support;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.PermissionSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * AST-LC-DURATION / FILL-01：验收持续态前/中/完成写 Doc，并同步粗 {@code accept_stage}。
 */
@Service
@RequiredArgsConstructor
public class PurchaseAcceptanceDurationSupport {
    private static final String TABLE = "purchase_acceptance";
    private static final Set<String> EVENTS = Set.of(
            "arrive_pre", "arrive_ing", "arrive", "arrive_fail",
            "unpack",
            "install_pre", "install_ing", "install", "install_fail",
            "trial_pre", "trial_ing", "trial", "trial_fail",
            "train",
            "final", "accept_fail",
            "suspend", "resume"
    );

    private final JdbcTemplate jdbc;
    private final DocChangeLogService docChangeLog;

    @Transactional
    public Map<String, Object> writeDuration(UUID id, String eventType, Map<String, Object> body) {
        PermissionSupport.requireButton("pur_acceptance_stage");
        String et = eventType == null ? "" : eventType.trim();
        if (!EVENTS.contains(et)) {
            throw new BizException(400, "不支持的持续态事件：" + et);
        }
        Map<String, Object> acc = load(id);
        assertWritable(acc);
        String no = str(acc.get("acceptance_no"));
        String client = OpsClientChannel.of(body);
        String remark = remarkOf(et, body);
        docChangeLog.event("purchase", TABLE, id, no, et, client, remark);
        syncAcceptStage(id, et, acc);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(), "update_channel");
        return load(id);
    }

    /** 粗推进 none→arrival→trial→final 时补齐持续态 Doc（兼容旧按钮）。 */
    @Transactional
    public void writeCoarseAdvanceDocs(UUID id, String fromStage, String toStage, Map<String, Object> body) {
        String no = str(load(id).get("acceptance_no"));
        String client = OpsClientChannel.of(body);
        if ("arrival".equals(toStage) && "none".equals(fromStage)) {
            docChangeLog.event("purchase", TABLE, id, no, "arrive_pre", client, "到货初验前");
            docChangeLog.event("purchase", TABLE, id, no, "arrive_ing", client, "到货初验中");
            docChangeLog.event("purchase", TABLE, id, no, "arrive", client, "到货初验完成");
        } else if ("trial".equals(toStage) && "arrival".equals(fromStage)) {
            docChangeLog.event("purchase", TABLE, id, no, "unpack", client, "开箱");
            docChangeLog.event("purchase", TABLE, id, no, "install_pre", client, "安装前");
            docChangeLog.event("purchase", TABLE, id, no, "install_ing", client, "安装中");
            docChangeLog.event("purchase", TABLE, id, no, "install", client, "安装完成");
            docChangeLog.event("purchase", TABLE, id, no, "trial_pre", client, "试运行前");
        } else if ("final".equals(toStage) && "trial".equals(fromStage)) {
            docChangeLog.event("purchase", TABLE, id, no, "trial_ing", client, "试运行中");
            docChangeLog.event("purchase", TABLE, id, no, "trial", client, "试运行完成");
            docChangeLog.event("purchase", TABLE, id, no, "train", client, "培训");
            docChangeLog.event("purchase", TABLE, id, no, "final", client, "终验");
        }
    }

    /** 前端下一步可选事件（按已有 Doc 推断）。 */
    public List<String> nextEvents(UUID id) {
        Map<String, Object> acc = load(id);
        if (!isWritable(acc)) return List.of();
        String last = latestDurationEvent(id);
        return switch (last == null ? "" : last) {
            case "" -> List.of("arrive_pre");
            case "arrive_pre" -> List.of("arrive_ing", "suspend");
            case "arrive_ing" -> List.of("arrive", "arrive_fail", "suspend");
            case "arrive", "arrive_fail" -> List.of("unpack");
            case "unpack" -> List.of("install_pre");
            case "install_pre" -> List.of("install_ing", "suspend");
            case "install_ing" -> List.of("install", "install_fail", "suspend");
            case "install", "install_fail" -> List.of("trial_pre");
            case "trial_pre" -> List.of("trial_ing", "suspend");
            case "trial_ing" -> List.of("trial", "trial_fail", "suspend");
            case "trial", "trial_fail" -> List.of("train", "trial_pre"); // 失败可再进试运行前
            case "train" -> List.of("final", "accept_fail");
            case "suspend" -> List.of("resume");
            case "resume" -> List.of("arrive_ing", "install_ing", "trial_ing"); // 恢复后由用户选进行中
            default -> List.of();
        };
    }

    private void syncAcceptStage(UUID id, String et, Map<String, Object> acc) {
        String structure = str(acc.get("acceptance_structure"));
        if (structure != null && !structure.isBlank() && !"single_stage".equals(structure)
                && !"phased".equals(structure)) {
            return;
        }
        String nextStage = null;
        if (et.startsWith("arrive")) nextStage = "arrival";
        else if ("unpack".equals(et) || et.startsWith("install")) nextStage = "arrival";
        else if (et.startsWith("trial") || "train".equals(et)) nextStage = "trial";
        else if ("final".equals(et) || "accept_fail".equals(et)) nextStage = "final";
        if (nextStage == null) return;
        jdbc.update("UPDATE purchase_acceptance SET accept_stage = ?, updated_at = NOW() WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                nextStage, id);
    }

    private String latestDurationEvent(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT event_type FROM sys_doc_change_log
                WHERE module = 'purchase' AND doc_type = ? AND doc_id = ?::uuid
                  AND confirm_status = 'confirmed'
                  AND event_type IN (
                    'arrive_pre','arrive_ing','arrive','arrive_fail',
                    'unpack','install_pre','install_ing','install','install_fail',
                    'trial_pre','trial_ing','trial','trial_fail','train','final','accept_fail',
                    'suspend','resume')
                ORDER BY COALESCE(occurred_at, created_at) DESC
                LIMIT 1
                """, TABLE, id);
        if (rows.isEmpty()) return null;
        return str(rows.get(0).get("event_type"));
    }

    private Map<String, Object> load(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM purchase_acceptance WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "验收单不存在");
        return rows.get(0);
    }

    private void assertWritable(Map<String, Object> acc) {
        if (!isWritable(acc)) {
            throw new BizException(400, "已办结或已审核不可写持续态");
        }
    }

    private boolean isWritable(Map<String, Object> acc) {
        if ("closed".equals(str(acc.get("acceptance_close_status")))) return false;
        return !"approved".equals(str(acc.get("approval_status")));
    }

    private static String remarkOf(String et, Map<String, Object> body) {
        if (body != null && body.get("remark") != null && !String.valueOf(body.get("remark")).isBlank()) {
            return String.valueOf(body.get("remark")).trim();
        }
        return switch (et) {
            case "arrive_pre" -> "到货初验前";
            case "arrive_ing" -> "到货初验中";
            case "arrive" -> "到货初验完成";
            case "arrive_fail" -> "到货初验完成（不合格）";
            case "unpack" -> "开箱";
            case "install_pre" -> "安装前";
            case "install_ing" -> "安装中";
            case "install" -> "安装完成";
            case "install_fail" -> "安装完成（不合格）";
            case "trial_pre" -> "试运行前";
            case "trial_ing" -> "试运行中";
            case "trial" -> "试运行完成";
            case "trial_fail" -> "试运行完成（不合格）";
            case "train" -> "培训";
            case "final" -> "终验";
            case "accept_fail" -> "终验（不合格）";
            case "suspend" -> "验收挂起";
            case "resume" -> "验收恢复";
            default -> et;
        };
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
