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
}
