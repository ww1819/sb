package com.meis.saas.special.service;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * SHR-UNMANNED 二期：免审开锁授权名单 + 开关。
 */
@Service
@RequiredArgsConstructor
public class SharedUnmannedAuthService {
    private static final String TABLE = "shared_unmanned_auth";
    private static final String CFG_SKIP = "shared.unmanned.skip_approval.enabled";

    private final JdbcTemplate jdbc;

    public boolean isSkipApprovalEnabled() {
        try {
            var rows = jdbc.queryForList(
                    "SELECT config_value FROM sys_config WHERE config_key = ? LIMIT 1", CFG_SKIP);
            if (rows.isEmpty() || rows.get(0).get("config_value") == null) return false;
            return truthy(rows.get(0).get("config_value"));
        } catch (Exception e) {
            return false;
        }
    }

    public Map<String, Object> settings() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("skip_approval_enabled", isSkipApprovalEnabled());
        out.put("config_key", CFG_SKIP);
        return out;
    }

    @Transactional
    public Map<String, Object> updateSettings(Map<String, Object> body) {
        boolean enabled = truthy(body != null ? body.get("skip_approval_enabled") : null);
        int n = jdbc.update("""
                UPDATE sys_config SET config_value = ?, updated_at = NOW()
                WHERE config_key = ?
                """, enabled ? "true" : "false", CFG_SKIP);
        if (n == 0) {
            jdbc.update("""
                    INSERT INTO sys_config (config_key, config_value, config_type, description, is_system,
                      category_code, category_name, item_code, item_name, sort_order)
                    VALUES (?, ?, 'boolean', '无人值守二期免审开锁开关', FALSE,
                      'integration', '集成选配', 'unmanned_skip', '免审开锁', 32)
                    """, CFG_SKIP, enabled ? "true" : "false");
        }
        return settings();
    }

    /** 当前用户是否对该设备有免审授权（device_id 空名单=全设备）。 */
    public boolean isUserAuthorized(UUID userId, UUID deviceId) {
        if (userId == null || deviceId == null) return false;
        Long n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM shared_unmanned_auth
                WHERE user_id = ?::uuid AND is_active IS TRUE
                  AND (device_id IS NULL OR device_id = ?::uuid)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                Long.class, userId, deviceId);
        return n != null && n > 0;
    }

    public PageResult<Map<String, Object>> page(PageQuery query) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "a"));
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (a.user_name ILIKE ? OR a.device_code ILIKE ? OR a.device_name ILIKE ? OR a.remark ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        DataScopeHelper.append(where, args, jdbc, "a.created_by", null);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM shared_unmanned_auth a" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT a.*, u.real_name AS user_real_name, u.username
                FROM shared_unmanned_auth a
                LEFT JOIN sys_user u ON u.id = a.user_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", "u")
                + where + " ORDER BY a.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    @Transactional
    public Map<String, Object> save(Map<String, Object> body) {
        if (body == null || body.get("user_id") == null || body.get("user_id").toString().isBlank()) {
            throw new BizException(400, "请选择授权用户");
        }
        UUID userId = UUID.fromString(body.get("user_id").toString());
        var users = jdbc.queryForList(
                "SELECT real_name, username FROM sys_user WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "sys_user", null), userId);
        if (users.isEmpty()) throw new BizException(404, "用户不存在");
        String userName = Objects.toString(
                body.getOrDefault("user_name", users.get(0).get("real_name")), null);

        UUID deviceId = null;
        String deviceCode = null;
        String deviceName = null;
        if (body.get("device_id") != null && !body.get("device_id").toString().isBlank()) {
            deviceId = UUID.fromString(body.get("device_id").toString());
            var devices = jdbc.queryForList(
                    "SELECT device_code, device_name FROM medical_device WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), deviceId);
            if (devices.isEmpty()) throw new BizException(404, "设备不存在");
            deviceCode = Objects.toString(devices.get(0).get("device_code"), null);
            deviceName = Objects.toString(devices.get(0).get("device_name"), null);
        }

        boolean hasId = body.get("id") != null && !body.get("id").toString().isBlank();
        UUID id = hasId ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        String client = OpsClientChannel.of(body);
        boolean active = body.get("is_active") == null || truthy(body.get("is_active"));

        if (hasId) {
            var exists = jdbc.queryForList(
                    "SELECT 1 FROM shared_unmanned_auth WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
            if (exists.isEmpty()) throw new BizException(404, "授权记录不存在");
            String userIdStr = SoftDeleteSupport.currentUserId();
            String userDisp = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                    userIdStr != null ? UUID.fromString(userIdStr) : null);
            jdbc.update("""
                    UPDATE shared_unmanned_auth SET
                      user_id=?::uuid, user_name=?, device_id=?::uuid, device_code=?, device_name=?,
                      is_active=?, remark=?,
                      updated_by=?::uuid, updated_by_name=?, updated_at=NOW(),
                      update_channel=COALESCE(?, update_channel)
                    WHERE id=?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                    userId, userName, deviceId, deviceCode, deviceName, active,
                    body.get("remark"), userIdStr, userDisp, client, id);
        } else {
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, audit);
            jdbc.update("""
                    INSERT INTO shared_unmanned_auth (
                      id, user_id, user_name, device_id, device_code, device_name,
                      is_active, remark, created_by, created_by_name, is_deleted, create_channel
                    ) VALUES (
                      ?::uuid, ?::uuid, ?, ?::uuid, ?, ?,
                      ?, ?, ?::uuid, ?, 0, ?
                    )
                    """, id, userId, userName, deviceId, deviceCode, deviceName,
                    active, body.get("remark"),
                    audit.get("created_by"), audit.get("created_by_name"), client);
        }
        return get(id);
    }

    public Map<String, Object> get(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM shared_unmanned_auth WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "授权记录不存在");
        return rows.get(0);
    }

    @Transactional
    public void delete(UUID id, Map<String, Object> body) {
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(), OpsClientChannel.of(body));
    }

    private static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        String s = v.toString().trim();
        return "true".equalsIgnoreCase(s) || "1".equals(s) || "yes".equalsIgnoreCase(s)
                || "on".equalsIgnoreCase(s);
    }
}
