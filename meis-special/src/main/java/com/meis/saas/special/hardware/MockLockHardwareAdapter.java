package com.meis.saas.special.hardware;

import org.springframework.stereotype.Component;

import java.util.Map;

/** 默认 Mock：无硬件/未接厂商时一律成功，供联调与软件先行。 */
@Component
public class MockLockHardwareAdapter implements LockHardwareAdapter {
    @Override
    public String vendorCode() {
        return "mock";
    }

    @Override
    public HardwareResult open(Map<String, Object> lockPair) {
        return HardwareResult.okMock("Mock 开锁成功");
    }

    @Override
    public HardwareResult close(Map<String, Object> lockPair) {
        return HardwareResult.okMock("Mock 合扣成功");
    }
}
