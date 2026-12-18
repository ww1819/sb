package com.meis.saas.asset.service;

import com.meis.saas.asset.support.LifecycleJdbcFixtures;
import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.persistence.TableColumnCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AST-LC-UX-GRAN-01 / HOSP-LANE-01：维修阶段泳道 + 段/高额 + 借调持续态。 */
class DeviceLifecycleServiceGranularityTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void repairAndLoan_projectLanesSegmentsHighApplyAndLoanSpan() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID woId = UUID.fromString("a1000020-0000-4000-8000-000000000080");
        UUID segId = UUID.fromString("a1000020-0000-4000-8000-000000000081");
        UUID highId = UUID.fromString("a1000004-0000-4000-8000-000000000099");
        UUID loanId = UUID.fromString("a1000021-0000-4000-8000-000000000150");
        UUID returnId = UUID.fromString("a1000021-0000-4000-8000-000000000152");

        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of(
                        "id", deviceId,
                        "device_code", "DEMO-HIST-004",
                        "device_name", "演示全链路设备（麻醉机）"
                ));
            }
            if (sql.contains("FROM device_lifecycle_link")) {
                return List.of();
            }
            if (sql.contains("FROM repair_workorder WHERE device_id")) {
                Map<String, Object> w = new HashMap<>();
                w.put("id", woId);
                w.put("wo_no", "WO-DEMO-004");
                w.put("status", "verified");
                w.put("repair_sub_status", "internal");
                w.put("report_time", "2025-09-10 08:30:00+08");
                w.put("created_at", "2025-09-10 08:30:00+08");
                w.put("dispatch_started_at", "2025-09-10 08:40:00+08");
                w.put("accepted_at", "2025-09-10 08:50:00+08");
                w.put("repair_start_time", "2025-09-10 09:00:00+08");
                w.put("repair_end_time", "2025-09-10 11:20:00+08");
                w.put("verify_time", "2025-09-10 11:30:00+08");
                w.put("verify_result", "passed");
                w.put("closed_at", null);
                w.put("fault_description", "demo");
                return List.of(w);
            }
            if (sql.contains("FROM repair_workorder_process")) {
                return List.of();
            }
            if (sql.contains("FROM repair_workorder_segment")) {
                Map<String, Object> s = new HashMap<>();
                s.put("id", segId);
                s.put("workorder_id", woId);
                s.put("started_at", "2025-09-10 09:00:00+08");
                s.put("ended_at", "2025-09-10 10:00:00+08");
                s.put("type_code", "waiting_parts");
                s.put("type_name", "等待配件中");
                return List.of(s);
            }
            if (sql.contains("FROM repair_high_apply")) {
                Map<String, Object> h = new HashMap<>();
                h.put("id", highId);
                h.put("apply_no", "RH-DEMO-GRAN");
                h.put("workorder_id", woId);
                h.put("wo_no", "WO-DEMO-004");
                h.put("status", "confirmed");
                h.put("purchase_method", "询价");
                h.put("confirmed_at", "2025-09-10 09:30:00+08");
                h.put("created_at", "2025-09-10 09:20:00+08");
                return List.of(h);
            }
            if (sql.contains("FROM shared_device_loan WHERE device_id")) {
                Map<String, Object> l = new HashMap<>();
                l.put("id", loanId);
                l.put("loan_no", "LN-DEMO-004");
                l.put("status", "returned");
                l.put("created_at", "2025-09-01 10:00:00+08");
                l.put("loan_start", "2025-09-02");
                l.put("loan_time", "2025-09-02 09:00:00+08");
                l.put("return_time", "2025-09-05 17:00:00+08");
                l.put("approved_at", "2025-09-01 16:00:00+08");
                l.put("billing_start_at", "2025-09-01 16:00:00+08");
                l.put("billing_end_at", "2025-09-05 17:30:00+08");
                return List.of(l);
            }
            if (sql.contains("FROM shared_device_return")) {
                Map<String, Object> r = new HashMap<>();
                r.put("id", returnId);
                r.put("loan_id", loanId);
                r.put("return_no", "RT-DEMO-004");
                r.put("status", "approved");
                r.put("created_at", "2025-09-05 10:00:00+08");
                r.put("approved_at", "2025-09-05 17:30:00+08");
                r.put("return_date", "2025-09-05");
                return List.of(r);
            }
            if (sql.contains("FROM sys_doc_change_log")) {
                return List.of();
            }
            return List.of();
        });

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        Map<String, Object> out = svc.lifecycle(deviceId);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) out.get("nodes");

        List<Map<String, Object>> repairs = nodes.stream()
                .filter(n -> "repair".equals(String.valueOf(n.get("stage"))))
                .toList();
        Set<String> lanes = repairs.stream()
                .map(n -> String.valueOf(n.get("laneKey")))
                .collect(Collectors.toSet());
        assertTrue(lanes.contains("rep_reported"), "缺报修中: " + lanes);
        assertTrue(lanes.contains("rep_repairing"), "缺维修中: " + lanes);
        assertTrue(lanes.contains("rep_verified"), "缺维修验收: " + lanes);
        assertTrue(repairs.stream().anyMatch(n -> "waiting_parts".equals(String.valueOf(n.get("subPhase")))
                        && "rep_repairing".equals(String.valueOf(n.get("laneKey")))),
                "等待配件应挂维修中: " + repairs);
        assertTrue(repairs.stream().anyMatch(n -> "repair_high_apply".equals(String.valueOf(n.get("refTable")))
                        && "rep_repairing".equals(String.valueOf(n.get("laneKey")))),
                "高额应挂维修中: " + repairs);

        List<Map<String, Object>> loans = nodes.stream()
                .filter(n -> "loan".equals(String.valueOf(n.get("stage"))))
                .toList();
        Map<String, Object> loanSpan = loans.stream()
                .filter(n -> "duration".equals(String.valueOf(n.get("phase"))))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺借调持续条: " + loans));
        assertEquals("2025-09-01 16:00:00+08", String.valueOf(loanSpan.get("occurred_at")));
        assertEquals("2025-09-05 17:30:00+08", String.valueOf(loanSpan.get("ended_at")));
    }

    @Test
    void flowNodes_shareFlowChainNo() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        UUID outId = UUID.fromString("a1000020-0000-4000-8000-000000000011");
        UUID xferId = UUID.fromString("a1000020-0000-4000-8000-000000000012");
        UUID retId = UUID.fromString("a1000020-0000-4000-8000-000000000013");
        UUID grId = UUID.fromString("a1000020-0000-4000-8000-000000000014");
        String flow = "flow:" + deviceId;

        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of("id", deviceId, "device_code", "F", "device_name", "F"));
            }
            if (sql.contains("FROM device_outbound ")) {
                Map<String, Object> o = new HashMap<>();
                o.put("id", outId);
                o.put("outbound_no", "OB-FLOW-1");
                o.put("approval_status", "approved");
                o.put("created_at", "2025-08-02 10:00:00+08");
                o.put("outbound_date", "2025-08-02");
                return List.of(o);
            }
            if (sql.contains("FROM asset_transfer")) {
                Map<String, Object> t = new HashMap<>();
                t.put("id", xferId);
                t.put("transfer_no", "TF-FLOW-1");
                t.put("status", "completed");
                t.put("approval_status", "approved");
                t.put("transfer_date", "2025-08-05");
                t.put("created_at", "2025-08-05 09:00:00+08");
                t.put("approved_at", "2025-08-05 11:00:00+08");
                return List.of(t);
            }
            if (sql.contains("FROM device_return ")) {
                Map<String, Object> r = new HashMap<>();
                r.put("id", retId);
                r.put("return_no", "DR-FLOW-1");
                r.put("status", "approved");
                r.put("approval_status", "approved");
                r.put("return_date", "2025-08-08");
                r.put("created_at", "2025-08-08 10:00:00+08");
                return List.of(r);
            }
            if (sql.contains("FROM device_goods_return ")) {
                Map<String, Object> g = new HashMap<>();
                g.put("id", grId);
                g.put("return_no", "GR-FLOW-1");
                g.put("status", "returned");
                g.put("approval_status", "approved");
                g.put("return_date", "2025-08-10");
                g.put("created_at", "2025-08-10 10:00:00+08");
                return List.of(g);
            }
            return List.of();
        });

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) svc.lifecycle(deviceId).get("nodes");
        Set<String> stages = nodes.stream().map(n -> String.valueOf(n.get("stage"))).collect(Collectors.toSet());
        assertTrue(stages.contains("issue"), "缺出库: " + stages);
        assertTrue(stages.contains("transfer"), "缺调拨: " + stages);
        assertTrue(stages.contains("stock_return"), "缺退库: " + stages);
        assertTrue(stages.contains("goods_return"), "缺退货: " + stages);
        assertTrue(nodes.stream()
                        .filter(n -> Set.of("issue", "transfer", "stock_return", "goods_return")
                                .contains(String.valueOf(n.get("stage"))))
                        .allMatch(n -> flow.equals(String.valueOf(n.get("chainNo")))),
                "流转节点应同 flow 链: " + nodes);
    }

    @Test
    void ownershipPeriods_projectConfirmedWithOwnChain() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000020");
        UUID p1 = UUID.fromString("a1000020-0000-4000-8000-000000000021");
        UUID p2 = UUID.fromString("a1000020-0000-4000-8000-000000000022");
        UUID draft = UUID.fromString("a1000020-0000-4000-8000-000000000023");
        String own = "own:" + deviceId;

        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of("id", deviceId, "device_code", "O", "device_name", "O"));
            }
            if (sql.contains("FROM device_ownership_period")) {
                Map<String, Object> a = new HashMap<>();
                a.put("id", p1);
                a.put("owner_type", "dept");
                a.put("dept_name", "设备科");
                a.put("warehouse_name", null);
                a.put("effective_from", "2025-01-01 00:00:00+08");
                a.put("created_at", "2025-01-01 00:00:00+08");
                a.put("source_biz_type", null);
                a.put("source_biz_no", null);
                a.put("change_reason", "init");
                a.put("confirm_status", "confirmed");
                Map<String, Object> b = new HashMap<>();
                b.put("id", p2);
                b.put("owner_type", "dept");
                b.put("dept_name", "超声科");
                b.put("warehouse_name", null);
                b.put("effective_from", "2025-06-01 10:00:00+08");
                b.put("created_at", "2025-06-01 10:00:00+08");
                b.put("source_biz_type", "manual");
                b.put("source_biz_no", null);
                b.put("change_reason", "true_change");
                b.put("confirm_status", "confirmed");
                Map<String, Object> d = new HashMap<>();
                d.put("id", draft);
                d.put("owner_type", "dept");
                d.put("dept_name", "草稿科");
                d.put("warehouse_name", null);
                d.put("effective_from", "2025-07-01 10:00:00+08");
                d.put("created_at", "2025-07-01 10:00:00+08");
                d.put("source_biz_type", null);
                d.put("source_biz_no", null);
                d.put("change_reason", "backfill");
                d.put("confirm_status", "draft");
                // SQL 已过滤 confirmed；夹具仍只返回 confirmed 两段
                return List.of(a, b);
            }
            return List.of();
        });

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) svc.lifecycle(deviceId).get("nodes");
        List<Map<String, Object>> owns = nodes.stream()
                .filter(n -> "ownership".equals(String.valueOf(n.get("stage"))))
                .toList();
        assertEquals(2, owns.size(), "仅 confirmed 两段: " + owns);
        assertTrue(owns.stream().allMatch(n -> own.equals(String.valueOf(n.get("chainNo")))),
                "应同 own 链: " + owns);
        assertTrue(owns.stream().anyMatch(n -> String.valueOf(n.get("title")).contains("设备科→超声科")),
                "应有科室变更摘要: " + owns);
    }

    @Test
    void opsExecution_projectsOverallResultAsQualifiedLabel() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000030");
        UUID execId = UUID.fromString("a1000020-0000-4000-8000-000000000031");
        UUID failId = UUID.fromString("a1000020-0000-4000-8000-000000000032");
        UUID scrapId = UUID.fromString("a1000020-0000-4000-8000-000000000033");

        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of("id", deviceId, "device_code", "R", "device_name", "R"));
            }
            if (sql.contains("FROM maintenance_execution")) {
                Map<String, Object> ok = new HashMap<>();
                ok.put("id", execId);
                ok.put("execution_no", "MT-RES-OK");
                ok.put("status", "completed");
                ok.put("created_at", "2025-10-01 09:00:00+08");
                ok.put("started_at", "2025-10-01 09:00:00+08");
                ok.put("overall_result", "pass");
                Map<String, Object> ng = new HashMap<>();
                ng.put("id", failId);
                ng.put("execution_no", "MT-RES-NG");
                ng.put("status", "completed");
                ng.put("created_at", "2025-10-02 09:00:00+08");
                ng.put("started_at", "2025-10-02 09:00:00+08");
                ng.put("overall_result", "fail");
                return List.of(ok, ng);
            }
            if (sql.contains("FROM device_scrap ")) {
                Map<String, Object> s = new HashMap<>();
                s.put("id", scrapId);
                s.put("scrap_no", "SC-RES-1");
                s.put("status", "approved");
                s.put("approval_status", "approved");
                s.put("created_at", "2025-11-01 10:00:00+08");
                s.put("scrap_date", "2025-11-01");
                return List.of(s);
            }
            return List.of();
        });

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) svc.lifecycle(deviceId).get("nodes");

        List<Map<String, Object>> maintains = nodes.stream()
                .filter(n -> "maintain".equals(String.valueOf(n.get("stage"))))
                .toList();
        assertEquals(2, maintains.size(), "应投影两条保养: " + maintains);
        assertTrue(maintains.stream().allMatch(n -> n.get("chainNo") == null
                        || String.valueOf(n.get("chainNo")).isBlank()
                        || "null".equals(String.valueOf(n.get("chainNo")))),
                "独立保养不应挂业务链: " + maintains);
        assertTrue(maintains.stream().anyMatch(n ->
                        "qualified".equals(String.valueOf(n.get("result")))
                                && "合格".equals(String.valueOf(n.get("resultLabel")))
                                && String.valueOf(n.get("title")).contains("MT-RES-OK")),
                "pass→qualified/合格: " + maintains);
        assertTrue(maintains.stream().anyMatch(n ->
                        "unqualified".equals(String.valueOf(n.get("result")))
                                && "不合格".equals(String.valueOf(n.get("resultLabel")))
                                && String.valueOf(n.get("title")).contains("MT-RES-NG")),
                "fail→unqualified/不合格: " + maintains);

        List<Map<String, Object>> scraps = nodes.stream()
                .filter(n -> "scrap".equals(String.valueOf(n.get("stage"))))
                .toList();
        assertEquals(1, scraps.size(), "应投影报废: " + scraps);
        assertEquals("passed", String.valueOf(scraps.get(0).get("result")));
        assertEquals("通过", String.valueOf(scraps.get(0).get("resultLabel")));
    }

    @Test
    void cancelledRepair_notProjected() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000002");
        UUID woId = UUID.fromString("a1000020-0000-4000-8000-000000000099");
        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of("id", deviceId, "device_code", "X", "device_name", "X"));
            }
            if (sql.contains("FROM repair_workorder WHERE device_id")) {
                Map<String, Object> w = new HashMap<>();
                w.put("id", woId);
                w.put("wo_no", "WO-CANCEL");
                w.put("status", "cancelled");
                w.put("report_time", "2025-01-01 10:00:00+08");
                w.put("created_at", "2025-01-01 10:00:00+08");
                return List.of(w);
            }
            return List.of();
        });
        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) svc.lifecycle(deviceId).get("nodes");
        assertTrue(nodes.stream().noneMatch(n -> "repair".equals(String.valueOf(n.get("stage")))),
                "cancelled 不应投影: " + nodes);
    }
}
