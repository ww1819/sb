package com.meis.saas.purchase.support;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.rbac.PermissionSupport;
import com.meis.saas.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** PUR-STATUS-ORTHO-01 批次1 / 1.1：独立组包单（chain 双写 + void）。 */
@Service
@RequiredArgsConstructor
public class PurchasePackageService {
    private static final String TABLE = "purchase_package";
    private static final String ITEM_TABLE = "purchase_package_item";

    private final JdbcTemplate jdbc;
    private final PurchaseBizChainService bizChainService;
    private final DocChangeLogService docChangeLog;
    private final PurchaseDownstreamRefSupport downstreamRefSupport;

    /** 可选入组包的已确认申请明细（含剩余可引用量）。 */
    public PageResult<Map<String, Object>> candidateItems(PageQuery query, UUID excludePackageId) {
        StringBuilder where = new StringBuilder("""
                 WHERE COALESCE(i.is_deleted, 0) = 0
                   AND COALESCE(p.is_deleted, 0) = 0
                   AND COALESCE(p.apply_confirm_status, '') = 'confirmed'
                """);
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (p.plan_code ILIKE ? OR i.device_name ILIKE ? OR i.order_no ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        DataScopeHelper.append(where, args, jdbc, "p.created_by", "p.dept_id");
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_plan_item i JOIN purchase_plan p ON p.id = i.plan_id" + where,
                Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT i.id AS plan_item_id, i.plan_id, p.plan_code, i.order_no,
                       i.device_name, i.specification, i.quantity, i.estimated_price AS unit_price,
                       p.dept_name
                FROM purchase_plan_item i
                JOIN purchase_plan p ON p.id = i.plan_id
                """ + where + " ORDER BY p.confirmed_at DESC NULLS LAST, i.created_at DESC LIMIT ? OFFSET ?",
                pageArgs.toArray());
        for (Map<String, Object> row : rows) {
            UUID planItemId = uuidOrNull(row.get("plan_item_id"));
            BigDecimal sourceQty = PurchaseQtyOccupancy.bd(row.get("quantity"));
            BigDecimal occupied = occupiedQty(planItemId, excludePackageId);
            BigDecimal available = PurchaseQtyOccupancy.available(sourceQty, occupied);
            row.put("source_qty", sourceQty);
            row.put("occupied_qty", occupied);
            row.put("available_qty", available);
        }
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public PageResult<Map<String, Object>> page(PageQuery query, String lockStatus, String selfCheck) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "p"));
        List<Object> args = new ArrayList<>();
        FilterCsvSupport.appendStrIn(where, args, "p.package_lock_status", lockStatus);
        FilterCsvSupport.appendStrIn(where, args, "p.self_check_status", selfCheck);
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (p.package_no ILIKE ? OR p.title ILIKE ? OR p.dept_name ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        DataScopeHelper.append(where, args, jdbc, "p.created_by", "p.dept_id");
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_package p" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT p.*,
                  (SELECT COUNT(*) FROM purchase_package_item i
                    WHERE i.package_id = p.id
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, ITEM_TABLE, "i") + """
                  ) AS item_count
                FROM purchase_package p
                """ + where + " ORDER BY p.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        com.meis.saas.common.persistence.ListAuditSupport.enrichAll(rows);
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        Map<String, Object> row = load(id);
        List<Map<String, Object>> items = listItems(id);
        for (Map<String, Object> it : items) {
            UUID planItemId = uuidOrNull(it.get("plan_item_id"));
            BigDecimal sourceQty = sourceQtyOf(planItemId);
            BigDecimal occupiedOther = occupiedQty(planItemId, id);
            BigDecimal available = PurchaseQtyOccupancy.available(sourceQty, occupiedOther);
            it.put("source_qty", sourceQty);
            it.put("occupied_qty", occupiedOther);
            it.put("available_qty", available);
        }
        row.put("items", items);
        return row;
    }

    private BigDecimal sourceQtyOf(UUID planItemId) {
        if (planItemId == null) return BigDecimal.ZERO;
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT quantity FROM purchase_plan_item WHERE id = ?::uuid AND COALESCE(is_deleted,0)=0",
                planItemId);
        return rows.isEmpty() ? BigDecimal.ZERO : PurchaseQtyOccupancy.bd(rows.get(0).get("quantity"));
    }

    @Transactional
    public Map<String, Object> save(Map<String, Object> body) {
        boolean hasId = body.get("id") != null && !String.valueOf(body.get("id")).isBlank();
        UUID id = hasId ? UUID.fromString(String.valueOf(body.get("id"))) : UUID.randomUUID();
        if (hasId) {
            Map<String, Object> existing = load(id);
            assertEditable(existing);
        }
        String title = str(body.get("title"));
        UUID deptId = uuidOrNull(body.get("dept_id"));
        String deptName = firstNonBlank(str(body.get("dept_name")), resolveDeptName(deptId));
        String remark = str(body.get("remark"));
        String client = OpsClientChannel.of(body);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = body.get("items") instanceof List<?> list
                ? (List<Map<String, Object>>) list : null;

        List<String> linkWarnings = new ArrayList<>();
        if (hasId) {
            List<String> sets = new ArrayList<>();
            List<Object> args = new ArrayList<>();
            sets.add("title = ?");
            args.add(title);
            sets.add("dept_id = ?::uuid");
            args.add(deptId);
            sets.add("dept_name = ?");
            args.add(deptName);
            sets.add("remark = ?");
            args.add(remark);
            SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
            args.add(id);
            jdbc.update("UPDATE purchase_package SET " + String.join(", ", sets)
                    + " WHERE id = ?::uuid"
                    + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
            SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "update_channel");
            if (items != null) {
                if (items.isEmpty()) throw new BizException(400, "组包至少保留一条明细");
                linkWarnings.addAll(collectDupPackageWarnings(id, items));
                replaceItems(id, str(load(id).get("package_no")), items, client);
                bindChainFromItems(id, items, deptId, title, client);
            } else {
                ensureChainIfMissing(id, client);
            }
        } else {
            if (items == null || items.isEmpty()) throw new BizException(400, "请选择至少一条已确认申请明细");
            linkWarnings.addAll(collectDupPackageWarnings(null, items));
            String packageNo = nextNo("PKG");
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, audit);
            jdbc.update("""
                    INSERT INTO purchase_package (
                      id, package_no, title, package_lock_status, self_check_status,
                      suspend_status, void_status, dept_id, dept_name, remark,
                      created_by, created_by_name, is_deleted
                    ) VALUES (
                      ?::uuid, ?, ?, 'unlocked', 'draft',
                      'none', 'normal', ?::uuid, ?, ?,
                      ?::uuid, ?, 0
                    )
                    """,
                    id, packageNo, title, deptId, deptName, remark,
                    audit.get("created_by"), audit.get("created_by_name"));
            SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "create_channel");
            com.meis.saas.common.persistence.RecordModeSupport.stamp(jdbc, TABLE, id, body);
            replaceItems(id, packageNo, items, client);
            bindChainFromItems(id, items, deptId, title != null && !title.isBlank() ? title : packageNo, client);
            advancePlansPackaged(items);
        }
        Map<String, Object> out = get(id);
        if (!linkWarnings.isEmpty()) out.put("link_warnings", linkWarnings);
        return out;
    }

    /** 作废 ≠ 软删；历程可查，旧关联保留。 */
    @Transactional
    public Map<String, Object> voidPackage(UUID id, Map<String, Object> body) {
        Map<String, Object> row = load(id);
        if ("voided".equals(str(row.get("void_status")))) throw new BizException(400, "已作废");
        downstreamRefSupport.assertPackageNotReferenced(id);
        touchStatus(id, "void_status", "voided", body);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(),
                "update_channel", "void_channel");
        Map<String, Object> voided = get(id);
        docChangeLog.event("purchase", "purchase_package", id, str(voided.get("package_no")),
                "void", OpsClientChannel.of(body), "组包作废");
        return voided;
    }

    @Transactional
    public Map<String, Object> selfCheck(UUID id, String action, Map<String, Object> body) {
        Map<String, Object> row = load(id);
        assertNotVoidSuspended(row);
        String cur = str(row.get("self_check_status"));
        String next;
        switch (action) {
            case "submit" -> {
                PermissionSupport.requireButton("pur_self_check_submit");
                if (!"draft".equals(cur) && !"returned".equals(cur)) {
                    throw new BizException(400, "仅草稿或退回可提交自查");
                }
                next = "submitted";
            }
            case "pass" -> {
                PermissionSupport.requireButton("pur_self_check_pass");
                if (!"submitted".equals(cur)) throw new BizException(400, "仅已交自查可通过");
                next = "passed";
            }
            case "return" -> {
                PermissionSupport.requireButton("pur_self_check_pass");
                if (!"submitted".equals(cur)) throw new BizException(400, "仅已交自查可退回");
                next = "returned";
            }
            case "reopen-draft" -> {
                if (!"returned".equals(cur)) throw new BizException(400, "仅退回可改回草稿");
                next = "draft";
            }
            default -> throw new BizException(400, "未知自查动作");
        }
        touchStatus(id, "self_check_status", next, body);
        Map<String, Object> out = get(id);
        String ev = switch (action) {
            case "submit" -> "self_check_submit";
            case "pass" -> "self_check_pass";
            case "return" -> "self_check_return";
            default -> null;
        };
        if (ev != null) {
            docChangeLog.event("purchase", "purchase_package", id, str(out.get("package_no")),
                    ev, OpsClientChannel.of(body), "组包办内自查");
        }
        return out;
    }

    @Transactional
    public Map<String, Object> lock(UUID id, Map<String, Object> body) {
        PermissionSupport.requireButton("pur_package_lock");
        Map<String, Object> row = load(id);
        assertNotVoidSuspended(row);
        if ("locked".equals(str(row.get("package_lock_status")))) {
            throw new BizException(400, "组包已锁定");
        }
        String sc = str(row.get("self_check_status"));
        // 组包自查可选：若已开自查流程则须 passed；仍为 draft 且无提交过则允许直接锁定
        if ("submitted".equals(sc) || "returned".equals(sc)) {
            throw new BizException(400, "请先完成办内自查（通过）或将自查退回后改草稿再锁定");
        }
        List<Map<String, Object>> items = listItems(id);
        if (items.isEmpty()) throw new BizException(400, "无明细不可锁定");
        UUID userId = currentUserUuid();
        String userName = userId != null ? SoftDeleteSupport.resolveUserDisplayName(jdbc, userId) : null;
        jdbc.update("""
                UPDATE purchase_package SET
                  package_lock_status = 'locked',
                  locked_at = NOW(), locked_by = ?::uuid, locked_by_name = ?,
                  updated_at = NOW(), updated_by = ?::uuid, updated_by_name = ?
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                userId, userName, userId, userName, id);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(),
                "update_channel", "lock_channel");
        Map<String, Object> locked = get(id);
        docChangeLog.event("purchase", "purchase_package", id, str(locked.get("package_no")),
                "package_lock", OpsClientChannel.of(body), "组包锁定");
        return locked;
    }

    @Transactional
    public Map<String, Object> suspend(UUID id, boolean resume, Map<String, Object> body) {
        Map<String, Object> row = load(id);
        if ("voided".equals(str(row.get("void_status")))) throw new BizException(400, "已作废不可挂起/恢复");
        String next = resume ? "none" : "suspended";
        if (!resume && "suspended".equals(str(row.get("suspend_status")))) {
            throw new BizException(400, "已挂起");
        }
        if (resume && !"suspended".equals(str(row.get("suspend_status")))) {
            throw new BizException(400, "未挂起无需恢复");
        }
        touchStatus(id, "suspend_status", next, body);
        return get(id);
    }

    /**
     * 未锁定草稿软删：头+明细同事务软删，占用立即释放（§5.12.8）。
     * 已锁定请走作废（作废亦不计入占用）。
     */
    @Transactional
    public void delete(UUID id, Map<String, Object> body) {
        Map<String, Object> row = load(id);
        if ("voided".equals(str(row.get("void_status")))) {
            throw new BizException(400, "已作废请保留追溯，勿软删");
        }
        if ("locked".equals(str(row.get("package_lock_status")))) {
            throw new BizException(400, "已锁定不可删除，请作废以释放占用");
        }
        downstreamRefSupport.assertPackageNotReferenced(id);
        String client = OpsClientChannel.of(body != null ? body : Map.of());
        // 含已软删过滤外的有效明细；再兜底按 package_id 未删行全清，避免漏行占用量
        for (Map<String, Object> item : listItems(id)) {
            SoftDeleteSupport.softDelete(jdbc, ITEM_TABLE, String.valueOf(item.get("id")), client);
        }
        jdbc.queryForList("""
                SELECT id FROM purchase_package_item
                WHERE package_id = ?::uuid AND COALESCE(is_deleted, 0) = 0
                """, id).forEach(r ->
                SoftDeleteSupport.softDelete(jdbc, ITEM_TABLE, String.valueOf(r.get("id")), client));
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(), client);
    }

    /** 以首条申请明细所属计划为主链；多计划时仍确保各计划 chain 存在。 */
    private void bindChainFromItems(UUID packageId, List<Map<String, Object>> items,
                                    UUID deptId, String title, String client) {
        UUID primaryPlanId = null;
        Set<UUID> planIds = new LinkedHashSet<>();
        for (Map<String, Object> it : items) {
            UUID planId = uuidOrNull(it.get("plan_id"));
            if (planId == null) {
                UUID planItemId = uuidOrNull(it.get("plan_item_id"));
                if (planItemId != null) {
                    Map<String, Object> pi = loadConfirmedPlanItem(planItemId);
                    planId = uuidOrNull(pi.get("plan_id"));
                }
            }
            if (planId != null) {
                planIds.add(planId);
                if (primaryPlanId == null) primaryPlanId = planId;
            }
        }
        if (primaryPlanId == null) return;
        Map<String, Object> primary = bizChainService.ensureFromPlan(primaryPlanId, client);
        for (UUID planId : planIds) {
            if (!planId.equals(primaryPlanId)) {
                bizChainService.ensureFromPlan(planId, client);
            }
        }
        writeChain(packageId, primary.get("id"), primary.get("chain_no"));
    }

    private void ensureChainIfMissing(UUID packageId, String client) {
        Map<String, Object> row = load(packageId);
        if (row.get("chain_id") != null && str(row.get("chain_no")) != null && !str(row.get("chain_no")).isBlank()) {
            return;
        }
        List<Map<String, Object>> items = listItems(packageId);
        if (items.isEmpty()) return;
        bindChainFromItems(packageId, items, uuidOrNull(row.get("dept_id")), str(row.get("title")), client);
    }

    private void writeChain(UUID packageId, Object chainId, Object chainNo) {
        if (chainId == null) return;
        jdbc.update("""
                UPDATE purchase_package SET
                  chain_id = ?::uuid, chain_no = ?, updated_at = NOW()
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                chainId, chainNo != null ? String.valueOf(chainNo) : null, packageId);
    }

    /** §5.12：硬唯一从宽；并存未作废组包仅 warn。 */
    private List<String> collectDupPackageWarnings(UUID excludePackageId, List<Map<String, Object>> items) {
        List<String> warnings = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (Map<String, Object> it : items) {
            UUID planItemId = uuidOrNull(it.get("plan_item_id"));
            if (planItemId == null || !seen.add(planItemId)) continue;
            StringBuilder sql = new StringBuilder("""
                    SELECT DISTINCT p.package_no
                    FROM purchase_package_item i
                    JOIN purchase_package p ON p.id = i.package_id
                    WHERE i.plan_item_id = ?::uuid
                      AND COALESCE(i.is_deleted, 0) = 0
                      AND COALESCE(p.is_deleted, 0) = 0
                      AND COALESCE(p.void_status, 'normal') = 'normal'
                    """);
            List<Object> args = new ArrayList<>();
            args.add(planItemId);
            if (excludePackageId != null) {
                sql.append(" AND p.id <> ?::uuid ");
                args.add(excludePackageId);
            }
            sql.append(" ORDER BY p.package_no LIMIT 5");
            List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), args.toArray());
            if (!rows.isEmpty()) {
                String nos = rows.stream().map(r -> str(r.get("package_no"))).filter(Objects::nonNull)
                        .reduce((a, b) -> a + "、" + b).orElse("");
                warnings.add("申请明细已在未作废组包 " + nos + " 中（允许继续，请确认是否接续/重组）");
            }
        }
        return warnings;
    }

    private void advancePlansPackaged(List<Map<String, Object>> items) {
        Set<UUID> planIds = new LinkedHashSet<>();
        for (Map<String, Object> it : items) {
            UUID planId = uuidOrNull(it.get("plan_id"));
            if (planId != null) planIds.add(planId);
        }
        for (UUID planId : planIds) {
            jdbc.update("""
                    UPDATE purchase_plan SET purchase_phase = 'packaged', updated_at = NOW()
                    WHERE id = ?::uuid
                      AND COALESCE(is_deleted, 0) = 0
                      AND COALESCE(purchase_phase, 'none') IN ('none', 'bargaining', 'packaged')
                    """, planId);
        }
    }

    private void replaceItems(UUID packageId, String packageNo, List<Map<String, Object>> items, String client) {
        String ch = client != null && !client.isBlank() ? client : "web";
        // 本单内同 plan_item 合并数量后再校验，避免拆行绕过
        Map<UUID, BigDecimal> thisOccupy = new LinkedHashMap<>();
        Map<UUID, Map<String, Object>> planItemCache = new LinkedHashMap<>();
        List<Map<String, Object>> normalized = new ArrayList<>();
        for (Map<String, Object> raw : items) {
            UUID planItemId = uuidOrNull(raw.get("plan_item_id"));
            if (planItemId == null) throw new BizException(400, "明细缺少 plan_item_id");
            Map<String, Object> planItem = planItemCache.computeIfAbsent(planItemId, this::loadConfirmedPlanItem);
            BigDecimal sourceQty = PurchaseQtyOccupancy.bd(planItem.get("quantity"));
            BigDecimal qty = raw.get("quantity") != null
                    ? PurchaseQtyOccupancy.bd(raw.get("quantity"))
                    : sourceQty;
            qty = PurchaseQtyOccupancy.normalizeQty(qty);
            thisOccupy.merge(planItemId, qty, BigDecimal::add);
            Map<String, Object> line = new LinkedHashMap<>(raw);
            line.put("plan_item_id", planItemId);
            line.put("quantity", qty);
            line.put("_planItem", planItem);
            normalized.add(line);
        }
        for (Map.Entry<UUID, BigDecimal> e : thisOccupy.entrySet()) {
            Map<String, Object> planItem = planItemCache.get(e.getKey());
            BigDecimal sourceQty = PurchaseQtyOccupancy.bd(planItem.get("quantity"));
            BigDecimal other = occupiedQty(e.getKey(), packageId);
            String label = str(planItem.get("plan_code")) + "/" + str(planItem.get("device_name"));
            PurchaseQtyOccupancy.assertNoOverflow(sourceQty, e.getValue(), other, label);
        }

        for (Map<String, Object> old : listItems(packageId)) {
            SoftDeleteSupport.softDelete(jdbc, ITEM_TABLE, String.valueOf(old.get("id")), ch);
        }
        int sort = 0;
        for (Map<String, Object> raw : normalized) {
            UUID planItemId = uuidOrNull(raw.get("plan_item_id"));
            @SuppressWarnings("unchecked")
            Map<String, Object> planItem = (Map<String, Object>) raw.get("_planItem");
            BigDecimal qty = PurchaseQtyOccupancy.bd(raw.get("quantity"));
            UUID itemId = UUID.randomUUID();
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, ITEM_TABLE, audit);
            jdbc.update("""
                    INSERT INTO purchase_package_item (
                      id, package_id, package_no, sort_order,
                      plan_id, plan_code, plan_item_id, order_no,
                      device_name, specification, quantity, unit_price,
                      dept_id, dept_name, remark,
                      created_by, created_by_name, is_deleted
                    ) VALUES (
                      ?::uuid, ?::uuid, ?, ?,
                      ?::uuid, ?, ?::uuid, ?,
                      ?, ?, ?::numeric, ?::numeric,
                      ?::uuid, ?, ?,
                      ?::uuid, ?, 0
                    )
                    """,
                    itemId, packageId, packageNo, sort++,
                    planItem.get("plan_id"), planItem.get("plan_code"), planItemId, planItem.get("order_no"),
                    planItem.get("device_name"), planItem.get("specification"),
                    qty, planItem.get("unit_price"),
                    planItem.get("dept_id"), planItem.get("dept_name"), str(raw.get("remark")),
                    audit.get("created_by"), audit.get("created_by_name"));
            SoftDeleteSupport.applyChannels(jdbc, ITEM_TABLE, itemId, Map.of("client", ch), "create_channel");
        }
    }

    /**
     * 其它有效组包对某申请明细的已占用数量。
     * 软删头/明细、作废头 → 不计占用（删除/作废后立即释放）；挂起仍占用。
     */
    private BigDecimal occupiedQty(UUID planItemId, UUID excludePackageId) {
        if (planItemId == null) return BigDecimal.ZERO;
        StringBuilder sql = new StringBuilder("""
                SELECT COALESCE(SUM(i.quantity), 0)
                FROM purchase_package_item i
                JOIN purchase_package p ON p.id = i.package_id
                WHERE i.plan_item_id = ?::uuid
                  AND COALESCE(i.is_deleted, 0) = 0
                  AND COALESCE(p.is_deleted, 0) = 0
                  AND COALESCE(p.void_status, 'normal') = 'normal'
                """);
        List<Object> args = new ArrayList<>();
        args.add(planItemId);
        if (excludePackageId != null) {
            sql.append(" AND p.id <> ?::uuid ");
            args.add(excludePackageId);
        }
        BigDecimal sum = jdbc.queryForObject(sql.toString(), BigDecimal.class, args.toArray());
        return sum != null ? sum : BigDecimal.ZERO;
    }

    private Map<String, Object> loadConfirmedPlanItem(UUID planItemId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT i.id AS plan_item_id, i.plan_id, p.plan_code, i.order_no,
                       i.device_name, i.specification, i.quantity,
                       i.estimated_price AS unit_price,
                       COALESCE(i.use_dept_id, p.dept_id) AS dept_id,
                       p.dept_name AS dept_name,
                       p.apply_confirm_status
                FROM purchase_plan_item i
                JOIN purchase_plan p ON p.id = i.plan_id
                WHERE i.id = ?::uuid
                  AND COALESCE(i.is_deleted, 0) = 0
                  AND COALESCE(p.is_deleted, 0) = 0
                """, planItemId);
        if (rows.isEmpty()) throw new BizException(404, "申请明细不存在");
        Map<String, Object> row = rows.get(0);
        if (!"confirmed".equals(str(row.get("apply_confirm_status")))) {
            throw new BizException(400, "仅已确认申请明细可入组包");
        }
        return row;
    }

    private void touchStatus(UUID id, String col, String value, Map<String, Object> body) {
        UUID userId = currentUserUuid();
        String userName = userId != null ? SoftDeleteSupport.resolveUserDisplayName(jdbc, userId) : null;
        jdbc.update("UPDATE purchase_package SET " + col + " = ?, updated_at = NOW(), updated_by = ?::uuid, updated_by_name = ? WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                value, userId, userName, id);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(), "update_channel");
    }

    private List<Map<String, Object>> listItems(UUID packageId) {
        return jdbc.queryForList("""
                SELECT * FROM purchase_package_item
                WHERE package_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ITEM_TABLE, null) + """
                ORDER BY sort_order ASC, created_at ASC
                """, packageId);
    }

    private Map<String, Object> load(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM purchase_package WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "组包单不存在");
        return rows.get(0);
    }

    private void assertEditable(Map<String, Object> row) {
        assertNotVoidSuspended(row);
        if ("locked".equals(str(row.get("package_lock_status")))) {
            throw new BizException(400, "已锁定不可改");
        }
    }

    private void assertNotVoidSuspended(Map<String, Object> row) {
        if ("voided".equals(str(row.get("void_status")))) throw new BizException(400, "已作废");
        if ("suspended".equals(str(row.get("suspend_status")))) throw new BizException(400, "已挂起，请先恢复");
    }

    private String nextNo(String prefix) {
        String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String like = prefix + "-" + day + "%";
        Long n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_package WHERE package_no LIKE ?", Long.class, like);
        return prefix + "-" + day + String.format("%04d", (n == null ? 0 : n) + 1);
    }

    private UUID currentUserUuid() {
        String uid = TenantContext.getUserId();
        if (uid == null || uid.isBlank()) return null;
        try {
            return UUID.fromString(uid);
        } catch (Exception e) {
            return null;
        }
    }

    private String resolveDeptName(UUID deptId) {
        if (deptId == null) return null;
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT dept_name FROM department WHERE id = ?::uuid AND COALESCE(is_deleted,0)=0", deptId);
        return rows.isEmpty() ? null : str(rows.get(0).get("dept_name"));
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String firstNonBlank(String... vals) {
        if (vals == null) return null;
        for (String v : vals) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }

    private static UUID uuidOrNull(Object o) {
        if (o == null) return null;
        String s = String.valueOf(o).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        return UUID.fromString(s);
    }
}
