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
import com.meis.saas.special.service.SharedUnmannedLockService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/shared/loan")
@RequiredArgsConstructor
public class SharedLoanController {
    private final JdbcTemplate jdbc;
    private final ApprovalInstanceService approvalService;
    private final DocChangeLogService docLog;
    private final SharedUnmannedLockService unmannedLockService;

    /** SHR-UI-03：单号/设备编码/借入科室/计划开始/状态筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean pendingOnly,
            @RequestParam(required = false) UUID deviceId,
            @RequestParam(required = false) String loan_no,
            @RequestParam(required = false) String device_code,
            @RequestParam(required = false) String to_dept_id,
            @RequestParam(required = false) String loan_startFrom,
            @RequestParam(required = false) String loan_startTo) {
        return Result.ok(queryLoans(query, status, pendingOnly, deviceId,
                loan_no, device_code, to_dept_id, loan_startFrom, loan_startTo));
    }

    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list(@RequestParam(required = false) UUID deviceId) {
        return Result.ok(queryLoans(new PageQuery(), null, null, deviceId,
                null, null, null, null, null).getRecords());
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(loadLoan(id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "shared", description = "保存借调申请")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        UUID id = body.containsKey("id") && body.get("id") != null
                ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        fillLoanSnapshot(body);
        boolean exists = !jdbc.queryForList("SELECT 1 FROM shared_device_loan WHERE id = ?::uuid", id).isEmpty();
        if (!exists) {
            jdbc.update("""
                INSERT INTO shared_device_loan (id, loan_no, device_id, device_code, device_name,
                from_dept_id, from_dept_name, to_dept_id, to_dept_name, applicant_id, applicant_name,
                loan_start, loan_end,
                fee_mode, fee_time_unit, fee_unit_price, reason, status, approval_status)
                VALUES (?::uuid,?,?::uuid,?,?,?::uuid,?,?::uuid,?,?::uuid,?,?,?,?,?,?,?,?,?)
                """, id, body.getOrDefault("loan_no", "SL" + System.currentTimeMillis()),
                    body.get("device_id"), body.get("device_code"), body.get("device_name"),
                    body.get("from_dept_id"), body.get("from_dept_name"),
                    body.get("to_dept_id"), body.get("to_dept_name"),
                    body.get("applicant_id"), body.get("applicant_name"),
                    body.get("loan_start"), body.get("loan_end"),
                    body.get("fee_mode"), body.get("fee_time_unit"), body.get("fee_unit_price"),
                    body.get("reason"),
                    body.getOrDefault("status", "draft"), body.getOrDefault("approval_status", "draft"));
            SoftDeleteSupport.applyChannels(jdbc, "shared_device_loan", id, body,
                    "create_channel", "update_channel");
            logLoan(id, "create", body, null);
        } else {
            jdbc.update("""
                UPDATE shared_device_loan SET to_dept_id=?::uuid, to_dept_name=?, loan_start=?, loan_end=?,
                reason=?, remark=?, updated_at=NOW()
                WHERE id=?::uuid AND status IN ('draft','pending')
                """, body.get("to_dept_id"), body.get("to_dept_name"), body.get("loan_start"), body.get("loan_end"),
                    body.get("reason"), body.get("remark"), id);
            SoftDeleteSupport.applyChannels(jdbc, "shared_device_loan", id, body, "update_channel");
            logLoan(id, "update", body, null);
        }
        return get(id);
    }

    @PostMapping("/{id}/submit")
    @OperationLog(module = "shared", description = "提交借调审批")
    public Result<Map<String, Object>> submit(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        var loan = loadLoan(id);
        if (!Set.of("draft", "pending").contains(String.valueOf(loan.get("status")))) {
            throw new BizException(400, "当前状态不可提交");
        }
        UUID applicantId = body.get("applicantId") != null
                ? UUID.fromString(body.get("applicantId").toString())
                : (TenantContext.getUserId() != null ? UUID.fromString(TenantContext.getUserId()) : null);
        jdbc.update("""
            UPDATE shared_device_loan SET status='pending', approval_status='pending', updated_at=NOW()
            WHERE id=?::uuid
            """, id);
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_loan", id, body,
                "submit_channel", "update_channel");
        approvalService.submit("shared_device_loan", id, loan.get("loan_no").toString(),
                "公用设备借调 " + loan.get("loan_no"), applicantId, 0);
        logLoan(id, "submit", body, null);
        return get(id);
    }

    @PostMapping("/{id}/approve")
    @OperationLog(module = "shared", description = "审批借调")
    public Result<Map<String, Object>> approve(@PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        var loan = loadLoan(id);
        String userId = TenantContext.getUserId();
        UUID approver = userId != null ? UUID.fromString(userId) : null;
        String approverName = SoftDeleteSupport.resolveUserDisplayName(jdbc, approver);
        // SHR-UNMANNED：已绑锁设备计费起止按开/关锁，批准时不写 billing_start_at
        boolean locked = loan.get("device_id") != null
                && unmannedLockService.deviceHasActiveLock(UUID.fromString(loan.get("device_id").toString()));
        if (locked) {
            jdbc.update("""
                UPDATE shared_device_loan SET status='approved', approval_status='approved',
                approved_by=?::uuid, approved_by_name=?, approved_at=NOW(),
                billing_start_at=NULL, updated_at=NOW()
                WHERE id=?::uuid
                """, approver, approverName, id);
        } else {
            jdbc.update("""
                UPDATE shared_device_loan SET status='approved', approval_status='approved',
                approved_by=?::uuid, approved_by_name=?, approved_at=NOW(), billing_start_at=NOW(), updated_at=NOW()
                WHERE id=?::uuid
                """, approver, approverName, id);
        }
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_loan", id, body,
                "confirm_channel", "update_channel");
        logLoan(id, "approve", body, locked ? "绑锁设备：计费待开锁" : null);
        return get(id);
    }

    @PostMapping("/{id}/reject")
    @OperationLog(module = "shared", description = "驳回借调")
    public Result<Map<String, Object>> reject(@PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        jdbc.update("""
            UPDATE shared_device_loan SET status='rejected', approval_status='rejected', updated_at=NOW()
            WHERE id=?::uuid
            """, id);
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_loan", id, body,
                "confirm_channel", "update_channel");
        logLoan(id, "reject", body, null);
        return get(id);
    }

    @PostMapping("/{id}/lend")
    @Transactional
    @OperationLog(module = "shared", description = "执行借出")
    public Result<Map<String, Object>> lend(@PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        var loan = loadLoan(id);
        if (!"approved".equals(String.valueOf(loan.get("status")))) {
            throw new BizException(400, "仅已审批单据可借出");
        }
        if (loan.get("device_id") != null
                && unmannedLockService.deviceHasActiveLock(UUID.fromString(loan.get("device_id").toString()))) {
            throw new BizException(400, "该设备已绑锁，请扫母端开锁借出");
        }
        jdbc.update("""
            UPDATE shared_device_loan SET status='on_loan', loan_time=NOW(), updated_at=NOW() WHERE id=?::uuid
            """, id);
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_loan", id, body,
                "confirm_channel", "update_channel");
        if (loan.get("device_id") != null && loan.get("to_dept_id") != null) {
            jdbc.update("UPDATE medical_device SET dept_id = ?::uuid, updated_at = NOW() WHERE id = ?::uuid",
                    loan.get("to_dept_id"), loan.get("device_id"));
        }
        logLoan(id, "lend", body, null);
        return get(id);
    }

    private void logLoan(UUID id, String event, Map<String, Object> body, String remark) {
        Map<String, Object> loan = loadLoan(id);
        docLog.event("shared", "loan", id, Objects.toString(loan.get("loan_no"), null),
                event, OpsClientChannel.of(body), remark);
    }

    private PageResult<Map<String, Object>> queryLoans(
            PageQuery query, String status, Boolean pendingOnly, UUID deviceId,
            String loanNo, String deviceCode, String toDeptId,
            String loanStartFrom, String loanStartTo) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            where.append(" AND (l.loan_no ILIKE ? OR l.device_name ILIKE ? OR l.device_code ILIKE ?) ");
            String kw = "%" + query.getKeyword().trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        if (loanNo != null && !loanNo.isBlank()) {
            where.append(" AND l.loan_no ILIKE ? ");
            args.add("%" + loanNo.trim() + "%");
        }
        if (deviceCode != null && !deviceCode.isBlank()) {
            where.append(" AND l.device_code ILIKE ? ");
            args.add("%" + deviceCode.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "l.to_dept_id", toDeptId);
        if (loanStartFrom != null && !loanStartFrom.isBlank()) {
            where.append(" AND l.loan_start >= ?::date ");
            args.add(loanStartFrom.trim());
        }
        if (loanStartTo != null && !loanStartTo.isBlank()) {
            where.append(" AND l.loan_start <= ?::date ");
            args.add(loanStartTo.trim());
        }
        if (!Boolean.TRUE.equals(pendingOnly)) {
            FilterCsvSupport.appendStrIn(where, args, "l.status", status);
        } else {
            where.append(" AND l.status = 'pending' ");
        }
        if (deviceId != null) {
            where.append(" AND l.device_id = ?::uuid ");
            args.add(deviceId);
        }
        // SYS-B-02：self=申请人；dept/custom=借出科室
        DataScopeHelper.append(where, args, jdbc, "l.applicant_id", "l.from_dept_id");
        String from = """
            FROM shared_device_loan l
            LEFT JOIN department fd ON fd.id = l.from_dept_id
            LEFT JOIN department td ON td.id = l.to_dept_id
            LEFT JOIN sys_user u ON u.id = l.applicant_id
            """;
        long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
            SELECT l.*,
              COALESCE(NULLIF(l.from_dept_name, ''), fd.dept_name) AS from_dept_name,
              COALESCE(NULLIF(l.to_dept_name, ''), td.dept_name) AS to_dept_name,
              COALESCE(NULLIF(l.applicant_name, ''), u.real_name) AS applicant_name
            """ + from + where + " ORDER BY l.created_at DESC LIMIT ? OFFSET ?", pageArgs.toArray());
        return PageResult.of(rows, total, query.getPage(), query.getSize());
    }

    private Map<String, Object> loadLoan(UUID id) {
        var rows = jdbc.queryForList("""
            SELECT l.*,
              COALESCE(NULLIF(l.from_dept_name, ''), fd.dept_name) AS from_dept_name,
              COALESCE(NULLIF(l.to_dept_name, ''), td.dept_name) AS to_dept_name,
              COALESCE(NULLIF(l.applicant_name, ''), u.real_name) AS applicant_name
            FROM shared_device_loan l
            LEFT JOIN department fd ON fd.id = l.from_dept_id
            LEFT JOIN department td ON td.id = l.to_dept_id
            LEFT JOIN sys_user u ON u.id = l.applicant_id
            WHERE l.id = ?::uuid
            """, id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        return rows.get(0);
    }

    private void fillLoanSnapshot(Map<String, Object> body) {
        if (body.get("device_id") == null) return;
        var devices = jdbc.queryForList("""
            SELECT device_code, device_name, dept_id, shared_fee_mode, shared_fee_time_unit, shared_fee_unit_price
            FROM medical_device WHERE id = ?::uuid AND is_shared_device = TRUE
            """, body.get("device_id"));
        if (devices.isEmpty()) throw new BizException(400, "设备不是公用设备或不存在");
        var d = devices.get(0);
        if (body.get("device_code") == null) body.put("device_code", d.get("device_code"));
        if (body.get("device_name") == null) body.put("device_name", d.get("device_name"));
        if (body.get("from_dept_id") == null) body.put("from_dept_id", d.get("dept_id"));
        if (body.get("fee_mode") == null) body.put("fee_mode", d.get("shared_fee_mode"));
        if (body.get("fee_time_unit") == null) body.put("fee_time_unit", d.get("shared_fee_time_unit"));
        if (body.get("fee_unit_price") == null) body.put("fee_unit_price", d.get("shared_fee_unit_price"));
        body.put("from_dept_name", resolveDeptName(body.get("from_dept_id")));
        body.put("to_dept_name", resolveDeptName(body.get("to_dept_id")));
        if (body.get("applicant_id") == null && SoftDeleteSupport.currentUserId() != null) {
            body.put("applicant_id", SoftDeleteSupport.currentUserId());
        }
        if (body.get("applicant_id") != null) {
            body.put("applicant_name", SoftDeleteSupport.resolveUserDisplayName(jdbc, body.get("applicant_id")));
        }
    }

    private String resolveDeptName(Object deptId) {
        if (deptId == null || String.valueOf(deptId).isBlank()) return null;
        var rows = jdbc.queryForList("SELECT dept_name FROM department WHERE id = ?::uuid", deptId);
        return rows.isEmpty() ? null : Objects.toString(rows.get(0).get("dept_name"), null);
    }
}
