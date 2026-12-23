package com.meis.saas.common.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.meis.saas.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 实体级变更记录（附录 T）：字段 diff + 删/提交类精简快照。
 * 精简快照字段以 docs/meis-requirements.md 附录 T.5 为准，与 SNAPSHOT_FIELDS 保持同步。
 */
@Service
@RequiredArgsConstructor
public class EntityChangeLogService {
    public static final Set<String> TRACKED_TABLES = Set.of(
            "medical_device", "manufacturer", "supplier", "department", "sys_user", "repair_workorder",
            "campus", "building", "warehouse", "asset_category", "medical_device_category",
            "engineer", "fault_type_dict", "repair_process_type", "finance_category", "unit_dict", "sys_role",
            "device_warranty", "device_warranty_device",
            "device_license", "device_training_auth", "device_archive_file", "device_udi_history",
            "device_ownership_period", "device_location_period", "device_person_period", "device_part_replacement",
            "sys_user_dept_period", "sys_user_warehouse_period",
            "device_manage_dept_period", "device_status_period",
            "department_campus_period", "department_parent_period", "department_manager_period",
            "warehouse_campus_period", "warehouse_dept_period", "warehouse_manager_period",
            "device_accessory", "external_asset_disposition", "device_shared_period",
            "device_lifecycle_link", "purchase_biz_chain", "purchase_biz_attempt",
            "device_lock_pair", "device_lock_bind_period",
            "purchase_pre_device", "purchase_front_stage", "purchase_unit_slot",
            "benefit_mapping"
    );

