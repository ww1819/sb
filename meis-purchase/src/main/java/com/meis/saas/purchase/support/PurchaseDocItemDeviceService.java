package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * 采购单据明细 ↔ 台账关联（PLT-PUR-DEV-LINK-01）。
 * 明细 1 : N 台账；一行一台账；从台账新增幂等。
 */
@Service
@RequiredArgsConstructor
public class PurchaseDocItemDeviceService {
    private static final String TABLE = "purchase_doc_item_device";

    private final JdbcTemplate jdbc;
    private final PurchaseDocArchiveService archiveService;

    public List<Map<String, Object>> listByDoc(String docEntityType, UUID docId) {
        return jdbc.queryForList("""
                SELECT * FROM purchase_doc_item_device
                WHERE doc_entity_type = ? AND doc_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                 ORDER BY created_at ASC NULLS LAST, id
                """, docEntityType, docId);
    }

    public List<Map<String, Object>> listByItem(String itemEntityType, UUID itemId) {
        return jdbc.queryForList("""
                SELECT * FROM purchase_doc_item_device
                WHERE item_entity_type = ? AND item_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                 ORDER BY created_at ASC NULLS LAST, id
                """, itemEntityType, itemId);
    }

    public List<Map<String, Object>> listByDevice(UUID deviceId) {
        return jdbc.queryForList("""
                SELECT * FROM purchase_doc_item_device
                WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                 ORDER BY created_at DESC NULLS LAST
                """, deviceId);
    }

