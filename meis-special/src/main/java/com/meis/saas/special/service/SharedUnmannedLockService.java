package com.meis.saas.special.service;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.feature.FeatureCapabilityService;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.shared.SharedFeeCalculator;
import com.meis.saas.common.tenant.TenantContext;
import com.meis.saas.special.hardware.LockHardwareAdapter;
import com.meis.saas.special.hardware.LockHardwareGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * SHR-UNMANNED-01：有批准借出单前提下扫母端开锁/合扣归还；计费起止按开/关锁。
 * 硬件经 {@link LockHardwareGateway}；未启用/无厂商适配时 Mock。
 */
@Service
@RequiredArgsConstructor
public class SharedUnmannedLockService {
    private static final String PAIR = "device_lock_pair";
    private static final String SESSION = "device_lock_session";

    private final JdbcTemplate jdbc;
    private final DeviceLockPairService lockPairService;
    private final DocChangeLogService docLog;
    private final FeatureCapabilityService features;
    private final LockHardwareGateway lockHardware;
    private final SharedUnmannedAuthService authService;

    public Map<String, Object> preview(String hostCode) {
        features.requireEnabled(FeatureCapabilityService.LOCK, "智能锁");
        Map<String, Object> pair = lockPairService.getByHostCode(hostCode);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("pair", pair);
        boolean skipMode = authService.isSkipApprovalEnabled();
        out.put("skip_approval_enabled", skipMode);
        if (pair.get("device_id") == null) {
            out.put("ready", false);
            out.put("message", "锁对未绑定设备");
            return out;
        }
        UUID deviceId = UUID.fromString(pair.get("device_id").toString());
        Map<String, Object> approved = findLoan(deviceId, "approved");
        Map<String, Object> onLoan = findLoan(deviceId, "on_loan");
        out.put("approved_loan", approved);
        out.put("on_loan", onLoan);
        String lockStatus = Objects.toString(pair.get("lock_status"), "closed");
        UUID me = currentUserId();
        boolean authorized = skipMode && authService.isUserAuthorized(me, deviceId);
        out.put("skip_authorized", authorized);
        if (onLoan != null) {
            out.put("ready", true);
            out.put("suggested_action", "return");
            out.put("message", "设备借出中，可合扣后扫母端确认归还");
        } else if (approved != null) {
            out.put("ready", true);
            out.put("suggested_action", "unlock");
            out.put("message", "存在已批准借出单，可扫母端开锁借出");
        } else if (authorized) {
            out.put("ready", true);
            out.put("suggested_action", "unlock");
            out.put("message", "免审授权有效：可直接开锁（将自动生成已批准借出单）");
        } else {
            out.put("ready", false);
            out.put("suggested_action", null);
            out.put("message", skipMode
                    ? "无已批准借出单，且当前用户不在免审授权名单"
                    : "无已批准借出单，不可开锁（免审开关未开启）");
        }
        out.put("lock_status", lockStatus);
        return out;
    }

