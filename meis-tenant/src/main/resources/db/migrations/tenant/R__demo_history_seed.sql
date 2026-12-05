-- DEV-BATCH-01：演示多段历史种子（幂等；固定 UUID）
-- 覆盖：归属/位置/换件/电流标签绑/锁绑/手工审核/高额维修申请

-- 1) 演示设备（无则建）
INSERT INTO medical_device (id, device_code, device_name, brand, model, device_status, is_active, is_deleted, campus_id, dept_id)
SELECT 'a1000000-0000-4000-8000-000000000001'::uuid,
       'DEMO-HIST-001',
       '演示履历设备（监护仪）',
       'DemoBrand',
       'DH-100',
       'in_use',
       true,
       0,
       (SELECT id FROM campus WHERE campus_code = 'A' LIMIT 1),
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1)
WHERE NOT EXISTS (
    SELECT 1 FROM medical_device WHERE id = 'a1000000-0000-4000-8000-000000000001'::uuid
)
AND NOT EXISTS (
    SELECT 1 FROM medical_device WHERE device_code = 'DEMO-HIST-001' AND COALESCE(is_deleted, 0) = 0
);

-- 若 DEMO-HIST-001 已存在但 UUID 不同，后续种子按 device_code 解析
-- 统一取目标设备 id
-- （下列 INSERT 均通过子查询解析）

-- 2) 归属区间：两段历史 + 一段当前开放
INSERT INTO device_ownership_period (
    id, device_id, device_code, device_name, campus_id, campus_name,
    owner_type, warehouse_id, warehouse_name, dept_id, dept_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000001-0000-4000-8000-000000000001'::uuid,
       d.id, d.device_code, d.device_name,
       c.id, c.campus_name,
       'warehouse', w.id, w.warehouse_name, NULL, NULL,
       '2023-01-01 00:00:00+08'::timestamptz, '2024-01-01 00:00:00+08'::timestamptz,
       'inbound', 'manual_backfill', 'confirmed',
       '2023-01-01 00:00:00+08'::timestamptz, '演示种子', '演示入库归属', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
LEFT JOIN warehouse w ON w.warehouse_code = 'WH01'
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_ownership_period WHERE id = 'a1000001-0000-4000-8000-000000000001'::uuid)
LIMIT 1;

INSERT INTO device_ownership_period (
    id, device_id, device_code, device_name, campus_id, campus_name,
    owner_type, warehouse_id, warehouse_name, dept_id, dept_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000001-0000-4000-8000-000000000002'::uuid,
       d.id, d.device_code, d.device_name,
       c.id, c.campus_name,
       'dept', NULL, NULL, dept.id, dept.dept_name,
       '2024-01-01 00:00:00+08'::timestamptz, '2025-06-01 00:00:00+08'::timestamptz,
       'transfer', 'manual_backfill', 'confirmed',
       '2024-01-01 00:00:00+08'::timestamptz, '演示种子', '演示调拨至设备科', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
LEFT JOIN department dept ON dept.id = d.dept_id OR dept.dept_code = '001'
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_ownership_period WHERE id = 'a1000001-0000-4000-8000-000000000002'::uuid)
LIMIT 1;

INSERT INTO device_ownership_period (
    id, device_id, device_code, device_name, campus_id, campus_name,
    owner_type, warehouse_id, warehouse_name, dept_id, dept_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000001-0000-4000-8000-000000000003'::uuid,
       d.id, d.device_code, d.device_name,
       c.id, c.campus_name,
       'dept', NULL, NULL, dept.id, dept.dept_name,
       '2025-06-01 00:00:00+08'::timestamptz, NULL,
       'correction', 'manual_backfill', 'confirmed',
       '2025-06-01 00:00:00+08'::timestamptz, '演示种子', '演示当前归属', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
LEFT JOIN department dept ON dept.id = d.dept_id OR dept.dept_code = '001'
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_ownership_period WHERE id = 'a1000001-0000-4000-8000-000000000003'::uuid)
LIMIT 1;

-- 3) 位置区间：两段闭合 + 一段当前
INSERT INTO device_location_period (
    id, device_id, device_code, device_name,
    location_floor, room_number, location_detail, campus_id, campus_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000002-0000-4000-8000-000000000001'::uuid,
       d.id, d.device_code, d.device_name,
       '1F', '101', '中心库房暂存', c.id, c.campus_name,
       '2023-01-01 00:00:00+08'::timestamptz, '2024-01-01 00:00:00+08'::timestamptz,
       'inbound', 'manual_backfill', 'confirmed',
       '2023-01-01 00:00:00+08'::timestamptz, '演示种子', '演示库房位置', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_location_period WHERE id = 'a1000002-0000-4000-8000-000000000001'::uuid)
LIMIT 1;

INSERT INTO device_location_period (
    id, device_id, device_code, device_name,
    location_floor, room_number, location_detail, campus_id, campus_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000002-0000-4000-8000-000000000002'::uuid,
       d.id, d.device_code, d.device_name,
       '3F', '312', '设备科办公室旁', c.id, c.campus_name,
       '2024-01-01 00:00:00+08'::timestamptz, '2025-06-01 00:00:00+08'::timestamptz,
       'move', 'manual_backfill', 'confirmed',
       '2024-01-01 00:00:00+08'::timestamptz, '演示种子', '演示搬迁', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_location_period WHERE id = 'a1000002-0000-4000-8000-000000000002'::uuid)
LIMIT 1;

INSERT INTO device_location_period (
    id, device_id, device_code, device_name,
    location_floor, room_number, location_detail, campus_id, campus_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000002-0000-4000-8000-000000000003'::uuid,
       d.id, d.device_code, d.device_name,
       '5F', 'ICU-02', 'ICU 监护位', c.id, c.campus_name,
       '2025-06-01 00:00:00+08'::timestamptz, NULL,
       'move', 'manual_backfill', 'confirmed',
       '2025-06-01 00:00:00+08'::timestamptz, '演示种子', '演示当前位置', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_location_period WHERE id = 'a1000002-0000-4000-8000-000000000003'::uuid)
LIMIT 1;

-- 4) 非维修换件（含途径/费用承担/维保公司）
INSERT INTO device_part_replacement (
    id, device_id, device_code, device_name,
    part_code, part_name, quantity, unit_price, total_price,
    replaced_at, source_mode, confirm_status, confirmed_at, confirmed_by_name,
    part_channel, cost_bearer, vendor_company_name,
    remark, is_deleted, created_by_name
)
SELECT 'a1000003-0000-4000-8000-000000000001'::uuid,
       d.id, d.device_code, d.device_name,
       'SP-BAT-01', '备用电池模块', 1, 1200.00, 1200.00,
       '2024-03-15 10:00:00+08'::timestamptz, 'manual_backfill', 'confirmed',
       '2024-03-15 10:30:00+08'::timestamptz, '演示种子',
       'warranty', 'warranty', '演示维保公司有限公司',
       '演示维保换件', 0, '演示种子'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_part_replacement WHERE id = 'a1000003-0000-4000-8000-000000000001'::uuid)
