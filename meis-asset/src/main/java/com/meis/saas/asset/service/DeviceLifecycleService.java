package com.meis.saas.asset.service;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * AST-LC-01：设备生命周期只读投影 + formal/backfill 关联。
 */
@Service
@RequiredArgsConstructor
public class DeviceLifecycleService {
    private static final String LINK = "device_lifecycle_link";
    private static final String CHAIN = "purchase_biz_chain";
    private static final String ATTEMPT = "purchase_biz_attempt";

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
            Map.entry("method_publish", "发布/澄清"),
            Map.entry("method_open", "开标"),
            Map.entry("method_eval", "评标"),
            Map.entry("method_award", "定标/流标"),
            Map.entry("contract", "合同"),
            Map.entry("payment", "付款"),
            Map.entry("acceptance", "验收"),
            Map.entry("pre_device", "预台账"),
            Map.entry("entry", "入库"),
            Map.entry("issue", "出库"),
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
            Map.entry("link", "关联采购链")
    );
    private static final Map<String, String> RESULT_LABEL = Map.ofEntries(
            Map.entry("in_progress", "进行中"),
            Map.entry("passed", "通过"),
            Map.entry("rejected", "未通过"),
            Map.entry("failed_bid", "流标"),
            Map.entry("cancelled", "已取消"),
            Map.entry("completed", "已完成"),
            Map.entry("repacked", "已重新组包"),
            Map.entry("formal", "入库正式关联"),
            Map.entry("backfill", "事后补关联"),
            Map.entry("discovered", "可投影未正式关联"),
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
            Map.entry("planning", "计划中")
    );

    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;

    public Map<String, Object> lifecycle(UUID deviceId) {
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
                    "关联采购链 " + nz(link.get("chain_no"), ""),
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
                    "合同链号可投影但未正式关联 " + nz(discoveredChainNo, ""),
                    discoveredChainNo,
                    CHAIN,
                    discoveredChainId,
                    null,
                    null,
                    "discovered",
                    discoveredChainNo
            ));
        }
        for (UUID chainId : chainIds) {
            nodes.addAll(projectPurchaseNodes(deviceId, chainId, linkTypeByChain.get(chainId)));
        }
        nodes.addAll(projectUsageNodes(deviceId));
        nodes.sort(Comparator.comparing(n -> String.valueOf(n.getOrDefault("occurred_at", "")),
                Comparator.nullsLast(String::compareTo)));
        // 稳定唯一 nodeKey，供引用边对齐
        for (int i = 0; i < nodes.size(); i++) {
            nodes.get(i).put("nodeKey", nodeKeyOf(nodes.get(i), i));
        }
        List<Map<String, Object>> edges = buildReferenceEdges(nodes, chainIds);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("device_id", deviceId);
        out.put("device_code", device.get("device_code"));
        out.put("device_name", device.get("device_name"));
        out.put("links", links);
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
     * - repack：父链流标/废标终点 → 子链首个组包（大跨度回跳）
     * - ref_apply：组包节点 → 同设备历程中申请确认终端（引用申请来源）
     */
    private List<Map<String, Object>> buildReferenceEdges(List<Map<String, Object>> nodes, Set<UUID> chainIds) {
        List<Map<String, Object>> edges = new ArrayList<>();
        if (nodes.isEmpty() || chainIds == null || chainIds.isEmpty()) return edges;

        Map<String, String> childToParentNo = new HashMap<>();
        Map<String, UUID> chainNoToId = new HashMap<>();
        for (UUID chainId : chainIds) {
            var rows = jdbc.queryForList("""
                    SELECT id, chain_no, origin_chain_id FROM purchase_biz_chain WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null), chainId);
            if (rows.isEmpty()) continue;
            Map<String, Object> c = rows.get(0);
            String no = String.valueOf(c.get("chain_no"));
            chainNoToId.put(no, chainId);
            Object originId = c.get("origin_chain_id");
            if (originId != null) {
                var parents = jdbc.queryForList(
                        "SELECT chain_no FROM purchase_biz_chain WHERE id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null),
                        originId);
                if (!parents.isEmpty() && parents.get(0).get("chain_no") != null) {
                    childToParentNo.put(no, String.valueOf(parents.get(0).get("chain_no")));
                }
            }
        }

        Map<String, Object> applyConfirm = null;
        for (Map<String, Object> n : nodes) {
            if ("apply_confirm".equals(String.valueOf(n.get("stage")))) {
                applyConfirm = n;
            }
        }

        Map<String, Map<String, Object>> firstPackByChain = new LinkedHashMap<>();
        Map<String, Map<String, Object>> lastFailAwardByChain = new LinkedHashMap<>();
        for (Map<String, Object> n : nodes) {
            String cn = n.get("chainNo") == null ? "" : String.valueOf(n.get("chainNo"));
            String stage = String.valueOf(n.get("stage"));
            String result = String.valueOf(n.get("result"));
            if (("pack_doc".equals(stage) || "pack".equals(stage))
                    && !"voided".equals(result) && !"repacked".equals(result)) {
                firstPackByChain.putIfAbsent(cn, n);
            }
            if (("method_award".equals(stage) || "bidding".equals(stage))
                    && ("failed_bid".equals(result) || "voided".equals(result) || "rejected".equals(result))) {
                lastFailAwardByChain.put(cn, n);
            }
        }

        for (Map.Entry<String, String> e : childToParentNo.entrySet()) {
            String childNo = e.getKey();
            String parentNo = e.getValue();
            Map<String, Object> from = lastFailAwardByChain.get(parentNo);
            Map<String, Object> to = firstPackByChain.get(childNo);
            if (from == null || to == null) continue;
            edges.add(edgeOf(from, to, "repack", "流标/废标后重新组包"));
        }

        if (applyConfirm != null) {
            Set<String> linkedPacks = new HashSet<>();
            for (Map.Entry<String, Map<String, Object>> e : firstPackByChain.entrySet()) {
                Map<String, Object> pack = e.getValue();
                String key = String.valueOf(pack.get("nodeKey"));
                if (!linkedPacks.add(key)) continue;
                edges.add(edgeOf(pack, applyConfirm, "ref_apply", "组包引用申请确认"));
            }
        }
        return edges;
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
            throw new BizException(400, "该设备已关联此业务链");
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
            throw new BizException(400, "入库正式关联不可解除");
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

    private List<Map<String, Object>> projectPurchaseNodes(UUID deviceId, UUID chainId, String linkType) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        var chains = jdbc.queryForList("""
                SELECT * FROM purchase_biz_chain WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null), chainId);
        if (chains.isEmpty()) return nodes;
        Map<String, Object> chain = chains.get(0);
        String chainNo = String.valueOf(chain.get("chain_no"));
        var attempts = jdbc.queryForList("""
                SELECT * FROM purchase_biz_attempt WHERE chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, null) + " ORDER BY attempt_no", chainId);

        Object planId = chain.get("plan_id");
        if (planId != null) {
            var plans = jdbc.queryForList("""
                    SELECT id, plan_code, approval_status, apply_confirm_status, submit_status, accept_status,
                           fill_date, created_at, approved_at, accepted_at, confirmed_at,
                           suspend_status, suspended_at, void_status, voided_at
                    FROM purchase_plan WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), planId);
            if (!plans.isEmpty()) {
                Map<String, Object> p = plans.get(0);
                // 申请域/会签：仅在 formal（或非 backfill）链投影一次，避免旧链重复刷申请节点
                boolean projectPlanAxis = !"backfill".equals(linkType);
                if (projectPlanAxis) {
                    int beforeDocs = nodes.size();
                    nodes.addAll(projectPlanDocNodes(p, linkType, chainNo));
                    if (nodes.size() == beforeDocs) {
                        nodes.addAll(projectPlanFieldNodes(p, linkType, chainNo));
                    }
                    var audits = jdbc.queryForList("""
                            SELECT id, biz_no, audit_level, auditor_name, signed_at, opinion, confirm_status, created_at
                            FROM biz_manual_audit_process
                            WHERE entity_type = 'purchase_plan' AND entity_id = ?::uuid
                              AND confirm_status = 'confirmed'
                            """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", null) + """
                            ORDER BY COALESCE(signed_at, created_at)
                            """, planId);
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
                var fronts = jdbc.queryForList("""
                        SELECT id, stage_no, stage, title, result, occurred_at, created_at, chain_id
                        FROM purchase_front_stage
                        WHERE chain_id = ?::uuid
                           OR (plan_id = ?::uuid AND chain_id IS NULL)
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_front_stage", null) + """
                        ORDER BY COALESCE(occurred_at, created_at)
                        """, chainId, planId);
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
                var bargains = jdbc.queryForList("""
                        SELECT id, order_no, bargain_review_result, bargain_reviewed_at, bargain_at, created_at
                        FROM purchase_plan_item WHERE plan_id = ?::uuid
                          AND (bargain_reviewed_at IS NOT NULL OR bargain_at IS NOT NULL
                               OR COALESCE(bargain_review_result,'') <> '')
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null) + """
                        ORDER BY COALESCE(bargain_reviewed_at, bargain_at, created_at)
                        """, planId);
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
                var items = jdbc.queryForList("""
                        SELECT id, order_no, bidding_no, bidding_review_result, bidding_review_comment,
                               bidding_reviewed_at, created_at
                        FROM purchase_plan_item WHERE plan_id = ?::uuid
                          AND bidding_reviewed_at IS NOT NULL
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null) + """
                        ORDER BY bidding_reviewed_at
                        """, planId);
                for (Map<String, Object> it : items) {
                    String result = String.valueOf(it.get("bidding_review_result"));
                    Integer attemptNo = resolveAttemptNo(attempts, it.get("bidding_reviewed_at"));
                    nodes.add(node("bidding", result,
                            "招标 " + nz(it.get("bidding_no"), it.get("order_no")),
                            it.get("bidding_no"), "purchase_plan_item", it.get("id"),
                            it.get("bidding_reviewed_at"), attemptNo, linkType, chainNo));
                }
                // TRACE-LINK：采购项目作标包替身（单计划；非 BID-PACK 多申请组包）
                var projects = jdbc.queryForList("""
                        SELECT id, project_code, project_name, status, approval_status,
                               bid_open_date, award_date, created_at
                        FROM purchase_project WHERE plan_id = ?::uuid
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null) + """
                        ORDER BY COALESCE(award_date, bid_open_date, created_at)
                        """, planId);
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

        List<Map<String, Object>> contracts = loadContractsForChain(chainNo, planId);
        for (Map<String, Object> c : contracts) {
            // 合同：优先 Doc 展开草案→自查→送签→盖章→生效，禁止单点「草案」直跳付款
            appendContractStageNodes(nodes, c, linkType, chainNo);
            // TRACE-LINK / Q-D1：付款期次进生命周期投影
            var pays = jdbc.queryForList("""
                    SELECT id, payment_no, payment_stage, payment_amount, status, approval_status,
                           confirm_status, payment_date, actual_payment_date, created_at
                    FROM contract_payment WHERE contract_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null) + """
                    ORDER BY COALESCE(actual_payment_date, payment_date, created_at)
                    """, c.get("id"));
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
            var accs = jdbc.queryForList("""
                    SELECT id, acceptance_no, acceptance_status, acceptance_result, approval_status,
                           acceptance_date, created_at
                    FROM purchase_acceptance WHERE contract_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null) + """
                    ORDER BY COALESCE(acceptance_date, created_at)
                    """, c.get("id"));
            for (Map<String, Object> a : accs) {
                appendAcceptanceStageNodes(nodes, a, linkType, chainNo);
            }
            var entries = jdbc.queryForList("""
                    SELECT id, entry_no, status, created_at, entry_date
                    FROM device_entry WHERE contract_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", null), c.get("id"));
            for (Map<String, Object> e : entries) {
                String result = "completed".equals(String.valueOf(e.get("status"))) ? "completed" : "in_progress";
                nodes.add(node("entry", result,
                        "入库 " + nz(e.get("entry_no"), ""),
                        e.get("entry_no"), "device_entry", e.get("id"),
                        firstNonNull(e.get("entry_date"), e.get("created_at")),
                        null, linkType, chainNo));
            }
            // Q-D1：预台账（仅本设备已挂 device_id；未转正无 device_id 不在设备侧投影）
            var pres = jdbc.queryForList("""
                    SELECT id, pre_no, device_name, status, chain_no, created_at, converted_at
                    FROM purchase_pre_device
                    WHERE contract_id = ?::uuid AND device_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", null) + """
                    ORDER BY COALESCE(converted_at, created_at)
                    """, c.get("id"), deviceId);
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
                    null, null, null));
        }
        var wos = jdbc.queryForList("""
                SELECT id, wo_no, status, report_time, created_at, fault_description
                FROM repair_workorder WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "repair_workorder", null) + """
                ORDER BY COALESCE(report_time, created_at)
                """, deviceId);
        for (Map<String, Object> w : wos) {
            nodes.add(node("repair", String.valueOf(w.get("status")),
                    "维修 " + nz(w.get("wo_no"), ""),
                    w.get("wo_no"), "repair_workorder", w.get("id"),
                    firstNonNull(w.get("report_time"), w.get("created_at")),
                    null, null, null));
        }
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
        var loans = jdbc.queryForList("""
                SELECT id, loan_no, status, created_at, loan_start
                FROM shared_device_loan WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "shared_device_loan", null) + """
                ORDER BY created_at
                """, deviceId);
        for (Map<String, Object> l : loans) {
            nodes.add(node("loan", String.valueOf(l.get("status")),
                    "借调 " + nz(l.get("loan_no"), ""),
                    l.get("loan_no"), "shared_device_loan", l.get("id"),
                    firstNonNull(l.get("loan_start"), l.get("created_at")),
                    null, null, null));
        }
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

    private void appendExecNodes(List<Map<String, Object>> nodes, UUID deviceId,
                                 String headTable, String itemTable, String stage, String label) {
        // 运维/计量执行单时间为 execute_start_time；AST-LC-UX-01：禁 DISTINCT+ORDER BY 表达式（PG 非法）
        var rows = jdbc.queryForList("""
                SELECT h.id, h.execution_no, h.status, h.created_at,
                       h.execute_start_time AS started_at
                FROM %s h
                INNER JOIN %s i ON i.execution_id = h.id
                WHERE i.device_id = ?::uuid
                """.formatted(headTable, itemTable)
                + SoftDeleteSupport.notDeletedClause(jdbc, headTable, "h")
                + SoftDeleteSupport.notDeletedClause(jdbc, itemTable, "i") + """
                GROUP BY h.id, h.execution_no, h.status, h.created_at, h.execute_start_time
                ORDER BY COALESCE(h.execute_start_time, h.created_at)
                """, deviceId);
        for (Map<String, Object> r : rows) {
            nodes.add(node(stage, String.valueOf(r.get("status")),
                    label + " " + nz(r.get("execution_no"), ""),
                    r.get("execution_no"), headTable, r.get("id"),
                    firstNonNull(r.get("started_at"), r.get("created_at")),
                    null, null, null));
        }
    }

    /** Doc 事件 → 申请/组包/标包细分节点（仅 confirmed） */
    private List<Map<String, Object>> projectPlanDocNodes(Map<String, Object> plan, String linkType, String chainNo) {
        List<Map<String, Object>> nodes = new ArrayList<>();
        Object planId = plan.get("id");
        Object planCode = plan.get("plan_code");
        var docs = jdbc.queryForList("""
                SELECT id, event_type, remark, occurred_at, created_at, operator_name
                FROM sys_doc_change_log
                WHERE module = 'purchase' AND doc_type = 'purchase_plan' AND doc_id = ?::uuid
                  AND confirm_status = 'confirmed'
                ORDER BY COALESCE(occurred_at, created_at)
                """, planId);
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
        return nodes;
    }

    /** 作废/结束落点：按事件时刻会签进度选会签前/中/完成 */
    private String resolveCsProgressStage(Object planId, Object at) {
        if (planId == null) return "apply_cs_pre";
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
        var pkgs = jdbc.queryForList("""
                SELECT id, package_no, title, package_lock_status, self_check_status, void_status,
                       locked_at, created_at, updated_at
                FROM purchase_package WHERE chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", null) + """
                ORDER BY COALESCE(created_at, locked_at)
                """, chainId);
        for (Map<String, Object> pkg : pkgs) {
            Object no = pkg.get("package_no");
            nodes.add(node("pack_doc", "passed",
                    "组包 " + nz(no, pkg.get("title")),
                    no, "purchase_package", pkg.get("id"),
                    pkg.get("created_at"), null, linkType, chainNo));
            if ("passed".equals(String.valueOf(pkg.get("self_check_status")))
                    || "submitted".equals(String.valueOf(pkg.get("self_check_status")))) {
                nodes.add(node("pack_lock", "passed",
                        "办内自查 " + nz(no, ""),
                        no, "purchase_package", pkg.get("id"),
                        firstNonNull(pkg.get("locked_at"), pkg.get("created_at")),
                        null, linkType, chainNo));
            }
            if ("locked".equals(String.valueOf(pkg.get("package_lock_status"))) && pkg.get("locked_at") != null) {
                nodes.add(node("pack_lock", "passed",
                        "组包锁定 " + nz(no, ""),
                        no, "purchase_package", pkg.get("id"),
                        pkg.get("locked_at"), null, linkType, chainNo));
            }
            if ("voided".equals(String.valueOf(pkg.get("void_status")))) {
                nodes.add(node("pack_doc", "voided",
                        "组包作废 " + nz(no, ""),
                        no, "purchase_package", pkg.get("id"),
                        firstNonNull(pkg.get("updated_at"), pkg.get("locked_at")),
                        null, linkType, chainNo));
            }
            // 组包 Doc（自查/锁定补充）
            var pkgDocs = jdbc.queryForList("""
                    SELECT id, event_type, remark, occurred_at, created_at
                    FROM sys_doc_change_log
                    WHERE module = 'purchase' AND doc_type = 'purchase_package' AND doc_id = ?::uuid
                      AND confirm_status = 'confirmed'
                    ORDER BY COALESCE(occurred_at, created_at)
                    """, pkg.get("id"));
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
                }
            }
        }
        var bids = jdbc.queryForList("""
                SELECT id, bid_no, title, bid_publish_status, bid_exec_status, void_status,
                       attempt_no, published_at, created_at, updated_at
                FROM purchase_bid WHERE chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_bid", null) + """
                ORDER BY COALESCE(published_at, created_at)
                """, chainId);
        for (Map<String, Object> b : bids) {
            Object no = b.get("bid_no");
            Integer att = b.get("attempt_no") instanceof Number n ? n.intValue() : resolveAttemptNo(attempts, b.get("published_at"));
            nodes.add(node("method_publish",
                    "published".equals(String.valueOf(b.get("bid_publish_status"))) ? "passed" : "in_progress",
                    "标包发布 " + nz(no, b.get("title")),
                    no, "purchase_bid", b.get("id"),
                    firstNonNull(b.get("published_at"), b.get("created_at")),
                    att, linkType, chainNo));
            var bidDocs = jdbc.queryForList("""
                    SELECT id, event_type, remark, occurred_at, created_at
                    FROM sys_doc_change_log
                    WHERE module = 'purchase' AND doc_type = 'purchase_bid' AND doc_id = ?::uuid
                      AND confirm_status = 'confirmed'
                    ORDER BY COALESCE(occurred_at, created_at)
                    """, b.get("id"));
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
            case "bid_publish", "clarify" -> new MappedDoc("method_publish", "passed", "发布/澄清");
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
        n.put("occurred_at", occurredAt);
        n.put("attemptNo", attemptNo);
        n.put("linkType", linkType);
        n.put("chainNo", chainNo);
        return n;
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

    /** 合同历程：Doc 展开；无 Doc 时按落实态给可读单点（仍避免无关键词的「草案」误判） */
    private void appendContractStageNodes(
            List<Map<String, Object>> nodes, Map<String, Object> c, String linkType, String chainNo) {
        Object code = c.get("contract_code");
        Object cid = c.get("id");
        var docs = jdbc.queryForList("""
                SELECT id, event_type, remark, occurred_at, created_at
                FROM sys_doc_change_log
                WHERE module = 'purchase' AND doc_type = 'purchase_contract' AND doc_id = ?::uuid
                  AND confirm_status = 'confirmed'
                ORDER BY COALESCE(occurred_at, created_at)
                """, cid);
        boolean any = false;
        for (Map<String, Object> d : docs) {
            MappedDoc m = mapContractDocEvent(String.valueOf(d.get("event_type") == null ? "" : d.get("event_type")));
            if (m == null) continue;
            any = true;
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
        var docs = jdbc.queryForList("""
                SELECT id, event_type, remark, occurred_at, created_at
                FROM sys_doc_change_log
                WHERE module = 'purchase' AND doc_type = 'purchase_acceptance' AND doc_id = ?::uuid
                  AND confirm_status = 'confirmed'
                ORDER BY COALESCE(occurred_at, created_at)
                """, aid);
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
            case "arrive", "acceptance_arrive" -> new MappedDoc("acceptance", "passed", "到货初验");
            case "arrive_fail", "acceptance_arrive_fail" -> new MappedDoc("acceptance", "rejected", "到货初验");
            case "unpack", "acceptance_unpack" -> new MappedDoc("acceptance", "passed", "开箱");
            case "install", "acceptance_install" -> new MappedDoc("acceptance", "passed", "安装");
            case "trial", "acceptance_trial" -> new MappedDoc("acceptance", "passed", "试运行");
            case "trial_fail" -> new MappedDoc("acceptance", "rejected", "试运行");
            case "train", "acceptance_train" -> new MappedDoc("acceptance", "passed", "培训");
            case "final", "acceptance_final", "close", "accept_pass" ->
                    new MappedDoc("acceptance", "passed", "终验");
            case "accept_fail" -> new MappedDoc("acceptance", "rejected", "终验");
            default -> null;
        };
    }

    /**
     * 合同：优先 business_chain_no；链号缺失时按计划→项目→合同 FK 兜底（禁路径猜）。
     */
    private List<Map<String, Object>> loadContractsForChain(String chainNo, Object planId) {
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
        if (rows.isEmpty()) throw new BizException(404, "业务链不存在");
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

    private static Object firstNonNull(Object a, Object b) {
        return a != null ? a : b;
    }

    private static String nz(Object v, Object fallback) {
        if (v != null && !v.toString().isBlank()) return v.toString();
        return fallback == null ? "" : fallback.toString();
    }
}
