package com.meis.saas.special.controller;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import com.meis.saas.common.tenant.TenantContext;
import com.meis.saas.common.workflow.ApprovalInstanceService;
import com.meis.saas.common.shared.SharedFeeCalculator;
import com.meis.saas.special.service.SharedUnmannedLockService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/shared/return")
@RequiredArgsConstructor
public class SharedReturnController {
    private final JdbcTemplate jdbc;
    private final ApprovalInstanceService approvalService;
    private final DocChangeLogService docLog;
    private final SharedUnmannedLockService unmannedLockService;

    /** SHR-UI-03：归还单号/借调单号/设备名称/归还日/状态筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean pendingOnly,
            @RequestParam(required = false) String return_no,
            @RequestParam(required = false) String loan_no,
            @RequestParam(required = false) String device_name,
            @RequestParam(required = false) String return_dateFrom,
            @RequestParam(required = false) String return_dateTo) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            where.append(" AND (r.return_no ILIKE ? OR l.device_name ILIKE ? OR l.loan_no ILIKE ?) ");
            String kw = "%" + query.getKeyword().trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        if (return_no != null && !return_no.isBlank()) {
            where.append(" AND r.return_no ILIKE ? ");
            args.add("%" + return_no.trim() + "%");
        }
        if (loan_no != null && !loan_no.isBlank()) {
            where.append(" AND l.loan_no ILIKE ? ");
            args.add("%" + loan_no.trim() + "%");
        }
        if (device_name != null && !device_name.isBlank()) {
            where.append(" AND l.device_name ILIKE ? ");
            args.add("%" + device_name.trim() + "%");
        }
        if (return_dateFrom != null && !return_dateFrom.isBlank()) {
            where.append(" AND r.return_date >= ?::date ");
            args.add(return_dateFrom.trim());
        }
        if (return_dateTo != null && !return_dateTo.isBlank()) {
            where.append(" AND r.return_date <= ?::date ");
            args.add(return_dateTo.trim());
        }
        if (!Boolean.TRUE.equals(pendingOnly)) {
            FilterCsvSupport.appendStrIn(where, args, "r.status", status);
        } else {
            where.append(" AND r.status = 'pending' ");
        }
        // SYS-B-02：self=申请人；dept/custom=原借出科室
        DataScopeHelper.append(where, args, jdbc, "r.applicant_id", "l.from_dept_id");
        String from = """
            FROM shared_device_return r
            LEFT JOIN shared_device_loan l ON l.id = r.loan_id
            LEFT JOIN sys_user u ON u.id = r.applicant_id
            """;
        long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
            SELECT r.*, l.loan_no, l.device_code, l.device_name, u.real_name AS applicant_name
            """ + from + where + " ORDER BY r.created_at DESC LIMIT ? OFFSET ?", pageArgs.toArray());
        return Result.ok(PageResult.of(rows, total, query.getPage(), query.getSize()));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        var rows = jdbc.queryForList("""
            SELECT r.*, l.loan_no, l.device_code, l.device_name
            FROM shared_device_return r
            LEFT JOIN shared_device_loan l ON l.id = r.loan_id
            WHERE r.id = ?::uuid
            """, id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        return Result.ok(rows.get(0));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "shared", description = "归还申请")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        UUID id = UUID.randomUUID();
        var loan = jdbc.queryForList("SELECT * FROM shared_device_loan WHERE id = ?::uuid", body.get("loan_id"));
        if (loan.isEmpty()) throw new BizException(404, "借调单不存在");
        if (!"on_loan".equals(String.valueOf(loan.get(0).get("status")))) {
            throw new BizException(400, "仅借出中单据可申请归还");
        }
        Object deviceIdObj = loan.get(0).get("device_id");
        if (deviceIdObj != null
                && unmannedLockService.deviceHasActiveLock(UUID.fromString(deviceIdObj.toString()))) {
            throw new BizException(400, "该设备已绑锁，请合扣后扫母端确认归还");
        }
        jdbc.update("""
            INSERT INTO shared_device_return (id, return_no, loan_id, device_id, return_date, condition_desc,
            applicant_id, status, approval_status)
            VALUES (?::uuid,?,?::uuid,?::uuid,?,?,?::uuid,?,?)
            """, id, body.getOrDefault("return_no", "SR" + System.currentTimeMillis()),
                body.get("loan_id"), loan.get(0).get("device_id"), body.get("return_date"),
                body.get("condition_desc"), body.get("applicant_id"),
                "pending", "pending");
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_return", id, body,
                "create_channel", "submit_channel", "update_channel");
        logReturn(id, "create", body, null);
        return get(id);
    }

    @PostMapping("/{id}/submit")
    @OperationLog(module = "shared", description = "提交归还审批")
    public Result<Map<String, Object>> submit(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        var ret = loadReturn(id);
        UUID applicantId = body.get("applicantId") != null
                ? UUID.fromString(body.get("applicantId").toString())
                : (TenantContext.getUserId() != null ? UUID.fromString(TenantContext.getUserId()) : null);
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_return", id, body,
                "submit_channel", "update_channel");
        approvalService.submit("shared_device_return", id, ret.get("return_no").toString(),
                "公用设备归还 " + ret.get("return_no"), applicantId, 0);
        logReturn(id, "submit", body, null);
        return get(id);
    }

    @PostMapping("/{id}/approve")
    @Transactional
    @OperationLog(module = "shared", description = "审批归还")
    public Result<Map<String, Object>> approve(@PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        var ret = loadReturn(id);
        String userId = TenantContext.getUserId();
        UUID approver = userId != null ? UUID.fromString(userId) : null;
        String approverName = SoftDeleteSupport.resolveUserDisplayName(jdbc, approver);
        Instant billingEnd = Instant.now();
        jdbc.update("""
            UPDATE shared_device_return SET status='approved', approval_status='approved',
            approved_by=?::uuid, approved_by_name=?, approved_at=NOW(), updated_at=NOW() WHERE id=?::uuid
            """, approver, approverName, id);
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_return", id, body,
                "confirm_channel", "update_channel");
        completeReturn(ret, billingEnd, OpsClientChannel.of(body));
        logReturn(id, "approve", body, null);
        return get(id);
    }

    @PostMapping("/{id}/reject")
    @OperationLog(module = "shared", description = "驳回归还")
    public Result<Map<String, Object>> reject(@PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        jdbc.update("""
            UPDATE shared_device_return SET status='rejected', approval_status='rejected', updated_at=NOW()
            WHERE id=?::uuid
            """, id);
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_return", id, body,
                "confirm_channel", "update_channel");
        logReturn(id, "reject", body, null);
        return get(id);
    }

    private void logReturn(UUID id, String event, Map<String, Object> body, String remark) {
        Map<String, Object> ret = loadReturn(id);
        docLog.event("shared", "return", id, Objects.toString(ret.get("return_no"), null),
                event, OpsClientChannel.of(body), remark);
    }

    private void completeReturn(Map<String, Object> ret, Instant billingEnd, String client) {
        var loans = jdbc.queryForList("SELECT * FROM shared_device_loan WHERE id = ?::uuid", ret.get("loan_id"));
        if (loans.isEmpty()) return;
        Map<String, Object> loan = loans.get(0);
        jdbc.update("""
            UPDATE shared_device_loan SET status='returned', return_time=NOW(),
            billing_end_at=?, updated_at=NOW() WHERE id=?::uuid
            """, Timestamp.from(billingEnd), loan.get("id"));
        if (loan.get("device_id") != null && loan.get("from_dept_id") != null) {
            jdbc.update("UPDATE medical_device SET dept_id = ?::uuid, updated_at = NOW() WHERE id = ?::uuid",
                    loan.get("from_dept_id"), loan.get("device_id"));
        }
        createFeeIfAbsent(loan, billingEnd);
        if (loan.get("device_id") != null) {
            unmannedLockService.syncLockClosedAfterReturn(
                    UUID.fromString(loan.get("device_id").toString()), client);
        }
    }

    private void createFeeIfAbsent(Map<String, Object> loan, Instant billingEnd) {
        var existing = jdbc.queryForList(
                "SELECT 1 FROM shared_device_fee WHERE loan_id = ?::uuid LIMIT 1", loan.get("id"));
        if (!existing.isEmpty()) return;

        Instant billingStart = toInstant(loan.get("billing_start_at"));
        if (billingStart == null) billingStart = toInstant(loan.get("approved_at"));
        BigDecimal amount = SharedFeeCalculator.calculate(
                String.valueOf(loan.get("fee_mode")),
                loan.get("fee_time_unit") != null ? String.valueOf(loan.get("fee_time_unit")) : null,
                loan.get("fee_unit_price") instanceof BigDecimal bd ? bd
                        : loan.get("fee_unit_price") != null ? new BigDecimal(loan.get("fee_unit_price").toString())
                        : BigDecimal.ZERO,
                billingStart,
                billingEnd);
        jdbc.update("""
            INSERT INTO shared_device_fee (id, fee_no, loan_id, loan_no, device_id, device_code, device_name,
                fee_amount, fee_date, paid_status, remark)
            VALUES (?::uuid,?,?::uuid,?,?::uuid,?,?,?,?,?,?)
            """, UUID.randomUUID(), "SF" + System.currentTimeMillis(), loan.get("id"),
                loan.get("loan_no"), loan.get("device_id"), loan.get("device_code"), loan.get("device_name"),
                amount, LocalDate.now(), "unpaid", "归还审批自动生成");
    }

    private static Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof java.util.Date d) return d.toInstant();
        return null;
    }

    private Map<String, Object> loadReturn(UUID id) {
        var rows = jdbc.queryForList("SELECT * FROM shared_device_return WHERE id = ?::uuid", id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        return rows.get(0);
    }
}
