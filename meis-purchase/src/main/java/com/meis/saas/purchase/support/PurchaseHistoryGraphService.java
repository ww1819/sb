package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * PUR-HIST-NET-01：历程链 / 历程网只读投影（节点+边即时组装）。
 */
@Service
@RequiredArgsConstructor
public class PurchaseHistoryGraphService {
    private static final List<StageDef> SPINE = List.of(
            new StageDef("apply", "申请", "purchase_plan"),
            new StageDef("package", "组包", "purchase_package"),
            new StageDef("bid", "标包/采购方式", "purchase_bid"),
            new StageDef("contract", "合同", "purchase_contract"),
            new StageDef("acceptance", "验收", "purchase_acceptance"),
            new StageDef("pre_ledger", "预台账", "purchase_pre_device"),
            new StageDef("entry", "入库", "device_entry")
    );

    private final JdbcTemplate jdbc;
    private final PurchaseBizChainService bizChainService;
    private final PurchasePlanTimelineSupport planTimelineSupport;
    private final PurchaseUnitSlotService unitSlotService;

    public Map<String, Object> resolve(String docType, UUID docId) {
        if (docType == null || docType.isBlank() || docId == null) {
            throw new BizException(400, "请指定单据类型与单据");
        }
        String type = docType.trim();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("doc_type", type);
        out.put("doc_id", docId);
        UUID chainId = null;
        String chainNo = null;
        String highlightNodeId = "doc:" + type + ":" + docId;
        switch (type) {
            case "purchase_plan", "plan" -> {
                var rows = queryOne("SELECT id, plan_code, business_chain_no FROM purchase_plan WHERE id = ?::uuid",
                        "purchase_plan", docId);
                if (rows.isEmpty()) throw new BizException(404, "申请单不存在");
                chainNo = blank(rows.get(0).get("business_chain_no"));
                out.put("doc_no", rows.get(0).get("plan_code"));
            }
            case "purchase_package", "package" -> {
                var rows = queryOne("SELECT id, package_no, chain_id, chain_no FROM purchase_package WHERE id = ?::uuid",
                        "purchase_package", docId);
                if (rows.isEmpty()) throw new BizException(404, "组包单不存在");
                chainId = uuid(rows.get(0).get("chain_id"));
                chainNo = blank(rows.get(0).get("chain_no"));
                out.put("doc_no", rows.get(0).get("package_no"));
            }
            case "purchase_bid", "bid" -> {
                var rows = queryOne("SELECT id, bid_no, chain_id, chain_no FROM purchase_bid WHERE id = ?::uuid",
                        "purchase_bid", docId);
                if (rows.isEmpty()) throw new BizException(404, "标包不存在");
                chainId = uuid(rows.get(0).get("chain_id"));
                chainNo = blank(rows.get(0).get("chain_no"));
                out.put("doc_no", rows.get(0).get("bid_no"));
            }
            case "purchase_contract", "contract" -> {
                var rows = queryOne("SELECT id, contract_code, business_chain_no FROM purchase_contract WHERE id = ?::uuid",
                        "purchase_contract", docId);
                if (rows.isEmpty()) throw new BizException(404, "合同不存在");
                chainNo = blank(rows.get(0).get("business_chain_no"));
                out.put("doc_no", rows.get(0).get("contract_code"));
            }
            case "purchase_acceptance", "acceptance" -> {
                var rows = queryOne("SELECT id, acceptance_no, business_chain_no FROM purchase_acceptance WHERE id = ?::uuid",
                        "purchase_acceptance", docId);
                if (rows.isEmpty()) throw new BizException(404, "验收单不存在");
                chainNo = blank(rows.get(0).get("business_chain_no"));
                out.put("doc_no", rows.get(0).get("acceptance_no"));
            }
            case "purchase_pre_device", "pre_device" -> {
                // 表字段为 chain_no（非 business_chain_no）；与脊查询一致
                var rows = queryOne("SELECT id, pre_no, chain_no FROM purchase_pre_device WHERE id = ?::uuid",
                        "purchase_pre_device", docId);
                if (rows.isEmpty()) throw new BizException(404, "预台账不存在");
                chainNo = blank(rows.get(0).get("chain_no"));
                out.put("doc_no", rows.get(0).get("pre_no"));
            }
            case "medical_device", "device" -> {
                var links = jdbc.queryForList("""
                        SELECT chain_id FROM device_lifecycle_link
                        WHERE device_id = ?::uuid AND chain_id IS NOT NULL
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_lifecycle_link", null) + """
                        ORDER BY created_at DESC NULLS LAST LIMIT 1
                        """, docId);
                if (!links.isEmpty()) chainId = uuid(links.get(0).get("chain_id"));
                highlightNodeId = "device:" + docId;
                out.put("doc_no", null);
            }
            case "purchase_plan_item", "plan_item" -> {
                var rows = jdbc.queryForList("""
                        SELECT i.id, i.plan_id, p.business_chain_no, i.device_name
                        FROM purchase_plan_item i
                        JOIN purchase_plan p ON p.id = i.plan_id
                        WHERE i.id = ?::uuid
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"), docId);
                if (rows.isEmpty()) throw new BizException(404, "申请明细不存在");
                chainNo = blank(rows.get(0).get("business_chain_no"));
                highlightNodeId = "doc_item:purchase_plan_item:" + docId;
                out.put("doc_no", rows.get(0).get("device_name"));
            }
            case "purchase_package_item", "package_item" -> {
                var rows = jdbc.queryForList("""
                        SELECT i.id, i.package_id, pk.chain_id, pk.chain_no, i.device_name
                        FROM purchase_package_item i
                        JOIN purchase_package pk ON pk.id = i.package_id
                        WHERE i.id = ?::uuid
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", "i")
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", "pk"), docId);
                if (rows.isEmpty()) throw new BizException(404, "组包明细不存在");
                chainId = uuid(rows.get(0).get("chain_id"));
                chainNo = blank(rows.get(0).get("chain_no"));
                highlightNodeId = "doc_item:purchase_package_item:" + docId;
                out.put("doc_no", rows.get(0).get("device_name"));
            }
            case "purchase_contract_item", "contract_item" -> {
                var rows = jdbc.queryForList("""
                        SELECT i.id, i.contract_id, c.business_chain_no, i.device_name
                        FROM purchase_contract_item i
                        JOIN purchase_contract c ON c.id = i.contract_id
                        WHERE i.id = ?::uuid
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", "i")
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c"), docId);
                if (rows.isEmpty()) throw new BizException(404, "合同明细不存在");
                chainNo = blank(rows.get(0).get("business_chain_no"));
                highlightNodeId = "doc_item:purchase_contract_item:" + docId;
                out.put("doc_no", rows.get(0).get("device_name"));
            }
            case "purchase_acceptance_device", "acceptance_device" -> {
                var rows = jdbc.queryForList("""
                        SELECT d.id, d.acceptance_id, a.business_chain_no, d.device_name
                        FROM purchase_acceptance_device d
                        JOIN purchase_acceptance a ON a.id = d.acceptance_id
                        WHERE d.id = ?::uuid
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", "d")
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a"), docId);
                if (rows.isEmpty()) throw new BizException(404, "验收明细不存在");
                chainNo = blank(rows.get(0).get("business_chain_no"));
                highlightNodeId = "doc_item:purchase_acceptance_device:" + docId;
                out.put("doc_no", rows.get(0).get("device_name"));
            }
            default -> throw new BizException(400, "暂不支持从该单据打开历程");
        }
        if (chainId == null && chainNo != null) {
            chainId = findChainIdByNo(chainNo);
        }
        out.put("chain_id", chainId);
        out.put("chain_no", chainNo);
        out.put("highlight_node_id", highlightNodeId);
        out.put("has_chain", chainId != null);
        return out;
    }

    /** 历程链：接续脊 + Attempt + 当前阶段 + 缺口。默认完整图，兼容旧调用。 */
    public Map<String, Object> chainView(UUID chainId, String highlightNodeId) {
        return chainView(chainId, highlightNodeId, "full");
    }

    /** PUR-HIST-PERF-01：skeleton 不含明细/事件/参与方。 */
    public Map<String, Object> chainView(UUID chainId, String highlightNodeId, String detail) {
        if (chainId == null) throw new BizException(400, "请指定采购过程");
        boolean skeleton = PurchaseHistoryMatrixRules.skeletonDetail(detail);
        Map<String, Object> dag = bizChainService.dag(chainId);
        Map<String, Object> chain = castMap(dag.get("chain"));
        String chainNo = blank(chain.get("chain_no"));

        List<Map<String, Object>> nodes = new ArrayList<>();
        List<Map<String, Object>> edges = new ArrayList<>();
        addChainAttemptGraph(nodes, edges, dag);

        List<Map<String, Object>> spine = new ArrayList<>();
        String currentStage = "none";
        String prevPresentId = null;
        for (StageDef stage : SPINE) {
            List<Map<String, Object>> docs = loadStageDocs(stage, chainId, chainNo);
            Map<String, Object> slot = new LinkedHashMap<>();
            slot.put("stage", stage.code());
            slot.put("stage_label", stage.label());
            slot.put("present", !docs.isEmpty());
            slot.put("docs", docs);
            for (Map<String, Object> doc : docs) {
                String nid = String.valueOf(doc.get("node_id"));
                nodes.add(docNode(doc));
                edges.add(edge("chain:" + chainId, nid, "belongs_chain"));
                if (prevPresentId != null) {
                    edges.add(edge(prevPresentId, nid, "next_stage"));
                }
                prevPresentId = nid;
                currentStage = stage.code();
            }
            spine.add(slot);
        }

        attachDevices(nodes, edges, chainId);
        attachSlots(nodes, edges, chainId);
        if (!skeleton) {
            attachItems(nodes, edges, chainId, chainNo);
            attachApplyEventsAndParties(nodes, edges, chainId, chainNo);
        }

        List<Map<String, Object>> gaps = computeGaps(spine);
        Map<String, Object> analysis = analyzeGraph(nodes, edges);
        List<Map<String, Object>> swimlanes = buildSwimlanes(List.of(chainViewMeta(chainId, chain, spine, nodes)));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("view", "chain");
        out.put("chain", chain);
        out.put("attempts", dag.get("attempts"));
        out.put("spine", spine);
        out.put("current_stage", currentStage);
        out.put("current_stage_label", stageLabel(currentStage));
        out.put("highlight_node_id", highlightNodeId);
        out.put("gaps", gaps);
        out.put("nodes", nodes);
        out.put("edges", edges);
        out.put("analysis", analysis);
        out.put("swimlanes", swimlanes);
        out.put("child_chains", dag.get("child_chains"));
        out.put("device_link_count", dag.get("device_link_count"));
        out.put("has_interrupt", dag.get("has_interrupt"));
        out.put("slots", listSlots(chainId));
        out.put("detail", skeleton ? "skeleton" : "full");
        return out;
    }

    /** 检索只定位：命中台份或采购过程，不组装全图。 */
    public Map<String, Object> locateKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            throw new BizException(400, "请输入采购过程编号、台份编号、序列号或资产编码");
        }
        String kw = keyword.trim();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("keyword", kw);
        try {
            Map<String, Object> hit = unitSlotService.resolve(kw);
            @SuppressWarnings("unchecked")
            Map<String, Object> slot = hit.get("slot") instanceof Map<?, ?> m
                    ? (Map<String, Object>) m : Map.of();
            out.put("hit_type", "slot");
            out.put("chain_id", hit.get("chain_id"));
            out.put("chain_no", hit.get("chain_no"));
            out.put("slot", slot);
            out.put("matches", hit.get("matches"));
            boolean needChoose = Boolean.TRUE.equals(hit.get("need_choose"));
            out.put("need_choose", needChoose);
            if (!needChoose && PurchaseHistoryMatrixRules.autoExpandSlot(kw, slot)) {
                out.put("auto_expand_slot_id", slot.get("id"));
            }
            return out;
        } catch (BizException ignored) {
            // 未命中台份时再按采购过程编号、申请单号定位
        }
        var chains = jdbc.queryForList("""
                SELECT id, chain_no, title, plan_id, status
                FROM purchase_biz_chain
                WHERE (chain_no = ? OR chain_no ILIKE ? OR title ILIKE ?)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_biz_chain", null) + """
                ORDER BY CASE WHEN chain_no = ? THEN 0 ELSE 1 END, created_at DESC NULLS LAST
                LIMIT 5
                """, kw, "%" + kw + "%", "%" + kw + "%", kw);
        if (chains.isEmpty()) {
            chains = jdbc.queryForList("""
                    SELECT c.id, c.chain_no, c.title, c.plan_id, c.status
                    FROM purchase_biz_chain c
                    JOIN purchase_plan p ON p.id = c.plan_id
                    WHERE (p.plan_code = ? OR p.business_chain_no = ? OR p.plan_code ILIKE ?)
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_biz_chain", "c") + """
                    ORDER BY CASE WHEN p.plan_code = ? THEN 0 ELSE 1 END, c.created_at DESC NULLS LAST
                    LIMIT 5
                    """, kw, kw, "%" + kw + "%", kw);
        }
        if (chains.isEmpty()) throw new BizException(404, "未找到采购过程或台份");
        Map<String, Object> chain = chains.get(0);
        out.put("hit_type", "chain");
        out.put("chain_id", chain.get("id"));
        out.put("chain_no", chain.get("chain_no"));
        out.put("chain", chain);
        out.put("matches", chains);
        return out;
    }

    /** 台份矩阵：行=台份，列=阶段。 */
    public Map<String, Object> slotMatrix(UUID chainId) {
        if (chainId == null) throw new BizException(400, "请指定采购过程");
        Map<String, Object> chain = bizChainService.get(chainId);
        String chainNo = blank(chain.get("chain_no"));
        List<Map<String, Object>> slots = listSlots(chainId);
        Map<String, List<Map<String, Object>>> docsByStage = new LinkedHashMap<>();
        List<Map<String, Object>> columns = new ArrayList<>();
        for (StageDef stage : SPINE) {
            List<Map<String, Object>> docs = loadStageDocs(stage, chainId, chainNo);
            docsByStage.put(stage.code(), docs);
            Map<String, Object> col = new LinkedHashMap<>();
            col.put("stage", stage.code());
            col.put("stage_label", stage.label());
            columns.add(col);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        int limit = Math.min(slots.size(), 100);
        for (int i = 0; i < limit; i++) {
            Map<String, Object> slot = slots.get(i);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("slot_id", slot.get("id"));
            row.put("slot_no", slot.get("slot_no"));
            row.put("unit_seq", slot.get("unit_seq"));
            row.put("intended_name", slot.get("intended_name"));
            row.put("status", slot.get("status"));
            row.put("status_label", slot.get("status_label"));
            Map<String, Object> cells = new LinkedHashMap<>();
            for (StageDef stage : SPINE) {
                cells.put(stage.code(), PurchaseHistoryMatrixRules.stageCell(
                        stage.code(), slot, docsByStage.get(stage.code())));
            }
            row.put("cells", cells);
            rows.add(row);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("chain_id", chainId);
        out.put("chain_no", chainNo);
        out.put("columns", columns);
        out.put("rows", rows);
        out.put("truncated", slots.size() > limit);
        out.put("slot_count", slots.size());
        return out;
    }

    /** 点台展开：该台绑定与各阶段落点。 */
    public Map<String, Object> slotExpand(UUID slotId) {
        if (slotId == null) throw new BizException(400, "请指定台份");
        Map<String, Object> slot = unitSlotService.get(slotId);
        UUID chainId = uuid(slot.get("chain_id"));
        Map<String, Object> matrix = slotMatrix(chainId);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) matrix.getOrDefault("rows", List.of());
        Map<String, Object> hit = rows.stream()
                .filter(r -> slotId.equals(uuid(r.get("slot_id"))))
                .findFirst()
                .orElse(Map.of());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("slot", slot);
        out.put("chain_id", chainId);
        out.put("chain_no", slot.get("chain_no"));
        out.put("cells", hit.get("cells"));
        out.put("columns", matrix.get("columns"));
        if (slot.get("origin_slot_id") != null) {
            try {
                out.put("origin_slot", unitSlotService.get(uuid(slot.get("origin_slot_id"))));
            } catch (BizException ignored) {
                // 来源台份已删则跳过
            }
        }
        if (slot.get("superseded_by_slot_id") != null) {
            try {
                out.put("superseded_by_slot", unitSlotService.get(uuid(slot.get("superseded_by_slot_id"))));
            } catch (BizException ignored) {
                // 取代台份已删则跳过
            }
        }
        return out;
    }

    private List<Map<String, Object>> listSlots(UUID chainId) {
        try {
            var rows = jdbc.queryForList("""
                    SELECT * FROM purchase_unit_slot
                    WHERE chain_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_unit_slot", null) + """
                    ORDER BY unit_seq
                    """, chainId);
            for (Map<String, Object> row : rows) {
                row.put("status_label", PurchaseUnitSlotRules.statusLabel(
                        row.get("status") == null ? null : String.valueOf(row.get("status"))));
            }
            return rows;
        } catch (Exception e) {
            return List.of();
        }
    }

    private void attachSlots(List<Map<String, Object>> nodes, List<Map<String, Object>> edges, UUID chainId) {
        for (Map<String, Object> slot : listSlots(chainId)) {
            UUID id = uuid(slot.get("id"));
            if (id == null) continue;
            String nid = "slot:" + id;
            Map<String, Object> n = new LinkedHashMap<>();
            n.put("id", nid);
            n.put("node_id", nid);
            n.put("node_type", "slot");
            n.put("slot_id", id);
            n.put("slot_no", slot.get("slot_no"));
            n.put("label", Objects.toString(slot.get("slot_no"), "") + " "
                    + Objects.toString(slot.get("status_label"), ""));
            nodes.add(n);
            edges.add(edge("chain:" + chainId, nid, "unit_slot"));
            UUID deviceId = uuid(slot.get("device_id"));
            if (deviceId != null) {
                edges.add(edge(nid, "device:" + deviceId, "slot_device"));
            }
        }
    }

    /**
     * PUR-HIST-NET-01 §6：点击任意对象 → 展开全部关联接续链 + 平面泳道。
     * nodeId 支持复合键：doc:table:uuid / doc_item:table:uuid / split_line:purchase_pre_device:uuid /
     * device:uuid / chain:uuid / attempt:uuid
     */
    public Map<String, Object> focusView(String nodeType, String nodeId) {
        ParsedNode anchor = parseNode(nodeType, nodeId);
        Set<UUID> chainIds = new LinkedHashSet<>();
        String highlight = anchor.compositeId();

        if ("chain".equals(anchor.nodeType()) && anchor.id() != null) {
            chainIds.add(anchor.id());
        } else if ("attempt".equals(anchor.nodeType()) && anchor.id() != null) {
            UUID cid = findChainIdByAttempt(anchor.id());
            if (cid != null) chainIds.add(cid);
            highlight = "attempt:" + anchor.id();
        } else if ("device".equals(anchor.nodeType()) && anchor.id() != null) {
            chainIds.addAll(findChainsByDevice(anchor.id()));
            highlight = "device:" + anchor.id();
        } else if ("event".equals(anchor.nodeType()) && anchor.table() != null) {
            // event:purchase_plan:{ref} → 挂申请单链
            UUID planId = resolveEventPlanId(anchor);
            if (planId != null) {
                Map<String, Object> r = resolve("purchase_plan", planId);
                UUID cid = uuid(r.get("chain_id"));
                if (cid != null) chainIds.add(cid);
            }
            highlight = anchor.compositeId();
        } else if (anchor.nodeType() != null && anchor.nodeType().startsWith("party_")) {
            chainIds.addAll(findChainsByParty(anchor));
            highlight = anchor.compositeId();
        } else if (anchor.table() != null && anchor.id() != null) {
            Map<String, Object> r = resolve(anchor.table(), anchor.id());
            UUID cid = uuid(r.get("chain_id"));
            if (cid != null) chainIds.add(cid);
            if (r.get("highlight_node_id") != null) highlight = String.valueOf(r.get("highlight_node_id"));
            // 设备可达的其它链
            if ("purchase_pre_device".equals(anchor.table()) || "medical_device".equals(anchor.table())) {
                UUID deviceId = "medical_device".equals(anchor.table()) ? anchor.id() : findDeviceFromPre(anchor.id());
                if (deviceId != null) chainIds.addAll(findChainsByDevice(deviceId));
            }
            chainIds.addAll(findChainsViaDocItemDevice(anchor.table(), anchor.id()));
        } else {
            throw new BizException(400, "无法解析聚焦节点");
        }

        if (chainIds.isEmpty()) {
            Map<String, Object> empty = emptyNetwork("该对象尚未关联采购过程");
            empty.put("view", "focus");
            empty.put("focus", Map.of("node_id", highlight, "node_type", anchor.nodeType()));
            empty.put("related_chains", List.of());
            empty.put("swimlanes", List.of());
            return empty;
        }

        List<Map<String, Object>> nodes = new ArrayList<>();
        List<Map<String, Object>> edges = new ArrayList<>();
        List<Map<String, Object>> related = new ArrayList<>();
        List<Map<String, Object>> laneMetas = new ArrayList<>();
        Set<String> seenNode = new HashSet<>();
        Set<String> seenEdge = new HashSet<>();

        for (UUID cid : chainIds) {
            Map<String, Object> cv = chainView(cid, highlight);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> ns = (List<Map<String, Object>>) cv.getOrDefault("nodes", List.of());
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> es = (List<Map<String, Object>>) cv.getOrDefault("edges", List.of());
            for (Map<String, Object> n : ns) {
                String id = String.valueOf(n.get("id"));
                if (seenNode.add(id)) nodes.add(n);
            }
            for (Map<String, Object> e : es) {
                String key = e.get("from") + ">" + e.get("to") + ">" + e.get("type");
                if (seenEdge.add(key)) edges.add(e);
            }
            Map<String, Object> chain = castMap(cv.get("chain"));
            Map<String, Object> rc = new LinkedHashMap<>();
            rc.put("chain_id", cid);
            rc.put("chain_no", chain.get("chain_no"));
            rc.put("title", chain.get("title"));
            rc.put("current_stage", cv.get("current_stage"));
            rc.put("current_stage_label", cv.get("current_stage_label"));
            related.add(rc);
            laneMetas.add(chainViewMeta(cid, chain,
                    castList(cv.get("spine")), ns));
        }

        // 锚点为预台账时标记 split_line
        if ("purchase_pre_device".equals(anchor.table()) && anchor.id() != null) {
            String sid = "split_line:purchase_pre_device:" + anchor.id();
            if (seenNode.add(sid)) {
                Map<String, Object> n = new LinkedHashMap<>();
                n.put("id", sid);
                n.put("node_type", "split_line");
                n.put("label", "预台账拆分行");
                n.put("doc_type", "purchase_pre_device");
                n.put("doc_id", anchor.id());
                n.put("stage", "pre_ledger");
                nodes.add(n);
            }
            highlight = sid;
            // 挂到设备/链
            for (Map<String, Object> n : nodes) {
                if ("device".equals(n.get("node_type"))) {
                    edges.add(edge(sid, String.valueOf(n.get("id")), "convert"));
                    break;
                }
            }
        }

        Map<String, Object> focus = new LinkedHashMap<>();
        focus.put("node_id", highlight);
        focus.put("node_type", anchor.nodeType());
        focus.put("table", anchor.table());
        focus.put("id", anchor.id());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("view", "focus");
        out.put("focus", focus);
        out.put("highlight_node_id", highlight);
        out.put("related_chains", related);
        out.put("nodes", nodes);
        out.put("edges", edges);
        out.put("analysis", analyzeGraph(nodes, edges));
        out.put("swimlanes", buildSwimlanes(laneMetas));
        out.put("path_hint", bfsPath(nodes, edges, highlight,
                related.isEmpty() ? null : "chain:" + related.get(0).get("chain_id")));
        return out;
    }

    /** 历程网：按 chain / device / doc 锚点扩展邻域 */
    public Map<String, Object> networkView(UUID chainId, UUID deviceId, String docType, UUID docId,
                                         String projection) {
        return networkView(chainId, deviceId, docType, docId, projection, "full");
    }

    public Map<String, Object> networkView(UUID chainId, UUID deviceId, String docType, UUID docId,
                                         String projection, String detail) {
        UUID resolvedChain = chainId;
        String highlight = null;
        if (resolvedChain == null && (docType != null && docId != null)) {
            Map<String, Object> r = resolve(docType, docId);
            resolvedChain = uuid(r.get("chain_id"));
            highlight = blank(r.get("highlight_node_id"));
            if (resolvedChain == null && deviceId == null) {
                return emptyNetwork("尚未关联采购过程，无法打开历程网");
            }
        }
        if (resolvedChain == null && deviceId != null) {
            Map<String, Object> r = resolve("device", deviceId);
            resolvedChain = uuid(r.get("chain_id"));
            highlight = "device:" + deviceId;
        }
        if (resolvedChain == null) {
            throw new BizException(400, "请填写采购过程编号或设备");
        }

        Map<String, Object> chainPart = chainView(resolvedChain, highlight, detail);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = new ArrayList<>((List<Map<String, Object>>) chainPart.get("nodes"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> edges = new ArrayList<>((List<Map<String, Object>>) chainPart.get("edges"));

        // 扩展：同设备其它链
        if (deviceId != null) {
            expandDeviceChains(nodes, edges, deviceId, resolvedChain);
        }

        String proj = projection == null || projection.isBlank() ? "chain" : projection.trim();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("view", "network");
        out.put("projection", proj);
        out.put("anchor_chain_id", resolvedChain);
        out.put("highlight_node_id", highlight);
        out.put("nodes", nodes);
        out.put("edges", edges);
        out.put("gaps", chainPart.get("gaps"));
        out.put("analysis", analyzeGraph(nodes, edges));
        out.put("path_hint", bfsPath(nodes, edges, highlight, "chain:" + resolvedChain));
        out.put("spine", chainPart.get("spine"));
        out.put("current_stage", chainPart.get("current_stage"));
        out.put("current_stage_label", chainPart.get("current_stage_label"));
        out.put("chain", chainPart.get("chain"));
        out.put("swimlanes", chainPart.get("swimlanes"));
        out.put("detail", chainPart.get("detail"));
        return out;
    }

    /**
     * PUR-HIST-NET-01 §7 / H4：申请域事件 + 参与方投影（与 PUR-APPLY-TIMELINE 同源；字段 diff 不入图）。
     */
    private void attachApplyEventsAndParties(List<Map<String, Object>> nodes, List<Map<String, Object>> edges,
                                             UUID chainId, String chainNo) {
        if (chainNo == null || chainNo.isBlank()) return;
        List<Map<String, Object>> plans = jdbc.queryForList("""
                SELECT id, plan_code, applicant_name, created_by, created_by_name,
                       accepted_by, accepted_by_name, approved_by, approved_by_name,
                       rejected_by, rejected_by_name, confirmed_by, confirmed_by_name,
                       voided_by, voided_by_name, reference_manufacturer,
                       created_at, accepted_at, approved_at, rejected_at, confirmed_at, voided_at,
                       suspended_at, suspended_by_name, submit_status, accept_status,
                       approval_status, purchase_phase, suspend_status, void_status,
                       reject_reason, suspend_reason, accept_channel, suspend_channel,
                       confirm_channel, void_channel
                FROM purchase_plan
                WHERE business_chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null) + """
                ORDER BY created_at NULLS LAST LIMIT 20
                """, chainNo);
        for (Map<String, Object> plan : plans) {
            UUID planId = uuid(plan.get("id"));
            if (planId == null) continue;
            String docNodeId = "doc:purchase_plan:" + planId;
            // 人员角色
            addPersonParty(nodes, edges, plan.get("created_by"), plan.get("created_by_name"),
                    docNodeId, "acted_by", "制单人");
            addPersonParty(nodes, edges, null, plan.get("applicant_name"),
                    docNodeId, "applied_by", "申请人");
            addPersonParty(nodes, edges, plan.get("accepted_by"), plan.get("accepted_by_name"),
                    docNodeId, "acted_by", "受理人");
            addPersonParty(nodes, edges, plan.get("approved_by"), plan.get("approved_by_name"),
                    docNodeId, "audited_by", "终审人");
            addPersonParty(nodes, edges, plan.get("rejected_by"), plan.get("rejected_by_name"),
                    docNodeId, "acted_by", "驳回人");
            addPersonParty(nodes, edges, plan.get("confirmed_by"), plan.get("confirmed_by_name"),
                    docNodeId, "acted_by", "确认人");
            addPersonParty(nodes, edges, plan.get("voided_by"), plan.get("voided_by_name"),
                    docNodeId, "acted_by", "作废人");

            // 参考厂家（无 FK 时用名称投影锚点）
            String refMfr = blank(plan.get("reference_manufacturer"));
            if (refMfr != null) {
                String mid = "party_manufacturer:name:" + refMfr.hashCode();
                ensurePartyNode(nodes, mid, "party_manufacturer", refMfr, null, "参考厂家");
                edges.add(edge(docNodeId, mid, "manufactured_by"));
            }

            Map<String, Object> timeline = planTimelineSupport.build(planId, plan);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> evs = (List<Map<String, Object>>) timeline.getOrDefault("events", List.of());
            int lim = 0;
            for (Map<String, Object> ev : evs) {
                if (lim++ >= 60) break;
                String eid = "event:purchase_plan:" + Objects.toString(ev.get("id"), UUID.randomUUID().toString());
                if (nodes.stream().anyMatch(n -> eid.equals(n.get("id")))) continue;
                Map<String, Object> n = new LinkedHashMap<>();
                n.put("id", eid);
                n.put("node_type", "event");
                n.put("label", Objects.toString(ev.get("event_type_label"),
                        Objects.toString(ev.get("event_type"), "")));
                n.put("event_type", ev.get("event_type"));
                n.put("doc_type", "purchase_plan");
                n.put("doc_id", planId);
                n.put("stage", "apply");
                n.put("occurred_at", ev.get("occurred_at"));
                n.put("operator_name", ev.get("operator_name"));
                n.put("synthesized", ev.get("synthesized"));
                n.put("ref_type", ev.get("ref_type"));
                n.put("ref_id", ev.get("ref_id"));
                n.put("collapsed_default", true);
                nodes.add(n);
                edges.add(edge(eid, docNodeId, "occurs_on"));
                String opName = blank(ev.get("operator_name"));
                if (opName != null) {
                    String pid = addPersonParty(nodes, edges, null, opName, eid, "acted_by", "操作人");
                    if (pid != null) {
                        // already edged
                    }
                }
            }
        }

        // 申请明细上的招标/议价供应商（挂在申请对象可达范围）
        attachPlanItemSuppliers(nodes, edges, chainNo);
    }

    private void attachPlanItemSuppliers(List<Map<String, Object>> nodes, List<Map<String, Object>> edges,
                                         String chainNo) {
        try {
            var bids = jdbc.queryForList("""
                    SELECT s.id, s.supplier_id, s.supplier_name, s.is_winner, i.id AS item_id
                    FROM purchase_plan_item_bid_supplier s
                    JOIN purchase_plan_item i ON i.id = s.plan_item_id
                    JOIN purchase_plan p ON p.id = i.plan_id
                    WHERE p.business_chain_no = ?
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item_bid_supplier", "s")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p") + """
                    ORDER BY s.sort_order NULLS LAST LIMIT 40
                    """, chainNo);
            for (Map<String, Object> r : bids) {
                String sid = partySupplierId(r.get("supplier_id"), r.get("supplier_name"));
                if (sid == null) continue;
                ensurePartyNode(nodes, sid, "party_supplier",
                        Objects.toString(r.get("supplier_name"), "供应商"),
                        uuid(r.get("supplier_id")),
                        Boolean.TRUE.equals(r.get("is_winner")) ? "中标供应商" : "投标供应商");
                UUID itemId = uuid(r.get("item_id"));
                if (itemId != null) {
                    String edgeType = Boolean.TRUE.equals(r.get("is_winner")) ? "awarded_to" : "supplied_by";
                    edges.add(edge("doc_item:purchase_plan_item:" + itemId, sid, edgeType));
                }
            }
        } catch (Exception ignored) {
            // table may miss soft-delete cols in some tenants
        }
        try {
            var bargains = jdbc.queryForList("""
                    SELECT s.id, s.supplier_name, i.id AS item_id
                    FROM purchase_plan_item_bargain_supplier s
                    JOIN purchase_plan_item i ON i.id = s.plan_item_id
                    JOIN purchase_plan p ON p.id = i.plan_id
                    WHERE p.business_chain_no = ?
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item_bargain_supplier", "s")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p") + """
                    LIMIT 40
                    """, chainNo);
            for (Map<String, Object> r : bargains) {
                String sid = partySupplierId(null, r.get("supplier_name"));
                if (sid == null) continue;
                ensurePartyNode(nodes, sid, "party_supplier",
                        Objects.toString(r.get("supplier_name"), "议价供应商"),
                        null, "议价供应商");
                UUID itemId = uuid(r.get("item_id"));
                if (itemId != null) {
                    edges.add(edge("doc_item:purchase_plan_item:" + itemId, sid, "supplied_by"));
                }
            }
        } catch (Exception ignored) {
            // optional table
        }
    }

    private String addPersonParty(List<Map<String, Object>> nodes, List<Map<String, Object>> edges,
                                  Object personIdObj, Object personNameObj,
                                  String fromNodeId, String edgeType, String roleLabel) {
        String name = blank(personNameObj);
        UUID pid = uuid(personIdObj);
        if (name == null && pid == null) return null;
        String nid = pid != null ? "party_person:" + pid : "party_person:name:" + name.hashCode();
        ensurePartyNode(nodes, nid, "party_person", name != null ? name : String.valueOf(pid), pid, roleLabel);
        if (fromNodeId != null) {
            edges.add(edge(fromNodeId, nid, edgeType));
        }
        return nid;
    }

    private void ensurePartyNode(List<Map<String, Object>> nodes, String nid, String nodeType,
                                 String label, UUID refId, String roleLabel) {
        if (nodes.stream().anyMatch(n -> nid.equals(n.get("id")))) {
            // 合并角色标签
            for (Map<String, Object> n : nodes) {
                if (!nid.equals(n.get("id"))) continue;
                String roles = Objects.toString(n.get("roles"), "");
                if (roleLabel != null && !roles.contains(roleLabel)) {
                    n.put("roles", roles.isBlank() ? roleLabel : roles + "," + roleLabel);
                    n.put("label", label + "（" + n.get("roles") + "）");
                }
                return;
            }
            return;
        }
        Map<String, Object> n = new LinkedHashMap<>();
        n.put("id", nid);
        n.put("node_type", nodeType);
        n.put("label", roleLabel != null ? label + "（" + roleLabel + "）" : label);
        n.put("party_name", label);
        n.put("roles", roleLabel);
        n.put("ref_id", refId);
        n.put("collapsed_default", true);
        nodes.add(n);
    }

    private static String partySupplierId(Object supplierId, Object supplierName) {
        UUID id = uuid(supplierId);
        if (id != null) return "party_supplier:" + id;
        String name = blank(supplierName);
        if (name == null) return null;
        return "party_supplier:name:" + name.hashCode();
    }

    private void attachItems(List<Map<String, Object>> nodes, List<Map<String, Object>> edges,
                             UUID chainId, String chainNo) {
        if (chainNo == null) return;
        // 申请明细
        // purchase_plan_item 无 sort_order，按 priority + created_at
        var planItems = jdbc.queryForList("""
                SELECT i.id, i.device_name, i.quantity, p.id AS doc_id, p.plan_code
                FROM purchase_plan_item i
                JOIN purchase_plan p ON p.id = i.plan_id
                WHERE p.business_chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p") + """
                ORDER BY i.priority NULLS LAST, i.created_at NULLS LAST LIMIT 80
                """, chainNo);
        for (Map<String, Object> r : planItems) {
            addItemNode(nodes, edges, r, "purchase_plan_item", "purchase_plan", "apply", chainId);
        }
        // 组包明细
        var pkgItems = jdbc.queryForList("""
                SELECT i.id, i.device_name, i.quantity, pk.id AS doc_id, pk.package_no AS plan_code
                FROM purchase_package_item i
                JOIN purchase_package pk ON pk.id = i.package_id
                WHERE pk.chain_id = ?::uuid OR pk.chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", "pk") + """
                ORDER BY i.sort_order NULLS LAST LIMIT 80
                """, chainId, chainNo);
        for (Map<String, Object> r : pkgItems) {
            addItemNode(nodes, edges, r, "purchase_package_item", "purchase_package", "package", chainId);
        }
        // 合同明细
        var ctItems = jdbc.queryForList("""
                SELECT i.id, i.device_name, i.quantity, c.id AS doc_id, c.contract_code AS plan_code
                FROM purchase_contract_item i
                JOIN purchase_contract c ON c.id = i.contract_id
                WHERE c.business_chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c") + """
                ORDER BY i.sort_order NULLS LAST LIMIT 80
                """, chainNo);
        for (Map<String, Object> r : ctItems) {
            addItemNode(nodes, edges, r, "purchase_contract_item", "purchase_contract", "contract", chainId);
        }
        // 验收明细
        var accItems = jdbc.queryForList("""
                SELECT d.id, d.device_name, d.quantity, a.id AS doc_id, a.acceptance_no AS plan_code
                FROM purchase_acceptance_device d
                JOIN purchase_acceptance a ON a.id = d.acceptance_id
                WHERE a.business_chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", "d")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a") + """
                ORDER BY d.created_at NULLS LAST LIMIT 80
                """, chainNo);
        for (Map<String, Object> r : accItems) {
            addItemNode(nodes, edges, r, "purchase_acceptance_device", "purchase_acceptance", "acceptance", chainId);
        }
        // 预台账行（拆分行）
        var pres = jdbc.queryForList("""
                SELECT p.id, p.pre_no, p.device_name, p.status, p.convert_status, p.device_id,
                       d.device_code, d.device_name AS ledger_name
                FROM purchase_pre_device p
                LEFT JOIN medical_device d ON d.id = p.device_id
                WHERE p.chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", "p") + """
                ORDER BY p.created_at NULLS LAST LIMIT 80
                """, chainNo);
        for (Map<String, Object> r : pres) {
            UUID id = uuid(r.get("id"));
            if (id == null) continue;
            String sid = "split_line:purchase_pre_device:" + id;
            if (nodes.stream().anyMatch(n -> sid.equals(n.get("id")))) continue;
            Map<String, Object> n = new LinkedHashMap<>();
            n.put("id", sid);
            n.put("node_type", "split_line");
            n.put("label", "预台账 " + Objects.toString(r.get("pre_no"), "") + " "
                    + Objects.toString(r.get("device_name"), ""));
            n.put("doc_type", "purchase_pre_device");
            n.put("doc_id", id);
            n.put("doc_no", r.get("pre_no"));
            n.put("stage", "pre_ledger");
            n.put("status_code", r.get("convert_status") != null ? r.get("convert_status") : r.get("status"));
            nodes.add(n);
            edges.add(edge("chain:" + chainId, sid, "belongs_chain"));
            String docNode = "doc:purchase_pre_device:" + id;
            // 若头级预台账 doc 已在脊上，用 item_ref；否则挂链
            UUID deviceId = uuid(r.get("device_id"));
            if (deviceId != null) {
                String did = "device:" + deviceId;
                if (nodes.stream().noneMatch(x -> did.equals(x.get("id")))) {
                    Map<String, Object> dn = new LinkedHashMap<>();
                    dn.put("id", did);
                    dn.put("node_type", "device");
                    dn.put("device_id", deviceId);
                    String ledgerCode = Objects.toString(r.get("device_code"), "").trim();
                    String ledgerName = Objects.toString(r.get("ledger_name"), "").trim();
                    if (ledgerName.isEmpty()) ledgerName = Objects.toString(r.get("device_name"), "").trim();
                    String ledgerLabel = (ledgerCode + " " + ledgerName).trim();
                    dn.put("label", ledgerLabel.isEmpty() ? "台账" : ledgerLabel);
                    nodes.add(dn);
                }
                edges.add(edge(sid, did, "convert"));
            }
            // silence unused
            if (docNode.isEmpty()) { /* no-op */ }
        }
    }

    private void addItemNode(List<Map<String, Object>> nodes, List<Map<String, Object>> edges,
                             Map<String, Object> r, String itemTable, String docTable,
                             String stage, UUID chainId) {
        UUID id = uuid(r.get("id"));
        UUID docId = uuid(r.get("doc_id"));
        if (id == null) return;
        String nid = "doc_item:" + itemTable + ":" + id;
        if (nodes.stream().anyMatch(n -> nid.equals(n.get("id")))) return;
        Map<String, Object> n = new LinkedHashMap<>();
        n.put("id", nid);
        n.put("node_type", "doc_item");
        n.put("label", Objects.toString(r.get("device_name"), itemTable));
        n.put("doc_type", itemTable);
        n.put("doc_id", id);
        n.put("stage", stage);
        n.put("quantity", r.get("quantity"));
        nodes.add(n);
        if (docId != null) {
            edges.add(edge("doc:" + docTable + ":" + docId, nid, "item_ref"));
        } else {
            edges.add(edge("chain:" + chainId, nid, "belongs_chain"));
        }
    }

    private List<UUID> findChainsByDevice(UUID deviceId) {
        List<UUID> ids = new ArrayList<>();
        var links = jdbc.queryForList("""
                SELECT DISTINCT chain_id FROM device_lifecycle_link
                WHERE device_id = ?::uuid AND chain_id IS NOT NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_lifecycle_link", null) + """
                LIMIT 30
                """, deviceId);
        for (Map<String, Object> l : links) {
            UUID c = uuid(l.get("chain_id"));
            if (c != null) ids.add(c);
        }
        return ids;
    }

    private UUID findDeviceFromPre(UUID preId) {
        var rows = jdbc.queryForList(
                "SELECT device_id FROM purchase_pre_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", null), preId);
        return rows.isEmpty() ? null : uuid(rows.get(0).get("device_id"));
    }

    private List<UUID> findChainsViaDocItemDevice(String table, UUID id) {
        List<UUID> out = new ArrayList<>();
        if (table == null || id == null) return out;
        try {
            var rows = jdbc.queryForList("""
                    SELECT DISTINCT l.chain_id
                    FROM purchase_doc_item_device pd
                    JOIN device_lifecycle_link l ON l.device_id = pd.device_id
                    WHERE pd.item_id = ?::uuid AND pd.item_entity_type = ?
                      AND l.chain_id IS NOT NULL
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_doc_item_device", "pd")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "device_lifecycle_link", "l") + """
                    LIMIT 20
                    """, id, table);
            for (Map<String, Object> r : rows) {
                UUID c = uuid(r.get("chain_id"));
                if (c != null) out.add(c);
            }
        } catch (Exception ignored) {
            // table may not match
        }
        return out;
    }

    private Map<String, Object> chainViewMeta(UUID chainId, Map<String, Object> chain,
                                              List<Map<String, Object>> spine,
                                              List<Map<String, Object>> nodes) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("chain_id", chainId);
        m.put("chain_no", chain.get("chain_no"));
        m.put("title", chain.get("title"));
        m.put("spine", spine);
        m.put("nodes", nodes);
        return m;
    }

    private List<Map<String, Object>> buildSwimlanes(List<Map<String, Object>> chainMetas) {
        List<Map<String, Object>> lanes = new ArrayList<>();
        for (Map<String, Object> meta : chainMetas) {
            Map<String, Object> lane = new LinkedHashMap<>();
            lane.put("lane_id", "chain:" + meta.get("chain_id"));
            lane.put("lane_label", Objects.toString(meta.get("chain_no"), "") + " "
                    + Objects.toString(meta.get("title"), ""));
            lane.put("chain_id", meta.get("chain_id"));
            lane.put("chain_no", meta.get("chain_no"));
            List<Map<String, Object>> columns = new ArrayList<>();
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> spine = (List<Map<String, Object>>) meta.getOrDefault("spine", List.of());
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> nodes = (List<Map<String, Object>>) meta.getOrDefault("nodes", List.of());
            for (StageDef stage : SPINE) {
                Map<String, Object> col = new LinkedHashMap<>();
                col.put("stage", stage.code());
                col.put("stage_label", stage.label());
                List<Map<String, Object>> cards = new ArrayList<>();
                for (Map<String, Object> slot : spine) {
                    if (!stage.code().equals(slot.get("stage"))) continue;
                    @SuppressWarnings("unchecked")
                    List<Map<String, Object>> docs = (List<Map<String, Object>>) slot.getOrDefault("docs", List.of());
                    for (Map<String, Object> d : docs) {
                        Map<String, Object> card = new LinkedHashMap<>();
                        card.put("node_id", d.get("node_id"));
                        card.put("node_type", "doc");
                        card.put("label", d.get("label"));
                        card.put("doc_no", d.get("doc_no"));
                        card.put("status_code", d.get("status_code"));
                        cards.add(card);
                    }
                }
                for (Map<String, Object> n : nodes) {
                    if (!stage.code().equals(String.valueOf(n.get("stage")))) continue;
                    String nt = String.valueOf(n.get("node_type"));
                    if (!"doc_item".equals(nt) && !"split_line".equals(nt) && !"device".equals(nt)
                            && !"event".equals(nt)) continue;
                    Map<String, Object> card = new LinkedHashMap<>();
                    card.put("node_id", n.get("id"));
                    card.put("node_type", nt);
                    card.put("label", n.get("label"));
                    card.put("doc_no", n.get("doc_no"));
                    card.put("status_code", n.get("status_code") != null ? n.get("status_code") : n.get("event_type"));
                    cards.add(card);
                }
                col.put("cards", cards);
                col.put("empty", cards.isEmpty());
                columns.add(col);
            }
            lane.put("columns", columns);
            lanes.add(lane);
        }
        return lanes;
    }

    private ParsedNode parseNode(String nodeType, String nodeId) {
        if (nodeId != null && !nodeId.isBlank() && nodeId.contains(":")) {
            String[] parts = nodeId.split(":", 3);
            if (parts.length == 2 && "device".equals(parts[0])) {
                return new ParsedNode("device", null, uuid(parts[1]), nodeId);
            }
            if (parts.length == 2 && "chain".equals(parts[0])) {
                return new ParsedNode("chain", null, uuid(parts[1]), nodeId);
            }
            if (parts.length == 2 && "attempt".equals(parts[0])) {
                return new ParsedNode("attempt", null, uuid(parts[1]), nodeId);
            }
            if (parts.length >= 2 && parts[0].startsWith("party_")) {
                UUID id = parts.length == 2 ? uuid(parts[1]) : uuid(parts[parts.length - 1]);
                return new ParsedNode(parts[0], null, id, nodeId);
            }
            if (parts.length == 3 && "event".equals(parts[0])) {
                return new ParsedNode("event", parts[1], uuid(parts[2]), nodeId);
            }
            if (parts.length == 3) {
                String kind = parts[0]; // doc | doc_item | split_line
                String table = parts[1];
                UUID id = uuid(parts[2]);
                String nt = "split_line".equals(kind) ? "split_line"
                        : "doc_item".equals(kind) ? "doc_item"
                        : "event".equals(kind) ? "event" : "doc";
                return new ParsedNode(nt, table, id, nodeId);
            }
        }
        if (nodeType != null && !nodeType.isBlank() && nodeId != null && !nodeId.isBlank()) {
            // 若 nodeId 已是复合键，优先按复合键解析（避免 attempt:uuid + nodeType=attempt 误走 doc）
            if (nodeId.contains(":")) {
                return parseNode(null, nodeId);
            }
            UUID id = uuid(nodeId);
            String nt = nodeType.trim();
            if ("device".equals(nt) || "medical_device".equals(nt)) {
                return new ParsedNode("device", "medical_device", id, "device:" + id);
            }
            if ("chain".equals(nt)) {
                return new ParsedNode("chain", null, id, "chain:" + id);
            }
            if ("attempt".equals(nt)) {
                return new ParsedNode("attempt", null, id, "attempt:" + id);
            }
            if (nt.startsWith("party_")) {
                return new ParsedNode(nt, null, id, nt + ":" + (id != null ? id : nodeId));
            }
            if ("event".equals(nt)) {
                return new ParsedNode("event", "purchase_plan", id, "event:purchase_plan:" + nodeId);
            }
            if ("split_line".equals(nt) || "pre_device".equals(nt) || "purchase_pre_device".equals(nt)) {
                String table = "purchase_pre_device";
                return new ParsedNode("split_line", table, id, "split_line:" + table + ":" + id);
            }
            if (nt.contains("_item") || nt.endsWith("_device") && nt.startsWith("purchase_acceptance")) {
                return new ParsedNode("doc_item", nt, id, "doc_item:" + nt + ":" + id);
            }
            return new ParsedNode("doc", nt, id, "doc:" + nt + ":" + id);
        }
        throw new BizException(400, "请选择要查看的对象");
    }

    private UUID findChainIdByAttempt(UUID attemptId) {
        try {
            var rows = jdbc.queryForList("""
                    SELECT chain_id FROM purchase_biz_attempt
                    WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_biz_attempt", null),
                    attemptId);
            if (!rows.isEmpty()) return uuid(rows.get(0).get("chain_id"));
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    private UUID resolveEventPlanId(ParsedNode anchor) {
        if ("purchase_plan".equals(anchor.table()) && anchor.id() != null) return anchor.id();
        String cid = anchor.compositeId();
        // event:purchase_plan:audit-{uuid} / syn-submit / doc_log uuid
        if (cid != null && cid.startsWith("event:purchase_plan:")) {
            String ref = cid.substring("event:purchase_plan:".length());
            if (ref.startsWith("audit-")) {
                UUID auditId = uuid(ref.substring("audit-".length()));
                if (auditId != null) {
                    try {
                        var rows = jdbc.queryForList("""
                                SELECT entity_id FROM biz_manual_audit_process
                                WHERE id = ?::uuid AND entity_type = 'purchase_plan'
                                """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", null),
                                auditId);
                        if (!rows.isEmpty()) return uuid(rows.get(0).get("entity_id"));
                    } catch (Exception ignored) {
                        return null;
                    }
                }
            }
            UUID maybe = uuid(ref);
            if (maybe != null) {
                // 双写后多为 sys_doc_change_log.id；先按 L2 反查 doc_id
                try {
                    var logs = jdbc.queryForList("""
                            SELECT doc_id FROM sys_doc_change_log
                            WHERE id = ?::uuid AND module = 'purchase' AND doc_type = 'purchase_plan'
                            """, maybe);
                    if (!logs.isEmpty()) {
                        UUID docId = uuid(logs.get(0).get("doc_id"));
                        if (docId != null) return docId;
                    }
                } catch (Exception ignored) {
                    /* fall through */
                }
                // 兼容旧：后缀本身就是 plan id
                var plans = queryOne("SELECT id FROM purchase_plan WHERE id = ?::uuid", "purchase_plan", maybe);
                if (!plans.isEmpty()) return maybe;
            }
        }
        return anchor.id();
    }

    private List<UUID> findChainsByParty(ParsedNode anchor) {
        Set<UUID> out = new LinkedHashSet<>();
        UUID personId = anchor.id();
        String cid = anchor.compositeId();
        if (cid != null && cid.contains(":name:")) {
            // 无法从 hash 反查名称；退化为空，由 focus 仍返回当前图若已有 highlight
            return List.of();
        }
        if ("party_supplier".equals(anchor.nodeType()) && personId != null) {
            try {
                var rows = jdbc.queryForList("""
                        SELECT DISTINCT p.business_chain_no
                        FROM purchase_plan_item_bid_supplier s
                        JOIN purchase_plan_item i ON i.id = s.plan_item_id
                        JOIN purchase_plan p ON p.id = i.plan_id
                        WHERE s.supplier_id = ?::uuid
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item_bid_supplier", "s")
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p") + """
                        LIMIT 20
                        """, personId);
                for (Map<String, Object> r : rows) {
                    UUID c = findChainIdByNo(blank(r.get("business_chain_no")));
                    if (c != null) out.add(c);
                }
            } catch (Exception ignored) {
                // ignore
            }
            return new ArrayList<>(out);
        }
        if ("party_person".equals(anchor.nodeType()) && personId != null) {
            var rows = jdbc.queryForList("""
                    SELECT DISTINCT business_chain_no FROM purchase_plan
                    WHERE created_by = ?::uuid OR accepted_by = ?::uuid OR approved_by = ?::uuid
                       OR rejected_by = ?::uuid OR confirmed_by = ?::uuid OR voided_by = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null) + """
                    LIMIT 20
                    """, personId, personId, personId, personId, personId, personId);
            for (Map<String, Object> r : rows) {
                UUID c = findChainIdByNo(blank(r.get("business_chain_no")));
                if (c != null) out.add(c);
            }
            return new ArrayList<>(out);
        }
        return new ArrayList<>(out);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> castList(Object o) {
        if (o instanceof List<?> list) return (List<Map<String, Object>>) list;
        return List.of();
    }

    private record ParsedNode(String nodeType, String table, UUID id, String compositeId) {}

    private Map<String, Object> emptyNetwork(String message) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("view", "network");
        out.put("nodes", List.of());
        out.put("edges", List.of());
        out.put("gaps", List.of());
        out.put("analysis", Map.of("components", 0, "orphan_hint", message));
        out.put("message", message);
        return out;
    }

    private void expandDeviceChains(List<Map<String, Object>> nodes, List<Map<String, Object>> edges,
                                    UUID deviceId, UUID excludeChain) {
        var links = jdbc.queryForList("""
                SELECT DISTINCT chain_id FROM device_lifecycle_link
                WHERE device_id = ?::uuid AND chain_id IS NOT NULL AND chain_id <> ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_lifecycle_link", null),
                deviceId, excludeChain);
        String deviceNode = "device:" + deviceId;
        for (Map<String, Object> link : links) {
            UUID cid = uuid(link.get("chain_id"));
            if (cid == null) continue;
            try {
                Map<String, Object> c = bizChainService.get(cid);
                String nid = "chain:" + cid;
                if (nodes.stream().noneMatch(n -> nid.equals(n.get("id")))) {
                    Map<String, Object> n = new LinkedHashMap<>();
                    n.put("id", nid);
                    n.put("node_type", "chain");
                    n.put("label", c.get("chain_no"));
                    n.put("chain_id", cid);
                    n.put("extra_chain", true);
                    nodes.add(n);
                }
                edges.add(edge(deviceNode, nid, "device_link"));
            } catch (Exception ignored) {
                // skip missing
            }
        }
    }

    private void addChainAttemptGraph(List<Map<String, Object>> nodes, List<Map<String, Object>> edges,
                                      Map<String, Object> dag) {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> dagNodes = (List<Map<String, Object>>) dag.getOrDefault("nodes", List.of());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> dagEdges = (List<Map<String, Object>>) dag.getOrDefault("edges", List.of());
        for (Map<String, Object> n : dagNodes) {
            Map<String, Object> copy = new LinkedHashMap<>(n);
            String kind = String.valueOf(n.getOrDefault("kind", "chain"));
            copy.put("node_type", "attempt".equals(kind) ? "attempt" : "chain");
            nodes.add(copy);
        }
        for (Map<String, Object> e : dagEdges) {
            String type = String.valueOf(e.getOrDefault("type", "belongs_chain"));
            String mapped = switch (type) {
                case "fork" -> "fork_attempt";
                case "repack" -> "repack_origin";
                case "contains" -> "belongs_chain";
                default -> type;
            };
            edges.add(edge(String.valueOf(e.get("from")), String.valueOf(e.get("to")), mapped));
        }
    }

    private List<Map<String, Object>> loadStageDocs(StageDef stage, UUID chainId, String chainNo) {
        List<Map<String, Object>> docs = new ArrayList<>();
        switch (stage.code()) {
            case "apply" -> {
                if (chainNo == null) break;
                var rows = jdbc.queryForList("""
                        SELECT id, plan_code AS doc_no, approval_status AS status_code,
                               purchase_phase AS phase
                        FROM purchase_plan
                        WHERE business_chain_no = ?
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null) + """
                        ORDER BY created_at NULLS LAST LIMIT 20
                        """, chainNo);
                for (Map<String, Object> r : rows) docs.add(stageDoc(stage, r, "purchase_plan"));
            }
            case "package" -> {
                var rows = jdbc.queryForList("""
                        SELECT id, package_no AS doc_no, package_lock_status AS status_code,
                               self_check_status
                        FROM purchase_package
                        WHERE chain_id = ?::uuid OR (? IS NOT NULL AND chain_no = ?)
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package", null) + """
                        ORDER BY created_at NULLS LAST LIMIT 20
                        """, chainId, chainNo, chainNo);
                for (Map<String, Object> r : rows) docs.add(stageDoc(stage, r, "purchase_package"));
            }
            case "bid" -> {
                var rows = jdbc.queryForList("""
                        SELECT id, bid_no AS doc_no, bid_publish_status AS status_code,
                               bid_exec_status, purchase_method
                        FROM purchase_bid
                        WHERE chain_id = ?::uuid OR (? IS NOT NULL AND chain_no = ?)
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_bid", null) + """
                        ORDER BY created_at NULLS LAST LIMIT 20
                        """, chainId, chainNo, chainNo);
                for (Map<String, Object> r : rows) docs.add(stageDoc(stage, r, "purchase_bid"));
            }
            case "contract" -> {
                if (chainNo == null) break;
                var rows = jdbc.queryForList("""
                        SELECT id, contract_code AS doc_no, contract_effect_status AS status_code,
                               approval_status
                        FROM purchase_contract
                        WHERE business_chain_no = ?
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null) + """
                        ORDER BY created_at NULLS LAST LIMIT 20
                        """, chainNo);
                for (Map<String, Object> r : rows) docs.add(stageDoc(stage, r, "purchase_contract"));
            }
            case "acceptance" -> {
                if (chainNo == null) break;
                var rows = jdbc.queryForList("""
                        SELECT id, acceptance_no AS doc_no,
                               COALESCE(acceptance_close_status, acceptance_status) AS status_code,
                               acceptance_result
                        FROM purchase_acceptance
                        WHERE business_chain_no = ?
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null) + """
                        ORDER BY created_at NULLS LAST LIMIT 20
                        """, chainNo);
                for (Map<String, Object> r : rows) docs.add(stageDoc(stage, r, "purchase_acceptance"));
            }
            case "pre_ledger" -> {
                if (chainNo == null) break;
                var rows = jdbc.queryForList("""
                        SELECT id, pre_no AS doc_no,
                               COALESCE(convert_status, status) AS status_code, status
                        FROM purchase_pre_device
                        WHERE chain_no = ?
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", null) + """
                        ORDER BY created_at NULLS LAST LIMIT 20
                        """, chainNo);
                for (Map<String, Object> r : rows) docs.add(stageDoc(stage, r, "purchase_pre_device"));
            }
            case "entry" -> {
                if (chainNo == null) break;
                var rows = jdbc.queryForList("""
                        SELECT id, entry_no AS doc_no, status AS status_code
                        FROM device_entry
                        WHERE business_chain_no = ?
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", null) + """
                        ORDER BY created_at NULLS LAST LIMIT 20
                        """, chainNo);
                for (Map<String, Object> r : rows) docs.add(stageDoc(stage, r, "device_entry"));
            }
            default -> {
            }
        }
        return docs;
    }

    private Map<String, Object> stageDoc(StageDef stage, Map<String, Object> r, String table) {
        Map<String, Object> d = new LinkedHashMap<>();
        UUID id = uuid(r.get("id"));
        d.put("node_id", "doc:" + table + ":" + id);
        d.put("node_type", "doc");
        d.put("stage", stage.code());
        d.put("stage_label", stage.label());
        d.put("doc_type", table);
        d.put("doc_id", id);
        d.put("doc_no", r.get("doc_no"));
        d.put("status_code", r.get("status_code"));
        d.put("label", stage.label() + " " + Objects.toString(r.get("doc_no"), ""));
        d.putAll(r);
        return d;
    }

    private Map<String, Object> docNode(Map<String, Object> doc) {
        Map<String, Object> n = new LinkedHashMap<>();
        n.put("id", doc.get("node_id"));
        n.put("node_type", "doc");
        n.put("label", doc.get("label"));
        n.put("stage", doc.get("stage"));
        n.put("doc_type", doc.get("doc_type"));
        n.put("doc_id", doc.get("doc_id"));
        n.put("doc_no", doc.get("doc_no"));
        n.put("status_code", doc.get("status_code"));
        return n;
    }

    private void attachDevices(List<Map<String, Object>> nodes, List<Map<String, Object>> edges, UUID chainId) {
        var links = jdbc.queryForList("""
                SELECT l.device_id, d.device_code, d.device_name
                FROM device_lifecycle_link l
                LEFT JOIN medical_device d ON d.id = l.device_id
                WHERE l.chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_lifecycle_link", "l") + """
                ORDER BY l.created_at NULLS LAST LIMIT 100
                """, chainId);
        for (Map<String, Object> link : links) {
            UUID deviceId = uuid(link.get("device_id"));
            if (deviceId == null) continue;
            String nid = "device:" + deviceId;
            if (nodes.stream().noneMatch(n -> nid.equals(n.get("id")))) {
                Map<String, Object> n = new LinkedHashMap<>();
                n.put("id", nid);
                n.put("node_type", "device");
                n.put("device_id", deviceId);
                n.put("label", Objects.toString(link.get("device_code"), "") + " "
                        + Objects.toString(link.get("device_name"), ""));
                nodes.add(n);
            }
            edges.add(edge("chain:" + chainId, nid, "device_link"));
        }

        // DEV-LINK：本链验收单明细关联的台账
        String chainNo = null;
        try {
            var cn = jdbc.queryForList(
                    "SELECT chain_no FROM purchase_biz_chain WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_biz_chain", null),
                    chainId);
            if (!cn.isEmpty()) chainNo = blank(cn.get(0).get("chain_no"));
        } catch (Exception ignored) {
            return;
        }
        if (chainNo == null) return;
        var itemDevs = jdbc.queryForList("""
                SELECT DISTINCT pd.device_id, d.device_code, d.device_name, pd.item_id, pd.item_entity_type
                FROM purchase_doc_item_device pd
                LEFT JOIN medical_device d ON d.id = pd.device_id
                JOIN purchase_acceptance a ON a.id = pd.doc_id
                WHERE pd.device_id IS NOT NULL
                  AND pd.doc_entity_type = 'purchase_acceptance'
                  AND a.business_chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_doc_item_device", "pd")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a") + """
                LIMIT 100
                """, chainNo);
        for (Map<String, Object> row : itemDevs) {
            UUID deviceId = uuid(row.get("device_id"));
            if (deviceId == null) continue;
            String nid = "device:" + deviceId;
            if (nodes.stream().noneMatch(n -> nid.equals(n.get("id")))) {
                Map<String, Object> n = new LinkedHashMap<>();
                n.put("id", nid);
                n.put("node_type", "device");
                n.put("device_id", deviceId);
                n.put("label", Objects.toString(row.get("device_code"), "") + " "
                        + Objects.toString(row.get("device_name"), ""));
                nodes.add(n);
            }
            UUID itemId = uuid(row.get("item_id"));
            String itemType = Objects.toString(row.get("item_entity_type"), "purchase_acceptance_device");
            if (itemId != null) {
                String itemNode = "doc_item:" + itemType + ":" + itemId;
                if (nodes.stream().noneMatch(n -> itemNode.equals(n.get("id")))) {
                    Map<String, Object> in = new LinkedHashMap<>();
                    in.put("id", itemNode);
                    in.put("node_type", "doc_item");
                    in.put("label", "明细挂设备");
                    in.put("doc_type", itemType);
                    in.put("doc_id", itemId);
                    nodes.add(in);
                }
                edges.add(edge(itemNode, nid, "device_link"));
            }
        }
    }

    private List<Map<String, Object>> computeGaps(List<Map<String, Object>> spine) {
        List<Map<String, Object>> gaps = new ArrayList<>();
        boolean seenPresent = false;
        for (int i = 0; i < spine.size(); i++) {
            Map<String, Object> slot = spine.get(i);
            boolean present = Boolean.TRUE.equals(slot.get("present"));
            if (present) {
                seenPresent = true;
                continue;
            }
            if (!seenPresent) continue;
            // 上游已有、本阶段缺失 → 可补缺口
            Map<String, Object> g = new LinkedHashMap<>();
            g.put("stage", slot.get("stage"));
            g.put("stage_label", slot.get("stage_label"));
            g.put("action", gapAction(String.valueOf(slot.get("stage"))));
            g.put("action_label", gapActionLabel(String.valueOf(slot.get("stage"))));
            g.put("hint", "上游已有节点，本阶段缺失，可补录或新建后挂链");
            gaps.add(g);
        }
        return gaps;
    }

    private String gapAction(String stage) {
        return switch (stage) {
            case "package" -> "create_package";
            case "bid" -> "create_bid";
            case "contract" -> "create_contract";
            case "acceptance" -> "create_acceptance";
            case "pre_ledger" -> "create_pre_device";
            case "entry" -> "create_entry";
            default -> "backfill";
        };
    }

    private String gapActionLabel(String stage) {
        return switch (stage) {
            case "package" -> "新建组包 / 补录组包";
            case "bid" -> "新建标包 / 补录招标";
            case "contract" -> "新建合同 / 挂标包";
            case "acceptance" -> "新建验收 / 引入合同";
            case "pre_ledger" -> "生成预台账";
            case "entry" -> "补录入库关联";
            default -> "补录节点";
        };
    }

    static Map<String, Object> analyzeGraph(List<Map<String, Object>> nodes, List<Map<String, Object>> edges) {
        Map<String, Set<String>> adj = new LinkedHashMap<>();
        for (Map<String, Object> n : nodes) {
            adj.put(String.valueOf(n.get("id")), new LinkedHashSet<>());
        }
        for (Map<String, Object> e : edges) {
            String from = String.valueOf(e.get("from"));
            String to = String.valueOf(e.get("to"));
            adj.computeIfAbsent(from, k -> new LinkedHashSet<>()).add(to);
            adj.computeIfAbsent(to, k -> new LinkedHashSet<>()).add(from);
        }
        Set<String> seen = new HashSet<>();
        int components = 0;
        for (String id : adj.keySet()) {
            if (seen.contains(id)) continue;
            components++;
            Deque<String> q = new ArrayDeque<>();
            q.add(id);
            seen.add(id);
            while (!q.isEmpty()) {
                String cur = q.poll();
                for (String nb : adj.getOrDefault(cur, Set.of())) {
                    if (seen.add(nb)) q.add(nb);
                }
            }
        }
        long deviceCount = nodes.stream().filter(n -> "device".equals(n.get("node_type"))).count();
        long docCount = nodes.stream().filter(n -> "doc".equals(n.get("node_type"))).count();
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("node_count", nodes.size());
        a.put("edge_count", edges.size());
        a.put("components", components);
        a.put("device_count", deviceCount);
        a.put("doc_count", docCount);
        a.put("orphan_hint", components > 1 ? "有互相独立的过程块，可能有未接上的单据" : null);
        return a;
    }

    static List<String> bfsPath(List<Map<String, Object>> nodes, List<Map<String, Object>> edges,
                                String from, String to) {
        if (from == null || to == null || from.isBlank() || to.isBlank()) return List.of();
        Map<String, Set<String>> adj = new LinkedHashMap<>();
        for (Map<String, Object> n : nodes) {
            adj.put(String.valueOf(n.get("id")), new LinkedHashSet<>());
        }
        for (Map<String, Object> e : edges) {
            String a = String.valueOf(e.get("from"));
            String b = String.valueOf(e.get("to"));
            adj.computeIfAbsent(a, k -> new LinkedHashSet<>()).add(b);
            adj.computeIfAbsent(b, k -> new LinkedHashSet<>()).add(a);
        }
        if (!adj.containsKey(from) || !adj.containsKey(to)) return List.of();
        Map<String, String> prev = new HashMap<>();
        Deque<String> q = new ArrayDeque<>();
        q.add(from);
        prev.put(from, null);
        while (!q.isEmpty()) {
            String cur = q.poll();
            if (cur.equals(to)) break;
            for (String nb : adj.getOrDefault(cur, Set.of())) {
                if (!prev.containsKey(nb)) {
                    prev.put(nb, cur);
                    q.add(nb);
                }
            }
        }
        if (!prev.containsKey(to)) return List.of();
        LinkedList<String> path = new LinkedList<>();
        for (String at = to; at != null; at = prev.get(at)) {
            path.addFirst(at);
        }
        return path;
    }

    private UUID findChainIdByNo(String chainNo) {
        var rows = jdbc.queryForList("""
                SELECT id FROM purchase_biz_chain WHERE chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_biz_chain", null) + """
                LIMIT 1
                """, chainNo);
        return rows.isEmpty() ? null : uuid(rows.get(0).get("id"));
    }

    private List<Map<String, Object>> queryOne(String sql, String table, UUID id) {
        return jdbc.queryForList(sql + SoftDeleteSupport.notDeletedClause(jdbc, table, null), id);
    }

    private static Map<String, Object> edge(String from, String to, String type) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("from", from);
        e.put("to", to);
        e.put("type", type);
        e.put("edge_type", type);
        return e;
    }

    private static String stageLabel(String code) {
        return SPINE.stream().filter(s -> s.code().equals(code)).map(StageDef::label).findFirst().orElse("未开始");
    }

    private static String blank(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static UUID uuid(Object v) {
        if (v == null) return null;
        try {
            return UUID.fromString(v.toString().trim());
        } catch (Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object o) {
        if (o instanceof Map<?, ?> m) return (Map<String, Object>) m;
        return Map.of();
    }

    private record StageDef(String code, String label, String table) {}
}
