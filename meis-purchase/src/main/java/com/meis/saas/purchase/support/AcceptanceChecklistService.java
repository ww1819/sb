package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class AcceptanceChecklistService {
    private AcceptanceChecklistService() {}

    private static final List<String[]> DEFAULT_ITEMS = List.of(
            new String[]{"外观完好性检查", "设备外观无破损、锈蚀，标识清晰"},
            new String[]{"随机资料核对", "说明书、合格证、保修卡、注册证齐全"},
            new String[]{"开机自检", "通电自检正常，无报警"},
            new String[]{"基本性能测试", "主要功能参数符合合同及标书要求"},
            new String[]{"安全性能检查", "接地、漏电保护等安全项合格"},
            new String[]{"安装环境确认", "安装位置、水电条件满足要求"}
    );

    private static final List<String[]> DEFAULT_PARAMS = List.of(
            new String[]{"开箱前", "箱体是否有损坏、破坏、碰撞等说明"},
            new String[]{"开箱后", "技术资料（含说明书、合格证、图纸、保修卡、装箱清单）"},
            new String[]{"开箱后", "清点物件（物件的齐全或缺漏情况描述）"}
    );

    public static void seedDefaultItems(JdbcTemplate jdbc, UUID acceptanceId) {
        var existing = jdbc.queryForList(
                "SELECT 1 FROM purchase_acceptance_item WHERE acceptance_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_item", null) + " LIMIT 1",
                acceptanceId);
        if (!existing.isEmpty()) {
            seedDefaultMembers(jdbc, acceptanceId);
            return;
        }
        String acceptanceNo = loadAcceptanceNo(jdbc, acceptanceId);
        int order = 1;
        for (String[] item : DEFAULT_ITEMS) {
            jdbc.update("""
                INSERT INTO purchase_acceptance_item (id, acceptance_id, acceptance_no, item_name, check_standard, check_result, sort_order)
                VALUES (?::uuid, ?::uuid, ?, ?, ?, 'pending', ?)
                """, UUID.randomUUID(), acceptanceId, acceptanceNo, item[0], item[1], order++);
        }
        seedDefaultMembers(jdbc, acceptanceId);
    }

    public static void seedDefaultMembers(JdbcTemplate jdbc, UUID acceptanceId) {
        var existing = jdbc.queryForList(
                "SELECT 1 FROM purchase_acceptance_member WHERE acceptance_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_member", null) + " LIMIT 1",
                acceptanceId);
        if (!existing.isEmpty()) return;
        int order = 1;
        for (String[] p : DEFAULT_PARAMS) {
            jdbc.update("""
                INSERT INTO purchase_acceptance_member (id, acceptance_id, member_role, member_name, acceptance_content)
                VALUES (?, ?, ?, ?, ?)
                """, UUID.randomUUID(), acceptanceId, String.valueOf(order++), p[0], p[1]);
        }
    }

    public static void saveItems(JdbcTemplate jdbc, UUID acceptanceId, List<Map<String, Object>> items) {
        var ctx = com.meis.saas.common.rbac.PermissionInterceptor.CTX.get();
        UUID actorId = null;
        if (ctx != null && ctx.getUserId() != null && !ctx.getUserId().isBlank()) {
            actorId = UUID.fromString(ctx.getUserId());
        }
        String acceptanceNo = loadAcceptanceNo(jdbc, acceptanceId);
        java.util.Set<UUID> keepIds = new java.util.HashSet<>();
        int order = 1;
        for (Map<String, Object> item : items) {
            UUID rowId = parseUuid(item.get("id"));
            boolean exists = false;
            if (rowId != null) {
                exists = !jdbc.queryForList(
                        "SELECT 1 FROM purchase_acceptance_item WHERE id = ?::uuid AND acceptance_id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_item", null),
                        rowId, acceptanceId).isEmpty();
                if (!exists) {
                    // 已软删行不复活，改用新主键插入
                    rowId = UUID.randomUUID();
                }
            } else {
                rowId = UUID.randomUUID();
            }
            keepIds.add(rowId);
            if (exists) {
                jdbc.update("""
                        UPDATE purchase_acceptance_item SET
                          acceptance_no=?, item_name=?, check_standard=?, check_result=?, is_passed=?,
                          checker_id=?, remark=?, sort_order=?,
                          updated_at=NOW(), updated_by=?
                        WHERE id=?::uuid
                        """,
                        acceptanceNo, item.get("item_name"), item.get("check_standard"),
                        item.getOrDefault("check_result", "pending"), item.get("is_passed"),
                        parseUuid(item.get("checker_id")), item.get("remark"),
                        item.getOrDefault("sort_order", order++),
                        actorId, rowId);
            } else {
                jdbc.update("""
                        INSERT INTO purchase_acceptance_item (id, acceptance_id, acceptance_no, item_name, check_standard,
                        check_result, is_passed, checker_id, remark, sort_order, created_by, updated_by, is_deleted)
                        VALUES (?,?,?,?,?,?,?,?,?,?,?,?,0)
                        """,
                        rowId, acceptanceId, acceptanceNo, item.get("item_name"), item.get("check_standard"),
                        item.getOrDefault("check_result", "pending"), item.get("is_passed"),
                        parseUuid(item.get("checker_id")), item.get("remark"),
                        item.getOrDefault("sort_order", order++), actorId, actorId);
            }
        }
        softDeleteMissing(jdbc, "purchase_acceptance_item", acceptanceId, keepIds, actorId);
    }

    public static void saveMembers(JdbcTemplate jdbc, UUID acceptanceId, List<Map<String, Object>> members) {
        var ctx = com.meis.saas.common.rbac.PermissionInterceptor.CTX.get();
        UUID actorId = null;
        if (ctx != null && ctx.getUserId() != null && !ctx.getUserId().isBlank()) {
            actorId = UUID.fromString(ctx.getUserId());
        }
        java.util.Set<UUID> keepIds = new java.util.HashSet<>();
        for (Map<String, Object> m : members) {
            String paramNo = blankToNull(m.get("member_role"));
            String project = blankToNull(m.get("member_name"));
            String content = blankToNull(m.get("acceptance_content"));
            String result = blankToNull(m.get("acceptance_result"));
            String remark = blankToNull(m.get("remark"));
            if (paramNo == null && project == null && content == null && result == null && remark == null) {
                continue;
            }
            if (paramNo == null) paramNo = "";
            UUID userId = parseUuid(m.get("user_id"));
            if ((project == null || project.isBlank()) && userId != null) {
                project = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
            }
            UUID rowId = parseUuid(m.get("id"));
            boolean exists = false;
            if (rowId != null) {
                exists = !jdbc.queryForList(
                        "SELECT 1 FROM purchase_acceptance_member WHERE id = ?::uuid AND acceptance_id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_member", null),
                        rowId, acceptanceId).isEmpty();
                if (!exists) {
                    rowId = UUID.randomUUID();
                }
            } else {
                rowId = UUID.randomUUID();
            }
            keepIds.add(rowId);
            if (exists) {
                jdbc.update("""
                        UPDATE purchase_acceptance_member SET
                          member_role=?, user_id=?, member_name=?, acceptance_content=?, acceptance_result=?,
                          signed_at=?, signature_url=?, remark=?,
                          updated_at=NOW(), updated_by=?
                        WHERE id=?::uuid
                        """,
                        paramNo, userId, project, content, result,
                        m.get("signed_at"), m.get("signature_url"), remark,
                        actorId, rowId);
            } else {
                jdbc.update("""
                        INSERT INTO purchase_acceptance_member (id, acceptance_id, member_role, user_id,
                        member_name, acceptance_content, acceptance_result, signed_at, signature_url, remark,
                        created_by, updated_by, is_deleted)
                        VALUES (?,?,?,?,?,?,?,?,?,?,?,?,0)
                        """,
                        rowId, acceptanceId, paramNo, userId,
                        project, content, result,
                        m.get("signed_at"), m.get("signature_url"), remark,
                        actorId, actorId);
            }
        }
        softDeleteMissing(jdbc, "purchase_acceptance_member", acceptanceId, keepIds, actorId);
    }

    private static void softDeleteMissing(JdbcTemplate jdbc, String table, UUID acceptanceId,
                                          java.util.Set<UUID> keepIds, UUID actorId) {
        if (!"purchase_acceptance_item".equals(table) && !"purchase_acceptance_member".equals(table)) {
            throw new IllegalArgumentException("unsupported table");
        }
        if (keepIds.isEmpty()) {
            jdbc.update("""
                    UPDATE %s
                    SET is_deleted = 1, deleted_at = NOW(), deleted_by = ?,
                        updated_at = NOW(), updated_by = ?
                    WHERE acceptance_id = ?::uuid AND COALESCE(is_deleted, 0) = 0
                    """.formatted(table),
                    actorId, actorId, acceptanceId);
            return;
        }
        StringBuilder in = new StringBuilder();
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(actorId);
        args.add(actorId);
        args.add(acceptanceId);
        for (UUID kid : keepIds) {
            if (in.length() > 0) in.append(',');
            in.append('?');
            args.add(kid);
        }
        jdbc.update("""
                UPDATE %s
                SET is_deleted = 1, deleted_at = NOW(), deleted_by = ?,
                    updated_at = NOW(), updated_by = ?
                WHERE acceptance_id = ?::uuid AND COALESCE(is_deleted, 0) = 0 AND id NOT IN (%s)
                """.formatted(table, in),
                args.toArray());
    }

    public static void saveDevices(JdbcTemplate jdbc, UUID acceptanceId, List<Map<String, Object>> devices) {
        var ctx = com.meis.saas.common.rbac.PermissionInterceptor.CTX.get();
        UUID actorId = null;
        String actorName = null;
        if (ctx != null && ctx.getUserId() != null && !ctx.getUserId().isBlank()) {
            actorId = UUID.fromString(ctx.getUserId());
            actorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, actorId);
        }
        String acceptanceNo = loadAcceptanceNo(jdbc, acceptanceId);
        UUID headerContractId = loadHeaderContractId(jdbc, acceptanceId);
        Set<UUID> touchedItems = new HashSet<>(loadLinkedContractItemIds(jdbc, acceptanceId));
        assertImportWithinRemaining(jdbc, acceptanceId, headerContractId, devices);
        java.util.Set<UUID> keepIds = new java.util.HashSet<>();
        int order = 1;
        for (Map<String, Object> row : devices) {
            String deviceName = blankToNull(row.get("device_name"));
            if (deviceName == null) continue;
            UUID manufacturerId = parseUuid(row.get("manufacturer_id"));
            String manufacturerName = blankToNull(row.get("manufacturer_name"));
            if (manufacturerId != null) {
                var mf = jdbc.queryForList(
                        "SELECT manufacturer_name FROM manufacturer WHERE id = ?"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "manufacturer", null),
                        manufacturerId);
                if (!mf.isEmpty()) {
                    manufacturerName = blankToNull(mf.get(0).get("manufacturer_name"));
                }
            }
            Object qty = toDecimalOrNull(row.get("quantity"));
            Object price = toDecimalOrNull(row.get("unit_price"));
            Object amount = toDecimalOrNull(row.get("amount"));
            if (amount == null) {
                Double qn = toDouble(qty);
                Double pn = toDouble(price);
                if (qn != null && pn != null) {
                    amount = Math.round(qn * pn * 100.0) / 100.0;
                }
            }
            UUID rowId = parseUuid(row.get("id"));
            boolean exists = false;
            if (rowId != null) {
                exists = !jdbc.queryForList(
                        "SELECT 1 FROM purchase_acceptance_device WHERE id = ? AND acceptance_id = ?"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", null),
                        rowId, acceptanceId).isEmpty();
                if (!exists) {
                    rowId = UUID.randomUUID();
                }
            } else {
                rowId = UUID.randomUUID();
            }
            keepIds.add(rowId);
            UUID contractItemId = parseUuid(row.get("contract_item_id"));
            UUID lineContractId = parseUuid(row.get("contract_id"));
            String contractCode = blankToNull(row.get("contract_code"));
            if (contractItemId != null) {
                var ci = jdbc.queryForList("""
                        SELECT ci.contract_id, COALESCE(ci.contract_code, c.contract_code) AS contract_code
                        FROM purchase_contract_item ci
                        LEFT JOIN purchase_contract c ON c.id = ci.contract_id
                        WHERE ci.id = ?
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", "ci"),
                        contractItemId);
                if (ci.isEmpty()) throw new BizException(400, "合同明细不存在或已删除");
                lineContractId = parseUuid(ci.get(0).get("contract_id"));
                contractCode = blankToNull(ci.get(0).get("contract_code"));
                touchedItems.add(contractItemId);
            }
            String lineResult = normalizeLineResult(row.get("line_accept_result"));
            String lineReason = blankToNull(row.get("line_accept_reason"));
            if ("failed".equals(lineResult) && lineReason == null) {
                throw new BizException(400, "明细「" + deviceName + "」不合格须填写原因");
            }
            if (exists) {
                jdbc.update("""
                        UPDATE purchase_acceptance_device SET
                          device_name=?, specification=?, brand=?, quantity=?, unit_price=?, amount=?,
                          manufacturer_id=?, manufacturer_name=?, sort_order=?,
                          contract_item_id=?, contract_id=?, contract_code=?, acceptance_no=?,
                          line_accept_result=?, line_accept_reason=?,
                          updated_at=NOW(), updated_by=?, updated_by_name=?
                        WHERE id=?
                        """,
                        deviceName, blankToNull(row.get("specification")), blankToNull(row.get("brand")),
                        qty, price, amount, manufacturerId, manufacturerName, order++,
                        contractItemId, lineContractId, contractCode, acceptanceNo,
                        lineResult, lineReason,
                        actorId, actorName, rowId);
            } else {
                jdbc.update("""
                        INSERT INTO purchase_acceptance_device (
                            id, acceptance_id, device_name, specification, brand, quantity, unit_price, amount,
                            manufacturer_id, manufacturer_name, sort_order,
                            contract_item_id, contract_id, contract_code, acceptance_no,
                            line_accept_result, line_accept_reason,
                            created_at, updated_at, created_by, created_by_name, updated_by, updated_by_name, is_deleted
                        ) VALUES (
                            ?, ?, ?, ?, ?, ?, ?, ?,
                            ?, ?, ?,
                            ?, ?, ?, ?,
                            ?, ?,
                            NOW(), NOW(), ?, ?, ?, ?, 0
                        )
                        """,
                        rowId, acceptanceId, deviceName,
                        blankToNull(row.get("specification")),
                        blankToNull(row.get("brand")),
                        qty, price, amount,
                        manufacturerId, manufacturerName, order++,
                        contractItemId, lineContractId, contractCode, acceptanceNo,
                        lineResult, lineReason,
                        actorId, actorName, actorId, actorName);
            }
        }
        if (keepIds.isEmpty()) {
            jdbc.update("""
                    UPDATE purchase_acceptance_device
                    SET is_deleted = 1, deleted_at = NOW(), deleted_by = ?, deleted_by_name = ?,
                        updated_at = NOW(), updated_by = ?, updated_by_name = ?
                    WHERE acceptance_id = ? AND is_deleted = 0
                    """, actorId, actorName, actorId, actorName, acceptanceId);
        } else {
            StringBuilder in = new StringBuilder();
            java.util.List<Object> args = new java.util.ArrayList<>();
            args.add(actorId);
            args.add(actorName);
            args.add(actorId);
            args.add(actorName);
            args.add(acceptanceId);
            for (UUID kid : keepIds) {
                if (in.length() > 0) in.append(',');
                in.append('?');
                args.add(kid);
            }
            jdbc.update("""
                    UPDATE purchase_acceptance_device
                    SET is_deleted = 1, deleted_at = NOW(), deleted_by = ?, deleted_by_name = ?,
                        updated_at = NOW(), updated_by = ?, updated_by_name = ?
                    WHERE acceptance_id = ? AND is_deleted = 0 AND id NOT IN (""" + in + ")",
                    args.toArray());
        }
        refreshOccupiedQty(jdbc, touchedItems);
    }

    public static void copyContractDevices(JdbcTemplate jdbc, UUID acceptanceId, UUID contractId) {
        var items = jdbc.queryForList("""
                SELECT id AS contract_item_id, contract_id, contract_code,
                       device_name, specification, brand, quantity, unit_price, amount,
                       manufacturer_id, manufacturer_name
                FROM purchase_contract_item
                WHERE contract_id = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", null) + """
                ORDER BY sort_order ASC NULLS LAST, created_at ASC NULLS LAST
                """, contractId);
        if (items.isEmpty()) return;
        saveDevices(jdbc, acceptanceId, items);
    }

    /** 整单结果：全部合格才可置合格；有不合格才可置不合格或显式部分合格。 */
    public static void assertWholeOrderResult(JdbcTemplate jdbc, UUID acceptanceId) {
        var head = jdbc.queryForList(
                "SELECT acceptance_result FROM purchase_acceptance WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null), acceptanceId);
        if (head.isEmpty()) return;
        String result = blankToNull(head.get(0).get("acceptance_result"));
        if (result == null) result = "in_progress";
        var lines = jdbc.queryForList("""
                SELECT line_accept_result FROM purchase_acceptance_device
                WHERE acceptance_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", null), acceptanceId);
        int passed = 0;
        int failed = 0;
        for (Map<String, Object> line : lines) {
            String r = blankToNull(line.get("line_accept_result"));
            if ("passed".equals(r)) passed++;
            else if ("failed".equals(r)) failed++;
        }
        int total = lines.size();
        switch (result) {
            case "in_progress" -> { }
            case "passed" -> {
                if (total == 0 || passed != total) {
                    throw new BizException(400, "全部明细均为合格后，才可将整单置为合格");
                }
            }
            case "failed" -> {
                if (failed == 0) {
                    throw new BizException(400, "存在不合格明细时，才可将整单置为不合格");
                }
            }
            case "partial_passed" -> {
                if (passed == 0 || failed == 0) {
                    throw new BizException(400, "部分合格须同时存在合格与不合格明细");
                }
            }
            default -> throw new BizException(400, "整单验收结果无效");
        }
    }

    /** 合同「已经验收」仅当明细已全部引入且关联行均为合格、验收单均已给出结论。 */
    public static boolean refreshContractAcceptanceStatus(JdbcTemplate jdbc, UUID contractId) {
        if (contractId == null) return false;
        Integer itemCount = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_contract_item
                WHERE contract_id = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", null),
                Integer.class, contractId);
        Integer openItems = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_contract_item
                WHERE contract_id = ?
                  AND COALESCE(quantity, 0) > COALESCE(occupied_qty, 0)
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", null),
                Integer.class, contractId);
        Integer badLines = jdbc.queryForObject("""
                SELECT COUNT(*)::int
                FROM purchase_acceptance_device d
                JOIN purchase_acceptance a ON a.id = d.acceptance_id
                WHERE a.contract_id = ?
                  AND COALESCE(d.line_accept_result, 'pending') <> 'passed'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", "d")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a"),
                Integer.class, contractId);
        Integer openHeaders = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_acceptance
                WHERE contract_id = ?
                  AND COALESCE(acceptance_result, 'in_progress') = 'in_progress'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null),
                Integer.class, contractId);
        Integer headerCount = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_acceptance
                WHERE contract_id = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null),
                Integer.class, contractId);
        String next = "pending";
        if (itemCount != null && itemCount > 0
                && headerCount != null && headerCount > 0
                && openItems != null && openItems == 0
                && badLines != null && badLines == 0
                && (openHeaders == null || openHeaders == 0)) {
            next = "passed";
        }
        int n = jdbc.update("""
                UPDATE purchase_contract
                SET acceptance_status = ?, updated_at = NOW()
                WHERE id = ? AND COALESCE(acceptance_status, '') <> ?
                """, next, contractId, next);
        return n > 0;
    }

    public static void refreshOccupiedQty(JdbcTemplate jdbc, Collection<UUID> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) return;
        for (UUID itemId : itemIds) {
            if (itemId == null) continue;
            jdbc.update("""
                    UPDATE purchase_contract_item ci SET
                      occupied_qty = COALESCE((
                        SELECT SUM(COALESCE(d.quantity, 0))
                        FROM purchase_acceptance_device d
                        JOIN purchase_acceptance a ON a.id = d.acceptance_id
                        WHERE d.contract_item_id = ci.id
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", "d")
                    + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a") + """
                      ), 0),
                      updated_at = NOW()
                    WHERE ci.id = ?
                    """, itemId);
        }
    }

    public static String normalizeAcceptanceResult(Object raw) {
        String s = blankToNull(raw);
        if (s == null) return "in_progress";
        if ("in_progress".equals(s) || "passed".equals(s) || "failed".equals(s) || "partial_passed".equals(s)) {
            return s;
        }
        throw new BizException(400, "整单验收结果无效（进行中/合格/不合格/部分合格）");
    }

    private static void assertImportWithinRemaining(JdbcTemplate jdbc, UUID acceptanceId, UUID headerContractId,
                                                    List<Map<String, Object>> devices) {
        Map<UUID, BigDecimal> requested = new LinkedHashMap<>();
        Set<UUID> contracts = new HashSet<>();
        for (Map<String, Object> row : devices) {
            if (blankToNull(row.get("device_name")) == null) continue;
            UUID itemId = parseUuid(row.get("contract_item_id"));
            if (itemId == null) continue;
            BigDecimal q = toBigDecimal(row.get("quantity"));
            if (q == null || q.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BizException(400, "引入合同明细的数量须大于 0");
            }
            requested.merge(itemId, q, BigDecimal::add);
        }
        for (Map.Entry<UUID, BigDecimal> e : requested.entrySet()) {
            var ci = jdbc.queryForList("""
                    SELECT device_name, contract_id, COALESCE(quantity, 0) AS quantity
                    FROM purchase_contract_item WHERE id = ?
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", null), e.getKey());
            if (ci.isEmpty()) throw new BizException(400, "合同明细不存在或已删除");
            UUID itemContractId = parseUuid(ci.get(0).get("contract_id"));
            if (itemContractId != null) contracts.add(itemContractId);
            if (contracts.size() > 1) {
                throw new BizException(400, "一次验收单只能引入同一合同的明细");
            }
            if (headerContractId != null && itemContractId != null && !headerContractId.equals(itemContractId)) {
                throw new BizException(400, "验收明细必须属于本验收单关联的合同");
            }
            BigDecimal contractQty = toBigDecimal(ci.get(0).get("quantity"));
            if (contractQty == null) contractQty = BigDecimal.ZERO;
            BigDecimal occupiedOther = occupiedByOthers(jdbc, e.getKey(), acceptanceId);
            BigDecimal remain = contractQty.subtract(occupiedOther);
            if (e.getValue().compareTo(remain) > 0) {
                String name = String.valueOf(ci.get(0).get("device_name"));
                throw new BizException(400, "合同明细「" + name + "」剩余可引入 "
                        + remain.stripTrailingZeros().toPlainString()
                        + "，本次 " + e.getValue().stripTrailingZeros().toPlainString()
                        + "，不能超额引入");
            }
        }
    }

    private static BigDecimal occupiedByOthers(JdbcTemplate jdbc, UUID contractItemId, UUID acceptanceId) {
        var rows = jdbc.queryForList("""
                SELECT COALESCE(SUM(COALESCE(d.quantity, 0)), 0) AS qty
                FROM purchase_acceptance_device d
                JOIN purchase_acceptance a ON a.id = d.acceptance_id
                WHERE d.contract_item_id = ?
                  AND d.acceptance_id <> ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", "d")
                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", "a"),
                contractItemId, acceptanceId);
        if (rows.isEmpty()) return BigDecimal.ZERO;
        BigDecimal q = toBigDecimal(rows.get(0).get("qty"));
        return q == null ? BigDecimal.ZERO : q;
    }

    private static Set<UUID> loadLinkedContractItemIds(JdbcTemplate jdbc, UUID acceptanceId) {
        Set<UUID> ids = new HashSet<>();
        var rows = jdbc.queryForList("""
                SELECT contract_item_id FROM purchase_acceptance_device
                WHERE acceptance_id = ? AND contract_item_id IS NOT NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_device", null), acceptanceId);
        for (Map<String, Object> row : rows) {
            UUID id = parseUuid(row.get("contract_item_id"));
            if (id != null) ids.add(id);
        }
        return ids;
    }

    private static UUID loadHeaderContractId(JdbcTemplate jdbc, UUID acceptanceId) {
        var rows = jdbc.queryForList(
                "SELECT contract_id FROM purchase_acceptance WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null), acceptanceId);
        if (rows.isEmpty()) return null;
        return parseUuid(rows.get(0).get("contract_id"));
    }

    private static String normalizeLineResult(Object raw) {
        String s = blankToNull(raw);
        if (s == null) return "pending";
        if ("pending".equals(s) || "passed".equals(s) || "failed".equals(s)) return s;
        throw new BizException(400, "行验收结果无效（待验/合格/不合格）");
    }

    private static BigDecimal toBigDecimal(Object v) {
        Object d = toDecimalOrNull(v);
        return d instanceof BigDecimal b ? b : null;
    }

    public static boolean allItemsPassed(JdbcTemplate jdbc, UUID acceptanceId) {
        var failed = jdbc.queryForList("""
            SELECT id FROM purchase_acceptance_item
            WHERE acceptance_id = ?::uuid AND (is_passed IS NOT TRUE OR check_result = 'failed')
            """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance_item", null), acceptanceId);
        return failed.isEmpty();
    }

    private static String loadAcceptanceNo(JdbcTemplate jdbc, UUID acceptanceId) {
        var rows = jdbc.queryForList("SELECT acceptance_no FROM purchase_acceptance WHERE id = ?::uuid", acceptanceId);
        return rows.isEmpty() ? null : blankToNull(rows.get(0).get("acceptance_no"));
    }

    private static UUID parseUuid(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        if (s.isEmpty()) return null;
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String blankToNull(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static Object toDecimalOrNull(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        String s = v.toString().trim();
        if (s.isEmpty()) return null;
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Double toDouble(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(v.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
