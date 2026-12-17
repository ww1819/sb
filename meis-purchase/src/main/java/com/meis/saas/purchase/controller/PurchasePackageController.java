package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import com.meis.saas.purchase.support.PurchasePackageService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/** PUR-STATUS-ORTHO-01 批次1：组包单。 */
@RestController
@RequestMapping("/api/purchase/package")
@RequiredArgsConstructor
public class PurchasePackageController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final PurchasePackageService service;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String packageLockStatus,
            @RequestParam(required = false) String selfCheckStatus) {
        return Result.ok(service.page(query, packageLockStatus, selfCheckStatus));
    }

    @GetMapping("/candidate-items")
    public Result<PageResult<Map<String, Object>>> candidateItems(
            PageQuery query,
            @RequestParam(required = false) UUID excludePackageId) {
        return Result.ok(service.candidateItems(query, excludePackageId));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(service.get(id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "purchase", description = "保存组包单")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        return Result.ok(service.save(body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/self-check/{action}")
    @Transactional
    @OperationLog(module = "purchase", description = "组包办内自查")
    public Result<Map<String, Object>> selfCheck(@PathVariable UUID id,
                                                 @PathVariable String action,
                                                 @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.selfCheck(id, action, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/lock")
    @Transactional
    @OperationLog(module = "purchase", description = "组包锁定")
    public Result<Map<String, Object>> lock(@PathVariable UUID id,
                                            @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.lock(id, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/suspend")
    @Transactional
    @OperationLog(module = "purchase", description = "组包挂起")
    public Result<Map<String, Object>> suspend(@PathVariable UUID id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.suspend(id, false, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/resume")
    @Transactional
    @OperationLog(module = "purchase", description = "组包恢复")
    public Result<Map<String, Object>> resume(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.suspend(id, true, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/void")
    @Transactional
    @OperationLog(module = "purchase", description = "作废组包单")
    public Result<Map<String, Object>> voidPackage(@PathVariable UUID id,
                                                   @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.voidPackage(id, body));
    }

    @DeleteMapping("/{id:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "purchase", description = "删除组包单")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        service.delete(id, body);
        return Result.ok();
    }
}
