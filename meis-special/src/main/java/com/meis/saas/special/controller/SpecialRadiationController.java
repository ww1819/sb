package com.meis.saas.special.controller;

import com.meis.saas.common.audit.OperationLog;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.FilterCsvSupport;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import com.meis.saas.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/special/radiation")
@RequiredArgsConstructor
public class SpecialRadiationController {
    private final JdbcTemplate jdbc;

    /** SPC-UI-02：编码/名称/科室/特种类型/许可证到期筛选 */
    @GetMapping("/page")
    public Result<PageResult<Map<String, Object>>> page(PageQuery query,
            @RequestParam(required = false) String specialType,
            @RequestParam(required = false) String special_type,
            @RequestParam(required = false) Boolean expiringOnly,
            @RequestParam(required = false) String device_code,
            @RequestParam(required = false) String device_name,
            @RequestParam(required = false) String dept_id,
            @RequestParam(required = false) String license_no,
            @RequestParam(required = false) String license_expiry_dateFrom,
            @RequestParam(required = false) String license_expiry_dateTo) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, "special_device", "s"));
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            where.append(" AND (s.device_code ILIKE ? OR s.device_name ILIKE ? OR s.license_no ILIKE ?) ");
            String kw = "%" + query.getKeyword().trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        if (device_code != null && !device_code.isBlank()) {
            where.append(" AND s.device_code ILIKE ? ");
            args.add("%" + device_code.trim() + "%");
        }
        if (device_name != null && !device_name.isBlank()) {
            where.append(" AND s.device_name ILIKE ? ");
            args.add("%" + device_name.trim() + "%");
        }
        if (license_no != null && !license_no.isBlank()) {
            where.append(" AND s.license_no ILIKE ? ");
            args.add("%" + license_no.trim() + "%");
        }
        FilterCsvSupport.appendUuidIn(where, args, "d.dept_id", dept_id);
        String typeCsv = (special_type != null && !special_type.isBlank()) ? special_type : specialType;
        FilterCsvSupport.appendStrIn(where, args, "s.special_type", typeCsv);
        if (license_expiry_dateFrom != null && !license_expiry_dateFrom.isBlank()) {
            where.append(" AND s.license_expiry_date >= ?::date ");
            args.add(license_expiry_dateFrom.trim());
        }
        if (license_expiry_dateTo != null && !license_expiry_dateTo.isBlank()) {
            where.append(" AND s.license_expiry_date <= ?::date ");
            args.add(license_expiry_dateTo.trim());
        }
        if (Boolean.TRUE.equals(expiringOnly)) {
            where.append(" AND s.license_expiry_date IS NOT NULL AND s.license_expiry_date <= CURRENT_DATE + INTERVAL '30 days' ");
        }
        DataScopeHelper.append(where, args, jdbc, "s.created_by",
                "(SELECT dept_id FROM medical_device md WHERE md.id = s.device_id)");
        String from = """
            FROM special_device s
            LEFT JOIN medical_device d ON d.id = s.device_id
            LEFT JOIN department dept ON dept.id = d.dept_id
            """;
        long total = jdbc.queryForObject("SELECT COUNT(*) " + from + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList(
                "SELECT s.*, dept.dept_name " + from + where
                        + " ORDER BY s.license_expiry_date NULLS LAST, s.device_code LIMIT ? OFFSET ?",
                pageArgs.toArray());
        return Result.ok(PageResult.of(rows, total, query.getPage(), query.getSize()));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> get(@PathVariable UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM special_device WHERE id = ?::uuid "
                        + SoftDeleteSupport.notDeletedClause(jdbc, "special_device", null), id);
        if (rows.isEmpty()) throw new BizException(404, "not found");
        return Result.ok(rows.get(0));
    }

    @PostMapping
    @Transactional
    @OperationLog(module = "special", description = "登记特种设备")
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        boolean hasId = body.containsKey("id") && body.get("id") != null;
        UUID id = hasId ? UUID.fromString(body.get("id").toString()) : UUID.randomUUID();
        fillDeviceSnapshot(body);
        boolean exists = hasId && !jdbc.queryForList(
                "SELECT 1 FROM special_device WHERE id = ?::uuid "
                        + SoftDeleteSupport.notDeletedClause(jdbc, "special_device", null), id).isEmpty();
        if (exists) {
            jdbc.update("""
                UPDATE special_device SET special_type=?, license_no=?, license_expiry_date=?,
                operator_cert_required=?, safety_measures=?, last_inspection_date=?, next_inspection_date=?,
                remark=?, updated_at=NOW(), updated_by=?::uuid WHERE id=?::uuid
                """, body.get("special_type"), body.get("license_no"), body.get("license_expiry_date"),
                    body.get("operator_cert_required"), body.get("safety_measures"),
                    body.get("last_inspection_date"), body.get("next_inspection_date"),
                    body.get("remark"), SoftDeleteSupport.currentUserId(), id);
            SoftDeleteSupport.applyChannels(jdbc, "special_device", id, body, "update_channel");
            return get(id);
        }
        SoftDeleteSupport.applyInsertAudit(jdbc, "special_device", body);
        var softDeletedId = SoftDeleteSupport.findSoftDeletedId(jdbc, "special_device", body);
        if (softDeletedId.isPresent()) {
            id = UUID.fromString(softDeletedId.get());
            jdbc.update("""
                UPDATE special_device SET device_id=?::uuid, device_code=?, device_name=?, special_type=?, license_no=?,
                license_expiry_date=?, operator_cert_required=?, safety_measures=?, last_inspection_date=?,
                next_inspection_date=?, remark=?,
                is_deleted=0, deleted_at=NULL, deleted_by=NULL, updated_at=NOW(), updated_by=?::uuid
                WHERE id=?::uuid
                """, body.get("device_id"), body.get("device_code"), body.get("device_name"),
                    body.getOrDefault("special_type", "radiation"), body.get("license_no"),
                    body.get("license_expiry_date"), body.getOrDefault("operator_cert_required", true),
                    body.get("safety_measures"), body.get("last_inspection_date"),
                    body.get("next_inspection_date"), body.get("remark"),
                    SoftDeleteSupport.currentUserId(), id);
        } else {
            jdbc.update("""
                INSERT INTO special_device (id, device_id, device_code, device_name, special_type, license_no,
                license_expiry_date, operator_cert_required, safety_measures, last_inspection_date,
                next_inspection_date, remark, created_by, is_deleted)
                VALUES (?::uuid,?::uuid,?,?,?,?,?,?,?,?,?,?,?::uuid,?)
                """, id, body.get("device_id"), body.get("device_code"), body.get("device_name"),
                    body.getOrDefault("special_type", "radiation"), body.get("license_no"),
                    body.get("license_expiry_date"), body.getOrDefault("operator_cert_required", true),
                    body.get("safety_measures"), body.get("last_inspection_date"),
                    body.get("next_inspection_date"), body.get("remark"),
                    SoftDeleteSupport.currentUserId(), 0);
        }
        SoftDeleteSupport.applyChannels(jdbc, "special_device", id, body, "create_channel");
        return get(id);
    }

    private void fillDeviceSnapshot(Map<String, Object> body) {
        if (body.get("device_id") == null) return;
        var devices = jdbc.queryForList(
                "SELECT device_code, device_name FROM medical_device WHERE id = ?::uuid", body.get("device_id"));
        if (!devices.isEmpty()) {
            if (body.get("device_code") == null) body.put("device_code", devices.get(0).get("device_code"));
            if (body.get("device_name") == null) body.put("device_name", devices.get(0).get("device_name"));
        }
    }
}
