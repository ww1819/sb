package com.meis.saas.common.ops;

import com.meis.saas.common.excel.CsvExportHelper;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.*;

/**
 * 运维设备管理过滤列表（保养/巡检/PM）：台账字段 + 常用检索。
 */
public final class OpsDevicePageSupport {
    private OpsDevicePageSupport() {}

    public record ModuleTables(
            String planItem,
            String executionItem,
            String flagColumn,
            String planTable,
            String executionTable) {}

    public static final ModuleTables MAINTAIN = new ModuleTables(
            "maintenance_plan_item", "maintenance_execution_item", "is_maintain_device",
            "maintenance_plan", "maintenance_execution");
    public static final ModuleTables INSPECT = new ModuleTables(
            "inspection_plan_item", "inspection_execution_item", "is_inspection_device",
            "inspection_plan", "inspection_execution");
    public static final ModuleTables PM = new ModuleTables(
            "pm_plan_item", "pm_execution_item", "is_pm_device",
            "pm_plan", "pm_execution");

    public static PageResult<Map<String, Object>> page(
            JdbcTemplate jdbc,
            ModuleTables mod,
            PageQuery query,
            String deviceStatus,
            String deptId,
            String manageDeptId,
            String deviceCode,
            String deviceName,
            String serialNumber,
            String specification,
            String model,
            String brand,
            Integer dueWithinDays) {
        return page(jdbc, mod, query, deviceStatus, deptId, manageDeptId,
                deviceCode, deviceName, serialNumber, specification, model, brand, dueWithinDays,
                null, null, null, null, null, null, null);
    }

    public static PageResult<Map<String, Object>> page(
            JdbcTemplate jdbc,
            ModuleTables mod,
            PageQuery query,
            String deviceStatus,
            String deptId,
            String manageDeptId,
            String deviceCode,
            String deviceName,
            String serialNumber,
            String specification,
            String model,
            String brand,
            Integer dueWithinDays,
            String categoryId,
            String assetCategoryId,
            String financeCategoryId,
            String categoryKw,
            String assetCategoryKw,
            String financeCategoryKw) {
        return page(jdbc, mod, query, deviceStatus, deptId, manageDeptId,
                deviceCode, deviceName, serialNumber, specification, model, brand, dueWithinDays,
                categoryId, assetCategoryId, financeCategoryId,
                categoryKw, assetCategoryKw, financeCategoryKw, null);
    }

    public static PageResult<Map<String, Object>> page(
            JdbcTemplate jdbc,
            ModuleTables mod,
            PageQuery query,
            String deviceStatus,
            String deptId,
            String manageDeptId,
            String deviceCode,
            String deviceName,
            String serialNumber,
            String specification,
            String model,
            String brand,
            Integer dueWithinDays,
            String categoryId,
            String assetCategoryId,
            String financeCategoryId,
            String categoryKw,
            String assetCategoryKw,
            String financeCategoryKw,
            String ids) {

        String md = SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "d");
        String pi = SoftDeleteSupport.notDeletedClause(jdbc, mod.planItem(), "pi");
        String ei = SoftDeleteSupport.notDeletedClause(jdbc, mod.executionItem(), "ei");
        String p = SoftDeleteSupport.notDeletedClause(jdbc, mod.planTable(), "p");
        String e = SoftDeleteSupport.notDeletedClause(jdbc, mod.executionTable(), "e");

        StringBuilder where = new StringBuilder(
                " WHERE ("
                        + " EXISTS (SELECT 1 FROM " + mod.planItem() + " pi WHERE pi.device_id = d.id " + pi + ")"
                        + " OR EXISTS (SELECT 1 FROM " + mod.executionItem() + " ei WHERE ei.device_id = d.id " + ei + ")"
                        + " )");
        where.append(md);
        List<Object> args = new ArrayList<>();

        FilterCsvSupport.appendUuidIn(where, args, "d.id", ids);

