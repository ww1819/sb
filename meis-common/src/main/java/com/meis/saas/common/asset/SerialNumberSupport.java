package com.meis.saas.common.asset;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * PUR-SN-LOCATOR-01：序列号只作定位键。规范化、占位忽略、写路径唯一校验。
 */
public final class SerialNumberSupport {
    private static final Set<String> PLACEHOLDERS = Set.of(
            "-", "--", "/", "\\", "无", "无序列号", "未知", "na", "n/a", "none", "null", "nil", "0", "00");

    private SerialNumberSupport() {}

    public static String normalize(Object raw) {
        if (raw == null) return null;
        String s = String.valueOf(raw).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        return s;
    }

    public static boolean isPlaceholder(Object raw) {
        String s = normalize(raw);
        if (s == null) return true;
        String key = s.toLowerCase(Locale.ROOT);
        return PLACEHOLDERS.contains(key);
    }

    /** 非占位才返回规范化值，否则 null（不当唯一键）。 */
    public static String uniqueKey(Object raw) {
        return isPlaceholder(raw) ? null : normalize(raw);
    }

    public static void applyNormalized(Map<String, Object> body) {
        if (body == null || !body.containsKey("serial_number")) return;
        String n = normalize(body.get("serial_number"));
        body.put("serial_number", n);
    }

    public static void assertLedgerUnique(JdbcTemplate jdbc, Object serial, UUID excludeId) {
        String key = uniqueKey(serial);
        if (key == null) return;
        var rows = jdbc.queryForList("""
                SELECT id, device_code, device_name FROM medical_device
                WHERE LOWER(TRIM(serial_number)) = LOWER(?)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null) + """
                  AND (?::uuid IS NULL OR id <> ?::uuid)
                LIMIT 1
                """, key, excludeId, excludeId);
        if (!rows.isEmpty()) {
            throw new BizException(400, duplicateHint("台账", rows.get(0), "device_code", "device_name"));
        }
    }

    public static void assertPreUnique(JdbcTemplate jdbc, Object serial, UUID excludeId) {
        String key = uniqueKey(serial);
        if (key == null) return;
        var rows = jdbc.queryForList("""
                SELECT id, pre_no, device_name FROM purchase_pre_device
                WHERE LOWER(TRIM(serial_number)) = LOWER(?)
                  AND COALESCE(status, '') <> 'converted'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", null) + """
                  AND (?::uuid IS NULL OR id <> ?::uuid)
                LIMIT 1
                """, key, excludeId, excludeId);
        if (!rows.isEmpty()) {
            throw new BizException(400, duplicateHint("预台账", rows.get(0), "pre_no", "device_name"));
        }
        assertLedgerUnique(jdbc, key, null);
    }

    public static void syncBoundSlots(JdbcTemplate jdbc, UUID deviceId, Object serial) {
        if (jdbc == null || deviceId == null) return;
        try {
            jdbc.update("""
                    UPDATE purchase_unit_slot
                    SET serial_number = ?, updated_at = NOW()
                    WHERE device_id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_unit_slot", null),
                    normalize(serial), deviceId);
        } catch (Exception ignored) {
            // 老租户尚未建台份表时跳过
        }
    }

    public static boolean needChoose(String keyword, List<Map<String, Object>> matches) {
        if (keyword == null || keyword.isBlank() || matches == null || matches.size() < 2) return false;
        String kw = keyword.trim();
        int serialHits = 0;
        for (Map<String, Object> row : matches) {
            if (eqIgnore(kw, row.get("serial_number"))) serialHits++;
        }
        return serialHits > 1;
    }

    private static boolean eqIgnore(String kw, Object v) {
        String s = normalize(v);
        return s != null && s.equalsIgnoreCase(kw);
    }

    private static String duplicateHint(String kind, Map<String, Object> row, String codeKey, String nameKey) {
        String code = normalize(row.get(codeKey));
        String name = normalize(row.get(nameKey));
        String label = ((code == null ? "" : code) + " " + (name == null ? "" : name)).trim();
        return "序列号已被其他" + kind + "占用" + (label.isEmpty() ? "" : "：" + label);
    }
}
