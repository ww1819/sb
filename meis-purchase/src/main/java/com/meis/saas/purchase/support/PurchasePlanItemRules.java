package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;

import java.util.List;
import java.util.Map;

/** PUR-APPLY-CREATE-ITEM-01：采购申请/计划至少一条有效明细。 */
public final class PurchasePlanItemRules {
    private PurchasePlanItemRules() {}

    public static int namedItemCount(List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) return 0;
        int count = 0;
        for (Map<String, Object> item : items) {
            if (item == null) continue;
            Object name = item.get("device_name");
            if (name != null && !name.toString().trim().isEmpty()) count++;
        }
        return count;
    }

    public static void requireNamedItems(List<Map<String, Object>> items) {
        if (namedItemCount(items) == 0) {
            throw new BizException(400, "请至少保留一条明细");
        }
    }
}
