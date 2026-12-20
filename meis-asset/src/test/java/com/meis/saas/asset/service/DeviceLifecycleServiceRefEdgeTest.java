package com.meis.saas.asset.service;

import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.persistence.TableColumnCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** AST-LC-PUR-FANOUT-01：申请确认按外键分到各链首组包。 */
class DeviceLifecycleServiceRefEdgeTest {

    private static final UUID DEVICE = UUID.fromString("a1000020-0000-4000-8000-000000000001");
    private static final UUID PLAN = UUID.fromString("a1000020-0000-4000-8000-000000000010");
    private static final UUID OTHER_PLAN = UUID.fromString("a1000020-0000-4000-8000-000000000011");
    private static final UUID OLD_CHAIN = UUID.fromString("a1000020-0000-4000-8000-000000000031");
    private static final UUID NEW_CHAIN = UUID.fromString("a1000020-0000-4000-8000-000000000030");
    private static final UUID OTHER_CHAIN = UUID.fromString("a1000020-0000-4000-8000-000000000032");
    private static final UUID OLD_PACK = UUID.fromString("a1000030-0000-4000-8000-000000000001");
    private static final UUID NEW_PACK = UUID.fromString("a1000030-0000-4000-8000-000000000002");
    private static final UUID OTHER_PACK = UUID.fromString("a1000030-0000-4000-8000-000000000099");

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void applyConfirm_fansOutToEachTracedChainFirstPack_andRestartsFromPrev() {
        JdbcTemplate jdbc = mockLifecycleJdbc(true);
        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        @SuppressWarnings("unchecked")
        Map<String, Object> payload = svc.lifecycle(DEVICE);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) payload.get("nodes");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> edges = (List<Map<String, Object>>) payload.get("edges");