    @Transactional
    public Map<String, Object> unlock(String hostCode, Map<String, Object> body) {
        features.requireEnabled(FeatureCapabilityService.LOCK, "智能锁");
        String client = OpsClientChannel.of(body);
        Map<String, Object> pair = requireBoundActivePair(hostCode);
        UUID deviceId = UUID.fromString(pair.get("device_id").toString());
        UUID lockId = UUID.fromString(pair.get("id").toString());

        Map<String, Object> onLoan = findLoan(deviceId, "on_loan");
        if (onLoan != null) {
            // 幂等：已借出则直接返回
            Map<String, Object> session = recordSession(pair, onLoan, "unlock", "success",
                    "已处于借出中（幂等）", client);
            invokeHardwareOpen(pair);
            setLockStatus(lockId, "open", client);
            return result(pair, onLoan, session, "already_on_loan");
        }

        Map<String, Object> loan = findLoan(deviceId, "approved");
        if (loan == null) {
            loan = tryCreateSkipApprovalLoan(pair, deviceId, body, client);
        }
        if (loan == null) {
            recordSession(pair, null, "unlock", "rejected", "无已批准借出单且无免审授权", client);
            throw new BizException(400, authService.isSkipApprovalEnabled()
                    ? "无已批准借出单，且当前用户不在免审授权名单"
                    : "无已批准借出单，不可开锁（免审开关未开启）");
        }

        invokeHardwareOpen(pair);
        Instant now = Instant.now();
        UUID loanId = UUID.fromString(loan.get("id").toString());
        jdbc.update("""
                UPDATE shared_device_loan SET status='on_loan', loan_time=?, billing_start_at=?,
                updated_at=NOW() WHERE id=?::uuid
                """, Timestamp.from(now), Timestamp.from(now), loanId);
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_loan", loanId, body,
                "confirm_channel", "update_channel");
        if (loan.get("to_dept_id") != null) {
            jdbc.update("UPDATE medical_device SET dept_id = ?::uuid, updated_at = NOW() WHERE id = ?::uuid",
                    loan.get("to_dept_id"), deviceId);
        }
        setLockStatus(lockId, "open", client);

