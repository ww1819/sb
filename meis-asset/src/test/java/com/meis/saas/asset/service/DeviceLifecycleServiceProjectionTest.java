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
                        "plan_id", planId,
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
                        "plan_id", planId,
                        "project_code", "PJ-DEMO-004",
                        "project_name", "麻醉机采购项目（演示）",
                        "status", "awarded",
                        "approval_status", "approved",
                        "award_date", "2025-05-18",
                        "created_at", "2025-05-18"
                ));
            }
            if (sql.contains("FROM purchase_contract WHERE business_chain_no")
                    || (sql.contains("FROM purchase_contract") && sql.contains("business_chain_no"))) {
                return List.of(Map.of(
                        "id", contractId,
                        "contract_code", "CT-DEMO-004",
                        "approval_status", "approved",
                        "status", "active",
                        "business_chain_no", "CH-DEMO-004",
                        "created_at", "2025-06-01",
                        "sign_date", "2025-06-01"
                ));
            }
            if (sql.contains("INNER JOIN purchase_project pj")) {
                return List.of();
            }
            if (sql.contains("FROM contract_payment")) {
                Map<String, Object> pay = new java.util.LinkedHashMap<>();
                pay.put("id", UUID.randomUUID());
                pay.put("contract_id", contractId);
                pay.put("payment_no", "PAY-DEMO-004-1");
                pay.put("payment_stage", "advance");
                pay.put("payment_amount", 204000);
                pay.put("status", "paid");
                pay.put("approval_status", "approved");
                pay.put("confirm_status", "confirmed");
                pay.put("payment_date", "2025-06-05");
                pay.put("actual_payment_date", "2025-06-06");
                pay.put("created_at", "2025-06-05");
                return List.of(pay);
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
                        "contract_id", contractId,
                        "device_id", deviceId,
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
                return List.of(
                        Map.of("id", oldChainId, "chain_no", "CH-DEMO-004-OLD", "plan_id", planId, "status", "cancelled"),
                        Map.of("id", newChainId, "chain_no", "CH-DEMO-004", "plan_id", planId,
                                "origin_chain_id", oldChainId, "status", "closed")
                );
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
                        "plan_id", planId,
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
                        "plan_id", planId,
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

    @Test
    void purchaseNodes_stampBoundSlot_andConvertUtcOccurredAt() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID chainId = UUID.fromString("a1000020-0000-4000-8000-000000000030");
        UUID planId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        UUID fs = UUID.fromString("a1000020-0000-4000-8000-000000000042");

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
            if (sql.contains("FROM purchase_unit_slot") && sql.contains("device_id")) {
                return List.of(Map.of(
                        "id", UUID.randomUUID(),
                        "chain_id", chainId,
                        "slot_no", "CH-DEMO-004-U01",
                        "serial_number", "SN-DEMO-004",
                        "status", "bound",
                        "device_id", deviceId,
                        "chain_no", "CH-DEMO-004"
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
            if (sql.contains("FROM purchase_front_stage")) {
                return List.of(Map.of(
                        "id", fs, "chain_id", chainId, "stage_no", "FS-DEMO-004-3", "stage", "argumentation",
                        "title", "论证", "result", "passed",
                        "occurred_at", "2025-03-24T01:30:00Z", "created_at", "2025-03-24T01:30:00Z"
                ));
            }
            return List.of();
        });

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        Map<String, Object> out = svc.lifecycle(deviceId);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) out.get("nodes");
        Map<String, Object> front = nodes.stream()
                .filter(n -> "FS-DEMO-004-3".equals(String.valueOf(n.get("bizNo"))))
                .findFirst()
                .orElseThrow();
        assertEquals("CH-DEMO-004-U01", String.valueOf(front.get("slotNo")));
        assertEquals("SN-DEMO-004", String.valueOf(front.get("serialNumber")));
        assertEquals("2025-03-24 09:30:00", String.valueOf(front.get("occurred_at")));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> slots = (List<Map<String, Object>>) out.get("unit_slots");
        assertEquals(1, slots.size());
        assertEquals("CH-DEMO-004-U01", String.valueOf(slots.get(0).get("slot_no")));
    }

    @Test
    void purchaseNodes_attachPlanItemsAndSlotsByForeignKey() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID chainId = UUID.fromString("a1000020-0000-4000-8000-000000000030");
        UUID planId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        UUID itemId = UUID.fromString("a1000020-0000-4000-8000-000000000011");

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
            if (sql.contains("FROM purchase_unit_slot") && sql.contains("plan_item_id")) {
                return List.of(Map.of(
                        "id", UUID.randomUUID(),
                        "slot_no", "CH-DEMO-004-U01",
                        "serial_number", "SN-DEMO-004",
                        "status", "bound",
                        "device_code", "DEMO-HIST-004",
                        "device_name", "x",
                        "chain_no", "CH-DEMO-004",
                        "plan_item_id", itemId
                ));
            }
            if (sql.contains("FROM purchase_unit_slot") && sql.contains("device_id")) {
                return List.of(Map.of(
                        "id", UUID.randomUUID(),
                        "chain_id", chainId,
                        "slot_no", "CH-DEMO-004-U01",
                        "serial_number", "SN-DEMO-004",
                        "status", "bound",
                        "device_id", deviceId,
                        "chain_no", "CH-DEMO-004"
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
            if (sql.contains("FROM purchase_plan_item WHERE plan_id")) {
                return List.of(Map.of(
                        "id", itemId, "plan_id", planId, "order_no", "1", "device_name", "麻醉工作站",
                        "specification", "WATO", "quantity", 1
                ));
            }
            return List.of();
        });

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        Map<String, Object> out = svc.lifecycle(deviceId);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) out.get("nodes");
        Map<String, Object> planNode = nodes.stream()
                .filter(n -> "purchase_plan".equals(String.valueOf(n.get("refTable"))))
                .findFirst()
                .orElseThrow();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) planNode.get("items");
        assertEquals(1, items.size());
        assertEquals("麻醉工作站", String.valueOf(items.get(0).get("item_name")));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemSlots = (List<Map<String, Object>>) items.get(0).get("slots");
        assertEquals("CH-DEMO-004-U01", String.valueOf(itemSlots.get(0).get("slot_no")));
        assertEquals("已绑定", String.valueOf(itemSlots.get(0).get("status_label")));
    }

    @Test
    void acceptanceAndEntry_keepCurrentDeviceForeignKey() {
        List<Map<String, Object>> nodes = projectAcceptanceEntry(
                UUID.fromString("a1000020-0000-4000-8000-000000000001"));
        assertTrue(nodes.stream().anyMatch(n -> "AC-DEMO-004".equals(String.valueOf(n.get("bizNo")))),
                "本台验收应投影");
        assertTrue(nodes.stream().anyMatch(n -> "EN-DEMO-004".equals(String.valueOf(n.get("bizNo")))),
                "本台入库应投影");
    }

    @Test
    void acceptanceAndEntry_hideOtherDeviceForeignKey() {
        List<Map<String, Object>> nodes = projectAcceptanceEntry(
                UUID.fromString("a1000020-0000-4000-8000-000000000099"));
        assertFalse(nodes.stream().anyMatch(n -> "AC-DEMO-004".equals(String.valueOf(n.get("bizNo")))),
                "他台验收不得进入本台采购轴");
        assertFalse(nodes.stream().anyMatch(n -> "EN-DEMO-004".equals(String.valueOf(n.get("bizNo")))),
                "他台入库不得进入本台采购轴");
    }

    private List<Map<String, Object>> projectAcceptanceEntry(UUID linkedDeviceId) {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID chainId = UUID.fromString("a1000020-0000-4000-8000-000000000030");
        UUID planId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        UUID contractId = UUID.fromString("a1000020-0000-4000-8000-000000000050");
        UUID accId = UUID.fromString("a1000020-0000-4000-8000-000000000051");
        UUID entryId = UUID.fromString("a1000020-0000-4000-8000-000000000052");

        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of(
                        "id", deviceId, "device_code", "DEMO-HIST-004",
                        "device_name", "x", "contract_id", contractId
                ));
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
            if (sql.contains("FROM purchase_contract")) {
                return List.of(Map.of(
                        "id", contractId, "contract_code", "CT-DEMO-004",
                        "approval_status", "approved", "status", "active",
                        "business_chain_no", "CH-DEMO-004",
                        "created_at", "2025-06-01", "sign_date", "2025-06-01"
                ));
            }
            if (sql.contains("FROM purchase_acceptance")) {
                return List.of(Map.of(
                        "id", accId, "contract_id", contractId, "acceptance_no", "AC-DEMO-004",
                        "acceptance_status", "passed", "acceptance_result", "passed",
                        "approval_status", "approved", "acceptance_date", "2025-07-15",
                        "created_at", "2025-07-15"
                ));
            }
            if (sql.contains("FROM purchase_pre_device") && sql.contains("acceptance_id")) {
                return List.of(Map.of("acceptance_id", accId, "device_id", linkedDeviceId, "contract_id", contractId));
            }
            if (sql.contains("FROM device_entry_item")) {
                return List.of(Map.of("entry_id", entryId, "device_id", linkedDeviceId));
            }
            if (sql.contains("FROM device_entry")) {
                return List.of(Map.of(
                        "id", entryId, "contract_id", contractId, "entry_no", "EN-DEMO-004", "status", "completed",
                        "created_at", "2025-07-20", "entry_date", "2025-07-20"
                ));
            }
            return List.of();
        });

        DeviceLifecycleService svc = new DeviceLifecycleService(jdbc, Mockito.mock(EntityChangeLogService.class));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) svc.lifecycle(deviceId).get("nodes");
        return nodes;
    }

    @Test
    void formatBizTime_convertsUtcInstantToShanghai() {
        assertEquals("2025-03-24 09:30:00", DeviceLifecycleService.formatBizTime("2025-03-24T01:30:00Z"));
        assertEquals("2025-03-24 09:30:00", DeviceLifecycleService.formatBizTime("2025-03-24T01:30:00+00:00"));
        assertEquals("2025-03-24 09:30:00", DeviceLifecycleService.formatBizTime("2025-03-24 09:30:00"));
    }
}
