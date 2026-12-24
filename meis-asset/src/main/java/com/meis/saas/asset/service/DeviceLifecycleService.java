package com.meis.saas.asset.service;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * AST-LC-01：设备生命周期只读投影 + formal/backfill 关联。
 */
@Service
@RequiredArgsConstructor
public class DeviceLifecycleService {
    private static final String LINK = "device_lifecycle_link";
    private static final String CHAIN = "purchase_biz_chain";
    private static final String ATTEMPT = "purchase_biz_attempt";
    private static final String SLOT = "purchase_unit_slot";
    private static final ZoneId BIZ_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter BIZ_TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Map<String, String> STAGE_LABEL = Map.ofEntries(
            Map.entry("apply", "申请"),
            Map.entry("apply_draft", "草稿"),
            Map.entry("apply_submit", "提交"),
            Map.entry("apply_withdraw", "撤回"),
            Map.entry("apply_accept", "受理"),
            Map.entry("apply_return", "打回"),
            Map.entry("apply_countersign", "会签中"),
            Map.entry("apply_cs_pre", "会签前"),
            Map.entry("apply_cs_ing", "会签中"),
            Map.entry("apply_cs_done", "会签完成"),
            Map.entry("apply_final", "会签完成"),
            Map.entry("apply_approval", "会签完成"),
            Map.entry("apply_suspend", "挂起/恢复"),
            Map.entry("apply_confirm", "申请确认"),
            Map.entry("apply_approve", "会签完成"),
            Map.entry("budget_source", "预算来源"),
            Map.entry("budget_verify", "预算核验"),
            Map.entry("budget_occupy", "预算占用"),
            Map.entry("meeting", "上会"),
            Map.entry("demand_research", "需求调研"),
            Map.entry("engineer_review", "工程师审核"),
            Map.entry("argumentation", "论证"),
            Map.entry("demand_submit", "需求提报"),
            Map.entry("bargain", "议价"),
            Map.entry("pack", "组包"),
            Map.entry("pack_doc", "组包单/重组"),
            Map.entry("pack_lock", "自查/锁定"),
            Map.entry("project", "采购项目"),
            Map.entry("bidding", "招标"),
            Map.entry("method_publish", "发布"),
            Map.entry("method_clarify", "澄清答疑"),
            Map.entry("method_notice", "公示"),
            Map.entry("method_prequal", "预审"),
            Map.entry("method_negotiate", "谈判"),
            Map.entry("method_bid_pre", "招标前"),
            Map.entry("method_bidding", "招标中"),
            Map.entry("method_bid_done", "招标完成"),
            Map.entry("method_open", "开标"),
            Map.entry("method_eval", "评标"),
            Map.entry("method_award", "定标/流标"),
            Map.entry("contract", "合同"),
            Map.entry("payment", "付款"),
            Map.entry("acceptance", "验收"),
            Map.entry("acc_arrive_pre", "到货初验前"),
            Map.entry("acc_arrive_ing", "到货初验中"),
            Map.entry("acc_arrive_done", "到货初验完成"),
            Map.entry("acc_install_pre", "安装前"),
            Map.entry("acc_install_ing", "安装中"),
            Map.entry("acc_install_done", "安装完成"),
            Map.entry("acc_trial_pre", "试运行前"),
            Map.entry("acc_trial_ing", "试运行中"),
            Map.entry("acc_trial_done", "试运行完成"),
            Map.entry("pre_device", "预台账"),
            Map.entry("entry", "入库"),
            Map.entry("issue", "出库"),
            Map.entry("transfer", "调拨"),
            Map.entry("stock_return", "退库"),
            Map.entry("goods_return", "退货"),
            Map.entry("ownership", "归属变更"),
            Map.entry("in_use", "使用期事件"),
            Map.entry("repair", "维修"),
            Map.entry("maintain", "保养"),
            Map.entry("inspect", "巡检"),
            Map.entry("pm", "PM"),
            Map.entry("metrology", "计量"),
            Map.entry("loan", "借调"),
            Map.entry("inventory", "盘点"),
            Map.entry("adverse", "不良事件"),
            Map.entry("scrap", "报废"),
            Map.entry("link", "关联采购过程")
    );
    private static final Map<String, String> RESULT_LABEL = Map.ofEntries(
            Map.entry("in_progress", "进行中"),
            Map.entry("passed", "通过"),
            Map.entry("rejected", "未通过"),
            Map.entry("failed_bid", "流标"),
            Map.entry("cancelled", "已取消"),
            Map.entry("completed", "已完成"),
            Map.entry("repacked", "已重新组包"),
            Map.entry("formal", "入库时已关联"),
            Map.entry("backfill", "事后补关联"),
            Map.entry("discovered", "已发现尚未确认关联"),
            Map.entry("draft", "草稿"),
            Map.entry("pending", "待处理"),
            Map.entry("approved", "已审批"),
            Map.entry("closed", "已关闭"),
            Map.entry("returned", "已打回"),
            Map.entry("accepted", "已受理"),
            Map.entry("on_loan", "借出中"),
            Map.entry("reported", "已上报"),
            Map.entry("handling", "处理中"),
            Map.entry("reviewed", "已审核"),
            Map.entry("repairing", "维修中"),
            Map.entry("verified", "已验收"),
            Map.entry("submitted", "已提交"),
            Map.entry("withdrawn", "已撤回"),
            Map.entry("suspend", "挂起"),
            Map.entry("resume", "恢复"),
            Map.entry("voided", "已作废"),
            Map.entry("ended", "已结束"),
            Map.entry("continue", "继续"),
            Map.entry("planning", "计划中"),
            // AST-LC-UX-GRAN-01
            Map.entry("internal", "院内维修"),
            Map.entry("external", "院外维修"),
            Map.entry("waiting_parts", "等待配件"),
            Map.entry("waiting_approval", "待审批"),
            Map.entry("high_apply", "高额维修申请"),
            Map.entry("loan_submit", "借调提交"),
            Map.entry("loan_approve", "借调审核通过"),
            Map.entry("loan_lend", "确认借出"),
            Map.entry("loan_return_submit", "归还申请"),
            Map.entry("loan_return_approve", "归还审核通过"),
            Map.entry("confirmed", "已确认"),
            // AST-LC-UX-HOSP-RES-01：运维/计量明细结果
            Map.entry("qualified", "合格"),
            Map.entry("unqualified", "不合格"),
            Map.entry("pass", "合格"),
            Map.entry("fail", "不合格"),
            Map.entry("na", "不适用")
    );

    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;
    private static final ThreadLocal<ProjectionBag> PROJECTION = new ThreadLocal<>();

    public Map<String, Object> lifecycle(UUID deviceId) {
        ProjectionBag previous = PROJECTION.get();
        PROJECTION.set(new ProjectionBag());
        try {
            return lifecycleBody(deviceId);
        } finally {
            if (previous == null) PROJECTION.remove();
            else PROJECTION.set(previous);
        }
    }

    private Map<String, Object> lifecycleBody(UUID deviceId) {
        Map<String, Object> device = requireDevice(deviceId);
        List<Map<String, Object>> links = listLinks(deviceId);

        List<Map<String, Object>> nodes = new ArrayList<>();
        Set<UUID> chainIds = new LinkedHashSet<>();
        Map<UUID, String> linkTypeByChain = new HashMap<>();
        for (Map<String, Object> link : links) {
            if (link.get("chain_id") == null) continue;
            UUID chainId = UUID.fromString(link.get("chain_id").toString());
            chainIds.add(chainId);
            linkTypeByChain.put(chainId, String.valueOf(link.get("link_type")));
            nodes.add(node(
                    "link",
                    String.valueOf(link.get("link_type")),
                    "已关联采购过程 " + nz(link.get("chain_no"), ""),
                    null,
                    LINK,
                    link.get("id"),
                    link.get("linked_at"),
                    link.get("attempt_no"),
                    String.valueOf(link.get("link_type")),
                    link.get("chain_no") == null ? null : String.valueOf(link.get("chain_no"))
            ));
        }
        // AST-SNJ / 关联缺口：查看态禁止按合同 chain_no 自动 formal 落库；仅投影并标 needs_formal_link
        String discoveredChainNo = null;
        UUID discoveredChainId = findUnlinkedContractChainId(device, chainIds);
        if (discoveredChainId != null) {
            chainIds.add(discoveredChainId);
            linkTypeByChain.put(discoveredChainId, "discovered");
            var discovered = jdbc.queryForList(
                    "SELECT chain_no FROM purchase_biz_chain WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null),
                    discoveredChainId);
            if (!discovered.isEmpty() && discovered.get(0).get("chain_no") != null) {
                discoveredChainNo = discovered.get(0).get("chain_no").toString();
            }
            nodes.add(node(
                    "link",
                    "discovered",
                    "已发现尚未确认关联 " + nz(discoveredChainNo, ""),
                    discoveredChainNo,
                    CHAIN,
                    discoveredChainId,
                    null,
                    null,
                    "discovered",
                    discoveredChainNo
            ));
        }
        List<Map<String, Object>> unitSlots = new ArrayList<>();
        Map<UUID, Map<String, Object>> slotByChain = resolveSlotsForDeviceChains(deviceId, chainIds);
        Map<UUID, Map<String, Object>> chainById = loadChainsByIds(chainIds);
        Map<UUID, List<Map<String, Object>>> attemptsByChain = loadAttemptsByChainIds(chainIds);
        preloadPurchaseProjection(deviceId, chainIds, chainById);
        for (UUID chainId : chainIds) {
            Map<String, Object> slot = slotByChain.get(chainId);
            if (slot != null) {
                unitSlots.add(slot);
            }
            List<Map<String, Object>> purchaseNodes =
                    projectPurchaseNodes(deviceId, chainId, linkTypeByChain.get(chainId), chainIds,
                            chainById.get(chainId), attemptsByChain.getOrDefault(chainId, List.of()));
            stampSlot(purchaseNodes, slot);
            nodes.addAll(purchaseNodes);
        }
        nodes.addAll(projectUsageNodes(deviceId));
        for (Map<String, Object> n : nodes) {
            n.put("occurred_at", formatBizTime(n.get("occurred_at")));
            if (n.get("ended_at") != null) {
                n.put("ended_at", formatBizTime(n.get("ended_at")));
            }
        }
        nodes.sort(Comparator.comparing(n -> String.valueOf(n.getOrDefault("occurred_at", "")),
                Comparator.nullsLast(String::compareTo)));
        // 稳定唯一 nodeKey，供引用边对齐
        for (int i = 0; i < nodes.size(); i++) {
            nodes.get(i).put("nodeKey", nodeKeyOf(nodes.get(i), i));
        }
        stampOriginChainNo(nodes);
        stampOriginDocs(nodes);
        stampDocNames(nodes);
        enrichPurchaseNodeItems(nodes, deviceId);
        List<Map<String, Object>> edges = buildReferenceEdges(nodes, chainIds);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("device_id", deviceId);
        out.put("device_code", device.get("device_code"));
        out.put("device_name", device.get("device_name"));
        out.put("links", links);
        out.put("unit_slots", unitSlots);
        out.put("nodes", nodes);
        out.put("edges", edges);
        out.put("needs_formal_link", discoveredChainId != null);
        if (discoveredChainNo != null) {
            out.put("discovered_chain_no", discoveredChainNo);
        }
        return out;
    }

    private static String nodeKeyOf(Map<String, Object> n, int index) {
        Object table = n.get("refTable");
        Object id = n.get("refId");
        if (table != null && id != null && !String.valueOf(id).isBlank()) {
            return table + ":" + id + ":" + nz(n.get("stage"), "") + ":" + index;
        }
        return "idx:" + index;
    }

    /**
     * 引用关联边（非时间序接续）：
     * - ref_apply：申请确认 → 外键可追溯链的首个组包（一分多链）
     * - restart_pack：原链组包/锁定 → 新链首个组包（跨链重组）
     * - restart_bid：本链组包/锁定 → 再招起点（同链再招）
     * - restart_accept：同阶段前一次起点 → 再验起点
     * 结束节点只作终点，不从流标/废标/不合格节点向外连。
     */
    private List<Map<String, Object>> buildReferenceEdges(List<Map<String, Object>> nodes, Set<UUID> chainIds) {
        List<Map<String, Object>> edges = new ArrayList<>();
        if (nodes.isEmpty() || chainIds == null || chainIds.isEmpty()) return edges;

        Map<String, String> childToParentNo = new HashMap<>();
        Map<String, UUID> chainNoToId = new HashMap<>();
        Map<UUID, String> chainIdToNo = new HashMap<>();
        Map<UUID, UUID> chainPlanId = new HashMap<>();
        Map<UUID, UUID> chainOriginId = new HashMap<>();
        Map<UUID, Map<String, Object>> edgeChains = loadChainsByIds(chainIds);
        Set<UUID> originIds = new LinkedHashSet<>();
        for (Map<String, Object> c : edgeChains.values()) {
            UUID originId = asUuid(c.get("origin_chain_id"));
            if (originId != null) originIds.add(originId);
        }
        Map<UUID, Map<String, Object>> originChains = loadChainsByIds(originIds);
        for (UUID chainId : chainIds) {
            Map<String, Object> c = edgeChains.get(chainId);
            if (c == null) continue;
            String no = String.valueOf(c.get("chain_no"));
            chainNoToId.put(no, chainId);
            chainIdToNo.put(chainId, no);
            UUID planId = asUuid(c.get("plan_id"));
            if (planId != null) chainPlanId.put(chainId, planId);
            UUID originId = asUuid(c.get("origin_chain_id"));
            if (originId != null) {
                chainOriginId.put(chainId, originId);
                Map<String, Object> parent = originChains.get(originId);
                if (parent == null) parent = edgeChains.get(originId);
                if (parent != null && parent.get("chain_no") != null) {
                    childToParentNo.put(no, String.valueOf(parent.get("chain_no")));
                }
            }
        }

        Map<String, Object> applyConfirm = firstApplyConfirm(nodes);

        Map<String, Map<String, Object>> firstPackByChain = new LinkedHashMap<>();
        Map<String, Map<String, Object>> fallbackPackByChain = new LinkedHashMap<>();
        Map<String, Map<String, Object>> lastLockByChain = new LinkedHashMap<>();
        Map<String, Map<String, Object>> lastOpenPackByChain = new LinkedHashMap<>();
        for (Map<String, Object> n : nodes) {
            String cn = n.get("chainNo") == null ? "" : String.valueOf(n.get("chainNo"));
            String stage = String.valueOf(n.get("stage"));
            String result = String.valueOf(n.get("result"));
            if ("pack_doc".equals(stage) || "pack".equals(stage)) {
                fallbackPackByChain.putIfAbsent(cn, n);
                if (!isTerminalResult(result)) {
                    firstPackByChain.putIfAbsent(cn, n);
                    lastOpenPackByChain.put(cn, n);
                }
            }
            if ("pack_lock".equals(stage) && !isTerminalResult(result)) {
                lastLockByChain.put(cn, n);
            }
        }
        for (Map.Entry<String, Map<String, Object>> e : fallbackPackByChain.entrySet()) {
            firstPackByChain.putIfAbsent(e.getKey(), e.getValue());
        }

        if (applyConfirm != null) {
            UUID applyPlanId = resolveApplyPlanId(applyConfirm);
            Set<UUID> traced = chainsTracingToPlan(chainIds, chainPlanId, chainOriginId, applyPlanId);
            Set<String> linkedPacks = new HashSet<>();
            for (Map.Entry<String, Map<String, Object>> e : firstPackByChain.entrySet()) {
                UUID cid = chainNoToId.get(e.getKey());
                if (cid == null || !traced.contains(cid)) continue;
                Map<String, Object> pack = e.getValue();
                String key = String.valueOf(pack.get("nodeKey"));
                if (!linkedPacks.add(key)) continue;
                edges.add(edgeOf(applyConfirm, pack, "ref_apply", "申请确认分出历程链"));
            }
        }

        for (Map.Entry<String, String> e : childToParentNo.entrySet()) {
            String childNo = e.getKey();
            String parentNo = e.getValue();
            Map<String, Object> from = restartAnchor(parentNo, lastLockByChain, lastOpenPackByChain);
            Map<String, Object> to = firstPackByChain.get(childNo);
            if (from == null || to == null || sameNode(from, to)) continue;
            edges.add(edgeOf(from, to, "restart_pack", "原链组包后重新组包"));
        }

        appendRebiddingRestartEdges(edges, nodes, chainIds, chainIdToNo, lastLockByChain, lastOpenPackByChain);
        appendAcceptanceRestartEdges(edges, nodes);
        return edges;
    }

    private void appendRebiddingRestartEdges(
            List<Map<String, Object>> edges,
            List<Map<String, Object>> nodes,
            Set<UUID> chainIds,
            Map<UUID, String> chainIdToNo,
            Map<String, Map<String, Object>> lastLockByChain,
            Map<String, Map<String, Object>> lastOpenPackByChain
    ) {
        Map<String, Map<String, Object>> attemptNodeById = new HashMap<>();
        for (Map<String, Object> n : nodes) {
            if (!ATTEMPT.equals(String.valueOf(n.get("refTable")))) continue;
            UUID id = asUuid(n.get("refId"));
            if (id != null) attemptNodeById.put(id.toString(), n);
        }
        Map<UUID, List<Map<String, Object>>> restartAttempts = loadAttemptsByChainIds(chainIds);
        for (UUID chainId : chainIds) {
            String chainNo = chainIdToNo.get(chainId);
            if (chainNo == null) continue;
            Map<String, Object> from = restartAnchor(chainNo, lastLockByChain, lastOpenPackByChain);
            if (from == null) continue;
            List<Map<String, Object>> attempts = restartAttempts.getOrDefault(chainId, List.of());
            for (Map<String, Object> a : attempts) {
                if (a.get("parent_attempt_id") == null) continue;
                String fork = String.valueOf(a.get("fork_reason") == null ? "" : a.get("fork_reason"));
                if (!fork.isBlank() && !Set.of("rebidding", "rejected_retry").contains(fork)) continue;
                UUID attemptId = asUuid(a.get("id"));
                if (attemptId == null) continue;
                Map<String, Object> to = firstBidStartAfterAttempt(nodes, chainNo, a.get("attempt_no"));
                Map<String, Object> attemptNode = attemptNodeById.get(attemptId.toString());
                if (to == null) to = attemptNode;
                if (to == null || sameNode(from, to)) continue;
                // 再招若只剩结束点，仍连到该轮可见节点；禁止从结束点向外连
                if (isTerminalResult(String.valueOf(to.get("result")))
                        && attemptNode != null && !isTerminalResult(String.valueOf(attemptNode.get("result")))) {
                    to = attemptNode;
                }
                if (to == null || sameNode(from, to) || isTerminalResult(String.valueOf(from.get("result")))) continue;
                edges.add(edgeOf(from, to, "restart_bid", "组包锁定后再招"));
            }
        }
    }

    private Map<String, Object> firstBidStartAfterAttempt(
            List<Map<String, Object>> nodes, String chainNo, Object attemptNo) {
        Map<String, Object> fallback = null;
        for (Map<String, Object> n : nodes) {
            if (!chainNo.equals(String.valueOf(n.get("chainNo")))) continue;
            String stage = String.valueOf(n.get("stage"));
            if (!Set.of("bidding", "method_bid_pre", "method_bidding", "method_publish").contains(stage)) continue;
            if (isTerminalResult(String.valueOf(n.get("result")))) continue;
            if (attemptNo != null && (n.get("attemptNo") == null
                    || !String.valueOf(attemptNo).equals(String.valueOf(n.get("attemptNo"))))) {
                continue;
            }
            if (Set.of("method_bid_pre", "method_publish", "method_bidding").contains(stage)) {
                return n;
            }
            if (fallback == null) fallback = n;
        }
        return fallback;
    }

    private void appendAcceptanceRestartEdges(List<Map<String, Object>> edges, List<Map<String, Object>> nodes) {
        if (!TableColumnCache.hasTable(jdbc, "purchase_acceptance")) return;
        Map<String, String> originNoByNo = new HashMap<>();
        try {
            var rows = jdbc.queryForList("""
                    SELECT a.acceptance_no, o.acceptance_no AS origin_no
                    FROM purchase_acceptance a
                    JOIN purchase_acceptance o ON o.id = a.origin_acceptance_id
                    WHERE a.origin_acceptance_id IS NOT NULL
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "o"));
            for (Map<String, Object> r : rows) {
                if (r.get("acceptance_no") == null || r.get("origin_no") == null) continue;
                originNoByNo.put(String.valueOf(r.get("acceptance_no")), String.valueOf(r.get("origin_no")));
            }
        } catch (Exception ignored) {
            return;
        }

        Map<String, List<Map<String, Object>>> byBizNo = new LinkedHashMap<>();
        for (Map<String, Object> n : nodes) {
            String stage = String.valueOf(n.get("stage"));
            if (!stage.startsWith("acc_") && !"acceptance".equals(stage)) continue;
            String bizNo = n.get("bizNo") == null ? "" : String.valueOf(n.get("bizNo"));
            if (bizNo.isBlank()) continue;
            byBizNo.computeIfAbsent(bizNo, k -> new ArrayList<>()).add(n);
        }

        for (Map.Entry<String, String> e : originNoByNo.entrySet()) {
            String newNo = e.getKey();
            String originNo = e.getValue();
            for (String family : List.of("arrive", "install", "trial", "final")) {
                Map<String, Object> from = lastStageStart(byBizNo.get(originNo), family);
                Map<String, Object> to = firstStageStart(byBizNo.get(newNo), family);
                if (from == null || to == null || sameNode(from, to)) continue;
                if (!hasRejectedFamily(byBizNo.get(originNo), family)
                        && !hasRejectedFamily(byBizNo.get(newNo), family)) {
                    continue;
                }
                edges.add(edgeOf(from, to, "restart_accept", "验收不合格后再验"));
            }
        }

        for (Map.Entry<String, List<Map<String, Object>>> e : byBizNo.entrySet()) {
            List<Map<String, Object>> list = e.getValue();
            for (String family : List.of("arrive", "install", "trial", "final")) {
                Map<String, Object> lastStart = null;
                boolean waitingRetry = false;
                for (Map<String, Object> n : list) {
                    if (!family.equals(acceptFamily(String.valueOf(n.get("stage"))))) continue;
                    String stage = String.valueOf(n.get("stage"));
                    String result = String.valueOf(n.get("result"));
                    if (stage.endsWith("_pre") || stage.endsWith("_ing") || "acceptance".equals(stage)) {
                        if (waitingRetry && lastStart != null && !sameNode(lastStart, n)
                                && (stage.endsWith("_pre") || "acceptance".equals(stage))) {
                            edges.add(edgeOf(lastStart, n, "restart_accept", "验收不合格后再验"));
                            waitingRetry = false;
                        }
                        if (stage.endsWith("_pre") || "acceptance".equals(stage)) {
                            lastStart = n;
                        }
                    }
                    if (isTerminalResult(result) && (stage.endsWith("_done") || "acceptance".equals(stage))) {
                        waitingRetry = lastStart != null;
                    }
                }
            }
        }
    }

    private static Map<String, Object> restartAnchor(
            String chainNo,
            Map<String, Map<String, Object>> lastLockByChain,
            Map<String, Map<String, Object>> lastOpenPackByChain
    ) {
        Map<String, Object> lock = lastLockByChain.get(chainNo);
        if (lock != null) return lock;
        return lastOpenPackByChain.get(chainNo);
    }

    private static Map<String, Object> lastStageStart(List<Map<String, Object>> nodes, String family) {
        if (nodes == null) return null;
        Map<String, Object> last = null;
        for (Map<String, Object> n : nodes) {
            if (!family.equals(acceptFamily(String.valueOf(n.get("stage"))))) continue;
            String stage = String.valueOf(n.get("stage"));
            if (stage.endsWith("_pre") || "acceptance".equals(stage)) last = n;
        }
        return last;
    }

    private static Map<String, Object> firstStageStart(List<Map<String, Object>> nodes, String family) {
        if (nodes == null) return null;
        for (Map<String, Object> n : nodes) {
            if (!family.equals(acceptFamily(String.valueOf(n.get("stage"))))) continue;
            String stage = String.valueOf(n.get("stage"));
            if (stage.endsWith("_pre") || "acceptance".equals(stage)) return n;
        }
        return null;
    }

    private static boolean hasRejectedFamily(List<Map<String, Object>> nodes, String family) {
        if (nodes == null) return false;
        for (Map<String, Object> n : nodes) {
            if (!family.equals(acceptFamily(String.valueOf(n.get("stage"))))) continue;
            if (isTerminalResult(String.valueOf(n.get("result")))) return true;
        }
        return false;
    }

    private static String acceptFamily(String stage) {
        if (stage == null) return "";
        if (stage.startsWith("acc_arrive")) return "arrive";
        if (stage.startsWith("acc_install")) return "install";
        if (stage.startsWith("acc_trial")) return "trial";
        if ("acceptance".equals(stage)) return "final";
        return "";
    }

    private static boolean isTerminalResult(String result) {
        return Set.of("voided", "repacked", "failed_bid", "rejected", "cancelled", "ended").contains(result);
    }

    private static boolean sameNode(Map<String, Object> a, Map<String, Object> b) {
        return a != null && b != null && String.valueOf(a.get("nodeKey")).equals(String.valueOf(b.get("nodeKey")));
    }

    private static Map<String, Object> firstApplyConfirm(List<Map<String, Object>> nodes) {
        for (Map<String, Object> n : nodes) {
            if ("apply_confirm".equals(String.valueOf(n.get("stage")))) {
                return n;
            }
        }
        return null;
    }

    private UUID resolveApplyPlanId(Map<String, Object> applyConfirm) {
        if (applyConfirm == null) return null;
        if ("purchase_plan".equals(String.valueOf(applyConfirm.get("refTable")))) {
            UUID id = asUuid(applyConfirm.get("refId"));
            if (id != null) return id;
        }
        Object bizNo = applyConfirm.get("bizNo");
        if (bizNo == null || String.valueOf(bizNo).isBlank()) return null;
        var rows = jdbc.queryForList("""
                SELECT id FROM purchase_plan WHERE plan_code = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null) + """
                LIMIT 1
                """, String.valueOf(bizNo));
        if (rows.isEmpty()) return null;
        return asUuid(rows.get(0).get("id"));
    }