LIMIT 1;

INSERT INTO device_part_replacement (
    id, device_id, device_code, device_name,
    part_code, part_name, quantity, unit_price, total_price,
    replaced_at, source_mode, confirm_status, confirmed_at, confirmed_by_name,
    part_channel, cost_bearer, vendor_company_name,
    remark, is_deleted, created_by_name
)
SELECT 'a1000003-0000-4000-8000-000000000002'::uuid,
       d.id, d.device_code, d.device_name,
       'SP-SENSOR-02', '血氧探头', 2, 350.00, 700.00,
       '2025-02-20 14:00:00+08'::timestamptz, 'manual_backfill', 'confirmed',
       '2025-02-20 14:20:00+08'::timestamptz, '演示种子',
       'repair', 'dept', NULL,
       '演示科室承担换件', 0, '演示种子'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_part_replacement WHERE id = 'a1000003-0000-4000-8000-000000000002'::uuid)
LIMIT 1;

-- 5) 电流标签 + 绑定历史（power_tag / power_tag_bind_log）
INSERT INTO power_tag (id, tag_code, tag_name, device_id, device_code, device_name, is_active, remark)
SELECT 'a1000006-0000-4000-8000-000000000001'::uuid,
       'PWR-DEMO-001', '演示电流标签',
       d.id, d.device_code, d.device_name, true, 'DEV-BATCH-01 演示'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM power_tag WHERE id = 'a1000006-0000-4000-8000-000000000001'::uuid)
  AND NOT EXISTS (SELECT 1 FROM power_tag WHERE tag_code = 'PWR-DEMO-001')
LIMIT 1;

INSERT INTO power_tag_bind_log (id, tag_id, device_id, device_code, device_name, bound_at, unbound_at, remark)
SELECT 'a1000007-0000-4000-8000-000000000001'::uuid,
       t.id, d.id, d.device_code, d.device_name,
       '2024-05-01 09:00:00+08'::timestamptz, '2025-01-10 18:00:00+08'::timestamptz,
       '演示历史绑定（已解绑）'
FROM power_tag t
JOIN medical_device d ON d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
WHERE t.tag_code = 'PWR-DEMO-001'
  AND NOT EXISTS (SELECT 1 FROM power_tag_bind_log WHERE id = 'a1000007-0000-4000-8000-000000000001'::uuid)
LIMIT 1;

INSERT INTO power_tag_bind_log (id, tag_id, device_id, device_code, device_name, bound_at, unbound_at, remark)
SELECT 'a1000007-0000-4000-8000-000000000002'::uuid,
       t.id, d.id, d.device_code, d.device_name,
       '2025-01-11 09:00:00+08'::timestamptz, NULL,
       '演示当前绑定'
FROM power_tag t
JOIN medical_device d ON d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
WHERE t.tag_code = 'PWR-DEMO-001'
  AND NOT EXISTS (SELECT 1 FROM power_tag_bind_log WHERE id = 'a1000007-0000-4000-8000-000000000002'::uuid)
LIMIT 1;

-- 6) 锁对 + 绑锁区间（device_lock_pair / device_lock_bind_period）
INSERT INTO device_lock_pair (
    id, lock_pair_no, host_code, tag_code, lock_name, location_detail,
    device_id, device_code, device_name, lock_status, is_active, hardware_enabled,
    remark, is_deleted, created_by_name
)
SELECT 'a1000008-0000-4000-8000-000000000001'::uuid,
       'LOCK-DEMO-001', 'HOST-DEMO-001', 'TAG-DEMO-001', '演示智能锁',
       'ICU 挂座', NULL, d.device_code, d.device_name, 'closed', true, false,
       'DEV-BATCH-01 演示', 0, '演示种子'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_lock_pair WHERE id = 'a1000008-0000-4000-8000-000000000001'::uuid)
  AND NOT EXISTS (SELECT 1 FROM device_lock_pair WHERE lock_pair_no = 'LOCK-DEMO-001' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO device_lock_bind_period (
    id, lock_pair_id, lock_pair_no, host_code,
    device_id, device_code, device_name,
    effective_from, effective_to, source_mode, remark, is_deleted, created_by_name
)
SELECT 'a1000009-0000-4000-8000-000000000001'::uuid,
       lp.id, lp.lock_pair_no, lp.host_code,
       d.id, d.device_code, d.device_name,
       '2024-08-01 08:00:00+08'::timestamptz, '2025-03-01 18:00:00+08'::timestamptz,
       'backfill', '演示历史绑锁', 0, '演示种子'
FROM device_lock_pair lp
JOIN medical_device d ON d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
WHERE lp.lock_pair_no = 'LOCK-DEMO-001' AND COALESCE(lp.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_lock_bind_period WHERE id = 'a1000009-0000-4000-8000-000000000001'::uuid)
LIMIT 1;

INSERT INTO device_lock_bind_period (
    id, lock_pair_id, lock_pair_no, host_code,
    device_id, device_code, device_name,
    effective_from, effective_to, source_mode, remark, is_deleted, created_by_name
)
SELECT 'a1000009-0000-4000-8000-000000000002'::uuid,
       lp.id, lp.lock_pair_no, lp.host_code,
       d.id, d.device_code, d.device_name,
       '2025-03-02 08:00:00+08'::timestamptz, NULL,
       'bind', '演示当前绑锁', 0, '演示种子'
FROM device_lock_pair lp
JOIN medical_device d ON d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
WHERE lp.lock_pair_no = 'LOCK-DEMO-001' AND COALESCE(lp.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_lock_bind_period WHERE id = 'a1000009-0000-4000-8000-000000000002'::uuid)
LIMIT 1;

-- 7) 高额维修申请 + 手工审核进程
INSERT INTO repair_high_apply (
    id, apply_no, device_id, device_code, device_name,
    estimated_amount, fault_scope, repair_goal, economy_assess, purchase_method,
    sole_source_reason, status, remark, campus_id, dept_id, dept_name,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000004-0000-4000-8000-000000000001'::uuid,
       'RH-DEMO-0001',
       d.id, d.device_code, d.device_name,
       68000.00, '主板及电源模块故障，影响监护', '恢复正常监护功能',
       'repair', 'sole_source',
       '原厂唯一配件与校准工具', 'draft',
       'DEV-BATCH-01 演示高额维修申请',
       d.campus_id, d.dept_id, dept.dept_name,
       0, '演示种子', 'web'
FROM medical_device d
LEFT JOIN department dept ON dept.id = d.dept_id
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM repair_high_apply WHERE id = 'a1000004-0000-4000-8000-000000000001'::uuid)
  AND NOT EXISTS (SELECT 1 FROM repair_high_apply WHERE apply_no = 'RH-DEMO-0001' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, confirm_status, confirmed_at, confirmed_by_name,
    is_deleted, created_by_name
)
SELECT 'a1000005-0000-4000-8000-000000000001'::uuid,
       'repair_high_apply', ha.id, ha.apply_no,
       '科室主任', '演示主任',
       '2025-11-01 10:00:00+08'::timestamptz, '同意提报',
       'confirmed', '2025-11-01 10:05:00+08'::timestamptz, '演示种子',
       0, '演示种子'
