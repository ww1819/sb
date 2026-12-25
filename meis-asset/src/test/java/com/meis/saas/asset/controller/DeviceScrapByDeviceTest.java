package com.meis.saas.asset.controller;

import com.meis.saas.asset.support.LifecycleJdbcFixtures;
import com.meis.saas.common.asset.DeviceStatusPeriodService;
import com.meis.saas.common.persistence.TableColumnCache;
import com.meis.saas.common.result.Result;
import com.meis.saas.common.workflow.ApprovalInstanceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** MOB-16：按设备只读报废进度，过滤已软删。 */
class DeviceScrapByDeviceTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void byDevice_returnsRowsAndFiltersDeleted() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000001");
        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM device_scrap")) {
                return List.of(Map.of(
                        "id", "s1",
                        "scrap_no", "SC-1",
                        "status", "approved",
                        "device_id", deviceId.toString()));
            }
            return List.of();
        });
        DeviceScrapController controller = new DeviceScrapController(
                jdbc, mock(ApprovalInstanceService.class), mock(DeviceStatusPeriodService.class));
        Result<List<Map<String, Object>>> result = controller.byDevice(deviceId);
        assertEquals(0, result.getCode());
        assertEquals(1, result.getData().size());
        assertEquals("SC-1", result.getData().get(0).get("scrap_no"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(jdbc, org.mockito.Mockito.atLeastOnce())
                .queryForList(sql.capture(), org.mockito.ArgumentMatchers.eq(deviceId), org.mockito.ArgumentMatchers.eq(deviceId));
        assertTrue(sql.getAllValues().stream().anyMatch(s ->
                s.contains("FROM device_scrap") && s.contains("is_deleted = 0")));
    }

    @Test
    void byDevice_emptyWhenNoScrap() {
        UUID deviceId = UUID.fromString("a1000020-0000-4000-8000-000000000002");
        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> List.of());
        DeviceScrapController controller = new DeviceScrapController(
                jdbc, mock(ApprovalInstanceService.class), mock(DeviceStatusPeriodService.class));
        Result<List<Map<String, Object>>> result = controller.byDevice(deviceId);
        assertEquals(0, result.getCode());
        assertTrue(result.getData().isEmpty());
    }
}
