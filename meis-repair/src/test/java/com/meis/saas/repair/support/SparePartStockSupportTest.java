package com.meis.saas.repair.support;

import com.meis.saas.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** REP-F-02 / PLT-DELIVER-QA-01：出库数量与库存校验（含异常路径）。 */
class SparePartStockSupportTest {

    @Test
    void requirePositiveQty_ok() {
        assertEquals(3, SparePartStockSupport.requirePositiveQty(3));
        assertEquals(2, SparePartStockSupport.requirePositiveQty("2"));
    }

    @Test
    void requirePositiveQty_rejectsZeroAndNegative() {
        BizException z = assertThrows(BizException.class, () -> SparePartStockSupport.requirePositiveQty(0));
        assertEquals(400, z.getCode());
        assertThrows(BizException.class, () -> SparePartStockSupport.requirePositiveQty(-1));
        assertThrows(BizException.class, () -> SparePartStockSupport.requirePositiveQty(null));
    }

    @Test
    void assertStockSufficient_ok() {
        assertDoesNotThrow(() -> SparePartStockSupport.assertStockSufficient(5, 3, "P01"));
        assertDoesNotThrow(() -> SparePartStockSupport.assertStockSufficient(3, 3, "P01"));
    }

    @Test
    void assertStockSufficient_rejectsInsufficient() {
        BizException ex = assertThrows(BizException.class,
                () -> SparePartStockSupport.assertStockSufficient(1, 3, "BJ-01"));
        assertEquals(400, ex.getCode());
        assertTrue(ex.getMessage().contains("BJ-01"));
        assertTrue(ex.getMessage().contains("库存 1"));
    }

    @Test
    void buildRefNo_containsWoAndPrefix() {
        UUID id = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        String ref = SparePartStockSupport.buildRefNo("WO-DEMO-001", id);
        assertTrue(ref.startsWith("BJCK-WO-DEMO-001-"));
        assertTrue(ref.contains("AAAAAAAA"));
    }
}
