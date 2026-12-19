package com.meis.saas.asset.service;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.persistence.TableColumnCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** TRACE-LINK：查看态仅投影 needs_formal_link，不自动 formal 落库。 */
class DeviceLifecycleServiceFormalHintTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void unlinkedContractChain_setsNeedsFormal_withoutInsert() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID contractId = UUID.fromString("a1000020-0000-4000-8000-000000000050");
        UUID chainId = UUID.fromString("a1000020-0000-4000-8000-000000000030");
        AtomicBoolean wrote = new AtomicBoolean(false);

        TableColumnCache.invalidate();
        JdbcTemplate jdbc = Mockito.mock(JdbcTemplate.class, (InvocationOnMock inv) -> {
            String method = inv.getMethod().getName();
            if ("update".equals(method)) {
                wrote.set(true);
                return 1;
            }
            if ("queryForObject".equals(method)) {
                return "public";
            }
            if ("queryForList".equals(method)) {
                Object[] args = inv.getArguments();
                String sql = String.valueOf(args[0]);
                if (sql.contains("information_schema.columns")) {
                    return args.length >= 2 && args[1] instanceof Class
                            ? List.of("is_deleted")
                            : List.of();
                }
                if (sql.contains("FROM medical_device")) {
                    return List.of(Map.of(
                            "id", deviceId,
                            "device_code", "DEMO-HIST-004",
                            "device_name", "演示全链路设备（麻醉机）",
                            "contract_id", contractId
                    ));
                }
                if (sql.contains("FROM device_lifecycle_link")) {
                    return List.of();
                }
                if (sql.contains("FROM purchase_contract") && sql.contains("business_chain_no")) {
                    return List.of(Map.of("business_chain_no", "CH-DEMO-004"));
                }
                if (sql.contains("FROM purchase_biz_chain WHERE chain_no")) {
                    return List.of(Map.of("id", chainId));
                }
                if (sql.contains("FROM purchase_biz_chain WHERE id")
                        || sql.contains("SELECT chain_no FROM purchase_biz_chain")) {
                    return List.of(Map.of(
                            "id", chainId,
                            "chain_no", "CH-DEMO-004",
                            "plan_id", UUID.fromString("a1000020-0000-4000-8000-000000000010")
                    ));
                }
                return List.of();
            }
            return Mockito.RETURNS_DEFAULTS.answer(inv);
        });
        when(jdbc.queryForObject(eq("SELECT current_schema()"), eq(String.class))).thenReturn("public");
        when(jdbc.queryForList(contains("information_schema.columns"), eq(String.class), anyString()))
                .thenReturn(List.of("is_deleted"));

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        Map<String, Object> out = svc.lifecycle(deviceId);

        assertEquals(true, out.get("needs_formal_link"));
        assertEquals("CH-DEMO-004", out.get("discovered_chain_no"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) out.get("nodes");
        assertTrue(nodes.stream().anyMatch(n -> "discovered".equals(String.valueOf(n.get("result")))));
        assertTrue(nodes.stream().anyMatch(n -> "已发现尚未确认关联".equals(String.valueOf(n.get("resultLabel")))));
        assertTrue(nodes.stream().anyMatch(n -> String.valueOf(n.get("title")).startsWith("已发现尚未确认关联")));
        assertFalse(wrote.get(), "查看态不得 INSERT/UPDATE device_lifecycle_link");
    }
}
