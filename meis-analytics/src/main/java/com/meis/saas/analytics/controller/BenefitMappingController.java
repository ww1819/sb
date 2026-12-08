package com.meis.saas.analytics.controller;

import com.meis.saas.analytics.service.BenefitMappingService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/analytics/mapping")
@RequiredArgsConstructor
public class BenefitMappingController {
    private final BenefitMappingService mappingService;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query,
            @RequestParam(required = false) Boolean activeOnly,
            @RequestParam(required = false) Boolean includeHistory) {
        return Result.ok(mappingService.page(query, activeOnly, includeHistory));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(mappingService.get(id));
    }

    @GetMapping("/timeline/{deviceId}")
    public Result<List<Map<String, Object>>> timeline(@PathVariable UUID deviceId) {
        return Result.ok(mappingService.timeline(deviceId));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "analytics", description = "保存收费对照")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        return Result.ok(mappingService.save(body));
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "analytics", description = "删除收费对照")
    public Result<Void> delete(@PathVariable UUID id) {
        mappingService.softDelete(id);
        return Result.ok();
    }
}
