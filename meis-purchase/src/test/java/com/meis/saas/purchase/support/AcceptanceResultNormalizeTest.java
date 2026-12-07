package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** AST-LC-DEMO-04 / PUR-ACCEPT：整单验收结果归一。 */
class AcceptanceResultNormalizeTest {

    @Test
    void nullOrBlank_defaultsInProgress() {
        assertEquals("in_progress", AcceptanceChecklistService.normalizeAcceptanceResult(null));
        assertEquals("in_progress", AcceptanceChecklistService.normalizeAcceptanceResult(""));
        assertEquals("in_progress", AcceptanceChecklistService.normalizeAcceptanceResult("  "));
    }

    @Test
    void validCodes_passthrough() {
        assertEquals("passed", AcceptanceChecklistService.normalizeAcceptanceResult("passed"));
        assertEquals("failed", AcceptanceChecklistService.normalizeAcceptanceResult("failed"));
        assertEquals("partial_passed", AcceptanceChecklistService.normalizeAcceptanceResult("partial_passed"));
        assertEquals("in_progress", AcceptanceChecklistService.normalizeAcceptanceResult("in_progress"));
    }

    @Test
    void invalid_rejected() {
        assertThrows(BizException.class,
                () -> AcceptanceChecklistService.normalizeAcceptanceResult("ok"));
        assertThrows(BizException.class,
                () -> AcceptanceChecklistService.normalizeAcceptanceResult("合格"));
    }
}
