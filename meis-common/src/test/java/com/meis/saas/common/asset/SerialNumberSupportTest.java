package com.meis.saas.common.asset;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SerialNumberSupportTest {

    @Test
    void normalize_trimsAndBlankToNull() {
        assertEquals("SN-01", SerialNumberSupport.normalize("  SN-01  "));
        assertNull(SerialNumberSupport.normalize("   "));
        assertNull(SerialNumberSupport.normalize(null));
    }

    @Test
    void placeholder_notUniqueKey() {
        assertTrue(SerialNumberSupport.isPlaceholder(""));
        assertTrue(SerialNumberSupport.isPlaceholder("无"));
        assertTrue(SerialNumberSupport.isPlaceholder("N/A"));
        assertTrue(SerialNumberSupport.isPlaceholder("-"));
        assertFalse(SerialNumberSupport.isPlaceholder("SN-01"));
        assertNull(SerialNumberSupport.uniqueKey("NA"));
        assertEquals("ABC", SerialNumberSupport.uniqueKey(" ABC "));
    }

    @Test
    void needChoose_onlyWhenSerialHitsMultiple() {
        var a = Map.<String, Object>of("serial_number", "001", "slot_no", "U01", "chain_no", "CH-1");
        var b = Map.<String, Object>of("serial_number", "001", "slot_no", "U02", "chain_no", "CH-2");
        var c = Map.<String, Object>of("serial_number", "SN-9", "slot_no", "U03", "chain_no", "CH-1");
        assertTrue(SerialNumberSupport.needChoose("001", List.of(a, b)));
        assertFalse(SerialNumberSupport.needChoose("CH-1", List.of(a, c)));
        assertFalse(SerialNumberSupport.needChoose("001", List.of(a)));
    }
}
