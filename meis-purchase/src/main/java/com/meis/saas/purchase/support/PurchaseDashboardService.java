package com.meis.saas.purchase.support;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

public final class PurchaseDashboardService {
    private PurchaseDashboardService() {}

    public static Map<String, Object> buildStats(JdbcTemplate jdbc) {
        Map<String, Object> data = new LinkedHashMap<>();

        long planTotal = countPlan(jdbc, " AND p.is_active IS NOT FALSE ");
        long planPending = countPlan(jdbc, " AND p.approval_status = 'pending' ");
        long planApproved = countPlan(jdbc, " AND p.approval_status = 'approved' ");
        long projectTotal = countProject(jdbc, " WHERE 1=1 ");
        long projectBidding = countProject(jdbc, " WHERE status = 'bidding' ");
        long projectAwarded = countProject(jdbc, " WHERE status = 'awarded' ");
        long contractActive = countContract(jdbc, " WHERE status = 'active' ");
        long contractCompleted = countContract(jdbc, " WHERE status = 'completed' ");
        long acceptancePending = countAcceptance(jdbc, " WHERE acceptance_status = 'pending' ");
        long acceptancePassed = countAcceptance(jdbc, " WHERE acceptance_status = 'passed' ");
        long entryDraft = countEntry(jdbc, " WHERE status = 'draft' ");
        long entryDone = countEntry(jdbc, " WHERE status != 'draft' ");

        data.put("planTotal", planTotal);
        data.put("planPending", planPending);
        data.put("planApproved", planApproved);
        data.put("projectTotal", projectTotal);
        data.put("projectBidding", projectBidding);
        data.put("projectAwarded", projectAwarded);
        data.put("contractActive", contractActive);
        data.put("contractCompleted", contractCompleted);
        data.put("acceptancePending", acceptancePending);
        data.put("entryDraft", entryDraft);

        data.put("overBudgetCount", countScoped(jdbc, """
            SELECT COUNT(*) FROM purchase_project pj
            JOIN purchase_plan p ON p.id = pj.plan_id
            WHERE p.total_budget > 0 AND pj.total_amount > p.total_budget
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"), "plan"));
        data.put("overdueContractCount", countContract(jdbc, """
            WHERE delivery_deadline < CURRENT_DATE AND acceptance_status != 'passed'
            """));
        data.put("paymentPendingAmount", sumScoped(jdbc, """
            SELECT COALESCE(SUM(cp.payment_amount), 0) FROM contract_payment cp
            JOIN purchase_contract c ON c.id = cp.contract_id
            WHERE cp.status = 'pending'
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", "cp")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c"), "contract"));
        data.put("paymentProgressAvg", avgScoped(jdbc, """
            SELECT AVG(c.payment_progress) FROM purchase_contract c
            WHERE c.contract_amount > 0
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c"), "contract"));

        double totalBudget = sumPlan(jdbc, " AND p.is_active IS NOT FALSE ");
        double totalContract = sumScoped(jdbc, """
            SELECT COALESCE(SUM(c.contract_amount),0) FROM purchase_contract c
            JOIN purchase_project pj ON pj.id = c.project_id
            WHERE 1=1
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj"), "contract");
        data.put("totalBudget", totalBudget);
        data.put("totalContractAmount", totalContract);
        data.put("executionRate", totalBudget > 0 ? Math.round(totalContract / totalBudget * 1000) / 10.0 : 0);
        data.put("planConversionRate", planTotal > 0 ? Math.round(planApproved * 1000.0 / planTotal) / 10.0 : 0);

        data.put("funnel", List.of(
                Map.of("name", "采购计划", "value", planTotal),
                Map.of("name", "已批计划", "value", planApproved),
                Map.of("name", "采购项目", "value", projectTotal),
                Map.of("name", "生效合同", "value", contractActive),
                Map.of("name", "验收通过", "value", acceptancePassed),
                Map.of("name", "已入库", "value", entryDone)
        ));

        data.put("planStatusChart", listScoped(jdbc, """
            SELECT p.approval_status AS name, COUNT(*) AS value
            FROM purchase_plan p WHERE p.is_active IS NOT FALSE
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"),
                " GROUP BY p.approval_status", "plan"));
        data.put("projectStatusChart", listScoped(jdbc, """
            SELECT pj.status AS name, COUNT(*) AS value FROM purchase_project pj WHERE 1=1
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj"),
                " GROUP BY pj.status", "project"));

        StringBuilder budgetWhere = new StringBuilder(" WHERE p.is_active IS NOT FALSE ");
        budgetWhere.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"));
        List<Object> budgetArgs = new ArrayList<>();
        PurchaseDataScope.applyPlanFilter(budgetWhere, budgetArgs, jdbc);
        data.put("budgetTopPlans", jdbc.queryForList("""
            SELECT p.plan_code AS name, COALESCE(p.total_budget,0) AS budget,
                   COALESCE(SUM(pc.contract_amount),0) AS contracted
            FROM purchase_plan p
            LEFT JOIN purchase_project pj ON pj.plan_id = p.id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
            LEFT JOIN purchase_contract pc ON pc.project_id = pj.id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc")
                + budgetWhere + """
            GROUP BY p.id, p.plan_code, p.total_budget
            ORDER BY p.total_budget DESC NULLS LAST LIMIT 8
            """, budgetArgs.toArray()));

        StringBuilder pipeWhere = new StringBuilder(" WHERE pl.is_active IS NOT FALSE ");
        pipeWhere.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl"));
        List<Object> pipeArgs = new ArrayList<>();
        // reuse plan filter with alias pl
        applyPlanAlias(pipeWhere, pipeArgs, jdbc, "pl");
        data.put("pipeline", jdbc.queryForList("""
            SELECT pl.plan_code, pl.business_chain_no, pl.approval_status AS plan_status,
                   pj.project_code, pj.status AS project_status,
                   pc.contract_code, pc.approval_status AS contract_status, pc.payment_progress,
                   pa.acceptance_no, pa.acceptance_status,
                   de.entry_no, de.status AS entry_status
            FROM purchase_plan pl
            LEFT JOIN purchase_project pj ON pj.plan_id = pl.id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
            LEFT JOIN purchase_contract pc ON pc.project_id = pj.id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc") + """
            LEFT JOIN purchase_acceptance pa ON pa.contract_id = pc.id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "pa") + """
            LEFT JOIN device_entry de ON de.contract_id = pc.id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", "de")
                + pipeWhere + """
            ORDER BY pl.created_at DESC LIMIT 20
            """, pipeArgs.toArray()));

        PurchaseAlertService.scanAndNotify(jdbc);
        data.put("alerts", PurchaseAlertService.listActive(jdbc));
        return data;
    }

    private static void applyPlanAlias(StringBuilder where, List<Object> args, JdbcTemplate jdbc, String alias) {
        // temporarily map via applyPlanFilter by rewriting p. → alias.
        StringBuilder tmp = new StringBuilder();
        List<Object> tmpArgs = new ArrayList<>();
        PurchaseDataScope.applyPlanFilter(tmp, tmpArgs, jdbc);
        String sql = tmp.toString().replace("p.", alias + ".");
        where.append(sql);
        args.addAll(tmpArgs);
    }

    private static long countPlan(JdbcTemplate jdbc, String extra) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ").append(extra);
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"));
        List<Object> args = new ArrayList<>();
        PurchaseDataScope.applyPlanFilter(where, args, jdbc);
        return count(jdbc, "SELECT COUNT(*) FROM purchase_plan p" + where, args);
    }

    private static double sumPlan(JdbcTemplate jdbc, String extra) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ").append(extra);
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"));
        List<Object> args = new ArrayList<>();
        PurchaseDataScope.applyPlanFilter(where, args, jdbc);
        return sum(jdbc, "SELECT COALESCE(SUM(p.total_budget),0) FROM purchase_plan p" + where, args);
    }

    private static long countProject(JdbcTemplate jdbc, String whereStart) {
        StringBuilder where = new StringBuilder(whereStart);
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj"));
        List<Object> args = new ArrayList<>();
        PurchaseDataScope.applyProjectFilter(where, args, jdbc);
        return count(jdbc, "SELECT COUNT(*) FROM purchase_project pj" + where, args);
    }

    private static long countContract(JdbcTemplate jdbc, String whereStart) {
        StringBuilder where = new StringBuilder(whereStart);
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c"));
        List<Object> args = new ArrayList<>();
        PurchaseDataScope.applyContractFilter(where, args, jdbc);
        return count(jdbc, "SELECT COUNT(*) FROM purchase_contract c" + where, args);
    }

    private static long countAcceptance(JdbcTemplate jdbc, String whereStart) {
        StringBuilder where = new StringBuilder(whereStart);
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a"));
        List<Object> args = new ArrayList<>();
        PurchaseDataScope.applyAcceptanceFilter(where, args, jdbc);
        return count(jdbc, "SELECT COUNT(*) FROM purchase_acceptance a" + where, args);
    }

    private static long countEntry(JdbcTemplate jdbc, String whereStart) {
        StringBuilder where = new StringBuilder(whereStart.replace("status", "de.status"));
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", "de"));
        List<Object> args = new ArrayList<>();
        where.append("""
             AND EXISTS (
               SELECT 1 FROM purchase_contract c
               JOIN purchase_project pj ON pj.id = c.project_id
               JOIN purchase_plan p ON p.id = pj.plan_id
               WHERE c.id = de.contract_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"));
        StringBuilder planPart = new StringBuilder();
        List<Object> planArgs = new ArrayList<>();
        PurchaseDataScope.applyPlanFilter(planPart, planArgs, jdbc);
        where.append(planPart);
        where.append(") ");
        args.addAll(planArgs);
        return count(jdbc, "SELECT COUNT(*) FROM device_entry de" + where, args);
    }

    private static long countScoped(JdbcTemplate jdbc, String sql, String mode) {
        StringBuilder where = new StringBuilder();
        List<Object> args = new ArrayList<>();
        if ("plan".equals(mode)) PurchaseDataScope.applyPlanFilter(where, args, jdbc);
        else if ("project".equals(mode)) PurchaseDataScope.applyProjectFilter(where, args, jdbc);
        else if ("contract".equals(mode)) PurchaseDataScope.applyContractFilter(where, args, jdbc);
        return count(jdbc, sql + where, args);
    }

    private static double sumScoped(JdbcTemplate jdbc, String sql, String mode) {
        StringBuilder where = new StringBuilder();
        List<Object> args = new ArrayList<>();
        if ("plan".equals(mode)) PurchaseDataScope.applyPlanFilter(where, args, jdbc);
        else if ("project".equals(mode)) PurchaseDataScope.applyProjectFilter(where, args, jdbc);
        else if ("contract".equals(mode)) PurchaseDataScope.applyContractFilter(where, args, jdbc);
        return sum(jdbc, sql + where, args);
    }

    private static double avgScoped(JdbcTemplate jdbc, String sql, String mode) {
        StringBuilder where = new StringBuilder();
        List<Object> args = new ArrayList<>();
        if ("contract".equals(mode)) PurchaseDataScope.applyContractFilter(where, args, jdbc);
        return avg(jdbc, sql + where, args);
    }

    private static List<Map<String, Object>> listScoped(JdbcTemplate jdbc, String sql, String groupBy, String mode) {
        StringBuilder where = new StringBuilder();
        List<Object> args = new ArrayList<>();
        if ("plan".equals(mode)) PurchaseDataScope.applyPlanFilter(where, args, jdbc);
        else if ("project".equals(mode)) PurchaseDataScope.applyProjectFilter(where, args, jdbc);
        return jdbc.queryForList(sql + where + groupBy, args.toArray());
    }

    private static long count(JdbcTemplate jdbc, String sql, List<Object> args) {
        Long v = jdbc.queryForObject(sql, Long.class, args.toArray());
        return v != null ? v : 0;
    }

    private static double sum(JdbcTemplate jdbc, String sql, List<Object> args) {
        Double v = jdbc.queryForObject(sql, Double.class, args.toArray());
        return v != null ? v : 0;
    }

    private static double avg(JdbcTemplate jdbc, String sql, List<Object> args) {
        Double v = jdbc.queryForObject(sql, Double.class, args.toArray());
        return v != null ? Math.round(v * 10) / 10.0 : 0;
    }
}