FROM repair_high_apply ha
WHERE ha.apply_no = 'RH-DEMO-0001' AND COALESCE(ha.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM biz_manual_audit_process WHERE id = 'a1000005-0000-4000-8000-000000000001'::uuid)
LIMIT 1;

INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, confirm_status,
    is_deleted, created_by_name
)
SELECT 'a1000005-0000-4000-8000-000000000002'::uuid,
       'repair_high_apply', ha.id, ha.apply_no,
       '装备部', '演示装备审核人',
       '2025-11-02 15:00:00+08'::timestamptz, '待确认草稿意见',
       'draft',
       0, '演示种子'
FROM repair_high_apply ha
WHERE ha.apply_no = 'RH-DEMO-0001' AND COALESCE(ha.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM biz_manual_audit_process WHERE id = 'a1000005-0000-4000-8000-000000000002'::uuid)
LIMIT 1;

-- 采购计划手工审核演示（若 PP2026-001 存在）
INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, confirm_status, confirmed_at, confirmed_by_name,
    is_deleted, created_by_name
)
SELECT 'a1000005-0000-4000-8000-000000000003'::uuid,
       'purchase_plan', p.id, p.plan_code,
       '科室主任', '演示主任',
       '2025-10-01 09:00:00+08'::timestamptz, '同意采购计划',
       'confirmed', '2025-10-01 09:10:00+08'::timestamptz, '演示种子',
       0, '演示种子'
FROM purchase_plan p
WHERE p.plan_code = 'PP2026-001' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM biz_manual_audit_process WHERE id = 'a1000005-0000-4000-8000-000000000003'::uuid)
LIMIT 1;

-- 8) 字典：高额申请 / 配件途径（PLT-DICT-SEED-01）
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('repair_high_status', 'draft', '草稿', 'draft', 1),
('repair_high_status', 'confirmed', '已确认', 'confirmed', 2),
('repair_high_status', 'cancelled', '已作废', 'cancelled', 3),
('economy_assess', 'repair', '继续维修', 'repair', 1),
('economy_assess', 'replace', '更新置换', 'replace', 2),
('economy_assess', 'other', '其他', 'other', 3),
('part_channel', 'repair', '报修维修', 'repair', 1),
('part_channel', 'warranty', '维保', 'warranty', 2),
('part_channel', 'manual', '手工补录', 'manual', 3),
('part_channel', 'other', '其他', 'other', 4),
('cost_bearer', 'hospital', '医院', 'hospital', 1),
('cost_bearer', 'dept', '科室', 'dept', 2),
('cost_bearer', 'vendor', '厂商', 'vendor', 3),
('cost_bearer', 'warranty', '维保合同', 'warranty', 4),
('cost_bearer', 'other', '其他', 'other', 5),
('purchase_method', 'in_house', '院内自主', 'in_house', 10),
('purchase_method', 'inquiry', '询价或竞磋', 'inquiry', 20),
('purchase_method', 'public_bidding', '公开招标', 'public_bidding', 30),
('purchase_method', 'sole_source', '单一来源', 'sole_source', 40)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

-- =============================================================================
-- AST-SNJ-DEMO-UI-01：充实演示设备 + 空字段回填 + 责任人区间
-- =============================================================================

-- A) 补建 DEMO-HIST-002 / 003
INSERT INTO medical_device (id, device_code, device_name, brand, model, device_status, is_active, is_deleted, campus_id, dept_id)
SELECT 'a1000000-0000-4000-8000-000000000002'::uuid,
       'DEMO-HIST-002', '演示履历设备（呼吸机）', 'DemoVent', 'DV-200',
       'in_use', true, 0,
       (SELECT id FROM campus WHERE campus_code = 'A' LIMIT 1),
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE id = 'a1000000-0000-4000-8000-000000000002'::uuid)
  AND NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'DEMO-HIST-002' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO medical_device (id, device_code, device_name, brand, model, device_status, is_active, is_deleted, campus_id, dept_id)
SELECT 'a1000000-0000-4000-8000-000000000003'::uuid,
       'DEMO-HIST-003', '演示履历设备（超声）', 'DemoUS', 'US-300',
       'in_use', true, 0,
       (SELECT id FROM campus WHERE campus_code = 'A' LIMIT 1),
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1)
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE id = 'a1000000-0000-4000-8000-000000000003'::uuid)
  AND NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'DEMO-HIST-003' AND COALESCE(is_deleted, 0) = 0);

