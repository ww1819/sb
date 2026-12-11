package com.meis.saas.special.service;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * SHR-LOCK-01：锁对主数据与绑锁区间（软件壳；无硬件亦可维护）。
 */
@Service
@RequiredArgsConstructor
public class DeviceLockPairService {
    private static final String PAIR = "device_lock_pair";
    private static final String BIND = "device_lock_bind_period";

    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;

    public PageResult<Map<String, Object>> page(
            PageQuery query, Boolean unboundOnly, Boolean activeOnly,
            String lockPairNo, String hostCode, String deviceCode, String lockStatus) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, PAIR, "p"));
        List<Object> args = new ArrayList<>();
        if (Boolean.TRUE.equals(unboundOnly)) {
            where.append(" AND p.device_id IS NULL ");
        }
        if (Boolean.TRUE.equals(activeOnly)) {
            where.append(" AND p.is_active = TRUE ");
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append("""
                     AND (p.lock_pair_no ILIKE ? OR p.host_code ILIKE ? OR p.tag_code ILIKE ?
                     OR p.lock_name ILIKE ? OR p.device_code ILIKE ? OR p.device_name ILIKE ?)
                    """);
            for (int i = 0; i < 6; i++) args.add(kw);
        }
        if (lockPairNo != null && !lockPairNo.isBlank()) {
            where.append(" AND p.lock_pair_no ILIKE ? ");
            args.add("%" + lockPairNo.trim() + "%");
        }
        if (hostCode != null && !hostCode.isBlank()) {
            where.append(" AND p.host_code ILIKE ? ");
            args.add("%" + hostCode.trim() + "%");
        }
        if (deviceCode != null && !deviceCode.isBlank()) {
            where.append(" AND p.device_code ILIKE ? ");
            args.add("%" + deviceCode.trim() + "%");
        }
        FilterCsvSupport.appendStrIn(where, args, "p.lock_status", lockStatus);
        // SYS-B-02：self=创建人；dept/custom=绑定设备所属科室
        DataScopeHelper.append(where, args, jdbc, "p.created_by",
                "(SELECT dept_id FROM medical_device md WHERE md.id = p.device_id)");
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM device_lock_pair p" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT p.* FROM device_lock_pair p
                """ + where + " ORDER BY p.lock_pair_no LIMIT ? OFFSET ?", pageArgs.toArray());
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        var rows = jdbc.queryForList("""
                SELECT * FROM device_lock_pair WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, PAIR, null), id);
        if (rows.isEmpty()) throw new BizException(404, "锁对不存在");
        return rows.get(0);
    }

    public Map<String, Object> getByHostCode(String hostCode) {
        if (hostCode == null || hostCode.isBlank()) throw new BizException(400, "母端码不能为空");
        var rows = jdbc.queryForList("""
                SELECT * FROM device_lock_pair WHERE host_code = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, PAIR, null) + " LIMIT 1", hostCode.trim());
        if (rows.isEmpty()) throw new BizException(404, "母端码无效或未登记");
        return rows.get(0);
    }

    public Map<String, Object> save(Map<String, Object> body) {
        String client = body.get("client") != null ? body.get("client").toString() : "web";
        UUID id = body.get("id") != null && !body.get("id").toString().isBlank()
                ? UUID.fromString(body.get("id").toString()) : null;
        String pairNo = req(body, "lock_pair_no", "锁对编号");
        String hostCode = req(body, "host_code", "母端业务码");
        if (id == null) {
            id = UUID.randomUUID();
            Map<String, Object> row = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, PAIR, row);
            jdbc.update("""
                    INSERT INTO device_lock_pair (
                      id, lock_pair_no, host_code, tag_code, lock_name, location_detail,
                      lock_status, is_active, vendor_code, hardware_enabled, remark,
                      created_by, created_by_name, is_deleted, create_channel
                    ) VALUES (
                      ?::uuid, ?, ?, ?, ?, ?,
                      ?, ?, ?, ?, ?,
                      ?::uuid, ?, 0, ?
                    )
                    """,
                    id, pairNo, hostCode, blank(body.get("tag_code")), blank(body.get("lock_name")),
                    blank(body.get("location_detail")),
                    nz(body.get("lock_status"), "closed"),
                    body.get("is_active") == null || truthy(body.get("is_active")),
                    blank(body.get("vendor_code")),
                    truthy(body.get("hardware_enabled")),
                    blank(body.get("remark")),
                    row.get("created_by"), row.get("created_by_name"), client);
            Map<String, Object> after = get(id);
            changeLog.recordCreate(PAIR, id, after, client);
            return after;
        }
        Map<String, Object> before = changeLog.loadRow(PAIR, id);
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        jdbc.update("""
                UPDATE device_lock_pair SET
                  lock_pair_no = ?, host_code = ?, tag_code = ?, lock_name = ?, location_detail = ?,
                  lock_status = ?, is_active = ?, vendor_code = ?, hardware_enabled = ?, remark = ?,
                  updated_by = ?::uuid, updated_by_name = ?, updated_at = NOW(),
                  update_channel = COALESCE(?, update_channel)
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, PAIR, null),
                pairNo, hostCode, blank(body.get("tag_code")), blank(body.get("lock_name")),
                blank(body.get("location_detail")),
                nz(body.get("lock_status"), "closed"),
                body.get("is_active") == null || truthy(body.get("is_active")),
                blank(body.get("vendor_code")),
                truthy(body.get("hardware_enabled")),
                blank(body.get("remark")),
                userId, userName, client, id);
        Map<String, Object> after = get(id);
        changeLog.recordUpdate(PAIR, id, before, after, client);
        return after;
    }

    public void delete(UUID id, String client) {
        Map<String, Object> pair = get(id);
        if (pair.get("device_id") != null) {
            throw new BizException(400, "请先解绑设备后再删除锁对");
        }
        Map<String, Object> before = changeLog.loadRow(PAIR, id);
        SoftDeleteSupport.softDelete(jdbc, PAIR, id.toString(), client);
        changeLog.recordDelete(PAIR, id, before, client);
    }

    public Map<String, Object> bind(UUID lockId, UUID deviceId, String sourceMode, String remark, String client) {
        Map<String, Object> pair = get(lockId);
        if (pair.get("device_id") != null) {
            throw new BizException(400, "该锁对已绑定设备，请先解绑");
        }
        Map<String, Object> device = requireDevice(deviceId);
        var conflict = jdbc.queryForList("""
                SELECT lock_pair_no FROM device_lock_pair
                WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, PAIR, null) + " LIMIT 1", deviceId);
        if (!conflict.isEmpty()) {
            throw new BizException(400, "设备已绑定锁对 " + conflict.get(0).get("lock_pair_no"));
        }
        closeOpenBindForDevice(deviceId, sourceMode, client, "绑锁前自动闭合异常开放段");
        UUID bindId = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, BIND, row);
        jdbc.update("""
                INSERT INTO device_lock_bind_period (
                  id, lock_pair_id, lock_pair_no, host_code, device_id, device_code, device_name,
                  effective_from, source_mode, remark, created_by, created_by_name, is_deleted, create_channel
                ) VALUES (
                  ?::uuid, ?::uuid, ?, ?, ?::uuid, ?, ?,
                  NOW(), ?, ?, ?::uuid, ?, 0, ?
                )
                """,
                bindId, lockId, pair.get("lock_pair_no"), pair.get("host_code"),
                deviceId, device.get("device_code"), device.get("device_name"),
                sourceMode == null ? "bind" : sourceMode, remark,
                row.get("created_by"), row.get("created_by_name"), client);
        Map<String, Object> bindAfter = loadBind(bindId);
        changeLog.recordCreate(BIND, bindId, bindAfter, client);

        Map<String, Object> before = changeLog.loadRow(PAIR, lockId);
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        jdbc.update("""
                UPDATE device_lock_pair SET
                  device_id = ?::uuid, device_code = ?, device_name = ?,
                  updated_by = ?::uuid, updated_by_name = ?, updated_at = NOW(),
                  update_channel = COALESCE(?, update_channel)
                WHERE id = ?::uuid
                """,
                deviceId, device.get("device_code"), device.get("device_name"),
                userId, userName, client, lockId);
        Map<String, Object> after = get(lockId);
        changeLog.recordUpdate(PAIR, lockId, before, after, client);
        return after;
    }

    public Map<String, Object> unbind(UUID lockId, String sourceMode, String remark, String client) {
        Map<String, Object> pair = get(lockId);
        if (pair.get("device_id") == null) {
            throw new BizException(400, "锁对当前未绑定设备");
        }
        UUID deviceId = UUID.fromString(pair.get("device_id").toString());
        closeOpenBindForLock(lockId, sourceMode == null ? "unbind" : sourceMode, client, remark);

        Map<String, Object> before = changeLog.loadRow(PAIR, lockId);
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        jdbc.update("""
                UPDATE device_lock_pair SET
                  device_id = NULL, device_code = NULL, device_name = NULL,
                  updated_by = ?::uuid, updated_by_name = ?, updated_at = NOW(),
                  update_channel = COALESCE(?, update_channel)
                WHERE id = ?::uuid
                """, userId, userName, client, lockId);
        Map<String, Object> after = get(lockId);
        changeLog.recordUpdate(PAIR, lockId, before, after, client);
        // deviceId unused after close; keep for clarity
        Objects.requireNonNull(deviceId);
        return after;
    }

    public List<Map<String, Object>> bindHistoryByLock(UUID lockId) {
        return jdbc.queryForList("""
                SELECT * FROM device_lock_bind_period
                WHERE lock_pair_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, BIND, null) + """
                ORDER BY effective_from DESC NULLS LAST, created_at DESC NULLS LAST
                """, lockId);
    }

    public List<Map<String, Object>> bindHistoryByDevice(UUID deviceId) {
        return jdbc.queryForList("""
                SELECT * FROM device_lock_bind_period
                WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, BIND, null) + """
                ORDER BY effective_from DESC NULLS LAST, created_at DESC NULLS LAST
                """, deviceId);
    }

    public Map<String, Object> currentByDevice(UUID deviceId) {
        var rows = jdbc.queryForList("""
                SELECT * FROM device_lock_pair WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, PAIR, null) + " LIMIT 1", deviceId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void closeOpenBindForLock(UUID lockId, String sourceMode, String client, String remark) {
        var opens = jdbc.queryForList("""
                SELECT id FROM device_lock_bind_period
                WHERE lock_pair_id = ?::uuid AND effective_to IS NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, BIND, null), lockId);
        for (var open : opens) {
            closeBind(UUID.fromString(open.get("id").toString()), sourceMode, client, remark);
        }
    }

    private void closeOpenBindForDevice(UUID deviceId, String sourceMode, String client, String remark) {
        var opens = jdbc.queryForList("""
                SELECT id FROM device_lock_bind_period
                WHERE device_id = ?::uuid AND effective_to IS NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, BIND, null), deviceId);
        for (var open : opens) {
            closeBind(UUID.fromString(open.get("id").toString()), sourceMode, client, remark);
        }
    }

    private void closeBind(UUID bindId, String sourceMode, String client, String remark) {
        Map<String, Object> before = changeLog.loadRow(BIND, bindId);
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        jdbc.update("""
                UPDATE device_lock_bind_period SET
                  effective_to = NOW(),
                  source_mode = COALESCE(?, source_mode),
                  remark = COALESCE(?, remark),
                  updated_by = ?::uuid, updated_by_name = ?, updated_at = NOW(),
                  update_channel = COALESCE(?, update_channel)
                WHERE id = ?::uuid
                """, sourceMode, remark, userId, userName, client, bindId);
        Map<String, Object> after = loadBind(bindId);
        changeLog.recordUpdate(BIND, bindId, before, after, client);
    }

    private Map<String, Object> loadBind(UUID id) {
        var rows = jdbc.queryForList("SELECT * FROM device_lock_bind_period WHERE id = ?::uuid", id);
        if (rows.isEmpty()) throw new BizException(404, "绑定记录不存在");
        return rows.get(0);
    }

    private Map<String, Object> requireDevice(UUID deviceId) {
        var rows = jdbc.queryForList("""
                SELECT id, device_code, device_name FROM medical_device WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), deviceId);
        if (rows.isEmpty()) throw new BizException(404, "设备不存在");
        return rows.get(0);
    }

    private static String req(Map<String, Object> body, String key, String label) {
        Object v = body.get(key);
        if (v == null || v.toString().isBlank()) throw new BizException(400, label + "不能为空");
        return v.toString().trim();
    }

    private static String blank(Object v) {
        return v == null || v.toString().isBlank() ? null : v.toString().trim();
    }

    private static String nz(Object v, String dft) {
        return v == null || v.toString().isBlank() ? dft : v.toString().trim();
    }

    private static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        String s = v.toString().trim();
        return "true".equalsIgnoreCase(s) || "1".equals(s) || "yes".equalsIgnoreCase(s);
    }
}
