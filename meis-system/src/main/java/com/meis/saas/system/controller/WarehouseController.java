package com.meis.saas.system.controller;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.result.Result;
import com.meis.saas.system.service.MasterOrgPeriodService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/system/warehouses")
@RequiredArgsConstructor
public class WarehouseController {
    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;
    private final MasterOrgPeriodService orgPeriodService;

    @GetMapping
    public Result<List<Map<String, Object>>> list() {
        return Result.ok(jdbc.queryForList(
                "SELECT w.*, c.campus_name, d.dept_name, u.real_name AS manager_name FROM warehouse w "
                        + "LEFT JOIN campus c ON w.campus_id = c.id "
                        + "LEFT JOIN department d ON w.dept_id = d.id "
                        + "LEFT JOIN sys_user u ON w.manager_id = u.id WHERE 1=1 "
                        + SoftDeleteSupport.notDeletedClause(jdbc, "warehouse", "w")
                        + " ORDER BY w.sort_order, w.warehouse_code"));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM warehouse WHERE id = ?::uuid " + SoftDeleteSupport.notDeletedClause(jdbc, "warehouse", null),
                id);
        if (rows.isEmpty()) throw new BizException(404, "warehouse not found");
        return Result.ok(rows.get(0));
    }

    @PostMapping
    @OperationLog(module = "system", description = "创建库房")
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        var softDeletedId = SoftDeleteSupport.prepareCreate(jdbc, "warehouse", body);
        if (softDeletedId.isPresent()) {
            UUID existingId = UUID.fromString(softDeletedId.get());
            Map<String, Object> before = changeLog.loadRow("warehouse", existingId);
            jdbc.update("""
                    UPDATE warehouse SET warehouse_code=?, warehouse_name=?, campus_id=?::uuid, dept_id=?::uuid,
                    address=?, manager_id=?::uuid, is_active=?, sort_order=?,
                    is_deleted=0, deleted_at=NULL, deleted_by=NULL, updated_at=NOW(), updated_by=?::uuid
                    WHERE id=?::uuid
                    """, body.get("warehouse_code"), body.get("warehouse_name"), body.get("campus_id"),
                    body.get("dept_id"), body.get("address"), body.get("manager_id"),
                    body.getOrDefault("is_active", true), body.getOrDefault("sort_order", 0),
                    SoftDeleteSupport.currentUserId(), existingId);
            Map<String, Object> after = changeLog.loadRow("warehouse", existingId);
            changeLog.recordUpdate("warehouse", existingId, before, after);
            orgPeriodService.ensureInitialPeriodsIfMissing("warehouse", existingId);
            return get(existingId);
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO warehouse (id, warehouse_code, warehouse_name, campus_id, dept_id, address, manager_id,
                is_active, sort_order, created_by, is_deleted)
                VALUES (?::uuid,?,?,?::uuid,?::uuid,?,?::uuid,?,?,?::uuid,?)
                """, id, body.get("warehouse_code"), body.get("warehouse_name"), body.get("campus_id"),
                body.get("dept_id"), body.get("address"), body.get("manager_id"),
                body.getOrDefault("is_active", true), body.getOrDefault("sort_order", 0),
                SoftDeleteSupport.currentUserId(), 0);
        Map<String, Object> created = changeLog.loadRow("warehouse", id);
        changeLog.recordCreate("warehouse", id, created);
        orgPeriodService.ensureInitialPeriodsIfMissing("warehouse", id);
        return get(id);
    }

    @PutMapping("/{id}")
    @OperationLog(module = "system", description = "更新库房")
    public Result<Map<String, Object>> update(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Map<String, Object> before = changeLog.loadRow("warehouse", id);
        jdbc.update("""
                UPDATE warehouse SET warehouse_code=?, warehouse_name=?,
                address=?, is_active=?, sort_order=?, updated_at=NOW(), updated_by=?::uuid
                WHERE id=?::uuid
                """, body.get("warehouse_code"), body.get("warehouse_name"),
                body.get("address"),
                body.getOrDefault("is_active", true), body.getOrDefault("sort_order", 0),
                SoftDeleteSupport.currentUserId(), id);
        Map<String, Object> after = changeLog.loadRow("warehouse", id);
        changeLog.recordUpdate("warehouse", id, before, after);
        return get(id);
    }

    @DeleteMapping("/{id}")
    @OperationLog(module = "system", description = "删除库房")
    public Result<Void> delete(@PathVariable UUID id) {
        Map<String, Object> before = changeLog.loadRow("warehouse", id);
        SoftDeleteSupport.softDelete(jdbc, "warehouse", id.toString());
        changeLog.recordDelete("warehouse", id, before);
        return Result.ok();
    }

    @GetMapping("/{id}/campus-periods")
    public Result<List<Map<String, Object>>> campusPeriods(
            @PathVariable UUID id,
            @RequestParam(value = "include_draft", required = false, defaultValue = "false") boolean includeDraft) {
        return Result.ok(orgPeriodService.list(MasterOrgPeriodService.Axis.WH_CAMPUS, id, includeDraft));
    }

    @GetMapping("/{id}/dept-periods")
    public Result<List<Map<String, Object>>> deptPeriods(
            @PathVariable UUID id,
            @RequestParam(value = "include_draft", required = false, defaultValue = "false") boolean includeDraft) {
        return Result.ok(orgPeriodService.list(MasterOrgPeriodService.Axis.WH_DEPT, id, includeDraft));
    }

    @GetMapping("/{id}/manager-periods")
    public Result<List<Map<String, Object>>> managerPeriods(
            @PathVariable UUID id,
            @RequestParam(value = "include_draft", required = false, defaultValue = "false") boolean includeDraft) {
        return Result.ok(orgPeriodService.list(MasterOrgPeriodService.Axis.WH_MANAGER, id, includeDraft));
    }

    @PostMapping("/{id}/change-campus")
    @Transactional
    @OperationLog(module = "system", description = "变更仓库所属院区")
    public Result<Map<String, Object>> changeCampus(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        orgPeriodService.change(MasterOrgPeriodService.Axis.WH_CAMPUS, id, body.get("campus_id"),
                str(body.get("mode")), body);
        return get(id);
    }

    @PostMapping("/{id}/change-dept")
    @Transactional
    @OperationLog(module = "system", description = "变更仓库所属科室")
    public Result<Map<String, Object>> changeDept(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        orgPeriodService.change(MasterOrgPeriodService.Axis.WH_DEPT, id, body.get("dept_id"),
                str(body.get("mode")), body);
        return get(id);
    }

    @PostMapping("/{id}/change-manager")
    @Transactional
    @OperationLog(module = "system", description = "变更仓库负责人")
    public Result<Map<String, Object>> changeManager(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        orgPeriodService.change(MasterOrgPeriodService.Axis.WH_MANAGER, id, body.get("manager_id"),
                str(body.get("mode")), body);
        return get(id);
    }

    @PostMapping("/{id}/campus-periods/backfill")
    @Transactional
    public Result<Map<String, Object>> backfillCampus(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return Result.ok(orgPeriodService.createBackfill(MasterOrgPeriodService.Axis.WH_CAMPUS, id, body));
    }

    @PostMapping("/{id}/dept-periods/backfill")
    @Transactional
    public Result<Map<String, Object>> backfillDept(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return Result.ok(orgPeriodService.createBackfill(MasterOrgPeriodService.Axis.WH_DEPT, id, body));
    }

    @PostMapping("/{id}/manager-periods/backfill")
    @Transactional
    public Result<Map<String, Object>> backfillManager(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return Result.ok(orgPeriodService.createBackfill(MasterOrgPeriodService.Axis.WH_MANAGER, id, body));
    }

    @PutMapping("/{id}/campus-periods/{periodId}")
    @Transactional
    public Result<Map<String, Object>> updateCampusDraft(
            @PathVariable UUID id, @PathVariable UUID periodId, @RequestBody Map<String, Object> body) {
        return Result.ok(orgPeriodService.updateDraft(MasterOrgPeriodService.Axis.WH_CAMPUS, id, periodId, body));
    }

    @PutMapping("/{id}/dept-periods/{periodId}")
    @Transactional
    public Result<Map<String, Object>> updateDeptDraft(
            @PathVariable UUID id, @PathVariable UUID periodId, @RequestBody Map<String, Object> body) {
        return Result.ok(orgPeriodService.updateDraft(MasterOrgPeriodService.Axis.WH_DEPT, id, periodId, body));
    }

    @PutMapping("/{id}/manager-periods/{periodId}")
    @Transactional
    public Result<Map<String, Object>> updateManagerDraft(
            @PathVariable UUID id, @PathVariable UUID periodId, @RequestBody Map<String, Object> body) {
        return Result.ok(orgPeriodService.updateDraft(MasterOrgPeriodService.Axis.WH_MANAGER, id, periodId, body));
    }

    @DeleteMapping("/{id}/campus-periods/{periodId}")
    @Transactional
    public Result<Void> deleteCampusDraft(
            @PathVariable UUID id, @PathVariable UUID periodId,
            @RequestParam(value = "client", required = false, defaultValue = "web") String client) {
        orgPeriodService.deleteDraft(MasterOrgPeriodService.Axis.WH_CAMPUS, id, periodId, client);
        return Result.ok();
    }

    @DeleteMapping("/{id}/dept-periods/{periodId}")
    @Transactional
    public Result<Void> deleteDeptDraft(
            @PathVariable UUID id, @PathVariable UUID periodId,
            @RequestParam(value = "client", required = false, defaultValue = "web") String client) {
        orgPeriodService.deleteDraft(MasterOrgPeriodService.Axis.WH_DEPT, id, periodId, client);
        return Result.ok();
    }

    @DeleteMapping("/{id}/manager-periods/{periodId}")
    @Transactional
    public Result<Void> deleteManagerDraft(
            @PathVariable UUID id, @PathVariable UUID periodId,
            @RequestParam(value = "client", required = false, defaultValue = "web") String client) {
        orgPeriodService.deleteDraft(MasterOrgPeriodService.Axis.WH_MANAGER, id, periodId, client);
        return Result.ok();
    }

    @PostMapping("/{id}/campus-periods/{periodId}/confirm")
    @Transactional
    public Result<Map<String, Object>> confirmCampus(
            @PathVariable UUID id, @PathVariable UUID periodId, @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(orgPeriodService.confirm(MasterOrgPeriodService.Axis.WH_CAMPUS, id, periodId,
                body == null ? Map.of("client", "web") : body));
    }

    @PostMapping("/{id}/dept-periods/{periodId}/confirm")
    @Transactional
    public Result<Map<String, Object>> confirmDept(
            @PathVariable UUID id, @PathVariable UUID periodId, @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(orgPeriodService.confirm(MasterOrgPeriodService.Axis.WH_DEPT, id, periodId,
                body == null ? Map.of("client", "web") : body));
    }

    @PostMapping("/{id}/manager-periods/{periodId}/confirm")
    @Transactional
    public Result<Map<String, Object>> confirmManager(
            @PathVariable UUID id, @PathVariable UUID periodId, @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(orgPeriodService.confirm(MasterOrgPeriodService.Axis.WH_MANAGER, id, periodId,
                body == null ? Map.of("client", "web") : body));
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }
}
