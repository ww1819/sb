package com.meis.saas.purchase.support;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PurchaseHistoryMatrixRulesTest {

    @Test
    void stageCell_sharedDoc_orMissing() {
        assertEquals("缺失", PurchaseHistoryMatrixRules.stageCell("package", Map.of(), List.of()));
        assertEquals("PK-001", PurchaseHistoryMatrixRules.stageCell(
                "package", Map.of(), List.of(Map.of("doc_no", "PK-001"))));
        assertEquals("PK-001 等2张", PurchaseHistoryMatrixRules.stageCell(
                "package", Map.of(), List.of(Map.of("doc_no", "PK-001"), Map.of("doc_no", "PK-002"))));
    }

    @Test
    void stageCell_slotBindOnLaterStages() {
        Map<String, Object> slot = Map.of(
                "pre_no", "PD-DEMO-004",
                "device_code", "DEMO-HIST-004",
                "device_name", "演示全链路设备（麻醉机）");
        assertEquals("PD-DEMO-004", PurchaseHistoryMatrixRules.stageCell("pre_ledger", slot, List.of()));
        assertEquals("DEMO-HIST-004 演示全链路设备（麻醉机）",
                PurchaseHistoryMatrixRules.stageCell("entry", slot, List.of()));
        assertEquals("—", PurchaseHistoryMatrixRules.stageCell("pre_ledger", Map.of(), List.of()));
    }

    @Test
    void skeletonFlag() {
        assertTrue(PurchaseHistoryMatrixRules.skeletonDetail("skeleton"));
        assertFalse(PurchaseHistoryMatrixRules.skeletonDetail("full"));
        assertFalse(PurchaseHistoryMatrixRules.skeletonDetail(null));
    }

    @Test
    void autoExpandOnlyOnSlotIdentity() {
        Map<String, Object> slot = Map.of(
                "slot_no", "CH-DEMO-004-U01",
                "serial_number", "SN-DEMO-004",
                "device_code", "DEMO-HIST-004",
                "pre_no", "PD-DEMO-004",
                "chain_no", "CH-DEMO-004");
        assertTrue(PurchaseHistoryMatrixRules.autoExpandSlot("CH-DEMO-004-U01", slot));
        assertTrue(PurchaseHistoryMatrixRules.autoExpandSlot("sn-demo-004", slot));
        assertTrue(PurchaseHistoryMatrixRules.autoExpandSlot("DEMO-HIST-004", slot));
        assertFalse(PurchaseHistoryMatrixRules.autoExpandSlot("CH-DEMO-004", slot));
        assertFalse(PurchaseHistoryMatrixRules.autoExpandSlot("PP-DEMO-LC-004", slot));
        assertFalse(PurchaseHistoryMatrixRules.autoExpandSlot("", slot));
    }
}
