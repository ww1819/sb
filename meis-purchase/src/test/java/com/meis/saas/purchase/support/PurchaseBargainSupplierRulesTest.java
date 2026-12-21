package com.meis.saas.purchase.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PUR-BARGAIN-SUP-01：议价供应商名称去空格后全等匹配。 */
class PurchaseBargainSupplierRulesTest {

    @Test
    void trimThenExactMatch() {
        assertEquals("华东医疗", PurchaseBargainSupplierRules.normalizeName("  华东医疗  "));
        assertTrue(PurchaseBargainSupplierRules.namesEqual(" 华东医疗 ", "华东医疗"));
        assertFalse(PurchaseBargainSupplierRules.namesEqual("华东医疗", "华东医疗设备"));
        assertFalse(PurchaseBargainSupplierRules.namesEqual("华东医疗", "华东 医疗"));
        assertNull(PurchaseBargainSupplierRules.normalizeName("   "));
        assertNull(PurchaseBargainSupplierRules.normalizeName(null));
    }

    @Test
    void clipContactFields() {
        assertEquals("张三", PurchaseBargainSupplierRules.clip(" 张三 ", 50));
        assertEquals("12345678901234567890", PurchaseBargainSupplierRules.clip("12345678901234567890111", 20));
        assertNull(PurchaseBargainSupplierRules.clip("  ", 20));
    }
}
