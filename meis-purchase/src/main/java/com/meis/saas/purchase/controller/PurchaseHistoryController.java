package com.meis.saas.purchase.controller;

import com.meis.saas.common.result.Result;
import com.meis.saas.purchase.support.PurchaseHistoryGraphService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/** PUR-HIST-NET-01：历程链 / 历程网投影 API */
@RestController
@RequestMapping("/api/purchase/history")
@RequiredArgsConstructor
public class PurchaseHistoryController {
    private final PurchaseHistoryGraphService graphService;

    @GetMapping("/resolve")
    public Result<Map<String, Object>> resolve(@RequestParam String docType,
                                               @RequestParam UUID docId) {
        return Result.ok(graphService.resolve(docType, docId));
    }

    /** PUR-HIST-PERF-01：检索只定位 */
    @GetMapping("/locate")
    public Result<Map<String, Object>> locate(@RequestParam String keyword) {
        return Result.ok(graphService.locateKeyword(keyword));
    }

    @GetMapping("/chain/{chainId}")
    public Result<Map<String, Object>> chain(@PathVariable UUID chainId,
                                             @RequestParam(required = false) String highlightNodeId,
                                             @RequestParam(required = false, defaultValue = "skeleton") String detail) {
        return Result.ok(graphService.chainView(chainId, highlightNodeId, detail));
    }

    @GetMapping("/chain/{chainId}/matrix")
    public Result<Map<String, Object>> matrix(@PathVariable UUID chainId) {
        return Result.ok(graphService.slotMatrix(chainId));
    }

    @GetMapping("/slot/{slotId}")
    public Result<Map<String, Object>> slotExpand(@PathVariable UUID slotId) {
        return Result.ok(graphService.slotExpand(slotId));
    }

    @GetMapping("/network")
    public Result<Map<String, Object>> network(
            @RequestParam(required = false) UUID chainId,
            @RequestParam(required = false) UUID deviceId,
            @RequestParam(required = false) String docType,
            @RequestParam(required = false) UUID docId,
            @RequestParam(required = false) String projection,
            @RequestParam(required = false, defaultValue = "skeleton") String detail) {
        return Result.ok(graphService.networkView(chainId, deviceId, docType, docId, projection, detail));
    }

    /** PUR-HIST-NET-01 §6：点击任意对象展开全关联接续链 + 泳道投影 */
    @GetMapping("/focus")
    public Result<Map<String, Object>> focus(
            @RequestParam(required = false) String nodeType,
            @RequestParam(required = false) String nodeId) {
        return Result.ok(graphService.focusView(nodeType, nodeId));
    }
}
