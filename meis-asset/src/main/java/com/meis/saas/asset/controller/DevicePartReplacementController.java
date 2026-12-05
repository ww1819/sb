package com.meis.saas.asset.controller;

import com.meis.saas.asset.service.DevicePartReplacementService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.excel.ExcelImportHelper;
import com.meis.saas.common.excel.ImportFieldDef;
import com.meis.saas.common.result.Result;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AST-PART-01/02：非维修配件更换补录与 Excel 导入。
 */
@RestController
@RequestMapping("/api/asset/part-replacement")
@RequiredArgsConstructor
public class DevicePartReplacementController {
    private static final List<ImportFieldDef> IMPORT_FIELDS = List.of(
            ImportFieldDef.builder().fieldKey("part_code").fieldLabel("配件编码").fieldType("string")
                    .targetColumn("part_code").required(false).sortOrder(1).extension(false).remark("可与名称二选一").build(),
            ImportFieldDef.builder().fieldKey("part_name").fieldLabel("配件名称").fieldType("string")
                    .targetColumn("part_name").required(false).sortOrder(2).extension(false).remark("可与编码二选一").build(),
            ImportFieldDef.builder().fieldKey("quantity").fieldLabel("数量").fieldType("number")
                    .targetColumn("quantity").required(true).sortOrder(3).extension(false).remark("默认1").build(),
            ImportFieldDef.builder().fieldKey("unit_price").fieldLabel("单价").fieldType("number")
                    .targetColumn("unit_price").required(false).sortOrder(4).extension(false).remark("").build(),
            ImportFieldDef.builder().fieldKey("replaced_at").fieldLabel("更换时间").fieldType("datetime")
                    .targetColumn("replaced_at").required(false).sortOrder(5).extension(false).remark("空则取导入时刻").build(),
            ImportFieldDef.builder().fieldKey("supplier_name").fieldLabel("供应商").fieldType("string")
                    .targetColumn("supplier_name").required(false).sortOrder(6).extension(false).remark("").build(),
            ImportFieldDef.builder().fieldKey("part_channel").fieldLabel("途径").fieldType("string")
                    .targetColumn("part_channel").required(false).sortOrder(7).extension(false)
                    .remark("报修维修/维保/手工补录").build(),
            ImportFieldDef.builder().fieldKey("cost_bearer").fieldLabel("费用承担").fieldType("string")
                    .targetColumn("cost_bearer").required(false).sortOrder(8).extension(false)
                    .remark("医院科室/维保服务商").build(),
            ImportFieldDef.builder().fieldKey("vendor_company_name").fieldLabel("维保公司").fieldType("string")
                    .targetColumn("vendor_company_name").required(false).sortOrder(9).extension(false).remark("").build(),
            ImportFieldDef.builder().fieldKey("remark").fieldLabel("备注").fieldType("string")
                    .targetColumn("remark").required(false).sortOrder(10).extension(false).remark("").build()
    );

    private final DevicePartReplacementService partReplacementService;

    @GetMapping("/by-device/{deviceId}")
    public Result<List<Map<String, Object>>> byDevice(
            @PathVariable UUID deviceId,
            @RequestParam(value = "include_draft", required = false, defaultValue = "true") boolean includeDraft) {
        return Result.ok(partReplacementService.listByDevice(deviceId, includeDraft));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "asset", description = "新增非维修配件更换")
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        return Result.ok(partReplacementService.create(body));
    }

    @PutMapping("/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "修改非维修配件更换草稿")
    public Result<Map<String, Object>> update(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return Result.ok(partReplacementService.updateDraft(id, body));
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "删除非维修配件更换草稿")
    public Result<Void> delete(@PathVariable UUID id) {
        partReplacementService.deleteDraft(id);
        return Result.ok();
    }

    @PostMapping("/{id}/confirm")
    @Transactional
    @OperationLog(module = "asset", description = "确认非维修配件更换生效")
    public Result<Map<String, Object>> confirm(@PathVariable UUID id) {
        return Result.ok(partReplacementService.confirm(id));
    }

    @GetMapping("/import/template")
    @OperationLog(module = "asset", description = "下载配件更换导入模板")
    public void importTemplate(HttpServletResponse resp) throws Exception {
        ExcelImportHelper.writeTemplate(resp, "配件更换导入模板.xlsx", IMPORT_FIELDS);
    }

    @PostMapping("/import")
    @Transactional
    @OperationLog(module = "asset", description = "导入非维修配件更换")
    public Result<Map<String, Object>> importExcel(
            @RequestParam("device_id") UUID deviceId,
            @RequestParam("file") MultipartFile file) throws Exception {
        List<Map<String, String>> rows = ExcelImportHelper.parseRows(file, IMPORT_FIELDS);
        return Result.ok(partReplacementService.importRows(deviceId, rows));
    }
}
