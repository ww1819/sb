package com.meis.saas.asset.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.meis.saas.common.asset.DeviceStatusPeriodService;
import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.page.PageQuery;
import com.meis.saas.common.page.PageResult;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import com.meis.saas.common.rbac.DataScopeHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * AST-FIN-SYNC-01：财务台账同步入软件壳。
 * 一期：Mock 拉数 + 冲突策略默认 skip_existing；真院方接口待接入。
 */
@Service
@RequiredArgsConstructor
public class FinanceAssetSyncService {
    private static final String BATCH = "finance_asset_sync_batch";
    private static final String ITEM = "finance_asset_sync_item";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final JdbcTemplate jdbc;
    private final DeviceStatusPeriodService statusPeriodService;

    public PageResult<Map<String, Object>> page(PageQuery query) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        where.append(SoftDeleteSupport.notDeletedClause(jdbc, BATCH, "b"));
        List<Object> args = new ArrayList<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            where.append(" AND (b.batch_no ILIKE ? OR b.source_system ILIKE ? OR b.remark ILIKE ?) ");
            String kw = "%" + query.getKeyword().trim() + "%";
            args.add(kw);
            args.add(kw);
            args.add(kw);
        }
        DataScopeHelper.append(where, args, jdbc, "b.created_by", null);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM finance_asset_sync_batch b" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(query.limit());
        pageArgs.add(query.offset());
        var rows = jdbc.queryForList("""
                SELECT b.* FROM finance_asset_sync_batch b
                """ + where + " ORDER BY b.created_at DESC NULLS LAST LIMIT ? OFFSET ?", pageArgs.toArray());
        return PageResult.of(rows, total != null ? total : 0, query.getPage(), query.getSize());
    }

    public Map<String, Object> get(UUID id) {
        var rows = jdbc.queryForList("""
                SELECT * FROM finance_asset_sync_batch WHERE id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, BATCH, null), id);
        if (rows.isEmpty()) throw new BizException(404, "同步批次不存在");
        Map<String, Object> batch = new LinkedHashMap<>(rows.get(0));
        batch.put("items", jdbc.queryForList("""
                SELECT * FROM finance_asset_sync_item WHERE batch_id = ?::uuid
                """ + SoftDeleteSupport.notDeletedClause(jdbc, ITEM, null) + """
                ORDER BY created_at
                """, id));
        return batch;
    }

    /** Mock 拉取并按冲突策略落库（可 dryRun）。 */
    @Transactional
    public Map<String, Object> pullMock(boolean dryRun, String client) {
        String policy = readConflictPolicy();
        UUID batchId = UUID.randomUUID();
        String batchNo = "FS" + System.currentTimeMillis();
        Map<String, Object> audit = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, BATCH, audit);

        jdbc.update("""
                INSERT INTO finance_asset_sync_batch (
                  id, batch_no, source_system, sync_mode, status, conflict_policy,
                  started_at, remark, created_by, created_by_name, is_deleted, create_channel
                ) VALUES (
                  ?::uuid, ?, 'mock', 'pull', 'running', ?,
                  NOW(), ?, ?::uuid, ?, 0, ?
                )
                """,
                batchId, batchNo, policy,
                dryRun ? "Mock 预览（不落台账）" : "Mock 拉取执行",
                audit.get("created_by"), audit.get("created_by_name"),
                client == null ? "web" : client);

        List<Map<String, Object>> incoming = mockIncoming();
        int created = 0, skipped = 0, conflict = 0;
        for (Map<String, Object> row : incoming) {
            String code = Objects.toString(row.get("device_code"), "").trim();
            String name = Objects.toString(row.get("device_name"), "").trim();
            String ext = Objects.toString(row.get("external_ref"), code);
            UUID matchId = null;
            String action = "create";
            String reason = null;
            String status = "pending";

            if (code.isEmpty()) {
                action = "conflict";
                reason = "缺少设备编码";
                status = "failed";
                conflict++;
            } else {
                var exists = jdbc.queryForList("""
                        SELECT id FROM medical_device WHERE device_code = ?
                        """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null) + " LIMIT 1",
                        code);
                if (!exists.isEmpty()) {
                    matchId = UUID.fromString(exists.get(0).get("id").toString());
                    if ("overwrite".equals(policy)) {
                        action = "update";
                        reason = "策略 overwrite（一期未真正覆盖字段，仅记动作）";
                        status = dryRun ? "preview" : "skipped_impl";
                        skipped++;
                    } else if ("manual".equals(policy)) {
                        action = "conflict";
                        reason = "已存在，待人工确认";
                        status = "pending";
                        conflict++;
                    } else {
                        // skip_existing
                        action = "skip";
                        reason = "编码已存在，跳过";
                        status = "done";
                        skipped++;
                    }
                } else if (!dryRun) {
                    matchId = createDevice(row, client);
                    action = "create";
                    status = "done";
                    created++;
                } else {
                    action = "create";
                    status = "preview";
                    created++;
                }
            }

            UUID itemId = UUID.randomUUID();
            String payload;
            try {
                payload = JSON.writeValueAsString(row);
            } catch (Exception e) {
                payload = String.valueOf(row);
            }
            Map<String, Object> ia = new LinkedHashMap<>();
            SoftDeleteSupport.applyInsertAudit(jdbc, ITEM, ia);
            jdbc.update("""
                    INSERT INTO finance_asset_sync_item (
                      id, batch_id, batch_no, external_ref, device_code, device_name, brand, model, serial_number,
                      match_device_id, action, conflict_reason, payload_json, status, remark,
                      created_by, created_by_name, is_deleted, create_channel
                    ) VALUES (
                      ?::uuid, ?::uuid, ?, ?, ?, ?, ?, ?, ?,
                      ?::uuid, ?, ?, ?, ?, ?,
                      ?::uuid, ?, 0, ?
                    )
                    """,
                    itemId, batchId, batchNo, ext, code, name,
                    row.get("brand"), row.get("model"), row.get("serial_number"),
                    matchId, action, reason, payload, status, reason,
                    ia.get("created_by"), ia.get("created_by_name"),
                    client == null ? "web" : client);
        }

        String finalStatus = dryRun ? "completed" : "completed";
        jdbc.update("""
                UPDATE finance_asset_sync_batch SET
                  status = ?, total_count = ?, created_count = ?, skipped_count = ?, conflict_count = ?,
                  finished_at = NOW(), updated_at = NOW()
                WHERE id = ?::uuid
                """, finalStatus, incoming.size(), created, skipped, conflict, batchId);
        return get(batchId);
    }

    private UUID createDevice(Map<String, Object> row, String client) {
        UUID id = UUID.randomUUID();
        Map<String, Object> audit = new LinkedHashMap<>();
        SoftDeleteSupport.applyInsertAudit(jdbc, "medical_device", audit);
        jdbc.update("""
                INSERT INTO medical_device (
                  id, device_code, device_name, brand, model, serial_number,
                  device_status, is_active, remark,
                  created_by, created_by_name, is_deleted, create_channel
                ) VALUES (
                  ?::uuid, ?, ?, ?, ?, ?,
                  'normal', TRUE, ?,
                  ?::uuid, ?, 0, ?
                )
                """,
                id, row.get("device_code"), row.get("device_name"),
                row.get("brand"), row.get("model"), row.get("serial_number"),
                "财务同步建档 " + Objects.toString(row.get("external_ref"), ""),
                audit.get("created_by"), audit.get("created_by_name"),
                client == null ? "web" : client);
        statusPeriodService.ensureInitialPeriodIfMissing(id);
        return id;
    }

    private String readConflictPolicy() {
        try {
            var rows = jdbc.queryForList(
                    "SELECT config_value FROM sys_config WHERE config_key = 'fin_sync.conflict_policy' LIMIT 1");
            if (!rows.isEmpty() && rows.get(0).get("config_value") != null) {
                String v = rows.get(0).get("config_value").toString().trim();
                if (!v.isEmpty()) return v;
            }
        } catch (Exception ignored) {
        }
        return "skip_existing";
    }

    /** Mock 院方财务资产清单（联调桩）。 */
    private List<Map<String, Object>> mockIncoming() {
        long ts = System.currentTimeMillis() % 100000;
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(Map.of(
                "external_ref", "FIN-MOCK-" + ts + "-1",
                "device_code", "FIN-MOCK-" + ts + "-A",
                "device_name", "Mock同步呼吸机",
                "brand", "MockBrand",
                "model", "M-100",
                "serial_number", "SN" + ts + "A"));
        list.add(Map.of(
                "external_ref", "FIN-MOCK-" + ts + "-2",
                "device_code", "FIN-MOCK-" + ts + "-B",
                "device_name", "Mock同步监护仪",
                "brand", "MockBrand",
                "model", "M-200",
                "serial_number", "SN" + ts + "B"));
        // 第三条：若库中已有任意设备，用其编码制造 skip 场景
        var any = jdbc.queryForList("""
                SELECT device_code, device_name FROM medical_device
                WHERE device_code IS NOT NULL
                """ + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null) + """
                ORDER BY created_at DESC NULLS LAST LIMIT 1
                """);
        if (!any.isEmpty()) {
            Map<String, Object> skip = new LinkedHashMap<>();
            skip.put("external_ref", "FIN-MOCK-EXIST-" + ts);
            skip.put("device_code", any.get(0).get("device_code"));
            skip.put("device_name", any.get(0).get("device_name"));
            skip.put("brand", "Exist");
            skip.put("model", "—");
            skip.put("serial_number", "");
            list.add(skip);
        }
        return list;
    }
}