    /** 附录 T.5：delete/submit/withdraw 精简快照字段（按实体） */
    public static final Map<String, List<String>> SNAPSHOT_FIELDS = Map.ofEntries(
            Map.entry("medical_device", List.of(
                    "device_code", "device_name", "common_name", "pinyin_code", "brand", "model", "serial_number",
                    "device_alt_code", "device_alt_code2", "rfid_epc",
                    "device_status", "risk_level", "dept_id", "campus_id",
                    "original_value", "enable_date", "is_active",
                    "udi_di", "udi_pi",
                    "asset_manager_user_id", "asset_manager_name",
                    "clinical_owner_user_id", "clinical_owner_name",
                    "receiver_user_id", "receiver_name",
                    "registration_no", "registration_cert_name", "registration_expiry",
                    "manufacturer_contact", "manufacturer_phone",
                    "expected_scrap_date", "planned_boot_hours", "planned_use_hours",
                    "is_special_equipment", "is_radiation_device", "is_sterilization_device", "is_research_device",
                    "ris_id", "lis_id", "voucher_no",
                    "eq_class", "criticality", "depreciation_method", "acquisition_mode",
                    "ip_address", "mac_address", "gs1_gtin", "lot_no", "energy_class")),
            Map.entry("manufacturer", List.of(
                    "manufacturer_code", "manufacturer_name", "pinyin_code", "country",
                    "is_domestic", "contact_person", "contact_phone", "contact_email", "is_active")),
            Map.entry("supplier", List.of(
                    "supplier_code", "supplier_name", "pinyin_code", "contact_person",
                    "contact_phone", "contact_email", "license_expiry",
                    "unified_social_credit_code", "is_authorized", "is_active")),
            Map.entry("department", List.of(
                    "dept_code", "dept_name", "pinyin_code", "campus_id", "parent_id", "manager_id",
                    "contact_email", "is_clinical", "sort_order", "is_active")),
            Map.entry("sys_user", List.of(
                    "username", "real_name", "employee_no", "phone", "email", "job_title",
                    "dept_id", "warehouse_id", "is_active", "is_repair_engineer", "permission_mode")),
            Map.entry("repair_workorder", List.of(
                    "wo_no", "device_id", "device_code", "device_name", "status", "urgency_level",
                    "fault_description", "reporter_id", "report_dept_id", "report_time",
                    "assigned_user_id", "repair_sub_status",
                    "sla_due_at", "cause_code", "vendor_ticket_no")),
            Map.entry("campus", List.of(
                    "campus_code", "campus_name", "address", "contact_phone", "is_active")),
            Map.entry("building", List.of(
                    "building_code", "building_name", "campus_id", "floor_count", "is_active")),
            Map.entry("warehouse", List.of(
                    "warehouse_code", "warehouse_name", "warehouse_type", "campus_id",
                    "dept_id", "manager_id", "address", "is_active")),
            Map.entry("asset_category", List.of(
                    "category_code", "category_name", "parent_id", "depreciation_years",
                    "residual_rate", "sort_order", "is_active")),
            Map.entry("medical_device_category", List.of(
                    "category_code", "category_name", "parent_code", "level", "sort_order", "is_active")),
            Map.entry("engineer", List.of(
                    "engineer_no", "real_name", "user_id", "specialty", "phone", "cert_expiry", "is_on_duty")),
            Map.entry("fault_type_dict", List.of(
                    "fault_code", "fault_name", "level", "is_active")),
            Map.entry("repair_process_type", List.of(
                    "type_code", "type_name", "sort_order", "is_active",
                    "can_add_parts", "can_engineer_add", "engineer_add_rule")),
            Map.entry("finance_category", List.of(
                    "finance_code", "finance_name", "parent_id", "account_subject",
                    "fund_source", "sort_order", "is_active")),
            Map.entry("unit_dict", List.of(
                    "unit_code", "unit_name", "unit_type", "sort_order", "is_active")),
            Map.entry("sys_role", List.of(
                    "role_code", "role_name", "description", "sort_order", "is_active")),
            Map.entry("device_warranty", List.of(
                    "supplier_id", "supplier_name", "start_date", "end_date", "total_amount",
                    "coverage_content", "coverage_type", "contact_person", "contact_phone",
                    "contract_id", "contract_code", "remark")),
            Map.entry("device_warranty_device", List.of(
                    "warranty_id", "device_id", "device_code", "device_name", "unit_price", "remark")),
            Map.entry("device_accessory", List.of(
                    "device_id", "device_code", "device_name", "accessory_name", "accessory_code",
                    "specification", "serial_number", "status",
                    "quantity", "unit_price", "purchase_date", "remark")),
            Map.entry("device_license", List.of(
                    "device_id", "device_code", "device_name", "license_type", "license_no",
                    "issue_date", "expiry_date", "next_inspect_date", "issuer_name",
                    "file_url", "file_name", "remark")),
            Map.entry("device_training_auth", List.of(
                    "device_id", "device_code", "device_name", "user_id", "user_name",
                    "cert_name", "cert_no", "trained_at", "expiry_date", "auth_scope",
                    "trainer_name", "file_url", "file_name", "remark")),
            Map.entry("device_archive_file", List.of(
                    "device_id", "device_code", "device_name", "archive_type", "title",
                    "file_url", "file_name", "file_size", "content_type", "version_no",
                    "sort_order", "rotate_angle", "source", "remark")),
            Map.entry("device_udi_history", List.of(
                    "device_id", "device_code", "device_name", "udi_di", "udi_pi",
                    "effective_from", "effective_to", "change_reason", "remark")),
            Map.entry("device_ownership_period", List.of(
                    "device_id", "device_code", "device_name", "campus_id", "campus_name",
                    "owner_type", "warehouse_id", "warehouse_name", "dept_id", "dept_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "source_biz_type", "source_biz_id", "source_biz_no",
                    "confirm_status", "remark")),
            Map.entry("device_location_period", List.of(
                    "device_id", "device_code", "device_name",
                    "location_floor", "room_number", "location_detail",
                    "building_id", "building_name", "campus_id", "campus_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "source_biz_type", "source_biz_id", "source_biz_no",
                    "confirm_status", "remark")),
            Map.entry("device_person_period", List.of(
                    "device_id", "device_code", "device_name",
                    "person_role", "user_id", "user_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "source_biz_type", "source_biz_id", "source_biz_no",
                    "confirm_status", "remark")),
            Map.entry("device_part_replacement", List.of(
                    "device_id", "device_code", "device_name",
                    "spare_part_id", "part_code", "part_name", "part_specification", "part_model",
                    "quantity", "unit_price", "total_price", "supplier_id", "supplier_name",
                    "replaced_at", "source_mode", "confirm_status", "remark")),
            Map.entry("benefit_mapping", List.of(
                    "device_id", "device_code", "device_name",
                    "his_item_code", "his_item_name", "charge_code", "charge_name",
                    "unit_price", "revenue_ratio", "effective_from", "effective_to",
                    "is_active", "change_reason", "remark")),
            Map.entry("external_asset_disposition", List.of(
                    "device_id", "device_code", "device_name",
                    "source_system", "external_ref", "disposition_type", "disposition_type_label",
                    "scrap_id", "scrap_no", "dept_id", "dept_name", "voucher_url",
                    "amount", "occurred_at", "sync_status", "sync_message", "remark")),
            Map.entry("device_shared_period", List.of(
                    "device_id", "device_code", "device_name",
                    "effective_from", "effective_to",
                    "shared_fee_mode", "shared_fee_time_unit", "shared_fee_unit_price",
                    "source_mode", "remark")),
            Map.entry("device_lifecycle_link", List.of(
                    "device_id", "device_code", "device_name",
                    "chain_id", "attempt_id", "link_type", "linked_at", "remark")),
            Map.entry("purchase_biz_chain", List.of(
                    "chain_no", "title", "plan_id", "dept_id", "status", "origin_chain_id", "remark")),
            Map.entry("purchase_biz_attempt", List.of(
                    "chain_id", "parent_attempt_id", "attempt_no", "fork_reason", "status", "result", "remark")),
            Map.entry("purchase_pre_device", List.of(
                    "pre_no", "acceptance_id", "acceptance_device_id", "contract_id", "plan_id", "chain_no",
                    "device_name", "specification", "brand", "model", "quantity", "unit_price",
                    "serial_number", "udi_code", "registration_no", "supplier_id", "supplier_name",
                    "status", "device_id", "remark")),
            Map.entry("purchase_unit_slot", List.of(
                    "slot_no", "chain_id", "chain_no", "plan_id", "plan_code", "plan_item_id",
                    "unit_seq", "intended_name", "status", "pre_device_id", "pre_no",
                    "device_id", "device_code", "device_name", "serial_number",
                    "origin_slot_id", "superseded_by_slot_id", "remark")),
            Map.entry("purchase_front_stage", List.of(
                    "stage_no", "stage", "chain_id", "chain_no", "plan_id", "plan_code",
                    "title", "summary", "result", "occurred_at", "estimated_amount",
                    "dept_id", "dept_name", "applicant_id", "applicant_name",
                    "chk_param_ok", "chk_site_ok", "chk_qualification_ok",
                    "utilization_check_note", "tco_precheck_note", "demo_level",
                    "expected_annual_volume", "equip_original_value",
                    "annual_operating_cost", "unit_service_cost", "payback_years",
                    "complementarity_note", "procurement_suggestion", "remark")),
            Map.entry("device_lock_pair", List.of(
                    "lock_pair_no", "host_code", "tag_code", "lock_name", "location_detail",
                    "device_id", "device_code", "device_name", "lock_status", "is_active",
                    "vendor_code", "hardware_enabled", "remark")),
            Map.entry("device_lock_bind_period", List.of(
                    "lock_pair_id", "lock_pair_no", "host_code",
                    "device_id", "device_code", "device_name",
                    "effective_from", "effective_to", "source_mode", "remark")),
            Map.entry("sys_user_dept_period", List.of(
                    "user_id", "username", "real_name",
                    "dept_id", "dept_code", "dept_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "confirm_status", "remark")),
            Map.entry("sys_user_warehouse_period", List.of(
                    "user_id", "username", "real_name",
                    "warehouse_id", "warehouse_code", "warehouse_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "confirm_status", "remark")),
            Map.entry("device_manage_dept_period", List.of(
                    "device_id", "device_code", "device_name",
                    "manage_dept_id", "manage_dept_code", "manage_dept_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "confirm_status", "remark")),
            Map.entry("device_status_period", List.of(
                    "device_id", "device_code", "device_name", "device_status",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "confirm_status", "remark")),
            Map.entry("department_campus_period", List.of(
                    "dept_id", "dept_code", "dept_name", "campus_id", "campus_code", "campus_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "confirm_status", "remark")),
            Map.entry("department_parent_period", List.of(
                    "dept_id", "dept_code", "dept_name", "parent_id", "parent_code", "parent_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "confirm_status", "remark")),
            Map.entry("department_manager_period", List.of(
                    "dept_id", "dept_code", "dept_name", "manager_id", "manager_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "confirm_status", "remark")),
            Map.entry("warehouse_campus_period", List.of(
                    "warehouse_id", "warehouse_code", "warehouse_name", "campus_id", "campus_code", "campus_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "confirm_status", "remark")),
            Map.entry("warehouse_dept_period", List.of(
                    "warehouse_id", "warehouse_code", "warehouse_name", "dept_id", "dept_code", "dept_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "confirm_status", "remark")),
            Map.entry("warehouse_manager_period", List.of(
                    "warehouse_id", "warehouse_code", "warehouse_name", "manager_id", "manager_name",
                    "effective_from", "effective_to", "change_reason", "source_mode",
                    "confirm_status", "remark"))
    );

    private static final Set<String> SENSITIVE = Set.of(
            "password", "password_hash", "salt", "token", "access_token", "refresh_token",
            "secret", "api_key", "credential"
    );

    private static final Set<String> SKIP_COMPARE = Set.of(
            "updated_at", "updated_by", "created_at", "created_by",
            "deleted_at", "deleted_by", "is_deleted",
            "extension_data", "manual_files", "certificate_files",
            "qr_code_url", "row_version", "permissions"
    );

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public boolean tracks(String entityType) {
        return entityType != null && TRACKED_TABLES.contains(entityType);
    }

    public void recordCreate(String entityType, Object entityId, Map<String, Object> after) {
        recordCreate(entityType, entityId, after, null);
    }

    public void recordCreate(String entityType, Object entityId, Map<String, Object> after, String client) {
        if (!tracks(entityType)) return;
        List<Map<String, Object>> fields = diff(null, sanitize(after));
        // PLT-SNAP-01：主数据 create 亦落精简快照（附录 T.5）
        Map<String, Object> snap = compactSnapshot(entityType, sanitize(after));
        write(entityType, entityId, "create", fields, snap, null, client);
    }

    public void recordUpdate(String entityType, Object entityId,
                             Map<String, Object> before, Map<String, Object> after) {
        recordUpdate(entityType, entityId, before, after, null);
    }

    public void recordUpdate(String entityType, Object entityId,
                             Map<String, Object> before, Map<String, Object> after, String client) {
        if (!tracks(entityType)) return;
        List<Map<String, Object>> fields = diff(sanitize(before), sanitize(after));
        if (fields.isEmpty()) return;
        // PLT-SNAP-01：主数据 update 亦落精简快照（改后态）
        Map<String, Object> snap = compactSnapshot(entityType, sanitize(after));
        write(entityType, entityId, "update", fields, snap, null, client);
    }

    public void recordDelete(String entityType, Object entityId, Map<String, Object> before) {
        recordDelete(entityType, entityId, before, null);
    }

    public void recordDelete(String entityType, Object entityId, Map<String, Object> before, String client) {
        if (!tracks(entityType)) return;
        Map<String, Object> snap = compactSnapshot(entityType, sanitize(before));
        write(entityType, entityId, "delete", List.of(), snap, null, client);
    }

    /** submit / withdraw 等业务动作：diff + 精简快照 */
    public void recordAction(String entityType, Object entityId, String action,
                             Map<String, Object> before, Map<String, Object> after, String remark) {
        recordAction(entityType, entityId, action, before, after, remark, null);
    }

    public void recordAction(String entityType, Object entityId, String action,
                             Map<String, Object> before, Map<String, Object> after, String remark, String client) {
        if (!tracks(entityType)) return;
        List<Map<String, Object>> fields = diff(sanitize(before), sanitize(after));
        Map<String, Object> snap = compactSnapshot(entityType, sanitize(after != null ? after : before));
        write(entityType, entityId, action, fields, snap, remark, client);
    }

    public Map<String, Object> loadRow(String table, Object id) {
        if (id == null || String.valueOf(id).isBlank()) return null;
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM " + table + " WHERE id = ?::uuid", id);
        return rows.isEmpty() ? null : new LinkedHashMap<>(rows.get(0));
    }

    private void write(String entityType, Object entityId, String action,
                       List<Map<String, Object>> changedFields,
                       Map<String, Object> snapshot, String remark, String client) {
        try {
            if ("public".equals(TenantContext.getSchemaName())) return;
            String userId = TenantContext.getUserId();
            String operatorName = null;
            if (userId != null && !userId.isBlank()) {
                List<Map<String, Object>> u = jdbc.queryForList(
                        "SELECT COALESCE(real_name, username) AS name FROM sys_user WHERE id = ?::uuid", userId);
                if (!u.isEmpty()) operatorName = String.valueOf(u.get(0).get("name"));
            }
            String channel = com.meis.saas.common.ops.OpsClientChannel.normalize(client);
            String wxOpenid = resolveOperatorWxOpenid(userId);
            var cols = com.meis.saas.common.persistence.TableColumnCache.columns(jdbc, "sys_entity_change_log");
            List<String> colNames = new ArrayList<>(List.of(
                    "id", "entity_type", "entity_id", "action", "changed_fields", "snapshot_json",
                    "operator_id", "operator_name", "remark"));
            List<Object> vals = new ArrayList<>();
            vals.add(UUID.randomUUID());
            vals.add(entityType);
            vals.add(String.valueOf(entityId));
            vals.add(action);
            vals.add(mapper.writeValueAsString(changedFields != null ? changedFields : List.of()));
            vals.add(snapshot == null ? null : mapper.writeValueAsString(snapshot));
            vals.add(userId);
            vals.add(operatorName);
            vals.add(remark);
            if (cols.contains("client")) {
                colNames.add("client");
                vals.add(channel);
            }
            if (cols.contains("operator_wx_openid") && wxOpenid != null && !wxOpenid.isBlank()) {
                colNames.add("operator_wx_openid");
                vals.add(wxOpenid);
            }
            String appPlatform = com.meis.saas.common.ops.AppPlatformContext.resolveForClient(channel, null);
            if (cols.contains("app_platform") && appPlatform != null) {
                colNames.add("app_platform");
                vals.add(appPlatform);
            }
            String placeholders = colNames.stream().map(c -> switch (c) {
                case "id", "entity_id", "operator_id" -> "?::uuid";
                case "changed_fields", "snapshot_json" -> "?::jsonb";
                default -> "?";
            }).reduce((a, b) -> a + ", " + b).orElse("?");
            jdbc.update("INSERT INTO sys_entity_change_log (" + String.join(", ", colNames)
                    + ") VALUES (" + placeholders + ")", vals.toArray());
        } catch (Exception ignored) {
            // 审计失败不阻断主业务
        }
    }

    /** 请求头优先，否则取用户当前有效微信绑定。 */
    private String resolveOperatorWxOpenid(String userId) {
        String fromHeader = com.meis.saas.common.ops.WxOperatorContext.getOpenid();
        if (fromHeader != null && !fromHeader.isBlank()) return fromHeader.trim();
        if (userId == null || userId.isBlank()) return null;
        try {
            var cols = com.meis.saas.common.persistence.TableColumnCache.columns(jdbc, "sys_user_wx_bind");
            if (!cols.contains("wx_openid")) return null;
            List<Map<String, Object>> rows = jdbc.queryForList("""
                    SELECT wx_openid FROM sys_user_wx_bind
                    WHERE user_id = ?::uuid AND effective_to IS NULL
                      AND COALESCE(is_deleted, 0) = 0
                    ORDER BY effective_from DESC NULLS LAST LIMIT 1
                    """, userId);
            if (rows.isEmpty() || rows.get(0).get("wx_openid") == null) return null;
            return String.valueOf(rows.get(0).get("wx_openid"));
        } catch (Exception e) {
            return null;
        }
    }

    private Map<String, Object> sanitize(Map<String, Object> src) {
        if (src == null) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : src.entrySet()) {
            String k = e.getKey();
            if (k == null) continue;
            String lower = k.toLowerCase(Locale.ROOT);
            if (SENSITIVE.contains(lower) || lower.endsWith("_hash") || lower.contains("password")) continue;
            out.put(k, normalize(e.getValue()));
        }
        return out;
    }

    /** 按附录 T.5 白名单裁剪；未配置清单时回退为有限字段数兜底 */
    private Map<String, Object> compactSnapshot(String entityType, Map<String, Object> row) {
        if (row == null || row.isEmpty()) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        List<String> keys = SNAPSHOT_FIELDS.get(entityType);
        if (keys != null && !keys.isEmpty()) {
            for (String k : keys) {
                if (SKIP_COMPARE.contains(k) || !row.containsKey(k)) continue;
                out.put(k, row.get(k));
            }
            return out.isEmpty() ? null : out;
        }
        int n = 0;
        for (Map.Entry<String, Object> e : row.entrySet()) {
            if (SKIP_COMPARE.contains(e.getKey()) || "id".equals(e.getKey())) continue;
            out.put(e.getKey(), e.getValue());
            if (++n >= 40) break;
        }
        return out;
    }

    private List<Map<String, Object>> diff(Map<String, Object> before, Map<String, Object> after) {
        List<Map<String, Object>> changes = new ArrayList<>();
        if (after == null && before == null) return changes;
        if (before == null) {
            for (Map.Entry<String, Object> e : after.entrySet()) {
                if (SKIP_COMPARE.contains(e.getKey())) continue;
                if (isEmpty(e.getValue())) continue;
                changes.add(fieldChange(e.getKey(), null, e.getValue()));
            }
            return changes;
        }
        if (after == null) {
            for (Map.Entry<String, Object> e : before.entrySet()) {
                if (SKIP_COMPARE.contains(e.getKey())) continue;
                changes.add(fieldChange(e.getKey(), e.getValue(), null));
            }
            return changes;
        }
        Set<String> keys = new LinkedHashSet<>();
        keys.addAll(before.keySet());
        keys.addAll(after.keySet());
        for (String k : keys) {
            if (SKIP_COMPARE.contains(k)) continue;
            Object ov = before.get(k);
            Object nv = after.get(k);
            if (Objects.equals(stringify(ov), stringify(nv))) continue;
            changes.add(fieldChange(k, ov, nv));
        }
        return changes;
    }

    private Map<String, Object> fieldChange(String field, Object oldVal, Object newVal) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("field", field);
        m.put("label", field);
        m.put("oldValue", stringify(oldVal));
        m.put("newValue", stringify(newVal));
        return m;
    }

    private static Object normalize(Object v) {
        if (v == null) return null;
        if (v instanceof UUID u) return u.toString();
        if (v instanceof java.sql.Array || v instanceof byte[]) return String.valueOf(v);
        return v;
    }

    private static String stringify(Object v) {
        if (v == null) return null;
        if (v instanceof Boolean b) return b ? "true" : "false";
        if (v instanceof Number || v instanceof CharSequence) return String.valueOf(v);
        return String.valueOf(v);
    }

    private static boolean isEmpty(Object v) {
        return v == null || (v instanceof String s && s.isBlank());
    }
}
