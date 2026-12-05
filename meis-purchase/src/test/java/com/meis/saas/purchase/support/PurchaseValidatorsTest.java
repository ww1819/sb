package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PUR-QA-01：付款比例硬拦等无库依赖规则。 */
class PurchaseValidatorsTest {

    @Test
    void paymentRatio_emptyOrNoRatio_ok() {
        assertDoesNotThrow(() -> PurchaseValidators.validatePaymentRatioTotal(null));
        assertDoesNotThrow(() -> PurchaseValidators.validatePaymentRatioTotal(List.of()));
        assertDoesNotThrow(() -> PurchaseValidators.validatePaymentRatioTotal(List.of(
                payment(null),
                payment(0)
        )));
    }

    @Test
    void paymentRatio_equals100_ok() {
        assertDoesNotThrow(() -> PurchaseValidators.validatePaymentRatioTotal(List.of(
                payment(30),
                payment(70)
        )));
        assertDoesNotThrow(() -> PurchaseValidators.validatePaymentRatioTotal(List.of(
                payment(33.33),
                payment(33.33),
                payment(33.34)
        )));
    }

    @Test
    void paymentRatio_over100_rejected() {
        BizException ex = assertThrows(BizException.class,
                () -> PurchaseValidators.validatePaymentRatioTotal(List.of(
                        payment(60),
                        payment(50)
                )));
        assertTrue(ex.getMessage().contains("不能超过100"));
    }

    @Test
    void paymentRatio_under100_rejected() {
        BizException ex = assertThrows(BizException.class,
                () -> PurchaseValidators.validatePaymentRatioTotal(List.of(
                        payment(40),
                        payment(50)
                )));
        assertTrue(ex.getMessage().contains("须等于100"));
    }

    @Test
    void paymentRatio_ignoresZeroWhenOthersSum100() {
        assertDoesNotThrow(() -> PurchaseValidators.validatePaymentRatioTotal(List.of(
                payment(100),
                payment(0),
                payment(null)
        )));
    }

    private static Map<String, Object> payment(Object ratio) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("payment_ratio", ratio);
        m.put("payment_amount", 1);
        return m;
    }
}
