package com.meis.saas.special.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.feature.FeatureCapabilityService;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import com.meis.saas.special.service.SharedUnmannedAuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/** SHR-UNMANNED 二期：免审开锁授权名单。 */
@RestController
@RequestMapping("/api/shared/unmanned-auth")
@RequiredArgsConstructor
public class SharedUnmannedAuthController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final SharedUnmannedAuthService authService;
    private final FeatureCapabilityService features;

    @GetMapping("/settings")
    public Result<Map<String, Object>> settings() {
        features.requireEnabled(FeatureCapabilityService.LOCK, "智能锁");
        return Result.ok(authService.settings());
    }

    @PutMapping("/settings")
    @Transactional
    @OperationLog(module = "shared", description = "无人值守免审开关")
    public Result<Map<String, Object>> updateSettings(@RequestBody Map<String, Object> body) {
        features.requireEnabled(FeatureCapabilityService.LOCK, "智能锁");
        return Result.ok(authService.updateSettings(body));
    }

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query) {
        features.requireEnabled(FeatureCapabilityService.LOCK, "智能锁");
        return Result.ok(authService.page(query));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        features.requireEnabled(FeatureCapabilityService.LOCK, "智能锁");
        return Result.ok(authService.get(id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "shared", description = "保存无人值守免审授权")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        features.requireEnabled(FeatureCapabilityService.LOCK, "智能锁");
        return Result.ok(authService.save(body));
    }

    @DeleteMapping("/{id:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "shared", description = "删除无人值守免审授权")
    public Result<Void> delete(@PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
        features.requireEnabled(FeatureCapabilityService.LOCK, "智能锁");
        authService.delete(id, body);
        return Result.ok();
    }
}
