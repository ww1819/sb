package com.meis.saas.analytics.support;

import com.meis.saas.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** ANA-MAP-PERIOD-01 / PLT-DELIVER-QA-01：区间命中与分摊（含异常）。 */
class BenefitMappingPeriodSupportTest {

    @Test
    void isEffectiveOn_openEnded() {
        LocalDate from = LocalDate.of(2026, 6, 1);
        assertTrue(BenefitMappingPeriodSupport.isEffectiveOn(LocalDate.of(2026, 6, 1), from, null));
        assertTrue(BenefitMappingPeriodSupport.isEffectiveOn(LocalDate.of(2026, 12, 8), from, null));
        assertFalse(BenefitMappingPeriodSupport.isEffectiveOn(LocalDate.of(2026, 5, 31), from, null));
    }

    @Test
    void isEffectiveOn_halfOpen() {
        LocalDate from = LocalDate.of(2025, 1, 1);
        LocalDate to = LocalDate.of(2026, 6, 1);
        assertTrue(BenefitMappingPeriodSupport.isEffectiveOn(LocalDate.of(2026, 5, 31), from, to));
        assertFalse(BenefitMappingPeriodSupport.isEffectiveOn(LocalDate.of(2026, 6, 1), from, to));
    }

    @Test
    void applyRatio_half() {
        assertEquals(new BigDecimal("1680.00"),
                BenefitMappingPeriodSupport.applyRatio(new BigDecimal("3360"), 50));
        assertEquals(new BigDecimal("3360.00"),
                BenefitMappingPeriodSupport.applyRatio(new BigDecimal("3360"), 100));
    }

    @Test
    void applyRatio_rejectsNegative() {
        BizException ex = assertThrows(BizException.class,
                () -> BenefitMappingPeriodSupport.toRatio(-1));
        assertEquals(400, ex.getCode());
    }

    @Test
    void assertNoOverlap_detects() {
        List<Map<String, Object>> rows = List.of(Map.of(
                "id", "1",
                "effective_from", LocalDate.of(2026, 1, 1)
                // effective_to null = open
        ));
        assertThrows(BizException.class, () ->
                BenefitMappingPeriodSupport.assertNoOverlap(
                        LocalDate.of(2026, 3, 1), null, rows, "2"));
        assertDoesNotThrow(() ->
                BenefitMappingPeriodSupport.assertNoOverlap(
                        LocalDate.of(2026, 3, 1), null, rows, "1"));
    }

    @Test
    void normalizeChangeMode() {
        assertEquals("correct", BenefitMappingPeriodSupport.normalizeChangeMode("比例修正"));
        assertEquals("change", BenefitMappingPeriodSupport.normalizeChangeMode("真变更"));
        assertEquals("create", BenefitMappingPeriodSupport.normalizeChangeMode("create"));
    }
}
