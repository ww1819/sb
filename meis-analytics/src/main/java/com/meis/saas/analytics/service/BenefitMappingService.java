package com.meis.saas.analytics.service;

import com.meis.saas.analytics.support.BenefitMappingPeriodSupport;
import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.ops.OpsClientChannel;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class BenefitMappingService {
    private final JdbcTemplate jdbc;
    private final EntityChangeLogService changeLog;

    public PageResult<Map<String, Object>> page(PageQuery query, Boolean activeOnly, Boolean includeHistory) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "benefit_mapping", "m"));
        List<Object> args = new ArrayList<>();
        boolean history = Boolean.TRUE.equals(includeHistory);
        if (!history) {
            // 当前有效：effective_to 空（无区间列时退化为全量）
            if (TableColumnCache.hasColumn(jdbc, "benefit_mapping", "effective_to")) {
                where.append(" AND m.effective_to IS NULL ");
            }
        }
        if (Boolean.TRUE.equals(activeOnly)) {
            where.append(" AND m.is_active = true ");
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append(" AND (m.device_code ILIKE ? OR m.device_name ILIKE ? OR m.his_item_name ILIKE ? OR m.charge_code ILIKE ? OR m.charge_name ILIKE ?) ");
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM benefit_mapping m" + where, Long.class, args.toArray());
        int offset = (query.getPage() - 1) * query.getSize();
        args.add(query.getSize());
        args.add(offset);
        String order = TableColumnCache.hasColumn(jdbc, "benefit_mapping", "effective_from")
                ? " ORDER BY m.effective_from DESC NULLS LAST, m.created_at DESC "
                : " ORDER BY m.created_at DESC ";
        var rows = jdbc.queryForList("""
                SELECT m.*, d.device_name AS linked_device_name, dept.dept_name
                FROM benefit_mapping m
                LEFT JOIN medical_device d ON d.id = m.device_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "d") + """
                LEFT JOIN department dept ON dept.id = d.dept_id
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "department", "dept")
                + where + order + " LIMIT ? OFFSET ?", args.toArray());
        return new PageResult<>(rows, total, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM benefit_mapping WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "benefit_mapping", null), id);
        if (rows.isEmpty()) throw new BizException(404, "对照不存在");
        return rows.get(0);
    }

    public List<Map<String, Object>> timeline(UUID deviceId) {
        return jdbc.queryForList("""
                SELECT * FROM benefit_mapping WHERE device_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "benefit_mapping", null) + """
                 ORDER BY COALESCE(effective_from, created_at::date) DESC, created_at DESC
                """, deviceId);
    }

    /**
     * changeMode: create | correct | change。改比例/项目时必须指定 correct 或 change。
     */
    @Transactional
    public Map<String, Object> save(Map<String, Object> body) {
        if (body.get("device_id") == null) throw new BizException(400, "请选择设备");
        fillDeviceInfo(body);
        String mode = BenefitMappingPeriodSupport.normalizeChangeMode(body.get("changeMode"));
        if (mode == null) mode = BenefitMappingPeriodSupport.normalizeChangeMode(body.get("change_mode"));

        UUID id = body.get("id") != null && !String.valueOf(body.get("id")).isBlank()
                ? UUID.fromString(String.valueOf(body.get("id"))) : null;
        boolean exists = id != null && !jdbc.queryForList(
                "SELECT 1 FROM benefit_mapping WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "benefit_mapping", null), id).isEmpty();

        if (!exists) {
            return createNew(body, id != null ? id : UUID.randomUUID());
        }

        Map<String, Object> before = get(id);
        boolean periodCols = TableColumnCache.hasColumn(jdbc, "benefit_mapping", "effective_from");
        boolean ratioChanged = periodCols && !Objects.equals(
                str(before.get("revenue_ratio")), str(body.getOrDefault("revenue_ratio", before.get("revenue_ratio"))));
        boolean projectChanged = !Objects.equals(str(before.get("charge_code")), str(body.get("charge_code")))
                || !Objects.equals(str(before.get("his_item_code")), str(body.get("his_item_code")))
                || !Objects.equals(str(before.get("charge_name")), str(body.get("charge_name")))
                || !Objects.equals(str(before.get("his_item_name")), str(body.get("his_item_name")));

        if ((ratioChanged || projectChanged) && (mode == null || mode.isBlank())) {
            throw new BizException(400, "修改收益比例或对照项目须选择「比例修正」或「变更」");
        }
        if (mode == null || mode.isBlank() || "create".equals(mode)) {
            mode = "correct"; // 仅改备注/启用等非关键字段时按纠错原地更新
        }

        if ("change".equals(mode)) {
            return applyChange(before, body);
        }
        return applyCorrect(before, body);
    }

    private Map<String, Object> createNew(Map<String, Object> body, UUID id) {
        LocalDate from = BenefitMappingPeriodSupport.asDate(body.get("effective_from"));
        if (from == null) from = LocalDate.now();
        LocalDate to = BenefitMappingPeriodSupport.asDate(body.get("effective_to"));
        BigDecimal ratio = BenefitMappingPeriodSupport.toRatio(body.getOrDefault("revenue_ratio", 100));
        assertOverlap(body.get("device_id"), chargeKey(body), from, to, null);

        String operator = TenantContext.getUserId();
        String operatorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, operator);
        boolean hasRatio = TableColumnCache.hasColumn(jdbc, "benefit_mapping", "revenue_ratio");
        boolean hasFrom = TableColumnCache.hasColumn(jdbc, "benefit_mapping", "effective_from");

        StringBuilder cols = new StringBuilder(
                "id, device_id, device_code, device_name, his_item_code, his_item_name, pacs_modality, "
                        + "charge_code, charge_name, unit_price, is_active, remark");
        StringBuilder ph = new StringBuilder("?::uuid,?::uuid,?,?,?,?,?,?,?,?,?,?");
        List<Object> args = new ArrayList<>();
        args.add(id);
        args.add(body.get("device_id"));
        args.add(body.get("device_code"));
        args.add(body.get("device_name"));
        args.add(body.get("his_item_code"));
        args.add(body.get("his_item_name"));
        args.add(body.get("pacs_modality"));
        args.add(body.get("charge_code"));
        args.add(body.get("charge_name"));
        args.add(body.getOrDefault("unit_price", 0));
        args.add(body.getOrDefault("is_active", true));
        args.add(body.get("remark"));
        if (hasRatio) {
            cols.append(", revenue_ratio");
            ph.append(",?");
            args.add(ratio);
        }
        if (hasFrom) {
            cols.append(", effective_from, effective_to, change_reason");
            ph.append(",?,?,?");
            args.add(from);
            args.add(to);
            args.add(body.get("change_reason"));
        }
        if (TableColumnCache.hasColumn(jdbc, "benefit_mapping", "created_by") && operator != null) {
            cols.append(", created_by, updated_by");
            ph.append(",?::uuid,?::uuid");
            args.add(operator);
            args.add(operator);
        }
        if (TableColumnCache.hasColumn(jdbc, "benefit_mapping", "created_by_name")) {
            cols.append(", created_by_name, updated_by_name");
            ph.append(",?,?");
            args.add(operatorName);
            args.add(operatorName);
        }
        jdbc.update("INSERT INTO benefit_mapping (" + cols + ") VALUES (" + ph + ")", args.toArray());
        Map<String, Object> after = get(id);
        changeLog.recordCreate("benefit_mapping", id, after, OpsClientChannel.of(body));
        return after;
    }

    private Map<String, Object> applyCorrect(Map<String, Object> before, Map<String, Object> body) {
        UUID id = UUID.fromString(String.valueOf(before.get("id")));
        if (before.get("effective_to") != null
                && TableColumnCache.hasColumn(jdbc, "benefit_mapping", "effective_to")) {
            // 允许修正历史段，但须带原因
            if (blank(body.get("change_reason")) && blank(body.get("remark"))) {
                throw new BizException(400, "修正历史区间须填写原因");
            }
        }
        BigDecimal ratio = BenefitMappingPeriodSupport.toRatio(
                body.getOrDefault("revenue_ratio", before.get("revenue_ratio")));
        String reason = firstNonBlank(body.get("change_reason"), body.get("remark"));
        String operator = TenantContext.getUserId();
        String operatorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, operator);

        if (TableColumnCache.hasColumn(jdbc, "benefit_mapping", "revenue_ratio")) {
            StringBuilder sql = new StringBuilder("""
                    UPDATE benefit_mapping SET device_id=?::uuid, device_code=?, device_name=?, his_item_code=?,
                    his_item_name=?, pacs_modality=?, charge_code=?, charge_name=?, unit_price=?, revenue_ratio=?,
                    is_active=?, remark=?, change_reason=?, updated_at=NOW()
                    """);
            List<Object> args = new ArrayList<>();
            args.add(body.get("device_id"));
            args.add(body.get("device_code"));
            args.add(body.get("device_name"));
            args.add(body.get("his_item_code"));
            args.add(body.get("his_item_name"));
            args.add(body.get("pacs_modality"));
            args.add(body.get("charge_code"));
            args.add(body.get("charge_name"));
            args.add(body.getOrDefault("unit_price", 0));
            args.add(ratio);
            args.add(body.getOrDefault("is_active", true));
            args.add(body.get("remark"));
            args.add(reason);
            if (TableColumnCache.hasColumn(jdbc, "benefit_mapping", "updated_by") && operator != null) {
                sql.append(", updated_by=?::uuid");
                args.add(operator);
            }
            if (TableColumnCache.hasColumn(jdbc, "benefit_mapping", "updated_by_name")) {
                sql.append(", updated_by_name=?");
                args.add(operatorName);
            }
            sql.append(" WHERE id=?::uuid");
            args.add(id);
            jdbc.update(sql.toString(), args.toArray());
        } else {
            jdbc.update("""
                    UPDATE benefit_mapping SET device_id=?::uuid, device_code=?, device_name=?, his_item_code=?,
                    his_item_name=?, pacs_modality=?, charge_code=?, charge_name=?, unit_price=?, is_active=?, remark=?, updated_at=NOW()
                    WHERE id=?::uuid
                    """, body.get("device_id"), body.get("device_code"), body.get("device_name"),
                    body.get("his_item_code"), body.get("his_item_name"), body.get("pacs_modality"),
                    body.get("charge_code"), body.get("charge_name"), body.getOrDefault("unit_price", 0),
                    body.getOrDefault("is_active", true), body.get("remark"), id);
        }
        Map<String, Object> after = get(id);
        changeLog.recordUpdate("benefit_mapping", id, before, after, OpsClientChannel.of(body));
        return after;
    }

    private Map<String, Object> applyChange(Map<String, Object> before, Map<String, Object> body) {
        UUID oldId = UUID.fromString(String.valueOf(before.get("id")));
        if (before.get("effective_to") != null) {
            throw new BizException(400, "只能对当前有效段发起变更；历史段请用「比例修正」");
        }
        LocalDate changeDate = BenefitMappingPeriodSupport.asDate(body.get("effective_from"));
        if (changeDate == null) changeDate = LocalDate.now();
        LocalDate oldFrom = BenefitMappingPeriodSupport.asDate(before.get("effective_from"));
        if (oldFrom == null) oldFrom = LocalDate.of(1970, 1, 1);
        if (!changeDate.isAfter(oldFrom)) {
            throw new BizException(400, "变更生效日须晚于原区间起始日");
        }
        String reason = firstNonBlank(body.get("change_reason"), body.get("remark"));
        if (blank(reason)) throw new BizException(400, "变更须填写原因");

        String operator = TenantContext.getUserId();
        String operatorName = SoftDeleteSupport.resolveUserDisplayName(jdbc, operator);
        // 闭合旧段
        if (TableColumnCache.hasColumn(jdbc, "benefit_mapping", "effective_to")) {
            StringBuilder sql = new StringBuilder(
                    "UPDATE benefit_mapping SET effective_to=?, change_reason=COALESCE(?, change_reason), updated_at=NOW()");
            List<Object> args = new ArrayList<>();
            args.add(changeDate);
            args.add(reason);
            if (TableColumnCache.hasColumn(jdbc, "benefit_mapping", "updated_by") && operator != null) {
                sql.append(", updated_by=?::uuid");
                args.add(operator);
            }
            if (TableColumnCache.hasColumn(jdbc, "benefit_mapping", "updated_by_name")) {
                sql.append(", updated_by_name=?");
                args.add(operatorName);
            }
            sql.append(" WHERE id=?::uuid");
            args.add(oldId);
            jdbc.update(sql.toString(), args.toArray());
        } else {
            jdbc.update("UPDATE benefit_mapping SET is_active=false, updated_at=NOW() WHERE id=?::uuid", oldId);
        }
        Map<String, Object> closed = get(oldId);
        changeLog.recordUpdate("benefit_mapping", oldId, before, closed, OpsClientChannel.of(body));

        Map<String, Object> neu = new LinkedHashMap<>(body);
        neu.remove("id");
        neu.put("effective_from", changeDate.toString());
        neu.put("effective_to", null);
        neu.put("change_reason", reason);
        neu.putIfAbsent("revenue_ratio", body.getOrDefault("revenue_ratio", before.get("revenue_ratio")));
        neu.putIfAbsent("device_id", before.get("device_id"));
        neu.putIfAbsent("device_code", before.get("device_code"));
        neu.putIfAbsent("device_name", before.get("device_name"));
        return createNew(neu, UUID.randomUUID());
    }

    @Transactional
    public void softDelete(UUID id) {
        Map<String, Object> before = get(id);
        if (before.get("effective_to") == null
                && TableColumnCache.hasColumn(jdbc, "benefit_mapping", "effective_to")) {
            // 当前段允许软删；若需保留履历更宜变更闭合——仍允许删除草稿误录
        }
        int n = SoftDeleteSupport.softDelete(jdbc, "benefit_mapping", id.toString());
        if (n == 0) throw new BizException(404, "对照不存在");
        changeLog.recordDelete("benefit_mapping", id, before, OpsClientChannel.of(null));
    }

    /** 指定日有效对照（供同步/核算）。 */
    public List<Map<String, Object>> listEffectiveOn(LocalDate day) {
        if (!TableColumnCache.hasColumn(jdbc, "benefit_mapping", "effective_from")) {
            return jdbc.queryForList(
                    "SELECT * FROM benefit_mapping WHERE is_active = true"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "benefit_mapping", null));
        }
        var rows = jdbc.queryForList(
                "SELECT * FROM benefit_mapping WHERE COALESCE(is_active, true) = true"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "benefit_mapping", null));
        return BenefitMappingPeriodSupport.filterEffectiveOn(day, rows);
    }

    private void assertOverlap(Object deviceId, String chargeKey, LocalDate from, LocalDate to, Object excludeId) {
        if (!TableColumnCache.hasColumn(jdbc, "benefit_mapping", "effective_from")) return;
        var rows = jdbc.queryForList(
                "SELECT id, effective_from, effective_to, charge_code, his_item_code FROM benefit_mapping WHERE device_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "benefit_mapping", null),
                deviceId);
        List<Map<String, Object>> same = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            String key = chargeKeyOf(r.get("charge_code"), r.get("his_item_code"));
            if (Objects.equals(key, chargeKey)) same.add(r);
        }
        BenefitMappingPeriodSupport.assertNoOverlap(from, to, same, excludeId);
    }

    private static String chargeKey(Map<String, Object> body) {
        return chargeKeyOf(body.get("charge_code"), body.get("his_item_code"));
    }

    private static String chargeKeyOf(Object charge, Object his) {
        String c = str(charge);
        if (!c.isBlank()) return "C:" + c;
        return "H:" + str(his);
    }

    private void fillDeviceInfo(Map<String, Object> body) {
        if (body.get("device_id") == null) return;
        var rows = jdbc.queryForList(
                "SELECT device_code, device_name FROM medical_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                UUID.fromString(body.get("device_id").toString()));
        if (!rows.isEmpty()) {
            body.putIfAbsent("device_code", rows.get(0).get("device_code"));
            body.putIfAbsent("device_name", rows.get(0).get("device_name"));
        }
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static boolean blank(Object v) {
        return str(v).isBlank();
    }

    private static String firstNonBlank(Object a, Object b) {
        if (!blank(a)) return str(a);
        if (!blank(b)) return str(b);
        return null;
    }
}
