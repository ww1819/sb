package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.excel.ImportResult;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.result.Result;
import com.meis.saas.purchase.support.PurchaseCentralCatalogService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/** PUR-DOC-GAP D8：集采目录主数据。 */
@RestController
@RequestMapping("/api/purchase/central-catalog")
@RequiredArgsConstructor
public class PurchaseCentralCatalogController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final PurchaseCentralCatalogService service;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) Boolean activeOnly) {
        return Result.ok(service.page(query, activeOnly));
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(service.get(id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "purchase", description = "保存集采目录")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        return Result.ok(service.save(body));
    }

    @DeleteMapping("/{id:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "purchase", description = "删除集采目录")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        service.delete(id, body);
        return Result.ok();
    }

    @GetMapping("/import/template")
    public void template(HttpServletResponse resp) throws IOException {
        service.writeTemplate(resp);
    }

    @PostMapping("/import")
    @Transactional
    @OperationLog(module = "purchase", description = "导入集采目录")
    public Result<ImportResult> importFile(@RequestParam("file") MultipartFile file,
                                           @RequestParam(required = false) String client) throws IOException {
        return Result.ok(service.importFile(file, Map.of("client", client != null ? client : "web")));
    }
}
