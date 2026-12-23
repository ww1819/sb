package com.meis.saas.asset.controller;

import com.meis.saas.asset.service.DeviceManageDeptPeriodService;
import com.meis.saas.asset.service.DeviceOwnershipPeriodService;
import com.meis.saas.common.asset.DeviceStatusPeriodService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AST-OWN-01/02 + AST-UI-23 + AST-LOC-01 + AST-MANAGE-DEPT-PERIOD-01 + AST-DEVICE-STATUS-PERIOD-01：归属/位置/管理科室/设备状态区间。
 */
@RestController
@RequestMapping("/api/asset/ownership-period")
@RequiredArgsConstructor
public class DeviceOwnershipPeriodController {
    private final DeviceOwnershipPeriodService ownershipService;
    private final DeviceManageDeptPeriodService manageDeptPeriodService;
    private final DeviceStatusPeriodService statusPeriodService;

    @GetMapping("/by-device/{deviceId}")
    public Result<List<Map<String, Object>>> byDevice(
            @PathVariable UUID deviceId,
            @RequestParam(value = "include_draft", required = false, defaultValue = "false") boolean includeDraft) {
        return Result.ok(ownershipService.listByDevice(deviceId, includeDraft));
    }

    @GetMapping("/detail/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(ownershipService.getConfirmed(id));
    }

    @GetMapping("/location/by-device/{deviceId}")
    public Result<List<Map<String, Object>>> locationByDevice(
            @PathVariable UUID deviceId,
            @RequestParam(value = "include_draft", required = false, defaultValue = "false") boolean includeDraft) {
        return Result.ok(ownershipService.listLocationByDevice(deviceId, includeDraft));
    }

    @PostMapping("/backfill")
    @Transactional
    @OperationLog(module = "asset", description = "补录归属历史")
    public Result<Map<String, Object>> backfill(@RequestBody Map<String, Object> body) {
        return Result.ok(ownershipService.createBackfill(body));
    }

    @PostMapping("/location/backfill")
    @Transactional
    @OperationLog(module = "asset", description = "补录位置历史")
    public Result<Map<String, Object>> locationBackfill(@RequestBody Map<String, Object> body) {
        return Result.ok(ownershipService.createLocationBackfill(body));
    }

