package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PurchaseQtyOccupancyTest {

    @Test
    void available_neverNegative() {
        assertEquals(0, PurchaseQtyOccupancy.available(bd(5), bd(8)).compareTo(BigDecimal.ZERO));
        assertEquals(0, PurchaseQtyOccupancy.available(bd(5), bd(2)).compareTo(bd(3)));
    }

    @Test
    void ok_whenSplitAcrossPackages() {
        assertDoesNotThrow(() -> PurchaseQtyOccupancy.assertNoOverflow(bd(10), bd(4), bd(6), "PP-1"));
    }

    @Test
    void reject_overflow() {
        BizException ex = assertThrows(BizException.class,
                () -> PurchaseQtyOccupancy.assertNoOverflow(bd(10), bd(5), bd(6), "PP-1"));
        assertTrue(ex.getMessage().contains("溢出"));
    }

    @Test
    void reject_overSource() {
        BizException ex = assertThrows(BizException.class,
                () -> PurchaseQtyOccupancy.assertNoOverflow(bd(3), bd(5), bd(0), "PP-1"));
        assertTrue(ex.getMessage().contains("不能超过来源"));
    }

    /** 软删/作废后 otherOccupied 应按 0 计，本组可重新占满来源。 */
    @Test
    void afterRelease_fullSourceReusable() {
        assertDoesNotThrow(() -> PurchaseQtyOccupancy.assertNoOverflow(bd(10), bd(10), bd(0), "released"));
    }

    private static BigDecimal bd(int n) {
        return BigDecimal.valueOf(n);
    }
}
