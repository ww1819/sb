package com.meis.saas.common.excel;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.util.PinyinCodeUtil;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

/**
 * 可扩展的设备台账导入：标准列写入 medical_device，扩展列写入 extension_data JSONB。
 */
public final class MedicalDeviceImporter {
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final Set<String> UUID_COLUMNS = Set.of(
            "id", "category_id", "asset_category_id", "finance_category_id", "manufacturer_id", "supplier_id",
            "dept_id", "manage_dept_id", "campus_id", "building_id", "warehouse_id", "contract_id", "created_by", "updated_by"
    );
    /** 已建档设备导入更新忽略区间字段（AST-OWN-LOC-LOCK-01 / AST-MANAGE-DEPT-PERIOD-01 / AST-DEVICE-STATUS-PERIOD-01） */
    private static final Set<String> UPDATE_IGNORE_INTERVAL = Set.of(
            "dept_id", "manage_dept_id", "campus_id", "warehouse_id", "building_id",
            "location_floor", "room_number", "location_detail", "device_status"
    );
    private static final Set<String> DATE_COLUMNS = Set.of(
            "purchase_date", "acceptance_date", "enable_date", "production_date", "warranty_end_date",
            "last_calibration_date", "next_calibration_date", "service_expiry_date"
    );
    private static final Set<String> JSON_COLUMNS = Set.of("extension_data", "manual_files", "certificate_files");

    private MedicalDeviceImporter() {}

