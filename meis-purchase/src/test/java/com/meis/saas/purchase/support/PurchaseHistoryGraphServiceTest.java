package com.meis.saas.purchase.support;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class PurchaseHistoryGraphServiceTest {

    @Test
    void bfsFindsShortestPath() {
        List<Map<String, Object>> nodes = List.of(
                Map.of("id", "a"), Map.of("id", "b"), Map.of("id", "c"), Map.of("id", "d"));
        List<Map<String, Object>> edges = List.of(
                Map.of("from", "a", "to", "b"),
                Map.of("from", "b", "to", "c"),
                Map.of("from", "a", "to", "d"),
                Map.of("from", "d", "to", "c"));
        List<String> path = PurchaseHistoryGraphService.bfsPath(nodes, edges, "a", "c");
        assertEquals(List.of("a", "b", "c"), path);
    }

    @Test
    void analyzeCountsComponents() {
        List<Map<String, Object>> nodes = List.of(
                Map.of("id", "a", "node_type", "doc"),
                Map.of("id", "b", "node_type", "doc"),
                Map.of("id", "c", "node_type", "device"));
        List<Map<String, Object>> edges = List.of(Map.of("from", "a", "to", "b"));
        Map<String, Object> a = PurchaseHistoryGraphService.analyzeGraph(nodes, edges);
        assertEquals(2, a.get("components"));
        assertEquals(1L, a.get("device_count"));
    }
}
