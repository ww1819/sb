package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import com.meis.saas.purchase.support.PurchaseBidService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/** PUR-STATUS-ORTHO-01 批次1：标包 / 采购方式。 */
@RestController
@RequestMapping("/api/purchase/bid")
@RequiredArgsConstructor
public class PurchaseBidController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final PurchaseBidService service;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String purchaseMethod,
            @RequestParam(required = false) String bidPublishStatus,
            @RequestParam(required = false) String selfCheckStatus,
            @RequestParam(required = false) String bidExecStatus) {
        return Result.ok(service.page(query, purchaseMethod, bidPublishStatus, selfCheckStatus, bidExecStatus));
    }

    /** 合同挂标包下拉：仅已发布 */
    @GetMapping("/list")
    public Result<PageResult<Map<String, Object>>> list(PageQuery query) {
        if (query.getSize() <= 0) query.setSize(500);
        return Result.ok(service.page(query, null, "published", null, null));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(service.get(id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "purchase", description = "保存标包")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        return Result.ok(service.save(body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/self-check/{action}")
    @Transactional
    @OperationLog(module = "purchase", description = "标包办内自查")
    public Result<Map<String, Object>> selfCheck(@PathVariable UUID id,
                                                 @PathVariable String action,
                                                 @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.selfCheck(id, action, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/publish")
    @Transactional
    @OperationLog(module = "purchase", description = "标包发布")
    public Result<Map<String, Object>> publish(@PathVariable UUID id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.publish(id, body));
    }

    /** 推进执行轴：body.target 或路径 action = clarifying|bidding|opened|evaluating|awarded */
    @PostMapping("/{id:" + UUID_PATH + "}/exec/{action}")
    @Transactional
    @OperationLog(module = "purchase", description = "标包执行推进")
    public Result<Map<String, Object>> advanceExec(@PathVariable UUID id,
                                                   @PathVariable String action,
                                                   @RequestBody(required = false) Map<String, Object> body) {
        String target = action;
        if (body != null && body.get("target") != null && !String.valueOf(body.get("target")).isBlank()) {
            target = String.valueOf(body.get("target"));
        }
        return Result.ok(service.advanceExec(id, target, body));
    }

    /** FILL-02：公示/预审/谈判历程打点（event=notice|prequal|negotiate） */
    @PostMapping("/{id:" + UUID_PATH + "}/milestone/{event}")
    @Transactional
    @OperationLog(module = "purchase", description = "标包历程打点")
    public Result<Map<String, Object>> milestone(@PathVariable UUID id,
                                                 @PathVariable String event,
                                                 @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.milestone(id, event, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/suspend")
    @Transactional
    @OperationLog(module = "purchase", description = "标包挂起")
    public Result<Map<String, Object>> suspend(@PathVariable UUID id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.suspend(id, false, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/resume")
    @Transactional
    @OperationLog(module = "purchase", description = "标包恢复")
    public Result<Map<String, Object>> resume(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.suspend(id, true, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/void")
    @Transactional
    @OperationLog(module = "purchase", description = "作废标包")
    public Result<Map<String, Object>> voidBid(@PathVariable UUID id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.voidBid(id, body));
    }

    @DeleteMapping("/{id:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "purchase", description = "删除标包")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        service.delete(id, body);
        return Result.ok();
    }
}