    public static ImportResult importRows(JdbcTemplate jdbc, List<Map<String, String>> rows, List<ImportFieldDef> fields) {
        ImportResult result = new ImportResult();
        Set<String> dbColumns = loadTableColumns(jdbc);
        ImportMasterDataResolver resolver = new ImportMasterDataResolver(jdbc);
        Map<String, ImportFieldDef> fieldByKey = new LinkedHashMap<>();
        for (ImportFieldDef f : fields) fieldByKey.put(f.getFieldKey(), f);

        int rowNum = 1;
        for (Map<String, String> raw : rows) {
            rowNum++;
            try {
                ImportFieldDef codeDef = fieldByKey.get("device_code");
                ImportFieldDef nameDef = fieldByKey.get("device_name");
                String code = ImportValueParser.require(raw.get("device_code"),
                        codeDef != null ? codeDef.getFieldLabel() : "资产编码");
                String name = ImportValueParser.require(raw.get("device_name"),
                        nameDef != null ? nameDef.getFieldLabel() : "资产名称");

                UUID id = UUID.randomUUID();
                Map<String, Object> extension = new LinkedHashMap<>();

                String brand = null, model = null, serialNumber = null, financialCode = null;
                String specification = null, registrationNo = null;
                String deviceStatus = "normal", riskLevel = null, remark = null;
                Double originalValue = null, netValue = null;
                String purchaseDate = null, acceptanceDate = null, enableDate = null, productionDate = null;
                String lastCalibrationDate = null;
                Integer serviceLifeYears = null, calibrationPeriodDays = null;
                Boolean active = true;
                UUID categoryId = null, manufacturerId = null, supplierId = null, deptId = null, campusId = null;
                UUID assetCategoryId = null, financeCategoryId = null, warehouseId = null;
                Boolean isMetrology = null, isMaintainDevice = null, isInspectionDevice = null;

                for (ImportFieldDef field : fields) {
                    String val = raw.get(field.getFieldKey());
                    if (val == null || val.isBlank()) continue;

                    if (field.isExtension()) {
                        extension.put(field.getFieldKey(), ImportValueParser.cast(field.getFieldType(), val));
                        continue;
                    }

                    switch (field.getFieldKey()) {
                        case "device_code", "device_name" -> { /* handled */ }
                        case "manufacturer_code", "manufacturer_name", "supplier_code", "supplier_name",
                             "dept_code", "dept_name" -> { /* resolved after loop */ }
                        case "brand" -> brand = ImportValueParser.blankToNull(val);
                        case "model" -> model = ImportValueParser.blankToNull(val);
                        case "specification" -> specification = ImportValueParser.blankToNull(val);
                        case "registration_no" -> registrationNo = ImportValueParser.blankToNull(val);
                        case "serial_number" -> serialNumber = ImportValueParser.blankToNull(val);
                        case "financial_code" -> financialCode = ImportValueParser.blankToNull(val);
                        case "category_code" -> categoryId = resolver.resolveCategoryByCode(val);
                        case "asset_category_code" -> assetCategoryId = resolver.resolveAssetCategoryByCode(val);
                        case "finance_category_code" -> financeCategoryId = resolver.resolveFinanceCategoryByCode(val);
                        case "warehouse_code" -> warehouseId = resolver.resolveWarehouseByCode(val);
                        case "campus_name" -> campusId = resolver.resolveCampusByName(val);
                        case "original_value" -> originalValue = ImportValueParser.parseDouble(val);
                        case "net_value" -> netValue = ImportValueParser.parseDouble(val);
                        case "device_status" -> deviceStatus = ImportValueParser.blankToNull(val);
                        case "risk_level" -> riskLevel = ImportValueParser.blankToNull(val);
                        case "purchase_date" -> purchaseDate = ImportValueParser.blankToNull(val);
                        case "acceptance_date" -> acceptanceDate = ImportValueParser.blankToNull(val);
                        case "enable_date" -> enableDate = ImportValueParser.blankToNull(val);
                        case "production_date" -> productionDate = ImportValueParser.blankToNull(val);
                        case "service_life_years" -> serviceLifeYears = ImportValueParser.parseInteger(val);
                        case "calibration_period_days" -> calibrationPeriodDays = ImportValueParser.parseInteger(val);
                        case "last_calibration_date" -> lastCalibrationDate = ImportValueParser.blankToNull(val);
                        case "remark" -> remark = ImportValueParser.blankToNull(val);
                        case "is_active" -> active = ImportValueParser.parseBoolean(val);
                        case "is_metrology" -> isMetrology = ImportValueParser.parseBoolean(val);
                        case "is_maintain_device" -> isMaintainDevice = ImportValueParser.parseBoolean(val);
                        case "is_inspection_device" -> isInspectionDevice = ImportValueParser.parseBoolean(val);
                        default -> {
                            String col = field.effectiveColumn();
                            if (col != null && isKnownColumn(col)) {
                                // 客户将标准字段映射到其他物理列（target_column）
                            } else {
                                extension.put(field.getFieldKey(), ImportValueParser.cast(field.getFieldType(), val));
                            }
                        }
                    }
                }

                manufacturerId = resolver.resolveManufacturer(
                        ImportValueParser.blankToNull(raw.get("manufacturer_code")),
                        ImportValueParser.blankToNull(raw.get("manufacturer_name")));
                supplierId = resolver.resolveSupplier(
                        ImportValueParser.blankToNull(raw.get("supplier_code")),
                        ImportValueParser.blankToNull(raw.get("supplier_name")));
                deptId = resolver.resolveDepartment(
                        ImportValueParser.blankToNull(raw.get("dept_code")),
                        ImportValueParser.blankToNull(raw.get("dept_name")));

                if (deviceStatus == null) deviceStatus = "normal";
                if (active == null) active = true;

                String nextCalibrationDate = DeviceDateCalculator.nextCalibrationDate(lastCalibrationDate, calibrationPeriodDays);
                var expiry = DeviceDateCalculator.resolveServiceExpiry(
                        enableDate, productionDate, acceptanceDate, purchaseDate,
                        java.time.LocalDate.now().toString(), serviceLifeYears,
                        DeviceDateCalculator.Mode.ENABLE_FIRST);
                String serviceExpiryDate = expiry == null ? null : expiry.expiryDate();
                String serviceExpiryBasis = expiry == null ? null : expiry.basis();
                if (expiry != null) {
                    remark = MedicalDeviceFieldHelper.upsertExpiryRemark(remark, expiry);
                }

                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", id);
                row.put("device_code", code);
                row.put("device_name", name);
                putValue(row, extension, dbColumns, "pinyin_code", PinyinCodeUtil.toShortCode(name));
                putValue(row, extension, dbColumns, "brand", brand);
                putValue(row, extension, dbColumns, "model", model);
                putValue(row, extension, dbColumns, "specification", specification);
                putValue(row, extension, dbColumns, "registration_no", registrationNo);
                putValue(row, extension, dbColumns, "serial_number", serialNumber);
                putValue(row, extension, dbColumns, "financial_code", financialCode);
                putValue(row, extension, dbColumns, "category_id", categoryId);
                putValue(row, extension, dbColumns, "asset_category_id", assetCategoryId);
                putValue(row, extension, dbColumns, "finance_category_id", financeCategoryId);
                putValue(row, extension, dbColumns, "warehouse_id", warehouseId);
                putValue(row, extension, dbColumns, "manufacturer_id", manufacturerId);
                putValue(row, extension, dbColumns, "supplier_id", supplierId);
                putValue(row, extension, dbColumns, "dept_id", deptId);
                putValue(row, extension, dbColumns, "campus_id", campusId);
                putValue(row, extension, dbColumns, "original_value", originalValue);
                putValue(row, extension, dbColumns, "net_value", netValue);
                putValue(row, extension, dbColumns, "device_status", deviceStatus);
                putValue(row, extension, dbColumns, "risk_level", riskLevel);
                putValue(row, extension, dbColumns, "purchase_date", purchaseDate);
                putValue(row, extension, dbColumns, "acceptance_date", acceptanceDate);
                putValue(row, extension, dbColumns, "enable_date", enableDate);
                putValue(row, extension, dbColumns, "production_date", productionDate);
                putValue(row, extension, dbColumns, "service_life_years", serviceLifeYears);
                putValue(row, extension, dbColumns, "calibration_period_days", calibrationPeriodDays);
                putValue(row, extension, dbColumns, "last_calibration_date", lastCalibrationDate);
                putValue(row, extension, dbColumns, "next_calibration_date", nextCalibrationDate);
                putValue(row, extension, dbColumns, "service_expiry_date", serviceExpiryDate);
                putValue(row, extension, dbColumns, "service_expiry_basis", serviceExpiryBasis);
                putValue(row, extension, dbColumns, "remark", remark);
                putValue(row, extension, dbColumns, "is_active", active);
                putValue(row, extension, dbColumns, "is_metrology", isMetrology);
                putValue(row, extension, dbColumns, "is_maintain_device", isMaintainDevice);
                putValue(row, extension, dbColumns, "is_inspection_device", isInspectionDevice);
                if (dbColumns.contains("extension_data")) {
                    row.put("extension_data", toJson(extension));
                }

                com.meis.saas.common.asset.SerialNumberSupport.applyNormalized(row);
                SoftDeleteSupport.applyInsertAudit(jdbc, "medical_device", row);
                UUID liveId = findLiveIdByCode(jdbc, code);
                var softDeletedId = SoftDeleteSupport.findSoftDeletedId(jdbc, "medical_device", row);
                if (liveId != null) {
                    com.meis.saas.common.asset.SerialNumberSupport.assertLedgerUnique(
                            jdbc, row.get("serial_number"), liveId);
                    updateRow(jdbc, liveId.toString(), row, dbColumns, true);
                    ensureStatusPeriod(jdbc, liveId);
                } else if (softDeletedId.isPresent()) {
                    String existingId = softDeletedId.get();
                    com.meis.saas.common.asset.SerialNumberSupport.assertLedgerUnique(
                            jdbc, row.get("serial_number"), UUID.fromString(existingId));
                    SoftDeleteSupport.prepareRestore(row, dbColumns);
                    updateRow(jdbc, existingId, row, dbColumns, false);
                    ensureStatusPeriod(jdbc, UUID.fromString(existingId));
                } else {
                    com.meis.saas.common.asset.SerialNumberSupport.assertLedgerUnique(
                            jdbc, row.get("serial_number"), null);
                    insertRow(jdbc, dbColumns, row);
                    Object insertedId = row.get("id");
                    if (insertedId != null) {
                        ensureStatusPeriod(jdbc, insertedId instanceof UUID u ? u : UUID.fromString(String.valueOf(insertedId)));
                    }
                }
                result.addSuccess();
            } catch (DataIntegrityViolationException e) {
                result.addError(rowNum, "资产编码重复或数据约束冲突");
            } catch (Exception e) {
                result.addError(rowNum, friendlyError(e));
            }
        }
        return result;
    }

