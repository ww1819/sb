package com.meis.saas.repair.support;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.*;

/**
 * REP-HIGH-03：材料齐套检查 + 成本回溯行装配（预警级，不硬拦）。
 */
public final class RepairHighCompletenessSupport {
    private RepairHighCompletenessSupport() {}

    public static Map<String, Object> materialCheck(JdbcTemplate jdbc, Map<String, Object> apply) {
        UUID applyId = parseUuid(apply.get("id"));
        UUID planId = parseUuid(apply.get("purchase_plan_id"));
        String chainNo = str(apply.get("chain_no"));

        List<Map<String, Object>> items = new ArrayList<>();
        items.add(item("apply_files", "申请单附件",
                countBizDocs(jdbc, "repair_high_apply", applyId) > 0));
        items.add(item("purchase_plan", "已转采购计划", planId != null));

        boolean hasContractFile = false;
        boolean hasAcceptanceFile = false;
        boolean hasPaymentInvoice = false;
        List<UUID> contractIds = resolveContractIds(jdbc, planId, chainNo);
        for (UUID cid : contractIds) {
            if (countBizDocs(jdbc, "purchase_contract", cid) > 0) hasContractFile = true;
            var crows = jdbc.queryForList(
                    "SELECT contract_file_url, acceptance_report_url FROM purchase_contract WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null),
                    cid);
            if (!crows.isEmpty()) {
                if (notBlank(crows.get(0).get("contract_file_url"))) hasContractFile = true;
                if (notBlank(crows.get(0).get("acceptance_report_url"))) hasAcceptanceFile = true;
            }
            Integer inv = jdbc.queryForObject("""
                    SELECT COUNT(*)::int FROM contract_payment
                    WHERE contract_id = ?::uuid AND invoice_url IS NOT NULL AND TRIM(invoice_url) <> ''
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null),
                    Integer.class, cid);
            if (inv != null && inv > 0) hasPaymentInvoice = true;
        }
        List<UUID> acceptanceIds = resolveAcceptanceIds(jdbc, chainNo, contractIds);
        for (UUID aid : acceptanceIds) {
            if (countBizDocs(jdbc, "purchase_acceptance", aid) > 0) hasAcceptanceFile = true;
        }

        boolean expectPurchase = planId != null || "confirmed".equals(String.valueOf(apply.get("status")));
        items.add(item("contract_files", "合同过程附件/扫描件",
                !expectPurchase || contractIds.isEmpty() ? null : hasContractFile,
                !expectPurchase || contractIds.isEmpty() ? "尚未关联合同，暂不检查" : null));
        items.add(item("acceptance_files", "验收附件",
                !expectPurchase || (contractIds.isEmpty() && acceptanceIds.isEmpty()) ? null : hasAcceptanceFile,
                !expectPurchase || (contractIds.isEmpty() && acceptanceIds.isEmpty())
                        ? "尚未关联验收，暂不检查" : null));
        items.add(item("payment_invoice", "付款发票附件",
                contractIds.isEmpty() ? null : hasPaymentInvoice,
                contractIds.isEmpty() ? "尚未关联合同，暂不检查" : null));

        int ok = 0;
        int missing = 0;
        int skipped = 0;
        for (Map<String, Object> it : items) {
            Object st = it.get("status");
            if ("ok".equals(st)) ok++;
            else if ("missing".equals(st)) missing++;
            else skipped++;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("ok_count", ok);
        out.put("missing_count", missing);
        out.put("skipped_count", skipped);
        out.put("complete", missing == 0);
        out.put("summary", missing == 0
                ? "材料检查通过（含暂不检查项）"
                : "有 " + missing + " 项材料缺失，仅预警不拦截");
        return out;
    }

    public static Map<String, Object> enrichCost(JdbcTemplate jdbc, Map<String, Object> apply) {
        Map<String, Object> row = new LinkedHashMap<>(apply);
        BigDecimal estimated = toDecimal(apply.get("estimated_amount"));
        BigDecimal planBudget = BigDecimal.ZERO;
        BigDecimal contractAmount = BigDecimal.ZERO;
        BigDecimal paidAmount = BigDecimal.ZERO;

        UUID planId = parseUuid(apply.get("purchase_plan_id"));
        if (planId != null) {
            var plans = jdbc.queryForList(
                    "SELECT total_budget FROM purchase_plan WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                    planId);
            if (!plans.isEmpty()) planBudget = toDecimal(plans.get(0).get("total_budget"));
        }
        String chainNo = str(apply.get("chain_no"));
        List<UUID> contractIds = resolveContractIds(jdbc, planId, chainNo);
        for (UUID cid : contractIds) {
            var crows = jdbc.queryForList(
                    "SELECT contract_amount, paid_amount FROM purchase_contract WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null),
                    cid);
            if (!crows.isEmpty()) {
                contractAmount = contractAmount.add(toDecimal(crows.get(0).get("contract_amount")));
                paidAmount = paidAmount.add(toDecimal(crows.get(0).get("paid_amount")));
            }
        }
        row.put("plan_budget", planBudget);
        row.put("contract_amount", contractAmount);
        row.put("paid_amount", paidAmount);
        BigDecimal base = estimated != null ? estimated : planBudget;
        row.put("amount_gap", base.subtract(paidAmount));
        return row;
    }

    private static Map<String, Object> item(String code, String label, Boolean ok) {
        return item(code, label, ok, null);
    }

    private static Map<String, Object> item(String code, String label, Boolean ok, String skipReason) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("label", label);
        if (ok == null) {
            m.put("status", "skipped");
            m.put("status_label", "暂不检查");
            m.put("hint", skipReason);
        } else if (ok) {
            m.put("status", "ok");
            m.put("status_label", "已齐");
        } else {
            m.put("status", "missing");
            m.put("status_label", "缺失");
        }
        return m;
    }

    private static int countBizDocs(JdbcTemplate jdbc, String entityType, UUID entityId) {
        if (entityId == null) return 0;
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM biz_doc_file
                WHERE entity_type = ? AND entity_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_doc_file", null),
                Integer.class, entityType, entityId);
        return n == null ? 0 : n;
    }

    private static List<UUID> resolveContractIds(JdbcTemplate jdbc, UUID planId, String chainNo) {
        LinkedHashSet<UUID> ids = new LinkedHashSet<>();
        if (chainNo != null && !chainNo.isBlank()) {
            var rows = jdbc.queryForList(
                    "SELECT id FROM purchase_contract WHERE business_chain_no = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null),
                    chainNo);
            for (Map<String, Object> r : rows) {
                UUID id = parseUuid(r.get("id"));
                if (id != null) ids.add(id);
            }
        }
        if (planId != null) {
            var projects = jdbc.queryForList(
                    "SELECT id FROM purchase_project WHERE plan_id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null),
                    planId);
            for (Map<String, Object> p : projects) {
                UUID projectId = parseUuid(p.get("id"));
                if (projectId == null) continue;
                var rows = jdbc.queryForList(
                        "SELECT id FROM purchase_contract WHERE project_id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null),
                        projectId);
                for (Map<String, Object> r : rows) {
                    UUID id = parseUuid(r.get("id"));
                    if (id != null) ids.add(id);
                }
            }
        }
        return new ArrayList<>(ids);
    }

    private static List<UUID> resolveAcceptanceIds(JdbcTemplate jdbc, String chainNo, List<UUID> contractIds) {
        LinkedHashSet<UUID> ids = new LinkedHashSet<>();
        if (chainNo != null && !chainNo.isBlank()) {
            var rows = jdbc.queryForList(
                    "SELECT id FROM purchase_acceptance WHERE business_chain_no = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null),
                    chainNo);
            for (Map<String, Object> r : rows) {
                UUID id = parseUuid(r.get("id"));
                if (id != null) ids.add(id);
            }
        }
        for (UUID cid : contractIds) {
            var rows = jdbc.queryForList(
                    "SELECT id FROM purchase_acceptance WHERE contract_id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null),
                    cid);
            for (Map<String, Object> r : rows) {
                UUID id = parseUuid(r.get("id"));
                if (id != null) ids.add(id);
            }
        }
        return new ArrayList<>(ids);
    }

    private static boolean notBlank(Object v) {
        return v != null && !String.valueOf(v).trim().isEmpty() && !"null".equalsIgnoreCase(String.valueOf(v).trim());
    }

    private static UUID parseUuid(Object raw) {
        if (raw == null) return null;
        try {
            return UUID.fromString(String.valueOf(raw).trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static String str(Object raw) {
        if (raw == null) return null;
        String s = String.valueOf(raw).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }

    private static BigDecimal toDecimal(Object v) {
        if (v == null) return BigDecimal.ZERO;
        if (v instanceof BigDecimal b) return b;
        if (v instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        try {
            return new BigDecimal(String.valueOf(v).trim());
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }
}
