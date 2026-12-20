package com.meis.saas.asset.controller;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeviceExpiryBoardMessageTest {

    @Test
    void emptyRows_noMessage() throws Exception {
        assertEquals("", invoke(List.of(), List.of()));
    }

    @Test
    void licenseAndTraining_warnWithoutBlockingWording() throws Exception {
        String msg = invoke(List.of(Map.of("id", "1")), List.of(Map.of("id", "2")));
        assertTrue(msg.contains("证照到期 1 项"));
        assertTrue(msg.contains("培训授权到期 1 项"));
        assertTrue(msg.contains("请关注后继续办理"));
    }

    @SuppressWarnings("unchecked")
    private static String invoke(List<Map<String, Object>> licenses, List<Map<String, Object>> trainings)
            throws Exception {
        Method m = DeviceExpiryBoardController.class.getDeclaredMethod(
                "buildMessage", List.class, List.class);
        m.setAccessible(true);
        return (String) m.invoke(null, licenses, trainings);
    }
}