    private static void putValue(Map<String, Object> row, Map<String, Object> extension,
                                 Set<String> dbColumns, String column, Object value) {
        if (value == null) return;
        if (dbColumns.contains(column)) {
            row.put(column, value);
        } else {
            extension.put(column, value);
        }
    }

    private static void ensureStatusPeriod(JdbcTemplate jdbc, UUID deviceId) {
        try {
            com.meis.saas.common.asset.DeviceStatusPeriodService.jdbcOnly(jdbc)
                    .ensureInitialPeriodIfMissing(deviceId);
        } catch (Exception ignored) {
        }
    }

    private static void insertRow(JdbcTemplate jdbc, Set<String> dbColumns, Map<String, Object> row) {
        List<String> cols = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            String col = entry.getKey();
            Object val = entry.getValue();
            if (!dbColumns.contains(col) || val == null) continue;
            cols.add(col);
            args.add(val);
        }
        if (cols.isEmpty()) {
            throw new IllegalStateException("没有可写入的字段");
        }
        String colSql = String.join(",", cols);
        String valSql = String.join(",", cols.stream().map(MedicalDeviceImporter::placeholder).toList());
        jdbc.update("INSERT INTO medical_device (" + colSql + ") VALUES (" + valSql + ")", args.toArray());
    }

    private static UUID findLiveIdByCode(JdbcTemplate jdbc, String code) {
        var rows = jdbc.queryForList(
                "SELECT id FROM medical_device WHERE device_code = ? AND COALESCE(is_deleted, 0) = 0 LIMIT 1",
                code);
        if (rows.isEmpty() || rows.get(0).get("id") == null) return null;
        Object id = rows.get(0).get("id");
        return id instanceof UUID u ? u : UUID.fromString(String.valueOf(id));
    }

    private static void updateRow(JdbcTemplate jdbc, String id, Map<String, Object> body, Set<String> dbColumns,
                                  boolean ignoreInterval) {
        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        body.forEach((k, v) -> {
            if (!dbColumns.contains(k) || SoftDeleteSupport.isUpdateSkipColumn(k)) return;
            if (ignoreInterval && UPDATE_IGNORE_INTERVAL.contains(k)) return;
            sets.add(k + " = " + placeholder(k));
            args.add(v);
        });
        SoftDeleteSupport.appendUpdateAuditSets(jdbc, dbColumns, sets, args);
        SoftDeleteSupport.appendUpdateChannel(jdbc, "medical_device", sets, args, "web");
        if (sets.isEmpty()) return;
        args.add(UUID.fromString(id));
        jdbc.update("UPDATE medical_device SET " + String.join(",", sets) + " WHERE id = ?::uuid", args.toArray());
    }

    private static String placeholder(String col) {
        if (UUID_COLUMNS.contains(col)) return "?::uuid";
        if (DATE_COLUMNS.contains(col)) return "?::date";
        if (JSON_COLUMNS.contains(col)) return "?::jsonb";
        return "?";
    }

    private static Set<String> loadTableColumns(JdbcTemplate jdbc) {
        List<String> cols = jdbc.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'medical_device'",
                String.class);
        return new HashSet<>(cols);
    }

    private static boolean isKnownColumn(String col) {
        return Set.of(
                "device_code", "device_name", "brand", "model", "specification", "registration_no", "serial_number",
                "financial_code", "original_value", "net_value", "device_status", "risk_level",
                "purchase_date", "acceptance_date", "enable_date", "production_date",
                "service_life_years", "calibration_period_days", "last_calibration_date",
                "next_calibration_date", "service_expiry_date",
                "remark", "is_active"
        ).contains(col);
    }

    private static String friendlyError(Exception e) {
        String msg = e.getMessage();
        if (msg != null && msg.contains("42703")) {
            return "数据库缺少台账扩展字段，请重启 meis-tenant 以执行 Flyway V15 迁移";
        }
        return msg != null ? msg : e.getClass().getSimpleName();
    }

    private static String toJson(Map<String, Object> map) throws JsonProcessingException {
        if (map.isEmpty()) return "{}";
        return JSON.writeValueAsString(map);
    }
}
