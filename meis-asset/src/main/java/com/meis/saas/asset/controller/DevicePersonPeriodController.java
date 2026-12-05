package com.meis.saas.asset.controller;

import com.meis.saas.asset.service.DevicePersonPeriodService;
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
 * AST-PERSON-01：责任人/保管人/领用人区间。
 */
@RestController
@RequestMapping("/api/asset/person-period")
@RequiredArgsConstructor
public class DevicePersonPeriodController {
    private final DevicePersonPeriodService personPeriodService;

    @GetMapping("/by-device/{deviceId}")
    public Result<List<Map<String, Object>>> byDevice(
            @PathVariable UUID deviceId,
            @RequestParam(value = "include_draft", required = false, defaultValue = "false") boolean includeDraft) {
        return Result.ok(personPeriodService.listByDevice(deviceId, includeDraft));
    }

    @PostMapping("/backfill")
    @Transactional
    @OperationLog(module = "asset", description = "补录责任人历史")
    public Result<Map<String, Object>> backfill(@RequestBody Map<String, Object> body) {
        return Result.ok(personPeriodService.createBackfill(body));
    }

    @PutMapping("/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "修改补录责任人草稿")
    public Result<Map<String, Object>> update(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return Result.ok(personPeriodService.updateDraft(id, body));
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "删除补录责任人草稿")
    public Result<Void> delete(@PathVariable UUID id) {
        personPeriodService.deleteDraft(id);
        return Result.ok();
    }

    @PostMapping("/{id}/confirm")
    @Transactional
    @OperationLog(module = "asset", description = "确认责任人补录生效")
    public Result<Map<String, Object>> confirm(@PathVariable UUID id) {
        return Result.ok(personPeriodService.confirm(id));
    }

    @PostMapping("/device/{deviceId}/change")
    @Transactional
    @OperationLog(module = "asset", description = "变更设备责任人")
    public Result<List<Map<String, Object>>> change(
            @PathVariable UUID deviceId, @RequestBody Map<String, Object> body) {
        String role = body.get("person_role") == null ? "" : String.valueOf(body.get("person_role")).trim();
        UUID userId = parseUuid(body.get("user_id"));
        String mode = body.get("mode") == null ? "" : String.valueOf(body.get("mode")).trim();
        boolean realTransfer = "transfer".equalsIgnoreCase(mode) || "real".equalsIgnoreCase(mode)
                || "manual_transfer".equalsIgnoreCase(mode);
        boolean correct = "correct".equalsIgnoreCase(mode) || "manual_correct".equalsIgnoreCase(mode);
        if (!realTransfer && !correct) {
            throw new BizException(400, "mode 须为 transfer（真变更）或 correct（纠错）");
        }
        personPeriodService.changePerson(deviceId, role, userId, realTransfer);
        return Result.ok(personPeriodService.listByDevice(deviceId, true));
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
