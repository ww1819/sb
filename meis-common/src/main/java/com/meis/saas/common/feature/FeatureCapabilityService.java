package com.meis.saas.common.feature;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * PLT-HW-OPT-01：租户能力开关（sys_config feature.*.enabled）。
 * 关闭仅隐藏入口/降级业务路径，不删库表。
 */
@Service
@RequiredArgsConstructor
public class FeatureCapabilityService {
    public static final String LOCK = "lock";
    public static final String POWER = "power";
    public static final String FIN_SYNC = "fin_sync";

    private static final Map<String, String> KEYS = Map.of(
            LOCK, "feature.lock.enabled",
            POWER, "feature.power.enabled",
            FIN_SYNC, "feature.fin_sync.enabled"
    );

    /** 关闭某能力时需从有效菜单中剔除的 menu_code（含子模块）。 */
    private static final Map<String, Set<String>> MENU_CODES = Map.of(
            LOCK, Set.of("shared_lock", "shared_unmanned"),
            POWER, Set.of("mod_power", "power_station", "power_tag", "power_status", "power_stats", "power_record"),
            FIN_SYNC, Set.of("asset_finance_sync")
    );

    private final JdbcTemplate jdbc;

    public boolean isEnabled(String feature) {
        String key = KEYS.get(feature);
        if (key == null) return true;
        try {
            var rows = jdbc.queryForList(
                    "SELECT config_value FROM sys_config WHERE config_key = ? LIMIT 1", key);
            if (rows.isEmpty()) return true; // 未配置默认开启（种子会写入；缺省不挡业务）
            return truthy(rows.get(0).get("config_value"));
        } catch (Exception e) {
            return true;
        }
    }

    public Map<String, Boolean> snapshot() {
        Map<String, Boolean> out = new LinkedHashMap<>();
        out.put(LOCK, isEnabled(LOCK));
        out.put(POWER, isEnabled(POWER));
        out.put(FIN_SYNC, isEnabled(FIN_SYNC));
        return out;
    }

    /** 当前应隐藏的 menu_code 集合。 */
    public Set<String> hiddenMenuCodes() {
        Set<String> hide = new HashSet<>();
        for (var e : MENU_CODES.entrySet()) {
            if (!isEnabled(e.getKey())) hide.addAll(e.getValue());
        }
        return hide;
    }

    /**
     * 在组装导航树前剔除禁用能力对应的 menu_code。
     * 调用方须先将 {@code *} 展开为具体菜单码，再调用本方法（勿带着 {@code *} 进 {@code MenuService}）。
     */
    public List<String> filterMenuCodes(List<String> menus) {
        if (menus == null || menus.isEmpty()) return menus;
        Set<String> hide = hiddenMenuCodes();
        if (hide.isEmpty()) return menus;
        return menus.stream()
                .filter(c -> c != null && !"*".equals(c) && !hide.contains(c))
                .toList();
    }

    public void requireEnabled(String feature, String label) {
        if (!isEnabled(feature)) {
            throw new com.meis.saas.common.exception.BizException(403,
                    (label != null ? label : feature) + "能力未启用（租户开关关闭）");
        }
    }

    private static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        String s = v.toString().trim();
        if (s.isEmpty()) return false;
        return "true".equalsIgnoreCase(s) || "1".equals(s) || "yes".equalsIgnoreCase(s)
                || "on".equalsIgnoreCase(s) || "y".equalsIgnoreCase(s);
    }
}