-- B) 演示设备空字段回填（仅 NULL/空串；幂等）
UPDATE medical_device d SET
  common_name = COALESCE(NULLIF(TRIM(d.common_name), ''), CASE
      WHEN d.device_code = 'DEMO-HIST-001' THEN '监护仪演示机'
      WHEN d.device_code = 'DEMO-HIST-002' THEN '呼吸机演示机'
      WHEN d.device_code = 'DEMO-HIST-003' THEN '超声演示机'
      ELSE LEFT(d.device_name, 40) END),
  device_alt_code = COALESCE(NULLIF(TRIM(d.device_alt_code), ''), 'DH-' || RIGHT(REPLACE(d.device_code, 'DEMO-HIST-', ''), 8)),
  device_alt_code2 = COALESCE(NULLIF(TRIM(d.device_alt_code2), ''), 'ALT-' || LEFT(REPLACE(d.id::text, '-', ''), 6)),
  rfid_epc = COALESCE(NULLIF(TRIM(d.rfid_epc), ''), 'E2801160' || UPPER(LEFT(REPLACE(d.id::text, '-', ''), 16))),
  registration_cert_name = COALESCE(NULLIF(TRIM(d.registration_cert_name), ''), '医疗器械注册证（演示）'),
  registration_expiry = COALESCE(d.registration_expiry, (CURRENT_DATE + INTERVAL '3 years')::date),
  registration_no = COALESCE(NULLIF(TRIM(d.registration_no), ''), '国械注准2025' || LPAD((ABS(HASHTEXT(d.device_code)) % 100000)::text, 5, '0')),
  manufacturer_contact = COALESCE(NULLIF(TRIM(d.manufacturer_contact), ''), '张工'),
  manufacturer_phone = COALESCE(NULLIF(TRIM(d.manufacturer_phone), ''), '13800001111'),
  expected_scrap_date = COALESCE(d.expected_scrap_date, (CURRENT_DATE + INTERVAL '8 years')::date),
  planned_boot_hours = COALESCE(d.planned_boot_hours, 16),
  planned_use_hours = COALESCE(d.planned_use_hours, 12),
  is_special_equipment = COALESCE(d.is_special_equipment, false),
  is_radiation_device = COALESCE(d.is_radiation_device, d.device_code = 'DEMO-HIST-003'),
  is_sterilization_device = COALESCE(d.is_sterilization_device, false),
  is_research_device = COALESCE(d.is_research_device, false),
  ris_id = COALESCE(NULLIF(TRIM(d.ris_id), ''), CASE WHEN d.device_code LIKE 'DEMO-HIST-%' THEN 'RIS-' || RIGHT(d.device_code, 3) ELSE NULL END),
  lis_id = COALESCE(NULLIF(TRIM(d.lis_id), ''), CASE WHEN d.device_code = 'DEMO-HIST-001' THEN 'LIS-001' ELSE NULL END),
  voucher_no = COALESCE(NULLIF(TRIM(d.voucher_no), ''), 'PZ-DEMO-' || RIGHT(REPLACE(d.device_code, 'DEMO-HIST-', ''), 6)),
  serial_number = COALESCE(NULLIF(TRIM(d.serial_number), ''), 'SN-' || UPPER(LEFT(REPLACE(d.id::text, '-', ''), 10))),
  brand = COALESCE(NULLIF(TRIM(d.brand), ''), 'DemoBrand'),
  model = COALESCE(NULLIF(TRIM(d.model), ''), 'DM-100'),
  specification = COALESCE(NULLIF(TRIM(d.specification), ''), '标准规格'),
  location_floor = COALESCE(NULLIF(TRIM(d.location_floor), ''), '5F'),
  room_number = COALESCE(NULLIF(TRIM(d.room_number), ''), 'ICU-01'),
  location_detail = COALESCE(NULLIF(TRIM(d.location_detail), ''), '演示安装位'),
  original_value = COALESCE(d.original_value, 128000.00),
  enable_date = COALESCE(d.enable_date, '2024-01-15'::date),
  production_date = COALESCE(d.production_date, '2023-06-01'::date),
  acceptance_date = COALESCE(d.acceptance_date, '2024-01-10'::date),
  udi_di = COALESCE(NULLIF(TRIM(d.udi_di), ''), '06901234' || LPAD((ABS(HASHTEXT(d.device_code)) % 100000)::text, 5, '0')),
  udi_pi = COALESCE(NULLIF(TRIM(d.udi_pi), ''), '11' || TO_CHAR(CURRENT_DATE, 'YYMMDD') || '21SNDEMO'),
  lot_no = COALESCE(NULLIF(TRIM(d.lot_no), ''), 'LOT' || TO_CHAR(CURRENT_DATE, 'YYYYMM')),
  electronic_tag_barcode = COALESCE(NULLIF(TRIM(d.electronic_tag_barcode), ''), 'ET-' || LEFT(REPLACE(d.id::text, '-', ''), 8)),
  clinical_owner_name = COALESCE(NULLIF(TRIM(d.clinical_owner_name), ''), '演示临床责任人'),
  asset_manager_name = COALESCE(NULLIF(TRIM(d.asset_manager_name), ''), '演示资产管理员'),
  receiver_name = COALESCE(NULLIF(TRIM(d.receiver_name), ''), '演示领用人'),
  use_dept_head = COALESCE(NULLIF(TRIM(d.use_dept_head), ''), '演示科主任'),
  manage_dept_head = COALESCE(NULLIF(TRIM(d.manage_dept_head), ''), '演示设备科长'),
  supplier_contact = COALESCE(NULLIF(TRIM(d.supplier_contact), ''), '李经理'),
  supplier_phone = COALESCE(NULLIF(TRIM(d.supplier_phone), ''), '13900002222'),
  updated_at = CURRENT_TIMESTAMP
WHERE COALESCE(d.is_deleted, 0) = 0
  AND (
    d.device_code LIKE 'DEMO-HIST-%'
    OR d.device_code LIKE 'DEMO-%'
    OR d.device_code LIKE 'SD2408%'
  );

-- C) 责任人区间：三台演示设备各三角色开放段（无则建）
INSERT INTO device_person_period (
    id, device_id, device_code, device_name, person_role, user_id, user_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT gen_random_uuid(), d.id, d.device_code, d.device_name, r.role, NULL, r.uname,
       '2024-01-01 00:00:00+08'::timestamptz, NULL,
       'system', 'system', 'confirmed',
       '2024-01-01 00:00:00+08'::timestamptz, '演示种子', '演示当前责任人', 0, '演示种子'
FROM medical_device d
CROSS JOIN (VALUES
  ('clinical_owner', '演示临床责任人'),
  ('asset_manager', '演示资产管理员'),
  ('receiver', '演示领用人')
) AS r(role, uname)
WHERE d.device_code IN ('DEMO-HIST-001', 'DEMO-HIST-002', 'DEMO-HIST-003')
  AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (
    SELECT 1 FROM device_person_period p
    WHERE p.device_id = d.id AND p.person_role = r.role
      AND p.effective_to IS NULL AND COALESCE(p.is_deleted, 0) = 0
      AND p.confirm_status = 'confirmed'
  );

-- D) DEMO-HIST-001 补一段已闭合责任人史（临床）
INSERT INTO device_person_period (
    id, device_id, device_code, device_name, person_role, user_id, user_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000010-0000-4000-8000-000000000001'::uuid,
       d.id, d.device_code, d.device_name, 'clinical_owner', NULL, '历史临床责任人',
       '2023-01-01 00:00:00+08'::timestamptz, '2024-01-01 00:00:00+08'::timestamptz,
       'manual_backfill', 'manual_backfill', 'confirmed',
       '2024-01-01 00:00:00+08'::timestamptz, '演示种子', '演示历史责任人段', 0, '演示种子'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_person_period WHERE id = 'a1000010-0000-4000-8000-000000000001'::uuid)
