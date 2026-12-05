package com.meis.saas.purchase.support;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PUR-QA-01：验收不合格违约预警文案（无库）。 */
class PurchaseComplianceSupportTest {

    @Test
    void acceptanceFailed_emitsWarning() {
        List<String> warnings = PurchaseComplianceSupport.acceptanceFailedBreachWarnings("failed");
        assertFalse(warnings.isEmpty());
        assertTrue(warnings.get(0).contains("违约") || warnings.get(0).contains("不通过"));
    }

    @Test
    void acceptancePassed_noWarning() {
        assertTrue(PurchaseComplianceSupport.acceptanceFailedBreachWarnings("passed").isEmpty());
        assertTrue(PurchaseComplianceSupport.acceptanceFailedBreachWarnings("pending").isEmpty());
        assertTrue(PurchaseComplianceSupport.acceptanceFailedBreachWarnings(null).isEmpty());
    }
}
