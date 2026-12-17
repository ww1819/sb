package com.meis.saas.purchase.support;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PUR-STATUS-ORTHO-01：标包执行推进门禁（无库）。 */
class PurchaseOrthoExecTest {

    @Test
    void openBid_allowsClarifyOrSkipToBidding() {
        assertEquals(List.of("clarifying", "bidding"),
                PurchaseBidService.allowedExecNext("public_bidding", "none"));
        assertEquals(List.of("clarifying", "bidding"),
                PurchaseBidService.allowedExecNext("invite_bid", "none"));
        assertEquals(List.of("opened"),
                PurchaseBidService.allowedExecNext("public_bidding", "bidding"));
        assertEquals(List.of("awarded"),
                PurchaseBidService.allowedExecNext("invite_bid", "evaluating"));
    }

    @Test
    void negotiateMethods_shortChain() {
        for (String m : List.of("single_source", "competitive_negotiation", "inquiry")) {
            assertEquals(List.of("bidding"), PurchaseBidService.allowedExecNext(m, "none"));
            assertEquals(List.of("awarded"), PurchaseBidService.allowedExecNext(m, "bidding"));
            assertTrue(PurchaseBidService.allowedExecNext(m, "awarded").isEmpty());
        }
    }
}
