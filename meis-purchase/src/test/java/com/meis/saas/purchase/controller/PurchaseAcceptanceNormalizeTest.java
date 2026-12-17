package com.meis.saas.purchase.controller;

import com.meis.saas.common.exception.BizException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** ORTHO 验收结构/阶段归一（无库）。 */
class PurchaseAcceptanceNormalizeTest {

    @Test
    void structure_aliasesAndDefault() {
        assertEquals("single_stage", PurchaseAcceptanceController.normalizeAcceptanceStructure(null));
        assertEquals("single_stage", PurchaseAcceptanceController.normalizeAcceptanceStructure("phased"));
        assertEquals("multi_stage", PurchaseAcceptanceController.normalizeAcceptanceStructure("multi_doc"));
    }

    @Test
    void kind_requiredForMulti() {
        assertEquals("arrival", PurchaseAcceptanceController.normalizeAcceptKind(null, "multi_stage"));
        assertEquals("reinspect", PurchaseAcceptanceController.normalizeAcceptKind("reinspect", "multi_stage"));
        assertNull(PurchaseAcceptanceController.normalizeAcceptKind(null, "single_stage"));
    }

    @Test
    void stage_rejectsUnknown() {
        assertEquals("none", PurchaseAcceptanceController.normalizeAcceptStage(null, "single_stage"));
        assertEquals("arrival", PurchaseAcceptanceController.normalizeAcceptStage("arrive", "single_stage"));
        assertThrows(BizException.class,
                () -> PurchaseAcceptanceController.normalizeAcceptStage("bogus", "single_stage"));
    }
}
