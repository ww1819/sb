package com.meis.saas.tenant.flyway;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * PLT-SCHEMA-VER-01：后端结构版本 ↔ 各租户 {@code sys_config} applied 比对。
 */
@Slf4j
@Component
public class SchemaStructureVersionSupport {

    public static final String CONFIG_KEY_APPLIED = "meis.schema.structure.applied_version";
    public static final String CONFIG_KEY_LAST_RUN = "meis.schema.structure.last_run";
    public static final String PROP_KEY = "meis.schema.structure-version";

    private final JdbcTemplate jdbc;

    @Value("${meis.schema.structure-version:}")
    private String configuredVersion;

    public SchemaStructureVersionSupport(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String backendVersion() {
        if (configuredVersion != null && !configuredVersion.isBlank()) {
            return configuredVersion.trim();
        }
        return loadFromClasspath();
    }

    public static String loadFromClasspath() {
        try {
            ClassPathResource res = new ClassPathResource("meis-schema-structure.properties");
            if (!res.exists()) {
                return "1";
            }
            Properties p = new Properties();
            try (InputStream in = res.getInputStream()) {
                p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
            String v = p.getProperty(PROP_KEY, "1");
            return (v == null || v.isBlank()) ? "1" : v.trim();
        } catch (Exception e) {
            return "1";
        }
    }

    public String readAppliedVersion(String schemaName) {
        validateSchema(schemaName);
        if (!tableExists(schemaName, "sys_config")) {
            return null;
        }
        try {
            String previous = jdbc.queryForObject("SHOW search_path", String.class);
            jdbc.execute("SET search_path TO " + schemaName + ", public");
            try {
                var list = jdbc.queryForList(
                        "SELECT config_value FROM sys_config WHERE config_key = ? LIMIT 1",
                        CONFIG_KEY_APPLIED);
                if (list.isEmpty() || list.get(0).get("config_value") == null) {
                    return null;
                }
                String v = list.get(0).get("config_value").toString().trim();
                return v.isEmpty() ? null : v;
            } finally {
                restorePath(previous);
            }
        } catch (Exception e) {
            log.debug("read applied version {}: {}", schemaName, e.getMessage());
            return null;
        }
    }

    public boolean isStructureCurrent(String schemaName) {
        String backend = backendVersion();
        String applied = readAppliedVersion(schemaName);
        if (applied == null) {
            return false;
        }
        if (!applied.equals(backend)) {
            if (compareVersionLabel(backend, applied) < 0) {
                log.warn("Schema {}: applied_version={} is ahead of backend={}, will not auto-downgrade",
                        schemaName, applied, backend);
            }
            return false;
        }
        return true;
    }

    public void writeAppliedVersion(String schemaName, String operator, String channel) {
        validateSchema(schemaName);
        String backend = backendVersion();
        String now = OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        String previous = jdbc.queryForObject("SHOW search_path", String.class);
        jdbc.execute("SET search_path TO " + schemaName + ", public");
        try {
            if (!tableExists(schemaName, "sys_config")) {
                log.warn("Schema {}: sys_config missing, skip writing structure version", schemaName);
                return;
            }
            upsertConfig(CONFIG_KEY_APPLIED, backend, "租户库结构版本（PLT-SCHEMA-VER-01）");
            String runMeta = "at=" + now
                    + (operator != null && !operator.isBlank() ? ";by=" + operator : "")
                    + (channel != null && !channel.isBlank() ? ";channel=" + channel : "");
            upsertConfig(CONFIG_KEY_LAST_RUN, runMeta, "最近一次结构补全");
            log.info("Schema {}: structure version applied={}", schemaName, backend);
        } finally {
            restorePath(previous);
        }
    }

    public Map<String, Object> statusRow(String schemaName, String tenantCode) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("tenantCode", tenantCode);
        row.put("schemaName", schemaName);
        String backend = backendVersion();
        String applied = readAppliedVersion(schemaName);
        row.put("backendVersion", backend);
        row.put("appliedVersion", applied);
        row.put("current", backend.equals(applied));
        row.put("needsEnsure", applied == null || !backend.equals(applied));
        return row;
    }

    private void upsertConfig(String key, String value, String description) {
        Integer cnt = jdbc.queryForObject(
                "SELECT COUNT(1) FROM sys_config WHERE config_key = ?", Integer.class, key);
        if (cnt != null && cnt > 0) {
            jdbc.update(
                    "UPDATE sys_config SET config_value = ?, updated_at = CURRENT_TIMESTAMP WHERE config_key = ?",
                    value, key);
        } else {
            jdbc.update(
                    "INSERT INTO sys_config (config_key, config_value, config_type, description, is_system) "
                            + "VALUES (?, ?, 'string', ?, TRUE)",
                    key, value, description);
        }
    }

    private boolean tableExists(String schema, String table) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(1) FROM information_schema.tables WHERE table_schema = ? AND table_name = ?",
                Integer.class, schema, table);
        return n != null && n > 0;
    }

    private void restorePath(String previous) {
        if (previous != null && !previous.isBlank()) {
            jdbc.execute("SET search_path TO " + previous);
        } else {
            jdbc.execute("SET search_path TO DEFAULT");
        }
    }

    private static void validateSchema(String schemaName) {
        if (schemaName == null || !schemaName.matches("^[a-zA-Z_][a-zA-Z0-9_]*$")) {
            throw new IllegalArgumentException("Invalid schema name: " + schemaName);
        }
    }

    /** 简单数字/点分比较；无法解析则按字符串不等处理（返回 0 以外依赖 equals）。 */
    static int compareVersionLabel(String a, String b) {
        try {
            String[] aa = a.split("\\.");
            String[] bb = b.split("\\.");
            int n = Math.max(aa.length, bb.length);
            for (int i = 0; i < n; i++) {
                int x = i < aa.length ? Integer.parseInt(aa[i]) : 0;
                int y = i < bb.length ? Integer.parseInt(bb[i]) : 0;
                if (x != y) return Integer.compare(x, y);
            }
            return 0;
        } catch (Exception e) {
            return a.compareTo(b);
        }
    }
}
