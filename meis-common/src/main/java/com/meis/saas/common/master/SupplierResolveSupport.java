package com.meis.saas.common.master;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.util.PinyinCodeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * PUR-SUP-CREATE-01：保存时按名称匹配供应商，未命中则同事务建档或恢复软删行。
 */
@Service
@RequiredArgsConstructor
public class SupplierResolveSupport {
    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLogService;

    public record Resolved(UUID id, String name) {}

    /**
     * 解析供应商。{@code supplierIdRaw} 可为 UUID 或现场录入的名称；
     * {@code supplierNameRaw} 为名称快照。两者都空则返回 null。
     */
    public Resolved resolveOrCreate(Object supplierIdRaw, Object supplierNameRaw,
                                    String contactName, String contactPhone, String client) {
        UUID submittedId = parseUuid(supplierIdRaw);
        String name = SupplierNameRules.normalizeName(supplierNameRaw);
        if (name == null && submittedId == null) {
            name = SupplierNameRules.normalizeName(supplierIdRaw);
        }
        if (submittedId != null && name == null) {
            Map<String, Object> byId = findUndeletedSupplierById(submittedId);
            if (byId == null) throw new BizException(400, "供应商不存在或已删除");
            return new Resolved(submittedId, SupplierNameRules.normalizeName(byId.get("supplier_name")));
        }
        if (name == null) return null;
        if (name.length() > 200) throw new BizException(400, "供应商名称不能超过 200 字");
        return resolveOrCreateByName(submittedId, name, contactName, contactPhone, client);
    }

    public Map<String, Object> findActiveSupplierByName(String name) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, supplier_name, contact_person, contact_phone FROM supplier
                 WHERE TRIM(supplier_name) = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "supplier", null) + """
                 ORDER BY COALESCE(is_active, TRUE) DESC, created_at ASC NULLS LAST
                 LIMIT 1
                """, name);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Resolved resolveOrCreateByName(UUID submittedId, String name,
                                           String contactName, String contactPhone, String client) {
        if (submittedId != null) {
            Map<String, Object> byId = findUndeletedSupplierById(submittedId);
            if (byId != null && SupplierNameRules.namesEqual(byId.get("supplier_name"), name)) {
                return new Resolved(
                        UUID.fromString(String.valueOf(byId.get("id"))),
                        SupplierNameRules.normalizeName(byId.get("supplier_name")));
            }
        }
        Map<String, Object> byName = findActiveSupplierByName(name);
        if (byName != null) {
            return new Resolved(
                    UUID.fromString(String.valueOf(byName.get("id"))),
                    SupplierNameRules.normalizeName(byName.get("supplier_name")));
        }
        Map<String, Object> deleted = findSoftDeletedSupplierByName(name);
        String ch = client != null && !client.isBlank() ? client : "web";
        if (deleted != null) {
            UUID id = UUID.fromString(String.valueOf(deleted.get("id")));
            Map<String, Object> before = changeLogService.loadRow("supplier", id);
            String uid = SoftDeleteSupport.currentUserId();
            if (uid == null || uid.isBlank()) {
                jdbc.update("""
                        UPDATE supplier
                           SET is_deleted = 0, deleted_at = NULL, deleted_by = NULL, is_active = TRUE,
                               updated_at = NOW()
                         WHERE id = ?::uuid
                        """, id);
            } else {
                jdbc.update("""
                        UPDATE supplier
                           SET is_deleted = 0, deleted_at = NULL, deleted_by = NULL, is_active = TRUE,
                               updated_at = NOW(), updated_by = ?::uuid
                         WHERE id = ?::uuid
                        """, uid, id);
            }
            Map<String, Object> after = changeLogService.loadRow("supplier", id);
            changeLogService.recordUpdate("supplier", id, before, after, ch);
            return new Resolved(id, name);
        }
        String pinyin = PinyinCodeUtil.toShortCode(name);
        String code = uniqueSupplierCode(pinyin);
        UUID id = UUID.randomUUID();
        Map<String, Object> audit = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, "supplier", audit);
        jdbc.update("""
                INSERT INTO supplier (
                  id, supplier_code, supplier_name, pinyin_code, contact_person, contact_phone,
                  is_active, created_by, is_deleted
                ) VALUES (
                  ?::uuid, ?, ?, ?, ?, ?,
                  TRUE, ?::uuid, 0
                )
                """,
                id, code, name, pinyin,
                SupplierNameRules.clip(contactName, 50),
                SupplierNameRules.clip(contactPhone, 20),
                audit.get("created_by"));
        Map<String, Object> after = changeLogService.loadRow("supplier", id);
        changeLogService.recordCreate("supplier", id, after != null ? after : Map.of(
                "supplier_code", code,
                "supplier_name", name,
                "pinyin_code", pinyin,
                "is_active", true
        ), ch);
        return new Resolved(id, name);
    }

    private Map<String, Object> findUndeletedSupplierById(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, supplier_name FROM supplier
                 WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "supplier", null) + " LIMIT 1", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> findSoftDeletedSupplierByName(String name) {
        if (!SoftDeleteSupport.hasIsDeleted(jdbc, "supplier")) return null;
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, supplier_name FROM supplier
                 WHERE TRIM(supplier_name) = ?
                   AND COALESCE(is_deleted, 0) = 1
                 ORDER BY created_at ASC NULLS LAST
                 LIMIT 1
                """, name);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private String uniqueSupplierCode(String base) {
        String seed = (base == null || base.isBlank()) ? "SUP" : base.toUpperCase();
        int maxLen = 20;
        if (seed.length() > maxLen) seed = seed.substring(0, maxLen);
        String candidate = seed;
        int n = 1;
        while (supplierCodeExists(candidate)) {
            String suffix = String.valueOf(n++);
            int prefixLen = Math.max(1, maxLen - suffix.length());
            candidate = seed.substring(0, Math.min(seed.length(), prefixLen)) + suffix;
            if (candidate.length() > maxLen) candidate = candidate.substring(0, maxLen);
        }
        return candidate;
    }

    private boolean supplierCodeExists(String code) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM supplier WHERE supplier_code = ?",
                Integer.class, code);
        return count != null && count > 0;
    }

    private static UUID parseUuid(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