LIMIT 1;

-- E) DEMO-HIST-002/003 精简归属+位置当前段
INSERT INTO device_ownership_period (
    id, device_id, device_code, device_name, campus_id, campus_name,
    owner_type, warehouse_id, warehouse_name, dept_id, dept_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT gen_random_uuid(), d.id, d.device_code, d.device_name,
       c.id, c.campus_name, 'dept', NULL, NULL, dept.id, dept.dept_name,
       '2024-06-01 00:00:00+08'::timestamptz, NULL,
       'inbound', 'system', 'confirmed',
       '2024-06-01 00:00:00+08'::timestamptz, '演示种子', '演示当前归属', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
LEFT JOIN department dept ON dept.id = d.dept_id OR dept.dept_code = '001'
WHERE d.device_code IN ('DEMO-HIST-002', 'DEMO-HIST-003') AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (
    SELECT 1 FROM device_ownership_period p
    WHERE p.device_id = d.id AND p.effective_to IS NULL AND COALESCE(p.is_deleted, 0) = 0
      AND p.confirm_status = 'confirmed'
  );

INSERT INTO device_location_period (
    id, device_id, device_code, device_name,
    location_floor, room_number, location_detail, campus_id, campus_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT gen_random_uuid(), d.id, d.device_code, d.device_name,
       COALESCE(d.location_floor, '5F'), COALESCE(d.room_number, 'ICU-01'), COALESCE(d.location_detail, '演示安装位'),
       c.id, c.campus_name,
       '2024-06-01 00:00:00+08'::timestamptz, NULL,
       'inbound', 'system', 'confirmed',
       '2024-06-01 00:00:00+08'::timestamptz, '演示种子', '演示当前位置', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
WHERE d.device_code IN ('DEMO-HIST-002', 'DEMO-HIST-003') AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (
    SELECT 1 FROM device_location_period p
    WHERE p.device_id = d.id AND p.effective_to IS NULL AND COALESCE(p.is_deleted, 0) = 0
      AND p.confirm_status = 'confirmed'
  );

-- =============================================================================
-- AST-SNJ-DEMO-DATA-02：多段履历 + 公用区间 + 变更记录 + 审批样例
-- =============================================================================

-- F1) DEMO-HIST-002：闭合归属/位置段（在当前开放段之前）
INSERT INTO device_ownership_period (
    id, device_id, device_code, device_name, campus_id, campus_name,
    owner_type, warehouse_id, warehouse_name, dept_id, dept_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000011-0000-4000-8000-000000000001'::uuid,
       d.id, d.device_code, d.device_name,
       c.id, c.campus_name, 'warehouse', w.id, w.warehouse_name, NULL, NULL,
       '2023-06-01 00:00:00+08'::timestamptz, '2024-06-01 00:00:00+08'::timestamptz,
       'inbound', 'manual_backfill', 'confirmed',
       '2023-06-01 00:00:00+08'::timestamptz, '演示种子', '呼吸机入库仓管归属', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
LEFT JOIN warehouse w ON w.warehouse_code = 'WH01'
WHERE d.device_code = 'DEMO-HIST-002' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_ownership_period WHERE id = 'a1000011-0000-4000-8000-000000000001'::uuid)
LIMIT 1;

INSERT INTO device_location_period (
    id, device_id, device_code, device_name,
    location_floor, room_number, location_detail, campus_id, campus_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000012-0000-4000-8000-000000000001'::uuid,
       d.id, d.device_code, d.device_name,
       '1F', '库-02', '呼吸机暂存位', c.id, c.campus_name,
       '2023-06-01 00:00:00+08'::timestamptz, '2024-06-01 00:00:00+08'::timestamptz,
       'inbound', 'manual_backfill', 'confirmed',
       '2023-06-01 00:00:00+08'::timestamptz, '演示种子', '呼吸机库房位置史', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
WHERE d.device_code = 'DEMO-HIST-002' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_location_period WHERE id = 'a1000012-0000-4000-8000-000000000001'::uuid)
LIMIT 1;

-- F2) DEMO-HIST-003：闭合归属/位置 + 第二段科室史
INSERT INTO device_ownership_period (
    id, device_id, device_code, device_name, campus_id, campus_name,
    owner_type, warehouse_id, warehouse_name, dept_id, dept_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000011-0000-4000-8000-000000000002'::uuid,
       d.id, d.device_code, d.device_name,
       c.id, c.campus_name, 'warehouse', w.id, w.warehouse_name, NULL, NULL,
       '2023-03-01 00:00:00+08'::timestamptz, '2024-01-01 00:00:00+08'::timestamptz,
       'inbound', 'manual_backfill', 'confirmed',
       '2023-03-01 00:00:00+08'::timestamptz, '演示种子', '超声入库归属', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
LEFT JOIN warehouse w ON w.warehouse_code = 'WH01'
WHERE d.device_code = 'DEMO-HIST-003' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_ownership_period WHERE id = 'a1000011-0000-4000-8000-000000000002'::uuid)
LIMIT 1;

INSERT INTO device_ownership_period (
    id, device_id, device_code, device_name, campus_id, campus_name,
    owner_type, warehouse_id, warehouse_name, dept_id, dept_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000011-0000-4000-8000-000000000003'::uuid,
       d.id, d.device_code, d.device_name,
       c.id, c.campus_name, 'dept', NULL, NULL, dept.id, dept.dept_name,
       '2024-01-01 00:00:00+08'::timestamptz, '2024-06-01 00:00:00+08'::timestamptz,
       'transfer', 'manual_backfill', 'confirmed',
       '2024-01-01 00:00:00+08'::timestamptz, '演示种子', '超声调拨超声科过渡段', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
LEFT JOIN department dept ON dept.id = d.dept_id OR dept.dept_code = '001'
WHERE d.device_code = 'DEMO-HIST-003' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_ownership_period WHERE id = 'a1000011-0000-4000-8000-000000000003'::uuid)
LIMIT 1;

INSERT INTO device_location_period (
    id, device_id, device_code, device_name,
    location_floor, room_number, location_detail, campus_id, campus_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000012-0000-4000-8000-000000000002'::uuid,
       d.id, d.device_code, d.device_name,
       '2F', '影像-准备间', '超声开箱调试', c.id, c.campus_name,
       '2023-03-01 00:00:00+08'::timestamptz, '2024-06-01 00:00:00+08'::timestamptz,
       'inbound', 'manual_backfill', 'confirmed',
       '2023-03-01 00:00:00+08'::timestamptz, '演示种子', '超声历史位置', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id OR c.campus_code = 'A'
WHERE d.device_code = 'DEMO-HIST-003' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_location_period WHERE id = 'a1000012-0000-4000-8000-000000000002'::uuid)
LIMIT 1;

