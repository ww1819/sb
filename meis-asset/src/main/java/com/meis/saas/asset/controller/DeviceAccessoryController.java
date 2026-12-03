package com.meis.saas.asset.controller;

import com.meis.saas.asset.service.DeviceChildEntitySupport;
import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * AST-BASELINE-01：设备附属低值品 CRUD（W.6 冗余 + 附录 T + §5.10 途径）。
 */
@RestController
@RequestMapping("/api/asset/device-accessory")
@RequiredArgsConstructor
public class DeviceAccessoryController {
    private static final String TABLE = "device_accessory";

    private final JdbcTemplate jdbc;
    private final DeviceChildEntitySupport child;
    private final EntityChangeLogService changeLog;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(value = "device_id", required = false) String deviceId) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "t"));
        List<Object> args = new ArrayList<>();
        if (DeviceChildEntitySupport.hasText(deviceId)) {
            where.append(" AND t.device_id = ?::uuid ");
            args.add(deviceId.trim());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (t.device_code ILIKE ? OR t.device_name ILIKE ? OR t.accessory_name ILIKE ?"
                    + " OR t.accessory_code ILIKE ? OR t.serial_number ILIKE ? OR t.specification ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        DataScopeHelper.append(where, args, jdbc, "t.created_by",
                "(SELECT dept_id FROM medical_device md WHERE md.id = t.device_id)");
        String from = " FROM device_accessory t ";
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        int offset = (query.getPage() - 1) * query.getSize();
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.getSize());
        pageArgs.add(offset);
        var rows = jdbc.queryForList(
                "SELECT t.* " + from + where
                        + " ORDER BY t.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return Result.ok(new PageResult<>(rows, total != null ? total : 0L, query.getPage(), query.getSize()));
    }

    @GetMapping("/by-device/{deviceId}")
    public Result<List<Map<String, Object>>> byDevice(@PathVariable UUID deviceId) {
        child.requireDevice(deviceId);
        return Result.ok(jdbc.queryForList("""
                SELECT * FROM device_accessory
                WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                ORDER BY created_at DESC NULLS LAST
                """, deviceId));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        return Result.ok(load(id));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "asset", description = "新增设备附属低值品")
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        UUID deviceId = DeviceChildEntitySupport.parseUuid(body.get("device_id"));
        String accessoryName = DeviceChildEntitySupport.str(body.get("accessory_name"));
        if (accessoryName == null) throw new BizException(400, "请填写附属品名称");
        Map<String, Object> row = new LinkedHashMap<>();
        UUID id = UUID.randomUUID();
        row.put("id", id);
        child.fillDeviceSnapshot(row, deviceId);
        row.put("accessory_name", accessoryName);
        row.put("accessory_code", DeviceChildEntitySupport.str(body.get("accessory_code")));
        row.put("specification", DeviceChildEntitySupport.str(body.get("specification")));
        row.put("serial_number", DeviceChildEntitySupport.str(body.get("serial_number")));
        String status = DeviceChildEntitySupport.str(body.get("status"));
        row.put("status", status != null ? status : "in_use");
        row.put("quantity", DeviceChildEntitySupport.parseInt(body.get("quantity"), 1));
        row.put("unit_price", body.get("unit_price"));
        row.put("purchase_date", DeviceChildEntitySupport.str(body.get("purchase_date")));
        row.put("remark", body.get("remark"));
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, row);
        jdbc.update("""
                INSERT INTO device_accessory (
                  id, device_id, device_code, device_name, accessory_name, accessory_code,
                  specification, serial_number, status,
                  quantity, unit_price, purchase_date, remark,
                  created_by, created_by_name, is_deleted
                ) VALUES (
                  ?::uuid, ?::uuid, ?, ?, ?, ?,
                  ?, ?, ?,
                  ?, ?, ?::date, ?,
                  ?::uuid, ?, 0
                )
                """,
                id, row.get("device_id"), row.get("device_code"), row.get("device_name"),
                row.get("accessory_name"), row.get("accessory_code"),
                row.get("specification"), row.get("serial_number"), row.get("status"),
                row.get("quantity"), row.get("unit_price"), row.get("purchase_date"), row.get("remark"),
                row.get("created_by"), row.get("created_by_name"));
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "create_channel");
        String client = OpsClientChannel.of(body);
        Map<String, Object> after = load(id);
        changeLog.recordCreate(TABLE, id, after, client);
        return Result.ok(after);
    }

    @PutMapping("/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "修改设备附属低值品")
    public Result<Map<String, Object>> update(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        Map<String, Object> before = changeLog.loadRow(TABLE, id);
        if (before == null || before.isEmpty()) throw new BizException(404, "附属品不存在");
        SoftDeleteSupport.stripClientUpdateFields(body);
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (body.containsKey("accessory_name")) {
            String v = DeviceChildEntitySupport.str(body.get("accessory_name"));
            if (v == null) throw new BizException(400, "附属品名称不能为空");
            sets.add("accessory_name = ?");
            args.add(v);
        }
        if (body.containsKey("accessory_code")) {
            sets.add("accessory_code = ?");
            args.add(DeviceChildEntitySupport.str(body.get("accessory_code")));
        }
        if (body.containsKey("specification")) {
            sets.add("specification = ?");
            args.add(DeviceChildEntitySupport.str(body.get("specification")));
        }
        if (body.containsKey("serial_number")) {
            sets.add("serial_number = ?");
            args.add(DeviceChildEntitySupport.str(body.get("serial_number")));
        }
        if (body.containsKey("status")) {
            String status = DeviceChildEntitySupport.str(body.get("status"));
            sets.add("status = ?");
            args.add(status != null ? status : "in_use");
        }
        if (body.containsKey("quantity")) {
            sets.add("quantity = ?");
            args.add(DeviceChildEntitySupport.parseInt(body.get("quantity"), 1));
        }
        if (body.containsKey("unit_price")) {
            sets.add("unit_price = ?");
            args.add(body.get("unit_price"));
        }
        if (body.containsKey("purchase_date")) {
            sets.add("purchase_date = ?::date");
            args.add(DeviceChildEntitySupport.str(body.get("purchase_date")));
        }
        if (body.containsKey("remark")) {
            sets.add("remark = ?");
            args.add(body.get("remark"));
        }
        if (body.containsKey("device_id")) {
            UUID deviceId = DeviceChildEntitySupport.parseUuid(body.get("device_id"));
            Map<String, Object> snap = new LinkedHashMap<>();
            child.fillDeviceSnapshot(snap, deviceId);
            sets.add("device_id = ?::uuid");
            args.add(snap.get("device_id"));
            sets.add("device_code = ?");
            args.add(snap.get("device_code"));
            sets.add("device_name = ?");
            args.add(snap.get("device_name"));
        }
        SoftDeleteSupport.appendUpdateChannelFromBody(jdbc, TABLE, sets, args, body);
        if (sets.isEmpty()) return Result.ok(load(id));
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
        args.add(id);
        jdbc.update("UPDATE device_accessory SET " + String.join(", ", sets)
                + " WHERE id = ?::uuid"
                + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
        String client = OpsClientChannel.of(body);
        Map<String, Object> after = load(id);
        changeLog.recordUpdate(TABLE, id, before, after, client);
        return Result.ok(after);
    }

    @DeleteMapping("/{id}")
    @Transactional
    @OperationLog(module = "asset", description = "删除设备附属低值品")
    public Result<Void> delete(@PathVariable UUID id,
                               @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> before = changeLog.loadRow(TABLE, id);
        if (before == null || before.isEmpty()) throw new BizException(404, "附属品不存在");
        String client = OpsClientChannel.of(body);
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(), client);
        changeLog.recordDelete(TABLE, id, before, client);
        return Result.ok();
    }

    private Map<String, Object> load(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM device_accessory WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                id);
        if (rows.isEmpty()) throw new BizException(404, "附属品不存在");
        return rows.get(0);
    }
}
