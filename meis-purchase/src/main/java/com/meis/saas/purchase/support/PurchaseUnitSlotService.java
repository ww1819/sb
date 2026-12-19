package com.meis.saas.purchase.support;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

/** PUR-TRACE-SLOT-01：采购台份生成、绑定、数量调整与折返。 */
@Service
@RequiredArgsConstructor
public class PurchaseUnitSlotService {
    private static final String TABLE = "purchase_unit_slot";

    private final JdbcTemplate jdbc;
    private final PurchaseBizChainService bizChainService;
    private final EntityChangeLogService changeLog;

    public PageResult<Map<String, Object>> page(PageQuery query) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "s"));
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            where.append("""
                     AND (s.slot_no ILIKE ? OR s.chain_no ILIKE ? OR s.plan_code ILIKE ?
                          OR s.device_code ILIKE ? OR s.device_name ILIKE ? OR s.serial_number ILIKE ?
                          OR s.pre_no ILIKE ? OR s.intended_name ILIKE ?)
                    """);
            String kw = "%" + query.getKeyword().trim() + "%";
            for (int i = 0; i < 8; i++) args.add(kw);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM purchase_unit_slot s" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList(
                "SELECT s.* FROM purchase_unit_slot s" + where
                        + " ORDER BY s.chain_no, s.unit_seq LIMIT ? OFFSET ?",
                pageArgs.toArray());
        rows.forEach(this::enrich);
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_unit_slot WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                id);
        if (rows.isEmpty()) throw new BizException(404, "台份不存在");
        Map<String, Object> row = new LinkedHashMap<>(rows.get(0));
        enrich(row);
        return row;
    }

    public List<Map<String, Object>> listByPlan(UUID planId) {
        var rows = jdbc.queryForList("""
                SELECT * FROM purchase_unit_slot
                WHERE plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                ORDER BY chain_no, unit_seq
                """, planId);
        rows.forEach(this::enrich);
        return rows;
    }

    public List<Map<String, Object>> listByChain(UUID chainId) {
        var rows = jdbc.queryForList("""
                SELECT * FROM purchase_unit_slot
                WHERE chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                ORDER BY unit_seq
                """, chainId);
        rows.forEach(this::enrich);
        return rows;
    }

    public Map<String, Object> resolve(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            throw new BizException(400, "请输入台份编号、序列号或资产编码");
        }
        String kw = keyword.trim();
        var rows = jdbc.queryForList("""
                SELECT * FROM purchase_unit_slot
                WHERE slot_no = ? OR serial_number = ? OR device_code = ? OR pre_no = ? OR chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                ORDER BY CASE WHEN status = 'superseded' THEN 1 ELSE 0 END, unit_seq
                LIMIT 20
                """, kw, kw, kw, kw, kw);
        if (rows.isEmpty()) {
            rows = jdbc.queryForList("""
                    SELECT * FROM purchase_unit_slot
                    WHERE slot_no ILIKE ? OR serial_number ILIKE ? OR device_code ILIKE ?
                       OR pre_no ILIKE ? OR chain_no ILIKE ? OR device_name ILIKE ?
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                    ORDER BY chain_no, unit_seq LIMIT 20
                    """, "%" + kw + "%", "%" + kw + "%", "%" + kw + "%",
                    "%" + kw + "%", "%" + kw + "%", "%" + kw + "%");
        }
        if (rows.isEmpty()) throw new BizException(404, "未找到对应台份");
        rows.forEach(this::enrich);
        Map<String, Object> hit = rows.get(0);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("slot", hit);
        out.put("chain_id", hit.get("chain_id"));
        out.put("chain_no", hit.get("chain_no"));
        out.put("matches", rows);
        out.put("need_choose", com.meis.saas.common.asset.SerialNumberSupport.needChoose(kw, rows));
        return out;
    }

    /** 补录首次确认：只确保过程编号与链行，不拆台。 */
    @Transactional
    public Map<String, Object> ensureChainOnBackfillConfirm(UUID planId, String client) {
        return bizChainService.ensureFromPlan(planId, client);
    }

    /** 申请确认：确保链并按申请数量生成台份。 */
    @Transactional
    public List<Map<String, Object>> generateOnApplyConfirm(UUID planId, String client) {
        Map<String, Object> plan = loadPlan(planId);
        Map<String, Object> chain = bizChainService.ensureFromPlan(planId, client);
        if (hasActiveSlots(uuid(chain.get("id")))) {
            return listByChain(uuid(chain.get("id")));
        }
        insertFromNeeds(plan, chain, needsFromPlan(plan), client, List.of(), List.of());
        return listByChain(uuid(chain.get("id")));
    }

    /** 补录生效：声明台数后拆台，可同时勾选设备。 */
    @Transactional
    public List<Map<String, Object>> generateOnBackfillEffective(UUID planId, Map<String, Object> body) {
        Map<String, Object> plan = loadPlan(planId);
        assertNoDraftBackfill(planId);
        assertHasConfirmedBackfill(planId);
        String client = OpsClientChannel.of(body);
        Map<String, Object> chain = bizChainService.ensureFromPlan(planId, client);
        UUID chainId = uuid(chain.get("id"));
        if (hasActiveSlots(chainId)) {
            return listByChain(chainId);
        }
        List<UUID> deviceIds = PurchaseUnitSlotRules.parseIds(body == null ? null : body.get("device_ids"));
        List<UUID> preIds = PurchaseUnitSlotRules.parseIds(body == null ? null : body.get("pre_device_ids"));
        int declared = PurchaseUnitSlotRules.resolveDeclaredCount(
                body == null ? null : body.get("quantity"), deviceIds, preIds);
        List<Need> needs = expandDeclared(plan, declared);
        insertFromNeeds(plan, chain, needs, client, deviceIds, preIds);
        return listByChain(chainId);
    }

    @Transactional
    public List<Map<String, Object>> adjustQuantity(UUID planId, Map<String, Object> body) {
        Map<String, Object> plan = loadPlan(planId);
        if (!"confirmed".equals(str(plan.get("apply_confirm_status")))
                && !hasConfirmedBackfill(planId)) {
            throw new BizException(400, "请先确认申请或完成补录生效后再调整台数");
        }
        String client = OpsClientChannel.of(body);
        Map<String, Object> chain = currentChain(plan);
        UUID chainId = uuid(chain.get("id"));
        if (!hasActiveSlots(chainId)) {
            throw new BizException(400, "尚未生成台份，请先确认申请或确认补录生效");
        }
        int target = PurchaseUnitSlotRules.requirePositiveInt(body == null ? null : body.get("quantity"), "意向台数");
        syncActiveCount(plan, chain, target, client);
        stampPlanQuantity(planId, target);
        return listByChain(chainId);
    }

    /** 申请作废：未绑定台份标已取消；已绑定须先解除。 */
    @Transactional
    public void cancelOnPlanVoid(UUID planId, String client) {
        var slots = listByPlan(planId).stream()
                .filter(s -> "unbound".equals(str(s.get("status"))) || "bound".equals(str(s.get("status"))))
                .toList();
        if (slots.stream().anyMatch(s -> "bound".equals(str(s.get("status"))))) {
            throw new BizException(400, "申请已绑定台份，请先解除绑定后再作废");
        }
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        for (Map<String, Object> slot : slots) {
            UUID slotId = uuid(slot.get("id"));
            Map<String, Object> before = new LinkedHashMap<>(slot);
            jdbc.update("""
                    UPDATE purchase_unit_slot SET
                      status = 'cancelled', updated_at = NOW(), updated_by = ?::uuid, updated_by_name = ?,
                      update_channel = COALESCE(?, update_channel)
                    WHERE id = ?::uuid
                    """, userId, userName, client, slotId);
            changeLog.recordUpdate(TABLE, slotId, before, get(slotId), client);
        }
    }

    @Transactional
    public Map<String, Object> bind(UUID slotId, Map<String, Object> body) {
        Map<String, Object> slot = get(slotId);
        assertMutable(slot);
        if ("bound".equals(str(slot.get("status")))) {
            throw new BizException(400, "该台份已绑定，请先解除后再改绑");
        }
        UUID deviceId = uuid(body == null ? null : body.get("device_id"));
        UUID preId = uuid(body == null ? null : body.get("pre_device_id"));
        if (deviceId == null && preId == null) {
            throw new BizException(400, "请选择预台账或正式台账");
        }
        String client = OpsClientChannel.of(body);
        applyBind(slot, deviceId, preId, client);
        return get(slotId);
    }

    @Transactional
    public Map<String, Object> unbind(UUID slotId, Map<String, Object> body) {
        Map<String, Object> slot = get(slotId);
        assertMutable(slot);
        if (!"bound".equals(str(slot.get("status")))) {
            throw new BizException(400, "该台份尚未绑定");
        }
        Map<String, Object> before = new LinkedHashMap<>(slot);
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        jdbc.update("""
                UPDATE purchase_unit_slot SET
                  status = 'unbound', pre_device_id = NULL, pre_no = NULL,
                  device_id = NULL, device_code = NULL, device_name = NULL, serial_number = NULL,
                  updated_at = NOW(), updated_by = ?::uuid, updated_by_name = ?,
                  update_channel = COALESCE(?, update_channel)
                WHERE id = ?::uuid
                """, userId, userName, OpsClientChannel.of(body), slotId);
        changeLog.recordUpdate(TABLE, slotId, before, get(slotId), OpsClientChannel.of(body));
        return get(slotId);
    }

    /** 重新组包后：旧台份标已折返，新链复制台数。 */
    @Transactional
    public void onRepack(UUID originChainId, UUID newChainId, String newChainNo, String client) {
        var originSlots = listByChain(originChainId).stream()
                .filter(s -> !"superseded".equals(str(s.get("status"))) && !"cancelled".equals(str(s.get("status"))))
                .toList();
        if (originSlots.isEmpty() || hasActiveSlots(newChainId)) return;
        Map<String, Object> newChain = bizChainService.get(newChainId);
        UUID planId = uuid(newChain.get("plan_id"));
        Map<String, Object> plan = planId != null ? loadPlan(planId) : Map.of();
        int seq = 1;
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        for (Map<String, Object> old : originSlots) {
            UUID newId = insertSlot(newChainId, newChainNo, planId, str(plan.get("plan_code")),
                    uuid(old.get("plan_item_id")), seq, str(old.get("intended_name")),
                    uuid(old.get("id")), client);
            Map<String, Object> before = new LinkedHashMap<>(old);
            jdbc.update("""
                    UPDATE purchase_unit_slot SET
                      status = 'superseded', superseded_by_slot_id = ?::uuid, updated_at = NOW(),
                      updated_by = ?::uuid, updated_by_name = ?, update_channel = COALESCE(?, update_channel)
                    WHERE id = ?::uuid
                    """, newId, userId, userName, client, old.get("id"));
            changeLog.recordUpdate(TABLE, old.get("id"), before, get(uuid(old.get("id"))), client);
            seq++;
        }
    }

    @Transactional
    public void autoBindConverted(UUID preDeviceId, UUID deviceId, String chainNo, String client) {
        if (preDeviceId == null) return;
        var existing = jdbc.queryForList("""
                SELECT id FROM purchase_unit_slot
                WHERE pre_device_id = ?::uuid AND status = 'bound'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + " LIMIT 1", preDeviceId);
        if (!existing.isEmpty()) {
            if (deviceId != null) {
                bindDeviceOntoSlot(uuid(existing.get(0).get("id")), deviceId, client);
            }
            return;
        }
        if (chainNo == null || chainNo.isBlank()) return;
        var unbound = jdbc.queryForList("""
                SELECT * FROM purchase_unit_slot
                WHERE chain_no = ? AND status = 'unbound'
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + """
                ORDER BY unit_seq LIMIT 1
                """, chainNo);
        if (unbound.isEmpty()) return;
        applyBind(unbound.get(0), deviceId, preDeviceId, client);
    }

    @Transactional
    public void syncFromContract(UUID contractId, String client) {
        var contracts = jdbc.queryForList("""
                SELECT id, business_chain_no FROM purchase_contract WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null), contractId);
        if (contracts.isEmpty()) return;
        String chainNo = str(contracts.get(0).get("business_chain_no"));
        if (chainNo == null) return;
        var chains = jdbc.queryForList("""
                SELECT plan_id FROM purchase_biz_chain WHERE chain_no = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_biz_chain", null) + " LIMIT 1",
                chainNo);
        UUID planId = chains.isEmpty() ? null : uuid(chains.get(0).get("plan_id"));
        if (planId == null) return;
        Integer qty = jdbc.queryForObject("""
                SELECT COALESCE(SUM(ROUND(COALESCE(quantity, 0))), 0)::int
                FROM purchase_contract_item
                WHERE contract_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract_item", null),
                Integer.class, contractId);
        if (qty == null || qty < 1) return;
        Map<String, Object> plan = loadPlan(planId);
        Map<String, Object> chain = currentChain(plan);
        if (!hasActiveSlots(uuid(chain.get("id")))) return;
        syncActiveCount(plan, chain, qty, client);
    }

    public boolean planHasSlots(UUID planId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_unit_slot
                WHERE plan_id = ?::uuid AND status IN ('unbound','bound')
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), Integer.class, planId);
        return n != null && n > 0;
    }

    private void syncActiveCount(Map<String, Object> plan, Map<String, Object> chain, int target, String client) {
        UUID chainId = uuid(chain.get("id"));
        List<Map<String, Object>> active = listByChain(chainId).stream()
                .filter(s -> "unbound".equals(str(s.get("status"))) || "bound".equals(str(s.get("status"))))
                .toList();
        int bound = (int) active.stream().filter(s -> "bound".equals(str(s.get("status")))).count();
        PurchaseUnitSlotRules.assertDecreaseAllowed(active.size(), bound, target);
        if (target > active.size()) {
            int nextSeq = nextSeq(chainId);
            UUID planId = uuid(plan.get("id"));
            for (int i = active.size(); i < target; i++) {
                insertSlot(chainId, str(chain.get("chain_no")), planId, str(plan.get("plan_code")),
                        null, nextSeq++, str(plan.get("device_name")), null, client);
            }
            return;
        }
        if (target < active.size()) {
            List<Map<String, Object>> unbound = active.stream()
                    .filter(s -> "unbound".equals(str(s.get("status"))))
                    .sorted(Comparator.comparingInt(s -> -intVal(s.get("unit_seq"))))
                    .toList();
            int remove = active.size() - target;
            for (int i = 0; i < remove; i++) {
                Map<String, Object> slot = unbound.get(i);
                changeLog.recordDelete(TABLE, slot.get("id"), slot, client);
                SoftDeleteSupport.softDelete(jdbc, TABLE, String.valueOf(slot.get("id")), client);
            }
        }
    }

    private void stampPlanQuantity(UUID planId, int target) {
        if (planId == null) return;
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        jdbc.update("""
                UPDATE purchase_plan SET quantity = ?, updated_at = NOW(),
                  updated_by = ?::uuid, updated_by_name = ?
                WHERE id = ?::uuid
                """, target, userId, userName, planId);
    }

    private void insertFromNeeds(Map<String, Object> plan, Map<String, Object> chain, List<Need> needs,
                                 String client, List<UUID> deviceIds, List<UUID> preIds) {
        UUID chainId = uuid(chain.get("id"));
        String chainNo = str(chain.get("chain_no"));
        UUID planId = uuid(plan.get("id"));
        String planCode = str(plan.get("plan_code"));
        int seq = 1;
        List<UUID> created = new ArrayList<>();
        for (Need need : needs) {
            for (int i = 0; i < need.qty; i++) {
                created.add(insertSlot(chainId, chainNo, planId, planCode, need.itemId, seq++, need.name, null, client));
            }
        }
        int bindIdx = 0;
        for (UUID preId : preIds) {
            if (bindIdx >= created.size()) break;
            applyBind(get(created.get(bindIdx++)), null, preId, client);
        }
        for (UUID deviceId : deviceIds) {
            if (bindIdx >= created.size()) break;
            applyBind(get(created.get(bindIdx++)), deviceId, null, client);
        }
    }

    private UUID insertSlot(UUID chainId, String chainNo, UUID planId, String planCode, UUID planItemId,
                            int seq, String intendedName, UUID originSlotId, String client) {
        UUID id = UUID.randomUUID();
        Map<String, Object> audit = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, audit);
        String slotNo = PurchaseUnitSlotRules.slotNo(chainNo, seq);
        jdbc.update("""
                INSERT INTO purchase_unit_slot (
                  id, slot_no, chain_id, chain_no, plan_id, plan_code, plan_item_id, unit_seq,
                  intended_name, status, origin_slot_id,
                  created_by, created_by_name, is_deleted, create_channel
                ) VALUES (
                  ?::uuid, ?, ?::uuid, ?, ?::uuid, ?, ?::uuid, ?,
                  ?, 'unbound', ?::uuid,
                  ?::uuid, ?, 0, ?
                )
                """,
                id, slotNo, chainId, chainNo, planId, planCode, planItemId, seq,
                intendedName, originSlotId,
                audit.get("created_by"), audit.get("created_by_name"),
                client == null ? "web" : client);
        changeLog.recordCreate(TABLE, id, get(id), client);
        return id;
    }

    private void applyBind(Map<String, Object> slot, UUID deviceId, UUID preId, String client) {
        UUID slotId = uuid(slot.get("id"));
        Map<String, Object> before = new LinkedHashMap<>(slot);
        String preNo = null;
        String serial = str(slot.get("serial_number"));
        if (preId != null) {
            assertPreFree(preId, slotId);
            var pres = jdbc.queryForList("""
                    SELECT id, pre_no, device_id, serial_number, device_name FROM purchase_pre_device
                    WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_pre_device", null), preId);
            if (pres.isEmpty()) throw new BizException(404, "预台账不存在");
            preNo = str(pres.get(0).get("pre_no"));
            if (deviceId == null) deviceId = uuid(pres.get(0).get("device_id"));
            if (serial == null) serial = str(pres.get(0).get("serial_number"));
        }
        String deviceCode = null;
        String deviceName = null;
        if (deviceId != null) {
            assertDeviceFree(deviceId, slotId);
            var devs = jdbc.queryForList("""
                    SELECT id, device_code, device_name, serial_number FROM medical_device
                    WHERE id = ?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), deviceId);
            if (devs.isEmpty()) throw new BizException(404, "台账不存在");
            deviceCode = str(devs.get(0).get("device_code"));
            deviceName = str(devs.get(0).get("device_name"));
            if (serial == null) serial = str(devs.get(0).get("serial_number"));
        }
        String status = (deviceId != null || preId != null) ? "bound" : "unbound";
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        jdbc.update("""
                UPDATE purchase_unit_slot SET
                  status = ?, pre_device_id = ?::uuid, pre_no = ?,
                  device_id = ?::uuid, device_code = ?, device_name = ?, serial_number = ?,
                  updated_at = NOW(), updated_by = ?::uuid, updated_by_name = ?,
                  update_channel = COALESCE(?, update_channel)
                WHERE id = ?::uuid
                """,
                status, preId, preNo, deviceId, deviceCode, deviceName, serial,
                userId, userName, client, slotId);
        changeLog.recordUpdate(TABLE, slotId, before, get(slotId), client);
    }

    private void bindDeviceOntoSlot(UUID slotId, UUID deviceId, String client) {
        Map<String, Object> slot = get(slotId);
        applyBind(slot, deviceId, uuid(slot.get("pre_device_id")), client);
    }

    private void assertDeviceFree(UUID deviceId, UUID slotId) {
        var rows = jdbc.queryForList("""
                SELECT slot_no FROM purchase_unit_slot
                WHERE device_id = ?::uuid AND status = 'bound' AND id <> ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + " LIMIT 1",
                deviceId, slotId);
        if (!rows.isEmpty()) {
            throw new BizException(400, "该台账已绑定台份 " + rows.get(0).get("slot_no"));
        }
    }

    private void assertPreFree(UUID preId, UUID slotId) {
        var rows = jdbc.queryForList("""
                SELECT slot_no FROM purchase_unit_slot
                WHERE pre_device_id = ?::uuid AND status = 'bound' AND id <> ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null) + " LIMIT 1",
                preId, slotId);
        if (!rows.isEmpty()) {
            throw new BizException(400, "该预台账已绑定台份 " + rows.get(0).get("slot_no"));
        }
    }

    private List<Need> needsFromPlan(Map<String, Object> plan) {
        UUID planId = uuid(plan.get("id"));
        var items = jdbc.queryForList("""
                SELECT id, device_name, quantity FROM purchase_plan_item
                WHERE plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null) + """
                ORDER BY created_at NULLS LAST, id
                """, planId);
        List<Need> needs = new ArrayList<>();
        if (items.isEmpty()) {
            needs.add(new Need(null, PurchaseUnitSlotRules.requirePositiveInt(
                    plan.get("quantity") == null ? 1 : plan.get("quantity"), "申请数量"),
                    str(plan.get("device_name"))));
            return needs;
        }
        for (Map<String, Object> item : items) {
            int qty = PurchaseUnitSlotRules.requirePositiveInt(
                    item.get("quantity") == null ? 1 : item.get("quantity"), "明细数量");
            needs.add(new Need(uuid(item.get("id")), qty, str(item.get("device_name"))));
        }
        int total = needs.stream().mapToInt(n -> n.qty).sum();
        if (total > PurchaseUnitSlotRules.MAX_UNITS) {
            throw new BizException(400, "申请台数不能超过 " + PurchaseUnitSlotRules.MAX_UNITS);
        }
        return needs;
    }

    private List<Need> expandDeclared(Map<String, Object> plan, int declared) {
        List<Need> fromPlan = needsFromPlanAllowEmpty(plan);
        int planTotal = fromPlan.stream().mapToInt(n -> n.qty).sum();
        if (planTotal == declared && !fromPlan.isEmpty()) return fromPlan;
        return List.of(new Need(null, declared, str(plan.get("device_name"))));
    }

    private List<Need> needsFromPlanAllowEmpty(Map<String, Object> plan) {
        try {
            return needsFromPlan(plan);
        } catch (BizException e) {
            return List.of();
        }
    }

    private boolean hasActiveSlots(UUID chainId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM purchase_unit_slot
                WHERE chain_id = ?::uuid AND status IN ('unbound','bound')
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), Integer.class, chainId);
        return n != null && n > 0;
    }

    private int nextSeq(UUID chainId) {
        Integer max = jdbc.queryForObject("""
                SELECT COALESCE(MAX(unit_seq), 0) FROM purchase_unit_slot
                WHERE chain_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), Integer.class, chainId);
        return (max == null ? 0 : max) + 1;
    }

    private Map<String, Object> currentChain(Map<String, Object> plan) {
        String chainNo = str(plan.get("business_chain_no"));
        if (chainNo != null) {
            var rows = jdbc.queryForList("""
                    SELECT * FROM purchase_biz_chain WHERE chain_no = ?
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_biz_chain", null) + " LIMIT 1",
                    chainNo);
            if (!rows.isEmpty()) return rows.get(0);
        }
        return bizChainService.ensureFromPlan(uuid(plan.get("id")), "web");
    }

    private Map<String, Object> loadPlan(UUID planId) {
        var rows = jdbc.queryForList("""
                SELECT * FROM purchase_plan WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), planId);
        if (rows.isEmpty()) throw new BizException(404, "申请单不存在");
        if ("voided".equals(str(rows.get(0).get("void_status")))) {
            throw new BizException(400, "已作废申请不可维护台份");
        }
        return rows.get(0);
    }

    private void assertNoDraftBackfill(UUID planId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM sys_doc_change_log
                WHERE module = 'purchase' AND doc_type = 'purchase_plan' AND doc_id = ?::uuid
                  AND COALESCE(entry_mode, '') = 'backfill'
                  AND COALESCE(confirm_status, '') = 'draft'
                """, Integer.class, planId);
        if (n != null && n > 0) {
            throw new BizException(400, "请先确认全部补录节点，再确认补录生效");
        }
    }

    private void assertHasConfirmedBackfill(UUID planId) {
        if (!hasConfirmedBackfill(planId)) {
            throw new BizException(400, "请先确认至少一条补录节点");
        }
    }

    private boolean hasConfirmedBackfill(UUID planId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*)::int FROM sys_doc_change_log
                WHERE module = 'purchase' AND doc_type = 'purchase_plan' AND doc_id = ?::uuid
                  AND COALESCE(entry_mode, '') = 'backfill'
                  AND COALESCE(confirm_status, '') = 'confirmed'
                """, Integer.class, planId);
        return n != null && n > 0;
    }

    private void assertMutable(Map<String, Object> slot) {
        String st = str(slot.get("status"));
        if ("superseded".equals(st) || "cancelled".equals(st)) {
            throw new BizException(400, "已折返或已取消的台份不可改绑");
        }
    }

    private void enrich(Map<String, Object> row) {
        row.put("status_label", PurchaseUnitSlotRules.statusLabel(str(row.get("status"))));
        String code = str(row.get("device_code"));
        String name = str(row.get("device_name"));
        if (code != null || name != null) {
            row.put("device_label", ((code == null ? "" : code) + " " + (name == null ? "" : name)).trim());
        } else {
            row.put("device_label", "");
        }
    }

    private static UUID uuid(Object v) {
        if (v == null) return null;
        try {
            return UUID.fromString(v.toString().trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static String str(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }

    private static int intVal(Object v) {
        if (v instanceof Number n) return n.intValue();
        if (v == null) return 0;
        try {
            return new BigDecimal(v.toString()).intValue();
        } catch (Exception e) {
            return 0;
        }
    }

    private record Need(UUID itemId, int qty, String name) {}
}
