package com.meis.saas.purchase.support;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AST-LC-DEMO-04：大型设备许可门禁无库规则。 */
class PurchaseLicenseGateUnitTest {

    @Test
    void isLarge_byFlagOrClass() {
        assertTrue(PurchaseComplianceSupport.isLargeEquipmentRow(true, null));
        assertTrue(PurchaseComplianceSupport.isLargeEquipmentRow(1, null));
        assertTrue(PurchaseComplianceSupport.isLargeEquipmentRow(false, "class_a"));
        assertFalse(PurchaseComplianceSupport.isLargeEquipmentRow(false, null));
        assertFalse(PurchaseComplianceSupport.isLargeEquipmentRow(null, ""));
    }

    @Test
    void licenseHandleLabel_chinese() {
        assertEquals("未办理", PurchaseComplianceSupport.licenseHandleLabel("pending"));
        assertEquals("已获证", PurchaseComplianceSupport.licenseHandleLabel("certified"));
        assertEquals("不适用", PurchaseComplianceSupport.licenseHandleLabel("na"));
    }

    @Test
    void licenseGap_processingStillGap() {
        Map<String, Object> item = new HashMap<>();
        item.put("device_name", "麻醉机");
        item.put("is_large_equipment", true);
        item.put("license_handle_status", "processing");
        String core = PurchaseComplianceSupport.licenseBiddingGapCore(item);
        assertTrue(core != null && core.contains("麻醉机"));
    }

    @Test
    void licenseGap_na_stillGap_certifiedClear() {
        // 大型设备仅「已获证且未过期」可清空缺口；na/processing/pending 均有缺口文案
        Map<String, Object> na = new HashMap<>();
        na.put("device_name", "麻醉机");
        na.put("is_large_equipment", true);
        na.put("license_handle_status", "na");
        String naCore = PurchaseComplianceSupport.licenseBiddingGapCore(na);
        assertTrue(naCore != null && naCore.contains("不适用"));

        Map<String, Object> ok = new HashMap<>();
        ok.put("device_name", "麻醉机");
        ok.put("large_equipment_class", "class_b");
        ok.put("license_handle_status", "certified");
        assertNull(PurchaseComplianceSupport.licenseBiddingGapCore(ok));
    }

    @Test
    void centralizedMethod_detect() {
        assertTrue(PurchaseComplianceSupport.isCentralizedMethod("centralized"));
        assertTrue(PurchaseComplianceSupport.isTruthy("1"));
        assertTrue(PurchaseComplianceSupport.isTruthy(true));
        assertFalse(PurchaseComplianceSupport.isTruthy(0));
    }
}
