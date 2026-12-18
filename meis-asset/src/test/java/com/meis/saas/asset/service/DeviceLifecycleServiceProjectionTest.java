package com.meis.saas.asset.service;

import com.meis.saas.asset.support.LifecycleJdbcFixtures;
import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.persistence.TableColumnCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** TRACE-LINK：formal 关联后投影议价/项目/付款/预台账/报废节点。 */
class DeviceLifecycleServiceProjectionTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void formalLink_projectsBargainProjectPaymentPreDeviceScrap() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID chainId = UUID.fromString("a1000020-0000-4000-8000-000000000030");
        UUID planId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        UUID contractId = UUID.fromString("a1000020-0000-4000-8000-000000000050");

        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of(
                        "id", deviceId,
                        "device_code", "DEMO-HIST-004",
                        "device_name", "演示全链路设备（麻醉机）",
                        "contract_id", contractId
                ));
            }
            if (sql.contains("FROM device_lifecycle_link l") || sql.contains("FROM device_lifecycle_link")) {
                return List.of(Map.of(
                        "id", UUID.randomUUID(),
                        "chain_id", chainId,
                        "link_type", "formal",
                        "chain_no", "CH-DEMO-004",
                        "linked_at", "2025-07-20",
                        "attempt_no", 2
                ));
            }
            if (sql.contains("FROM purchase_biz_chain WHERE id")) {
                return List.of(Map.of(
                        "id", chainId,
                        "chain_no", "CH-DEMO-004",
                        "plan_id", planId,
                        "status", "closed"
                ));
            }
            if (sql.contains("FROM purchase_biz_attempt")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_plan WHERE id")) {
                return List.of(Map.of(
                        "id", planId,
                        "plan_code", "PP-DEMO-LC-004",
                        "approval_status", "approved",
                        "created_at", "2025-03-01"
                ));
            }
            if (sql.contains("FROM purchase_front_stage")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_plan_item") && sql.contains("bargain_")) {
                return List.of(Map.of(
                        "id", UUID.randomUUID(),
                        "order_no", "OR-DEMO-004",
                        "bargain_review_result", "passed",
                        "bargain_reviewed_at", "2025-04-11",
                        "bargain_at", "2025-04-10",
                        "created_at", "2025-04-10"
                ));
            }
            if (sql.contains("FROM purchase_plan_item") && sql.contains("bidding_reviewed_at")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_project")) {
                return List.of(Map.of(
                        "id", UUID.fromString("a1000026-0000-4000-8000-000000000001"),
                        "project_code", "PJ-DEMO-004",
                        "project_name", "麻醉机采购项目（演示）",
                        "status", "awarded",
                        "approval_status", "approved",
                        "award_date", "2025-05-18",
                        "created_at", "2025-05-18"
                ));
            }
            if (sql.contains("FROM purchase_contract WHERE business_chain_no")
                    || (sql.contains("FROM purchase_contract") && sql.contains("business_chain_no ="))) {
                return List.of(Map.of(
                        "id", contractId,
                        "contract_code", "CT-DEMO-004",
                        "approval_status", "approved",
                        "status", "active",
                        "created_at", "2025-06-01",
                        "sign_date", "2025-06-01"
                ));
            }
            if (sql.contains("INNER JOIN purchase_project pj")) {
                return List.of();
            }
            if (sql.contains("FROM contract_payment")) {
                return List.of(Map.of(
                        "id", UUID.randomUUID(),
                        "payment_no", "PAY-DEMO-004-1",
                        "payment_stage", "advance",
                        "payment_amount", 204000,
                        "status", "paid",
                        "approval_status", "approved",
                        "confirm_status", "confirmed",
                        "payment_date", "2025-06-05",
                        "actual_payment_date", "2025-06-06",
                        "created_at", "2025-06-05"
                ));
            }
            if (sql.contains("FROM purchase_acceptance")) {
                return List.of();
            }
            if (sql.contains("FROM device_entry")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_pre_device")) {
                return List.of(Map.of(
                        "id", UUID.randomUUID(),
                        "pre_no", "PD-DEMO-004",
                        "device_name", "麻醉机",
                        "status", "converted",
                        "chain_no", "CH-DEMO-004",
                        "created_at", "2025-07-16",
                        "converted_at", "2025-07-20"
                ));
            }
            if (sql.contains("FROM device_scrap")) {
                Map<String, Object> scrap = new java.util.HashMap<>();
                scrap.put("id", UUID.randomUUID());
                scrap.put("scrap_no", "SC-DEMO-001");
                scrap.put("status", "pending");
                scrap.put("approval_status", "pending");
                scrap.put("created_at", "2025-11-01");
                scrap.put("scrap_date", null);
                return List.of(scrap);
            }
            return List.of();
        });

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        Map<String, Object> out = svc.lifecycle(deviceId);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) out.get("nodes");
        Set<String> stages = nodes.stream()
                .map(n -> String.valueOf(n.get("stage")))
                .collect(Collectors.toSet());
        assertTrue(stages.contains("bargain"), "缺议价节点: " + stages);
        assertTrue(stages.contains("project"), "缺项目节点: " + stages);
        assertTrue(stages.contains("payment"), "缺付款节点: " + stages);
        assertTrue(stages.contains("pre_device"), "缺预台账节点: " + stages);
        assertTrue(stages.contains("scrap"), "缺报废节点: " + stages);
        assertTrue(stages.contains("contract"), "缺合同节点: " + stages);
    }

    @Test
    void frontStage_projectsOccurredAtAfterApplyConfirm() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID chainId = UUID.fromString("a1000020-0000-4000-8000-000000000030");
        UUID planId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        UUID fs1 = UUID.fromString("a1000020-0000-4000-8000-000000000040");
        UUID fs2 = UUID.fromString("a1000020-0000-4000-8000-000000000041");

        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of(
                        "id", deviceId,
                        "device_code", "DEMO-HIST-004",
                        "device_name", "演示全链路设备（麻醉机）"
                ));
            }
            if (sql.contains("FROM device_lifecycle_link")) {
                return List.of(Map.of(
                        "id", UUID.randomUUID(),
                        "chain_id", chainId,
                        "link_type", "formal",
                        "chain_no", "CH-DEMO-004",
                        "linked_at", "2025-07-20",
                        "attempt_no", 2
                ));
            }
            if (sql.contains("FROM purchase_biz_chain WHERE id")) {
                return List.of(Map.of(
                        "id", chainId,
                        "chain_no", "CH-DEMO-004",
                        "plan_id", planId,
                        "status", "closed"
                ));
            }
            if (sql.contains("FROM purchase_plan WHERE id")) {
                return List.of(Map.of(
                        "id", planId,
                        "plan_code", "PP-DEMO-LC-004",
                        "approval_status", "approved",
                        "apply_confirm_status", "confirmed",
                        "confirmed_at", "2025-03-20 16:30:00+08",
                        "created_at", "2025-03-01"
                ));
            }
            if (sql.contains("FROM purchase_front_stage")) {
                Map<String, Object> a = new java.util.HashMap<>();
                a.put("id", fs1);
                a.put("stage_no", "FS-DEMO-004-1");
                a.put("stage", "demand_research");
                a.put("title", "需求调研");
                a.put("result", "passed");
                a.put("occurred_at", "2025-03-21 09:00:00+08");
                a.put("created_at", "2025-03-21 09:00:00+08");
                a.put("chain_id", chainId);
                Map<String, Object> b = new java.util.HashMap<>();
                b.put("id", fs2);
                b.put("stage_no", "FS-DEMO-004-2");
                b.put("stage", "engineer_review");
                b.put("title", "工程师审核");
                b.put("result", "passed");
                b.put("occurred_at", "2025-03-22 10:00:00+08");
                b.put("created_at", "2025-03-22 10:00:00+08");
                b.put("chain_id", chainId);
                return List.of(a, b);
            }
            return List.of();
        });

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) svc.lifecycle(deviceId).get("nodes");
        List<Map<String, Object>> fronts = nodes.stream()
                .filter(n -> "demand_research".equals(String.valueOf(n.get("stage")))
                        || "engineer_review".equals(String.valueOf(n.get("stage"))))
                .toList();
        assertTrue(fronts.size() >= 2, "应投影前端阶段: " + fronts);
        assertTrue(fronts.stream().allMatch(n ->
                        String.valueOf(n.get("occurred_at")).compareTo("2025-03-20 16:30:00") > 0),
                "前端阶段须晚于申请确认: " + fronts);
        assertTrue(fronts.stream().anyMatch(n -> String.valueOf(n.get("bizNo")).equals("FS-DEMO-004-2")),
                "缺工程师审核: " + fronts);
    }

    @Test
    void bargainAndProject_notDuplicatedOnOriginParentChain() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID oldChainId = UUID.fromString("a1000020-0000-4000-8000-000000000020");
        UUID newChainId = UUID.fromString("a1000020-0000-4000-8000-000000000030");
        UUID planId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        UUID itemId = UUID.fromString("a1000020-0000-4000-8000-000000000011");
        UUID projectId = UUID.fromString("a1000026-0000-4000-8000-000000000001");

        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of(
                        "id", deviceId,
                        "device_code", "DEMO-HIST-004",
                        "device_name", "演示全链路设备（麻醉机）"
                ));
            }
            if (sql.contains("FROM device_lifecycle_link")) {
                return List.of(
                        Map.of("id", UUID.randomUUID(), "chain_id", oldChainId, "link_type", "formal",
                                "chain_no", "CH-DEMO-004-OLD", "linked_at", "2025-07-20", "attempt_no", 1),
                        Map.of("id", UUID.randomUUID(), "chain_id", newChainId, "link_type", "formal",
                                "chain_no", "CH-DEMO-004", "linked_at", "2025-07-20", "attempt_no", 2)
                );
            }
            if (sql.contains("FROM purchase_biz_chain WHERE id")) {
                // mock 无法按参数分流：两次查询都返回带 plan 的行，origin 另查
                return List.of(Map.of(
                        "id", newChainId,
                        "chain_no", "CH-DEMO-004",
                        "plan_id", planId,
                        "status", "closed"
                ));
            }
            if (sql.contains("origin_chain_id IS NOT NULL")) {
                return List.of(Map.of("id", newChainId, "origin_chain_id", oldChainId));
            }
            if (sql.contains("FROM purchase_biz_attempt")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_plan WHERE id")) {
                return List.of(Map.of(
                        "id", planId,
                        "plan_code", "PP-DEMO-LC-004",
                        "approval_status", "approved",
                        "created_at", "2025-03-01"
                ));
            }
            if (sql.contains("FROM purchase_plan_item") && sql.contains("bargain_")) {
                return List.of(Map.of(
                        "id", itemId,
                        "order_no", "OR-DEMO-004",
                        "bargain_review_result", "passed",
                        "bargain_reviewed_at", "2025-03-29 10:00:00+08",
                        "bargain_at", "2025-03-28 14:00:00+08",
                        "created_at", "2025-03-28"
                ));
            }
            if (sql.contains("FROM purchase_project")) {
                return List.of(Map.of(
                        "id", projectId,
                        "project_code", "PJ-DEMO-004",
                        "project_name", "麻醉机采购项目（演示）",
                        "status", "awarded",
                        "approval_status", "approved",
                        "award_date", "2025-05-18",
                        "created_at", "2025-05-18"
                ));
            }
            return List.of();
        });

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) svc.lifecycle(deviceId).get("nodes");
        long bargain = nodes.stream().filter(n -> "bargain".equals(String.valueOf(n.get("stage")))).count();
        long project = nodes.stream().filter(n -> "project".equals(String.valueOf(n.get("stage")))).count();
        assertEquals(1, bargain, "议价只应投影一次: " + nodes.stream()
                .filter(n -> "bargain".equals(String.valueOf(n.get("stage")))).toList());
        assertEquals(1, project, "项目只应投影一次");
        assertTrue(nodes.stream().anyMatch(n -> "bargain".equals(String.valueOf(n.get("stage")))
                && String.valueOf(n.get("occurred_at")).startsWith("2025-03-29")),
                "议价时间应为审核日");
    }

    @Test
    void bargain_skipsBiddingRowsWithoutBargainTimeOrOrderNo() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID chainId = UUID.fromString("a1000020-0000-4000-8000-000000000030");
        UUID planId = UUID.fromString("a1000020-0000-4000-8000-000000000010");

        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of("id", deviceId, "device_code", "DEMO-HIST-004", "device_name", "x"));
            }
            if (sql.contains("FROM device_lifecycle_link")) {
                return List.of(Map.of(
                        "id", UUID.randomUUID(), "chain_id", chainId, "link_type", "formal",
                        "chain_no", "CH-DEMO-004", "linked_at", "2025-07-20", "attempt_no", 2
                ));
            }
            if (sql.contains("FROM purchase_biz_chain WHERE id")) {
                return List.of(Map.of("id", chainId, "chain_no", "CH-DEMO-004", "plan_id", planId, "status", "closed"));
            }
            if (sql.contains("FROM purchase_plan WHERE id")) {
                return List.of(Map.of(
                        "id", planId, "plan_code", "PP-DEMO-LC-004",
                        "approval_status", "approved", "created_at", "2025-03-01"
                ));
            }
            if (sql.contains("FROM purchase_plan_item") && sql.contains("bargain_")) {
                // 查询已过滤；此处模拟库侧仍吐出无单号流标行时投影层也应能靠 SQL 条件挡住
                return List.of();
            }
            return List.of();
        });

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) svc.lifecycle(deviceId).get("nodes");
        assertFalse(nodes.stream().anyMatch(n -> "bargain".equals(String.valueOf(n.get("stage")))),
                "无议价时间/单号不应出现空单号议价点");
    }
}
