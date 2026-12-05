package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.result.Result;
import com.meis.saas.purchase.support.PurchaseDocItemDeviceService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/** PLT-PUR-DEV-LINK-01：采购明细与台账关联 */
@RestController
@RequestMapping("/api/purchase/item-device")
@RequiredArgsConstructor
public class PurchaseDocItemDeviceController {
    private final PurchaseDocItemDeviceService service;

    @GetMapping
    public Result<List<Map<String, Object>>> list(
            @RequestParam(required = false) String doc_entity_type,
            @RequestParam(required = false) String doc_id,
            @RequestParam(required = false) String item_entity_type,
            @RequestParam(required = false) String item_id,
            @RequestParam(required = false) String device_id) {
        if (device_id != null && !device_id.isBlank()) {
            return Result.ok(service.listByDevice(UUID.fromString(device_id)));
        }
        if (item_entity_type != null && item_id != null && !item_id.isBlank()) {
            return Result.ok(service.listByItem(item_entity_type, UUID.fromString(item_id)));
        }
        if (doc_entity_type != null && doc_id != null && !doc_id.isBlank()) {
            return Result.ok(service.listByDoc(doc_entity_type, UUID.fromString(doc_id)));
        }
        throw new BizException(400, "请传 doc_entity_type+doc_id 或 item_entity_type+item_id 或 device_id");
    }

    @PostMapping("/link")
    @Transactional
    @OperationLog(module = "purchase", description = "明细关联台账")
    public Result<Map<String, Object>> link(@RequestBody Map<String, Object> body) {
        String itemType = requireText(body.get("item_entity_type"), "item_entity_type");
        UUID itemId = UUID.fromString(requireText(body.get("item_id"), "item_id"));
        List<UUID> deviceIds = parseDeviceIds(body.get("device_ids"));
        if (deviceIds.isEmpty()) throw new BizException(400, "请选择设备");
        return Result.ok(service.linkDevices(itemType, itemId, deviceIds, body));
    }

    @PostMapping("/from-devices")
    @Transactional
    @OperationLog(module = "purchase", description = "从台账生成明细并关联")
    public Result<Map<String, Object>> fromDevices(@RequestBody Map<String, Object> body) {
        String docType = requireText(body.get("doc_entity_type"), "doc_entity_type");
        UUID docId = UUID.fromString(requireText(body.get("doc_id"), "doc_id"));
        List<UUID> deviceIds = parseDeviceIds(body.get("device_ids"));
        if (deviceIds.isEmpty()) throw new BizException(400, "请选择设备");
        return Result.ok(service.fromDevices(docType, docId, deviceIds, body));
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "purchase", description = "取消明细台账关联")
    public Result<Void> unlink(@PathVariable UUID id, @RequestBody(required = false) Map<String, Object> body) {
        service.unlink(id, body);
        return Result.ok();
    }

    private static String requireText(Object v, String field) {
        if (v == null || v.toString().isBlank()) throw new BizException(400, field + " 不能为空");
        return v.toString().trim();
    }

    @SuppressWarnings("unchecked")
    private static List<UUID> parseDeviceIds(Object raw) {
        List<UUID> out = new ArrayList<>();
        if (raw instanceof List<?> list) {
            for (Object o : list) {
                if (o == null || o.toString().isBlank()) continue;
                out.add(UUID.fromString(o.toString()));
            }
        }
        return out;
    }
}
