package com.meis.saas.analytics.controller;

import com.meis.saas.analytics.service.PowerReadingQueryService;
import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import com.meis.saas.common.tenant.TenantContext;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/api/power/tag")
@RequiredArgsConstructor
public class PowerTagController {
    private static final String TAG_SELECT_BASE = """
            SELECT t.id, t.tag_code, t.tag_name, t.device_id, t.station_id,
                   t.rated_power, t.install_date, t.is_active, t.remark, t.created_at, t.updated_at,
            """;
    private static final String TAG_SELECT_JOINS = """
                   COALESCE(t.device_code, d.device_code) AS device_code,
                   COALESCE(t.device_name, d.device_name) AS device_name,
                   s.station_name, s.station_code,
                   d.specification, d.model, d.serial_number,
                   m.manufacturer_name, dept.dept_name,
                   d.standby_current_max_ma, d.standby_current_min_ma
            FROM power_tag t
            LEFT JOIN power_base_station s ON s.id = t.station_id
            LEFT JOIN medical_device d ON d.id = t.device_id
            LEFT JOIN manufacturer m ON m.id = d.manufacturer_id
            LEFT JOIN department dept ON dept.id = d.dept_id
            """;

    private final JdbcTemplate jdbc;
    private final PowerReadingQueryService readingQuery;
    private final DocChangeLogService docLog;

    private String tagSelect() {
        boolean hasChannel = TableColumnCache.hasColumn(jdbc, "power_tag", "create_channel");
        String channels = hasChannel
                ? " t.create_channel, t.update_channel, "
                : " CAST(NULL AS VARCHAR) AS create_channel, CAST(NULL AS VARCHAR) AS update_channel, ";
        return TAG_SELECT_BASE + channels + TAG_SELECT_JOINS;
    }

    /** PWR-UI-02：标签编码/名称/设备编码/基站/启用/安装日筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) Boolean activeOnly,
            @RequestParam(required = false) UUID stationId,
            @RequestParam(required = false) String station_id,
            @RequestParam(required = false) Boolean unboundOnly,
            @RequestParam(required = false) String tag_code,
            @RequestParam(required = false) String tag_name,
            @RequestParam(required = false) String device_code,
            @RequestParam(required = false) String is_active,
            @RequestParam(required = false) String install_dateFrom,
            @RequestParam(required = false) String install_dateTo) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "power_tag", "t"));
        List<Object> args = new ArrayList<>();
        if (Boolean.TRUE.equals(activeOnly)) {
            where.append(" AND t.is_active = true ");
        }
        if (Boolean.TRUE.equals(unboundOnly)) {
            where.append(" AND t.device_id IS NULL ");
        }
        if (stationId != null) {
            where.append(" AND t.station_id = ?::uuid ");
            args.add(stationId);
        }
        FilterCsvSupport.appendUuidIn(where, args, "t.station_id", station_id);
        if (tag_code != null && !tag_code.isBlank()) {
            where.append(" AND t.tag_code ILIKE ? ");
            args.add("%" + tag_code.trim() + "%");
        }
        if (tag_name != null && !tag_name.isBlank()) {
            where.append(" AND t.tag_name ILIKE ? ");
            args.add("%" + tag_name.trim() + "%");
        }
        if (device_code != null && !device_code.isBlank()) {
            where.append(" AND COALESCE(t.device_code, d.device_code) ILIKE ? ");
            args.add("%" + device_code.trim() + "%");
        }
        if (is_active != null && !is_active.isBlank()) {
            if ("true".equalsIgnoreCase(is_active.trim())) {
                where.append(" AND t.is_active = true ");
            } else if ("false".equalsIgnoreCase(is_active.trim())) {
                where.append(" AND t.is_active = false ");
            }
        }
        if (install_dateFrom != null && !install_dateFrom.isBlank()) {
            where.append(" AND t.install_date >= ?::date ");
            args.add(install_dateFrom.trim());
        }
        if (install_dateTo != null && !install_dateTo.isBlank()) {
            where.append(" AND t.install_date <= ?::date ");
            args.add(install_dateTo.trim());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append("""
                     AND (t.tag_code ILIKE ? OR t.tag_name ILIKE ? OR t.device_code ILIKE ?
                     OR d.device_name ILIKE ? OR d.specification ILIKE ? OR d.model ILIKE ?)
                    """);
            for (int i = 0; i < 6; i++) {
                args.add(kw);
            }
        }
        DataScopeHelper.append(where, args, jdbc, null, "d.dept_id");
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM power_tag t"
                + " LEFT JOIN medical_device d ON d.id = t.device_id" + where, Long.class, args.toArray());
        args.add(query.limit());
        args.add(query.offset());
        var rows = jdbc.queryForList(tagSelect() + where + " ORDER BY t.tag_code LIMIT ? OFFSET ?", args.toArray());
        return Result.ok(new PageResult<>(rows, total, query.getPage(), query.getSize()));
    }

    /** MOB-PWR-01：扫码精确匹配标签编码（仅未软删；软删视为不存在） */
    @GetMapping("/by-code/{tagCode}")
    public Result<Map<String, Object>> getByCode(@PathVariable String tagCode) {
        String code = tagCode == null ? "" : tagCode.trim();
        if (code.isEmpty()) {
            throw new BizException(400, "标签编码不能为空");
        }
        String where = " WHERE t.tag_code = ? " + SoftDeleteSupport.notDeletedClause(jdbc, "power_tag", "t");
        var rows = jdbc.queryForList(tagSelect() + where + " LIMIT 1", code);
        if (rows.isEmpty()) {
            throw new BizException(404, "标签不存在");
        }
        return Result.ok(rows.get(0));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        String where = " WHERE t.id = ?::uuid " + SoftDeleteSupport.notDeletedClause(jdbc, "power_tag", "t");
        var rows = jdbc.queryForList(tagSelect() + where, id);
        if (rows.isEmpty()) {
            throw new BizException(404, "not found");
        }
        return Result.ok(rows.get(0));
    }

