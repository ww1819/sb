package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.result.Result;
import com.meis.saas.common.workflow.ApprovalInstanceService;
import com.meis.saas.common.master.SupplierResolveSupport;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.rbac.PermissionSupport;
import com.meis.saas.purchase.support.AcceptanceChecklistService;
import com.meis.saas.purchase.support.PurchaseDownstreamRefSupport;
import com.meis.saas.purchase.support.PurchaseAcceptanceDurationSupport;
import com.meis.saas.purchase.support.PurchaseBizChainService;
import com.meis.saas.purchase.support.PurchaseChainService;
import com.meis.saas.purchase.support.PurchaseComplianceSupport;
import com.meis.saas.purchase.support.PurchasePageQueries;
import com.meis.saas.purchase.support.PurchasePlanPhaseSupport;
import com.meis.saas.purchase.support.PurchaseValidators;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/purchase/acceptance")
@RequiredArgsConstructor
public class PurchaseAcceptanceController {
    private final JdbcTemplate jdbc;
    private final ApprovalInstanceService approvalService;
    private final PurchaseBizChainService bizChainService;
    private final PurchasePlanPhaseSupport planPhaseSupport;
    private final PurchaseAcceptanceDurationSupport durationSupport;
    private final SupplierResolveSupport supplierResolveSupport;
    private final PurchaseDownstreamRefSupport downstreamRefSupport;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query,
            @RequestParam(required = false) String acceptance_status,
            @RequestParam(required = false) String approval_status,
            @RequestParam(required = false) String acceptance_result,
            @RequestParam(required = false) String acceptance_no,
            @RequestParam(required = false) String contract_code,
            @RequestParam(required = false) String supplier_id,
            @RequestParam(required = false) String acceptance_dateFrom,
            @RequestParam(required = false) String acceptance_dateTo) {
        return Result.ok(PurchasePageQueries.acceptancePage(
                jdbc, query, acceptance_status, approval_status, acceptance_result,
                acceptance_no, contract_code, supplier_id, acceptance_dateFrom, acceptance_dateTo));
    }

    /**
     * 列表快捷审核（PUR-ACCEPT-GATE-01）：须有效进程齐套确认、无未消解不通过；
     * 整单结果须为合格/部分合格/不合格（非进行中）；行结果齐全；
     * acceptance_status 与 acceptance_result 对齐，禁止无条件写成已验收。
     */
    @PostMapping("/review")
    @Transactional
    @OperationLog(module = "purchase", description = "安装验收列表审核")
    public Result<Map<String, Object>> review(@RequestBody Map<String, Object> body) {
        PermissionSupport.requireButton("pur_acceptance_close");
        Object raw = body.get("ids");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            throw new BizException(400, "请先勾选要审核的验收单");
        }
        var ctx = com.meis.saas.common.rbac.PermissionInterceptor.CTX.get();
        UUID actorId = null;
        String actorName = null;
        if (ctx != null && ctx.getUserId() != null && !ctx.getUserId().isBlank()) {
            actorId = UUID.fromString(ctx.getUserId());
            actorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, actorId);
        }
        int ok = 0;
        int skipped = 0;
        List<String> failMsgs = new ArrayList<>();
        for (Object o : list) {
            if (o == null || o.toString().isBlank()) continue;
            UUID id = UUID.fromString(o.toString());
            var rows = jdbc.queryForList(
                    "SELECT acceptance_status, approval_status, acceptance_result, contract_id, acceptance_no FROM purchase_acceptance WHERE id = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null), id);
            if (rows.isEmpty()) continue;
            Map<String, Object> acc = rows.get(0);
            if ("approved".equals(String.valueOf(acc.get("approval_status")))) {
                skipped++;
                continue;
            }
            try {
                assertAcceptanceReviewReady(id, acc);
            } catch (BizException ex) {
                failMsgs.add((acc.get("acceptance_no") != null ? acc.get("acceptance_no") + "：" : "") + ex.getMessage());
                continue;
            }
            String result = String.valueOf(acc.getOrDefault("acceptance_result", "in_progress"));
            String accStatus = switch (result) {
                case "passed", "partial_passed" -> "passed";
                case "failed" -> "failed";
                default -> "pending";
            };
            int updated = jdbc.update("""
                    UPDATE purchase_acceptance
                    SET acceptance_status = ?,
                        acceptance_close_status = 'closed',
                        closed_at = COALESCE(closed_at, NOW()),
                        closed_by = COALESCE(closed_by, ?),
                        closed_by_name = COALESCE(closed_by_name, ?),
                        approval_status = 'approved',
                        acceptance_date = COALESCE(acceptance_date, CURRENT_DATE),
                        approved_by = ?,
                        approved_by_name = ?,
                        approved_at = CURRENT_DATE,
                        updated_at = NOW()
                    WHERE id = ? AND COALESCE(approval_status, '') <> 'approved'
                    """, accStatus, actorId, actorName, actorId, actorName, id);
            if (updated <= 0) {
                skipped++;
                continue;
            }
            SoftDeleteSupport.applyChannels(jdbc, "purchase_acceptance", id, body, "update_channel");
            UUID contractId = parseUuid(acc.get("contract_id"));
            if (contractId != null
                    && AcceptanceChecklistService.refreshContractAcceptanceStatus(jdbc, contractId)) {
                SoftDeleteSupport.applyChannels(jdbc, "purchase_contract", contractId, body, "update_channel");
            }
            ok++;
        }
        if (ok == 0 && !failMsgs.isEmpty()) {
            throw new BizException(400, failMsgs.get(0));
        }
        if (ok == 0 && skipped > 0) {
            throw new BizException(400, "勾选的验收单均已审核，无需重复审核");
        }
        if (ok == 0) {
            throw new BizException(400, "没有可审核的验收单");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("approved", ok);
        data.put("skipped", skipped);
        if (!failMsgs.isEmpty()) data.put("failures", failMsgs);
        return Result.ok(data);
    }

    /** PUR-ACCEPT-GATE-01 */
    private void assertAcceptanceReviewReady(UUID acceptanceId, Map<String, Object> acc) {
        String result = String.valueOf(acc.getOrDefault("acceptance_result", "in_progress"));
        if ("in_progress".equals(result) || result.isBlank() || "null".equalsIgnoreCase(result)) {
            throw new BizException(400, "请先确定整单验收结果（合格/部分合格/不合格）后再审核");
        }
        if (!Set.of("passed", "failed", "partial_passed").contains(result)) {
            throw new BizException(400, "整单验收结果无效");
        }
        var devices = jdbc.queryForList("""
                SELECT line_accept_result, line_accept_reason FROM purchase_acceptance_device
                WHERE acceptance_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", null), acceptanceId);
        if (devices.isEmpty()) {
            throw new BizException(400, "请先引入验收明细后再审核");
        }
        int passed = 0;
        int failed = 0;
        int pending = 0;
        for (Map<String, Object> d : devices) {
            String lr = String.valueOf(d.getOrDefault("line_accept_result", "pending"));
            if ("passed".equals(lr)) passed++;
            else if ("failed".equals(lr)) {
                failed++;
                Object reason = d.get("line_accept_reason");
                if (reason == null || String.valueOf(reason).isBlank()) {
                    throw new BizException(400, "不合格明细须填写原因后再审核");
                }
            } else pending++;
        }
        if (pending > 0) {
            throw new BizException(400, "仍有待验明细，不可审核");
        }
        if ("passed".equals(result) && failed > 0) {
            throw new BizException(400, "存在不合格明细时整单不可为「合格」");
        }
        if ("passed".equals(result) && passed < devices.size()) {
            throw new BizException(400, "整单「合格」要求全部明细合格");
        }
        if ("failed".equals(result) && failed < 1) {
            throw new BizException(400, "整单「不合格」须至少一行不合格");
        }
        if ("partial_passed".equals(result) && (passed < 1 || failed < 1)) {
            throw new BizException(400, "「部分合格」须同时存在合格与不合格明细");
        }
        Integer total = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM biz_manual_audit_process m
                WHERE m.entity_type = 'purchase_acceptance' AND m.entity_id = ?::uuid
                  AND COALESCE(m.confirm_status, 'draft') NOT IN ('aborted', 'superseded')
                  AND m.acceptance_device_id IS NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", "m"),
                Integer.class, acceptanceId);
        if (total == null || total < 1) {
            throw new BizException(400, "请先添加整单审核进程并确认后再审核");
        }
        Integer confirmed = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM biz_manual_audit_process m
                WHERE m.entity_type = 'purchase_acceptance' AND m.entity_id = ?::uuid
                  AND m.confirm_status = 'confirmed'
                  AND m.acceptance_device_id IS NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", "m"),
                Integer.class, acceptanceId);
        if (confirmed == null || confirmed < total) {
            throw new BizException(400, "整单审核进程未全部确认，不可审核");
        }
        Integer rejected = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM biz_manual_audit_process m
                WHERE m.entity_type = 'purchase_acceptance' AND m.entity_id = ?::uuid
                  AND COALESCE(m.audit_result, 'passed') = 'rejected'
                  AND COALESCE(m.confirm_status, 'draft') NOT IN ('aborted', 'superseded')
                  AND m.acceptance_device_id IS NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", "m"),
                Integer.class, acceptanceId);
        if (rejected != null && rejected > 0) {
            throw new BizException(400, "存在整单「不通过」进程，不可审核通过");
        }
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_acceptance WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        Map<String, Object> acc = rows.get(0);
        AcceptanceChecklistService.seedDefaultItems(jdbc, id);
        acc.put("items", jdbc.queryForList(
                "SELECT * FROM purchase_acceptance_item WHERE acceptance_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_item", null)
                        + " ORDER BY sort_order", id));
        acc.put("members", jdbc.queryForList(
                "SELECT * FROM purchase_acceptance_member WHERE acceptance_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_member", null), id));
        acc.put("devices", jdbc.queryForList("""
                SELECT d.id, d.acceptance_id, d.device_name, d.specification, d.brand, d.quantity, d.unit_price, d.amount,
                       d.manufacturer_id, d.manufacturer_name, d.sort_order,
                       d.contract_item_id, d.contract_id, d.contract_code, d.acceptance_no,
                       d.line_accept_result, d.line_accept_reason,
                       (SELECT COUNT(*)::int FROM purchase_doc_item_device l
                         WHERE l.item_entity_type = 'purchase_acceptance_device' AND l.item_id = d.id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_doc_item_device", "l") + """
                       ) AS linked_device_count,
                       (SELECT COUNT(*)::int FROM purchase_pre_device p
                         WHERE p.acceptance_device_id = d.id
                           AND p.status IN ('draft','pending_review','approved')
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", "p") + """
                       ) AS open_pre_count
                FROM purchase_acceptance_device d
                WHERE d.acceptance_id = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", "d") + """
                ORDER BY d.sort_order ASC NULLS LAST, d.created_at ASC NULLS LAST
                """, id));
        return Result.ok(acc);
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "purchase", description = "保存安装验收")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        UUID id = body.containsKey("id") && body.get("id") != null && !body.get("id").toString().isBlank()
                ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        UUID contractId = parseUuid(body.get("contract_id"));
        UUID projectId = parseUuid(body.get("project_id"));
        SupplierResolveSupport.Resolved supplier = supplierResolveSupport.resolveOrCreate(
                body.get("supplier_id"), body.get("supplier_name"),
                null, null, OpsClientChannel.of(body));
        UUID supplierId = supplier == null ? null : supplier.id();
        if (supplierId == null && contractId != null) {
            var c = jdbc.queryForList(
                    "SELECT supplier_id, project_id, business_chain_no FROM purchase_contract WHERE id = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), contractId);
            if (!c.isEmpty()) {
                if (c.get(0).get("supplier_id") != null) {
                    supplierId = UUID.fromString(c.get(0).get("supplier_id").toString());
                }
                if (projectId == null && c.get(0).get("project_id") != null) {
                    projectId = UUID.fromString(c.get(0).get("project_id").toString());
                }
            }
        }
        Object chainNo = blankToNull(body.get("business_chain_no"));
        if (chainNo == null && contractId != null) {
            var c = jdbc.queryForList(
                    "SELECT business_chain_no, project_id FROM purchase_contract WHERE id = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), contractId);
            if (!c.isEmpty()) {
                chainNo = blankToNull(c.get(0).get("business_chain_no"));
                if (projectId == null && c.get(0).get("project_id") != null) {
                    projectId = UUID.fromString(c.get(0).get("project_id").toString());
                }
            }
        }
        // TRACE-LINK：链号空时回退项目/计划正式 business_chain_no（禁伪 trace_no）
        if (chainNo == null && projectId != null) {
            var pj = jdbc.queryForList(
                    "SELECT plan_id, business_chain_no FROM purchase_project WHERE id = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null), projectId);
            if (!pj.isEmpty()) {
                chainNo = blankToNull(pj.get(0).get("business_chain_no"));
                if (chainNo == null && pj.get(0).get("plan_id") != null) {
                    chainNo = PurchaseChainService.resolvePlanChainNo(jdbc, pj.get(0).get("plan_id"));
                }
            }
        }
        boolean exists = !jdbc.queryForList(
                "SELECT 1 FROM purchase_acceptance WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null), id).isEmpty();
        UUID previousContractId = null;
        String acceptanceResult = AcceptanceChecklistService.normalizeAcceptanceResult(body.get("acceptance_result"));
        if (exists) {
            var st = jdbc.queryForList(
                    "SELECT approval_status, contract_id FROM purchase_acceptance WHERE id = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null), id);
            if (!st.isEmpty() && "approved".equals(String.valueOf(st.get(0).get("approval_status")))) {
                throw new BizException(400, "已审核的验收单不可编辑");
            }
            if (!st.isEmpty()) previousContractId = parseUuid(st.get(0).get("contract_id"));
            String structure = normalizeAcceptanceStructure(body.get("acceptance_structure"));
            String acceptKind = normalizeAcceptKind(body.get("accept_kind"), structure);
            String acceptStage = normalizeAcceptStage(body.get("accept_stage"), structure);
            UUID originAcceptanceId = parseUuid(body.get("origin_acceptance_id"));
            jdbc.update("""
                UPDATE purchase_acceptance SET contract_id=?, project_id=?, supplier_id=?,
                acceptance_date=?, acceptance_status=?, acceptance_result=?, quality_check_passed=?,
                quality_checker_id=?, quality_check_date=?, quality_check_report_url=?,
                installation_completed=?, installer_id=?, installation_date=?, installation_report_url=?,
                clinical_checker_id=?, argument_summary=?, report_url=?, remark=?,
                trial_run_days=?, rectify_count=?, rectify_deadline=?, rectify_note=?,
                acceptance_structure=?, accept_kind=?, accept_stage=?, origin_acceptance_id=?,
                accept_place=?, unpack_result=?,
                business_chain_no=COALESCE(NULLIF(TRIM(business_chain_no), ''), ?),
                updated_at=NOW()
                WHERE id=?
                """,
                    contractId, projectId, supplierId,
                    toDateOrNull(body.get("acceptance_date")),
                    body.getOrDefault("acceptance_status", "pending"),
                    acceptanceResult,
                    body.get("quality_check_passed"),
                    parseUuid(body.get("quality_checker_id")), toDateOrNull(body.get("quality_check_date")),
                    blankToNull(body.get("quality_check_report_url")),
                    body.get("installation_completed"), parseUuid(body.get("installer_id")),
                    toDateOrNull(body.get("installation_date")), blankToNull(body.get("installation_report_url")),
                    parseUuid(body.get("clinical_checker_id")), blankToNull(body.get("argument_summary")),
                    blankToNull(body.get("report_url")), blankToNull(body.get("remark")),
                    toIntOrNull(body.get("trial_run_days")), toIntOrNull(body.get("rectify_count")),
                    toDateOrNull(body.get("rectify_deadline")), blankToNull(body.get("rectify_note")),
                    structure, acceptKind, acceptStage, originAcceptanceId,
                    blankToNull(body.get("accept_place")), blankToNull(body.get("unpack_result")),
                    chainNo, id);
        } else {
            String acceptanceNo = blankToNull(body.get("acceptance_no"));
            if (acceptanceNo == null) acceptanceNo = "AC" + System.currentTimeMillis();
            String structure = normalizeAcceptanceStructure(body.get("acceptance_structure"));
            String acceptKind = normalizeAcceptKind(body.get("accept_kind"), structure);
            String acceptStage = normalizeAcceptStage(body.get("accept_stage"), structure);
            UUID originAcceptanceId = parseUuid(body.get("origin_acceptance_id"));
            jdbc.update("""
                INSERT INTO purchase_acceptance (
                    id, acceptance_no, contract_id, project_id, supplier_id, acceptance_date, acceptance_status,
                    acceptance_result,
                    quality_check_passed, quality_checker_id, quality_check_date, quality_check_report_url,
                    installation_completed, installer_id, installation_date, installation_report_url,
                    clinical_checker_id, argument_summary, report_url, remark,
                    trial_run_days, rectify_count, rectify_deadline, rectify_note,
                    acceptance_structure, accept_kind, accept_stage, origin_acceptance_id,
                    accept_place, unpack_result,
                    acceptance_close_status,
                    approval_status, business_chain_no
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'open','draft',?)
                """,
                    id, acceptanceNo, contractId, projectId, supplierId,
                    toDateOrNull(body.get("acceptance_date")),
                    body.getOrDefault("acceptance_status", "pending"),
                    acceptanceResult,
                    body.get("quality_check_passed"),
                    parseUuid(body.get("quality_checker_id")), toDateOrNull(body.get("quality_check_date")),
                    blankToNull(body.get("quality_check_report_url")),
                    body.get("installation_completed"), parseUuid(body.get("installer_id")),
                    toDateOrNull(body.get("installation_date")), blankToNull(body.get("installation_report_url")),
                    parseUuid(body.get("clinical_checker_id")), blankToNull(body.get("argument_summary")),
                    blankToNull(body.get("report_url")), blankToNull(body.get("remark")),
                    toIntOrNull(body.get("trial_run_days")),
                    body.get("rectify_count") != null ? toIntOrNull(body.get("rectify_count")) : 0,
                    toDateOrNull(body.get("rectify_deadline")), blankToNull(body.get("rectify_note")),
                    structure, acceptKind, acceptStage, originAcceptanceId,
                    blankToNull(body.get("accept_place")), blankToNull(body.get("unpack_result")),
                    chainNo);
            AcceptanceChecklistService.seedDefaultItems(jdbc, id);
        }
        SoftDeleteSupport.applyChannels(jdbc, "purchase_acceptance", id, body,
                exists ? "update_channel" : "create_channel");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) body.get("items");
        if (items != null) AcceptanceChecklistService.saveItems(jdbc, id, items);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> members = (List<Map<String, Object>>) body.get("members");
        if (members != null) AcceptanceChecklistService.saveMembers(jdbc, id, members);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> devices = (List<Map<String, Object>>) body.get("devices");
        if (devices != null) AcceptanceChecklistService.saveDevices(jdbc, id, devices);
        AcceptanceChecklistService.assertWholeOrderResult(jdbc, id);
        if (previousContractId != null && (contractId == null || !previousContractId.equals(contractId))) {
            AcceptanceChecklistService.refreshContractAcceptanceStatus(jdbc, previousContractId);
        }
        if (contractId != null && AcceptanceChecklistService.refreshContractAcceptanceStatus(jdbc, contractId)) {
            SoftDeleteSupport.applyChannels(jdbc, "purchase_contract", contractId, body, "update_channel");
        }
        // TRACE-LINK：写出/回填链号后确保链行存在
        UUID ensurePlanId = null;
        if (projectId != null) {
            var pj = jdbc.queryForList(
                    "SELECT plan_id FROM purchase_project WHERE id = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null), projectId);
            if (!pj.isEmpty() && pj.get(0).get("plan_id") != null) {
                ensurePlanId = UUID.fromString(pj.get(0).get("plan_id").toString());
            }
        }
        if (ensurePlanId != null) {
            Map<String, Object> chain = bizChainService.ensureFromPlan(ensurePlanId, OpsClientChannel.of(body));
            Object formalNo = chain.get("chain_no");
            if (formalNo != null && !formalNo.toString().isBlank()) {
                jdbc.update("""
                        UPDATE purchase_acceptance
                        SET business_chain_no = COALESCE(NULLIF(TRIM(business_chain_no), ''), ?)
                        WHERE id = ?::uuid
                        """, formalNo.toString(), id);
            }
            // PUR-APPLY-STATUS-FIELDS-01：验收落库推进申请头 purchase_phase
            String accSt = String.valueOf(body.getOrDefault("acceptance_status", "pending"));
            if ("passed".equals(accSt) || "completed".equals(accSt) || "closed".equals(accSt)) {
                planPhaseSupport.advance(ensurePlanId, "closed");
            } else {
                planPhaseSupport.advance(ensurePlanId, "accepting");
            }
        }
        List<String> warnings = PurchaseComplianceSupport.acceptanceFailedBreachWarnings(
                body.getOrDefault("acceptance_status", "pending"));
        return get(id).withWarnings(warnings);
    }

    /**
     * 一单多阶段推进 accept_stage：none→arrival→trial→final。
     * multi_stage 请用独立验收单 + accept_kind，勿走本接口。
     */
    @PostMapping("/{id}/stage/{action}")
    @Transactional
    @OperationLog(module = "purchase", description = "验收阶段推进")
    public Result<Map<String, Object>> advanceStage(@PathVariable UUID id,
                                                    @PathVariable String action,
                                                    @RequestBody(required = false) Map<String, Object> body) {
        PermissionSupport.requireButton("pur_acceptance_stage");
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_acceptance WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null), id);
        if (rows.isEmpty()) throw new BizException(404, "验收单不存在");
        Map<String, Object> acc = rows.get(0);
        if ("closed".equals(String.valueOf(acc.get("acceptance_close_status")))) {
            throw new BizException(400, "已办结不可改阶段");
        }
        if ("approved".equals(String.valueOf(acc.get("approval_status")))) {
            throw new BizException(400, "已审核不可改阶段");
        }
        String structure = normalizeAcceptanceStructure(acc.get("acceptance_structure"));
        if (!"single_stage".equals(structure)) {
            throw new BizException(400, "分段多单请新建验收单并选择验收类型，勿在本单推进阶段");
        }
        String cur = normalizeAcceptStage(acc.get("accept_stage"), structure);
        String next = blankToNull(action);
        if (next == null) throw new BizException(400, "请指定目标阶段");
        List<String> allowed = switch (cur) {
            case "none" -> List.of("arrival");
            case "arrival" -> List.of("trial");
            case "trial" -> List.of("final");
            default -> List.of();
        };
        if (!allowed.contains(next)) {
            throw new BizException(400, "当前阶段「" + cur + "」不可推进到「" + next + "」");
        }
        jdbc.update("UPDATE purchase_acceptance SET accept_stage = ?, updated_at = NOW() WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null),
                next, id);
        SoftDeleteSupport.applyChannels(jdbc, "purchase_acceptance", id,
                body != null ? body : Map.of(), "update_channel");
        // AST-LC-DURATION-FILL：粗推进同步写持续态 Doc，避免图表跳步
        durationSupport.writeCoarseAdvanceDocs(id, cur, next, body);
        return get(id);
    }

    /**
     * AST-LC-DURATION-FILL：持续态细事件（到货/开箱/安装/试运行/培训前中完成）。
     */
    @PostMapping("/{id}/duration/{event}")
    @Transactional
    @OperationLog(module = "purchase", description = "验收持续态事件")
    public Result<Map<String, Object>> durationEvent(@PathVariable UUID id,
                                                     @PathVariable String event,
                                                     @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(durationSupport.writeDuration(id, event, body));
    }

    @GetMapping("/{id}/duration/next")
    public Result<List<String>> durationNext(@PathVariable UUID id) {
        return Result.ok(durationSupport.nextEvents(id));
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "purchase", description = "删除安装验收")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        var rows = jdbc.queryForList(
                "SELECT approval_status, contract_id FROM purchase_acceptance WHERE id = ?"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        if ("approved".equals(String.valueOf(rows.get(0).get("approval_status")))) {
            throw new BizException(400, "已审核的验收单不可删除");
        }
        downstreamRefSupport.assertAcceptanceNotReferenced(id);
        UUID contractId = parseUuid(rows.get(0).get("contract_id"));
        var linked = jdbc.queryForList("""
                SELECT DISTINCT contract_item_id FROM purchase_acceptance_device
                WHERE acceptance_id = ? AND contract_item_id IS NOT NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", null), id);
        java.util.Set<UUID> itemIds = new java.util.HashSet<>();
        for (Map<String, Object> row : linked) {
            UUID itemId = parseUuid(row.get("contract_item_id"));
            if (itemId != null) itemIds.add(itemId);
        }
        Map<String, Object> channelBody = body != null ? body : Map.of("client", "web");
        SoftDeleteSupport.applyChannels(jdbc, "purchase_acceptance", id, channelBody, "delete_channel");
        SoftDeleteSupport.softDelete(jdbc, "purchase_acceptance", id.toString(),
                com.meis.saas.common.ops.OpsClientChannel.of(channelBody));
        AcceptanceChecklistService.refreshOccupiedQty(jdbc, itemIds);
        if (contractId != null) {
            AcceptanceChecklistService.refreshContractAcceptanceStatus(jdbc, contractId);
        }
        return Result.ok();
    }

    @PostMapping("/{id}/submit")
    @OperationLog(module = "purchase", description = "提交安装验收审批")
    public Result<Map<String, Object>> submit(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        AcceptanceChecklistService.seedDefaultItems(jdbc, id);
        if (!AcceptanceChecklistService.allItemsPassed(jdbc, id)) {
            throw new BizException(400, "验收清单存在未通过项，请完成全部检查后再提交");
        }
        Map<String, Object> acc = get(id).getData();
        approvalService.submit("purchase_acceptance", id,
                acc.get("acceptance_no").toString(),
                "安装验收 " + acc.get("acceptance_no"),
                UUID.fromString(body.get("applicantId").toString()), 0);
        return get(id);
    }

    @GetMapping("/{id}/entry")
    public Result<Map<String, Object>> entry(@PathVariable UUID id) {
        var rows = jdbc.queryForList("""
                SELECT de.* FROM device_entry de
                JOIN purchase_acceptance a ON a.entry_id = de.id
                WHERE a.id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", "de")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a"), id);
        if (rows.isEmpty()) return Result.ok(Map.of());
        Map<String, Object> entry = new LinkedHashMap<>(rows.get(0));
        entry.put("items", jdbc.queryForList(
                "SELECT * FROM device_entry_item WHERE entry_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry_item", null), entry.get("id")));
        return Result.ok(entry);
    }

    @PostMapping("/{id}/pass")
    @Transactional
    @OperationLog(module = "purchase", description = "验收通过生成入库单")
    public Result<Map<String, Object>> pass(@PathVariable UUID id) {
        var accRows = jdbc.queryForList(
                "SELECT * FROM purchase_acceptance WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null), id);
        if (accRows.isEmpty()) throw new BizException(404, "not found");
        Map<String, Object> acc = accRows.get(0);
        if (acc.get("entry_id") != null) throw new BizException(400, "已生成入库单");
        if (!"approved".equals(String.valueOf(acc.get("approval_status")))) {
            throw new BizException(400, "请先完成验收审批再生成入库单");
        }
        String headerResult = String.valueOf(acc.get("acceptance_result"));
        if (!"passed".equals(headerResult) && !"partial_passed".equals(headerResult)) {
            throw new BizException(400, "请先将整单验收结果置为合格或部分合格");
        }

        UUID contractId = parseUuid(acc.get("contract_id"));
        UUID supplierId = parseUuid(acc.get("supplier_id"));
        UUID projectId = parseUuid(acc.get("project_id"));
        UUID planId = null;
        Object chainNo = blankToNull(acc.get("business_chain_no"));
        String traceNo = null;
        Map<String, Object> contract = null;

        if (contractId != null) {
            var contractRows = jdbc.queryForList(
                    "SELECT * FROM purchase_contract WHERE id = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), contractId);
            if (contractRows.isEmpty()) throw new BizException(400, "关联合同不存在");
            contract = contractRows.get(0);
            if (supplierId == null) supplierId = parseUuid(contract.get("supplier_id"));
            if (projectId == null) projectId = parseUuid(contract.get("project_id"));
            if (chainNo == null) chainNo = blankToNull(contract.get("business_chain_no"));
            traceNo = PurchaseValidators.buildTraceNo(jdbc, contractId);
            if (projectId != null) {
                var pj = jdbc.queryForList(
                        "SELECT plan_id, business_chain_no FROM purchase_project WHERE id = ?"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null), projectId);
                if (!pj.isEmpty()) {
                    if (pj.get(0).get("plan_id") != null) {
                        planId = UUID.fromString(pj.get(0).get("plan_id").toString());
                    }
                    if (chainNo == null) chainNo = blankToNull(pj.get(0).get("business_chain_no"));
                }
            }
            // TRACE-LINK：链号空时优先计划 business_chain_no；禁止把拼接 trace_no 写入链号
            if (chainNo == null && planId != null) {
                chainNo = PurchaseChainService.resolvePlanChainNo(jdbc, planId);
            }
            if (planId != null) {
                Map<String, Object> chain = bizChainService.ensureFromPlan(planId, "web");
                if (chainNo == null) chainNo = blankToNull(chain.get("chain_no"));
            }
        } else {
            traceNo = "AC-" + acc.get("acceptance_no");
        }

        var devices = jdbc.queryForList("""
            SELECT device_name, specification, brand, quantity, unit_price, amount,
                   manufacturer_id, manufacturer_name
            FROM purchase_acceptance_device
            WHERE acceptance_id = ?
              AND line_accept_result = 'passed'
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", null) + """
            ORDER BY sort_order ASC NULLS LAST, created_at ASC NULLS LAST
            """, id);
        if (devices.isEmpty()) {
            throw new BizException(400, "没有合格明细可生成入库单");
        }

        UUID entryId = UUID.randomUUID();
        String entryNo = "EN" + System.currentTimeMillis();
        jdbc.update("""
            INSERT INTO device_entry (id, entry_no, contract_id, supplier_id, acceptance_id, project_id, plan_id,
            trace_no, business_chain_no, entry_date, entry_type, status)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
            """,
                entryId, entryNo, contractId, supplierId, id, projectId, planId,
                traceNo, chainNo, LocalDate.now(), "purchase", "draft");
        for (Map<String, Object> item : devices) {
            insertGeneratedEntryItem(entryId, entryNo, item.get("device_name"), item.get("brand"),
                    item.get("specification"), item.get("quantity"), item.get("unit_price"), item.get("amount"),
                    item.get("manufacturer_id"), item.get("manufacturer_name"));
        }

        // TRACE-LINK：pass 解析出正式链号后回写验收单（供预台账等下游读取）
        if (chainNo != null && blankToNull(acc.get("business_chain_no")) == null) {
            jdbc.update("""
                UPDATE purchase_acceptance SET acceptance_status='passed', entry_id=?,
                  business_chain_no=?, updated_at=NOW()
                WHERE id=?
                """, entryId, chainNo, id);
        } else {
            jdbc.update("""
                UPDATE purchase_acceptance SET acceptance_status='passed', entry_id=?, updated_at=NOW()
                WHERE id=?
                """, entryId, id);
        }
        if (contractId != null) {
            AcceptanceChecklistService.refreshContractAcceptanceStatus(jdbc, contractId);
        }
        Map<String, Object> result = get(id).getData();
        result.put("entry_id", entryId);
        result.put("entry_no", entryNo);
        result.put("trace_no", traceNo);
        return Result.ok(result);
    }

    /** 验收通过生成入库明细：对齐手工入库 W.6 冗余列（entry_no / 厂家 / 规格） */
    private void insertGeneratedEntryItem(UUID entryId, String entryNo, Object deviceName, Object brand,
            Object specification, Object quantity, Object unitPrice, Object amount,
            Object manufacturerId, Object manufacturerName) {
        if (deviceName == null || deviceName.toString().isBlank()) return;
        Object qty = quantity != null ? quantity : 1;
        Object total = amount;
        if (total == null && unitPrice != null) {
            try {
                double q = qty instanceof Number n ? n.doubleValue() : Double.parseDouble(qty.toString());
                double p = unitPrice instanceof Number n ? n.doubleValue() : Double.parseDouble(unitPrice.toString());
                total = Math.round(q * p * 100.0) / 100.0;
            } catch (NumberFormatException ignored) {
                total = unitPrice;
            }
        }
        String spec = blankToNull(specification);
        jdbc.update("""
                INSERT INTO device_entry_item (
                    id, entry_id, entry_no, device_name, brand, model, specification,
                    quantity, unit_price, total_price, manufacturer_id, manufacturer_name, created_at
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,NOW())
                """,
                UUID.randomUUID(), entryId, entryNo, deviceName, blankToNull(brand),
                spec, spec, qty, unitPrice, total, parseUuid(manufacturerId), blankToNull(manufacturerName));
    }

    private static Integer toIntOrNull(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return n.intValue();
        String s = v.toString().trim();
        if (s.isEmpty()) return null;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer toIntQuantity(Object v) {
        if (v == null) return 1;
        if (v instanceof Number n) return Math.max(1, n.intValue());
        try {
            return Math.max(1, (int) Double.parseDouble(v.toString().trim()));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private static UUID parseUuid(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        if (s.isEmpty()) return null;
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String blankToNull(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    /** 默认一单多阶段（D2）；码表与 catalog 对齐 single_stage|multi_stage。 */
    static String normalizeAcceptanceStructure(Object raw) {
        String s = blankToNull(raw);
        if (s == null) return "single_stage";
        if ("phased".equals(s) || "single".equals(s)) return "single_stage";
        if ("multi_doc".equals(s) || "multi".equals(s)) return "multi_stage";
        if ("single_stage".equals(s) || "multi_stage".equals(s)) return s;
        throw new BizException(400, "不支持的验收结构: " + s);
    }

    static String normalizeAcceptKind(Object raw, String structure) {
        String s = blankToNull(raw);
        if ("multi_stage".equals(structure)) {
            if (s == null) return "arrival";
            if (Set.of("arrival", "trial", "final", "combined", "reinspect").contains(s)) return s;
            if ("arrive".equals(s)) return "arrival";
            throw new BizException(400, "不支持的验收类型: " + s);
        }
        // 一单多阶段可不填 kind；填了则校验
        if (s == null) return null;
        if (Set.of("arrival", "trial", "final", "combined", "reinspect").contains(s)) return s;
        if ("arrive".equals(s)) return "arrival";
        throw new BizException(400, "不支持的验收类型: " + s);
    }

    static String normalizeAcceptStage(Object raw, String structure) {
        String s = blankToNull(raw);
        if (!"single_stage".equals(structure)) {
            return s != null ? s : "none";
        }
        if (s == null || "arrive".equals(s)) return s == null ? "none" : "arrival";
        if (Set.of("none", "arrival", "trial", "final").contains(s)) return s;
        throw new BizException(400, "不支持的验收阶段: " + s);
    }

    private static java.sql.Date toDateOrNull(Object v) {
        if (v == null) return null;
        if (v instanceof java.sql.Date d) return d;
        if (v instanceof java.util.Date d) return new java.sql.Date(d.getTime());
        if (v instanceof LocalDate ld) return java.sql.Date.valueOf(ld);
        String s = v.toString().trim();
        if (s.isEmpty()) return null;
        if (s.length() >= 10) s = s.substring(0, 10);
        try {
            return java.sql.Date.valueOf(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