        Map<String, Object> afterLoan = loadLoan(loanId);
        Map<String, Object> session = recordSession(pair, afterLoan, "unlock", "success", "开锁借出", client);
        docLog.event("shared", "loan", loanId, Objects.toString(afterLoan.get("loan_no"), null),
                "unlock", client, "扫母端开锁借出");
        return result(pair, afterLoan, session, "unlocked");
    }

    @Transactional
    public Map<String, Object> returnConfirm(String hostCode, Map<String, Object> body) {
        features.requireEnabled(FeatureCapabilityService.LOCK, "智能锁");
        String client = OpsClientChannel.of(body);
        Map<String, Object> pair = requireBoundActivePair(hostCode);
        UUID deviceId = UUID.fromString(pair.get("device_id").toString());
        UUID lockId = UUID.fromString(pair.get("id").toString());

        Map<String, Object> loan = findLoan(deviceId, "on_loan");
        if (loan == null) {
            recordSession(pair, null, "return", "rejected", "无借出中单据", client);
            throw new BizException(400, "无借出中单据，不可合扣归还");
        }

        invokeHardwareClose(pair);
        Instant billingEnd = Instant.now();
        UUID loanId = UUID.fromString(loan.get("id").toString());
        UUID operator = currentUserId();
        String operatorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, operator);

        UUID returnId = UUID.randomUUID();
        String returnNo = "SR" + System.currentTimeMillis();
        jdbc.update("""
                INSERT INTO shared_device_return (id, return_no, loan_id, device_id, return_date, condition_desc,
                applicant_id, status, approval_status, approved_by, approved_by_name, approved_at)
                VALUES (?::uuid,?,?::uuid,?::uuid,?,?,?::uuid,'approved','approved',?::uuid,?,NOW())
                """, returnId, returnNo, loanId, deviceId, LocalDate.now(),
                body.get("condition_desc") != null ? body.get("condition_desc").toString() : "合扣扫码归还",
                operator, operator, operatorName);
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_return", returnId, body,
                "create_channel", "confirm_channel", "update_channel");

        jdbc.update("""
                UPDATE shared_device_loan SET status='returned', return_time=?, billing_end_at=?,
                updated_at=NOW() WHERE id=?::uuid
                """, Timestamp.from(billingEnd), Timestamp.from(billingEnd), loanId);
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_loan", loanId, body,
                "confirm_channel", "update_channel");
        if (loan.get("from_dept_id") != null) {
            jdbc.update("UPDATE medical_device SET dept_id = ?::uuid, updated_at = NOW() WHERE id = ?::uuid",
                    loan.get("from_dept_id"), deviceId);
        }
        createFeeIfAbsent(loadLoan(loanId), billingEnd, "合扣扫码归还自动生成");
        setLockStatus(lockId, "closed", client);

        Map<String, Object> afterLoan = loadLoan(loanId);
        Map<String, Object> session = recordSession(pair, afterLoan, "return", "success", "合扣归还", client);
        docLog.event("shared", "loan", loanId, Objects.toString(afterLoan.get("loan_no"), null),
                "lock_return", client, "合扣扫码归还");
        docLog.event("shared", "return", returnId, returnNo, "approve", client, "合扣扫码自动确认");

        Map<String, Object> out = result(pair, afterLoan, session, "returned");
        out.put("return_id", returnId);
        out.put("return_no", returnNo);
        return out;
    }

    /** 归还审批路径：若设备绑锁则同步合扣状态。 */
    public void syncLockClosedAfterReturn(UUID deviceId, String client) {
        if (deviceId == null) return;
        Map<String, Object> pair = lockPairService.currentByDevice(deviceId);
        if (pair == null) return;
        UUID lockId = UUID.fromString(pair.get("id").toString());
        setLockStatus(lockId, "closed", client);
    }

    public boolean deviceHasActiveLock(UUID deviceId) {
        return deviceId != null && lockPairService.currentByDevice(deviceId) != null;
    }

    private Map<String, Object> requireBoundActivePair(String hostCode) {
        Map<String, Object> pair = lockPairService.getByHostCode(hostCode);
        if (pair.get("device_id") == null) {
            throw new BizException(400, "锁对未绑定设备");
        }
        if (pair.get("is_active") instanceof Boolean b && !b) {
            throw new BizException(400, "锁对已停用");
        }
        if (pair.get("is_active") != null && !truthy(pair.get("is_active"))) {
            throw new BizException(400, "锁对已停用");
        }
        return pair;
    }

    private Map<String, Object> findLoan(UUID deviceId, String status) {
        var rows = jdbc.queryForList("""
                SELECT * FROM shared_device_loan
                WHERE device_id = ?::uuid AND status = ?
                ORDER BY approved_at DESC NULLS LAST, created_at DESC
                LIMIT 1
                """, deviceId, status);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * 二期免审：开关开 + 授权名单命中时，自动生成已批准借出单（计费仍待开锁写入）。
     */
    private Map<String, Object> tryCreateSkipApprovalLoan(
            Map<String, Object> pair, UUID deviceId, Map<String, Object> body, String client) {
        if (!authService.isSkipApprovalEnabled()) return null;
        UUID operator = currentUserId();
        if (!authService.isUserAuthorized(operator, deviceId)) return null;

        var devices = jdbc.queryForList(
                "SELECT id, device_code, device_name, dept_id FROM medical_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                deviceId);
        if (devices.isEmpty()) return null;
        Map<String, Object> device = devices.get(0);
        UUID fromDept = device.get("dept_id") != null
                ? UUID.fromString(device.get("dept_id").toString()) : null;
        UUID toDept = resolveUserDept(operator);
        if (toDept == null) toDept = fromDept;

        UUID loanId = UUID.randomUUID();
        String loanNo = "SLU" + System.currentTimeMillis();
        String operatorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, operator);
        LocalDate start = LocalDate.now();
        jdbc.update("""
                INSERT INTO shared_device_loan (
                  id, loan_no, device_id, device_code, device_name,
                  from_dept_id, to_dept_id, applicant_id, loan_start, loan_end,
                  fee_mode, fee_time_unit, fee_unit_price, reason,
                  status, approval_status, approved_by, approved_by_name, approved_at,
                  billing_start_at
                ) VALUES (
                  ?::uuid, ?, ?::uuid, ?, ?,
                  ?::uuid, ?::uuid, ?::uuid, ?, ?,
                  'time', 'hour', 0, ?,
                  'approved', 'approved', ?::uuid, ?, NOW(),
                  NULL
                )
                """,
                loanId, loanNo, deviceId, device.get("device_code"), device.get("device_name"),
                fromDept, toDept, operator, start, start.plusDays(7),
                "无人值守免审开锁自动建单",
                operator, operatorName);
        SoftDeleteSupport.applyChannels(jdbc, "shared_device_loan", loanId, body,
                "create_channel", "confirm_channel", "update_channel");
        docLog.event("shared", "loan", loanId, loanNo, "skip_approve", client,
                "免审授权自动批准借出单");
        return loadLoan(loanId);
    }

    private UUID resolveUserDept(UUID userId) {
        if (userId == null) return null;
        var rows = jdbc.queryForList(
                "SELECT dept_id FROM sys_user WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null), userId);
        if (rows.isEmpty() || rows.get(0).get("dept_id") == null) return null;
        return UUID.fromString(rows.get(0).get("dept_id").toString());
    }

    private Map<String, Object> loadLoan(UUID id) {
        var rows = jdbc.queryForList("SELECT * FROM shared_device_loan WHERE id = ?::uuid", id);
        if (rows.isEmpty()) throw new BizException(404, "借调单不存在");
        return rows.get(0);
    }

    private void setLockStatus(UUID lockId, String status, String client) {
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        jdbc.update("""
                UPDATE device_lock_pair SET lock_status = ?,
                updated_by = ?::uuid, updated_by_name = ?, updated_at = NOW(),
                update_channel = COALESCE(?, update_channel)
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, PAIR, null),
                status, userId, userName, client, lockId);
    }

    private void invokeHardwareOpen(Map<String, Object> pair) {
        LockHardwareAdapter.HardwareResult r = lockHardware.open(pair);
        if (!r.success()) {
            throw new BizException(502, "开锁失败：" + r.message());
        }
    }

    private void invokeHardwareClose(Map<String, Object> pair) {
        LockHardwareAdapter.HardwareResult r = lockHardware.close(pair);
        if (!r.success()) {
            throw new BizException(502, "合扣失败：" + r.message());
        }
    }

    private Map<String, Object> recordSession(
            Map<String, Object> pair,
            Map<String, Object> loan,
            String sessionType,
            String resultStatus,
            String message,
            String client) {
        UUID id = UUID.randomUUID();
        UUID operator = currentUserId();
        String operatorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, operator);
        Map<String, Object> audit = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, SESSION, audit);
        jdbc.update("""
                INSERT INTO device_lock_session (
                  id, lock_pair_id, lock_pair_no, host_code, device_id, device_code, device_name,
                  loan_id, loan_no, session_type, operator_id, operator_name,
                  result_status, result_message, occurred_at, client, remark,
                  created_by, created_by_name, is_deleted, create_channel
                ) VALUES (
                  ?::uuid, ?::uuid, ?, ?, ?::uuid, ?, ?,
                  ?::uuid, ?, ?, ?::uuid, ?,
                  ?, ?, NOW(), ?, ?,
                  ?::uuid, ?, 0, ?
                )
                """,
                id,
                pair.get("id"), pair.get("lock_pair_no"), pair.get("host_code"),
                pair.get("device_id"), pair.get("device_code"), pair.get("device_name"),
                loan != null ? loan.get("id") : null,
                loan != null ? loan.get("loan_no") : null,
                sessionType, operator, operatorName,
                resultStatus, message, client, message,
                audit.get("created_by"), audit.get("created_by_name"), client);
        var rows = jdbc.queryForList("SELECT * FROM device_lock_session WHERE id = ?::uuid", id);
        return rows.get(0);
    }

    private void createFeeIfAbsent(Map<String, Object> loan, Instant billingEnd, String remark) {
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
                amount, LocalDate.now(), "unpaid", remark);
    }

    private static Map<String, Object> result(
            Map<String, Object> pair, Map<String, Object> loan, Map<String, Object> session, String action) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("action", action);
        out.put("pair", pair);
        out.put("loan", loan);
        out.put("session", session);
        return out;
    }

    private static UUID currentUserId() {
        String userId = TenantContext.getUserId();
        return userId != null ? UUID.fromString(userId) : null;
    }

    private static Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof Timestamp ts) return ts.toInstant();
        if (value instanceof java.util.Date d) return d.toInstant();
        return null;
    }

    private static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        String s = v.toString().trim();
        return "true".equalsIgnoreCase(s) || "1".equals(s) || "yes".equalsIgnoreCase(s);
    }
}
