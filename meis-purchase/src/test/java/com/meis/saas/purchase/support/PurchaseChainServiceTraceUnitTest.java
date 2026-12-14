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

/** TRACE-LINK：空关键词 / 计划命中后链段含项目·付款·预台账。 */
class PurchaseChainServiceTraceUnitTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void blankKeyword_returnsEmptyChains() {
        JdbcTemplate jdbc = PurchaseChainJdbcFixtures.mockJdbc(sql -> List.of());
        Map<String, Object> out = PurchaseChainService.trace(jdbc, "  ");
        assertEquals("", out.get("keyword"));
        assertEquals(List.of(), out.get("chains"));
    }

    @Test
    void planHit_buildChainIncludesProjectsPaymentsPreDevices() {
        UUID planId = UUID.fromString("a1000020-0000-4000-8000-000000000010");
        UUID projectId = UUID.fromString("a1000026-0000-4000-8000-000000000001");
        UUID contractId = UUID.fromString("a1000020-0000-4000-8000-000000000050");

        JdbcTemplate jdbc = PurchaseChainJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM purchase_plan") && sql.contains("plan_code ILIKE")) {
                return List.of(Map.of(
                        "id", planId,
                        "plan_code", "PP-DEMO-LC-004",
                        "business_chain_no", "CH-DEMO-004",
                        "approval_status", "approved",
                        "total_budget", 680000,
                        "created_at", "2025-03-01"
                ));
            }
            if (sql.contains("FROM purchase_plan_item")) {
                return List.of(Map.of("id", UUID.randomUUID(), "bidding_no", "BD-DEMO-004"));
            }
            if (sql.contains("FROM purchase_front_stage")) {
                return List.of();
            }
            if (sql.contains("FROM purchase_project pj")) {
                return List.of(Map.of(
                        "id", projectId,
                        "project_code", "PJ-DEMO-004",
                        "plan_id", planId,
                        "status", "awarded"
                ));
            }
            if (sql.contains("FROM purchase_contract pc")) {
                return List.of(Map.of(
                        "id", contractId,
                        "contract_code", "CT-DEMO-004",
                        "project_id", projectId
                ));
            }
            if (sql.contains("FROM contract_payment")) {
                return List.of(Map.of("payment_no", "PAY-DEMO-004-1", "status", "paid"));
            }
            if (sql.contains("FROM purchase_pre_device")) {
                return List.of(Map.of("pre_no", "PD-DEMO-004", "status", "converted"));
            }
            return List.of();
        });

        Map<String, Object> out = PurchaseChainService.trace(jdbc, "PP-DEMO-LC-004");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> chains = (List<Map<String, Object>>) out.get("chains");
        assertEquals(1, chains.size());
        Map<String, Object> chain = chains.get(0);
        assertEquals(1, ((List<?>) chain.get("projects")).size());
        assertEquals(1, ((List<?>) chain.get("payments")).size());
        assertEquals(1, ((List<?>) chain.get("pre_devices")).size());
        assertTrue(((List<?>) chain.get("contracts")).size() >= 1);
        assertTrue(((List<?>) chain.get("items")).size() >= 1);
    }
}