    @GetMapping("/{id}/readings/page")
    public Result<PageResult<Map<String, Object>>> readingsPage(@PathVariable UUID id, PageQuery query,
            @RequestParam(required = false) LocalDateTime readAtFrom,
            @RequestParam(required = false) LocalDateTime readAtTo,
            @RequestParam(required = false, defaultValue = "desc") String sortOrder) {
        ensureTag(id);
        return Result.ok(readingQuery.pageByTag(id, query, readAtFrom, readAtTo, sortOrder));
    }

    @GetMapping("/{id}/readings/export")
    public void exportReadings(@PathVariable UUID id, HttpServletResponse response,
            @RequestParam(required = false) LocalDateTime readAtFrom,
            @RequestParam(required = false) LocalDateTime readAtTo,
            @RequestParam(required = false, defaultValue = "desc") String sortOrder) throws IOException {
        ensureTag(id);
        var rows = readingQuery.listByTagForExport(id, readAtFrom, readAtTo, sortOrder);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=tag_readings_" + id + ".csv");
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        try (PrintWriter w = response.getWriter()) {
            w.write('\ufeff');
            w.println("标签编码,基站编码,设备ID,设备编码,电流(mA),读取时间,插入时间");
            for (Map<String, Object> row : rows) {
                w.printf("%s,%s,%s,%s,%s,%s,%s%n",
                        csv(row.get("tag_code")),
                        csv(row.get("station_code")),
                        csv(row.get("device_id")),
                        csv(row.get("device_code")),
                        csv(row.get("current_ma")),
                        formatTime(row.get("read_at"), fmt),
                        formatTime(row.get("created_at"), fmt));
            }
        }
    }

