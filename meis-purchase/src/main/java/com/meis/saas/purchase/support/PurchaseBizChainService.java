package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * PUR-CHAIN-01：采购业务链 / Attempt；含追溯 DAG 与重新组包（新 Chain）。
 */
@Service
public class PurchaseBizChainService {
    private static final String CHAIN = "purchase_biz_chain";
    private static final String ATTEMPT = "purchase_biz_attempt";

    private static final Map<String, String> FORK_LABEL = Map.of(
            "initial", "初始",
            "rebidding", "再招",
            "rejected_retry", "未通过再招",
            "repack", "重新组包"
    );
    private static final Map<String, String> RESULT_LABEL = Map.of(
            "in_progress", "进行中",
            "passed", "通过",
            "rejected", "未通过",
            "failed_bid", "流标",
            "cancelled", "已取消",
            "completed", "已完成",
            "repacked", "已重新组包"
    );
    private static final Map<String, String> ATTEMPT_STATUS_LABEL = Map.of(
            "open", "进行中",
            "closed", "已关闭"
    );
    private static final Map<String, String> CHAIN_STATUS_LABEL = Map.of(
            "open", "进行中",
            "closed", "已关闭",
            "cancelled", "已取消"
    );
    private static final Set<String> INTERRUPT_RESULTS = Set.of(
            "failed_bid", "rejected", "cancelled", "repacked");

    private final JdbcTemplate jdbc;

