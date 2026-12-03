package com.meis.saas.asset.controller;

import com.meis.saas.asset.service.FinanceAssetSyncService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.feature.FeatureCapabilityService;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/** AST-FIN-SYNC-01：财务台账同步入（软件壳）。 */
@RestController
@RequestMapping("/api/asset/finance-sync")
@RequiredArgsConstructor
public class FinanceAssetSyncController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final FinanceAssetSyncService syncService;
    private final FeatureCapabilityService features;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query) {
        features.requireEnabled(FeatureCapabilityService.FIN_SYNC, "财务同步建档");
        return Result.ok(syncService.page(query));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        features.requireEnabled(FeatureCapabilityService.FIN_SYNC, "财务同步建档");
        return Result.ok(syncService.get(id));
    }

    /** Mock 预览：不落台账，只写批次明细动作。 */
    @PostMapping("/pull-mock/preview")
    @Transactional
    @OperationLog(module = "asset", description = "财务同步 Mock 预览")
    public Result<Map<String, Object>> preview(@RequestBody(required = false) Map<String, Object> body) {
        features.requireEnabled(FeatureCapabilityService.FIN_SYNC, "财务同步建档");
        return Result.ok(syncService.pullMock(true, OpsClientChannel.of(body)));
    }

    /** Mock 执行：按冲突策略新建台账（skip_existing 默认）。 */
    @PostMapping("/pull-mock")
    @Transactional
    @OperationLog(module = "asset", description = "财务同步 Mock 拉取执行")
    public Result<Map<String, Object>> pull(@RequestBody(required = false) Map<String, Object> body) {
        features.requireEnabled(FeatureCapabilityService.FIN_SYNC, "财务同步建档");
        return Result.ok(syncService.pullMock(false, OpsClientChannel.of(body)));
    }
}