    @GetMapping("/{id}/bind-log")
    public Result<List<Map<String, Object>>> bindLog(@PathVariable UUID id) {
        ensureTag(id);
        var rows = jdbc.queryForList("""
                SELECT id, tag_id, device_id, device_code, device_name, bound_at, unbound_at, operator_id, remark
                FROM power_tag_bind_log
                WHERE tag_id = ?::uuid
                ORDER BY bound_at DESC
                """, id);
        return Result.ok(rows);
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "power", description = "保存监测标签")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        UUID id = resolveTagId(body);
        boolean exists = tagExists(id);
        UUID oldDeviceId = null;
        String existingCode = null;
        if (exists) {
            var oldRows = jdbc.queryForList(
                    "SELECT device_id, tag_code FROM power_tag WHERE id = ?::uuid", id);
            if (!oldRows.isEmpty()) {
                oldDeviceId = parseUuidFromDb(oldRows.get(0).get("device_id"));
                existingCode = oldRows.get(0).get("tag_code") != null
                        ? oldRows.get(0).get("tag_code").toString() : null;
            }
        }
        normalizeTagCode(body);
        enforceTagCodeImmutable(exists, existingCode, body);
        fillDeviceInfo(body);
        UUID newDeviceId = parseUuid(body.get("device_id"));
        ensureDeviceAvailable(newDeviceId, id);
        normalizeTagName(body);
        String channel = OpsClientChannel.of(body);
        boolean hasCreate = TableColumnCache.hasColumn(jdbc, "power_tag", "create_channel");
        boolean hasUpdate = TableColumnCache.hasColumn(jdbc, "power_tag", "update_channel");
        if (exists) {
            String sql = """
                    UPDATE power_tag SET tag_code=?, tag_name=?, device_id=?::uuid, station_id=?::uuid,
                    device_code=?, device_name=?, rated_power=?, install_date=?, is_active=?, remark=?,
                    is_deleted=0, deleted_at=NULL, deleted_by=NULL, updated_at=NOW(), updated_by=?::uuid
                    """;
            List<Object> args = new ArrayList<>();
            args.add(body.get("tag_code"));
            args.add(body.get("tag_name"));
            args.add(body.get("device_id"));
            args.add(body.get("station_id"));
            args.add(body.get("device_code"));
            args.add(body.get("device_name"));
            args.add(body.get("rated_power"));
            args.add(body.get("install_date"));
            args.add(body.getOrDefault("is_active", true));
            args.add(body.get("remark"));
            args.add(TenantContext.getUserId());
            if (hasUpdate) {
                sql += ", update_channel=? ";
                args.add(channel);
            }
            sql += " WHERE id=?::uuid";
            args.add(id);
            int updated = jdbc.update(sql, args.toArray());
            if (updated == 0) {
                throw new BizException(404, "tag not found");
            }
        } else {
            List<String> cols = new ArrayList<>();
            cols.add("id");
            cols.add("tag_code");
            cols.add("tag_name");
            cols.add("device_id");
            cols.add("station_id");
            cols.add("device_code");
            cols.add("device_name");
            cols.add("rated_power");
            cols.add("install_date");
            cols.add("is_active");
            cols.add("remark");
            List<String> placeholders = new ArrayList<>();
            placeholders.add("?::uuid");
            placeholders.add("?");
            placeholders.add("?");
            placeholders.add("?::uuid");
            placeholders.add("?::uuid");
            placeholders.add("?");
            placeholders.add("?");
            placeholders.add("?");
            placeholders.add("?");
            placeholders.add("?");
            placeholders.add("?");
            List<Object> args = new ArrayList<>();
            args.add(id);
            args.add(body.get("tag_code"));
            args.add(body.get("tag_name"));
            args.add(body.get("device_id"));
            args.add(body.get("station_id"));
            args.add(body.get("device_code"));
            args.add(body.get("device_name"));
            args.add(body.get("rated_power"));
            args.add(body.get("install_date"));
            args.add(body.getOrDefault("is_active", true));
            args.add(body.get("remark"));
            if (hasCreate) {
                cols.add("create_channel");
                placeholders.add("?");
                args.add(channel);
            }
            if (hasUpdate) {
                cols.add("update_channel");
                placeholders.add("?");
                args.add(channel);
            }
            jdbc.update("INSERT INTO power_tag (" + String.join(", ", cols) + ") VALUES ("
                    + String.join(", ", placeholders) + ")", args.toArray());
        }
        recordBindChange(id, oldDeviceId, newDeviceId, body);
        docLog.event("power", "tag", id, Objects.toString(body.get("tag_code"), null),
                exists ? "update" : "create", channel, null);
        return get(id);
    }

    @PutMapping("/{id}/standby-limits")
    @Transactional
    @OperationLog(module = "power", description = "维护关联设备待机电流上下限")
    public Result<Map<String, Object>> updateStandbyLimits(@PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        ensureTag(id);
        var tagRows = jdbc.queryForList("SELECT device_id FROM power_tag WHERE id = ?::uuid", id);
        if (tagRows.isEmpty()) {
            throw new BizException(404, "not found");
        }
        UUID deviceId = parseUuidFromDb(tagRows.get(0).get("device_id"));
        if (deviceId == null) {
            throw new BizException(400, "tag has no linked device");
        }
        jdbc.update("""
                UPDATE medical_device SET standby_current_max_ma=?, standby_current_min_ma=?, updated_at=NOW()
                WHERE id=?::uuid
                """, body.get("standby_current_max_ma"), body.get("standby_current_min_ma"), deviceId);
        return get(id);
    }

    /** PWR-B-03：同一设备仅允许一个未软删标签绑定 */
    private void ensureDeviceAvailable(UUID deviceId, UUID tagId) {
        if (deviceId == null) {
            return;
        }
        String sql = """
                SELECT tag_code FROM power_tag
                WHERE device_id = ?::uuid AND id <> ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "power_tag", null) + " LIMIT 1";
        var rows = jdbc.queryForList(sql, deviceId, tagId);
        if (!rows.isEmpty()) {
            Object code = rows.get(0).get("tag_code");
            throw new BizException(400, "该设备已绑定标签 " + (code != null ? code : "") + "，请先解绑");
        }
    }

    private static void normalizeTagCode(Map<String, Object> body) {
        Object code = body.get("tag_code");
        if (code == null || code.toString().isBlank()) {
            throw new BizException(400, "请填写标签编码");
        }
        body.put("tag_code", code.toString().trim());
    }

    private static void enforceTagCodeImmutable(boolean exists, String existingCode, Map<String, Object> body) {
        if (!exists || existingCode == null || existingCode.isBlank()) {
            return;
        }
        String bodyCode = body.get("tag_code") != null ? body.get("tag_code").toString().trim() : "";
        if (!existingCode.equals(bodyCode)) {
            throw new BizException(400, "标签编码不可修改");
        }
    }

    private void recordBindChange(UUID tagId, UUID oldDeviceId, UUID newDeviceId, Map<String, Object> body) {
        if (deviceIdChanged(oldDeviceId, newDeviceId)) {
            if (oldDeviceId != null) {
                jdbc.update("""
                        UPDATE power_tag_bind_log SET unbound_at = NOW()
                        WHERE tag_id = ?::uuid AND device_id = ?::uuid AND unbound_at IS NULL
                        """, tagId, oldDeviceId);
            }
            if (newDeviceId != null) {
                insertBindLog(tagId, newDeviceId, body, body.get("bind_remark"));
            }
            return;
        }
        if (newDeviceId == null) {
            return;
        }
        Long active = jdbc.queryForObject("""
                SELECT COUNT(*) FROM power_tag_bind_log
                WHERE tag_id = ?::uuid AND device_id = ?::uuid AND unbound_at IS NULL
                """, Long.class, tagId, newDeviceId);
        if (active == null || active == 0) {
            insertBindLog(tagId, newDeviceId, body, "history-sync");
        }
    }

    private void insertBindLog(UUID tagId, UUID deviceId, Map<String, Object> body, Object remark) {
        UUID safeDeviceId = resolveExistingDeviceId(deviceId);
        String channel = OpsClientChannel.of(body);
        if (TableColumnCache.hasColumn(jdbc, "power_tag_bind_log", "create_channel")) {
            jdbc.update("""
                    INSERT INTO power_tag_bind_log (tag_id, device_id, device_code, device_name, remark, create_channel)
                    VALUES (?::uuid, ?::uuid, ?, ?, ?, ?)
                    """, tagId, safeDeviceId, body.get("device_code"), body.get("device_name"), remark, channel);
        } else {
            jdbc.update("""
                    INSERT INTO power_tag_bind_log (tag_id, device_id, device_code, device_name, remark)
                    VALUES (?::uuid, ?::uuid, ?, ?, ?)
                    """, tagId, safeDeviceId, body.get("device_code"), body.get("device_name"), remark);
        }
    }

    private UUID resolveExistingDeviceId(UUID deviceId) {
        if (deviceId == null) {
            return null;
        }
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM medical_device WHERE id = ?::uuid", Long.class, deviceId);
        if (count == null || count == 0) {
            return null;
        }
        return deviceId;
    }

    /** 优先按 tag_code 解析已有标签（含软删），避免编辑时 id 缺失导致误 INSERT。 */
    private UUID resolveTagId(Map<String, Object> body) {
        Object code = body.get("tag_code");
        if (code != null && !code.toString().isBlank()) {
            var rows = jdbc.queryForList(
                    "SELECT id FROM power_tag WHERE tag_code = ? ORDER BY is_deleted ASC, deleted_at NULLS FIRST LIMIT 1",
                    code.toString().trim());
            if (!rows.isEmpty()) {
                UUID existing = parseUuidFromDb(rows.get(0).get("id"));
                body.put("id", existing.toString());
                return existing;
            }
        }
        Object idRaw = body.get("id");
        if (idRaw != null && !idRaw.toString().isBlank()) {
            try {
                UUID parsed = UUID.fromString(idRaw.toString().trim());
                if (tagExists(parsed)) {
                    return parsed;
                }
            } catch (IllegalArgumentException ignored) {
                // 非 UUID 格式，走新建
            }
        }
        UUID newId = UUID.randomUUID();
        body.put("id", newId.toString());
        return newId;
    }

    private boolean tagExists(UUID id) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM power_tag WHERE id = ?::uuid", Long.class, id);
        return count != null && count > 0;
    }

    private static void normalizeTagName(Map<String, Object> body) {
        Object name = body.get("tag_name");
        Object code = body.get("tag_code");
        if (name == null || name.toString().isBlank()) {
            if (code != null && !code.toString().isBlank()) {
                body.put("tag_name", code.toString().trim());
            }
            return;
        }
        body.put("tag_name", name.toString().trim());
    }

    private static boolean deviceIdChanged(UUID oldId, UUID newId) {
        String oldKey = oldId == null ? "" : oldId.toString();
        String newKey = newId == null ? "" : newId.toString();
        return !oldKey.equals(newKey);
    }

    private static UUID parseUuidFromDb(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof UUID uuid) {
            return uuid;
        }
        String s = v.toString().trim();
        if (s.isEmpty()) {
            return null;
        }
        return UUID.fromString(s);
    }

    private void fillDeviceInfo(Map<String, Object> body) {
        Object deviceIdRaw = body.get("device_id");
        if (deviceIdRaw == null || deviceIdRaw.toString().isBlank()) {
            body.put("device_id", null);
            body.put("device_code", null);
            body.put("device_name", null);
            return;
        }
        UUID deviceId = UUID.fromString(deviceIdRaw.toString());
        var rows = jdbc.queryForList("""
                SELECT device_code, device_name
                FROM medical_device WHERE id = ?::uuid
                """, deviceId);
        if (!rows.isEmpty()) {
            var d = rows.get(0);
            body.put("device_id", deviceId.toString());
            body.put("device_code", d.get("device_code"));
            body.put("device_name", d.get("device_name"));
        } else {
            throw new BizException(400, "关联设备不存在，请重新选择");
        }
    }

    private void ensureTag(UUID id) {
        String sql = "SELECT COUNT(*) FROM power_tag WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, "power_tag", null);
        if (jdbc.queryForObject(sql, Long.class, id) == 0) {
            throw new BizException(404, "not found");
        }
    }

    private static UUID parseUuid(Object v) {
        if (v == null || v.toString().isBlank()) {
            return null;
        }
        return UUID.fromString(v.toString());
    }

    private static String csv(Object v) {
        if (v == null) {
            return "";
        }
        String s = v.toString();
        if (s.contains(",") || s.contains("\"")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private static String formatTime(Object v, DateTimeFormatter fmt) {
        if (v == null) {
            return "";
        }
        if (v instanceof java.sql.Timestamp ts) {
            return ts.toLocalDateTime().format(fmt);
        }
        if (v instanceof LocalDateTime ldt) {
            return ldt.format(fmt);
        }
        return v.toString();
    }
}
