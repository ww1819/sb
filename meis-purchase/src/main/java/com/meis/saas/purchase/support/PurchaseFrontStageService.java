package com.meis.saas.purchase.support;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

/**
 * PUR-FRONT-01：招标前阶段单据（调研/工程师审核/论证/提报/上会）。
 * 挂 chain+plan；不强制阶段顺序/门禁。
 */
@Service
@RequiredArgsConstructor
public class PurchaseFrontStageService {
    private static final String TABLE = "purchase_front_stage";
    private static final Set<String> STAGES = Set.of(
            "demand_research", "engineer_review", "argumentation", "demand_submit", "meeting");
    private static final Set<String> EDITABLE = Set.of("draft", "in_progress");

    private final JdbcTemplate jdbc;
    private final PurchaseBizChainService chainService;
    private final EntityChangeLogService changeLog;
    private final PurchaseDocArchiveService archiveService;

    public PageResult<Map<String, Object>> page(PageQuery query, String stage, String result, String planId) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, TABLE, "f"));
        List<Object> args = new ArrayList<>();
        FilterCsvSupport.appendStrIn(where, args, "f.stage", stage);
        FilterCsvSupport.appendStrIn(where, args, "f.result", result);
        if (planId != null && !planId.isBlank()) {
            where.append(" AND f.plan_id = ?::uuid ");
            args.add(planId.trim());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append("""
                     AND (f.stage_no ILIKE ? OR f.plan_code ILIKE ? OR f.chain_no ILIKE ?
                          OR f.title ILIKE ? OR f.summary ILIKE ? OR f.applicant_name ILIKE ?)
                    """);
            for (int i = 0; i < 6; i++) args.add(kw);
        }
        DataScopeHelper.append(where, args, jdbc, "f.applicant_id", "f.dept_id");
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM purchase_front_stage f" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT f.* FROM purchase_front_stage f
                """ + where + " ORDER BY f.occurred_at DESC NULLS LAST, f.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        com.meis.saas.common.persistence.ListAuditSupport.enrichAll(rows);
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_front_stage WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "招标前阶段单据不存在");
        Map<String, Object> row = new LinkedHashMap<>(rows.get(0));
        Object attUrl = row.get("attachment_url");
        if (attUrl != null && !attUrl.toString().isBlank()) {
            archiveService.migrateFrontAttachment(id, attUrl.toString(),
                    row.get("attachment_name") != null ? row.get("attachment_name").toString() : null,
                    row.get("stage_no") != null ? row.get("stage_no").toString() : null, "web");
        }
        row.put("experts", listExperts(id));
        return row;
    }

    /** D4：按租户阈值生成 TCO 预警（非硬拦）。 */
    public List<String> tcoWarnings(Map<String, Object> row) {
        List<String> warnings = new ArrayList<>();
        if (row == null) return warnings;
        if (!"argumentation".equals(String.valueOf(row.get("stage")))) return warnings;
        Double paybackWarn = configNumber("purchase.tco.payback_years_warn");
        Double unitWarn = configNumber("purchase.tco.unit_service_cost_warn");
        Double payback = toDoubleOrNull(row.get("payback_years"));
        Double unitCost = toDoubleOrNull(row.get("unit_service_cost"));
        if (paybackWarn != null && paybackWarn > 0 && payback != null && payback > paybackWarn) {
            warnings.add(String.format("回收周期 %.2f 年超过租户阈值 %.2f 年，仅预警不拦截", payback, paybackWarn));
        }
        if (unitWarn != null && unitWarn > 0 && unitCost != null && unitCost > unitWarn) {
            warnings.add(String.format("单位服务成本 %.4f 超过租户阈值 %.4f，仅预警不拦截", unitCost, unitWarn));
        }
        return warnings;
    }

    @Transactional
    public Map<String, Object> save(Map<String, Object> body) {
        String stage = Objects.toString(body.get("stage"), "").trim();
        if (!STAGES.contains(stage)) {
            throw new BizException(400, "阶段无效，允许：需求调研/工程师审核/论证/需求提报/上会");
        }
        if (body.get("plan_id") == null || body.get("plan_id").toString().isBlank()) {
            throw new BizException(400, "请关联采购计划");
        }
        UUID planId = UUID.fromString(body.get("plan_id").toString());
        String client = OpsClientChannel.of(body);

        Map<String, Object> chain = chainService.ensureFromPlan(planId, client);
        UUID chainId = UUID.fromString(chain.get("id").toString());
        String chainNo = Objects.toString(chain.get("chain_no"), null);

        var plans = jdbc.queryForList("""
                SELECT id, plan_code, dept_id FROM purchase_plan WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null), planId);
        if (plans.isEmpty()) throw new BizException(404, "采购计划不存在");
        Map<String, Object> plan = plans.get(0);
        String planCode = Objects.toString(plan.get("plan_code"), null);
        UUID deptId = plan.get("dept_id") != null ? UUID.fromString(plan.get("dept_id").toString()) : null;
        String deptName = resolveDeptName(deptId);

        UUID applicantId = body.get("applicant_id") != null && !body.get("applicant_id").toString().isBlank()
                ? UUID.fromString(body.get("applicant_id").toString())
                : (TenantContext.getUserId() != null ? UUID.fromString(TenantContext.getUserId()) : null);
        String applicantName = SoftDeleteSupport.resolveUserDisplayName(jdbc, applicantId);

        boolean hasId = body.get("id") != null && !body.get("id").toString().isBlank();
        UUID id = hasId ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        String title = Objects.toString(body.getOrDefault("title", defaultTitle(stage)), defaultTitle(stage));
        Object occurred = body.get("occurred_at") != null ? body.get("occurred_at") : Timestamp.from(Instant.now());

        Map<String, Object> before = null;
        if (hasId) {
            before = get(id);
            if (!EDITABLE.contains(String.valueOf(before.get("result")))) {
                throw new BizException(400, "当前结果状态不可编辑");
            }
            String userId = SoftDeleteSupport.currentUserId();
            String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                    userId != null ? UUID.fromString(userId) : null);
            TcoCalc tco = TcoCalc.from(body);
            jdbc.update("""
                    UPDATE purchase_front_stage SET
                      stage=?, title=?, summary=?, result=COALESCE(?, result),
                      occurred_at=?, attachment_url=?, attachment_name=?,
                      estimated_amount=?,
                      dept_id=?::uuid, dept_name=?, applicant_id=?::uuid, applicant_name=?,
                      remark=?,
                      chk_param_ok=?, chk_site_ok=?, chk_qualification_ok=?,
                      utilization_check_note=?, tco_precheck_note=?,
                      demo_level=?, expected_annual_volume=?, equip_original_value=?,
                      annual_maint_cost=?, annual_consumable_cost=?, annual_energy_cost=?, annual_labor_cost=?,
                      annual_operating_cost=?, unit_service_cost=?, payback_years=?,
                      complementarity_note=?, procurement_suggestion=?,
                      updated_by=?::uuid, updated_by_name=?, updated_at=NOW(),
                      update_channel=COALESCE(?, update_channel)
                    WHERE id=?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                    stage, title, body.get("summary"),
                    body.get("result") != null ? body.get("result").toString() : null,
                    occurred, body.get("attachment_url"), body.get("attachment_name"),
                    body.get("estimated_amount"),
                    deptId, deptName, applicantId, applicantName,
                    body.get("remark"),
                    tco.chkParam, tco.chkSite, tco.chkQual,
                    body.get("utilization_check_note"), body.get("tco_precheck_note"),
                    blankToNull(body.get("demo_level")), tco.volume, tco.original,
                    tco.maint, tco.consumable, tco.energy, tco.labor,
                    tco.operating, tco.unitCost, body.get("payback_years"),
                    body.get("complementarity_note"), body.get("procurement_suggestion"),
                    userId, userName, client, id);
        } else {
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, audit);
            String stageNo = "PFS" + System.currentTimeMillis();
            String result = body.get("result") != null && !body.get("result").toString().isBlank()
                    ? body.get("result").toString() : "draft";
            TcoCalc tco = TcoCalc.from(body);
            jdbc.update("""
                    INSERT INTO purchase_front_stage (
                      id, stage_no, stage, chain_id, chain_no, plan_id, plan_code,
                      title, summary, result, occurred_at, attachment_url, attachment_name,
                      estimated_amount,
                      dept_id, dept_name, applicant_id, applicant_name, remark,
                      chk_param_ok, chk_site_ok, chk_qualification_ok,
                      utilization_check_note, tco_precheck_note,
                      demo_level, expected_annual_volume, equip_original_value,
                      annual_maint_cost, annual_consumable_cost, annual_energy_cost, annual_labor_cost,
                      annual_operating_cost, unit_service_cost, payback_years,
                      complementarity_note, procurement_suggestion,
                      created_by, created_by_name, is_deleted, create_channel
                    ) VALUES (
                      ?::uuid, ?, ?, ?::uuid, ?, ?::uuid, ?,
                      ?, ?, ?, ?, ?, ?,
                      ?,
                      ?::uuid, ?, ?::uuid, ?, ?,
                      ?, ?, ?,
                      ?, ?,
                      ?, ?, ?,
                      ?, ?, ?, ?,
                      ?, ?, ?,
                      ?, ?,
                      ?::uuid, ?, 0, ?
                    )
                    """,
                    id, stageNo, stage, chainId, chainNo, planId, planCode,
                    title, body.get("summary"), result, occurred,
                    body.get("attachment_url"), body.get("attachment_name"),
                    body.get("estimated_amount"),
                    deptId, deptName, applicantId, applicantName, body.get("remark"),
                    tco.chkParam, tco.chkSite, tco.chkQual,
                    body.get("utilization_check_note"), body.get("tco_precheck_note"),
                    blankToNull(body.get("demo_level")), tco.volume, tco.original,
                    tco.maint, tco.consumable, tco.energy, tco.labor,
                    tco.operating, tco.unitCost, body.get("payback_years"),
                    body.get("complementarity_note"), body.get("procurement_suggestion"),
                    audit.get("created_by"), audit.get("created_by_name"), client);
            com.meis.saas.common.persistence.RecordModeSupport.stamp(jdbc, TABLE, id, body);
        }
        replaceExperts(id, body.get("experts"), client);
        // PUR-FILE-01：历史 attachment_url → biz_doc_file
        Object attUrl = body.get("attachment_url");
        if (attUrl != null && !attUrl.toString().isBlank()) {
            Object attName = body.get("attachment_name");
            Object stageNo = hasId && before != null ? before.get("stage_no") : null;
            archiveService.migrateFrontAttachment(id, attUrl.toString(),
                    attName != null ? attName.toString() : null,
                    stageNo != null ? stageNo.toString() : null, client);
        }
        Map<String, Object> after = get(id);
        if (hasId) {
            changeLog.recordUpdate(TABLE, id, before, after, client);
        } else {
            changeLog.recordCreate(TABLE, id, after, client);
        }
        return after;
    }

    private List<Map<String, Object>> listExperts(UUID frontStageId) {
        return jdbc.queryForList("""
                SELECT id, front_stage_id, expert_name, organization, title, recommend, opinion, sort_order
                FROM purchase_front_expert
                WHERE front_stage_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_front_expert", null) + """
                 ORDER BY sort_order ASC NULLS LAST, created_at ASC
                """, frontStageId);
    }

    @SuppressWarnings("unchecked")
    private void replaceExperts(UUID frontStageId, Object expertsObj, String client) {
        if (expertsObj == null) return;
        if (!(expertsObj instanceof List<?> list)) {
            throw new BizException(400, "experts 须为数组");
        }
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        jdbc.update("""
                UPDATE purchase_front_expert SET
                  is_deleted=1, deleted_at=NOW(), deleted_by=?::uuid, deleted_by_name=?,
                  delete_channel=COALESCE(?, delete_channel)
                WHERE front_stage_id=?::uuid AND COALESCE(is_deleted,0)=0
                """, userId, userName, client, frontStageId);
        int sort = 0;
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> raw)) continue;
            Map<String, Object> e = (Map<String, Object>) raw;
            String name = blankToNull(e.get("expert_name"));
            if (name == null) continue;
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, "purchase_front_expert", audit);
            jdbc.update("""
                    INSERT INTO purchase_front_expert (
                      id, front_stage_id, expert_name, organization, title, recommend, opinion, sort_order,
                      created_by, created_by_name, is_deleted, create_channel
                    ) VALUES (
                      ?::uuid, ?::uuid, ?, ?, ?, ?, ?, ?,
                      ?::uuid, ?, 0, ?
                    )
                    """,
                    UUID.randomUUID(), frontStageId, name,
                    blankToNull(e.get("organization")), blankToNull(e.get("title")),
                    blankToNull(e.get("recommend")), blankToNull(e.get("opinion")),
                    e.get("sort_order") instanceof Number n ? n.intValue() : sort,
                    audit.get("created_by"), audit.get("created_by_name"), client);
            sort++;
        }
    }

    private Double configNumber(String key) {
        var rows = jdbc.queryForList(
                "SELECT config_value, value1 FROM sys_config WHERE config_key = ? LIMIT 1", key);
        if (rows.isEmpty()) return null;
        Object v = rows.get(0).get("value1");
        if (v == null || v.toString().isBlank()) v = rows.get(0).get("config_value");
        return toDoubleOrNull(v);
    }

    private static Double toDoubleOrNull(Object v) {
        if (v == null || (v instanceof String s && s.isBlank())) return null;
        if (v instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(v.toString().trim());
        } catch (Exception e) {
            return null;
        }
    }

    @Transactional
    public Map<String, Object> decide(UUID id, String result, Map<String, Object> body) {
        if (!Set.of("passed", "rejected", "cancelled", "completed").contains(result)) {
            throw new BizException(400, "结果无效");
        }
        Map<String, Object> row = get(id);
        if (!EDITABLE.contains(String.valueOf(row.get("result")))) {
            throw new BizException(400, "当前状态不可裁定");
        }
        String client = OpsClientChannel.of(body);
        String userId = SoftDeleteSupport.currentUserId();
        String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                userId != null ? UUID.fromString(userId) : null);
        jdbc.update("""
                UPDATE purchase_front_stage SET
                  result=?, occurred_at=COALESCE(occurred_at, NOW()),
                  remark=COALESCE(?, remark),
                  updated_by=?::uuid, updated_by_name=?, updated_at=NOW(),
                  update_channel=COALESCE(?, update_channel)
                WHERE id=?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                result, body != null ? body.get("remark") : null, userId, userName, client, id);
        Map<String, Object> after = get(id);
        changeLog.recordAction(TABLE, id, result, row, after,
                "招标前阶段裁定：" + result, client);
        return after;
    }

    @Transactional
    public void delete(UUID id, Map<String, Object> body) {
        Map<String, Object> row = get(id);
        if (!EDITABLE.contains(String.valueOf(row.get("result")))) {
            throw new BizException(400, "已裁定单据不可删除，请用取消结果保留轨迹");
        }
        String client = OpsClientChannel.of(body);
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(), client);
        changeLog.recordDelete(TABLE, id, row, client);
    }

    private String resolveDeptName(UUID deptId) {
        if (deptId == null) return null;
        var rows = jdbc.queryForList(
                "SELECT dept_name FROM department WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "department", null), deptId);
        return rows.isEmpty() ? null : Objects.toString(rows.get(0).get("dept_name"), null);
    }

    private static String defaultTitle(String stage) {
        return switch (stage) {
            case "demand_research" -> "需求调研";
            case "engineer_review" -> "工程师审核";
            case "argumentation" -> "论证";
            case "demand_submit" -> "需求提报";
            case "meeting" -> "上会";
            default -> stage;
        };
    }

    private static String blankToNull(Object v) {
        if (v == null) return null;
        String s = v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static final class TcoCalc {
        final Integer chkParam;
        final Integer chkSite;
        final Integer chkQual;
        final Integer volume;
        final Object original;
        final Object maint;
        final Object consumable;
        final Object energy;
        final Object labor;
        final Object operating;
        final Object unitCost;

        private TcoCalc(Integer chkParam, Integer chkSite, Integer chkQual, Integer volume,
                        Object original, Object maint, Object consumable, Object energy, Object labor,
                        Object operating, Object unitCost) {
            this.chkParam = chkParam;
            this.chkSite = chkSite;
            this.chkQual = chkQual;
            this.volume = volume;
            this.original = original;
            this.maint = maint;
            this.consumable = consumable;
            this.energy = energy;
            this.labor = labor;
            this.operating = operating;
            this.unitCost = unitCost;
        }

        static TcoCalc from(Map<String, Object> body) {
            double maint = num(body.get("annual_maint_cost"));
            double cons = num(body.get("annual_consumable_cost"));
            double energy = num(body.get("annual_energy_cost"));
            double labor = num(body.get("annual_labor_cost"));
            double operating = round2(maint + cons + energy + labor);
            Integer volume = intOrNull(body.get("expected_annual_volume"));
            Double unit = null;
            if (volume != null && volume > 0) {
                unit = Math.round(operating / volume * 10000.0) / 10000.0;
            }
            return new TcoCalc(
                    flag(body.get("chk_param_ok")),
                    flag(body.get("chk_site_ok")),
                    flag(body.get("chk_qualification_ok")),
                    volume,
                    body.get("equip_original_value"),
                    body.get("annual_maint_cost"),
                    body.get("annual_consumable_cost"),
                    body.get("annual_energy_cost"),
                    body.get("annual_labor_cost"),
                    operating,
                    unit);
        }

        private static Integer flag(Object v) {
            if (v == null || (v instanceof String s && s.isBlank())) return null;
            if (v instanceof Boolean b) return b ? 1 : 0;
            if (v instanceof Number n) return n.intValue() == 0 ? 0 : 1;
            String s = v.toString().trim().toLowerCase();
            if ("1".equals(s) || "true".equals(s) || "yes".equals(s) || "符合".equals(s)) return 1;
            if ("0".equals(s) || "false".equals(s) || "no".equals(s) || "不符合".equals(s)) return 0;
            return null;
        }

        private static Integer intOrNull(Object v) {
            if (v == null || (v instanceof String s && s.isBlank())) return null;
            if (v instanceof Number n) return n.intValue();
            try {
                return Integer.parseInt(v.toString().trim());
            } catch (Exception e) {
                return null;
            }
        }

        private static double num(Object v) {
            if (v == null || (v instanceof String s && s.isBlank())) return 0;
            if (v instanceof Number n) return n.doubleValue();
            try {
                return Double.parseDouble(v.toString().trim());
            } catch (Exception e) {
                return 0;
            }
        }

        private static double round2(double v) {
            return Math.round(v * 100.0) / 100.0;
        }
    }
}
