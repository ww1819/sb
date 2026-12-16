package com.meis.saas.purchase.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** PUR-APPLY-TIMELINE-UI-01：阶段事件码 */
class PurchasePlanTimelineSupportTest {

    @Test
    void phaseEventType_prefixed() {
        assertEquals("phase_bidding", PurchasePlanTimelineSupport.phaseEventType("bidding"));
        assertEquals("采购阶段 → 招标中", PurchasePlanTimelineSupport.phaseRemark("bidding"));
    }
}
