package com.meis.saas.asset.controller;

import com.meis.saas.asset.service.DeviceLifecycleService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/asset/device")
@RequiredArgsConstructor
public class DeviceLifecycleController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final DeviceLifecycleService lifecycleService;

    @GetMapping("/{id:" + UUID_PATH + "}/lifecycle")
    public Result<Map<String, Object>> lifecycle(@PathVariable UUID id) {
        return Result.ok(lifecycleService.lifecycle(id));
    }

    @GetMapping("/{id:" + UUID_PATH + "}/lifecycle/links")
    public Result<List<Map<String, Object>>> links(@PathVariable UUID id) {
        return Result.ok(lifecycleService.listLinks(id));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/lifecycle/link")
    @Transactional
    @OperationLog(module = "asset", description = "补关联采购业务链")
    public Result<Map<String, Object>> link(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        if (body.get("chain_id") == null) {
            throw new com.meis.saas.common.exception.BizException(400, "请选择业务链");
        }
        UUID chainId = UUID.fromString(body.get("chain_id").toString());
        UUID attemptId = body.get("attempt_id") != null && !body.get("attempt_id").toString().isBlank()
                ? UUID.fromString(body.get("attempt_id").toString()) : null;
        String remark = body.get("remark") != null ? body.get("remark").toString() : null;
        return Result.ok(lifecycleService.linkBackfill(id, chainId, attemptId, remark, OpsClientChannel.of(body)));
    }

    @DeleteMapping("/{id:" + UUID_PATH + "}/lifecycle/link/{linkId:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "asset", description = "解除事后补关联")
    public Result<Void> unlink(@PathVariable UUID id, @PathVariable UUID linkId,
                               @RequestBody(required = false) Map<String, Object> body) {
        lifecycleService.unlinkBackfill(id, linkId, OpsClientChannel.of(body));
        return Result.ok();
    }
}
