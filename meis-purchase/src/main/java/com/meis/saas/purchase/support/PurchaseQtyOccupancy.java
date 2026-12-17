package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** PUR-ORTHO-LINK §5.12.8：同链有效引用数量不溢出（无库）。 */
public final class PurchaseQtyOccupancy {
    private PurchaseQtyOccupancy() {}

    public static BigDecimal bd(Object o) {
        if (o == null) return BigDecimal.ZERO;
        if (o instanceof BigDecimal b) return b;
        if (o instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        try {
            return new BigDecimal(String.valueOf(o).trim());
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    public static BigDecimal available(BigDecimal sourceQty, BigDecimal otherOccupied) {
        BigDecimal src = sourceQty == null ? BigDecimal.ZERO : sourceQty;
        BigDecimal occ = otherOccupied == null ? BigDecimal.ZERO : otherOccupied;
        BigDecimal left = src.subtract(occ);
        return left.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : left;
    }

    /**
     * @param sourceQty     来源行数量
     * @param thisQty       本组拟占用
     * @param otherOccupied 其它有效下游已占用（不含本组）
     */
    public static void assertNoOverflow(BigDecimal sourceQty, BigDecimal thisQty, BigDecimal otherOccupied,
                                        String sourceLabel) {
        BigDecimal src = sourceQty == null ? BigDecimal.ZERO : sourceQty;
        BigDecimal qty = thisQty == null ? BigDecimal.ZERO : thisQty;
        BigDecimal other = otherOccupied == null ? BigDecimal.ZERO : otherOccupied;
        if (qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(400, "引用数量须大于 0" + (sourceLabel != null ? "（" + sourceLabel + "）" : ""));
        }
        if (qty.compareTo(src) > 0) {
            throw new BizException(400, "引用数量不能超过来源数量 "
                    + src.stripTrailingZeros().toPlainString()
                    + (sourceLabel != null ? "（" + sourceLabel + "）" : ""));
        }
        BigDecimal left = available(src, other);
        if (qty.compareTo(left) > 0) {
            throw new BizException(400, "引用数量溢出：来源 "
                    + src.stripTrailingZeros().toPlainString()
                    + "，其它有效已占 "
                    + other.stripTrailingZeros().toPlainString()
                    + "，剩余 "
                    + left.stripTrailingZeros().toPlainString()
                    + (sourceLabel != null ? "（" + sourceLabel + "）" : ""));
        }
    }

    public static BigDecimal normalizeQty(BigDecimal qty) {
        if (qty == null) return BigDecimal.ZERO;
        return qty.setScale(4, RoundingMode.HALF_UP);
    }
}
