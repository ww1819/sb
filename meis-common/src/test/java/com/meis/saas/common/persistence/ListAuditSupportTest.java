package com.meis.saas.common.persistence;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ListAuditSupportTest {

    @Test
    void enrich_fallsBackToCreateSnapshot() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("created_by_name", "张三");
        row.put("created_at", "2026-01-01");
        row.put("create_channel", "web");
        ListAuditSupport.enrich(row);
        assertEquals("realtime", row.get("record_mode"));
        assertEquals("张三", row.get("operate_by_name"));
        assertEquals("2026-01-01", row.get("operate_at"));
        assertEquals("web", row.get("operate_channel"));
    }

    @Test
    void enrich_prefersUpdateSnapshot() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("record_mode", "backfill");
        row.put("created_by_name", "张三");
        row.put("updated_by_name", "李四");
        row.put("created_at", "2026-01-01");
        row.put("updated_at", "2026-01-02");
        row.put("create_channel", "web");
        row.put("update_channel", "app");
        ListAuditSupport.enrich(row);
        assertEquals("backfill", row.get("record_mode"));
        assertEquals("李四", row.get("operate_by_name"));
        assertEquals("2026-01-02", row.get("operate_at"));
        assertEquals("app", row.get("operate_channel"));
    }
}
