package com.meis.saas.purchase.support;

import com.meis.saas.common.exception.BizException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** PUR-TRACE-SLOT-01：台数、勾选与数量变更校验。 */
public final class PurchaseUnitSlotRules {
    public static final int MAX_UNITS = 500;

    private PurchaseUnitSlotRules() {}

    public static int requirePositiveInt(Object raw, String label) {
        if (raw == null || String.valueOf(raw).isBlank()) {
            throw new BizException(400, "请填写" + label);
        }
        BigDecimal n;
        try {
            n = new BigDecimal(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            throw new BizException(400, label + "须为正整数");
        }
        if (n.stripTrailingZeros().scale() > 0 || n.compareTo(BigDecimal.ONE) < 0) {
            throw new BizException(400, label + "须为正整数");
        }
        if (n.compareTo(BigDecimal.valueOf(MAX_UNITS)) > 0) {
            throw new BizException(400, label + "不能超过 " + MAX_UNITS);
        }
        return n.intValue();
    }

    public static int optionalPositiveInt(Object raw, String label) {
        if (raw == null || String.valueOf(raw).isBlank()) return 0;
        return requirePositiveInt(raw, label);
    }

    public static List<UUID> parseIds(Object raw) {
        LinkedHashSet<UUID> ids = new LinkedHashSet<>();
        if (raw == null) return List.of();
        if (raw instanceof Collection<?> col) {
            for (Object o : col) addId(ids, o);
            return new ArrayList<>(ids);
        }
        String s = String.valueOf(raw).trim();
        if (s.isEmpty()) return List.of();
        if (s.startsWith("[") && s.endsWith("]")) {
            s = s.substring(1, s.length() - 1);
        }
        for (String part : s.split("[,;\\s]+")) {
            addId(ids, part);
        }
        return new ArrayList<>(ids);
    }

    /**
     * 补录生效：只填数量、只勾选设备、或两者都填且台数一致。
     * @return 最终台数
     */
    public static int resolveDeclaredCount(Object quantity, List<UUID> deviceIds, List<UUID> preDeviceIds) {
        int picked = (deviceIds == null ? 0 : deviceIds.size()) + (preDeviceIds == null ? 0 : preDeviceIds.size());
        int qty = optionalPositiveInt(quantity, "台数");
        if (qty <= 0 && picked <= 0) {
            throw new BizException(400, "请填写台数，或勾选已有设备");
        }
        if (qty <= 0) return picked;
        if (picked > 0 && picked != qty) {
            throw new BizException(400, "填写的台数须与勾选设备台数一致");
        }
        return qty;
    }

    public static void assertDecreaseAllowed(int currentActive, int boundCount, int target) {
        if (target < 1) throw new BizException(400, "意向台数须为正整数");
        if (target >= currentActive) return;
        int unbound = currentActive - boundCount;
        int needRemove = currentActive - target;
        if (needRemove > unbound) {
            throw new BizException(400, "已绑定台份不能直接减少，请先解除绑定后再调整台数");
        }
    }

    public static String slotNo(String chainNo, int seq) {
        return chainNo + "-U" + String.format("%02d", seq);
    }

    public static String statusLabel(String status) {
        if (status == null) return "—";
        return switch (status) {
            case "unbound" -> "待绑定";
            case "bound" -> "已绑定";
            case "superseded" -> "已折返";
            case "cancelled" -> "已取消";
            default -> status;
        };
    }

    private static void addId(Set<UUID> ids, Object raw) {
        if (raw == null) return;
        String s = String.valueOf(raw).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) return;
        try {
            ids.add(UUID.fromString(s));
        } catch (IllegalArgumentException e) {
            throw new BizException(400, "设备标识无效");
        }
    }
}
