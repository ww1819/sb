package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import com.meis.saas.purchase.support.PurchaseUnitSlotService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** PUR-TRACE-SLOT-01：采购台份。 */
@RestController
@RequestMapping("/api/purchase/unit-slot")
@RequiredArgsConstructor
public class PurchaseUnitSlotController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final PurchaseUnitSlotService slotService;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query) {
        return Result.ok(slotService.page(query));
    }

    @GetMapping("/resolve")
    public Result<Map<String, Object>> resolve(@RequestParam String keyword) {
        return Result.ok(slotService.resolve(keyword));
    }

    @GetMapping("/by-plan/{planId:" + UUID_PATH + "}")
    public Result<List<Map<String, Object>>> byPlan(@PathVariable UUID planId) {
        return Result.ok(slotService.listByPlan(planId));
    }

    @GetMapping("/by-chain/{chainId:" + UUID_PATH + "}")
    public Result<List<Map<String, Object>>> byChain(@PathVariable UUID chainId) {
        return Result.ok(slotService.listByChain(chainId));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(slotService.get(id));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/bind")
    @Transactional
    @OperationLog(module = "purchase", description = "台份绑定设备")
    public Result<Map<String, Object>> bind(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return Result.ok(slotService.bind(id, body != null ? body : Map.of()));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/unbind")
    @Transactional
    @OperationLog(module = "purchase", description = "台份解除绑定")
    public Result<Map<String, Object>> unbind(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(slotService.unbind(id, body != null ? body : Map.of()));
    }
}
