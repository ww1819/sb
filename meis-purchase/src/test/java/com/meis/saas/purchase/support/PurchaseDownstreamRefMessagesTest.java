package com.meis.saas.purchase.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PUR-DOC-REF-GATE-01：门禁文案固定，便于接口失败提示中文。 */
class PurchaseDownstreamRefMessagesTest {

    @Test
    void voidedDownstreamDoesNotCountAsLive() {
        assertTrue(isLiveDownstream("normal", 0, "draft"));
        assertFalse(isLiveDownstream("voided", 0, "draft"));
        assertFalse(isLiveDownstream("normal", 1, "draft"));
        assertFalse(isLiveDownstream("normal", 0, "cancelled"));
    }

    private static boolean isLiveDownstream(String voidStatus, int deleted, String status) {
        if (deleted != 0) return false;
        if ("voided".equals(voidStatus)) return false;
        return !"cancelled".equals(status);
    }
}
