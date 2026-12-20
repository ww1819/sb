package com.meis.saas.asset.controller;

import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * MEIS-NEXT-BATCH-01：证照与培训到期看板。作业提示不硬拦。
 */
@RestController
@RequestMapping("/api/asset/expiry-board")
@RequiredArgsConstructor
public class DeviceExpiryBoardController {
    private final JdbcTemplate jdbc;

    @GetMapping
    public Result<Map<String, Object>> board(
            @RequestParam(value = "days", required = false, defaultValue = "30") int days,
            @RequestParam(value = "kind", required = false) String kind) {
        int window = days < 0 ? 30 : Math.min(days, 365);
        List<Map<String, Object>> licenses = listLicenses(window, null);
        List<Map<String, Object>> trainings = listTrainings(window, null);
        if ("license".equalsIgnoreCase(kind)) {
            trainings = List.of();
        } else if ("training".equalsIgnoreCase(kind)) {
            licenses = List.of();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", window);
        out.put("license_count", licenses.size());
        out.put("training_count", trainings.size());
        out.put("total_count", licenses.size() + trainings.size());
        out.put("licenses", licenses);
        out.put("trainings", trainings);
        return Result.ok(out);
    }

    @GetMapping("/device/{deviceId}")
    public Result<Map<String, Object>> byDevice(
            @PathVariable UUID deviceId,
            @RequestParam(value = "days", required = false, defaultValue = "30") int days) {
        int window = days < 0 ? 30 : Math.min(days, 365);
        List<Map<String, Object>> licenses = listLicenses(window, deviceId);
        List<Map<String, Object>> trainings = listTrainings(window, deviceId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("device_id", deviceId);
        out.put("licenses", licenses);
        out.put("trainings", trainings);
        out.put("warn", !licenses.isEmpty() || !trainings.isEmpty());
        out.put("message", buildMessage(licenses, trainings));
        return Result.ok(out);
    }

    private List<Map<String, Object>> listLicenses(int days, UUID deviceId) {
        StringBuilder sql = new StringBuilder("""
                SELECT t.id, t.device_id, t.device_code, t.device_name, t.license_type, t.license_no,
                       t.expiry_date, t.next_inspect_date,
                       CASE WHEN t.expiry_date < CURRENT_DATE THEN 'expired' ELSE 'due_soon' END AS due_status
                  FROM device_license t
                 WHERE t.expiry_date IS NOT NULL
                   AND t.expiry_date <= CURRENT_DATE + (? * INTERVAL '1 day')
                """);
        sql.append(SoftDeleteSupport.notDeletedClause(jdbc, "device_license", "t"));
        List<Object> args = new ArrayList<>();
        args.add(days);
        if (deviceId != null) {
            sql.append(" AND t.device_id = ?::uuid ");
            args.add(deviceId);
        }
        sql.append(" ORDER BY t.expiry_date ASC NULLS LAST, t.device_code ");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    private List<Map<String, Object>> listTrainings(int days, UUID deviceId) {
        StringBuilder sql = new StringBuilder("""
                SELECT t.id, t.device_id, t.device_code, t.device_name, t.user_name, t.cert_name, t.cert_no,
                       t.expiry_date,
                       CASE WHEN t.expiry_date < CURRENT_DATE THEN 'expired' ELSE 'due_soon' END AS due_status
                  FROM device_training_auth t
                 WHERE t.expiry_date IS NOT NULL
                   AND t.expiry_date <= CURRENT_DATE + (? * INTERVAL '1 day')
                """);
        sql.append(SoftDeleteSupport.notDeletedClause(jdbc, "device_training_auth", "t"));
        List<Object> args = new ArrayList<>();
        args.add(days);
        if (deviceId != null) {
            sql.append(" AND t.device_id = ?::uuid ");
            args.add(deviceId);
        }
        sql.append(" ORDER BY t.expiry_date ASC NULLS LAST, t.device_code ");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    private static String buildMessage(List<Map<String, Object>> licenses, List<Map<String, Object>> trainings) {
        if (licenses.isEmpty() && trainings.isEmpty()) return "";
        List<String> parts = new ArrayList<>();
        if (!licenses.isEmpty()) {
            parts.add("证照到期 " + licenses.size() + " 项");
        }
        if (!trainings.isEmpty()) {
            parts.add("培训授权到期 " + trainings.size() + " 项");
        }
        return "该设备存在" + String.join("、", parts) + "，请关注后继续办理。";
    }
}