    public PurchaseBizChainService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public PageResult<Map<String, Object>> page(PageQuery query) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, "c"));
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            where.append("""
                     AND (c.chain_no ILIKE ? OR c.title ILIKE ?
                       OR EXISTS (
                         SELECT 1 FROM purchase_unit_slot s
                         WHERE s.chain_id = c.id AND COALESCE(s.is_deleted, 0) = 0
                           AND (s.slot_no ILIKE ? OR s.serial_number ILIKE ?
                                OR s.device_code ILIKE ? OR s.pre_no ILIKE ?)
                       ))
                    """);
            String kw = "%" + query.getKeyword().trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        // PUR-CHAIN-01：仅含中断（流标/未通过/取消/重组）
        String interruptOnly = query.getFilters() != null ? query.getFilters().get("interrupt_only") : null;
        if ("1".equals(interruptOnly) || "true".equalsIgnoreCase(interruptOnly)) {
            where.append("""
                     AND (
                       c.status = 'cancelled'
                       OR EXISTS (
                         SELECT 1 FROM purchase_biz_attempt a
                         WHERE a.chain_id = c.id
                           AND a.result IN ('failed_bid','rejected','cancelled','repacked')
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, "a") + """
                       )
                     )
                    """);
        }
        // SYS-B-02
        DataScopeHelper.append(where, args, jdbc, "c.created_by", "c.dept_id");
        String from = """
                FROM purchase_biz_chain c
                LEFT JOIN department d ON d.id = c.dept_id
                """;
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT c.*, d.dept_name,
                       (SELECT COUNT(*) FROM purchase_biz_attempt a
                        WHERE a.chain_id = c.id
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, "a") + """
                       ) AS attempt_count,
                       (SELECT COUNT(*) FROM purchase_biz_attempt a2
                        WHERE a2.chain_id = c.id
                          AND a2.result IN ('failed_bid','rejected','cancelled','repacked')
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, "a2") + """
                       ) AS interrupt_count
                """ + from + where + " ORDER BY c.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        for (Map<String, Object> row : rows) {
            enrichChainLabels(row);
        }
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        var rows = jdbc.queryForList("""
                SELECT c.*, d.dept_name FROM purchase_biz_chain c
                LEFT JOIN department d ON d.id = c.dept_id
                WHERE c.id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, "c"), id);
        if (rows.isEmpty()) throw new BizException(404, "采购过程不存在");
        Map<String, Object> chain = new LinkedHashMap<>(rows.get(0));
        enrichChainLabels(chain);
        List<Map<String, Object>> attempts = listAttempts(id);
        chain.put("attempts", attempts);
        chain.put("interrupt_count", attempts.stream().filter(a -> Boolean.TRUE.equals(a.get("interrupted"))).count());
        return chain;
    }

    public List<Map<String, Object>> listAttempts(UUID chainId) {
        var rows = jdbc.queryForList("""
                SELECT * FROM purchase_biz_attempt
                WHERE chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, null) + """
                ORDER BY attempt_no
                """, chainId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> a : rows) {
            Map<String, Object> n = new LinkedHashMap<>(a);
            enrichAttemptLabels(n);
            out.add(n);
        }
        return out;
    }

    private void enrichChainLabels(Map<String, Object> chain) {
        String status = String.valueOf(chain.get("status"));
        chain.put("status_label", CHAIN_STATUS_LABEL.getOrDefault(status, status));
        Object ic = chain.get("interrupt_count");
        long count = ic instanceof Number n ? n.longValue() : 0L;
        chain.put("has_interrupt", count > 0 || "cancelled".equals(status));
    }

    private void enrichAttemptLabels(Map<String, Object> a) {
        String fork = String.valueOf(a.get("fork_reason"));
        String result = String.valueOf(a.get("result"));
        String status = String.valueOf(a.get("status"));
        a.put("fork_reason_label", FORK_LABEL.getOrDefault(fork, fork));
        a.put("result_label", RESULT_LABEL.getOrDefault(result, result));
        a.put("status_label", ATTEMPT_STATUS_LABEL.getOrDefault(status, status));
        boolean interrupted = INTERRUPT_RESULTS.contains(result);
        a.put("interrupted", interrupted);
        a.put("interrupt_label", interrupted ? "中断" : null);
    }

    /** 按 chain_no 确保链与第 1 次 Attempt 存在，返回链行。 */
    public Map<String, Object> ensureByChainNo(String chainNo, UUID planId, UUID deptId, String title, String client) {
        if (chainNo == null || chainNo.isBlank()) {
            throw new BizException(400, "采购过程编号不能为空");
        }
        String no = chainNo.trim();
        var existing = jdbc.queryForList("""
                SELECT * FROM purchase_biz_chain WHERE chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null) + " LIMIT 1", no);
        if (!existing.isEmpty()) {
            Map<String, Object> row = new LinkedHashMap<>(existing.get(0));
            if (planId != null && row.get("plan_id") == null) {
                jdbc.update("""
                        UPDATE purchase_biz_chain SET plan_id = ?::uuid, updated_at = NOW()
                        WHERE id = ?::uuid AND plan_id IS NULL
                        """, planId, row.get("id"));
                row.put("plan_id", planId);
            }
            if (deptId != null && row.get("dept_id") == null) {
                jdbc.update("""
                        UPDATE purchase_biz_chain SET dept_id = ?::uuid, updated_at = NOW()
                        WHERE id = ?::uuid AND dept_id IS NULL
                        """, deptId, row.get("id"));
                row.put("dept_id", deptId);
            }
            ensureInitialAttempt(UUID.fromString(row.get("id").toString()), client);
            return row;
        }
        UUID id = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", id);
        SoftDeleteSupport.applyInsertAudit(jdbc, CHAIN, row);
        jdbc.update("""
                INSERT INTO purchase_biz_chain (
                  id, chain_no, title, plan_id, dept_id, status,
                  created_by, created_by_name, is_deleted, create_channel
                ) VALUES (
                  ?::uuid, ?, ?, ?::uuid, ?::uuid, 'open',
                  ?::uuid, ?, 0, ?
                )
                """,
                id, no, title != null ? title : no, planId, deptId,
                row.get("created_by"), row.get("created_by_name"),
                client == null ? "web" : client);
        ensureInitialAttempt(id, client);
        return get(id);
    }

    public Map<String, Object> ensureFromPlan(UUID planId, String client) {
        var plans = jdbc.queryForList("""
                SELECT id, plan_code, business_chain_no, dept_id FROM purchase_plan
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), planId);
        if (plans.isEmpty()) throw new BizException(404, "采购计划不存在");
        Map<String, Object> plan = plans.get(0);
        String chainNo = plan.get("business_chain_no") != null && !plan.get("business_chain_no").toString().isBlank()
                ? plan.get("business_chain_no").toString()
                : PurchaseChainService.newChainNo(String.valueOf(plan.get("plan_code")));
        PurchaseChainService.ensurePlanChain(jdbc, planId, String.valueOf(plan.get("plan_code")));
        UUID deptId = plan.get("dept_id") != null ? UUID.fromString(plan.get("dept_id").toString()) : null;
        return ensureByChainNo(chainNo, planId, deptId, String.valueOf(plan.get("plan_code")), client);
    }

    /** 关闭当前开放 Attempt 并开新 Attempt（流标/未通过再招）。 */
    public Map<String, Object> forkAttempt(UUID chainId, String forkReason, String closeResult, String remark, String client) {
        get(chainId);
        var opens = jdbc.queryForList("""
                SELECT * FROM purchase_biz_attempt
                WHERE chain_id = ?::uuid AND status = 'open'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, null) + """
                ORDER BY attempt_no DESC LIMIT 1
                """, chainId);
        UUID parentId = null;
        int nextNo = 1;
        if (!opens.isEmpty()) {
            Map<String, Object> open = opens.get(0);
            parentId = UUID.fromString(open.get("id").toString());
            nextNo = ((Number) open.get("attempt_no")).intValue() + 1;
            String userId = SoftDeleteSupport.currentUserId();
            String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                    userId != null ? UUID.fromString(userId) : null);
            jdbc.update("""
                    UPDATE purchase_biz_attempt SET
                      status = 'closed',
                      result = ?,
                      remark = COALESCE(?, remark),
                      updated_by = ?::uuid, updated_by_name = ?, updated_at = NOW(),
                      update_channel = COALESCE(?, update_channel)
                    WHERE id = ?::uuid
                    """,
                    closeResult == null || closeResult.isBlank() ? "failed_bid" : closeResult,
                    remark, userId, userName, client, parentId);
        } else {
            Integer maxNo = jdbc.queryForObject("""
                    SELECT COALESCE(MAX(attempt_no), 0) FROM purchase_biz_attempt
                    WHERE chain_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, null), Integer.class, chainId);
            nextNo = (maxNo != null ? maxNo : 0) + 1;
        }
        UUID id = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, ATTEMPT, row);
        jdbc.update("""
                INSERT INTO purchase_biz_attempt (
                  id, chain_id, parent_attempt_id, attempt_no, fork_reason, status, result, remark,
                  created_by, created_by_name, is_deleted, create_channel
                ) VALUES (
                  ?::uuid, ?::uuid, ?::uuid, ?, ?, 'open', 'in_progress', ?,
                  ?::uuid, ?, 0, ?
                )
                """,
                id, chainId, parentId, nextNo,
                forkReason == null || forkReason.isBlank() ? "rebidding" : forkReason,
                remark, row.get("created_by"), row.get("created_by_name"),
                client == null ? "web" : client);
        return get(chainId);
    }

    public Map<String, Object> findOpenAttempt(UUID chainId) {
        var rows = jdbc.queryForList("""
                SELECT * FROM purchase_biz_attempt
                WHERE chain_id = ?::uuid AND status = 'open'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, null) + """
                ORDER BY attempt_no DESC LIMIT 1
                """, chainId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * 采购追溯 DAG：Attempt 树 + 重新组包衍生链。
     * nodes/edges 可直接喂前端简单图画或列表。
     */
    public Map<String, Object> dag(UUID chainId) {
        Map<String, Object> chain = get(chainId);
        List<Map<String, Object>> attempts = listAttempts(chainId);
        List<Map<String, Object>> nodes = new ArrayList<>();
        List<Map<String, Object>> edges = new ArrayList<>();

        // 本链节点
        Map<String, Object> chainNode = new LinkedHashMap<>();
        chainNode.put("id", "chain:" + chainId);
        chainNode.put("kind", "chain");
        chainNode.put("label", chain.get("chain_no") + " " + Objects.toString(chain.get("title"), ""));
        chainNode.put("status", chain.get("status"));
        chainNode.put("chain_id", chainId);
        chainNode.put("chain_no", chain.get("chain_no"));
        nodes.add(chainNode);

        int interruptCount = 0;
        String lastInterruptLabel = null;
        for (Map<String, Object> a : attempts) {
            String aid = "attempt:" + a.get("id");
            Map<String, Object> n = new LinkedHashMap<>();
            n.put("id", aid);
            n.put("kind", "attempt");
            n.put("label", "第" + a.get("attempt_no") + "次 · "
                    + Objects.toString(a.get("fork_reason_label"), String.valueOf(a.get("fork_reason"))));
            n.put("attempt_id", a.get("id"));
            n.put("attempt_no", a.get("attempt_no"));
            n.put("fork_reason", a.get("fork_reason"));
            n.put("fork_reason_label", a.get("fork_reason_label"));
            n.put("status", a.get("status"));
            n.put("status_label", a.get("status_label"));
            n.put("result", a.get("result"));
            n.put("result_label", a.get("result_label"));
            n.put("interrupted", a.get("interrupted"));
            n.put("interrupt_label", a.get("interrupt_label"));
            n.put("parent_attempt_id", a.get("parent_attempt_id"));
            n.put("remark", a.get("remark"));
            nodes.add(n);
            if (Boolean.TRUE.equals(a.get("interrupted"))) {
                interruptCount++;
                lastInterruptLabel = String.valueOf(a.get("result_label"));
            }
            // 链 → 首次 attempt；后续 parent → child
            if (a.get("parent_attempt_id") == null) {
                edges.add(edge("chain:" + chainId, aid, "contains"));
            } else {
                edges.add(edge("attempt:" + a.get("parent_attempt_id"), aid, "fork"));
            }
        }

        // 原链（若本链由重新组包产生）
        if (chain.get("origin_chain_id") != null) {
            UUID originId = UUID.fromString(chain.get("origin_chain_id").toString());
            var origins = jdbc.queryForList("""
                    SELECT id, chain_no, title, status FROM purchase_biz_chain WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null), originId);
            if (!origins.isEmpty()) {
                Map<String, Object> o = origins.get(0);
                String oid = "chain:" + o.get("id");
                if (nodes.stream().noneMatch(n -> oid.equals(n.get("id")))) {
                    Map<String, Object> on = new LinkedHashMap<>();
                    on.put("id", oid);
                    on.put("kind", "chain");
                    on.put("label", o.get("chain_no") + "（原包）");
                    on.put("status", o.get("status"));
                    on.put("chain_id", o.get("id"));
                    on.put("chain_no", o.get("chain_no"));
                    on.put("origin", true);
                    nodes.add(on);
                }
                edges.add(edge(oid, "chain:" + chainId, "repack"));
            }
        }

        // 衍生新包（本链被重新组包出去的）
        var children = jdbc.queryForList("""
                SELECT id, chain_no, title, status, created_at FROM purchase_biz_chain
                WHERE origin_chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, CHAIN, null) + """
                ORDER BY created_at
                """, chainId);
        List<Map<String, Object>> childChains = new ArrayList<>();
        for (Map<String, Object> c : children) {
            childChains.add(c);
            String cid = "chain:" + c.get("id");
            Map<String, Object> cn = new LinkedHashMap<>();
            cn.put("id", cid);
            cn.put("kind", "chain");
            cn.put("label", c.get("chain_no") + "（重组）");
            cn.put("status", c.get("status"));
            cn.put("chain_id", c.get("id"));
            cn.put("chain_no", c.get("chain_no"));
            cn.put("repack_child", true);
            nodes.add(cn);
            edges.add(edge("chain:" + chainId, cid, "repack"));
        }

        // 关联设备数
        Long deviceLinks = jdbc.queryForObject("""
                SELECT COUNT(*) FROM device_lifecycle_link
                WHERE chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_lifecycle_link", null),
                Long.class, chainId);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("chain", chain);
        out.put("attempts", attempts);
        out.put("nodes", nodes);
        out.put("edges", edges);
        out.put("child_chains", childChains);
        out.put("device_link_count", deviceLinks != null ? deviceLinks : 0);
        out.put("interrupt_count", interruptCount);
        out.put("has_interrupt", interruptCount > 0 || "cancelled".equals(String.valueOf(chain.get("status"))));
        out.put("last_interrupt_label", lastInterruptLabel);
        return out;
    }

    /**
     * 重新组包 = 新 Chain（原链只读保留，status=closed / 备注）。
     * 新链挂 origin_chain_id，并开 initial Attempt。
     */
    public Map<String, Object> repack(UUID originChainId, String title, String remark, String client) {
        Map<String, Object> origin = get(originChainId);
        String originNo = String.valueOf(origin.get("chain_no"));
        String newNo = originNo + "-R" + System.currentTimeMillis() % 100000;
        UUID newId = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, CHAIN, row);
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);

        // 关闭原链开放 Attempt，标记结果 repacked
        var opens = jdbc.queryForList("""
                SELECT id FROM purchase_biz_attempt
                WHERE chain_id = ?::uuid AND status = 'open'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ATTEMPT, null), originChainId);
        for (var open : opens) {
            jdbc.update("""
                    UPDATE purchase_biz_attempt SET
                      status = 'closed', result = 'repacked',
                      remark = COALESCE(?, remark),
                      updated_by = ?::uuid, updated_by_name = ?, updated_at = NOW(),
                      update_channel = COALESCE(?, update_channel)
                    WHERE id = ?::uuid
                    """, remark, userId, userName, client, open.get("id"));
        }
        jdbc.update("""
                UPDATE purchase_biz_chain SET
                  status = 'closed',
                  remark = COALESCE(?, remark),
                  updated_by = ?::uuid, updated_by_name = ?, updated_at = NOW(),
                  update_channel = COALESCE(?, update_channel)
                WHERE id = ?::uuid
                """, remark != null ? remark : "已重新组包 → " + newNo,
                userId, userName, client, originChainId);

        jdbc.update("""
                INSERT INTO purchase_biz_chain (
                  id, chain_no, title, plan_id, dept_id, status, origin_chain_id, remark,
                  created_by, created_by_name, is_deleted, create_channel
                ) VALUES (
                  ?::uuid, ?, ?, ?::uuid, ?::uuid, 'open', ?::uuid, ?,
                  ?::uuid, ?, 0, ?
                )
                """,
                newId, newNo,
                title != null && !title.isBlank() ? title : ("重组自 " + originNo),
                origin.get("plan_id"), origin.get("dept_id"), originChainId,
                remark, row.get("created_by"), row.get("created_by_name"),
                client == null ? "web" : client);
        ensureInitialAttempt(newId, client);
        Map<String, Object> created = get(newId);
        created.put("origin_chain_no", originNo);
        return created;
    }

    private static Map<String, Object> edge(String from, String to, String type) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("from", from);
        e.put("to", to);
        e.put("type", type);
        return e;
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
                ) VALUES (
                  ?::uuid, ?::uuid, 1, 'initial', 'open', 'in_progress',
                  ?::uuid, ?, 0, ?
                )
                """,
                id, chainId, row.get("created_by"), row.get("created_by_name"),
                client == null ? "web" : client);
    }
}
