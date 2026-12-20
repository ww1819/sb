package com.meis.saas.maintain.controller;

import com.meis.saas.common.audit.DocChangeLogService;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.biz.CycleDaysSupport;
import com.meis.saas.common.code.DailyBizNoSupport;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsPlanIncludeSupport;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import com.meis.saas.common.tenant.TenantContext;
import com.meis.saas.maintain.maintain.MaintenanceExecutionGenerator;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/maintain/plan")
@RequiredArgsConstructor
public class MaintenancePlanController {
    private final JdbcTemplate jdbc;
    private final MaintenanceExecutionGenerator executionGenerator;
    private final DocChangeLogService docLog;

    /** MT-UI-02：计划单号/名称/科室/模板/到期日/状态筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String plan_no,
            @RequestParam(required = false) String plan_name,
            @RequestParam(required = false) String dept_id,
            @RequestParam(required = false) String template_id,
            @RequestParam(required = false) String approval_status,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String next_due_dateFrom,
            @RequestParam(required = false) String next_due_dateTo) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_plan", "p"));
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (p.plan_no ILIKE ? OR p.plan_name ILIKE ? OR COALESCE(p.template_name,'') ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        if (plan_no != null && !plan_no.isBlank()) {
            where.append(" AND p.plan_no ILIKE ? ");
            args.add("%" + plan_no.trim() + "%");
        }
        if (plan_name != null && !plan_name.isBlank()) {
            where.append(" AND p.plan_name ILIKE ? ");
            args.add("%" + plan_name.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "p.dept_id", dept_id);
        FilterCsvSupport.appendUuidIn(where, args, "p.template_id", template_id);
        FilterCsvSupport.appendStrIn(where, args, "p.approval_status", approval_status);
        FilterCsvSupport.appendStrIn(where, args, "p.status", status);
        if (next_due_dateFrom != null && !next_due_dateFrom.isBlank()) {
            where.append(" AND p.next_due_date >= ?::date ");
            args.add(next_due_dateFrom.trim());
        }
        if (next_due_dateTo != null && !next_due_dateTo.isBlank()) {
            where.append(" AND p.next_due_date <= ?::date ");
            args.add(next_due_dateTo.trim());
        }
        DataScopeHelper.append(where, args, jdbc, "p.created_by", "p.dept_id");
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM maintenance_plan p" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList(
                "SELECT p.* FROM maintenance_plan p" + where
                        + " ORDER BY p.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        com.meis.saas.common.persistence.ListAuditSupport.enrichAll(rows);
        return Result.ok(PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize()));
    }

    @PostMapping("/include-request")
    @Transactional
    @OperationLog(module = "maintain", description = "申请纳入保养计划")
    public Result<Map<String, Object>> createIncludeRequest(@RequestBody Map<String, Object> body) {
        return Result.ok(OpsPlanIncludeSupport.create(jdbc, "maintain", body));
    }

    @PostMapping("/include-request/batch")
    @Transactional
    @OperationLog(module = "maintain", description = "批量申请纳入保养计划")
    public Result<Map<String, Object>> createIncludeRequestBatch(@RequestBody Map<String, Object> body) {
        return Result.ok(OpsPlanIncludeSupport.createBatch(jdbc, "maintain", body));
    }

    @GetMapping("/include-request/approved-plans")
    public Result<List<Map<String, Object>>> approvedPlansForInclude(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String device_ids,
            @RequestParam(required = false) String dept_id,
            @RequestParam(required = false) String template_id,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String next_due_from,
            @RequestParam(required = false) String next_due_to) {
        List<UUID> deviceIds = OpsPlanIncludeSupport.parseUuidCsv(device_ids);
        return Result.ok(OpsPlanIncludeSupport.listEligiblePlans(
                jdbc, "maintain", deviceIds, keyword, dept_id, template_id, status, next_due_from, next_due_to));
    }

    @GetMapping("/{id}/include-requests")
    public Result<List<Map<String, Object>>> listIncludeRequests(@PathVariable UUID id) {
        return Result.ok(OpsPlanIncludeSupport.listByPlan(jdbc, "maintain", id));
    }

    @PostMapping("/include-request/{requestId}/approve")
    @Transactional
    @OperationLog(module = "maintain", description = "确认纳入保养计划")
    public Result<Map<String, Object>> approveInclude(
            @PathVariable UUID requestId, @RequestBody(required = false) Map<String, Object> body) {
        return Result.ok(OpsPlanIncludeSupport.approve(jdbc, requestId, body != null ? body : Map.of()));
    }

    @PostMapping("/include-request/{requestId}/reject")
    @Transactional
    @OperationLog(module = "maintain", description = "驳回纳入保养计划")
    public Result<Map<String, Object>> rejectInclude(
            @PathVariable UUID requestId, @RequestBody Map<String, Object> body) {
        return Result.ok(OpsPlanIncludeSupport.reject(jdbc, requestId, body));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        var rows = jdbc.queryForList("""
                SELECT p.*, t.template_name AS join_template_name, l.level_name AS maintenance_level_name
                FROM maintenance_plan p
                LEFT JOIN maintenance_template t ON t.id = p.template_id
                LEFT JOIN maintenance_level l ON l.id = p.maintenance_level_id
                WHERE p.id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_plan", "p"), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        Map<String, Object> result = new LinkedHashMap<>(rows.get(0));
        if (result.get("plan_no") == null && result.get("plan_code") != null) {
            result.put("plan_no", result.get("plan_code"));
        }
        if (result.get("template_name") == null) {
            result.put("template_name", result.get("join_template_name"));
        }
        result.put("items", jdbc.queryForList("""
                SELECT i.*,
                       COALESCE(i.dept_name, dept.dept_name) AS dept_name,
                """ + com.meis.saas.common.asset.DeviceLedgerSelectSupport.SELECT_FIELDS + """
                FROM maintenance_plan_item i
                """ + com.meis.saas.common.asset.DeviceLedgerSelectSupport.joins("i.device_id") + """
                WHERE i.plan_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_plan_item", "i")
                + " ORDER BY i.device_code NULLS LAST, i.created_at", id));
        return Result.ok(result);
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "maintain", description = "保存保养计划")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        UUID id = body.get("id") != null ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        boolean exists = !jdbc.queryForList(
                "SELECT 1 FROM maintenance_plan WHERE id = ?::uuid "
                        + SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_plan", null), id).isEmpty();
        CycleDaysSupport.applyToBody(body);

        // OPS.14：计划单号系统生成；更新时保留原号，忽略客户端传入
        String planNo;
        String currentApproval = null;
        if (exists) {
            var old = jdbc.queryForList(
                    "SELECT plan_no, plan_code, approval_status FROM maintenance_plan WHERE id = ?::uuid", id);
            planNo = old.isEmpty() ? null : firstNonBlank(old.get(0).get("plan_no"), old.get(0).get("plan_code"));
            currentApproval = old.isEmpty() ? null : Objects.toString(old.get(0).get("approval_status"), null);
            if (planNo == null || planNo.isBlank()) {
                planNo = DailyBizNoSupport.next(jdbc, "maintenance_plan", "plan_no", "MP-");
            }
        } else {
            planNo = DailyBizNoSupport.next(jdbc, "maintenance_plan", "plan_no", "MP-");
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemsEarly = body.get("items") instanceof List<?> list
                ? (List<Map<String, Object>>) list : List.of();
        // OPS.16.6：已审核仅允许改明细，禁止改头表
        if (exists && "approved".equals(currentApproval)) {
            upsertItems(id, planNo, itemsEarly, clientOf(body));
            refreshPlanDueCache(id);
            docLog.event("maintain", "plan", id, planNo, "update_items", clientOf(body), null);
            return get(id);
        }
        String templateName = body.get("template_name") != null ? body.get("template_name").toString() : null;
        if ((templateName == null || templateName.isBlank()) && body.get("template_id") != null) {
            var t = jdbc.queryForList(
                    "SELECT template_name FROM maintenance_template WHERE id = ?::uuid"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_template", null),
                    body.get("template_id"));
            if (!t.isEmpty()) templateName = Objects.toString(t.get(0).get("template_name"), null);
        }

        String userId = TenantContext.getUserId();
        String createdByName = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
        String assignedUserId = asBlankToNull(body.get("assigned_user_id"));
        String assignedUserName = asBlankToNull(body.get("assigned_user_name"));
        if (assignedUserId != null && assignedUserName == null) {
            assignedUserName = SoftDeleteSupport.resolveUserDisplayName(jdbc, assignedUserId);
        }
        if (exists) {
            jdbc.update("""
                    UPDATE maintenance_plan SET plan_name=?, plan_no=?, plan_code=COALESCE(?, plan_code),
                    template_id=?::uuid, template_name=?, maintenance_level=?, maintenance_level_id=?::uuid,
                    cycle_type=?, cycle_value=?, cycle_days=?, reminder_days_before=?,
                    status=?, approval_status=?, dept_id=?::uuid, campus_id=?::uuid,
                    assigned_user_id=?::uuid, assigned_user_name=?, remark=?, updated_at=NOW(),
                    updated_by=?::uuid
                    WHERE id=?::uuid
                    """, body.get("plan_name"), planNo, planNo,
                    body.get("template_id"), templateName,
                    body.getOrDefault("maintenance_level", "L1"), blankToNull(body.get("maintenance_level_id")),
                    body.get("cycle_type"), body.get("cycle_value"), body.get("cycle_days"),
                    body.getOrDefault("reminder_days_before", 7),
                    body.getOrDefault("status", "active"), body.getOrDefault("approval_status", "draft"),
                    blankToNull(body.get("dept_id")), blankToNull(body.get("campus_id")),
                    assignedUserId, assignedUserName,
                    body.get("remark"), userId, id);
        } else {
            int cycleDays = toPositiveInt(body.get("cycle_days"), 30);
            LocalDate nextDue = LocalDate.now().plusDays(cycleDays);
            jdbc.update("""
                    INSERT INTO maintenance_plan (id, plan_code, plan_no, plan_name, template_id, template_name,
                    maintenance_level, maintenance_level_id, cycle_type, cycle_value, cycle_days,
                    next_due_date, reminder_days_before, status, approval_status, dept_id, campus_id,
                    assigned_user_id, assigned_user_name, created_by, created_by_name, remark)
                    VALUES (?::uuid,?,?,?,?::uuid,?,?,?::uuid,?,?,?,?,?,?,?,?::uuid,?::uuid,?::uuid,?,?::uuid,?,?)
                    """, id, planNo, planNo, body.get("plan_name"), body.get("template_id"), templateName,
                    body.getOrDefault("maintenance_level", "L1"), blankToNull(body.get("maintenance_level_id")),
                    body.getOrDefault("cycle_type", "day"), body.get("cycle_value"),
                    cycleDays, nextDue,
                    body.getOrDefault("reminder_days_before", 7),
                    body.getOrDefault("status", "active"), body.getOrDefault("approval_status", "draft"),
                    blankToNull(body.get("dept_id")), blankToNull(body.get("campus_id")),
                    assignedUserId, assignedUserName,
                    userId, createdByName, body.get("remark"));
        }

        upsertItems(id, planNo, itemsEarly, clientOf(body));
        refreshPlanDueCache(id);
        SoftDeleteSupport.applyChannels(jdbc, "maintenance_plan", id, body, exists ? "update_channel" : "create_channel");
        docLog.event("maintain", "plan", id, planNo, exists ? "update" : "create", clientOf(body), null);
        return get(id);
    }

    @GetMapping("/{id}/change-logs")
    public Result<List<Map<String, Object>>> changeLogs(@PathVariable UUID id) {
        return Result.ok(docLog.list("maintain", "plan", id));
    }

    @PostMapping("/{id}/approve")
    @Transactional
    @OperationLog(module = "maintain", description = "审核保养计划")
    public Result<Map<String, Object>> approve(@PathVariable UUID id, @RequestBody Map<String, Object> body) {
        String action = String.valueOf(body.getOrDefault("action", "approve"));
        String status = "reject".equals(action) ? "rejected" : "approved";
        String userId = TenantContext.getUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
        jdbc.update("""
                UPDATE maintenance_plan SET approval_status=?, approved_by=?::uuid, approved_by_name=?,
                approved_at=NOW(),
                status=CASE WHEN ?='approved' THEN 'active' ELSE status END, updated_at=NOW()
                WHERE id=?::uuid
                """, status, userId, userName, status, id);
        var plan = get(id).getData();
        docLog.event("maintain", "plan", id, Objects.toString(plan.get("plan_no"), null),
                status, clientOf(body), null);
        return Result.ok(plan);
    }

    @PostMapping("/{id}/generate-execution")
    @Transactional
    @OperationLog(module = "maintain", description = "从计划生成保养执行")
    public Result<Map<String, Object>> generateExecution(@PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> req = body != null ? new HashMap<>(body) : new HashMap<>();
        req.put("planIds", List.of(id.toString()));
        var list = executionGenerator.generateBatch(req);
        if (list == null || list.isEmpty()) throw new BizException(400, "generate failed");
        Object err = list.get(0).get("error");
        if (err != null) throw new BizException(400, err.toString());
        return Result.ok(list.get(0));
    }

    @PostMapping("/{id}/backfill-execution")
    @Transactional
    @OperationLog(module = "maintain", description = "计划执行补录")
    public Result<Map<String, Object>> backfillExecution(@PathVariable UUID id,
            @RequestBody Map<String, Object> body) {
        return Result.ok(executionGenerator.backfillOne(id, body != null ? body : Map.of()));
    }

    @PostMapping("/generate")
    @Transactional
    @OperationLog(module = "maintain", description = "从模板生成保养计划（一单多设备）")
    public Result<Map<String, Object>> generate(@RequestBody Map<String, Object> body) {
        UUID templateId = UUID.fromString(body.get("templateId").toString());
        var template = jdbc.queryForList(
                "SELECT * FROM maintenance_template WHERE id = ?::uuid "
                        + SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_template", null), templateId);
        if (template.isEmpty()) throw new BizException(404, "template not found");
        @SuppressWarnings("unchecked")
        List<String> deviceIds = (List<String>) body.getOrDefault("deviceIds", List.of());
        if (deviceIds.isEmpty()) throw new BizException(400, "请选择设备");

        UUID id = UUID.randomUUID();
        String planNo = DailyBizNoSupport.next(jdbc, "maintenance_plan", "plan_no", "MP-");
        Map<String, Object> t = template.get(0);
        String userId = TenantContext.getUserId();
        String createdByName = SoftDeleteSupport.resolveUserDisplayName(jdbc, userId);
        CycleDaysSupport.Cycle cycle = CycleDaysSupport.resolveFromTemplate(body, t, "day", 1);
        LocalDate nextDue = body.get("next_due_date") != null
                ? LocalDate.parse(body.get("next_due_date").toString())
                : LocalDate.now().plusDays(cycle.days());

        jdbc.update("""
                INSERT INTO maintenance_plan (id, plan_code, plan_no, plan_name, template_id, template_name,
                maintenance_level, maintenance_level_id, cycle_type, cycle_value, cycle_days, next_due_date,
                status, approval_status, created_by, created_by_name)
                VALUES (?::uuid,?,?,?,?::uuid,?,?,?::uuid,?,?,?,?,?,?,?::uuid,?)
                """, id, planNo, planNo, t.get("template_name") + "计划", templateId, t.get("template_name"),
                t.getOrDefault("maintenance_level", "L1"), t.get("maintenance_level_id"),
                cycle.type(), cycle.value(), cycle.days(), nextDue, "active", "draft", userId, createdByName);

        List<Map<String, Object>> items = new ArrayList<>();
        for (String deviceId : deviceIds) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("device_id", deviceId);
            item.put("next_due_date", nextDue.toString());
            items.add(item);
        }
        upsertItems(id, planNo, items, clientOf(body));
        refreshPlanDueCache(id);
        docLog.event("maintain", "plan", id, planNo, "create", clientOf(body), "from_template");
        return get(id);
    }

    @PostMapping("/{id}/activate")
    @OperationLog(module = "maintain", description = "激活保养计划")
    public Result<Map<String, Object>> activate(@PathVariable UUID id) {
        jdbc.update("UPDATE maintenance_plan SET status = 'active', updated_at = NOW() WHERE id = ?::uuid", id);
        return get(id);
    }

    @GetMapping("/due")
    public Result<List<Map<String, Object>>> due() {
        StringBuilder where = new StringBuilder("""
                WHERE p.status = 'active' AND p.approval_status = 'approved'
                  AND i.item_status = 'active'
                  AND i.next_due_date IS NOT NULL
                  AND i.next_due_date <= CURRENT_DATE + 7
                """);
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_plan_item", "i"));
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "maintenance_plan", "p"));
        List<Object> args = new ArrayList<>();
        com.meis.saas.common.rbac.DataScopeHelper.append(where, args, jdbc, "i.assigned_user_id", "i.dept_id");
        return Result.ok(jdbc.queryForList("""
                SELECT i.*, p.plan_name, p.plan_no, p.template_id, p.maintenance_level, p.approval_status
                FROM maintenance_plan_item i
                INNER JOIN maintenance_plan p ON p.id = i.plan_id
                """ + where + " ORDER BY i.next_due_date", args.toArray()));
    }

    private void upsertItems(UUID planId, String planNo, List<Map<String, Object>> items, String client) {
        Map<UUID, Map<String, Object>> existing = new LinkedHashMap<>();
        Map<UUID, Map<String, Object>> deletedByDevice = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT * FROM maintenance_plan_item WHERE plan_id=?::uuid", planId)) {
            Object rid = row.get("id");
            if (rid == null) continue;
            UUID rowId = UUID.fromString(rid.toString());
            boolean deleted = row.get("is_deleted") != null
                    && !"0".equals(String.valueOf(row.get("is_deleted")));
            if (!deleted) {
                existing.put(rowId, row);
            } else if (row.get("device_id") != null) {
                deletedByDevice.put(UUID.fromString(row.get("device_id").toString()), row);
            }
        }
        int cycleDays = planCycleDays(planId);
        Set<UUID> keep = new LinkedHashSet<>();
        for (Map<String, Object> item : items) {
            Object deviceId = blankToNull(item.get("device_id"));
            if (deviceId == null) throw new BizException(400, "计划明细缺少设备");
            UUID deviceUuid = UUID.fromString(deviceId.toString());
            Optional<UUID> clientItemId = parseUuid(item.get("id"));
            UUID itemId;
            boolean activeExists;
            boolean restore;
            Map<String, Object> oldRow = null;
            if (clientItemId.isPresent() && existing.containsKey(clientItemId.get())) {
                itemId = clientItemId.get();
                activeExists = true;
                restore = false;
                oldRow = existing.get(itemId);
            } else {
                UUID activeByDevice = findItemIdByDevice(existing, deviceUuid);
                if (activeByDevice != null) {
                    itemId = activeByDevice;
                    activeExists = true;
                    restore = false;
                    oldRow = existing.get(itemId);
                } else if (deletedByDevice.containsKey(deviceUuid)) {
                    oldRow = deletedByDevice.get(deviceUuid);
                    itemId = UUID.fromString(oldRow.get("id").toString());
                    activeExists = false;
                    restore = true;
                } else {
                    itemId = clientItemId.orElse(UUID.randomUUID());
                    activeExists = false;
                    restore = false;
                }
            }
            keep.add(itemId);
            String code = item.get("device_code") != null ? item.get("device_code").toString() : null;
            String name = item.get("device_name") != null ? item.get("device_name").toString() : null;
            Object deptId = blankToNull(item.get("dept_id"));
            if (code == null || name == null || deptId == null) {
                var d = jdbc.queryForList(
                        "SELECT device_code, device_name, dept_id FROM medical_device WHERE id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null), deviceId);
                if (d.isEmpty()) throw new BizException(404, "设备不存在: " + deviceId);
                if (code == null) code = Objects.toString(d.get(0).get("device_code"), null);
                if (name == null) name = Objects.toString(d.get(0).get("device_name"), null);
                if (deptId == null) deptId = d.get(0).get("dept_id");
            }
            String deptName = blankToNull(item.get("dept_name")) != null
                    ? item.get("dept_name").toString() : resolveDeptName(deptId);
            String assignedId = blankToNull(item.get("assigned_user_id")) != null
                    ? item.get("assigned_user_id").toString() : null;
            String assignedName = item.get("assigned_user_name") != null
                    ? item.get("assigned_user_name").toString()
                    : SoftDeleteSupport.resolveUserDisplayName(jdbc, assignedId);
            String lastDone = toDateParam(item.get("last_done_date"));
            String nextDue = resolveItemNextDue(lastDone, item.get("next_due_date"), cycleDays);
            if (activeExists || restore) {
                if (oldRow == null) oldRow = Map.of();
                docLog.fieldChange("maintain", "plan", planId, planNo, "item", itemId,
                        "device_code", oldRow.get("device_code"), code, client);
                docLog.fieldChange("maintain", "plan", planId, planNo, "item", itemId,
                        "next_due_date", oldRow.get("next_due_date"), nextDue, client);
                docLog.fieldChange("maintain", "plan", planId, planNo, "item", itemId,
                        "last_done_date", oldRow.get("last_done_date"), lastDone, client);
                if (restore) {
                    docLog.fieldChange("maintain", "plan", planId, planNo, "item", itemId,
                            "is_deleted", 1, 0, client);
                }
                jdbc.update("""
                        UPDATE maintenance_plan_item SET plan_no=?, device_id=?::uuid, device_code=?, device_name=?,
                        dept_id=?::uuid, dept_name=?, last_done_date=?::date, next_due_date=?::date,
                        assigned_user_id=?::uuid, assigned_user_name=?, item_status=?, remark=?,
                        is_deleted=0, deleted_at=NULL, deleted_by=NULL, deleted_by_name=NULL, updated_at=NOW()
                        WHERE id=?::uuid AND plan_id=?::uuid
                        """, planNo, deviceId, code, name, deptId, deptName,
                        lastDone, nextDue, assignedId, assignedName,
                        item.getOrDefault("item_status", "active"), item.get("remark"), itemId, planId);
            } else {
                jdbc.update("""
                        INSERT INTO maintenance_plan_item (id, plan_id, plan_no, device_id, device_code, device_name,
                        dept_id, dept_name, last_done_date, next_due_date, assigned_user_id, assigned_user_name, item_status, remark)
                        VALUES (?::uuid,?::uuid,?,?::uuid,?,?,?::uuid,?,?::date,?::date,?::uuid,?,?,?)
                        """, itemId, planId, planNo, deviceId, code, name, deptId, deptName,
                        lastDone, nextDue, assignedId, assignedName,
                        item.getOrDefault("item_status", "active"), item.get("remark"));
                docLog.fieldChange("maintain", "plan", planId, planNo, "item", itemId,
                        "device_code", null, code, client);
            }
        }
        for (Map.Entry<UUID, Map<String, Object>> e : existing.entrySet()) {
            if (!keep.contains(e.getKey())) {
                docLog.fieldChange("maintain", "plan", planId, planNo, "item", e.getKey(),
                        "device_code", e.getValue().get("device_code"), null, client);
            }
        }
        if (keep.isEmpty()) {
            jdbc.update("UPDATE maintenance_plan_item SET is_deleted=1, deleted_at=NOW(), updated_at=NOW() WHERE plan_id=?::uuid AND COALESCE(is_deleted,0)=0", planId);
        } else {
            String placeholders = String.join(",", Collections.nCopies(keep.size(), "?::uuid"));
            List<Object> args = new ArrayList<>();
            args.add(planId);
            args.addAll(keep);
            jdbc.update("UPDATE maintenance_plan_item SET is_deleted=1, deleted_at=NOW(), updated_at=NOW() "
                    + "WHERE plan_id=?::uuid AND COALESCE(is_deleted,0)=0 AND id NOT IN (" + placeholders + ")",
                    args.toArray());
        }
    }

    private int planCycleDays(UUID planId) {
        var rows = jdbc.queryForList("SELECT cycle_days FROM maintenance_plan WHERE id=?::uuid", planId);
        return toPositiveInt(rows.isEmpty() ? null : rows.get(0).get("cycle_days"), 30);
    }

    private static UUID findItemIdByDevice(Map<UUID, Map<String, Object>> rows, UUID deviceId) {
        for (Map.Entry<UUID, Map<String, Object>> e : rows.entrySet()) {
            Object did = e.getValue().get("device_id");
            if (did != null && deviceId.equals(UUID.fromString(did.toString()))) return e.getKey();
        }
        return null;
    }

    private static String resolveItemNextDue(String lastDone, Object nextDueRaw, int cycleDays) {
        String next = toDateParam(nextDueRaw);
        if (next != null) return next;
        LocalDate base = lastDone != null ? LocalDate.parse(lastDone) : LocalDate.now();
        return base.plusDays(cycleDays).toString();
    }

    private void refreshPlanDueCache(UUID planId) {
        // 无明细或明细未填到期日时，保留计划头已有值，再按 cycle_days 回退，避免刷成 null 触发 NOT NULL
        jdbc.update("""
                UPDATE maintenance_plan SET
                  next_due_date = COALESCE(
                    (SELECT MIN(next_due_date) FROM maintenance_plan_item
                      WHERE plan_id = ?::uuid AND COALESCE(is_deleted,0)=0 AND next_due_date IS NOT NULL),
                    next_due_date,
                    CURRENT_DATE + COALESCE(cycle_days, 30)
                  ),
                  last_maintained_at = (SELECT MAX(last_done_date) FROM maintenance_plan_item
                    WHERE plan_id = ?::uuid AND COALESCE(is_deleted,0)=0),
                  updated_at = NOW()
                WHERE id = ?::uuid
                """, planId, planId, planId);
    }

    private String resolveDeptName(Object deptId) {
        if (deptId == null || String.valueOf(deptId).isBlank()) return null;
        var rows = jdbc.queryForList(
                "SELECT dept_name FROM department WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "department", null), deptId);
        return rows.isEmpty() ? null : Objects.toString(rows.get(0).get("dept_name"), null);
    }

    private static String clientOf(Map<String, Object> body) {
        return body != null && body.get("client") != null ? body.get("client").toString() : "web";
    }

    private static String firstNonBlank(Object a, Object b) {
        if (a != null && !a.toString().isBlank()) return a.toString().trim();
        if (b != null && !b.toString().isBlank()) return b.toString().trim();
        return null;
    }

    private static Object blankToNull(Object value) {
        if (value == null) return null;
        if (value instanceof String s && s.isBlank()) return null;
        return value;
    }

    private static String asBlankToNull(Object value) {
        Object v = blankToNull(value);
        return v == null ? null : v.toString().trim();
    }

    private static int toPositiveInt(Object raw, int defaultValue) {
        if (raw == null) return defaultValue;
        try {
            int n = raw instanceof Number num ? num.intValue() : Integer.parseInt(raw.toString().trim());
            return n > 0 ? n : defaultValue;
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /** 前端日期多为 YYYY-MM-DD 字符串，空串转 null 供 ?::date 绑定 */
    private static String toDateParam(Object value) {
        if (value == null) return null;
        String s = value.toString().trim();
        return s.isEmpty() ? null : s.length() >= 10 ? s.substring(0, 10) : s;
    }

    private static Optional<UUID> parseUuid(Object value) {
        if (value == null) return Optional.empty();
        String s = value.toString().trim();
        if (s.isEmpty()) return Optional.empty();
        try {
            return Optional.of(UUID.fromString(s));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
