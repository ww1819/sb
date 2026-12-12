package com.meis.saas.qc.controller;

import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/qc/risk")
@RequiredArgsConstructor
public class RiskAssessmentController {
    private final JdbcTemplate jdbc;

    /** QC-UI-04：评估单号/设备/日期/等级/状态筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(
            PageQuery query,
            @RequestParam(required = false) String assessment_no,
            @RequestParam(required = false) String device_code,
            @RequestParam(required = false) String device_name,
            @RequestParam(required = false) String risk_level,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String assessment_dateFrom,
            @RequestParam(required = false) String assessment_dateTo) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "risk_assessment", "r"));
        List<Object> args = new ArrayList<>();
        if (assessment_no != null && !assessment_no.isBlank()) {
            where.append(" AND r.assessment_no ILIKE ? ");
            args.add("%" + assessment_no.trim() + "%");
        }
        if (device_code != null && !device_code.isBlank()) {
            where.append(" AND r.device_code ILIKE ? ");
            args.add("%" + device_code.trim() + "%");
        }
        if (device_name != null && !device_name.isBlank()) {
            where.append(" AND r.device_name ILIKE ? ");
            args.add("%" + device_name.trim() + "%");
        }
        FilterCsvSupport.appendStrIn(where, args, "r.risk_level", risk_level);
        FilterCsvSupport.appendStrIn(where, args, "r.status", status);
        if (assessment_dateFrom != null && !assessment_dateFrom.isBlank()) {
            where.append(" AND r.assessment_date >= ?::date ");
            args.add(assessment_dateFrom.trim());
        }
        if (assessment_dateTo != null && !assessment_dateTo.isBlank()) {
            where.append(" AND r.assessment_date <= ?::date ");
            args.add(assessment_dateTo.trim());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = "%" + query.getKeyword().trim() + "%";
            where.append("""
                     AND (r.assessment_no ILIKE ? OR r.device_code ILIKE ? OR r.device_name ILIKE ?
                          OR COALESCE(r.assessment_result,'') ILIKE ?)
                    """);
            args.add(kw);
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        // 无本表 dept_id：self→评估人；dept/custom→设备所属科室（避免 deptCol=null 时等同看全表）
        DataScopeHelper.append(
                where,
                args,
                jdbc,
                "r.assessor_id",
                "(SELECT md.dept_id FROM medical_device md WHERE md.id = r.device_id"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "md")
                        + ")");
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM risk_assessment r" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList(
                "SELECT r.* FROM risk_assessment r" + where
                        + " ORDER BY r.assessment_date DESC NULLS LAST, r.created_at DESC NULLS LAST LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return Result.ok(new PageResult<>(rows, total != null ? total : 0, query.getPage(), query.getSize()));
    }
}
