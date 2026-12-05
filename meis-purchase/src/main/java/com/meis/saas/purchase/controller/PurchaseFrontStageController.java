package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import com.meis.saas.purchase.support.PurchaseFrontStageService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/** PUR-FRONT-01：招标前阶段单据。 */
@RestController
@RequestMapping("/api/purchase/front-stage")
@RequiredArgsConstructor
public class PurchaseFrontStageController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final PurchaseFrontStageService service;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String stage,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String planId) {
        return Result.ok(service.page(query, stage, result, planId));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(service.get(id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "purchase", description = "保存招标前阶段")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        Map<String, Object> row = service.save(body);
        return Result.ok(row).withWarnings(service.tcoWarnings(row));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/pass")
    @Transactional
    @OperationLog(module = "purchase", description = "招标前阶段通过")
    public Result<Map<String, Object>> pass(@PathVariable UUID id,
                                            @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.decide(id, "passed", body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/reject")
    @Transactional
    @OperationLog(module = "purchase", description = "招标前阶段驳回")
    public Result<Map<String, Object>> reject(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.decide(id, "rejected", body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/cancel")
    @Transactional
    @OperationLog(module = "purchase", description = "招标前阶段取消")
    public Result<Map<String, Object>> cancel(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.decide(id, "cancelled", body));
    }

    @DeleteMapping("/{id:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "purchase", description = "删除招标前阶段草稿")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        service.delete(id, body);
        return Result.ok();
    }
}