-- F3) 责任人多段：002 资产管理员史；003 领用人史 + 一段草稿补录
INSERT INTO device_person_period (
    id, device_id, device_code, device_name, person_role, user_id, user_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000010-0000-4000-8000-000000000002'::uuid,
       d.id, d.device_code, d.device_name, 'asset_manager', NULL, '历史资产管理员甲',
       '2023-06-01 00:00:00+08'::timestamptz, '2024-06-01 00:00:00+08'::timestamptz,
       'manual_backfill', 'manual_backfill', 'confirmed',
       '2024-06-01 00:00:00+08'::timestamptz, '演示种子', '呼吸机历史资产管理员', 0, '演示种子'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-002' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_person_period WHERE id = 'a1000010-0000-4000-8000-000000000002'::uuid)
LIMIT 1;

INSERT INTO device_person_period (
    id, device_id, device_code, device_name, person_role, user_id, user_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000010-0000-4000-8000-000000000003'::uuid,
       d.id, d.device_code, d.device_name, 'receiver', NULL, '历史领用人乙',
       '2023-03-01 00:00:00+08'::timestamptz, '2024-06-01 00:00:00+08'::timestamptz,
       'manual_backfill', 'manual_backfill', 'confirmed',
       '2024-06-01 00:00:00+08'::timestamptz, '演示种子', '超声历史领用人', 0, '演示种子'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-003' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_person_period WHERE id = 'a1000010-0000-4000-8000-000000000003'::uuid)
LIMIT 1;

INSERT INTO device_person_period (
    id, device_id, device_code, device_name, person_role, user_id, user_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000010-0000-4000-8000-000000000004'::uuid,
       d.id, d.device_code, d.device_name, 'clinical_owner', NULL, '补录草稿责任人',
       '2022-01-01 00:00:00+08'::timestamptz, '2023-01-01 00:00:00+08'::timestamptz,
       'manual_backfill', 'manual_backfill', 'draft',
       '演示：补录未确认草稿（AST-BF-01）', 0, '演示种子', 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_person_period WHERE id = 'a1000010-0000-4000-8000-000000000004'::uuid)
LIMIT 1;

-- F4) 公用区间（001 曾公用后取消；002 当前仍公用）
INSERT INTO device_shared_period (
    id, device_id, device_code, device_name,
    effective_from, effective_to, shared_fee_mode, shared_fee_time_unit, shared_fee_unit_price,
    source_mode, remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000013-0000-4000-8000-000000000001'::uuid,
       d.id, d.device_code, d.device_name,
       '2024-02-01 00:00:00+08'::timestamptz, '2024-12-01 00:00:00+08'::timestamptz,
       'hourly', 'hour', 80.00,
       'backfill', '监护仪历史公用段（已取消）', 0, '演示种子', 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_shared_period WHERE id = 'a1000013-0000-4000-8000-000000000001'::uuid)
LIMIT 1;

INSERT INTO device_shared_period (
    id, device_id, device_code, device_name,
    effective_from, effective_to, shared_fee_mode, shared_fee_time_unit, shared_fee_unit_price,
    source_mode, remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000013-0000-4000-8000-000000000002'::uuid,
       d.id, d.device_code, d.device_name,
       '2024-08-01 00:00:00+08'::timestamptz, NULL,
       'hourly', 'hour', 120.00,
       'register', '呼吸机当前公用', 0, '演示种子', 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-002' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_shared_period WHERE id = 'a1000013-0000-4000-8000-000000000002'::uuid)
LIMIT 1;

UPDATE medical_device SET is_shared_device = true, updated_at = CURRENT_TIMESTAMP
WHERE device_code = 'DEMO-HIST-002' AND COALESCE(is_deleted, 0) = 0
  AND COALESCE(is_shared_device, false) IS DISTINCT FROM true;

-- F5) 锁主档补齐当前绑定设备
UPDATE device_lock_pair lp
SET device_id = d.id,
    device_code = d.device_code,
    device_name = d.device_name,
    updated_at = CURRENT_TIMESTAMP
FROM medical_device d
WHERE lp.lock_pair_no = 'LOCK-DEMO-001'
  AND COALESCE(lp.is_deleted, 0) = 0
  AND d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND (lp.device_id IS NULL OR lp.device_id IS DISTINCT FROM d.id);

-- F6) 主数据变更记录（台账时间线演示）
INSERT INTO sys_entity_change_log (
    id, entity_type, entity_id, action, changed_fields, snapshot_json,
    operator_name, remark, is_deleted, client, created_at
)
SELECT 'a1000014-0000-4000-8000-000000000001'::uuid,
       'medical_device', d.id, 'UPDATE',
       '{"dept_id":{"old":null,"new":"demo-dept"},"location_floor":{"old":"1F","new":"5F"}}'::jsonb,
       jsonb_build_object('deviceCode', d.device_code, 'deviceName', d.device_name, 'commonName', d.common_name, 'deptName', '设备科', 'locationFloor', '5F'),
       '演示种子', '演示：调拨+搬迁变更记录', 0, 'web', '2025-06-01 10:00:00+08'::timestamptz
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM sys_entity_change_log WHERE id = 'a1000014-0000-4000-8000-000000000001'::uuid)
LIMIT 1;

INSERT INTO sys_entity_change_log (
    id, entity_type, entity_id, action, changed_fields, snapshot_json,
    operator_name, remark, is_deleted, client, created_at
)
SELECT 'a1000014-0000-4000-8000-000000000002'::uuid,
       'medical_device', d.id, 'UPDATE',
       '{"clinical_owner_name":{"old":"历史临床责任人","new":"演示临床责任人"},"rfid_epc":{"old":null,"new":"E280DEMO"}}'::jsonb,
       jsonb_build_object('deviceCode', d.device_code, 'deviceName', d.device_name, 'clinicalOwnerName', d.clinical_owner_name, 'rfidEpc', d.rfid_epc),
       '演示种子', '演示：责任人真变更+RFID 录入', 0, 'web', '2024-01-01 09:30:00+08'::timestamptz
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM sys_entity_change_log WHERE id = 'a1000014-0000-4000-8000-000000000002'::uuid)
LIMIT 1;

INSERT INTO sys_entity_change_log (
    id, entity_type, entity_id, action, changed_fields, snapshot_json,
    operator_name, remark, is_deleted, client, created_at
)
SELECT 'a1000014-0000-4000-8000-000000000003'::uuid,
       'medical_device', d.id, 'CREATE',
       NULL,
       jsonb_build_object('deviceCode', d.device_code, 'deviceName', d.device_name, 'brand', d.brand, 'model', d.model),
       '演示种子', '演示：设备建档', 0, 'web', '2023-06-01 08:00:00+08'::timestamptz
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-002' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM sys_entity_change_log WHERE id = 'a1000014-0000-4000-8000-000000000003'::uuid)
LIMIT 1;