    public int countByItem(String itemEntityType, UUID itemId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_doc_item_device
                WHERE item_entity_type = ? AND item_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                Integer.class, itemEntityType, itemId);
        return n == null ? 0 : n;
    }

    /** 是否已在该单据下关联过该台账（幂等） */
    public boolean existsOnDoc(String docEntityType, UUID docId, UUID deviceId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_doc_item_device
                WHERE doc_entity_type = ? AND doc_id = ?::uuid AND device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                Integer.class, docEntityType, docId, deviceId);
        return n != null && n > 0;
    }

    @Transactional
    public Map<String, Object> linkDevices(String itemEntityType, UUID itemId, List<UUID> deviceIds,
                                           Map<String, Object> channelBody) {
        ItemMeta meta = requireMeta(itemEntityType);
        Map<String, Object> item = loadItem(meta, itemId);
        UUID docId = UUID.fromString(item.get(meta.docIdColumn).toString());
        assertDocWritable(meta.docEntityType, docId);
        if ("purchase_acceptance_device".equals(itemEntityType)) {
            assertNoOpenPreDevice(itemId);
        }
        int qty = toInt(item.get("quantity"), 1);
        int existing = countByItem(itemEntityType, itemId);
        List<Map<String, Object>> created = new ArrayList<>();
        int skipped = 0;
        for (UUID deviceId : deviceIds) {
            if (deviceId == null) continue;
            if (linkExists(itemEntityType, itemId, deviceId)) {
                skipped++;
                continue;
            }
            if (existing + created.size() >= qty) {
                throw new BizException(400, "关联台账数量不得超过明细数量 " + qty);
            }
            Map<String, Object> device = loadDevice(deviceId);
            created.add(insertLink(itemEntityType, itemId, meta.docEntityType, docId,
                    bizNoOf(meta.docEntityType, docId), device, channelBody));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("created", created);
        out.put("skipped", skipped);
        out.put("links", listByItem(itemEntityType, itemId));
        return out;
    }

    /**
     * 从台账新增：每台各建一条明细(qty=1)+关联；同一单据已关联过的 device 跳过（幂等）。
     */
    @Transactional
    public Map<String, Object> fromDevices(String docEntityType, UUID docId, List<UUID> deviceIds,
                                           Map<String, Object> channelBody) {
        if (!"purchase_plan".equals(docEntityType) && !"purchase_contract".equals(docEntityType)) {
            throw new BizException(400, "「从台账新增」当前支持采购申请/计划与合同");
        }
        assertDocWritable(docEntityType, docId);
        List<Map<String, Object>> createdItems = new ArrayList<>();
        List<Map<String, Object>> createdLinks = new ArrayList<>();
        int skipped = 0;
        for (UUID deviceId : deviceIds) {
            if (deviceId == null) continue;
            if (existsOnDoc(docEntityType, docId, deviceId)) {
                skipped++;
                continue;
            }
            Map<String, Object> device = loadDevice(deviceId);
            UUID itemId = UUID.randomUUID();
            String name = firstNonBlank(str(device.get("device_name")), "未命名设备");
            String itemEntityType;
            if ("purchase_contract".equals(docEntityType)) {
                itemEntityType = "purchase_contract_item";
                jdbc.update("""
                        INSERT INTO purchase_contract_item (
                          id, contract_id, device_name, specification, brand, quantity, unit_price, amount,
                          manufacturer_id
                        ) VALUES (?::uuid, ?::uuid, ?, ?, ?, 1, 0, 0, ?::uuid)
                        """,
                        itemId, docId, name,
                        blankToNull(device.get("specification")),
                        blankToNull(device.get("brand")),
                        uuidOrNull(device.get("manufacturer_id")));
            } else {
                itemEntityType = "purchase_plan_item";
                jdbc.update("""
                        INSERT INTO purchase_plan_item (id, plan_id, device_name, quantity, estimated_price, total_price,
                          specification, category_id, brand_intent, priority)
                        VALUES (?::uuid, ?::uuid, ?, 1, 0, 0, ?, ?::uuid, ?, 1)
                        """,
                        itemId, docId, name,
                        blankToNull(device.get("specification")),
                        uuidOrNull(device.get("category_id")),
                        blankToNull(device.get("brand")));
            }
            Map<String, Object> link = insertLink(itemEntityType, itemId, docEntityType, docId,
                    bizNoOf(docEntityType, docId), device, channelBody);
            Map<String, Object> itemRow = new LinkedHashMap<>();
            itemRow.put("id", itemId.toString());
            itemRow.put("device_name", name);
            itemRow.put("quantity", 1);
            createdItems.add(itemRow);
            createdLinks.add(link);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("created_items", createdItems);
        out.put("created_links", createdLinks);
        out.put("skipped", skipped);
        return out;
    }

    @Transactional
    public void unlink(UUID linkId, Map<String, Object> channelBody) {
        Map<String, Object> row = loadLink(linkId);
        assertDocWritable(String.valueOf(row.get("doc_entity_type")),
                UUID.fromString(row.get("doc_id").toString()));
        SoftDeleteSupport.softDelete(jdbc, TABLE, linkId.toString(),
                channelBody == null ? null : String.valueOf(channelBody.getOrDefault("client", "web")));
    }

    @Transactional
    public void softDeleteLinksForItems(String itemEntityType, Collection<UUID> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) return;
        for (UUID itemId : itemIds) {
            List<Map<String, Object>> links = listByItem(itemEntityType, itemId);
            for (Map<String, Object> link : links) {
                SoftDeleteSupport.softDelete(jdbc, TABLE, link.get("id").toString(), "web");
            }
        }
    }

    /**
     * 保存单据时落关联（PLT-PUR-DEV-LINK-01）：明细/主单已落库后调用；幂等跳过已关联设备。
     * 支持新增态前端先带 linked_device_ids，保存同事务写入关联表。
     */
    @Transactional
    public void ensureLinksOnSave(String itemEntityType, UUID itemId, UUID docId,
                                  Collection<UUID> deviceIds, Map<String, Object> channelBody) {
        if (deviceIds == null || deviceIds.isEmpty()) return;
        ItemMeta meta = requireMeta(itemEntityType);
        Map<String, Object> item = loadItem(meta, itemId);
        assertDocWritable(meta.docEntityType, docId);
        int qty = toInt(item.get("quantity"), 1);
        for (UUID deviceId : deviceIds) {
            if (deviceId == null) continue;
            if (linkExists(itemEntityType, itemId, deviceId)) continue;
            if (existsOnDoc(meta.docEntityType, docId, deviceId)) continue;
            int existing = countByItem(itemEntityType, itemId);
            if (existing >= qty) {
                throw new BizException(400, "关联台账数量不得超过明细数量 " + qty);
            }
            Map<String, Object> device = loadDevice(deviceId);
            insertLink(itemEntityType, itemId, meta.docEntityType, docId,
                    bizNoOf(meta.docEntityType, docId), device, channelBody);
        }
    }

    /** 从明细 payload 解析 linked_device_ids / link_device_id（非表字段）。 */
    public static List<UUID> parseLinkedDeviceIds(Map<String, Object> item) {
        if (item == null) return List.of();
        LinkedHashSet<UUID> ids = new LinkedHashSet<>();
        Object raw = item.get("linked_device_ids");
        if (raw instanceof Collection<?> col) {
            for (Object o : col) {
                UUID u = tryUuid(o);
                if (u != null) ids.add(u);
            }
        } else if (raw instanceof String s && !s.isBlank()) {
            for (String part : s.split(",")) {
                UUID u = tryUuid(part.trim());
                if (u != null) ids.add(u);
            }
        }
        UUID single = tryUuid(item.get("link_device_id"));
        if (single != null) ids.add(single);
        return new ArrayList<>(ids);
    }

    private static UUID tryUuid(Object o) {
        if (o == null) return null;
        String s = String.valueOf(o).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private Map<String, Object> insertLink(String itemEntityType, UUID itemId, String docEntityType, UUID docId,
                                           String bizNo, Map<String, Object> device, Map<String, Object> channelBody) {
        UUID id = UUID.randomUUID();
        UUID userId = currentUserUuid();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
        jdbc.update("""
                INSERT INTO purchase_doc_item_device (
                  id, item_entity_type, item_id, doc_entity_type, doc_id, biz_no,
                  device_id, device_code, device_name,
                  created_by, created_by_name, updated_by, updated_by_name, create_channel)
                VALUES (?::uuid, ?, ?::uuid, ?, ?::uuid, ?, ?::uuid, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, itemEntityType, itemId, docEntityType, docId, bizNo,
                UUID.fromString(device.get("id").toString()),
                blankToNull(device.get("device_code")),
                blankToNull(device.get("device_name")),
                userId, userName, userId, userName,
                channelBody != null ? blankToNull(channelBody.getOrDefault("client", "web")) : "web");
        // PUR-FILE-01：关联台账后履历深度归档（幂等；失败不阻断关联）
        try {
            String client = channelBody != null
                    ? String.valueOf(channelBody.getOrDefault("client", "web")) : "web";
            archiveService.archiveForDevice(UUID.fromString(device.get("id").toString()), client);
        } catch (Exception ignored) {
            // 附件归档失败不影响台账关联主路径
        }
        return loadLink(id);
    }

    private boolean linkExists(String itemEntityType, UUID itemId, UUID deviceId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_doc_item_device
                WHERE item_entity_type = ? AND item_id = ?::uuid AND device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                Integer.class, itemEntityType, itemId, deviceId);
        return n != null && n > 0;
    }

    private Map<String, Object> loadLink(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_doc_item_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "关联记录不存在");
        return rows.get(0);
    }

    private Map<String, Object> loadDevice(UUID deviceId) {
        var rows = jdbc.queryForList(
                "SELECT id, device_code, device_name, specification, category_id, brand, manufacturer_id FROM medical_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                deviceId);
        if (rows.isEmpty()) throw new BizException(404, "设备台账不存在");
        return rows.get(0);
    }

    private Map<String, Object> loadItem(ItemMeta meta, UUID itemId) {
        var rows = jdbc.queryForList(
                "SELECT * FROM " + meta.itemTable + " WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, meta.itemTable, null),
                itemId);
        if (rows.isEmpty()) throw new BizException(404, "单据明细不存在");
        return rows.get(0);
    }

    private void assertDocWritable(String docEntityType, UUID docId) {
        if ("purchase_plan".equals(docEntityType)) {
            var rows = jdbc.queryForList(
                    "SELECT apply_confirm_status, void_status FROM purchase_plan WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                    docId);
            if (rows.isEmpty()) throw new BizException(404, "采购申请不存在");
            if ("voided".equals(String.valueOf(rows.get(0).get("void_status")))) {
                throw new BizException(400, "申请单已作废，不可关联台账");
            }
            if ("confirmed".equals(String.valueOf(rows.get(0).get("apply_confirm_status")))) {
                throw new BizException(400, "申请单已确认，不可关联台账");
            }
            return;
        }
        // 其它单据：存在即允许（后续按各单据锁定状态扩展）
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*)::int FROM " + docEntityType + " WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, docEntityType, null),
                Integer.class, docId);
        if (n == null || n < 1) throw new BizException(404, "单据不存在");
    }

    private String bizNoOf(String docEntityType, UUID docId) {
        if ("purchase_plan".equals(docEntityType)) {
            var rows = jdbc.queryForList("SELECT plan_code FROM purchase_plan WHERE id = ?::uuid", docId);
            return rows.isEmpty() ? null : str(rows.get(0).get("plan_code"));
        }
        if ("purchase_acceptance".equals(docEntityType)) {
            var rows = jdbc.queryForList("SELECT acceptance_no FROM purchase_acceptance WHERE id = ?::uuid", docId);
            return rows.isEmpty() ? null : str(rows.get(0).get("acceptance_no"));
        }
        if ("purchase_contract".equals(docEntityType)) {
            var rows = jdbc.queryForList("SELECT contract_code FROM purchase_contract WHERE id = ?::uuid", docId);
            return rows.isEmpty() ? null : str(rows.get(0).get("contract_code"));
        }
        return null;
    }

    private static ItemMeta requireMeta(String itemEntityType) {
        ItemMeta m = ITEM_META.get(itemEntityType);
        if (m == null) throw new BizException(400, "不支持的明细类型: " + itemEntityType);
        return m;
    }

    private void assertNoOpenPreDevice(UUID acceptanceDeviceId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_pre_device
                WHERE acceptance_device_id = ?::uuid
                  AND status IN ('draft','pending_review','approved')
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", null),
                Integer.class, acceptanceDeviceId);
        if (n != null && n > 0) {
            throw new BizException(400, "该验收明细已有未转正预台账，请先转正或作废后再关联已有台账");
        }
    }

    private static final Map<String, ItemMeta> ITEM_META = Map.of(
            "purchase_plan_item", new ItemMeta("purchase_plan_item", "purchase_plan", "plan_id"),
            "purchase_contract_item", new ItemMeta("purchase_contract_item", "purchase_contract", "contract_id"),
            "purchase_acceptance_device", new ItemMeta("purchase_acceptance_device", "purchase_acceptance", "acceptance_id")
    );

    private record ItemMeta(String itemTable, String docEntityType, String docIdColumn) {}

    private static UUID currentUserUuid() {
        String uid = TenantContext.getUserId();
        if (uid == null || uid.isBlank()) return null;
        try {
            return UUID.fromString(uid);
        } catch (Exception e) {
            return null;
        }
    }

    private static int toInt(Object v, int def) {
        if (v == null) return def;
        if (v instanceof Number n) return n.intValue();
        try {
            return (int) Math.round(Double.parseDouble(v.toString().trim()));
        } catch (Exception e) {
            return def;
        }
    }

    private static Object uuidOrNull(Object v) {
        if (v == null || String.valueOf(v).isBlank()) return null;
        return v.toString();
    }

    private static String blankToNull(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static String str(Object v) {
        return v == null ? null : v.toString();
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        return b;
    }
}
