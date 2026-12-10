package com.meis.saas.asset.controller;

import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/asset/medical_device")
@RequiredArgsConstructor
public class MedicalDeviceQueryController {

    private final JdbcTemplate jdbc;

    @GetMapping("/query/page")
    public Result<PageResult<Map<String, Object>>> queryPage(
            PageQuery query,
            @RequestParam(required = false) String campusId,
            @RequestParam(required = false) String deptId,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String assetCategoryId,
            @RequestParam(required = false) String financeCategoryId,
            @RequestParam(required = false) String categoryKw,
            @RequestParam(required = false) String assetCategoryKw,
            @RequestParam(required = false) String financeCategoryKw,
            @RequestParam(required = false) String manufacturerId,
            @RequestParam(required = false) String supplierId,
            @RequestParam(required = false) String warehouseId,
            @RequestParam(required = false) String deviceStatus,
            @RequestParam(required = false) String riskLevel,
            @RequestParam(required = false) String enable_dateFrom,
            @RequestParam(required = false) String enable_dateTo,
            @RequestParam(required = false) Boolean isMetrology,
            @RequestParam(required = false) Boolean isMaintainDevice,
            @RequestParam(required = false) Boolean isInspectionDevice,
            @RequestParam(required = false) Boolean isLifeSupport,
            @RequestParam(required = false) Boolean isEmergency) {

        QueryFilter filter = buildFilter(
                query, campusId, deptId, categoryId, assetCategoryId, financeCategoryId,
                categoryKw, assetCategoryKw, financeCategoryKw, manufacturerId, supplierId, warehouseId,
                deviceStatus, riskLevel, enable_dateFrom, enable_dateTo,
                isMetrology, isMaintainDevice, isInspectionDevice,
                isLifeSupport, isEmergency);

        String from = buildFrom();
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from + filter.where, Long.class, filter.args.toArray());

        List<Object> pageArgs = new ArrayList<>(filter.args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());

        String select = """
                SELECT d.*,
                       cat.category_name,
                       ac.category_name AS asset_category_name,
                       fc.finance_name,
                       m.manufacturer_name,
                       s.supplier_name,
                       dept.dept_name,
                       camp.campus_name,
                       w.warehouse_name,
                       u.unit_name
                """;

