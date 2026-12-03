package com.meis.saas.purchase.support;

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
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM purchase_front_stage WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null), id);
        if (rows.isEmpty()) throw new BizException(404, "招标前阶段单据不存在");
        return rows.get(0);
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

        if (hasId) {
            Map<String, Object> before = get(id);
            if (!EDITABLE.contains(String.valueOf(before.get("result")))) {
                throw new BizException(400, "当前结果状态不可编辑");
            }
            String userId = SoftDeleteSupport.currentUserId();
            String userName = SoftDeleteSupport.resolveUserDisplayName(jdbc,
                    userId != null ? UUID.fromString(userId) : null);
            jdbc.update("""
                    UPDATE purchase_front_stage SET
                      stage=?, title=?, summary=?, result=COALESCE(?, result),
                      occurred_at=?, attachment_url=?, attachment_name=?,
                      estimated_amount=?,
                      dept_id=?::uuid, dept_name=?, applicant_id=?::uuid, applicant_name=?,
                      remark=?,
                      updated_by=?::uuid, updated_by_name=?, updated_at=NOW(),
                      update_channel=COALESCE(?, update_channel)
                    WHERE id=?::uuid
                    """ + SoftDeleteSupport.notDeletedClause(jdbc, TABLE, null),
                    stage, title, body.get("summary"),
                    body.get("result") != null ? body.get("result").toString() : null,
                    occurred, body.get("attachment_url"), body.get("attachment_name"),
                    body.get("estimated_amount"),
                    deptId, deptName, applicantId, applicantName,
                    body.get("remark"), userId, userName, client, id);
        } else {
            Map<String, Object> audit = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, TABLE, audit);
            String stageNo = "PFS" + System.currentTimeMillis();
            String result = body.get("result") != null && !body.get("result").toString().isBlank()
                    ? body.get("result").toString() : "draft";
            jdbc.update("""
                    INSERT INTO purchase_front_stage (
                      id, stage_no, stage, chain_id, chain_no, plan_id, plan_code,
                      title, summary, result, occurred_at, attachment_url, attachment_name,
                      estimated_amount,
                      dept_id, dept_name, applicant_id, applicant_name, remark,
                      created_by, created_by_name, is_deleted, create_channel
                    ) VALUES (
                      ?::uuid, ?, ?, ?::uuid, ?, ?::uuid, ?,
                      ?, ?, ?, ?, ?, ?,
                      ?,
                      ?::uuid, ?, ?::uuid, ?, ?,
                      ?::uuid, ?, 0, ?
                    )
                    """,
                    id, stageNo, stage, chainId, chainNo, planId, planCode,
                    title, body.get("summary"), result, occurred,
                    body.get("attachment_url"), body.get("attachment_name"),
                    body.get("estimated_amount"),
                    deptId, deptName, applicantId, applicantName, body.get("remark"),
                    audit.get("created_by"), audit.get("created_by_name"), client);
        }
        return get(id);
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
        return get(id);
    }

    @Transactional
    public void delete(UUID id, Map<String, Object> body) {
        Map<String, Object> row = get(id);
        if (!EDITABLE.contains(String.valueOf(row.get("result")))) {
            throw new BizException(400, "已裁定单据不可删除，请用取消结果保留轨迹");
        }
        SoftDeleteSupport.softDelete(jdbc, TABLE, id.toString(), OpsClientChannel.of(body));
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
}
