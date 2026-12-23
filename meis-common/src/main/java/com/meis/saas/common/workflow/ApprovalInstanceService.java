package com.meis.saas.common.workflow;

import com.meis.saas.common.asset.DeviceOwnershipWriteback;
import com.meis.saas.common.asset.DeviceStatusPeriodService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.notify.NotificationHelper;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class ApprovalInstanceService {
    private final JdbcTemplate jdbc;
    private final ApprovalFlowService flowService;
    private final ObjectProvider<DeviceOwnershipWriteback> ownershipWriteback;
    private final DeviceStatusPeriodService statusPeriodService;

    @Transactional
    public Map<String, Object> submit(String businessType, UUID businessId, String businessNo,
                                       String title, UUID applicantId, double amount) {
        var pending = jdbc.queryForList("""
                SELECT id FROM sys_approval_instance
                WHERE business_type = ? AND business_id = ?::uuid AND status = 'pending'
                ORDER BY created_at DESC NULLS LAST LIMIT 1
                """, businessType, businessId);
        if (!pending.isEmpty()) {
            updateBusinessStatus(businessType, businessId, "pending");
            return getInstance(UUID.fromString(String.valueOf(pending.get(0).get("id"))));
        }
        Map<String, Object> flow = flowService.getFlowByBusinessType(businessType);
        if (flow == null) throw new BizException(400, "no approval flow for " + businessType);
        UUID flowId = UUID.fromString(flow.get("id").toString());
        UUID instanceId = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO sys_approval_instance (id, flow_id, business_type, business_id, business_no, title, applicant_id, status, current_node_order) VALUES (?,?,?,?,?,?,?,?,?)",
                instanceId, flowId, businessType, businessId, businessNo, title, applicantId, "pending", 1);
        updateBusinessStatus(businessType, businessId, "pending");
        NotificationHelper.push(jdbc, "审批待办", title + " 已提交，等待审批", "approval");
        return getInstance(instanceId);
    }

    @Transactional
    public Map<String, Object> approve(UUID instanceId, UUID approverId, String comment) {
        return act(instanceId, approverId, "approve", comment);
    }

    @Transactional
    public Map<String, Object> reject(UUID instanceId, UUID approverId, String comment) {
        return act(instanceId, approverId, "reject", comment);
    }

    @Transactional
    public Map<String, Object> withdraw(UUID instanceId, UUID applicantId) {
        Map<String, Object> inst = getInstance(instanceId);
        if (!applicantId.toString().equals(String.valueOf(inst.get("applicant_id")))) {
            throw new BizException(403, "only applicant can withdraw");
        }
        jdbc.update("UPDATE sys_approval_instance SET status = 'withdrawn', updated_at = NOW() WHERE id = ?::uuid", instanceId);
        updateBusinessStatus(inst.get("business_type").toString(), UUID.fromString(inst.get("business_id").toString()), "draft");
        return getInstance(instanceId);
    }

    public List<Map<String, Object>> pendingForUser(UUID userId, List<String> roleCodes) {
        if (roleCodes.isEmpty()) return List.of();
        String roles = roleCodes.stream().map(r -> "'" + r + "'").collect(java.util.stream.Collectors.joining(","));
        return jdbc.queryForList("""
            SELECT i.* FROM sys_approval_instance i
            JOIN sys_approval_node n ON n.flow_id = i.flow_id AND n.node_order = i.current_node_order
            WHERE i.status = 'pending' AND n.approver_role IN (%s)
            ORDER BY i.created_at DESC LIMIT 50
            """.formatted(roles));
    }

    public List<Map<String, Object>> records(UUID instanceId) {
        return jdbc.queryForList("""
                SELECT r.*, COALESCE(u.real_name, u.username) AS approver_name
                FROM sys_approval_record r
                LEFT JOIN sys_user u ON u.id = r.approver_id
                WHERE r.instance_id = ?::uuid
                ORDER BY r.acted_at
                """, instanceId);
    }

    /**
     * 业务单据审批进度：流程节点 + 实例状态 + 审批记录（供列表「进度」抽屉）。
     */
    public Map<String, Object> progressByBusiness(String businessType, UUID businessId) {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> flow = flowService.getFlowByBusinessType(businessType);
        Map<String, Object> instance = getByBusiness(businessType, businessId);
        List<Map<String, Object>> nodes = List.of();
        if (flow != null && flow.get("id") != null) {
            nodes = flowService.listNodes(UUID.fromString(flow.get("id").toString()));
        } else if (instance != null && instance.get("flow_id") != null) {
            nodes = flowService.listNodes(UUID.fromString(instance.get("flow_id").toString()));
        }
        String status = instance == null ? null : String.valueOf(instance.get("status"));
        int currentOrder = 0;
        if (instance != null && instance.get("current_node_order") instanceof Number n) {
            currentOrder = n.intValue();
        }
        List<Map<String, Object>> records = instance != null && instance.get("id") != null
                ? records(UUID.fromString(instance.get("id").toString()))
                : List.of();
        Map<Integer, Map<String, Object>> lastRecordByNode = new HashMap<>();
        for (Map<String, Object> rec : records) {
            if (rec.get("node_order") instanceof Number no) {
                lastRecordByNode.put(no.intValue(), rec);
            }
        }
        List<Map<String, Object>> enriched = new ArrayList<>();
        for (Map<String, Object> node : nodes) {
            Map<String, Object> row = new LinkedHashMap<>(node);
            int order = node.get("node_order") instanceof Number n ? n.intValue() : 0;
            String nodeStatus = resolveNodeStatus(status, currentOrder, order, lastRecordByNode.get(order));
            row.put("node_status", nodeStatus);
            row.put("node_status_label", nodeStatusLabel(nodeStatus));
            Map<String, Object> rec = lastRecordByNode.get(order);
            if (rec != null) {
                row.put("acted_at", rec.get("acted_at"));
                row.put("approver_name", rec.get("approver_name"));
                row.put("action", rec.get("action"));
                row.put("comment", rec.get("comment"));
            }
            enriched.add(row);
        }
        out.put("flow", flow);
        out.put("instance", instance);
        out.put("nodes", enriched);
        out.put("records", records);
        return out;
    }

    private static String resolveNodeStatus(String instanceStatus, int currentOrder, int nodeOrder,
            Map<String, Object> lastRecord) {
        if (instanceStatus == null || instanceStatus.isBlank()
                || "draft".equals(instanceStatus) || "withdrawn".equals(instanceStatus)) {
            return "pending_submit";
        }
        if ("approved".equals(instanceStatus)) {
            return "approved";
        }
        if ("rejected".equals(instanceStatus)) {
            if (lastRecord != null && "reject".equals(String.valueOf(lastRecord.get("action")))) {
                return "rejected";
            }
            if (nodeOrder < currentOrder) return "approved";
            if (nodeOrder == currentOrder) return "rejected";
            return "cancelled";
        }
        // pending
        if (nodeOrder < currentOrder) return "approved";
        if (nodeOrder == currentOrder) return "current";
        return "waiting";
    }

    private static String nodeStatusLabel(String status) {
        return switch (status) {
            case "pending_submit" -> "未提交";
            case "approved" -> "已通过";
            case "rejected" -> "已驳回";
            case "current" -> "审批中";
            case "waiting" -> "待审批";
            case "cancelled" -> "已跳过";
            default -> status;
        };
    }

    private Map<String, Object> act(UUID instanceId, UUID approverId, String action, String comment) {
        Map<String, Object> inst = getInstance(instanceId);
        if (!"pending".equals(inst.get("status"))) throw new BizException(400, "instance not pending");
        // PUR-APPLY-ACCEPT-01 / SUSPEND-01：采购申请须先受理且未挂起才可系统审批通过（驳回不拦挂起）
        if ("approve".equals(action) && "purchase_plan".equals(String.valueOf(inst.get("business_type")))) {
            UUID businessId = UUID.fromString(String.valueOf(inst.get("business_id")));
            List<Map<String, Object>> plans = jdbc.queryForList(
                    "SELECT accept_status, suspend_status FROM purchase_plan WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                    businessId);
            if (!plans.isEmpty()) {
                if ("suspended".equals(String.valueOf(plans.get(0).get("suspend_status")))) {
                    throw new BizException(400, "申请单已挂起，请先恢复");
                }
                if (!"accepted".equals(String.valueOf(plans.get(0).get("accept_status")))) {
                    throw new BizException(400, "请先受理");
                }
            }
        }
        int nodeOrder = ((Number) inst.get("current_node_order")).intValue();
        jdbc.update(
                "INSERT INTO sys_approval_record (id, instance_id, node_order, approver_id, action, comment) VALUES (?,?,?,?,?,?)",
                UUID.randomUUID(), instanceId, nodeOrder, approverId, action, comment);

        if ("reject".equals(action)) {
            jdbc.update("UPDATE sys_approval_instance SET status = 'rejected', updated_at = NOW() WHERE id = ?::uuid", instanceId);
            updateBusinessStatus(inst.get("business_type").toString(), UUID.fromString(inst.get("business_id").toString()), "rejected", approverId);
            NotificationHelper.push(jdbc, "审批驳回", inst.get("title") + " 已被驳回", "approval");
            return getInstance(instanceId);
        }

        List<Map<String, Object>> nextNodes = jdbc.queryForList(
                "SELECT * FROM sys_approval_node WHERE flow_id = ?::uuid AND node_order > ? ORDER BY node_order LIMIT 1",
                inst.get("flow_id"), nodeOrder);
        if (nextNodes.isEmpty()) {
            jdbc.update("UPDATE sys_approval_instance SET status = 'approved', updated_at = NOW() WHERE id = ?::uuid", instanceId);
            updateBusinessStatus(inst.get("business_type").toString(), UUID.fromString(inst.get("business_id").toString()), "approved", approverId);
            NotificationHelper.push(jdbc, "审批通过", inst.get("title") + " 审批已通过", "approval");
        } else {
            int next = ((Number) nextNodes.get(0).get("node_order")).intValue();
            jdbc.update("UPDATE sys_approval_instance SET current_node_order = ?, updated_at = NOW() WHERE id = ?::uuid", next, instanceId);
        }
        return getInstance(instanceId);
    }

    private void updateBusinessStatus(String businessType, UUID businessId, String status) {
        updateBusinessStatus(businessType, businessId, status, null);
    }

    /** 业务侧快捷审核：直接置为已审批并触发通过后副作用（如合同生成验收单） */
    @Transactional
    public void forceApprove(String businessType, UUID businessId) {
        updateBusinessStatus(businessType, businessId, "approved", null);
    }

    /** 合同已审批后确保生成验收单（幂等；失败不影响已审批落库） */
    public void ensurePurchaseAcceptance(UUID contractId) {
        try {
            createPurchaseAcceptance(contractId);
        } catch (Exception ignored) {
            // 验收单创建失败不回滚合同已审批状态
        }
    }

    private void updateBusinessStatus(String businessType, UUID businessId, String status, UUID actorId) {
        String actorName = actorId == null ? null : SoftDeleteSupport.resolveUserDisplayName(jdbc, actorId);
        switch (businessType) {
            case "purchase_plan" -> {
                if (("approved".equals(status) || "rejected".equals(status)) && actorId != null) {
                    jdbc.update("""
                            UPDATE purchase_plan SET approval_status = ?, approved_by = ?::uuid,
                            approved_by_name = ?, approved_at = NOW()
                            WHERE id = ?::uuid
                            """, status, actorId, actorName, businessId);
                } else {
                    jdbc.update("UPDATE purchase_plan SET approval_status = ? WHERE id = ?::uuid", status, businessId);
                }
                if ("approved".equals(status)) {
                    com.meis.saas.common.purchase.PurchasePlanItemOrderNos.allocateForPlan(jdbc, businessId);
                }
            }
            case "purchase_contract" -> {
                jdbc.update("UPDATE purchase_contract SET approval_status = ?, updated_at = NOW() WHERE id = ?", status, businessId);
                if ("approved".equals(status)) createPurchaseAcceptance(businessId);
            }
            case "purchase_project" -> jdbc.update("UPDATE purchase_project SET approval_status = ? WHERE id = ?::uuid", status, businessId);
            case "purchase_acceptance" -> {
                if (("approved".equals(status) || "rejected".equals(status)) && actorId != null) {
                    jdbc.update("""
                            UPDATE purchase_acceptance SET approval_status = ?, approved_by = ?::uuid,
                            approved_by_name = ?, approved_at = CURRENT_DATE
                            WHERE id = ?::uuid
                            """, status, actorId, actorName, businessId);
                } else {
                    jdbc.update("UPDATE purchase_acceptance SET approval_status = ? WHERE id = ?::uuid", status, businessId);
                }
            }
            case "contract_payment" -> {
                jdbc.update("UPDATE contract_payment SET approval_status = ? WHERE id = ?::uuid", status, businessId);
                if ("approved".equals(status)) markPaymentPaid(businessId);
            }
            case "device_scrap" -> {
                if (("approved".equals(status) || "rejected".equals(status)) && actorId != null) {
                    jdbc.update("""
                            UPDATE device_scrap SET approval_status = ?, status = ?,
                            approver_id = COALESCE(approver_id, ?::uuid),
                            approver_name = COALESCE(approver_name, ?),
                            approved_at = CASE WHEN ? = 'approved' THEN COALESCE(approved_at, NOW()) ELSE approved_at END,
                            scrap_date = CASE WHEN ? = 'approved' THEN COALESCE(scrap_date, CURRENT_DATE) ELSE scrap_date END,
                            updated_at = NOW()
                            WHERE id = ?::uuid
                            """, status, status, actorId, actorName, status, status, businessId);
                } else {
                    jdbc.update("""
                            UPDATE device_scrap SET approval_status = ?, status = ?, updated_at = NOW()
                            WHERE id = ?::uuid
                            """, status, status, businessId);
                }
                if ("approved".equals(status)) autoDisposeScrap(businessId);
            }
            case "asset_transfer" -> {
                jdbc.update("UPDATE asset_transfer SET approval_status = ?, status = ? WHERE id = ?::uuid", status, status, businessId);
                if ("approved".equals(status)) autoExecuteTransfer(businessId);
            }
            case "device_outbound" -> {
                jdbc.update("UPDATE device_outbound SET doc_status = ?, approval_status = ? WHERE id = ?::uuid", status, status, businessId);
                if ("approved".equals(status)) autoIssueOutbound(businessId, actorId, actorName);
            }
            case "device_return" -> {
                jdbc.update("UPDATE device_return SET approval_status = ?, doc_status = ? WHERE id = ?::uuid", status, status, businessId);
                if ("approved".equals(status)) autoCompleteReturn(businessId, actorId, actorName);
            }
            case "device_goods_return" -> {
                jdbc.update("UPDATE device_goods_return SET approval_status = ?, doc_status = ? WHERE id = ?", status, status, businessId);
                if ("approved".equals(status)) autoCompleteGoodsReturn(businessId, actorId, actorName);
            }
            case "shared_device_loan" -> {
                if ("approved".equals(status)) {
                    jdbc.update("""
                        UPDATE shared_device_loan SET approval_status = ?, status = ?,
                        approved_by = COALESCE(approved_by, ?::uuid),
                        approved_by_name = COALESCE(approved_by_name, ?),
                        approved_at = COALESCE(approved_at, NOW()), billing_start_at = COALESCE(billing_start_at, NOW()),
                        updated_at = NOW() WHERE id = ?::uuid
                        """, status, "approved", actorId, actorName, businessId);
                } else if ("rejected".equals(status) && actorId != null) {
                    jdbc.update("""
                        UPDATE shared_device_loan SET approval_status = ?, status = ?,
                        approved_by = ?::uuid, approved_by_name = ?, updated_at = NOW()
                        WHERE id = ?::uuid
                        """, status, status, actorId, actorName, businessId);
                } else {
                    jdbc.update("""
                        UPDATE shared_device_loan SET approval_status = ?, status = ?, updated_at = NOW()
                        WHERE id = ?::uuid
                        """, status, status, businessId);
                }
            }
            case "shared_device_return" -> {
                if (("approved".equals(status) || "rejected".equals(status)) && actorId != null) {
                    jdbc.update("""
                        UPDATE shared_device_return SET approval_status = ?, status = ?,
                        approved_by = COALESCE(approved_by, ?::uuid),
                        approved_by_name = COALESCE(approved_by_name, ?),
                        approved_at = CASE WHEN ? = 'approved' THEN COALESCE(approved_at, NOW()) ELSE approved_at END
                        WHERE id = ?::uuid
                        """, status, "approved".equals(status) ? "approved" : status,
                            actorId, actorName, status, businessId);
                } else {
                    jdbc.update("""
                        UPDATE shared_device_return SET approval_status = ?, status = ? WHERE id = ?::uuid
                        """, status, "approved".equals(status) ? "approved" : status, businessId);
                }
                if ("approved".equals(status)) autoCompleteSharedReturn(businessId);
            }
            default -> {}
        }
        // AST-CH-01：审批终态写审核/确认途径（缺列则跳过）
        if ("approved".equals(status) || "rejected".equals(status)) {
            switch (businessType) {
                case "device_scrap", "asset_transfer", "device_outbound" ->
                        SoftDeleteSupport.applyChannels(jdbc, businessType, businessId, null, "audit_channel");
                case "device_return", "device_goods_return" ->
                        SoftDeleteSupport.applyChannels(jdbc, businessType, businessId, null, "confirm_channel");
                default -> {}
            }
        }
    }

    private void autoExecuteTransfer(UUID id) {
        var row = jdbc.queryForList("SELECT * FROM asset_transfer WHERE id = ?::uuid", id);
        if (row.isEmpty()) return;
        Map<String, Object> t = row.get(0);
        UUID deviceId = toUuidOrNull(t.get("device_id"));
        if (t.get("to_dept_id") != null && deviceId != null) {
            jdbc.update("UPDATE medical_device SET dept_id = ?::uuid, warehouse_id = NULL, updated_at = NOW() WHERE id = ?::uuid",
                    t.get("to_dept_id"), deviceId);
        }
        if (t.get("to_warehouse_id") != null && deviceId != null) {
            jdbc.update("UPDATE medical_device SET warehouse_id = ?::uuid, updated_at = NOW() WHERE id = ?::uuid",
                    t.get("to_warehouse_id"), deviceId);
        }
        if (t.get("to_campus_id") != null && deviceId != null) {
            jdbc.update("UPDATE medical_device SET campus_id = ?::uuid, updated_at = NOW() WHERE id = ?::uuid",
                    t.get("to_campus_id"), deviceId);
        }
        if (deviceId != null && (t.get("to_dept_id") != null || t.get("to_warehouse_id") != null
                || t.get("to_campus_id") != null)) {
            String transferNo = t.get("transfer_no") != null ? String.valueOf(t.get("transfer_no")) : null;
            openOwnershipPeriod(deviceId, "biz_doc", "biz_doc", "asset_transfer", id, transferNo);
        }
        jdbc.update("UPDATE asset_transfer SET status = 'completed', updated_at = NOW() WHERE id = ?::uuid", id);
    }

    private void autoCompleteReturn(UUID id, UUID actorId, String actorName) {
        var row = jdbc.queryForList("SELECT warehouse_id, return_no FROM device_return WHERE id = ?::uuid", id);
        if (row.isEmpty()) return;
        Object warehouseId = row.get(0).get("warehouse_id");
        String returnNo = row.get(0).get("return_no") != null
                ? String.valueOf(row.get(0).get("return_no")) : null;
        var items = jdbc.queryForList("SELECT device_id FROM device_return_item WHERE return_id = ?::uuid", id);
        for (Map<String, Object> item : items) {
            UUID deviceId = toUuidOrNull(item.get("device_id"));
            if (deviceId != null) {
                jdbc.update("""
                    UPDATE medical_device SET warehouse_id = ?::uuid, updated_at = NOW()
                    WHERE id = ?::uuid
                    """, warehouseId, deviceId);
                statusPeriodService.applyBizStatus(deviceId, "normal", "biz_doc", "device_return", "web");
                openOwnershipPeriod(deviceId, "biz_doc", "biz_doc", "device_return", id, returnNo);
            }
        }
        jdbc.update("""
                UPDATE device_return SET status = 'returned', doc_status = 'returned',
                approved_by = COALESCE(approved_by, ?::uuid),
                approved_by_name = COALESCE(approved_by_name, ?),
                approved_at = COALESCE(approved_at, NOW()),
                updated_at = NOW()
                WHERE id = ?::uuid
                """, actorId, actorName, id);
    }

    private void autoCompleteGoodsReturn(UUID id, UUID actorId, String actorName) {
        var items = jdbc.queryForList("SELECT device_id FROM device_goods_return_item WHERE return_id = ?", id);
        for (Map<String, Object> item : items) {
            if (item.get("device_id") != null) {
                jdbc.update("""
                    UPDATE medical_device SET warehouse_id = NULL, updated_at = NOW()
                    WHERE id = ?
                    """, item.get("device_id"));
                statusPeriodService.applyBizStatus(item.get("device_id"), "returned", "biz_doc", "device_goods_return", "web");
            }
        }
        jdbc.update("""
                UPDATE device_goods_return
                SET status = 'returned',
                    doc_status = 'approved',
                    approval_status = 'approved',
                    approved_by = COALESCE(approved_by, ?),
                    approved_by_name = COALESCE(approved_by_name, ?),
                    approved_at = COALESCE(approved_at, CURRENT_DATE),
                    updated_at = NOW()
                WHERE id = ?
                """, actorId, actorName, id);
    }

    private void autoCompleteSharedReturn(UUID returnId) {
        var ret = jdbc.queryForList("SELECT * FROM shared_device_return WHERE id = ?::uuid", returnId);
        if (ret.isEmpty()) return;
        var loans = jdbc.queryForList("SELECT * FROM shared_device_loan WHERE id = ?::uuid", ret.get(0).get("loan_id"));
        if (loans.isEmpty()) return;
        Map<String, Object> loan = loans.get(0);
        java.time.Instant billingEnd = java.time.Instant.now();
        jdbc.update("""
            UPDATE shared_device_loan SET status='returned', return_time=NOW(),
            billing_end_at=?, updated_at=NOW() WHERE id=?::uuid
            """, java.sql.Timestamp.from(billingEnd), loan.get("id"));
        if (loan.get("device_id") != null && loan.get("from_dept_id") != null) {
            jdbc.update("UPDATE medical_device SET dept_id = ?::uuid, updated_at = NOW() WHERE id = ?::uuid",
                    loan.get("from_dept_id"), loan.get("device_id"));
        }
        var existingFee = jdbc.queryForList(
                "SELECT 1 FROM shared_device_fee WHERE loan_id = ?::uuid LIMIT 1", loan.get("id"));
        if (existingFee.isEmpty()) {
            java.time.Instant billingStart = toInstant(loan.get("billing_start_at"));
            if (billingStart == null) billingStart = toInstant(loan.get("approved_at"));
            java.math.BigDecimal unitPrice = loan.get("fee_unit_price") instanceof java.math.BigDecimal bd ? bd
                    : loan.get("fee_unit_price") != null
                    ? new java.math.BigDecimal(loan.get("fee_unit_price").toString()) : java.math.BigDecimal.ZERO;
            java.math.BigDecimal amount = com.meis.saas.common.shared.SharedFeeCalculator.calculate(
                    String.valueOf(loan.get("fee_mode")),
                    loan.get("fee_time_unit") != null ? String.valueOf(loan.get("fee_time_unit")) : null,
                    unitPrice, billingStart, billingEnd);
            jdbc.update("""
                INSERT INTO shared_device_fee (id, fee_no, loan_id, loan_no, device_id, device_code, device_name,
                    fee_amount, fee_date, paid_status, remark)
                VALUES (?::uuid,?,?::uuid,?,?::uuid,?,?,?,?,?,?)
                """, java.util.UUID.randomUUID(), "SF" + System.currentTimeMillis(), loan.get("id"),
                    loan.get("loan_no"), loan.get("device_id"), loan.get("device_code"), loan.get("device_name"),
                    amount, java.time.LocalDate.now(), "unpaid", "归还审批自动生成");
        }
    }

    private static java.time.Instant toInstant(Object value) {
        if (value == null) return null;
        if (value instanceof java.sql.Timestamp ts) return ts.toInstant();
        if (value instanceof java.util.Date d) return d.toInstant();
        return null;
    }

    private void autoIssueOutbound(UUID id, UUID actorId, String actorName) {
        var outs = jdbc.queryForList("SELECT dept_id, outbound_no FROM device_outbound WHERE id = ?::uuid", id);
        Object deptId = outs.isEmpty() ? null : outs.get(0).get("dept_id");
        String outboundNo = outs.isEmpty() || outs.get(0).get("outbound_no") == null
                ? null : String.valueOf(outs.get(0).get("outbound_no"));
        var items = jdbc.queryForList("SELECT device_id FROM device_outbound_item WHERE outbound_id = ?::uuid", id);
        for (Map<String, Object> item : items) {
            UUID deviceId = toUuidOrNull(item.get("device_id"));
            if (deviceId != null) {
                jdbc.update("""
                    UPDATE medical_device
                    SET warehouse_id = NULL, dept_id = COALESCE(?::uuid, dept_id),
                        updated_at = NOW()
                    WHERE id = ?::uuid
                    """, deptId, deviceId);
                statusPeriodService.applyBizStatus(deviceId, "in_use", "biz_doc", "device_outbound", "web");
                openOwnershipPeriod(deviceId, "biz_doc", "biz_doc", "device_outbound", id, outboundNo);
            }
        }
        jdbc.update("""
                UPDATE device_outbound SET status = 'issued', doc_status = 'approved',
                approved_by = COALESCE(approved_by, ?::uuid),
                approved_by_name = COALESCE(approved_by_name, ?),
                approved_at = COALESCE(approved_at, NOW()),
                updated_at = NOW()
                WHERE id = ?::uuid
                """, actorId, actorName, id);
    }

    private void openOwnershipPeriod(UUID deviceId, String changeReason, String sourceMode,
                                     String sourceBizType, UUID sourceBizId, String sourceBizNo) {
        DeviceOwnershipWriteback writeback = ownershipWriteback.getIfAvailable();
        if (writeback == null || deviceId == null) return;
        writeback.openPeriodFromLedger(deviceId, changeReason, sourceMode, sourceBizType, sourceBizId, sourceBizNo);
    }

    private void autoDisposeScrap(UUID id) {
        var row = jdbc.queryForList(
                "SELECT device_id FROM device_scrap WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null),
                id);
        if (row.isEmpty()) return;
        // WH-UI-35：一单多设备 — 审批通过须遍历明细；无明细时回落头表首台快照（与 dispose 对齐）
        Set<Object> deviceIds = new LinkedHashSet<>();
        var items = jdbc.queryForList(
                "SELECT device_id FROM device_scrap_item WHERE scrap_id = ?::uuid AND device_id IS NOT NULL"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap_item", null),
                id);
        for (Map<String, Object> it : items) {
            if (it.get("device_id") != null) deviceIds.add(it.get("device_id"));
        }
        if (deviceIds.isEmpty() && row.get(0).get("device_id") != null) {
            deviceIds.add(row.get(0).get("device_id"));
        }
        for (Object deviceId : deviceIds) {
            statusPeriodService.applyBizStatus(deviceId, "scrap", "biz_doc", "device_scrap", "web");
        }
        // 审批通过：设备置报废；物理处置归档仍走 dispose 接口写去向/证明
        jdbc.update("""
                UPDATE device_scrap SET status = 'approved', approval_status = 'approved',
                scrap_date = COALESCE(scrap_date, CURRENT_DATE), updated_at = NOW()
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null), id);
    }

    private void createPurchaseAcceptance(UUID contractId) {
        var existing = jdbc.queryForList(
                "SELECT id FROM purchase_acceptance WHERE contract_id = ? "
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null) + " LIMIT 1",
                contractId);
        if (!existing.isEmpty()) return;
        var contracts = jdbc.queryForList("SELECT * FROM purchase_contract WHERE id = ?", contractId);
        if (contracts.isEmpty()) return;
        Map<String, Object> contract = contracts.get(0);
        UUID id = UUID.randomUUID();
        Object chainNo = contract.get("business_chain_no");
        UUID projectId = toUuidOrNull(contract.get("project_id"));
        UUID supplierId = toUuidOrNull(contract.get("supplier_id"));
        jdbc.update("""
            INSERT INTO purchase_acceptance (
                id, acceptance_no, contract_id, project_id, supplier_id,
                acceptance_status, acceptance_result, business_chain_no
            ) VALUES (?, ?, ?, ?, ?, 'pending', 'in_progress', ?)
            """,
                id, "AC" + System.currentTimeMillis(), contractId, projectId, supplierId, chainNo);
        jdbc.update("UPDATE purchase_contract SET acceptance_status = 'pending', updated_at = NOW() WHERE id = ?", contractId);
        // PUR-ACCEPT-PROC-01：不再整表拷贝合同明细。到货后在验收单勾选追加，同一合同可多张验收单。
    }

    private static UUID toUuidOrNull(Object v) {
        if (v == null) return null;
        if (v instanceof UUID u) return u;
        String s = v.toString().trim();
        if (s.isEmpty()) return null;
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void markPaymentPaid(UUID paymentId) {
        var rows = jdbc.queryForList("SELECT contract_id FROM contract_payment WHERE id = ?::uuid", paymentId);
        if (rows.isEmpty()) return;
        jdbc.update("UPDATE contract_payment SET status = 'paid', updated_at = NOW() WHERE id = ?::uuid", paymentId);
        Object contractId = rows.get(0).get("contract_id");
        if (contractId == null) return;
        var contract = jdbc.queryForList("SELECT contract_amount FROM purchase_contract WHERE id = ?::uuid", contractId);
        if (contract.isEmpty()) return;
        double contractAmount = ((Number) contract.get(0).getOrDefault("contract_amount", 0)).doubleValue();
        var paid = jdbc.queryForList("""
            SELECT COALESCE(SUM(payment_amount), 0) AS paid FROM contract_payment
            WHERE contract_id = ?::uuid AND status = 'paid'
            """, contractId);
        double paidAmount = ((Number) paid.get(0).get("paid")).doubleValue();
        double progress = contractAmount > 0 ? Math.min(100, paidAmount / contractAmount * 100) : 0;
        jdbc.update("""
            UPDATE purchase_contract SET paid_amount = ?, payment_progress = ?, updated_at = NOW()
            WHERE id = ?::uuid
            """, paidAmount, progress, contractId);
        if (progress >= 99.9) {
            jdbc.update("UPDATE purchase_contract SET status = 'completed', updated_at = NOW() WHERE id = ?::uuid", contractId);
        }
    }

    public Map<String, Object> getInstance(UUID instanceId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM sys_approval_instance WHERE id = ?::uuid", instanceId);
        if (rows.isEmpty()) throw new BizException(404, "instance not found");
        return rows.get(0);
    }

    public Map<String, Object> getByBusiness(String businessType, UUID businessId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM sys_approval_instance WHERE business_type = ? AND business_id = ?::uuid ORDER BY created_at DESC LIMIT 1",
                businessType, businessId);
        return rows.isEmpty() ? null : rows.get(0);
    }
}
