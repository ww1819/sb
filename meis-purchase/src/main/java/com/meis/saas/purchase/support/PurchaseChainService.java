package com.meis.saas.purchase.support;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

public final class PurchaseChainService {
    private PurchaseChainService() {}

    public static String newChainNo(String planCode) {
        return "BC-" + planCode;
    }

    public static String resolvePlanChainNo(JdbcTemplate jdbc, Object planId) {
        if (planId == null) return null;
        var rows = jdbc.queryForList(
                "SELECT business_chain_no, plan_code FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), planId);
        if (rows.isEmpty()) return null;
        Object chain = rows.get(0).get("business_chain_no");
        if (chain != null && !chain.toString().isBlank()) return chain.toString();
        return newChainNo(rows.get(0).get("plan_code").toString());
    }

    public static void ensurePlanChain(JdbcTemplate jdbc, UUID planId, String planCode) {
        jdbc.update("""
            UPDATE purchase_plan SET business_chain_no = COALESCE(business_chain_no, ?)
            WHERE id = ?::uuid
            """, newChainNo(planCode), planId);
    }

    public static Map<String, Object> trace(JdbcTemplate jdbc, String keyword) {
        if (keyword == null || keyword.isBlank()) return Map.of("keyword", "", "chains", List.of());
        String raw = keyword.trim();
        String kw = "%" + raw + "%";
        var plans = jdbc.queryForList("""
            SELECT id, plan_code, business_chain_no, approval_status, total_budget, created_at
            FROM purchase_plan
            WHERE (plan_code ILIKE ? OR business_chain_no ILIKE ? OR CAST(id AS TEXT) ILIKE ?)
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null) + """
            ORDER BY created_at DESC LIMIT 5
            """, kw, kw, kw);
        List<Map<String, Object>> chains = new ArrayList<>();
        Set<String> seenPlanIds = new HashSet<>();
        for (Map<String, Object> plan : plans) {
            seenPlanIds.add(String.valueOf(plan.get("id")));
            chains.add(buildChain(jdbc, plan));
        }
        if (chains.isEmpty()) {
            var byContract = jdbc.queryForList(
                    "SELECT id FROM purchase_contract WHERE (contract_code ILIKE ? OR business_chain_no ILIKE ?)"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null) + " LIMIT 1",
                    kw, kw);
            if (!byContract.isEmpty()) {
                chains.add(buildChainByContract(jdbc, UUID.fromString(byContract.get(0).get("id").toString())));
            }
        }
        // TRACE-LINK 续：项目号 / 招标号 / 订单号 / 验收号 / 入库号 → 计划
        if (chains.isEmpty()) {
            for (Map<String, Object> plan : resolvePlansByBizNos(jdbc, kw)) {
                String pid = String.valueOf(plan.get("id"));
                if (seenPlanIds.contains(pid)) continue;
                seenPlanIds.add(pid);
                chains.add(buildChain(jdbc, plan));
            }
        }
        // TRACE-LINK 一期：按资产编号 / 台账 id 反查（DEV-LINK + lifecycle_link + contract_id）
        if (chains.isEmpty() || looksLikeDeviceCode(raw)) {
            for (Map<String, Object> plan : resolvePlansByDevice(jdbc, raw, kw)) {
                String pid = String.valueOf(plan.get("id"));
                if (seenPlanIds.contains(pid)) continue;
                seenPlanIds.add(pid);
                chains.add(buildChain(jdbc, plan));
            }
        }
        return Map.of("keyword", keyword, "chains", chains);
    }

    /** 已有业务单号反查计划（正式 FK / 冗余单号列，禁路径猜）。 */
    private static List<Map<String, Object>> resolvePlansByBizNos(JdbcTemplate jdbc, String kw) {
        LinkedHashSet<String> planIds = new LinkedHashSet<>();
        var projects = jdbc.queryForList("""
                SELECT plan_id FROM purchase_project
                WHERE plan_id IS NOT NULL AND (project_code ILIKE ? OR business_chain_no ILIKE ?)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null) + " LIMIT 5",
                kw, kw);
        for (Map<String, Object> r : projects) {
            if (r.get("plan_id") != null) planIds.add(r.get("plan_id").toString());
        }
        var items = jdbc.queryForList("""
                SELECT plan_id FROM purchase_plan_item
                WHERE plan_id IS NOT NULL AND (bidding_no ILIKE ? OR order_no ILIKE ?)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null) + " LIMIT 5",
                kw, kw);
        for (Map<String, Object> r : items) {
            if (r.get("plan_id") != null) planIds.add(r.get("plan_id").toString());
        }
        var accs = jdbc.queryForList("""
                SELECT pj.plan_id AS plan_id
                FROM purchase_acceptance a
                LEFT JOIN purchase_contract pc ON pc.id = a.contract_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc") + """
                LEFT JOIN purchase_project pj ON pj.id = COALESCE(a.project_id, pc.project_id)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                WHERE a.acceptance_no ILIKE ? AND pj.plan_id IS NOT NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a") + """
                LIMIT 5
                """, kw);
        for (Map<String, Object> r : accs) {
            if (r.get("plan_id") != null) planIds.add(r.get("plan_id").toString());
        }
        var entries = jdbc.queryForList("""
                SELECT COALESCE(e.plan_id, pj.plan_id) AS plan_id
                FROM device_entry e
                LEFT JOIN purchase_contract pc ON pc.id = e.contract_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc") + """
                LEFT JOIN purchase_project pj ON pj.id = COALESCE(e.project_id, pc.project_id)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                WHERE (e.entry_no ILIKE ? OR e.business_chain_no ILIKE ?)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", "e") + """
                LIMIT 5
                """, kw, kw);
        for (Map<String, Object> r : entries) {
            if (r.get("plan_id") != null) planIds.add(r.get("plan_id").toString());
        }
        var pays = jdbc.queryForList("""
                SELECT pj.plan_id AS plan_id
                FROM contract_payment cp
                INNER JOIN purchase_contract pc ON pc.id = cp.contract_id
                INNER JOIN purchase_project pj ON pj.id = pc.project_id
                WHERE cp.payment_no ILIKE ? AND pj.plan_id IS NOT NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", "cp")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                LIMIT 5
                """, kw);
        for (Map<String, Object> r : pays) {
            if (r.get("plan_id") != null) planIds.add(r.get("plan_id").toString());
        }
        var pres = jdbc.queryForList("""
                SELECT COALESCE(p.plan_id, pj.plan_id) AS plan_id
                FROM purchase_pre_device p
                LEFT JOIN purchase_contract pc ON pc.id = p.contract_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc") + """
                LEFT JOIN purchase_project pj ON pj.id = pc.project_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                WHERE (p.pre_no ILIKE ? OR p.chain_no ILIKE ?)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", "p") + """
                LIMIT 5
                """, kw, kw);
        for (Map<String, Object> r : pres) {
            if (r.get("plan_id") != null) planIds.add(r.get("plan_id").toString());
        }
        var fronts = jdbc.queryForList("""
                SELECT plan_id FROM purchase_front_stage
                WHERE plan_id IS NOT NULL AND stage_no ILIKE ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_front_stage", null) + " LIMIT 5",
                kw);
        for (Map<String, Object> r : fronts) {
            if (r.get("plan_id") != null) planIds.add(r.get("plan_id").toString());
        }
        List<Map<String, Object>> plans = new ArrayList<>();
        for (String pid : planIds) {
            var rows = jdbc.queryForList("""
                    SELECT id, plan_code, business_chain_no, approval_status, total_budget, created_at
                    FROM purchase_plan WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), pid);
            plans.addAll(rows);
            if (plans.size() >= 5) break;
        }
        return plans;
    }

    private static boolean looksLikeDeviceCode(String raw) {
        if (raw == null || raw.isBlank()) return false;
        String s = raw.trim();
        // UUID 或含字母数字混合的资产编码（纯中文/短词不走设备反查）
        if (s.length() == 36 && s.chars().filter(ch -> ch == '-').count() == 4) return true;
        if (s.length() < 4) return false;
        boolean hasDigit = s.chars().anyMatch(Character::isDigit);
        boolean hasLetter = s.chars().anyMatch(Character::isLetter);
        return hasDigit && (hasLetter || s.contains("-") || s.contains("_"));
    }

    /** 资产号 → 计划：lifecycle_link→chain.plan_id；DEV-LINK 多态表；台账 contract_id */
    private static List<Map<String, Object>> resolvePlansByDevice(JdbcTemplate jdbc, String raw, String kw) {
        LinkedHashSet<String> planIds = new LinkedHashSet<>();
        // 1) 台账精确/模糊编码
        var devices = jdbc.queryForList("""
                SELECT id, contract_id, device_code FROM medical_device
                WHERE (device_code = ? OR device_code ILIKE ? OR CAST(id AS TEXT) = ?)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null) + """
                ORDER BY CASE WHEN device_code = ? THEN 0 ELSE 1 END LIMIT 10
                """, raw, kw, raw, raw);
        for (Map<String, Object> d : devices) {
            Object contractId = d.get("contract_id");
            if (contractId != null) {
                var pc = jdbc.queryForList("""
                        SELECT pj.plan_id FROM purchase_contract pc
                        LEFT JOIN purchase_project pj ON pj.id = pc.project_id
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                        WHERE pc.id = ?::uuid
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc"),
                        contractId);
                if (!pc.isEmpty() && pc.get(0).get("plan_id") != null) {
                    planIds.add(pc.get(0).get("plan_id").toString());
                }
            }
            // 2) device_lifecycle_link → chain.plan_id
            var links = jdbc.queryForList("""
                    SELECT c.plan_id FROM device_lifecycle_link l
                    INNER JOIN purchase_biz_chain c ON c.id = l.chain_id
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_biz_chain", "c") + """
                    WHERE l.device_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_lifecycle_link", "l"),
                    d.get("id"));
            for (Map<String, Object> link : links) {
                if (link.get("plan_id") != null) planIds.add(link.get("plan_id").toString());
            }
            // 3) purchase_doc_item_device 多态关联
            var docs = jdbc.queryForList("""
                    SELECT DISTINCT plan_id FROM (
                      SELECT CASE
                        WHEN d.doc_entity_type IN ('purchase_plan','purchase_apply') THEN d.doc_id
                        WHEN d.doc_entity_type = 'purchase_contract' THEN (
                          SELECT pj.plan_id FROM purchase_contract pc
                          LEFT JOIN purchase_project pj ON pj.id = pc.project_id
                          """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                          WHERE pc.id = d.doc_id
                          """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc") + """
                        )
                        WHEN d.doc_entity_type = 'purchase_acceptance' THEN (
                          SELECT pj.plan_id FROM purchase_acceptance a
                          JOIN purchase_contract pc ON pc.id = a.contract_id
                          """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc") + """
                          LEFT JOIN purchase_project pj ON pj.id = pc.project_id
                          """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                          WHERE a.id = d.doc_id
                          """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a") + """
                        )
                        ELSE NULL
                      END AS plan_id
                      FROM purchase_doc_item_device d
                      WHERE d.device_id = ?::uuid
                      """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_doc_item_device", "d") + """
                    ) x WHERE plan_id IS NOT NULL LIMIT 10
                    """, d.get("id"));
            for (Map<String, Object> row : docs) {
                if (row.get("plan_id") != null) planIds.add(row.get("plan_id").toString());
            }
        }
        List<Map<String, Object>> plans = new ArrayList<>();
        for (String pid : planIds) {
            var rows = jdbc.queryForList("""
                    SELECT id, plan_code, business_chain_no, approval_status, total_budget, created_at
                    FROM purchase_plan WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), pid);
            plans.addAll(rows);
            if (plans.size() >= 5) break;
        }
        return plans;
    }

    private static Map<String, Object> buildChain(JdbcTemplate jdbc, Map<String, Object> plan) {
        UUID planId = UUID.fromString(plan.get("id").toString());
        Map<String, Object> chain = new LinkedHashMap<>();
        chain.put("plan", plan);
        chain.put("items", jdbc.queryForList(
                "SELECT * FROM purchase_plan_item WHERE plan_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null), planId));
        chain.put("front_stages", jdbc.queryForList("""
                SELECT id, stage_no, stage, title, result, occurred_at, created_at
                FROM purchase_front_stage
                WHERE plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_front_stage", null) + """
                ORDER BY COALESCE(occurred_at, created_at)
                """, planId));
        chain.put("projects", jdbc.queryForList("""
            SELECT pj.*, s.supplier_name FROM purchase_project pj
            LEFT JOIN supplier s ON s.id = pj.supplier_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "supplier", "s") + """
            WHERE pj.plan_id = ?::uuid
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj"), planId));
        var projects = (List<Map<String, Object>>) chain.get("projects");
        List<Map<String, Object>> contracts = new ArrayList<>();
        List<Map<String, Object>> acceptances = new ArrayList<>();
        List<Map<String, Object>> entries = new ArrayList<>();
        List<Map<String, Object>> devices = new ArrayList<>();
        for (Map<String, Object> pj : projects) {
            UUID projectId = UUID.fromString(pj.get("id").toString());
            var pcs = jdbc.queryForList("""
                SELECT pc.*, s.supplier_name FROM purchase_contract pc
                LEFT JOIN supplier s ON s.id = pc.supplier_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "supplier", "s") + """
                WHERE pc.project_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc"), projectId);
            contracts.addAll(pcs);
            for (Map<String, Object> pc : pcs) {
                UUID contractId = UUID.fromString(pc.get("id").toString());
                acceptances.addAll(jdbc.queryForList(
                        "SELECT * FROM purchase_acceptance WHERE contract_id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null), contractId));
                entries.addAll(jdbc.queryForList("""
                    SELECT e.*, s.supplier_name FROM device_entry e
                    LEFT JOIN supplier s ON s.id = e.supplier_id
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "supplier", "s") + """
                    WHERE e.contract_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", "e"), contractId));
                devices.addAll(jdbc.queryForList(
                        "SELECT device_code, device_name, purchase_price, device_status FROM medical_device WHERE contract_id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                        contractId));
            }
        }
        chain.put("contracts", contracts);
        chain.put("acceptances", acceptances);
        chain.put("entries", entries);
        chain.put("devices", devices);
        chain.put("payments", contracts.isEmpty() ? List.of() : jdbc.queryForList("""
            SELECT cp.* FROM contract_payment cp
            WHERE cp.contract_id IN (SELECT id FROM purchase_contract WHERE project_id IN (
              SELECT id FROM purchase_project WHERE plan_id = ?::uuid
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null) + ")"
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null) + ")"
                + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", "cp") + """
            ORDER BY cp.created_at
            """, planId));
        chain.put("pre_devices", jdbc.queryForList("""
                SELECT p.id, p.pre_no, p.device_name, p.status, p.chain_no, p.contract_id, p.created_at
                FROM purchase_pre_device p
                WHERE p.plan_id = ?::uuid
                   OR p.contract_id IN (
                        SELECT pc.id FROM purchase_contract pc
                        INNER JOIN purchase_project pj ON pj.id = pc.project_id
                        WHERE pj.plan_id = ?::uuid
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc")
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
                   )
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", "p") + """
                ORDER BY p.created_at
                """, planId, planId));
        return chain;
    }

    private static Map<String, Object> buildChainByContract(JdbcTemplate jdbc, UUID contractId) {
        var pc = jdbc.queryForList("""
            SELECT pc.*, pj.plan_id FROM purchase_contract pc
            LEFT JOIN purchase_project pj ON pj.id = pc.project_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
            WHERE pc.id = ?::uuid
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc"), contractId);
        if (pc.isEmpty()) return Map.of();
        Object planId = pc.get(0).get("plan_id");
        if (planId == null) return Map.of("contract", pc.get(0));
        var plan = jdbc.queryForList(
                "SELECT * FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), planId);
        return plan.isEmpty() ? Map.of("contract", pc.get(0)) : buildChain(jdbc, plan.get(0));
    }
}
