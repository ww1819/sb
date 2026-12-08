package com.meis.saas.analytics.support;

import com.meis.saas.common.exception.BizException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * ANA-MAP-PERIOD-01：对照区间命中与收益分摊（无库依赖）。
 */
public final class BenefitMappingPeriodSupport {

    private BenefitMappingPeriodSupport() {
    }

    /** from ≤ day &lt; to（to 空视为无穷）。 */
    public static boolean isEffectiveOn(LocalDate day, LocalDate from, LocalDate to) {
        if (day == null) return false;
        if (from != null && day.isBefore(from)) return false;
        if (to != null && !day.isBefore(to)) return false;
        return true;
    }

    public static boolean isEffectiveOn(LocalDate day, Map<String, Object> row) {
        if (row == null) return false;
        return isEffectiveOn(day, asDate(row.get("effective_from")), asDate(row.get("effective_to")));
    }

    public static List<Map<String, Object>> filterEffectiveOn(LocalDate day, List<Map<String, Object>> rows) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (rows == null) return out;
        for (Map<String, Object> r : rows) {
            if (isEffectiveOn(day, r)) out.add(r);
        }
        return out;
    }

    /** 收入 × 比例% / 100，四舍五入到分。 */
    public static BigDecimal applyRatio(BigDecimal amount, Object ratioPct) {
        BigDecimal base = amount == null ? BigDecimal.ZERO : amount;
        BigDecimal ratio = toRatio(ratioPct);
        return base.multiply(ratio).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal toRatio(Object ratioPct) {
        if (ratioPct == null) return BigDecimal.valueOf(100);
        try {
            BigDecimal r = new BigDecimal(String.valueOf(ratioPct).trim());
            if (r.compareTo(BigDecimal.ZERO) < 0) {
                throw new BizException(400, "收益比例不能为负");
            }
            if (r.compareTo(BigDecimal.valueOf(1000)) > 0) {
                throw new BizException(400, "收益比例过大");
            }
            return r;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(400, "收益比例无效");
        }
    }

    public static void assertNoOverlap(LocalDate from, LocalDate to,
                                       List<Map<String, Object>> sameDeviceChargeRows,
                                       Object excludeId) {
        if (from == null) throw new BizException(400, "生效起始日不能为空");
        if (to != null && !to.isAfter(from)) {
            throw new BizException(400, "生效结束日须晚于起始日");
        }
        if (sameDeviceChargeRows == null) return;
        for (Map<String, Object> r : sameDeviceChargeRows) {
            if (excludeId != null && Objects.equals(String.valueOf(excludeId), String.valueOf(r.get("id")))) {
                continue;
            }
            LocalDate of = asDate(r.get("effective_from"));
            LocalDate ot = asDate(r.get("effective_to"));
            if (of == null) of = LocalDate.of(1970, 1, 1);
            // 区间 [from,to) 与 [of,ot) 相交
            LocalDate a1 = from;
            LocalDate a2 = to == null ? LocalDate.of(9999, 12, 31) : to;
            LocalDate b1 = of;
            LocalDate b2 = ot == null ? LocalDate.of(9999, 12, 31) : ot;
            if (a1.isBefore(b2) && b1.isBefore(a2)) {
                throw new BizException(400, "对照区间与已有段重叠，请调整生效日");
            }
        }
    }

    public static LocalDate asDate(Object v) {
        if (v == null) return null;
        if (v instanceof LocalDate d) return d;
        if (v instanceof java.sql.Date d) return d.toLocalDate();
        if (v instanceof java.util.Date d) {
            return new java.sql.Date(d.getTime()).toLocalDate();
        }
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return null;
        if (s.length() >= 10) s = s.substring(0, 10);
        return LocalDate.parse(s);
    }

    public static String normalizeChangeMode(Object mode) {
        if (mode == null) return null;
        String m = String.valueOf(mode).trim().toLowerCase();
        return switch (m) {
            case "correct", "纠错", "比例修正", "fix" -> "correct";
            case "change", "变更", "真变更", "transfer" -> "change";
            case "create", "new", "新增" -> "create";
            default -> m;
        };
    }
}
