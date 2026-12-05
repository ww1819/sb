package com.meis.saas.tenant.service;

import com.meis.saas.tenant.flyway.SchemaStructureVersionSupport;
import com.meis.saas.tenant.flyway.TenantSchemaMigrator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * PLT-SCHEMA-VER-01：结构版本查询与手动强制补全。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SchemaStructureService {

    private static final AtomicBoolean MANUAL_RUNNING = new AtomicBoolean(false);
    private static final AtomicReference<Map<String, Object>> LAST_MANUAL = new AtomicReference<>();

    private final JdbcTemplate jdbcTemplate;
    private final SchemaStructureVersionSupport versionSupport;
    private final TenantSchemaMigrator tenantSchemaMigrator;

    public Map<String, Object> status() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("backendVersion", versionSupport.backendVersion());
        List<Map<String, Object>> tenants = new ArrayList<>();
        for (Map<String, Object> t : listActiveTenants()) {
            String schema = String.valueOf(t.get("schema_name"));
            String code = String.valueOf(t.get("tenant_code"));
            tenants.add(versionSupport.statusRow(schema, code));
        }
        out.put("tenants", tenants);
        out.put("manualRunning", MANUAL_RUNNING.get());
        out.put("lastManual", LAST_MANUAL.get());
        return out;
    }

    public Map<String, Object> ensureManual(boolean force, String schemaOrNull, String operator) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (!MANUAL_RUNNING.compareAndSet(false, true)) {
            result.put("ok", false);
            result.put("busy", true);
            result.put("message", "结构补全正在进行中，请稍候");
            return result;
        }
        long t0 = System.currentTimeMillis();
        List<String> done = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        try {
            List<Map<String, Object>> targets = listActiveTenants();
            if (schemaOrNull != null && !schemaOrNull.isBlank()) {
                String want = schemaOrNull.trim();
                targets = targets.stream()
                        .filter(t -> want.equals(String.valueOf(t.get("schema_name")))
                                || want.equals(String.valueOf(t.get("tenant_code"))))
                        .toList();
                if (targets.isEmpty()) {
                    result.put("ok", false);
                    result.put("message", "未找到租户/schema: " + want);
                    return result;
                }
            }
            for (Map<String, Object> t : targets) {
                String schema = String.valueOf(t.get("schema_name"));
                String code = String.valueOf(t.get("tenant_code"));
                try {
                    if (!force && versionSupport.isStructureCurrent(schema)) {
                        skipped.add(code + "(" + schema + ")");
                        continue;
                    }
                    // force=true 强制 SchemaTableEnsuring；否则仅版本落后时补齐
                    tenantSchemaMigrator.migrate(schema, force, operator, "api");
                    done.add(code + "(" + schema + ")");
                } catch (Exception e) {
                    log.error("manual schema ensure failed {} {}: {}", code, schema, e.getMessage(), e);
                    failed.add(code + ": " + e.getMessage());
                }
            }
            result.put("ok", failed.isEmpty());
            result.put("force", force);
            result.put("backendVersion", versionSupport.backendVersion());
            result.put("ensured", done);
            result.put("skipped", skipped);
            result.put("failed", failed);
            result.put("elapsedMs", System.currentTimeMillis() - t0);
            result.put("message", failed.isEmpty()
                    ? ("结构补全完成：执行 " + done.size() + "，跳过 " + skipped.size())
                    : ("结构补全部分失败：" + failed));
            LAST_MANUAL.set(new LinkedHashMap<>(result));
            return result;
        } finally {
            MANUAL_RUNNING.set(false);
        }
    }

    private List<Map<String, Object>> listActiveTenants() {
        return jdbcTemplate.queryForList(
                "SELECT tenant_code, schema_name FROM public.sys_tenant WHERE status = 'active' ORDER BY tenant_code");
    }
}
