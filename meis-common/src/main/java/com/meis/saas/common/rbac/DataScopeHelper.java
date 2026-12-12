package com.meis.saas.common.rbac;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 数据范围过滤（SYS-B-02 / Q-06）。
 * <p>优先使用 {@link #append} 参数化拼接；旧 {@link #clause} 保留兼容，但 {@code dept} 模式
 * 在拦截器未填 {@code deptId} 时可能无效，新代码勿再依赖。</p>
 */
public final class DataScopeHelper {
    private DataScopeHelper() {}

    /**
     * 按当前权限上下文追加过滤条件。
     *
     * @param userCol 本人字段（如 reporter_id / created_by）；self 时使用；可空则 self 回落为本科室
     * @param deptCol 科室字段（如 d.dept_id / report_dept_id）；dept/custom/self-回落时使用
     */
    public static void append(StringBuilder where, List<Object> args, JdbcTemplate jdbc,
                              String userCol, String deptCol) {
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        if (ctx == null) return;
        String scope = ctx.getDataScope();
        if (scope == null || scope.isBlank() || "all".equals(scope)) return;

        if ("self".equals(scope) && ctx.getUserId() != null) {
            if (userCol != null && !userCol.isBlank()) {
                where.append(" AND ").append(userCol).append(" = ?::uuid ");
                args.add(UUID.fromString(ctx.getUserId()));
                return;
            }
            // 无本人列时：按用户所属科室收窄（台账列表等）
            if (deptCol != null && !deptCol.isBlank()) {
                appendUserDeptEquals(where, args, jdbc, deptCol, ctx.getUserId());
            }
            return;
        }

        if ("dept".equals(scope) && ctx.getUserId() != null && deptCol != null && !deptCol.isBlank()) {
            if (ctx.getDeptId() != null && !ctx.getDeptId().isBlank()) {
                where.append(" AND ").append(deptCol).append(" = ?::uuid ");
                args.add(UUID.fromString(ctx.getDeptId()));
                return;
            }
            appendUserDeptEquals(where, args, jdbc, deptCol, ctx.getUserId());
            return;
        }

        if ("custom".equals(scope) && deptCol != null && !deptCol.isBlank()
                && ctx.getDeptIds() != null && !ctx.getDeptIds().isEmpty()) {
            List<String> ids = new ArrayList<>(ctx.getDeptIds());
            where.append(" AND ").append(deptCol).append(" IN (");
            where.append(ids.stream().map(d -> "?::uuid").collect(Collectors.joining(",")));
            where.append(") ");
            ids.forEach(args::add);
        }
    }

    /**
     * 多科室列 OR（调拨转入/转出等）。self 仍优先 userCol。
     */
    public static void appendAnyDept(StringBuilder where, List<Object> args, JdbcTemplate jdbc,
                                     String userCol, String... deptCols) {
        if (deptCols == null || deptCols.length == 0) {
            append(where, args, jdbc, userCol, null);
            return;
        }
        if (deptCols.length == 1) {
            append(where, args, jdbc, userCol, deptCols[0]);
            return;
        }
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        if (ctx == null) return;
        String scope = ctx.getDataScope();
        if (scope == null || scope.isBlank() || "all".equals(scope)) return;

        if ("self".equals(scope) && ctx.getUserId() != null) {
            if (userCol != null && !userCol.isBlank()) {
                where.append(" AND ").append(userCol).append(" = ?::uuid ");
                args.add(UUID.fromString(ctx.getUserId()));
                return;
            }
            where.append(" AND (");
            for (int i = 0; i < deptCols.length; i++) {
                if (i > 0) where.append(" OR ");
                where.append(deptCols[i]).append(" = (SELECT dept_id FROM sys_user WHERE id = ?::uuid")
                        .append(SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null)).append(")");
                args.add(UUID.fromString(ctx.getUserId()));
            }
            where.append(") ");
            return;
        }

        if ("dept".equals(scope) && ctx.getUserId() != null) {
            UUID deptArg = null;
            if (ctx.getDeptId() != null && !ctx.getDeptId().isBlank()) {
                deptArg = UUID.fromString(ctx.getDeptId());
            }
            where.append(" AND (");
            for (int i = 0; i < deptCols.length; i++) {
                if (i > 0) where.append(" OR ");
                if (deptArg != null) {
                    where.append(deptCols[i]).append(" = ?::uuid");
                    args.add(deptArg);
                } else {
                    where.append(deptCols[i]).append(" = (SELECT dept_id FROM sys_user WHERE id = ?::uuid")
                            .append(SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null)).append(")");
                    args.add(UUID.fromString(ctx.getUserId()));
                }
            }
            where.append(") ");
            return;
        }

        if ("custom".equals(scope) && ctx.getDeptIds() != null && !ctx.getDeptIds().isEmpty()) {
            List<String> ids = new ArrayList<>(ctx.getDeptIds());
            String in = ids.stream().map(d -> "?::uuid").collect(Collectors.joining(","));
            where.append(" AND (");
            for (int i = 0; i < deptCols.length; i++) {
                if (i > 0) where.append(" OR ");
                where.append(deptCols[i]).append(" IN (").append(in).append(")");
                ids.forEach(args::add);
            }
            where.append(") ");
        }
    }

    /**
     * 通用表 page/list/export 的 DataScope 约定（SYS-B-02）。
     * 未登记的表不追加（避免误伤字典/主数据）。
     */
    public static void appendForTable(JdbcTemplate jdbc, String table,
                                      StringBuilder where, List<Object> args) {
        if (table == null || table.isBlank()) return;
        switch (table) {
            case "medical_device" -> append(where, args, jdbc, null, "dept_id");
            case "department" -> append(where, args, jdbc, null, "id");
            case "sys_user" -> append(where, args, jdbc, "id", "dept_id");
            case "asset_transfer" -> appendAnyDept(where, args, jdbc, "applicant_id", "from_dept_id", "to_dept_id");
            case "device_scrap" -> append(where, args, jdbc, "applicant_id", null);
            case "device_outbound", "device_return", "inventory_check" ->
                    append(where, args, jdbc, "created_by", "dept_id");
            case "device_entry", "device_goods_return" ->
                    append(where, args, jdbc, "created_by", null);
            case "device_warranty" -> append(where, args, jdbc, "created_by", null);
            case "finance_asset_sync_batch" -> append(where, args, jdbc, "created_by", null);
            case "repair_workorder" -> appendRepair(where, args, jdbc);
            case "power_tag", "power_device_status", "power_monitor_record" ->
                    append(where, args, jdbc, null,
                            "(SELECT d.dept_id FROM medical_device d WHERE d.id = device_id)");
            // SYS-B-02：无 dept_id 的通用 page/list/export 旁路收窄（镜像专用 Controller）
            case "shared_device_loan" ->
                    append(where, args, jdbc, "applicant_id", "from_dept_id");
            case "shared_device_return" ->
                    append(where, args, jdbc, "applicant_id",
                            "(SELECT l.from_dept_id FROM shared_device_loan l WHERE l.id = loan_id)");
            case "shared_device_fee" ->
                    append(where, args, jdbc,
                            "(SELECT l.applicant_id FROM shared_device_loan l WHERE l.id = loan_id)",
                            "(SELECT l.from_dept_id FROM shared_device_loan l WHERE l.id = loan_id)");
            case "device_license", "device_training_auth", "device_accessory", "external_asset_disposition" ->
                    append(where, args, jdbc, "created_by",
                            "(SELECT dept_id FROM medical_device md WHERE md.id = device_id)");
            case "risk_assessment" ->
                    append(where, args, jdbc, "assessor_id",
                            "(SELECT dept_id FROM medical_device md WHERE md.id = device_id"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "md")
                                    + ")");
            case "purchase_project" -> appendPurchaseProject(where, args, jdbc);
            case "purchase_contract" -> appendPurchaseContract(where, args, jdbc);
            case "purchase_acceptance" -> appendPurchaseAcceptance(where, args, jdbc);
            case "device_archive_file" ->
                    append(where, args, jdbc, "created_by",
                            "(SELECT dept_id FROM medical_device md WHERE md.id = device_id)");
            case "maintenance_execution", "pm_execution" ->
                    append(where, args, jdbc, "COALESCE(assigned_user_id, created_by)",
                            execItemDeptSubquery(jdbc, table));
            case "inspection_execution", "metrology_execution" ->
                    append(where, args, jdbc, "COALESCE(assigned_inspector_id, created_by)",
                            execItemDeptSubquery(jdbc, table));
            default -> {
                // 有 dept_id 的业务表兜底（不含纯主数据树）
                if (TableColumnCacheSafe.hasDeptId(jdbc, table)
                        && !MASTER_DATA_NO_SCOPE.contains(table)) {
                    String userCol = TableColumnCacheSafe.hasCreatedBy(jdbc, table) ? "created_by" : null;
                    append(where, args, jdbc, userCol, "dept_id");
                }
            }
        }
    }

    private static final Set<String> MASTER_DATA_NO_SCOPE = Set.of(
            "campus", "warehouse", "manufacturer", "supplier", "asset_category",
            "finance_category", "medical_device_category", "sys_role", "sys_menu",
            "sys_dict_type", "sys_dict_item", "sys_config"
    );

    /** 避免 DataScopeHelper 硬依赖 TableColumnCache 循环；失败则跳过兜底。 */
    private static final class TableColumnCacheSafe {
        static boolean hasDeptId(JdbcTemplate jdbc, String table) {
            try {
                return com.meis.saas.common.persistence.TableColumnCache.hasColumn(jdbc, table, "dept_id");
            } catch (Exception e) {
                return false;
            }
        }

        static boolean hasCreatedBy(JdbcTemplate jdbc, String table) {
            try {
                return com.meis.saas.common.persistence.TableColumnCache.hasColumn(jdbc, table, "created_by");
            } catch (Exception e) {
                return false;
            }
        }
    }

    /** 通用表无别名：执行头 → 明细首行科室（对齐专用 ExecutionController）。 */
    private static String execItemDeptSubquery(JdbcTemplate jdbc, String execTable) {
        String itemTable = execTable + "_item";
        return "(SELECT ei.dept_id FROM " + itemTable + " ei WHERE ei.execution_id = " + execTable + ".id"
                + SoftDeleteSupport.notDeletedClause(jdbc, itemTable, "ei")
                + " LIMIT 1)";
    }

    /** 采购项目：经 plan_id → purchase_plan（镜像 PurchaseDataScope.applyProjectFilter，无别名）。 */
    private static void appendPurchaseProject(StringBuilder where, List<Object> args, JdbcTemplate jdbc) {
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        if (ctx == null) return;
        String scope = ctx.getDataScope();
        if (scope == null || scope.isBlank() || "all".equals(scope)) return;
        if ("self".equals(scope) && ctx.getUserId() != null) {
            where.append("""
                     AND plan_id IN (
                       SELECT pl.id FROM purchase_plan pl
                       WHERE pl.applicant_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + """
                     ) """);
            args.add(UUID.fromString(ctx.getUserId()));
            return;
        }
        if ("dept".equals(scope) && ctx.getUserId() != null) {
            where.append("""
                     AND plan_id IN (
                       SELECT pl.id FROM purchase_plan pl
                       WHERE pl.dept_id = (SELECT dept_id FROM sys_user WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null) + ")"
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + """
                     ) """);
            args.add(UUID.fromString(ctx.getUserId()));
            return;
        }
        if ("custom".equals(scope) && ctx.getDeptIds() != null && !ctx.getDeptIds().isEmpty()) {
            List<String> ids = new ArrayList<>(ctx.getDeptIds());
            where.append(" AND plan_id IN (SELECT pl.id FROM purchase_plan pl WHERE 1=1 ")
                    .append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl"))
                    .append(" AND pl.dept_id IN (")
                    .append(ids.stream().map(d -> "?::uuid").collect(Collectors.joining(",")))
                    .append(")) ");
            ids.forEach(args::add);
        }
    }

    /** 采购合同：经 project → plan（镜像 PurchaseDataScope.applyContractFilter）。 */
    private static void appendPurchaseContract(StringBuilder where, List<Object> args, JdbcTemplate jdbc) {
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        if (ctx == null) return;
        String scope = ctx.getDataScope();
        if (scope == null || scope.isBlank() || "all".equals(scope)) return;
        if ("self".equals(scope) && ctx.getUserId() != null) {
            where.append("""
                     AND EXISTS (
                       SELECT 1 FROM purchase_project pj
                       JOIN purchase_plan pl ON pl.id = pj.plan_id
                       WHERE pj.id = project_id AND pl.applicant_id = ?::uuid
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
                       WHERE pj.id = project_id AND pl.dept_id = (
                         SELECT dept_id FROM sys_user WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null) + ")"
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + """
                     ) """);
            args.add(UUID.fromString(ctx.getUserId()));
            return;
        }
        if ("custom".equals(scope) && ctx.getDeptIds() != null && !ctx.getDeptIds().isEmpty()) {
            List<String> ids = new ArrayList<>(ctx.getDeptIds());
            where.append("""
                     AND EXISTS (
                       SELECT 1 FROM purchase_project pj
                       JOIN purchase_plan pl ON pl.id = pj.plan_id
                       WHERE pj.id = project_id
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl")
                    + " AND pl.dept_id IN ("
                    + ids.stream().map(d -> "?::uuid").collect(Collectors.joining(","))
                    + ")) ");
            ids.forEach(args::add);
        }
    }

    /** 采购验收：经合同→项目→计划（镜像 PurchaseDataScope.applyAcceptanceFilter）。 */
    private static void appendPurchaseAcceptance(StringBuilder where, List<Object> args, JdbcTemplate jdbc) {
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        if (ctx == null) return;
        String scope = ctx.getDataScope();
        if (scope == null || scope.isBlank() || "all".equals(scope)) return;
        if ("self".equals(scope) && ctx.getUserId() != null) {
            where.append("""
                     AND EXISTS (
                       SELECT 1 FROM purchase_contract c2
                       JOIN purchase_project pj ON pj.id = c2.project_id
                       JOIN purchase_plan pl ON pl.id = pj.plan_id
                       WHERE c2.id = contract_id AND pl.applicant_id = ?::uuid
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
                       WHERE c2.id = contract_id AND pl.dept_id = (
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
            List<String> ids = new ArrayList<>(ctx.getDeptIds());
            where.append("""
                     AND EXISTS (
                       SELECT 1 FROM purchase_contract c2
                       JOIN purchase_project pj ON pj.id = c2.project_id
                       JOIN purchase_plan pl ON pl.id = pj.plan_id
                       WHERE c2.id = contract_id
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c2")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl")
                    + " AND pl.dept_id IN ("
                    + ids.stream().map(d -> "?::uuid").collect(Collectors.joining(","))
                    + ")) ");
            ids.forEach(args::add);
        }
    }

    /** 维修工单：self = 报修人或派工人；dept/custom = 报修科室。 */
    public static void appendRepair(StringBuilder where, List<Object> args, JdbcTemplate jdbc) {
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        if (ctx == null) return;
        String scope = ctx.getDataScope();
        if (scope == null || scope.isBlank() || "all".equals(scope)) return;

        if ("self".equals(scope) && ctx.getUserId() != null) {
            where.append(" AND (reporter_id = ?::uuid OR assigned_user_id = ?::uuid) ");
            UUID uid = UUID.fromString(ctx.getUserId());
            args.add(uid);
            args.add(uid);
            return;
        }
        append(where, args, jdbc, null, "report_dept_id");
    }

    private static void appendUserDeptEquals(StringBuilder where, List<Object> args,
                                             JdbcTemplate jdbc, String deptCol, String userId) {
        where.append(" AND ").append(deptCol).append(" = (SELECT dept_id FROM sys_user WHERE id = ?::uuid")
                .append(SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null))
                .append(") ");
        args.add(UUID.fromString(userId));
    }

    /** @deprecated 新代码请用 {@link #append}；dept 依赖 ctx.deptId，常未赋值。 */
    @Deprecated
    public static String clause(PermissionContext ctx, String userCol, String deptCol) {
        if (ctx == null || "all".equals(ctx.getDataScope())) return "1=1";
        if ("self".equals(ctx.getDataScope()) && ctx.getUserId() != null) {
            return userCol + " = '" + ctx.getUserId() + "'::uuid";
        }
        if ("dept".equals(ctx.getDataScope()) && ctx.getDeptId() != null) {
            return deptCol + " = '" + ctx.getDeptId() + "'::uuid";
        }
        if ("custom".equals(ctx.getDataScope()) && ctx.getDeptIds() != null && !ctx.getDeptIds().isEmpty()) {
            String in = ctx.getDeptIds().stream()
                    .map(id -> "'" + id + "'::uuid")
                    .collect(Collectors.joining(","));
            return deptCol + " IN (" + in + ")";
        }
        return "1=1";
    }

    public static String warehouseClause(PermissionContext ctx, String warehouseCol) {
        if (ctx == null || ctx.getWarehouseIds() == null || ctx.getWarehouseIds().isEmpty()) return "1=1";
        String in = ctx.getWarehouseIds().stream()
                .map(id -> "'" + id + "'::uuid")
                .collect(Collectors.joining(","));
        return warehouseCol + " IN (" + in + ")";
    }
}
