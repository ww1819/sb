package com.meis.saas.repair.support;

import com.meis.saas.common.exception.BizException;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * REP-F-02：备件出库数量/库存校验（无库依赖，便于单测）。
 */
public final class SparePartStockSupport {

    private SparePartStockSupport() {
    }

    public static int requirePositiveQty(Object quantity) {
        int qty = toInt(quantity, 0);
        if (qty <= 0) {
            throw new BizException(400, "出库数量须大于 0");
        }
        return qty;
    }

    public static void assertStockSufficient(int stock, int qty, String partCode) {
        if (stock < qty) {
            String code = partCode == null || partCode.isBlank() ? "" : partCode;
            throw new BizException(400, "配件库存不足"
                    + (code.isEmpty() ? "" : "（编码 " + code + "）")
                    + "：库存 " + stock + "，需出库 " + qty);
        }
    }

    public static int toInt(Object v, int defaultVal) {
        if (v == null) return defaultVal;
        if (v instanceof Number n) return n.intValue();
        try {
            return new BigDecimal(String.valueOf(v).trim()).intValue();
        } catch (Exception e) {
            return defaultVal;
        }
    }

    /** 出库单号：BJCK-{工单号尾段}-{明细短码} */
    public static String buildRefNo(Object woNo, UUID partRowId) {
        String wo = woNo == null ? "NA" : String.valueOf(woNo).trim();
        if (wo.isEmpty() || "null".equalsIgnoreCase(wo)) wo = "NA";
        String shortId = partRowId == null ? "0000" : partRowId.toString().replace("-", "");
        if (shortId.length() > 8) shortId = shortId.substring(0, 8);
        return "BJCK-" + wo + "-" + shortId.toUpperCase();
    }
}