INSERT INTO sys_entity_change_log (
    id, entity_type, entity_id, action, changed_fields, snapshot_json,
    operator_name, remark, is_deleted, client, created_at
)
SELECT 'a1000014-0000-4000-8000-000000000004'::uuid,
       'medical_device', d.id, 'UPDATE',
       '{"is_radiation_device":{"old":false,"new":true},"registration_cert_name":{"old":null,"new":"医疗器械注册证（演示）"}}'::jsonb,
       jsonb_build_object('deviceCode', d.device_code, 'deviceName', d.device_name, 'isRadiationDevice', true, 'registrationCertName', d.registration_cert_name),
       '演示种子', '演示：放射标志与证照补录', 0, 'web', '2024-07-15 11:00:00+08'::timestamptz
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-003' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM sys_entity_change_log WHERE id = 'a1000014-0000-4000-8000-000000000004'::uuid)
LIMIT 1;

-- F7) 高额维修：已确认（完整审核链）+ 已作废
INSERT INTO repair_high_apply (
    id, apply_no, device_id, device_code, device_name,
    estimated_amount, fault_scope, repair_goal, economy_assess, purchase_method,
    sole_source_reason, status, confirmed_at, confirmed_by_name, remark,
    campus_id, dept_id, dept_name, is_deleted, created_by_name, create_channel, confirm_channel
)
SELECT 'a1000004-0000-4000-8000-000000000002'::uuid,
       'RH-DEMO-0002',
       d.id, d.device_code, d.device_name,
       125000.00, '呼吸机涡轮组件异响，影响通气', '更换涡轮并校准',
       'repair', 'inquiry',
       NULL, 'confirmed',
       '2025-11-20 16:00:00+08'::timestamptz, '演示装备部长',
       '演示：已确认高额维修申请（含完整审核）',
       d.campus_id, d.dept_id, dept.dept_name,
       0, '演示种子', 'web', 'web'
FROM medical_device d
LEFT JOIN department dept ON dept.id = d.dept_id
WHERE d.device_code = 'DEMO-HIST-002' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM repair_high_apply WHERE id = 'a1000004-0000-4000-8000-000000000002'::uuid)
  AND NOT EXISTS (SELECT 1 FROM repair_high_apply WHERE apply_no = 'RH-DEMO-0002' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, confirm_status, confirmed_at, confirmed_by_name,
    is_deleted, created_by_name
)
SELECT v.id, 'repair_high_apply', ha.id, ha.apply_no, v.lvl, v.aname,
       v.sat, v.op, 'confirmed', v.sat + INTERVAL '5 minutes', '演示种子',
       0, '演示种子'
FROM repair_high_apply ha
CROSS JOIN (VALUES
  ('a1000005-0000-4000-8000-000000000011'::uuid, '科室主任', '演示主任', '2025-11-18 09:00:00+08'::timestamptz, '科室同意维修提报'),
  ('a1000005-0000-4000-8000-000000000012'::uuid, '装备部', '演示装备审核人', '2025-11-19 10:30:00+08'::timestamptz, '经济性评估通过，建议询价'),
  ('a1000005-0000-4000-8000-000000000013'::uuid, '分管院长', '演示分管院长', '2025-11-20 15:00:00+08'::timestamptz, '批准实施')
) AS v(id, lvl, aname, sat, op)
WHERE ha.apply_no = 'RH-DEMO-0002' AND COALESCE(ha.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM biz_manual_audit_process WHERE id = v.id);

INSERT INTO repair_high_apply (
    id, apply_no, device_id, device_code, device_name,
    estimated_amount, fault_scope, repair_goal, economy_assess, purchase_method,
    status, remark, campus_id, dept_id, dept_name,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000004-0000-4000-8000-000000000003'::uuid,
       'RH-DEMO-0003',
       d.id, d.device_code, d.device_name,
       98000.00, '探头损坏评估中', '待定',
       'other', 'in_house',
       'cancelled',
       '演示：评估后作废的高额申请',
       d.campus_id, d.dept_id, dept.dept_name,
       0, '演示种子', 'web'
FROM medical_device d
LEFT JOIN department dept ON dept.id = d.dept_id
WHERE d.device_code = 'DEMO-HIST-003' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM repair_high_apply WHERE id = 'a1000004-0000-4000-8000-000000000003'::uuid)
  AND NOT EXISTS (SELECT 1 FROM repair_high_apply WHERE apply_no = 'RH-DEMO-0003' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, confirm_status, confirmed_at, confirmed_by_name,
    is_deleted, created_by_name
)
SELECT 'a1000005-0000-4000-8000-000000000014'::uuid,
       'repair_high_apply', ha.id, ha.apply_no,
       '科室主任', '演示主任',
       '2025-10-08 11:00:00+08'::timestamptz, '同意评估，后续作废',
       'confirmed', '2025-10-08 11:05:00+08'::timestamptz, '演示种子',
       0, '演示种子'
FROM repair_high_apply ha
WHERE ha.apply_no = 'RH-DEMO-0003' AND COALESCE(ha.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM biz_manual_audit_process WHERE id = 'a1000005-0000-4000-8000-000000000014'::uuid)
LIMIT 1;

-- F8) 采购计划（申请）审批样例：待审 / 已通过
INSERT INTO purchase_plan (
    id, plan_code, plan_year, campus_id, dept_id,
    total_budget, justification, approval_status, remark,
    plan_type, device_name, brand, model, quantity, unit_budget_price,
    fill_date, is_active, is_deleted
)
SELECT 'a1000015-0000-4000-8000-000000000001'::uuid,
       'PP-DEMO-PENDING', 2026,
       (SELECT id FROM campus WHERE campus_code = 'A' LIMIT 1),
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1),
       268000.00, 'ICU 监护仪增配（演示待审）', 'pending',
       'AST-SNJ-DEMO-DATA-02 待审采购申请',
       'annual', '监护仪', 'DemoBrand', 'DH-200', 2, 134000.00,
       CURRENT_DATE, true, 0
