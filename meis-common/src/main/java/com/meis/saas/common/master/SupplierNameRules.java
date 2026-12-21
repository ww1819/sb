package com.meis.saas.common.master;

/**
 * 供应商名称：去掉首尾空格后按全等匹配。
 */
public final class SupplierNameRules {
    private SupplierNameRules() {}

    public static String normalizeName(Object raw) {
        if (raw == null) return null;
        String s = String.valueOf(raw).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        return s;
    }

    public static boolean namesEqual(Object left, Object right) {
        String a = normalizeName(left);
        String b = normalizeName(right);
        return a != null && a.equals(b);
    }

    public static String clip(String value, int maxLen) {
        if (value == null) return null;
        String s = value.trim();
        if (s.isEmpty()) return null;
        if (s.length() <= maxLen) return s;
        return s.substring(0, maxLen);
    }
}
