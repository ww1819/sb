package com.meis.saas.purchase.support;

import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class PurchasePageQueries {
    private PurchasePageQueries() {}

    public static PageResult<Map<String, Object>> planPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, Integer planYear, String planType) {
        return planPage(jdbc, q, approvalStatus, null, planYear, planType, null, null);
    }

    public static PageResult<Map<String, Object>> planPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, Integer planYear, String planType, String deptId) {
        return planPage(jdbc, q, approvalStatus, null, planYear, planType, deptId, null);
    }

    public static PageResult<Map<String, Object>> planPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, String applyConfirmStatus, Integer planYear, String planType, String deptId) {
        return planPage(jdbc, q, approvalStatus, applyConfirmStatus, planYear, planType, deptId, null);
    }

    public static PageResult<Map<String, Object>> planPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, String applyConfirmStatus, Integer planYear, String planType, String deptId,
            String voidStatus) {
        return planPage(jdbc, q, approvalStatus, applyConfirmStatus, planYear, planType, deptId, voidStatus,
                null, null, null, null);
    }

    public static PageResult<Map<String, Object>> planPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, String applyConfirmStatus, Integer planYear, String planType, String deptId,
            String voidStatus, String planCode, String campusId, String fillDateFrom, String fillDateTo) {
        return planPage(jdbc, q, approvalStatus, applyConfirmStatus, null, planYear, planType, deptId, voidStatus,
                planCode, campusId, fillDateFrom, fillDateTo);
    }

    public static PageResult<Map<String, Object>> planPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, String applyConfirmStatus, String acceptStatus, Integer planYear, String planType,
            String deptId, String voidStatus, String planCode, String campusId, String fillDateFrom, String fillDateTo) {
        return planPage(jdbc, q, approvalStatus, applyConfirmStatus, acceptStatus, planYear, planType,
                deptId, voidStatus, null, null, null, planCode, campusId, fillDateFrom, fillDateTo);
    }

    public static PageResult<Map<String, Object>> planPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, String applyConfirmStatus, String acceptStatus, Integer planYear, String planType,
            String deptId, String voidStatus, String suspendStatus, String planCode, String campusId,
            String fillDateFrom, String fillDateTo) {
        return planPage(jdbc, q, approvalStatus, applyConfirmStatus, acceptStatus, planYear, planType,
                deptId, voidStatus, suspendStatus, null, null, planCode, campusId, fillDateFrom, fillDateTo);
    }

    public static PageResult<Map<String, Object>> planPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, String applyConfirmStatus, String acceptStatus, Integer planYear, String planType,
            String deptId, String voidStatus, String suspendStatus, String submitStatus, String purchasePhase,
            String planCode, String campusId, String fillDateFrom, String fillDateTo) {
        StringBuilder where = new StringBuilder(" WHERE p.is_active IS NOT FALSE ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"));
        List<Object> args = new ArrayList<>();
        appendKeyword(where, args, q.getKeyword(), "p.plan_code", "d.dept_name", "u.real_name");
        if (planCode != null && !planCode.isBlank()) {
            where.append(" AND p.plan_code ILIKE ? ");
            args.add("%" + planCode.trim() + "%");
        }
        FilterCsvSupport.appendStrIn(where, args, "p.approval_status", approvalStatus);
        FilterCsvSupport.appendStrIn(where, args, "p.apply_confirm_status", applyConfirmStatus);
        FilterCsvSupport.appendStrIn(where, args, "p.accept_status", acceptStatus);
        FilterCsvSupport.appendStrIn(where, args, "p.void_status", voidStatus);
        FilterCsvSupport.appendStrIn(where, args, "p.suspend_status", suspendStatus);
        FilterCsvSupport.appendStrIn(where, args, "p.submit_status", submitStatus);
        FilterCsvSupport.appendStrIn(where, args, "p.purchase_phase", purchasePhase);
        if (planYear != null) {
            where.append(" AND p.plan_year = ? ");
            args.add(planYear);
        }
        FilterCsvSupport.appendStrIn(where, args, "p.plan_type", planType);
        FilterCsvSupport.appendUuidIn(where, args, "p.dept_id", deptId);
        FilterCsvSupport.appendUuidIn(where, args, "p.campus_id", campusId);
        if (fillDateFrom != null && !fillDateFrom.isBlank()) {
            where.append(" AND COALESCE(p.fill_date, p.created_at::date) >= ?::date ");
            args.add(fillDateFrom.trim());
        }
        if (fillDateTo != null && !fillDateTo.isBlank()) {
            where.append(" AND COALESCE(p.fill_date, p.created_at::date) <= ?::date ");
            args.add(fillDateTo.trim());
        }
        PurchaseDataScope.applyPlanFilter(where, args, jdbc);
        String from = """
            FROM purchase_plan p
            LEFT JOIN campus c ON c.id = p.campus_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "campus", "c") + """
            LEFT JOIN department d ON d.id = p.dept_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "department", "d") + """
            LEFT JOIN sys_user u ON u.id = p.applicant_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", "u") + """
            LEFT JOIN sys_user au ON au.id = p.approved_by
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", "au");
        PageResult<Map<String, Object>> result = page(jdbc, from, where, args, q, "p.created_at DESC NULLS LAST",
                "p.*, c.campus_name, d.dept_name, "
                        + "COALESCE(NULLIF(TRIM(p.applicant_name), ''), u.real_name) AS applicant_name, "
                        + "COALESCE(NULLIF(TRIM(p.approved_by_name), ''), au.real_name) AS approved_by_name");
        for (Map<String, Object> row : result.getRecords()) {
            fillDateFallback(row);
            enrichFlowStageLabel(row);
        }
        enrichManualAuditFlags(jdbc, result.getRecords());
        com.meis.saas.common.persistence.ListAuditSupport.enrichAll(result.getRecords());
        return result;
    }

    /** PUR-APPLY-STATUS-FIELDS-01：待提交→待受理→待审核 主进度文案（列表一眼可读） */
    public static void enrichFlowStageLabel(Map<String, Object> row) {
        String submit = String.valueOf(row.getOrDefault("submit_status", "draft"));
        String accept = String.valueOf(row.getOrDefault("accept_status", "none"));
        String approval = String.valueOf(row.getOrDefault("approval_status", "draft"));
        String suspend = String.valueOf(row.getOrDefault("suspend_status", "none"));
        String voidSt = String.valueOf(row.getOrDefault("void_status", "normal"));
        String label;
        if ("voided".equals(voidSt)) label = "已作废";
        else if ("suspended".equals(suspend)) label = "已挂起";
        else if ("rejected".equals(approval)) label = "已驳回";
        else if ("approved".equals(approval)) label = "已通过";
        else if ("withdrawn".equals(submit)) label = "已撤回";
        else if (!"submitted".equals(submit)) label = "待提交";
        else if (!"accepted".equals(accept)) label = "待受理";
        else if ("in_review".equals(approval)) label = "会签中";
        else label = "待审核";
        row.put("flow_stage_label", label);
    }

    /** PLT-APPLY-UI-07：批量填充手工审核进程计数，供确认/撤回显隐（禁止行级 N+1） */
    public static void enrichManualAuditFlags(JdbcTemplate jdbc, List<Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty()) return;
        List<String> ids = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Object id = row.get("id");
            if (id != null) ids.add(id.toString());
            row.put("audit_process_count", 0);
            row.put("audit_confirmed_count", 0);
            row.put("audit_complete", false);
        }
        if (ids.isEmpty()) return;
        StringBuilder in = new StringBuilder();
        List<Object> args = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) in.append(',');
            in.append("?::uuid");
            args.add(ids.get(i));
        }
        String soft = SoftDeleteSupport.notDeletedClause(jdbc, "biz_manual_audit_process", "m");
        List<Map<String, Object>> counts = jdbc.queryForList("""
                SELECT m.entity_id::text AS entity_id,
                       COUNT(*)::int AS process_count,
                       COUNT(*) FILTER (WHERE m.confirm_status = 'confirmed')::int AS confirmed_count
                FROM biz_manual_audit_process m
                WHERE m.entity_type = 'purchase_plan' AND m.entity_id IN (""" + in + ")"
                + soft + """
                 GROUP BY m.entity_id
                """, args.toArray());
        java.util.Map<String, Map<String, Object>> byId = new java.util.HashMap<>();
        for (Map<String, Object> c : counts) {
            byId.put(String.valueOf(c.get("entity_id")), c);
        }
        for (Map<String, Object> row : rows) {
            Map<String, Object> c = byId.get(String.valueOf(row.get("id")));
            if (c == null) continue;
            int process = c.get("process_count") instanceof Number n ? n.intValue() : 0;
            int confirmed = c.get("confirmed_count") instanceof Number n ? n.intValue() : 0;
            row.put("audit_process_count", process);
            row.put("audit_confirmed_count", confirmed);
            row.put("audit_complete", process > 0 && process == confirmed);
        }
    }

    /** 申报日期为空时回退创建日期，避免列表空白 */
    static void fillDateFallback(Map<String, Object> row) {
        if (row.get("fill_date") != null) return;
        Object created = row.get("created_at");
        if (created == null) return;
        if (created instanceof java.sql.Timestamp ts) {
            row.put("fill_date", ts.toLocalDateTime().toLocalDate());
        } else if (created instanceof java.time.OffsetDateTime odt) {
            row.put("fill_date", odt.toLocalDate());
        } else if (created instanceof java.time.LocalDateTime ldt) {
            row.put("fill_date", ldt.toLocalDate());
        } else if (created instanceof java.time.Instant instant) {
            row.put("fill_date", java.time.LocalDate.ofInstant(instant, java.time.ZoneId.systemDefault()));
        }
    }

    public static PageResult<Map<String, Object>> projectPage(JdbcTemplate jdbc, PageQuery q,
            String status, String planId) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj"));
        List<Object> args = new ArrayList<>();
        appendKeyword(where, args, q.getKeyword(), "pj.project_code", "pj.project_name", "pl.plan_code", "s.supplier_name");
        FilterCsvSupport.appendStrIn(where, args, "pj.status", status);
        if (planId != null && !planId.isBlank()) {
            where.append(" AND pj.plan_id = ?::uuid ");
            args.add(planId);
        }
        PurchaseDataScope.applyProjectFilter(where, args, jdbc);
        String from = """
            FROM purchase_project pj
            LEFT JOIN purchase_plan pl ON pl.id = pj.plan_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "pl") + """
            LEFT JOIN supplier s ON s.id = pj.supplier_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "supplier", "s");
        return page(jdbc, from, where, args, q, "pj.created_at DESC NULLS LAST",
                "pj.*, pl.plan_code, s.supplier_name");
    }

    /**
     * 设备采购计划表：仅展示审批已通过计划的明细行（PUR-UI-08）。
     */
    public static PageResult<Map<String, Object>> approvedPlanItemPage(JdbcTemplate jdbc, PageQuery q) {
        return approvedPlanItemPage(jdbc, q, null, null, null, null, null, null, null, null, null);
    }

    /** PUR-UI-33：单号/科室/院区/日期/议价筛选 */
    public static PageResult<Map<String, Object>> approvedPlanItemPage(
            JdbcTemplate jdbc, PageQuery q,
            String orderNo, String planCode, String deptId, String campusId, String deviceName,
            String dateFrom, String dateTo, String bargainStatus, String bargainReviewResult) {
        // PUR-PERF-01：列表禁止调 allocateMissingApproved（写热路径）；缺号由审批通过 allocateForPlan 写入
        StringBuilder where = new StringBuilder(" WHERE p.approval_status = 'approved' ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"));
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i"));
        List<Object> args = new ArrayList<>();
        appendKeyword(where, args, q.getKeyword(),
                "i.order_no", "p.plan_code", "d.dept_name", "i.device_name", "i.specification", "i.brand_intent");
        if (orderNo != null && !orderNo.isBlank()) {
            where.append(" AND i.order_no ILIKE ? ");
            args.add("%" + orderNo.trim() + "%");
        }
        if (planCode != null && !planCode.isBlank()) {
            where.append(" AND p.plan_code ILIKE ? ");
            args.add("%" + planCode.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "p.dept_id", deptId);
        FilterCsvSupport.appendUuidIn(where, args, "p.campus_id", campusId);
        if (deviceName != null && !deviceName.isBlank()) {
            where.append(" AND i.device_name ILIKE ? ");
            args.add("%" + deviceName.trim() + "%");
        }
        if (dateFrom != null && !dateFrom.isBlank()) {
            where.append(" AND COALESCE(p.fill_date, p.created_at::date) >= ?::date ");
            args.add(dateFrom.trim());
        }
        if (dateTo != null && !dateTo.isBlank()) {
            where.append(" AND COALESCE(p.fill_date, p.created_at::date) <= ?::date ");
            args.add(dateTo.trim());
        }
        if (bargainStatus != null && !bargainStatus.isBlank()) {
            String bargainedExpr = """
                    (i.bargain_at IS NOT NULL
                      OR NULLIF(TRIM(COALESCE(i.bargain_meeting_content, '')), '') IS NOT NULL
                      OR NULLIF(TRIM(COALESCE(i.bargain_dept_opinion, '')), '') IS NOT NULL
                      OR NULLIF(TRIM(COALESCE(i.bargain_meeting_conclusion, '')), '') IS NOT NULL)
                    """;
            if ("bargained".equalsIgnoreCase(bargainStatus.trim())) {
                where.append(" AND ").append(bargainedExpr).append(' ');
            } else if ("unbargained".equalsIgnoreCase(bargainStatus.trim())) {
                where.append(" AND NOT ").append(bargainedExpr).append(' ');
            }
        }
        if (bargainReviewResult != null && !bargainReviewResult.isBlank()) {
            String br = bargainReviewResult.trim();
            if ("unreviewed".equalsIgnoreCase(br) || "pending".equalsIgnoreCase(br)) {
                where.append(" AND (i.bargain_review_result IS NULL OR TRIM(i.bargain_review_result) = '') ");
            } else {
                FilterCsvSupport.appendStrIn(where, args, "i.bargain_review_result", br);
            }
        }
        PurchaseDataScope.applyPlanFilter(where, args, jdbc);
        String from = """
            FROM purchase_plan_item i
            JOIN purchase_plan p ON p.id = i.plan_id
            LEFT JOIN campus c ON c.id = p.campus_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "campus", "c") + """
            LEFT JOIN department d ON d.id = p.dept_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "department", "d") + """
            LEFT JOIN LATERAL (
                SELECT DISTINCT ON (i0.business_id)
                       i0.id, i0.created_at
                FROM sys_approval_instance i0
                WHERE i0.business_type = 'purchase_plan'
                  AND i0.business_id = p.id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_approval_instance", "i0") + """
                ORDER BY i0.business_id, i0.created_at DESC NULLS LAST
            ) inst ON TRUE
            LEFT JOIN LATERAL (
                SELECT r.comment
                FROM sys_approval_record r
                WHERE r.instance_id = inst.id
                ORDER BY r.acted_at DESC NULLS LAST
                LIMIT 1
            ) last_rec ON TRUE
            """;
        PageResult<Map<String, Object>> result = page(jdbc, from, where, args, q,
                "p.approved_at DESC NULLS LAST, p.created_at DESC NULLS LAST, i.created_at ASC NULLS LAST",
                """
                i.id, i.plan_id, i.device_name, i.specification, i.estimated_price, i.quantity, i.unit, i.total_price,
                i.fund_source, i.justification AS purchase_purpose, i.brand_intent,
                i.order_no, i.order_review_comment, i.order_reviewed_at, i.order_reviewed_by_name,
                i.bargain_meeting_location, i.bargain_meeting_time, i.bargain_participant_depts,
                i.bargain_dept_opinion, i.bargain_meeting_content, i.bargain_meeting_conclusion,
                i.bargain_record_url, i.bargain_review_result, i.bargain_review_comment,
                i.bargain_reviewed_at, i.bargain_reviewed_by_name,
                i.bargain_lock_status, i.bargain_locked_at, i.bargain_locked_by_name,
                i.bargain_at, i.bargain_by_name, i.create_channel,
                p.plan_code, p.plan_year, p.fill_date, p.created_at, p.remark AS plan_remark,
                p.campus_id, c.campus_name, d.dept_name,
                inst.created_at AS submitted_at,
                last_rec.comment AS approval_comment
                """);
        for (Map<String, Object> row : result.getRecords()) {
            fillDateFallback(row);
            if (row.get("total_price") == null) {
                Object qty = row.get("quantity");
                Object price = row.get("estimated_price");
                if (qty instanceof Number qn && price instanceof Number pn) {
                    row.put("total_price", qn.doubleValue() * pn.doubleValue());
                }
            }
        }
        return result;
    }

    /**
     * 招标管理：仅议价审核通过（passed）的已审批计划明细（PUR-UI-14/20/21/22）。
     *
     * @param biddingReviewResult 可选；传入 {@code passed} 时仅返回招标审核通过明细（引用招标计划）
     */
    public static PageResult<Map<String, Object>> bargainPassedPlanItemPage(JdbcTemplate jdbc, PageQuery q) {
        return bargainPassedPlanItemPage(jdbc, q, null, null, null, null, null, null, null, null, null);
    }

    public static PageResult<Map<String, Object>> bargainPassedPlanItemPage(JdbcTemplate jdbc, PageQuery q,
            String biddingReviewResult) {
        return bargainPassedPlanItemPage(jdbc, q, biddingReviewResult, null, null, null, null, null, null, null, null);
    }

    /** PUR-UI-34：招标列表筛选（单号/订单/计划/科室/设备/日期/招标状态） */
    public static PageResult<Map<String, Object>> bargainPassedPlanItemPage(JdbcTemplate jdbc, PageQuery q,
            String biddingReviewResult, String biddingNo, String orderNo, String planCode, String deptId,
            String deviceName, String dateFrom, String dateTo, String biddingStatus) {
        // PUR-PERF-01：列表禁止调 allocateMissingPassed；缺号由议价通过 assignIfAbsent 写入
        StringBuilder where = new StringBuilder(" WHERE p.approval_status = 'approved' ");
        where.append(" AND i.bargain_review_result = 'passed' ");
        List<Object> args = new ArrayList<>();
        if (biddingReviewResult != null && !biddingReviewResult.isBlank()) {
            where.append(" AND i.bidding_review_result = ? ");
            args.add(biddingReviewResult.trim());
        } else if (biddingStatus != null && !biddingStatus.isBlank()) {
            String st = biddingStatus.trim();
            if ("passed".equalsIgnoreCase(st) || "done".equalsIgnoreCase(st) || "已招标".equals(st)) {
                where.append(" AND i.bidding_review_result = 'passed' ");
            } else if ("pending".equalsIgnoreCase(st) || "unreviewed".equalsIgnoreCase(st) || "未招标".equals(st)) {
                where.append(" AND (i.bidding_review_result IS NULL OR TRIM(i.bidding_review_result) <> 'passed') ");
            }
        }
        if (biddingNo != null && !biddingNo.isBlank()) {
            where.append(" AND i.bidding_no ILIKE ? ");
            args.add("%" + biddingNo.trim() + "%");
        }
        if (orderNo != null && !orderNo.isBlank()) {
            where.append(" AND i.order_no ILIKE ? ");
            args.add("%" + orderNo.trim() + "%");
        }
        if (planCode != null && !planCode.isBlank()) {
            where.append(" AND p.plan_code ILIKE ? ");
            args.add("%" + planCode.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "p.dept_id", deptId);
        if (deviceName != null && !deviceName.isBlank()) {
            where.append(" AND i.device_name ILIKE ? ");
            args.add("%" + deviceName.trim() + "%");
        }
        if (dateFrom != null && !dateFrom.isBlank()) {
            where.append(" AND COALESCE(p.fill_date, p.created_at::date) >= ?::date ");
            args.add(dateFrom.trim());
        }
        if (dateTo != null && !dateTo.isBlank()) {
            where.append(" AND COALESCE(p.fill_date, p.created_at::date) <= ?::date ");
            args.add(dateTo.trim());
        }
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", "p"));
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", "i"));
        appendKeyword(where, args, q.getKeyword(),
                "i.bidding_no", "i.order_no", "p.plan_code", "i.device_name", "d.dept_name", "i.specification");
        PurchaseDataScope.applyPlanFilter(where, args, jdbc);
        String from = """
            FROM purchase_plan_item i
            JOIN purchase_plan p ON p.id = i.plan_id
            LEFT JOIN department d ON d.id = p.dept_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "department", "d");
        PageResult<Map<String, Object>> result = page(jdbc, from, where, args, q,
                "i.bargain_reviewed_at DESC NULLS LAST, p.approved_at DESC NULLS LAST, i.created_at ASC NULLS LAST",
                """
                i.id, i.plan_id, i.device_name, i.specification, i.estimated_price, i.quantity, i.total_price,
                i.order_no, i.bidding_no, i.bargain_review_result, i.bargain_reviewed_at,
                i.bidding_review_result, i.bidding_review_comment, i.bidding_reviewed_at, i.bidding_reviewed_by_name,
                i.is_large_equipment, i.large_equipment_class, i.license_handle_status, i.license_valid_until,
                i.config_license_no, i.create_channel,
                p.plan_code, p.created_at, p.fill_date,
                d.dept_name
                """);
        for (Map<String, Object> row : result.getRecords()) {
            fillDateFallback(row);
            if (row.get("total_price") == null) {
                Object qty = row.get("quantity");
                Object price = row.get("estimated_price");
                if (qty instanceof Number qn && price instanceof Number pn) {
                    row.put("total_price", qn.doubleValue() * pn.doubleValue());
                }
            }
            row.put("bidding_status", "passed".equals(String.valueOf(row.get("bidding_review_result")))
                    ? "已招标" : "未招标");
        }
        return result;
    }

    public static PageResult<Map<String, Object>> contractPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, String acceptanceStatus) {
        return contractPage(jdbc, q, approvalStatus, acceptanceStatus, null);
    }

    public static PageResult<Map<String, Object>> contractPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, String acceptanceStatus, String status) {
        return contractPage(jdbc, q, approvalStatus, acceptanceStatus, status, null, null, null, null, null);
    }

    /** PUR-UI-35：合同编号/名称/供应商/签订日期筛选 */
    public static PageResult<Map<String, Object>> contractPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, String acceptanceStatus, String status,
            String contractCode, String contractName, String supplierId, String signDateFrom, String signDateTo) {
        return contractPage(jdbc, q, approvalStatus, acceptanceStatus, null, status,
                contractCode, contractName, supplierId, signDateFrom, signDateTo);
    }

    /** PUR-STATUS-ORTHO-01：增加 contract_effect_status 筛选；acceptance_status 仅兼容旧筛 */
    public static PageResult<Map<String, Object>> contractPage(JdbcTemplate jdbc, PageQuery q,
            String approvalStatus, String acceptanceStatus, String contractEffectStatus, String status,
            String contractCode, String contractName, String supplierId, String signDateFrom, String signDateTo) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c"));
        List<Object> args = new ArrayList<>();
        appendKeyword(where, args, q.getKeyword(), "c.contract_code", "c.contract_name", "pj.project_name", "s.supplier_name",
                "c.business_chain_no", "c.bid_no", "c.package_no");
        if (contractCode != null && !contractCode.isBlank()) {
            where.append(" AND c.contract_code ILIKE ? ");
            args.add("%" + contractCode.trim() + "%");
        }
        if (contractName != null && !contractName.isBlank()) {
            where.append(" AND c.contract_name ILIKE ? ");
            args.add("%" + contractName.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "c.supplier_id", supplierId);
        if (signDateFrom != null && !signDateFrom.isBlank()) {
            where.append(" AND c.sign_date >= ?::date ");
            args.add(signDateFrom.trim());
        }
        if (signDateTo != null && !signDateTo.isBlank()) {
            where.append(" AND c.sign_date <= ?::date ");
            args.add(signDateTo.trim());
        }
        appendContractApprovalFilter(where, args, approvalStatus);
        FilterCsvSupport.appendStrIn(where, args, "c.acceptance_status", acceptanceStatus);
        FilterCsvSupport.appendStrIn(where, args, "c.contract_effect_status", contractEffectStatus);
        FilterCsvSupport.appendStrIn(where, args, "c.status", status);
        PurchaseDataScope.applyContractFilter(where, args, jdbc);
        String from = """
            FROM purchase_contract c
            LEFT JOIN purchase_project pj ON pj.id = c.project_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", "pj") + """
            LEFT JOIN supplier s ON s.id = c.supplier_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "supplier", "s") + """
            LEFT JOIN LATERAL (
              SELECT pa.acceptance_no, pa.acceptance_status, pa.entry_id
              FROM purchase_acceptance pa
              WHERE pa.contract_id = c.id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "pa") + """
              ORDER BY pa.created_at DESC NULLS LAST
              LIMIT 1
            ) pa ON TRUE
            """;
        PageResult<Map<String, Object>> result = page(jdbc, from, where, args, q, "c.created_at DESC NULLS LAST",
                "c.*, pj.project_name, s.supplier_name, pa.acceptance_no, pa.acceptance_status AS acc_status, pa.entry_id");
        for (Map<String, Object> row : result.getRecords()) {
            Object st = row.get("approval_status");
            if (st == null || st.toString().isBlank()) {
                row.put("approval_status", "draft");
            }
        }
        return result;
    }

    /** 已审批合同设备明细（验收引入合同）；仅剩余数量大于 0 */
    public static PageResult<Map<String, Object>> contractRefItemPage(JdbcTemplate jdbc, PageQuery q) {
        return contractRefItemPage(jdbc, q, null);
    }

    public static PageResult<Map<String, Object>> contractRefItemPage(JdbcTemplate jdbc, PageQuery q, UUID contractId) {
        String occupiedSql = """
                COALESCE((
                  SELECT SUM(COALESCE(d.quantity, 0))
                  FROM purchase_acceptance_device d
                  JOIN purchase_acceptance a ON a.id = d.acceptance_id
                  WHERE d.contract_item_id = ci.id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", "d")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a") + """
                ), 0)
                """;
        StringBuilder where = new StringBuilder(" WHERE c.approval_status = 'approved' ");
        // 完结/终止合同不可再引入验收（PUR-CONTRACT-CLOSE / PUR-QA-LAYOUT-02）
        where.append(" AND COALESCE(c.status, 'active') NOT IN ('completed', 'terminated') ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c"));
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", "ci"));
        where.append(" AND COALESCE(ci.quantity, 0) > ").append(occupiedSql);
        List<Object> args = new ArrayList<>();
        if (contractId != null) {
            where.append(" AND ci.contract_id = ?::uuid ");
            args.add(contractId);
        }
        appendKeyword(where, args, q.getKeyword(),
                "c.contract_code", "c.contract_name", "ci.device_name", "ci.specification");
        PurchaseDataScope.applyContractFilter(where, args, jdbc);
        String from = """
            FROM purchase_contract_item ci
            JOIN purchase_contract c ON c.id = ci.contract_id
            """;
        PageResult<Map<String, Object>> result = page(jdbc, from, where, args, q,
                "c.created_at DESC NULLS LAST, ci.sort_order ASC NULLS LAST, ci.created_at ASC NULLS LAST",
                """
                ci.id, ci.contract_id, c.contract_code, c.contract_name, c.supplier_id,
                ci.device_name, ci.specification, ci.brand, ci.quantity, ci.unit_price, ci.amount,
                ci.manufacturer_id, ci.manufacturer_name, ci.sort_order,
                """ + occupiedSql + " AS occupied_qty");
        for (Map<String, Object> row : result.getRecords()) {
            if (row.get("amount") == null) {
                Double qn = toDouble(row.get("quantity"));
                Double pn = toDouble(row.get("unit_price"));
                if (qn != null && pn != null) {
                    row.put("amount", Math.round(qn * pn * 100.0) / 100.0);
                }
            }
            double qty = toDouble(row.get("quantity")) == null ? 0 : toDouble(row.get("quantity"));
            double occupied = toDouble(row.get("occupied_qty")) == null ? 0 : toDouble(row.get("occupied_qty"));
            double remain = Math.max(0, qty - occupied);
            row.put("remaining_qty", Math.round(remain * 100.0) / 100.0);
        }
        return result;
    }

    private static Double toDouble(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(v.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static PageResult<Map<String, Object>> acceptancePage(JdbcTemplate jdbc, PageQuery q,
            String acceptanceStatus, String approvalStatus) {
        return acceptancePage(jdbc, q, acceptanceStatus, approvalStatus, null);
    }

    public static PageResult<Map<String, Object>> acceptancePage(JdbcTemplate jdbc, PageQuery q,
            String acceptanceStatus, String approvalStatus, String acceptanceResult) {
        return acceptancePage(jdbc, q, acceptanceStatus, approvalStatus, acceptanceResult,
                null, null, null, null, null);
    }

    /** PUR-UI-36：验收单号/合同编号/供应商/验收日期筛选 */
    public static PageResult<Map<String, Object>> acceptancePage(JdbcTemplate jdbc, PageQuery q,
            String acceptanceStatus, String approvalStatus, String acceptanceResult,
            String acceptanceNo, String contractCode, String supplierId,
            String acceptanceDateFrom, String acceptanceDateTo) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a"));
        List<Object> args = new ArrayList<>();
        appendKeyword(where, args, q.getKeyword(), "a.acceptance_no", "c.contract_code", "s.supplier_name");
        if (acceptanceNo != null && !acceptanceNo.isBlank()) {
            where.append(" AND a.acceptance_no ILIKE ? ");
            args.add("%" + acceptanceNo.trim() + "%");
        }
        if (contractCode != null && !contractCode.isBlank()) {
            where.append(" AND c.contract_code ILIKE ? ");
            args.add("%" + contractCode.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "a.supplier_id", supplierId);
        if (acceptanceDateFrom != null && !acceptanceDateFrom.isBlank()) {
            where.append(" AND a.acceptance_date >= ?::date ");
            args.add(acceptanceDateFrom.trim());
        }
        if (acceptanceDateTo != null && !acceptanceDateTo.isBlank()) {
            where.append(" AND a.acceptance_date <= ?::date ");
            args.add(acceptanceDateTo.trim());
        }
        FilterCsvSupport.appendStrIn(where, args, "a.acceptance_status", acceptanceStatus);
        FilterCsvSupport.appendStrIn(where, args, "a.approval_status", approvalStatus);
        FilterCsvSupport.appendStrIn(where, args, "a.acceptance_result", acceptanceResult);
        PurchaseDataScope.applyAcceptanceFilter(where, args, jdbc);
        String from = """
            FROM purchase_acceptance a
            LEFT JOIN purchase_contract c ON c.id = a.contract_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", "c") + """
            LEFT JOIN supplier s ON s.id = a.supplier_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "supplier", "s") + """
            LEFT JOIN device_entry de ON de.id = a.entry_id
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_entry", "de");
        return page(jdbc, from, where, args, q, "a.created_at DESC NULLS LAST",
                "a.*, c.contract_code, c.contract_name, s.supplier_name, de.entry_no, de.status AS entry_status");
    }

    /** 合同审批筛：兼容历史「未审批」伪码 unapproved；多选含 unapproved+approved 则不过滤 */
    private static void appendContractApprovalFilter(StringBuilder where, List<Object> args, String approvalStatus) {
        if (approvalStatus == null || approvalStatus.isBlank()) return;
        List<String> parts = FilterCsvSupport.split(approvalStatus);
        boolean wantUnapproved = parts.stream().anyMatch(p -> "unapproved".equalsIgnoreCase(p));
        List<String> real = parts.stream()
                .filter(p -> !"unapproved".equalsIgnoreCase(p))
                .map(p -> p.toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
        if (wantUnapproved && real.stream().anyMatch("approved"::equals)) {
            return;
        }
        if (wantUnapproved && real.isEmpty()) {
            where.append(" AND (c.approval_status IS NULL OR c.approval_status <> 'approved') ");
            return;
        }
        if (wantUnapproved) {
            where.append(" AND ((c.approval_status IS NULL OR c.approval_status <> 'approved') OR c.approval_status IN (");
            for (int i = 0; i < real.size(); i++) {
                if (i > 0) where.append(',');
                where.append('?');
                args.add(real.get(i));
            }
            where.append(")) ");
            return;
        }
        FilterCsvSupport.appendStrIn(where, args, "c.approval_status", String.join(",", real));
    }

    private static void appendKeyword(StringBuilder where, List<Object> args, String keyword, String... cols) {
        if (keyword == null || keyword.isBlank()) return;
        where.append(" AND (");
        for (int i = 0; i < cols.length; i++) {
            if (i > 0) where.append(" OR ");
            where.append(cols[i]).append(" ILIKE ? ");
            args.add("%" + keyword + "%");
        }
        where.append(") ");
    }

    private static PageResult<Map<String, Object>> page(JdbcTemplate jdbc, String from, StringBuilder where,
            List<Object> args, PageQuery q, String orderBy, String selectCols) {
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(q.limit());
        pageArgs.add(q.offset());
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT " + selectCols + " " + from + where + " ORDER BY " + orderBy + " LIMIT ? OFFSET ?",
                pageArgs.toArray());
        com.meis.saas.common.persistence.ListAuditSupport.enrichAll(rows);
        return PageResult.of(rows, total != null ? total : 0, q.getPage(), q.getSize());
    }
}
