package com.meis.saas.common.ops;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** PUR-QA-01：多端途径归一。 */
class OpsClientChannelTest {

    @Test
    void of_nullDefaultsWeb() {
        assertEquals("web", OpsClientChannel.of(null));
        assertEquals("web", OpsClientChannel.of(Map.of()));
    }

    @Test
    void of_clientValues() {
        assertEquals("app", OpsClientChannel.of(Map.of("client", "app")));
        assertEquals("mp", OpsClientChannel.of(Map.of("client", "mp")));
        assertEquals("web", OpsClientChannel.of(Map.of("client", "web")));
        assertEquals("mp", OpsClientChannel.of(Map.of("client", "miniprogram")));
    }

    @Test
    void normalize_unknownFallsBackWeb() {
        assertEquals("web", OpsClientChannel.normalize("desktop"));
        assertEquals("web", OpsClientChannel.normalize(""));
        assertEquals("web", OpsClientChannel.normalize(null));
    }
}
