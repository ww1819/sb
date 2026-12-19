package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PurchaseUnitSlotRulesTest {

    @Test
    void declaredCount_qtyOnly_orPickOnly() {
        assertEquals(3, PurchaseUnitSlotRules.resolveDeclaredCount(3, List.of(), List.of()));
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        assertEquals(2, PurchaseUnitSlotRules.resolveDeclaredCount(null, List.of(a, b), List.of()));
        UUID pre = UUID.randomUUID();
        assertEquals(1, PurchaseUnitSlotRules.resolveDeclaredCount(null, List.of(), List.of(pre)));
        assertEquals(2, PurchaseUnitSlotRules.resolveDeclaredCount(2, List.of(a), List.of(pre)));
    }

    @Test
    void declaredCount_bothMustMatch() {
        UUID a = UUID.randomUUID();
        assertEquals(1, PurchaseUnitSlotRules.resolveDeclaredCount(1, List.of(a), List.of()));
        BizException ex = assertThrows(BizException.class,
                () -> PurchaseUnitSlotRules.resolveDeclaredCount(2, List.of(a), List.of()));
        assertEquals(400, ex.getCode());
    }

    @Test
    void declaredCount_requiresQtyOrPick() {
        BizException ex = assertThrows(BizException.class,
                () -> PurchaseUnitSlotRules.resolveDeclaredCount(null, List.of(), List.of()));
        assertEquals(400, ex.getCode());
    }

    @Test
    void decrease_blockedWhenBoundWouldBeRemoved() {
        BizException ex = assertThrows(BizException.class,
                () -> PurchaseUnitSlotRules.assertDecreaseAllowed(3, 2, 1));
        assertEquals(400, ex.getCode());
        PurchaseUnitSlotRules.assertDecreaseAllowed(3, 1, 2);
    }

    @Test
    void quantity_mustBePositiveInt() {
        assertEquals(2, PurchaseUnitSlotRules.requirePositiveInt("2", "台数"));
        assertThrows(BizException.class, () -> PurchaseUnitSlotRules.requirePositiveInt("1.5", "台数"));
        assertThrows(BizException.class, () -> PurchaseUnitSlotRules.requirePositiveInt(0, "台数"));
    }

    @Test
    void statusLabel_chinese() {
        assertEquals("待绑定", PurchaseUnitSlotRules.statusLabel("unbound"));
        assertEquals("已折返", PurchaseUnitSlotRules.statusLabel("superseded"));
        assertEquals("CH-DEMO-004-U01", PurchaseUnitSlotRules.slotNo("CH-DEMO-004", 1));
    }
}
