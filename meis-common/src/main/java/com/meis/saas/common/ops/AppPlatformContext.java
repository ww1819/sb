package com.meis.saas.common.ops;

/**
 * 请求级 App 平台（android/ios），供变更日志写 app_platform（MOB-CHANNEL-05 / 约定包 §5.10.7）。
 */
public final class AppPlatformContext {
    public static final String HEADER = "X-Meis-App-Platform";
    private static final ThreadLocal<String> PLATFORM = new ThreadLocal<>();

    private AppPlatformContext() {}

    public static void setPlatform(String raw) {
        String n = normalize(raw);
        if (n == null) {
            PLATFORM.remove();
        } else {
            PLATFORM.set(n);
        }
    }

    public static String getPlatform() {
        return PLATFORM.get();
    }

    public static void clear() {
        PLATFORM.remove();
    }

    /** 仅接受 android|ios；其它返回 null（不污染日志）。 */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String s = raw.trim().toLowerCase();
        if ("android".equals(s) || "ios".equals(s)) return s;
        if ("iphone".equals(s) || "ipad".equals(s)) return "ios";
        return null;
    }

    /** 从 body 或请求头上下文取值；仅当 client 归一为 app 时返回平台。 */
    public static String resolveForClient(String client, Object bodyPlatform) {
        if (!"app".equals(OpsClientChannel.normalize(client))) return null;
        String fromBody = bodyPlatform == null ? null : normalize(String.valueOf(bodyPlatform));
        if (fromBody != null) return fromBody;
        return getPlatform();
    }
}
