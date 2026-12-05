package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import com.meis.saas.purchase.support.PurchaseDeviceParamService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** PUR-PARAM-01：设备参数单。 */
@RestController
@RequestMapping("/api/purchase/device-param")
@RequiredArgsConstructor
public class PurchaseDeviceParamController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final PurchaseDeviceParamService service;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String planId) {
        return Result.ok(service.page(query, status, planId));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(service.get(id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "purchase", description = "保存设备参数单")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        return Result.ok(service.save(body));
    }

    @PostMapping("/from-plan/{planId:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "purchase", description = "从采购申请创建设备参数单")
    public Result<Map<String, Object>> fromPlan(@PathVariable UUID planId,
                                                @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.createFromPlan(planId, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/submit")
    @Transactional
    @OperationLog(module = "purchase", description = "提交设备参数单")
    public Result<Map<String, Object>> submit(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.submit(id, body));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/revert-draft")
    @Transactional
    @OperationLog(module = "purchase", description = "设备参数单撤回草稿")
    public Result<Map<String, Object>> revertDraft(@PathVariable UUID id,
                                                   @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(service.revertDraft(id, body));
    }

    @DeleteMapping("/{id:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "purchase", description = "删除设备参数单")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        service.delete(id, body);
        return Result.ok();
    }

    @GetMapping("/{id:" + UUID_PATH + "}/export-word")
    @OperationLog(module = "purchase", description = "导出设备参数 Word")
    public ResponseEntity<byte[]> exportWord(@PathVariable UUID id) {
        Map<String, Object> row = service.get(id);
        byte[] bytes = service.exportWord(id);
        String filename = "设备参数_" + Objects.toString(row.get("param_no"), id.toString()) + ".docx";
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(bytes);
    }
}
