package com.meis.saas.purchase.support;

import com.meis.saas.common.master.SupplierNameRules;

/**
 * PUR-BARGAIN-SUP-01：议价供应商名称去掉首尾空格后按全等匹配。
 */
public final class PurchaseBargainSupplierRules {
    private PurchaseBargainSupplierRules() {}

    public static String normalizeName(Object raw) {
        return SupplierNameRules.normalizeName(raw);
    }

    public static boolean namesEqual(Object left, Object right) {
        return SupplierNameRules.namesEqual(left, right);
    }

    public static String clip(String value, int maxLen) {
        return SupplierNameRules.clip(value, maxLen);
    }
}
