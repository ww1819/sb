package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PUR-APPLY-CREATE-ITEM-01：空明细、空白名称不可保存或提交。 */
class PurchasePlanItemRulesTest {

    @Test
    void emptyOrBlankName_rejected() {
        BizException empty = assertThrows(BizException.class, () -> PurchasePlanItemRules.requireNamedItems(List.of()));
        assertEquals(400, empty.getCode());
        assertTrue(empty.getMessage().contains("至少保留一条明细"));

        BizException blank = assertThrows(
                BizException.class,
                () -> PurchasePlanItemRules.requireNamedItems(List.of(Map.of("device_name", "  ")))
        );
        assertEquals(400, blank.getCode());

        assertThrows(BizException.class, () -> PurchasePlanItemRules.requireNamedItems(null));
    }

    @Test
    void namedItem_ok() {
        assertEquals(1, PurchasePlanItemRules.namedItemCount(List.of(
                Map.of("device_name", ""),
                Map.of("device_name", "监护仪")
        )));
        assertDoesNotThrow(() -> PurchasePlanItemRules.requireNamedItems(List.of(
                Map.of("device_name", "监护仪", "specification", "S1")
        )));
    }
}
