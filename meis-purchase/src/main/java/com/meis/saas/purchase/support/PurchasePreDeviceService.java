package com.meis.saas.purchase.support;

import com.meis.saas.common.asset.DeviceStatusPeriodService;
import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.code.DeviceCodeGenerator;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.tenant.TenantContext;
import com.meis.saas.common.util.PinyinCodeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** PUR-PRELEDGER-01：验收预台账独立表与转正。 */
@Service
@RequiredArgsConstructor
public class PurchasePreDeviceService {
    private static final String TABLE = "purchase_pre_device";

    private final JdbcTemplate jdbc;
    private final PurchaseDocItemDeviceService itemDeviceService;
    private final DeviceCodeGenerator codeGenerator;
    private final EntityChangeLogService changeLog;
    private final PurchaseUnitSlotService unitSlotService;
    private final DeviceStatusPeriodService statusPeriodService;

    public PageResult<Map<String, Object>> page(PageQuery query, String status, String acceptanceId) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "p"));
        List<Object> args = new ArrayList<>();
        FilterCsvSupport.appendStrIn(where, args, "p.status", status);
        if (acceptanceId != null && !acceptanceId.isBlank()) {
            where.append(" AND p.acceptance_id = ?::uuid ");
            args.add(acceptanceId.trim());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append("""
                     AND (p.pre_no ILIKE ? OR p.device_name ILIKE ? OR p.brand ILIKE ?
                          OR p.model ILIKE ? OR p.serial_number ILIKE ? OR p.chain_no ILIKE ?)
                    """);
            for (int i = 0; i < 6; i++) args.add(kw);
        }
        DataScopeHelper.append(where, args, jdbc, "p.created_by", null);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM purchase_pre_device p" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT p.* FROM purchase_pre_device p
                """ + where + " ORDER BY p.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        com.meis.saas.common.persistence.ListAuditSupport.enrichAll(rows);
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_pre_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "预台账不存在");
        return rows.get(0);
    }

    public Map<String, Object> itemStatus(UUID acceptanceDeviceId) {
        Map<String, Object> out = new LinkedHashMap<>();
        int formal = itemDeviceService.countByItem("purchase_acceptance_device", acceptanceDeviceId);
        Integer pre = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_pre_device
                WHERE acceptance_device_id = ?::uuid AND status <> 'cancelled' AND status <> 'converted'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                Integer.class, acceptanceDeviceId);
        out.put("formal_link_count", formal);
        out.put("open_pre_count", pre == null ? 0 : pre);
        out.put("can_link_existing", formal == 0 && (pre == null || pre == 0));
        out.put("can_create_pre", formal == 0);
        return out;
    }

    @Transactional
    public Map<String, Object> createFromAcceptance(UUID acceptanceDeviceId, Map<String, Object> body) {
        if (acceptanceDeviceId == null) throw new BizException(400, "请指定验收设备明细");
        assertCanCreatePre(acceptanceDeviceId);
        Map<String, Object> accDev = loadAcceptanceDevice(acceptanceDeviceId);
        if (!"passed".equals(String.valueOf(accDev.get("line_accept_result")))) {
            throw new BizException(400, "仅验收合格的明细可生成预台账");
        }
        UUID acceptanceId = UUID.fromString(accDev.get("acceptance_id").toString());
        Map<String, Object> acc = loadAcceptance(acceptanceId);
        if ("failed".equals(String.valueOf(acc.get("acceptance_result")))) {
            throw new BizException(400, "整单不合格，不能生成预台账");
        }
        int qty = Math.max(1, toInt(accDev.get("quantity"), 1));
        String client = OpsClientChannel.of(body);
        UUID contractId = uuidOrNull(acc.get("contract_id"));
        UUID planId = null;
        String chainNo = str(acc.get("business_chain_no"));
        UUID supplierId = uuidOrNull(acc.get("supplier_id"));
        String supplierName = null;
        if (contractId != null) {
            var c = jdbc.queryForList(
                    "SELECT id, contract_code, project_id, supplier_id, business_chain_no FROM purchase_contract WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null),
                    contractId);
            if (!c.isEmpty()) {
                if (chainNo == null || chainNo.isBlank()) chainNo = str(c.get(0).get("business_chain_no"));
                if (supplierId == null) supplierId = uuidOrNull(c.get(0).get("supplier_id"));
                Object pjId = c.get(0).get("project_id");
                if (pjId != null) {
                    var pj = jdbc.queryForList(
                            "SELECT plan_id, business_chain_no FROM purchase_project WHERE id = ?::uuid"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null),
                            pjId.toString());
                    if (!pj.isEmpty()) {
                        if (pj.get(0).get("plan_id") != null) {
                            planId = UUID.fromString(pj.get(0).get("plan_id").toString());
                        }
                        if (chainNo == null || chainNo.isBlank()) chainNo = str(pj.get(0).get("business_chain_no"));
                    }
                }
            }
        }
        // TRACE-LINK：仍空则回退计划正式链号
        if ((chainNo == null || chainNo.isBlank()) && planId != null) {
            chainNo = PurchaseChainService.resolvePlanChainNo(jdbc, planId);
        }
        if (supplierName == null && supplierId != null) {
            var s = jdbc.queryForList(
                    "SELECT supplier_name FROM supplier WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "supplier", null), supplierId);
            if (!s.isEmpty()) supplierName = str(s.get(0).get("supplier_name"));
        }
        List<Map<String, Object>> created = new ArrayList<>();
        Object serial = body != null ? com.meis.saas.common.asset.SerialNumberSupport.normalize(body.get("serial_number")) : null;
        if (qty == 1) {
            com.meis.saas.common.asset.SerialNumberSupport.assertPreUnique(jdbc, serial, null);
        } else if (!com.meis.saas.common.asset.SerialNumberSupport.isPlaceholder(serial)) {
            throw new com.meis.saas.common.exception.BizException(400, "一次生成多台预台账时不能填写同一序列号");
        }
        for (int i = 0; i < qty; i++) {
            UUID id = UUID.randomUUID();
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, audit);
            String preNo = nextPreNo();
            jdbc.update("""
                    INSERT INTO purchase_pre_device (
                      id, pre_no, acceptance_id, acceptance_device_id, contract_id, plan_id, chain_no,
                      device_name, specification, brand, model, quantity, unit_price,
                      serial_number, udi_code, registration_no, supplier_id, supplier_name,
                      status, remark, created_by, created_by_name, is_deleted, create_channel
                    ) VALUES (
                      ?::uuid, ?, ?::uuid, ?::uuid, ?::uuid, ?::uuid, ?,
                      ?, ?, ?, ?, 1, ?,
                      ?, ?, ?, ?::uuid, ?,
                      'draft', ?, ?::uuid, ?, 0, ?
                    )
                    """,
                    id, preNo, acceptanceId, acceptanceDeviceId, contractId, planId, chainNo,
                    accDev.get("device_name"), accDev.get("specification"), accDev.get("brand"),
                    accDev.get("specification"),
                    accDev.get("unit_price"),
                    body != null ? com.meis.saas.common.asset.SerialNumberSupport.normalize(body.get("serial_number")) : null,
                    body != null ? blankToNull(body.get("udi_code")) : null,
                    body != null ? blankToNull(body.get("registration_no")) : null,
                    supplierId, supplierName,
                    body != null ? blankToNull(body.get("remark")) : null,
                    audit.get("created_by"), audit.get("created_by_name"), client);
            com.meis.saas.common.persistence.RecordModeSupport.stamp(jdbc, TABLE, id, body);
            Map<String, Object> row = get(id);
            changeLog.recordCreate(TABLE, id, row, client);
            created.add(row);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("created", created);
        out.put("count", created.size());
        return out;
    }

    @Transactional
    public Map<String, Object> submitReview(UUID id, Map<String, Object> body) {
        Map<String, Object> row = get(id);
        if (!"draft".equals(String.valueOf(row.get("status")))) {
            throw new BizException(400, "仅草稿可提交审核");
        }
        return updateStatus(id, "pending_review", body);
    }

    @Transactional
    public Map<String, Object> approve(UUID id, Map<String, Object> body) {
        Map<String, Object> row = get(id);
        if (!"pending_review".equals(String.valueOf(row.get("status")))) {
            throw new BizException(400, "仅待审核可审批通过");
        }
        return updateStatus(id, "approved", body);
    }

    @Transactional
    public Map<String, Object> reject(UUID id, Map<String, Object> body) {
        Map<String, Object> row = get(id);
        if (!"pending_review".equals(String.valueOf(row.get("status")))) {
            throw new BizException(400, "仅待审核可驳回");
        }
        return updateStatus(id, "draft", body);
    }

    @Transactional
    public Map<String, Object> cancel(UUID id, Map<String, Object> body) {
        Map<String, Object> row = get(id);
        if ("converted".equals(String.valueOf(row.get("status")))) {
            throw new BizException(400, "已转正不可作废");
        }
        if ("cancelled".equals(String.valueOf(row.get("status")))) {
            return row;
        }
        return updateStatus(id, "cancelled", body);
    }

    @Transactional
    public Map<String, Object> convert(UUID id, Map<String, Object> body) {
        Map<String, Object> pre = get(id);
        if (!"approved".equals(String.valueOf(pre.get("status")))) {
            throw new BizException(400, "仅审核通过的预台账可转正式台账");
        }
        String client = OpsClientChannel.of(body);
        UUID acceptanceDeviceId = uuidOrNull(pre.get("acceptance_device_id"));
        UUID acceptanceId = uuidOrNull(pre.get("acceptance_id"));
        UUID contractId = uuidOrNull(pre.get("contract_id"));
        String chainNo = str(pre.get("chain_no"));
        String deviceName = firstNonBlank(str(pre.get("device_name")), "未命名设备");
        CodeCtx codeCtx = resolveCodeContext(pre, body);
        String code = blankToNull(body != null ? body.get("device_code") : null);
        if (code != null) {
            if (codeGenerator.exists(code)) {
                throw new BizException(400, "设备编码已存在：" + code);
            }
        } else {
            code = codeGenerator.generate(
                    codeCtx.campusCode, codeCtx.buildingCode, codeCtx.deptCode,
                    codeCtx.countryCode, codeCtx.categoryCode);
        }
        String pinyin = PinyinCodeUtil.toShortCode(deviceName);
        com.meis.saas.common.asset.SerialNumberSupport.assertLedgerUnique(jdbc, pre.get("serial_number"), null);
        UUID deviceId = UUID.randomUUID();
        UUID userId = currentUserUuid();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
        jdbc.update("""
                INSERT INTO medical_device (
                  id, device_code, device_name, pinyin_code, brand, model, specification, serial_number,
                  dept_id, category_id, campus_id,
                  supplier_id, udi_di, registration_no, original_value, contract_price, contract_id,
                  device_status, remark, created_at, updated_at, created_by, created_by_name, updated_by,
                  create_channel, record_mode
                ) VALUES (
                  ?::uuid, ?, ?, ?, ?, ?, ?, ?,
                  ?::uuid, ?::uuid, ?::uuid,
                  ?::uuid, ?, ?, ?, ?, ?::uuid,
                  'normal', ?, NOW(), NOW(), ?::uuid, ?, ?::uuid,
                  ?, ?
                )
                """,
                deviceId, code, deviceName, pinyin,
                pre.get("brand"), firstNonBlank(str(pre.get("model")), str(pre.get("specification"))),
                pre.get("specification"), pre.get("serial_number"),
                codeCtx.deptId, codeCtx.categoryId, codeCtx.campusId,
                pre.get("supplier_id"), pre.get("udi_code"), pre.get("registration_no"),
                pre.get("unit_price"), pre.get("unit_price"), contractId,
                pre.get("remark"), userId, userName, userId,
                client, com.meis.saas.common.persistence.RecordModeSupport.resolve(body));
        Map<String, Object> device = jdbc.queryForList(
                "SELECT * FROM medical_device WHERE id = ?::uuid", deviceId).get(0);
        changeLog.recordCreate("medical_device", deviceId, device, client);
        statusPeriodService.ensureInitialPeriodIfMissing(deviceId);

        jdbc.update("""
                UPDATE purchase_pre_device SET
                  status='converted', convert_status='converted', device_id=?::uuid,
                  updated_at=NOW(), updated_by=?::uuid, updated_by_name=?,
                  update_channel=COALESCE(?, update_channel)
                WHERE id=?::uuid
                """, deviceId, userId, userName, client, id);

        if (acceptanceDeviceId != null && acceptanceId != null) {
            Map<String, Object> channel = body == null ? new LinkedHashMap<>() : new LinkedHashMap<>(body);
            channel.putIfAbsent("client", client);
            itemDeviceService.linkDevices("purchase_acceptance_device", acceptanceDeviceId,
                    List.of(deviceId), channel);
        }

        if (chainNo != null && !chainNo.isBlank()) {
            backfillLifecycle(deviceId, code, deviceName, chainNo, client, userId, userName);
        }
        unitSlotService.autoBindConverted(id, deviceId, chainNo, client);
        return get(id);
    }

    private void backfillLifecycle(UUID deviceId, String deviceCode, String deviceName,
                                   String chainNo, String client, UUID userId, String userName) {
        var chains = jdbc.queryForList(
                "SELECT id FROM purchase_biz_chain WHERE chain_no = ?"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_biz_chain", null) + " LIMIT 1",
                chainNo);
        if (chains.isEmpty()) return;
        UUID chainId = UUID.fromString(chains.get(0).get("id").toString());
        Integer exists = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM device_lifecycle_link
                WHERE device_id = ?::uuid AND chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "device_lifecycle_link", null),
                Integer.class, deviceId, chainId);
        if (exists != null && exists > 0) return;
        UUID linkId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO device_lifecycle_link (
                  id, device_id, device_code, device_name, chain_id,
                  link_type, linked_at, remark, created_by, created_by_name, is_deleted, create_channel
                ) VALUES (
                  ?::uuid, ?::uuid, ?, ?, ?::uuid,
                  'backfill', NOW(), '预台账转正补关联', ?::uuid, ?, 0, ?
                )
                """, linkId, deviceId, deviceCode, deviceName, chainId, userId, userName, client);
    }

    private Map<String, Object> updateStatus(UUID id, String status, Map<String, Object> body) {
        String client = OpsClientChannel.of(body);
        UUID userId = currentUserUuid();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
        jdbc.update("""
                UPDATE purchase_pre_device SET
                  status=?, remark=COALESCE(?, remark),
                  updated_at=NOW(), updated_by=?::uuid, updated_by_name=?,
                  update_channel=COALESCE(?, update_channel)
                WHERE id=?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                status, body != null ? blankToNull(body.get("remark")) : null,
                userId, userName, client, id);
        return get(id);
    }

    public void assertCanCreatePre(UUID acceptanceDeviceId) {
        int formal = itemDeviceService.countByItem("purchase_acceptance_device", acceptanceDeviceId);
        if (formal > 0) {
            throw new BizException(400, "该验收明细已关联正式台账，不可再生成预台账");
        }
    }

    public void assertCanLinkExisting(UUID acceptanceDeviceId) {
        Integer pre = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_pre_device
                WHERE acceptance_device_id = ?::uuid
                  AND status IN ('draft','pending_review','approved')
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                Integer.class, acceptanceDeviceId);
        if (pre != null && pre > 0) {
            throw new BizException(400, "该验收明细已有未转正预台账，请先转正或作废后再关联已有台账");
        }
    }

    private Map<String, Object> loadAcceptanceDevice(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_acceptance_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", null), id);
        if (rows.isEmpty()) throw new BizException(404, "验收设备明细不存在");
        return rows.get(0);
    }

    private Map<String, Object> loadAcceptance(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_acceptance WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null), id);
        if (rows.isEmpty()) throw new BizException(404, "验收单不存在");
        return rows.get(0);
    }

    private String nextPreNo() {
        String day = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        String prefix = "YT-" + day;
        Integer maxSeq = jdbc.queryForObject("""
                SELECT MAX(CAST(RIGHT(pre_no, 4) AS INTEGER))
                FROM purchase_pre_device
                WHERE pre_no LIKE ? AND LENGTH(pre_no) = ?
                """, Integer.class, prefix + "%", prefix.length() + 4);
        int next = (maxSeq == null ? 0 : maxSeq) + 1;
        if (next > 9999) throw new BizException(400, "当日预台账单号已用尽");
        return prefix + String.format("%04d", next);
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

    private static UUID uuidOrNull(Object v) {
        if (v == null || v.toString().isBlank()) return null;
        try {
            return UUID.fromString(v.toString());
        } catch (Exception e) {
            return null;
        }
    }

    private static String str(Object v) {
        return v == null ? null : v.toString();
    }

    private static String blankToNull(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b;
    }

    private static int toInt(Object v, int def) {
        if (v == null) return def;
        if (v instanceof Number n) return Math.max(1, (int) Math.round(n.doubleValue()));
        try {
            return Math.max(1, (int) Math.round(Double.parseDouble(v.toString().trim())));
        } catch (Exception e) {
            return def;
        }
    }

    /** 从计划/验收上下文解析编码段与台账归属，避免全 0 兜底编码。 */
    private CodeCtx resolveCodeContext(Map<String, Object> pre, Map<String, Object> body) {
        CodeCtx ctx = new CodeCtx();
        if (body != null) {
            ctx.campusCode = blankToNull(body.get("campusCode"));
            ctx.buildingCode = blankToNull(body.get("buildingCode"));
            ctx.deptCode = blankToNull(body.get("deptCode"));
            ctx.countryCode = blankToNull(body.get("countryCode"));
            ctx.categoryCode = blankToNull(body.get("categoryCode"));
            ctx.deptId = uuidOrNull(body.get("dept_id"));
            ctx.categoryId = uuidOrNull(body.get("category_id"));
            ctx.campusId = uuidOrNull(body.get("campus_id"));
        }
        UUID planId = uuidOrNull(pre.get("plan_id"));
        if (planId == null) {
            UUID acceptanceId = uuidOrNull(pre.get("acceptance_id"));
            if (acceptanceId != null) {
                var acc = jdbc.queryForList(
                        "SELECT contract_id FROM purchase_acceptance WHERE id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null),
                        acceptanceId);
                if (!acc.isEmpty() && acc.get(0).get("contract_id") != null) {
                    var contracts = jdbc.queryForList(
                            "SELECT project_id FROM purchase_contract WHERE id = ?::uuid"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null),
                            acc.get(0).get("contract_id"));
                    if (!contracts.isEmpty() && contracts.get(0).get("project_id") != null) {
                        var projects = jdbc.queryForList(
                                "SELECT plan_id FROM purchase_project WHERE id = ?::uuid"
                                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null),
                                contracts.get(0).get("project_id"));
                        if (!projects.isEmpty()) planId = uuidOrNull(projects.get(0).get("plan_id"));
                    }
                }
            }
        }
        if (planId != null) {
            var plans = jdbc.queryForList(
                    "SELECT campus_id, dept_id, category_id FROM purchase_plan WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                    planId);
            if (!plans.isEmpty()) {
                if (ctx.campusId == null) ctx.campusId = uuidOrNull(plans.get(0).get("campus_id"));
                if (ctx.deptId == null) ctx.deptId = uuidOrNull(plans.get(0).get("dept_id"));
                if (ctx.categoryId == null) ctx.categoryId = uuidOrNull(plans.get(0).get("category_id"));
            }
        }
        if (ctx.campusCode == null && ctx.campusId != null) {
            var rows = jdbc.queryForList(
                    "SELECT campus_code FROM campus WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "campus", null), ctx.campusId);
            if (!rows.isEmpty()) ctx.campusCode = blankToNull(rows.get(0).get("campus_code"));
        }
        if (ctx.deptCode == null && ctx.deptId != null) {
            var rows = jdbc.queryForList(
                    "SELECT dept_code, campus_id, building_id FROM department WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "department", null), ctx.deptId);
            if (!rows.isEmpty()) {
                ctx.deptCode = blankToNull(rows.get(0).get("dept_code"));
                if (ctx.campusId == null) ctx.campusId = uuidOrNull(rows.get(0).get("campus_id"));
                UUID buildingId = uuidOrNull(rows.get(0).get("building_id"));
                if (ctx.buildingCode == null && buildingId != null) {
                    var b = jdbc.queryForList(
                            "SELECT building_code FROM building WHERE id = ?::uuid"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, "building", null), buildingId);
                    if (!b.isEmpty()) ctx.buildingCode = blankToNull(b.get(0).get("building_code"));
                }
            }
        }
        if (ctx.categoryCode == null && ctx.categoryId != null) {
            var rows = jdbc.queryForList(
                    "SELECT category_code FROM medical_device_category WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device_category", null),
                    ctx.categoryId);
            if (!rows.isEmpty()) {
                String cc = blankToNull(rows.get(0).get("category_code"));
                if (cc != null && cc.length() >= 2) ctx.categoryCode = cc.substring(cc.length() - 2);
                else ctx.categoryCode = cc;
            }
        }
        if (ctx.countryCode == null) ctx.countryCode = "0";
        return ctx;
    }

    private static final class CodeCtx {
        String campusCode;
        String buildingCode;
        String deptCode;
        String countryCode;
        String categoryCode;
        UUID campusId;
        UUID deptId;
        UUID categoryId;
    }
}
