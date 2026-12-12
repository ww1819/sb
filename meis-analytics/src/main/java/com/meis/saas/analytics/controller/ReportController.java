package com.meis.saas.analytics.controller;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class ReportController {
    private final JdbcTemplate jdbc;

    @GetMapping("/dashboard")
    public Result<Map<String, Object>> dashboard() {
        String mdNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "m");
        String mdNotDelBare = SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null);
        String maintExecNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_execution", null);
        String inspExecNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "inspection_execution", null);
        String metroNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "metrology_record", null);
        String contractNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_contract", null);
        String planNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_plan", null);

        // 工作台顶部 7 卡（运维摘要）
        long repairingDevices = count(
                "SELECT COUNT(*) FROM medical_device m WHERE m.device_status = 'maintenance'" + mdNotDel);
        long maintainExecuting = count(
                "SELECT COUNT(*) FROM maintenance_execution WHERE status IN ('pending','in_progress','submitted')"
                        + maintExecNotDel);
        long inspectExecuting = count(
                "SELECT COUNT(*) FROM inspection_execution WHERE status IN ('pending','in_progress','submitted')"
                        + inspExecNotDel);
        long metrologyDue = count(
                "SELECT COUNT(DISTINCT device_id) FROM metrology_record "
                        + "WHERE device_id IS NOT NULL AND next_due_date IS NOT NULL "
                        + "AND next_due_date <= CURRENT_DATE + INTERVAL '30 days'"
                        + metroNotDel);
        long maintContracts = count(
                "SELECT COUNT(*) FROM maintenance_contract WHERE status = 'active'" + contractNotDel);
        long maintContractsExpiring = count(
                "SELECT COUNT(*) FROM maintenance_contract WHERE status = 'active' "
                        + "AND end_date IS NOT NULL "
                        + "AND end_date >= CURRENT_DATE "
                        + "AND end_date <= CURRENT_DATE + INTERVAL '30 days'"
                        + contractNotDel);
        long maintainPlanRemind = count(
                "SELECT COUNT(*) FROM maintenance_plan WHERE status = 'active' "
                        + "AND next_due_date IS NOT NULL "
                        + "AND next_due_date <= CURRENT_DATE + INTERVAL '30 days'"
                        + planNotDel);
        long deviceWarrantyDue = count(
                "SELECT COUNT(*) FROM medical_device m WHERE m.warranty_end_date IS NOT NULL "
                        + "AND m.warranty_end_date <= CURRENT_DATE + INTERVAL '30 days'"
                        + mdNotDel);
        long deviceServiceExpiryDue = count(
                "SELECT COUNT(*) FROM medical_device m WHERE m.service_expiry_date IS NOT NULL "
                        + "AND m.service_expiry_date <= CURRENT_DATE + INTERVAL '30 days'"
                        + mdNotDel);

        // 兼容旧字段（大屏等其它入口）
        long devices = count("SELECT COUNT(*) FROM medical_device WHERE 1=1" + mdNotDelBare);
        long workorders = count("SELECT COUNT(*) FROM repair_workorder WHERE status NOT IN ('closed','cancelled')");
        long plans = count("SELECT COUNT(*) FROM maintenance_plan WHERE status = 'active'" + planNotDel);
        long pendingApprovals = count("SELECT COUNT(*) FROM sys_approval_instance WHERE status = 'pending'");
        List<Map<String, Object>> repairTrend = jdbc.queryForList(
                "SELECT TO_CHAR(created_at, 'YYYY-MM') AS month, COUNT(*) AS count FROM repair_workorder WHERE created_at > NOW() - INTERVAL '12 months' GROUP BY 1 ORDER BY 1");
        List<Map<String, Object>> brandTop = jdbc.queryForList(
                "SELECT brand, COUNT(*) AS count FROM medical_device WHERE brand IS NOT NULL"
                        + mdNotDelBare + " GROUP BY brand ORDER BY count DESC LIMIT 10");
        String deptNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "department", "d");
        List<Map<String, Object>> deptValue = jdbc.queryForList(
                "SELECT d.dept_name, COALESCE(SUM(m.original_value),0) AS total_value "
                        + "FROM department d "
                        + "LEFT JOIN medical_device m ON m.dept_id = d.id" + mdNotDel
                        + " WHERE 1=1" + deptNotDel
                        + " GROUP BY d.dept_name ORDER BY total_value DESC LIMIT 10");
        List<Map<String, Object>> deviceByDept = jdbc.queryForList(
                "SELECT COALESCE(d.dept_name, '未分配') AS dept_name, COUNT(m.id) AS count "
                        + "FROM medical_device m "
                        + "LEFT JOIN department d ON d.id = m.dept_id" + deptNotDel
                        + " WHERE 1=1" + mdNotDel
                        + " GROUP BY COALESCE(d.dept_name, '未分配') "
                        + "ORDER BY count DESC");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("repairingDevices", repairingDevices);
        data.put("maintainExecuting", maintainExecuting);
        data.put("inspectExecuting", inspectExecuting);
        data.put("metrologyDue", metrologyDue);
        data.put("maintContracts", maintContracts);
        data.put("maintContractsExpiring", maintContractsExpiring);
        data.put("maintainPlanRemind", maintainPlanRemind);
        data.put("deviceWarrantyDue", deviceWarrantyDue);
        data.put("deviceServiceExpiryDue", deviceServiceExpiryDue);
        data.put("deviceCount", devices);
        data.put("openWorkorders", workorders);
        data.put("activeMaintenancePlans", plans);
        data.put("pendingApprovals", pendingApprovals);
        data.put("repairTrend", repairTrend);
        data.put("brandTop10", brandTop);
        data.put("deptValue", deptValue);
        data.put("deviceByDept", deviceByDept);
        data.put("deviceStatus", jdbc.queryForList(
                "SELECT m.device_status, COUNT(*) AS count FROM medical_device m "
                        + "WHERE 1=1" + mdNotDel
                        + " AND COALESCE(m.device_status, '') <> 'returned' "
                        + "GROUP BY m.device_status ORDER BY count DESC"));
        String catRootNotDel = SoftDeleteSupport.notDeletedClause(jdbc, "medical_device_category", "root");
        data.put("deviceCategory", jdbc.queryForList(
                "SELECT COALESCE(root.category_name, '未分类') AS category_name, COUNT(*) AS count "
                        + "FROM medical_device m "
                        + "LEFT JOIN medical_device_category leaf ON leaf.id = m.category_id "
                        + "LEFT JOIN medical_device_category root "
                        + "  ON root.category_code = LEFT(leaf.category_code, 4) "
                        + " AND COALESCE(root.level, 1) = 1 "
                        + catRootNotDel
                        + " WHERE 1=1" + mdNotDel
                        + " GROUP BY COALESCE(root.category_name, '未分类') "
                        + "ORDER BY count DESC LIMIT 8"));
        data.put("usageRate", jdbc.queryForList(
                "SELECT m.device_status, "
                        + "ROUND(COUNT(*)::numeric / NULLIF((SELECT COUNT(*) FROM medical_device m2 WHERE 1=1"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "m2")
                        + " AND COALESCE(m2.device_status,'') <> 'returned'),0) * 100, 2) AS rate "
                        + "FROM medical_device m WHERE 1=1" + mdNotDel
                        + " AND COALESCE(m.device_status, '') <> 'returned' "
                        + "GROUP BY m.device_status"));
        data.put("importDomestic", jdbc.queryForList(
                "SELECT COALESCE(country_of_origin,'未知') AS country, COUNT(*) AS count FROM medical_device WHERE 1=1"
                        + mdNotDelBare + " GROUP BY country_of_origin"));
        data.put("ageDistribution", jdbc.queryForList(
                "SELECT CASE WHEN purchase_date > CURRENT_DATE - INTERVAL '3 years' THEN '3年内' "
                        + "WHEN purchase_date > CURRENT_DATE - INTERVAL '5 years' THEN '3-5年' ELSE '5年以上' END AS age_group, COUNT(*) "
                        + "FROM medical_device WHERE 1=1" + mdNotDelBare + " GROUP BY 1"));
        data.put("newDevices", jdbc.queryForList(
                "SELECT TO_CHAR(created_at,'YYYY-MM') AS month, COUNT(*) AS count FROM medical_device "
                        + "WHERE created_at > NOW() - INTERVAL '12 months'" + mdNotDelBare
                        + " GROUP BY 1 ORDER BY 1"));
        return Result.ok(data);
    }

    @GetMapping("/dashboard/todos")
    public Result<List<Map<String, Object>>> todos() {
        List<Map<String, Object>> todos = new ArrayList<>();
        todos.addAll(jdbc.queryForList(
                "SELECT id, title, business_type, created_at, 'approval' AS todo_type FROM sys_approval_instance WHERE status = 'pending' ORDER BY created_at DESC LIMIT 20"));
        todos.addAll(jdbc.queryForList(
                "SELECT id, wo_no AS title, 'repair' AS business_type, created_at, 'workorder' AS todo_type FROM repair_workorder WHERE status IN ('reported','dispatching','pending_accept','accepted','repairing','pending_verify','suspended') ORDER BY created_at DESC LIMIT 20"));
        return Result.ok(todos);
    }

    private long count(String sql) {
        Long v = jdbc.queryForObject(sql, Long.class);
        return v != null ? v : 0;
    }

    @GetMapping("/reports/device-status")
    public Result<List<Map<String, Object>>> deviceStatusReport() {
        return Result.ok(jdbc.queryForList(
                "SELECT device_status, COUNT(*) AS count FROM medical_device GROUP BY device_status ORDER BY count DESC"));
    }

    @GetMapping("/reports/dept-device")
    public Result<List<Map<String, Object>>> deptDeviceReport() {
        return Result.ok(jdbc.queryForList(
                "SELECT d.dept_name, COUNT(m.id) AS device_count FROM department d LEFT JOIN medical_device m ON m.dept_id = d.id GROUP BY d.dept_name ORDER BY device_count DESC"));
    }

    @GetMapping("/reports/repair-volume")
    public Result<List<Map<String, Object>>> repairVolume() {
        return Result.ok(jdbc.queryForList(
                "SELECT d.dept_name, COUNT(w.id) AS count FROM repair_workorder w LEFT JOIN department d ON d.id = w.report_dept_id GROUP BY d.dept_name ORDER BY count DESC"));
    }

    @GetMapping("/reports/fault-type")
    public Result<List<Map<String, Object>>> faultType() {
        return Result.ok(jdbc.queryForList(
                "SELECT f.fault_name, COUNT(w.id) AS count FROM repair_workorder w JOIN fault_type_dict f ON f.id = w.fault_type_id GROUP BY f.fault_name ORDER BY count DESC"));
    }

    @GetMapping("/reports/repair-cost")
    public Result<List<Map<String, Object>>> repairCost() {
        return Result.ok(jdbc.queryForList(
                "SELECT TO_CHAR(created_at,'YYYY-MM') AS month, COALESCE(SUM(total_cost),0) AS cost FROM repair_workorder GROUP BY 1 ORDER BY 1 DESC LIMIT 12"));
    }

    @GetMapping("/reports/benefit-summary")
    public Result<List<Map<String, Object>>> benefitSummary() {
        return Result.ok(jdbc.queryForList(
                "SELECT summary_year, summary_month, SUM(total_revenue) AS revenue, SUM(total_cost) AS cost, SUM(net_profit) AS profit FROM device_benefit_summary GROUP BY summary_year, summary_month ORDER BY summary_year DESC, summary_month DESC LIMIT 24"));
    }
}