        Map<String, Object> apply = nodes.stream()
                .filter(n -> "apply_confirm".equals(String.valueOf(n.get("stage"))))
                .findFirst()
                .orElseThrow();
        String applyKey = String.valueOf(apply.get("nodeKey"));
        List<Map<String, Object>> refApply = edges.stream()
                .filter(e -> "ref_apply".equals(String.valueOf(e.get("edgeType"))))
                .toList();
        assertEquals(2, refApply.size(), "同申请两条链都应从申请确认分出: " + edges);
        for (Map<String, Object> e : refApply) {
            assertEquals(applyKey, String.valueOf(e.get("fromKey")));
            String to = String.valueOf(e.get("toKey"));
            assertTrue(to.contains(OLD_PACK.toString()) || to.contains(NEW_PACK.toString()), to);
            assertFalse(to.contains(OTHER_PACK.toString()), "他申请组包不得误连: " + to);
        }
        assertTrue(edges.stream().anyMatch(e -> "restart_pack".equals(String.valueOf(e.get("edgeType")))),
                "须从原链组包/锁定连到新链首组包: " + edges);
        assertTrue(edges.stream().anyMatch(e -> "restart_bid".equals(String.valueOf(e.get("edgeType")))),
                "须从本链组包锁定连到再招起点: " + edges);
        assertTrue(edges.stream().noneMatch(e -> {
            String from = String.valueOf(e.get("fromKey"));
            return nodes.stream().anyMatch(n -> from.equals(String.valueOf(n.get("nodeKey")))
                    && Set.of("failed_bid", "rejected", "voided", "cancelled", "ended")
                    .contains(String.valueOf(n.get("result"))));
        }), "结束节点不得向外连出: " + edges);
    }

    @Test
    void unrelatedPlanChain_isNotGuessedByTime() {
        JdbcTemplate jdbc = mockLifecycleJdbc(true);
        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> edges = (List<Map<String, Object>>) svc.lifecycle(DEVICE).get("edges");
        boolean leaked = edges.stream().anyMatch(e ->
                "ref_apply".equals(String.valueOf(e.get("edgeType")))
                        && String.valueOf(e.get("toKey")).contains(OTHER_PACK.toString()));
        assertFalse(leaked, "禁止按时间把其他申请的组包接到本申请确认");
    }

    private JdbcTemplate mockLifecycleJdbc(boolean includeOtherPlan) {
        TableColumnCache.invalidate();
        JdbcTemplate jdbc = Mockito.mock(JdbcTemplate.class, (InvocationOnMock inv) -> {
            String method = inv.getMethod().getName();
            if ("queryForObject".equals(method)) {
                Object[] args = inv.getArguments();
                if (args.length >= 1 && String.valueOf(args[0]).contains("current_schema")) {
                    return "public";
                }
                return null;
            }
            if ("queryForList".equals(method)) {
                Object[] args = inv.getArguments();
                String sql = String.valueOf(args[0]);
                if (sql.contains("information_schema.columns")) {
                    if (args.length >= 2 && args[1] instanceof Class) {
                        return List.of("is_deleted", "overall_result");
                    }
                    return List.of(Map.of("column_name", "is_deleted"));
                }
                if (sql.contains("information_schema.tables")) {
                    return List.of(Map.of("ok", 1));
                }
                return rowsFor(sql, args, includeOtherPlan);
            }
            if ("update".equals(method)) {
                return 0;
            }
            return Mockito.RETURNS_DEFAULTS.answer(inv);
        });
        when(jdbc.queryForList(contains("information_schema.columns"), eq(String.class), anyString()))
                .thenReturn(List.of("is_deleted", "overall_result"));
        when(jdbc.queryForObject(eq("SELECT current_schema()"), eq(String.class))).thenReturn("public");
        return jdbc;
    }

    private List<Map<String, Object>> rowsFor(String sql, Object[] args, boolean includeOtherPlan) {
        UUID arg1 = uuidArg(args, 1);
        UUID arg2 = uuidArg(args, 2);
        if (sql.contains("FROM medical_device")) {
            return List.of(Map.of(
                    "id", DEVICE,
                    "device_code", "DEMO-HIST-004",
                    "device_name", "演示全链路设备（麻醉机）"
            ));
        }
        if (sql.contains("FROM device_lifecycle_link")) {
            List<Map<String, Object>> links = new ArrayList<>();
            links.add(link(NEW_CHAIN, "CH-DEMO-004", "formal"));
            links.add(link(OLD_CHAIN, "CH-DEMO-004-OLD", "backfill"));
            if (includeOtherPlan) {
                links.add(link(OTHER_CHAIN, "CH-OTHER-001", "backfill"));
            }
            return links;
        }
        if (sql.contains("FROM purchase_biz_chain") && sql.contains("origin_chain_id IS NOT NULL")) {
            return List.of(Map.of("id", NEW_CHAIN, "origin_chain_id", OLD_CHAIN));
        }
        if (sql.contains("FROM purchase_biz_chain WHERE id")) {
            if (OLD_CHAIN.equals(arg1)) {
                return List.of(chain(OLD_CHAIN, "CH-DEMO-004-OLD", PLAN, null, "cancelled"));
            }
            if (NEW_CHAIN.equals(arg1)) {
                return List.of(chain(NEW_CHAIN, "CH-DEMO-004", PLAN, OLD_CHAIN, "closed"));
            }
            if (OTHER_CHAIN.equals(arg1)) {
                return List.of(chain(OTHER_CHAIN, "CH-OTHER-001", OTHER_PLAN, null, "open"));
            }
            return List.of();
        }
        if (sql.contains("FROM purchase_plan WHERE id")) {
            UUID planId = arg1;
            String code = PLAN.equals(planId) ? "PP-DEMO-LC-004" : "PP-OTHER-001";
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("id", planId);
            p.put("plan_code", code);
            p.put("approval_status", "approved");
            p.put("apply_confirm_status", "confirmed");
            p.put("created_at", "2025-03-01 09:00:00");
            p.put("confirmed_at", PLAN.equals(planId) ? "2025-03-20 10:00:00" : "2025-03-20 10:05:00");
            return List.of(p);
        }
        if (sql.contains("FROM purchase_plan WHERE plan_code")) {
            return List.of(Map.of("id", PLAN));
        }
        if (sql.contains("FROM purchase_package WHERE chain_id") || sql.contains("FROM purchase_package WHERE chain_id =")) {
            if (OLD_CHAIN.equals(arg1)) {
                return List.of(pack(OLD_PACK, "PKG-DEMO-004-OLD", "2025-04-01 09:00:00"));
            }
            if (NEW_CHAIN.equals(arg1)) {
                return List.of(pack(NEW_PACK, "PKG-DEMO-004", "2025-05-01 09:00:00"));
            }
            if (OTHER_CHAIN.equals(arg1)) {
                return List.of(pack(OTHER_PACK, "PKG-OTHER-001", "2025-04-01 09:30:00"));
            }
        }
        if (sql.contains("FROM purchase_package p") && sql.contains("purchase_package_item")) {
            UUID chainId = arg1;
            UUID planId = arg2;
            if (PLAN.equals(planId) && (OLD_CHAIN.equals(chainId) || NEW_CHAIN.equals(chainId))) {
                return List.of(Map.of("ok", 1));
            }
            return List.of();
        }
        if (sql.contains("FROM purchase_biz_attempt")) {
            if (OLD_CHAIN.equals(arg1)) {
                Map<String, Object> a = new LinkedHashMap<>();
                a.put("id", UUID.fromString("a1000020-0000-4000-8000-000000000081"));
                a.put("chain_id", OLD_CHAIN);
                a.put("attempt_no", 2);
                a.put("status", "closed");
                a.put("result", "failed_bid");
                a.put("fork_reason", "failed_bid");
                a.put("remark", "演示流标");
                a.put("created_at", "2025-04-10 09:00:00");
                a.put("updated_at", "2025-04-20 18:00:00");
                return List.of(a);
            }
            if (NEW_CHAIN.equals(arg1)) {
                Map<String, Object> first = new LinkedHashMap<>();
                first.put("id", UUID.fromString("a1000020-0000-4000-8000-000000000031"));
                first.put("chain_id", NEW_CHAIN);
                first.put("attempt_no", 1);
                first.put("status", "closed");
                first.put("result", "failed_bid");
                first.put("fork_reason", "repack");
                first.put("created_at", "2025-05-10 09:00:00");
                first.put("updated_at", "2025-05-20 18:00:00");
                Map<String, Object> second = new LinkedHashMap<>();
                second.put("id", UUID.fromString("a1000020-0000-4000-8000-000000000032"));
                second.put("chain_id", NEW_CHAIN);
                second.put("parent_attempt_id", UUID.fromString("a1000020-0000-4000-8000-000000000031"));
                second.put("attempt_no", 2);
                second.put("status", "closed");
                second.put("result", "passed");
                second.put("fork_reason", "rebidding");
                second.put("created_at", "2025-05-21 09:00:00");
                second.put("updated_at", "2025-06-01 18:00:00");
                return List.of(first, second);
            }
            return List.of();
        }
        return List.of();
    }

    private static Map<String, Object> link(UUID chainId, String chainNo, String type) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", UUID.randomUUID());
        m.put("chain_id", chainId);
        m.put("link_type", type);
        m.put("chain_no", chainNo);
        m.put("linked_at", "2025-07-20 12:00:00");
        m.put("attempt_no", 1);
        return m;
    }

    private static Map<String, Object> chain(UUID id, String no, UUID planId, UUID origin, String status) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("chain_no", no);
        m.put("plan_id", planId);
        m.put("origin_chain_id", origin);
        m.put("status", status);
        return m;
    }

    private static Map<String, Object> pack(UUID id, String no, String created) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("package_no", no);
        m.put("title", no);
        m.put("package_lock_status", "locked");
        m.put("self_check_status", "passed");
        m.put("void_status", "normal");
        m.put("created_at", created);
        m.put("locked_at", created);
        return m;
    }

    private static UUID uuidArg(Object[] args, int bindIndex) {
        Object v = bindArg(args, bindIndex);
        if (v == null) return null;
        if (v instanceof UUID u) return u;
        try {
            return UUID.fromString(String.valueOf(v));
        } catch (Exception e) {
            return null;
        }
    }

    private static Object bindArg(Object[] args, int bindIndex) {
        if (args == null || args.length < 2) return null;
        if (args.length == 2 && args[1] instanceof Object[] nested) {
            int i = bindIndex - 1;
            return i >= 0 && i < nested.length ? nested[i] : null;
        }
        return args.length > bindIndex ? args[bindIndex] : null;
    }
}
