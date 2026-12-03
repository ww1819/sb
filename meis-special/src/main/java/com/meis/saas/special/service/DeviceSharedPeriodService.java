package com.meis.saas.special.service;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * SHR-SHARED-HIST-01：公用设备标志区间开闭。
 */
@Service
@RequiredArgsConstructor
public class DeviceSharedPeriodService {
    private static final String TABLE = "device_shared_period";

    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;

    public List<Map<String, Object>> listByDevice(UUID deviceId) {
        return jdbc.queryForList("""
                SELECT * FROM device_shared_period
                WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                ORDER BY effective_from DESC NULLS LAST, created_at DESC NULLS LAST
                """, deviceId);
    }

    /** 设为公用：关闭异常开放段后开启新区间。 */
    public Map<String, Object> openPeriod(UUID deviceId, Map<String, Object> feeSnapshot, String sourceMode, String client) {
        Map<String, Object> device = requireDevice(deviceId);
        closeOpenPeriods(deviceId, sourceMode == null ? "register" : sourceMode, client, "系统自动闭合重复开放段");
        UUID id = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", id);
        row.put("device_id", deviceId);
        row.put("device_code", device.get("device_code"));
        row.put("device_name", device.get("device_name"));
        row.put("shared_fee_mode", feeSnapshot != null ? feeSnapshot.get("shared_fee_mode") : device.get("shared_fee_mode"));
        row.put("shared_fee_time_unit", feeSnapshot != null ? feeSnapshot.get("shared_fee_time_unit") : device.get("shared_fee_time_unit"));
        row.put("shared_fee_unit_price", feeSnapshot != null ? feeSnapshot.get("shared_fee_unit_price") : device.get("shared_fee_unit_price"));
        row.put("source_mode", sourceMode == null ? "register" : sourceMode);
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, row);
        jdbc.update("""
                INSERT INTO device_shared_period (
                  id, device_id, device_code, device_name, effective_from,
                  shared_fee_mode, shared_fee_time_unit, shared_fee_unit_price,
                  source_mode, created_by, created_by_name, is_deleted, create_channel
                ) VALUES (
                  ?::uuid, ?::uuid, ?, ?, NOW(),
                  ?, ?, ?,
                  ?, ?::uuid, ?, 0, ?
                )
                """,
                id, deviceId, row.get("device_code"), row.get("device_name"),
                row.get("shared_fee_mode"), row.get("shared_fee_time_unit"), row.get("shared_fee_unit_price"),
                row.get("source_mode"), row.get("created_by"), row.get("created_by_name"),
                client == null ? "web" : client);
        Map<String, Object> after = load(id);
        changeLog.recordCreate(TABLE, id, after, client);
        return after;
    }

    /** 取消公用：闭合当前开放区间。 */
    public void closeOpenPeriods(UUID deviceId, String sourceMode, String client, String remark) {
        var opens = jdbc.queryForList("""
                SELECT id FROM device_shared_period
                WHERE device_id = ?::uuid AND effective_to IS NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), deviceId);
        for (var open : opens) {
            UUID id = UUID.fromString(open.get("id").toString());
            Map<String, Object> before = changeLog.loadRow(TABLE, id);
            String userId = SoftDeleteSupport.currentUserId();
            String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                    userId != null ? UUID.fromString(userId) : null);
            jdbc.update("""
                    UPDATE device_shared_period SET
                      effective_to = NOW(),
                      source_mode = COALESCE(?, source_mode),
                      remark = COALESCE(?, remark),
                      updated_by = ?::uuid, updated_by_name = ?, updated_at = NOW(),
                      update_channel = COALESCE(?, update_channel)
                    WHERE id = ?::uuid
                    """,
                    sourceMode, remark, userId, userName, client, id);
            Map<String, Object> after = load(id);
            changeLog.recordUpdate(TABLE, id, before, after, client);
        }
    }

    private Map<String, Object> requireDevice(UUID deviceId) {
        var rows = jdbc.queryForList("""
                SELECT id, device_code, device_name, shared_fee_mode, shared_fee_time_unit, shared_fee_unit_price
                FROM medical_device WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), deviceId);
        if (rows.isEmpty()) throw new BizException(404, "设备不存在");
        return rows.get(0);
    }

    private Map<String, Object> load(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM device_shared_period WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "公用区间不存在");
        return rows.get(0);
    }
}
