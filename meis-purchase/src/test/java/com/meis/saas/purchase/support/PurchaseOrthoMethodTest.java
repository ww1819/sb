package com.meis.saas.purchase.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PUR-STATUS-ORTHO-01：标包采购方式码与字典/前端 catalog 对齐（无库）。 */
class PurchaseOrthoMethodTest {

    @Test
    void methods_coverFourAtoE() {
        assertEquals(5, PurchaseBidService.METHODS.size());
        assertTrue(PurchaseBidService.METHODS.contains("public_bidding"));
        assertTrue(PurchaseBidService.METHODS.contains("single_source"));
        assertTrue(PurchaseBidService.METHODS.contains("invite_bid"));
        assertTrue(PurchaseBidService.METHODS.contains("competitive_negotiation"));
        assertTrue(PurchaseBidService.METHODS.contains("inquiry"));
        assertFalse(PurchaseBidService.METHODS.contains("sole_source")); // 历史别名，不进新单
    }
}
