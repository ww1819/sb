package com.meis.saas.common.ops;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AppPlatformContextTest {

    @AfterEach
    void tearDown() {
        AppPlatformContext.clear();
    }

    @Test
    void normalizeAcceptsAndroidIos() {
        assertEquals("android", AppPlatformContext.normalize("Android"));
        assertEquals("ios", AppPlatformContext.normalize("ios"));
        assertEquals("ios", AppPlatformContext.normalize("iPhone"));
        assertNull(AppPlatformContext.normalize("web"));
        assertNull(AppPlatformContext.normalize(null));
    }

    @Test
    void resolveOnlyWhenClientIsApp() {
        AppPlatformContext.setPlatform("android");
        assertEquals("android", AppPlatformContext.resolveForClient("app", null));
        assertNull(AppPlatformContext.resolveForClient("web", null));
        assertNull(AppPlatformContext.resolveForClient("mp", null));
        assertEquals("ios", AppPlatformContext.resolveForClient("app", "ios"));
    }
}
