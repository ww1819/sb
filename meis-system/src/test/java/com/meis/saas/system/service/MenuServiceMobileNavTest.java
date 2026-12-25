package com.meis.saas.system.service;

import com.meis.saas.common.cache.MeisCacheProperties;
import com.meis.saas.common.cache.RedisJsonCache;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** MOB-14：Web 导航隐藏移动模块，授权树仍展示。 */
class MenuServiceMobileNavTest {

    @Test
    void tenantMenus_hidesMobileModuleAndCodes() {
        MenuService service = serviceWithMenus();
        List<Map<String, Object>> nav = service.tenantMenus("t1", List.of("*"));
        String dumped = nav.toString();
        assertTrue(dumped.contains("asset_device") || dumped.contains("资产") || dumped.contains("台账"));
        assertFalse(dumped.contains("mod_mobile"));
        assertFalse(dumped.contains("mob_device_lookup"));
        assertFalse(dumped.contains("移动端"));
    }

    @Test
    void permissionMenuTree_keepsMobileModule() {
        MenuService service = serviceWithMenus();
        List<Map<String, Object>> tree = service.permissionMenuTree("t1");
        String dumped = tree.toString();
        assertTrue(dumped.contains("mod_mobile"));
        assertTrue(dumped.contains("mob_device_lookup"));
    }

    private static MenuService serviceWithMenus() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(contains("sys_tenant_menu"), eq(String.class), any()))
                .thenReturn(List.of("mod_asset", "asset_device", "mod_mobile", "mob_device_lookup"));
        when(jdbc.queryForList(contains("FROM public.sys_menu"))).thenReturn(sampleMenus());
        MeisCacheProperties props = new MeisCacheProperties();
        props.setEnabled(false);
        RedisJsonCache cache = new RedisJsonCache(mock(StringRedisTemplate.class), props);
        return new MenuService(jdbc, cache, props);
    }

    private static List<Map<String, Object>> sampleMenus() {
        List<Map<String, Object>> menus = new ArrayList<>();
        menus.add(menu("mod_asset", null, "资产管理", "module", 1));
        menus.add(menu("asset_device", "mod_asset", "设备台账", "menu", 1));
        menus.add(menu("mod_mobile", null, "移动端", "module", 14));
        menus.add(menu("mob_device_lookup", "mod_mobile", "台账查询", "menu", 1));
        return menus;
    }

    private static Map<String, Object> menu(String code, String parent, String name, String type, int sort) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("menu_code", code);
        m.put("parent_code", parent);
        m.put("menu_name", name);
        m.put("menu_type", type);
        m.put("path", "menu".equals(type) ? "/" + code : null);
        m.put("sort_order", sort);
        m.put("is_active", true);
        return m;
    }
}
