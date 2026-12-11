package com.meis.saas.asset.controller;

import com.meis.saas.common.audit.EntityChangeLogService;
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
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * AST-DISP-FIN / AST-YK-01：外部/财务处置登记（手工录入；盘点完成不写台账，财务处置后留痕并改状态）。
 * 金蝶双向同步另议（BACKLOG-AST-DISP-FIN-01 / KD-01）。
 */
@RestController
@RequestMapping("/api/asset/external-disposition")
@RequiredArgsConstructor
public class ExternalAssetDispositionController {
    private static final String TABLE = "external_asset_disposition";

    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;

    /** AST-UI-29：设备编码/报废单号/科室/处置时间筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(value = "disposition_type", required = false) String dispositionType,
            @RequestParam(value = "sync_status", required = false) String syncStatus,
            @RequestParam(value = "device_id", required = false) String deviceId,
            @RequestParam(value = "device_code", required = false) String deviceCode,
            @RequestParam(value = "scrap_no", required = false) String scrapNo,
            @RequestParam(value = "dept_id", required = false) String deptId,
            @RequestParam(value = "occurred_atFrom", required = false) String occurredAtFrom,
            @RequestParam(value = "occurred_atTo", required = false) String occurredAtTo) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "e"));
        List<Object> args = new ArrayList<>();
        if (hasText(deviceId)) {
            where.append(" AND e.device_id = ?::uuid ");
            args.add(deviceId.trim());
        }
        if (hasText(deviceCode)) {
            where.append(" AND e.device_code ILIKE ? ");
            args.add("%" + deviceCode.trim() + "%");
        }
        if (hasText(scrapNo)) {
            where.append(" AND e.scrap_no ILIKE ? ");
            args.add("%" + scrapNo.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "e.dept_id", deptId);
        if (hasText(occurredAtFrom)) {
            where.append(" AND e.occurred_at::date >= ?::date ");
            args.add(occurredAtFrom.trim());
        }
        if (hasText(occurredAtTo)) {
            where.append(" AND e.occurred_at::date <= ?::date ");
            args.add(occurredAtTo.trim());
        }
        FilterCsvSupport.appendStrIn(where, args, "e.disposition_type", dispositionType);
        FilterCsvSupport.appendStrIn(where, args, "e.sync_status", syncStatus);
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (e.device_code ILIKE ? OR e.device_name ILIKE ? OR e.external_ref ILIKE ?"
                    + " OR e.scrap_no ILIKE ? OR e.disposition_type_label ILIKE ? OR e.remark ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        DataScopeHelper.append(where, args, jdbc, "e.created_by",
                "(SELECT dept_id FROM medical_device md WHERE md.id = e.device_id)");
        String from = " FROM external_asset_disposition e ";
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        int offset = (query.getPage() - 1) * query.getSize();
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.getSize());
        pageArgs.add(offset);
        var rows = jdbc.queryForList(
                "SELECT e.* " + from + where
                        + " ORDER BY COALESCE(e.occurred_at, e.created_at) DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return Result.ok(new PageResult<>(rows, total != null ? total : 0L, query.getPage(), query.getSize()));
    }

    @GetMapping("/by-device/{deviceId}")
    public Result<List<Map<String, Object>>> byDevice(@PathVariable UUID deviceId) {
        return Result.ok(jdbc.queryForList("""
                SELECT * FROM external_asset_disposition
                WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null)
                + " ORDER BY COALESCE(occurred_at, created_at) DESC NULLS LAST", deviceId));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(load(id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "asset", description = "保存外部资产处置")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        if (body.get("device_id") == null || body.get("device_id").toString().isBlank()) {
            throw new BizException(400, "请选择设备");
        }
        UUID deviceId = UUID.fromString(body.get("device_id").toString());
        var devices = jdbc.queryForList(
                "SELECT device_code, device_name, device_status, dept_id FROM medical_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), deviceId);
        if (devices.isEmpty()) throw new BizException(404, "设备不存在");

        boolean hasId = body.containsKey("id") && body.get("id") != null && !body.get("id").toString().isBlank();
        UUID id = hasId ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        Map<String, Object> before = hasId ? changeLog.loadRow(TABLE, id) : null;
        boolean exists = before != null && !before.isEmpty();

        String userId = TenantContext.getUserId();
        UUID actor = userId != null ? UUID.fromString(userId) : null;
        String actorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, actor);
        String code = Objects.toString(body.getOrDefault("device_code", devices.get(0).get("device_code")), null);
        String name = Objects.toString(body.getOrDefault("device_name", devices.get(0).get("device_name")), null);
        String source = Objects.toString(body.getOrDefault("source_system", "manual"), "manual");
        String type = Objects.toString(body.getOrDefault("disposition_type", "inventory_loss"), "inventory_loss");
        String typeLabel = resolveTypeLabel(type, body.get("disposition_type_label"));
        String syncStatus = Objects.toString(body.getOrDefault("sync_status", "synced"), "synced");
        String client = OpsClientChannel.of(body);
        Object scrapId = blankToNull(body.get("scrap_id"));
        String scrapNo = Objects.toString(body.get("scrap_no"), null);
        if (scrapId != null && (scrapNo == null || scrapNo.isBlank())) {
            var scraps = jdbc.queryForList(
                    "SELECT scrap_no FROM device_scrap WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "device_scrap", null), scrapId);
            if (!scraps.isEmpty()) scrapNo = Objects.toString(scraps.get(0).get("scrap_no"), null);
        }
        Object deptId = blankToNull(body.get("dept_id"));
        if (deptId == null) deptId = devices.get(0).get("dept_id");
        String deptName = Objects.toString(body.get("dept_name"), null);
        if ((deptName == null || deptName.isBlank()) && deptId != null) {
            var depts = jdbc.queryForList("SELECT dept_name FROM department WHERE id = ?::uuid", deptId);
            if (!depts.isEmpty()) deptName = Objects.toString(depts.get(0).get("dept_name"), null);
        }
        String voucherUrl = Objects.toString(body.get("voucher_url"), null);

        if (exists) {
            jdbc.update("""
                    UPDATE external_asset_disposition SET
                      device_id=?::uuid, device_code=?, device_name=?, source_system=?, external_ref=?,
                      disposition_type=?, disposition_type_label=?, amount=?, occurred_at=?,
                      sync_status=?, sync_message=?, remark=?,
                      scrap_id=?::uuid, scrap_no=?, dept_id=?::uuid, dept_name=?, voucher_url=?,
                      updated_by=?::uuid, updated_by_name=?, updated_at=NOW()
                    WHERE id=?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                    deviceId, code, name, source, body.get("external_ref"), type, typeLabel,
                    body.get("amount"), body.get("occurred_at"), syncStatus, body.get("sync_message"),
                    body.get("remark"), scrapId, scrapNo, deptId, deptName, voucherUrl, actor, actorName, id);
            SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "update_channel");
            Map<String, Object> after = load(id);
            changeLog.recordUpdate(TABLE, id, before, after, client);
            applyLedgerStatus(deviceId, type, client);
            return Result.ok(after);
        }

        jdbc.update("""
                INSERT INTO external_asset_disposition
                (id, device_id, device_code, device_name, source_system, external_ref, disposition_type,
                 disposition_type_label, amount, occurred_at, sync_status, sync_message, remark,
                 scrap_id, scrap_no, dept_id, dept_name, voucher_url,
                 created_by, created_by_name)
                VALUES (?::uuid,?::uuid,?,?,?,?,?,?,?,?,?,?,?,?::uuid,?,?::uuid,?,?,?::uuid,?)
                """, id, deviceId, code, name, source, body.get("external_ref"), type, typeLabel,
                body.get("amount"), body.get("occurred_at"), syncStatus, body.get("sync_message"),
                body.get("remark"), scrapId, scrapNo, deptId, deptName, voucherUrl, actor, actorName);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "create_channel");
        Map<String, Object> after = load(id);
        changeLog.recordCreate(TABLE, id, after, client);
        applyLedgerStatus(deviceId, type, client);
        return Result.ok(after);
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "删除外部资产处置")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> before = changeLog.loadRow(TABLE, id);
        if (before == null || before.isEmpty()) throw new BizException(404, "not found");
        String client = OpsClientChannel.of(body);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(), "delete_channel");
        int n = SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(), client);
        if (n == 0) throw new BizException(404, "not found");
        changeLog.recordDelete(TABLE, id, before, client);
        // 删除记录不回滚台账状态（避免误恢复已核销设备）
        return Result.ok();
    }

    /**
     * AST-YK-01：财务处置登记后按类型改台账状态；盘点完成本身不写台账。
     * inventory_loss → 盘亏已核销；scrap → 已报废；其它类型仅留痕。
     */
    private void applyLedgerStatus(UUID deviceId, String dispositionType, String client) {
        String target = switch (Objects.toString(dispositionType, "")) {
            case "inventory_loss" -> "inventory_loss";
            case "scrap" -> "scrap";
            default -> null;
        };
        if (target == null) return;

        Map<String, Object> before = changeLog.loadRow("medical_device", deviceId);
        if (before == null || before.isEmpty()) return;
        String current = Objects.toString(before.get("device_status"), "");
        if (target.equals(current)) return;

        String userId = TenantContext.getUserId();
        if (userId != null) {
            jdbc.update("""
                    UPDATE medical_device
                    SET device_status = ?, updated_by = ?::uuid, updated_at = NOW()
                    WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                    target, UUID.fromString(userId), deviceId);
        } else {
            jdbc.update("""
                    UPDATE medical_device
                    SET device_status = ?, updated_at = NOW()
                    WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                    target, deviceId);
        }
        Map<String, Object> after = changeLog.loadRow("medical_device", deviceId);
        changeLog.recordUpdate("medical_device", deviceId, before, after, client);
    }

    private static String resolveTypeLabel(String type, Object rawLabel) {
        if (rawLabel != null && !rawLabel.toString().isBlank()) {
            return rawLabel.toString().trim();
        }
        return switch (Objects.toString(type, "")) {
            case "inventory_loss" -> "盘亏核销";
            case "scrap" -> "报废处置";
            case "transfer_out" -> "调出/转让";
            case "other" -> "其他财务处置";
            default -> "外部处置";
        };
    }

    private Map<String, Object> load(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM external_asset_disposition WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        return rows.get(0);
    }

    private static boolean hasText(String v) {
        return v != null && !v.isBlank();
    }

    private static Object blankToNull(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }
}
