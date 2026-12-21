package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.doc.BizWordTemplateSupport;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.file.RepairHighDocArchiveService;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.result.Result;
import com.meis.saas.common.tenant.TenantContext;
import com.meis.saas.common.workflow.ApprovalInstanceService;
import com.meis.saas.purchase.support.PurchaseBizChainService;
import com.meis.saas.purchase.support.PurchaseChainService;
import com.meis.saas.purchase.support.PurchaseComplianceSupport;
import com.meis.saas.purchase.support.PurchaseDocItemDeviceService;
import com.meis.saas.purchase.support.PurchasePageQueries;
import com.meis.saas.purchase.support.PurchasePlanAcceptSupport;
import com.meis.saas.purchase.support.PurchasePlanBackfillService;
import com.meis.saas.purchase.support.PurchasePlanBudgetSupport;
import com.meis.saas.purchase.support.PurchasePlanSuspendSupport;
import com.meis.saas.purchase.support.PurchasePlanItemRules;
import com.meis.saas.purchase.support.PurchasePlanTimelineSupport;
import com.meis.saas.purchase.support.PurchaseValidators;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
@RequestMapping("/api/purchase/plan")
@RequiredArgsConstructor
public class PurchasePlanController {
    private final JdbcTemplate jdbc;
    private final ApprovalInstanceService approvalService;
    private final PurchaseBizChainService bizChainService;
    private final PurchaseDocItemDeviceService itemDeviceService;
    private final RepairHighDocArchiveService repairHighArchiveService;
    private final PurchasePlanAcceptSupport acceptSupport;
    private final PurchasePlanSuspendSupport suspendSupport;
    private final PurchasePlanTimelineSupport timelineSupport;
    private final PurchasePlanBackfillService backfillService;
    private final PurchasePlanBudgetSupport budgetSupport;
    private final com.meis.saas.purchase.support.PurchaseUnitSlotService unitSlotService;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query,
            @RequestParam(required = false) String approval_status,
            @RequestParam(required = false) String apply_confirm_status,
            @RequestParam(required = false) String accept_status,
            @RequestParam(required = false) String void_status,
            @RequestParam(required = false) String suspend_status,
            @RequestParam(required = false) String submit_status,
            @RequestParam(required = false) String purchase_phase,
            @RequestParam(required = false) Integer plan_year,
            @RequestParam(required = false) String plan_type,
            @RequestParam(required = false) String dept_id,
            @RequestParam(required = false) String campus_id,
            @RequestParam(required = false) String plan_code,
            @RequestParam(required = false) String fill_dateFrom,
            @RequestParam(required = false) String fill_dateTo) {
        return Result.ok(PurchasePageQueries.planPage(jdbc, query, approval_status, apply_confirm_status,
                accept_status, plan_year, plan_type, dept_id, void_status, suspend_status,
                submit_status, purchase_phase, plan_code, campus_id, fill_dateFrom, fill_dateTo));
    }

    @GetMapping("/{id:[0-9a-fA-F\\-]{36}}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        List<Map<String, Object>> plans = jdbc.queryForList(
                "SELECT * FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), id);
        if (plans.isEmpty()) throw new BizException(404, "plan not found");
        Map<String, Object> plan = plans.get(0);
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT * FROM purchase_plan_item WHERE plan_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null), id);
        backfillPlanFromFirstItem(plan, items);
        if (plan.get("fill_date") == null && plan.get("created_at") != null) {
            Object created = plan.get("created_at");
            if (created instanceof java.sql.Timestamp ts) {
                plan.put("fill_date", ts.toLocalDateTime().toLocalDate().toString());
            } else if (created instanceof java.time.OffsetDateTime odt) {
                plan.put("fill_date", odt.toLocalDate().toString());
            } else if (created instanceof java.time.LocalDateTime ldt) {
                plan.put("fill_date", ldt.toLocalDate().toString());
            }
        }
        // 批量填充每行关联台账数 + 关联明细（禁止 N+1；供「查看关联」直出）
        if (!items.isEmpty()) {
            List<String> itemIds = new ArrayList<>();
            for (Map<String, Object> it : items) {
                if (it.get("id") != null) itemIds.add(it.get("id").toString());
                it.put("linked_device_count", 0);
                it.put("linked_devices", new ArrayList<Map<String, Object>>());
            }
            if (!itemIds.isEmpty()) {
                StringBuilder in = new StringBuilder();
                List<Object> args = new ArrayList<>();
                for (int i = 0; i < itemIds.size(); i++) {
                    if (i > 0) in.append(',');
                    in.append("?::uuid");
                    args.add(itemIds.get(i));
                }
                List<Map<String, Object>> linkRows = jdbc.queryForList("""
                        SELECT id, item_id::text AS item_id, device_id, device_code, device_name,
                               doc_entity_type, doc_id, biz_no, created_at
                        FROM purchase_doc_item_device
                        WHERE item_entity_type = 'purchase_plan_item' AND item_id IN (""" + in + ")"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_doc_item_device", null)
                        + " ORDER BY created_at ASC NULLS LAST, id", args.toArray());
                Map<String, List<Map<String, Object>>> byItem = new HashMap<>();
                for (Map<String, Object> link : linkRows) {
                    String iid = String.valueOf(link.get("item_id"));
                    byItem.computeIfAbsent(iid, k -> new ArrayList<>()).add(link);
                }
                for (Map<String, Object> it : items) {
                    List<Map<String, Object>> links = byItem.getOrDefault(String.valueOf(it.get("id")), List.of());
                    it.put("linked_devices", links);
                    it.put("linked_device_count", links.size());
                }
            }
        }
        plan.put("items", items);
        PurchasePageQueries.enrichFlowStageLabel(plan);
        PurchasePageQueries.enrichManualAuditFlags(jdbc, List.of(plan));
        return Result.ok(plan);
    }

    @GetMapping("/{id}/export-word")
    @OperationLog(module = "purchase", description = "导出采购计划 Word")
    public ResponseEntity<byte[]> exportWord(@PathVariable UUID id) {
        Map<String, Object> plan = get(id).getData();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = plan.get("items") instanceof List<?> list
                ? (List<Map<String, Object>>) list : List.of();
        List<Map.Entry<String, String>> fields = new ArrayList<>();
        fields.add(Map.entry("计划编号", Objects.toString(plan.get("plan_code"), "")));
        fields.add(Map.entry("计划年度", Objects.toString(plan.get("plan_year"), "")));
        fields.add(Map.entry("设备名称", Objects.toString(plan.get("device_name"), "")));
        fields.add(Map.entry("规格型号", Objects.toString(plan.get("specification"), "")));
        fields.add(Map.entry("品牌", Objects.toString(plan.get("brand"), "")));
        fields.add(Map.entry("单位", Objects.toString(plan.get("unit"), "")));
        fields.add(Map.entry("数量", Objects.toString(plan.get("quantity"), "")));
        fields.add(Map.entry("预算单价", Objects.toString(plan.get("unit_budget_price"), "")));
        fields.add(Map.entry("总预算", Objects.toString(plan.get("total_budget"), "")));
        fields.add(Map.entry("资金来源", Objects.toString(plan.get("fund_source"), "")));
        fields.add(Map.entry("需求性质", Objects.toString(plan.get("demand_nature"), "")));
        fields.add(Map.entry("填报日期", Objects.toString(plan.get("fill_date"), "")));
        fields.add(Map.entry("审批状态", Objects.toString(plan.get("approval_status"), "")));
        fields.add(Map.entry("立项依据", Objects.toString(plan.get("justification"), "")));
        fields.add(Map.entry("备注", Objects.toString(plan.get("remark"), "")));
        if (!items.isEmpty()) {
            StringBuilder itemText = new StringBuilder();
            int i = 1;
            for (Map<String, Object> item : items) {
                if (isBlank(item.get("device_name"))) continue;
                if (itemText.length() > 0) itemText.append("\n");
                itemText.append(i++).append(". ")
                        .append(Objects.toString(item.get("device_name"), ""))
                        .append(" / ")
                        .append(Objects.toString(item.get("specification"), ""))
                        .append(" × ")
                        .append(Objects.toString(item.get("quantity"), ""))
                        .append(" @ ")
                        .append(Objects.toString(item.get("estimated_price"), ""));
            }
            fields.add(Map.entry("明细", itemText.toString()));
        }
        byte[] bytes = BizWordTemplateSupport.exportOrFallback(jdbc, "purchase_plan", "设备采购计划表", fields);
        String filename = "采购计划_" + Objects.toString(plan.get("plan_code"), id.toString()) + ".docx";
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(bytes);
    }

    @GetMapping("/next-code")
    public Result<Map<String, Object>> nextCode() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("plan_code", nextPlanCode());
        data.put("plan_year", java.time.LocalDate.now().getYear());
        return Result.ok(data);
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "purchase", description = "保存采购计划")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        UUID id = body.containsKey("id") ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        boolean exists = !jdbc.queryForList(
                "SELECT 1 FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), id).isEmpty();
        String planCode;
        if (exists) {
            Map<String, Object> existingRow = loadPlanRow(id);
            assertNotVoided(existingRow);
            assertNotApplyConfirmed(existingRow);
            // PUR-APPLY-REJECT-01：已驳回再编辑 → 回草稿，清驳回快照，允许重提
            if ("rejected".equals(String.valueOf(existingRow.get("approval_status")))) {
                body.put("approval_status", "draft");
                body.put("_clear_reject", true);
            }
            // 编辑保留原编号
            Object existingCode = jdbc.queryForList(
                    "SELECT plan_code FROM purchase_plan WHERE id = ?::uuid", id).stream()
                    .findFirst().map(r -> r.get("plan_code")).orElse(null);
            planCode = existingCode != null ? existingCode.toString()
                    : (isBlank(body.get("plan_code")) ? nextPlanCode() : body.get("plan_code").toString().trim());
        } else {
            planCode = isBlank(body.get("plan_code")) ? nextPlanCode() : body.get("plan_code").toString().trim();
            if (!isValidCgPlanCode(planCode) || planCodeExists(planCode, null)) {
                planCode = nextPlanCode();
            }
        }
        if (isBlank(body.get("fill_date"))) {
            body.put("fill_date", java.time.LocalDate.now().toString());
        }
        if (isBlank(body.get("plan_year"))) {
            body.put("plan_year", java.time.LocalDate.now().getYear());
        }
        if (exists) {
            PurchaseValidators.checkVersion(jdbc, "purchase_plan", id, body.get("version"));
            jdbc.update("""
                UPDATE purchase_plan SET plan_code=?, plan_year=?, campus_id=?::uuid, dept_id=?::uuid, applicant_id=?::uuid,
                total_budget=?, justification=?, remark=?, plan_type=?, fund_source=?,
                is_large_equipment=?, large_equipment_class=?, benefit_analysis_url=?, dept_argument_url=?,
                device_name=?, unit=?, model=?, fill_date=?::date, existing_device_status=?,
                existing_device_usage_freq=?, reference_manufacturer=?, specification=?, brand=?,
                quantity=?, similar_device_count=?, demand_level=?, product_attribute_req=?,
                other_condition_confirm=?, unit_budget_price=?, category_id=?::uuid, demand_nature=?,
                prefer_import=?, expected_arrival_date=?::date, demand_dept_contact=?, demand_dept_phone=?,
                approval_status=?, version=COALESCE(version,1)+1, updated_at=NOW()
                WHERE id=?::uuid
                """,
                    planCode, body.get("plan_year"), uuidOrNull(body.get("campus_id")), uuidOrNull(body.get("dept_id")),
                    uuidOrNull(body.get("applicant_id")),
                    body.get("total_budget"), body.get("justification"), body.get("remark"),
                    body.getOrDefault("plan_type", "annual"), body.get("fund_source"),
                    body.getOrDefault("is_large_equipment", false), body.get("large_equipment_class"),
                    body.get("benefit_analysis_url"), body.get("dept_argument_url"),
                    body.get("device_name"), body.get("unit"), body.get("model"), blankToNull(body.get("fill_date")),
                    body.get("existing_device_status"), body.get("existing_device_usage_freq"),
                    body.get("reference_manufacturer"), body.get("specification"), body.get("brand"),
                    body.get("quantity"), body.get("similar_device_count"), body.get("demand_level"),
                    body.get("product_attribute_req"), body.get("other_condition_confirm"),
                    body.get("unit_budget_price"), uuidOrNull(body.get("category_id")), body.get("demand_nature"),
                    body.getOrDefault("prefer_import", false), blankToNull(body.get("expected_arrival_date")),
                    body.get("demand_dept_contact"), body.get("demand_dept_phone"),
                    body.getOrDefault("approval_status", "draft"), id);
            if (Boolean.TRUE.equals(body.get("_clear_reject"))) {
                jdbc.update("""
                        UPDATE purchase_plan SET reject_reason = NULL, rejected_at = NULL,
                        rejected_by = NULL, rejected_by_name = NULL, updated_at = NOW()
                        WHERE id = ?::uuid
                        """, id);
                // 消解上一轮「不通过」进程：标 superseded，保留审计（PUR-PROC-ABORT-01）
                UUID actor = currentUserUuid();
                String actorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, actor);
                var superseded = jdbc.queryForList("""
                        SELECT id FROM biz_manual_audit_process
                        WHERE entity_type = 'purchase_plan' AND entity_id = ?::uuid
                          AND COALESCE(audit_result, 'passed') = 'rejected'
                          AND COALESCE(confirm_status, 'draft') NOT IN ('aborted', 'superseded')
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", null), id);
                jdbc.update("""
                        UPDATE biz_manual_audit_process SET
                          confirm_status = 'superseded',
                          abort_reason = COALESCE(abort_reason, '驳回重提后被取代'),
                          aborted_at = NOW(),
                          aborted_by = COALESCE(aborted_by, ?::uuid),
                          aborted_by_name = COALESCE(aborted_by_name, ?),
                          updated_at = NOW()
                        WHERE entity_type = 'purchase_plan' AND entity_id = ?::uuid
                          AND COALESCE(audit_result, 'passed') = 'rejected'
                          AND COALESCE(confirm_status, 'draft') NOT IN ('aborted', 'superseded')
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", null),
                        actor, actorName, id);
                for (var row : superseded) {
                    SoftDeleteSupport.applyChannels(jdbc, "biz_manual_audit_process",
                            String.valueOf(row.get("id")), body, "update_channel");
                    // PLT-BIZ-EVENT-01：驳回重提批量取代同事务写 L2
                    UUID processId = UUID.fromString(String.valueOf(row.get("id")));
                    timelineSupport.logEventRef(id, planCode, "manual_audit_supersede", processId,
                            OpsClientChannel.of(body), "驳回重提后被取代");
                }
            }
        } else {
            // 并发兜底：编号冲突则重取
            for (int attempt = 0; attempt < 5; attempt++) {
                try {
                    jdbc.update("""
                        INSERT INTO purchase_plan (id, plan_code, plan_year, campus_id, dept_id, applicant_id, total_budget,
                        justification, remark, plan_type, fund_source, approval_status,
                        is_large_equipment, large_equipment_class, benefit_analysis_url, dept_argument_url, business_chain_no,
                        device_name, unit, model, fill_date, existing_device_status, existing_device_usage_freq,
                        reference_manufacturer, specification, brand, quantity, similar_device_count, demand_level,
                        product_attribute_req, other_condition_confirm, unit_budget_price, category_id, demand_nature,
                        prefer_import, expected_arrival_date, demand_dept_contact, demand_dept_phone)
                        VALUES (?::uuid,?,?,?::uuid,?::uuid,?::uuid,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?::date,?,?,?,?,?,?,?,?,?,?,?,?::uuid,?,?,?::date,?,?)
                        """,
                            id, planCode, body.get("plan_year"), uuidOrNull(body.get("campus_id")), uuidOrNull(body.get("dept_id")),
                            uuidOrNull(body.get("applicant_id")),
                            body.get("total_budget"), body.get("justification"), body.get("remark"),
                            body.getOrDefault("plan_type", "annual"), body.get("fund_source"), "draft",
                            body.getOrDefault("is_large_equipment", false), body.get("large_equipment_class"),
                            body.get("benefit_analysis_url"), body.get("dept_argument_url"),
                            PurchaseChainService.newChainNo(planCode),
                            body.get("device_name"), body.get("unit"), body.get("model"), blankToNull(body.get("fill_date")),
                            body.get("existing_device_status"), body.get("existing_device_usage_freq"),
                            body.get("reference_manufacturer"), body.get("specification"), body.get("brand"),
                            body.get("quantity"), body.get("similar_device_count"), body.get("demand_level"),
                            body.get("product_attribute_req"), body.get("other_condition_confirm"),
                            body.get("unit_budget_price"), uuidOrNull(body.get("category_id")), body.get("demand_nature"),
                            body.getOrDefault("prefer_import", false), blankToNull(body.get("expected_arrival_date")),
                            body.get("demand_dept_contact"), body.get("demand_dept_phone"));
                    com.meis.saas.common.persistence.RecordModeSupport.stamp(jdbc, "purchase_plan", id, body);
                    break;
                } catch (org.springframework.dao.DuplicateKeyException e) {
                    if (attempt == 4) throw e;
                    planCode = nextPlanCode();
                }
            }
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = new ArrayList<>(
                (List<Map<String, Object>>) body.getOrDefault("items", List.of()));
        validateAndNormalizeItems(items);
        List<String> catalogHints = PurchaseComplianceSupport.applyCentralCatalogHints(jdbc, items);
        double totalBudget = resolveTotalBudget(body, items);
        // 保留明细 id，避免破坏台账关联（PLT-PUR-DEV-LINK-01）
        List<UUID> oldItemIds = jdbc.queryForList(
                "SELECT id FROM purchase_plan_item WHERE plan_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null),
                UUID.class, id);
        Set<UUID> keepIds = new HashSet<>();
        for (Map<String, Object> item : items) {
            if (isBlank(item.get("device_name"))) continue;
            UUID itemId = parseUuidOrNew(item.get("id"));
            keepIds.add(itemId);
            item.put("id", itemId.toString());
            double qty = toDouble(item.get("quantity"), 0);
            double price = toDouble(item.get("estimated_price"), 0);
            double lineTotal = Math.round(qty * price * 100.0) / 100.0;
            item.put("total_price", lineTotal);
            boolean itemExists = !jdbc.queryForList(
                    "SELECT 1 FROM purchase_plan_item WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null),
                    itemId).isEmpty();
            if (itemExists) {
                jdbc.update("""
                    UPDATE purchase_plan_item SET device_name=?, category_id=?::uuid, quantity=?, estimated_price=?,
                      total_price=?, specification=?, priority=?, justification=?, use_dept_id=?::uuid,
                      is_imported=?, registration_no=?, unit=?, brand_intent=?, is_metrology=?, udi_code=?,
                      similar_device_count=?, demand_level=?, product_attribute_req=?, fund_source=?, demand_nature=?,
                      existing_device_status=?, existing_device_usage_freq=?, other_condition_confirm=?,
                      is_large_equipment=?, large_equipment_class=?,
                      expected_arrival_date=?::date, config_license_no=?, is_centralized=?, dept_argument_conclusion=?,
                      license_type=?, license_issuing_authority=?, license_issue_date=?::date,
                      license_valid_until=?::date, license_handle_status=?
                    WHERE id=?::uuid
                    """,
                        item.get("device_name"), uuidOrNull(item.get("category_id")),
                        qty, price, lineTotal, blankToNull(item.get("specification")),
                        intOrDefault(item.get("priority"), 1), blankToNull(item.get("justification")),
                        uuidOrNull(item.get("use_dept_id")),
                        boolOrDefault(item.get("is_imported"), false), blankToNull(item.get("registration_no")),
                        blankToNull(item.get("unit")), blankToNull(item.get("brand_intent")),
                        boolOrDefault(item.get("is_metrology"), false),
                        blankToNull(item.get("udi_code")),
                        intOrNull(item.get("similar_device_count")), blankToNull(item.get("demand_level")),
                        blankToNull(item.get("product_attribute_req")),
                        blankToNull(item.get("fund_source")), blankToNull(item.get("demand_nature")),
                        blankToNull(item.get("existing_device_status")), blankToNull(item.get("existing_device_usage_freq")),
                        blankToNull(item.get("other_condition_confirm")),
                        boolOrDefault(item.get("is_large_equipment"), false),
                        blankToNull(item.get("large_equipment_class")),
                        blankToNull(item.get("expected_arrival_date")),
                        blankToNull(item.get("config_license_no")),
                        boolOrDefault(item.get("is_centralized"), false),
                        blankToNull(item.get("dept_argument_conclusion")),
                        blankToNull(item.get("license_type")),
                        blankToNull(item.get("license_issuing_authority")),
                        blankToNull(item.get("license_issue_date")),
                        blankToNull(item.get("license_valid_until")),
                        blankToNull(item.get("license_handle_status")),
                        itemId);
                SoftDeleteSupport.applyChannels(jdbc, "purchase_plan_item", itemId, body, "update_channel");
            } else {
                jdbc.update("""
                    INSERT INTO purchase_plan_item (id, plan_id, device_name, category_id, quantity, estimated_price,
                    total_price, specification, priority, justification, use_dept_id, is_imported, registration_no,
                    unit, brand_intent, is_metrology, udi_code,
                    similar_device_count, demand_level, product_attribute_req, fund_source, demand_nature,
                    existing_device_status, existing_device_usage_freq, other_condition_confirm,
                    is_large_equipment, large_equipment_class,
                    expected_arrival_date, config_license_no, is_centralized, dept_argument_conclusion,
                    license_type, license_issuing_authority, license_issue_date, license_valid_until, license_handle_status)
                    VALUES (?::uuid,?::uuid,?,?::uuid,?,?,?,?,?,?,?::uuid,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?::date,?,?,?,?,?,?::date,?::date,?)
                    """,
                        itemId, id,
                        item.get("device_name"), uuidOrNull(item.get("category_id")),
                        qty, price, lineTotal, blankToNull(item.get("specification")),
                        intOrDefault(item.get("priority"), 1), blankToNull(item.get("justification")),
                        uuidOrNull(item.get("use_dept_id")),
                        boolOrDefault(item.get("is_imported"), false), blankToNull(item.get("registration_no")),
                        blankToNull(item.get("unit")), blankToNull(item.get("brand_intent")),
                        boolOrDefault(item.get("is_metrology"), false),
                        blankToNull(item.get("udi_code")),
                        intOrNull(item.get("similar_device_count")), blankToNull(item.get("demand_level")),
                        blankToNull(item.get("product_attribute_req")),
                        blankToNull(item.get("fund_source")), blankToNull(item.get("demand_nature")),
                        blankToNull(item.get("existing_device_status")), blankToNull(item.get("existing_device_usage_freq")),
                        blankToNull(item.get("other_condition_confirm")),
                        boolOrDefault(item.get("is_large_equipment"), false),
                        blankToNull(item.get("large_equipment_class")),
                        blankToNull(item.get("expected_arrival_date")),
                        blankToNull(item.get("config_license_no")),
                        boolOrDefault(item.get("is_centralized"), false),
                        blankToNull(item.get("dept_argument_conclusion")),
                        blankToNull(item.get("license_type")),
                        blankToNull(item.get("license_issuing_authority")),
                        blankToNull(item.get("license_issue_date")),
                        blankToNull(item.get("license_valid_until")),
                        blankToNull(item.get("license_handle_status")));
                SoftDeleteSupport.applyChannels(jdbc, "purchase_plan_item", itemId, body, "create_channel");
            }
            // PLT-PUR-DEV-LINK-01：新增/编辑保存时落暂存的台账关联（linked_device_ids）
            List<UUID> linkIds = PurchaseDocItemDeviceService.parseLinkedDeviceIds(item);
            if (!linkIds.isEmpty()) {
                itemDeviceService.ensureLinksOnSave("purchase_plan_item", itemId, id, linkIds, body);
            }
        }
        List<UUID> removed = new ArrayList<>();
        for (UUID oldId : oldItemIds) {
            if (!keepIds.contains(oldId)) removed.add(oldId);
        }
        if (!removed.isEmpty()) {
            itemDeviceService.softDeleteLinksForItems("purchase_plan_item", removed);
            String itemClient = com.meis.saas.common.ops.OpsClientChannel.of(body);
            for (UUID rid : removed) {
                SoftDeleteSupport.applyChannels(jdbc, "purchase_plan_item", rid, body, "delete_channel");
                SoftDeleteSupport.softDelete(jdbc, "purchase_plan_item", rid.toString(), itemClient);
            }
        }
        Double occupied = nullableDouble(body.get("budget_occupied_amount"));
        if (occupied == null) occupied = totalBudget;
        jdbc.update("""
                UPDATE purchase_plan SET total_budget = ?, in_annual_budget = ?, budget_year = ?,
                  budget_occupied_amount = ?, budget_subject = ?, budget_remark = ?, license_summary = ?,
                  updated_at = NOW()
                WHERE id = ?::uuid
                """,
                totalBudget,
                normalizeAnnualBudget(body.get("in_annual_budget")),
                intOrNull(body.get("budget_year")),
                occupied,
                blankToNull(body.get("budget_subject")),
                blankToNull(body.get("budget_remark")),
                buildLicenseSummary(items),
                id);
        // PUR-PLAN-W5-01：申请人姓名快照 + 插入/更新审计与途径
        stampPlanApplicantAndAudit(id, body, !exists);
        if (!exists) {
            PurchaseChainService.ensurePlanChain(jdbc, id, planCode);
            SoftDeleteSupport.applyChannels(jdbc, "purchase_plan", id, body, "create_channel");
        } else {
            SoftDeleteSupport.applyChannels(jdbc, "purchase_plan", id, body, "update_channel");
        }
        // TRACE-LINK：新建与更新均确保链行（历史计划缺链时补齐）
        bizChainService.ensureFromPlan(id, OpsClientChannel.of(body));
        Result<Map<String, Object>> result = get(id);
        List<String> warnings = new ArrayList<>(catalogHints);
        warnings.addAll(PurchaseComplianceSupport.centralizedWarningsForPlanItems(items, body.get("purchase_method")));
        return result.withWarnings(warnings);
    }

    @GetMapping("/duplicate-hint")
    public Result<Map<String, Object>> duplicateHint(
            @RequestParam(required = false) String deptId,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String excludePlanId) {
        Set<String> cats = new LinkedHashSet<>();
        if (categoryId != null && !categoryId.isBlank()) {
            for (String p : categoryId.split(",")) {
                if (!p.isBlank()) cats.add(p.trim());
            }
        }
        UUID exclude = null;
        if (excludePlanId != null && !excludePlanId.isBlank()) {
            try {
                exclude = UUID.fromString(excludePlanId.trim());
            } catch (Exception ignored) {
                // ignore invalid exclude
            }
        }
        List<Map<String, Object>> rows = PurchaseComplianceSupport.duplicateHints(jdbc, deptId, cats, exclude);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("hints", rows);
        data.put("warnings", PurchaseComplianceSupport.duplicateWarningTexts(rows));
        return Result.ok(data);
    }

    @PatchMapping("/{id}/attachment")
    @Transactional
    @OperationLog(module = "purchase", description = "更新采购计划附件")
    public Result<Map<String, Object>> updateAttachment(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Object fieldObj = body.get("field");
        if (fieldObj == null || fieldObj.toString().isBlank()) {
            throw new BizException(400, "缺少附件字段");
        }
        String field = fieldObj.toString();
        if (!Set.of("benefit_analysis_url", "dept_argument_url").contains(field)) {
            throw new BizException(400, "不支持的附件字段");
        }
        Map<String, Object> existing = loadPlanRow(id);
        assertNotVoided(existing);
        assertNotApplyConfirmed(existing);
        Object url = body.get("url");
        String urlVal = url == null || url.toString().isBlank() ? null : url.toString();
        jdbc.update("UPDATE purchase_plan SET " + field + " = ?, updated_at = NOW() WHERE id = ?::uuid", urlVal, id);
        return get(id);
    }

    /** PUR-APPLY-ACCEPT-01：受理固化科室填报 */
    @PostMapping("/{id}/accept")
    @Transactional
    @OperationLog(module = "purchase", description = "采购申请受理")
    public Result<Map<String, Object>> accept(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> existing = loadPlanRow(id);
        suspendSupport.assertNotSuspended(existing);
        acceptSupport.accept(id, body != null ? body : Map.of());
        return get(id);
    }

    /** PUR-APPLY-SUSPEND-01：挂起 */
    @PostMapping("/{id}/suspend")
    @Transactional
    @OperationLog(module = "purchase", description = "采购申请挂起")
    public Result<Map<String, Object>> suspend(@PathVariable UUID id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        suspendSupport.suspend(id, body != null ? body : Map.of());
        return get(id);
    }

    /** PUR-APPLY-SUSPEND-01：恢复挂起 */
    @PostMapping("/{id}/resume")
    @Transactional
    @OperationLog(module = "purchase", description = "采购申请恢复挂起")
    public Result<Map<String, Object>> resume(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        suspendSupport.resume(id, body != null ? body : Map.of());
        return get(id);
    }

    /** FILL-03：预算来源/核验/占用历程打点（event=budget_source|budget_verify|budget_occupy） */
    @PostMapping("/{id:[0-9a-fA-F\\-]{36}}/budget/{event}")
    @Transactional
    @OperationLog(module = "purchase", description = "采购申请预算历程")
    public Result<Map<String, Object>> budgetMilestone(@PathVariable UUID id,
                                                       @PathVariable String event,
                                                       @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(budgetSupport.write(id, event, body));
    }

    /** PUR-APPLY-ACCEPT-01：受理/打回填报快照列表 */
    @GetMapping("/{id:[0-9a-fA-F\\-]{36}}/fill-snapshots")
    public Result<List<Map<String, Object>>> fillSnapshots(@PathVariable UUID id) {
        loadPlanRow(id);
        return Result.ok(acceptSupport.listSnapshots(id));
    }

    /** PUR-APPLY-ACCEPT-01：单条填报快照（含 payload） */
    @GetMapping("/{id:[0-9a-fA-F\\-]{36}}/fill-snapshots/{snapshotId:[0-9a-fA-F\\-]{36}}")
    public Result<Map<String, Object>> fillSnapshot(@PathVariable UUID id, @PathVariable UUID snapshotId) {
        loadPlanRow(id);
        return Result.ok(acceptSupport.getSnapshot(id, snapshotId));
    }

    /** PUR-APPLY-TIMELINE-UI-01：申请单全历程（提交/受理/会签/挂起/确认/作废/下游） */
    @GetMapping("/{id:[0-9a-fA-F\\-]{36}}/timeline")
    public Result<Map<String, Object>> timeline(@PathVariable UUID id) {
        Map<String, Object> plan = loadPlanRow(id);
        return Result.ok(timelineSupport.build(id, plan));
    }

    /** PUR-BACKFILL-01 路径 A：补录事件列表（含草稿） */
    @GetMapping("/{id:[0-9a-fA-F\\-]{36}}/backfill-events")
    public Result<List<Map<String, Object>>> listBackfillEvents(@PathVariable UUID id) {
        return Result.ok(backfillService.listDrafts(id));
    }

    @PostMapping("/{id:[0-9a-fA-F\\-]{36}}/backfill-events")
    @Transactional
    @OperationLog(module = "purchase", description = "申请补录事件草稿")
    public Result<Map<String, Object>> createBackfillEvent(@PathVariable UUID id,
                                                           @RequestBody Map<String, Object> body) {
        return Result.ok(backfillService.create(id, body));
    }

    @PutMapping("/{id:[0-9a-fA-F\\-]{36}}/backfill-events/{logId:[0-9a-fA-F\\-]{36}}")
    @Transactional
    @OperationLog(module = "purchase", description = "修改申请补录草稿")
    public Result<Map<String, Object>> updateBackfillEvent(@PathVariable UUID id,
                                                           @PathVariable UUID logId,
                                                           @RequestBody Map<String, Object> body) {
        return Result.ok(backfillService.updateDraft(id, logId, body));
    }

    @PostMapping("/{id:[0-9a-fA-F\\-]{36}}/backfill-events/{logId:[0-9a-fA-F\\-]{36}}/confirm")
    @Transactional
    @OperationLog(module = "purchase", description = "确认申请补录事件")
    public Result<Map<String, Object>> confirmBackfillEvent(@PathVariable UUID id,
                                                            @PathVariable UUID logId,
                                                            @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(backfillService.confirm(id, logId, body != null ? body : Map.of()));
    }

    @DeleteMapping("/{id:[0-9a-fA-F\\-]{36}}/backfill-events/{logId:[0-9a-fA-F\\-]{36}}")
    @Transactional
    @OperationLog(module = "purchase", description = "删除申请补录草稿")
    public Result<Void> deleteBackfillEvent(@PathVariable UUID id, @PathVariable UUID logId) {
        backfillService.deleteDraft(id, logId);
        return Result.ok();
    }

    /**
     * PLT-APPLY-UI-09：显式「审核完成」——会签齐套后点完成，写审核完成时间并将单据置已审核。
     */
    @PostMapping("/{id}/complete-audit")
    @Transactional
    @OperationLog(module = "purchase", description = "采购申请审核完成")
    public Result<Map<String, Object>> completeAudit(@PathVariable UUID id,
                                                     @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> existing = loadPlanRow(id);
        assertNotVoided(existing);
        assertNotApplyConfirmed(existing);
        suspendSupport.assertNotSuspended(existing);
        acceptSupport.assertAccepted(existing);
        if ("approved".equals(String.valueOf(existing.get("approval_status")))) {
            return get(id);
        }
        if ("rejected".equals(String.valueOf(existing.get("approval_status")))) {
            throw new BizException(400, "申请单已驳回，不可审核完成");
        }
        assertManualAuditProcessesReady(id);
        UUID userId = currentUserUuid();
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("approval_status = 'approved'");
        sets.add("approved_at = NOW()");
        sets.add("reject_reason = NULL");
        sets.add("rejected_at = NULL");
        sets.add("rejected_by = NULL");
        sets.add("rejected_by_name = NULL");
        if (userId != null) {
            sets.add("approved_by = ?::uuid");
            args.add(userId);
            sets.add("approved_by_name = ?");
            args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "purchase_plan"), sets, args);
        args.add(id);
        jdbc.update("UPDATE purchase_plan SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan", id, body, "update_channel");
        timelineSupport.logEvent(id, planCodeOf(existing), "audit_complete",
                OpsClientChannel.of(body), "审核完成");
        return get(id);
    }

    /**
     * 未受理：打回 → draft（PUR-APPLY-ACCEPT-01）。
     * 已受理：整单不通过 → rejected（PUR-APPLY-SUSPEND-01 / Q-22）。
     */
    @PostMapping("/{id}/reject-audit")
    @Transactional
    @OperationLog(module = "purchase", description = "采购申请打回或整单不通过")
    public Result<Map<String, Object>> rejectAudit(@PathVariable UUID id,
                                                   @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> existing = loadPlanRow(id);
        assertNotVoided(existing);
        assertNotApplyConfirmed(existing);
        String reason = body == null ? null : (body.get("comment") != null
                ? String.valueOf(body.get("comment")).trim()
                : (body.get("reject_reason") != null ? String.valueOf(body.get("reject_reason")).trim() : null));
        if (reason == null || reason.isBlank() || "null".equalsIgnoreCase(reason)) {
            throw new BizException(400, PurchasePlanAcceptSupport.isAccepted(existing) ? "整单不通过须填写意见" : "打回须填写意见");
        }
        if (PurchasePlanAcceptSupport.isAccepted(existing)) {
            return rejectFull(id, existing, reason, body);
        }
        return returnToDraft(id, existing, reason, body);
    }

    /** 受理后整单不通过 → rejected */
    private Result<Map<String, Object>> rejectFull(UUID id, Map<String, Object> existing, String reason,
                                                    Map<String, Object> body) {
        if ("rejected".equals(String.valueOf(existing.get("approval_status")))) {
            return get(id);
        }
        if ("approved".equals(String.valueOf(existing.get("approval_status")))) {
            throw new BizException(400, "已审核完成，不可整单不通过");
        }
        var inst = approvalService.getByBusiness("purchase_plan", id);
        if (inst != null && "pending".equals(String.valueOf(inst.get("status"))) && inst.get("id") != null) {
            jdbc.update(
                    "UPDATE sys_approval_instance SET status = 'rejected', updated_at = NOW() WHERE id = ?::uuid",
                    UUID.fromString(String.valueOf(inst.get("id"))));
        }
        UUID userId = currentUserUuid();
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("approval_status = 'rejected'");
        sets.add("reject_reason = ?");
        args.add(reason);
        sets.add("rejected_at = NOW()");
        sets.add("approved_at = NULL");
        sets.add("approved_by = NULL");
        sets.add("approved_by_name = NULL");
        if (userId != null) {
            sets.add("rejected_by = ?::uuid");
            args.add(userId);
            sets.add("rejected_by_name = ?");
            args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "purchase_plan"), sets, args);
        args.add(id);
        jdbc.update("UPDATE purchase_plan SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan", id, body, "update_channel");
        timelineSupport.logEvent(id, planCodeOf(existing), "reject",
                OpsClientChannel.of(body), reason);
        return get(id);
    }

    /** 未受理打回 → draft + 快照 + 清受理 */
    private Result<Map<String, Object>> returnToDraft(UUID id, Map<String, Object> existing, String reason,
                                                       Map<String, Object> body) {
        acceptSupport.assertSubmittedUnaccepted(existing, "打回");
        acceptSupport.insertSnapshot(id, "return", body != null ? body : Map.of());
        var inst = approvalService.getByBusiness("purchase_plan", id);
        if (inst != null && "pending".equals(String.valueOf(inst.get("status"))) && inst.get("id") != null) {
            jdbc.update(
                    "UPDATE sys_approval_instance SET status = 'withdrawn', updated_at = NOW() WHERE id = ?::uuid",
                    UUID.fromString(String.valueOf(inst.get("id"))));
        }
        UUID userId = currentUserUuid();
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("approval_status = 'draft'");
        sets.add("submit_status = 'draft'");
        sets.add("reject_reason = ?");
        args.add(reason);
        sets.add("rejected_at = NOW()");
        sets.add("approved_at = NULL");
        sets.add("approved_by = NULL");
        sets.add("approved_by_name = NULL");
        acceptSupport.clearAcceptOnReturn(id, sets, args);
        if (userId != null) {
            sets.add("rejected_by = ?::uuid");
            args.add(userId);
            sets.add("rejected_by_name = ?");
            args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "purchase_plan"), sets, args);
        args.add(id);
        jdbc.update("UPDATE purchase_plan SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan", id, body, "update_channel");
        return get(id);
    }

    /** PLT-APPLY-UI-07/09：须已「审核完成」(approved) 后才可单据确认 */
    @PostMapping("/{id}/confirm")
    @Transactional
    @OperationLog(module = "purchase", description = "确认采购申请")
    public Result<Map<String, Object>> confirmApply(@PathVariable UUID id,
                                                    @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> existing = loadPlanRow(id);
        assertNotVoided(existing);
        assertNotApplyConfirmed(existing);
        suspendSupport.assertNotSuspended(existing);
        assertHeadAuditCompleted(existing);
        UUID userId = currentUserUuid();
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("apply_confirm_status = 'confirmed'");
        sets.add("confirmed_at = NOW()");
        sets.add("confirmed_by = ?::uuid");
        args.add(userId);
        sets.add("confirmed_by_name = ?");
        args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "purchase_plan"), sets, args);
        args.add(id);
        jdbc.update("UPDATE purchase_plan SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan", id, body, "confirm_channel", "update_channel");
        timelineSupport.logEvent(id, planCodeOf(existing), "confirm",
                OpsClientChannel.of(body), "单据确认");
        unitSlotService.generateOnApplyConfirm(id, OpsClientChannel.of(body));
        return get(id);
    }

    @PostMapping("/{id:[0-9a-fA-F\\-]{36}}/backfill-effective")
    @Transactional
    @OperationLog(module = "purchase", description = "确认补录生效并生成台份")
    public Result<List<Map<String, Object>>> backfillEffective(@PathVariable UUID id,
                                                               @RequestBody(required = false) Map<String, Object> body) {
        var slots = unitSlotService.generateOnBackfillEffective(id, body != null ? body : Map.of());
        com.meis.saas.common.persistence.RecordModeSupport.markPlanHasBackfill(jdbc, id);
        return Result.ok(slots);
    }

    @PostMapping("/{id:[0-9a-fA-F\\-]{36}}/adjust-quantity")
    @Transactional
    @OperationLog(module = "purchase", description = "调整意向台数")
    public Result<List<Map<String, Object>>> adjustQuantity(@PathVariable UUID id,
                                                            @RequestBody Map<String, Object> body) {
        return Result.ok(unitSlotService.adjustQuantity(id, body != null ? body : Map.of()));
    }

    /** PLT-APPLY-UI-07：下游前作废 */
    @PostMapping("/{id}/void")
    @Transactional
    @OperationLog(module = "purchase", description = "作废采购申请")
    public Result<Map<String, Object>> voidApply(@PathVariable UUID id,
                                                 @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> existing = loadPlanRow(id);
        assertNotVoided(existing);
        if ("rejected".equals(String.valueOf(existing.get("approval_status")))) {
            throw new BizException(400, "已驳回不可作废");
        }
        if (hasDownstream(id)) {
            throw new BizException(400, "已进入下游采购流程，不可作废");
        }
        UUID userId = currentUserUuid();
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("void_status = 'voided'");
        sets.add("voided_at = NOW()");
        sets.add("voided_by = ?::uuid");
        args.add(userId);
        sets.add("voided_by_name = ?");
        args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "purchase_plan"), sets, args);
        args.add(id);
        jdbc.update("UPDATE purchase_plan SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan", id, body, "void_channel", "update_channel");
        timelineSupport.logEvent(id, planCodeOf(existing), "void",
                OpsClientChannel.of(body), "作废");
        unitSlotService.cancelOnPlanVoid(id, OpsClientChannel.of(body));
        return get(id);
    }

    @PostMapping("/{id}/submit")
    @Transactional
    @OperationLog(module = "purchase", description = "提交采购计划审批")
    public Result<Map<String, Object>> submit(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Map<String, Object> plan = get(id).getData();
        assertNotVoided(plan);
        assertNotApplyConfirmed(plan);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> submitItems = plan.get("items") instanceof List<?> list
                ? (List<Map<String, Object>>) list : List.of();
        PurchasePlanItemRules.requireNamedItems(submitItems);
        approvalService.submit("purchase_plan", id,
                plan.get("plan_code") != null ? plan.get("plan_code").toString() : id.toString(),
                "采购计划 " + plan.get("plan_code"),
                UUID.fromString(body.get("applicantId").toString()),
                plan.get("total_budget") != null ? ((Number) plan.get("total_budget")).doubleValue() : 0);
        // PUR-APPLY-STATUS-FIELDS-01：提交态独立
        jdbc.update("UPDATE purchase_plan SET submit_status = 'submitted', updated_at = NOW() WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                id);
        timelineSupport.logEvent(id, planCodeOf(plan), "submit",
                OpsClientChannel.of(body), "提交申请");
        return get(id);
    }

    @PostMapping("/{id}/withdraw")
    @Transactional
    @OperationLog(module = "purchase", description = "撤回采购计划审批")
    public Result<Map<String, Object>> withdraw(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Map<String, Object> existing = loadPlanRow(id);
        assertNotVoided(existing);
        assertNotApplyConfirmed(existing);
        if (manualAuditProcessCount(id) > 0) {
            throw new BizException(400, "已添加审核进程，不可撤回审批");
        }
        var inst = approvalService.getByBusiness("purchase_plan", id);
        if (inst != null) {
            approvalService.withdraw(UUID.fromString(inst.get("id").toString()),
                    UUID.fromString(body.get("applicantId").toString()));
        }
        // 已撤回（与待提交区分，体现曾进入设备科流程）
        jdbc.update("UPDATE purchase_plan SET submit_status = 'withdrawn', updated_at = NOW() WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                id);
        timelineSupport.logEvent(id, planCodeOf(existing), "withdraw",
                OpsClientChannel.of(body), "撤回申请");
        return get(id);
    }

    /**
     * REP-HIGH-02：由已确认高额维修申请一键生成采购计划并挂业务链。
     */
    @PostMapping("/from-repair-high/{applyId}")
    @Transactional
    @OperationLog(module = "purchase", description = "高额维修申请转采购计划")
    public Result<Map<String, Object>> fromRepairHigh(@PathVariable UUID applyId,
                                                      @RequestBody(required = false) Map<String, Object> body) {
        var applies = jdbc.queryForList("""
                SELECT * FROM repair_high_apply WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "repair_high_apply", null), applyId);
        if (applies.isEmpty()) throw new BizException(404, "高额维修申请不存在");
        Map<String, Object> apply = applies.get(0);
        if (!"confirmed".equals(String.valueOf(apply.get("status")))) {
            throw new BizException(400, "仅已确认的高额维修申请可转采购计划");
        }
        if (apply.get("purchase_plan_id") != null) {
            UUID existingPlanId = UUID.fromString(apply.get("purchase_plan_id").toString());
            Map<String, Object> existing = get(existingPlanId).getData();
            Map<String, Object> out = new LinkedHashMap<>(existing);
            out.put("already_linked", true);
            return Result.ok(out);
        }

        String deviceName = firstNonBlank(str(apply.get("device_name")), "高额维修采购");
        String planCode = nextPlanCode();
        UUID planId = UUID.randomUUID();
        Object campusId = apply.get("campus_id");
        Object deptId = apply.get("dept_id");
        Object amount = apply.get("estimated_amount");
        String justification = "来源高额维修申请 " + Objects.toString(apply.get("apply_no"), applyId.toString());
        String remark = firstNonBlank(str(apply.get("remark")), null);
        String purchaseMethod = str(apply.get("purchase_method"));

        UUID applicantId = currentUserUuid();
        String applicantName = applicantId != null
                ? SoftDeleteSupport.resolveUserDisplayName(jdbc, applicantId) : null;
        jdbc.update("""
                INSERT INTO purchase_plan (
                  id, plan_code, plan_year, campus_id, dept_id, applicant_id, applicant_name,
                  total_budget, justification, remark,
                  plan_type, fund_source, approval_status, device_name, quantity, unit_budget_price,
                  fill_date, business_chain_no, demand_nature
                ) VALUES (
                  ?::uuid, ?, ?, ?::uuid, ?::uuid, ?::uuid, ?,
                  ?, ?, ?,
                  'repair_high', ?, 'draft', ?, 1, ?,
                  CURRENT_DATE, ?, ?
                )
                """,
                planId, planCode, java.time.LocalDate.now().getYear(),
                campusId, deptId, applicantId, applicantName,
                amount, justification, remark,
                purchaseMethod, deviceName, amount,
                PurchaseChainService.newChainNo(planCode),
                "维修");

        UUID highItemId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO purchase_plan_item (
                  id, plan_id, device_name, quantity, estimated_price, total_price, justification, use_dept_id
                ) VALUES (?::uuid, ?::uuid, ?, 1, ?, ?, ?, ?::uuid)
                """,
                highItemId, planId, deviceName, amount, amount, justification, deptId);

        Map<String, Object> auditBody = body != null ? new LinkedHashMap<>(body) : new LinkedHashMap<>();
        if (applicantId != null) {
            auditBody.put("applicant_id", applicantId.toString());
        }
        stampPlanApplicantAndAudit(planId, auditBody, true);
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan", planId, auditBody, "create_channel");
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan_item", highItemId, auditBody, "create_channel");

        Map<String, Object> chain = bizChainService.ensureFromPlan(planId, OpsClientChannel.of(body));
        Object chainId = chain.get("id");
        Object chainNo = chain.get("chain_no");

        jdbc.update("""
                UPDATE repair_high_apply SET
                  purchase_plan_id = ?::uuid,
                  plan_code = ?,
                  chain_id = ?::uuid,
                  chain_no = ?,
                  updated_at = NOW()
                WHERE id = ?::uuid
                """,
                planId, planCode, chainId, chainNo, applyId);

        Map<String, Object> plan = get(planId).getData();
        plan.put("already_linked", false);
        plan.put("repair_high_apply_id", applyId);
        plan.put("chain_id", chainId);
        plan.put("chain_no", chainNo);
        // REP-HIGH-02：转采购计划后归档申请+计划材料到设备履历
        try {
            Map<String, Object> archived = repairHighArchiveService.archiveByApplyId(
                    applyId, OpsClientChannel.of(body));
            plan.put("archive", archived);
        } catch (Exception ignored) {
            // 归档失败不阻断转计划
        }
        return Result.ok(plan);
    }

    private static String str(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b;
    }

    /** 生成计划编号：CG-yyyyMMdd + 当日4位流水，如 CG-202607161234 */
    private String nextPlanCode() {
        String day = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        String prefix = "CG-" + day;
        Integer maxSeq = jdbc.queryForObject("""
                SELECT MAX(CAST(RIGHT(plan_code, 4) AS INTEGER))
                FROM purchase_plan
                WHERE plan_code LIKE ? AND LENGTH(plan_code) = ?
                """, Integer.class, prefix + "%", prefix.length() + 4);
        int next = (maxSeq == null ? 0 : maxSeq) + 1;
        if (next > 9999) {
            throw new BizException(400, "当日计划编号已用尽，请明日再试");
        }
        return prefix + String.format("%04d", next);
    }

    private static boolean isValidCgPlanCode(String code) {
        return code != null && code.matches("^CG-\\d{8}\\d{4}$");
    }

    private boolean planCodeExists(String planCode, UUID excludeId) {
        if (excludeId == null) {
            return !jdbc.queryForList("SELECT 1 FROM purchase_plan WHERE plan_code = ? LIMIT 1", planCode).isEmpty();
        }
        return !jdbc.queryForList(
                "SELECT 1 FROM purchase_plan WHERE plan_code = ? AND id != ?::uuid LIMIT 1",
                planCode, excludeId).isEmpty();
    }

    private static void backfillPlanFromFirstItem(Map<String, Object> plan, List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) return;
        Map<String, Object> item = items.get(0);
        copyIfBlank(plan, item, "device_name");
        copyIfBlank(plan, item, "unit");
        copyIfBlank(plan, item, "specification");
        copyIfBlank(plan, item, "quantity");
        copyIfBlank(plan, item, "category_id");
        if (isBlank(plan.get("brand")) && item.get("brand_intent") != null) {
            plan.put("brand", item.get("brand_intent"));
        }
        if (plan.get("unit_budget_price") == null && item.get("estimated_price") != null) {
            plan.put("unit_budget_price", item.get("estimated_price"));
        }
        if (plan.get("prefer_import") == null && item.get("is_imported") != null) {
            plan.put("prefer_import", item.get("is_imported"));
        }
    }

    private static double resolveTotalBudget(Map<String, Object> plan, List<Map<String, Object>> items) {
        double total = 0;
        boolean hasItems = false;
        for (Map<String, Object> item : items) {
            if (isBlank(item.get("device_name"))) continue;
            hasItems = true;
            double qty = toDouble(item.get("quantity"), 1);
            double price = toDouble(item.get("estimated_price"), 0);
            double lineTotal = Math.round(qty * price * 100.0) / 100.0;
            item.put("total_price", lineTotal);
            total += lineTotal;
        }
        if (hasItems) {
            return Math.round(total * 100.0) / 100.0;
        }
        Object budget = plan.get("total_budget");
        if (budget instanceof Number n) {
            return n.doubleValue();
        }
        if (budget != null && !budget.toString().isBlank()) {
            try {
                return Double.parseDouble(budget.toString());
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        if (plan.get("quantity") instanceof Number qty && plan.get("unit_budget_price") instanceof Number price) {
            return qty.doubleValue() * price.doubleValue();
        }
        return 0;
    }

    private static void validateAndNormalizeItems(List<Map<String, Object>> items) {
        PurchasePlanItemRules.requireNamedItems(items);
        int line = 0;
        for (Map<String, Object> item : items) {
            if (isBlank(item.get("device_name"))) continue;
            line++;
            if (isBlank(item.get("specification"))) {
                throw new BizException(400, "第 " + line + " 行请填写规格型号");
            }
            double qty = toDouble(item.get("quantity"), Double.NaN);
            if (Double.isNaN(qty) || !(qty > 0)) {
                throw new BizException(400, "第 " + line + " 行数量须大于 0");
            }
            Double price = nullableDouble(item.get("estimated_price"));
            if (price == null) {
                throw new BizException(400, "第 " + line + " 行请填写预估单价");
            }
            double lineTotal = Math.round(qty * price * 100.0) / 100.0;
            item.put("quantity", qty);
            item.put("estimated_price", price);
            item.put("total_price", lineTotal);
            boolean large = PurchaseComplianceSupport.isLargeEquipmentRow(
                    item.get("is_large_equipment"), item.get("large_equipment_class"));
            String status = blankToNull(item.get("license_handle_status")) == null
                    ? null : item.get("license_handle_status").toString().trim();
            if (status == null) status = large ? "pending" : "na";
            if (!Set.of("pending", "processing", "certified", "expired", "na").contains(status)) {
                throw new BizException(400, "第 " + line + " 行配置许可办理状态无效");
            }
            item.put("license_handle_status", status);
            String licType = blankToNull(item.get("license_type")) == null
                    ? null : item.get("license_type").toString().trim();
            if (licType != null && !Set.of("class_a", "class_b", "other").contains(licType)) {
                throw new BizException(400, "第 " + line + " 行许可类型无效");
            }
            if (licType != null) item.put("license_type", licType);
            if (large && "certified".equals(status) && isBlank(item.get("config_license_no"))) {
                throw new BizException(400, "第 " + line + " 行已获证，请填写配置许可证号");
            }
            String issue = blankToNull(item.get("license_issue_date")) == null
                    ? null : item.get("license_issue_date").toString().trim();
            String until = blankToNull(item.get("license_valid_until")) == null
                    ? null : item.get("license_valid_until").toString().trim();
            if (issue != null && until != null && issue.length() >= 10 && until.length() >= 10
                    && issue.substring(0, 10).compareTo(until.substring(0, 10)) > 0) {
                throw new BizException(400, "第 " + line + " 行发证日不能晚于有效期至");
            }
        }
    }

    private static String normalizeAnnualBudget(Object value) {
        if (isBlank(value)) return "unknown";
        String s = value.toString().trim();
        if ("yes".equals(s) || "no".equals(s) || "unknown".equals(s)) return s;
        if ("是".equals(s) || "true".equalsIgnoreCase(s) || "1".equals(s)) return "yes";
        if ("否".equals(s) || "false".equalsIgnoreCase(s) || "0".equals(s)) return "no";
        return "unknown";
    }

    private static String buildLicenseSummary(List<Map<String, Object>> items) {
        int gap = 0;
        int large = 0;
        StringBuilder names = new StringBuilder();
        for (Map<String, Object> item : items) {
            if (isBlank(item.get("device_name"))) continue;
            if (!PurchaseComplianceSupport.isLargeEquipmentRow(
                    item.get("is_large_equipment"), item.get("large_equipment_class"))) {
                continue;
            }
            large++;
            String status = String.valueOf(item.getOrDefault("license_handle_status", "pending"));
            if ("certified".equals(status)) continue;
            gap++;
            if (names.length() > 0 && names.length() < 180) names.append("、");
            if (names.length() < 180) {
                names.append(item.get("device_name")).append("：")
                        .append(PurchaseComplianceSupport.licenseHandleLabel(status));
            }
        }
        if (large == 0) return null;
        if (gap == 0) return "大型设备均已获证";
        String text = "大型设备 " + gap + " 行未获证";
        if (names.length() > 0) text = text + "（" + names + "）";
        return text.length() > 500 ? text.substring(0, 500) : text;
    }

    private static double toDouble(Object value, double defaultValue) {
        Double n = nullableDouble(value);
        return n != null ? n : defaultValue;
    }

    private static Double nullableDouble(Object value) {
        if (value == null || (value instanceof String s && s.isBlank())) return null;
        if (value instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(value.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void copyIfBlank(Map<String, Object> plan, Map<String, Object> item, String key) {
        if (isBlank(plan.get(key)) && item.get(key) != null) {
            plan.put(key, item.get(key));
        }
    }

    private static boolean isBlank(Object value) {
        return value == null || (value instanceof String s && s.isBlank());
    }

    private static Object blankToNull(Object value) {
        return isBlank(value) ? null : value;
    }

    private static Integer intOrNull(Object value) {
        if (isBlank(value)) return null;
        if (value instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(value.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int intOrDefault(Object value, int defaultValue) {
        Integer n = intOrNull(value);
        return n != null ? n : defaultValue;
    }

    private static boolean boolOrDefault(Object value, boolean defaultValue) {
        if (value == null || (value instanceof String s && s.isBlank())) return defaultValue;
        if (value instanceof Boolean b) return b;
        if (value instanceof Number n) return n.intValue() != 0;
        String s = value.toString().trim().toLowerCase();
        if ("true".equals(s) || "1".equals(s) || "yes".equals(s)) return true;
        if ("false".equals(s) || "0".equals(s) || "no".equals(s)) return false;
        return defaultValue;
    }

    private static Object uuidOrNull(Object value) {
        if (isBlank(value)) return null;
        return value.toString();
    }

    private static UUID parseUuidOrNew(Object value) {
        if (value != null && !value.toString().isBlank()) {
            try {
                return UUID.fromString(value.toString().trim());
            } catch (Exception ignored) {
                // fall through
            }
        }
        return UUID.randomUUID();
    }

    private static int parseInt(Object value) {
        if (value instanceof Number n) return n.intValue();
        return Integer.parseInt(value.toString().trim());
    }

    private Map<String, Object> loadPlanRow(UUID id) {
        List<Map<String, Object>> plans = jdbc.queryForList(
                "SELECT * FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), id);
        if (plans.isEmpty()) throw new BizException(404, "plan not found");
        return plans.get(0);
    }

    private static String planCodeOf(Map<String, Object> plan) {
        if (plan == null || plan.get("plan_code") == null) return null;
        String code = String.valueOf(plan.get("plan_code")).trim();
        return code.isEmpty() || "null".equalsIgnoreCase(code) ? null : code;
    }

    private static void assertNotApplyConfirmed(Map<String, Object> row) {
        if (row == null) return;
        if ("confirmed".equals(String.valueOf(row.get("apply_confirm_status")))) {
            throw new BizException(400, "申请单已确认，不可再修改");
        }
    }

    private static void assertNotVoided(Map<String, Object> row) {
        if (row == null) return;
        if ("voided".equals(String.valueOf(row.get("void_status")))) {
            throw new BizException(400, "申请单已作废，不可再操作");
        }
    }

    /** 单据头已点「审核完成」（PLT-APPLY-UI-09） */
    private static void assertHeadAuditCompleted(Map<String, Object> row) {
        if (!"approved".equals(String.valueOf(row.get("approval_status")))) {
            throw new BizException(400, "请先在审核进程中点击「审核完成」后再确认申请单");
        }
    }

    /** ≥1 条有效手工进程且全部条级已确认；无「不通过」行（点「审核完成」前置） */
    private void assertManualAuditProcessesReady(UUID planId) {
        int total = manualAuditProcessCount(planId);
        if (total < 1) {
            throw new BizException(400, "请先添加审核进程后再审核完成");
        }
        Integer confirmed = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM biz_manual_audit_process m
                WHERE m.entity_type = 'purchase_plan' AND m.entity_id = ?::uuid
                  AND m.confirm_status = 'confirmed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", "m")
                + " AND COALESCE(m.confirm_status, 'draft') NOT IN ('aborted', 'superseded') ",
                Integer.class, planId);
        if (confirmed == null || confirmed < total) {
            throw new BizException(400, "审核进程未全部条级确认，不可审核完成");
        }
        Integer rejected = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM biz_manual_audit_process m
                WHERE m.entity_type = 'purchase_plan' AND m.entity_id = ?::uuid
                  AND COALESCE(m.audit_result, 'passed') = 'rejected'
                  AND COALESCE(m.confirm_status, 'draft') NOT IN ('aborted', 'superseded')
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", "m"),
                Integer.class, planId);
        if (rejected != null && rejected > 0) {
            throw new BizException(400, "存在审核「不通过」进程，请改用「整单不通过」，不可点审核完成");
        }
    }

    private int manualAuditProcessCount(UUID planId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM biz_manual_audit_process m
                WHERE m.entity_type = 'purchase_plan' AND m.entity_id = ?::uuid
                  AND COALESCE(m.confirm_status, 'draft') NOT IN ('aborted', 'superseded')
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", "m"),
                Integer.class, planId);
        return n == null ? 0 : n;
    }

    /** 已进入下游：存在关联采购项目（plan_id） */
    private boolean hasDownstream(UUID planId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_project pj
                WHERE pj.plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj"),
                Integer.class, planId);
        return n != null && n > 0;
    }

    /**
     * PUR-PLAN-W5-01：写 applicant_name；新建补 created_by/_name；更新补 updated_by/_name。
     */
    private void stampPlanApplicantAndAudit(UUID id, Map<String, Object> body, boolean created) {
        Object applicantId = body != null ? body.get("applicant_id") : null;
        if (isBlank(applicantId)) {
            // 新建未传申请人时回落到当前用户
            UUID cur = currentUserUuid();
            if (cur != null) {
                applicantId = cur;
                if (body != null) body.put("applicant_id", cur.toString());
            }
        }
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        Set<String> cols = TableColumnCache.columns(jdbc, "purchase_plan");
        if (!isBlank(applicantId) && cols.contains("applicant_id")) {
            sets.add("applicant_id = ?::uuid");
            args.add(applicantId);
            if (cols.contains("applicant_name")) {
                sets.add("applicant_name = ?");
                args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, applicantId));
            }
        }
        if (created) {
            Map<String, Object> audit = body != null ? body : new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, "purchase_plan", audit);
            if (cols.contains("created_by") && audit.get("created_by") != null) {
                sets.add("created_by = ?::uuid");
                args.add(audit.get("created_by"));
            }
            if (cols.contains("created_by_name") && audit.get("created_by_name") != null) {
                sets.add("created_by_name = ?");
                args.add(audit.get("created_by_name"));
            }
            if (cols.contains("is_deleted")) {
                sets.add("is_deleted = 0");
            }
        } else {
            SoftDeleteSupport.appendUpdateAuditSets(jdbc, cols, sets, args);
        }
        if (sets.isEmpty()) return;
        args.add(id);
        jdbc.update("UPDATE purchase_plan SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), args.toArray());
    }

    private static UUID currentUserUuid() {
        String uid = TenantContext.getUserId();
        if (uid == null || uid.isBlank()) return null;
        try {
            return UUID.fromString(uid);
        } catch (Exception e) {
            return null;
        }
    }
}
