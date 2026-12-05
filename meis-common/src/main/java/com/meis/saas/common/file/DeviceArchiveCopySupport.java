package com.meis.saas.common.file;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/**
 * 业务附件 → 设备档案物理复制（PUR-FILE / REP-HIGH 履历归档共用）。
 */
public final class DeviceArchiveCopySupport {
    private static final String ARCHIVE = "device_archive_file";
    private static final String BIZ_DOC = "biz_doc_file";

    private DeviceArchiveCopySupport() {}

    public static List<Map<String, Object>> listBizDocs(JdbcTemplate jdbc, String entityType, UUID entityId) {
        return jdbc.queryForList("""
                SELECT * FROM biz_doc_file
                WHERE entity_type = ? AND entity_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, BIZ_DOC, null) + """
                ORDER BY sort_order ASC, created_at ASC NULLS LAST
                """, entityType, entityId);
    }

    public static boolean existsMarker(JdbcTemplate jdbc, UUID deviceId, String marker) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM device_archive_file
                WHERE device_id = ?::uuid AND remark = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ARCHIVE, null),
                Integer.class, deviceId, marker);
        return n != null && n > 0;
    }

    public static int archiveBizDoc(JdbcTemplate jdbc, RestTemplate restTemplate, String fileBaseUrl,
                                    UUID deviceId, Map<String, Object> device, Map<String, Object> file,
                                    String titlePrefix, String source, String client) {
        String marker = "origin:biz_doc_file:" + file.get("id");
        if (existsMarker(jdbc, deviceId, marker)) return 0;
        String url = str(file.get("file_url"));
        if (url == null || url.isBlank()) return 0;
        String title = firstNonBlank(str(file.get("title")), str(file.get("file_name")), titlePrefix + "附件");
        insertArchive(jdbc, restTemplate, fileBaseUrl, deviceId, device, url,
                str(file.get("file_name")), titlePrefix + " · " + title,
                file.get("file_size"), file.get("content_type"), file.get("rotate_angle"),
                marker, source, client);
        return 1;
    }

    public static int archiveLegacyUrl(JdbcTemplate jdbc, RestTemplate restTemplate, String fileBaseUrl,
                                       UUID deviceId, Map<String, Object> device, String url, String title,
                                       String source, String client) {
        if (url == null || url.isBlank()) return 0;
        String marker = "origin:url:" + sha1Short(url);
        if (existsMarker(jdbc, deviceId, marker)) return 0;
        insertArchive(jdbc, restTemplate, fileBaseUrl, deviceId, device, url, title, title,
                null, null, 0, marker, source, client);
        return 1;
    }

    private static void insertArchive(JdbcTemplate jdbc, RestTemplate restTemplate, String fileBaseUrl,
                                      UUID deviceId, Map<String, Object> device, String fileUrl, String fileName,
                                      String title, Object fileSize, Object contentType, Object rotate,
                                      String marker, String source, String client) {
        String newUrl = physicalCopy(restTemplate, fileBaseUrl, fileUrl);
        UUID newId = UUID.randomUUID();
        Map<String, Object> audit = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, ARCHIVE, audit);
        int rotateAngle = 0;
        if (rotate instanceof Number n) rotateAngle = ((n.intValue() % 360) + 360) % 360;
        jdbc.update("""
                INSERT INTO device_archive_file (
                  id, device_id, device_code, device_name, archive_type, title,
                  file_url, file_name, file_size, content_type, version_no,
                  sort_order, rotate_angle, source, remark,
                  created_by, created_by_name, is_deleted
                ) VALUES (
                  ?::uuid, ?::uuid, ?, ?, 'tech_doc', ?,
                  ?, ?, ?, ?, 1,
                  ?, ?, ?, ?,
                  ?::uuid, ?, 0
                )
                """,
                newId, deviceId, device.get("device_code"), device.get("device_name"), title,
                newUrl, fileName, fileSize, contentType,
                nextSortOrder(jdbc, deviceId), rotateAngle, source, marker,
                audit.get("created_by"), audit.get("created_by_name"));
        SoftDeleteSupport.applyChannels(jdbc, ARCHIVE, newId,
                Map.of("client", client == null ? "web" : client), "create_channel");
    }

    private static int nextSortOrder(JdbcTemplate jdbc, UUID deviceId) {
        Integer max = jdbc.queryForObject("""
                SELECT COALESCE(MAX(sort_order), -1) FROM device_archive_file
                WHERE device_id = ?::uuid AND archive_type = 'tech_doc'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ARCHIVE, null),
                Integer.class, deviceId);
        return (max == null ? -1 : max) + 1;
    }

    @SuppressWarnings("unchecked")
    public static String physicalCopy(RestTemplate restTemplate, String fileBaseUrl, String fileUrl) {
        try {
            Map<String, Object> body = restTemplate.postForObject(
                    fileBaseUrl + "/api/file/copy",
                    Map.of("url", fileUrl),
                    Map.class);
            if (body == null) throw new BizException(500, "文件复制失败");
            Object code = body.get("code");
            int c = code instanceof Number n ? n.intValue() : -1;
            Object dataObj = body.get("data");
            String url = null;
            if (dataObj instanceof Map<?, ?> data) {
                Object u = data.get("url");
                if (u != null) url = String.valueOf(u);
            }
            if (c != 0 || url == null || url.isBlank()) {
                Object msg = body.get("message");
                throw new BizException(500, msg != null ? String.valueOf(msg) : "文件复制失败");
            }
            return url;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(500, "文件复制失败: " + e.getMessage());
        }
    }

    public static String sha1Short(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] dig = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8 && i < dig.length; i++) {
                sb.append(String.format("%02x", dig[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(raw.hashCode());
        }
    }

    public static String str(Object raw) {
        if (raw == null) return null;
        String s = String.valueOf(raw).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }

    public static String firstNonBlank(String... vals) {
        if (vals == null) return null;
        for (String v : vals) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }

    public static UUID parseUuid(Object raw) {
        if (raw == null) return null;
        try {
            return UUID.fromString(String.valueOf(raw).trim());
        } catch (Exception e) {
            return null;
        }
    }
}