WHERE NOT EXISTS (SELECT 1 FROM purchase_plan WHERE id = 'a1000015-0000-4000-8000-000000000001'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_plan WHERE plan_code = 'PP-DEMO-PENDING' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO purchase_plan (
    id, plan_code, plan_year, campus_id, dept_id,
    total_budget, justification, approval_status, approved_by_name, approved_at, remark,
    plan_type, device_name, brand, model, quantity, unit_budget_price,
    fill_date, is_active, is_deleted
)
SELECT 'a1000015-0000-4000-8000-000000000002'::uuid,
       'PP-DEMO-APPROVED', 2026,
       (SELECT id FROM campus WHERE campus_code = 'A' LIMIT 1),
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1),
       520000.00, '呼吸机更新置换（演示已通过）', 'approved',
       '演示分管院长', '2025-11-25 17:00:00+08'::timestamptz,
       'AST-SNJ-DEMO-DATA-02 已审采购申请',
       'annual', '呼吸机', 'DemoVent', 'DV-300', 1, 520000.00,
       CURRENT_DATE - 20, true, 0
WHERE NOT EXISTS (SELECT 1 FROM purchase_plan WHERE id = 'a1000015-0000-4000-8000-000000000002'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_plan WHERE plan_code = 'PP-DEMO-APPROVED' AND COALESCE(is_deleted, 0) = 0);

-- 待审：一级已确认 + 二级草稿
INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, confirm_status, confirmed_at, confirmed_by_name,
    is_deleted, created_by_name
)
SELECT 'a1000005-0000-4000-8000-000000000021'::uuid,
       'purchase_plan', p.id, p.plan_code,
       '科室主任', '演示主任',
       '2025-12-01 09:00:00+08'::timestamptz, '科室论证通过，请装备部复核',
       'confirmed', '2025-12-01 09:10:00+08'::timestamptz, '演示种子',
       0, '演示种子'
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-PENDING' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM biz_manual_audit_process WHERE id = 'a1000005-0000-4000-8000-000000000021'::uuid)
LIMIT 1;

INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, confirm_status,
    is_deleted, created_by_name
)
SELECT 'a1000005-0000-4000-8000-000000000022'::uuid,
       'purchase_plan', p.id, p.plan_code,
       '装备部', '演示装备审核人',
       '2025-12-02 14:00:00+08'::timestamptz, '预算与存量核对中（草稿）',
       'draft',
       0, '演示种子'
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-PENDING' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM biz_manual_audit_process WHERE id = 'a1000005-0000-4000-8000-000000000022'::uuid)
LIMIT 1;

-- 已通过：三级全确认
INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, confirm_status, confirmed_at, confirmed_by_name,
    is_deleted, created_by_name
)
SELECT v.id, 'purchase_plan', p.id, p.plan_code, v.lvl, v.aname,
       v.sat, v.op, 'confirmed', v.sat + INTERVAL '8 minutes', '演示种子',
       0, '演示种子'
FROM purchase_plan p
CROSS JOIN (VALUES
  ('a1000005-0000-4000-8000-000000000031'::uuid, '科室主任', '演示主任', '2025-11-20 09:00:00+08'::timestamptz, '同意更新置换'),
  ('a1000005-0000-4000-8000-000000000032'::uuid, '装备部', '演示装备审核人', '2025-11-22 11:00:00+08'::timestamptz, '技术参数与预算复核通过'),
  ('a1000005-0000-4000-8000-000000000033'::uuid, '分管院长', '演示分管院长', '2025-11-25 16:30:00+08'::timestamptz, '批准采购')
) AS v(id, lvl, aname, sat, op)
WHERE p.plan_code = 'PP-DEMO-APPROVED' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM biz_manual_audit_process WHERE id = v.id);

-- 演示计划补明细（头表+进程齐全；PLT-PUR-CLEAN-01）
INSERT INTO purchase_plan_item (
    id, plan_id, device_name, quantity, estimated_price, total_price,
    specification, brand_intent, priority
)
SELECT 'a1000016-0000-4000-8000-000000000001'::uuid, p.id,
       '监护仪', 2, 134000.00, 268000.00, 'DH-200', 'DemoBrand', 1
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-PENDING' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_plan_item WHERE id = 'a1000016-0000-4000-8000-000000000001'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_plan_item i WHERE i.plan_id = p.id);

INSERT INTO purchase_plan_item (
    id, plan_id, device_name, quantity, estimated_price, total_price,
    specification, brand_intent, priority
)
SELECT 'a1000016-0000-4000-8000-000000000002'::uuid, p.id,
       '呼吸机', 1, 520000.00, 520000.00, 'DV-300', 'DemoVent', 1
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-APPROVED' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_plan_item WHERE id = 'a1000016-0000-4000-8000-000000000002'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_plan_item i WHERE i.plan_id = p.id);

-- 全确认演示单同步申请确认状态
UPDATE purchase_plan p
SET apply_confirm_status = 'confirmed',
    confirmed_at = COALESCE(p.confirmed_at, NOW()),
    confirmed_by_name = COALESCE(NULLIF(TRIM(p.confirmed_by_name), ''), '演示种子')
WHERE p.plan_code = 'PP-DEMO-APPROVED'
  AND COALESCE(p.is_deleted, 0) = 0
  AND COALESCE(p.apply_confirm_status, 'draft') <> 'confirmed';

-- F9) 已确认高额申请挂演示采购计划（REP-HIGH-02 样例关联）
UPDATE repair_high_apply ha
SET purchase_plan_id = p.id,
    updated_at = CURRENT_TIMESTAMP
FROM purchase_plan p
WHERE ha.apply_no = 'RH-DEMO-0002'
  AND p.plan_code = 'PP-DEMO-APPROVED'
  AND COALESCE(ha.is_deleted, 0) = 0
  AND COALESCE(p.is_deleted, 0) = 0
  AND (ha.purchase_plan_id IS NULL OR ha.purchase_plan_id IS DISTINCT FROM p.id);

-- F10) 002 换件一条（途径演示）
INSERT INTO device_part_replacement (
    id, device_id, device_code, device_name,
    part_code, part_name, quantity, unit_price, total_price,
    replaced_at, source_mode, confirm_status, confirmed_at, confirmed_by_name,
    part_channel, cost_bearer, vendor_company_name,
    remark, is_deleted, created_by_name
)
SELECT 'a1000003-0000-4000-8000-000000000003'::uuid,
       d.id, d.device_code, d.device_name,
       'SP-TURBINE-01', '涡轮组件', 1, 45000.00, 45000.00,
       '2025-09-12 10:00:00+08'::timestamptz, 'manual_backfill', 'confirmed',
       '2025-09-12 10:20:00+08'::timestamptz, '演示种子',
       'manual', 'hospital', NULL,
       '演示：呼吸机院内采购换件', 0, '演示种子'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-002' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_part_replacement WHERE id = 'a1000003-0000-4000-8000-000000000003'::uuid)
LIMIT 1;

