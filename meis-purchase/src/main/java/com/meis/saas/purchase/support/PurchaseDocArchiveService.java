package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/**
 * PUR-FILE-01：采购过程附件 → 设备履历深度归档（物理复制入 device_archive_file）。
 */
@Service
public class PurchaseDocArchiveService {
    private static final String ARCHIVE = "device_archive_file";
    private static final String BIZ_DOC = "biz_doc_file";
    private static final Map<String, String> ENTITY_TITLE = Map.of(
            "purchase_plan", "采购申请/计划",
            "purchase_bidding", "招标过程",
            "purchase_contract", "采购合同",
            "purchase_acceptance", "安装验收",
            "purchase_front_stage", "采购前期"
    );

    private final JdbcTemplate jdbc;
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${meis.file.base-url:http://127.0.0.1:8092}")
    private String fileBaseUrl;

    public PurchaseDocArchiveService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 关联台账后：归档该设备相关采购过程附件（幂等）。 */
    public Map<String, Object> archiveForDevice(UUID deviceId, String client) {
        Map<String, Object> device = loadDevice(deviceId);
        List<EntityRef> refs = collectPurchaseRefs(deviceId, device);
        int created = 0;
        int skipped = 0;
        for (EntityRef ref : refs) {
            List<Map<String, Object>> files = listBizDocs(ref.entityType, ref.entityId);
            for (Map<String, Object> file : files) {
                String marker = "origin:biz_doc_file:" + file.get("id");
                if (existsMarker(deviceId, marker)) {
                    skipped++;
                    continue;
                }
                String url = str(file.get("file_url"));
                if (url == null || url.isBlank()) {
                    skipped++;
                    continue;
                }
                String titlePrefix = ENTITY_TITLE.getOrDefault(ref.entityType, ref.entityType);
                String title = firstNonBlank(str(file.get("title")), str(file.get("file_name")), titlePrefix + "附件");
                insertArchive(deviceId, device, url, str(file.get("file_name")), title,
                        file.get("file_size"), file.get("content_type"),
                        file.get("rotate_angle"), marker, client);
                created++;
            }
            // 合同遗留单字段 URL
            if ("purchase_contract".equals(ref.entityType)) {
                var contracts = jdbc.queryForList(
                        "SELECT contract_code, contract_name, contract_file_url, acceptance_report_url FROM purchase_contract WHERE id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null),
                        ref.entityId);
                if (!contracts.isEmpty()) {
                    Map<String, Object> c = contracts.get(0);
                    String code = str(c.get("contract_code"));
                    String name = str(c.get("contract_name"));
                    String label = (code != null ? code + " " : "") + (name != null ? name : "采购合同");
                    created += archiveLegacyUrl(deviceId, device, str(c.get("contract_file_url")),
                            label + "（合同扫描件）", client);
                    created += archiveLegacyUrl(deviceId, device, str(c.get("acceptance_report_url")),
                            label + "（验收报告）", client);
                }
            }
            if ("purchase_front_stage".equals(ref.entityType)) {
                var fronts = jdbc.queryForList(
                        "SELECT stage_no, title, attachment_url, attachment_name FROM purchase_front_stage WHERE id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_front_stage", null),
                        ref.entityId);
                if (!fronts.isEmpty()) {
                    Map<String, Object> f = fronts.get(0);
                    String title = firstNonBlank(str(f.get("attachment_name")),
                            str(f.get("title")), "前期附件") + "（" + str(f.get("stage_no")) + "）";
                    created += archiveLegacyUrl(deviceId, device, str(f.get("attachment_url")), title, client);
                }
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("created", created);
        out.put("skipped", skipped);
        out.put("ref_count", refs.size());
        return out;
    }

    /** FRONT：历史 attachment_url → biz_doc_file 幂等迁移。 */
    public boolean migrateFrontAttachment(UUID frontStageId, String attachmentUrl, String attachmentName,
                                          String bizNo, String client) {
        if (frontStageId == null || attachmentUrl == null || attachmentUrl.isBlank()) return false;
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM biz_doc_file
                WHERE entity_type = 'purchase_front_stage' AND entity_id = ?::uuid
                  AND file_url = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, BIZ_DOC, null),
                Integer.class, frontStageId, attachmentUrl.trim());
        if (n != null && n > 0) return false;
        UUID id = UUID.randomUUID();
        Map<String, Object> row = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, BIZ_DOC, row);
        String title = firstNonBlank(attachmentName, "前期附件（历史迁移）");
        jdbc.update("""
                INSERT INTO biz_doc_file (
                  id, entity_type, entity_id, biz_no, title,
                  file_url, file_name, content_type, file_size,
                  rotate_angle, sort_order, remark,
                  created_by, created_by_name, is_deleted
                ) VALUES (
                  ?::uuid, 'purchase_front_stage', ?::uuid, ?, ?,
                  ?, ?, NULL, NULL,
                  0, 0, 'migrated_from_attachment_url',
                  ?::uuid, ?, 0
                )
                """,
                id, frontStageId, bizNo, title,
                attachmentUrl.trim(), firstNonBlank(attachmentName, title),
                row.get("created_by"), row.get("created_by_name"));
        SoftDeleteSupport.applyChannels(jdbc, BIZ_DOC, id,
                Map.of("client", client == null ? "web" : client), "create_channel");
        return true;
    }

    private int archiveLegacyUrl(UUID deviceId, Map<String, Object> device, String url, String title, String client) {
        if (url == null || url.isBlank()) return 0;
        String marker = "origin:url:" + sha1Short(url);
        if (existsMarker(deviceId, marker)) return 0;
        insertArchive(deviceId, device, url, title, title, null, null, 0, marker, client);
        return 1;
    }

    private void insertArchive(UUID deviceId, Map<String, Object> device, String fileUrl, String fileName,
                               String title, Object fileSize, Object contentType, Object rotate,
                               String marker, String client) {
        String newUrl = physicalCopy(fileUrl);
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
                  ?, ?, 'purchase', ?,
                  ?::uuid, ?, 0
                )
                """,
                newId, deviceId, device.get("device_code"), device.get("device_name"), title,
                newUrl, fileName, fileSize, contentType,
                nextSortOrder(deviceId), rotateAngle, marker,
                audit.get("created_by"), audit.get("created_by_name"));
        SoftDeleteSupport.applyChannels(jdbc, ARCHIVE, newId,
                Map.of("client", client == null ? "web" : client), "create_channel");
    }

    private List<EntityRef> collectPurchaseRefs(UUID deviceId, Map<String, Object> device) {
        LinkedHashMap<String, EntityRef> map = new LinkedHashMap<>();
        var links = jdbc.queryForList("""
                SELECT doc_entity_type, doc_id FROM purchase_doc_item_device
                WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_doc_item_device", null),
                deviceId);
        for (Map<String, Object> link : links) {
            String type = str(link.get("doc_entity_type"));
            UUID docId = parseUuid(link.get("doc_id"));
            if (type == null || docId == null) continue;
            putRef(map, type, docId);
            expandUpstream(map, type, docId);
        }
        UUID contractId = parseUuid(device.get("contract_id"));
        if (contractId != null) {
            putRef(map, "purchase_contract", contractId);
            expandUpstream(map, "purchase_contract", contractId);
        }
        return new ArrayList<>(map.values());
    }

    private void expandUpstream(LinkedHashMap<String, EntityRef> map, String docType, UUID docId) {
        if ("purchase_acceptance".equals(docType)) {
            var rows = jdbc.queryForList(
                    "SELECT contract_id FROM purchase_acceptance WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null),
                    docId);
            if (!rows.isEmpty()) {
                UUID contractId = parseUuid(rows.get(0).get("contract_id"));
                if (contractId != null) {
                    putRef(map, "purchase_contract", contractId);
                    expandUpstream(map, "purchase_contract", contractId);
                }
            }
        }
        if ("purchase_contract".equals(docType)) {
            var rows = jdbc.queryForList(
                    "SELECT project_id, business_chain_no FROM purchase_contract WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null),
                    docId);
            if (!rows.isEmpty()) {
                UUID projectId = parseUuid(rows.get(0).get("project_id"));
                if (projectId != null) {
                    var plans = jdbc.queryForList(
                            "SELECT plan_id FROM purchase_project WHERE id = ?::uuid"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_project", null),
                            projectId);
                    if (!plans.isEmpty()) {
                        UUID planId = parseUuid(plans.get(0).get("plan_id"));
                        if (planId != null) putRef(map, "purchase_plan", planId);
                    }
                }
                String chainNo = str(rows.get(0).get("business_chain_no"));
                if (chainNo != null) {
                    var chains = jdbc.queryForList(
                            "SELECT plan_id FROM purchase_biz_chain WHERE chain_no = ?"
                                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_biz_chain", null) + " LIMIT 1",
                            chainNo);
                    if (!chains.isEmpty()) {
                        UUID planId = parseUuid(chains.get(0).get("plan_id"));
                        if (planId != null) putRef(map, "purchase_plan", planId);
                    }
                }
            }
        }
        if ("purchase_plan".equals(docType)) {
            // 招标过程附件挂在明细/招标行 id 上（entity_type=purchase_bidding）
            var items = jdbc.queryForList(
                    "SELECT id FROM purchase_plan_item WHERE plan_id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null),
                    docId);
            for (Map<String, Object> item : items) {
                UUID itemId = parseUuid(item.get("id"));
                if (itemId != null) putRef(map, "purchase_bidding", itemId);
            }
            var fronts = jdbc.queryForList(
                    "SELECT id FROM purchase_front_stage WHERE plan_id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_front_stage", null),
                    docId);
            for (Map<String, Object> f : fronts) {
                UUID fid = parseUuid(f.get("id"));
                if (fid != null) putRef(map, "purchase_front_stage", fid);
            }
        }
    }

    private static void putRef(LinkedHashMap<String, EntityRef> map, String type, UUID id) {
        map.putIfAbsent(type + ":" + id, new EntityRef(type, id));
    }

    private List<Map<String, Object>> listBizDocs(String entityType, UUID entityId) {
        return jdbc.queryForList("""
                SELECT * FROM biz_doc_file
                WHERE entity_type = ? AND entity_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, BIZ_DOC, null) + """
                ORDER BY sort_order ASC, created_at ASC NULLS LAST
                """, entityType, entityId);
    }

    private boolean existsMarker(UUID deviceId, String marker) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM device_archive_file
                WHERE device_id = ?::uuid AND remark = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ARCHIVE, null),
                Integer.class, deviceId, marker);
        return n != null && n > 0;
    }

    private Map<String, Object> loadDevice(UUID deviceId) {
        var rows = jdbc.queryForList(
                "SELECT id, device_code, device_name, contract_id FROM medical_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                deviceId);
        if (rows.isEmpty()) throw new BizException(404, "设备不存在");
        return rows.get(0);
    }

    private int nextSortOrder(UUID deviceId) {
        Integer max = jdbc.queryForObject("""
                SELECT COALESCE(MAX(sort_order), -1) FROM device_archive_file
                WHERE device_id = ?::uuid AND archive_type = 'tech_doc'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ARCHIVE, null),
                Integer.class, deviceId);
        return (max == null ? -1 : max) + 1;
    }

    @SuppressWarnings("unchecked")
    private String physicalCopy(String fileUrl) {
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

    private static String sha1Short(String raw) {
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

    private static UUID parseUuid(Object raw) {
        if (raw == null) return null;
        try {
            return UUID.fromString(String.valueOf(raw).trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static String str(Object raw) {
        if (raw == null) return null;
        String s = String.valueOf(raw).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }

    private static String firstNonBlank(String... vals) {
        if (vals == null) return null;
        for (String v : vals) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }

    private record EntityRef(String entityType, UUID entityId) {}
}
