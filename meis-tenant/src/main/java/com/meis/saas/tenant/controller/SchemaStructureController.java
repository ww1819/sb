package com.meis.saas.tenant.controller;

import com.meis.saas.common.result.Result;
import com.meis.saas.common.tenant.TenantConstants;
import com.meis.saas.tenant.service.SchemaStructureService;
import com.meis.saas.tenant.service.TenantService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * PLT-SCHEMA-VER-01：租户库结构版本查询与手动补全（仿 SPD /monitor/sqlInit）。
 */
@RestController
@RequestMapping("/api/tenant/schema-structure")
@RequiredArgsConstructor
public class SchemaStructureController {

    private final SchemaStructureService schemaStructureService;
    private final TenantService tenantService;

    @GetMapping("/status")
    public Result<Map<String, Object>> status(
            @RequestHeader(value = TenantConstants.HEADER_USER_TYPE, required = false) String userType) {
        tenantService.requirePlatformAdmin(userType);
        return Result.ok(schemaStructureService.status());
    }

    @PostMapping("/ensure")
    public Result<Map<String, Object>> ensure(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestHeader(value = TenantConstants.HEADER_USER_TYPE, required = false) String userType,
            @RequestHeader(value = TenantConstants.HEADER_USERNAME, required = false) String userName) {
        tenantService.requirePlatformAdmin(userType);
        boolean force = false;
        String schema = null;
        if (body != null) {
            Object f = body.get("force");
            force = Boolean.TRUE.equals(f) || "true".equalsIgnoreCase(String.valueOf(f)) || "1".equals(String.valueOf(f));
            if (body.get("schema") != null) {
                schema = String.valueOf(body.get("schema"));
            } else if (body.get("tenantCode") != null) {
                schema = String.valueOf(body.get("tenantCode"));
            }
        }
        String operator = (userName != null && !userName.isBlank()) ? userName : "platform-admin";
        Map<String, Object> result = schemaStructureService.ensureManual(force, schema, operator);
        if (Boolean.TRUE.equals(result.get("busy"))) {
            return Result.fail(String.valueOf(result.get("message")));
        }
        if (Boolean.FALSE.equals(result.get("ok"))) {
            return Result.fail(String.valueOf(result.getOrDefault("message", "结构补全失败")));
        }
        return Result.ok(result);
    }
}
