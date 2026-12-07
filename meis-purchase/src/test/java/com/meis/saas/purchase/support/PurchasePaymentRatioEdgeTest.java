package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AST-LC-DEMO-04：付款比例边界（字符串比例、单节点 100）。 */
class PurchasePaymentRatioEdgeTest {

    @Test
    void singleNode100_ok() {
        assertDoesNotThrow(() -> PurchaseValidators.validatePaymentRatioTotal(List.of(
                payment("100")
        )));
    }

    @Test
    void stringRatios_sum100_ok() {
        assertDoesNotThrow(() -> PurchaseValidators.validatePaymentRatioTotal(List.of(
                payment("30.5"),
                payment("69.5")
        )));
    }

    @Test
    void stringRatios_over_rejected() {
        BizException ex = assertThrows(BizException.class,
                () -> PurchaseValidators.validatePaymentRatioTotal(List.of(
                        payment("40"),
                        payment("70")
                )));
        assertTrue(ex.getMessage().contains("不能超过100"));
    }

    private static Map<String, Object> payment(Object ratio) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("payment_ratio", ratio);
        m.put("payment_amount", 1000);
        return m;
    }
}