    /** 链 plan_id、组包明细或 origin_chain_id 折返，禁止按时间猜。 */
    private Set<UUID> chainsTracingToPlan(
            Set<UUID> chainIds,
            Map<UUID, UUID> chainPlanId,
            Map<UUID, UUID> chainOriginId,
            UUID applyPlanId
    ) {
        Set<UUID> traced = new LinkedHashSet<>();
        if (applyPlanId == null || chainIds == null) return traced;
        for (UUID chainId : chainIds) {
            if (applyPlanId.equals(chainPlanId.get(chainId)) || packageTracesToPlan(chainId, applyPlanId)) {
                traced.add(chainId);
            }
        }
        boolean grew = true;
        while (grew) {
            grew = false;
            for (UUID chainId : chainIds) {
                if (traced.contains(chainId)) continue;
                UUID origin = chainOriginId.get(chainId);
                if (origin != null && traced.contains(origin)) {
                    traced.add(chainId);
                    grew = true;
                }
            }
            for (UUID chainId : new ArrayList<>(traced)) {
                UUID origin = chainOriginId.get(chainId);
                if (origin != null && chainIds.contains(origin) && traced.add(origin)) {
                    grew = true;
                }
            }
        }
        return traced;
    }

    private boolean packageTracesToPlan(UUID chainId, UUID planId) {
        if (chainId == null || planId == null) return false;
        if (bag() != null && bag().packageTraceReady) {
            return bag().packageTraceKeys.contains(chainId + "|" + planId);
        }
        if (!TableColumnCache.hasTable(jdbc, "purchase_package_item")) return false;
        try {
            var rows = jdbc.queryForList("""
                    SELECT 1
                    FROM purchase_package p
                    JOIN purchase_package_item i ON i.package_id = p.id
                    WHERE p.chain_id = ?::uuid
                      AND (i.plan_id = ?::uuid
                           OR i.plan_item_id IN (
                                SELECT id FROM purchase_plan_item WHERE plan_id = ?::uuid
                                  AND COALESCE(is_deleted, 0) = 0
                           ))
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", "p")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", "i") + """
                    LIMIT 1
                    """, chainId, planId, planId);
            return !rows.isEmpty();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static UUID asUuid(Object v) {
        if (v == null) return null;
        if (v instanceof UUID u) return u;
        try {
            return UUID.fromString(String.valueOf(v));
        } catch (Exception e) {
            return null;
        }
    }

    private static Map<String, Object> edgeOf(
            Map<String, Object> from, Map<String, Object> to, String edgeType, String label) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("fromKey", from.get("nodeKey"));
        e.put("toKey", to.get("nodeKey"));
        e.put("edgeType", edgeType);
        e.put("label", label);
        return e;
    }

    public List<Map<String, Object>> listLinks(UUID deviceId) {
        return jdbc.queryForList("""
                SELECT l.*, c.chain_no, c.title AS chain_title, a.attempt_no
                FROM device_lifecycle_link l
                LEFT JOIN purchase_biz_chain c ON c.id = l.chain_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, "c") + """
                LEFT JOIN purchase_biz_attempt a ON a.id = l.attempt_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, "a") + """
                WHERE l.device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, LINK, "l") + """
                ORDER BY l.linked_at DESC NULLS LAST, l.created_at DESC NULLS LAST
                """, deviceId);
    }

    public Map<String, Object> linkBackfill(UUID deviceId, UUID chainId, UUID attemptId, String remark, String client) {
        Map<String, Object> device = requireDevice(deviceId);
        requireChain(chainId);
        if (attemptId == null) {
            attemptId = findOpenAttemptId(chainId);
        }
        var exists = jdbc.queryForList("""
                SELECT id FROM device_lifecycle_link
                WHERE device_id = ?::uuid AND chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, LINK, null) + " LIMIT 1",
                deviceId, chainId);
        if (!exists.isEmpty()) {
            throw new BizException(400, "该设备已关联此采购过程");
        }
        return insertLink(device, chainId, attemptId, "backfill", remark, client);
    }

    public Map<String, Object> linkFormal(UUID deviceId, String chainNo, String client) {
        if (chainNo == null || chainNo.isBlank()) return null;
        Map<String, Object> device = requireDevice(deviceId);
        Map<String, Object> chain = ensureChainRow(chainNo.trim(), device, client);
        UUID chainId = UUID.fromString(chain.get("id").toString());
        var exists = jdbc.queryForList("""
                SELECT id FROM device_lifecycle_link
                WHERE device_id = ?::uuid AND chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, LINK, null) + " LIMIT 1",
                deviceId, chainId);
        if (!exists.isEmpty()) {
            return loadLink(UUID.fromString(exists.get(0).get("id").toString()));
        }
        UUID attemptId = findOpenAttemptId(chainId);
        return insertLink(device, chainId, attemptId, "formal", null, client);
    }

    public void unlinkBackfill(UUID deviceId, UUID linkId, String client) {
        var rows = jdbc.queryForList("""
                SELECT * FROM device_lifecycle_link WHERE id = ?::uuid AND device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, LINK, null), linkId, deviceId);
        if (rows.isEmpty()) throw new BizException(404, "关联不存在");
        if (!"backfill".equals(String.valueOf(rows.get(0).get("link_type")))) {
            throw new BizException(400, "入库时已关联的采购过程不可解除");
        }
        Map<String, Object> before = changeLog.loadRow(LINK, linkId);
        SoftDeleteSupport.softDelete(jdbc, LINK, linkId.toString(), client);
        changeLog.recordDelete(LINK, linkId, before, client);
    }

    private Map<String, Object> insertLink(Map<String, Object> device, UUID chainId, UUID attemptId,
                                           String linkType, String remark, String client) {
        UUID id = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, LINK, row);
        jdbc.update("""
                INSERT INTO device_lifecycle_link (
                  id, device_id, device_code, device_name, chain_id, attempt_id,
                  link_type, linked_at, remark, created_by, created_by_name, is_deleted, create_channel
                ) VALUES (
                  ?::uuid, ?::uuid, ?, ?, ?::uuid, ?::uuid,
                  ?, NOW(), ?, ?::uuid, ?, 0, ?
                )
                """,
                id, device.get("id"), device.get("device_code"), device.get("device_name"),
                chainId, attemptId, linkType, remark,
                row.get("created_by"), row.get("created_by_name"),
                client == null ? "web" : client);
        Map<String, Object> after = loadLink(id);
        changeLog.recordCreate(LINK, id, after, client);
        return after;
    }

    /**
     * 合同上挂有 business_chain_no 且尚未 formal/backfill 关联时，返回已有 chain 行 id 供投影。
     * 禁止在查看接口内 linkFormal 落库（禁路径猜归属 / 掩盖未挂 DEV-LINK）。
     */
    private UUID findUnlinkedContractChainId(Map<String, Object> device, Set<UUID> alreadyLinked) {
        Object contractId = device.get("contract_id");
        if (contractId == null) return null;
        var pcs = jdbc.queryForList("""
                SELECT business_chain_no FROM purchase_contract WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), contractId);
        if (pcs.isEmpty()) return null;
        Object no = pcs.get(0).get("business_chain_no");
        if (no == null || no.toString().isBlank()) return null;
        var chains = jdbc.queryForList(
                "SELECT id FROM purchase_biz_chain WHERE chain_no = ?"
                        + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null) + " LIMIT 1",
                no.toString().trim());
        if (chains.isEmpty()) return null;
        UUID chainId = UUID.fromString(chains.get(0).get("id").toString());
        if (alreadyLinked.contains(chainId)) return null;
        return chainId;
    }

    private List<Map<String, Object>> projectPurchaseNodes(
            UUID deviceId, UUID chainId, String linkType, Set<UUID> linkedChainIds) {
        return projectPurchaseNodes(deviceId, chainId, linkType, linkedChainIds, null, null);
    }

    private List<Map<String, Object>> projectPurchaseNodes(
            UUID deviceId, UUID chainId, String linkType, Set<UUID> linkedChainIds,
            Map<String, Object> preloadedChain, List<Map<String, Object>> preloadedAttempts) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        Map<String, Object> chain = preloadedChain;
        if (chain == null) {
            var chains = loadChainsByIds(List.of(chainId));
            chain = chains.get(chainId);
        }
        if (chain == null) return nodes;
        String chainNo = String.valueOf(chain.get("chain_no"));
        List<Map<String, Object>> attempts = preloadedAttempts;
        if (attempts == null) {
            attempts = loadAttemptsByChainIds(List.of(chainId)).getOrDefault(chainId, List.of());
        }

        Object planId = chain.get("plan_id");
        if (planId != null) {
            Map<String, Object> cachedPlan = bag() == null ? null : bag().plans.get(asUuid(planId));
            List<Map<String, Object>> plans = cachedOrQuery(
                    bag() == null ? null : (cachedPlan == null ? List.of() : List.of(cachedPlan)),
                    () -> jdbc.queryForList("""
                    SELECT id, plan_code, approval_status, apply_confirm_status, submit_status, accept_status,
                           fill_date, created_at, approved_at, accepted_at, confirmed_at,
                           suspend_status, suspended_at, void_status, voided_at
                    FROM purchase_plan WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), planId));
            if (!plans.isEmpty()) {
                Map<String, Object> p = plans.get(0);
                // 申请域/会签：仅在 formal（或非 backfill）链投影一次，避免旧链重复刷申请节点
                // AST-LC-UX-CHART-01：已挂子链的父链不再重复计划级节点
                boolean skipSharedPlanNodes = hasLinkedDescendant(chainId, linkedChainIds);
                boolean projectPlanAxis = !"backfill".equals(linkType) && !skipSharedPlanNodes;
                if (projectPlanAxis) {
                    int beforeDocs = nodes.size();
                    nodes.addAll(projectPlanDocNodes(p, linkType, chainNo));
                    if (nodes.size() == beforeDocs) {
                        nodes.addAll(projectPlanFieldNodes(p, linkType, chainNo));
                    }
                    var audits = cachedOrQuery(
                            bag() == null ? null : bag().auditsByPlan.getOrDefault(asUuid(planId), List.of()),
                            () -> jdbc.queryForList("""
                            SELECT id, biz_no, audit_level, auditor_name, signed_at, opinion, confirm_status, created_at
                            FROM biz_manual_audit_process
                            WHERE entity_type = 'purchase_plan' AND entity_id = ?::uuid
                              AND confirm_status = 'confirmed'
                            """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", null) + """
                            ORDER BY COALESCE(signed_at, created_at)
                            """, planId));
                    boolean emittedCsPre = false;
                    for (Map<String, Object> a : audits) {
                        Object at = firstNonNull(a.get("signed_at"), a.get("created_at"));
                        if (!emittedCsPre) {
                            // 会签前·继续：首条会签进程前一刻，标记进入会签
                            nodes.add(node("apply_cs_pre", "continue",
                                    "会签前·继续 " + nz(p.get("plan_code"), ""),
                                    p.get("plan_code"), "purchase_plan", planId,
                                    at, null, linkType, chainNo));
                            emittedCsPre = true;
                        }
                        nodes.add(node("apply_cs_ing", "continue",
                                "会签中·继续 · " + nz(a.get("audit_level"), "") + " · " + nz(a.get("auditor_name"), ""),
                                firstNonNull(a.get("biz_no"), p.get("plan_code")),
                                "biz_manual_audit_process", a.get("id"),
                                at, null, linkType, chainNo));
                    }
                }
                // PUR-FRONT-01：招标前阶段（按链优先；无链归属时挂计划）
                var fronts = cachedOrQuery(
                        bag() == null ? null : bag().frontsFor(chainId, asUuid(planId)),
                        () -> jdbc.queryForList("""
                        SELECT id, stage_no, stage, title, result, occurred_at, created_at, chain_id
                        FROM purchase_front_stage
                        WHERE chain_id = ?::uuid
                           OR (plan_id = ?::uuid AND chain_id IS NULL)
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_front_stage", null) + """
                        ORDER BY COALESCE(occurred_at, created_at)
                        """, chainId, planId));
                for (Map<String, Object> f : fronts) {
                    String st = String.valueOf(f.get("stage"));
                    nodes.add(node(st, mapFrontResult(f.get("result")),
                            nz(f.get("title"), STAGE_LABEL.getOrDefault(st, st)) + " " + nz(f.get("stage_no"), ""),
                            f.get("stage_no"), "purchase_front_stage", f.get("id"),
                            firstNonNull(f.get("occurred_at"), f.get("created_at")),
                            null, linkType, chainNo));
                }
                // 组包 / 标包（ORTHO 颗粒度，按 chain_id）
                nodes.addAll(projectPackageBidNodes(chainId, chainNo, linkType, attempts));
                // TRACE-LINK / Q-D1：议价环（挂 purchase_plan_item，不另建主单）
                // AST-LC-UX-CHART-01：须有议价发生时间或议价单号，禁止招标审核行冒充议价
                if (projectPlanAxis) {
                var bargains = cachedOrQuery(
                        bag() == null ? null : bag().bargainsByPlan.getOrDefault(asUuid(planId), List.of()),
                        () -> jdbc.queryForList("""
                        SELECT id, order_no, bargain_review_result, bargain_reviewed_at, bargain_at, created_at
                        FROM purchase_plan_item WHERE plan_id = ?::uuid
                          AND (bargain_at IS NOT NULL
                               OR (bargain_reviewed_at IS NOT NULL AND COALESCE(TRIM(order_no),'') <> ''))
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null) + """
                        ORDER BY COALESCE(bargain_reviewed_at, bargain_at, created_at)
                        """, planId));
                for (Map<String, Object> it : bargains) {
                    String result = it.get("bargain_review_result") == null
                            || it.get("bargain_review_result").toString().isBlank()
                            ? "completed"
                            : String.valueOf(it.get("bargain_review_result"));
                    nodes.add(node("bargain", result,
                            "议价 " + nz(it.get("order_no"), ""),
                            it.get("order_no"), "purchase_plan_item", it.get("id"),
                            firstNonNull(it.get("bargain_reviewed_at"),
                                    firstNonNull(it.get("bargain_at"), it.get("created_at"))),
                            null, linkType, chainNo));
                }
                }
                var items = cachedOrQuery(
                        bag() == null ? null : bag().biddingByPlan.getOrDefault(asUuid(planId), List.of()),
                        () -> jdbc.queryForList("""
                        SELECT id, order_no, bidding_no, bidding_review_result, bidding_review_comment,
                               bidding_reviewed_at, created_at
                        FROM purchase_plan_item WHERE plan_id = ?::uuid
                          AND bidding_reviewed_at IS NOT NULL
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null) + """
                        ORDER BY bidding_reviewed_at
                        """, planId));
                for (Map<String, Object> it : items) {
                    if (!attemptWindowCovers(attempts, it.get("bidding_reviewed_at"))) continue;
                    String result = String.valueOf(it.get("bidding_review_result"));
                    Integer attemptNo = resolveAttemptNo(attempts, it.get("bidding_reviewed_at"));
                    nodes.add(node("bidding", result,
                            "招标 " + nz(it.get("bidding_no"), it.get("order_no")),
                            it.get("bidding_no"), "purchase_plan_item", it.get("id"),
                            it.get("bidding_reviewed_at"), attemptNo, linkType, chainNo));
                }
                // TRACE-LINK：采购项目作标包替身（单计划；非 BID-PACK 多申请组包）
                if (projectPlanAxis) {
                var projects = cachedOrQuery(
                        bag() == null ? null : bag().projectsByPlan.getOrDefault(asUuid(planId), List.of()),
                        () -> jdbc.queryForList("""
                        SELECT id, project_code, project_name, status, approval_status,
                               bid_open_date, award_date, created_at
                        FROM purchase_project WHERE plan_id = ?::uuid
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null) + """
                        ORDER BY COALESCE(award_date, bid_open_date, created_at)
                        """, planId));
                for (Map<String, Object> pj : projects) {
                    nodes.add(node("project", mapProjectStatus(pj.get("status")),
                            "采购项目 " + nz(pj.get("project_code"), pj.get("project_name")),
                            pj.get("project_code"), "purchase_project", pj.get("id"),
                            firstNonNull(pj.get("award_date"),
                                    firstNonNull(pj.get("bid_open_date"), pj.get("created_at"))),
                            null, linkType, chainNo));
                }
                }
            }
        }

        List<Map<String, Object>> contracts = loadContractsForChain(chainNo, planId);
        for (Map<String, Object> c : contracts) {
            // 合同：优先 Doc 展开草案→自查→送签→盖章→生效，禁止单点「草案」直跳付款
            appendContractStageNodes(nodes, c, linkType, chainNo);
            // TRACE-LINK / Q-D1：付款期次进生命周期投影
            var pays = cachedOrQuery(
                    bag() == null ? null : bag().paymentsByContract.getOrDefault(asUuid(c.get("id")), List.of()),
                    () -> jdbc.queryForList("""
                    SELECT id, payment_no, payment_stage, payment_amount, status, approval_status,
                           confirm_status, payment_date, actual_payment_date, created_at
                    FROM contract_payment WHERE contract_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null) + """
                    ORDER BY COALESCE(actual_payment_date, payment_date, created_at)
                    """, c.get("id")));
            for (Map<String, Object> pay : pays) {
                String payResult = "confirmed".equals(String.valueOf(pay.get("confirm_status")))
                        || "paid".equals(String.valueOf(pay.get("status")))
                        ? "completed"
                        : mapApproval(pay.get("approval_status"));
                nodes.add(node("payment", payResult,
                        "付款 " + nz(pay.get("payment_no"), nz(pay.get("payment_stage"), "")),
                        pay.get("payment_no"), "contract_payment", pay.get("id"),
                        firstNonNull(pay.get("actual_payment_date"),
                                firstNonNull(pay.get("payment_date"), pay.get("created_at"))),
                        null, linkType, chainNo));
            }
            var accs = cachedOrQuery(
                    bag() == null ? null : bag().acceptancesByContract.getOrDefault(asUuid(c.get("id")), List.of()),
                    () -> jdbc.queryForList("""
                    SELECT id, acceptance_no, acceptance_status, acceptance_result, approval_status,
                           acceptance_date, created_at
                    FROM purchase_acceptance WHERE contract_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null) + """
                    ORDER BY COALESCE(acceptance_date, created_at)
                    """, c.get("id")));
            for (Map<String, Object> a : accs) {
                if (!acceptanceVisibleForDevice(a.get("id"), deviceId)) continue;
                appendAcceptanceStageNodes(nodes, a, linkType, chainNo);
            }
            var entries = cachedOrQuery(
                    bag() == null ? null : bag().entriesByContract.getOrDefault(asUuid(c.get("id")), List.of()),
                    () -> jdbc.queryForList("""
                    SELECT id, entry_no, status, created_at, entry_date
                    FROM device_entry WHERE contract_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", null), c.get("id")));
            for (Map<String, Object> e : entries) {
                if (!entryVisibleForDevice(e.get("id"), deviceId)) continue;
                String result = "completed".equals(String.valueOf(e.get("status"))) ? "completed" : "in_progress";
                nodes.add(node("entry", result,
                        "入库 " + nz(e.get("entry_no"), ""),
                        e.get("entry_no"), "device_entry", e.get("id"),
                        firstNonNull(e.get("entry_date"), e.get("created_at")),
                        null, linkType, chainNo));
            }
            // Q-D1：预台账（仅本设备已挂 device_id；未转正无 device_id 不在设备侧投影）
            var pres = cachedOrQuery(
                    bag() == null ? null : bag().preDevicesFor(asUuid(c.get("id")), deviceId),
                    () -> jdbc.queryForList("""
                    SELECT id, pre_no, device_name, status, chain_no, created_at, converted_at
                    FROM purchase_pre_device
                    WHERE contract_id = ?::uuid AND device_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", null) + """
                    ORDER BY COALESCE(converted_at, created_at)
                    """, c.get("id"), deviceId));
            for (Map<String, Object> pre : pres) {
                String preResult = "converted".equals(String.valueOf(pre.get("status")))
                        || pre.get("converted_at") != null ? "completed" : "in_progress";
                nodes.add(node("pre_device", preResult,
                        "预台账 " + nz(pre.get("pre_no"), pre.get("device_name")),
                        pre.get("pre_no"), "purchase_pre_device", pre.get("id"),
                        firstNonNull(pre.get("converted_at"), pre.get("created_at")),
                        null, linkType, chainNo));
            }
        }

        for (Map<String, Object> a : attempts) {
            if ("open".equals(String.valueOf(a.get("status"))) && "in_progress".equals(String.valueOf(a.get("result")))) {
                continue;
            }
            if (a.get("updated_at") == null && a.get("created_at") == null) continue;
            String result = String.valueOf(a.get("result") == null ? "" : a.get("result"));
            String fork = String.valueOf(a.get("fork_reason") == null ? "" : a.get("fork_reason"));
            // 关闭的流标/未通过 Attempt：显式落 method_award，支撑大跨度回跳可见
            if ("failed_bid".equals(result) || "rejected".equals(result) || "voided".equals(result)) {
                nodes.add(node("method_award", result,
                        "第 " + a.get("attempt_no") + " 次招标"
                                + ("failed_bid".equals(result) ? "流标" : ("rejected".equals(result) ? "未通过" : "作废"))
                                + "（" + nz(a.get("remark"), fork.isBlank() ? "attempt" : fork) + "）",
                        chainNo, ATTEMPT, a.get("id"),
                        firstNonNull(a.get("updated_at"), a.get("created_at")),
                        a.get("attempt_no"), linkType, chainNo));
            } else if (a.get("parent_attempt_id") != null || "repack".equals(fork) || "rebidding".equals(fork)) {
                // 再招/重组 fork 标记行
                String stage = "repack".equals(fork) ? "pack_doc" : "bidding";
                String r = "repack".equals(fork) ? "repacked" : result;
                nodes.add(node(stage, r,
                        "第 " + a.get("attempt_no") + " 次尝试（" + nz(fork, "rebidding") + "）",
                        chainNo, ATTEMPT, a.get("id"),
                        firstNonNull(a.get("created_at"), a.get("updated_at")),
                        a.get("attempt_no"), linkType, chainNo));
            }
        }
        return nodes;
    }

    private List<Map<String, Object>> projectUsageNodes(UUID deviceId) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        // AST-LC-UX-HOSP-FLOW-01：同设备流转统一 chainNo=flow:{deviceId}
        String flowChain = "flow:" + deviceId;
        var outs = jdbc.queryForList("""
                SELECT o.id, o.outbound_no, o.approval_status, o.created_at, o.outbound_date
                FROM device_outbound o
                INNER JOIN device_outbound_item i ON i.outbound_id = o.id
                WHERE i.device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_outbound", "o")
                + SoftDeleteSupport.notDeletedClause(jdbc, "device_outbound_item", "i") + """
                ORDER BY o.created_at
                """, deviceId);
        for (Map<String, Object> o : outs) {
            nodes.add(node("issue", mapApproval(o.get("approval_status")),
                    "出库 " + nz(o.get("outbound_no"), ""),
                    o.get("outbound_no"), "device_outbound", o.get("id"),
                    firstNonNull(o.get("outbound_date"), o.get("created_at")),
                    null, null, flowChain));
        }
        appendFlowTransferNodes(nodes, deviceId, flowChain);
        appendFlowStockReturnNodes(nodes, deviceId, flowChain);
        appendFlowGoodsReturnNodes(nodes, deviceId, flowChain);
        // AST-LC-UX-GRAN-01：维修持续条 + 子态/段 + 高额挂点（批量，禁止行级 N+1）
        appendRepairGranularityNodes(nodes, deviceId);
        var scraps = jdbc.queryForList("""
                SELECT DISTINCT s.id, s.scrap_no, s.status, s.approval_status, s.created_at, s.scrap_date
                FROM device_scrap s
                LEFT JOIN device_scrap_item i ON i.scrap_id = s.id AND COALESCE(i.is_deleted, 0) = 0
                WHERE (s.device_id = ?::uuid OR i.device_id = ?::uuid)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", "s") + """
                ORDER BY s.created_at
                """, deviceId, deviceId);
        for (Map<String, Object> s : scraps) {
            nodes.add(node("scrap", mapApproval(s.get("approval_status")),
                    "报废 " + nz(s.get("scrap_no"), ""),
                    s.get("scrap_no"), "device_scrap", s.get("id"),
                    firstNonNull(s.get("scrap_date"), s.get("created_at")),
                    null, null, null));
        }
        // 使用期扩展：保养 / 巡检 / PM / 计量 / 借调 / 盘点 / 不良事件（批量 IN，禁止行级 N+1）
        appendExecNodes(nodes, deviceId, "maintenance_execution", "maintenance_execution_item", "maintain", "保养");
        appendExecNodes(nodes, deviceId, "inspection_execution", "inspection_execution_item", "inspect", "巡检");
        appendExecNodes(nodes, deviceId, "pm_execution", "pm_execution_item", "pm", "PM");
        appendExecNodes(nodes, deviceId, "metrology_execution", "metrology_execution_item", "metrology", "计量");
        // AST-LC-UX-GRAN-01：借调持续条（审过↔归还审过）+ 里程碑打点
        appendLoanGranularityNodes(nodes, deviceId);
        // AST-LC-UX-HOSP-VIEW-01：已确认归属段 → 调配/归属变更
        appendOwnershipPeriodNodes(nodes, deviceId);
        var inv = jdbc.queryForList("""
                SELECT c.id, c.check_no, c.status, i.check_date, c.created_at
                FROM inventory_check_item i
                INNER JOIN inventory_check c ON c.id = i.check_id
                WHERE i.device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", "c") + """
                ORDER BY COALESCE(i.check_date, c.created_at)
                """, deviceId);
        for (Map<String, Object> r : inv) {
            nodes.add(node("inventory", String.valueOf(r.get("status")),
                    "盘点 " + nz(r.get("check_no"), ""),
                    r.get("check_no"), "inventory_check", r.get("id"),
                    firstNonNull(r.get("check_date"), r.get("created_at")),
                    null, null, null));
        }
        var adverse = jdbc.queryForList("""
                SELECT id, event_no, status, created_at, report_time
                FROM adverse_event WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "adverse_event", null) + """
                ORDER BY created_at
                """, deviceId);
        for (Map<String, Object> a : adverse) {
            nodes.add(node("adverse", String.valueOf(a.get("status")),
                    "不良事件 " + nz(a.get("event_no"), ""),
                    a.get("event_no"), "adverse_event", a.get("id"),
                    firstNonNull(a.get("report_time"), a.get("created_at")),
                    null, null, null));
        }
        return nodes;
    }

    /** AST-LC-UX-HOSP-FLOW-01：调拨 → 流转/调拨 */
    private void appendFlowTransferNodes(List<Map<String, Object>> nodes, UUID deviceId, String flowChain) {
        if (!TableColumnCache.hasTable(jdbc, "asset_transfer")) return;
        var rows = jdbc.queryForList("""
                SELECT id, transfer_no, status, approval_status, transfer_date, created_at, approved_at
                FROM asset_transfer WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "asset_transfer", null) + """
                ORDER BY COALESCE(transfer_date, created_at)
                """, deviceId);
        for (Map<String, Object> t : rows) {
            nodes.add(node("transfer", mapApproval(firstNonNull(t.get("approval_status"), t.get("status"))),
                    "调拨 " + nz(t.get("transfer_no"), ""),
                    t.get("transfer_no"), "asset_transfer", t.get("id"),
                    firstNonNull(t.get("transfer_date"),
                            firstNonNull(t.get("approved_at"), t.get("created_at"))),
                    null, null, flowChain));
        }
    }

    /** AST-LC-UX-HOSP-FLOW-01：退库单 → 流转/退库 */
    private void appendFlowStockReturnNodes(List<Map<String, Object>> nodes, UUID deviceId, String flowChain) {
        if (!TableColumnCache.hasTable(jdbc, "device_return")
                || !TableColumnCache.hasTable(jdbc, "device_return_item")) return;
        var rows = jdbc.queryForList("""
                SELECT r.id, r.return_no, r.status, r.approval_status, r.return_date, r.created_at
                FROM device_return r
                INNER JOIN device_return_item i ON i.return_id = r.id
                WHERE i.device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_return", "r")
                + SoftDeleteSupport.notDeletedClause(jdbc, "device_return_item", "i") + """
                GROUP BY r.id, r.return_no, r.status, r.approval_status, r.return_date, r.created_at
                ORDER BY COALESCE(r.return_date, r.created_at)
                """, deviceId);
        for (Map<String, Object> r : rows) {
            nodes.add(node("stock_return", mapApproval(firstNonNull(r.get("approval_status"), r.get("status"))),
                    "退库 " + nz(r.get("return_no"), ""),
                    r.get("return_no"), "device_return", r.get("id"),
                    firstNonNull(r.get("return_date"), r.get("created_at")),
                    null, null, flowChain));
        }
    }

    /** AST-LC-UX-HOSP-FLOW-01：退货单 → 流转/退货 */
    private void appendFlowGoodsReturnNodes(List<Map<String, Object>> nodes, UUID deviceId, String flowChain) {
        if (!TableColumnCache.hasTable(jdbc, "device_goods_return")
                || !TableColumnCache.hasTable(jdbc, "device_goods_return_item")) return;
        var rows = jdbc.queryForList("""
                SELECT r.id, r.return_no, r.status, r.approval_status, r.return_date, r.created_at
                FROM device_goods_return r
                INNER JOIN device_goods_return_item i ON i.return_id = r.id
                WHERE i.device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_goods_return", "r")
                + SoftDeleteSupport.notDeletedClause(jdbc, "device_goods_return_item", "i") + """
                GROUP BY r.id, r.return_no, r.status, r.approval_status, r.return_date, r.created_at
                ORDER BY COALESCE(r.return_date, r.created_at)
                """, deviceId);
        for (Map<String, Object> r : rows) {
            nodes.add(node("goods_return", mapApproval(firstNonNull(r.get("approval_status"), r.get("status"))),
                    "退货 " + nz(r.get("return_no"), ""),
                    r.get("return_no"), "device_goods_return", r.get("id"),
                    firstNonNull(r.get("return_date"), r.get("created_at")),
                    null, null, flowChain));
        }
    }

    /**
     * AST-LC-UX-HOSP-VIEW-01：已确认归属段 → 调配/归属变更。
     * 纠错不新开段故自然不上轴；draft/pending 排除；同设备 chainNo=own:{deviceId}。
     */
    private void appendOwnershipPeriodNodes(List<Map<String, Object>> nodes, UUID deviceId) {
        if (!TableColumnCache.hasTable(jdbc, "device_ownership_period")) return;
        var rows = jdbc.queryForList("""
                SELECT id, owner_type, dept_name, warehouse_name, effective_from, created_at,
                       source_biz_type, source_biz_no, change_reason, confirm_status
                FROM device_ownership_period
                WHERE device_id = ?::uuid AND confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_ownership_period", null) + """
                ORDER BY effective_from ASC NULLS LAST, created_at ASC NULLS LAST
                """, deviceId);
        if (rows.isEmpty()) return;
        String ownChain = "own:" + deviceId;
        String prevLabel = null;
        for (Map<String, Object> r : rows) {
            String curLabel = ownershipPeriodLabel(r);
            String title;
            if (prevLabel != null && !prevLabel.equals(curLabel)) {
                title = "归属 " + prevLabel + "→" + curLabel;
            } else {
                title = "归属 " + curLabel;
            }
            String bizNo = nz(r.get("source_biz_no"), "");
            if (!bizNo.isBlank()) {
                title = title + " " + bizNo;
            }
            Map<String, Object> n = node("ownership", "passed", title,
                    bizNo.isBlank() ? null : bizNo,
                    "device_ownership_period", r.get("id"),
                    firstNonNull(r.get("effective_from"), r.get("created_at")),
                    null, null, ownChain);
            if (r.get("source_biz_type") != null) {
                n.put("sourceBizType", r.get("source_biz_type"));
            }
            nodes.add(n);
            prevLabel = curLabel;
        }
    }

    private static String ownershipPeriodLabel(Map<String, Object> r) {
        String type = nz(r.get("owner_type"), "");
        if ("warehouse".equals(type)) {
            String wh = nz(r.get("warehouse_name"), "");
            return wh.isBlank() ? "库房" : wh;
        }
        String dept = nz(r.get("dept_name"), "");
        if (!dept.isBlank()) return dept;
        String wh = nz(r.get("warehouse_name"), "");
        return wh.isBlank() ? "—" : wh;
    }

    private void appendExecNodes(List<Map<String, Object>> nodes, UUID deviceId,
                                 String headTable, String itemTable, String stage, String label) {
        // 运维/计量：时间用 execute_start_time；AST-LC-UX-HOSP-RES-01 带明细 overall_result
        boolean hasOverall = TableColumnCache.columns(jdbc, itemTable).contains("overall_result");
        String overallSelect = hasOverall
                ? ", MAX(i.overall_result) AS overall_result"
                : ", CAST(NULL AS VARCHAR) AS overall_result";
        var rows = jdbc.queryForList("""
                SELECT h.id, h.execution_no, h.status, h.created_at,
                       h.execute_start_time AS started_at
                %s
                FROM %s h
                INNER JOIN %s i ON i.execution_id = h.id
                WHERE i.device_id = ?::uuid
                """.formatted(overallSelect, headTable, itemTable)
                + SoftDeleteSupport.notDeletedClause(jdbc, headTable, "h")
                + SoftDeleteSupport.notDeletedClause(jdbc, itemTable, "i") + """
                GROUP BY h.id, h.execution_no, h.status, h.created_at, h.execute_start_time
                ORDER BY COALESCE(h.execute_start_time, h.created_at)
                """, deviceId);
        for (Map<String, Object> r : rows) {
            String resultCode = mapOpsOverallResult(r.get("overall_result"), r.get("status"));
            nodes.add(node(stage, resultCode,
                    label + " " + nz(r.get("execution_no"), ""),
                    r.get("execution_no"), headTable, r.get("id"),
                    firstNonNull(r.get("started_at"), r.get("created_at")),
                    null, null, null));
        }
    }

    /** AST-LC-UX-HOSP-RES-01：明细 overall_result 优先；归一到可点亮结果码 */
    private static String mapOpsOverallResult(Object overall, Object status) {
        String o = overall == null ? "" : String.valueOf(overall).trim().toLowerCase();
        if (!o.isBlank() && !"null".equals(o)) {
            return switch (o) {
                case "pass", "passed", "qualified", "ok", "success" -> "qualified";
                case "fail", "failed", "unqualified", "rejected", "ng" -> "unqualified";
                case "pending", "draft", "na", "n/a" -> o.equals("na") || o.equals("n/a") ? "na" : "pending";
                default -> o;
            };
        }
        String s = status == null ? "" : String.valueOf(status).trim().toLowerCase();
        if ("completed".equals(s) || "approved".equals(s) || "closed".equals(s)) return "qualified";
        if ("rejected".equals(s) || "failed".equals(s)) return "unqualified";
        if (s.isBlank()) return "pending";
        return s;
    }

    /** Doc 事件 → 申请/组包/标包细分节点（仅 confirmed） */
    private List<Map<String, Object>> projectPlanDocNodes(Map<String, Object> plan, String linkType, String chainNo) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        Object planId = plan.get("id");
        Object planCode = plan.get("plan_code");
        var docs = cachedOrQuery(
                bag() == null ? null : bag().docs("purchase_plan", asUuid(planId)),
                () -> jdbc.queryForList("""
                SELECT id, event_type, remark, occurred_at, created_at, operator_name
                FROM sys_doc_change_log
                WHERE module = 'purchase' AND doc_type = 'purchase_plan' AND doc_id = ?::uuid
                  AND confirm_status = 'confirmed'
                ORDER BY COALESCE(occurred_at, created_at)
                """, planId));
        for (Map<String, Object> d : docs) {
            String et = String.valueOf(d.get("event_type") == null ? "" : d.get("event_type"));
            Object at = firstNonNull(d.get("occurred_at"), d.get("created_at"));
            MappedDoc m = mapPlanDocEvent(et, d.get("remark"), planId, at);
            if (m == null) continue;
            String title = nz(d.get("remark"), m.titleFallback) + " " + nz(planCode, "");
            nodes.add(node(m.stage, m.result, title, planCode,
                    "sys_doc_change_log", d.get("id"),
                    at, null, linkType, chainNo));
        }
        // AST-LC-UX-CHART-01：同阶段同时刻只保留先出现的一点（实时受理与补录受理勿叠点）
        LinkedHashMap<String, Map<String, Object>> uniq = new LinkedHashMap<>();
        for (Map<String, Object> n : nodes) {
            String k = n.get("stage") + "|" + n.get("occurred_at") + "|" + n.get("result");
            uniq.putIfAbsent(k, n);
        }
        return new ArrayList<>(uniq.values());
    }

    /** 作废/结束落点：按事件时刻会签进度选会签前/中/完成 */
    private String resolveCsProgressStage(Object planId, Object at) {
        if (planId == null) return "apply_cs_pre";
        if (bag() != null) {
            String ts = at == null ? null : String.valueOf(at);
            int auditCnt = 0;
            for (Map<String, Object> a : bag().auditsByPlan.getOrDefault(asUuid(planId), List.of())) {
                Object signed = firstNonNull(a.get("signed_at"), a.get("created_at"));
                if (ts == null || signed == null || String.valueOf(signed).compareTo(ts) <= 0) auditCnt++;
            }
            if (auditCnt > 0) {
                int doneCnt = 0;
                for (Map<String, Object> d : bag().docs("purchase_plan", asUuid(planId))) {
                    String et = String.valueOf(d.get("event_type") == null ? "" : d.get("event_type"));
                    if (!Set.of("audit_complete", "approve", "reject").contains(et)) continue;
                    Object occurred = firstNonNull(d.get("occurred_at"), d.get("created_at"));
                    if (ts == null || occurred == null || String.valueOf(occurred).compareTo(ts) <= 0) doneCnt++;
                }
                if (doneCnt > 0) return "apply_cs_done";
                return "apply_cs_ing";
            }
            return "apply_cs_pre";
        }
        Integer auditCnt = 0;
        try {
            auditCnt = jdbc.queryForObject("""
                    SELECT COUNT(1)::int FROM biz_manual_audit_process
                    WHERE entity_type = 'purchase_plan' AND entity_id = ?::uuid
                      AND confirm_status = 'confirmed'
                      AND COALESCE(signed_at, created_at) <= COALESCE(?::timestamptz, now())
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", null),
                    Integer.class, planId, at);
        } catch (Exception ignored) {
            auditCnt = 0;
        }
        if (auditCnt != null && auditCnt > 0) {
            // 若已有审核完成/通过类 Doc 早于或等于该时刻，视为会签完成段
            Integer doneCnt = 0;
            try {
                doneCnt = jdbc.queryForObject("""
                        SELECT COUNT(1)::int FROM sys_doc_change_log
                        WHERE module = 'purchase' AND doc_type = 'purchase_plan' AND doc_id = ?::uuid
                          AND confirm_status = 'confirmed'
                          AND event_type IN ('audit_complete', 'approve', 'reject')
                          AND COALESCE(occurred_at, created_at) <= COALESCE(?::timestamptz, now())
                        """, Integer.class, planId, at);
            } catch (Exception ignored) {
                doneCnt = 0;
            }
            if (doneCnt != null && doneCnt > 0) return "apply_cs_done";
            return "apply_cs_ing";
        }
        return "apply_cs_pre";
    }

    private List<Map<String, Object>> projectPlanFieldNodes(Map<String, Object> p, String linkType, String chainNo) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        Object code = p.get("plan_code");
        Object id = p.get("id");
        Object draftAt = firstNonNull(p.get("fill_date"), p.get("created_at"));
        if (draftAt != null) {
            nodes.add(node("apply_draft", "draft", "申请草稿 " + nz(code, ""), code, "purchase_plan", id,
                    draftAt, null, linkType, chainNo));
        }
        String submitStatus = String.valueOf(p.get("submit_status"));
        if ("submitted".equals(submitStatus) || p.get("accepted_at") != null || p.get("approved_at") != null) {
            nodes.add(node("apply_submit", "submitted", "提交申请 " + nz(code, ""), code, "purchase_plan", id,
                    firstNonNull(p.get("accepted_at"), firstNonNull(p.get("created_at"), draftAt)),
                    null, linkType, chainNo));
        }
        if ("withdrawn".equals(submitStatus)) {
            nodes.add(node("apply_withdraw", "withdrawn", "撤回申请 " + nz(code, ""), code, "purchase_plan", id,
                    firstNonNull(p.get("updated_at"), draftAt),
                    null, linkType, chainNo));
        }
        if (p.get("accepted_at") != null || "accepted".equals(String.valueOf(p.get("accept_status")))) {
            nodes.add(node("apply_accept", "accepted", "受理 " + nz(code, ""), code, "purchase_plan", id,
                    firstNonNull(p.get("accepted_at"), p.get("created_at")),
                    null, linkType, chainNo));
        }
        if ("returned".equals(String.valueOf(p.get("accept_status")))) {
            nodes.add(node("apply_return", "returned", "打回 " + nz(code, ""), code, "purchase_plan", id,
                    firstNonNull(p.get("updated_at"), p.get("created_at")),
                    null, linkType, chainNo));
        }
        if (p.get("approved_at") != null || "approved".equals(String.valueOf(p.get("approval_status")))
                || "rejected".equals(String.valueOf(p.get("approval_status")))) {
            String finalResult = "rejected".equals(String.valueOf(p.get("approval_status"))) ? "rejected" : "passed";
            nodes.add(node("apply_cs_done", finalResult,
                    ("rejected".equals(finalResult) ? "会签不通过 " : "会签通过 ") + nz(code, ""),
                    code, "purchase_plan", id,
                    firstNonNull(p.get("approved_at"), p.get("created_at")),
                    null, linkType, chainNo));
        }
        if (p.get("confirmed_at") != null || "confirmed".equals(String.valueOf(p.get("apply_confirm_status")))) {
            nodes.add(node("apply_confirm", "passed", "申请确认 " + nz(code, ""), code, "purchase_plan", id,
                    firstNonNull(p.get("confirmed_at"), p.get("approved_at")),
                    null, linkType, chainNo));
        }
        if (p.get("suspended_at") != null) {
            Object sat = p.get("suspended_at");
            nodes.add(node(resolveCsProgressStage(id, sat), "suspend", "申请挂起 " + nz(code, ""), code, "purchase_plan", id,
                    sat, null, linkType, chainNo));
        }
        if (p.get("voided_at") != null || "voided".equals(String.valueOf(p.get("void_status")))) {
            Object vat = firstNonNull(p.get("voided_at"), p.get("created_at"));
            nodes.add(node(resolveCsProgressStage(id, vat), "voided", "申请作废 " + nz(code, ""), code, "purchase_plan", id,
                    vat, null, linkType, chainNo));
        }
        return nodes;
    }

    private List<Map<String, Object>> projectPackageBidNodes(
            UUID chainId, String chainNo, String linkType, List<Map<String, Object>> attempts) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        var pkgs = cachedOrQuery(
                bag() == null ? null : bag().packagesByChain.getOrDefault(chainId, List.of()),
                () -> jdbc.queryForList("""
                SELECT id, package_no, title, package_lock_status, self_check_status, void_status,
                       locked_at, created_at, updated_at
                FROM purchase_package WHERE chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", null) + """
                ORDER BY COALESCE(created_at, locked_at)
                """, chainId));
        for (Map<String, Object> pkg : pkgs) {
            Object no = pkg.get("package_no");
            nodes.add(node("pack_doc", "passed",
                    "组包 " + nz(no, pkg.get("title")),
                    no, "purchase_package", pkg.get("id"),
                    pkg.get("created_at"), null, linkType, chainNo));
            var pkgDocs = cachedOrQuery(
                    bag() == null ? null : bag().docs("purchase_package", asUuid(pkg.get("id"))),
                    () -> jdbc.queryForList("""
                    SELECT id, event_type, remark, occurred_at, created_at
                    FROM sys_doc_change_log
                    WHERE module = 'purchase' AND doc_type = 'purchase_package' AND doc_id = ?::uuid
                      AND confirm_status = 'confirmed'
                    ORDER BY COALESCE(occurred_at, created_at)
                    """, pkg.get("id")));
            boolean docSelfCheck = pkgDocs.stream().anyMatch(d -> {
                String et = String.valueOf(d.get("event_type") == null ? "" : d.get("event_type"));
                return et.startsWith("self_check_");
            });
            boolean docLock = pkgDocs.stream().anyMatch(d ->
                    "package_lock".equals(String.valueOf(d.get("event_type") == null ? "" : d.get("event_type"))));
            boolean docVoid = pkgDocs.stream().anyMatch(d -> {
                String et = String.valueOf(d.get("event_type") == null ? "" : d.get("event_type"));
                return "void".equals(et) || "voided".equals(et);
            });
            // AST-LC-UX-CHART-01：有 Doc 时不再用字段回落叠点
            if (!docSelfCheck && ("passed".equals(String.valueOf(pkg.get("self_check_status")))
                    || "submitted".equals(String.valueOf(pkg.get("self_check_status"))))) {
                nodes.add(node("pack_lock", "passed",
                        "办内自查 " + nz(no, ""),
                        no, "purchase_package", pkg.get("id"),
                        firstNonNull(pkg.get("locked_at"), pkg.get("created_at")),
                        null, linkType, chainNo));
            }
            if (!docLock && "locked".equals(String.valueOf(pkg.get("package_lock_status"))) && pkg.get("locked_at") != null) {
                nodes.add(node("pack_lock", "passed",
                        "组包锁定 " + nz(no, ""),
                        no, "purchase_package", pkg.get("id"),
                        pkg.get("locked_at"), null, linkType, chainNo));
            }
            if (!docVoid && "voided".equals(String.valueOf(pkg.get("void_status")))) {
                nodes.add(node("pack_doc", "voided",
                        "组包作废 " + nz(no, ""),
                        no, "purchase_package", pkg.get("id"),
                        firstNonNull(pkg.get("updated_at"), pkg.get("locked_at")),
                        null, linkType, chainNo));
            }
            for (Map<String, Object> d : pkgDocs) {
                String et = String.valueOf(d.get("event_type") == null ? "" : d.get("event_type"));
                if ("self_check_pass".equals(et) || "self_check_submit".equals(et) || "self_check_return".equals(et)) {
                    String r = "self_check_return".equals(et) ? "returned" : "passed";
                    nodes.add(node("pack_lock", r, nz(d.get("remark"), "办内自查") + " " + nz(no, ""),
                            no, "sys_doc_change_log", d.get("id"),
                            firstNonNull(d.get("occurred_at"), d.get("created_at")),
                            null, linkType, chainNo));
                } else if ("package_lock".equals(et) || "suspend".equals(et) || "resume".equals(et)) {
                    String r = "suspend".equals(et) ? "suspend" : ("resume".equals(et) ? "resume" : "passed");
                    nodes.add(node("pack_lock", r, nz(d.get("remark"), et) + " " + nz(no, ""),
                            no, "sys_doc_change_log", d.get("id"),
                            firstNonNull(d.get("occurred_at"), d.get("created_at")),
                            null, linkType, chainNo));
                } else if ("repack_from_failed_bid".equals(et) || "repack".equals(et)) {
                    nodes.add(node("pack_doc", "repacked",
                            nz(d.get("remark"), "流标后重新组包") + " " + nz(no, ""),
                            no, "sys_doc_change_log", d.get("id"),
                            firstNonNull(d.get("occurred_at"), d.get("created_at")),
                            null, linkType, chainNo));
                } else if ("void".equals(et) || "voided".equals(et)) {
                    nodes.add(node("pack_doc", "voided",
                            nz(d.get("remark"), "组包作废") + " " + nz(no, ""),
                            no, "sys_doc_change_log", d.get("id"),
                            firstNonNull(d.get("occurred_at"), d.get("created_at")),
                            null, linkType, chainNo));
                }
            }
        }
        var bids = cachedOrQuery(
                bag() == null ? null : bag().bidsByChain.getOrDefault(chainId, List.of()),
                () -> jdbc.queryForList("""
                SELECT id, bid_no, title, bid_publish_status, bid_exec_status, void_status,
                       attempt_no, published_at, created_at, updated_at
                FROM purchase_bid WHERE chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_bid", null) + """
                ORDER BY COALESCE(published_at, created_at)
                """, chainId));
        for (Map<String, Object> b : bids) {
            Object no = b.get("bid_no");
            Integer att = b.get("attempt_no") instanceof Number n ? n.intValue() : resolveAttemptNo(attempts, b.get("published_at"));
            var bidDocs = cachedOrQuery(
                    bag() == null ? null : bag().docs("purchase_bid", asUuid(b.get("id"))),
                    () -> jdbc.queryForList("""
                    SELECT id, event_type, remark, occurred_at, created_at
                    FROM sys_doc_change_log
                    WHERE module = 'purchase' AND doc_type = 'purchase_bid' AND doc_id = ?::uuid
                      AND confirm_status = 'confirmed'
                    ORDER BY COALESCE(occurred_at, created_at)
                    """, b.get("id")));
            boolean docPublish = bidDocs.stream().anyMatch(d ->
                    "bid_publish".equals(String.valueOf(d.get("event_type") == null ? "" : d.get("event_type"))));
            if (!docPublish) {
                nodes.add(node("method_publish",
                        "published".equals(String.valueOf(b.get("bid_publish_status"))) ? "passed" : "in_progress",
                        "标包发布 " + nz(no, b.get("title")),
                        no, "purchase_bid", b.get("id"),
                        firstNonNull(b.get("published_at"), b.get("created_at")),
                        att, linkType, chainNo));
            }
            for (Map<String, Object> d : bidDocs) {
                MappedDoc m = mapBidDocEvent(String.valueOf(d.get("event_type") == null ? "" : d.get("event_type")));
                if (m == null) continue;
                nodes.add(node(m.stage, m.result, nz(d.get("remark"), m.titleFallback) + " " + nz(no, ""),
                        no, "sys_doc_change_log", d.get("id"),
                        firstNonNull(d.get("occurred_at"), d.get("created_at")),
                        att, linkType, chainNo));
            }
            if ("voided".equals(String.valueOf(b.get("void_status"))) && bidDocs.isEmpty()) {
                nodes.add(node("method_award", "failed_bid", "标包作废/流标 " + nz(no, ""),
                        no, "purchase_bid", b.get("id"),
                        firstNonNull(b.get("updated_at"), b.get("published_at")),
                        att, linkType, chainNo));
            }
        }
        return nodes;
    }

    private record MappedDoc(String stage, String result, String titleFallback) {}

    private MappedDoc mapPlanDocEvent(String et, Object remark, Object planId, Object at) {
        return switch (et) {
            case "created", "draft" -> new MappedDoc("apply_draft", "draft", "申请草稿");
            case "submit", "resubmit" -> new MappedDoc("apply_submit", "submitted", "提交申请");
            case "withdraw" -> new MappedDoc("apply_withdraw", "withdrawn", "撤回申请");
            case "accept" -> new MappedDoc("apply_accept", "accepted", "受理");
            case "return", "plan_return" -> new MappedDoc("apply_return", "returned", "打回");
            case "reject" -> new MappedDoc("apply_cs_done", "rejected", "会签不通过");
            case "manual_audit_confirm" -> null; // 会签明细由 biz_manual_audit_process 投影，避免双写叠点
            // 打回清待审草稿的中止不进历程主轴（打回→草稿→再提交→受理→会签）
            case "manual_audit_abort" -> null;
            case "audit_complete", "approve" -> new MappedDoc("apply_cs_done", "passed", "会签通过");
            case "confirm" -> new MappedDoc("apply_confirm", "passed", "申请确认");
            case "budget_source" -> new MappedDoc("budget_source", "passed", "预算来源");
            case "budget_verify" -> new MappedDoc("budget_verify", "passed", "预算核验");
            case "budget_occupy" -> new MappedDoc("budget_occupy", "passed", "预算占用");
            case "suspend" -> new MappedDoc(resolveCsProgressStage(planId, at), "suspend", "申请挂起");
            case "resume" -> new MappedDoc(resolveCsProgressStage(planId, at), "resume", "申请恢复");
            case "void" -> new MappedDoc(resolveCsProgressStage(planId, at), "voided", "申请作废");
            case "end", "ended" -> new MappedDoc(resolveCsProgressStage(planId, at), "ended", "申请结束");
            case "phase_packaged", "phase_bidding", "phase_awarded", "phase_contracted",
                 "phase_accepting", "phase_closed" -> null; // 阶段投影由业务单表达，避免重复
            default -> {
                String r = remark == null ? "" : String.valueOf(remark);
                if (r.contains("草稿")) yield new MappedDoc("apply_draft", "draft", r);
                if (r.contains("打回") || r.contains("退回")) yield new MappedDoc("apply_return", "returned", r);
                if (r.contains("撤回")) yield new MappedDoc("apply_withdraw", "withdrawn", r);
                if (r.contains("提交")) yield new MappedDoc("apply_submit", "submitted", r);
                if (r.contains("挂起")) yield new MappedDoc(resolveCsProgressStage(planId, at), "suspend", r);
                if (r.contains("恢复")) yield new MappedDoc(resolveCsProgressStage(planId, at), "resume", r);
                if (r.contains("作废")) yield new MappedDoc(resolveCsProgressStage(planId, at), "voided", r);
                if (r.contains("结束") && !r.contains("会签")) {
                    yield new MappedDoc(resolveCsProgressStage(planId, at), "ended", r);
                }
                if (r.contains("会签前")) yield new MappedDoc("apply_cs_pre", "continue", r);
                if (r.contains("会签中") || r.contains("会签")) yield new MappedDoc("apply_cs_ing", "continue", r);
                if (r.contains("审核") || r.contains("批复") || r.contains("不通过") || r.contains("会签完成")) {
                    yield new MappedDoc("apply_cs_done", r.contains("不通过") ? "rejected" : "passed", r);
                }
                yield null;
            }
        };
    }

    private static MappedDoc mapBidDocEvent(String et) {
        return switch (et) {
            case "bid_pre", "enter_bidding" -> new MappedDoc("method_bid_pre", "continue", "招标前");
            case "bid_ing", "bidding", "phase_bidding" -> new MappedDoc("method_bidding", "continue", "招标中");
            case "bid_done", "bidding_done" -> new MappedDoc("method_bid_done", "passed", "招标完成");
            case "bid_publish" -> new MappedDoc("method_publish", "passed", "发布");
            case "clarify" -> new MappedDoc("method_clarify", "passed", "澄清答疑");
            case "notice" -> new MappedDoc("method_notice", "passed", "公示");
            case "prequal" -> new MappedDoc("method_prequal", "passed", "预审");
            case "negotiate" -> new MappedDoc("method_negotiate", "passed", "谈判");
            case "bid_open" -> new MappedDoc("method_open", "passed", "开标");
            case "bid_eval" -> new MappedDoc("method_eval", "passed", "评标");
            case "phase_award", "award_public" -> new MappedDoc("method_award", "passed", "定标");
            case "void", "bid_abort_flow", "bid_halt_scope" -> new MappedDoc("method_award", "failed_bid", "流标/作废");
            case "suspend" -> new MappedDoc("method_bidding", "suspend", "招标挂起");
            case "resume" -> new MappedDoc("method_bidding", "resume", "招标恢复");
            default -> null;
        };
    }

    private Map<String, Object> node(String stage, String result, String title, Object bizNo,
                                     String refTable, Object refId, Object occurredAt,
                                     Object attemptNo, String linkType, String chainNo) {
        Map<String, Object> n = new LinkedHashMap<>();
        n.put("stage", stage);
        n.put("stageLabel", STAGE_LABEL.getOrDefault(stage, stage));
        n.put("result", result);
        n.put("resultLabel", RESULT_LABEL.getOrDefault(result, result == null ? "—" : String.valueOf(result)));
        n.put("title", title);
        n.put("bizNo", bizNo);
        n.put("refTable", refTable);
        n.put("refId", refId);
        n.put("occurred_at", formatBizTime(occurredAt));
        n.put("attemptNo", attemptNo);
        n.put("linkType", linkType);
        n.put("chainNo", chainNo);
        return n;
    }

    /** AST-LC-PUR-SLOT-AXIS-01：本设备在本链上的台份；折返链走来源/取代外键，禁止按时间猜。 */
    private Map<String, Object> resolveSlotForDeviceChain(UUID deviceId, UUID chainId) {
        if (deviceId == null || chainId == null || !TableColumnCache.hasTable(jdbc, SLOT)) {
            return null;
        }
        var bound = jdbc.queryForList("""
                SELECT id, slot_no, serial_number, status, device_id, origin_slot_id, superseded_by_slot_id, chain_no
                FROM purchase_unit_slot
                WHERE chain_id = ?::uuid AND device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, null) + """
                ORDER BY unit_seq
                LIMIT 1
                """, chainId, deviceId);
        if (!bound.isEmpty()) {
            return bound.get(0);
        }
        var lineage = jdbc.queryForList("""
                SELECT s.id, s.slot_no, s.serial_number, s.status, s.device_id,
                       s.origin_slot_id, s.superseded_by_slot_id, s.chain_no
                FROM purchase_unit_slot s
                WHERE s.chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, "s") + """
                  AND (
                    s.superseded_by_slot_id IN (
                        SELECT b.id FROM purchase_unit_slot b
                        WHERE b.device_id = ?::uuid
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, "b") + """
                    )
                    OR s.id IN (
                        SELECT b.origin_slot_id FROM purchase_unit_slot b
                        WHERE b.device_id = ?::uuid AND b.origin_slot_id IS NOT NULL
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, "b") + """
                    )
                  )
                ORDER BY s.unit_seq
                LIMIT 1
                """, chainId, deviceId, deviceId);
        return lineage.isEmpty() ? null : lineage.get(0);
    }

    /** AST-LC-PUR-OBLIQUE-01：链起源编号，供斜视图按早期/后期分支排序。 */
    private void stampOriginChainNo(List<Map<String, Object>> nodes) {
        if (nodes == null || nodes.isEmpty() || !TableColumnCache.hasTable(jdbc, CHAIN)) return;
        Map<String, String> originByChain = new HashMap<>();
        List<String> chainNos = new ArrayList<>();
        for (Map<String, Object> n : nodes) {
            String chainNo = n.get("chainNo") == null ? "" : String.valueOf(n.get("chainNo"));
            if (chainNo.isBlank() || chainNo.contains(":") || originByChain.containsKey(chainNo)) continue;
            originByChain.put(chainNo, "");
            chainNos.add(chainNo);
        }
        if (!chainNos.isEmpty()) {
            String placeholders = String.join(",", Collections.nCopies(chainNos.size(), "?"));
            var rows = jdbc.queryForList("""
                    SELECT c.chain_no, p.chain_no AS origin_chain_no
                    FROM purchase_biz_chain c
                    LEFT JOIN purchase_biz_chain p ON p.id = c.origin_chain_id
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, "p") + """
                    WHERE c.chain_no IN (""" + placeholders + ")"
                    + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, "c"), chainNos.toArray());
            for (Map<String, Object> row : rows) {
                if (row.get("chain_no") == null) continue;
                String origin = row.get("origin_chain_no") == null ? "" : String.valueOf(row.get("origin_chain_no"));
                originByChain.put(String.valueOf(row.get("chain_no")), origin);
            }
        }
        for (Map<String, Object> n : nodes) {
            String chainNo = n.get("chainNo") == null ? "" : String.valueOf(n.get("chainNo"));
            String origin = originByChain.getOrDefault(chainNo, "");
            if (!origin.isBlank()) n.put("originChainNo", origin);
        }
    }

    /** AST-LC-PUR-INTERACT-01：单据变更日志回到所属业务单据，禁止按时间猜。 */
    private void stampOriginDocs(List<Map<String, Object>> nodes) {
        if (nodes == null || nodes.isEmpty()) return;
        Map<String, Map<String, Object>> logs = new HashMap<>();
        if (TableColumnCache.hasTable(jdbc, "sys_doc_change_log")) {
            Set<UUID> ids = new LinkedHashSet<>();
            for (Map<String, Object> n : nodes) {
                if (!"sys_doc_change_log".equals(String.valueOf(n.get("refTable")))) continue;
                UUID id = asUuid(n.get("refId"));
                if (id != null) ids.add(id);
            }
            if (!ids.isEmpty()) {
                try {
                    var rows = jdbc.queryForList(
                            "SELECT id, doc_type, doc_id FROM sys_doc_change_log WHERE id IN ("
                                    + uuidPlaceholders(ids.size()) + ")",
                            ids.toArray());
                    for (Map<String, Object> row : rows) {
                        if (row.get("id") != null) logs.put(String.valueOf(row.get("id")), row);
                    }
                } catch (Exception ignored) {
                    // 投影只读，缺日志时保持原节点
                }
            }
        }
        Map<String, Map<String, Object>> audits = new HashMap<>();
        if (TableColumnCache.hasTable(jdbc, "biz_manual_audit_process")) {
            Set<UUID> auditIds = new LinkedHashSet<>();
            for (Map<String, Object> n : nodes) {
                if (!"biz_manual_audit_process".equals(String.valueOf(n.get("refTable")))) continue;
                UUID id = asUuid(n.get("refId"));
                if (id != null) auditIds.add(id);
            }
            if (!auditIds.isEmpty()) {
                try {
                    var rows = jdbc.queryForList(
                            "SELECT id, entity_type, entity_id FROM biz_manual_audit_process WHERE id IN ("
                                    + uuidPlaceholders(auditIds.size()) + ")"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", null),
                            auditIds.toArray());
                    for (Map<String, Object> row : rows) {
                        if (row.get("id") != null) audits.put(String.valueOf(row.get("id")), row);
                    }
                } catch (Exception ignored) {
                    // 投影只读，缺会签进程时保持原节点
                }
            }
        }
        for (Map<String, Object> n : nodes) {
            String table = String.valueOf(n.getOrDefault("refTable", ""));
            Object refId = n.get("refId");
            if ("sys_doc_change_log".equals(table)) {
                Map<String, Object> log = logs.get(String.valueOf(refId));
                if (log != null && log.get("doc_type") != null && log.get("doc_id") != null) {
                    n.put("originTable", log.get("doc_type"));
                    n.put("originId", log.get("doc_id"));
                }
                continue;
            }
            if ("biz_manual_audit_process".equals(table) && refId != null) {
                Map<String, Object> audit = audits.get(String.valueOf(refId));
                if (audit != null && audit.get("entity_type") != null && audit.get("entity_id") != null) {
                    n.put("originTable", audit.get("entity_type"));
                    n.put("originId", audit.get("entity_id"));
                    continue;
                }
            }
            if (refId != null && !table.isBlank() && !"null".equals(table)) {
                n.put("originTable", table);
                n.put("originId", refId);
            }
        }
    }

    /** AST-LC-PUR-INTERACT-01：单据总表展示「编码 名称」，名称取业务单据正式字段。 */
    private void stampDocNames(List<Map<String, Object>> nodes) {
        if (nodes == null || nodes.isEmpty()) return;
        Map<String, LinkedHashSet<UUID>> idsByTable = new LinkedHashMap<>();
        for (Map<String, Object> n : nodes) {
            String table = String.valueOf(n.getOrDefault("originTable", ""));
            UUID id = asUuid(n.get("originId"));
            if (id == null || table.isBlank() || "null".equals(table)) continue;
            idsByTable.computeIfAbsent(table, k -> new LinkedHashSet<>()).add(id);
        }
        Map<String, String> names = new HashMap<>();
        for (Map.Entry<String, LinkedHashSet<UUID>> e : idsByTable.entrySet()) {
            loadDocNames(e.getKey(), e.getValue(), names);
        }
        for (Map<String, Object> n : nodes) {
            String table = String.valueOf(n.getOrDefault("originTable", ""));
            Object id = n.get("originId");
            if (id == null) continue;
            String name = names.get(table + ":" + id);
            if (name != null && !name.isBlank()) n.put("docName", name);
        }
    }

    private void loadDocNames(String table, Set<UUID> ids, Map<String, String> names) {
        if (ids == null || ids.isEmpty() || !TableColumnCache.hasTable(jdbc, table)) return;
        String nameExpr = switch (table) {
            case "purchase_plan", "purchase_plan_item", "purchase_pre_device" ->
                    TableColumnCache.hasColumn(jdbc, table, "device_name") ? "device_name" : null;
            case "purchase_front_stage", "purchase_package", "purchase_bid" ->
                    TableColumnCache.hasColumn(jdbc, table, "title") ? "title" : null;
            case "purchase_project" ->
                    TableColumnCache.hasColumn(jdbc, table, "project_name") ? "project_name" : null;
            case "purchase_contract" ->
                    TableColumnCache.hasColumn(jdbc, table, "contract_name") ? "contract_name" : null;
            case "contract_payment" ->
                    TableColumnCache.hasColumn(jdbc, table, "payment_stage") ? "payment_stage" : null;
            case "purchase_acceptance" ->
                    TableColumnCache.hasColumn(jdbc, table, "accept_kind") ? "accept_kind"
                            : (TableColumnCache.hasColumn(jdbc, table, "accept_stage") ? "accept_stage" : null);
            case "device_entry" ->
                    TableColumnCache.hasColumn(jdbc, table, "entry_type") ? "entry_type" : null;
            case "purchase_biz_attempt" ->
                    TableColumnCache.hasColumn(jdbc, table, "attempt_no") ? "attempt_no" : null;
            default -> null;
        };
        if (nameExpr == null) return;
        String placeholders = ids.stream().map(id -> "?::uuid").collect(Collectors.joining(","));
        try {
            var rows = jdbc.queryForList(
                    "SELECT id, " + nameExpr + " AS doc_name FROM " + table
                            + " WHERE id IN (" + placeholders + ")"
                            + SoftDeleteSupport.notDeletedClause(jdbc, table, null),
                    ids.toArray());
            for (Map<String, Object> row : rows) {
                String label = docNameLabel(table, nameExpr, row.get("doc_name"));
                if (label.isBlank() || row.get("id") == null) continue;
                names.put(table + ":" + row.get("id"), label);
            }
        } catch (Exception ignored) {
            // 投影只读，缺名称时总表只显示编码
        }
    }

    private static String docNameLabel(String table, String column, Object raw) {
        if (raw == null) return "";
        String value = String.valueOf(raw).trim();
        if (value.isBlank() || "null".equals(value)) return "";
        if ("contract_payment".equals(table)) {
            return switch (value) {
                case "advance" -> "预付款";
                case "delivery" -> "到货款";
                case "acceptance" -> "验收款";
                case "warranty" -> "质保金";
                default -> "";
            };
        }
        if ("purchase_acceptance".equals(table)) {
            if ("accept_kind".equals(column)) {
                return switch (value) {
                    case "arrival" -> "到货验收";
                    case "trial" -> "试运行验收";
                    case "final" -> "终验";
                    case "combined" -> "合并验收";
                    case "reinspect" -> "整改再验";
                    default -> "";
                };
            }
            return switch (value) {
                case "arrival" -> "到货初验";
                case "trial" -> "安装试运行";
                case "final" -> "终验办结";
                default -> "";
            };
        }
        if ("device_entry".equals(table)) {
            return switch (value) {
                case "purchase" -> "采购入库";
                case "donation" -> "捐赠入库";
                case "transfer_in" -> "调拨入库";
                default -> "";
            };
        }
        if ("purchase_biz_attempt".equals(table)) {
            return "第" + value + "轮";
        }
        return value;
    }

    /** AST-LC-PUR-SLOT-LIST-01：按单据/明细/台份外键补明细与台份，禁止按时间猜。 */
    private void enrichPurchaseNodeItems(List<Map<String, Object>> nodes, UUID deviceId) {
        if (nodes == null) return;
        preloadDocItems(nodes, deviceId);
        for (Map<String, Object> n : nodes) {
            String table = String.valueOf(n.getOrDefault("originTable", n.getOrDefault("refTable", "")));
            Object refId = n.get("originId") != null ? n.get("originId") : n.get("refId");
            Object chainNo = n.get("chainNo");
            List<Map<String, Object>> items = loadDocItems(table, refId, chainNo, deviceId);
            if (items.isEmpty() && n.get("slot_no") != null) {
                Map<String, Object> fallback = new LinkedHashMap<>();
                fallback.put("item_name", n.get("title"));
                fallback.put("item_no", n.get("bizNo"));
                fallback.put("slots", slotsForPlanItem(null, n.get("slot_no"), n.get("chainNo")));
                items = List.of(fallback);
            }
            n.put("items", items);
        }
    }

    private List<Map<String, Object>> loadDocItems(String table, Object refId, Object chainNo, UUID deviceId) {
        if (refId == null || String.valueOf(refId).isBlank()) return new ArrayList<>();
        try {
            return switch (table) {
                case "purchase_plan" -> planItems(refId);
                case "purchase_plan_item" -> planItemById(refId);
                case "purchase_package" -> packageItems(refId, chainNo, deviceId);
                case "purchase_contract" -> contractItems(refId, chainNo, deviceId);
                case "purchase_acceptance" -> acceptanceItems(refId, chainNo, deviceId);
                case "purchase_pre_device" -> preDeviceItems(refId);
                case "device_entry" -> entryItems(refId);
                default -> new ArrayList<>();
            };
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
    }

    private List<Map<String, Object>> planItems(Object planId) {
        if (!TableColumnCache.hasTable(jdbc, "purchase_plan_item")) return new ArrayList<>();
        var rows = cachedOrQuery(
                bag() == null ? null : bag().planItemsByPlan.getOrDefault(asUuid(planId), List.of()),
                () -> jdbc.queryForList("""
                SELECT id, order_no, device_name, specification, quantity
                FROM purchase_plan_item WHERE plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null) + """
                ORDER BY order_no
                """, planId));
        return decorateItems(rows, "id", "order_no", "device_name", null, null, false);
    }

    private List<Map<String, Object>> planItemById(Object itemId) {
        if (!TableColumnCache.hasTable(jdbc, "purchase_plan_item")) return new ArrayList<>();
        Map<String, Object> cached = bag() == null ? null : bag().planItemsById.get(asUuid(itemId));
        var rows = cachedOrQuery(
                bag() == null ? null : (cached == null ? List.of() : List.of(cached)),
                () -> jdbc.queryForList("""
                SELECT id, order_no, device_name, specification, quantity
                FROM purchase_plan_item WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null), itemId));
        return decorateItems(rows, "id", "order_no", "device_name", null, null, false);
    }

    private List<Map<String, Object>> packageItems(Object packageId, Object chainNo, UUID deviceId) {
        if (!TableColumnCache.hasTable(jdbc, "purchase_package_item")) return new ArrayList<>();
        var rows = new ArrayList<>(cachedOrQuery(
                bag() == null ? null : bag().packageItemsByPackage.getOrDefault(asUuid(packageId), List.of()),
                () -> jdbc.queryForList("""
                SELECT id, package_no, order_no, device_name, specification, quantity, plan_item_id
                FROM purchase_package_item WHERE package_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", null) + """
                ORDER BY sort_order, order_no
                """, packageId)));
        for (Map<String, Object> row : rows) {
            if (row.get("order_no") == null || String.valueOf(row.get("order_no")).isBlank()) {
                row.put("order_no", row.get("package_no"));
            }
        }
        return decorateItems(rows, "plan_item_id", "order_no", "device_name", chainNo, deviceId, true);
    }

    private List<Map<String, Object>> contractItems(Object contractId, Object chainNo, UUID deviceId) {
        if (!TableColumnCache.hasTable(jdbc, "purchase_contract_item")) return new ArrayList<>();
        var rows = cachedOrQuery(
                bag() == null ? null : bag().contractItemsByContract.getOrDefault(asUuid(contractId), List.of()),
                () -> jdbc.queryForList("""
                SELECT id, contract_code, device_name, specification, quantity, plan_item_id
                FROM purchase_contract_item WHERE contract_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", null) + """
                ORDER BY sort_order
                """, contractId));
        return decorateItems(rows, "plan_item_id", "contract_code", "device_name", chainNo, deviceId, true);
    }

    private List<Map<String, Object>> acceptanceItems(Object acceptanceId, Object chainNo, UUID deviceId) {
        if (!TableColumnCache.hasTable(jdbc, "purchase_acceptance_device")) return new ArrayList<>();
        var rows = cachedOrQuery(
                bag() == null ? null : bag().acceptanceItemsByAcceptance.getOrDefault(asUuid(acceptanceId), List.of()),
                () -> jdbc.queryForList("""
                SELECT d.id, d.acceptance_no, d.device_name, d.specification, d.quantity, d.contract_item_id,
                       c.plan_item_id
                FROM purchase_acceptance_device d
                LEFT JOIN purchase_contract_item c ON c.id = d.contract_item_id
                WHERE d.acceptance_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", "d") + """
                ORDER BY d.sort_order
                """, acceptanceId));
        return decorateItems(rows, "plan_item_id", "acceptance_no", "device_name", chainNo, deviceId, true);
    }

    private List<Map<String, Object>> preDeviceItems(Object preId) {
        if (!TableColumnCache.hasTable(jdbc, "purchase_pre_device")) return new ArrayList<>();
        Map<String, Object> cachedPre = bag() == null ? null : bag().preById.get(asUuid(preId));
        var rows = cachedOrQuery(
                bag() == null ? null : (cachedPre == null ? List.of() : List.of(cachedPre)),
                () -> jdbc.queryForList("""
                SELECT id, pre_no, device_name, serial_number, acceptance_device_id
                FROM purchase_pre_device WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", null), preId));
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.get("id"));
            item.put("item_no", row.get("pre_no"));
            item.put("item_name", row.get("device_name"));
            item.put("slots", slotsForPreDevice(preId));
            items.add(item);
        }
        return items;
    }

    private List<Map<String, Object>> entryItems(Object entryId) {
        if (!TableColumnCache.hasTable(jdbc, "device_entry_item")) return new ArrayList<>();
        var rows = cachedOrQuery(
                bag() == null ? null : bag().entryItemsByEntry.getOrDefault(asUuid(entryId), List.of()),
                () -> jdbc.queryForList("""
                SELECT id, entry_no, device_code, device_name, serial_number, device_id
                FROM device_entry_item WHERE entry_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry_item", null), entryId));
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.get("id"));
            item.put("item_no", firstNonNull(row.get("device_code"), row.get("entry_no")));
            item.put("item_name", row.get("device_name"));
            item.put("slots", slotsForDevice(row.get("device_id")));
            items.add(item);
        }
        return items;
    }

    private List<Map<String, Object>> decorateItems(
            List<Map<String, Object>> rows, String planItemKey, String noKey, String nameKey,
            Object chainNo, UUID deviceId, boolean chainScoped) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.get("id"));
            item.put("item_no", row.get(noKey));
            item.put("item_name", row.get(nameKey));
            item.put("plan_item_id", row.get(planItemKey) != null ? row.get(planItemKey) : row.get("id"));
            List<Map<String, Object>> slots = slotsForPlanItem(
                    item.get("plan_item_id"), null, chainScoped ? chainNo : null);
            if (chainScoped && slots.isEmpty()) {
                slots = slotsForChainDevice(chainNo, deviceId);
            }
            item.put("slots", slots);
            items.add(item);
        }
        return items;
    }

    private List<Map<String, Object>> slotsForPlanItem(Object planItemId, Object slotNo, Object chainNo) {
        if (!TableColumnCache.hasTable(jdbc, SLOT)) return new ArrayList<>();
        List<Map<String, Object>> rows;
        if (planItemId != null && !String.valueOf(planItemId).isBlank()) {
            rows = cachedOrQuery(
                    bag() == null ? null : bag().slotsByPlanItem.getOrDefault(asUuid(planItemId), List.of()),
                    () -> jdbc.queryForList("""
                    SELECT id, slot_no, serial_number, status, device_code, device_name, chain_no, plan_item_id
                    FROM purchase_unit_slot WHERE plan_item_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, null) + """
                    ORDER BY unit_seq
                    """, planItemId));
        } else if (slotNo != null && !String.valueOf(slotNo).isBlank()) {
            rows = cachedOrQuery(
                    bag() == null ? null : bag().slotsBySlotNo.getOrDefault(String.valueOf(slotNo), List.of()),
                    () -> jdbc.queryForList("""
                    SELECT id, slot_no, serial_number, status, device_code, device_name, chain_no, plan_item_id
                    FROM purchase_unit_slot WHERE slot_no = ?
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, null) + """
                    ORDER BY unit_seq
                    """, slotNo));
        } else {
            return new ArrayList<>();
        }
        if (chainNo != null && !String.valueOf(chainNo).isBlank()) {
            rows = rows.stream()
                    .filter(r -> String.valueOf(chainNo).equals(String.valueOf(r.get("chain_no"))))
                    .toList();
        }
        return decorateSlots(rows);
    }

    /** 明细外键未挂本链台份时，按本链 + 本设备外键回补，禁止按时间或序列号猜。 */
    private List<Map<String, Object>> slotsForChainDevice(Object chainNo, UUID deviceId) {
        if (!TableColumnCache.hasTable(jdbc, SLOT)) return new ArrayList<>();
        if (chainNo == null || String.valueOf(chainNo).isBlank() || deviceId == null) return new ArrayList<>();
        var rows = cachedOrQuery(
                bag() == null ? null : bag().slotsForChainDevice(String.valueOf(chainNo), deviceId),
                () -> jdbc.queryForList("""
                SELECT id, slot_no, serial_number, status, device_code, device_name, chain_no, plan_item_id
                FROM purchase_unit_slot
                WHERE chain_no = ? AND device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, null) + """
                ORDER BY unit_seq
                """, chainNo, deviceId));
        return decorateSlots(rows);
    }

    private List<Map<String, Object>> slotsForPreDevice(Object preId) {
        if (!TableColumnCache.hasTable(jdbc, SLOT)) return new ArrayList<>();
        var rows = cachedOrQuery(
                bag() == null ? null : bag().slotsByPreDevice.getOrDefault(asUuid(preId), List.of()),
                () -> jdbc.queryForList("""
                SELECT id, slot_no, serial_number, status, device_code, device_name, chain_no, plan_item_id
                FROM purchase_unit_slot WHERE pre_device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, null) + """
                ORDER BY unit_seq
                """, preId));
        return decorateSlots(rows);
    }

    private List<Map<String, Object>> slotsForDevice(Object deviceId) {
        if (!TableColumnCache.hasTable(jdbc, SLOT)) return new ArrayList<>();
        if (deviceId == null || String.valueOf(deviceId).isBlank()) return new ArrayList<>();
        var rows = cachedOrQuery(
                bag() == null ? null : bag().slotsByDevice.getOrDefault(asUuid(deviceId), List.of()),
                () -> jdbc.queryForList("""
                SELECT id, slot_no, serial_number, status, device_code, device_name, chain_no, plan_item_id
                FROM purchase_unit_slot WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, null) + """
                ORDER BY unit_seq
                """, deviceId));
        return decorateSlots(rows);
    }

    private static List<Map<String, Object>> decorateSlots(List<Map<String, Object>> rows) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> slot = new LinkedHashMap<>(row);
            slot.put("status_label", slotStatusLabel(row.get("status")));
            out.add(slot);
        }
        return out;
    }

    private static String slotStatusLabel(Object status) {
        String s = status == null ? "" : String.valueOf(status);
        return switch (s) {
            case "unbound" -> "待绑定";
            case "bound" -> "已绑定";
            case "superseded" -> "已折返";
            case "cancelled" -> "已取消";
            default -> s.isBlank() ? "—" : s;
        };
    }

    private static void stampSlot(List<Map<String, Object>> nodes, Map<String, Object> slot) {
        if (nodes == null || slot == null) return;
        Object slotNo = slot.get("slot_no");
        Object serial = slot.get("serial_number");
        for (Map<String, Object> n : nodes) {
            if (slotNo != null) {
                n.put("slotNo", slotNo);
                n.put("slot_no", slotNo);
            }
            if (serial != null && !String.valueOf(serial).isBlank()) {
                n.put("serialNumber", serial);
                n.put("serial_number", serial);
            }
        }
    }

    /** 验收已挂预台账时只投本台；无预台账的到货初验仍按链共用。 */
    private boolean acceptanceVisibleForDevice(Object acceptanceId, UUID deviceId) {
        if (acceptanceId == null || deviceId == null) return true;
        if (!TableColumnCache.hasTable(jdbc, "purchase_pre_device")) return true;
        var pres = cachedOrQuery(
                bag() == null ? null : bag().preByAcceptance.getOrDefault(asUuid(acceptanceId), List.of()),
                () -> jdbc.queryForList("""
                SELECT device_id FROM purchase_pre_device
                WHERE acceptance_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", null),
                acceptanceId));
        if (pres.isEmpty()) return true;
        for (Map<String, Object> p : pres) {
            if (p.get("device_id") != null && deviceId.toString().equals(String.valueOf(p.get("device_id")))) {
                return true;
            }
        }
        return false;
    }

    /** 入库有明细则按 device_id 过滤；无明细的历史单仍按合同链投影。 */
    private boolean entryVisibleForDevice(Object entryId, UUID deviceId) {
        if (entryId == null || deviceId == null) return true;
        if (!TableColumnCache.hasTable(jdbc, "device_entry_item")) return true;
        var items = cachedOrQuery(
                bag() == null ? null : bag().entryItemsByEntry.getOrDefault(asUuid(entryId), List.of()),
                () -> jdbc.queryForList("""
                SELECT device_id FROM device_entry_item
                WHERE entry_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry_item", null),
                entryId));
        if (items.isEmpty()) return true;
        for (Map<String, Object> it : items) {
            if (it.get("device_id") != null && deviceId.toString().equals(String.valueOf(it.get("device_id")))) {
                return true;
            }
        }
        return false;
    }

    static Object formatBizTime(Object v) {
        if (v == null) return null;
        if (v instanceof Timestamp ts) {
            return ts.toInstant().atZone(BIZ_ZONE).format(BIZ_TS);
        }
        if (v instanceof java.util.Date d && !(v instanceof java.sql.Date)) {
            return d.toInstant().atZone(BIZ_ZONE).format(BIZ_TS);
        }
        if (v instanceof java.sql.Date sd) {
            return sd.toLocalDate().toString();
        }
        if (v instanceof OffsetDateTime odt) {
            return odt.atZoneSameInstant(BIZ_ZONE).format(BIZ_TS);
        }
        if (v instanceof Instant ins) {
            return ins.atZone(BIZ_ZONE).format(BIZ_TS);
        }
        if (v instanceof LocalDateTime ldt) {
            return ldt.format(BIZ_TS);
        }
        if (v instanceof LocalDate ld) {
            return ld.toString();
        }
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || "null".equals(s)) return v;
        try {
            if (s.endsWith("Z") || s.endsWith("z")) {
                String iso = s.contains("T") ? s : s.replace(' ', 'T');
                return Instant.parse(iso).atZone(BIZ_ZONE).format(BIZ_TS);
            }
            if (s.matches(".*[+-]\\d{2}:\\d{2}$") || s.matches(".*[+-]\\d{2}$")) {
                String iso = s.contains("T") ? s : s.replace(' ', 'T');
                if (iso.matches(".*[+-]\\d{2}$")) {
                    iso = iso + ":00";
                }
                return OffsetDateTime.parse(iso).atZoneSameInstant(BIZ_ZONE).format(BIZ_TS);
            }
        } catch (Exception ignored) {
            // 保持原串，避免投影失败
        }
        String plain = s.replace('T', ' ');
        if (plain.length() >= 19 && plain.charAt(10) == ' ') {
            return plain.substring(0, 19);
        }
        return plain;
    }

    private Integer resolveAttemptNo(List<Map<String, Object>> attempts, Object occurredAt) {
        if (attempts == null || attempts.isEmpty() || occurredAt == null) {
            return attempts == null || attempts.isEmpty() ? null : ((Number) attempts.get(0).get("attempt_no")).intValue();
        }
        String ts = String.valueOf(occurredAt);
        Integer hit = null;
        for (Map<String, Object> a : attempts) {
            Object created = a.get("created_at");
            if (created != null && String.valueOf(created).compareTo(ts) <= 0) {
                hit = ((Number) a.get("attempt_no")).intValue();
            }
        }
        return hit != null ? hit : ((Number) attempts.get(0).get("attempt_no")).intValue();
    }

    /** AST-LC-UX-CHART-01：招标审核行只挂本链 Attempt 时间窗，避免旧链结果串到新链 */
    private boolean attemptWindowCovers(List<Map<String, Object>> attempts, Object occurredAt) {
        if (attempts == null || attempts.isEmpty()) return true;
        if (occurredAt == null) return false;
        String ts = String.valueOf(occurredAt);
        boolean started = false;
        String end = null;
        for (Map<String, Object> a : attempts) {
            Object created = a.get("created_at");
            if (created != null && String.valueOf(created).compareTo(ts) <= 0) {
                started = true;
            }
            Object closed = firstNonNull(a.get("updated_at"), a.get("created_at"));
            if (closed != null) {
                String c = String.valueOf(closed);
                if (end == null || c.compareTo(end) > 0) end = c;
            }
        }
        if (!started) return false;
        return end == null || ts.compareTo(end) <= 0;
    }

    /** 已 formal/backfill 挂上的子链存在时，父链不再重复投影计划级节点 */
    private boolean hasLinkedDescendant(UUID chainId, Set<UUID> linkedChainIds) {
        if (chainId == null || linkedChainIds == null || linkedChainIds.size() < 2) return false;
        if (bag() != null && bag().linkedDescendantReady) {
            return bag().parentsWithLinkedDescendant.contains(chainId);
        }
        String in = uuidPlaceholders(linkedChainIds.size());
        List<Object> args = new ArrayList<>();
        args.addAll(linkedChainIds);
        args.addAll(linkedChainIds);
        var rows = jdbc.queryForList("""
                SELECT id, origin_chain_id FROM purchase_biz_chain
                WHERE origin_chain_id IS NOT NULL
                  AND (id IN (""" + in + ") OR origin_chain_id IN (" + in + "))"
                + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null), args.toArray());
        for (Map<String, Object> r : rows) {
            if (r.get("id") == null || r.get("origin_chain_id") == null) continue;
            UUID id = r.get("id") instanceof UUID u ? u : UUID.fromString(String.valueOf(r.get("id")));
            UUID origin = r.get("origin_chain_id") instanceof UUID o
                    ? o : UUID.fromString(String.valueOf(r.get("origin_chain_id")));
            if (chainId.equals(origin) && linkedChainIds.contains(id)) return true;
        }
        return false;
    }

    /** 合同历程：Doc 展开；无 Doc 时按落实态给可读单点（仍避免无关键词的「草案」误判） */
    private void appendContractStageNodes(
            List<Map<String, Object>> nodes, Map<String, Object> c, String linkType, String chainNo) {
        Object code = c.get("contract_code");
        Object cid = c.get("id");
        var docs = cachedOrQuery(
                bag() == null ? null : bag().docs("purchase_contract", asUuid(cid)),
                () -> jdbc.queryForList("""
                SELECT id, event_type, remark, occurred_at, created_at
                FROM sys_doc_change_log
                WHERE module = 'purchase' AND doc_type = 'purchase_contract' AND doc_id = ?::uuid
                  AND confirm_status = 'confirmed'
                ORDER BY COALESCE(occurred_at, created_at)
                """, cid));
        boolean any = false;
        for (Map<String, Object> d : docs) {
            String et = String.valueOf(d.get("event_type") == null ? "" : d.get("event_type"));
            MappedDoc m = mapContractDocEvent(et);
            if (m == null) continue;
            any = true;
            // FILL-02：挂起/恢复备注已含落实锚点（送签/盖章/生效/草案），供 freeze resolveSubKey 落行
            nodes.add(node(m.stage, m.result,
                    nz(d.get("remark"), m.titleFallback) + " " + nz(code, ""),
                    code, "sys_doc_change_log", d.get("id"),
                    firstNonNull(d.get("occurred_at"), d.get("created_at")),
                    null, linkType, chainNo));
        }
        if (any) return;
        String effect = String.valueOf(c.get("contract_effect_status") == null ? "" : c.get("contract_effect_status"));
        String title = "effective".equals(effect) || "sealed".equals(effect)
                ? "合同生效 " + nz(code, "")
                : ("sent".equals(effect) ? "送签 " + nz(code, "") : "合同草案 " + nz(code, ""));
        nodes.add(node("contract", mapApproval(c.get("approval_status")), title,
                code, "purchase_contract", cid,
                firstNonNull(c.get("sign_date"), c.get("created_at")),
                null, linkType, chainNo));
    }

    private MappedDoc mapContractDocEvent(String et) {
        return switch (et) {
            case "created", "draft", "phase_contracted" -> new MappedDoc("contract", "draft", "合同草案");
            case "self_check_submit", "self_check_pass", "self_check_return" ->
                    new MappedDoc("contract", "self_check_return".equals(et) ? "returned" : "passed", "合同自查");
            case "contract_sign", "sign" -> new MappedDoc("contract", "passed", "送签");
            case "contract_seal", "seal" -> new MappedDoc("contract", "passed", "盖章");
            case "contract_effect", "effect" -> new MappedDoc("contract", "completed", "合同生效");
            case "suspend" -> new MappedDoc("contract", "suspend", "合同挂起");
            case "resume" -> new MappedDoc("contract", "resume", "合同恢复");
            case "void" -> new MappedDoc("contract", "voided", "合同作废");
            case "end", "ended" -> new MappedDoc("contract", "ended", "合同结束");
            default -> null;
        };
    }

    /** 验收历程：Doc 展开开箱/安装/试运行/培训/终验；无 Doc 时按单号区分到货初验/终验 */
    private void appendAcceptanceStageNodes(
            List<Map<String, Object>> nodes, Map<String, Object> a, String linkType, String chainNo) {
        Object no = a.get("acceptance_no");
        Object aid = a.get("id");
        var docs = cachedOrQuery(
                bag() == null ? null : bag().docs("purchase_acceptance", asUuid(aid)),
                () -> jdbc.queryForList("""
                SELECT id, event_type, remark, occurred_at, created_at
                FROM sys_doc_change_log
                WHERE module = 'purchase' AND doc_type = 'purchase_acceptance' AND doc_id = ?::uuid
                  AND confirm_status = 'confirmed'
                ORDER BY COALESCE(occurred_at, created_at)
                """, aid));
        boolean any = false;
        for (Map<String, Object> d : docs) {
            MappedDoc m = mapAcceptanceDocEvent(String.valueOf(d.get("event_type") == null ? "" : d.get("event_type")));
            if (m == null) continue;
            any = true;
            nodes.add(node(m.stage, m.result,
                    nz(d.get("remark"), m.titleFallback) + " " + nz(no, ""),
                    no, "sys_doc_change_log", d.get("id"),
                    firstNonNull(d.get("occurred_at"), d.get("created_at")),
                    null, linkType, chainNo));
        }
        if (any) return;
        String nos = nz(no, "");
        String resultRaw = String.valueOf(a.get("acceptance_result") == null ? "" : a.get("acceptance_result"));
        boolean failed = "failed".equals(resultRaw) || "rejected".equals(mapApproval(a.get("approval_status")));
        String title = (nos.contains("ARRIVE") || failed)
                ? ("到货初验 " + nos)
                : ("终验 " + nos);
        String result = failed ? "rejected" : mapApproval(a.get("approval_status"));
        nodes.add(node("acceptance", result, title, no, "purchase_acceptance", aid,
                firstNonNull(a.get("acceptance_date"), a.get("created_at")),
                null, linkType, chainNo));
    }

    private MappedDoc mapAcceptanceDocEvent(String et) {
        return switch (et) {
            case "arrive_pre" -> new MappedDoc("acc_arrive_pre", "continue", "到货初验前");
            case "arrive_ing" -> new MappedDoc("acc_arrive_ing", "continue", "到货初验中");
            case "arrive", "acceptance_arrive", "arrive_done" ->
                    new MappedDoc("acc_arrive_done", "passed", "到货初验完成");
            case "arrive_fail", "acceptance_arrive_fail" ->
                    new MappedDoc("acc_arrive_done", "rejected", "到货初验完成");
            case "unpack", "acceptance_unpack" -> new MappedDoc("acceptance", "passed", "开箱");
            case "install_pre" -> new MappedDoc("acc_install_pre", "continue", "安装前");
            case "install_ing" -> new MappedDoc("acc_install_ing", "continue", "安装中");
            case "install", "acceptance_install", "install_done" ->
                    new MappedDoc("acc_install_done", "passed", "安装完成");
            case "install_fail" -> new MappedDoc("acc_install_done", "rejected", "安装完成");
            case "trial_pre" -> new MappedDoc("acc_trial_pre", "continue", "试运行前");
            case "trial_ing" -> new MappedDoc("acc_trial_ing", "continue", "试运行中");
            case "trial", "acceptance_trial", "trial_done" ->
                    new MappedDoc("acc_trial_done", "passed", "试运行完成");
            case "trial_fail" -> new MappedDoc("acc_trial_done", "rejected", "试运行完成");
            case "train", "acceptance_train" -> new MappedDoc("acceptance", "passed", "培训");
            case "final", "acceptance_final", "close", "accept_pass" ->
                    new MappedDoc("acceptance", "passed", "终验");
            case "accept_fail" -> new MappedDoc("acceptance", "rejected", "终验");
            case "suspend" -> new MappedDoc("acc_trial_ing", "suspend", "验收挂起");
            case "resume" -> new MappedDoc("acc_trial_ing", "resume", "验收恢复");
            default -> null;
        };
    }

    /**
     * 合同：优先 business_chain_no；链号缺失时按计划→项目→合同 FK 兜底（禁路径猜）。
     */
    private List<Map<String, Object>> loadContractsForChain(String chainNo, Object planId) {
        if (bag() != null) {
            return bag().contractsFor(chainNo, asUuid(planId));
        }
        LinkedHashMap<String, Map<String, Object>> byId = new LinkedHashMap<>();
        if (chainNo != null && !chainNo.isBlank() && !"null".equalsIgnoreCase(chainNo)) {
            for (Map<String, Object> c : jdbc.queryForList("""
                    SELECT id, contract_code, approval_status, status, contract_effect_status, created_at, sign_date
                    FROM purchase_contract WHERE business_chain_no = ?
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null) + """
                    ORDER BY created_at
                    """, chainNo)) {
                byId.put(String.valueOf(c.get("id")), c);
            }
        }
        if (planId != null) {
            // 仅纳入链号为空或等于当前 chainNo 的合同，避免重组包后串入旧链合同
            for (Map<String, Object> c : jdbc.queryForList("""
                    SELECT pc.id, pc.contract_code, pc.approval_status, pc.status, pc.contract_effect_status,
                           pc.created_at, pc.sign_date, pc.business_chain_no
                    FROM purchase_contract pc
                    INNER JOIN purchase_project pj ON pj.id = pc.project_id
                    WHERE pj.plan_id = ?::uuid
                      AND (pc.business_chain_no IS NULL OR TRIM(pc.business_chain_no) = ''
                           OR pc.business_chain_no = ?)
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                    ORDER BY pc.created_at
                    """, planId, chainNo == null ? "" : chainNo)) {
                byId.putIfAbsent(String.valueOf(c.get("id")), c);
            }
        }
        return new ArrayList<>(byId.values());
    }

    private static String mapProjectStatus(Object status) {
        if (status == null) return "in_progress";
        return switch (String.valueOf(status)) {
            case "awarded", "closed" -> "completed";
            case "bidding" -> "in_progress";
            case "draft" -> "draft";
            default -> String.valueOf(status);
        };
    }

    private Map<String, Object> ensureChainRow(String chainNo, Map<String, Object> device, String client) {
        var existing = jdbc.queryForList("""
                SELECT * FROM purchase_biz_chain WHERE chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null) + " LIMIT 1", chainNo);
        if (!existing.isEmpty()) {
            Map<String, Object> row = existing.get(0);
            if (row.get("plan_id") == null) {
                UUID planId = resolvePlanIdByChainNo(chainNo);
                if (planId != null) {
                    jdbc.update("UPDATE purchase_biz_chain SET plan_id = ?::uuid, updated_at = NOW() WHERE id = ?::uuid",
                            planId, row.get("id"));
                    row.put("plan_id", planId);
                }
            }
            ensureInitialAttempt(UUID.fromString(row.get("id").toString()), client);
            return row;
        }
        UUID id = UUID.randomUUID();
        UUID planId = resolvePlanIdByChainNo(chainNo);
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, CHAIN, row);
        jdbc.update("""
                INSERT INTO purchase_biz_chain (
                  id, chain_no, plan_id, title, status, created_by, created_by_name, is_deleted, create_channel
                ) VALUES (?::uuid, ?, ?::uuid, ?, 'open', ?::uuid, ?, 0, ?)
                """,
                id, chainNo, planId, chainNo, row.get("created_by"), row.get("created_by_name"),
                client == null ? "web" : client);
        ensureInitialAttempt(id, client);
        return jdbc.queryForList("SELECT * FROM purchase_biz_chain WHERE id = ?::uuid", id).get(0);
    }

    /** 正式 FK 回填 plan_id：计划/项目/合同上的 business_chain_no，不做路径猜。 */
    private UUID resolvePlanIdByChainNo(String chainNo) {
        if (chainNo == null || chainNo.isBlank()) return null;
        var plans = jdbc.queryForList("""
                SELECT id FROM purchase_plan WHERE business_chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null) + " LIMIT 1", chainNo);
        if (!plans.isEmpty()) return UUID.fromString(plans.get(0).get("id").toString());
        var projects = jdbc.queryForList("""
                SELECT plan_id FROM purchase_project WHERE business_chain_no = ? AND plan_id IS NOT NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null) + " LIMIT 1", chainNo);
        if (!projects.isEmpty() && projects.get(0).get("plan_id") != null) {
            return UUID.fromString(projects.get(0).get("plan_id").toString());
        }
        var contracts = jdbc.queryForList("""
                SELECT pj.plan_id FROM purchase_contract pc
                INNER JOIN purchase_project pj ON pj.id = pc.project_id
                WHERE pc.business_chain_no = ? AND pj.plan_id IS NOT NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + " LIMIT 1", chainNo);
        if (!contracts.isEmpty() && contracts.get(0).get("plan_id") != null) {
            return UUID.fromString(contracts.get(0).get("plan_id").toString());
        }
        return null;
    }

    private void ensureInitialAttempt(UUID chainId, String client) {
        var exists = jdbc.queryForList("""
                SELECT 1 FROM purchase_biz_attempt WHERE chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, null) + " LIMIT 1", chainId);
        if (!exists.isEmpty()) return;
        UUID id = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, ATTEMPT, row);
        jdbc.update("""
                INSERT INTO purchase_biz_attempt (
                  id, chain_id, attempt_no, fork_reason, status, result,
                  created_by, created_by_name, is_deleted, create_channel
                ) VALUES (?::uuid, ?::uuid, 1, 'initial', 'open', 'in_progress', ?::uuid, ?, 0, ?)
                """,
                id, chainId, row.get("created_by"), row.get("created_by_name"),
                client == null ? "web" : client);
    }

    private UUID findOpenAttemptId(UUID chainId) {
        var rows = jdbc.queryForList("""
                SELECT id FROM purchase_biz_attempt
                WHERE chain_id = ?::uuid AND status = 'open'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, null) + """
                ORDER BY attempt_no DESC LIMIT 1
                """, chainId);
        if (rows.isEmpty()) return null;
        return UUID.fromString(rows.get(0).get("id").toString());
    }

    private Map<String, Object> requireDevice(UUID deviceId) {
        var rows = jdbc.queryForList("""
                SELECT id, device_code, device_name, contract_id FROM medical_device
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), deviceId);
        if (rows.isEmpty()) throw new BizException(404, "设备不存在");
        return rows.get(0);
    }

    private void requireChain(UUID chainId) {
        var rows = jdbc.queryForList("""
                SELECT 1 FROM purchase_biz_chain WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null), chainId);
        if (rows.isEmpty()) throw new BizException(404, "采购过程不存在");
    }

    private Map<String, Object> loadLink(UUID id) {
        var rows = jdbc.queryForList("""
                SELECT l.*, c.chain_no, c.title AS chain_title, a.attempt_no
                FROM device_lifecycle_link l
                LEFT JOIN purchase_biz_chain c ON c.id = l.chain_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, "c") + """
                LEFT JOIN purchase_biz_attempt a ON a.id = l.attempt_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, "a") + """
                WHERE l.id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, LINK, "l"), id);
        if (rows.isEmpty()) throw new BizException(404, "关联不存在");
        return rows.get(0);
    }

    private static String mapFrontResult(Object result) {
        if (result == null) return "in_progress";
        String s = result.toString();
        if ("passed".equals(s) || "completed".equals(s)) return s;
        if ("rejected".equals(s) || "cancelled".equals(s)) return s;
        if ("draft".equals(s) || "in_progress".equals(s)) return "in_progress";
        return s;
    }

    private static String mapApproval(Object status) {
        if (status == null) return "in_progress";
        String s = status.toString();
        if ("approved".equals(s) || "passed".equals(s) || "completed".equals(s)) return "passed";
        if ("rejected".equals(s)) return "rejected";
        if ("cancelled".equals(s)) return "cancelled";
        return "in_progress";
    }

    /** AST-LC-UX-HOSP-LANE-01：wo_status → 院内维修泳道 key */
    private static final Map<String, String> REPAIR_LANE = Map.ofEntries(
            Map.entry("reported", "rep_reported"),
            Map.entry("dispatching", "rep_dispatch"),
            Map.entry("pending_accept", "rep_accept"),
            Map.entry("accepted", "rep_pending"),
            Map.entry("repairing", "rep_repairing"),
            Map.entry("pending_verify", "rep_verify_wait"),
            Map.entry("verify_rejected", "rep_verify_wait"),
            Map.entry("verified", "rep_verified"),
            Map.entry("closed", "rep_verified"),
            Map.entry("completed", "rep_verified"),
            Map.entry("suspended", "rep_repairing")
    );

    private static final Map<String, String> REPAIR_LANE_LABEL = Map.of(
            "rep_reported", "报修中",
            "rep_dispatch", "待派单",
            "rep_accept", "待接单",
            "rep_pending", "待处理",
            "rep_repairing", "维修中",
            "rep_verify_wait", "维修完成待验收",
            "rep_verified", "维修验收"
    );

    /**
     * AST-LC-UX-GRAN-01 + HOSP-LANE-01：维修按主状态跨行打点 + 维修中挂段/高额。
     * draft/cancelled 不投影；同单 chainNo=repair:{woId}。
     */
    private void appendRepairGranularityNodes(List<Map<String, Object>> nodes, UUID deviceId) {
        if (!TableColumnCache.hasTable(jdbc, "repair_workorder")) return;
        var wos = jdbc.queryForList("""
                SELECT id, wo_no, status, repair_sub_status, report_time, created_at,
                       dispatch_started_at, accepted_at,
                       repair_start_time, repair_end_time, verify_time, verify_result, closed_at,
                       fault_description
                FROM repair_workorder WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "repair_workorder", null) + """
                ORDER BY COALESCE(report_time, created_at)
                """, deviceId);
        if (wos.isEmpty()) return;

        List<UUID> woIds = new ArrayList<>(wos.size());
        for (Map<String, Object> w : wos) {
            woIds.add(UUID.fromString(String.valueOf(w.get("id"))));
        }

        Map<String, List<Map<String, Object>>> segsByWo = loadRepairSegmentsByWo(woIds);
        Map<String, List<Map<String, Object>>> highByWo = loadRepairHighByWo(deviceId, woIds);
        Map<String, Map<String, Object>> firstToStatusAt = loadRepairFirstStatusAt(woIds);

        for (Map<String, Object> w : wos) {
            String status = String.valueOf(w.get("status") == null ? "" : w.get("status"));
            if ("draft".equals(status) || "cancelled".equals(status)) continue;

            String woId = String.valueOf(w.get("id"));
            String woNo = nz(w.get("wo_no"), "");
            String chain = "repair:" + woId;
            Object reportAt = firstNonNull(w.get("report_time"), w.get("created_at"));
            Map<String, Object> procAt = firstToStatusAt.getOrDefault(woId, Map.of());

            // 主状态里程碑（跨行递进）；时间优先进程表首次进入，否则字段回落
            addRepairLaneMilestone(nodes, w, chain, woId, "reported", "rep_reported",
                    firstNonNull(procAt.get("reported"), reportAt), "continue");
            addRepairLaneMilestone(nodes, w, chain, woId, "dispatching", "rep_dispatch",
                    firstNonNull(procAt.get("dispatching"), w.get("dispatch_started_at")), "continue");
            addRepairLaneMilestone(nodes, w, chain, woId, "pending_accept", "rep_accept",
                    procAt.get("pending_accept"), "continue");
            addRepairLaneMilestone(nodes, w, chain, woId, "accepted", "rep_pending",
                    firstNonNull(procAt.get("accepted"), w.get("accepted_at")), "continue");
            Object repairingAt = firstNonNull(procAt.get("repairing"), w.get("repair_start_time"));
            addRepairLaneMilestone(nodes, w, chain, woId, "repairing", "rep_repairing",
                    repairingAt, "continue");
            Object verifyWaitAt = firstNonNull(procAt.get("pending_verify"), w.get("repair_end_time"));
            addRepairLaneMilestone(nodes, w, chain, woId, "pending_verify", "rep_verify_wait",
                    verifyWaitAt, "continue");
            Object rejectedAt = procAt.get("verify_rejected");
            if (rejectedAt != null || "verify_rejected".equals(status)
                    || "rejected".equalsIgnoreCase(nz(w.get("verify_result"), ""))) {
                addRepairLaneMilestone(nodes, w, chain, woId, "verify_rejected", "rep_verify_wait",
                        firstNonNull(rejectedAt, firstNonNull(w.get("verify_time"), verifyWaitAt)),
                        "rejected");
            }
            Object verifiedAt = firstNonNull(procAt.get("verified"),
                    firstNonNull(w.get("verify_time"), w.get("closed_at")));
            if (verifiedAt != null || Set.of("verified", "closed", "completed").contains(status)) {
                addRepairLaneMilestone(nodes, w, chain, woId, "verified", "rep_verified",
                        firstNonNull(verifiedAt, reportAt), "passed");
            }
            if ("suspended".equals(status) || procAt.containsKey("suspended")) {
                Object susAt = firstNonNull(procAt.get("suspended"), reportAt);
                Map<String, Object> sn = node("repair", "suspend",
                        "维修挂起 " + woNo, w.get("wo_no"), "repair_workorder", w.get("id"),
                        susAt, null, null, chain);
                sn.put("phase", "milestone");
                sn.put("laneKey", "rep_repairing");
                sn.put("woStatus", "suspended");
                sn.put("parentRefId", woId);
                nodes.add(sn);
            }

            // 当前态兜底：若进程/字段均未打出当前泳道，至少落一点
            String curLane = REPAIR_LANE.get(status);
            if (curLane != null) {
                boolean hasLane = nodes.stream().anyMatch(n ->
                        chain.equals(String.valueOf(n.get("chainNo")))
                                && curLane.equals(String.valueOf(n.get("laneKey"))));
                if (!hasLane) {
                    addRepairLaneMilestone(nodes, w, chain, woId, status, curLane, reportAt,
                            "suspend".equals(status) ? "suspend" : "continue");
                }
            }

            String sub = nz(w.get("repair_sub_status"), "");
            List<Map<String, Object>> segs = segsByWo.getOrDefault(woId, List.of());
            boolean anyGranSeg = false;
            for (Map<String, Object> seg : segs) {
                String code = nz(seg.get("type_code"), "");
                if (!Set.of("internal", "external", "waiting_parts").contains(code)) continue;
                anyGranSeg = true;
                Object segStart = firstNonNull(seg.get("started_at"), firstNonNull(repairingAt, reportAt));
                Object segEnd = seg.get("ended_at");
                Map<String, Object> sn = node("repair", code,
                        RESULT_LABEL.getOrDefault(code, code) + " " + woNo,
                        w.get("wo_no"), "repair_workorder", w.get("id"),
                        segStart, null, null, chain);
                sn.put("phase", "segment");
                sn.put("subPhase", code);
                sn.put("ended_at", segEnd);
                sn.put("openEnded", segEnd == null);
                sn.put("laneKey", "rep_repairing");
                sn.put("woStatus", "repairing");
                sn.put("parentRefId", woId);
                sn.put("segmentId", seg.get("id"));
                nodes.add(sn);
            }
            if (!anyGranSeg && !sub.isBlank() && Set.of("internal", "external", "waiting_parts").contains(sub)) {
                Object markAt = firstNonNull(w.get("repair_start_time"), reportAt);
                Map<String, Object> sn = node("repair", sub,
                        RESULT_LABEL.getOrDefault(sub, sub) + " " + woNo,
                        w.get("wo_no"), "repair_workorder", w.get("id"),
                        markAt, null, null, chain);
                sn.put("phase", "segment");
                sn.put("subPhase", sub);
                sn.put("laneKey", "rep_repairing");
                sn.put("woStatus", "repairing");
                sn.put("parentRefId", woId);
                nodes.add(sn);
            }

            for (Map<String, Object> ha : highByWo.getOrDefault(woId, List.of())) {
                String method = nz(ha.get("purchase_method"), "");
                String haTitle = "高额维修申请 " + nz(ha.get("apply_no"), "");
                if (!method.isBlank()) haTitle = haTitle + "·" + method;
                Object haAt = firstNonNull(ha.get("confirmed_at"), ha.get("created_at"));
                Map<String, Object> hn = node("repair", "high_apply",
                        haTitle, ha.get("apply_no"), "repair_high_apply", ha.get("id"),
                        haAt, null, null, chain);
                hn.put("phase", "related");
                hn.put("subPhase", "high_apply");
                hn.put("laneKey", "rep_repairing");
                hn.put("parentRefId", woId);
                hn.put("relatedBizNo", woNo);
                nodes.add(hn);
            }
        }
        for (Map<String, Object> ha : highByWo.getOrDefault("_device", List.of())) {
            String haTitle = "高额维修申请 " + nz(ha.get("apply_no"), "");
            Object haAt = firstNonNull(ha.get("confirmed_at"), ha.get("created_at"));
            Map<String, Object> hn = node("repair", "high_apply",
                    haTitle, ha.get("apply_no"), "repair_high_apply", ha.get("id"),
                    haAt, null, null, "repair:high:" + ha.get("id"));
            hn.put("phase", "related");
            hn.put("subPhase", "high_apply");
            hn.put("laneKey", "rep_repairing");
            nodes.add(hn);
        }
    }

    private void addRepairLaneMilestone(List<Map<String, Object>> nodes, Map<String, Object> w,
                                        String chain, String woId, String woStatus, String laneKey,
                                        Object at, String result) {
        if (at == null) return;
        if (laneKey == null || laneKey.isBlank()) return;
        String woNo = nz(w.get("wo_no"), "");
        String label = REPAIR_LANE_LABEL.getOrDefault(laneKey, laneKey);
        Map<String, Object> n = node("repair", result,
                label + " " + woNo, w.get("wo_no"), "repair_workorder", w.get("id"),
                at, null, null, chain);
        n.put("phase", "milestone");
        n.put("laneKey", laneKey);
        n.put("woStatus", woStatus);
        n.put("parentRefId", woId);
        nodes.add(n);
    }

    /** 各工单首次进入某 to_status 的时刻（批量，禁 N+1） */
    private Map<String, Map<String, Object>> loadRepairFirstStatusAt(List<UUID> woIds) {
        Map<String, Map<String, Object>> out = new HashMap<>();
        if (woIds.isEmpty()) return out;
        if (!TableColumnCache.hasTable(jdbc, "repair_workorder_process")) return out;
        String placeholders = String.join(",", Collections.nCopies(woIds.size(), "?::uuid"));
        String clause = SoftDeleteSupport.notDeletedClause(jdbc, "repair_workorder_process", null);
        var rows = jdbc.queryForList(
                "SELECT workorder_id, to_status, MIN(created_at) AS first_at"
                        + " FROM repair_workorder_process"
                        + " WHERE workorder_id IN (" + placeholders + ")" + clause
                        + " AND to_status IS NOT NULL"
                        + " GROUP BY workorder_id, to_status",
                woIds.toArray());
        for (Map<String, Object> r : rows) {
            String wid = String.valueOf(r.get("workorder_id"));
            String to = nz(r.get("to_status"), "");
            if (to.isBlank()) continue;
            out.computeIfAbsent(wid, k -> new HashMap<>()).put(to, r.get("first_at"));
        }
        return out;
    }

    private Map<String, List<Map<String, Object>>> loadRepairSegmentsByWo(List<UUID> woIds) {
        Map<String, List<Map<String, Object>>> out = new HashMap<>();
        if (woIds.isEmpty() || !TableColumnCache.hasTable(jdbc, "repair_workorder_segment")) return out;
        if (!TableColumnCache.hasTable(jdbc, "repair_process_type")) return out;
        String placeholders = String.join(",", Collections.nCopies(woIds.size(), "?::uuid"));
        String segClause = SoftDeleteSupport.notDeletedClause(jdbc, "repair_workorder_segment", "s");
        String typeClause = SoftDeleteSupport.notDeletedClause(jdbc, "repair_process_type", "t");
        Object[] args = woIds.toArray();
        var rows = jdbc.queryForList(
                "SELECT s.id, s.workorder_id, s.started_at, s.ended_at, t.type_code, t.type_name"
                        + " FROM repair_workorder_segment s"
                        + " JOIN repair_process_type t ON t.id = s.process_type_id" + typeClause
                        + " WHERE s.workorder_id IN (" + placeholders + ")" + segClause
                        + " ORDER BY s.started_at ASC, s.id ASC",
                args);
        for (Map<String, Object> r : rows) {
            String wid = String.valueOf(r.get("workorder_id"));
            out.computeIfAbsent(wid, k -> new ArrayList<>()).add(r);
        }
        return out;
    }

    private Map<String, List<Map<String, Object>>> loadRepairHighByWo(UUID deviceId, List<UUID> woIds) {
        Map<String, List<Map<String, Object>>> out = new HashMap<>();
        if (!TableColumnCache.hasTable(jdbc, "repair_high_apply")) return out;
        String clause = SoftDeleteSupport.notDeletedClause(jdbc, "repair_high_apply", null);
        List<Map<String, Object>> rows;
        if (woIds.isEmpty()) {
            rows = jdbc.queryForList("""
                    SELECT id, apply_no, workorder_id, wo_no, status, purchase_method, confirmed_at, created_at
                    FROM repair_high_apply WHERE device_id = ?::uuid
                    """ + clause + """
                    ORDER BY COALESCE(confirmed_at, created_at)
                    """, deviceId);
        } else {
            String placeholders = String.join(",", Collections.nCopies(woIds.size(), "?::uuid"));
            List<Object> args = new ArrayList<>();
            args.add(deviceId);
            args.addAll(woIds);
            rows = jdbc.queryForList(
                    "SELECT id, apply_no, workorder_id, wo_no, status, purchase_method, confirmed_at, created_at"
                            + " FROM repair_high_apply WHERE (device_id = ?::uuid OR workorder_id IN ("
                            + placeholders + "))" + clause
                            + " ORDER BY COALESCE(confirmed_at, created_at)",
                    args.toArray());
        }
        for (Map<String, Object> r : rows) {
            Object wid = r.get("workorder_id");
            if (wid == null || String.valueOf(wid).isBlank()) {
                out.computeIfAbsent("_device", k -> new ArrayList<>()).add(r);
            } else {
                out.computeIfAbsent(String.valueOf(wid), k -> new ArrayList<>()).add(r);
            }
        }
        return out;
    }

    /**
     * AST-LC-UX-GRAN-01：借调投影——持续条起=审过、止=归还审过；Doc/字段里程碑打点。
     */
    private void appendLoanGranularityNodes(List<Map<String, Object>> nodes, UUID deviceId) {
        if (!TableColumnCache.hasTable(jdbc, "shared_device_loan")) return;
        var loans = jdbc.queryForList("""
                SELECT id, loan_no, status, created_at, loan_start, loan_time, return_time,
                       approved_at, billing_start_at, billing_end_at
                FROM shared_device_loan WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "shared_device_loan", null) + """
                ORDER BY created_at
                """, deviceId);
        if (loans.isEmpty()) return;

        List<UUID> loanIds = loans.stream()
                .map(l -> UUID.fromString(String.valueOf(l.get("id"))))
                .collect(Collectors.toList());
        Map<String, Map<String, Object>> returnByLoan = loadLatestReturnByLoan(loanIds);
        Map<String, List<Map<String, Object>>> docsByLoan = loadSharedLoanDocs(loanIds);

        Set<String> activeLoan = Set.of("approved", "on_loan");
        for (Map<String, Object> l : loans) {
            String loanId = String.valueOf(l.get("id"));
            String loanNo = nz(l.get("loan_no"), "");
            String chain = "loan:" + loanId;
            String status = String.valueOf(l.get("status") == null ? "" : l.get("status"));
            Map<String, Object> ret = returnByLoan.get(loanId);

            Object spanStart = firstNonNull(l.get("billing_start_at"), l.get("approved_at"));
            Object spanEnd = firstNonNull(l.get("billing_end_at"),
                    ret == null ? null : firstNonNull(ret.get("approved_at"), null));
            if (spanEnd == null && "returned".equals(status)) {
                spanEnd = firstNonNull(l.get("return_time"), l.get("billing_end_at"));
            }
            boolean open = spanStart != null && spanEnd == null && activeLoan.contains(status);

            if (spanStart != null) {
                Map<String, Object> span = node("loan",
                        spanEnd == null ? (status.isBlank() ? "on_loan" : status) : "completed",
                        "借调 " + loanNo, l.get("loan_no"), "shared_device_loan", l.get("id"),
                        spanStart, null, null, chain);
                span.put("phase", "duration");
                span.put("subPhase", "loan");
                span.put("ended_at", spanEnd);
                span.put("openEnded", open);
                span.put("parentRefId", loanId);
                nodes.add(span);
            } else {
                // 尚未审核通过：降级单点
                Map<String, Object> pt = node("loan", status.isBlank() ? "pending" : status,
                        "借调 " + loanNo, l.get("loan_no"), "shared_device_loan", l.get("id"),
                        firstNonNull(l.get("loan_start"), l.get("created_at")),
                        null, null, chain);
                pt.put("phase", "milestone");
                pt.put("parentRefId", loanId);
                nodes.add(pt);
            }

            List<Map<String, Object>> docs = docsByLoan.getOrDefault(loanId, List.of());
            boolean anyDoc = false;
            for (Map<String, Object> d : docs) {
                String et = nz(d.get("event_type"), "");
                MappedDoc m = mapLoanDocEvent(et);
                if (m == null) continue;
                anyDoc = true;
                Map<String, Object> mn = node("loan", m.result,
                        m.titleFallback + " " + loanNo,
                        l.get("loan_no"), "sys_doc_change_log", d.get("id"),
                        firstNonNull(d.get("occurred_at"), d.get("created_at")),
                        null, null, chain);
                mn.put("phase", "milestone");
                mn.put("subPhase", m.stage);
                mn.put("parentRefId", loanId);
                nodes.add(mn);
            }
            if (!anyDoc) {
                // 字段回落打点
                if (l.get("created_at") != null && spanStart != null) {
                    addLoanMilestone(nodes, l, chain, loanId, "loan_submit", "借调提交",
                            l.get("created_at"));
                }
                if (l.get("approved_at") != null) {
                    addLoanMilestone(nodes, l, chain, loanId, "loan_approve", "借调审核通过",
                            l.get("approved_at"));
                }
                if (l.get("loan_time") != null) {
                    addLoanMilestone(nodes, l, chain, loanId, "loan_lend", "确认借出",
                            l.get("loan_time"));
                }
                if (ret != null && ret.get("created_at") != null) {
                    Map<String, Object> mn = node("loan", "loan_return_submit",
                            "归还申请 " + loanNo, l.get("loan_no"),
                            "shared_device_return", ret.get("id"),
                            ret.get("created_at"), null, null, chain);
                    mn.put("phase", "milestone");
                    mn.put("subPhase", "loan_return_submit");
                    mn.put("parentRefId", loanId);
                    nodes.add(mn);
                }
                if (spanEnd != null) {
                    Object refId = ret != null ? ret.get("id") : l.get("id");
                    String refTable = ret != null ? "shared_device_return" : "shared_device_loan";
                    Map<String, Object> mn = node("loan", "loan_return_approve",
                            "归还审核通过 " + loanNo, l.get("loan_no"),
                            refTable, refId, spanEnd, null, null, chain);
                    mn.put("phase", "milestone");
                    mn.put("subPhase", "loan_return_approve");
                    mn.put("parentRefId", loanId);
                    nodes.add(mn);
                }
            } else if (ret != null) {
                // Doc 主要在 loan；归还 Doc 可能挂 return id，补查已在 loadSharedLoanDocs 合入
            }
        }
    }

    private void addLoanMilestone(List<Map<String, Object>> nodes, Map<String, Object> loan,
                                  String chain, String loanId, String result, String title, Object at) {
        Map<String, Object> mn = node("loan", result, title + " " + nz(loan.get("loan_no"), ""),
                loan.get("loan_no"), "shared_device_loan", loan.get("id"),
                at, null, null, chain);
        mn.put("phase", "milestone");
        mn.put("subPhase", result);
        mn.put("parentRefId", loanId);
        nodes.add(mn);
    }

    private Map<String, Map<String, Object>> loadLatestReturnByLoan(List<UUID> loanIds) {
        Map<String, Map<String, Object>> out = new HashMap<>();
        if (loanIds.isEmpty() || !TableColumnCache.hasTable(jdbc, "shared_device_return")) return out;
        String placeholders = String.join(",", Collections.nCopies(loanIds.size(), "?::uuid"));
        String clause = SoftDeleteSupport.notDeletedClause(jdbc, "shared_device_return", null);
        var rows = jdbc.queryForList(
                "SELECT id, loan_id, return_no, status, created_at, approved_at, return_date"
                        + " FROM shared_device_return WHERE loan_id IN (" + placeholders + ")" + clause
                        + " ORDER BY COALESCE(approved_at, created_at)",
                loanIds.toArray());
        for (Map<String, Object> r : rows) {
            // 后者覆盖前者 → 取时间序上较晚的一条
            out.put(String.valueOf(r.get("loan_id")), r);
        }
        return out;
    }

    private Map<String, List<Map<String, Object>>> loadSharedLoanDocs(List<UUID> loanIds) {
        Map<String, List<Map<String, Object>>> out = new HashMap<>();
        if (loanIds.isEmpty() || !TableColumnCache.hasTable(jdbc, "sys_doc_change_log")) return out;
        String placeholders = String.join(",", Collections.nCopies(loanIds.size(), "?::uuid"));
        var loanDocs = jdbc.queryForList(
                "SELECT id, doc_id, event_type, remark, occurred_at, created_at"
                        + " FROM sys_doc_change_log"
                        + " WHERE module = 'shared' AND doc_type = 'loan' AND doc_id IN (" + placeholders + ")"
                        + " AND confirm_status = 'confirmed'"
                        + " ORDER BY COALESCE(occurred_at, created_at)",
                loanIds.toArray());
        for (Map<String, Object> d : loanDocs) {
            out.computeIfAbsent(String.valueOf(d.get("doc_id")), k -> new ArrayList<>()).add(d);
        }
        // 归还 Doc：按 return.loan_id 回挂
        if (!TableColumnCache.hasTable(jdbc, "shared_device_return")) return out;
        var returns = jdbc.queryForList(
                "SELECT id, loan_id FROM shared_device_return WHERE loan_id IN (" + placeholders + ")"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "shared_device_return", null),
                loanIds.toArray());
        if (returns.isEmpty()) return out;
        Map<String, String> returnToLoan = new HashMap<>();
        List<UUID> returnIds = new ArrayList<>();
        for (Map<String, Object> r : returns) {
            UUID rid = UUID.fromString(String.valueOf(r.get("id")));
            returnIds.add(rid);
            returnToLoan.put(rid.toString(), String.valueOf(r.get("loan_id")));
        }
        String rph = String.join(",", Collections.nCopies(returnIds.size(), "?::uuid"));
        var returnDocs = jdbc.queryForList(
                "SELECT id, doc_id, event_type, remark, occurred_at, created_at"
                        + " FROM sys_doc_change_log"
                        + " WHERE module = 'shared' AND doc_type = 'return' AND doc_id IN (" + rph + ")"
                        + " AND confirm_status = 'confirmed'"
                        + " ORDER BY COALESCE(occurred_at, created_at)",
                returnIds.toArray());
        for (Map<String, Object> d : returnDocs) {
            String loanId = returnToLoan.get(String.valueOf(d.get("doc_id")));
            if (loanId == null) continue;
            // 归还事件映射到 loan_return_* 供前端识别
            String et = nz(d.get("event_type"), "");
            if ("submit".equals(et)) d.put("event_type", "return_submit");
            else if ("approve".equals(et)) d.put("event_type", "return_approve");
            out.computeIfAbsent(loanId, k -> new ArrayList<>()).add(d);
        }
        return out;
    }

    private MappedDoc mapLoanDocEvent(String eventType) {
        if (eventType == null || eventType.isBlank()) return null;
        return switch (eventType) {
            case "submit" -> new MappedDoc("loan_submit", "loan_submit", "借调提交");
            case "approve" -> new MappedDoc("loan_approve", "loan_approve", "借调审核通过");
            case "lend" -> new MappedDoc("loan_lend", "loan_lend", "确认借出");
            case "reject" -> new MappedDoc("loan_submit", "rejected", "借调驳回");
            case "return_submit" -> new MappedDoc("loan_return_submit", "loan_return_submit", "归还申请");
            case "return_approve" -> new MappedDoc("loan_return_approve", "loan_return_approve", "归还审核通过");
            default -> null;
        };
    }

    private static String uuidPlaceholders(int n) {
        return String.join(",", Collections.nCopies(Math.max(n, 0), "?::uuid"));
    }

    private Map<UUID, Map<String, Object>> loadChainsByIds(Collection<UUID> chainIds) {
        Map<UUID, Map<String, Object>> out = new LinkedHashMap<>();
        if (chainIds == null || chainIds.isEmpty()) return out;
        List<UUID> ids = chainIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return out;
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_biz_chain WHERE id IN (" + uuidPlaceholders(ids.size()) + ")"
                        + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null),
                ids.toArray());
        for (Map<String, Object> row : rows) {
            UUID id = asUuid(row.get("id"));
            if (id != null) out.put(id, row);
        }
        return out;
    }

    private Map<UUID, List<Map<String, Object>>> loadAttemptsByChainIds(Collection<UUID> chainIds) {
        Map<UUID, List<Map<String, Object>>> out = new LinkedHashMap<>();
        if (chainIds == null || chainIds.isEmpty() || !TableColumnCache.hasTable(jdbc, ATTEMPT)) return out;
        List<UUID> ids = chainIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return out;
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_biz_attempt WHERE chain_id IN (" + uuidPlaceholders(ids.size()) + ")"
                        + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, null)
                        + " ORDER BY chain_id, attempt_no",
                ids.toArray());
        for (Map<String, Object> row : rows) {
            UUID chainId = asUuid(row.get("chain_id"));
            if (chainId == null) continue;
            out.computeIfAbsent(chainId, k -> new ArrayList<>()).add(row);
        }
        return out;
    }

    private Map<UUID, Map<String, Object>> resolveSlotsForDeviceChains(UUID deviceId, Collection<UUID> chainIds) {
        Map<UUID, Map<String, Object>> out = new LinkedHashMap<>();
        if (deviceId == null || chainIds == null || chainIds.isEmpty() || !TableColumnCache.hasTable(jdbc, SLOT)) {
            return out;
        }
        List<UUID> ids = chainIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return out;
        String in = uuidPlaceholders(ids.size());
        List<Object> boundArgs = new ArrayList<>();
        boundArgs.add(deviceId);
        boundArgs.addAll(ids);
        var bound = jdbc.queryForList("""
                SELECT id, chain_id, slot_no, serial_number, status, device_id, origin_slot_id, superseded_by_slot_id, chain_no
                FROM purchase_unit_slot
                WHERE device_id = ?::uuid AND chain_id IN (""" + in + ")"
                + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, null) + """
                ORDER BY unit_seq
                """, boundArgs.toArray());
        for (Map<String, Object> row : bound) {
            UUID chainId = asUuid(row.get("chain_id"));
            if (chainId == null && ids.size() == 1) chainId = ids.get(0);
            if (chainId != null) out.putIfAbsent(chainId, row);
        }
        List<UUID> missing = ids.stream().filter(id -> !out.containsKey(id)).toList();
        if (missing.isEmpty()) return out;
        String missingIn = uuidPlaceholders(missing.size());
        List<Object> lineageArgs = new ArrayList<>();
        lineageArgs.addAll(missing);
        lineageArgs.add(deviceId);
        lineageArgs.add(deviceId);
        var lineage = jdbc.queryForList("""
                SELECT s.id, s.chain_id, s.slot_no, s.serial_number, s.status, s.device_id,
                       s.origin_slot_id, s.superseded_by_slot_id, s.chain_no
                FROM purchase_unit_slot s
                WHERE s.chain_id IN (""" + missingIn + ")"
                + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, "s") + """
                  AND (
                    s.superseded_by_slot_id IN (
                        SELECT b.id FROM purchase_unit_slot b
                        WHERE b.device_id = ?::uuid
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, "b") + """
                    )
                    OR s.id IN (
                        SELECT b.origin_slot_id FROM purchase_unit_slot b
                        WHERE b.device_id = ?::uuid AND b.origin_slot_id IS NOT NULL
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, "b") + """
                    )
                  )
                ORDER BY s.unit_seq
                """, lineageArgs.toArray());
        for (Map<String, Object> row : lineage) {
            UUID chainId = asUuid(row.get("chain_id"));
            if (chainId != null) out.putIfAbsent(chainId, row);
        }
        return out;
    }

    private static Object firstNonNull(Object a, Object b) {
        return a != null ? a : b;
    }

    private static String nz(Object v, Object fallback) {
        if (v != null && !v.toString().isBlank()) return v.toString();
        return fallback == null ? "" : fallback.toString();
    }

    private static ProjectionBag bag() {
        return PROJECTION.get();
    }

    private static List<Map<String, Object>> cachedOrQuery(
            List<Map<String, Object>> cached, Supplier<List<Map<String, Object>>> query) {
        return cached != null ? cached : query.get();
    }

    private List<Map<String, Object>> queryByUuidIn(String sqlPrefix, Collection<UUID> ids, String suffix) {
        List<UUID> list = ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
        if (list.isEmpty()) return List.of();
        return jdbc.queryForList(sqlPrefix + " IN (" + uuidPlaceholders(list.size()) + ")" + suffix, list.toArray());
    }

    private static void groupByUuid(
            List<Map<String, Object>> rows, String key, Map<UUID, List<Map<String, Object>>> out) {
        groupByUuid(rows, key, out, null);
    }

    private static void groupByUuid(
            List<Map<String, Object>> rows, String key, Map<UUID, List<Map<String, Object>>> out,
            Collection<UUID> fallbackIds) {
        for (Map<String, Object> row : rows) {
            UUID id = keyOrSingle(row.get(key), fallbackIds);
            if (id != null) out.computeIfAbsent(id, k -> new ArrayList<>()).add(row);
        }
    }

    private static UUID keyOrSingle(Object raw, Collection<UUID> ids) {
        UUID id = asUuid(raw);
        if (id != null) return id;
        if (ids == null) return null;
        List<UUID> list = ids.stream().filter(Objects::nonNull).distinct().toList();
        return list.size() == 1 ? list.get(0) : null;
    }

    private void preloadPurchaseProjection(
            UUID deviceId, Set<UUID> chainIds, Map<UUID, Map<String, Object>> chainById) {
        ProjectionBag bag = bag();
        if (bag == null) return;
        Set<UUID> planIds = new LinkedHashSet<>();
        Set<String> chainNos = new LinkedHashSet<>();
        for (Map<String, Object> chain : chainById.values()) {
            UUID planId = asUuid(chain.get("plan_id"));
            if (planId != null) planIds.add(planId);
            if (chain.get("chain_no") != null) chainNos.add(String.valueOf(chain.get("chain_no")));
        }
        if (!planIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_plan")) {
            for (Map<String, Object> row : queryByUuidIn(
                    """
                    SELECT id, plan_code, approval_status, apply_confirm_status, submit_status, accept_status,
                           fill_date, created_at, approved_at, accepted_at, confirmed_at,
                           suspend_status, suspended_at, void_status, voided_at
                    FROM purchase_plan WHERE id
                    """,
                    planIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null))) {
                UUID id = asUuid(row.get("id"));
                if (id != null) bag.plans.put(id, row);
            }
        }
        if (!planIds.isEmpty() && TableColumnCache.hasTable(jdbc, "sys_doc_change_log")) {
            groupByUuid(queryByUuidIn(
                    """
                    SELECT id, doc_id, event_type, remark, occurred_at, created_at, operator_name
                    FROM sys_doc_change_log
                    WHERE module = 'purchase' AND doc_type = 'purchase_plan' AND confirm_status = 'confirmed'
                      AND doc_id
                    """,
                    planIds,
                    " ORDER BY COALESCE(occurred_at, created_at)"), "doc_id", wrapDocs(bag, "purchase_plan"), planIds);
        }
        if (!planIds.isEmpty() && TableColumnCache.hasTable(jdbc, "biz_manual_audit_process")) {
            groupByUuid(queryByUuidIn(
                    """
                    SELECT id, entity_id, biz_no, audit_level, auditor_name, signed_at, opinion, confirm_status, created_at
                    FROM biz_manual_audit_process
                    WHERE entity_type = 'purchase_plan' AND confirm_status = 'confirmed' AND entity_id
                    """,
                    planIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", null)
                            + " ORDER BY COALESCE(signed_at, created_at)"), "entity_id", bag.auditsByPlan, planIds);
        }
        if (TableColumnCache.hasTable(jdbc, "purchase_front_stage") && (!chainIds.isEmpty() || !planIds.isEmpty())) {
            List<Object> args = new ArrayList<>();
            StringBuilder sql = new StringBuilder("""
                    SELECT id, stage_no, stage, title, result, occurred_at, created_at, chain_id, plan_id
                    FROM purchase_front_stage WHERE (
                    """);
            boolean has = false;
            if (!chainIds.isEmpty()) {
                sql.append(" chain_id IN (").append(uuidPlaceholders(chainIds.size())).append(")");
                args.addAll(chainIds);
                has = true;
            }
            if (!planIds.isEmpty()) {
                if (has) sql.append(" OR ");
                sql.append(" (plan_id IN (").append(uuidPlaceholders(planIds.size())).append(") AND chain_id IS NULL)");
                args.addAll(planIds);
            }
            sql.append(")").append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_front_stage", null))
                    .append(" ORDER BY COALESCE(occurred_at, created_at)");
            for (Map<String, Object> row : jdbc.queryForList(sql.toString(), args.toArray())) {
                UUID chainId = keyOrSingle(row.get("chain_id"), chainIds);
                UUID planId = asUuid(row.get("plan_id"));
                if (chainId != null) bag.frontsByChain.computeIfAbsent(chainId, k -> new ArrayList<>()).add(row);
                else if (planId != null) bag.frontsByPlanNullChain.computeIfAbsent(planId, k -> new ArrayList<>()).add(row);
            }
        }
        if (!planIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_plan_item")) {
            var items = queryByUuidIn(
                    """
                    SELECT id, plan_id, order_no, device_name, specification, quantity,
                           bargain_review_result, bargain_reviewed_at, bargain_at,
                           bidding_no, bidding_review_result, bidding_review_comment, bidding_reviewed_at, created_at
                    FROM purchase_plan_item WHERE plan_id
                    """,
                    planIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null) + " ORDER BY order_no");
            for (Map<String, Object> row : items) {
                UUID planId = keyOrSingle(row.get("plan_id"), planIds);
                UUID itemId = asUuid(row.get("id"));
                if (itemId != null) bag.planItemsById.put(itemId, row);
                if (planId == null) continue;
                bag.planItemsByPlan.computeIfAbsent(planId, k -> new ArrayList<>()).add(row);
                boolean bargain = row.get("bargain_at") != null
                        || (row.get("bargain_reviewed_at") != null
                        && row.get("order_no") != null
                        && !String.valueOf(row.get("order_no")).trim().isEmpty());
                if (bargain) bag.bargainsByPlan.computeIfAbsent(planId, k -> new ArrayList<>()).add(row);
                if (row.get("bidding_reviewed_at") != null) {
                    bag.biddingByPlan.computeIfAbsent(planId, k -> new ArrayList<>()).add(row);
                }
            }
        }
        if (!planIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_project")) {
            groupByUuid(queryByUuidIn(
                    """
                    SELECT id, plan_id, project_code, project_name, status, approval_status,
                           bid_open_date, award_date, created_at
                    FROM purchase_project WHERE plan_id
                    """,
                    planIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null)
                            + " ORDER BY COALESCE(award_date, bid_open_date, created_at)"), "plan_id", bag.projectsByPlan, planIds);
        }
        if (!chainIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_package")) {
            groupByUuid(queryByUuidIn(
                    """
                    SELECT id, chain_id, package_no, title, package_lock_status, self_check_status, void_status,
                           locked_at, created_at, updated_at
                    FROM purchase_package WHERE chain_id
                    """,
                    chainIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", null)
                            + " ORDER BY COALESCE(created_at, locked_at)"), "chain_id", bag.packagesByChain, chainIds);
        }
        if (!chainIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_bid")) {
            groupByUuid(queryByUuidIn(
                    """
                    SELECT id, chain_id, bid_no, title, bid_publish_status, bid_exec_status, void_status,
                           attempt_no, published_at, created_at, updated_at
                    FROM purchase_bid WHERE chain_id
                    """,
                    chainIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_bid", null)
                            + " ORDER BY COALESCE(published_at, created_at)"), "chain_id", bag.bidsByChain, chainIds);
        }
        preloadDocsByType(bag, "purchase_package", idsOf(bag.packagesByChain));
        preloadDocsByType(bag, "purchase_bid", idsOf(bag.bidsByChain));
        preloadContracts(bag, chainNos, planIds);
        Set<UUID> contractIds = new LinkedHashSet<>();
        bag.contractsByChainNo.values().forEach(list -> list.forEach(c -> {
            UUID id = asUuid(c.get("id"));
            if (id != null) contractIds.add(id);
        }));
        bag.fallbackContractsByPlan.values().forEach(list -> list.forEach(c -> {
            UUID id = asUuid(c.get("id"));
            if (id != null) contractIds.add(id);
        }));
        preloadDocsByType(bag, "purchase_contract", contractIds);
        if (!contractIds.isEmpty() && TableColumnCache.hasTable(jdbc, "contract_payment")) {
            groupByUuid(queryByUuidIn(
                    """
                    SELECT id, contract_id, payment_no, payment_stage, payment_amount, status, approval_status,
                           confirm_status, payment_date, actual_payment_date, created_at
                    FROM contract_payment WHERE contract_id
                    """,
                    contractIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null)
                            + " ORDER BY COALESCE(actual_payment_date, payment_date, created_at)"),
                    "contract_id", bag.paymentsByContract, contractIds);
        }
        Set<UUID> acceptanceIds = new LinkedHashSet<>();
        if (!contractIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_acceptance")) {
            var accs = queryByUuidIn(
                    """
                    SELECT id, contract_id, acceptance_no, acceptance_status, acceptance_result, approval_status,
                           acceptance_date, created_at
                    FROM purchase_acceptance WHERE contract_id
                    """,
                    contractIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null)
                            + " ORDER BY COALESCE(acceptance_date, created_at)");
            groupByUuid(accs, "contract_id", bag.acceptancesByContract, contractIds);
            for (Map<String, Object> a : accs) {
                UUID id = asUuid(a.get("id"));
                if (id != null) acceptanceIds.add(id);
            }
        }
        preloadDocsByType(bag, "purchase_acceptance", acceptanceIds);
        Set<UUID> entryIds = new LinkedHashSet<>();
        if (!contractIds.isEmpty() && TableColumnCache.hasTable(jdbc, "device_entry")) {
            var entries = queryByUuidIn(
                    """
                    SELECT id, contract_id, entry_no, status, created_at, entry_date
                    FROM device_entry WHERE contract_id
                    """,
                    contractIds, SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", null));
            groupByUuid(entries, "contract_id", bag.entriesByContract, contractIds);
            for (Map<String, Object> e : entries) {
                UUID id = asUuid(e.get("id"));
                if (id != null) entryIds.add(id);
            }
        }
        if (!contractIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_pre_device")) {
            var pres = queryByUuidIn(
                    """
                    SELECT id, contract_id, device_id, acceptance_id, pre_no, device_name, serial_number,
                           acceptance_device_id, status, chain_no, created_at, converted_at
                    FROM purchase_pre_device WHERE contract_id
                    """,
                    contractIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", null)
                            + " ORDER BY COALESCE(converted_at, created_at)");
            for (Map<String, Object> pre : pres) {
                UUID id = asUuid(pre.get("id"));
                UUID contractId = keyOrSingle(pre.get("contract_id"), contractIds);
                UUID accId = keyOrSingle(pre.get("acceptance_id"), acceptanceIds);
                if (id != null) bag.preById.put(id, pre);
                if (contractId != null) bag.presByContract.computeIfAbsent(contractId, k -> new ArrayList<>()).add(pre);
                if (accId != null) bag.preByAcceptance.computeIfAbsent(accId, k -> new ArrayList<>()).add(pre);
            }
        }
        if (!entryIds.isEmpty() && TableColumnCache.hasTable(jdbc, "device_entry_item")) {
            groupByUuid(queryByUuidIn(
                    """
                    SELECT id, entry_id, entry_no, device_code, device_name, serial_number, device_id
                    FROM device_entry_item WHERE entry_id
                    """,
                    entryIds, SoftDeleteSupport.notDeletedClause(jdbc, "device_entry_item", null)),
                    "entry_id", bag.entryItemsByEntry, entryIds);
        }
        preloadLinkedDescendants(bag, chainIds);
        preloadPackageTraces(bag, chainIds, planIds);
        bag.deviceId = deviceId;
    }

    private Map<UUID, List<Map<String, Object>>> wrapDocs(ProjectionBag bag, String docType) {
        return bag.docsByType.computeIfAbsent(docType, k -> new LinkedHashMap<>());
    }

    private void preloadDocsByType(ProjectionBag bag, String docType, Collection<UUID> docIds) {
        if (docIds == null || docIds.isEmpty() || !TableColumnCache.hasTable(jdbc, "sys_doc_change_log")) return;
        groupByUuid(queryByUuidIn(
                """
                SELECT id, doc_id, event_type, remark, occurred_at, created_at
                FROM sys_doc_change_log
                WHERE module = 'purchase' AND confirm_status = 'confirmed' AND doc_type = '%s' AND doc_id
                """.formatted(docType),
                docIds,
                " ORDER BY COALESCE(occurred_at, created_at)"), "doc_id", wrapDocs(bag, docType));
    }

    private static Set<UUID> idsOf(Map<UUID, List<Map<String, Object>>> grouped) {
        Set<UUID> ids = new LinkedHashSet<>();
        for (List<Map<String, Object>> rows : grouped.values()) {
            for (Map<String, Object> row : rows) {
                UUID id = asUuid(row.get("id"));
                if (id != null) ids.add(id);
            }
        }
        return ids;
    }

    private void preloadContracts(ProjectionBag bag, Set<String> chainNos, Set<UUID> planIds) {
        if (!TableColumnCache.hasTable(jdbc, "purchase_contract")) return;
        if (!chainNos.isEmpty()) {
            String placeholders = String.join(",", Collections.nCopies(chainNos.size(), "?"));
            var rows = jdbc.queryForList("""
                    SELECT id, contract_code, approval_status, status, contract_effect_status, created_at, sign_date,
                           business_chain_no
                    FROM purchase_contract WHERE business_chain_no IN (""" + placeholders + ")"
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null) + """
                    ORDER BY created_at
                    """, chainNos.toArray());
            for (Map<String, Object> row : rows) {
                String no = row.get("business_chain_no") == null ? "" : String.valueOf(row.get("business_chain_no"));
                if (no.isBlank() && chainNos.size() == 1) no = chainNos.iterator().next();
                if (!no.isBlank()) bag.contractsByChainNo.computeIfAbsent(no, k -> new ArrayList<>()).add(row);
            }
        }
        if (!planIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_project")) {
            var rows = queryByUuidIn(
                    """
                    SELECT pc.id, pc.contract_code, pc.approval_status, pc.status, pc.contract_effect_status,
                           pc.created_at, pc.sign_date, pc.business_chain_no, pj.plan_id
                    FROM purchase_contract pc
                    INNER JOIN purchase_project pj ON pj.id = pc.project_id
                    WHERE pj.plan_id
                    """,
                    planIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc")
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                            + " ORDER BY pc.created_at");
            groupByUuid(rows, "plan_id", bag.fallbackContractsByPlan, planIds);
        }
    }

    private void preloadLinkedDescendants(ProjectionBag bag, Set<UUID> chainIds) {
        bag.linkedDescendantReady = true;
        if (chainIds == null || chainIds.size() < 2) return;
        String in = uuidPlaceholders(chainIds.size());
        List<Object> args = new ArrayList<>();
        args.addAll(chainIds);
        args.addAll(chainIds);
        var rows = jdbc.queryForList("""
                SELECT id, origin_chain_id FROM purchase_biz_chain
                WHERE origin_chain_id IS NOT NULL
                  AND (id IN (""" + in + ") OR origin_chain_id IN (" + in + "))"
                + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null), args.toArray());
        for (Map<String, Object> r : rows) {
            UUID id = asUuid(r.get("id"));
            UUID origin = asUuid(r.get("origin_chain_id"));
            if (id != null && origin != null && chainIds.contains(id) && chainIds.contains(origin)) {
                bag.parentsWithLinkedDescendant.add(origin);
            }
        }
    }

    private void preloadPackageTraces(ProjectionBag bag, Set<UUID> chainIds, Set<UUID> planIds) {
        bag.packageTraceReady = true;
        if (chainIds == null || chainIds.isEmpty() || planIds == null || planIds.isEmpty()) return;
        if (!TableColumnCache.hasTable(jdbc, "purchase_package_item")) return;
        try {
            List<Object> args = new ArrayList<>();
            args.addAll(chainIds);
            args.addAll(planIds);
            args.addAll(planIds);
            String sql = """
                    SELECT p.chain_id, COALESCE(i.plan_id, pi.plan_id) AS plan_id
                    FROM purchase_package p
                    JOIN purchase_package_item i ON i.package_id = p.id
                    LEFT JOIN purchase_plan_item pi ON pi.id = i.plan_item_id
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "pi") + """
                    WHERE p.chain_id IN (""" + uuidPlaceholders(chainIds.size()) + ")"
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", "p")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", "i")
                    + " AND (i.plan_id IN (" + uuidPlaceholders(planIds.size())
                    + ") OR pi.plan_id IN (" + uuidPlaceholders(planIds.size()) + "))";
            var rows = jdbc.queryForList(sql, args.toArray());
            for (Map<String, Object> row : rows) {
                UUID chainId = asUuid(row.get("chain_id"));
                UUID planId = asUuid(row.get("plan_id"));
                if (chainId != null && planId != null) bag.packageTraceKeys.add(chainId + "|" + planId);
            }
        } catch (Exception ignored) {
            bag.packageTraceReady = false;
        }
    }

    private void preloadDocItems(List<Map<String, Object>> nodes, UUID deviceId) {
        ProjectionBag bag = bag();
        if (bag == null || nodes == null) return;
        Set<UUID> planIds = new LinkedHashSet<>();
        Set<UUID> planItemIds = new LinkedHashSet<>();
        Set<UUID> packageIds = new LinkedHashSet<>();
        Set<UUID> contractIds = new LinkedHashSet<>();
        Set<UUID> acceptanceIds = new LinkedHashSet<>();
        Set<UUID> preIds = new LinkedHashSet<>();
        Set<UUID> entryIds = new LinkedHashSet<>();
        Set<String> slotNos = new LinkedHashSet<>();
        for (Map<String, Object> n : nodes) {
            String table = String.valueOf(n.getOrDefault("originTable", n.getOrDefault("refTable", "")));
            UUID refId = asUuid(n.get("originId") != null ? n.get("originId") : n.get("refId"));
            if (n.get("slot_no") != null && !String.valueOf(n.get("slot_no")).isBlank()) {
                slotNos.add(String.valueOf(n.get("slot_no")));
            }
            if (refId == null) continue;
            switch (table) {
                case "purchase_plan" -> planIds.add(refId);
                case "purchase_plan_item" -> planItemIds.add(refId);
                case "purchase_package" -> packageIds.add(refId);
                case "purchase_contract" -> contractIds.add(refId);
                case "purchase_acceptance" -> acceptanceIds.add(refId);
                case "purchase_pre_device" -> preIds.add(refId);
                case "device_entry" -> entryIds.add(refId);
                default -> {
                }
            }
        }
        if (!packageIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_package_item")) {
            groupByUuid(queryByUuidIn(
                    """
                    SELECT id, package_id, package_no, order_no, device_name, specification, quantity, plan_item_id
                    FROM purchase_package_item WHERE package_id
                    """,
                    packageIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", null)
                            + " ORDER BY sort_order, order_no"), "package_id", bag.packageItemsByPackage);
        }
        if (!contractIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_contract_item")) {
            groupByUuid(queryByUuidIn(
                    """
                    SELECT id, contract_id, contract_code, device_name, specification, quantity, plan_item_id
                    FROM purchase_contract_item WHERE contract_id
                    """,
                    contractIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", null)
                            + " ORDER BY sort_order"), "contract_id", bag.contractItemsByContract);
        }
        if (!acceptanceIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_acceptance_device")) {
            groupByUuid(queryByUuidIn(
                    """
                    SELECT d.id, d.acceptance_id, d.acceptance_no, d.device_name, d.specification, d.quantity, d.contract_item_id,
                           c.plan_item_id
                    FROM purchase_acceptance_device d
                    LEFT JOIN purchase_contract_item c ON c.id = d.contract_item_id
                    WHERE d.acceptance_id
                    """,
                    acceptanceIds,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", "d")
                            + " ORDER BY d.sort_order"), "acceptance_id", bag.acceptanceItemsByAcceptance);
        }
        Set<UUID> missingEntries = entryIds.stream().filter(id -> !bag.entryItemsByEntry.containsKey(id)).collect(Collectors.toCollection(LinkedHashSet::new));
        if (!missingEntries.isEmpty() && TableColumnCache.hasTable(jdbc, "device_entry_item")) {
            groupByUuid(queryByUuidIn(
                    """
                    SELECT id, entry_id, entry_no, device_code, device_name, serial_number, device_id
                    FROM device_entry_item WHERE entry_id
                    """,
                    missingEntries, SoftDeleteSupport.notDeletedClause(jdbc, "device_entry_item", null)),
                    "entry_id", bag.entryItemsByEntry);
        }
        if (!preIds.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_pre_device")) {
            for (Map<String, Object> row : queryByUuidIn(
                    """
                    SELECT id, pre_no, device_name, serial_number, acceptance_device_id
                    FROM purchase_pre_device WHERE id
                    """,
                    preIds, SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", null))) {
                UUID id = asUuid(row.get("id"));
                if (id != null) bag.preById.putIfAbsent(id, row);
            }
        }
        Set<UUID> missingPlanItems = planItemIds.stream()
                .filter(id -> !bag.planItemsById.containsKey(id))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!missingPlanItems.isEmpty() && TableColumnCache.hasTable(jdbc, "purchase_plan_item")) {
            for (Map<String, Object> row : queryByUuidIn(
                    """
                    SELECT id, plan_id, order_no, device_name, specification, quantity
                    FROM purchase_plan_item WHERE id
                    """,
                    missingPlanItems,
                    SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null))) {
                UUID itemId = asUuid(row.get("id"));
                UUID planId = asUuid(row.get("plan_id"));
                if (itemId != null) bag.planItemsById.put(itemId, row);
                if (planId != null) bag.planItemsByPlan.computeIfAbsent(planId, k -> new ArrayList<>()).add(row);
            }
        }
        Set<UUID> slotPlanItemIds = new LinkedHashSet<>(planItemIds);
        bag.planItemsByPlan.values().forEach(list -> list.forEach(r -> {
            UUID id = asUuid(r.get("id"));
            if (id != null) slotPlanItemIds.add(id);
        }));
        bag.packageItemsByPackage.values().forEach(list -> list.forEach(r -> {
            UUID id = asUuid(r.get("plan_item_id"));
            if (id != null) slotPlanItemIds.add(id);
        }));
        bag.contractItemsByContract.values().forEach(list -> list.forEach(r -> {
            UUID id = asUuid(r.get("plan_item_id"));
            if (id != null) slotPlanItemIds.add(id);
        }));
        bag.acceptanceItemsByAcceptance.values().forEach(list -> list.forEach(r -> {
            UUID id = asUuid(r.get("plan_item_id"));
            if (id != null) slotPlanItemIds.add(id);
        }));
        if (TableColumnCache.hasTable(jdbc, SLOT)) {
            if (!slotPlanItemIds.isEmpty()) {
                groupByUuid(queryByUuidIn(
                        """
                        SELECT id, slot_no, serial_number, status, device_code, device_name, chain_no, plan_item_id, device_id, pre_device_id
                        FROM purchase_unit_slot WHERE plan_item_id
                        """,
                        slotPlanItemIds,
                        SoftDeleteSupport.notDeletedClause(jdbc, SLOT, null) + " ORDER BY unit_seq"),
                        "plan_item_id", bag.slotsByPlanItem);
            }
            if (!slotNos.isEmpty()) {
                String placeholders = String.join(",", Collections.nCopies(slotNos.size(), "?"));
                var rows = jdbc.queryForList("""
                        SELECT id, slot_no, serial_number, status, device_code, device_name, chain_no, plan_item_id, device_id, pre_device_id
                        FROM purchase_unit_slot WHERE slot_no IN (""" + placeholders + ")"
                        + SoftDeleteSupport.notDeletedClause(jdbc, SLOT, null) + """
                        ORDER BY unit_seq
                        """, slotNos.toArray());
                for (Map<String, Object> row : rows) {
                    if (row.get("slot_no") != null) {
                        bag.slotsBySlotNo.computeIfAbsent(String.valueOf(row.get("slot_no")), k -> new ArrayList<>()).add(row);
                    }
                }
            }
            if (!preIds.isEmpty()) {
                groupByUuid(queryByUuidIn(
                        """
                        SELECT id, slot_no, serial_number, status, device_code, device_name, chain_no, plan_item_id, pre_device_id
                        FROM purchase_unit_slot WHERE pre_device_id
                        """,
                        preIds,
                        SoftDeleteSupport.notDeletedClause(jdbc, SLOT, null) + " ORDER BY unit_seq"),
                        "pre_device_id", bag.slotsByPreDevice);
            }
            Set<UUID> slotDeviceIds = new LinkedHashSet<>();
            if (deviceId != null) slotDeviceIds.add(deviceId);
            bag.entryItemsByEntry.values().forEach(list -> list.forEach(r -> {
                UUID did = asUuid(r.get("device_id"));
                if (did != null) slotDeviceIds.add(did);
            }));
            if (!slotDeviceIds.isEmpty()) {
                groupByUuid(queryByUuidIn(
                        """
                        SELECT id, slot_no, serial_number, status, device_code, device_name, chain_no, plan_item_id, device_id
                        FROM purchase_unit_slot WHERE device_id
                        """,
                        slotDeviceIds,
                        SoftDeleteSupport.notDeletedClause(jdbc, SLOT, null) + " ORDER BY unit_seq"),
                        "device_id", bag.slotsByDevice);
            }
        }
        bag.itemsReady = true;
    }

    private static final class ProjectionBag {
        UUID deviceId;
        boolean linkedDescendantReady;
        boolean packageTraceReady;
        boolean itemsReady;
        final Map<UUID, Map<String, Object>> plans = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> auditsByPlan = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> frontsByChain = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> frontsByPlanNullChain = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> bargainsByPlan = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> biddingByPlan = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> projectsByPlan = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> packagesByChain = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> bidsByChain = new LinkedHashMap<>();
        final Map<String, Map<UUID, List<Map<String, Object>>>> docsByType = new LinkedHashMap<>();
        final Map<String, List<Map<String, Object>>> contractsByChainNo = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> fallbackContractsByPlan = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> paymentsByContract = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> acceptancesByContract = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> entriesByContract = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> presByContract = new LinkedHashMap<>();
        final Map<UUID, Map<String, Object>> preById = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> preByAcceptance = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> entryItemsByEntry = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> planItemsByPlan = new LinkedHashMap<>();
        final Map<UUID, Map<String, Object>> planItemsById = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> packageItemsByPackage = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> contractItemsByContract = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> acceptanceItemsByAcceptance = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> slotsByPlanItem = new LinkedHashMap<>();
        final Map<String, List<Map<String, Object>>> slotsBySlotNo = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> slotsByPreDevice = new LinkedHashMap<>();
        final Map<UUID, List<Map<String, Object>>> slotsByDevice = new LinkedHashMap<>();
        final Set<UUID> parentsWithLinkedDescendant = new LinkedHashSet<>();
        final Set<String> packageTraceKeys = new LinkedHashSet<>();

        List<Map<String, Object>> docs(String docType, UUID docId) {
            if (docId == null) return List.of();
            return docsByType.getOrDefault(docType, Map.of()).getOrDefault(docId, List.of());
        }

        List<Map<String, Object>> frontsFor(UUID chainId, UUID planId) {
            List<Map<String, Object>> out = new ArrayList<>();
            if (chainId != null) out.addAll(frontsByChain.getOrDefault(chainId, List.of()));
            if (planId != null) out.addAll(frontsByPlanNullChain.getOrDefault(planId, List.of()));
            out.sort(Comparator.comparing(r -> String.valueOf(firstNonNull(r.get("occurred_at"), r.get("created_at"))),
                    Comparator.nullsLast(String::compareTo)));
            return out;
        }

        List<Map<String, Object>> preDevicesFor(UUID contractId, UUID deviceId) {
            if (contractId == null) return List.of();
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> pre : presByContract.getOrDefault(contractId, List.of())) {
                if (deviceId != null && deviceId.equals(asUuid(pre.get("device_id")))) out.add(pre);
            }
            return out;
        }

        List<Map<String, Object>> contractsFor(String chainNo, UUID planId) {
            LinkedHashMap<String, Map<String, Object>> byId = new LinkedHashMap<>();
            if (chainNo != null && !chainNo.isBlank() && !"null".equalsIgnoreCase(chainNo)) {
                for (Map<String, Object> c : contractsByChainNo.getOrDefault(chainNo, List.of())) {
                    byId.put(String.valueOf(c.get("id")), c);
                }
            }
            if (planId != null) {
                for (Map<String, Object> c : fallbackContractsByPlan.getOrDefault(planId, List.of())) {
                    String no = c.get("business_chain_no") == null ? "" : String.valueOf(c.get("business_chain_no")).trim();
                    if (no.isBlank() || no.equals(chainNo == null ? "" : chainNo)) {
                        byId.putIfAbsent(String.valueOf(c.get("id")), c);
                    }
                }
            }
            return new ArrayList<>(byId.values());
        }

        List<Map<String, Object>> slotsForChainDevice(String chainNo, UUID deviceId) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> row : slotsByDevice.getOrDefault(deviceId, List.of())) {
                if (chainNo != null && chainNo.equals(String.valueOf(row.get("chain_no")))) out.add(row);
            }
            return out;
        }
    }
}
