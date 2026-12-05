package com.meis.saas.common.file;

import com.meis.saas.common.exception.BizException;
import com.meis.saas.common.persistence.SoftDeleteSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

/**
 * REP-HIGH-02：高额维修申请及关联招采材料 → 设备档案（source=repair_high）。
 */
@Service
public class RepairHighDocArchiveService {
    private static final String SOURCE = "repair_high";

    private final JdbcTemplate jdbc;
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${meis.file.base-url:http://127.0.0.1:8092}")
    private String fileBaseUrl;

    public RepairHighDocArchiveService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> archiveByApplyId(UUID applyId, String client) {
        var rows = jdbc.queryForList(
                "SELECT * FROM repair_high_apply WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "repair_high_apply", null),
                applyId);
        if (rows.isEmpty()) throw new BizException(404, "高额维修申请不存在");
        return archiveApply(rows.get(0), client);
    }

    public Map<String, Object> archiveApply(Map<String, Object> apply, String client) {
        UUID deviceId = DeviceArchiveCopySupport.parseUuid(apply.get("device_id"));
        if (deviceId == null) {
            return Map.of("created", 0, "skipped", 0, "message", "申请单未关联设备，已跳过归档");
        }
        Map<String, Object> device = loadDevice(deviceId);
        int created = 0;
        int skipped = 0;

        UUID applyId = DeviceArchiveCopySupport.parseUuid(apply.get("id"));
        if (applyId != null) {
            for (Map<String, Object> file : DeviceArchiveCopySupport.listBizDocs(jdbc, "repair_high_apply", applyId)) {
                int n = DeviceArchiveCopySupport.archiveBizDoc(jdbc, restTemplate, fileBaseUrl,
                        deviceId, device, file, "维修申请", SOURCE, client);
                if (n > 0) created += n; else skipped++;
            }
        }

        UUID planId = DeviceArchiveCopySupport.parseUuid(apply.get("purchase_plan_id"));
        if (planId != null) {
            int[] r = archivePurchasePlanTree(deviceId, device, planId, client);
            created += r[0];
            skipped += r[1];
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("created", created);
        out.put("skipped", skipped);
        out.put("device_id", deviceId.toString());
        return out;
    }

    private int[] archivePurchasePlanTree(UUID deviceId, Map<String, Object> device, UUID planId, String client) {
        int created = 0;
        int skipped = 0;
        LinkedHashMap<String, UUID> refs = new LinkedHashMap<>();
        refs.put("purchase_plan:" + planId, planId);

        var items = jdbc.queryForList(
                "SELECT id FROM purchase_plan_item WHERE plan_id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan_item", null),
                planId);
        for (Map<String, Object> item : items) {
            UUID itemId = DeviceArchiveCopySupport.parseUuid(item.get("id"));
            if (itemId != null) refs.put("purchase_bidding:" + itemId, itemId);
        }

        var plans = jdbc.queryForList(
                "SELECT plan_code, business_chain_no FROM purchase_plan WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_plan", null),
                planId);
        String chainNo = plans.isEmpty() ? null : DeviceArchiveCopySupport.str(plans.get(0).get("business_chain_no"));
        if (chainNo != null) {
            var contracts = jdbc.queryForList(
                    "SELECT id FROM purchase_contract WHERE business_chain_no = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null),
                    chainNo);
            for (Map<String, Object> c : contracts) {
                UUID cid = DeviceArchiveCopySupport.parseUuid(c.get("id"));
                if (cid != null) refs.put("purchase_contract:" + cid, cid);
            }
            var accs = jdbc.queryForList(
                    "SELECT id FROM purchase_acceptance WHERE business_chain_no = ?"
                            + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_acceptance", null),
                    chainNo);
            for (Map<String, Object> a : accs) {
                UUID aid = DeviceArchiveCopySupport.parseUuid(a.get("id"));
                if (aid != null) refs.put("purchase_acceptance:" + aid, aid);
            }
        }

        Map<String, String> titles = Map.of(
                "purchase_plan", "维修招采-计划",
                "purchase_bidding", "维修招采-招标",
                "purchase_contract", "维修招采-合同",
                "purchase_acceptance", "维修招采-验收"
        );

        for (Map.Entry<String, UUID> e : refs.entrySet()) {
            String type = e.getKey().split(":", 2)[0];
            UUID eid = e.getValue();
            String prefix = titles.getOrDefault(type, "维修招采");
            for (Map<String, Object> file : DeviceArchiveCopySupport.listBizDocs(jdbc, type, eid)) {
                int n = DeviceArchiveCopySupport.archiveBizDoc(jdbc, restTemplate, fileBaseUrl,
                        deviceId, device, file, prefix, SOURCE, client);
                if (n > 0) created += n; else skipped++;
            }
            if ("purchase_contract".equals(type)) {
                var contracts = jdbc.queryForList(
                        "SELECT contract_code, contract_name, contract_file_url, acceptance_report_url FROM purchase_contract WHERE id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "purchase_contract", null),
                        eid);
                if (!contracts.isEmpty()) {
                    Map<String, Object> c = contracts.get(0);
                    String code = DeviceArchiveCopySupport.str(c.get("contract_code"));
                    String name = DeviceArchiveCopySupport.str(c.get("contract_name"));
                    String label = (code != null ? code + " " : "") + (name != null ? name : "采购合同");
                    created += DeviceArchiveCopySupport.archiveLegacyUrl(jdbc, restTemplate, fileBaseUrl,
                            deviceId, device, DeviceArchiveCopySupport.str(c.get("contract_file_url")),
                            label + "（合同扫描件）", SOURCE, client);
                    created += DeviceArchiveCopySupport.archiveLegacyUrl(jdbc, restTemplate, fileBaseUrl,
                            deviceId, device, DeviceArchiveCopySupport.str(c.get("acceptance_report_url")),
                            label + "（验收报告）", SOURCE, client);
                }
                var pays = jdbc.queryForList(
                        "SELECT payment_no, invoice_url FROM contract_payment WHERE contract_id = ?::uuid"
                                + SoftDeleteSupport.notDeletedClause(jdbc, "contract_payment", null),
                        eid);
                for (Map<String, Object> p : pays) {
                    String payNo = DeviceArchiveCopySupport.str(p.get("payment_no"));
                    created += DeviceArchiveCopySupport.archiveLegacyUrl(jdbc, restTemplate, fileBaseUrl,
                            deviceId, device, DeviceArchiveCopySupport.str(p.get("invoice_url")),
                            "付款发票" + (payNo != null ? " " + payNo : ""), SOURCE, client);
                }
            }
        }
        return new int[]{created, skipped};
    }

    private Map<String, Object> loadDevice(UUID deviceId) {
        var rows = jdbc.queryForList(
                "SELECT id, device_code, device_name FROM medical_device WHERE id = ?::uuid"
                        + SoftDeleteSupport.notDeletedClause(jdbc, "medical_device", null),
                deviceId);
        if (rows.isEmpty()) throw new BizException(404, "设备不存在");
        return rows.get(0);
    }
}
