package com.meis.saas.common.master;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SupplierNameRulesTest {

    @Test
    void trimThenExactMatch() {
        assertEquals("华东医疗", SupplierNameRules.normalizeName("  华东医疗  "));
        assertTrue(SupplierNameRules.namesEqual(" 华东医疗 ", "华东医疗"));
        assertFalse(SupplierNameRules.namesEqual("华东医疗", "华东医疗设备"));
        assertFalse(SupplierNameRules.namesEqual("华东医疗", "华东 医疗"));
        assertNull(SupplierNameRules.normalizeName("   "));
        assertNull(SupplierNameRules.normalizeName(null));
    }

    @Test
    void clipContactFields() {
        assertEquals("张三", SupplierNameRules.clip(" 张三 ", 50));
        assertEquals("12345678901234567890", SupplierNameRules.clip("12345678901234567890111", 20));
        assertNull(SupplierNameRules.clip("  ", 20));
    }
}
