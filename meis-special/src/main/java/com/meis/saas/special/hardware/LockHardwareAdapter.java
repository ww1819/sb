package com.meis.saas.special.hardware;

import java.util.Map;

/**
 * PLT-HW-OPT-01：智能锁厂商适配器。业务域只依赖本接口，禁止绑死单一 SDK。
 */
public interface LockHardwareAdapter {
    /** 适配器编码（与 device_lock_pair.vendor_code 对齐；mock 为默认）。 */
    String vendorCode();

    /** 开锁；无硬件或 Mock 时返回成功。 */
    HardwareResult open(Map<String, Object> lockPair);

    /** 合扣/关锁。 */
    HardwareResult close(Map<String, Object> lockPair);

    record HardwareResult(boolean success, String message, boolean mocked) {
        public static HardwareResult okMock(String msg) {
            return new HardwareResult(true, msg, true);
        }

        public static HardwareResult ok(String msg) {
            return new HardwareResult(true, msg, false);
        }

        public static HardwareResult fail(String msg) {
            return new HardwareResult(false, msg, false);
        }
    }
}
