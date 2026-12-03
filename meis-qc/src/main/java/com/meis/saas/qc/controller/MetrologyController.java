package com.meis.saas.qc.controller;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/qc/metrology")
@RequiredArgsConstructor
public class MetrologyController {
    private final JdbcTemplate jdbc;

    @GetMapping("/due")
    public Result<List<Map<String, Object>>> due() {
        StringBuilder where = new StringBuilder("""
                WHERE r.next_due_date <= CURRENT_DATE + 30
                """);
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "metrology_record", "r"));
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", "m"));
        List<Object> args = new ArrayList<>();
        // SYS-B-02：对齐计量计划 due（inspector + 台账科室）
        DataScopeHelper.append(where, args, jdbc, "r.inspector_id", "m.dept_id");
        return Result.ok(jdbc.queryForList("""
            SELECT r.*, m.device_code, m.device_name FROM metrology_record r
            JOIN medical_device m ON m.id = r.device_id
            """ + where + " ORDER BY r.next_due_date", args.toArray()));
    }
}
