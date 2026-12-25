package com.meis.saas.asset.controller;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.persistence.DetailLineUpsertSupport;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import com.meis.saas.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/asset/inventory")
@RequiredArgsConstructor
public class InventoryCheckController {
    private static final String UUID_PATH =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final JdbcTemplate jdbc;
    private final DocChangeLogService docLog;

    /** AST-UI-14：按设备查盘点参与记录 */
    @GetMapping("/by-device/{deviceId}")
    public Result<List<Map<String, Object>>> byDevice(@PathVariable UUID deviceId) {
        return Result.ok(jdbc.queryForList("""
                SELECT c.id, c.check_no, c.check_name, c.check_type, c.status, c.audit_status,
                       c.dept_id, dept.dept_name, i.id AS item_id, i.check_date, i.is_found, i.is_matched,
                       i.actual_location, i.condition_status
                FROM inventory_check_item i
                INNER JOIN inventory_check c ON c.id = i.check_id
                LEFT JOIN department dept ON dept.id = c.dept_id
                WHERE i.device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", "c")
                + " ORDER BY COALESCE(i.check_date, c.created_at) DESC NULLS LAST", deviceId));
    }

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query,
            @RequestParam(required = false) String audit_status,
            @RequestParam(required = false) String dept_id,
            @RequestParam(required = false) String campus_id,
            @RequestParam(required = false) String check_no,
            @RequestParam(required = false) String start_dateFrom,
            @RequestParam(required = false) String start_dateTo,
            @RequestParam(required = false) String check_type,
            @RequestParam(required = false) String status) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            where.append(" AND (check_no ILIKE ? OR check_name ILIKE ?) ");
            String kw = "%" + query.getKeyword() + "%";
            args.add(kw);
            args.add(kw);
        }
        if (check_no != null && !check_no.isBlank()) {
            where.append(" AND check_no ILIKE ? ");
            args.add("%" + check_no.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "dept_id", dept_id);
        FilterCsvSupport.appendUuidIn(where, args, "campus_id", campus_id);
        if (start_dateFrom != null && !start_dateFrom.isBlank()) {
            where.append(" AND start_date >= ?::date ");
            args.add(start_dateFrom.trim());
        }
        if (start_dateTo != null && !start_dateTo.isBlank()) {
            where.append(" AND start_date <= ?::date ");
            args.add(start_dateTo.trim());
        }
        FilterCsvSupport.appendStrIn(where, args, "audit_status", audit_status);
        FilterCsvSupport.appendStrIn(where, args, "check_type", check_type);
        FilterCsvSupport.appendStrIn(where, args, "status", status);
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", null));
        // SYS-B-02：self=制单人；dept/custom=盘点科室
        DataScopeHelper.append(where, args, jdbc, "created_by", "dept_id");
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_check" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList(
                "SELECT * FROM inventory_check" + where + " ORDER BY created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        enrichDeptNames(rows);
        com.meis.saas.common.persistence.ListAuditSupport.enrichAll(rows);
        return Result.ok(PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize()));
    }

    /** 列表一次查出科室编码/名称，避免逐行补全。 */
    private void enrichDeptNames(List<Map<String, Object>> rows) {
        if (rows == null || rows.isEmpty()) return;
        List<String> ids = rows.stream()
                .map(r -> r.get("dept_id"))
                .filter(Objects::nonNull)
                .map(Object::toString)
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();
        if (ids.isEmpty()) return;
        String ph = String.join(",", Collections.nCopies(ids.size(), "?::uuid"));
        var depts = jdbc.queryForList(
                "SELECT id, dept_code, dept_name FROM department WHERE id IN (" + ph + ")"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "department", null),
                ids.toArray());
        Map<String, Map<String, Object>> byId = new HashMap<>();
        for (Map<String, Object> d : depts) {
            byId.put(String.valueOf(d.get("id")), d);
        }
        for (Map<String, Object> row : rows) {
            Object deptId = row.get("dept_id");
            if (deptId == null) continue;
            Map<String, Object> d = byId.get(deptId.toString());
            if (d == null) continue;
            row.put("dept_code", d.get("dept_code"));
            row.put("dept_name", d.get("dept_name"));
        }
    }

    /** AST-UI-07 / BACKLOG-AST-07：科室盘点报表明细（按盘点单） */
    @GetMapping("/report")
    public Result<List<Map<String, Object>>> report(
            @RequestParam(required = false) Integer checkYear,
            @RequestParam(required = false) String deptId,
            @RequestParam(required = false) String checkType,
            @RequestParam(required = false) String status) {
        ReportFilter f = buildReportFilter(checkYear, deptId, checkType, status);
        String sql = """
                SELECT c.id, c.check_no, c.check_name, c.check_year, c.check_type, c.dept_id,
                       dept.dept_code, dept.dept_name, c.status, c.audit_status,
                       c.total_count, c.checked_count, c.matched_count, c.mismatch_count, c.missing_count,
                       c.start_date, c.end_date, c.actual_end_at, c.created_at
                FROM inventory_check c
                LEFT JOIN department dept ON dept.id = c.dept_id
                """ + f.where + """
                 ORDER BY c.check_year DESC NULLS LAST, c.created_at DESC NULLS LAST LIMIT 500
                """;
        return Result.ok(jdbc.queryForList(sql, f.args.toArray()));
    }

    /** AST-UI-33：盘点报表按科室汇总 */
    @GetMapping("/report/dept-summary")
    public Result<List<Map<String, Object>>> reportDeptSummary(
            @RequestParam(required = false) Integer checkYear,
            @RequestParam(required = false) String deptId,
            @RequestParam(required = false) String checkType,
            @RequestParam(required = false) String status) {
        ReportFilter f = buildReportFilter(checkYear, deptId, checkType, status);
        String sql = """
                SELECT COALESCE(c.dept_id::text, '__none__') AS id,
                       c.dept_id,
                       COALESCE(MAX(dept.dept_code), '') AS dept_code,
                       COALESCE(MAX(dept.dept_name), '未分配科室') AS dept_name,
                       COUNT(*)::bigint AS check_count,
                       COALESCE(SUM(c.total_count), 0)::bigint AS total_count,
                       COALESCE(SUM(c.checked_count), 0)::bigint AS checked_count,
                       COALESCE(SUM(c.matched_count), 0)::bigint AS matched_count,
                       COALESCE(SUM(c.mismatch_count), 0)::bigint AS mismatch_count,
                       COALESCE(SUM(c.missing_count), 0)::bigint AS missing_count
                FROM inventory_check c
                LEFT JOIN department dept ON dept.id = c.dept_id
                """ + f.where + """
                 GROUP BY c.dept_id
                 ORDER BY MAX(dept.dept_code) NULLS LAST, MAX(dept.dept_name) NULLS LAST
                 LIMIT 500
                """;
        return Result.ok(jdbc.queryForList(sql, f.args.toArray()));
    }

    private ReportFilter buildReportFilter(Integer checkYear, String deptId, String checkType, String status) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", "c"));
        List<Object> args = new ArrayList<>();
        if (checkYear != null) {
            where.append(" AND c.check_year = ? ");
            args.add(checkYear);
        }
        if (deptId != null && !deptId.isBlank()) {
            where.append(" AND c.dept_id = ?::uuid ");
            args.add(deptId);
        }
        if (checkType != null && !checkType.isBlank()) {
            where.append(" AND c.check_type = ? ");
            args.add(checkType.trim());
        }
        if (status != null && !status.isBlank()) {
            FilterCsvSupport.appendStrIn(where, args, "c.status", status);
        }
        DataScopeHelper.append(where, args, jdbc, "c.created_by", "c.dept_id");
        return new ReportFilter(where.toString(), args);
    }

    private record ReportFilter(String where, List<Object> args) {}

    @GetMapping("/devices/candidates")
    public Result<PageResult<Map<String, Object>>> candidateDevices(
            PageQuery query,
            @RequestParam(required = false) String deptId,
            @RequestParam(required = false) String campusId,
            @RequestParam(required = false) String checkId,
            @RequestParam(required = false) List<String> excludeIds,
            @RequestParam(required = false) String deviceCode,
            @RequestParam(required = false) String deviceName,
            @RequestParam(required = false) String specification,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) String serialNumber,
            @RequestParam(required = false) String powerTagCode,
            @RequestParam(required = false) String deviceStatus,
            @RequestParam(value = "enable_dateFrom", required = false) String enableDateFrom,
            @RequestParam(value = "enable_dateTo", required = false) String enableDateTo) {
        StringBuilder from = new StringBuilder("""
                FROM medical_device d
                """);
        from.append(com.meis.saas.common.asset.DeviceLedgerSelectSupport.relatedJoins("d"));
        from.append("""
                WHERE d.is_active = true
                """);
        from.append(SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "d"));
        List<Object> args = new ArrayList<>();
        if (deptId != null && !deptId.isBlank()) {
            from.append(" AND d.dept_id = ?::uuid ");
            args.add(deptId);
        }
        if (campusId != null && !campusId.isBlank()) {
            from.append(" AND d.campus_id = ?::uuid ");
            args.add(campusId);
        }
        if (checkId != null && !checkId.isBlank()) {
            from.append("""
                     AND d.id NOT IN (
                         SELECT device_id FROM inventory_check_item
                         WHERE check_id = ?::uuid AND device_id IS NOT NULL
                    """);
            from.append(SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", null));
            from.append(")");
            args.add(checkId);
        }
        List<String> excludes = excludeIds == null ? List.of()
                : excludeIds.stream().filter(id -> id != null && !id.isBlank()).distinct().toList();
        if (!excludes.isEmpty()) {
            from.append(" AND d.id NOT IN (");
            from.append(String.join(",", Collections.nCopies(excludes.size(), "?::uuid")));
            from.append(") ");
            args.addAll(excludes);
        }
        appendIlike(from, args, "d.device_code", deviceCode);
        if (deviceName != null && !deviceName.isBlank()) {
            String like = "%" + deviceName.trim() + "%";
            from.append(" AND (d.device_name ILIKE ? OR COALESCE(d.pinyin_code, '') ILIKE ?) ");
            args.add(like);
            args.add(like);
        }
        appendIlike(from, args, "d.specification", specification);
        appendIlike(from, args, "d.model", model);
        appendIlike(from, args, "d.serial_number", serialNumber);
        appendIlike(from, args, "pt.tag_code", powerTagCode);
        if (deviceStatus != null && !deviceStatus.isBlank()) {
            from.append(" AND d.device_status = ? ");
            args.add(deviceStatus.trim());
        }
        appendDateGe(from, args, "d.enable_date", enableDateFrom);
        appendDateLe(from, args, "d.enable_date", enableDateTo);
        // SYS-B-02：候选设备对齐台账科室范围
        DataScopeHelper.append(from, args, jdbc, null, "d.dept_id");

        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from, Long.class, args.toArray());
        String orderBy = buildCandidateOrderBy(query);
        String select = """
                SELECT d.id, d.device_code, d.device_name, d.dept_id, d.campus_id, d.location_detail,
                       dept.dept_name,
                """ + com.meis.saas.common.asset.DeviceLedgerSelectSupport.SELECT_FIELDS;
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList(
                select + from + orderBy + " LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return Result.ok(PageResult.of(rows, total != null ? total : 0, query.getPage(), query.limit()));
    }

    private static String buildCandidateOrderBy(PageQuery query) {
        String sortBy = query.getSortBy();
        String sortOrder = query.getSortOrder();
        if (sortBy == null || sortBy.isBlank() || sortOrder == null || sortOrder.isBlank()) {
            return " ORDER BY d.device_code ASC";
        }
        String dir = "desc".equalsIgnoreCase(sortOrder) ? "DESC" : "ASC";
        String column = switch (sortBy) {
            case "device_code" -> "d.device_code";
            case "device_name" -> "d.device_name";
            case "brand" -> "d.brand";
            case "specification" -> "d.specification";
            default -> null;
        };
        if (column == null) {
            return " ORDER BY d.device_code ASC";
        }
        return " ORDER BY " + column + " " + dir + " NULLS LAST, d.device_code ASC";
    }

    private static void appendIlike(StringBuilder sql, List<Object> args, String column, String value) {
        if (value == null || value.isBlank()) return;
        sql.append(" AND ").append(column).append(" ILIKE ? ");
        args.add("%" + value.trim() + "%");
    }

    private static void appendDateGe(StringBuilder sql, List<Object> args, String column, String value) {
        if (value == null || value.isBlank()) return;
        sql.append(" AND ").append(column).append(" >= ?::date ");
        args.add(value.trim());
    }

    private static void appendDateLe(StringBuilder sql, List<Object> args, String column, String value) {
        if (value == null || value.isBlank()) return;
        sql.append(" AND ").append(column).append(" <= ?::date ");
        args.add(value.trim());
    }

    @GetMapping("/{id:" + UUID_PATH + "}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM inventory_check WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        Map<String, Object> t = rows.get(0);
        enrichDeptNames(List.of(t));
        t.put("items", jdbc.queryForList("""
                SELECT i.*,
                       dept.dept_name,
                """ + com.meis.saas.common.asset.DeviceLedgerSelectSupport.SELECT_FIELDS + """
                FROM inventory_check_item i
                """ + com.meis.saas.common.asset.DeviceLedgerSelectSupport.joins("i.device_id") + """
                WHERE i.check_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", "i")
                + " ORDER BY i.device_code", id));
        return Result.ok(t);
    }

    @GetMapping("/{id:" + UUID_PATH + "}/reprint-items")
    public Result<List<Map<String, Object>>> reprintItems(@PathVariable UUID id) {
        assertExists(id);
        return Result.ok(jdbc.queryForList("""
                SELECT i.id, i.check_id, i.device_id, i.device_code, i.device_name,
                       i.need_reprint_label, i.label_printed, i.label_print_count,
                       d.specification, d.model, d.serial_number, d.dept_id,
                       d.enable_date, d.acceptance_date, d.purchase_date
                FROM inventory_check_item i
                INNER JOIN medical_device d ON d.id = i.device_id
                WHERE i.check_id = ?::uuid AND i.need_reprint_label = TRUE
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", "i")
                + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "d")
                + " ORDER BY i.device_code", id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "asset", description = "保存盘点任务")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        UUID id = body.containsKey("id") && body.get("id") != null && !body.get("id").toString().isBlank()
                ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        boolean exists = !jdbc.queryForList(
                "SELECT 1 FROM inventory_check WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", null), id).isEmpty();
        String userId = TenantContext.getUserId();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) body.getOrDefault("items", List.of());
        String checkerName = firstNonBlank(body.get("checker_name"), resolveUserName(asIdString(body.get("checker_id"))));
        String supervisorName = firstNonBlank(body.get("supervisor_name"), resolveUserName(asIdString(body.get("supervisor_id"))));

        if (exists) {
            assertMutable(id);
            jdbc.update("""
                UPDATE inventory_check SET check_name=?, check_year=?, check_type=?, campus_id=?::uuid, dept_id=?::uuid,
                warehouse_id=?::uuid, start_date=?, end_date=?, checker_id=?::uuid, checker_name=COALESCE(?, checker_name),
                supervisor_id=?::uuid, supervisor_name=COALESCE(?, supervisor_name), remark=?, total_count=?, updated_at=NOW()
                WHERE id=?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", null),
                    body.get("check_name"), body.get("check_year"), body.get("check_type"), body.get("campus_id"),
                    body.get("dept_id"), body.get("warehouse_id"), body.get("start_date"), body.get("end_date"),
                    body.get("checker_id"), checkerName, body.get("supervisor_id"), supervisorName,
                    body.get("remark"), items.size(), id);
        } else {
            Map<String, Object> audit = new LinkedHashMap<>(body);
            SoftDeleteSupport.applyInsertAudit(jdbc, "inventory_check", audit);
            jdbc.update("""
                INSERT INTO inventory_check (id, check_no, check_name, check_year, check_type, campus_id, dept_id,
                warehouse_id, start_date, end_date, checker_id, checker_name, supervisor_id, supervisor_name,
                status, audit_status, total_count, created_by, created_by_name, is_deleted)
                VALUES (?::uuid,?,?,?,?,?::uuid,?::uuid,?::uuid,?,?,?::uuid,?,?::uuid,?,?,?,?,?::uuid,?,0)
                """, id, body.getOrDefault("check_no", "IC" + System.currentTimeMillis()), body.get("check_name"),
                    body.get("check_year"), body.getOrDefault("check_type", "annual"), body.get("campus_id"),
                    body.get("dept_id"), body.get("warehouse_id"), body.get("start_date"), body.get("end_date"),
                    body.get("checker_id"), checkerName, body.get("supervisor_id"), supervisorName,
                    body.getOrDefault("status", "planning"),
                    body.getOrDefault("audit_status", "pending"), items.size(),
                    audit.get("created_by") != null ? audit.get("created_by")
                            : (userId != null ? UUID.fromString(userId) : null),
                    audit.get("created_by_name"));
        }

        String checkNo = jdbc.queryForList("SELECT check_no FROM inventory_check WHERE id = ?::uuid", id)
                .stream().findFirst().map(r -> {
                    Object v = r.get("check_no");
                    if (v == null) return null;
                    String s = String.valueOf(v).trim();
                    return s.isEmpty() ? null : s;
                }).orElse(null);
        upsertItems(id, checkNo, items);
        refreshCheckedCount(id);
        if (exists) {
            SoftDeleteSupport.applyChannels(jdbc, "inventory_check", id, body, "update_channel");
        } else {
            SoftDeleteSupport.applyChannels(jdbc, "inventory_check", id, body, "create_channel", "update_channel");
        }
        logInventory(id, exists ? "update" : "create", body, null);
        return get(id);
    }

    @DeleteMapping("/{id:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "asset", description = "删除盘点任务")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestParam(required = false) String client) {
        assertMutable(id);
        String checkNo = resolveCheckNo(id);
        softDeleteItemsNotIn(id, Set.of());
        int n = SoftDeleteSupport.softDelete(jdbc, "inventory_check", id.toString(), client);
        if (n == 0) throw new BizException(404, "not found");
        docLog.event("asset", "inventory", id, checkNo, "delete",
                OpsClientChannel.normalize(client), null);
        return Result.ok();
    }

    @PostMapping("/{id:" + UUID_PATH + "}/approve")
    @Transactional
    @OperationLog(module = "asset", description = "审核盘点任务")
    public Result<Map<String, Object>> approve(@PathVariable UUID id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        var rows = jdbc.queryForList(
                "SELECT audit_status FROM inventory_check WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        if ("approved".equals(String.valueOf(rows.get(0).get("audit_status")))) {
            throw new BizException(400, "盘点单已审核");
        }
        String userId = TenantContext.getUserId();
        UUID approver = userId != null ? UUID.fromString(userId) : null;
        String approverName = SoftDeleteSupport.resolveUserDisplayName(jdbc, approver);
        jdbc.update("""
                UPDATE inventory_check
                SET audit_status = 'approved', approved_by = ?::uuid, approved_by_name = ?,
                    approved_at = NOW(), updated_at = NOW()
                WHERE id = ?::uuid
                """, approver, approverName, id);
        SoftDeleteSupport.applyChannels(jdbc, "inventory_check", id, body, "audit_channel", "update_channel");
        logInventory(id, "approve", body, null);
        return get(id);
    }

    @PostMapping("/{id:" + UUID_PATH + "}/start")
    @OperationLog(module = "asset", description = "开始盘点")
    public Result<Map<String, Object>> start(@PathVariable UUID id,
                                             @RequestBody(required = false) Map<String, Object> body) {
        jdbc.update("UPDATE inventory_check SET status = 'in_progress', actual_start_at = NOW(), updated_at = NOW() WHERE id = ?::uuid", id);
        SoftDeleteSupport.applyChannels(jdbc, "inventory_check", id, body, "update_channel");
        logInventory(id, "start", body, null);
        return get(id);
    }

    @PostMapping("/{id:" + UUID_PATH + "}/scan")
    @Transactional
    @OperationLog(module = "asset", description = "扫码盘点")
    public Result<Map<String, Object>> scan(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        assertMutable(id);
        Object deviceId = blankToNull(body.get("device_id"));
        String deviceCode = body.get("device_code") != null ? body.get("device_code").toString().trim() : "";
        String deviceName = body.get("device_name") != null ? body.get("device_name").toString() : null;
        if (deviceId == null && !deviceCode.isBlank()) {
            var devices = jdbc.queryForList(
                    "SELECT id, device_code, device_name FROM medical_device WHERE device_code = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null) + " LIMIT 2",
                    deviceCode);
            if (devices.isEmpty()) throw new BizException(404, "未找到设备：" + deviceCode);
            if (devices.size() > 1) throw new BizException(400, "设备编码匹配多条，请联系管理员");
            deviceId = devices.get(0).get("id");
            deviceCode = Objects.toString(devices.get(0).get("device_code"), deviceCode);
            deviceName = Objects.toString(devices.get(0).get("device_name"), deviceName);
        }
        if (deviceId == null) throw new BizException(400, "请提供设备或设备编码");

        var existing = jdbc.queryForList(
                "SELECT id FROM inventory_check_item WHERE check_id = ?::uuid AND device_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", null), id, deviceId);
        if (existing.isEmpty()) {
            throw new BizException(400, "该设备不在本盘点单明细中");
        }
        String userId = TenantContext.getUserId();
        String channel = OpsClientChannel.of(body);
        if (TableColumnCache.hasColumn(jdbc, "inventory_check_item", "update_channel")
                && TableColumnCache.hasColumn(jdbc, "inventory_check_item", "confirm_channel")) {
            jdbc.update("""
                    UPDATE inventory_check_item SET is_found = true,
                    actual_location = COALESCE(?, actual_location),
                    check_date = NOW(),
                    checker_id = COALESCE(?::uuid, checker_id),
                    update_channel = ?, confirm_channel = COALESCE(confirm_channel, ?)
                    WHERE check_id = ?::uuid AND device_id = ?::uuid
                    """, body.get("actual_location"), userId, channel, channel, id, deviceId);
        } else {
            jdbc.update("""
                    UPDATE inventory_check_item SET is_found = true,
                    actual_location = COALESCE(?, actual_location),
                    check_date = NOW(),
                    checker_id = COALESCE(?::uuid, checker_id)
                    WHERE check_id = ?::uuid AND device_id = ?::uuid
                    """, body.get("actual_location"), userId, id, deviceId);
        }
        if (TableColumnCache.hasColumn(jdbc, "inventory_check", "update_channel")) {
            jdbc.update("UPDATE inventory_check SET update_channel = ?, updated_at = NOW() WHERE id = ?::uuid",
                    channel, id);
        }
        refreshCheckedCount(id);
        return get(id);
    }