        if (StringUtils.hasText(query.getKeyword())) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append("""
                     AND (d.device_code ILIKE ? OR d.device_name ILIKE ? OR d.serial_number ILIKE ?
                          OR d.specification ILIKE ? OR d.model ILIKE ? OR d.brand ILIKE ?
                          OR d.pinyin_code ILIKE ?)
                    """);
            for (int i = 0; i < 7; i++) args.add(kw);
        }
        appendLike(where, args, "d.device_code", deviceCode);
        FilterCsvSupport.appendCodeNamePinyin(where, args, null, "d.device_name", "d.pinyin_code", deviceName);
        appendLike(where, args, "d.serial_number", serialNumber);
        appendLike(where, args, "d.specification", specification);
        appendLike(where, args, "d.model", model);
        appendLike(where, args, "d.brand", brand);
        FilterCsvSupport.appendUuidIn(where, args, "d.dept_id", deptId);
        FilterCsvSupport.appendUuidIn(where, args, "d.manage_dept_id", manageDeptId);
        // SYS-B-02：运维设备列表/导出按台账科室
        DataScopeHelper.append(where, args, jdbc, null, "d.dept_id");
        FilterCsvSupport.appendStrIn(where, args, "d.device_status", deviceStatus);
        FilterCsvSupport.appendUuidIn(where, args, "d.category_id", categoryId);
        FilterCsvSupport.appendUuidIn(where, args, "d.asset_category_id", assetCategoryId);
        FilterCsvSupport.appendUuidIn(where, args, "d.finance_category_id", financeCategoryId);
        FilterCsvSupport.appendCodeNamePinyin(where, args, "cat.category_code", "cat.category_name", null, categoryKw);
        FilterCsvSupport.appendCodeNamePinyin(where, args, "ac.category_code", "ac.category_name", null, assetCategoryKw);
        FilterCsvSupport.appendCodeNamePinyin(where, args, "fc.finance_code", "fc.finance_name", null, financeCategoryKw);

        if (dueWithinDays != null && dueWithinDays > 0) {
            where.append(" AND EXISTS (SELECT 1 FROM ").append(mod.planItem()).append(" pi")
                    .append(" WHERE pi.device_id = d.id ").append(pi)
                    .append(" AND pi.next_due_date IS NOT NULL")
                    .append(" AND pi.next_due_date <= CURRENT_DATE + ?::int) ");
            args.add(dueWithinDays);
        }

        String fromJoins = """
                LEFT JOIN department dept ON dept.id = d.dept_id
                LEFT JOIN department mgr ON mgr.id = d.manage_dept_id
                LEFT JOIN medical_device_category cat ON cat.id = d.category_id
                LEFT JOIN asset_category ac ON ac.id = d.asset_category_id
                LEFT JOIN finance_category fc ON fc.id = d.finance_category_id
                """;

        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM medical_device d " + fromJoins + where, Long.class, args.toArray());
        int offset = (query.getPage() - 1) * query.getSize();
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.getSize());
        pageArgs.add(offset);

        // AST-PERF-01：主 SQL 仅保留 next_due_date（供全局排序）；计数/最近计划·执行改本页 IN 批量
        String sql = """
                SELECT d.id, d.device_code, d.device_name, d.brand, d.specification, d.model,
                       d.serial_number, d.device_status, d.risk_level, d.enable_date,
                       d.dept_id, d.manage_dept_id, d.%s AS module_flag,
                       dept.dept_name, mgr.dept_name AS manage_dept_name,
                       cat.category_name,
                       ac.category_name AS asset_category_name,
                       fc.finance_name AS finance_category_name,
                       (SELECT MIN(pi.next_due_date) FROM %s pi WHERE pi.device_id = d.id %s) AS next_due_date
                FROM medical_device d
                %s
                %s
                ORDER BY next_due_date NULLS LAST, d.device_code
                LIMIT ? OFFSET ?
                """.formatted(
                mod.flagColumn(),
                mod.planItem(), pi,
                fromJoins,
                where);

        var rows = jdbc.queryForList(sql, pageArgs.toArray());
        enrichOpsDevicePage(jdbc, mod, rows, pi, p, ei, e);
        return new PageResult<>(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    /** 本页 device_id IN：plan/execution 计数与最近单据（不改 next_due_date 排序语义）。 */
    private static void enrichOpsDevicePage(
            JdbcTemplate jdbc, ModuleTables mod, List<Map<String, Object>> rows,
            String pi, String p, String ei, String e) {
        if (rows == null || rows.isEmpty()) return;
        List<UUID> ids = new ArrayList<>(rows.size());
        Map<String, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            if (row.get("id") == null) continue;
            UUID id = row.get("id") instanceof UUID u ? u : UUID.fromString(row.get("id").toString());
            ids.add(id);
            byId.put(id.toString(), row);
            row.putIfAbsent("plan_count", 0L);
            row.putIfAbsent("execution_item_count", 0L);
            row.putIfAbsent("latest_plan_no", null);
            row.putIfAbsent("latest_plan_id", null);
            row.putIfAbsent("latest_execution_no", null);
            row.putIfAbsent("latest_execution_id", null);
        }
        if (ids.isEmpty()) return;
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?::uuid"));
        Object[] idArgs = ids.toArray();

        for (Map<String, Object> c : jdbc.queryForList(
                "SELECT device_id, COUNT(*) AS cnt FROM " + mod.planItem() + " pi"
                        + " WHERE device_id IN (" + placeholders + ")" + pi
                        + " GROUP BY device_id",
                idArgs)) {
            Map<String, Object> row = byId.get(String.valueOf(c.get("device_id")));
            if (row != null) row.put("plan_count", c.get("cnt"));
        }
        for (Map<String, Object> c : jdbc.queryForList(
                "SELECT device_id, COUNT(*) AS cnt FROM " + mod.executionItem() + " ei"
                        + " WHERE device_id IN (" + placeholders + ")" + ei
                        + " GROUP BY device_id",
                idArgs)) {
            Map<String, Object> row = byId.get(String.valueOf(c.get("device_id")));
            if (row != null) row.put("execution_item_count", c.get("cnt"));
        }
        for (Map<String, Object> r : jdbc.queryForList("""
                SELECT DISTINCT ON (pi.device_id) pi.device_id, p.plan_no, p.id AS plan_id
                FROM %s pi
                INNER JOIN %s p ON p.id = pi.plan_id
                WHERE pi.device_id IN (%s) %s %s
                ORDER BY pi.device_id, p.created_at DESC NULLS LAST
                """.formatted(mod.planItem(), mod.planTable(), placeholders, pi, p), idArgs)) {
            Map<String, Object> row = byId.get(String.valueOf(r.get("device_id")));
            if (row == null) continue;
            row.put("latest_plan_no", r.get("plan_no"));
            row.put("latest_plan_id", r.get("plan_id") != null ? r.get("plan_id").toString() : null);
        }
        for (Map<String, Object> r : jdbc.queryForList("""
                SELECT DISTINCT ON (ei.device_id) ei.device_id, e.execution_no, e.id AS execution_id
                FROM %s ei
                INNER JOIN %s e ON e.id = ei.execution_id
                WHERE ei.device_id IN (%s) %s %s
                ORDER BY ei.device_id, e.created_at DESC NULLS LAST
                """.formatted(mod.executionItem(), mod.executionTable(), placeholders, ei, e), idArgs)) {
            Map<String, Object> row = byId.get(String.valueOf(r.get("device_id")));
            if (row == null) continue;
            row.put("latest_execution_no", r.get("execution_no"));
            row.put("latest_execution_id", r.get("execution_id") != null ? r.get("execution_id").toString() : null);
        }
    }

    /** OPS.16.11：按勾选 ids 或当前筛选导出 */
    public static void export(
            JdbcTemplate jdbc,
            ModuleTables mod,
            HttpServletResponse resp,
            String filename,
            PageQuery query,
            String deviceStatus,
            String deptId,
            String manageDeptId,
            String deviceCode,
            String deviceName,
            String serialNumber,
            String specification,
            String model,
            String brand,
            Integer dueWithinDays,
            String categoryId,
            String assetCategoryId,
            String financeCategoryId,
            String categoryKw,
            String assetCategoryKw,
            String financeCategoryKw,
            String ids) throws IOException {
        PageQuery q = new PageQuery();
        q.setPage(1);
        q.setSize(50_000);
        q.setKeyword(query != null ? query.getKeyword() : null);
        PageResult<Map<String, Object>> result = page(
                jdbc, mod, q, deviceStatus, deptId, manageDeptId,
                deviceCode, deviceName, serialNumber, specification, model, brand, dueWithinDays,
                categoryId, assetCategoryId, financeCategoryId,
                categoryKw, assetCategoryKw, financeCategoryKw, ids);
        String[] headers = {
                "device_code", "device_name", "brand", "specification", "model", "serial_number",
                "category_name", "dept_name", "manage_dept_name", "device_status", "risk_level",
                "enable_date", "next_due_date", "latest_plan_no", "latest_execution_no",
                "plan_count", "execution_item_count"
        };
        CsvExportHelper.writeRows(resp, filename, headers, result.getRecords());
    }

    private static void appendLike(StringBuilder where, List<Object> args, String col, String value) {
        if (!StringUtils.hasText(value)) return;
        where.append(" AND ").append(col).append(" ILIKE ? ");
        args.add("%" + value.trim() + "%");
    }
}
