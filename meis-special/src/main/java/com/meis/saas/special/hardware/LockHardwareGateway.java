package com.meis.saas.special.hardware;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 按锁对 vendor_code 选择适配器；未知厂商回落 Mock。
 */
@Service
@RequiredArgsConstructor
public class LockHardwareGateway {
    private final List<LockHardwareAdapter> adapters;
    private final MockLockHardwareAdapter mockAdapter;

    public LockHardwareAdapter.HardwareResult open(Map<String, Object> lockPair) {
        return resolve(lockPair).open(lockPair);
    }

    public LockHardwareAdapter.HardwareResult close(Map<String, Object> lockPair) {
        return resolve(lockPair).close(lockPair);
    }

    private LockHardwareAdapter resolve(Map<String, Object> lockPair) {
        String vendor = lockPair != null && lockPair.get("vendor_code") != null
                ? lockPair.get("vendor_code").toString().trim() : "";
        if (vendor.isEmpty() || "mock".equalsIgnoreCase(vendor)) {
            return mockAdapter;
        }
        // 未启用真实硬件时强制 Mock，避免误调厂商
        if (!truthy(lockPair.get("hardware_enabled"))) {
            return mockAdapter;
        }
        return adapters.stream()
                .filter(a -> vendor.equalsIgnoreCase(a.vendorCode()))
                .findFirst()
                .orElse(mockAdapter);
    }

    private static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        String s = Objects.toString(v, "").trim();
        return "true".equalsIgnoreCase(s) || "1".equals(s);
    }
}
