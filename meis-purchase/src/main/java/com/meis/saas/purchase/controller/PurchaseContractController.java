package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.result.Result;
import com.meis.saas.common.tenant.TenantContext;
import com.meis.saas.common.workflow.ApprovalInstanceService;
import com.meis.saas.common.master.SupplierResolveSupport;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.purchase.support.PurchaseBizChainService;
import com.meis.saas.purchase.support.PurchaseDownstreamRefSupport;
import com.meis.saas.purchase.support.PurchaseChainService;
import com.meis.saas.purchase.support.PurchaseComplianceSupport;
import com.meis.saas.purchase.support.PurchasePageQueries;
import com.meis.saas.purchase.support.PurchasePlanPhaseSupport;
import com.meis.saas.purchase.support.PurchaseValidators;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/purchase/contract")
@RequiredArgsConstructor
public class PurchaseContractController {
    private final JdbcTemplate jdbc;
    private final ApprovalInstanceService approvalService;
    private final PurchaseBizChainService bizChainService;
    private final PurchasePlanPhaseSupport planPhaseSupport;
    private final DocChangeLogService docChangeLog;
    private final com.meis.saas.purchase.support.PurchaseUnitSlotService unitSlotService;
    private final SupplierResolveSupport supplierResolveSupport;
    private final PurchaseDownstreamRefSupport downstreamRefSupport;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query,
            @RequestParam(required = false) String approval_status,
            @RequestParam(required = false) String acceptance_status,
            @RequestParam(required = false) String contract_effect_status,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String contract_code,
            @RequestParam(required = false) String contract_name,
            @RequestParam(required = false) String supplier_id,
            @RequestParam(required = false) String sign_dateFrom,
            @RequestParam(required = false) String sign_dateTo) {
        return Result.ok(PurchasePageQueries.contractPage(jdbc, query, approval_status, acceptance_status,
                contract_effect_status, status, contract_code, contract_name, supplier_id, sign_dateFrom, sign_dateTo));
    }

    /** 验收「引入合同」：已审批合同中尚未占满的设备明细 */
    @GetMapping("/ref-items")
    public Result<PageResult<Map<String, Object>>> refItems(PageQuery query,
            @RequestParam(required = false) UUID contract_id) {
        return Result.ok(PurchasePageQueries.contractRefItemPage(jdbc, query, contract_id));
    }

    /** TRACE-LINK：生命周期付款节点下钻 */
    @GetMapping("/payments/{paymentId:[0-9a-fA-F\\-]{36}}")
    public Result<Map<String, Object>> getPayment(@PathVariable UUID paymentId) {
        var rows = jdbc.queryForList("""
                SELECT cp.*, pc.contract_code, pc.contract_name
                FROM contract_payment cp
                LEFT JOIN purchase_contract pc ON pc.id = cp.contract_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "pc") + """
                WHERE cp.id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", "cp"), paymentId);
        if (rows.isEmpty()) throw new BizException(404, "付款明细不存在");
        return Result.ok(rows.get(0));
    }

    @GetMapping("/{id:[0-9a-fA-F\\-]{36}}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_contract WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        Map<String, Object> c = rows.get(0);
        c.put("payments", jdbc.queryForList("""
                SELECT * FROM contract_payment WHERE contract_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null) + """
                ORDER BY payment_date ASC NULLS LAST, created_at ASC NULLS LAST
                """, id));
        c.put("items", jdbc.queryForList("""
                SELECT id, contract_id, device_name, specification, brand, quantity, unit_price, amount,
                       manufacturer_id, manufacturer_name, plan_item_id, package_item_id, sort_order
                FROM purchase_contract_item
                WHERE contract_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", null) + """
                ORDER BY sort_order ASC NULLS LAST, created_at ASC NULLS LAST
                """, id));
        return Result.ok(c);
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "purchase", description = "保存采购合同")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        UUID id = body.containsKey("id") && body.get("id") != null && !body.get("id").toString().isBlank()
                ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        UUID projectId = parseUuid(body.get("project_id"));
        boolean bidProvided = body.containsKey("bid_id");
        BidLink bidLink = bidProvided ? resolveBidLink(parseUuid(body.get("bid_id"))) : null;
        PurchaseValidators.validateContractAmount(jdbc, projectId, body.get("contract_amount"), id);
        boolean exists = !jdbc.queryForList(
                "SELECT 1 FROM purchase_contract WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), id).isEmpty();
        boolean paymentsOnly = Boolean.TRUE.equals(body.get("payments_only"))
                || "true".equalsIgnoreCase(String.valueOf(body.getOrDefault("payments_only", "")));
        BidLink existingBid = null;
        if (exists) {
            var st = jdbc.queryForList(
                    "SELECT approval_status, status, contract_effect_status, bid_id, bid_no, package_id, package_no"
                            + " FROM purchase_contract WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), id);
            if (!st.isEmpty()) {
                String bizStatus = String.valueOf(st.get(0).get("status"));
                if ("completed".equals(bizStatus) || "terminated".equals(bizStatus)) {
                    throw new BizException(400, "合同已完结或终止，不可修改");
                }
                if ("effective".equals(String.valueOf(st.get(0).get("contract_effect_status")))) {
                    if (!paymentsOnly) {
                        throw new BizException(400, "合同已生效落实，内容不可改；付款执行请用付款计划保存");
                    }
                    return savePaymentsOnly(id, body);
                }
                if ("approved".equals(String.valueOf(st.get(0).get("approval_status")))) {
                    if (!paymentsOnly) {
                        throw new BizException(400, "已审批的合同不可修改，请生成变更版本；付款执行请用付款计划保存");
                    }
                    // PUR-PAY-CONFIRM / Q-F5：已审批未完结合同仅允许登记付款执行
                    return savePaymentsOnly(id, body);
                }
                if (!bidProvided && st.get(0).get("bid_id") != null) {
                    existingBid = new BidLink();
                    existingBid.bidId = parseUuid(st.get(0).get("bid_id"));
                    existingBid.bidNo = blankToNull(st.get(0).get("bid_no"));
                    existingBid.packageId = parseUuid(st.get(0).get("package_id"));
                    existingBid.packageNo = blankToNull(st.get(0).get("package_no"));
                }
            }
        }
        BidLink writeBid = bidProvided ? bidLink : existingBid;
        Object chainNo = blankToNull(body.get("business_chain_no"));
        UUID planId = null;
        if (bidLink != null) {
            if (chainNo == null) chainNo = bidLink.chainNo;
            planId = bidLink.planId;
        }
        if (projectId != null) {
            var pj = jdbc.queryForList(
                    "SELECT plan_id, business_chain_no FROM purchase_project WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null), projectId);
            if (!pj.isEmpty()) {
                if (planId == null && pj.get(0).get("plan_id") != null) {
                    planId = UUID.fromString(pj.get(0).get("plan_id").toString());
                }
                if (chainNo == null) chainNo = blankToNull(pj.get(0).get("business_chain_no"));
            }
        }
        // TRACE-LINK：项目链号空时回退计划正式链号
        if (chainNo == null && planId != null) {
            chainNo = PurchaseChainService.resolvePlanChainNo(jdbc, planId);
        }
        SupplierResolveSupport.Resolved supplier = supplierResolveSupport.resolveOrCreate(
                body.get("supplier_id"), body.get("supplier_name"),
                blankToNull(body.get("supplier_signer_name")), null, OpsClientChannel.of(body));
        UUID supplierId = supplier == null ? null : supplier.id();
        if (exists) {
            PurchaseValidators.checkVersion(jdbc, "purchase_contract", id, body.get("version"));
            // PUR-STATUS-ORTHO-01：停写头 acceptance_status；挂标包 + 冗余；落实轴仅专用接口推进
            jdbc.update("""
                UPDATE purchase_contract SET contract_name=?, project_id=?, supplier_id=?,
                bid_id=?, bid_no=?, package_id=?, package_no=?,
                contract_amount=?, sign_date=?, start_date=?, end_date=?, delivery_deadline=?, warranty_period=?,
                payment_terms=?, contract_file_url=?, acceptance_report_url=?,
                invoice_summary=?, contract_type=?, performance_bond=?, registration_cert_url=?, fund_source=?,
                parent_contract_id=?, amend_no=COALESCE(?, amend_no, 1),
                core_parts_warranty_months=?, core_parts_warranty_note=?,
                response_hours=?, response_sla_note=?,
                approval_status=?, status=?, remark=?,
                sign_place=?, our_signer_name=?, supplier_signer_name=?,
                business_chain_no=COALESCE(NULLIF(TRIM(business_chain_no), ''), ?),
                version=COALESCE(version,1)+1, updated_at=NOW()
                WHERE id=?
                """, body.get("contract_name"), projectId, supplierId,
                    writeBid != null ? writeBid.bidId : null,
                    writeBid != null ? writeBid.bidNo : null,
                    writeBid != null ? writeBid.packageId : null,
                    writeBid != null ? writeBid.packageNo : null,
                    toDecimalOrNull(body.get("contract_amount")), toDateOrNull(body.get("sign_date")),
                    toDateOrNull(body.get("start_date")), toDateOrNull(body.get("end_date")),
                    toDateOrNull(body.get("delivery_deadline")), toIntOrNull(body.get("warranty_period")),
                    blankToNull(body.get("payment_terms")), blankToNull(body.get("contract_file_url")),
                    blankToNull(body.get("acceptance_report_url")),
                    blankToNull(body.get("invoice_summary")), body.getOrDefault("contract_type", "purchase"),
                    toDecimalOrNull(body.get("performance_bond")), blankToNull(body.get("registration_cert_url")),
                    blankToNull(body.get("fund_source")),
                    parseUuid(body.get("parent_contract_id")), toIntOrNull(body.get("amend_no")),
                    toIntOrNull(body.get("core_parts_warranty_months")), blankToNull(body.get("core_parts_warranty_note")),
                    toIntOrNull(body.get("response_hours")), blankToNull(body.get("response_sla_note")),
                    body.getOrDefault("approval_status", "draft"),
                    body.getOrDefault("status", "active"), blankToNull(body.get("remark")),
                    blankToNull(body.get("sign_place")), blankToNull(body.get("our_signer_name")),
                    blankToNull(body.get("supplier_signer_name")),
                    chainNo, id);
        } else {
            jdbc.update("""
                INSERT INTO purchase_contract (id, contract_code, contract_name, project_id, supplier_id,
                bid_id, bid_no, package_id, package_no, contract_effect_status, contract_amount,
                sign_date, start_date, end_date, delivery_deadline, warranty_period, payment_terms, contract_file_url,
                contract_type, performance_bond, registration_cert_url, fund_source,
                parent_contract_id, amend_no, core_parts_warranty_months, core_parts_warranty_note,
                response_hours, response_sla_note,
                approval_status, status, acceptance_status,
                invoice_summary, acceptance_report_url, remark, business_chain_no,
                sign_place, our_signer_name, supplier_signer_name)
                VALUES (?,?,?,?,?,?,?,?,?,'draft',?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'draft','active','pending',?,?,?,?,?,?,?)
                """, id, body.getOrDefault("contract_code", "CT" + System.currentTimeMillis()),
                    body.get("contract_name"), projectId, supplierId,
                    writeBid != null ? writeBid.bidId : null,
                    writeBid != null ? writeBid.bidNo : null,
                    writeBid != null ? writeBid.packageId : null,
                    writeBid != null ? writeBid.packageNo : null,
                    toDecimalOrNull(body.get("contract_amount")), toDateOrNull(body.get("sign_date")),
                    toDateOrNull(body.get("start_date")), toDateOrNull(body.get("end_date")),
                    toDateOrNull(body.get("delivery_deadline")), toIntOrNull(body.get("warranty_period")),
                    blankToNull(body.get("payment_terms")), blankToNull(body.get("contract_file_url")),
                    body.getOrDefault("contract_type", "purchase"),
                    toDecimalOrNull(body.get("performance_bond")), blankToNull(body.get("registration_cert_url")),
                    blankToNull(body.get("fund_source")),
                    parseUuid(body.get("parent_contract_id")),
                    body.get("amend_no") != null ? toIntOrNull(body.get("amend_no")) : 1,
                    toIntOrNull(body.get("core_parts_warranty_months")), blankToNull(body.get("core_parts_warranty_note")),
                    toIntOrNull(body.get("response_hours")), blankToNull(body.get("response_sla_note")),
                    blankToNull(body.get("invoice_summary")), blankToNull(body.get("acceptance_report_url")),
                    blankToNull(body.get("remark")), chainNo,
                    blankToNull(body.get("sign_place")), blankToNull(body.get("our_signer_name")),
                    blankToNull(body.get("supplier_signer_name")));
        }
        SoftDeleteSupport.applyChannels(jdbc, "purchase_contract", id, body,
                exists ? "update_channel" : "create_channel");
        // PUR-APPLY-STATUS-FIELDS-01：合同关联计划 → purchase_phase=contracted
        if (planId != null) {
            planPhaseSupport.advance(planId, "contracted");
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> payments = (List<Map<String, Object>>) body.getOrDefault("payments", List.of());
        enrichPaymentAmounts(body.get("contract_amount"), payments);
        PurchaseValidators.validatePaymentTotal(jdbc, id, payments);
        PurchaseValidators.validatePaymentRatioTotal(payments);
        java.util.Set<UUID> keepPaymentIds = new java.util.HashSet<>();
        for (Map<String, Object> p : payments) {
            if (isBlankPayment(p)) continue;
            UUID paymentId = parseUuid(p.get("id"));
            Map<String, Object> existingPay = null;
            if (paymentId != null) {
                var found = jdbc.queryForList(
                        "SELECT * FROM contract_payment WHERE id = ? AND contract_id = ?"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null),
                        paymentId, id);
                if (!found.isEmpty()) existingPay = found.get(0);
            } else {
                paymentId = UUID.randomUUID();
            }
            keepPaymentIds.add(paymentId);
            // PUR-PAY-CONFIRM-01：已确认行不可改（误录用红冲/追加更正行）
            if (existingPay != null && "confirmed".equals(String.valueOf(existingPay.get("confirm_status")))) {
                continue;
            }
            if (existingPay != null) {
                jdbc.update("""
                    UPDATE contract_payment SET
                      payment_no=?, payment_stage=?, payment_amount=?, payment_ratio=?, payment_condition=?,
                      payment_date=?, invoice_no=?, invoice_url=?, payee_account=?, status=?, approval_status=?,
                      finance_auditor_id=?, finance_audit_date=?, invoice_type=?, tax_amount=?, voucher_no=?, remark=?,
                      actual_payment_date=?, paid_flag=?,
                      is_deleted=0, deleted_at=NULL, deleted_by=NULL, updated_at=NOW()
                    WHERE id=?
                    """,
                        p.getOrDefault("payment_no", "PAY" + System.nanoTime()),
                        blankToNull(p.get("payment_stage")), toDecimalOrNull(p.get("payment_amount")),
                        toDecimalOrNull(p.get("payment_ratio")), blankToNull(p.get("payment_condition")),
                        toDateOrNull(p.get("payment_date")), blankToNull(p.get("invoice_no")),
                        blankToNull(p.get("invoice_url")), blankToNull(p.get("payee_account")),
                        p.getOrDefault("status", "pending"),
                        p.getOrDefault("approval_status", "draft"), parseUuid(p.get("finance_auditor_id")),
                        toDateOrNull(p.get("finance_audit_date")), blankToNull(p.get("invoice_type")),
                        toDecimalOrNull(p.get("tax_amount")), blankToNull(p.get("voucher_no")),
                        blankToNull(p.get("remark")),
                        toDateOrNull(p.get("actual_payment_date")),
                        toPaidFlag(p.get("paid_flag")),
                        paymentId);
                SoftDeleteSupport.applyChannels(jdbc, "contract_payment", paymentId, body, "update_channel");
            } else {
                jdbc.update("""
                    INSERT INTO contract_payment (id, contract_id, payment_no, payment_stage, payment_amount,
                    payment_ratio, payment_condition, payment_date, invoice_no, invoice_url, payee_account, status, approval_status,
                    finance_auditor_id, finance_audit_date, invoice_type, tax_amount, voucher_no, remark,
                    actual_payment_date, paid_flag, confirm_status, is_deleted)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'draft',0)
                    """,
                        paymentId,
                        id, p.getOrDefault("payment_no", "PAY" + System.nanoTime()),
                        blankToNull(p.get("payment_stage")), toDecimalOrNull(p.get("payment_amount")),
                        toDecimalOrNull(p.get("payment_ratio")), blankToNull(p.get("payment_condition")),
                        toDateOrNull(p.get("payment_date")), blankToNull(p.get("invoice_no")),
                        blankToNull(p.get("invoice_url")), blankToNull(p.get("payee_account")),
                        p.getOrDefault("status", "pending"),
                        p.getOrDefault("approval_status", "draft"), parseUuid(p.get("finance_auditor_id")),
                        toDateOrNull(p.get("finance_audit_date")), blankToNull(p.get("invoice_type")),
                        toDecimalOrNull(p.get("tax_amount")), blankToNull(p.get("voucher_no")),
                        blankToNull(p.get("remark")),
                        toDateOrNull(p.get("actual_payment_date")),
                        toPaidFlag(p.get("paid_flag")));
                SoftDeleteSupport.applyChannels(jdbc, "contract_payment", paymentId, body, "create_channel");
            }
        }
        String client = com.meis.saas.common.ops.OpsClientChannel.of(body);
        var oldPays = jdbc.queryForList(
                "SELECT id, confirm_status FROM contract_payment WHERE contract_id = ?"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null), id);
        for (Map<String, Object> old : oldPays) {
            if (old.get("id") == null) continue;
            UUID oid = UUID.fromString(String.valueOf(old.get("id")));
            if (keepPaymentIds.contains(oid)) continue;
            if ("confirmed".equals(String.valueOf(old.get("confirm_status")))) {
                throw new BizException(400, "已确认的付款行不可删除，请保留或以更正行说明");
            }
            SoftDeleteSupport.softDelete(jdbc, "contract_payment", oid.toString(), client);
        }
        saveContractItems(id, body);
        PurchaseValidators.recalcContractPaymentProgress(jdbc, id);
        List<String> warnings = new ArrayList<>();
        warnings.addAll(PurchaseComplianceSupport.controlPriceWarnings(jdbc, projectId, body.get("contract_amount")));
        warnings.addAll(PurchaseComplianceSupport.bondRatioWarnings(
                jdbc, body.get("contract_amount"), body.get("performance_bond")));
        if (projectId != null) {
            var pj = jdbc.queryForList(
                    "SELECT purchase_method FROM purchase_project WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null),
                    projectId);
            if (!pj.isEmpty()) {
                warnings.addAll(PurchaseComplianceSupport.centralizedWarningsForProject(
                        jdbc, projectId, pj.get(0).get("purchase_method")));
            }
        }
        // TRACE-LINK：合同保存确保链行存在；并把正式链号回写合同（若仍空）
        if (planId != null) {
            Map<String, Object> chain = bizChainService.ensureFromPlan(planId, OpsClientChannel.of(body));
            Object formalNo = chain.get("chain_no");
            if (formalNo != null && !formalNo.toString().isBlank()) {
                jdbc.update("""
                        UPDATE purchase_contract
                        SET business_chain_no = COALESCE(NULLIF(TRIM(business_chain_no), ''), ?)
                        WHERE id = ?::uuid
                        """, formalNo.toString(), id);
            }
        }
        return get(id).withWarnings(warnings);
    }

    /** 已审批未完结合同：仅同步付款计划（Q-F5 / PUR-PAY-CONFIRM）。 */
    private Result<Map<String, Object>> savePaymentsOnly(UUID id, Map<String, Object> body) {
        var heads = jdbc.queryForList(
                "SELECT contract_amount, project_id, business_chain_no FROM purchase_contract WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), id);
        if (heads.isEmpty()) throw new BizException(404, "合同不存在");
        Object contractAmount = heads.get(0).get("contract_amount");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> payments = (List<Map<String, Object>>) body.getOrDefault("payments", List.of());
        enrichPaymentAmounts(contractAmount, payments);
        PurchaseValidators.validatePaymentTotal(jdbc, id, payments);
        PurchaseValidators.validatePaymentRatioTotal(payments);
        java.util.Set<UUID> keepPaymentIds = new java.util.HashSet<>();
        for (Map<String, Object> p : payments) {
            if (isBlankPayment(p)) continue;
            UUID paymentId = parseUuid(p.get("id"));
            Map<String, Object> existingPay = null;
            if (paymentId != null) {
                var found = jdbc.queryForList(
                        "SELECT * FROM contract_payment WHERE id = ? AND contract_id = ?"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null),
                        paymentId, id);
                if (!found.isEmpty()) existingPay = found.get(0);
            } else {
                paymentId = UUID.randomUUID();
            }
            keepPaymentIds.add(paymentId);
            if (existingPay != null && "confirmed".equals(String.valueOf(existingPay.get("confirm_status")))) {
                continue;
            }
            if (existingPay != null) {
                jdbc.update("""
                    UPDATE contract_payment SET
                      payment_no=?, payment_stage=?, payment_amount=?, payment_ratio=?, payment_condition=?,
                      payment_date=?, invoice_no=?, invoice_url=?, payee_account=?, status=?, approval_status=?,
                      finance_auditor_id=?, finance_audit_date=?, invoice_type=?, tax_amount=?, voucher_no=?, remark=?,
                      actual_payment_date=?, paid_flag=?,
                      updated_at=NOW()
                    WHERE id=?
                    """,
                        p.getOrDefault("payment_no", "PAY" + System.nanoTime()),
                        blankToNull(p.get("payment_stage")), toDecimalOrNull(p.get("payment_amount")),
                        toDecimalOrNull(p.get("payment_ratio")), blankToNull(p.get("payment_condition")),
                        toDateOrNull(p.get("payment_date")), blankToNull(p.get("invoice_no")),
                        blankToNull(p.get("invoice_url")), blankToNull(p.get("payee_account")),
                        p.getOrDefault("status", "pending"),
                        p.getOrDefault("approval_status", "draft"), parseUuid(p.get("finance_auditor_id")),
                        toDateOrNull(p.get("finance_audit_date")), blankToNull(p.get("invoice_type")),
                        toDecimalOrNull(p.get("tax_amount")), blankToNull(p.get("voucher_no")),
                        blankToNull(p.get("remark")),
                        toDateOrNull(p.get("actual_payment_date")),
                        toPaidFlag(p.get("paid_flag")),
                        paymentId);
                SoftDeleteSupport.applyChannels(jdbc, "contract_payment", paymentId, body, "update_channel");
            } else {
                jdbc.update("""
                    INSERT INTO contract_payment (id, contract_id, payment_no, payment_stage, payment_amount,
                    payment_ratio, payment_condition, payment_date, invoice_no, invoice_url, payee_account, status, approval_status,
                    finance_auditor_id, finance_audit_date, invoice_type, tax_amount, voucher_no, remark,
                    actual_payment_date, paid_flag, confirm_status, is_deleted)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'draft',0)
                    """,
                        paymentId,
                        id, p.getOrDefault("payment_no", "PAY" + System.nanoTime()),
                        blankToNull(p.get("payment_stage")), toDecimalOrNull(p.get("payment_amount")),
                        toDecimalOrNull(p.get("payment_ratio")), blankToNull(p.get("payment_condition")),
                        toDateOrNull(p.get("payment_date")), blankToNull(p.get("invoice_no")),
                        blankToNull(p.get("invoice_url")), blankToNull(p.get("payee_account")),
                        p.getOrDefault("status", "pending"),
                        p.getOrDefault("approval_status", "draft"), parseUuid(p.get("finance_auditor_id")),
                        toDateOrNull(p.get("finance_audit_date")), blankToNull(p.get("invoice_type")),
                        toDecimalOrNull(p.get("tax_amount")), blankToNull(p.get("voucher_no")),
                        blankToNull(p.get("remark")),
                        toDateOrNull(p.get("actual_payment_date")),
                        toPaidFlag(p.get("paid_flag")));
                SoftDeleteSupport.applyChannels(jdbc, "contract_payment", paymentId, body, "create_channel");
            }
        }
        String client = com.meis.saas.common.ops.OpsClientChannel.of(body);
        var oldPays = jdbc.queryForList(
                "SELECT id, confirm_status FROM contract_payment WHERE contract_id = ?"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null), id);
        for (Map<String, Object> old : oldPays) {
            if (old.get("id") == null) continue;
            UUID oid = UUID.fromString(String.valueOf(old.get("id")));
            if (keepPaymentIds.contains(oid)) continue;
            if ("confirmed".equals(String.valueOf(old.get("confirm_status")))) {
                throw new BizException(400, "已确认的付款行不可删除，请保留或以更正行说明");
            }
            SoftDeleteSupport.softDelete(jdbc, "contract_payment", oid.toString(), client);
        }
        PurchaseValidators.recalcContractPaymentProgress(jdbc, id);
        SoftDeleteSupport.applyChannels(jdbc, "purchase_contract", id, body, "update_channel");
        // TRACE-LINK：已审合同仅改付款时也补链行，并回写空链号
        UUID payPlanId = null;
        Object payProjectId = heads.get(0).get("project_id");
        if (payProjectId != null) {
            var pj = jdbc.queryForList(
                    "SELECT plan_id, business_chain_no FROM purchase_project WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null),
                    payProjectId);
            if (!pj.isEmpty() && pj.get(0).get("plan_id") != null) {
                payPlanId = UUID.fromString(pj.get(0).get("plan_id").toString());
            }
        }
        if (payPlanId != null) {
            Map<String, Object> chain = bizChainService.ensureFromPlan(payPlanId, OpsClientChannel.of(body));
            Object formalNo = chain.get("chain_no");
            if (formalNo != null && !formalNo.toString().isBlank()
                    && blankToNull(heads.get(0).get("business_chain_no")) == null) {
                jdbc.update("""
                        UPDATE purchase_contract
                        SET business_chain_no = COALESCE(NULLIF(TRIM(business_chain_no), ''), ?)
                        WHERE id = ?::uuid
                        """, formalNo.toString(), id);
            }
        }
        return get(id);
    }

    /** PUR-DOC-D6：生成合同变更版本（复制头/明细/付款计划为新草稿）。 */
    @PostMapping("/{id:[0-9a-fA-F\\-]{36}}/amend")
    @Transactional
    @OperationLog(module = "purchase", description = "生成采购合同变更版本")
    public Result<Map<String, Object>> amend(@PathVariable UUID id,
                                             @RequestBody(required = false) Map<String, Object> body) {
        var srcRows = jdbc.queryForList(
                "SELECT * FROM purchase_contract WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), id);
        if (srcRows.isEmpty()) throw new BizException(404, "合同不存在");
        Map<String, Object> src = srcRows.get(0);
        int parentAmend = src.get("amend_no") instanceof Number n ? n.intValue() : 1;
        UUID newId = UUID.randomUUID();
        String oldCode = Objects.toString(src.get("contract_code"), "CT");
        String newCode = oldCode + "-V" + (parentAmend + 1);
        Integer existsCode = jdbc.queryForObject(
                "SELECT COUNT(*)::int FROM purchase_contract WHERE contract_code = ?"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null),
                Integer.class, newCode);
        if (existsCode != null && existsCode > 0) {
            newCode = oldCode + "-V" + (parentAmend + 1) + "-" + (System.currentTimeMillis() % 10000);
        }
        String newName = Objects.toString(src.get("contract_name"), "") + "（变更版" + (parentAmend + 1) + "）";
        Object chainNo = blankToNull(src.get("business_chain_no"));
        UUID planId = null;
        UUID projectId = parseUuid(src.get("project_id"));
        if (projectId != null) {
            var pj = jdbc.queryForList(
                    "SELECT plan_id, business_chain_no FROM purchase_project WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null), projectId);
            if (!pj.isEmpty()) {
                if (pj.get(0).get("plan_id") != null) {
                    planId = UUID.fromString(pj.get(0).get("plan_id").toString());
                }
                if (chainNo == null) chainNo = blankToNull(pj.get(0).get("business_chain_no"));
            }
        }
        if (chainNo == null && planId != null) {
            chainNo = PurchaseChainService.resolvePlanChainNo(jdbc, planId);
        }
        jdbc.update("""
                INSERT INTO purchase_contract (
                  id, contract_code, contract_name, project_id, supplier_id,
                  bid_id, bid_no, package_id, package_no, contract_effect_status, contract_amount,
                  sign_date, start_date, end_date, delivery_deadline, warranty_period, payment_terms, contract_file_url,
                  contract_type, performance_bond, registration_cert_url, fund_source,
                  parent_contract_id, amend_no, core_parts_warranty_months, core_parts_warranty_note,
                  response_hours, response_sla_note,
                  approval_status, status, acceptance_status,
                  invoice_summary, acceptance_report_url, remark, business_chain_no,
                  sign_place, our_signer_name, supplier_signer_name
                ) VALUES (
                  ?::uuid, ?, ?, ?::uuid, ?::uuid,
                  ?::uuid, ?, ?::uuid, ?, 'draft', ?,
                  ?, ?, ?, ?, ?, ?, ?,
                  ?, ?, ?, ?,
                  ?::uuid, ?, ?, ?,
                  ?, ?,
                  'draft', 'active', 'pending',
                  ?, ?, ?, ?,
                  ?, ?, ?
                )
                """,
                newId, newCode, newName, src.get("project_id"), src.get("supplier_id"),
                src.get("bid_id"), src.get("bid_no"), src.get("package_id"), src.get("package_no"),
                src.get("contract_amount"),
                src.get("sign_date"), src.get("start_date"), src.get("end_date"), src.get("delivery_deadline"),
                src.get("warranty_period"), src.get("payment_terms"), src.get("contract_file_url"),
                src.getOrDefault("contract_type", "purchase"), src.get("performance_bond"),
                src.get("registration_cert_url"), src.get("fund_source"),
                id, parentAmend + 1, src.get("core_parts_warranty_months"), src.get("core_parts_warranty_note"),
                src.get("response_hours"), src.get("response_sla_note"),
                src.get("invoice_summary"), src.get("acceptance_report_url"),
                blankToNull(body != null ? body.get("remark") : null) != null
                        ? blankToNull(body.get("remark"))
                        : ("变更自 " + oldCode),
                chainNo,
                src.get("sign_place"), src.get("our_signer_name"), src.get("supplier_signer_name"));
        var items = jdbc.queryForList("""
                SELECT * FROM purchase_contract_item WHERE contract_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", null), id);
        for (Map<String, Object> item : items) {
            jdbc.update("""
                    INSERT INTO purchase_contract_item (
                      id, contract_id, contract_code, device_name, specification, brand, quantity, unit_price, amount,
                      manufacturer_id, manufacturer_name, plan_item_id, package_item_id, sort_order, is_deleted
                    ) VALUES (
                      ?, ?, ?, ?, ?, ?, ?, ?, ?,
                      ?, ?, ?, ?, ?, 0
                    )
                    """,
                    UUID.randomUUID(), newId, newCode, item.get("device_name"), item.get("specification"),
                    item.get("brand"), item.get("quantity"), item.get("unit_price"), item.get("amount"),
                    parseUuid(item.get("manufacturer_id")), item.get("manufacturer_name"),
                    parseUuid(item.get("plan_item_id")), parseUuid(item.get("package_item_id")),
                    item.get("sort_order"));
        }
        Map<String, Object> channelBody = body != null ? body : Map.of("client", "web");
        SoftDeleteSupport.applyChannels(jdbc, "purchase_contract", newId, channelBody, "create_channel");
        var pays = jdbc.queryForList("""
                SELECT * FROM contract_payment WHERE contract_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null), id);
        for (Map<String, Object> p : pays) {
            UUID payId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO contract_payment (
                      id, contract_id, payment_no, payment_stage, payment_amount, payment_ratio, payment_condition,
                      payment_date, invoice_no, invoice_url, payee_account, status, approval_status, remark,
                      confirm_status, paid_flag
                    ) VALUES (
                      ?::uuid, ?::uuid, ?, ?, ?, ?, ?,
                      ?, ?, ?, ?, 'pending', 'draft', ?,
                      'draft', 0
                    )
                    """,
                    payId, newId,
                    "PAY" + System.nanoTime(),
                    p.get("payment_stage"), p.get("payment_amount"), p.get("payment_ratio"), p.get("payment_condition"),
                    p.get("payment_date"), p.get("invoice_no"), p.get("invoice_url"), p.get("payee_account"),
                    p.get("remark"));
            SoftDeleteSupport.applyChannels(jdbc, "contract_payment", payId, channelBody, "create_channel");
        }
        // TRACE-LINK：变更版同样确保链行（源链号空时已按项目回填）
        if (planId != null) {
            bizChainService.ensureFromPlan(planId, OpsClientChannel.of(channelBody));
        }
        return get(newId);
    }

    @GetMapping("/warnings")
    public Result<Map<String, Object>> warnings(
            @RequestParam(required = false) String projectId,
            @RequestParam(required = false) String contractAmount) {
        Object pid = (projectId == null || projectId.isBlank()) ? null : projectId.trim();
        List<String> list = new ArrayList<>();
        list.addAll(PurchaseComplianceSupport.controlPriceWarnings(jdbc, pid, contractAmount));
        if (pid != null) {
            var pj = jdbc.queryForList(
                    "SELECT purchase_method FROM purchase_project WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null),
                    pid);
            if (!pj.isEmpty()) {
                list.addAll(PurchaseComplianceSupport.centralizedWarningsForProject(
                        jdbc, pid, pj.get(0).get("purchase_method")));
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("warnings", list);
        return Result.ok(data).withWarnings(list);
    }

    private void saveContractItems(UUID contractId, Map<String, Object> body) {
        Object raw = body.get("items");
        if (!(raw instanceof List<?> list)) {
            return;
        }
        var ctx = com.meis.saas.common.rbac.PermissionInterceptor.CTX.get();
        UUID actorId = null;
        String actorName = null;
        if (ctx != null && ctx.getUserId() != null && !ctx.getUserId().isBlank()) {
            actorId = UUID.fromString(ctx.getUserId());
            actorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, actorId);
        }
        jdbc.update("""
                UPDATE purchase_contract_item
                SET is_deleted = 1, deleted_at = NOW(), deleted_by = ?, deleted_by_name = ?,
                    updated_at = NOW(), updated_by = ?, updated_by_name = ?
                WHERE contract_id = ? AND is_deleted = 0
                """, actorId, actorName, actorId, actorName, contractId);
        String contractCode = blankToNull(body.get("contract_code"));
        if (contractCode == null) {
            var nos = jdbc.queryForList("SELECT contract_code FROM purchase_contract WHERE id = ?", contractId);
            contractCode = nos.isEmpty() ? null : blankToNull(nos.get(0).get("contract_code"));
        }
        int order = 1;
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> m)) continue;
            @SuppressWarnings("unchecked")
            Map<String, Object> row = (Map<String, Object>) m;
            String deviceName = blankToNull(row.get("device_name"));
            if (deviceName == null) continue;
            UUID manufacturerId = parseUuid(row.get("manufacturer_id"));
            String manufacturerName = blankToNull(row.get("manufacturer_name"));
            if (manufacturerId != null) {
                var mf = jdbc.queryForList(
                        "SELECT manufacturer_name FROM manufacturer WHERE id = ?"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "manufacturer", null),
                        manufacturerId);
                if (!mf.isEmpty()) {
                    manufacturerName = blankToNull(mf.get(0).get("manufacturer_name"));
                }
            }
            Object qty = toDecimalOrNull(row.get("quantity"));
            Object price = toDecimalOrNull(row.get("unit_price"));
            Object amount = toDecimalOrNull(row.get("amount"));
            if (amount == null) {
                Double qn = toDouble(qty);
                Double pn = toDouble(price);
                if (qn != null && pn != null) {
                    amount = Math.round(qn * pn * 100.0) / 100.0;
                }
            }
            jdbc.update("""
                    INSERT INTO purchase_contract_item (
                        id, contract_id, contract_code, device_name, specification, brand, quantity, unit_price, amount,
                        manufacturer_id, manufacturer_name, plan_item_id, package_item_id, sort_order,
                        created_at, updated_at, created_by, created_by_name, updated_by, updated_by_name, is_deleted
                    ) VALUES (
                        ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        ?, ?, ?, ?, ?,
                        NOW(), NOW(), ?, ?, ?, ?, 0
                    )
                    """,
                    UUID.randomUUID(), contractId, contractCode, deviceName,
                    blankToNull(row.get("specification")),
                    blankToNull(row.get("brand")),
                    qty, price, amount,
                    manufacturerId, manufacturerName,
                    parseUuid(row.get("plan_item_id")), parseUuid(row.get("package_item_id")),
                    order++,
                    actorId, actorName, actorId, actorName);
        }
    }

    /** PUR-STATUS-ORTHO-01：合同落实 draft→sent→sealed→effective */
    @PostMapping("/{id:[0-9a-fA-F\\-]{36}}/effect")
    @Transactional
    @OperationLog(module = "purchase", description = "合同生效落实")
    public Result<Map<String, Object>> effect(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        var rows = jdbc.queryForList(
                "SELECT contract_effect_status, status, approval_status FROM purchase_contract WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), id);
        if (rows.isEmpty()) throw new BizException(404, "合同不存在");
        String bizStatus = String.valueOf(rows.get(0).get("status"));
        if ("completed".equals(bizStatus) || "terminated".equals(bizStatus)) {
            throw new BizException(400, "合同已完结或终止，不可推进落实");
        }
        String cur = blankToNull(rows.get(0).get("contract_effect_status"));
        if (cur == null) cur = "draft";
        String action = body == null ? null : blankToNull(body.get("action"));
        if (action == null && body != null) action = blankToNull(body.get("target"));
        if (action == null) throw new BizException(400, "请指定落实动作 action=sent|seal|effect");
        String next = switch (action) {
            case "sent", "send" -> {
                if (!"draft".equals(cur)) throw new BizException(400, "仅草案可标记已送签");
                yield "sent";
            }
            case "seal", "sealed" -> {
                if (!"sent".equals(cur)) throw new BizException(400, "仅已送签可标记已盖章");
                yield "sealed";
            }
            case "effect", "effective" -> {
                if (!"sealed".equals(cur) && !"sent".equals(cur)) {
                    throw new BizException(400, "仅已送签或已盖章可生效落实");
                }
                yield "effective";
            }
            default -> throw new BizException(400, "未知落实动作");
        };
        UUID userId = currentUserUuid();
        String userName = userId != null ? SoftDeleteSupport.resolveUserDisplayName(jdbc, userId) : null;
        if ("effective".equals(next)) {
            jdbc.update("""
                    UPDATE purchase_contract SET
                      contract_effect_status = 'effective',
                      effect_at = NOW(), effect_by = ?::uuid, effect_by_name = ?,
                      updated_at = NOW()
                    WHERE id = ?::uuid
                    """, userId, userName, id);
        } else {
            jdbc.update("""
                    UPDATE purchase_contract SET contract_effect_status = ?, updated_at = NOW()
                    WHERE id = ?::uuid
                    """, next, id);
        }
        SoftDeleteSupport.applyChannels(jdbc, "purchase_contract", id,
                body != null ? body : Map.of("client", "web"), "update_channel");
        Map<String, Object> out = get(id).getData();
        String code = blankToNull(out != null ? out.get("contract_code") : null);
        String client = OpsClientChannel.of(body);
        // FILL-02：落实同事务写 Doc，供历程/挂起断点落行
        String ev = switch (next) {
            case "sent" -> "contract_sign";
            case "sealed" -> "contract_seal";
            case "effective" -> "contract_effect";
            default -> null;
        };
        String remark = switch (next) {
            case "sent" -> "送签";
            case "sealed" -> "盖章";
            case "effective" -> "合同生效";
            default -> next;
        };
        if (ev != null) {
            docChangeLog.event("purchase", "purchase_contract", id, code, ev, client, remark);
        }
        if ("effective".equals(next)) {
            unitSlotService.syncFromContract(id, client);
        }
        return get(id);
    }

    /**
     * FILL-02：合同挂起/恢复打点（轻量，无 suspend_status 门禁列；按落实态备注供投影落行）。
     */
    @PostMapping("/{id:[0-9a-fA-F\\-]{36}}/suspend")
    @Transactional
    @OperationLog(module = "purchase", description = "合同挂起打点")
    public Result<Map<String, Object>> suspend(@PathVariable UUID id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(writeContractBreak(id, false, body));
    }

    @PostMapping("/{id:[0-9a-fA-F\\-]{36}}/resume")
    @Transactional
    @OperationLog(module = "purchase", description = "合同恢复打点")
    public Result<Map<String, Object>> resume(@PathVariable UUID id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(writeContractBreak(id, true, body));
    }

    private Map<String, Object> writeContractBreak(UUID id, boolean resume, Map<String, Object> body) {
        var rows = jdbc.queryForList(
                "SELECT contract_code, contract_effect_status, status FROM purchase_contract WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), id);
        if (rows.isEmpty()) throw new BizException(404, "合同不存在");
        Map<String, Object> row = rows.get(0);
        String bizStatus = String.valueOf(row.get("status"));
        if ("completed".equals(bizStatus) || "terminated".equals(bizStatus)) {
            throw new BizException(400, "合同已完结或终止，不可挂起/恢复");
        }
        String effect = blankToNull(row.get("contract_effect_status"));
        if (effect == null) effect = "draft";
        String anchor = switch (effect) {
            case "effective" -> "生效";
            case "sealed" -> "盖章";
            case "sent" -> "送签";
            default -> "合同草案";
        };
        String client = OpsClientChannel.of(body);
        String code = blankToNull(row.get("contract_code"));
        String remark;
        if (body != null && body.get("remark") != null && !String.valueOf(body.get("remark")).isBlank()) {
            remark = String.valueOf(body.get("remark")).trim();
        } else {
            remark = resume ? (anchor + "恢复") : (anchor + "挂起");
        }
        docChangeLog.event("purchase", "purchase_contract", id, code,
                resume ? "resume" : "suspend", client, remark);
        SoftDeleteSupport.applyChannels(jdbc, "purchase_contract", id,
                body != null ? body : Map.of("client", "web"), "update_channel");
        return get(id).getData();
    }

    /** 解析标包并带出组包/链号冗余（ORTHO §5.12 B）；plan 从组包明细回指 */
    private BidLink resolveBidLink(UUID bidId) {
        if (bidId == null) return null;
        var rows = jdbc.queryForList(
                "SELECT id, bid_no, package_id, package_no, chain_no,"
                        + " bid_publish_status, void_status, suspend_status"
                        + " FROM purchase_bid WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_bid", null), bidId);
        if (rows.isEmpty()) throw new BizException(400, "来源标包不存在");
        Map<String, Object> b = rows.get(0);
        if ("voided".equals(String.valueOf(b.get("void_status")))) {
            throw new BizException(400, "来源标包已作废");
        }
        if ("suspended".equals(String.valueOf(b.get("suspend_status")))) {
            throw new BizException(400, "来源标包已挂起");
        }
        if (!"published".equals(String.valueOf(b.get("bid_publish_status")))) {
            throw new BizException(400, "仅已发布标包可挂合同");
        }
        BidLink link = new BidLink();
        link.bidId = bidId;
        link.bidNo = blankToNull(b.get("bid_no"));
        link.packageId = parseUuid(b.get("package_id"));
        link.packageNo = blankToNull(b.get("package_no"));
        link.chainNo = blankToNull(b.get("chain_no"));
        if (link.packageId != null) {
            var plans = jdbc.queryForList("""
                    SELECT plan_id FROM purchase_package_item
                    WHERE package_id = ?::uuid AND plan_id IS NOT NULL
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_package_item", null) + """
                    ORDER BY sort_order ASC NULLS LAST LIMIT 1
                    """, link.packageId);
            if (!plans.isEmpty()) {
                link.planId = parseUuid(plans.get(0).get("plan_id"));
            }
        }
        return link;
    }

    private static final class BidLink {
        UUID bidId;
        String bidNo;
        UUID packageId;
        String packageNo;
        UUID projectId; // 标包无直接项目；保留字段兼容调用方
        UUID planId;
        String chainNo;
    }

    private static void enrichPaymentAmounts(Object contractAmountObj, List<Map<String, Object>> payments) {
        Double contractAmount = toDouble(contractAmountObj);
        if (contractAmount == null || contractAmount <= 0) return;
        for (Map<String, Object> p : payments) {
            Double amount = toDouble(p.get("payment_amount"));
            Double ratio = toDouble(p.get("payment_ratio"));
            if ((amount == null || amount == 0) && ratio != null && ratio > 0) {
                p.put("payment_amount", Math.round(contractAmount * ratio) / 100.0);
            }
        }
    }

    private static boolean isBlankPayment(Map<String, Object> p) {
        return blankToNull(p.get("payment_date")) == null
                && toDouble(p.get("payment_ratio")) == null
                && blankToNull(p.get("payment_condition")) == null
                && toDouble(p.get("payment_amount")) == null;
    }

    private static String blankToNull(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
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

    private static java.sql.Date toDateOrNull(Object v) {
        if (v == null) return null;
        if (v instanceof java.sql.Date d) return d;
        if (v instanceof java.util.Date d) return new java.sql.Date(d.getTime());
        if (v instanceof java.time.LocalDate ld) return java.sql.Date.valueOf(ld);
        if (v instanceof java.time.LocalDateTime ldt) return java.sql.Date.valueOf(ldt.toLocalDate());
        String s = v.toString().trim();
        if (s.isEmpty()) return null;
        // 兼容 ISO 日期时间：2026-07-19T00:00:00.000Z
        if (s.length() >= 10) s = s.substring(0, 10);
        try {
            return java.sql.Date.valueOf(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Object toDecimalOrNull(Object v) {
        if (v == null) return null;
        if (v instanceof Number) return v;
        String s = v.toString().trim();
        if (s.isEmpty()) return null;
        try {
            return new java.math.BigDecimal(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Double toDouble(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return n.doubleValue();
        String s = v.toString().trim();
        if (s.isEmpty()) return null;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @PostMapping("/review")
    @OperationLog(module = "purchase", description = "合同列表审核")
    public Result<Map<String, Object>> review(@RequestBody Map<String, Object> body) {
        Object raw = body.get("ids");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            throw new BizException(400, "请先勾选要审核的合同");
        }
        int ok = 0;
        int skipped = 0;
        for (Object o : list) {
            if (o == null || o.toString().isBlank()) continue;
            UUID id = UUID.fromString(o.toString());
            var rows = jdbc.queryForList(
                    "SELECT approval_status FROM purchase_contract WHERE id = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), id);
            if (rows.isEmpty()) continue;
            if ("approved".equals(String.valueOf(rows.get(0).get("approval_status")))) {
                skipped++;
                continue;
            }
            int updated = jdbc.update("""
                    UPDATE purchase_contract
                    SET approval_status = 'approved', updated_at = NOW()
                    WHERE id = ? AND COALESCE(approval_status, '') <> 'approved'
                    """, id);
            if (updated <= 0) {
                skipped++;
                continue;
            }
            SoftDeleteSupport.applyChannels(jdbc, "purchase_contract", id, body, "update_channel");
            // 验收单创建失败不回滚已审批状态：单独尝试，吞掉业务异常
            try {
                approvalService.ensurePurchaseAcceptance(id);
            } catch (Exception ignored) {
                // ignore
            }
            ok++;
        }
        if (ok == 0 && skipped > 0) {
            throw new BizException(400, "勾选的合同均已审批，无需重复审核");
        }
        if (ok == 0) {
            throw new BizException(400, "没有可审核的合同");
        }
        return Result.ok(Map.of("approved", ok, "skipped", skipped));
    }

    @PostMapping("/{id}/submit")
    @OperationLog(module = "purchase", description = "提交合同审批")
    public Result<Map<String, Object>> submit(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Map<String, Object> c = get(id).getData();
        String bizStatus = String.valueOf(c.get("status"));
        if ("completed".equals(bizStatus) || "terminated".equals(bizStatus)) {
            throw new BizException(400, "合同已完结或终止，不可提交审批");
        }
        approvalService.submit("purchase_contract", id, c.get("contract_code").toString(),
                "采购合同 " + c.get("contract_code"), UUID.fromString(body.get("applicantId").toString()),
                c.get("contract_amount") != null ? ((Number) c.get("contract_amount")).doubleValue() : 0);
        return get(id);
    }

    /** PUR-CONTRACT-CLOSE-01：合同完结（锁定） */
    @PostMapping("/{id}/complete")
    @Transactional
    @OperationLog(module = "purchase", description = "合同完结")
    public Result<Map<String, Object>> complete(@PathVariable UUID id,
                                                @RequestBody(required = false) Map<String, Object> body) {
        return closeContract(id, "completed", body == null ? null : blankToNull(body.get("reason")), body);
    }

    /** PUR-CONTRACT-CLOSE-01：合同终止（须原因，锁定） */
    @PostMapping("/{id}/terminate")
    @Transactional
    @OperationLog(module = "purchase", description = "合同终止")
    public Result<Map<String, Object>> terminate(@PathVariable UUID id,
                                                 @RequestBody(required = false) Map<String, Object> body) {
        String reason = body == null ? null : blankToNull(body.get("reason") != null ? body.get("reason") : body.get("close_reason"));
        if (reason == null) {
            throw new BizException(400, "终止合同须填写原因");
        }
        downstreamRefSupport.assertContractNotReferenced(id);
        return closeContract(id, "terminated", reason, body);
    }

    private Result<Map<String, Object>> closeContract(UUID id, String targetStatus, String reason,
                                                      Map<String, Object> body) {
        var rows = jdbc.queryForList(
                "SELECT status, approval_status FROM purchase_contract WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), id);
        if (rows.isEmpty()) throw new BizException(404, "合同不存在");
        String st = String.valueOf(rows.get(0).get("status"));
        if ("completed".equals(st) || "terminated".equals(st)) {
            if (targetStatus.equals(st)) return get(id);
            throw new BizException(400, "合同已完结或终止，不可再变更");
        }
        if (!"approved".equals(String.valueOf(rows.get(0).get("approval_status")))) {
            throw new BizException(400, "仅已审批合同可完结/终止");
        }
        UUID userId = currentUserUuid();
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("status = ?");
        args.add(targetStatus);
        sets.add("closed_at = NOW()");
        sets.add("close_reason = ?");
        args.add(reason);
        if (userId != null) {
            sets.add("closed_by = ?::uuid");
            args.add(userId);
            sets.add("closed_by_name = ?");
            args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "purchase_contract"), sets, args);
        args.add(id);
        jdbc.update("UPDATE purchase_contract SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, "purchase_contract", id, body, "update_channel");
        return get(id);
    }

    @PostMapping("/{contractId}/payments/{paymentId}/submit")
    @OperationLog(module = "purchase", description = "提交付款审批")
    public Result<Map<String, Object>> submitPayment(@PathVariable UUID contractId, @PathVariable UUID paymentId,
            @RequestBody Map<String, Object> body) {
        var rows = jdbc.queryForList(
                "SELECT * FROM contract_payment WHERE id = ?::uuid AND contract_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null), paymentId, contractId);
        if (rows.isEmpty()) throw new BizException(404, "payment not found");
        Map<String, Object> payment = rows.get(0);
        if (!"confirmed".equals(String.valueOf(payment.get("confirm_status")))) {
            throw new BizException(400, "请先确认付款行后再提交审批");
        }
        approvalService.submit("contract_payment", paymentId,
                payment.get("payment_no").toString(),
                "合同付款 " + payment.get("payment_no"),
                UUID.fromString(body.get("applicantId").toString()),
                payment.get("payment_amount") != null ? ((Number) payment.get("payment_amount")).doubleValue() : 0);
        jdbc.update("UPDATE contract_payment SET approval_status = 'pending', updated_at = NOW() WHERE id = ?::uuid", paymentId);
        SoftDeleteSupport.applyChannels(jdbc, "contract_payment", paymentId, body, "update_channel");
        return get(contractId);
    }

    /** PUR-PAY-CONFIRM-01：付款行确认固化（确认后不可改删） */
    @PostMapping("/{contractId}/payments/{paymentId}/confirm")
    @Transactional
    @OperationLog(module = "purchase", description = "确认合同付款行")
    public Result<Map<String, Object>> confirmPayment(@PathVariable UUID contractId, @PathVariable UUID paymentId,
            @RequestBody(required = false) Map<String, Object> body) {
        var rows = jdbc.queryForList(
                "SELECT * FROM contract_payment WHERE id = ?::uuid AND contract_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null), paymentId, contractId);
        if (rows.isEmpty()) throw new BizException(404, "付款行不存在");
        Map<String, Object> payment = rows.get(0);
        if ("confirmed".equals(String.valueOf(payment.get("confirm_status")))) {
            return get(contractId);
        }
        UUID userId = currentUserUuid();
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        sets.add("confirm_status = 'confirmed'");
        sets.add("confirmed_at = NOW()");
        if (userId != null) {
            sets.add("confirmed_by = ?::uuid");
            args.add(userId);
            sets.add("confirmed_by_name = ?");
            args.add(SoftDeleteSupport.resolveUserDisplayName(jdbc, userId));
        }
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "contract_payment"), sets, args);
        args.add(paymentId);
        jdbc.update("UPDATE contract_payment SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null), args.toArray());
        SoftDeleteSupport.applyChannels(jdbc, "contract_payment", paymentId, body, "update_channel");
        return get(contractId);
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

    private static int toPaidFlag(Object v) {
        if (v == null) return 0;
        if (v instanceof Boolean b) return b ? 1 : 0;
        if (v instanceof Number n) return n.intValue() != 0 ? 1 : 0;
        String s = String.valueOf(v).trim();
        if ("1".equals(s) || "true".equalsIgnoreCase(s) || "yes".equalsIgnoreCase(s) || "是".equals(s)) return 1;
        return 0;
    }
}
