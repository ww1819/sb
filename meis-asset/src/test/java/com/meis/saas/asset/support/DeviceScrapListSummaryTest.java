package com.meis.saas.asset.support;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** WH-UI-35：报废列表台数/摘要规则。 */
class DeviceScrapListSummaryTest {

    @Test
    void threeDevices_showsEtcN() {
        var r = DeviceScrapListSummary.summarize(
                3,
                "DEMO-HIST-001,DEMO-HIST-002,DEMO-HIST-003",
                "监护仪,呼吸机,超声",
                null, null, null);
        assertEquals(3L, r.itemCount());
        assertEquals("DEMO-HIST-001、DEMO-HIST-002 等3台", r.deviceSummary());
    }

    @Test
    void twoOrFewer_showsCodes() {
        var r = DeviceScrapListSummary.summarize(
                2, "A001,A002", "甲,乙", null, null, null);
        assertEquals(2L, r.itemCount());
        assertEquals("A001,A002", r.deviceSummary());
    }

    @Test
    void noItems_fallsBackToHeader() {
        var r = DeviceScrapListSummary.summarize(
                0, "", "", UUID.randomUUID(), "DEMO-HIST-002", "呼吸机");
        assertEquals(1L, r.itemCount());
        assertEquals("DEMO-HIST-002", r.deviceSummary());
    }

    @Test
    void emptyRow_dash() {
        var r = DeviceScrapListSummary.summarize(0, null, null, null, null, null);
        assertEquals(0L, r.itemCount());
        assertEquals("—", r.deviceSummary());
    }
}
