package com.meis.saas.purchase.support;

import com.meis.saas.common.persistence.TableColumnCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** TRACE-LINK：计划号未命中时，付款号反查计划。 */
class PurchaseChainServiceBizNoLookupTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void paymentNo_resolvesPlan() {
        UUID planId = UUID.fromString("a1000020-0000-4000-8000-000000000010");

        JdbcTemplate jdbc = PurchaseChainJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM purchase_plan") && sql.contains("plan_code ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_contract WHERE") && sql.contains("contract_code ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_project") && sql.contains("project_code ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_plan_item") && sql.contains("bidding_no ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_acceptance")) {
                return List.of();
            }
            if (sql.contains("FROM device_entry") && sql.contains("entry_no ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM contract_payment") && sql.contains("payment_no ILIKE")) {
                return List.of(Map.of("plan_id", planId));
            }
            if (sql.contains("FROM purchase_pre_device") && sql.contains("pre_no ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_front_stage") && sql.contains("stage_no ILIKE")) {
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
            // buildChain 后续空段
            return List.of();
        });

        Map<String, Object> out = PurchaseChainService.trace(jdbc, "PAY-DEMO-004-1");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> chains = (List<Map<String, Object>>) out.get("chains");
        assertEquals(1, chains.size());
        assertEquals(planId.toString(), String.valueOf(((Map<?, ?>) chains.get(0).get("plan")).get("id")));
    }

    @Test
    void preNo_resolvesPlan() {
        UUID planId = UUID.fromString("a1000020-0000-4000-8000-000000000010");

        JdbcTemplate jdbc = PurchaseChainJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM purchase_plan") && sql.contains("plan_code ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_contract WHERE") && sql.contains("contract_code ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_project") && sql.contains("project_code ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_plan_item") && sql.contains("bidding_no ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_acceptance")) {
                return List.of();
            }
            if (sql.contains("FROM device_entry") && sql.contains("entry_no ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM contract_payment") && sql.contains("payment_no ILIKE")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_pre_device") && sql.contains("pre_no ILIKE")) {
                return List.of(Map.of("plan_id", planId));
            }
            if (sql.contains("FROM purchase_front_stage") && sql.contains("stage_no ILIKE")) {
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

        Map<String, Object> out = PurchaseChainService.trace(jdbc, "PD-DEMO-004");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> chains = (List<Map<String, Object>>) out.get("chains");
        assertEquals(1, chains.size());
        assertEquals("PP-DEMO-LC-004", ((Map<?, ?>) chains.get(0).get("plan")).get("plan_code"));
    }
}