        List<Map<String, Object>> rows = jdbc.queryForList(
                select + from + filter.where + " ORDER BY d.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());

        Map<String, Object> sum = jdbc.queryForMap(
                "SELECT COALESCE(SUM(d.original_value), 0) AS sum_original_value " + from + filter.where,
                filter.args.toArray());
        Map<String, Object> aggregates = new LinkedHashMap<>();
        aggregates.put("sum_original_value", sum.get("sum_original_value"));

        return Result.ok(PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize())
                .withAggregates(aggregates));
    }

    /** 科室汇总：同筛选条件按使用科室聚合台数与原值合计（AST-UI-28） */
    @GetMapping("/query/dept-summary/page")
    public Result<PageResult<Map<String, Object>>> deptSummaryPage(
            PageQuery query,
            @RequestParam(required = false) String campusId,
            @RequestParam(required = false) String deptId,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String assetCategoryId,
            @RequestParam(required = false) String financeCategoryId,
            @RequestParam(required = false) String categoryKw,
            @RequestParam(required = false) String assetCategoryKw,
            @RequestParam(required = false) String financeCategoryKw,
            @RequestParam(required = false) String manufacturerId,
            @RequestParam(required = false) String supplierId,
            @RequestParam(required = false) String warehouseId,
            @RequestParam(required = false) String deviceStatus,
            @RequestParam(required = false) String riskLevel,
            @RequestParam(required = false) String enable_dateFrom,
            @RequestParam(required = false) String enable_dateTo,
            @RequestParam(required = false) Boolean isMetrology,
            @RequestParam(required = false) Boolean isMaintainDevice,
            @RequestParam(required = false) Boolean isInspectionDevice,
            @RequestParam(required = false) Boolean isLifeSupport,
            @RequestParam(required = false) Boolean isEmergency) {

        QueryFilter filter = buildFilter(
                query, campusId, deptId, categoryId, assetCategoryId, financeCategoryId,
                categoryKw, assetCategoryKw, financeCategoryKw, manufacturerId, supplierId, warehouseId,
                deviceStatus, riskLevel, enable_dateFrom, enable_dateTo,
                isMetrology, isMaintainDevice, isInspectionDevice,
                isLifeSupport, isEmergency);

        String from = buildFrom();
        String groupSql = " SELECT d.dept_id " + from + filter.where + " GROUP BY d.dept_id ";
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + groupSql + ") t", Long.class, filter.args.toArray());

        List<Object> pageArgs = new ArrayList<>(filter.args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());

        String select = """
                SELECT COALESCE(d.dept_id::text, '__none__') AS id,
                       d.dept_id,
                       COALESCE(MAX(dept.dept_code), '') AS dept_code,
                       COALESCE(MAX(dept.dept_name), '未分配科室') AS dept_name,
                       COUNT(*)::bigint AS device_count,
                       COALESCE(SUM(d.original_value), 0) AS total_assets
                """;

        List<Map<String, Object>> rows = jdbc.queryForList(
                select + from + filter.where
                        + " GROUP BY d.dept_id "
                        + " ORDER BY MAX(dept.dept_code) NULLS LAST, MAX(dept.dept_name) NULLS LAST "
                        + " LIMIT ? OFFSET ?",
                pageArgs.toArray());

        Map<String, Object> sum = jdbc.queryForMap(
                "SELECT COUNT(*)::bigint AS device_count, COALESCE(SUM(d.original_value), 0) AS sum_original_value "
                        + from + filter.where,
                filter.args.toArray());
        Map<String, Object> aggregates = new LinkedHashMap<>();
        aggregates.put("device_count", sum.get("device_count"));
        aggregates.put("sum_original_value", sum.get("sum_original_value"));

        return Result.ok(PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize())
                .withAggregates(aggregates));
    }

    private QueryFilter buildFilter(
            PageQuery query,
            String campusId,
            String deptId,
            String categoryId,
            String assetCategoryId,
            String financeCategoryId,
            String categoryKw,
            String assetCategoryKw,
            String financeCategoryKw,
            String manufacturerId,
            String supplierId,
            String warehouseId,
            String deviceStatus,
            String riskLevel,
            String enableDateFrom,
            String enableDateTo,
            Boolean isMetrology,
            Boolean isMaintainDevice,
            Boolean isInspectionDevice,
            Boolean isLifeSupport,
            Boolean isEmergency) {

        StringBuilder where = new StringBuilder(" WHERE d.is_active IS NOT FALSE ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "d"));
        List<Object> args = new ArrayList<>();

        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append("""
                     AND (
                       d.device_code ILIKE ? OR d.device_name ILIKE ? OR d.brand ILIKE ?
                       OR d.model ILIKE ? OR d.serial_number ILIKE ? OR d.specification ILIKE ?
                       OR d.registration_no ILIKE ? OR d.financial_code ILIKE ? OR d.pinyin_code ILIKE ?
                     )
                    """);
            for (int i = 0; i < 9; i++) args.add(kw);
        }

        FilterCsvSupport.appendUuidIn(where, args, "d.campus_id", campusId);
        FilterCsvSupport.appendUuidIn(where, args, "d.dept_id", deptId);
        FilterCsvSupport.appendUuidIn(where, args, "d.category_id", categoryId);
        FilterCsvSupport.appendUuidIn(where, args, "d.asset_category_id", assetCategoryId);
        FilterCsvSupport.appendUuidIn(where, args, "d.finance_category_id", financeCategoryId);
        appendEqUuid(where, args, "d.manufacturer_id", manufacturerId);
        FilterCsvSupport.appendUuidIn(where, args, "d.supplier_id", supplierId);
        appendEqUuid(where, args, "d.warehouse_id", warehouseId);
        FilterCsvSupport.appendStrIn(where, args, "d.device_status", deviceStatus);
        appendEqStr(where, args, "d.risk_level", riskLevel);
        appendDateGe(where, args, "d.enable_date", enableDateFrom);
        appendDateLe(where, args, "d.enable_date", enableDateTo);
        appendBool(where, args, "d.is_metrology", isMetrology);
        appendBool(where, args, "d.is_maintain_device", isMaintainDevice);
        appendBool(where, args, "d.is_inspection_device", isInspectionDevice);
        appendBool(where, args, "d.is_life_support", isLifeSupport);
        appendBool(where, args, "d.is_emergency", isEmergency);
        FilterCsvSupport.appendCodeNamePinyin(where, args, "cat.category_code", "cat.category_name", null, categoryKw);
        FilterCsvSupport.appendCodeNamePinyin(where, args, "ac.category_code", "ac.category_name", null, assetCategoryKw);
        FilterCsvSupport.appendCodeNamePinyin(where, args, "fc.finance_code", "fc.finance_name", null, financeCategoryKw);
        DataScopeHelper.append(where, args, jdbc, null, "d.dept_id");

        return new QueryFilter(where.toString(), args);
    }

    private static void appendDateGe(StringBuilder where, List<Object> args, String column, String value) {
        if (value != null && !value.isBlank()) {
            where.append(" AND ").append(column).append(" >= ?::date ");
            args.add(value.trim());
        }
    }

    private static void appendDateLe(StringBuilder where, List<Object> args, String column, String value) {
        if (value != null && !value.isBlank()) {
            where.append(" AND ").append(column).append(" <= ?::date ");
            args.add(value.trim());
        }
    }

    private String buildFrom() {
        return " FROM medical_device d "
                + " LEFT JOIN medical_device_category cat ON cat.id = d.category_id"
                + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device_category", "cat")
                + " LEFT JOIN asset_category ac ON ac.id = d.asset_category_id"
                + SoftDeleteSupport.notDeletedClause(jdbc, "asset_category", "ac")
                + " LEFT JOIN finance_category fc ON fc.id = d.finance_category_id"
                + SoftDeleteSupport.notDeletedClause(jdbc, "finance_category", "fc")
                + " LEFT JOIN manufacturer m ON m.id = d.manufacturer_id"
                + SoftDeleteSupport.notDeletedClause(jdbc, "manufacturer", "m")
                + " LEFT JOIN supplier s ON s.id = d.supplier_id"
                + SoftDeleteSupport.notDeletedClause(jdbc, "supplier", "s")
                + " LEFT JOIN unit_dict u ON u.id = d.unit_id"
                + SoftDeleteSupport.notDeletedClause(jdbc, "unit_dict", "u")
                + " LEFT JOIN department dept ON dept.id = d.dept_id"
                + SoftDeleteSupport.notDeletedClause(jdbc, "department", "dept")
                + " LEFT JOIN campus camp ON camp.id = d.campus_id"
                + SoftDeleteSupport.notDeletedClause(jdbc, "campus", "camp")
                + " LEFT JOIN warehouse w ON w.id = d.warehouse_id"
                + SoftDeleteSupport.notDeletedClause(jdbc, "warehouse", "w");
    }

    private static void appendEqUuid(StringBuilder where, List<Object> args, String column, String value) {
        if (value != null && !value.isBlank() && !value.contains(",")) {
            where.append(" AND ").append(column).append(" = ?::uuid ");
            args.add(value);
        } else if (value != null && value.contains(",")) {
            FilterCsvSupport.appendUuidIn(where, args, column, value);
        }
    }

    private static void appendEqStr(StringBuilder where, List<Object> args, String column, String value) {
        if (value != null && !value.isBlank()) {
            where.append(" AND ").append(column).append(" = ? ");
            args.add(value);
        }
    }

    private static void appendBool(StringBuilder where, List<Object> args, String column, Boolean value) {
        if (value != null) {
            where.append(" AND ").append(column).append(" = ? ");
            args.add(value);
        }
    }

    private record QueryFilter(String where, List<Object> args) {}
}
