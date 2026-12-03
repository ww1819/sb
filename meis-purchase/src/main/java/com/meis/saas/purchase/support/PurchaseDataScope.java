package com.meis.saas.purchase.support;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.PermissionContext;
import com.meis.saas.common.rbac.PermissionInterceptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class PurchaseDataScope {
    private PurchaseDataScope() {}

    public static void applyPlanFilter(StringBuilder where, List<Object> args, JdbcTemplate jdbc) {
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        if (ctx == null) return;
        String scope = ctx.getDataScope();
        if (scope == null || "all".equals(scope)) return;
        if ("self".equals(scope) && ctx.getUserId() != null) {
            where.append(" AND p.applicant_id = ?::uuid ");
            args.add(UUID.fromString(ctx.getUserId()));
            return;
        }
        if ("dept".equals(scope) && ctx.getUserId() != null) {
            where.append(" AND p.dept_id = (SELECT dept_id FROM sys_user WHERE id = ?::uuid"
                    + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null) + ") ");
            args.add(UUID.fromString(ctx.getUserId()));
            return;
        }
        if ("custom".equals(scope) && ctx.getDeptIds() != null && !ctx.getDeptIds().isEmpty()) {
            appendDeptIn(where, args, "p.dept_id", ctx.getDeptIds());
        }
    }

    public static void applyProjectFilter(StringBuilder where, List<Object> args, JdbcTemplate jdbc) {
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        if (ctx == null) return;
        String scope = ctx.getDataScope();
        if (scope == null || "all".equals(scope)) return;
        if ("self".equals(scope) && ctx.getUserId() != null) {
            where.append("""
                 AND pj.plan_id IN (
                   SELECT pl.id FROM purchase_plan pl
                   WHERE pl.applicant_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + """
                 ) """);
            args.add(UUID.fromString(ctx.getUserId()));
            return;
        }
        if ("dept".equals(scope) && ctx.getUserId() != null) {
            where.append("""
                 AND pj.plan_id IN (
                   SELECT pl.id FROM purchase_plan pl
                   WHERE pl.dept_id = (SELECT dept_id FROM sys_user WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null) + ")"
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + """
                 ) """);
            args.add(UUID.fromString(ctx.getUserId()));
            return;
        }
        if ("custom".equals(scope) && ctx.getDeptIds() != null && !ctx.getDeptIds().isEmpty()) {
            where.append(" AND pj.plan_id IN (SELECT pl.id FROM purchase_plan pl WHERE 1=1 "
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + " AND ");
            appendDeptIn(where, args, "pl.dept_id", ctx.getDeptIds());
            where.append(") ");
        }
    }

    /** 合同：经项目→计划收窄。 */
    public static void applyContractFilter(StringBuilder where, List<Object> args, JdbcTemplate jdbc) {
        applyViaProjectPlan(where, args, jdbc, "c.project_id");
    }

    /** 验收：经合同→项目→计划收窄。 */
    public static void applyAcceptanceFilter(StringBuilder where, List<Object> args, JdbcTemplate jdbc) {
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        if (ctx == null) return;
        String scope = ctx.getDataScope();
        if (scope == null || "all".equals(scope)) return;
        if ("self".equals(scope) && ctx.getUserId() != null) {
            where.append("""
                 AND EXISTS (
                   SELECT 1 FROM purchase_contract c2
                   JOIN purchase_project pj ON pj.id = c2.project_id
                   JOIN purchase_plan pl ON pl.id = pj.plan_id
                   WHERE c2.id = a.contract_id AND pl.applicant_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c2")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + """
                 ) """);
            args.add(UUID.fromString(ctx.getUserId()));
            return;
        }
        if ("dept".equals(scope) && ctx.getUserId() != null) {
            where.append("""
                 AND EXISTS (
                   SELECT 1 FROM purchase_contract c2
                   JOIN purchase_project pj ON pj.id = c2.project_id
                   JOIN purchase_plan pl ON pl.id = pj.plan_id
                   WHERE c2.id = a.contract_id AND pl.dept_id = (
                     SELECT dept_id FROM sys_user WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null) + ")"
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c2")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + """
                 ) """);
            args.add(UUID.fromString(ctx.getUserId()));
            return;
        }
        if ("custom".equals(scope) && ctx.getDeptIds() != null && !ctx.getDeptIds().isEmpty()) {
            where.append("""
                 AND EXISTS (
                   SELECT 1 FROM purchase_contract c2
                   JOIN purchase_project pj ON pj.id = c2.project_id
                   JOIN purchase_plan pl ON pl.id = pj.plan_id
                   WHERE c2.id = a.contract_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c2")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + " AND ");
            appendDeptIn(where, args, "pl.dept_id", ctx.getDeptIds());
            where.append(") ");
        }
    }

    private static void applyViaProjectPlan(StringBuilder where, List<Object> args, JdbcTemplate jdbc,
                                            String projectIdExpr) {
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        if (ctx == null) return;
        String scope = ctx.getDataScope();
        if (scope == null || "all".equals(scope)) return;
        if ("self".equals(scope) && ctx.getUserId() != null) {
            where.append("""
                 AND EXISTS (
                   SELECT 1 FROM purchase_project pj
                   JOIN purchase_plan pl ON pl.id = pj.plan_id
                   WHERE pj.id = """).append(projectIdExpr).append("""
                   AND pl.applicant_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + """
                 ) """);
            args.add(UUID.fromString(ctx.getUserId()));
            return;
        }
        if ("dept".equals(scope) && ctx.getUserId() != null) {
            where.append("""
                 AND EXISTS (
                   SELECT 1 FROM purchase_project pj
                   JOIN purchase_plan pl ON pl.id = pj.plan_id
                   WHERE pj.id = """).append(projectIdExpr).append("""
                   AND pl.dept_id = (SELECT dept_id FROM sys_user WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null) + ")"
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + """
                 ) """);
            args.add(UUID.fromString(ctx.getUserId()));
            return;
        }
        if ("custom".equals(scope) && ctx.getDeptIds() != null && !ctx.getDeptIds().isEmpty()) {
            where.append("""
                 AND EXISTS (
                   SELECT 1 FROM purchase_project pj
                   JOIN purchase_plan pl ON pl.id = pj.plan_id
                   WHERE pj.id = """).append(projectIdExpr)
                    .append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj"))
                    .append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl"))
                    .append(" AND ");
            appendDeptIn(where, args, "pl.dept_id", ctx.getDeptIds());
            where.append(") ");
        }
    }

    private static void appendDeptIn(StringBuilder where, List<Object> args, String col, List<String> deptIds) {
        List<String> ids = new ArrayList<>(deptIds);
        if (ids.isEmpty()) return;
        where.append(col).append(" IN (");
        where.append(String.join(",", ids.stream().map(d -> "?::uuid").toList()));
        where.append(") ");
        ids.forEach(args::add);
    }
}
