package com.meis.saas.purchase.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.purchase.PurchasePlanItemBiddingNos;
import com.meis.saas.common.rbac.PermissionContext;
import com.meis.saas.common.rbac.PermissionInterceptor;
import com.meis.saas.common.result.Result;
import com.meis.saas.common.workflow.ApprovalInstanceService;
import com.meis.saas.common.master.SupplierResolveSupport;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.purchase.support.PurchaseBargainTemplateSupport;
import com.meis.saas.purchase.support.PurchaseBizChainService;
import com.meis.saas.purchase.support.PurchaseChainService;
import com.meis.saas.purchase.support.PurchaseComplianceSupport;
import com.meis.saas.purchase.support.PurchasePageQueries;
import com.meis.saas.purchase.support.PurchasePlanPhaseSupport;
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
@RequestMapping("/api/purchase/project")
@RequiredArgsConstructor
public class PurchaseProjectController {
    private final JdbcTemplate jdbc;
    private final ApprovalInstanceService approvalService;
    private final PurchaseBargainTemplateSupport bargainTemplateSupport;
    private final PurchaseBizChainService bizChainService;
    private final PurchasePlanPhaseSupport planPhaseSupport;
    private final SupplierResolveSupport supplierResolveSupport;
    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            "draft", Set.of("bidding"), "bidding", Set.of("awarded"), "awarded", Set.of("closed"));

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String plan_id,
            @RequestParam(required = false) String order_no,
            @RequestParam(required = false) String plan_code,
            @RequestParam(required = false) String dept_id,
            @RequestParam(required = false) String campus_id,
            @RequestParam(required = false) String device_name,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            @RequestParam(required = false) String bargain_status,
            @RequestParam(required = false) String bargain_review_result) {
        // PUR-UI-08：列表改为已审批计划明细；原项目分页仍可用 /page/legacy
        return Result.ok(PurchasePageQueries.approvedPlanItemPage(jdbc, query,
                order_no, plan_code, dept_id, campus_id, device_name,
                dateFrom, dateTo, bargain_status, bargain_review_result));
    }

    @GetMapping("/page/legacy")
    public Result<PageResult<Map<String, Object>>> pageLegacy(PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String plan_id) {
        return Result.ok(PurchasePageQueries.projectPage(jdbc, query, status, plan_id));
    }

    /** PUR-UI-09：订单审核意见 */
    @PostMapping("/approved-items/{itemId}/order-review")
    @Transactional
    @OperationLog(module = "purchase", description = "订单审核意见")
    public Result<Map<String, Object>> orderReview(@PathVariable UUID itemId, @RequestBody Map<String, Object> body) {
        Object commentObj = body.get("comment");
        if (commentObj == null || commentObj.toString().isBlank()) {
            throw new BizException(400, "请填写订单审核意见");
        }
        String comment = commentObj.toString().trim();
        var rows = jdbc.queryForList("""
                SELECT i.id, i.order_no, i.order_reviewed_at, i.order_review_comment, p.approval_status
                FROM purchase_plan_item i
                JOIN purchase_plan p ON p.id = i.plan_id
                WHERE i.id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"), itemId);
        if (rows.isEmpty()) throw new BizException(404, "明细不存在");
        if (!"approved".equals(String.valueOf(rows.get(0).get("approval_status")))) {
            throw new BizException(400, "仅已审批通过的明细可填写订单审核意见");
        }
        if (isOrderReviewed(rows.get(0))) {
            throw new BizException(400, "该订单已审核，不能重复审核");
        }
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        UUID reviewerId = null;
        String reviewerName = null;
        if (ctx != null && ctx.getUserId() != null && !ctx.getUserId().isBlank()) {
            reviewerId = UUID.fromString(ctx.getUserId());
            reviewerName = SoftDeleteSupport.resolveUserDisplayName(jdbc, reviewerId);
        }
        jdbc.update("""
                UPDATE purchase_plan_item
                SET order_review_comment = ?,
                    order_reviewed_at = NOW(),
                    order_reviewed_by = ?::uuid,
                    order_reviewed_by_name = ?,
                    updated_at = NOW()
                WHERE id = ?::uuid
                """, comment, reviewerId, reviewerName, itemId);
        var out = jdbc.queryForList("""
                SELECT id, order_no, order_review_comment, order_reviewed_at, order_reviewed_by, order_reviewed_by_name
                FROM purchase_plan_item WHERE id = ?::uuid
                """, itemId);
        return Result.ok(out.isEmpty() ? Map.of() : out.get(0));
    }

    /** PUR-BARGAIN-TPL-01：议价详情（会议字段 + 供应商补录） */
    @GetMapping("/approved-items/{itemId}/bargain")
    public Result<Map<String, Object>> getBargain(@PathVariable UUID itemId) {
        return Result.ok(bargainTemplateSupport.loadBargainBundle(itemId));
    }

    /** PUR-UI-10 / PUR-BARGAIN-TPL-01：询价议价会议记录 + 供应商补录 */
    @PostMapping("/approved-items/{itemId}/bargain")
    @Transactional
    @OperationLog(module = "purchase", description = "保存议价会议记录")
    public Result<Map<String, Object>> saveBargain(@PathVariable UUID itemId, @RequestBody Map<String, Object> body) {
        var rows = jdbc.queryForList("""
                SELECT i.id, i.plan_id, i.order_no, i.order_reviewed_at, i.order_review_comment,
                       p.approval_status, p.plan_code
                FROM purchase_plan_item i
                JOIN purchase_plan p ON p.id = i.plan_id
                WHERE i.id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"), itemId);
        if (rows.isEmpty()) throw new BizException(404, "明细不存在");
        if (!"approved".equals(String.valueOf(rows.get(0).get("approval_status")))) {
            throw new BizException(400, "仅已审批通过的明细可填写议价记录");
        }
        if (!isOrderReviewed(rows.get(0))) {
            throw new BizException(400, "请先完成订单审核后再议价");
        }
        assertBargainUnlocked(itemId);
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        UUID actorId = null;
        String actorName = null;
        if (ctx != null && ctx.getUserId() != null && !ctx.getUserId().isBlank()) {
            actorId = UUID.fromString(ctx.getUserId());
            actorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, actorId);
        }
        jdbc.update("""
                UPDATE purchase_plan_item
                SET bargain_meeting_location = ?,
                    bargain_meeting_time = ?::date,
                    bargain_participant_depts = ?,
                    bargain_dept_opinion = ?,
                    bargain_meeting_content = ?,
                    bargain_meeting_conclusion = ?,
                    bargain_at = NOW(),
                    bargain_by = ?::uuid,
                    bargain_by_name = ?,
                    updated_at = NOW()
                WHERE id = ?::uuid
                """,
                blankToNull(body.get("bargain_meeting_location")),
                blankToNull(body.get("bargain_meeting_time")),
                blankToNull(body.get("bargain_participant_depts")),
                blankToNull(body.get("bargain_dept_opinion")),
                blankToNull(body.get("bargain_meeting_content")),
                blankToNull(body.get("bargain_meeting_conclusion")),
                actorId, actorName, itemId);
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("plan_id", rows.get(0).get("plan_id"));
        meta.put("plan_code", rows.get(0).get("plan_code"));
        meta.put("order_no", rows.get(0).get("order_no"));
        bargainTemplateSupport.replaceSuppliers(
                itemId, meta, body.get("suppliers"), PurchaseBargainTemplateSupport.channelOf(body));
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan_item", itemId, body, "update_channel");
        // PUR-APPLY-STATUS-FIELDS-01：议价落库 → 申请头 purchase_phase=bargaining
        if (rows.get(0).get("plan_id") != null) {
            planPhaseSupport.advance(UUID.fromString(rows.get(0).get("plan_id").toString()), "bargaining");
        }
        return Result.ok(bargainTemplateSupport.loadBargainBundle(itemId));
    }

    /** PUR-BARGAIN-TPL-01：议价 Word 套打导出 */
    @GetMapping("/approved-items/{itemId}/export-bargain-word")
    @OperationLog(module = "purchase", description = "导出议价 Word")
    public ResponseEntity<byte[]> exportBargainWord(@PathVariable UUID itemId) {
        Map<String, Object> row = bargainTemplateSupport.loadBargainBundle(itemId);
        byte[] bytes = bargainTemplateSupport.exportWord(itemId);
        String filename = "议价会议记录_"
                + Objects.toString(row.get("order_no"), Objects.toString(row.get("plan_code"), itemId.toString()))
                + ".docx";
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(bytes);
    }

    /** PUR-UI-12：议价审核 */
    @PostMapping("/approved-items/{itemId}/bargain-review")
    @Transactional
    @OperationLog(module = "purchase", description = "议价审核")
    public Result<Map<String, Object>> bargainReview(@PathVariable UUID itemId, @RequestBody Map<String, Object> body) {
        var rows = jdbc.queryForList("""
                SELECT i.id, i.order_reviewed_at, i.order_review_comment, i.bargain_at, i.bargain_meeting_content,
                       i.bargain_dept_opinion, i.bargain_meeting_conclusion, i.bargain_record_url, p.approval_status
                FROM purchase_plan_item i
                JOIN purchase_plan p ON p.id = i.plan_id
                WHERE i.id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"), itemId);
        if (rows.isEmpty()) throw new BizException(404, "明细不存在");
        Map<String, Object> row = rows.get(0);
        if (!"approved".equals(String.valueOf(row.get("approval_status")))) {
            throw new BizException(400, "仅已审批通过的明细可议价审核");
        }
        if (!isOrderReviewed(row)) {
            throw new BizException(400, "请先完成订单审核后再议价审核");
        }
        if (!isBargained(row)) {
            throw new BizException(400, "请先完成议价会议记录后再议价审核");
        }
        if (row.get("bargain_record_url") == null || row.get("bargain_record_url").toString().isBlank()) {
            throw new BizException(400, "请先上传议价记录附件后再议价审核");
        }
        assertBargainUnlocked(itemId);
        String result = blankToNull(body.get("result"));
        if (result == null || (!"passed".equals(result) && !"rejected".equals(result))) {
            throw new BizException(400, "请选择议价通过或议价未通过");
        }
        String comment = blankToNull(body.get("comment"));
        if (comment == null) {
            throw new BizException(400, "请填写议价建议");
        }
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        UUID actorId = null;
        String actorName = null;
        if (ctx != null && ctx.getUserId() != null && !ctx.getUserId().isBlank()) {
            actorId = UUID.fromString(ctx.getUserId());
            actorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, actorId);
        }
        jdbc.update("""
                UPDATE purchase_plan_item
                SET bargain_review_result = ?,
                    bargain_review_comment = ?,
                    bargain_reviewed_at = NOW(),
                    bargain_reviewed_by = ?::uuid,
                    bargain_reviewed_by_name = ?,
                    updated_at = NOW()
                WHERE id = ?::uuid
                """, result, comment, actorId, actorName, itemId);
        if ("passed".equals(result)) {
            PurchasePlanItemBiddingNos.assignIfAbsent(jdbc, itemId);
        }
        var out = jdbc.queryForList("""
                SELECT id, order_no, bidding_no, bargain_review_result, bargain_review_comment,
                       bargain_reviewed_at, bargain_reviewed_by, bargain_reviewed_by_name,
                       bargain_lock_status
                FROM purchase_plan_item WHERE id = ?::uuid
                """, itemId);
        return Result.ok(out.isEmpty() ? Map.of() : out.get(0));
    }

    /**
     * ORTHO 批次2：议价办结（落实 bargain_lock_status=locked）。
     * 须议价审核通过；办结后禁改会议/审核/附件。
     */
    @PostMapping("/approved-items/{itemId}/bargain-lock")
    @Transactional
    @OperationLog(module = "purchase", description = "议价办结")
    public Result<Map<String, Object>> bargainLock(@PathVariable UUID itemId,
                                                   @RequestBody(required = false) Map<String, Object> body) {
        var rows = jdbc.queryForList("""
                SELECT i.id, i.bargain_review_result, i.bargain_lock_status, i.plan_id
                FROM purchase_plan_item i
                JOIN purchase_plan p ON p.id = i.plan_id
                WHERE i.id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"), itemId);
        if (rows.isEmpty()) throw new BizException(404, "明细不存在");
        Map<String, Object> row = rows.get(0);
        if ("locked".equals(String.valueOf(row.get("bargain_lock_status")))) {
            throw new BizException(400, "议价已办结");
        }
        if (!"passed".equals(String.valueOf(row.get("bargain_review_result")))) {
            throw new BizException(400, "仅议价审核通过的明细可办结");
        }
        PermissionContext ctx = PermissionInterceptor.CTX.get();
        UUID actorId = null;
        String actorName = null;
        if (ctx != null && ctx.getUserId() != null && !ctx.getUserId().isBlank()) {
            actorId = UUID.fromString(ctx.getUserId());
            actorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, actorId);
        }
        jdbc.update("""
                UPDATE purchase_plan_item SET
                  bargain_lock_status = 'locked',
                  bargain_locked_at = NOW(),
                  bargain_locked_by = ?::uuid,
                  bargain_locked_by_name = ?,
                  updated_at = NOW()
                WHERE id = ?::uuid
                """, actorId, actorName, itemId);
        SoftDeleteSupport.applyChannels(jdbc, "purchase_plan_item", itemId,
                body != null ? body : Map.of(), "update_channel");
        if (row.get("plan_id") != null) {
            planPhaseSupport.advance(UUID.fromString(row.get("plan_id").toString()), "bargaining");
        }
        return Result.ok(bargainTemplateSupport.loadBargainBundle(itemId));
    }

    private void assertBargainUnlocked(UUID itemId) {
        var rows = jdbc.queryForList(
                "SELECT bargain_lock_status FROM purchase_plan_item WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null),
                itemId);
        if (!rows.isEmpty() && "locked".equals(String.valueOf(rows.get(0).get("bargain_lock_status")))) {
            throw new BizException(400, "议价已办结，不可修改");
        }
    }

    /** PUR-UI-11：议价记录附件 */
    @PatchMapping("/approved-items/{itemId}/attachment")
    @Transactional
    @OperationLog(module = "purchase", description = "更新议价记录附件")
    public Result<Map<String, Object>> updateAttachment(@PathVariable UUID itemId, @RequestBody Map<String, Object> body) {
        Object fieldObj = body.get("field");
        if (fieldObj == null || fieldObj.toString().isBlank()) {
            throw new BizException(400, "缺少附件字段");
        }
        String field = fieldObj.toString();
        if (!Set.of("bargain_record_url").contains(field)) {
            throw new BizException(400, "不支持的附件字段");
        }
        var rows = jdbc.queryForList("""
                SELECT i.id, i.order_reviewed_at, i.order_review_comment, p.approval_status
                FROM purchase_plan_item i
                JOIN purchase_plan p ON p.id = i.plan_id
                WHERE i.id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"), itemId);
        if (rows.isEmpty()) throw new BizException(404, "明细不存在");
        if (!"approved".equals(String.valueOf(rows.get(0).get("approval_status")))) {
            throw new BizException(400, "仅已审批通过的明细可上传议价记录");
        }
        if (!isOrderReviewed(rows.get(0))) {
            throw new BizException(400, "请先完成订单审核后再上传议价记录");
        }
        assertBargainUnlocked(itemId);
        Object url = body.get("url");
        String urlVal = url == null || url.toString().isBlank() ? null : url.toString().trim();
        jdbc.update("UPDATE purchase_plan_item SET " + field + " = ?, updated_at = NOW() WHERE id = ?::uuid",
                urlVal, itemId);
        var out = jdbc.queryForList("""
                SELECT id, order_no, bargain_record_url
                FROM purchase_plan_item WHERE id = ?::uuid
                """, itemId);
        return Result.ok(out.isEmpty() ? Map.of() : out.get(0));
    }

    private static boolean isOrderReviewed(Map<String, Object> row) {
        if (row.get("order_reviewed_at") != null) return true;
        Object c = row.get("order_review_comment");
        return c != null && !c.toString().isBlank();
    }

    private static boolean isBargained(Map<String, Object> row) {
        if (row.get("bargain_at") != null) return true;
        Object content = row.get("bargain_meeting_content");
        Object opinion = row.get("bargain_dept_opinion");
        Object conclusion = row.get("bargain_meeting_conclusion");
        return (content != null && !content.toString().isBlank())
                || (opinion != null && !opinion.toString().isBlank())
                || (conclusion != null && !conclusion.toString().isBlank());
    }

    private static String blankToNull(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_project WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        return Result.ok(rows.get(0));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "purchase", description = "保存采购项目")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        validatePlanApproved(body.get("plan_id"));
        PurchaseValidators.validateProjectAmount(jdbc, body.get("plan_id"), body.get("total_amount"));
        UUID id = body.containsKey("id") ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        boolean exists = !jdbc.queryForList(
                "SELECT 1 FROM purchase_project WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null), id).isEmpty();
        String chainNo = PurchaseChainService.resolvePlanChainNo(jdbc, body.get("plan_id"));
        SupplierResolveSupport.Resolved supplier = supplierResolveSupport.resolveOrCreate(
                body.get("supplier_id"), body.get("supplier_name"), null, null, OpsClientChannel.of(body));
        Object supplierId = supplier == null ? null : supplier.id();
        if (exists) {
            PurchaseValidators.checkVersion(jdbc, "purchase_project", id, body.get("version"));
            jdbc.update("""
                UPDATE purchase_project SET project_name=?, plan_id=?::uuid, purchase_method=?, supplier_id=?::uuid,
                total_amount=?, budget_amount=?, bid_open_date=?, award_date=?, bid_sections=?, bid_evaluation=?,
                argument_report_url=?, bid_agency=?, notice_date=?, control_price=?,
                announcement_media=?, bid_deadline=?, open_time=?,
                abnormal_low_price_flag=?, abnormal_low_price_note=?,
                status=?,
                business_chain_no=COALESCE(NULLIF(TRIM(business_chain_no), ''), ?),
                version=COALESCE(version,1)+1, updated_at=NOW()
                WHERE id=?::uuid
                """,
                    body.get("project_name"), body.get("plan_id"), body.get("purchase_method"), supplierId,
                    body.get("total_amount"), body.get("budget_amount"), body.get("bid_open_date"), body.get("award_date"),
                    body.get("bid_sections"), body.get("bid_evaluation"), body.get("argument_report_url"),
                    body.get("bid_agency"), body.get("notice_date"), body.get("control_price"),
                    body.get("announcement_media"), body.get("bid_deadline"), body.get("open_time"),
                    body.getOrDefault("abnormal_low_price_flag", false), body.get("abnormal_low_price_note"),
                    body.getOrDefault("status", "draft"), chainNo, id);
        } else {
            jdbc.update("""
                INSERT INTO purchase_project (id, project_code, project_name, plan_id, purchase_method, supplier_id,
                total_amount, budget_amount, argument_report_url, bid_agency, notice_date, control_price,
                announcement_media, bid_deadline, open_time, abnormal_low_price_flag, abnormal_low_price_note,
                status, approval_status, business_chain_no)
                VALUES (?::uuid,?,?,?::uuid,?,?::uuid,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    id, body.getOrDefault("project_code", "PJ" + System.currentTimeMillis()),
                    body.get("project_name"), body.get("plan_id"), body.get("purchase_method"),
                    supplierId, body.get("total_amount"), body.get("budget_amount"),
                    body.get("argument_report_url"), body.get("bid_agency"), body.get("notice_date"),
                    body.get("control_price"),
                    body.get("announcement_media"), body.get("bid_deadline"), body.get("open_time"),
                    body.getOrDefault("abnormal_low_price_flag", false), body.get("abnormal_low_price_note"),
                    "draft", "draft", chainNo);
        }
        SoftDeleteSupport.applyChannels(jdbc, "purchase_project", id, body,
                exists ? "update_channel" : "create_channel");
        // TRACE-LINK：保存项目时确保链行存在（单计划项目；非 BID-PACK 多申请组包）
        if (body.get("plan_id") != null && !body.get("plan_id").toString().isBlank()) {
            UUID planId = UUID.fromString(body.get("plan_id").toString());
            bizChainService.ensureFromPlan(planId, OpsClientChannel.of(body));
            // PUR-APPLY-STATUS-FIELDS-01：下游组包/计划表 → 申请头 purchase_phase
            String st = String.valueOf(body.getOrDefault("status", exists ? "" : "draft"));
            if ("bidding".equals(st)) planPhaseSupport.advance(planId, "bidding");
            else if ("awarded".equals(st)) planPhaseSupport.advance(planId, "awarded");
            else if ("closed".equals(st)) planPhaseSupport.advance(planId, "closed");
            else planPhaseSupport.advance(planId, "packaged");
        }
        return get(id).withWarnings(
                PurchaseComplianceSupport.centralizedWarningsForProject(jdbc, id, body.get("purchase_method")));
    }

    @PostMapping("/{id}/submit")
    @OperationLog(module = "purchase", description = "提交采购项目审批")
    public Result<Map<String, Object>> submit(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Map<String, Object> project = get(id).getData();
        approvalService.submit("purchase_project", id,
                project.get("project_code").toString(),
                "采购项目 " + project.get("project_code"),
                UUID.fromString(body.get("applicantId").toString()),
                project.get("total_amount") != null ? ((Number) project.get("total_amount")).doubleValue() : 0);
        return get(id);
    }

    @PostMapping("/{id}/transition")
    @OperationLog(module = "purchase", description = "采购项目状态流转")
    public Result<Map<String, Object>> transition(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        var rows = jdbc.queryForList(
                "SELECT status, approval_status, plan_id FROM purchase_project WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        String cur = rows.get(0).get("status").toString();
        String target = body.get("status");
        if (!TRANSITIONS.getOrDefault(cur, Set.of()).contains(target)) {
            throw new BizException(400, "不允许从「" + cur + "」流转到「" + target + "」");
        }
        if ("bidding".equals(target) && !"approved".equals(String.valueOf(rows.get(0).get("approval_status")))) {
            throw new BizException(400, "请先完成项目审批再启动招标");
        }
        List<String> licenseWarnings = List.of();
        if ("bidding".equals(target) && rows.get(0).get("plan_id") != null) {
            licenseWarnings = PurchaseComplianceSupport.applyLicenseBiddingGateForPlan(
                    jdbc, UUID.fromString(rows.get(0).get("plan_id").toString()));
        }
        jdbc.update("UPDATE purchase_project SET status = ?, updated_at = NOW() WHERE id = ?::uuid", target, id);
        // PUR-APPLY-STATUS-FIELDS-01：项目流转推进申请头 purchase_phase
        Object planIdObj = rows.get(0).get("plan_id");
        if (planIdObj != null && !planIdObj.toString().isBlank()) {
            UUID planId = UUID.fromString(planIdObj.toString());
            if ("bidding".equals(target)) planPhaseSupport.advance(planId, "bidding");
            else if ("awarded".equals(target)) planPhaseSupport.advance(planId, "awarded");
            else if ("closed".equals(target)) planPhaseSupport.advance(planId, "closed");
            else if ("packaged".equals(target)) planPhaseSupport.advance(planId, "packaged");
        }
        return get(id).withWarnings(licenseWarnings);
    }

    @PostMapping("/{id}/create-contract")
    @Transactional
    @OperationLog(module = "purchase", description = "定标项目生成合同草稿")
    public Result<Map<String, Object>> createContract(@PathVariable UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_project WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        Map<String, Object> project = rows.get(0);
        if (!"awarded".equals(String.valueOf(project.get("status")))) {
            throw new BizException(400, "仅已定标项目可生成合同");
        }
        var existing = jdbc.queryForList(
                "SELECT id FROM purchase_contract WHERE project_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null) + " LIMIT 1", id);
        if (!existing.isEmpty()) throw new BizException(400, "该项目已有关联合同");
        UUID contractId = UUID.randomUUID();
        String code = "CT" + System.currentTimeMillis();
        Object chainNo = blankToNull(project.get("business_chain_no"));
        Object planIdObj = project.get("plan_id");
        if (chainNo == null && planIdObj != null) {
            chainNo = PurchaseChainService.resolvePlanChainNo(jdbc, planIdObj);
        }
        if (planIdObj != null && !planIdObj.toString().isBlank()) {
            Map<String, Object> chain = bizChainService.ensureFromPlan(
                    UUID.fromString(planIdObj.toString()), "web");
            if (chainNo == null) chainNo = blankToNull(chain.get("chain_no"));
        }
        // ORTHO：新建合同默认落实 draft；acceptance_status 列仅兼容默认 pending，业务验收写验收单
        jdbc.update("""
            INSERT INTO purchase_contract (id, contract_code, contract_name, project_id, supplier_id,
            contract_amount, approval_status, status, acceptance_status, contract_effect_status, business_chain_no)
            VALUES (?::uuid,?,?,?::uuid,?::uuid,?,?,?,'pending','draft',?)
            """,
                contractId, code, project.get("project_name") + " 采购合同",
                id, project.get("supplier_id"), project.get("total_amount"), "draft", "active", chainNo);
        SoftDeleteSupport.applyChannels(jdbc, "purchase_contract", contractId, Map.of("client", "web"), "create_channel");
        if (planIdObj != null && !planIdObj.toString().isBlank()) {
            planPhaseSupport.advance(UUID.fromString(planIdObj.toString()), "contracted");
        }
        return Result.ok(Map.of("id", contractId, "contract_code", code));
    }

    private void validatePlanApproved(Object planId) {
        if (planId == null) return;
        var plan = jdbc.queryForList(
                "SELECT approval_status FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), planId);
        if (plan.isEmpty()) throw new BizException(400, "关联采购计划不存在");
        if (!"approved".equals(String.valueOf(plan.get(0).get("approval_status")))) {
            throw new BizException(400, "仅审批通过的采购计划可创建项目");
        }
    }
}
