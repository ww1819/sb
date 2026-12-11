package com.meis.saas.special.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import com.meis.saas.special.service.DeviceLockPairService;
import com.meis.saas.special.service.SharedUnmannedLockService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/shared/lock")
@RequiredArgsConstructor
public class DeviceLockPairController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final DeviceLockPairService lockService;
    private final SharedUnmannedLockService unmannedLockService;

    /** SHR-UI-03：编号/母端码/设备编码/锁状态/绑定与启用筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) Boolean unboundOnly,
            @RequestParam(required = false) Boolean activeOnly,
            @RequestParam(required = false) String lock_pair_no,
            @RequestParam(required = false) String host_code,
            @RequestParam(required = false) String device_code,
            @RequestParam(required = false) String lock_status) {
        return Result.ok(lockService.page(query, unboundOnly, activeOnly,
                lock_pair_no, host_code, device_code, lock_status));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(lockService.get(id));
    }

    @GetMapping("/by-host/{hostCode}")
    public Result<Map<String, Object>> byHost(@PathVariable String hostCode) {
        return Result.ok(lockService.getByHostCode(hostCode));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "shared", description = "保存智能锁对")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        return Result.ok(lockService.save(body));
    }

    @DeleteMapping("/{id:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "shared", description = "删除智能锁对")
    public Result<Void> delete(@PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
        lockService.delete(id, OpsClientChannel.of(body));
        return Result.ok();
    }

    @PostMapping("/{id:" + UUID_PATH + "}/bind")
    @Transactional
    @OperationLog(module = "shared", description = "锁对绑设备")
    public Result<Map<String, Object>> bind(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        if (body.get("device_id") == null) throw new BizException(400, "请选择设备");
        UUID deviceId = UUID.fromString(body.get("device_id").toString());
        String source = body.get("source_mode") != null ? body.get("source_mode").toString() : "bind";
        String remark = body.get("remark") != null ? body.get("remark").toString() : null;
        return Result.ok(lockService.bind(id, deviceId, source, remark, OpsClientChannel.of(body)));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/unbind")
    @Transactional
    @OperationLog(module = "shared", description = "锁对解绑设备")
    public Result<Map<String, Object>> unbind(@PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
        body = body != null ? body : Map.of();
        String source = body.get("source_mode") != null ? body.get("source_mode").toString() : "unbind";
        String remark = body.get("remark") != null ? body.get("remark").toString() : null;
        return Result.ok(lockService.unbind(id, source, remark, OpsClientChannel.of(body)));
    }

    @GetMapping("/{id:" + UUID_PATH + "}/bind-history")
    public Result<List<Map<String, Object>>> bindHistory(@PathVariable UUID id) {
        return Result.ok(lockService.bindHistoryByLock(id));
    }

    @GetMapping("/by-device/{deviceId:" + UUID_PATH + "}/bind-history")
    public Result<List<Map<String, Object>>> deviceBindHistory(@PathVariable UUID deviceId) {
        return Result.ok(lockService.bindHistoryByDevice(deviceId));
    }

    @GetMapping("/by-device/{deviceId:" + UUID_PATH + "}/current")
    public Result<Map<String, Object>> currentByDevice(@PathVariable UUID deviceId) {
        return Result.ok(lockService.currentByDevice(deviceId));
    }

    /** SHR-UNMANNED-01：扫母端预览（建议开锁/归还） */
    @GetMapping("/unmanned/preview")
    public Result<Map<String, Object>> unmannedPreview(@RequestParam String hostCode) {
        return Result.ok(unmannedLockService.preview(hostCode));
    }

    /** SHR-UNMANNED-01：扫母端开锁借出（须已批准；计费起=开锁） */
    @PostMapping("/unlock")
    @Transactional
    @OperationLog(module = "shared", description = "扫母端开锁借出")
    public Result<Map<String, Object>> unlock(@RequestBody Map<String, Object> body) {
        String hostCode = body.get("host_code") != null ? body.get("host_code").toString() : null;
        if (hostCode == null || hostCode.isBlank()) throw new BizException(400, "母端码不能为空");
        return Result.ok(unmannedLockService.unlock(hostCode.trim(), body));
    }

    /** SHR-UNMANNED-01：合扣后扫母端确认归还（计费止=关锁；自动生成归还单与费用） */
    @PostMapping("/return-confirm")
    @Transactional
    @OperationLog(module = "shared", description = "合扣扫码确认归还")
    public Result<Map<String, Object>> returnConfirm(@RequestBody Map<String, Object> body) {
        String hostCode = body.get("host_code") != null ? body.get("host_code").toString() : null;
        if (hostCode == null || hostCode.isBlank()) throw new BizException(400, "母端码不能为空");
        return Result.ok(unmannedLockService.returnConfirm(hostCode.trim(), body));
    }
}
