package com.meis.saas.purchase.support;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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

    @Test
    void largeUncertified_hasLicenseGap() {
        Map<String, Object> item = new HashMap<>();
        item.put("device_name", "CT");
        item.put("is_large_equipment", true);
        item.put("license_handle_status", "pending");
        String core = PurchaseComplianceSupport.licenseBiddingGapCore(item);
        assertTrue(core != null && core.contains("未办理") && core.contains("CT"));
    }

    @Test
    void certifiedLarge_noLicenseGap() {
        Map<String, Object> item = new HashMap<>();
        item.put("device_name", "CT");
        item.put("large_equipment_class", "class_a");
        item.put("license_handle_status", "certified");
        assertNull(PurchaseComplianceSupport.licenseBiddingGapCore(item));
    }

    @Test
    void ordinaryRow_noLicenseGap() {
        Map<String, Object> item = new HashMap<>();
        item.put("device_name", "血压计");
        item.put("is_large_equipment", false);
        item.put("license_handle_status", "pending");
        assertNull(PurchaseComplianceSupport.licenseBiddingGapCore(item));
    }
}
