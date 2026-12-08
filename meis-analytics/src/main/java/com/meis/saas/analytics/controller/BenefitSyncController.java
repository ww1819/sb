package com.meis.saas.analytics.controller;

import com.meis.saas.analytics.service.BenefitMappingService;
import com.meis.saas.analytics.support.BenefitMappingPeriodSupport;
import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/analytics/sync")
@RequiredArgsConstructor
public class BenefitSyncController {
    private final JdbcTemplate jdbc;
    private final BenefitMappingService mappingService;

    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query,
            @RequestParam(required = false) String systemCode) {
        StringBuilder where = new StringBuilder(" WHERE task_type LIKE 'benefit_%' ");
        List<Object> args = new ArrayList<>();
        if (systemCode != null && !systemCode.isBlank()) {
            where.append(" AND system_code = ? ");
            args.add(systemCode.toUpperCase());
        }
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM integration_sync_task" + where, Long.class, args.toArray());
        int offset = (query.getPage() - 1) * query.getSize();
        args.add(query.getSize());
        args.add(offset);
        var rows = jdbc.queryForList(
                "SELECT * FROM integration_sync_task" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?", args.toArray());
        return Result.ok(new PageResult<>(rows, total, query.getPage(), query.getSize()));
    }

    /**
     * LINK-BEN-01：优先读 demo_his_charge_detail，按日命中对照区间并乘收益比例写入 device_usage_record。
     */
    @PostMapping("/trigger")
    @Transactional
    @OperationLog(module = "analytics", description = "触发效益数据抓取")
    public Result<Map<String, Object>> trigger(@RequestBody Map<String, Object> body) {
        String system = body.getOrDefault("systemCode", "HIS").toString().toUpperCase();
        LocalDate syncDate = body.containsKey("syncDate")
                ? LocalDate.parse(body.get("syncDate").toString())
                : LocalDate.now().minusDays(1);
        UUID taskId = UUID.randomUUID();
        int imported = importFromDemoSource(system, syncDate);
        if (imported == 0) {
            imported = importStubFromMappings(system, syncDate);
        }
        jdbc.update("""
                INSERT INTO integration_sync_task (id, system_code, task_type, status, payload, result, finished_at)
                VALUES (?::uuid, ?, 'benefit_usage_sync', 'completed', ?::jsonb, ?::jsonb, NOW())
                """, taskId, system,
                "{\"syncDate\":\"" + syncDate + "\"}",
                "{\"imported\":" + imported + ",\"message\":\"sync completed\"}");
        return Result.ok(Map.of("taskId", taskId, "system", system, "syncDate", syncDate.toString(), "imported", imported));
    }

    private int importFromDemoSource(String system, LocalDate syncDate) {
        if (!TableColumnCache.hasTable(jdbc, "demo_his_charge_detail")) return 0;
        var details = jdbc.queryForList("""
                SELECT * FROM demo_his_charge_detail
                WHERE charge_date = ? AND UPPER(COALESCE(source_system,'HIS')) = ?
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "demo_his_charge_detail", null),
                syncDate, system);
        if (details.isEmpty()) return 0;

        var mappings = mappingService.listEffectiveOn(syncDate);
        Map<String, List<Map<String, Object>>> byCharge = new HashMap<>();
        Map<String, List<Map<String, Object>>> byHis = new HashMap<>();
        for (Map<String, Object> m : mappings) {
            String cc = str(m.get("charge_code"));
            String hc = str(m.get("his_item_code"));
            if (!cc.isBlank()) byCharge.computeIfAbsent(cc, k -> new ArrayList<>()).add(m);
            if (!hc.isBlank()) byHis.computeIfAbsent(hc, k -> new ArrayList<>()).add(m);
        }

        int count = 0;
        for (Map<String, Object> d : details) {
            String itemCode = str(d.get("item_code"));
            List<Map<String, Object>> hits = byCharge.getOrDefault(itemCode, List.of());
            if (hits.isEmpty()) hits = byHis.getOrDefault(itemCode, List.of());
            if (hits.isEmpty()) continue;

            BigDecimal amount = d.get("amount") != null
                    ? new BigDecimal(d.get("amount").toString()) : BigDecimal.ZERO;
            int qty = d.get("qty") instanceof Number n ? n.intValue() : 1;
            String sourceRecordId = firstNonBlank(d.get("source_record_id"),
                    system + "-" + syncDate + "-" + d.get("id"));

            for (Map<String, Object> m : hits) {
                UUID deviceId = (UUID) m.get("device_id");
                if (deviceId == null) continue;
                BigDecimal revenue = BenefitMappingPeriodSupport.applyRatio(amount, m.get("revenue_ratio"));
                // 幂等：同 source_record_id + device 不重复
                List<Map<String, Object>> exist = jdbc.queryForList(
                        "SELECT 1 FROM device_usage_record WHERE device_id = ?::uuid AND source_record_id = ?",
                        deviceId, sourceRecordId + "#" + m.get("id"));
                if (!exist.isEmpty()) continue;
                jdbc.update("""
                        INSERT INTO device_usage_record (device_id, device_code, device_name, usage_date, usage_hours,
                        patient_count, examination_count, revenue, data_source, source_record_id)
                        VALUES (?::uuid,?,?,?,?,?,?,?,?,?)
                        """, deviceId, m.get("device_code"), m.get("device_name"), syncDate,
                        BigDecimal.valueOf(Math.max(1, qty)), qty, qty, revenue, system,
                        sourceRecordId + "#" + m.get("id"));
                count++;
            }
        }
        return count;
    }

    /** 无演示明细时退化：按有效对照生成示意使用记录（仍遵守区间+比例）。 */
    private int importStubFromMappings(String system, LocalDate syncDate) {
        var mappings = mappingService.listEffectiveOn(syncDate);
        int count = 0;
        for (Map<String, Object> m : mappings) {
            UUID deviceId = (UUID) m.get("device_id");
            if (deviceId == null) continue;
            BigDecimal unitPrice = m.get("unit_price") != null
                    ? new BigDecimal(m.get("unit_price").toString()) : BigDecimal.ZERO;
            int patients = 8;
            BigDecimal gross = unitPrice.multiply(BigDecimal.valueOf(patients));
            BigDecimal revenue = BenefitMappingPeriodSupport.applyRatio(gross, m.get("revenue_ratio"));
            String sid = system + "-STUB-" + syncDate + "-" + m.get("id");
            List<Map<String, Object>> exist = jdbc.queryForList(
                    "SELECT 1 FROM device_usage_record WHERE device_id = ?::uuid AND source_record_id = ?",
                    deviceId, sid);
            if (!exist.isEmpty()) continue;
            jdbc.update("""
                    INSERT INTO device_usage_record (device_id, device_code, device_name, usage_date, usage_hours,
                    patient_count, examination_count, revenue, data_source, source_record_id)
                    VALUES (?::uuid,?,?,?,?,?,?,?,?,?)
                    """, deviceId, m.get("device_code"), m.get("device_name"), syncDate,
                    BigDecimal.valueOf(4), patients, patients, revenue, system, sid);
            count++;
        }
        return count;
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String firstNonBlank(Object a, Object b) {
        String s = str(a);
        return s.isBlank() ? str(b) : s;
    }
}
