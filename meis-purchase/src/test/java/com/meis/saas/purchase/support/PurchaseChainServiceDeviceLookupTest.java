package com.meis.saas.purchase.support;

import com.meis.saas.common.persistence.TableColumnCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TRACE-LINK：资产编码反查；合同无 project_id 时仍可通过 lifecycle_link→chain.plan_id 找回计划。
 */
class PurchaseChainServiceDeviceLookupTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void deviceCode_withoutProjectId_usesLifecycleLink() {
        UUID planId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        UUID contractId = UUID.fromString("a1000020-0000-4000-8000-000000000050");

        JdbcTemplate jdbc = PurchaseChainJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM purchase_plan") && sql.contains("plan_code ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_contract WHERE") && sql.contains("contract_code ILIKE")) {
                return List.of();
            }
            // resolvePlansByBizNos 全空
            if (sql.contains("project_code ILIKE")
                    || sql.contains("bidding_no ILIKE")
                    || sql.contains("acceptance_no ILIKE")
                    || sql.contains("entry_no ILIKE")
                    || sql.contains("payment_no ILIKE")
                    || sql.contains("pre_no ILIKE")
                    || sql.contains("stage_no ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM medical_device")) {
                return List.of(Map.of(
                        "id", deviceId,
                        "contract_id", contractId,
                        "device_code", "DEMO-HIST-004"
                ));
            }
            // 合同无 project → plan_id 为空
            if (sql.contains("FROM purchase_contract pc") && sql.contains("LEFT JOIN purchase_project")) {
                Map<String, Object> emptyPlan = new java.util.HashMap<>();
                emptyPlan.put("plan_id", null);
                return List.of(emptyPlan);
            }
            if (sql.contains("FROM device_lifecycle_link")) {
                return List.of(Map.of("plan_id", planId));
            }
            if (sql.contains("FROM purchase_doc_item_device") || sql.contains("purchase_doc_item_device")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_plan WHERE id")) {
                return List.of(Map.of(
                        "id", planId,
                        "plan_code", "PP-DEMO-LC-004",
                        "business_chain_no", "CH-DEMO-004",
                        "approval_status", "approved",
                        "total_budget", 680000,
                        "created_at", "2025-03-01"
                ));
            }
            return List.of();
        });

        Map<String, Object> out = PurchaseChainService.trace(jdbc, "DEMO-HIST-004");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> chains = (List<Map<String, Object>>) out.get("chains");
        assertEquals(1, chains.size());
        assertEquals("PP-DEMO-LC-004", ((Map<?, ?>) chains.get(0).get("plan")).get("plan_code"));
        assertTrue(out.get("keyword").toString().contains("DEMO-HIST-004"));
    }
}
