package com.meis.saas.purchase.support;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

/** PUR-DOC-GAP D2/D5/D8：在途重复、控制价/集采预警（非硬拦）。 */
public final class PurchaseComplianceSupport {
    private PurchaseComplianceSupport() {}

    public static boolean isCentralizedMethod(Object method) {
        if (method == null) return false;
        String s = method.toString().trim().toLowerCase();
        return "centralized".equals(s) || "集中采购".equals(s) || "集采".equals(s);
    }

    public static boolean isTruthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        String s = v.toString().trim().toLowerCase();
        return "true".equals(s) || "1".equals(s) || "yes".equals(s) || "是".equals(s);
    }

    public static List<Map<String, Object>> duplicateHints(JdbcTemplate jdbc, Object deptId,
                                                           Collection<String> categoryIds, UUID excludePlanId) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (deptId == null || categoryIds == null || categoryIds.isEmpty()) return out;
        List<String> cats = new ArrayList<>();
        for (String c : categoryIds) {
            if (c != null && !c.isBlank()) cats.add(c.trim());
        }
        if (cats.isEmpty()) return out;
        StringBuilder in = new StringBuilder();
        List<Object> args = new ArrayList<>();
        args.add(deptId.toString());
        for (int i = 0; i < cats.size(); i++) {
            if (i > 0) in.append(',');
            in.append("?::uuid");
            args.add(cats.get(i));
        }
        String exclude = "";
        if (excludePlanId != null) {
            exclude = " AND p.id <> ?::uuid ";
            args.add(excludePlanId.toString());
        }
        String sql = """
                SELECT DISTINCT p.id AS plan_id, p.plan_code, i.device_name, i.category_id::text AS category_id,
                       CASE
                         WHEN i.bidding_reviewed_at IS NOT NULL THEN '已进入招标'
                         WHEN i.bargain_review_result = 'passed' THEN '议价已通过'
                         ELSE '已关联合同'
                       END AS reason
                FROM purchase_plan p
                JOIN purchase_plan_item i ON i.plan_id = p.id
                WHERE p.dept_id = ?::uuid
                  AND i.category_id IN (""" + in + ")"
                + exclude
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                + """
                  AND COALESCE(p.void_status, 'normal') <> 'voided'
                  AND (
                    i.bidding_reviewed_at IS NOT NULL
                    OR i.bargain_review_result = 'passed'
                    OR EXISTS (
                      SELECT 1 FROM purchase_project pj
                      JOIN purchase_contract c ON c.project_id = pj.id
                      WHERE pj.plan_id = p.id
                    """
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c")
                + """
                    )
                  )
                ORDER BY p.plan_code
                """;
        return jdbc.queryForList(sql, args.toArray());
    }

    public static List<String> duplicateWarningTexts(List<Map<String, Object>> rows) {
        List<String> texts = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            texts.add(String.format("计划 %s（%s）同类设备「%s」%s",
                    Objects.toString(r.get("plan_code"), ""),
                    Objects.toString(r.get("plan_id"), ""),
                    Objects.toString(r.get("device_name"), ""),
                    Objects.toString(r.get("reason"), "在途")));
        }
        return texts;
    }

    public static List<String> controlPriceWarnings(JdbcTemplate jdbc, Object projectId, Object contractAmount) {
        List<String> warnings = new ArrayList<>();
        if (projectId == null || contractAmount == null) return warnings;
        var rows = jdbc.queryForList(
                "SELECT control_price, project_code, project_name FROM purchase_project WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null),
                projectId.toString());
        if (rows.isEmpty()) return warnings;
        Object cp = rows.get(0).get("control_price");
        if (cp == null) return warnings;
        double control = toDouble(cp);
        double amount = toDouble(contractAmount);
        if (control > 0 && amount > control) {
            warnings.add(String.format("合同金额 %.2f 超过招标控制价 %.2f（项目 %s），仅预警不拦截",
                    amount, control, Objects.toString(rows.get(0).get("project_code"), "")));
        }
        return warnings;
    }

    public static List<String> centralizedWarningsForProject(JdbcTemplate jdbc, Object projectId, Object purchaseMethod) {
        List<String> warnings = new ArrayList<>();
        if (projectId == null || isCentralizedMethod(purchaseMethod)) return warnings;
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int
                FROM purchase_plan_item i
                JOIN purchase_project pj ON pj.plan_id = i.plan_id
                WHERE pj.id = ?::uuid AND COALESCE(i.is_centralized, false) = true
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj"),
                Integer.class, projectId.toString());
        if (n != null && n > 0) {
            warnings.add("明细已标记集采目录，当前采购方式非集中采购，仅预警不拦截");
        }
        return warnings;
    }

    public static List<String> centralizedWarningsForPlanItems(List<Map<String, Object>> items, Object purchaseMethod) {
        List<String> warnings = new ArrayList<>();
        if (items == null || isCentralizedMethod(purchaseMethod)) return warnings;
        boolean any = false;
        for (Map<String, Object> item : items) {
            if (isTruthy(item.get("is_centralized"))) {
                any = true;
                break;
            }
        }
        if (any && purchaseMethod != null && !purchaseMethod.toString().isBlank()) {
            warnings.add("明细已标记集采目录，当前采购方式非集中采购，仅预警不拦截");
        }
        return warnings;
    }

    /**
     * D8：按集采目录主数据匹配明细名称/关键词，自动勾选 is_centralized，并返回命中预警文案。
     */
    public static List<String> applyCentralCatalogHints(JdbcTemplate jdbc, List<Map<String, Object>> items) {
        List<String> warnings = new ArrayList<>();
        if (items == null || items.isEmpty()) return warnings;
        var catalog = jdbc.queryForList("""
                SELECT catalog_code, catalog_name, match_keyword
                FROM purchase_central_catalog
                WHERE COALESCE(is_active, true) = true
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_central_catalog", null));
        if (catalog.isEmpty()) return warnings;
        for (Map<String, Object> item : items) {
            if (isTruthy(item.get("is_centralized"))) continue;
            String name = Objects.toString(item.get("device_name"), "").trim();
            if (name.isEmpty()) continue;
            for (Map<String, Object> c : catalog) {
                String catalogName = Objects.toString(c.get("catalog_name"), "").trim();
                String kw = Objects.toString(c.get("match_keyword"), "").trim();
                boolean hit = (!catalogName.isEmpty() && name.contains(catalogName))
                        || (!kw.isEmpty() && name.contains(kw))
                        || (!catalogName.isEmpty() && catalogName.contains(name) && name.length() >= 2);
                if (!hit) continue;
                item.put("is_centralized", true);
                warnings.add(String.format("明细「%s」命中集采目录 %s（%s），已自动标记；采购方式非集采时仅预警",
                        name,
                        Objects.toString(c.get("catalog_code"), ""),
                        catalogName));
                break;
            }
        }
        return warnings;
    }

    /** D6：履约保证金占合同金额比例低于阈值时预警。 */
    public static List<String> bondRatioWarnings(JdbcTemplate jdbc, Object contractAmount, Object performanceBond) {
        List<String> warnings = new ArrayList<>();
        double amount = toDouble(contractAmount);
        if (amount <= 0) return warnings;
        Double threshold = configNumber(jdbc, "purchase.contract.bond_ratio_warn");
        if (threshold == null || threshold <= 0) return warnings;
        double bond = toDouble(performanceBond);
        double ratio = bond / amount * 100.0;
        if (ratio + 1e-6 < threshold) {
            warnings.add(String.format(
                    "履约保证金 %.2f 约占合同金额 %.2f 的 %.2f%%，低于租户阈值 %.2f%%，仅预警不拦截",
                    bond, amount, ratio, threshold));
        }
        return warnings;
    }

    /** D7：验收不通过时提示可能触发合同违约条款。 */
    public static List<String> acceptanceFailedBreachWarnings(Object acceptanceStatus) {
        List<String> warnings = new ArrayList<>();
        if (acceptanceStatus == null) return warnings;
        if ("failed".equalsIgnoreCase(String.valueOf(acceptanceStatus).trim())) {
            warnings.add("验收结果为「验收不通过」，请按合同约定评估违约/整改责任（仅提示，不自动变更合同状态）");
        }
        return warnings;
    }

    private static Double configNumber(JdbcTemplate jdbc, String key) {
        try {
            var rows = jdbc.queryForList(
                    "SELECT config_value, value1 FROM sys_config WHERE config_key = ? LIMIT 1", key);
            if (rows.isEmpty()) return null;
            Object v = rows.get(0).get("config_value");
            if (v == null || String.valueOf(v).isBlank()) v = rows.get(0).get("value1");
            if (v == null || String.valueOf(v).isBlank()) return null;
            return Double.parseDouble(String.valueOf(v).trim());
        } catch (Exception e) {
            return null;
        }
    }

    public static double toDouble(Object v) {
        if (v == null) return 0;
        if (v instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(v.toString().trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