    @PatchMapping("/{id:" + UUID_PATH + "}/items/{itemId:" + UUID_PATH + "}")
    @Transactional
    @OperationLog(module = "asset", description = "更新盘点明细")
    public Result<Map<String, Object>> patchItem(@PathVariable UUID id, @PathVariable UUID itemId,
            @RequestBody Map<String, Object> body) {
        assertMutable(id);
        var rows = jdbc.queryForList(
                "SELECT * FROM inventory_check_item WHERE id = ?::uuid AND check_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", null), itemId, id);
        if (rows.isEmpty()) throw new BizException(404, "明细不存在");
        Map<String, Object> old = rows.get(0);
        int expected = body.containsKey("row_version")
                ? ((Number) body.get("row_version")).intValue()
                : ((Number) old.getOrDefault("row_version", 1)).intValue();

        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (body.containsKey("is_found")) {
            sets.add("is_found = ?");
            args.add(asBool(body.get("is_found")));
            if (asBool(body.get("is_found"))) {
                sets.add("check_date = COALESCE(check_date, NOW())");
            }
        }
        if (body.containsKey("need_reprint_label")) {
            sets.add("need_reprint_label = ?");
            args.add(asBool(body.get("need_reprint_label")));
        }
        if (body.containsKey("actual_location")) {
            sets.add("actual_location = ?");
            args.add(body.get("actual_location"));
        }
        if (sets.isEmpty()) throw new BizException(400, "无更新字段");
        SoftDeleteSupport.appendUpdateChannelFromBody(jdbc, "inventory_check_item", sets, args, body);
        if (body.containsKey("is_found") && asBool(body.get("is_found"))
                && TableColumnCache.hasColumn(jdbc, "inventory_check_item", "confirm_channel")) {
            sets.add("confirm_channel = COALESCE(confirm_channel, ?)");
            args.add(OpsClientChannel.of(body));
        }
        sets.add("row_version = COALESCE(row_version,1) + 1");
        sets.add("updated_at = NOW()");
        args.add(itemId);
        args.add(id);
        args.add(expected);
        int n = jdbc.update("UPDATE inventory_check_item SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid AND check_id = ?::uuid AND COALESCE(row_version,1)=?", args.toArray());
        if (n == 0) throw new BizException(409, "明细已被他人修改，请刷新后重试");
        if (TableColumnCache.hasColumn(jdbc, "inventory_check", "update_channel")) {
            jdbc.update("UPDATE inventory_check SET update_channel = ?, updated_at = NOW() WHERE id = ?::uuid",
                    OpsClientChannel.of(body), id);
        }
        refreshCheckedCount(id);
        logInventory(id, "patch_item", body, itemId.toString());
        return get(id);
    }

    /** App 离线回传：批量 upsert 明细；已审核拒绝。 */
    @PostMapping("/{id:" + UUID_PATH + "}/offline-sync")
    @Transactional
    @OperationLog(module = "asset", description = "离线盘点回传")
    public Result<Map<String, Object>> offlineSync(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        assertMutable(id);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = body.get("items") instanceof List<?> list
                ? (List<Map<String, Object>>) list : List.of();
        int ok = 0;
        List<Map<String, Object>> conflicts = new ArrayList<>();
        for (Map<String, Object> item : items) {
            if (item.get("id") == null) continue;
            UUID itemId = UUID.fromString(item.get("id").toString());
            try {
                Map<String, Object> patch = new LinkedHashMap<>();
                if (item.containsKey("is_found")) patch.put("is_found", item.get("is_found"));
                if (item.containsKey("need_reprint_label")) patch.put("need_reprint_label", item.get("need_reprint_label"));
                if (item.containsKey("actual_location")) patch.put("actual_location", item.get("actual_location"));
                if (item.containsKey("row_version")) patch.put("row_version", item.get("row_version"));
                boolean hasBiz = patch.containsKey("is_found") || patch.containsKey("need_reprint_label")
                        || patch.containsKey("actual_location");
                if (!hasBiz) continue;
                patch.put("client", body.get("client") != null ? body.get("client") : "app");
                patchItem(id, itemId, patch);
                ok++;
            } catch (BizException ex) {
                conflicts.add(Map.of("id", itemId.toString(), "message", ex.getMessage() != null ? ex.getMessage() : "冲突"));
            }
        }
        Map<String, Object> result = new LinkedHashMap<>(Objects.requireNonNull(get(id).getData()));
        result.put("synced", ok);
        result.put("conflicts", conflicts);
        logInventory(id, "offline_sync", body, "synced=" + ok);
        return Result.ok(result);
    }

    @PostMapping("/{id:" + UUID_PATH + "}/label/print")
    @Transactional
    @OperationLog(module = "asset", description = "盘点补打标签")
    public Result<Map<String, Object>> printLabels(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        var checks = jdbc.queryForList(
                "SELECT id, check_no FROM inventory_check WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", null), id);
        if (checks.isEmpty()) throw new BizException(404, "not found");
        String checkNo = Objects.toString(checks.get(0).get("check_no"), "");

        @SuppressWarnings("unchecked")
        List<Object> rawIds = body.get("item_ids") instanceof List<?> list ? (List<Object>) list : List.of();
        if (rawIds.isEmpty()) throw new BizException(400, "请选择要打印的明细");
        List<UUID> itemIds = rawIds.stream()
                .filter(Objects::nonNull)
                .map(v -> UUID.fromString(v.toString()))
                .distinct()
                .toList();

        String placeholders = String.join(",", Collections.nCopies(itemIds.size(), "?::uuid"));
        List<Object> qArgs = new ArrayList<>();
        qArgs.add(id);
        qArgs.addAll(itemIds);
        var items = jdbc.queryForList(
                "SELECT id, device_id, device_code, device_name FROM inventory_check_item"
                        + " WHERE check_id = ?::uuid AND id IN (" + placeholders + ")"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", null),
                qArgs.toArray());
        if (items.size() != itemIds.size()) throw new BizException(400, "部分明细不存在或不属于本盘点单");

        String template = body.get("template_code") != null ? body.get("template_code").toString() : "asset_sticker";
        String remark = body.get("remark") != null ? body.get("remark").toString() : null;
        String userId = TenantContext.getUserId();
        String printedByName = resolveUserName(userId);

        int printed = 0;
        for (Map<String, Object> item : items) {
            Object deviceId = item.get("device_id");
            if (deviceId == null) throw new BizException(400, "明细缺少设备，无法打印");
            String code = Objects.toString(item.get("device_code"), "").trim();
            if (code.isBlank()) {
                var d = jdbc.queryForList(
                        "SELECT device_code, device_name FROM medical_device WHERE id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), deviceId);
                if (d.isEmpty()) throw new BizException(404, "设备不存在");
                code = Objects.toString(d.get(0).get("device_code"), "");
                if (item.get("device_name") == null) item.put("device_name", d.get(0).get("device_name"));
            }
            if (code.isBlank()) throw new BizException(400, "设备编码为空，无法生成标签二维码");

            UUID logId = UUID.randomUUID();
            String channel = OpsClientChannel.of(body);
            if (TableColumnCache.hasColumn(jdbc, "device_label_print_log", "create_channel")) {
                jdbc.update("""
                        INSERT INTO device_label_print_log
                        (id, device_id, device_code, device_name, printed_by, printed_by_name, template_code,
                         biz_type, biz_id, biz_no, biz_item_id, remark, create_channel)
                        VALUES (?::uuid, ?::uuid, ?, ?, ?::uuid, ?, ?, 'inventory_check', ?::uuid, ?, ?::uuid, ?, ?)
                        """, logId, deviceId, code, item.get("device_name"), userId, printedByName, template,
                        id, checkNo, item.get("id"), remark, channel);
            } else {
                jdbc.update("""
                        INSERT INTO device_label_print_log
                        (id, device_id, device_code, device_name, printed_by, printed_by_name, template_code,
                         biz_type, biz_id, biz_no, biz_item_id, remark)
                        VALUES (?::uuid, ?::uuid, ?, ?, ?::uuid, ?, ?, 'inventory_check', ?::uuid, ?, ?::uuid, ?)
                        """, logId, deviceId, code, item.get("device_name"), userId, printedByName, template,
                        id, checkNo, item.get("id"), remark);
            }
            jdbc.update("""
                    UPDATE medical_device SET label_printed = TRUE, qr_code_url = ?, updated_at = NOW()
                    WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                    code, deviceId);
            jdbc.update("""
                    UPDATE inventory_check_item
                    SET need_reprint_label = FALSE, label_printed = TRUE,
                        label_print_count = COALESCE(label_print_count, 0) + 1
                    WHERE id = ?::uuid
                    """, item.get("id"));
            printed++;
        }
        logInventory(id, "label_print", body, "printed=" + printed);
        return Result.ok(Map.of("printed", printed, "check_id", id.toString(), "check_no", checkNo));
    }

    @PostMapping("/{id:" + UUID_PATH + "}/complete")
    @Transactional
    @OperationLog(module = "asset", description = "完成盘点")
    public Result<Map<String, Object>> complete(@PathVariable UUID id,
                                                @RequestBody(required = false) Map<String, Object> body) {
        assertExists(id);
        refreshDiffCounts(id);
        jdbc.update("""
                UPDATE inventory_check
                SET status = 'completed', actual_end_at = NOW(), updated_at = NOW()
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", null), id);
        SoftDeleteSupport.applyChannels(jdbc, "inventory_check", id, body, "update_channel");
        logInventory(id, "complete", body, null);
        return get(id);
    }

    /** 刷新盘实相符/不符/盘亏计数（仅差异展示；禁止写回台账，见 AST-YK-01） */
    private void refreshDiffCounts(UUID id) {
        jdbc.update("""
            UPDATE inventory_check SET
              checked_count = (
                SELECT COUNT(*) FROM inventory_check_item
                WHERE check_id = ?::uuid AND is_found = true
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", null) + """
              ),
              matched_count = (
                SELECT COUNT(*) FROM inventory_check_item
                WHERE check_id = ?::uuid AND is_found = true AND COALESCE(is_matched, true) = true
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", null) + """
              ),
              mismatch_count = (
                SELECT COUNT(*) FROM inventory_check_item
                WHERE check_id = ?::uuid AND is_found = true AND is_matched = false
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", null) + """
              ),
              missing_count = (
                SELECT COUNT(*) FROM inventory_check_item
                WHERE check_id = ?::uuid AND (is_found = false OR is_found IS NULL)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", null) + """
              ),
              updated_at = NOW()
            WHERE id = ?::uuid
            """, id, id, id, id, id);
    }

    private void upsertItems(UUID checkId, String checkNo, List<Map<String, Object>> items) {
        try {
        Set<UUID> keep = new LinkedHashSet<>();
        for (Map<String, Object> item : items) {
            UUID itemId = DetailLineUpsertSupport.resolveLineId(
                    jdbc, "inventory_check_item", "check_id", checkId, item.get("id"), item.get("device_id"));
            keep.add(itemId);
            boolean exists = !jdbc.queryForList(
                    "SELECT 1 FROM inventory_check_item WHERE id = ?::uuid AND check_id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", null),
                    itemId, checkId).isEmpty();
            boolean softDeleted = !exists && !jdbc.queryForList(
                    "SELECT 1 FROM inventory_check_item WHERE id = ?::uuid AND check_id = ?::uuid AND is_deleted = 1",
                    itemId, checkId).isEmpty();
            Boolean needReprint = item.containsKey("need_reprint_label")
                    ? asBool(item.get("need_reprint_label")) : null;
            String checkerId = asIdString(item.get("checker_id"));
            String checkerName = firstNonBlank(item.get("checker_name"), resolveUserName(checkerId));
            if (exists || softDeleted) {
                List<String> sets = new ArrayList<>();
                List<Object> args = new ArrayList<>();
                sets.add("check_no = COALESCE(?, check_no)");
                args.add(checkNo);
                sets.add("device_id = ?::uuid");
                args.add(blankToNull(item.get("device_id")));
                sets.add("device_code = ?");
                args.add(item.get("device_code"));
                sets.add("device_name = ?");
                args.add(item.get("device_name"));
                sets.add("serial_number = COALESCE(?, serial_number)");
                args.add(item.get("serial_number"));
                sets.add("expected_location = ?");
                args.add(item.get("expected_location"));
                sets.add("actual_location = ?");
                args.add(item.get("actual_location"));
                sets.add("is_found = ?");
                args.add(asBool(item.getOrDefault("is_found", false)));
                sets.add("is_matched = ?");
                args.add(asBool(item.getOrDefault("is_matched", false)));
                sets.add("condition_status = ?");
                args.add(item.get("condition_status"));
                sets.add("remark = ?");
                args.add(item.get("remark"));
                sets.add("need_reprint_label = COALESCE(?, need_reprint_label)");
                args.add(needReprint);
                sets.add("check_date = COALESCE(?, check_date)");
                args.add(item.get("check_date"));
                sets.add("checker_id = COALESCE(?::uuid, checker_id)");
                args.add(checkerId);
                sets.add("checker_name = COALESCE(?, checker_name)");
                args.add(checkerName);
                if (softDeleted) {
                    SoftDeleteSupport.appendRestoreSets(TableColumnCache.columns(jdbc, "inventory_check_item"), sets);
                }
                SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, "inventory_check_item"), sets, args);
                DetailLineUpsertSupport.appendRowVersionBump(jdbc, "inventory_check_item", sets);
                Integer expectedRv = DetailLineUpsertSupport.parseRowVersion(item.get("row_version"));
                String where = " WHERE id = ?::uuid AND check_id = ?::uuid";
                args.add(itemId);
                args.add(checkId);
                if (expectedRv != null) {
                    where += " AND COALESCE(row_version,1) = ?";
                    args.add(expectedRv);
                }
                int n = jdbc.update("UPDATE inventory_check_item SET " + String.join(", ", sets) + where, args.toArray());
                if (expectedRv != null && n == 0) {
                    throw new BizException(409, "明细已被他人修改，请刷新后重试");
                }
            } else {
                Map<String, Object> audit = new LinkedHashMap<>();
                SoftDeleteSupport.applyInsertAudit(jdbc, "inventory_check_item", audit);
                Object serial = item.get("serial_number");
                if ((serial == null || String.valueOf(serial).isBlank()) && blankToNull(item.get("device_id")) != null) {
                    var snRows = jdbc.queryForList(
                            "SELECT serial_number FROM medical_device WHERE id = ?::uuid"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                            item.get("device_id"));
                    if (!snRows.isEmpty()) serial = snRows.get(0).get("serial_number");
                }
                jdbc.update("""
                        INSERT INTO inventory_check_item (id, check_id, check_no, device_id, device_code, device_name,
                        serial_number, expected_location, actual_location, is_found, is_matched, need_reprint_label,
                        label_printed, label_print_count, condition_status, check_date, checker_id, checker_name,
                        remark, created_by, created_by_name, is_deleted)
                        VALUES (?::uuid,?::uuid,?,?::uuid,?,?,?,?,?,?,?,?,FALSE,0,?,?,?::uuid,?,?,?::uuid,?,0)
                        """, itemId, checkId, checkNo, blankToNull(item.get("device_id")), item.get("device_code"),
                        item.get("device_name"), serial, item.get("expected_location"), item.get("actual_location"),
                        asBool(item.getOrDefault("is_found", false)),
                        asBool(item.getOrDefault("is_matched", false)),
                        needReprint != null ? needReprint : false,
                        item.get("condition_status"), item.get("check_date"),
                        checkerId, checkerName, item.get("remark"),
                        audit.get("created_by"), audit.get("created_by_name"));
            }
        }
        softDeleteItemsNotIn(checkId, keep);
        } catch (RuntimeException e) {
            DetailLineUpsertSupport.rethrowDeviceUniqueConflict(e);
        }
    }

    private void softDeleteItemsNotIn(UUID checkId, Set<UUID> keep) {
        String sql = "SELECT id FROM inventory_check_item WHERE check_id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", null);
        List<Object> args = new ArrayList<>();
        args.add(checkId);
        if (!keep.isEmpty()) {
            String placeholders = String.join(",", Collections.nCopies(keep.size(), "?::uuid"));
            sql += " AND id NOT IN (" + placeholders + ")";
            args.addAll(keep);
        }
        for (Map<String, Object> row : jdbc.queryForList(sql, args.toArray())) {
            SoftDeleteSupport.softDelete(jdbc, "inventory_check_item", String.valueOf(row.get("id")));
        }
    }

    private void refreshCheckedCount(UUID id) {
        jdbc.update("""
            UPDATE inventory_check SET checked_count = (
                SELECT COUNT(*) FROM inventory_check_item WHERE check_id = ?::uuid AND is_found = true
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check_item", null) + """
            ), updated_at = NOW() WHERE id = ?::uuid
            """, id, id);
    }

    private void assertExists(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT 1 FROM inventory_check WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
    }

    private void assertMutable(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT audit_status FROM inventory_check WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "inventory_check", null), id);
        if (!rows.isEmpty() && "approved".equals(String.valueOf(rows.get(0).get("audit_status")))) {
            throw new BizException(400, "已审核的盘点单不可修改或删除");
        }
    }

    private void logInventory(UUID id, String event, Map<String, Object> body, String remark) {
        docLog.event("asset", "inventory", id, resolveCheckNo(id), event, OpsClientChannel.of(body), remark);
    }

    private String resolveCheckNo(UUID id) {
        var rows = jdbc.queryForList("SELECT check_no FROM inventory_check WHERE id = ?::uuid", id);
        if (rows.isEmpty() || rows.get(0).get("check_no") == null) return null;
        String s = String.valueOf(rows.get(0).get("check_no")).trim();
        return s.isEmpty() ? null : s;
    }

    private String resolveUserName(String userId) {
        if (userId == null || userId.isBlank()) return null;
        try {
            var rows = jdbc.queryForList(
                    "SELECT COALESCE(NULLIF(TRIM(real_name), ''), username) AS name FROM sys_user WHERE id = ?::uuid",
                    userId);
            if (!rows.isEmpty() && rows.get(0).get("name") != null) {
                return rows.get(0).get("name").toString();
            }
        } catch (Exception ignored) {
            // sys_user 可能暂不可用
        }
        return TenantContext.get() != null ? TenantContext.get().getUsername() : null;
    }

    private static Optional<UUID> parseUuid(Object value) {
        if (value == null) return Optional.empty();
        String s = value.toString().trim();
        if (s.isEmpty()) return Optional.empty();
        try {
            return Optional.of(UUID.fromString(s));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static boolean asBool(Object value) {
        if (value == null) return false;
        if (value instanceof Boolean b) return b;
        String s = value.toString().trim();
        return "true".equalsIgnoreCase(s) || "1".equals(s) || "yes".equalsIgnoreCase(s);
    }

    private static Object blankToNull(Object value) {
        if (value == null) return null;
        if (value instanceof String s && s.isBlank()) return null;
        return value;
    }

    private static String asIdString(Object value) {
        Object v = blankToNull(value);
        return v == null ? null : String.valueOf(v).trim();
    }

    private static String firstNonBlank(Object... values) {
        if (values == null) return null;
        for (Object v : values) {
            if (v == null) continue;
            String s = String.valueOf(v).trim();
            if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) return s;
        }
        return null;
    }
}
