package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import com.meis.saas.purchase.support.PurchasePreDeviceService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/** PUR-PRELEDGER-01：验收预台账。 */
@RestController
@RequestMapping("/api/purchase/pre-device")
@RequiredArgsConstructor
public class PurchasePreDeviceController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final PurchasePreDeviceService service;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String acceptanceId) {
        return Result.ok(service.page(query, status, acceptanceId));
    }

    @GetMapping("/item-status")
    public Result<Map<String, Object>> itemStatus(@RequestParam String acceptanceDeviceId) {
        if (acceptanceDeviceId == null || acceptanceDeviceId.isBlank()) {
            throw new BizException(400, "请指定验收明细");
        }
        return Result.ok(service.itemStatus(UUID.fromString(acceptanceDeviceId.trim())));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(service.get(id));
    }

    @PostMapping("/create-from-acceptance")
    @Transactional
    @OperationLog(module = "purchase", description = "验收明细生成预台账")
    public Result<Map<String, Object>> createFromAcceptance(@RequestBody Map<String, Object> body) {
        Object raw = body.get("acceptance_device_id");
        if (raw == null || raw.toString().isBlank()) throw new BizException(400, "请指定验收设备明细");
        return Result.ok(service.createFromAcceptance(UUID.fromString(raw.toString()), body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/submit-review")
    @Transactional
    @OperationLog(module = "purchase", description = "预台账提交审核")
    public Result<Map<String, Object>> submitReview(@PathVariable UUID id,
                                                    @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.submitReview(id, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/approve")
    @Transactional
    @OperationLog(module = "purchase", description = "预台账审核通过")
    public Result<Map<String, Object>> approve(@PathVariable UUID id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.approve(id, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/reject")
    @Transactional
    @OperationLog(module = "purchase", description = "预台账审核驳回")
    public Result<Map<String, Object>> reject(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.reject(id, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/convert")
    @Transactional
    @OperationLog(module = "purchase", description = "预台账转正式台账")
    public Result<Map<String, Object>> convert(@PathVariable UUID id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.convert(id, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/cancel")
    @Transactional
    @OperationLog(module = "purchase", description = "预台账作废")
    public Result<Map<String, Object>> cancel(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.cancel(id, body));
    }
}
