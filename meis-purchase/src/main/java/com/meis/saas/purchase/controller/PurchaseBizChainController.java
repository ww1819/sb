package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import com.meis.saas.purchase.support.PurchaseBizChainService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/purchase/biz-chain")
@RequiredArgsConstructor
public class PurchaseBizChainController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final PurchaseBizChainService chainService;
    private final com.meis.saas.purchase.support.PurchaseUnitSlotService unitSlotService;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(value = "interrupt_only", required = false) String interruptOnly) {
        if (interruptOnly != null && !interruptOnly.isBlank()) {
            if (query.getFilters() == null) query.setFilters(new java.util.HashMap<>());
            query.getFilters().put("interrupt_only", interruptOnly);
        }
        return Result.ok(chainService.page(query));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(chainService.get(id));
    }

    @PostMapping("/ensure-from-plan/{planId:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "purchase", description = "确保采购过程")
    public Result<Map<String, Object>> ensureFromPlan(@PathVariable UUID planId,
                                                      @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(chainService.ensureFromPlan(planId, OpsClientChannel.of(body)));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/attempts")
    @Transactional
    @OperationLog(module = "purchase", description = "同一采购过程再开一轮招标")
    public Result<Map<String, Object>> fork(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        String forkReason = body.get("fork_reason") != null ? body.get("fork_reason").toString() : "rebidding";
        String closeResult = body.get("close_result") != null ? body.get("close_result").toString() : "failed_bid";
        String remark = body.get("remark") != null ? body.get("remark").toString() : null;
        return Result.ok(chainService.forkAttempt(id, forkReason, closeResult, remark, OpsClientChannel.of(body)));
    }

    /** PUR-CHAIN / AST-LC：采购追溯 DAG（Attempt 树 + 重组衍生） */
    @GetMapping("/{id:" + UUID_PATH + "}/dag")
    public Result<Map<String, Object>> dag(@PathVariable UUID id) {
        return Result.ok(chainService.dag(id));
    }

    /** 重新组包 = 新 Chain（挂 origin_chain_id） */
    @PostMapping("/{id:" + UUID_PATH + "}/repack")
    @Transactional
    @OperationLog(module = "purchase", description = "采购过程重新组包")
    public Result<Map<String, Object>> repack(@PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
        body = body != null ? body : Map.of();
        String title = body.get("title") != null ? body.get("title").toString() : null;
        String remark = body.get("remark") != null ? body.get("remark").toString() : null;
        Map<String, Object> created = chainService.repack(id, title, remark, OpsClientChannel.of(body));
        Object newId = created.get("id");
        if (newId != null) {
            unitSlotService.onRepack(id, UUID.fromString(newId.toString()),
                    created.get("chain_no") != null ? created.get("chain_no").toString() : null,
                    OpsClientChannel.of(body));
        }
        return Result.ok(created);
    }
}