    @PutMapping("/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "修改补录归属草稿")
    public Result<Map<String, Object>> update(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return Result.ok(ownershipService.updateDraft(id, body));
    }

    @PutMapping("/location/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "修改补录位置草稿")
    public Result<Map<String, Object>> updateLocation(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return Result.ok(ownershipService.updateLocationDraft(id, body));
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "删除补录归属草稿")
    public Result<Void> delete(@PathVariable UUID id) {
        ownershipService.deleteDraft(id);
        return Result.ok();
    }

    @DeleteMapping("/location/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "删除补录位置草稿")
    public Result<Void> deleteLocation(@PathVariable UUID id) {
        ownershipService.deleteLocationDraft(id);
        return Result.ok();
    }

    @PostMapping("/{id}/confirm")
    @Transactional
    @OperationLog(module = "asset", description = "确认归属补录生效")
    public Result<Map<String, Object>> confirm(@PathVariable UUID id) {
        return Result.ok(ownershipService.confirm(id));
    }

    @PostMapping("/location/{id}/confirm")
    @Transactional
    @OperationLog(module = "asset", description = "确认位置补录生效")
    public Result<Map<String, Object>> confirmLocation(@PathVariable UUID id) {
        return Result.ok(ownershipService.confirmLocation(id));
    }

    @PostMapping("/device/{deviceId}/change-dept")
    @Transactional
    @OperationLog(module = "asset", description = "变更所属科室")
    public Result<List<Map<String, Object>>> changeDept(
            @PathVariable UUID deviceId, @RequestBody Map<String, Object> body) {
        String mode = body.get("mode") == null ? "" : String.valueOf(body.get("mode")).trim();
        boolean realTransfer = "transfer".equalsIgnoreCase(mode) || "real".equalsIgnoreCase(mode)
                || "manual_transfer".equalsIgnoreCase(mode);
        boolean correct = "correct".equalsIgnoreCase(mode) || "manual_correct".equalsIgnoreCase(mode);
        if (!realTransfer && !correct) {
            throw new BizException(400, "mode 须为 transfer（真变更）或 correct（纠错）");
        }
        boolean campusPresent = body.containsKey("campus_id");
        boolean warehousePresent = body.containsKey("warehouse_id");
        boolean deptPresent = body.containsKey("dept_id");
        if (!campusPresent && !warehousePresent && !deptPresent) {
            throw new BizException(400, "请至少指定院区、仓库或科室之一");
        }
        ownershipService.changeOwnership(
                deviceId,
                parseUuid(body.get("campus_id")),
                parseUuid(body.get("warehouse_id")),
                parseUuid(body.get("dept_id")),
                realTransfer, campusPresent, warehousePresent, deptPresent);
        return Result.ok(ownershipService.listByDevice(deviceId, true));
    }

    @PostMapping("/device/{deviceId}/change-location")
    @Transactional
    @OperationLog(module = "asset", description = "变更安装存放位置")
    public Result<List<Map<String, Object>>> changeLocation(
            @PathVariable UUID deviceId, @RequestBody Map<String, Object> body) {
        String mode = body.get("mode") == null ? "" : String.valueOf(body.get("mode")).trim();
        boolean realTransfer = "transfer".equalsIgnoreCase(mode) || "real".equalsIgnoreCase(mode)
                || "manual_transfer".equalsIgnoreCase(mode);
        boolean correct = "correct".equalsIgnoreCase(mode) || "manual_correct".equalsIgnoreCase(mode);
        if (!realTransfer && !correct) {
            throw new BizException(400, "mode 须为 transfer（真变更）或 correct（纠错）");
        }
        String floor = body.get("location_floor") == null ? null : String.valueOf(body.get("location_floor"));
        String room = body.get("room_number") == null ? null : String.valueOf(body.get("room_number"));
        String detail = body.containsKey("location_detail")
                ? (body.get("location_detail") == null ? null : String.valueOf(body.get("location_detail")))
                : null;
        boolean buildingPresent = body.containsKey("building_id");
        ownershipService.changeLocation(deviceId, parseUuid(body.get("building_id")),
                floor, room, detail, realTransfer, buildingPresent);
        return Result.ok(ownershipService.listLocationByDevice(deviceId, true));
    }

    @GetMapping("/manage-dept/by-device/{deviceId}")
    public Result<List<Map<String, Object>>> manageDeptByDevice(
            @PathVariable UUID deviceId,
            @RequestParam(value = "include_draft", required = false, defaultValue = "false") boolean includeDraft) {
        return Result.ok(manageDeptPeriodService.listByDevice(deviceId, includeDraft));
    }

    @PostMapping("/device/{deviceId}/change-manage-dept")
    @Transactional
    @OperationLog(module = "asset", description = "变更管理科室")
    public Result<List<Map<String, Object>>> changeManageDept(
            @PathVariable UUID deviceId, @RequestBody Map<String, Object> body) {
        String mode = body.get("mode") == null ? "" : String.valueOf(body.get("mode")).trim();
        manageDeptPeriodService.changeManageDept(deviceId, body.get("manage_dept_id"), mode, body);
        return Result.ok(manageDeptPeriodService.listByDevice(deviceId, true));
    }

    @PostMapping("/manage-dept/backfill")
    @Transactional
    @OperationLog(module = "asset", description = "补录管理科室历史")
    public Result<Map<String, Object>> manageDeptBackfill(@RequestBody Map<String, Object> body) {
        return Result.ok(manageDeptPeriodService.createBackfill(body));
    }

    @PutMapping("/manage-dept/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "修改补录管理科室草稿")
    public Result<Map<String, Object>> updateManageDept(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return Result.ok(manageDeptPeriodService.updateDraft(id, body));
    }

    @DeleteMapping("/manage-dept/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "删除补录管理科室草稿")
    public Result<Void> deleteManageDept(
            @PathVariable UUID id,
            @RequestParam(value = "client", required = false, defaultValue = "web") String client) {
        manageDeptPeriodService.deleteDraft(id, client);
        return Result.ok();
    }

    @PostMapping("/manage-dept/{id}/confirm")
    @Transactional
    @OperationLog(module = "asset", description = "确认管理科室补录生效")
    public Result<Map<String, Object>> confirmManageDept(
            @PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(manageDeptPeriodService.confirm(id, body == null ? Map.of("client", "web") : body));
    }

    @GetMapping("/status/by-device/{deviceId}")
    public Result<List<Map<String, Object>>> statusByDevice(
            @PathVariable UUID deviceId,
            @RequestParam(value = "include_draft", required = false, defaultValue = "false") boolean includeDraft) {
        return Result.ok(statusPeriodService.listByDevice(deviceId, includeDraft));
    }

    @PostMapping("/device/{deviceId}/change-status")
    @Transactional
    @OperationLog(module = "asset", description = "变更设备状态")
    public Result<List<Map<String, Object>>> changeStatus(
            @PathVariable UUID deviceId, @RequestBody Map<String, Object> body) {
        String mode = body.get("mode") == null ? "" : String.valueOf(body.get("mode")).trim();
        statusPeriodService.changeStatus(deviceId, body.get("device_status"), mode, body);
        return Result.ok(statusPeriodService.listByDevice(deviceId, true));
    }

    @PostMapping("/status/backfill")
    @Transactional
    @OperationLog(module = "asset", description = "补录设备状态历史")
    public Result<Map<String, Object>> statusBackfill(@RequestBody Map<String, Object> body) {
        return Result.ok(statusPeriodService.createBackfill(body));
    }

    @PutMapping("/status/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "修改补录设备状态草稿")
    public Result<Map<String, Object>> updateStatus(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return Result.ok(statusPeriodService.updateDraft(id, body));
    }

    @DeleteMapping("/status/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "删除补录设备状态草稿")
    public Result<Void> deleteStatus(
            @PathVariable UUID id,
            @RequestParam(value = "client", required = false, defaultValue = "web") String client) {
        statusPeriodService.deleteDraft(id, client);
        return Result.ok();
    }

    @PostMapping("/status/{id}/confirm")
    @Transactional
    @OperationLog(module = "asset", description = "确认设备状态补录生效")
    public Result<Map<String, Object>> confirmStatus(
            @PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(statusPeriodService.confirm(id, body == null ? Map.of("client", "web") : body));
    }

    private static UUID parseUuid(Object v) {
        if (v == null) return null;
        if (v instanceof UUID u) return u;
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        try {
            return UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }
}
