package com.meis.saas.asset.service;

import com.meis.saas.asset.support.LifecycleJdbcFixtures;
import com.meis.saas.common.audit.EntityChangeLogService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.TableColumnCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 生命周期归属下钻：只读已确认且未软删区间。 */
class DeviceOwnershipPeriodServiceReadTest {

    @AfterEach
    void tearDown() {
        TableColumnCache.invalidate();
    }

    @Test
    void getConfirmed_returnsConfirmedRow() {
        UUID id = UUID.fromString("a1000020-0000-4000-8000-000000000070");
        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM device_ownership_period WHERE id")) {
                return List.of(Map.of(
                        "id", id,
                        "confirm_status", "confirmed",
                        "owner_type", "warehouse",
                        "warehouse_name", "中心库房"
                ));
            }
            return List.of();
        });
        DeviceOwnershipPeriodService svc = new DeviceOwnershipPeriodService(
                jdbc, Mockito.mock(EntityChangeLogService.class));
        Map<String, Object> row = svc.getConfirmed(id);
        assertEquals("confirmed", row.get("confirm_status"));
        assertEquals("中心库房", row.get("warehouse_name"));
    }

    @Test
    void getConfirmed_hidesDraftAndMissing() {
        UUID draftId = UUID.fromString("a1000020-0000-4000-8000-000000000071");
        UUID missingId = UUID.fromString("a1000020-0000-4000-8000-000000000072");
        JdbcTemplate jdbc = LifecycleJdbcFixtures.mockJdbc(sql -> {
            if (sql.contains("FROM device_ownership_period WHERE id")) {
                return List.of(Map.of(
                        "id", draftId,
                        "confirm_status", "draft",
                        "owner_type", "dept"
                ));
            }
            return List.of();
        });
        DeviceOwnershipPeriodService svc = new DeviceOwnershipPeriodService(
                jdbc, Mockito.mock(EntityChangeLogService.class));
        BizException draft = assertThrows(BizException.class, () -> svc.getConfirmed(draftId));
        assertEquals(404, draft.getCode());

        JdbcTemplate emptyJdbc = LifecycleJdbcFixtures.mockJdbc(sql -> List.of());
        DeviceOwnershipPeriodService emptySvc = new DeviceOwnershipPeriodService(
                emptyJdbc, Mockito.mock(EntityChangeLogService.class));
        BizException missing = assertThrows(BizException.class, () -> emptySvc.getConfirmed(missingId));
        assertEquals(404, missing.getCode());
    }
}
