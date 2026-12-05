package com.meis.saas.purchase.support;

import com.meis.saas.common.doc.BizWordTemplateSupport;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** PUR-PARAM-01：设备参数单（内置标准行 + Word 套打）。 */
@Service
@RequiredArgsConstructor
public class PurchaseDeviceParamService {
    private static final String TABLE = "purchase_device_param";
    private static final String ITEM_TABLE = "purchase_device_param_item";

    /** 内置标准参数行：名称 + 是否核心。 */
    private static final List<Map.Entry<String, Boolean>> DEFAULT_PARAMS = List.of(
            Map.entry("基本功能 / 成像或工作模式", true),
            Map.entry("核心性能指标", true),
            Map.entry("配置清单", true),
            Map.entry("探头 / 配件", false),
            Map.entry("软件与接口", false),
            Map.entry("耗材要求", false),
            Map.entry("安装条件（场地 / 电源 / 环境）", false),
            Map.entry("操作人员要求", false),
            Map.entry("售后维保", false),
            Map.entry("验收标准", true),
            Map.entry("推荐品牌型号（不少于 3 家，非排他）", false),
            Map.entry("其他说明", false)
    );

    private final JdbcTemplate jdbc;

    public PageResult<Map<String, Object>> page(PageQuery query, String status, String planId) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "p"));
        List<Object> args = new ArrayList<>();
        FilterCsvSupport.appendStrIn(where, args, "p.status", status);
        if (planId != null && !planId.isBlank()) {
            where.append(" AND p.plan_id = ?::uuid ");
            args.add(planId.trim());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append("""
                     AND (p.param_no ILIKE ? OR p.plan_code ILIKE ? OR p.device_name ILIKE ?
                          OR p.specification ILIKE ? OR p.dept_name ILIKE ?)
                    """);
            for (int i = 0; i < 5; i++) args.add(kw);
        }
        DataScopeHelper.append(where, args, jdbc, "p.created_by", "p.dept_id");
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchase_device_param p" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT p.* FROM purchase_device_param p
                """ + where + " ORDER BY p.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        Map<String, Object> row = load(id);
        row.put("items", listItems(id));
        return row;
    }

    @Transactional
    public Map<String, Object> save(Map<String, Object> body) {
        boolean hasId = body.get("id") != null && !String.valueOf(body.get("id")).isBlank();
        UUID id = hasId ? UUID.fromString(String.valueOf(body.get("id"))) : UUID.randomUUID();
        if (hasId) {
            Map<String, Object> existing = load(id);
            assertDraft(existing);
        }
        UUID planId = uuidOrNull(body.get("plan_id"));
        if (planId == null) throw new BizException(400, "请关联采购申请");
        Map<String, Object> plan = loadConfirmedPlan(planId);
        String deviceName = str(body.get("device_name"));
        if (deviceName == null || deviceName.isBlank()) {
            deviceName = str(plan.get("device_name"));
        }
        if (deviceName == null || deviceName.isBlank()) throw new BizException(400, "请填写设备名称");
        String specification = firstNonBlank(str(body.get("specification")), str(plan.get("specification")),
                str(plan.get("model")));
        UUID deptId = uuidOrNull(body.get("dept_id"));
        if (deptId == null) deptId = uuidOrNull(plan.get("dept_id"));
        String deptName = firstNonBlank(str(body.get("dept_name")), resolveDeptName(deptId));
        String planCode = str(plan.get("plan_code"));
        UUID planItemId = uuidOrNull(body.get("plan_item_id"));
        String remark = str(body.get("remark"));
        String client = OpsClientChannel.of(body);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = body.get("items") instanceof List<?> list
                ? (List<Map<String, Object>>) list : null;

        if (hasId) {
            List<String> sets = new ArrayList<>();
            List<Object> args = new ArrayList<>();
            sets.add("plan_id = ?::uuid");
            args.add(planId);
            sets.add("plan_code = ?");
            args.add(planCode);
            sets.add("plan_item_id = ?::uuid");
            args.add(planItemId);
            sets.add("device_name = ?");
            args.add(deviceName.trim());
            sets.add("specification = ?");
            args.add(specification);
            sets.add("dept_id = ?::uuid");
            args.add(deptId);
            sets.add("dept_name = ?");
            args.add(deptName);
            sets.add("remark = ?");
            args.add(remark);
            SoftDeleteSupport.appendUpdateAuditSets(jdbc, TableColumnCache.columns(jdbc, TABLE), sets, args);
            args.add(id);
            jdbc.update("UPDATE purchase_device_param SET " + String.join(", ", sets)
                    + " WHERE id = ?::uuid"
                    + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), args.toArray());
            SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "update_channel");
            if (items != null) replaceItems(id, str(load(id).get("param_no")), items, client);
        } else {
            String paramNo = nextParamNo();
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, audit);
            jdbc.update("""
                    INSERT INTO purchase_device_param (
                      id, param_no, plan_id, plan_code, plan_item_id, device_name, specification,
                      dept_id, dept_name, status, remark,
                      created_by, created_by_name, is_deleted
                    ) VALUES (
                      ?::uuid, ?, ?::uuid, ?, ?::uuid, ?, ?,
                      ?::uuid, ?, 'draft', ?,
                      ?::uuid, ?, 0
                    )
                    """,
                    id, paramNo, planId, planCode, planItemId, deviceName.trim(), specification,
                    deptId, deptName, remark,
                    audit.get("created_by"), audit.get("created_by_name"));
            SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body, "create_channel");
            if (items == null || items.isEmpty()) {
                items = defaultItemBodies();
            }
            replaceItems(id, paramNo, items, client);
        }
        return get(id);
    }

    @Transactional
    public Map<String, Object> createFromPlan(UUID planId, Map<String, Object> body) {
        Map<String, Object> payload = body != null ? new LinkedHashMap<>(body) : new LinkedHashMap<>();
        payload.put("plan_id", planId.toString());
        payload.remove("id");
        if (!payload.containsKey("client")) payload.put("client", "web");
        return save(payload);
    }

    @Transactional
    public Map<String, Object> submit(UUID id, Map<String, Object> body) {
        Map<String, Object> row = load(id);
        assertDraft(row);
        List<Map<String, Object>> items = listItems(id);
        if (items.isEmpty()) throw new BizException(400, "请至少填写一行参数");
        boolean hasReq = items.stream().anyMatch(i -> {
            String r = str(i.get("requirement"));
            return r != null && !r.isBlank();
        });
        if (!hasReq) throw new BizException(400, "请至少填写一项参数要求");
        UUID userId = currentUserUuid();
        String userName = userId != null ? SoftDeleteSupport.resolveUserDisplayName(jdbc, userId) : null;
        jdbc.update("""
                UPDATE purchase_device_param SET
                  status = 'submitted', submitted_at = NOW(),
                  submitted_by = ?::uuid, submitted_by_name = ?,
                  updated_at = NOW(), updated_by = ?::uuid, updated_by_name = ?
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                userId, userName, userId, userName, id);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(),
                "submit_channel", "update_channel");
        return get(id);
    }

    @Transactional
    public Map<String, Object> revertDraft(UUID id, Map<String, Object> body) {
        Map<String, Object> row = load(id);
        if (!"submitted".equals(String.valueOf(row.get("status")))) {
            throw new BizException(400, "仅已提交单据可撤回为草稿");
        }
        UUID userId = currentUserUuid();
        String userName = userId != null ? SoftDeleteSupport.resolveUserDisplayName(jdbc, userId) : null;
        jdbc.update("""
                UPDATE purchase_device_param SET
                  status = 'draft', submitted_at = NULL, submitted_by = NULL, submitted_by_name = NULL,
                  updated_at = NOW(), updated_by = ?::uuid, updated_by_name = ?
                WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                userId, userName, id);
        SoftDeleteSupport.applyChannels(jdbc, TABLE, id, body != null ? body : Map.of(), "update_channel");
        return get(id);
    }

    @Transactional
    public void delete(UUID id, Map<String, Object> body) {
        Map<String, Object> row = load(id);
        assertDraft(row);
        String client = OpsClientChannel.of(body != null ? body : Map.of());
        var itemRows = jdbc.queryForList(
                "SELECT id FROM purchase_device_param_item WHERE param_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_device_param_item", null),
                id);
        for (Map<String, Object> item : itemRows) {
            if (item.get("id") == null) continue;
            SoftDeleteSupport.softDelete(jdbc, "purchase_device_param_item", String.valueOf(item.get("id")), client);
        }
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(), client);
    }

    public byte[] exportWord(UUID id) {
        Map<String, Object> row = get(id);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = row.get("items") instanceof List<?> list
                ? (List<Map<String, Object>>) list : List.of();
        List<Map.Entry<String, String>> fields = new ArrayList<>();
        fields.add(Map.entry("参数单号", Objects.toString(row.get("param_no"), "")));
        fields.add(Map.entry("计划编号", Objects.toString(row.get("plan_code"), "")));
        fields.add(Map.entry("设备名称", Objects.toString(row.get("device_name"), "")));
        fields.add(Map.entry("规格型号", Objects.toString(row.get("specification"), "")));
        fields.add(Map.entry("申请科室", Objects.toString(row.get("dept_name"), "")));
        fields.add(Map.entry("状态", statusLabel(row.get("status"))));
        fields.add(Map.entry("备注", Objects.toString(row.get("remark"), "")));
        StringBuilder itemText = new StringBuilder();
        int i = 1;
        for (Map<String, Object> item : items) {
            if (itemText.length() > 0) itemText.append("\n");
            boolean core = Boolean.TRUE.equals(item.get("is_core"))
                    || "true".equalsIgnoreCase(String.valueOf(item.get("is_core")));
            itemText.append(i++).append(". ")
                    .append(core ? "[核心] " : "")
                    .append(Objects.toString(item.get("param_name"), ""))
                    .append("：")
                    .append(Objects.toString(item.get("requirement"), ""));
        }
        fields.add(Map.entry("参数明细", itemText.toString()));
        return BizWordTemplateSupport.exportOrFallback(jdbc, "purchase_param", "设备技术参数表", fields);
    }

    private void replaceItems(UUID paramId, String paramNo, List<Map<String, Object>> items, String client) {
        String ch = client != null && !client.isBlank() ? client : "web";
        var oldItems = jdbc.queryForList(
                "SELECT id FROM purchase_device_param_item WHERE param_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, ITEM_TABLE, null),
                paramId);
        for (Map<String, Object> old : oldItems) {
            if (old.get("id") == null) continue;
            SoftDeleteSupport.softDelete(jdbc, ITEM_TABLE, String.valueOf(old.get("id")), ch);
        }
        int order = 1;
        for (Map<String, Object> item : items) {
            String name = str(item.get("param_name"));
            if (name == null || name.isBlank()) continue;
            UUID itemId = UUID.randomUUID();
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, ITEM_TABLE, audit);
            boolean core = Boolean.TRUE.equals(item.get("is_core"))
                    || "true".equalsIgnoreCase(String.valueOf(item.get("is_core")))
                    || "1".equals(String.valueOf(item.get("is_core")));
            jdbc.update("""
                    INSERT INTO purchase_device_param_item (
                      id, param_id, param_no, sort_order, param_name, requirement, is_core, remark,
                      created_by, created_by_name, is_deleted
                    ) VALUES (
                      ?::uuid, ?::uuid, ?, ?, ?, ?, ?, ?,
                      ?::uuid, ?, 0
                    )
                    """,
                    itemId, paramId, paramNo, order++, name.trim(),
                    str(item.get("requirement")), core, str(item.get("remark")),
                    audit.get("created_by"), audit.get("created_by_name"));
            SoftDeleteSupport.applyChannels(jdbc, ITEM_TABLE, itemId,
                    Map.of("client", client != null ? client : "web"), "create_channel");
        }
    }

    private List<Map<String, Object>> defaultItemBodies() {
        List<Map<String, Object>> list = new ArrayList<>();
        int i = 1;
        for (Map.Entry<String, Boolean> e : DEFAULT_PARAMS) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("param_name", e.getKey());
            m.put("is_core", e.getValue());
            m.put("requirement", "");
            m.put("sort_order", i++);
            list.add(m);
        }
        return list;
    }

    private List<Map<String, Object>> listItems(UUID paramId) {
        return jdbc.queryForList("""
                SELECT * FROM purchase_device_param_item
                WHERE param_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ITEM_TABLE, null)
                + " ORDER BY sort_order ASC, created_at ASC", paramId);
    }

    private Map<String, Object> load(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_device_param WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "设备参数单不存在");
        return rows.get(0);
    }

    private Map<String, Object> loadConfirmedPlan(UUID planId) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), planId);
        if (rows.isEmpty()) throw new BizException(404, "采购申请不存在");
        Map<String, Object> plan = rows.get(0);
        if (!"confirmed".equals(String.valueOf(plan.get("apply_confirm_status")))) {
            throw new BizException(400, "仅已确认的采购申请可建设备参数单");
        }
        return plan;
    }

    private void assertDraft(Map<String, Object> row) {
        if (!"draft".equals(String.valueOf(row.get("status")))) {
            throw new BizException(400, "已提交的参数单不可修改，请先撤回为草稿");
        }
    }

    private String nextParamNo() {
        String day = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        String prefix = "CS-" + day;
        Integer maxSeq = jdbc.queryForObject("""
                SELECT MAX(CAST(RIGHT(param_no, 4) AS INTEGER))
                FROM purchase_device_param
                WHERE param_no LIKE ? AND LENGTH(param_no) = ?
                """, Integer.class, prefix + "%", prefix.length() + 4);
        int next = (maxSeq == null ? 0 : maxSeq) + 1;
        if (next > 9999) throw new BizException(400, "当日参数单号已用尽");
        return prefix + String.format("%04d", next);
    }

    private String resolveDeptName(UUID deptId) {
        if (deptId == null) return null;
        var rows = jdbc.queryForList(
                "SELECT dept_name FROM department WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "department", null), deptId);
        return rows.isEmpty() ? null : str(rows.get(0).get("dept_name"));
    }

    private static String statusLabel(Object status) {
        if ("submitted".equals(String.valueOf(status))) return "已提交";
        if ("draft".equals(String.valueOf(status))) return "草稿";
        return Objects.toString(status, "");
    }

    private static UUID currentUserUuid() {
        String uid = TenantContext.getUserId();
        if (uid == null || uid.isBlank()) return null;
        try {
            return UUID.fromString(uid);
        } catch (Exception e) {
            return null;
        }
    }

    private static UUID uuidOrNull(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        return UUID.fromString(s);
    }

    private static String str(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equalsIgnoreCase(s) ? null : s;
    }

    private static String firstNonBlank(String... vals) {
        if (vals == null) return null;
        for (String v : vals) {
            if (v != null && !v.isBlank()) return v;
        }
        return null;
    }
}
