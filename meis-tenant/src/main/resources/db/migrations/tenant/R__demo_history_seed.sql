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

-- =====================================================================
-- AST-LC-DEMO-01：DEMO-HIST-004 全链路（采购折返 + 合同验收入库 + 维修运维计量）
-- =====================================================================

-- G1) 台账
INSERT INTO medical_device (
    id, device_code, device_name, brand, model, device_status, is_active, is_deleted,
    campus_id, dept_id, specification, serial_number, original_value, net_value,
    enable_date, production_date, is_metrology, is_maintain_device, is_inspection_device, is_pm_device
)
SELECT 'a1000020-0000-4000-8000-000000000001'::uuid,
       'DEMO-HIST-004',
       '演示全链路设备（麻醉机）',
       'DemoAnes',
       'DA-400',
       'in_use',
       true, 0,
       (SELECT id FROM campus WHERE campus_code = 'A' LIMIT 1),
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1),
       '多功能麻醉工作站',
       'SN-DEMO-004',
       680000.00, 620000.00,
       '2025-07-25'::date, '2025-06-20'::date,
       true, true, true, true
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE id = 'a1000020-0000-4000-8000-000000000001'::uuid)
  AND NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'DEMO-HIST-004' AND COALESCE(is_deleted, 0) = 0);

-- G2) 采购申请（已审+确认）
INSERT INTO purchase_plan (
    id, plan_code, plan_year, campus_id, dept_id, applicant_name,
    total_budget, justification, approval_status, approved_by_name, approved_at,
    apply_confirm_status, confirmed_at, confirmed_by_name,
    remark, plan_type, device_name, brand, model, quantity, unit_budget_price,
    fill_date, business_chain_no, is_active, is_deleted, create_channel
)
SELECT 'a1000020-0000-4000-8000-000000000010'::uuid,
       'PP-DEMO-LC-004', 2025,
       (SELECT id FROM campus WHERE campus_code = 'A' LIMIT 1),
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1),
       '演示种子',
       680000.00, '手术室麻醉机更新（全链路演示）', 'approved',
       '演示分管院长', '2025-03-20 16:00:00+08'::timestamptz,
       'confirmed', '2025-03-20 16:30:00+08'::timestamptz, '演示种子',
       'AST-LC-DEMO-01 全链路演示申请',
       'annual', '麻醉机', 'DemoAnes', 'DA-400', 1, 680000.00,
       '2025-03-01'::date, 'CH-DEMO-004', true, 0, 'web'
WHERE NOT EXISTS (SELECT 1 FROM purchase_plan WHERE id = 'a1000020-0000-4000-8000-000000000010'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_plan WHERE plan_code = 'PP-DEMO-LC-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO purchase_plan_item (
    id, plan_id, device_name, quantity, estimated_price, total_price,
    specification, brand_intent, priority, bidding_no,
    bidding_review_result, bidding_review_comment, bidding_reviewed_at, bidding_reviewed_by_name
)
SELECT 'a1000020-0000-4000-8000-000000000011'::uuid, p.id,
       '麻醉机', 1, 680000.00, 680000.00, 'DA-400', 'DemoAnes', 1,
       'BD-DEMO-004',
       'passed', '第二次招标通过（演示）', '2025-05-18 15:00:00+08'::timestamptz, '演示装备审核人'
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_plan_item WHERE id = 'a1000020-0000-4000-8000-000000000011'::uuid)
LIMIT 1;

INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, confirm_status, confirmed_at, confirmed_by_name,
    is_deleted, created_by_name
)
SELECT v.id, 'purchase_plan', p.id, p.plan_code, v.lvl, v.aname,
       v.sat, v.op, 'confirmed', v.sat + INTERVAL '10 minutes', '演示种子',
       0, '演示种子'
FROM purchase_plan p
CROSS JOIN (VALUES
  ('a1000020-0000-4000-8000-000000000012'::uuid, '科室主任', '演示主任', '2025-03-10 09:00:00+08'::timestamptz, '科室论证通过'),
  ('a1000020-0000-4000-8000-000000000013'::uuid, '装备部', '演示装备审核人', '2025-03-15 11:00:00+08'::timestamptz, '预算复核通过'),
  ('a1000020-0000-4000-8000-000000000014'::uuid, '分管院长', '演示分管院长', '2025-03-20 15:30:00+08'::timestamptz, '批准采购')
) AS v(id, lvl, aname, sat, op)
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM biz_manual_audit_process WHERE id = v.id);

-- G3) 折返旧链（重新组包前）
INSERT INTO purchase_biz_chain (
    id, chain_no, title, plan_id, dept_id, status, remark,
    is_deleted, created_by_name, create_channel, created_at
)
SELECT 'a1000020-0000-4000-8000-000000000020'::uuid,
       'CH-DEMO-004-OLD', '麻醉机采购（旧组包·演示）',
       p.id, p.dept_id, 'cancelled',
       '演示：流标+未通过后重新组包',
       0, '演示种子', 'web', '2025-04-01 10:00:00+08'::timestamptz
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_chain WHERE id = 'a1000020-0000-4000-8000-000000000020'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_chain WHERE chain_no = 'CH-DEMO-004-OLD' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO purchase_biz_attempt (
    id, chain_id, parent_attempt_id, attempt_no, fork_reason, status, result, remark,
    is_deleted, created_by_name, create_channel, created_at, updated_at
)
SELECT 'a1000020-0000-4000-8000-000000000021'::uuid, c.id, NULL, 1, 'initial',
       'closed', 'failed_bid', '演示：第一次招标流标',
       0, '演示种子', 'web',
       '2025-04-05 10:00:00+08'::timestamptz, '2025-04-20 18:00:00+08'::timestamptz
FROM purchase_biz_chain c
WHERE c.chain_no = 'CH-DEMO-004-OLD' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_attempt WHERE id = 'a1000020-0000-4000-8000-000000000021'::uuid)
LIMIT 1;

INSERT INTO purchase_biz_attempt (
    id, chain_id, parent_attempt_id, attempt_no, fork_reason, status, result, remark,
    is_deleted, created_by_name, create_channel, created_at, updated_at
)
SELECT 'a1000020-0000-4000-8000-000000000022'::uuid, c.id,
       'a1000020-0000-4000-8000-000000000021'::uuid, 2, 'rebidding',
       'closed', 'rejected', '演示：再招未通过，准备重新组包',
       0, '演示种子', 'web',
       '2025-04-22 09:00:00+08'::timestamptz, '2025-04-28 17:00:00+08'::timestamptz
FROM purchase_biz_chain c
WHERE c.chain_no = 'CH-DEMO-004-OLD' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_attempt WHERE id = 'a1000020-0000-4000-8000-000000000022'::uuid)
LIMIT 1;

-- G4) 成功链（重新组包 + 同链再招折返后通过）
INSERT INTO purchase_biz_chain (
    id, chain_no, title, plan_id, dept_id, status, origin_chain_id, remark,
    is_deleted, created_by_name, create_channel, created_at
)
SELECT 'a1000020-0000-4000-8000-000000000030'::uuid,
       'CH-DEMO-004', '麻醉机采购（新组包·演示）',
       p.id, p.dept_id, 'closed',
       (SELECT id FROM purchase_biz_chain WHERE chain_no = 'CH-DEMO-004-OLD' AND COALESCE(is_deleted, 0) = 0 LIMIT 1),
       '演示：重新组包后流标再招通过',
       0, '演示种子', 'web', '2025-05-01 10:00:00+08'::timestamptz
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_chain WHERE id = 'a1000020-0000-4000-8000-000000000030'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_chain WHERE chain_no = 'CH-DEMO-004' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO purchase_biz_attempt (
    id, chain_id, parent_attempt_id, attempt_no, fork_reason, status, result, remark,
    is_deleted, created_by_name, create_channel, created_at, updated_at
)
SELECT 'a1000020-0000-4000-8000-000000000031'::uuid, c.id, NULL, 1, 'repack',
       'closed', 'failed_bid', '演示：新组包首次招标仍流标',
       0, '演示种子', 'web',
       '2025-05-05 10:00:00+08'::timestamptz, '2025-05-12 18:00:00+08'::timestamptz
FROM purchase_biz_chain c
WHERE c.chain_no = 'CH-DEMO-004' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_attempt WHERE id = 'a1000020-0000-4000-8000-000000000031'::uuid)
LIMIT 1;

INSERT INTO purchase_biz_attempt (
    id, chain_id, parent_attempt_id, attempt_no, fork_reason, status, result, remark,
    is_deleted, created_by_name, create_channel, created_at, updated_at
)
SELECT 'a1000020-0000-4000-8000-000000000032'::uuid, c.id,
       'a1000020-0000-4000-8000-000000000031'::uuid, 2, 'rebidding',
       'closed', 'passed', '演示：再招中标',
       0, '演示种子', 'web',
       '2025-05-15 09:00:00+08'::timestamptz, '2025-05-18 16:00:00+08'::timestamptz
FROM purchase_biz_chain c
WHERE c.chain_no = 'CH-DEMO-004' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_attempt WHERE id = 'a1000020-0000-4000-8000-000000000032'::uuid)
LIMIT 1;

-- G5) 招标前阶段
INSERT INTO purchase_front_stage (
    id, stage_no, stage, chain_id, chain_no, plan_id, plan_code,
    title, summary, result, occurred_at, dept_id, dept_name,
    applicant_name, is_deleted, created_by_name, create_channel
)
SELECT v.id, v.sno, v.stg, c.id, c.chain_no, p.id, p.plan_code,
       v.title, v.summary, 'passed', v.at,
       p.dept_id, dept.dept_name, '演示种子', 0, '演示种子', 'web'
FROM purchase_plan p
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-004' AND COALESCE(c.is_deleted, 0) = 0
LEFT JOIN department dept ON dept.id = p.dept_id
CROSS JOIN (VALUES
  ('a1000020-0000-4000-8000-000000000040'::uuid, 'FS-DEMO-004-1', 'demand_research', '需求调研', '手术室麻醉机需求调研完成', '2025-03-21 09:00:00+08'::timestamptz),
  ('a1000020-0000-4000-8000-000000000041'::uuid, 'FS-DEMO-004-2', 'engineer_review', '工程师审核', '技术参数审核通过', '2025-03-22 10:00:00+08'::timestamptz),
  ('a1000020-0000-4000-8000-000000000042'::uuid, 'FS-DEMO-004-3', 'argumentation', '论证', '院内论证会通过', '2025-03-24 09:30:00+08'::timestamptz),
  ('a1000020-0000-4000-8000-000000000043'::uuid, 'FS-DEMO-004-4', 'demand_submit', '需求提报', '正式提报采购', '2025-03-26 11:00:00+08'::timestamptz)
) AS v(id, sno, stg, title, summary, at)
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_front_stage WHERE id = v.id);

-- AST-LC-UX-PUR-BP-01：已存在行强制覆盖时序（确认 03-20 之后、旧组包 04-01 之前）
UPDATE purchase_front_stage f
SET occurred_at = v.at,
    updated_at = CURRENT_TIMESTAMP
FROM (VALUES
  ('a1000020-0000-4000-8000-000000000040'::uuid, '2025-03-21 09:00:00+08'::timestamptz),
  ('a1000020-0000-4000-8000-000000000041'::uuid, '2025-03-22 10:00:00+08'::timestamptz),
  ('a1000020-0000-4000-8000-000000000042'::uuid, '2025-03-24 09:30:00+08'::timestamptz),
  ('a1000020-0000-4000-8000-000000000043'::uuid, '2025-03-26 11:00:00+08'::timestamptz)
) AS v(id, at)
WHERE f.id = v.id
  AND COALESCE(f.is_deleted, 0) = 0
  AND f.occurred_at IS DISTINCT FROM v.at;

-- G6) 合同 / 验收 / 入库
INSERT INTO purchase_contract (
    id, contract_code, contract_name, sign_date, start_date, end_date,
    contract_amount, status, approval_status, business_chain_no,
    is_deleted, created_by_name, created_at
)
SELECT 'a1000020-0000-4000-8000-000000000050'::uuid,
       'CT-DEMO-004', '麻醉机采购合同（演示）',
       '2025-06-01'::date, '2025-06-01'::date, '2026-06-01'::date,
       680000.00, 'active', 'approved', 'CH-DEMO-004',
       0, '演示种子', '2025-06-01 10:00:00+08'::timestamptz
WHERE NOT EXISTS (SELECT 1 FROM purchase_contract WHERE id = 'a1000020-0000-4000-8000-000000000050'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_contract WHERE contract_code = 'CT-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO purchase_acceptance (
    id, acceptance_no, contract_id, acceptance_date, acceptance_status,
    quality_check_passed, installation_completed, approval_status, business_chain_no,
    is_deleted, created_by_name, created_at, approved_by_name, approved_at
)
SELECT 'a1000020-0000-4000-8000-000000000051'::uuid,
       'AC-DEMO-004', ct.id, '2025-07-15'::date, 'passed',
       true, true, 'approved', 'CH-DEMO-004',
       0, '演示种子', '2025-07-15 10:00:00+08'::timestamptz,
       '演示装备审核人', '2025-07-15 16:00:00+08'::timestamptz
FROM purchase_contract ct
WHERE ct.contract_code = 'CT-DEMO-004' AND COALESCE(ct.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_acceptance WHERE id = 'a1000020-0000-4000-8000-000000000051'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_acceptance WHERE acceptance_no = 'AC-DEMO-004' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO device_entry (
    id, entry_no, contract_id, acceptance_id, entry_date, entry_type, status,
    business_chain_no, warehouse_id, plan_id, is_deleted, created_by_name, created_at
)
SELECT 'a1000020-0000-4000-8000-000000000052'::uuid,
       'EN-DEMO-004', ct.id, ac.id, '2025-07-20'::date, 'purchase', 'completed',
       'CH-DEMO-004',
       (SELECT id FROM warehouse WHERE warehouse_code = 'WH01' LIMIT 1),
       (SELECT id FROM purchase_plan WHERE plan_code = 'PP-DEMO-LC-004' AND COALESCE(is_deleted, 0) = 0 LIMIT 1),
       0, '演示种子', '2025-07-20 10:00:00+08'::timestamptz
FROM purchase_contract ct
JOIN purchase_acceptance ac ON ac.acceptance_no = 'AC-DEMO-004' AND COALESCE(ac.is_deleted, 0) = 0
WHERE ct.contract_code = 'CT-DEMO-004' AND COALESCE(ct.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_entry WHERE id = 'a1000020-0000-4000-8000-000000000052'::uuid)
  AND NOT EXISTS (SELECT 1 FROM device_entry WHERE entry_no = 'EN-DEMO-004' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

UPDATE medical_device d
SET contract_id = ct.id,
    updated_at = CURRENT_TIMESTAMP
FROM purchase_contract ct
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND ct.contract_code = 'CT-DEMO-004' AND COALESCE(ct.is_deleted, 0) = 0
  AND (d.contract_id IS NULL OR d.contract_id IS DISTINCT FROM ct.id);

-- G7) 生命链 formal + 旧链 backfill（可查中断链）
INSERT INTO device_lifecycle_link (
    id, device_id, device_code, device_name, chain_id, attempt_id,
    link_type, linked_at, remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000020-0000-4000-8000-000000000060'::uuid,
       d.id, d.device_code, d.device_name, c.id,
       (SELECT id FROM purchase_biz_attempt WHERE chain_id = c.id AND attempt_no = 2 AND COALESCE(is_deleted, 0) = 0 LIMIT 1),
       'formal', '2025-07-20 12:00:00+08'::timestamptz,
       '演示：入库时已关联采购过程', 0, '演示种子', 'web'
FROM medical_device d
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-004' AND COALESCE(c.is_deleted, 0) = 0
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_lifecycle_link WHERE id = 'a1000020-0000-4000-8000-000000000060'::uuid)
  AND NOT EXISTS (
      SELECT 1 FROM device_lifecycle_link l
      WHERE l.device_id = d.id AND l.chain_id = c.id AND COALESCE(l.is_deleted, 0) = 0
  )
LIMIT 1;

INSERT INTO device_lifecycle_link (
    id, device_id, device_code, device_name, chain_id, attempt_id,
    link_type, linked_at, remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000020-0000-4000-8000-000000000061'::uuid,
       d.id, d.device_code, d.device_name, c.id,
       (SELECT id FROM purchase_biz_attempt WHERE chain_id = c.id AND attempt_no = 2 AND COALESCE(is_deleted, 0) = 0 LIMIT 1),
       'backfill', '2025-07-21 09:00:00+08'::timestamptz,
       '演示：事后补关联旧组包中断链', 0, '演示种子', 'web'
FROM medical_device d
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-004-OLD' AND COALESCE(c.is_deleted, 0) = 0
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_lifecycle_link WHERE id = 'a1000020-0000-4000-8000-000000000061'::uuid)
  AND NOT EXISTS (
      SELECT 1 FROM device_lifecycle_link l
      WHERE l.device_id = d.id AND l.chain_id = c.id AND COALESCE(l.is_deleted, 0) = 0
  )
LIMIT 1;

-- G7b) 台份：旧链已折返，新链绑定 DEMO-HIST-004
INSERT INTO purchase_unit_slot (
    id, slot_no, chain_id, chain_no, plan_id, plan_code, plan_item_id, unit_seq,
    intended_name, status, origin_slot_id, superseded_by_slot_id,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000020-0000-4000-8000-000000000080'::uuid,
       'CH-DEMO-004-OLD-U01', c.id, c.chain_no, p.id, p.plan_code, i.id, 1,
       '麻醉机', 'superseded', NULL, 'a1000020-0000-4000-8000-000000000081'::uuid,
       0, '演示种子', 'web'
FROM purchase_biz_chain c
JOIN purchase_plan p ON p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
LEFT JOIN purchase_plan_item i ON i.plan_id = p.id AND COALESCE(i.is_deleted, 0) = 0
WHERE c.chain_no = 'CH-DEMO-004-OLD' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_unit_slot WHERE id = 'a1000020-0000-4000-8000-000000000080'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_unit_slot WHERE slot_no = 'CH-DEMO-004-OLD-U01' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO purchase_unit_slot (
    id, slot_no, chain_id, chain_no, plan_id, plan_code, plan_item_id, unit_seq,
    intended_name, status, device_id, device_code, device_name, serial_number, origin_slot_id,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000020-0000-4000-8000-000000000081'::uuid,
       'CH-DEMO-004-U01', c.id, c.chain_no, p.id, p.plan_code, i.id, 1,
       '麻醉机', 'bound', d.id, d.device_code, d.device_name, d.serial_number,
       'a1000020-0000-4000-8000-000000000080'::uuid,
       0, '演示种子', 'web'
FROM purchase_biz_chain c
JOIN purchase_plan p ON p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
LEFT JOIN purchase_plan_item i ON i.plan_id = p.id AND COALESCE(i.is_deleted, 0) = 0
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
WHERE c.chain_no = 'CH-DEMO-004' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_unit_slot WHERE id = 'a1000020-0000-4000-8000-000000000081'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_unit_slot WHERE slot_no = 'CH-DEMO-004-U01' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

UPDATE purchase_unit_slot old
SET superseded_by_slot_id = neu.id,
    status = 'superseded',
    updated_at = NOW()
FROM purchase_unit_slot neu
WHERE old.slot_no = 'CH-DEMO-004-OLD-U01'
  AND neu.slot_no = 'CH-DEMO-004-U01'
  AND COALESCE(old.is_deleted, 0) = 0
  AND COALESCE(neu.is_deleted, 0) = 0
  AND (old.superseded_by_slot_id IS DISTINCT FROM neu.id OR old.status <> 'superseded');

UPDATE purchase_unit_slot neu
SET origin_slot_id = old.id,
    updated_at = NOW()
FROM purchase_unit_slot old
WHERE neu.slot_no = 'CH-DEMO-004-U01'
  AND old.slot_no = 'CH-DEMO-004-OLD-U01'
  AND COALESCE(neu.is_deleted, 0) = 0
  AND COALESCE(old.is_deleted, 0) = 0
  AND neu.origin_slot_id IS DISTINCT FROM old.id;

-- 演示申请头数量为 1：存量修补若按多余明细拆出多台，仅保留第 1 台
UPDATE purchase_unit_slot
SET is_deleted = 1, deleted_at = NOW(), deleted_by_name = '演示种子', status = 'cancelled'
WHERE chain_no = 'CH-DEMO-004'
  AND slot_no <> 'CH-DEMO-004-U01'
  AND COALESCE(is_deleted, 0) = 0
  AND status = 'unbound';

-- AST-LC-PUR-SLOT-AXIS-01：已存在台份强制覆盖绑定、序列号副本与预台账（不清院内数据）
UPDATE purchase_unit_slot s
SET status = 'bound',
    device_id = d.id,
    device_code = d.device_code,
    device_name = d.device_name,
    serial_number = d.serial_number,
    pre_device_id = pre.id,
    pre_no = pre.pre_no,
    chain_id = c.id,
    chain_no = c.chain_no,
    plan_id = p.id,
    plan_code = p.plan_code,
    updated_at = '2025-07-20 12:00:00+08'::timestamptz,
    updated_by_name = '演示种子'
FROM medical_device d
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-004' AND COALESCE(c.is_deleted, 0) = 0
JOIN purchase_plan p ON p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
LEFT JOIN purchase_pre_device pre ON pre.device_id = d.id AND COALESCE(pre.is_deleted, 0) = 0
WHERE s.slot_no = 'CH-DEMO-004-U01'
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND COALESCE(s.is_deleted, 0) = 0
  AND (
       s.status IS DISTINCT FROM 'bound'
    OR s.device_id IS DISTINCT FROM d.id
    OR s.serial_number IS DISTINCT FROM d.serial_number
    OR s.pre_device_id IS DISTINCT FROM pre.id
    OR s.pre_no IS DISTINCT FROM pre.pre_no
    OR s.chain_id IS DISTINCT FROM c.id
  );

UPDATE medical_device d
SET serial_number = 'SN-DEMO-004',
    updated_at = CURRENT_TIMESTAMP
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND (d.serial_number IS NULL OR TRIM(d.serial_number) = '' OR d.serial_number IS DISTINCT FROM 'SN-DEMO-004');

-- 入库明细：按台过滤采购轴入库节点
INSERT INTO device_entry_item (
    id, entry_id, device_id, device_name, brand, model, specification,
    serial_number, quantity, unit_price, total_price, entry_no, device_code,
    is_accepted, accepted_device_id, created_at
)
SELECT 'a1000020-0000-4000-8000-000000000053'::uuid,
       e.id, d.id, d.device_name, d.brand, d.model, d.specification,
       d.serial_number, 1, 680000.00, 680000.00, e.entry_no, d.device_code,
       true, d.id, '2025-07-20 10:00:00+08'::timestamptz
FROM device_entry e
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
WHERE e.entry_no = 'EN-DEMO-004' AND COALESCE(e.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_entry_item WHERE id = 'a1000020-0000-4000-8000-000000000053'::uuid)
  AND NOT EXISTS (
      SELECT 1 FROM device_entry_item i
      WHERE i.entry_id = e.id AND i.device_id = d.id AND COALESCE(i.is_deleted, 0) = 0
  )
LIMIT 1;

UPDATE device_entry_item i
SET device_id = d.id,
    device_code = d.device_code,
    device_name = d.device_name,
    serial_number = d.serial_number,
    entry_no = e.entry_no,
    is_accepted = true,
    accepted_device_id = d.id
FROM device_entry e
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
WHERE i.id = 'a1000020-0000-4000-8000-000000000053'::uuid
  AND e.entry_no = 'EN-DEMO-004'
  AND (
       i.device_id IS DISTINCT FROM d.id
    OR i.serial_number IS DISTINCT FROM d.serial_number
    OR i.entry_no IS DISTINCT FROM e.entry_no
  );

-- G8) 归属 / 位置当前段
INSERT INTO device_ownership_period (
    id, device_id, device_code, device_name, campus_id, campus_name,
    owner_type, dept_id, dept_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000020-0000-4000-8000-000000000070'::uuid,
       d.id, d.device_code, d.device_name, c.id, c.campus_name,
       'dept', dept.id, dept.dept_name,
       '2025-08-01 00:00:00+08'::timestamptz, NULL,
       'issue', 'manual_backfill', 'confirmed',
       '2025-08-01 00:00:00+08'::timestamptz, '演示种子',
       '演示：发放至科室', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id
LEFT JOIN department dept ON dept.id = d.dept_id
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_ownership_period WHERE id = 'a1000020-0000-4000-8000-000000000070'::uuid)
LIMIT 1;

INSERT INTO device_location_period (
    id, device_id, device_code, device_name,
    location_floor, room_number, location_detail, campus_id, campus_name, building_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000020-0000-4000-8000-000000000071'::uuid,
       d.id, d.device_code, d.device_name,
       '3F', 'OR-ANES', '手术室麻醉准备间', c.id, c.campus_name, '门诊综合楼',
       '2025-08-01 00:00:00+08'::timestamptz, NULL,
       'issue', 'manual_backfill', 'confirmed',
       '2025-08-01 00:00:00+08'::timestamptz, '演示种子',
       '演示：当前位置', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus c ON c.id = d.campus_id
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_location_period WHERE id = 'a1000020-0000-4000-8000-000000000071'::uuid)
LIMIT 1;

-- G9) 维修工单
INSERT INTO repair_workorder (
    id, wo_no, device_id, device_code, device_name,
    report_time, fault_description, urgency_level, status,
    repair_type, solution_description, labor_cost, parts_cost, total_cost,
    is_deleted, created_by_name, created_at
)
SELECT 'a1000020-0000-4000-8000-000000000080'::uuid,
       'WO-DEMO-004', d.id, d.device_code, d.device_name,
       '2025-09-10 08:30:00+08'::timestamptz,
       '演示：蒸发器浓度报警偶发', 'normal', 'completed',
       'in_house', '清洁校准后恢复', 200.00, 0, 200.00,
       0, '演示种子', '2025-09-10 08:30:00+08'::timestamptz
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM repair_workorder WHERE id = 'a1000020-0000-4000-8000-000000000080'::uuid)
  AND NOT EXISTS (SELECT 1 FROM repair_workorder WHERE wo_no = 'WO-DEMO-004' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

-- G10) 保养 / 巡检 / PM / 计量执行
INSERT INTO maintenance_execution (
    id, execution_no, source_type, status, executor_name,
    execute_start_time, execute_end_time, planned_date,
    is_deleted, created_by_name, create_channel, created_at
)
SELECT 'a1000020-0000-4000-8000-000000000090'::uuid,
       'ME-DEMO-004', 'manual', 'completed', '演示工程师',
       '2025-10-08 09:00:00+08'::timestamptz, '2025-10-08 11:00:00+08'::timestamptz, '2025-10-08'::date,
       0, '演示种子', 'web', '2025-10-08 09:00:00+08'::timestamptz
WHERE NOT EXISTS (SELECT 1 FROM maintenance_execution WHERE id = 'a1000020-0000-4000-8000-000000000090'::uuid)
  AND NOT EXISTS (SELECT 1 FROM maintenance_execution WHERE execution_no = 'ME-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO maintenance_execution_item (
    id, execution_id, execution_no, device_id, device_code, device_name,
    status, overall_result, executor_name, start_time, end_time, is_deleted
)
SELECT 'a1000020-0000-4000-8000-000000000091'::uuid, e.id, e.execution_no,
       d.id, d.device_code, d.device_name,
       'completed', 'passed', '演示工程师',
       e.execute_start_time, e.execute_end_time, 0
FROM maintenance_execution e
CROSS JOIN medical_device d
WHERE e.execution_no = 'ME-DEMO-004' AND COALESCE(e.is_deleted, 0) = 0
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM maintenance_execution_item WHERE id = 'a1000020-0000-4000-8000-000000000091'::uuid)
LIMIT 1;

INSERT INTO inspection_execution (
    id, execution_no, source_type, status, executor_name,
    execute_start_time, execute_end_time, planned_date,
    is_deleted, created_by_name, create_channel, created_at
)
SELECT 'a1000020-0000-4000-8000-000000000092'::uuid,
       'IE-DEMO-004', 'manual', 'completed', '演示巡检员',
       '2025-10-15 14:00:00+08'::timestamptz, '2025-10-15 15:00:00+08'::timestamptz, '2025-10-15'::date,
       0, '演示种子', 'web', '2025-10-15 14:00:00+08'::timestamptz
WHERE NOT EXISTS (SELECT 1 FROM inspection_execution WHERE id = 'a1000020-0000-4000-8000-000000000092'::uuid)
  AND NOT EXISTS (SELECT 1 FROM inspection_execution WHERE execution_no = 'IE-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO inspection_execution_item (
    id, execution_id, execution_no, device_id, device_code, device_name,
    status, overall_result, executor_name, start_time, end_time, is_deleted
)
SELECT 'a1000020-0000-4000-8000-000000000093'::uuid, e.id, e.execution_no,
       d.id, d.device_code, d.device_name,
       'completed', 'passed', '演示巡检员',
       e.execute_start_time, e.execute_end_time, 0
FROM inspection_execution e
CROSS JOIN medical_device d
WHERE e.execution_no = 'IE-DEMO-004' AND COALESCE(e.is_deleted, 0) = 0
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inspection_execution_item WHERE id = 'a1000020-0000-4000-8000-000000000093'::uuid)
LIMIT 1;

INSERT INTO pm_execution (
    id, execution_no, source_type, status, executor_name,
    execute_start_time, execute_end_time, planned_date,
    is_deleted, created_by_name, create_channel, created_at
)
SELECT 'a1000020-0000-4000-8000-000000000094'::uuid,
       'PM-DEMO-004', 'manual', 'completed', '演示PM工程师',
       '2025-11-01 09:00:00+08'::timestamptz, '2025-11-01 12:00:00+08'::timestamptz, '2025-11-01'::date,
       0, '演示种子', 'web', '2025-11-01 09:00:00+08'::timestamptz
WHERE NOT EXISTS (SELECT 1 FROM pm_execution WHERE id = 'a1000020-0000-4000-8000-000000000094'::uuid)
  AND NOT EXISTS (SELECT 1 FROM pm_execution WHERE execution_no = 'PM-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO pm_execution_item (
    id, execution_id, execution_no, device_id, device_code, device_name,
    status, overall_result, executor_name, start_time, end_time, is_deleted
)
SELECT 'a1000020-0000-4000-8000-000000000095'::uuid, e.id, e.execution_no,
       d.id, d.device_code, d.device_name,
       'completed', 'passed', '演示PM工程师',
       e.execute_start_time, e.execute_end_time, 0
FROM pm_execution e
CROSS JOIN medical_device d
WHERE e.execution_no = 'PM-DEMO-004' AND COALESCE(e.is_deleted, 0) = 0
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM pm_execution_item WHERE id = 'a1000020-0000-4000-8000-000000000095'::uuid)
LIMIT 1;

INSERT INTO metrology_execution (
    id, execution_no, status, planned_date,
    execute_start_time, execute_end_time,
    is_deleted, created_by_name, create_channel, created_at, remark
)
SELECT 'a1000020-0000-4000-8000-000000000096'::uuid,
       'MT-DEMO-004', 'completed', '2025-11-20'::date,
       '2025-11-20 09:30:00+08'::timestamptz, '2025-11-20 11:30:00+08'::timestamptz,
       0, '演示种子', 'web', '2025-11-20 09:30:00+08'::timestamptz,
       '演示：麻醉机计量检定'
WHERE NOT EXISTS (SELECT 1 FROM metrology_execution WHERE id = 'a1000020-0000-4000-8000-000000000096'::uuid)
  AND NOT EXISTS (SELECT 1 FROM metrology_execution WHERE execution_no = 'MT-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO metrology_execution_item (
    id, execution_id, execution_no, device_id, device_code, device_name,
    status, overall_result, certificate_no, is_deleted
)
SELECT 'a1000020-0000-4000-8000-000000000097'::uuid, e.id, e.execution_no,
       d.id, d.device_code, d.device_name,
       'completed', 'passed', 'CERT-DEMO-004', 0
FROM metrology_execution e
CROSS JOIN medical_device d
WHERE e.execution_no = 'MT-DEMO-004' AND COALESCE(e.is_deleted, 0) = 0
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM metrology_execution_item WHERE id = 'a1000020-0000-4000-8000-000000000097'::uuid)
LIMIT 1;



-- AST-LC-DEMO-02：DEMO-HIST-004 查看态全 Sheet 补数（幂等；固定 UUID a1000021-*）
-- 依赖：AST-LC-DEMO-01 已建 DEMO-HIST-004

-- H0) 台账卡片字段充实
UPDATE medical_device d
SET udi_di = COALESCE(NULLIF(TRIM(d.udi_di), ''), '06912345670004'),
    udi_pi = COALESCE(NULLIF(TRIM(d.udi_pi), ''), 'LOT-DEMO-004'),
    common_name = COALESCE(NULLIF(TRIM(d.common_name), ''), '麻醉工作站'),
    registration_no = COALESCE(NULLIF(TRIM(d.registration_no), ''), '国械注进20253010400'),
    location_floor = COALESCE(NULLIF(TRIM(d.location_floor), ''), '3F'),
    room_number = COALESCE(NULLIF(TRIM(d.room_number), ''), 'OR-ANES'),
    location_detail = COALESCE(NULLIF(TRIM(d.location_detail), ''), '手术室麻醉准备间'),
    manage_dept_id = COALESCE(d.manage_dept_id, (SELECT id FROM department WHERE dept_code = '001' LIMIT 1)),
    is_shared_device = COALESCE(d.is_shared_device, false),
    updated_at = CURRENT_TIMESTAMP
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0;

-- H1) 设备证照
INSERT INTO device_license (
    id, device_id, device_code, device_name, license_type, license_no,
    issue_date, expiry_date, issuer_name, remark, is_deleted, created_by_name, create_channel
)
SELECT v.id, d.id, d.device_code, d.device_name, v.ltype, v.lno,
       v.iss, v.exp, v.issuer, v.remark, 0, '演示种子', 'web'
FROM medical_device d
CROSS JOIN (VALUES
  ('a1000021-0000-4000-8000-000000000001'::uuid, 'registration', 'REG-DEMO-004',
   '2025-04-01'::date, '2030-04-01'::date, '国家药监局', '演示注册证'),
  ('a1000021-0000-4000-8000-000000000002'::uuid, 'metrology', 'JL-DEMO-004',
   '2025-11-20'::date, '2026-11-20'::date, '市计量检测院', '演示计量证书')
) AS v(id, ltype, lno, iss, exp, issuer, remark)
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_license WHERE id = v.id);

-- H2) 培训授权
INSERT INTO device_training_auth (
    id, device_id, device_code, device_name, user_id, user_name,
    cert_name, cert_no, trained_at, expiry_date, auth_scope, trainer_name,
    remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000010'::uuid,
       d.id, d.device_code, d.device_name,
       u.id, u.real_name,
       '麻醉机操作授权', 'PX-DEMO-004',
       '2025-08-10'::date, '2027-08-10'::date, 'operate', '演示培训师',
       '演示：科内授权', 0, '演示种子', 'web'
FROM medical_device d
CROSS JOIN LATERAL (
  SELECT id, real_name FROM sys_user WHERE COALESCE(is_deleted, 0) = 0 ORDER BY created_at NULLS LAST LIMIT 1
) u
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_training_auth WHERE id = 'a1000021-0000-4000-8000-000000000010'::uuid);

INSERT INTO device_training_auth (
    id, device_id, device_code, device_name, user_name,
    cert_name, cert_no, trained_at, expiry_date, auth_scope, trainer_name,
    remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000011'::uuid,
       d.id, d.device_code, d.device_name, '演示麻醉医师',
       '麻醉机维护授权', 'PX-DEMO-004B',
       '2025-08-12'::date, '2026-08-12'::date, 'maintain', '演示培训师',
       '演示：维护授权（无绑定账号）', 0, '演示种子', 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_training_auth WHERE id = 'a1000021-0000-4000-8000-000000000011'::uuid);

-- H3) 附属低值品
INSERT INTO device_accessory (
    id, device_id, device_code, device_name, accessory_name, accessory_code,
    specification, serial_number, quantity, unit_price, purchase_date, status,
    remark, is_deleted, created_by_name, create_channel
)
SELECT v.id, d.id, d.device_code, d.device_name, v.aname, v.acode,
       v.spec, v.sn, v.qty, v.price, v.pdt, 'in_use',
       v.remark, 0, '演示种子', 'web'
FROM medical_device d
CROSS JOIN (VALUES
  ('a1000021-0000-4000-8000-000000000020'::uuid, '呼吸回路套件', 'ACC-DEMO-004-1', '成人标准', 'SN-ACC-004-1', 2, 860.00, '2025-07-25'::date, '演示附属'),
  ('a1000021-0000-4000-8000-000000000021'::uuid, '蒸发器钥匙', 'ACC-DEMO-004-2', '通用', NULL, 1, 120.00, '2025-07-25'::date, '演示低值品')
) AS v(id, aname, acode, spec, sn, qty, price, pdt, remark)
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_accessory WHERE id = v.id);

-- H4) UDI 历史（闭合 + 当前）
INSERT INTO device_udi_history (
    id, device_id, device_code, device_name, udi_di, udi_pi,
    effective_from, effective_to, change_reason, remark,
    is_deleted, created_by_name, create_channel
)
SELECT v.id, d.id, d.device_code, d.device_name, v.di, v.pi,
       v.efrom, v.eto, v.reason, v.remark, 0, '演示种子', 'web'
FROM medical_device d
CROSS JOIN (VALUES
  ('a1000021-0000-4000-8000-000000000030'::uuid, '06912345670004-OLD', 'LOT-OLD-004',
   '2025-07-20 00:00:00+08'::timestamptz, '2025-08-01 00:00:00+08'::timestamptz, 'correct', '演示：入库纠错前UDI'),
  ('a1000021-0000-4000-8000-000000000031'::uuid, '06912345670004', 'LOT-DEMO-004',
   '2025-08-01 00:00:00+08'::timestamptz, NULL, 'assign', '演示：当前UDI')
) AS v(id, di, pi, efrom, eto, reason, remark)
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_udi_history WHERE id = v.id);

-- H5) 设备档案（说明书/合格证/图片占位 URL）
INSERT INTO device_archive_file (
    id, device_id, device_code, device_name, archive_type, title,
    file_url, file_name, file_size, content_type, version_no, source,
    remark, is_deleted, created_by_name, create_channel, sort_order
)
SELECT v.id, d.id, d.device_code, d.device_name, v.atype, v.title,
       v.url, v.fname, v.fsize, v.ctype, 1, 'upload',
       v.remark, 0, '演示种子', 'web', v.sort
FROM medical_device d
CROSS JOIN (VALUES
  ('a1000021-0000-4000-8000-000000000040'::uuid, 'manual', '麻醉机操作说明书',
   '/files/demo/demo-hist-004-manual.pdf', '麻醉机操作说明书.pdf', 204800, 'application/pdf', '演示档案', 1),
  ('a1000021-0000-4000-8000-000000000041'::uuid, 'certificate', '出厂合格证',
   '/files/demo/demo-hist-004-cert.pdf', '出厂合格证.pdf', 51200, 'application/pdf', '演示档案', 2),
  ('a1000021-0000-4000-8000-000000000042'::uuid, 'image', '设备外观照',
   '/files/demo/demo-hist-004-front.jpg', '设备外观照.jpg', 153600, 'image/jpeg', '演示图片（档案侧）', 3)
) AS v(id, atype, title, url, fname, fsize, ctype, remark, sort)
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_archive_file WHERE id = v.id);

-- H6) 维保包 + 设备关联
INSERT INTO device_warranty (
    id, supplier_name, start_date, end_date, total_amount, coverage_content,
    contact_person, contact_phone, remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000050'::uuid,
       '演示维保公司', '2025-08-01'::date, '2027-08-01'::date, 48000.00,
       '整机保修+年度巡检', '演示维保联系人', '13800000004',
       'AST-LC-DEMO-02 维保包', 0, '演示种子', 'web'
WHERE NOT EXISTS (SELECT 1 FROM device_warranty WHERE id = 'a1000021-0000-4000-8000-000000000050'::uuid);

INSERT INTO device_warranty_device (
    id, warranty_id, device_id, device_code, device_name, unit_price,
    remark, is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000051'::uuid, w.id, d.id, d.device_code, d.device_name,
       48000.00, '演示：本机入包', 0, '演示种子'
FROM device_warranty w
CROSS JOIN medical_device d
WHERE w.id = 'a1000021-0000-4000-8000-000000000050'::uuid
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_warranty_device WHERE id = 'a1000021-0000-4000-8000-000000000051'::uuid)
LIMIT 1;

-- H7) 资产标签打印日志
INSERT INTO device_label_print_log (
    id, device_id, device_code, device_name, printed_at, printed_by_name,
    template_code, biz_type, biz_no, remark, is_deleted, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000060'::uuid,
       d.id, d.device_code, d.device_name,
       '2025-08-02 10:00:00+08'::timestamptz, '演示种子',
       'asset_label_default', 'medical_device', d.device_code,
       '演示：入库后首次打标', 0, 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_label_print_log WHERE id = 'a1000021-0000-4000-8000-000000000060'::uuid);

-- H8) 配件更换：单据关联风格 + 手工补录
INSERT INTO device_part_replacement (
    id, device_id, device_code, device_name,
    part_code, part_name, part_specification, quantity, unit_price, total_price,
    replaced_at, source_mode, confirm_status, confirmed_at, confirmed_by_name,
    part_channel, cost_bearer, vendor_company_name,
    remark, is_deleted, created_by_name, create_channel
)
SELECT v.id, d.id, d.device_code, d.device_name,
       v.pcode, v.pname, v.spec, v.qty, v.price, v.total,
       v.at, v.smode, v.cstat, v.cat, v.cname,
       v.pchan, v.bearer, v.vendor,
       v.remark, 0, '演示种子', 'web'
FROM medical_device d
CROSS JOIN (VALUES
  ('a1000021-0000-4000-8000-000000000070'::uuid, 'SP-SENSOR-004', '氧浓度传感器', 'O2',
   1, 3200.00, 3200.00, '2025-09-12 11:00:00+08'::timestamptz,
   'biz_doc', 'confirmed', '2025-09-12 11:30:00+08'::timestamptz, '演示种子',
   'repair', 'hospital', NULL, '演示：随维修工单更换'),
  ('a1000021-0000-4000-8000-000000000071'::uuid, 'SP-FILTER-004', '进气滤芯', '标准',
   2, 180.00, 360.00, '2025-10-20 09:00:00+08'::timestamptz,
   'manual_backfill', 'confirmed', '2025-10-20 09:20:00+08'::timestamptz, '演示种子',
   'manual', 'hospital', '演示维保公司', '演示：手工补录已确认'),
  ('a1000021-0000-4000-8000-000000000072'::uuid, 'SP-HOSE-004', '呼吸软管', '成人',
   1, 260.00, 260.00, '2025-11-05 14:00:00+08'::timestamptz,
   'manual_backfill', 'draft', NULL, NULL,
   'manual', 'hospital', NULL, '演示：手工补录草稿（待确认）')
) AS v(id, pcode, pname, spec, qty, price, total, at, smode, cstat, cat, cname, pchan, bearer, vendor, remark)
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_part_replacement WHERE id = v.id);

-- H9) 保养/巡检/PM 计划（头+明细）
INSERT INTO maintenance_plan (
    id, plan_no, plan_code, plan_name, device_id, maintenance_level, cycle_type, cycle_value, cycle_days,
    next_due_date, last_maintained_at, status, approval_status, approved_by_name, approved_at,
    assigned_user_name, template_name, dept_id, campus_id,
    remark, is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000080'::uuid,
       'MP-DEMO-004', 'MP-DEMO-004', '麻醉机季度保养计划',
       d.id, 'L2', 'month', 3, 90,
       '2026-01-08'::date, '2025-10-08'::date, 'active', 'approved',
       '演示装备审核人', '2025-08-05 10:00:00+08'::timestamptz,
       '演示工程师', '麻醉机保养模板', d.dept_id, d.campus_id,
       'AST-LC-DEMO-02', 0, '演示种子'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM maintenance_plan WHERE id = 'a1000021-0000-4000-8000-000000000080'::uuid)
  AND NOT EXISTS (SELECT 1 FROM maintenance_plan WHERE plan_no = 'MP-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO maintenance_plan_item (
    id, plan_id, plan_no, device_id, device_code, device_name, dept_id, dept_name,
    last_done_date, next_due_date, assigned_user_name, item_status,
    is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000081'::uuid, p.id, p.plan_no,
       d.id, d.device_code, d.device_name, d.dept_id, dept.dept_name,
       '2025-10-08'::date, '2026-01-08'::date, '演示工程师', 'active',
       0, '演示种子'
FROM maintenance_plan p
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
LEFT JOIN department dept ON dept.id = d.dept_id
WHERE p.plan_no = 'MP-DEMO-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM maintenance_plan_item WHERE id = 'a1000021-0000-4000-8000-000000000081'::uuid)
LIMIT 1;

UPDATE maintenance_execution e
SET plan_no = COALESCE(NULLIF(TRIM(e.plan_no), ''), 'MP-DEMO-004'),
    plan_id = COALESCE(e.plan_id, (SELECT id FROM maintenance_plan WHERE plan_no = 'MP-DEMO-004' AND COALESCE(is_deleted, 0) = 0 LIMIT 1))
WHERE e.execution_no = 'ME-DEMO-004' AND COALESCE(e.is_deleted, 0) = 0;

INSERT INTO inspection_plan (
    id, plan_no, plan_code, plan_name, device_id, cycle_type, cycle_value, cycle_days,
    next_due_date, last_inspected_at, status, approval_status, approved_by_name, approved_at,
    assigned_inspector_name, template_name, dept_id,
    remark, is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000082'::uuid,
       'IP-DEMO-004', 'IP-DEMO-004', '麻醉机月度巡检计划',
       d.id, 'month', 1, 30,
       '2025-11-15'::date, '2025-10-15'::date, 'active', 'approved',
       '演示装备审核人', '2025-08-05 11:00:00+08'::timestamptz,
       '演示巡检员', '麻醉机巡检模板', d.dept_id,
       'AST-LC-DEMO-02', 0, '演示种子'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inspection_plan WHERE id = 'a1000021-0000-4000-8000-000000000082'::uuid)
  AND NOT EXISTS (SELECT 1 FROM inspection_plan WHERE plan_no = 'IP-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO inspection_plan_item (
    id, plan_id, plan_no, device_id, device_code, device_name, dept_id, dept_name,
    last_done_date, next_due_date, assigned_user_name, item_status,
    is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000083'::uuid, p.id, p.plan_no,
       d.id, d.device_code, d.device_name, d.dept_id, dept.dept_name,
       '2025-10-15'::date, '2025-11-15'::date, '演示巡检员', 'active',
       0, '演示种子'
FROM inspection_plan p
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
LEFT JOIN department dept ON dept.id = d.dept_id
WHERE p.plan_no = 'IP-DEMO-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inspection_plan_item WHERE id = 'a1000021-0000-4000-8000-000000000083'::uuid)
LIMIT 1;

UPDATE inspection_execution e
SET plan_no = COALESCE(NULLIF(TRIM(e.plan_no), ''), 'IP-DEMO-004'),
    plan_id = COALESCE(e.plan_id, (SELECT id FROM inspection_plan WHERE plan_no = 'IP-DEMO-004' AND COALESCE(is_deleted, 0) = 0 LIMIT 1))
WHERE e.execution_no = 'IE-DEMO-004' AND COALESCE(e.is_deleted, 0) = 0;

INSERT INTO pm_plan (
    id, plan_no, plan_code, plan_name, device_id, cycle_type, cycle_value, cycle_days,
    next_due_date, last_maintained_at, status, approval_status, approved_by_name, approved_at,
    assigned_user_name, template_name, dept_id, campus_id,
    remark, is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000084'::uuid,
       'PMP-DEMO-004', 'PMP-DEMO-004', '麻醉机半年度PM计划',
       d.id, 'month', 6, 180,
       '2026-05-01'::date, '2025-11-01'::date, 'active', 'approved',
       '演示装备审核人', '2025-08-05 12:00:00+08'::timestamptz,
       '演示PM工程师', '麻醉机PM模板', d.dept_id, d.campus_id,
       'AST-LC-DEMO-02', 0, '演示种子'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM pm_plan WHERE id = 'a1000021-0000-4000-8000-000000000084'::uuid)
  AND NOT EXISTS (SELECT 1 FROM pm_plan WHERE plan_no = 'PMP-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO pm_plan_item (
    id, plan_id, plan_no, device_id, device_code, device_name, dept_id, dept_name,
    last_done_date, next_due_date, assigned_user_name, item_status,
    is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000085'::uuid, p.id, p.plan_no,
       d.id, d.device_code, d.device_name, d.dept_id, dept.dept_name,
       '2025-11-01'::date, '2026-05-01'::date, '演示PM工程师', 'active',
       0, '演示种子'
FROM pm_plan p
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
LEFT JOIN department dept ON dept.id = d.dept_id
WHERE p.plan_no = 'PMP-DEMO-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM pm_plan_item WHERE id = 'a1000021-0000-4000-8000-000000000085'::uuid)
LIMIT 1;

UPDATE pm_execution e
SET plan_no = COALESCE(NULLIF(TRIM(e.plan_no), ''), 'PMP-DEMO-004'),
    plan_id = COALESCE(e.plan_id, (SELECT id FROM pm_plan WHERE plan_no = 'PMP-DEMO-004' AND COALESCE(is_deleted, 0) = 0 LIMIT 1))
WHERE e.execution_no = 'PM-DEMO-004' AND COALESCE(e.is_deleted, 0) = 0;

INSERT INTO metrology_plan (
    id, plan_code, plan_name, device_id, cycle_days, next_due_date, last_calibrated_at,
    status, approval_status, approved_by_name, approved_at,
    remark, is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000086'::uuid,
       'MTP-DEMO-004', '麻醉机年度强检计划', d.id, 365,
       '2026-11-20'::date, '2025-11-20'::date,
       'active', 'approved', '演示装备审核人', '2025-08-05 13:00:00+08'::timestamptz,
       'AST-LC-DEMO-02', 0, '演示种子'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM metrology_plan WHERE id = 'a1000021-0000-4000-8000-000000000086'::uuid)
  AND NOT EXISTS (SELECT 1 FROM metrology_plan WHERE plan_code = 'MTP-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

UPDATE metrology_execution e
SET plan_id = COALESCE(e.plan_id, (SELECT id FROM metrology_plan WHERE plan_code = 'MTP-DEMO-004' AND COALESCE(is_deleted, 0) = 0 LIMIT 1))
WHERE e.execution_no = 'MT-DEMO-004' AND COALESCE(e.is_deleted, 0) = 0;

-- H10) 盘点单（单据）+ 明细
INSERT INTO inventory_check (
    id, check_no, check_name, check_year, check_type, campus_id, dept_id,
    start_date, end_date, status, checker_name, supervisor_name,
    total_count, checked_count, matched_count, remark,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000090'::uuid,
       'IC-DEMO-004', '手术室2025年三季度抽盘', 2025, 'spot',
       d.campus_id, d.dept_id,
       '2025-09-25'::date, '2025-09-26'::date, 'completed',
       '演示盘点员', '演示主管',
       1, 1, 1, 'AST-LC-DEMO-02 盘点单',
       0, '演示种子', 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inventory_check WHERE id = 'a1000021-0000-4000-8000-000000000090'::uuid)
  AND NOT EXISTS (SELECT 1 FROM inventory_check WHERE check_no = 'IC-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO inventory_check_item (
    id, check_id, check_no, device_id, device_code, device_name, serial_number,
    expected_location, actual_location, is_found, is_matched, condition_status,
    check_date, checker_name, remark, is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000091'::uuid, c.id, c.check_no,
       d.id, d.device_code, d.device_name, d.serial_number,
       '3F/OR-ANES', '3F/OR-ANES', true, true, 'normal',
       '2025-09-25'::date, '演示盘点员', '账实相符', 0, '演示种子'
FROM inventory_check c
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
WHERE c.check_no = 'IC-DEMO-004' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inventory_check_item WHERE id = 'a1000021-0000-4000-8000-000000000091'::uuid)
LIMIT 1;

-- H11) 归属/位置历史补段（闭合仓管段 + 手工补录草稿）
INSERT INTO device_ownership_period (
    id, device_id, device_code, device_name, campus_id, campus_name,
    owner_type, warehouse_id, warehouse_name, dept_id, dept_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000100'::uuid,
       d.id, d.device_code, d.device_name, camp.id, camp.campus_name,
       'warehouse', w.id, w.warehouse_name, NULL, NULL,
       '2025-07-20 00:00:00+08'::timestamptz, '2025-08-01 00:00:00+08'::timestamptz,
       'inbound', 'system', 'confirmed',
       '2025-07-20 00:00:00+08'::timestamptz, '演示种子',
       '演示：入库仓管归属（系统）', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus camp ON camp.id = d.campus_id
LEFT JOIN warehouse w ON w.warehouse_code = 'WH01'
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_ownership_period WHERE id = 'a1000021-0000-4000-8000-000000000100'::uuid)
LIMIT 1;

INSERT INTO device_ownership_period (
    id, device_id, device_code, device_name, campus_id, campus_name,
    owner_type, dept_id, dept_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    remark, is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000101'::uuid,
       d.id, d.device_code, d.device_name, camp.id, camp.campus_name,
       'dept', dept.id, dept.dept_name,
       '2025-06-01 00:00:00+08'::timestamptz, '2025-07-01 00:00:00+08'::timestamptz,
       'transfer', 'manual_backfill', 'draft',
       '演示：手工补录归属草稿（待确认）', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus camp ON camp.id = d.campus_id
LEFT JOIN department dept ON dept.dept_code = '06'
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_ownership_period WHERE id = 'a1000021-0000-4000-8000-000000000101'::uuid)
LIMIT 1;

INSERT INTO device_location_period (
    id, device_id, device_code, device_name,
    location_floor, room_number, location_detail, campus_id, campus_name, building_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000102'::uuid,
       d.id, d.device_code, d.device_name,
       '1F', '库-01', '中心库房暂存', camp.id, camp.campus_name, '后勤楼',
       '2025-07-20 00:00:00+08'::timestamptz, '2025-08-01 00:00:00+08'::timestamptz,
       'inbound', 'system', 'confirmed',
       '2025-07-20 00:00:00+08'::timestamptz, '演示种子',
       '演示：入库位置史', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus camp ON camp.id = d.campus_id
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_location_period WHERE id = 'a1000021-0000-4000-8000-000000000102'::uuid)
LIMIT 1;

INSERT INTO device_location_period (
    id, device_id, device_code, device_name,
    location_floor, room_number, location_detail, campus_id, campus_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    remark, is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000103'::uuid,
       d.id, d.device_code, d.device_name,
       '2F', '中转-02', '临时中转', camp.id, camp.campus_name,
       '2025-07-28 00:00:00+08'::timestamptz, '2025-07-31 00:00:00+08'::timestamptz,
       'move', 'manual_backfill', 'draft',
       '演示：手工补录位置草稿', 0, '演示种子'
FROM medical_device d
LEFT JOIN campus camp ON camp.id = d.campus_id
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_location_period WHERE id = 'a1000021-0000-4000-8000-000000000103'::uuid)
LIMIT 1;

-- H12) 责任人历史（临床/资产管理员）
INSERT INTO device_person_period (
    id, device_id, device_code, device_name, person_role, user_id, user_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name, create_channel
)
SELECT v.id, d.id, d.device_code, d.device_name, v.role, u.id, COALESCE(v.uname, u.real_name),
       v.efrom, v.eto, v.reason, v.smode, v.cstat,
       v.cat, v.cname, v.remark, 0, '演示种子', 'web'
FROM medical_device d
CROSS JOIN LATERAL (
  SELECT id, real_name FROM sys_user WHERE COALESCE(is_deleted, 0) = 0 ORDER BY created_at NULLS LAST LIMIT 1
) u
CROSS JOIN (VALUES
  ('a1000021-0000-4000-8000-000000000110'::uuid, 'clinical_owner', '历史临床责任人甲',
   '2025-08-01 00:00:00+08'::timestamptz, '2025-10-01 00:00:00+08'::timestamptz,
   'transfer', 'manual_backfill', 'confirmed', '2025-08-01 00:00:00+08'::timestamptz, '演示种子', '演示：临床责任人史'),
  ('a1000021-0000-4000-8000-000000000111'::uuid, 'clinical_owner', NULL,
   '2025-10-01 00:00:00+08'::timestamptz, NULL,
   'transfer', 'manual_backfill', 'confirmed', '2025-10-01 00:00:00+08'::timestamptz, '演示种子', '演示：当前临床责任人'),
  ('a1000021-0000-4000-8000-000000000112'::uuid, 'asset_manager', '演示资产管理员',
   '2025-08-01 00:00:00+08'::timestamptz, NULL,
   'assign', 'manual_backfill', 'confirmed', '2025-08-01 00:00:00+08'::timestamptz, '演示种子', '演示：资产管理员'),
  ('a1000021-0000-4000-8000-000000000113'::uuid, 'receiver', '演示领用人',
   '2025-08-01 00:00:00+08'::timestamptz, NULL,
   'assign', 'manual_backfill', 'draft', NULL, NULL, '演示：领用人补录草稿')
) AS v(id, role, uname, efrom, eto, reason, smode, cstat, cat, cname, remark)
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_person_period WHERE id = v.id);

-- H13) 处置记录（外部同步样例，非报废）
INSERT INTO external_asset_disposition (
    id, device_id, device_code, device_name, source_system, external_ref,
    disposition_type, disposition_type_label, amount, occurred_at,
    sync_status, remark, dept_id, dept_name,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000120'::uuid,
       d.id, d.device_code, d.device_name, 'kingdee', 'KD-DISP-DEMO-004',
       'revalue', '资产重估', 5000.00, '2025-10-30 00:00:00+08'::timestamptz,
       'synced', '演示：财务重估同步', d.dept_id, dept.dept_name,
       0, '演示种子', 'web'
FROM medical_device d
LEFT JOIN department dept ON dept.id = d.dept_id
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM external_asset_disposition WHERE id = 'a1000021-0000-4000-8000-000000000120'::uuid);

-- H14) 公用标志历史（已关闭段）
INSERT INTO device_shared_period (
    id, device_id, device_code, device_name,
    effective_from, effective_to, shared_fee_mode, shared_fee_time_unit, shared_fee_unit_price,
    source_mode, remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000130'::uuid,
       d.id, d.device_code, d.device_name,
       '2025-09-01 00:00:00+08'::timestamptz, '2025-09-15 00:00:00+08'::timestamptz,
       'time', 'day', 800.00, 'backfill',
       '演示：短期设为公用后取消', 0, '演示种子', 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_shared_period WHERE id = 'a1000021-0000-4000-8000-000000000130'::uuid);

-- H15) 锁主档 + 绑锁历史
INSERT INTO device_lock_pair (
    id, lock_pair_no, host_code, tag_code, lock_name, location_detail,
    device_id, device_code, device_name, lock_status, is_active, hardware_enabled,
    remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000140'::uuid,
       'LOCK-DEMO-004', 'HOST-DEMO-004', 'TAG-DEMO-004', '麻醉机演示锁',
       '手术室麻醉准备间',
       d.id, d.device_code, d.device_name, 'bound', true, false,
       'AST-LC-DEMO-02', 0, '演示种子', 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_lock_pair WHERE id = 'a1000021-0000-4000-8000-000000000140'::uuid)
  AND NOT EXISTS (SELECT 1 FROM device_lock_pair WHERE lock_pair_no = 'LOCK-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO device_lock_bind_period (
    id, lock_pair_id, lock_pair_no, host_code, device_id, device_code, device_name,
    effective_from, effective_to, source_mode, remark,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000141'::uuid,
       lp.id, lp.lock_pair_no, lp.host_code, d.id, d.device_code, d.device_name,
       '2025-08-05 00:00:00+08'::timestamptz, NULL, 'backfill',
       '演示：当前绑锁', 0, '演示种子', 'web'
FROM device_lock_pair lp
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
WHERE lp.lock_pair_no = 'LOCK-DEMO-004' AND COALESCE(lp.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_lock_bind_period WHERE id = 'a1000021-0000-4000-8000-000000000141'::uuid)
LIMIT 1;

-- H16) 借调单 + 费用
INSERT INTO shared_device_loan (
    id, loan_no, device_id, device_code, device_name,
    from_dept_id, from_dept_name, to_dept_id, to_dept_name,
    applicant_name, loan_start, loan_end, loan_time, return_time,
    fee_mode, fee_time_unit, fee_unit_price, status, approval_status,
    reason, remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000150'::uuid,
       'LN-DEMO-004', d.id, d.device_code, d.device_name,
       d.dept_id, fd.dept_name, td.id, td.dept_name,
       '演示申请人', '2025-09-02'::date, '2025-09-05'::date,
       '2025-09-02 09:00:00+08'::timestamptz, '2025-09-05 17:00:00+08'::timestamptz,
       'time', 'day', 800.00, 'returned', 'approved',
       '急诊支援', 'AST-LC-DEMO-02 借调', 0, '演示种子', 'web'
FROM medical_device d
LEFT JOIN department fd ON fd.id = d.dept_id
LEFT JOIN department td ON td.dept_code = '07'
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM shared_device_loan WHERE id = 'a1000021-0000-4000-8000-000000000150'::uuid)
  AND NOT EXISTS (SELECT 1 FROM shared_device_loan WHERE loan_no = 'LN-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

-- H16b) AST-LC-UX-GRAN-01：借调审过/计费起止与归还审核（持续条口径）
UPDATE shared_device_loan
SET created_at = '2025-09-01 09:00:00+08'::timestamptz,
    approved_at = '2025-09-01 16:00:00+08'::timestamptz,
    billing_start_at = '2025-09-01 16:00:00+08'::timestamptz,
    billing_end_at = '2025-09-05 17:30:00+08'::timestamptz,
    loan_time = '2025-09-02 09:00:00+08'::timestamptz,
    return_time = '2025-09-05 17:00:00+08'::timestamptz,
    status = 'returned',
    approval_status = COALESCE(NULLIF(TRIM(approval_status), ''), 'approved'),
    updated_at = CURRENT_TIMESTAMP
WHERE loan_no = 'LN-DEMO-004' AND COALESCE(is_deleted, 0) = 0;

INSERT INTO shared_device_return (
    id, return_no, loan_id, device_id, return_date, condition_desc,
    status, approval_status, approved_at, create_channel, created_at
)
SELECT 'a1000021-0000-4000-8000-000000000152'::uuid,
       'RT-DEMO-004', l.id, l.device_id, '2025-09-05'::date, '完好',
       'approved', 'approved', '2025-09-05 17:30:00+08'::timestamptz,
       'web', '2025-09-05 10:00:00+08'::timestamptz
FROM shared_device_loan l
WHERE l.loan_no = 'LN-DEMO-004' AND COALESCE(l.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM shared_device_return WHERE id = 'a1000021-0000-4000-8000-000000000152'::uuid)
  AND NOT EXISTS (SELECT 1 FROM shared_device_return WHERE return_no = 'RT-DEMO-004');

INSERT INTO shared_device_fee (
    id, fee_no, loan_id, loan_no, device_id, device_code, device_name,
    fee_amount, fee_date, paid_status, remark,
    is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000151'::uuid,
       'FEE-DEMO-004', l.id, l.loan_no, d.id, d.device_code, d.device_name,
       2400.00, '2025-09-05'::date, 'paid', '演示：3天×800',
       0, '演示种子'
FROM shared_device_loan l
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
WHERE l.loan_no = 'LN-DEMO-004' AND COALESCE(l.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM shared_device_fee WHERE id = 'a1000021-0000-4000-8000-000000000151'::uuid)
LIMIT 1;

-- H17) 不良事件
INSERT INTO adverse_event (
    id, event_no, device_id, device_code, device_name,
    reporter_name, report_time, event_type, severity_level, event_description,
    cause_analysis, handle_measures, handler_name, handle_time, status,
    remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000160'::uuid,
       'AE-DEMO-004', d.id, d.device_code, d.device_name,
       '演示上报人', '2025-09-18 16:20:00+08'::timestamptz,
       'malfunction', 'mild', '演示：潮气量显示偶发抖动',
       '传感器接触不良', '紧固接头并更换传感器', '演示处理人',
       '2025-09-18 18:00:00+08'::timestamptz, 'closed',
       'AST-LC-DEMO-02', 0, '演示种子', 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM adverse_event WHERE id = 'a1000021-0000-4000-8000-000000000160'::uuid)
  AND NOT EXISTS (SELECT 1 FROM adverse_event WHERE event_no = 'AE-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

-- H18) 电流标签 / 绑定 / 读数 / 监测汇总
INSERT INTO power_tag (
    id, tag_code, tag_name, device_id, device_code, device_name,
    rated_power, install_date, is_active, remark,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000170'::uuid,
       'PWR-DEMO-004', '麻醉机电流标签', d.id, d.device_code, d.device_name,
       800.00, '2025-08-03'::date, true, 'AST-LC-DEMO-02',
       0, '演示种子', 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM power_tag WHERE id = 'a1000021-0000-4000-8000-000000000170'::uuid)
  AND NOT EXISTS (SELECT 1 FROM power_tag WHERE tag_code = 'PWR-DEMO-004' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO power_tag_bind_log (
    id, tag_id, device_id, device_code, device_name,
    bound_at, unbound_at, remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000021-0000-4000-8000-000000000171'::uuid,
       t.id, d.id, d.device_code, d.device_name,
       '2025-08-03 10:00:00+08'::timestamptz, NULL,
       '演示：当前绑定', 0, '演示种子', 'web'
FROM power_tag t
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
WHERE t.tag_code = 'PWR-DEMO-004' AND COALESCE(t.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM power_tag_bind_log WHERE id = 'a1000021-0000-4000-8000-000000000171'::uuid)
LIMIT 1;

INSERT INTO power_current_reading (
    id, tag_id, tag_code, device_id, device_code, current_ma, read_at,
    is_deleted, created_by_name
)
SELECT v.id, t.id, t.tag_code, d.id, d.device_code, v.ma, v.at, 0, '演示种子'
FROM power_tag t
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
CROSS JOIN (VALUES
  ('a1000021-0000-4000-8000-000000000172'::uuid, 120.50, '2025-12-04 08:00:00+08'::timestamptz),
  ('a1000021-0000-4000-8000-000000000173'::uuid, 680.20, '2025-12-04 10:00:00+08'::timestamptz),
  ('a1000021-0000-4000-8000-000000000174'::uuid, 135.00, '2025-12-04 18:00:00+08'::timestamptz)
) AS v(id, ma, at)
WHERE t.tag_code = 'PWR-DEMO-004' AND COALESCE(t.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM power_current_reading WHERE id = v.id);

INSERT INTO power_monitor_record (
    id, device_id, tag_id, device_code, device_name, record_date,
    run_hours, idle_hours, offline_hours, avg_current, peak_current, energy_kwh,
    is_deleted, created_by_name
)
SELECT 'a1000021-0000-4000-8000-000000000175'::uuid,
       d.id, t.id, d.device_code, d.device_name, '2025-12-04'::date,
       6.5, 10.0, 7.5, 210.00, 690.00, 3.20,
       0, '演示种子'
FROM medical_device d
JOIN power_tag t ON t.tag_code = 'PWR-DEMO-004' AND COALESCE(t.is_deleted, 0) = 0
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM power_monitor_record WHERE id = 'a1000021-0000-4000-8000-000000000175'::uuid)
LIMIT 1;


-- =====================================================================
-- AST-LC-DEMO-03：DEMO-HIST-004 生命线补强（合同/验收明细、出库、流标招标行）
-- =====================================================================

-- I1) 流标 / 未通过招标审核行（生命线 bidding 节点可见折返）
INSERT INTO purchase_plan_item (
    id, plan_id, device_name, quantity, estimated_price, total_price,
    specification, brand_intent, priority, bidding_no,
    bidding_review_result, bidding_review_comment, bidding_reviewed_at, bidding_reviewed_by_name,
    is_deleted, created_by_name
)
SELECT v.id, p.id, '麻醉机', 1, 680000.00, 680000.00,
       'DA-400', 'DemoAnes', 1, v.bno,
       v.res, v.cmt, v.at, '演示装备审核人',
       0, '演示种子'
FROM purchase_plan p
CROSS JOIN (VALUES
  ('a1000022-0000-4000-8000-000000000001'::uuid, 'BD-DEMO-004-F1', 'failed_bid',
   '第一次招标流标（有效投标不足）', '2025-04-20 18:00:00+08'::timestamptz),
  ('a1000022-0000-4000-8000-000000000002'::uuid, 'BD-DEMO-004-F2', 'rejected',
   '再招未通过（技术偏离）', '2025-04-28 17:00:00+08'::timestamptz),
  ('a1000022-0000-4000-8000-000000000003'::uuid, 'BD-DEMO-004-F3', 'failed_bid',
   '新组包首次招标仍流标', '2025-05-12 18:00:00+08'::timestamptz)
) AS v(id, bno, res, cmt, at)
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_plan_item WHERE id = v.id);

-- I2) 合同设备明细
INSERT INTO purchase_contract_item (
    id, contract_id, device_name, specification, brand, quantity, unit_price, amount,
    occupied_qty, sort_order, is_deleted, created_by_name
)
SELECT 'a1000022-0000-4000-8000-000000000010'::uuid, ct.id,
       '麻醉机', 'DA-400', 'DemoAnes', 1, 680000.00, 680000.00,
       1, 1, 0, '演示种子'
FROM purchase_contract ct
WHERE ct.contract_code = 'CT-DEMO-004' AND COALESCE(ct.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_contract_item WHERE id = 'a1000022-0000-4000-8000-000000000010'::uuid)
LIMIT 1;

-- I3) 验收设备明细（合格）
INSERT INTO purchase_acceptance_device (
    id, acceptance_id, acceptance_no, device_name, specification, brand,
    quantity, unit_price, amount, contract_item_id, contract_id, contract_code,
    line_accept_result, sort_order, is_deleted, created_by_name
)
SELECT 'a1000022-0000-4000-8000-000000000020'::uuid, ac.id, ac.acceptance_no,
       '麻醉机', 'DA-400', 'DemoAnes',
       1, 680000.00, 680000.00,
       (SELECT id FROM purchase_contract_item WHERE id = 'a1000022-0000-4000-8000-000000000010'::uuid),
       ct.id, ct.contract_code,
       'passed', 1, 0, '演示种子'
FROM purchase_acceptance ac
JOIN purchase_contract ct ON ct.id = ac.contract_id AND COALESCE(ct.is_deleted, 0) = 0
WHERE ac.acceptance_no = 'AC-DEMO-004' AND COALESCE(ac.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_acceptance_device WHERE id = 'a1000022-0000-4000-8000-000000000020'::uuid)
LIMIT 1;

UPDATE purchase_acceptance a
SET acceptance_result = COALESCE(NULLIF(TRIM(a.acceptance_result), ''), 'passed')
WHERE a.acceptance_no = 'AC-DEMO-004' AND COALESCE(a.is_deleted, 0) = 0;

-- I4) 入库后出库（生命线 issue 节点）
INSERT INTO device_outbound (
    id, outbound_no, outbound_type, dept_id, warehouse_id, outbound_date,
    purpose, status, approval_status, receiver_name, operator_name,
    created_at, created_by_name
)
SELECT 'a1000022-0000-4000-8000-000000000030'::uuid,
       'OB-DEMO-004', 'requisition',
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1),
       (SELECT id FROM warehouse WHERE warehouse_code = 'WH01' LIMIT 1),
       '2025-08-01'::date,
       '手术室麻醉机领用入科', 'completed', 'approved',
       '演示领用人', '演示种子',
       '2025-08-01 09:00:00+08'::timestamptz, '演示种子'
WHERE NOT EXISTS (SELECT 1 FROM device_outbound WHERE id = 'a1000022-0000-4000-8000-000000000030'::uuid)
  AND NOT EXISTS (SELECT 1 FROM device_outbound WHERE outbound_no = 'OB-DEMO-004');

INSERT INTO device_outbound_item (
    id, outbound_id, device_id, device_code, device_name, quantity, created_at
)
SELECT 'a1000022-0000-4000-8000-000000000031'::uuid, o.id,
       d.id, d.device_code, d.device_name, 1, '2025-08-01 09:00:00+08'::timestamptz
FROM device_outbound o
CROSS JOIN medical_device d
WHERE o.outbound_no = 'OB-DEMO-004'
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_outbound_item WHERE id = 'a1000022-0000-4000-8000-000000000031'::uuid)
LIMIT 1;


-- =====================================================================
-- AST-LC-DEMO-04：DEMO-HIST-004 Sheet 充实 + 麻醉机实况贴合（幂等；a1000023-*）
-- =====================================================================

-- J0) 台账主数据：启用后运行/质保/计量周期贴近麻醉机
UPDATE medical_device d
SET device_name = '多功能麻醉工作站（手术室）',
    brand = '安斯医疗',
    model = 'AWS-400',
    specification = '呼吸机+双蒸发罐位+AGSS；电子流量计；Ⅲ类·生命支持',
    common_name = '麻醉工作站',
    registration_no = COALESCE(NULLIF(TRIM(d.registration_no), ''), '国械注进20253010400'),
    warranty_start_date = COALESCE(d.warranty_start_date, '2025-08-01'::date),
    warranty_expiry_date = COALESCE(d.warranty_expiry_date, '2027-08-01'::date),
    warranty_service_end_date = COALESCE(d.warranty_service_end_date, '2027-08-01'::date),
    warranty_period_years = COALESCE(d.warranty_period_years, 2),
    warranty_type = COALESCE(NULLIF(TRIM(d.warranty_type), ''), '整机保修'),
    maintenance_company = COALESCE(NULLIF(TRIM(d.maintenance_company), ''), '演示维保公司'),
    maintenance_phone = COALESCE(NULLIF(TRIM(d.maintenance_phone), ''), '13800000004'),
    maintenance_engineer = COALESCE(NULLIF(TRIM(d.maintenance_engineer), ''), '演示维保工程师'),
    after_sales_engineer = COALESCE(NULLIF(TRIM(d.after_sales_engineer), ''), '演示售后工程师'),
    after_sales_engineer_phone = COALESCE(NULLIF(TRIM(d.after_sales_engineer_phone), ''), '13900000004'),
    supplier_contact = COALESCE(NULLIF(TRIM(d.supplier_contact), ''), '演示供应商联系人'),
    supplier_phone = COALESCE(NULLIF(TRIM(d.supplier_phone), ''), '13700000004'),
    calibration_period_days = COALESCE(d.calibration_period_days, 365),
    last_calibration_date = COALESCE(d.last_calibration_date, '2025-11-20'::date),
    next_calibration_date = COALESCE(d.next_calibration_date, '2026-11-20'::date),
    service_life_years = COALESCE(d.service_life_years, 8),
    service_expiry_date = COALESCE(d.service_expiry_date, '2033-08-01'::date),
    service_expiry_basis = COALESCE(NULLIF(TRIM(d.service_expiry_basis), ''), 'enable'),
    boot_current_min_ma = COALESCE(d.boot_current_min_ma, 90.00),
    boot_current_max_ma = COALESCE(d.boot_current_max_ma, 750.00),
    rated_workload = COALESCE(NULLIF(TRIM(d.rated_workload), ''), '日均台次 6～10 例全麻'),
    risk_assessment = COALESCE(NULLIF(TRIM(d.risk_assessment), ''), '生命支持类·高风险'),
    has_network_function = COALESCE(d.has_network_function, true),
    -- PUR-HIST-ALIGN-01：强制贴合历程 Doc（勿 COALESCE 残留错日）
    first_acceptance_date = '2025-07-08'::date,
    second_acceptance_date = '2025-07-15'::date,
    contract_price = COALESCE(d.contract_price, 680000.00),
    contract_sign_date = '2025-05-28'::date,
    bid_win_date = '2025-05-18'::date,
    purchase_date = '2025-06-01'::date,
    estimated_useful_life_months = COALESCE(d.estimated_useful_life_months, 96),
    depreciation_start_date = COALESCE(d.depreciation_start_date, '2025-08-01'::date),
    use_dept_head = COALESCE(NULLIF(TRIM(d.use_dept_head), ''), '演示麻醉科主任'),
    manage_dept_head = COALESCE(NULLIF(TRIM(d.manage_dept_head), ''), '演示装备科长'),
    updated_at = CURRENT_TIMESTAMP
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0;

-- J1) AST-LC-UX-HOSP-SEED-01：WO-DEMO-004 七阶段跨日强制对齐（可分辨泳道）
-- 报修 09-01 → 派单 09-02 → 待接 09-03 → 待处理 09-04 → 维修中 09-05～08 → 待验收 09-09 → 验收 09-10
UPDATE repair_workorder
SET fault_description = '蒸发器 Sevo 浓度显示偶发跳变（设定 2.0% 时实测抖动至 1.6%～2.4%），术中血氧稳定、潮气量正常',
    solution_description = '拆检蒸发器座、清洁触点并重新校准浓度传感器；开机自检与低流量泄漏测试通过后交还手术室',
    report_time = '2025-09-01 08:30:00+08'::timestamptz,
    response_time = '2025-09-02 09:00:00+08'::timestamptz,
    dispatch_started_at = '2025-09-02 09:00:00+08'::timestamptz,
    arrival_time = '2025-09-03 10:00:00+08'::timestamptz,
    accepted_at = '2025-09-04 09:30:00+08'::timestamptz,
    repair_start_time = '2025-09-05 09:00:00+08'::timestamptz,
    repair_end_time = '2025-09-09 16:00:00+08'::timestamptz,
    verify_time = '2025-09-10 11:30:00+08'::timestamptz,
    downtime_hours = 9.5,
    repair_duration_hours = 4.0,
    verify_result = 'passed',
    verify_comment = '科室确认浓度稳定，可继续排台',
    status = 'verified',
    repair_sub_status = 'internal',
    created_at = '2025-09-01 08:30:00+08'::timestamptz,
    updated_at = CURRENT_TIMESTAMP
WHERE wo_no = 'WO-DEMO-004' AND COALESCE(is_deleted, 0) = 0;

-- J1a) 进程表：首次进入各主状态（HOSP-LANE 投影优先读此）
DELETE FROM repair_workorder_process p
USING repair_workorder w
WHERE p.workorder_id = w.id AND w.wo_no = 'WO-DEMO-004'
  AND p.id IN (
    'a1000020-0000-4000-8000-0000000000a1'::uuid,
    'a1000020-0000-4000-8000-0000000000a2'::uuid,
    'a1000020-0000-4000-8000-0000000000a3'::uuid,
    'a1000020-0000-4000-8000-0000000000a4'::uuid,
    'a1000020-0000-4000-8000-0000000000a5'::uuid,
    'a1000020-0000-4000-8000-0000000000a6'::uuid,
    'a1000020-0000-4000-8000-0000000000a7'::uuid
  );

INSERT INTO repair_workorder_process (
    id, workorder_id, action_type, from_status, to_status,
    device_id, device_code, device_name, wo_no,
    remark, is_deleted, created_by_name, created_at
)
SELECT v.id, w.id, v.action_type, v.from_status, v.to_status,
       w.device_id, w.device_code, w.device_name, w.wo_no,
       v.remark, 0, '演示种子', v.at
FROM repair_workorder w
CROSS JOIN (VALUES
    ('a1000020-0000-4000-8000-0000000000a1'::uuid, 'report', NULL, 'reported',
     '2025-09-01 08:30:00+08'::timestamptz, '报修'),
    ('a1000020-0000-4000-8000-0000000000a2'::uuid, 'dispatch', 'reported', 'dispatching',
     '2025-09-02 09:00:00+08'::timestamptz, '开始派单'),
    ('a1000020-0000-4000-8000-0000000000a3'::uuid, 'dispatch', 'dispatching', 'pending_accept',
     '2025-09-03 10:00:00+08'::timestamptz, '待工程师接单'),
    ('a1000020-0000-4000-8000-0000000000a4'::uuid, 'accept', 'pending_accept', 'accepted',
     '2025-09-04 09:30:00+08'::timestamptz, '已接单待处理'),
    ('a1000020-0000-4000-8000-0000000000a5'::uuid, 'start_repair', 'accepted', 'repairing',
     '2025-09-05 09:00:00+08'::timestamptz, '开始维修'),
    ('a1000020-0000-4000-8000-0000000000a6'::uuid, 'complete', 'repairing', 'pending_verify',
     '2025-09-09 16:00:00+08'::timestamptz, '维修完成待验收'),
    ('a1000020-0000-4000-8000-0000000000a7'::uuid, 'verify_pass', 'pending_verify', 'verified',
     '2025-09-10 11:30:00+08'::timestamptz, '验收通过')
) AS v(id, action_type, from_status, to_status, at, remark)
WHERE w.wo_no = 'WO-DEMO-004' AND COALESCE(w.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM repair_workorder_process x WHERE x.id = v.id);

-- J1b) 进程段：维修中日内院内→等配件（跨日可辨）
DELETE FROM repair_workorder_segment
WHERE id IN (
  'a1000020-0000-4000-8000-000000000082'::uuid,
  'a1000020-0000-4000-8000-000000000083'::uuid
);

INSERT INTO repair_workorder_segment (
    id, workorder_id, process_type_id, started_at, ended_at, remark, auto_created,
    device_id, device_code, device_name, is_deleted, created_at
)
SELECT 'a1000020-0000-4000-8000-000000000082'::uuid, w.id, t.id,
       '2025-09-05 09:00:00+08'::timestamptz, '2025-09-06 17:00:00+08'::timestamptz,
       '院内诊断', true, w.device_id, w.device_code, w.device_name, 0,
       '2025-09-05 09:00:00+08'::timestamptz
FROM repair_workorder w
JOIN repair_process_type t ON t.type_code = 'internal'
WHERE w.wo_no = 'WO-DEMO-004' AND COALESCE(w.is_deleted, 0) = 0;

INSERT INTO repair_workorder_segment (
    id, workorder_id, process_type_id, started_at, ended_at, remark, auto_created,
    device_id, device_code, device_name, is_deleted, created_at
)
SELECT 'a1000020-0000-4000-8000-000000000083'::uuid, w.id, t.id,
       '2025-09-06 17:00:00+08'::timestamptz, '2025-09-08 12:00:00+08'::timestamptz,
       '等待密封圈到货', true, w.device_id, w.device_code, w.device_name, 0,
       '2025-09-06 17:00:00+08'::timestamptz
FROM repair_workorder w
JOIN repair_process_type t ON t.type_code = 'waiting_parts'
WHERE w.wo_no = 'WO-DEMO-004' AND COALESCE(w.is_deleted, 0) = 0;

UPDATE maintenance_execution_item
SET issues_found = COALESCE(NULLIF(TRIM(issues_found), ''), '更换钠石灰罐；清洁风箱膜与呼吸阀；检查气源接头无泄漏'),
    remark = COALESCE(NULLIF(TRIM(remark), ''), '季度保养：气密/氧浓度/潮气量三项合格')
WHERE id = 'a1000020-0000-4000-8000-000000000091'::uuid AND COALESCE(is_deleted, 0) = 0;

UPDATE inspection_execution_item
SET issues_found = COALESCE(NULLIF(TRIM(issues_found), ''), '回路接头轻微松动已紧固；余均正常'),
    remark = COALESCE(NULLIF(TRIM(remark), ''), '月度巡检：自检、报警灯、废气吸引通路')
WHERE id = 'a1000020-0000-4000-8000-000000000093'::uuid AND COALESCE(is_deleted, 0) = 0;

UPDATE pm_execution_item
SET issues_found = COALESCE(NULLIF(TRIM(issues_found), ''), '更换进气滤芯；校验流量传感器；备份主机参数'),
    remark = COALESCE(NULLIF(TRIM(remark), ''), '半年度 PM：含电子流量计零点与蒸发器位密封检查')
WHERE id = 'a1000020-0000-4000-8000-000000000095'::uuid AND COALESCE(is_deleted, 0) = 0;

UPDATE metrology_execution
SET remark = '麻醉机强检：潮气量、压力、氧浓度示值误差均在允差内'
WHERE execution_no = 'MT-DEMO-004' AND COALESCE(is_deleted, 0) = 0;

UPDATE adverse_event
SET event_description = '全麻诱导后潮气量波形偶发毛刺，约 30 秒后自行恢复；患者生命体征平稳',
    cause_analysis = '流量传感器接触氧化导致瞬时信号抖动',
    handle_measures = '紧固传感器接头并更换氧浓度/流量传感组件；术后连续观察 3 台无复发'
WHERE event_no = 'AE-DEMO-004' AND COALESCE(is_deleted, 0) = 0;

-- J2) 第二笔维修（风箱膜破损·含换件）
INSERT INTO repair_workorder (
    id, wo_no, device_id, device_code, device_name,
    report_time, fault_description, urgency_level, status,
    repair_type, solution_description, labor_cost, parts_cost, total_cost,
    repair_start_time, repair_end_time, arrival_time, response_time,
    downtime_hours, repair_duration_hours, verify_result, verify_comment,
    is_deleted, created_by_name, created_at, create_channel
)
SELECT 'a1000023-0000-4000-8000-000000000010'::uuid,
       'WO-DEMO-004B', d.id, d.device_code, d.device_name,
       '2025-11-08 07:40:00+08'::timestamptz,
       '机控通气时潮气量偏低且风箱行程异常，怀疑风箱膜破损', 'urgent', 'completed',
       'in_house', '更换成人风箱膜并做泄漏测试；机控/手控切换正常后交还',
       350.00, 680.00, 1030.00,
       '2025-11-08 08:10:00+08'::timestamptz, '2025-11-08 10:00:00+08'::timestamptz,
       '2025-11-08 08:00:00+08'::timestamptz, '2025-11-08 07:50:00+08'::timestamptz,
       2.3, 1.8, 'passed', '术间确认可排首台',
       0, '演示种子', '2025-11-08 07:40:00+08'::timestamptz, 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM repair_workorder WHERE id = 'a1000023-0000-4000-8000-000000000010'::uuid)
  AND NOT EXISTS (SELECT 1 FROM repair_workorder WHERE wo_no = 'WO-DEMO-004B' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO device_part_replacement (
    id, device_id, device_code, device_name,
    part_code, part_name, part_specification, quantity, unit_price, total_price,
    replaced_at, source_mode, confirm_status, confirmed_at, confirmed_by_name,
    part_channel, cost_bearer, vendor_company_name,
    remark, is_deleted, created_by_name, create_channel
)
SELECT 'a1000023-0000-4000-8000-000000000011'::uuid,
       d.id, d.device_code, d.device_name,
       'SP-BELLOWS-004', '成人风箱膜', 'DA-400 配套',
       1, 680.00, 680.00,
       '2025-11-08 09:20:00+08'::timestamptz,
       'biz_doc', 'confirmed', '2025-11-08 10:10:00+08'::timestamptz, '演示种子',
       'repair', 'hospital', NULL,
       '随 WO-DEMO-004B 更换', 0, '演示种子', 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_part_replacement WHERE id = 'a1000023-0000-4000-8000-000000000011'::uuid);

-- J3) 追加保养 / 巡检执行（贴近麻醉机检查项）
INSERT INTO maintenance_execution (
    id, execution_no, plan_id, plan_no, source_type, status, executor_name,
    execute_start_time, execute_end_time, planned_date,
    is_deleted, created_by_name, create_channel, created_at, remark
)
SELECT 'a1000023-0000-4000-8000-000000000020'::uuid,
       'ME-DEMO-004B', p.id, p.plan_no, 'from_plan', 'completed', '演示工程师',
       '2026-01-08 09:00:00+08'::timestamptz, '2026-01-08 11:30:00+08'::timestamptz, '2026-01-08'::date,
       0, '演示种子', 'web', '2026-01-08 09:00:00+08'::timestamptz,
       '季度保养：含蒸发器位密封与气源压力核对'
FROM maintenance_plan p
WHERE p.plan_no = 'MP-DEMO-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM maintenance_execution WHERE id = 'a1000023-0000-4000-8000-000000000020'::uuid)
  AND NOT EXISTS (SELECT 1 FROM maintenance_execution WHERE execution_no = 'ME-DEMO-004B' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO maintenance_execution_item (
    id, execution_id, execution_no, device_id, device_code, device_name,
    status, overall_result, executor_name, start_time, end_time,
    issues_found, remark, is_deleted
)
SELECT 'a1000023-0000-4000-8000-000000000021'::uuid, e.id, e.execution_no,
       d.id, d.device_code, d.device_name,
       'completed', 'passed', '演示工程师',
       e.execute_start_time, e.execute_end_time,
       '钠石灰颜色临近更换阈值已更换；呼吸阀动作灵活',
       'AST-LC-DEMO-04 季度保养', 0
FROM maintenance_execution e
CROSS JOIN medical_device d
WHERE e.execution_no = 'ME-DEMO-004B' AND COALESCE(e.is_deleted, 0) = 0
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM maintenance_execution_item WHERE id = 'a1000023-0000-4000-8000-000000000021'::uuid)
LIMIT 1;

UPDATE maintenance_plan
SET last_maintained_at = GREATEST(COALESCE(last_maintained_at, '2025-10-08'::date), '2026-01-08'::date),
    next_due_date = '2026-04-08'::date
WHERE plan_no = 'MP-DEMO-004' AND COALESCE(is_deleted, 0) = 0;

UPDATE maintenance_plan_item
SET last_done_date = GREATEST(COALESCE(last_done_date, '2025-10-08'::date), '2026-01-08'::date),
    next_due_date = '2026-04-08'::date
WHERE id = 'a1000021-0000-4000-8000-000000000081'::uuid AND COALESCE(is_deleted, 0) = 0;

INSERT INTO inspection_execution (
    id, execution_no, plan_id, plan_no, source_type, status, executor_name,
    execute_start_time, execute_end_time, planned_date,
    is_deleted, created_by_name, create_channel, created_at, remark
)
SELECT 'a1000023-0000-4000-8000-000000000030'::uuid,
       'IE-DEMO-004B', p.id, p.plan_no, 'from_plan', 'completed', '演示巡检员',
       '2025-11-15 13:30:00+08'::timestamptz, '2025-11-15 14:20:00+08'::timestamptz, '2025-11-15'::date,
       0, '演示种子', 'app', '2025-11-15 13:30:00+08'::timestamptz,
       '月度巡检：低流量泄漏 / 氧失败报警 / 废气吸引'
FROM inspection_plan p
WHERE p.plan_no = 'IP-DEMO-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inspection_execution WHERE id = 'a1000023-0000-4000-8000-000000000030'::uuid)
  AND NOT EXISTS (SELECT 1 FROM inspection_execution WHERE execution_no = 'IE-DEMO-004B' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO inspection_execution_item (
    id, execution_id, execution_no, device_id, device_code, device_name,
    status, overall_result, executor_name, start_time, end_time,
    issues_found, remark, is_deleted, execution_channel
)
SELECT 'a1000023-0000-4000-8000-000000000031'::uuid, e.id, e.execution_no,
       d.id, d.device_code, d.device_name,
       'completed', 'passed', '演示巡检员',
       e.execute_start_time, e.execute_end_time,
       '废气吸引软管接头重新卡紧',
       'AST-LC-DEMO-04 月度巡检', 0, 'app'
FROM inspection_execution e
CROSS JOIN medical_device d
WHERE e.execution_no = 'IE-DEMO-004B' AND COALESCE(e.is_deleted, 0) = 0
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inspection_execution_item WHERE id = 'a1000023-0000-4000-8000-000000000031'::uuid)
LIMIT 1;

UPDATE inspection_plan
SET last_inspected_at = GREATEST(COALESCE(last_inspected_at, '2025-10-15'::date), '2025-11-15'::date),
    next_due_date = '2025-12-15'::date
WHERE plan_no = 'IP-DEMO-004' AND COALESCE(is_deleted, 0) = 0;

UPDATE inspection_plan_item
SET last_done_date = GREATEST(COALESCE(last_done_date, '2025-10-15'::date), '2025-11-15'::date),
    next_due_date = '2025-12-15'::date
WHERE id = 'a1000021-0000-4000-8000-000000000083'::uuid AND COALESCE(is_deleted, 0) = 0;

INSERT INTO inspection_execution (
    id, execution_no, plan_id, plan_no, source_type, status, executor_name,
    execute_start_time, execute_end_time, planned_date,
    is_deleted, created_by_name, create_channel, created_at, remark
)
SELECT 'a1000023-0000-4000-8000-000000000032'::uuid,
       'IE-DEMO-004C', p.id, p.plan_no, 'from_plan', 'completed', '演示巡检员',
       '2025-12-15 08:20:00+08'::timestamptz, '2025-12-15 09:00:00+08'::timestamptz, '2025-12-15'::date,
       0, '演示种子', 'web', '2025-12-15 08:20:00+08'::timestamptz,
       '月度巡检：术前快速自检清单'
FROM inspection_plan p
WHERE p.plan_no = 'IP-DEMO-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inspection_execution WHERE id = 'a1000023-0000-4000-8000-000000000032'::uuid)
  AND NOT EXISTS (SELECT 1 FROM inspection_execution WHERE execution_no = 'IE-DEMO-004C' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO inspection_execution_item (
    id, execution_id, execution_no, device_id, device_code, device_name,
    status, overall_result, executor_name, start_time, end_time,
    issues_found, remark, is_deleted
)
SELECT 'a1000023-0000-4000-8000-000000000033'::uuid, e.id, e.execution_no,
       d.id, d.device_code, d.device_name,
       'completed', 'passed', '演示巡检员',
       e.execute_start_time, e.execute_end_time,
       '无异常',
       'AST-LC-DEMO-04 12 月巡检', 0
FROM inspection_execution e
CROSS JOIN medical_device d
WHERE e.execution_no = 'IE-DEMO-004C' AND COALESCE(e.is_deleted, 0) = 0
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inspection_execution_item WHERE id = 'a1000023-0000-4000-8000-000000000033'::uuid)
LIMIT 1;

UPDATE inspection_plan
SET last_inspected_at = GREATEST(COALESCE(last_inspected_at, '2025-11-15'::date), '2025-12-15'::date),
    next_due_date = '2026-01-15'::date
WHERE plan_no = 'IP-DEMO-004' AND COALESCE(is_deleted, 0) = 0;

UPDATE inspection_plan_item
SET last_done_date = GREATEST(COALESCE(last_done_date, '2025-11-15'::date), '2025-12-15'::date),
    next_due_date = '2026-01-15'::date
WHERE id = 'a1000021-0000-4000-8000-000000000083'::uuid AND COALESCE(is_deleted, 0) = 0;

-- J4) 证照 / 培训 / 附属 / 配件加量
INSERT INTO device_license (
    id, device_id, device_code, device_name, license_type, license_no,
    issue_date, expiry_date, issuer_name, remark, is_deleted, created_by_name, create_channel
)
SELECT v.id, d.id, d.device_code, d.device_name, v.ltype, v.lno,
       v.iss, v.exp, v.issuer, v.remark, 0, '演示种子', 'web'
FROM medical_device d
CROSS JOIN (VALUES
  ('a1000023-0000-4000-8000-000000000040'::uuid, 'installation', 'AZ-DEMO-004',
   '2025-07-22'::date, '2030-07-22'::date, '厂商工程师', '安装验收合格证'),
  ('a1000023-0000-4000-8000-000000000041'::uuid, 'radiation', 'FS-DEMO-004-N/A',
   '2025-08-01'::date, NULL, '本院放射防护办', '麻醉机无放射源·登记不适用说明'),
  ('a1000023-0000-4000-8000-000000000042'::uuid, 'other', 'YH-DEMO-004',
   '2025-08-05'::date, '2026-08-05'::date, '演示维保公司', '年度使用维护合格证明')
) AS v(id, ltype, lno, iss, exp, issuer, remark)
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_license WHERE id = v.id);

INSERT INTO device_training_auth (
    id, device_id, device_code, device_name, user_name,
    cert_name, cert_no, trained_at, expiry_date, auth_scope, trainer_name,
    remark, is_deleted, created_by_name, create_channel
)
SELECT v.id, d.id, d.device_code, d.device_name, v.uname,
       v.cname, v.cno, v.tat, v.exp, v.scope, '演示培训师',
       v.remark, 0, '演示种子', 'web'
FROM medical_device d
CROSS JOIN (VALUES
  ('a1000023-0000-4000-8000-000000000050'::uuid, '演示巡回护士', '麻醉机日常开机检查授权', 'PX-DEMO-004C',
   '2025-08-15'::date, '2027-08-15'::date, 'operate', '护理侧开机/自检授权'),
  ('a1000023-0000-4000-8000-000000000051'::uuid, '演示住院总', '低流量麻醉操作授权', 'PX-DEMO-004D',
   '2025-09-01'::date, '2027-09-01'::date, 'operate', '低流量与废气吸引操作')
) AS v(id, uname, cname, cno, tat, exp, scope, remark)
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_training_auth WHERE id = v.id);

INSERT INTO device_accessory (
    id, device_id, device_code, device_name, accessory_name, accessory_code,
    specification, serial_number, quantity, unit_price, purchase_date, status,
    remark, is_deleted, created_by_name, create_channel
)
SELECT v.id, d.id, d.device_code, d.device_name, v.aname, v.acode,
       v.spec, v.sn, v.qty, v.price, v.pdt, 'in_use',
       v.remark, 0, '演示种子', 'web'
FROM medical_device d
CROSS JOIN (VALUES
  ('a1000023-0000-4000-8000-000000000060'::uuid, 'CO2 吸收罐', 'ACC-DEMO-004-3', '大罐', 'SN-ACC-004-3', 2, 420.00, '2025-07-25'::date, '钠石灰罐体'),
  ('a1000023-0000-4000-8000-000000000061'::uuid, '废气吸引接头', 'ACC-DEMO-004-4', '22mm', NULL, 1, 95.00, '2025-07-25'::date, 'AGSS 接头'),
  ('a1000023-0000-4000-8000-000000000062'::uuid, '氧浓度传感器组件', 'ACC-DEMO-004-5', '原厂', 'SN-ACC-004-5', 1, 3200.00, '2025-09-12'::date, '随维修更换后在机')
) AS v(id, aname, acode, spec, sn, qty, price, pdt, remark)
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_accessory WHERE id = v.id);

INSERT INTO device_part_replacement (
    id, device_id, device_code, device_name,
    part_code, part_name, part_specification, quantity, unit_price, total_price,
    replaced_at, source_mode, confirm_status, confirmed_at, confirmed_by_name,
    part_channel, cost_bearer, vendor_company_name,
    remark, is_deleted, created_by_name, create_channel
)
SELECT v.id, d.id, d.device_code, d.device_name,
       v.pcode, v.pname, v.spec, v.qty, v.price, v.total,
       v.at, 'manual_backfill', 'confirmed', v.at, '演示种子',
       'manual', 'hospital', '演示维保公司',
       v.remark, 0, '演示种子', 'web'
FROM medical_device d
CROSS JOIN (VALUES
  ('a1000023-0000-4000-8000-000000000070'::uuid, 'SP-SODA-004', '钠石灰', '罐装 1kg',
   4, 85.00, 340.00, '2025-12-01 16:00:00+08'::timestamptz, '季度更换钠石灰'),
  ('a1000023-0000-4000-8000-000000000071'::uuid, 'SP-FILTER-004B', '细菌过滤器', '成人',
   10, 28.00, 280.00, '2025-12-10 09:00:00+08'::timestamptz, '手术室耗材例行更换')
) AS v(id, pcode, pname, spec, qty, price, total, at, remark)
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_part_replacement WHERE id = v.id);

-- J5) 电流监测再充实（待机/通气/关机）
INSERT INTO power_current_reading (
    id, tag_id, tag_code, device_id, device_code, current_ma, read_at,
    is_deleted, created_by_name
)
SELECT v.id, t.id, t.tag_code, d.id, d.device_code, v.ma, v.at, 0, '演示种子'
FROM power_tag t
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
CROSS JOIN (VALUES
  ('a1000023-0000-4000-8000-000000000080'::uuid, 105.00, '2025-12-05 07:30:00+08'::timestamptz),
  ('a1000023-0000-4000-8000-000000000081'::uuid, 520.00, '2025-12-05 09:15:00+08'::timestamptz),
  ('a1000023-0000-4000-8000-000000000082'::uuid, 610.00, '2025-12-05 11:00:00+08'::timestamptz),
  ('a1000023-0000-4000-8000-000000000083'::uuid, 118.00, '2025-12-05 18:30:00+08'::timestamptz)
) AS v(id, ma, at)
WHERE t.tag_code = 'PWR-DEMO-004' AND COALESCE(t.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM power_current_reading WHERE id = v.id);

INSERT INTO power_monitor_record (
    id, device_id, tag_id, device_code, device_name, record_date,
    run_hours, idle_hours, offline_hours, avg_current, peak_current, energy_kwh,
    is_deleted, created_by_name
)
SELECT 'a1000023-0000-4000-8000-000000000084'::uuid,
       d.id, t.id, d.device_code, d.device_name, '2025-12-05'::date,
       7.2, 9.5, 7.3, 245.00, 620.00, 3.55,
       0, '演示种子'
FROM medical_device d
JOIN power_tag t ON t.tag_code = 'PWR-DEMO-004' AND COALESCE(t.is_deleted, 0) = 0
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM power_monitor_record WHERE id = 'a1000023-0000-4000-8000-000000000084'::uuid)
LIMIT 1;

-- J6) 盘点再抽盘一条（账实相符）
INSERT INTO inventory_check (
    id, check_no, check_name, check_year, check_type, campus_id, dept_id,
    start_date, end_date, status, checker_name, supervisor_name,
    total_count, checked_count, matched_count, remark,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000023-0000-4000-8000-000000000090'::uuid,
       'IC-DEMO-004B', '手术室2025年年终抽盘', 2025, 'spot',
       d.campus_id, d.dept_id,
       '2025-12-20'::date, '2025-12-20'::date, 'completed',
       '演示盘点员', '演示主管',
       1, 1, 1, 'AST-LC-DEMO-04 年终抽盘',
       0, '演示种子', 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inventory_check WHERE id = 'a1000023-0000-4000-8000-000000000090'::uuid)
  AND NOT EXISTS (SELECT 1 FROM inventory_check WHERE check_no = 'IC-DEMO-004B' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO inventory_check_item (
    id, check_id, check_no, device_id, device_code, device_name, serial_number,
    expected_location, actual_location, is_found, is_matched, condition_status,
    check_date, checker_name, remark, is_deleted, created_by_name
)
SELECT 'a1000023-0000-4000-8000-000000000091'::uuid, c.id, c.check_no,
       d.id, d.device_code, d.device_name, d.serial_number,
       '3F/OR-ANES', '3F/OR-ANES', true, true, 'normal',
       '2025-12-20'::date, '演示盘点员', '账实相符·在用', 0, '演示种子'
FROM inventory_check c
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
WHERE c.check_no = 'IC-DEMO-004B' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inventory_check_item WHERE id = 'a1000023-0000-4000-8000-000000000091'::uuid)
LIMIT 1;


-- =====================================================================
-- AST-LC-DEMO-04b：扫描跟进——维修/计量/PM/维保时间线再贴合（a1000023-1xx）
-- =====================================================================

-- K0) 采购侧型号品牌与台账对齐（演示链仍用 DEMO 单号）
UPDATE purchase_plan
SET device_name = '麻醉工作站', brand = '安斯医疗', model = 'AWS-400'
WHERE plan_code = 'PP-DEMO-LC-004' AND COALESCE(is_deleted, 0) = 0;

UPDATE purchase_plan_item
SET device_name = '麻醉工作站', brand_intent = '安斯医疗', specification = 'AWS-400'
WHERE plan_id = (SELECT id FROM purchase_plan WHERE plan_code = 'PP-DEMO-LC-004' AND COALESCE(is_deleted, 0) = 0 LIMIT 1)
  AND COALESCE(is_deleted, 0) = 0
  AND device_name IN ('麻醉机', '麻醉工作站');

UPDATE purchase_contract_item
SET device_name = '麻醉工作站', brand = '安斯医疗', specification = 'AWS-400'
WHERE id = 'a1000022-0000-4000-8000-000000000010'::uuid;

UPDATE purchase_acceptance_device
SET device_name = '麻醉工作站', brand = '安斯医疗', specification = 'AWS-400'
WHERE id = 'a1000022-0000-4000-8000-000000000020'::uuid;

-- K1) 维保包改为含响应时效/蒸发罐与呼吸机范围/年度原厂 PM
UPDATE device_warranty
SET supplier_name = '安斯医疗售后服务中心',
    coverage_content = '整机保修 24 个月；蒸发罐与呼吸机模块含易耗保养包；响应：工作日 4 小时到场；含年度原厂 PM×1',
    contact_person = COALESCE(NULLIF(TRIM(contact_person), ''), '安斯驻场工程师'),
    coverage_type = COALESCE(NULLIF(TRIM(coverage_type), ''), 'full'),
    remark = 'AST-LC-DEMO-04b 维保范围贴合麻醉工作站',
    updated_at = CURRENT_TIMESTAMP
WHERE id = 'a1000021-0000-4000-8000-000000000050'::uuid;

-- K2) PM 改为年度原厂 PM 表述，并校正计划名
UPDATE pm_plan
SET plan_name = '麻醉工作站年度原厂 PM',
    template_name = COALESCE(NULLIF(TRIM(template_name), ''), '原厂 PM 检查表（蒸发罐保养包/氧电池/风箱）'),
    cycle_type = 'year', cycle_value = 1, cycle_days = 365,
    remark = 'AST-LC-DEMO-04b：与院内季度保养区分的原厂预防性维护'
WHERE plan_no = 'PMP-DEMO-004' AND COALESCE(is_deleted, 0) = 0;

UPDATE pm_execution
SET executor_name = '原厂驻场工程师',
    remark = '年度原厂 PM：更换蒸发罐保养包、氧电池、风箱膜；备份参数'
WHERE execution_no = 'PM-DEMO-004' AND COALESCE(is_deleted, 0) = 0;

UPDATE pm_execution_item
SET executor_name = '原厂驻场工程师',
    issues_found = '更换蒸发罐保养包与氧电池；风箱膜外观完好；电子流量计零点合格',
    remark = '原厂年度 PM（非院内保养）'
WHERE id = 'a1000020-0000-4000-8000-000000000095'::uuid AND COALESCE(is_deleted, 0) = 0;

-- K3) 维修加量：氧电池（对齐不良事件）+ 备用气瓶压力
INSERT INTO repair_workorder (
    id, wo_no, device_id, device_code, device_name,
    report_time, fault_description, urgency_level, status,
    repair_type, solution_description, labor_cost, parts_cost, total_cost,
    repair_start_time, repair_end_time, arrival_time, response_time,
    downtime_hours, repair_duration_hours, verify_result, verify_comment,
    is_deleted, created_by_name, created_at, create_channel
)
SELECT 'a1000023-0000-4000-8000-000000000100'::uuid,
       'WO-DEMO-004C', d.id, d.device_code, d.device_name,
       '2025-09-18 16:40:00+08'::timestamptz,
       '不良事件 AE-DEMO-004 关联：全麻诱导后潮气量波形毛刺，怀疑氧电池/流量传感器老化',
       'urgent', 'completed', 'in_house',
       '更换氧浓度传感器组件并紧固流量传感器接头；连续观察 3 台无复发后关闭',
       280.00, 3200.00, 3480.00,
       '2025-09-18 17:00:00+08'::timestamptz, '2025-09-18 18:10:00+08'::timestamptz,
       '2025-09-18 16:55:00+08'::timestamptz, '2025-09-18 16:45:00+08'::timestamptz,
       1.5, 1.2, 'passed', '与不良事件闭环一致',
       0, '演示种子', '2025-09-18 16:40:00+08'::timestamptz, 'web'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM repair_workorder WHERE id = 'a1000023-0000-4000-8000-000000000100'::uuid)
  AND NOT EXISTS (SELECT 1 FROM repair_workorder WHERE wo_no = 'WO-DEMO-004C' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

UPDATE device_part_replacement
SET remark = '随 WO-DEMO-004C / AE-DEMO-004 更换氧浓度传感器',
    replaced_at = '2025-09-18 17:40:00+08'::timestamptz,
    confirmed_at = COALESCE(confirmed_at, '2025-09-18 18:20:00+08'::timestamptz)
WHERE id = 'a1000021-0000-4000-8000-000000000070'::uuid;

INSERT INTO repair_workorder (
    id, wo_no, device_id, device_code, device_name,
    report_time, fault_description, urgency_level, status,
    repair_type, solution_description, labor_cost, parts_cost, total_cost,
    repair_start_time, repair_end_time, arrival_time, response_time,
    downtime_hours, repair_duration_hours, verify_result, verify_comment,
    is_deleted, created_by_name, created_at, create_channel
)
SELECT 'a1000023-0000-4000-8000-000000000101'::uuid,
       'WO-DEMO-004D', d.id, d.device_code, d.device_name,
       '2025-10-22 07:15:00+08'::timestamptz,
       '晨间检查：备用氧气钢瓶压力低于科室规定下限，无法作为中心供氧失效时的后备',
       'normal', 'completed', 'in_house',
       '更换满瓶备用钢瓶并复核减压阀与快插接头；登记钢瓶编号',
       120.00, 0, 120.00,
       '2025-10-22 07:30:00+08'::timestamptz, '2025-10-22 08:00:00+08'::timestamptz,
       '2025-10-22 07:25:00+08'::timestamptz, '2025-10-22 07:20:00+08'::timestamptz,
       0.8, 0.5, 'passed', '术前检查清单已勾选',
       0, '演示种子', '2025-10-22 07:15:00+08'::timestamptz, 'app'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM repair_workorder WHERE id = 'a1000023-0000-4000-8000-000000000101'::uuid)
  AND NOT EXISTS (SELECT 1 FROM repair_workorder WHERE wo_no = 'WO-DEMO-004D' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

-- K4) 计量：不合格 → 整改 → 复检合格（证书对齐 JL-DEMO-004）
INSERT INTO metrology_execution (
    id, execution_no, plan_id, status, planned_date,
    execute_start_time, execute_end_time,
    is_deleted, created_by_name, create_channel, created_at, remark
)
SELECT 'a1000023-0000-4000-8000-000000000110'::uuid,
       'MT-DEMO-004F', p.id, 'completed', '2025-11-18'::date,
       '2025-11-18 09:00:00+08'::timestamptz, '2025-11-18 11:00:00+08'::timestamptz,
       0, '演示种子', 'web', '2025-11-18 09:00:00+08'::timestamptz,
       '首次强检：潮气量示值超差，判定不合格，待整改复检'
FROM metrology_plan p
WHERE p.plan_code = 'MTP-DEMO-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM metrology_execution WHERE id = 'a1000023-0000-4000-8000-000000000110'::uuid)
  AND NOT EXISTS (SELECT 1 FROM metrology_execution WHERE execution_no = 'MT-DEMO-004F' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO metrology_execution_item (
    id, execution_id, execution_no, device_id, device_code, device_name,
    status, overall_result, certificate_no, remark, is_deleted
)
SELECT 'a1000023-0000-4000-8000-000000000111'::uuid, e.id, e.execution_no,
       d.id, d.device_code, d.device_name,
       'completed', 'failed', NULL,
       '潮气量 500mL 档示值偏差超允差；已通知原厂校准', 0
FROM metrology_execution e
CROSS JOIN medical_device d
WHERE e.execution_no = 'MT-DEMO-004F' AND COALESCE(e.is_deleted, 0) = 0
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM metrology_execution_item WHERE id = 'a1000023-0000-4000-8000-000000000111'::uuid)
LIMIT 1;

UPDATE metrology_execution
SET remark = '复检合格：流量/气道压/挥发罐浓度/潮气量均在允差；证书 JL-DEMO-004',
    planned_date = COALESCE(planned_date, '2025-11-20'::date)
WHERE execution_no = 'MT-DEMO-004' AND COALESCE(is_deleted, 0) = 0;

UPDATE metrology_execution_item
SET certificate_no = COALESCE(NULLIF(TRIM(certificate_no), ''), 'JL-DEMO-004'),
    remark = COALESCE(NULLIF(TRIM(remark), ''), '复检合格，证书与证照 Sheet 对齐')
WHERE id = 'a1000020-0000-4000-8000-000000000097'::uuid AND COALESCE(is_deleted, 0) = 0;

UPDATE device_license
SET remark = '年度强检合格证（对应 MT-DEMO-004 复检 / JL-DEMO-004）'
WHERE id = 'a1000021-0000-4000-8000-000000000002'::uuid;

-- K5) 再补一次院内季度保养（启用后首保）
INSERT INTO maintenance_execution (
    id, execution_no, plan_id, plan_no, source_type, status, executor_name,
    execute_start_time, execute_end_time, planned_date,
    is_deleted, created_by_name, create_channel, created_at, remark
)
SELECT 'a1000023-0000-4000-8000-000000000120'::uuid,
       'ME-DEMO-004C', p.id, p.plan_no, 'from_plan', 'completed', '装备科工程师',
       '2025-08-08 09:00:00+08'::timestamptz, '2025-08-08 11:00:00+08'::timestamptz, '2025-08-08'::date,
       0, '演示种子', 'web', '2025-08-08 09:00:00+08'::timestamptz,
       '启用后首次季度保养：气密试验、钠石灰、回路接头'
FROM maintenance_plan p
WHERE p.plan_no = 'MP-DEMO-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM maintenance_execution WHERE id = 'a1000023-0000-4000-8000-000000000120'::uuid)
  AND NOT EXISTS (SELECT 1 FROM maintenance_execution WHERE execution_no = 'ME-DEMO-004C' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO maintenance_execution_item (
    id, execution_id, execution_no, device_id, device_code, device_name,
    status, overall_result, executor_name, start_time, end_time,
    issues_found, remark, is_deleted
)
SELECT 'a1000023-0000-4000-8000-000000000121'::uuid, e.id, e.execution_no,
       d.id, d.device_code, d.device_name,
       'completed', 'passed', '装备科工程师',
       e.execute_start_time, e.execute_end_time,
       '新机启用后接头扭矩复查；无泄漏',
       'AST-LC-DEMO-04b 首保', 0
FROM maintenance_execution e
CROSS JOIN medical_device d
WHERE e.execution_no = 'ME-DEMO-004C' AND COALESCE(e.is_deleted, 0) = 0
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM maintenance_execution_item WHERE id = 'a1000023-0000-4000-8000-000000000121'::uuid)
LIMIT 1;

-- K6) 巡检一条「异常已处理」
INSERT INTO inspection_execution (
    id, execution_no, plan_id, plan_no, source_type, status, executor_name,
    execute_start_time, execute_end_time, planned_date,
    is_deleted, created_by_name, create_channel, created_at, remark
)
SELECT 'a1000023-0000-4000-8000-000000000130'::uuid,
       'IE-DEMO-004D', p.id, p.plan_no, 'from_plan', 'completed', '手术室巡检员',
       '2025-09-15 07:40:00+08'::timestamptz, '2025-09-15 08:20:00+08'::timestamptz, '2025-09-15'::date,
       0, '演示种子', 'app', '2025-09-15 07:40:00+08'::timestamptz,
       '月度巡检：中心供氧压力低报警已处理'
FROM inspection_plan p
WHERE p.plan_no = 'IP-DEMO-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inspection_execution WHERE id = 'a1000023-0000-4000-8000-000000000130'::uuid)
  AND NOT EXISTS (SELECT 1 FROM inspection_execution WHERE execution_no = 'IE-DEMO-004D' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO inspection_execution_item (
    id, execution_id, execution_no, device_id, device_code, device_name,
    status, overall_result, executor_name, start_time, end_time,
    issues_found, remark, is_deleted, execution_channel
)
SELECT 'a1000023-0000-4000-8000-000000000131'::uuid, e.id, e.execution_no,
       d.id, d.device_code, d.device_name,
       'completed', 'passed', '手术室巡检员',
       e.execute_start_time, e.execute_end_time,
       '中心供氧支路阀半开导致低压报警，已全开并复测；备用钢瓶压力正常',
       '异常已处理·可排台', 0, 'app'
FROM inspection_execution e
CROSS JOIN medical_device d
WHERE e.execution_no = 'IE-DEMO-004D' AND COALESCE(e.is_deleted, 0) = 0
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM inspection_execution_item WHERE id = 'a1000023-0000-4000-8000-000000000131'::uuid)
LIMIT 1;


-- =====================================================================
-- AST-LC-UX-03：合同 Sheet / 配件工单 / 归属出库 / 维保合同（幂等 a1000025-*）
-- =====================================================================

-- M1) 配件更换：业务单据行挂 workorder_id/wo_no（禁止只写备注）
UPDATE device_part_replacement r
SET workorder_id = w.id,
    wo_no = w.wo_no,
    source_mode = COALESCE(NULLIF(TRIM(r.source_mode), ''), 'biz_doc'),
    updated_at = CURRENT_TIMESTAMP
FROM repair_workorder w
WHERE r.id = 'a1000023-0000-4000-8000-000000000011'::uuid
  AND w.wo_no = 'WO-DEMO-004B' AND COALESCE(w.is_deleted, 0) = 0
  AND (r.workorder_id IS NULL OR r.wo_no IS NULL OR TRIM(r.wo_no) = '');

UPDATE device_part_replacement r
SET workorder_id = w.id,
    wo_no = w.wo_no,
    source_mode = COALESCE(NULLIF(TRIM(r.source_mode), ''), 'biz_doc'),
    updated_at = CURRENT_TIMESTAMP
FROM repair_workorder w
WHERE r.id = 'a1000021-0000-4000-8000-000000000070'::uuid
  AND w.wo_no = 'WO-DEMO-004C' AND COALESCE(w.is_deleted, 0) = 0
  AND (r.workorder_id IS NULL OR r.wo_no IS NULL OR TRIM(r.wo_no) = '');

-- M2) 归属历史：发放段关联出库 OB-DEMO-004；仓管段关联入库 EN-DEMO-004
UPDATE device_ownership_period
SET owner_type = 'dept', updated_at = CURRENT_TIMESTAMP
WHERE owner_type = 'department' AND COALESCE(is_deleted, 0) = 0;

UPDATE device_ownership_period p
SET source_mode = 'biz_doc',
    source_biz_type = 'device_outbound',
    source_biz_id = o.id,
    source_biz_no = o.outbound_no,
    updated_at = CURRENT_TIMESTAMP
FROM device_outbound o
WHERE p.id = 'a1000020-0000-4000-8000-000000000070'::uuid
  AND o.outbound_no = 'OB-DEMO-004'
  AND (p.source_biz_id IS NULL OR p.source_biz_no IS NULL OR TRIM(p.source_biz_no) = '');

UPDATE device_ownership_period p
SET source_mode = 'biz_doc',
    source_biz_type = 'device_entry',
    source_biz_id = e.id,
    source_biz_no = e.entry_no,
    updated_at = CURRENT_TIMESTAMP
FROM device_entry e
WHERE p.id = 'a1000021-0000-4000-8000-000000000100'::uuid
  AND e.entry_no = 'EN-DEMO-004' AND COALESCE(e.is_deleted, 0) = 0
  AND (p.source_biz_id IS NULL OR p.source_biz_no IS NULL OR TRIM(p.source_biz_no) = '');

-- M3) 维保合同 MC-DEMO-004（covered_devices 含本机）+ 维保包挂合同
INSERT INTO maintenance_contract (
    id, contract_code, contract_name, start_date, end_date,
    contract_amount, coverage_type, covered_devices,
    response_time_hours, preventive_visits_per_year, status, remark
)
SELECT 'a1000025-0000-4000-8000-000000000001'::uuid,
       'MC-DEMO-004', '麻醉机原厂维保合同（演示）',
       '2025-08-01'::date, '2027-08-01'::date,
       48000.00, 'full',
       jsonb_build_array(d.id::text, d.device_code),
       4, 2, 'active',
       'AST-LC-UX-03：覆盖 DEMO-HIST-004'
FROM medical_device d
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM maintenance_contract WHERE id = 'a1000025-0000-4000-8000-000000000001'::uuid)
  AND NOT EXISTS (SELECT 1 FROM maintenance_contract WHERE contract_code = 'MC-DEMO-004')
LIMIT 1;

UPDATE maintenance_contract c
SET covered_devices = jsonb_build_array(d.id::text, d.device_code),
    updated_at = CURRENT_TIMESTAMP
FROM medical_device d
WHERE c.contract_code = 'MC-DEMO-004'
  AND d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0;

UPDATE device_warranty w
SET contract_id = c.id,
    contract_code = c.contract_code,
    updated_at = CURRENT_TIMESTAMP
FROM maintenance_contract c
WHERE w.id = 'a1000021-0000-4000-8000-000000000050'::uuid
  AND c.contract_code = 'MC-DEMO-004'
  AND (w.contract_id IS NULL OR w.contract_id IS DISTINCT FROM c.id);


-- =====================================================================
-- AST-LC-UX-02：招标明细可下钻——补供应商 + 议价通过快照（幂等 a1000024-*）
-- =====================================================================

-- L0) 仅成功招标行保留议价；流标/未通过行清掉误贴的议价字段（AST-LC-UX-CHART-01）
UPDATE purchase_plan_item i
SET bargain_review_result = NULL,
    bargain_reviewed_at = NULL,
    bargain_reviewed_by_name = NULL,
    bargain_at = NULL,
    order_no = CASE WHEN COALESCE(TRIM(i.order_no), '') LIKE 'OR-DEMO%' THEN NULL ELSE i.order_no END,
    updated_at = CURRENT_TIMESTAMP
WHERE i.bidding_no IN ('BD-DEMO-004-F1', 'BD-DEMO-004-F2', 'BD-DEMO-004-F3')
  AND COALESCE(i.is_deleted, 0) = 0;

-- L1) 流标/未通过行：有投标供应商但无中标
INSERT INTO purchase_plan_item_bid_supplier (
    id, plan_item_id, supplier_name, contact_person, contact_phone,
    brand, specification, final_amount, warranty_period, preferential_terms,
    is_winner, sort_order, is_deleted, created_by_name
)
SELECT v.id, i.id, v.sname, v.contact, v.phone,
       v.brand, v.spec, v.amt, v.wp, v.pref,
       false, v.sort, 0, '演示种子'
FROM purchase_plan_item i
JOIN (VALUES
  ('a1000024-0000-4000-8000-000000000001'::uuid, 'BD-DEMO-004-F1', '华东医疗设备有限公司', '王工', '13800001101',
   '安斯医疗', 'AWS-400', 675000.00, '24个月', '流标前有效投标不足·示例投标', 1),
  ('a1000024-0000-4000-8000-000000000002'::uuid, 'BD-DEMO-004-F2', '北方精工医疗科技', '李工', '13800001102',
   '安斯医疗', 'AWS-400A', 690000.00, '24个月', '技术偏离·未中标', 1),
  ('a1000024-0000-4000-8000-000000000003'::uuid, 'BD-DEMO-004-F2', '南方器械供应中心', '赵工', '13800001103',
   '安斯医疗', 'AWS-400', 682000.00, '36个月', '技术偏离·未中标', 2),
  ('a1000024-0000-4000-8000-000000000004'::uuid, 'BD-DEMO-004-F3', '华东医疗设备有限公司', '王工', '13800001101',
   '安斯医疗', 'AWS-400', 678000.00, '24个月', '新组包首次仍流标·示例', 1)
) AS v(id, bno, sname, contact, phone, brand, spec, amt, wp, pref, sort)
  ON i.bidding_no = v.bno AND COALESCE(i.is_deleted, 0) = 0
WHERE NOT EXISTS (SELECT 1 FROM purchase_plan_item_bid_supplier WHERE id = v.id);

-- L2) 通过行：两家投标，一家中标
INSERT INTO purchase_plan_item_bid_supplier (
    id, plan_item_id, supplier_name, contact_person, contact_phone,
    brand, specification, final_amount, warranty_period, preferential_terms,
    is_winner, sort_order, is_deleted, created_by_name
)
SELECT v.id, i.id, v.sname, v.contact, v.phone,
       v.brand, v.spec, v.amt, v.wp, v.pref,
       v.win, v.sort, 0, '演示种子'
FROM purchase_plan_item i
JOIN (VALUES
  ('a1000024-0000-4000-8000-000000000010'::uuid, 'BD-DEMO-004', '安斯医疗经销商（演示）', '陈经理', '13800001110',
   '安斯医疗', 'AWS-400', 680000.00, '24个月', '含年度原厂 PM×1', true, 1),
  ('a1000024-0000-4000-8000-000000000011'::uuid, 'BD-DEMO-004', '华东医疗设备有限公司', '王工', '13800001101',
   '安斯医疗', 'AWS-400', 688000.00, '24个月', '未中标', false, 2)
) AS v(id, bno, sname, contact, phone, brand, spec, amt, wp, pref, win, sort)
  ON i.bidding_no = v.bno AND COALESCE(i.is_deleted, 0) = 0
WHERE NOT EXISTS (SELECT 1 FROM purchase_plan_item_bid_supplier WHERE id = v.id);

-- =====================================================================
-- TRACE-LINK / Q-D1：项目·付款·预台账·议价·多设备报废（幂等 a1000026-*）
-- =====================================================================

-- T1) 采购项目（追溯页硬依赖 project.plan_id → contract.project_id）
INSERT INTO purchase_project (
    id, project_code, project_name, plan_id, purchase_method,
    total_amount, budget_amount, bid_open_date, award_date,
    status, approval_status, business_chain_no,
    is_deleted, created_at, updated_at
)
SELECT 'a1000026-0000-4000-8000-000000000001'::uuid,
       'PJ-DEMO-004', '麻醉机采购项目（演示）',
       p.id, 'open_tender',
       680000.00, 680000.00, '2025-05-15'::date, '2025-05-18'::date,
       'awarded', 'approved', 'CH-DEMO-004',
       0, '2025-05-18 16:30:00+08'::timestamptz, CURRENT_TIMESTAMP
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_project WHERE id = 'a1000026-0000-4000-8000-000000000001'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_project WHERE project_code = 'PJ-DEMO-004' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

UPDATE purchase_contract ct
SET project_id = pj.id,
    updated_at = CURRENT_TIMESTAMP
FROM purchase_project pj
WHERE ct.contract_code = 'CT-DEMO-004' AND COALESCE(ct.is_deleted, 0) = 0
  AND pj.project_code = 'PJ-DEMO-004' AND COALESCE(pj.is_deleted, 0) = 0
  AND (ct.project_id IS NULL OR ct.project_id IS DISTINCT FROM pj.id);

UPDATE purchase_acceptance a
SET project_id = pj.id,
    updated_at = CURRENT_TIMESTAMP
FROM purchase_project pj
WHERE a.acceptance_no = 'AC-DEMO-004' AND COALESCE(a.is_deleted, 0) = 0
  AND pj.project_code = 'PJ-DEMO-004' AND COALESCE(pj.is_deleted, 0) = 0
  AND (a.project_id IS NULL OR a.project_id IS DISTINCT FROM pj.id);

UPDATE device_entry e
SET project_id = pj.id,
    updated_at = CURRENT_TIMESTAMP
FROM purchase_project pj
WHERE e.entry_no = 'EN-DEMO-004' AND COALESCE(e.is_deleted, 0) = 0
  AND pj.project_code = 'PJ-DEMO-004' AND COALESCE(pj.is_deleted, 0) = 0
  AND (e.project_id IS NULL OR e.project_id IS DISTINCT FROM pj.id);

-- T2) 合同付款两期
INSERT INTO contract_payment (
    id, contract_id, payment_no, payment_stage, payment_amount, payment_ratio,
    payment_condition, payment_date, actual_payment_date,
    status, approval_status, confirm_status, confirmed_at, confirmed_by_name, paid_flag,
    is_deleted, created_at, remark
)
SELECT 'a1000026-0000-4000-8000-000000000010'::uuid, ct.id,
       'PAY-DEMO-004-1', 'advance', 204000.00, 30.00,
       '合同签订后预付 30%', '2025-06-05'::date, '2025-06-06'::date,
       'paid', 'approved', 'confirmed', '2025-06-06 10:00:00+08'::timestamptz, '演示财务', 1,
       0, '2025-06-05 09:00:00+08'::timestamptz, 'TRACE-LINK 演示预付款'
FROM purchase_contract ct
WHERE ct.contract_code = 'CT-DEMO-004' AND COALESCE(ct.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM contract_payment WHERE id = 'a1000026-0000-4000-8000-000000000010'::uuid)
  AND NOT EXISTS (SELECT 1 FROM contract_payment WHERE payment_no = 'PAY-DEMO-004-1' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO contract_payment (
    id, contract_id, payment_no, payment_stage, payment_amount, payment_ratio,
    payment_condition, payment_date,
    status, approval_status, confirm_status, paid_flag,
    is_deleted, created_at, remark
)
SELECT 'a1000026-0000-4000-8000-000000000011'::uuid, ct.id,
       'PAY-DEMO-004-2', 'acceptance', 476000.00, 70.00,
       '验收合格后支付 70%', '2025-07-25'::date,
       'pending', 'approved', 'draft', 0,
       0, '2025-07-20 09:00:00+08'::timestamptz, 'TRACE-LINK 演示验收款待确认'
FROM purchase_contract ct
WHERE ct.contract_code = 'CT-DEMO-004' AND COALESCE(ct.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM contract_payment WHERE id = 'a1000026-0000-4000-8000-000000000011'::uuid)
  AND NOT EXISTS (SELECT 1 FROM contract_payment WHERE payment_no = 'PAY-DEMO-004-2' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

-- T3) 预台账（已转正，挂 DEMO-HIST-004）
INSERT INTO purchase_pre_device (
    id, pre_no, acceptance_id, acceptance_device_id, contract_id, plan_id, chain_no,
    device_name, specification, brand, model, quantity, unit_price, serial_number,
    supplier_name, status, device_id, converted_at, remark,
    is_deleted, created_by_name, create_channel, created_at, updated_at
)
SELECT 'a1000026-0000-4000-8000-000000000020'::uuid,
       'PD-DEMO-004', ac.id,
       (SELECT id FROM purchase_acceptance_device WHERE id = 'a1000022-0000-4000-8000-000000000020'::uuid LIMIT 1),
       ct.id, p.id, 'CH-DEMO-004',
       '麻醉机', '多功能麻醉工作站', 'DemoAnes', 'DA-400', 1, 680000.00, 'SN-DEMO-004',
       '安斯医疗经销商（演示）', 'converted', d.id,
       '2025-07-20 11:00:00+08'::timestamptz, 'TRACE-LINK 演示预台账已转正',
       0, '演示种子', 'web', '2025-07-16 10:00:00+08'::timestamptz, CURRENT_TIMESTAMP
FROM purchase_acceptance ac
JOIN purchase_contract ct ON ct.id = ac.contract_id AND COALESCE(ct.is_deleted, 0) = 0
JOIN purchase_plan p ON p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
JOIN medical_device d ON d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
WHERE ac.acceptance_no = 'AC-DEMO-004' AND COALESCE(ac.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_pre_device WHERE id = 'a1000026-0000-4000-8000-000000000020'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_pre_device WHERE pre_no = 'PD-DEMO-004' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

-- T4) 议价字段贴合（成功招标行）；强制覆盖时序：前端 03-26 之后、旧组包 04-01 之前
UPDATE purchase_plan_item i
SET order_no = 'OR-DEMO-004',
    bargain_at = '2025-03-28 14:00:00+08'::timestamptz,
    bargain_meeting_location = COALESCE(NULLIF(TRIM(i.bargain_meeting_location), ''), '装备部会议室'),
    bargain_meeting_time = '2025-03-28'::date,
    bargain_meeting_content = COALESCE(NULLIF(TRIM(i.bargain_meeting_content), ''), '麻醉机议价会：核对配置与保修'),
    bargain_meeting_conclusion = COALESCE(NULLIF(TRIM(i.bargain_meeting_conclusion), ''), '同意按 68 万议价通过'),
    bargain_review_result = 'passed',
    bargain_reviewed_at = '2025-03-29 10:00:00+08'::timestamptz,
    bargain_reviewed_by_name = COALESCE(NULLIF(TRIM(i.bargain_reviewed_by_name), ''), '演示装备审核人'),
    updated_at = CURRENT_TIMESTAMP
WHERE i.bidding_no = 'BD-DEMO-004' AND COALESCE(i.is_deleted, 0) = 0;

INSERT INTO purchase_plan_item_bargain_supplier (
    id, plan_item_id, plan_id, plan_code, order_no, sort_order,
    supplier_name, contact_name, contact_phone, quoted_price, brand_model, remark,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000026-0000-4000-8000-000000000030'::uuid, i.id, i.plan_id, p.plan_code, 'OR-DEMO-004', 1,
       '安斯医疗经销商（演示）', '陈经理', '13800001110', 680000.00, 'DemoAnes DA-400', '议价中标供应商',
       0, '演示种子', 'web'
FROM purchase_plan_item i
JOIN purchase_plan p ON p.id = i.plan_id AND COALESCE(p.is_deleted, 0) = 0
WHERE i.bidding_no = 'BD-DEMO-004' AND COALESCE(i.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_plan_item_bargain_supplier WHERE id = 'a1000026-0000-4000-8000-000000000030'::uuid)
LIMIT 1;

INSERT INTO purchase_plan_item_bargain_supplier (
    id, plan_item_id, plan_id, plan_code, order_no, sort_order,
    supplier_name, contact_name, contact_phone, quoted_price, brand_model, remark,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000026-0000-4000-8000-000000000031'::uuid, i.id, i.plan_id, p.plan_code, 'OR-DEMO-004', 2,
       '华东医疗设备有限公司', '王工', '13800001101', 688000.00, 'DemoAnes DA-400', '议价未入选',
       0, '演示种子', 'web'
FROM purchase_plan_item i
JOIN purchase_plan p ON p.id = i.plan_id AND COALESCE(p.is_deleted, 0) = 0
WHERE i.bidding_no = 'BD-DEMO-004' AND COALESCE(i.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_plan_item_bargain_supplier WHERE id = 'a1000026-0000-4000-8000-000000000031'::uuid)
LIMIT 1;

-- T5) 多设备报废 SC-DEMO-001（DEMO-HIST-001/002/003；勿动 DEMO-HIST-004）
INSERT INTO device_scrap (
    id, scrap_no, device_id, device_code, device_name,
    scrap_reason, scrap_type, application_date, scrap_date,
    status, approval_status, applicant_name, created_by_name,
    dept_id, dept_name, original_value, net_value,
    is_deleted, create_channel, created_at, remark
)
SELECT 'a1000026-0000-4000-8000-000000000040'::uuid,
       'SC-DEMO-001',
       d.id, d.device_code, d.device_name,
       '演示：多设备报废列表摘要（等N台）', 'normal',
       '2025-11-01'::date, NULL,
       'pending', 'pending', '演示种子', '演示种子',
       d.dept_id, COALESCE(dept.dept_name, '演示科室'),
       450000.00, 180000.00,
       0, 'web', '2025-11-01 09:00:00+08'::timestamptz, 'TRACE-LINK / WH-UI-35 演示'
FROM medical_device d
LEFT JOIN department dept ON dept.id = d.dept_id
WHERE d.device_code = 'DEMO-HIST-001' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_scrap WHERE id = 'a1000026-0000-4000-8000-000000000040'::uuid)
  AND NOT EXISTS (SELECT 1 FROM device_scrap WHERE scrap_no = 'SC-DEMO-001' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO device_scrap_item (
    id, scrap_id, scrap_no, device_id, device_code, device_name,
    brand, specification, model, serial_number, original_value, net_value,
    is_deleted, created_by_name, created_at
)
SELECT v.id, s.id, s.scrap_no, d.id, d.device_code, d.device_name,
       d.brand, d.specification, d.model, d.serial_number,
       COALESCE(d.original_value, 0), COALESCE(d.net_value, 0),
       0, '演示种子', '2025-11-01 09:00:00+08'::timestamptz
FROM device_scrap s
JOIN (VALUES
  ('a1000026-0000-4000-8000-000000000041'::uuid, 'DEMO-HIST-001'),
  ('a1000026-0000-4000-8000-000000000042'::uuid, 'DEMO-HIST-002'),
  ('a1000026-0000-4000-8000-000000000043'::uuid, 'DEMO-HIST-003')
) AS v(id, dcode) ON TRUE
JOIN medical_device d ON d.device_code = v.dcode AND COALESCE(d.is_deleted, 0) = 0
WHERE s.scrap_no = 'SC-DEMO-001' AND COALESCE(s.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_scrap_item WHERE id = v.id);

-- T6) 单设备报废回落（仅头表，无明细）
INSERT INTO device_scrap (
    id, scrap_no, device_id, device_code, device_name,
    scrap_reason, scrap_type, application_date,
    status, approval_status, applicant_name, created_by_name,
    dept_id, dept_name, original_value, net_value,
    is_deleted, create_channel, created_at, remark
)
SELECT 'a1000026-0000-4000-8000-000000000050'::uuid,
       'SC-DEMO-002',
       d.id, d.device_code, d.device_name,
       '演示：无明细回落头表摘要', 'normal',
       '2025-11-05'::date,
       'draft', 'draft', '演示种子', '演示种子',
       d.dept_id, COALESCE(dept.dept_name, '演示科室'),
       COALESCE(d.original_value, 0), COALESCE(d.net_value, 0),
       0, 'web', '2025-11-05 09:00:00+08'::timestamptz, 'TRACE-LINK 单台回落演示'
FROM medical_device d
LEFT JOIN department dept ON dept.id = d.dept_id
WHERE d.device_code = 'DEMO-HIST-002' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM device_scrap WHERE id = 'a1000026-0000-4000-8000-000000000050'::uuid)
  AND NOT EXISTS (SELECT 1 FROM device_scrap WHERE scrap_no = 'SC-DEMO-002' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

-- =============================================================================
-- PUR-HIST-SEED-01：采购历程全景（完整链 + 流标重组 + 挂起 + 作废 + 单一来源 + 再验）
-- 固定 UUID 前缀 a1000030-…；段首硬清后 INSERT 幂等；途径 web；三时戳齐；姓名快照齐全
-- =============================================================================

-- -----------------------------------------------------------------------------
-- H-CLEAN) 删除旧 PUR-HIST 演示（硬删；按前缀 + 业务单号；注意 FK 顺序）
-- 保留：PP-DEMO-LC-004 / CH-DEMO-004 / CH-DEMO-004-OLD / AC-DEMO-004 / DEMO-HIST-004
-- -----------------------------------------------------------------------------
DELETE FROM sys_doc_change_log
 WHERE id::text LIKE 'a1000030-%'
    OR doc_no IN (
         'PP-DEMO-HIST-SUSP', 'PP-DEMO-HIST-VOID', 'PP-DEMO-HIST-SS',
         'PKG-DEMO-004', 'PKG-DEMO-004-OLD', 'PKG-DEMO-SS', 'PKG-DEMO-SUSP',
         'BID-DEMO-004-OLD', 'BID-DEMO-004-A1', 'BID-DEMO-004-A2', 'BID-DEMO-SS',
         'CT-DEMO-004', 'AC-DEMO-004', 'AC-DEMO-004-ARRIVE'
       );

DELETE FROM biz_manual_audit_process
 WHERE id::text LIKE 'a1000030-%'
    OR biz_no IN ('PP-DEMO-HIST-SUSP', 'PP-DEMO-HIST-VOID', 'PP-DEMO-HIST-SS');

UPDATE purchase_acceptance
   SET origin_acceptance_id = NULL, updated_at = CURRENT_TIMESTAMP
 WHERE acceptance_no = 'AC-DEMO-004'
   AND origin_acceptance_id IS NOT NULL;

DELETE FROM purchase_acceptance
 WHERE id::text LIKE 'a1000030-%'
    OR acceptance_no = 'AC-DEMO-004-ARRIVE';

UPDATE purchase_contract
   SET bid_id = NULL, updated_at = CURRENT_TIMESTAMP
 WHERE contract_code = 'CT-DEMO-004'
   AND bid_id IS NOT NULL
   AND bid_id::text LIKE 'a1000030-%';

DELETE FROM purchase_package_item
 WHERE id::text LIKE 'a1000030-%'
    OR package_no IN ('PKG-DEMO-004', 'PKG-DEMO-004-OLD', 'PKG-DEMO-SS', 'PKG-DEMO-SUSP');

DELETE FROM purchase_bid
 WHERE id::text LIKE 'a1000030-%'
    OR bid_no IN ('BID-DEMO-004-OLD', 'BID-DEMO-004-A1', 'BID-DEMO-004-A2', 'BID-DEMO-SS');

DELETE FROM purchase_package
 WHERE id::text LIKE 'a1000030-%'
    OR package_no IN ('PKG-DEMO-004', 'PKG-DEMO-004-OLD', 'PKG-DEMO-SS', 'PKG-DEMO-SUSP');

DELETE FROM purchase_plan_item
 WHERE id::text LIKE 'a1000030-%'
    OR plan_id IN (
         SELECT id FROM purchase_plan
          WHERE plan_code IN ('PP-DEMO-HIST-SUSP', 'PP-DEMO-HIST-VOID', 'PP-DEMO-HIST-SS')
       );

DELETE FROM purchase_plan
 WHERE id::text LIKE 'a1000030-%'
    OR plan_code IN ('PP-DEMO-HIST-SUSP', 'PP-DEMO-HIST-VOID', 'PP-DEMO-HIST-SS');

DELETE FROM purchase_biz_attempt
 WHERE id::text LIKE 'a1000030-%'
    OR chain_id IN (
         SELECT id FROM purchase_biz_chain
          WHERE chain_no IN ('CH-DEMO-SUSP', 'CH-DEMO-SS')
       );

DELETE FROM purchase_biz_chain
 WHERE id::text LIKE 'a1000030-%'
    OR chain_no IN ('CH-DEMO-SUSP', 'CH-DEMO-SS');

-- 先清设备子表，避免 DELETE medical_device 撞 FK（归属/位置/生命周期关联等）
DELETE FROM device_ownership_period
 WHERE device_id = 'a1000030-0000-4000-8000-000000000060'::uuid
    OR device_id IN (
         SELECT id FROM medical_device
          WHERE device_code = 'DEMO-HIST-005' AND id::text LIKE 'a1000030-%'
       );

DELETE FROM device_location_period
 WHERE device_id = 'a1000030-0000-4000-8000-000000000060'::uuid
    OR device_id IN (
         SELECT id FROM medical_device
          WHERE device_code = 'DEMO-HIST-005' AND id::text LIKE 'a1000030-%'
       );

DELETE FROM device_lifecycle_link
 WHERE device_id = 'a1000030-0000-4000-8000-000000000060'::uuid
    OR device_id IN (
         SELECT id FROM medical_device
          WHERE device_code = 'DEMO-HIST-005' AND id::text LIKE 'a1000030-%'
       );

DELETE FROM medical_device
 WHERE id = 'a1000030-0000-4000-8000-000000000060'::uuid
    OR (device_code = 'DEMO-HIST-005' AND id::text LIKE 'a1000030-%');

-- H0) 增强 PP-DEMO-LC-004 头字段 + AST-LC 会签进程途径/结果
UPDATE purchase_plan p SET
  fill_date = COALESCE(p.fill_date, '2025-03-01'::date),
  submit_status = 'submitted',
  accept_status = 'accepted',
  accepted_at = '2025-03-05 09:00:00+08'::timestamptz,
  accepted_by_name = COALESCE(NULLIF(TRIM(p.accepted_by_name), ''), '演示装备受理人'),
  purchase_phase = 'closed',
  suspend_status = COALESCE(NULLIF(TRIM(p.suspend_status), ''), 'none'),
  void_status = COALESCE(NULLIF(TRIM(p.void_status), ''), 'normal'),
  create_channel = COALESCE(NULLIF(TRIM(p.create_channel), ''), 'web'),
  created_at = '2025-03-01 09:00:00+08'::timestamptz,
  created_by_name = COALESCE(NULLIF(TRIM(p.created_by_name), ''), '演示种子'),
  updated_at = CURRENT_TIMESTAMP
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0;

UPDATE biz_manual_audit_process SET
  audit_result = COALESCE(NULLIF(TRIM(audit_result), ''), 'passed'),
  create_channel = COALESCE(NULLIF(TRIM(create_channel), ''), 'web'),
  confirm_channel = COALESCE(NULLIF(TRIM(confirm_channel), ''), 'web'),
  updated_at = CURRENT_TIMESTAMP
WHERE id IN (
  'a1000020-0000-4000-8000-000000000012'::uuid,
  'a1000020-0000-4000-8000-000000000013'::uuid,
  'a1000020-0000-4000-8000-000000000014'::uuid
);

-- 打回前草稿意见进程（confirm=draft，不进历程主轴；UUID 勿与 Doc 冲突）
INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, audit_result, confirm_status, confirmed_at, confirmed_by_name,
    is_deleted, created_by_name, create_channel, confirm_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-00000000002a'::uuid,
       'purchase_plan', p.id, p.plan_code,
       '科室主任', '演示主任',
       '2025-03-03 13:50:00+08'::timestamptz,
       '打回前草稿意见（中止后清空）',
       'record_only', 'draft', NULL, NULL,
       0, '演示种子', 'web', NULL,
       '2025-03-03 13:50:00+08'::timestamptz
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
LIMIT 1;

-- H1) 旧组包（流标后作废）+ 新组包锁定 + 明细
INSERT INTO purchase_package (
    id, package_no, title, package_lock_status, self_check_status,
    suspend_status, void_status, chain_id, chain_no, dept_id, dept_name, remark,
    locked_at, locked_by_name, is_deleted, created_by_name, create_channel, void_channel, lock_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-000000000001'::uuid,
       'PKG-DEMO-004-OLD', '麻醉机组包（旧·流标后作废）',
       'locked', 'passed', 'none', 'voided',
       c.id, c.chain_no, p.dept_id, COALESCE(dept.dept_name, '演示科室'),
       '旧采购意向，流标后作废并保留追溯',
       '2025-04-02 11:00:00+08'::timestamptz, '演示种子',
       0, '演示种子', 'web', 'web', 'web', '2025-04-01 10:30:00+08'::timestamptz
FROM purchase_plan p
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-004-OLD' AND COALESCE(c.is_deleted, 0) = 0
LEFT JOIN department dept ON dept.id = p.dept_id
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_package WHERE id = 'a1000030-0000-4000-8000-000000000001'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_package WHERE package_no = 'PKG-DEMO-004-OLD' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO purchase_package_item (
    id, package_id, package_no, sort_order, plan_id, plan_code, plan_item_id,
    order_no, device_name, specification, quantity, unit_price, dept_id, dept_name,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000030-0000-4000-8000-000000000004'::uuid,
       pkg.id, pkg.package_no, 1, p.id, p.plan_code, i.id,
       i.order_no, i.device_name, i.specification, i.quantity, i.estimated_price,
       p.dept_id, COALESCE(dept.dept_name, '演示科室'),
       0, '演示种子', 'web'
FROM purchase_package pkg
JOIN purchase_plan p ON p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
JOIN purchase_unit_slot s ON s.chain_no = 'CH-DEMO-004-OLD' AND COALESCE(s.is_deleted, 0) = 0
JOIN purchase_plan_item i ON i.id = s.plan_item_id AND COALESCE(i.is_deleted, 0) = 0
LEFT JOIN department dept ON dept.id = p.dept_id
WHERE pkg.package_no = 'PKG-DEMO-004-OLD' AND COALESCE(pkg.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_package_item WHERE id = 'a1000030-0000-4000-8000-000000000004'::uuid)
LIMIT 1;

UPDATE purchase_package_item i
SET plan_item_id = s.plan_item_id
FROM purchase_unit_slot s
WHERE i.id = 'a1000030-0000-4000-8000-000000000004'::uuid
  AND s.chain_no = 'CH-DEMO-004-OLD'
  AND COALESCE(s.is_deleted, 0) = 0
  AND COALESCE(i.is_deleted, 0) = 0;

INSERT INTO purchase_bid (
    id, bid_no, title, package_id, package_no, purchase_method,
    bid_publish_status, bid_exec_status, self_check_status, suspend_status, void_status,
    chain_id, chain_no, attempt_id, attempt_no, dept_id, dept_name, remark,
    published_at, published_by_name, is_deleted, created_by_name,
    create_channel, publish_channel, void_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-000000000012'::uuid,
       'BID-DEMO-004-OLD', '麻醉机公开招标（旧链流标）',
       pkg.id, pkg.package_no, 'public_bidding',
       'published', 'evaluating', 'passed', 'none', 'voided',
       c.id, c.chain_no, a.id, a.attempt_no, pkg.dept_id, pkg.dept_name,
       '旧采购意向第一轮招标流标后作废',
       '2025-04-06 10:00:00+08'::timestamptz, '演示种子',
       0, '演示种子', 'web', 'web', 'web', '2025-04-05 10:00:00+08'::timestamptz
FROM purchase_package pkg
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-004-OLD' AND COALESCE(c.is_deleted, 0) = 0
JOIN purchase_biz_attempt a ON a.id = 'a1000020-0000-4000-8000-000000000021'::uuid
WHERE pkg.package_no = 'PKG-DEMO-004-OLD' AND COALESCE(pkg.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_bid WHERE bid_no = 'BID-DEMO-004-OLD' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO purchase_package (
    id, package_no, title, package_lock_status, self_check_status,
    suspend_status, void_status, chain_id, chain_no, dept_id, dept_name, remark,
    locked_at, locked_by_name, is_deleted, created_by_name, create_channel, lock_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-000000000002'::uuid,
       'PKG-DEMO-004', '麻醉机组包（新·有效）',
       'locked', 'passed', 'none', 'normal',
       c.id, c.chain_no, p.dept_id, COALESCE(dept.dept_name, '演示科室'),
       '重新组包后已锁定',
       '2025-05-02 11:00:00+08'::timestamptz, '演示种子',
       0, '演示种子', 'web', 'web', '2025-05-01 11:00:00+08'::timestamptz
FROM purchase_plan p
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-004' AND COALESCE(c.is_deleted, 0) = 0
LEFT JOIN department dept ON dept.id = p.dept_id
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_package WHERE id = 'a1000030-0000-4000-8000-000000000002'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_package WHERE package_no = 'PKG-DEMO-004' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO purchase_package_item (
    id, package_id, package_no, sort_order, plan_id, plan_code, plan_item_id,
    order_no, device_name, specification, quantity, unit_price, dept_id, dept_name,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000030-0000-4000-8000-000000000003'::uuid,
       pkg.id, pkg.package_no, 1, p.id, p.plan_code, i.id,
       i.order_no, i.device_name, i.specification, i.quantity, i.estimated_price,
       p.dept_id, COALESCE(dept.dept_name, '演示科室'),
       0, '演示种子', 'web'
FROM purchase_package pkg
JOIN purchase_plan p ON p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
JOIN purchase_unit_slot s ON s.chain_no = 'CH-DEMO-004' AND COALESCE(s.is_deleted, 0) = 0
JOIN purchase_plan_item i ON i.id = s.plan_item_id AND COALESCE(i.is_deleted, 0) = 0
LEFT JOIN department dept ON dept.id = p.dept_id
WHERE pkg.package_no = 'PKG-DEMO-004' AND COALESCE(pkg.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_package_item WHERE id = 'a1000030-0000-4000-8000-000000000003'::uuid)
LIMIT 1;

UPDATE purchase_package_item i
SET plan_item_id = s.plan_item_id
FROM purchase_unit_slot s
WHERE i.id = 'a1000030-0000-4000-8000-000000000003'::uuid
  AND s.chain_no = 'CH-DEMO-004'
  AND COALESCE(s.is_deleted, 0) = 0
  AND COALESCE(i.is_deleted, 0) = 0;

-- H2) 标包：旧流标 Attempt + 新链开评定标
INSERT INTO purchase_bid (
    id, bid_no, title, package_id, package_no, purchase_method,
    bid_publish_status, bid_exec_status, self_check_status, suspend_status, void_status,
    chain_id, chain_no, attempt_id, attempt_no, dept_id, dept_name, remark,
    published_at, published_by_name, is_deleted, created_by_name,
    create_channel, publish_channel, void_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-000000000010'::uuid,
       'BID-DEMO-004-A1', '麻醉机公开招标（流标）',
       pkg.id, pkg.package_no, 'public_bidding',
       'published', 'evaluating', 'passed', 'none', 'voided',
       c.id, c.chain_no, a.id, a.attempt_no, pkg.dept_id, pkg.dept_name,
       '第一轮招标流标后作废标包',
       '2025-05-06 10:00:00+08'::timestamptz, '演示种子',
       0, '演示种子', 'web', 'web', 'web', '2025-05-05 10:00:00+08'::timestamptz
FROM purchase_package pkg
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-004' AND COALESCE(c.is_deleted, 0) = 0
JOIN purchase_biz_attempt a ON a.id = 'a1000020-0000-4000-8000-000000000031'::uuid
WHERE pkg.package_no = 'PKG-DEMO-004' AND COALESCE(pkg.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_bid WHERE id = 'a1000030-0000-4000-8000-000000000010'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_bid WHERE bid_no = 'BID-DEMO-004-A1' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO purchase_bid (
    id, bid_no, title, package_id, package_no, purchase_method,
    bid_publish_status, bid_exec_status, self_check_status, suspend_status, void_status,
    chain_id, chain_no, attempt_id, attempt_no, dept_id, dept_name, remark,
    published_at, published_by_name, is_deleted, created_by_name,
    create_channel, publish_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-000000000011'::uuid,
       'BID-DEMO-004-A2', '麻醉机公开招标（定标）',
       pkg.id, pkg.package_no, 'public_bidding',
       'published', 'awarded', 'passed', 'none', 'normal',
       c.id, c.chain_no, a.id, a.attempt_no, pkg.dept_id, pkg.dept_name,
       '第二轮招标后定标',
       '2025-05-16 09:00:00+08'::timestamptz, '演示种子',
       0, '演示种子', 'web', 'web', '2025-05-15 09:30:00+08'::timestamptz
FROM purchase_package pkg
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-004' AND COALESCE(c.is_deleted, 0) = 0
JOIN purchase_biz_attempt a ON a.id = 'a1000020-0000-4000-8000-000000000032'::uuid
WHERE pkg.package_no = 'PKG-DEMO-004' AND COALESCE(pkg.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_bid WHERE id = 'a1000030-0000-4000-8000-000000000011'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_bid WHERE bid_no = 'BID-DEMO-004-A2' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

UPDATE purchase_contract ct
SET bid_id = b.id,
    contract_effect_status = 'effective',
    -- 草案日起点早于送签/盖章/生效，避免「草案日=付款日」观感跳步
    created_at = LEAST(ct.created_at, '2025-05-20 09:00:00+08'::timestamptz),
    sign_date = COALESCE(ct.sign_date, '2025-06-01'::date),
    updated_at = CURRENT_TIMESTAMP
FROM purchase_bid b
WHERE ct.contract_code = 'CT-DEMO-004' AND COALESCE(ct.is_deleted, 0) = 0
  AND b.bid_no = 'BID-DEMO-004-A2' AND COALESCE(b.is_deleted, 0) = 0;

-- H3) 验收双形态：不合格到货单 + 终验办结单（multi_stage 串联）
UPDATE purchase_acceptance ac SET
  acceptance_structure = 'multi_stage',
  accept_kind = 'final',
  accept_stage = 'final',
  acceptance_close_status = 'closed',
  acceptance_result = COALESCE(NULLIF(TRIM(ac.acceptance_result), ''), 'passed'),
  closed_at = COALESCE(ac.closed_at, ac.approved_at),
  closed_by_name = COALESCE(NULLIF(TRIM(ac.closed_by_name), ''), ac.approved_by_name),
  create_channel = COALESCE(NULLIF(TRIM(ac.create_channel), ''), 'web'),
  updated_at = CURRENT_TIMESTAMP
WHERE ac.acceptance_no = 'AC-DEMO-004' AND COALESCE(ac.is_deleted, 0) = 0;

INSERT INTO purchase_acceptance (
    id, acceptance_no, contract_id, acceptance_date, acceptance_status, acceptance_result,
    acceptance_structure, accept_kind, accept_stage, acceptance_close_status,
    origin_acceptance_id, quality_check_passed, installation_completed, approval_status,
    business_chain_no, rectify_count, rectify_note,
    is_deleted, created_by_name, create_channel, created_at, approved_by_name, approved_at,
    closed_at, closed_by_name
)
SELECT 'a1000030-0000-4000-8000-000000000020'::uuid,
       'AC-DEMO-004-ARRIVE', ct.id, '2025-07-01'::date, 'failed', 'failed',
       'multi_stage', 'arrival', 'arrival', 'closed',
       NULL, false, false, 'approved',
       'CH-DEMO-004', 1, '到货外观破损，整改后再验',
       0, '演示种子', 'web', '2025-07-01 10:00:00+08'::timestamptz,
       '演示装备审核人', '2025-07-01 16:00:00+08'::timestamptz,
       '2025-07-01 16:00:00+08'::timestamptz, '演示装备审核人'
FROM purchase_contract ct
WHERE ct.contract_code = 'CT-DEMO-004' AND COALESCE(ct.is_deleted, 0) = 0
LIMIT 1;

UPDATE purchase_acceptance ac SET
  origin_acceptance_id = src.id,
  updated_at = CURRENT_TIMESTAMP
FROM purchase_acceptance src
WHERE ac.acceptance_no = 'AC-DEMO-004' AND COALESCE(ac.is_deleted, 0) = 0
  AND src.acceptance_no = 'AC-DEMO-004-ARRIVE' AND COALESCE(src.is_deleted, 0) = 0
  AND (ac.origin_acceptance_id IS NULL OR ac.origin_acceptance_id IS DISTINCT FROM src.id);

-- H4) LC-004 申请域 Doc：
-- 草稿→提交→撤回→回草稿→再提交→打回→回草稿→再提交→受理→会签×3→完成→确认→阶段
-- （打回/撤回后必须回草稿并再次提交，禁止旁路直达受理；撤回与打回之间亦须有提交）
INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_plan', p.id, p.plan_code, v.etype, 'web', v.opname, v.remark, v.at,
       'realtime', 'confirmed', v.at, v.opname, v.at, v.opname, v.at, v.opname
FROM purchase_plan p
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-000000000030'::uuid, 'created', '演示种子', '2025-03-01 09:00:00+08'::timestamptz, '创建申请草稿'),
  ('a1000030-0000-4000-8000-000000000031'::uuid, 'submit', '演示种子', '2025-03-02 10:00:00+08'::timestamptz, '首次提交申请'),
  ('a1000030-0000-4000-8000-00000000002e'::uuid, 'withdraw', '演示种子', '2025-03-02 16:00:00+08'::timestamptz, '撤回申请（回草稿）'),
  ('a1000030-0000-4000-8000-00000000002d'::uuid, 'draft', '演示种子', '2025-03-03 09:00:00+08'::timestamptz, '撤回后补正草稿'),
  ('a1000030-0000-4000-8000-00000000002c'::uuid, 'resubmit', '演示种子', '2025-03-03 11:00:00+08'::timestamptz, '撤回后再次提交'),
  ('a1000030-0000-4000-8000-000000000032'::uuid, 'return', '演示装备受理人', '2025-03-03 14:00:00+08'::timestamptz, '打回：参数说明不足，退回科室补正'),
  ('a1000030-0000-4000-8000-00000000002b'::uuid, 'draft', '演示种子', '2025-03-03 14:20:00+08'::timestamptz, '打回后回草稿补正'),
  ('a1000030-0000-4000-8000-000000000033'::uuid, 'resubmit', '演示种子', '2025-03-04 10:30:00+08'::timestamptz, '打回补正后再次提交'),
  ('a1000030-0000-4000-8000-000000000034'::uuid, 'accept', '演示装备受理人', '2025-03-05 09:00:00+08'::timestamptz, '受理（再提交后方可受理）'),
  ('a1000030-0000-4000-8000-000000000035'::uuid, 'manual_audit_confirm', '演示主任', '2025-03-10 09:10:00+08'::timestamptz, '会签确认 · 科室主任 · 结果：通过'),
  ('a1000030-0000-4000-8000-000000000036'::uuid, 'manual_audit_confirm', '演示装备审核人', '2025-03-15 11:10:00+08'::timestamptz, '会签确认 · 装备部 · 结果：通过'),
  ('a1000030-0000-4000-8000-000000000037'::uuid, 'manual_audit_confirm', '演示分管院长', '2025-03-20 15:40:00+08'::timestamptz, '会签确认 · 分管院长 · 结果：通过'),
  ('a1000030-0000-4000-8000-000000000038'::uuid, 'audit_complete', '演示分管院长', '2025-03-20 16:00:00+08'::timestamptz, '审核完成'),
  ('a1000030-0000-4000-8000-000000000039'::uuid, 'confirm', '演示种子', '2025-03-20 16:30:00+08'::timestamptz, '单据确认'),
  ('a1000030-0000-4000-8000-00000000003a'::uuid, 'phase_packaged', '演示种子', '2025-05-02 11:00:00+08'::timestamptz, '进入组包（新链锁定）'),
  ('a1000030-0000-4000-8000-00000000003b'::uuid, 'phase_bidding', '演示种子', '2025-05-16 09:00:00+08'::timestamptz, '进入招标（再招）'),
  ('a1000030-0000-4000-8000-00000000003c'::uuid, 'phase_awarded', '演示种子', '2025-05-18 16:00:00+08'::timestamptz, '已定标'),
  ('a1000030-0000-4000-8000-00000000003d'::uuid, 'phase_contracted', '演示种子', '2025-06-01 10:00:00+08'::timestamptz, '已签合同'),
  ('a1000030-0000-4000-8000-00000000003e'::uuid, 'phase_accepting', '演示种子', '2025-07-01 10:00:00+08'::timestamptz, '验收中（到货不合格）'),
  ('a1000030-0000-4000-8000-00000000003f'::uuid, 'phase_closed', '演示种子', '2025-07-20 10:00:00+08'::timestamptz, '采购闭环·入库')
) AS v(id, etype, opname, at, remark)
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0;

-- 打回清待审：仅保留草稿进程（confirm=draft）；不再写 manual_audit_abort 进历程主轴

INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_package', pkg.id, pkg.package_no, v.etype, 'web', '演示种子', v.remark, v.at,
       'realtime', 'confirmed', v.at, '演示种子', v.at, '演示种子', v.at, '演示种子'
FROM purchase_package pkg
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-000000000040'::uuid, 'self_check_submit', '2025-04-02 10:00:00+08'::timestamptz, '旧组包提交办内自查'),
  ('a1000030-0000-4000-8000-000000000041'::uuid, 'self_check_pass', '2025-04-02 10:30:00+08'::timestamptz, '旧组包办内自查通过'),
  ('a1000030-0000-4000-8000-000000000042'::uuid, 'package_lock', '2025-04-02 11:00:00+08'::timestamptz, '旧组包锁定'),
  ('a1000030-0000-4000-8000-000000000043'::uuid, 'void', '2025-04-20 18:10:00+08'::timestamptz, '旧组包随流标作废')
) AS v(id, etype, at, remark)
WHERE pkg.package_no = 'PKG-DEMO-004-OLD' AND COALESCE(pkg.is_deleted, 0) = 0;

INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_package', pkg.id, pkg.package_no, v.etype, 'web', '演示种子', v.remark, v.at,
       'realtime', 'confirmed', v.at, '演示种子', v.at, '演示种子', v.at, '演示种子'
FROM purchase_package pkg
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-000000000044'::uuid, 'self_check_submit', '2025-05-02 10:00:00+08'::timestamptz, '新组包提交办内自查'),
  ('a1000030-0000-4000-8000-000000000045'::uuid, 'self_check_pass', '2025-05-02 10:30:00+08'::timestamptz, '新组包办内自查通过'),
  ('a1000030-0000-4000-8000-000000000046'::uuid, 'package_lock', '2025-05-02 11:00:00+08'::timestamptz, '新组包锁定')
) AS v(id, etype, at, remark)
WHERE pkg.package_no = 'PKG-DEMO-004' AND COALESCE(pkg.is_deleted, 0) = 0;

INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_bid', b.id, b.bid_no, v.etype, 'web', '演示种子', v.remark, v.at,
       'realtime', 'confirmed', v.at, '演示种子', v.at, '演示种子', v.at, '演示种子'
FROM purchase_bid b
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-00000000004e'::uuid, 'BID-DEMO-004-OLD', 'self_check_pass', '2025-04-05 16:00:00+08'::timestamptz, '旧链标包办内自查通过'),
  ('a1000030-0000-4000-8000-00000000004f'::uuid, 'BID-DEMO-004-OLD', 'bid_publish', '2025-04-06 10:00:00+08'::timestamptz, '旧链标包发布'),
  ('a1000030-0000-4000-8000-000000000050'::uuid, 'BID-DEMO-004-OLD', 'bid_open', '2025-04-10 09:00:00+08'::timestamptz, '旧链开标'),
  ('a1000030-0000-4000-8000-000000000051'::uuid, 'BID-DEMO-004-OLD', 'bid_eval', '2025-04-12 14:00:00+08'::timestamptz, '旧链评标'),
  ('a1000030-0000-4000-8000-000000000052'::uuid, 'BID-DEMO-004-OLD', 'void', '2025-04-20 18:00:00+08'::timestamptz, '旧链流标作废'),
  ('a1000030-0000-4000-8000-000000000053'::uuid, 'BID-DEMO-004-A1', 'self_check_pass', '2025-05-05 16:00:00+08'::timestamptz, 'A1 办内自查通过'),
  ('a1000030-0000-4000-8000-000000000054'::uuid, 'BID-DEMO-004-A1', 'bid_publish', '2025-05-06 10:00:00+08'::timestamptz, '标包发布（后流标）'),
  ('a1000030-0000-4000-8000-000000000055'::uuid, 'BID-DEMO-004-A1', 'bid_open', '2025-05-08 09:00:00+08'::timestamptz, 'A1 开标'),
  ('a1000030-0000-4000-8000-000000000056'::uuid, 'BID-DEMO-004-A1', 'bid_eval', '2025-05-10 14:00:00+08'::timestamptz, 'A1 评标'),
  ('a1000030-0000-4000-8000-000000000057'::uuid, 'BID-DEMO-004-A1', 'void', '2025-05-12 18:00:00+08'::timestamptz, '流标后作废标包'),
  ('a1000030-0000-4000-8000-000000000058'::uuid, 'BID-DEMO-004-A2', 'self_check_pass', '2025-05-15 16:00:00+08'::timestamptz, 'A2 办内自查通过'),
  ('a1000030-0000-4000-8000-0000000000f1'::uuid, 'BID-DEMO-004-A2', 'bid_pre', '2025-05-15 17:00:00+08'::timestamptz, '招标前（待发布）'),
  ('a1000030-0000-4000-8000-000000000059'::uuid, 'BID-DEMO-004-A2', 'bid_publish', '2025-05-16 09:00:00+08'::timestamptz, '再招发布'),
  ('a1000030-0000-4000-8000-0000000000f2'::uuid, 'BID-DEMO-004-A2', 'bid_ing', '2025-05-16 10:00:00+08'::timestamptz, '招标中'),
  ('a1000030-0000-4000-8000-0000000000f3'::uuid, 'BID-DEMO-004-A2', 'bid_done', '2025-05-17 08:00:00+08'::timestamptz, '招标完成（进入开标）'),
  ('a1000030-0000-4000-8000-00000000005a'::uuid, 'BID-DEMO-004-A2', 'bid_open', '2025-05-17 09:00:00+08'::timestamptz, '开标'),
  ('a1000030-0000-4000-8000-00000000005b'::uuid, 'BID-DEMO-004-A2', 'bid_eval', '2025-05-17 14:00:00+08'::timestamptz, '评标'),
  ('a1000030-0000-4000-8000-00000000005c'::uuid, 'BID-DEMO-004-A2', 'phase_award', '2025-05-18 16:00:00+08'::timestamptz, '定标')
) AS v(id, bno, etype, at, remark)
WHERE b.bid_no = v.bno AND COALESCE(b.is_deleted, 0) = 0;

-- H4b) 合同 CT-DEMO-004 Doc：草案→自查→退回(回跳)→再自查→送签→盖章→生效
-- 禁止无中间节点时投影单点「草案」直连付款
INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_contract', ct.id, ct.contract_code, v.etype, 'web', v.opname, v.remark, v.at,
       'realtime', 'confirmed', v.at, v.opname, v.at, v.opname, v.at, v.opname
FROM purchase_contract ct
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-0000000000e1'::uuid, 'created', '演示种子', '2025-05-20 09:00:00+08'::timestamptz, '合同草案'),
  ('a1000030-0000-4000-8000-0000000000e2'::uuid, 'self_check_submit', '演示种子', '2025-05-22 10:00:00+08'::timestamptz, '合同自查提交'),
  ('a1000030-0000-4000-8000-0000000000e3'::uuid, 'self_check_return', '演示装备审核人', '2025-05-22 16:00:00+08'::timestamptz, '合同自查退回：价款条款需补正'),
  ('a1000030-0000-4000-8000-0000000000e4'::uuid, 'self_check_submit', '演示种子', '2025-05-26 10:00:00+08'::timestamptz, '合同自查再提交'),
  ('a1000030-0000-4000-8000-0000000000e5'::uuid, 'self_check_pass', '演示装备审核人', '2025-05-26 15:00:00+08'::timestamptz, '合同自查通过'),
  ('a1000030-0000-4000-8000-0000000000e6'::uuid, 'contract_sign', '演示种子', '2025-05-28 10:00:00+08'::timestamptz, '送签'),
  ('a1000030-0000-4000-8000-0000000000e7'::uuid, 'contract_seal', '演示法务', '2025-05-30 15:00:00+08'::timestamptz, '盖章'),
  ('a1000030-0000-4000-8000-0000000000e8'::uuid, 'contract_effect', '演示种子', '2025-06-01 10:00:00+08'::timestamptz, '合同生效')
) AS v(id, etype, opname, at, remark)
WHERE ct.contract_code = 'CT-DEMO-004' AND COALESCE(ct.is_deleted, 0) = 0;

-- H4c) 到货不合格单 Doc：前→中→完成(失败)（AST-LC-DURATION-01）
INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_acceptance', ac.id, ac.acceptance_no, v.etype, 'web', v.opname, v.remark, v.at,
       'realtime', 'confirmed', v.at, v.opname, v.at, v.opname, v.at, v.opname
FROM purchase_acceptance ac
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-0000000000f4'::uuid, 'arrive_pre', '演示验收组', '2025-06-30 16:00:00+08'::timestamptz, '到货初验前'),
  ('a1000030-0000-4000-8000-0000000000f5'::uuid, 'arrive_ing', '演示验收组', '2025-07-01 08:00:00+08'::timestamptz, '到货初验中'),
  ('a1000030-0000-4000-8000-0000000000e9'::uuid, 'arrive_fail', '演示验收组', '2025-07-01 10:00:00+08'::timestamptz, '到货初验完成：外观破损不合格')
) AS v(id, etype, opname, at, remark)
WHERE ac.acceptance_no = 'AC-DEMO-004-ARRIVE' AND COALESCE(ac.is_deleted, 0) = 0;

-- H4d) 终验单 Doc：持续态前/中/完成 + 试运行失败回跳后再试（AST-LC-DURATION-01）
INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_acceptance', ac.id, ac.acceptance_no, v.etype, 'web', v.opname, v.remark, v.at,
       'realtime', 'confirmed', v.at, v.opname, v.at, v.opname, v.at, v.opname
FROM purchase_acceptance ac
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-0000000000f6'::uuid, 'arrive_pre', '演示验收组', '2025-07-07 16:00:00+08'::timestamptz, '到货初验前（整改后再验）'),
  ('a1000030-0000-4000-8000-0000000000f7'::uuid, 'arrive_ing', '演示验收组', '2025-07-08 08:00:00+08'::timestamptz, '到货初验中'),
  ('a1000030-0000-4000-8000-0000000000ea'::uuid, 'arrive', '演示验收组', '2025-07-08 09:00:00+08'::timestamptz, '到货初验完成'),
  ('a1000030-0000-4000-8000-0000000000eb'::uuid, 'unpack', '演示验收组', '2025-07-08 14:00:00+08'::timestamptz, '开箱'),
  ('a1000030-0000-4000-8000-0000000000f8'::uuid, 'install_pre', '演示验收组', '2025-07-08 16:00:00+08'::timestamptz, '安装前'),
  ('a1000030-0000-4000-8000-0000000000f9'::uuid, 'install_ing', '演示验收组', '2025-07-09 08:00:00+08'::timestamptz, '安装中'),
  ('a1000030-0000-4000-8000-0000000000ec'::uuid, 'install', '演示验收组', '2025-07-09 10:00:00+08'::timestamptz, '安装完成'),
  ('a1000030-0000-4000-8000-0000000000fa'::uuid, 'trial_pre', '演示验收组', '2025-07-09 14:00:00+08'::timestamptz, '试运行前'),
  ('a1000030-0000-4000-8000-0000000000fb'::uuid, 'trial_ing', '演示验收组', '2025-07-10 09:00:00+08'::timestamptz, '试运行中'),
  ('a1000030-0000-4000-8000-0000000000ed'::uuid, 'trial_fail', '演示验收组', '2025-07-10 16:00:00+08'::timestamptz, '试运行完成：气路报警异常不合格'),
  ('a1000030-0000-4000-8000-0000000000fc'::uuid, 'trial_pre', '演示验收组', '2025-07-11 09:00:00+08'::timestamptz, '试运行前（整改后再试）'),
  ('a1000030-0000-4000-8000-0000000000fd'::uuid, 'trial_ing', '演示验收组', '2025-07-12 08:00:00+08'::timestamptz, '试运行中'),
  ('a1000030-0000-4000-8000-0000000000ee'::uuid, 'trial', '演示验收组', '2025-07-12 10:00:00+08'::timestamptz, '试运行完成'),
  ('a1000030-0000-4000-8000-0000000000ef'::uuid, 'train', '演示验收组', '2025-07-14 09:00:00+08'::timestamptz, '培训'),
  ('a1000030-0000-4000-8000-0000000000f0'::uuid, 'final', '演示装备审核人', '2025-07-15 10:00:00+08'::timestamptz, '终验')
) AS v(id, etype, opname, at, remark)
WHERE ac.acceptance_no = 'AC-DEMO-004' AND COALESCE(ac.is_deleted, 0) = 0;

-- H5) 挂起分支：申请受理后挂起 → 恢复 → 会签×3（途径 + Doc + 进程）
INSERT INTO medical_device (
    id, device_code, device_name, brand, model, device_status, is_active, is_deleted,
    campus_id, dept_id, specification, serial_number, original_value, net_value, enable_date
)
SELECT 'a1000030-0000-4000-8000-000000000060'::uuid,
       'DEMO-HIST-005', '演示挂起链设备（监护仪）', 'DemoMon', 'DM-500',
       'in_use', true, 0,
       (SELECT id FROM campus WHERE campus_code = 'A' LIMIT 1),
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1),
       '床旁监护', 'SN-DEMO-005', 120000.00, 110000.00, '2025-10-01'::date
WHERE NOT EXISTS (SELECT 1 FROM medical_device WHERE device_code = 'DEMO-HIST-005' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO purchase_plan (
    id, plan_code, plan_year, campus_id, dept_id, applicant_name,
    total_budget, justification, approval_status, approved_by_name, approved_at,
    apply_confirm_status, confirmed_at, confirmed_by_name,
    submit_status, accept_status, accepted_at, accepted_by_name,
    suspend_status, suspended_at, suspended_by_name, suspend_reason, suspend_channel,
    void_status, purchase_phase, remark, plan_type, device_name, brand, model, quantity, unit_budget_price,
    fill_date, business_chain_no, is_active, is_deleted, create_channel, created_at, created_by_name
)
SELECT 'a1000030-0000-4000-8000-000000000061'::uuid,
       'PP-DEMO-HIST-SUSP', 2025,
       (SELECT id FROM campus WHERE campus_code = 'A' LIMIT 1),
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1),
       '演示种子',
       120000.00, '监护仪更新（挂起恢复演示）', 'approved',
       '演示分管院长', '2025-04-20 16:00:00+08'::timestamptz,
       'confirmed', '2025-04-20 16:30:00+08'::timestamptz, '演示种子',
       'submitted', 'accepted', '2025-04-05 09:00:00+08'::timestamptz, '演示装备受理人',
       'none', '2025-04-08 10:00:00+08'::timestamptz, '演示种子', '预算待追加，临时挂起', 'web',
       'normal', 'none',
       '受理后挂起再恢复', 'annual', '监护仪', 'DemoMon', 'DM-500', 1, 120000.00,
       '2025-04-01'::date, 'CH-DEMO-SUSP', true, 0, 'web',
       '2025-04-01 09:00:00+08'::timestamptz, '演示种子';

INSERT INTO purchase_plan_item (
    id, plan_id, device_name, quantity, estimated_price, total_price,
    specification, brand_intent, priority, is_deleted, created_by_name, create_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-000000000062'::uuid, p.id,
       '监护仪', 1, 120000.00, 120000.00, 'DM-500', 'DemoMon', 1, 0, '演示种子', 'web',
       '2025-04-01 09:10:00+08'::timestamptz
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-HIST-SUSP' AND COALESCE(p.is_deleted, 0) = 0
LIMIT 1;

INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, audit_result, confirm_status, confirmed_at, confirmed_by_name,
    is_deleted, created_by_name, create_channel, confirm_channel, created_at
)
SELECT v.id, 'purchase_plan', p.id, p.plan_code, v.lvl, v.aname,
       v.sat, v.op, 'passed', 'confirmed', v.sat + INTERVAL '15 minutes', '演示种子',
       0, '演示种子', 'web', 'web', v.sat
FROM purchase_plan p
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-000000000063'::uuid, '科室主任', '演示主任', '2025-04-12 09:00:00+08'::timestamptz, '挂起恢复后科室通过'),
  ('a1000030-0000-4000-8000-000000000064'::uuid, '装备部', '演示装备审核人', '2025-04-15 11:00:00+08'::timestamptz, '预算追加后复核通过'),
  ('a1000030-0000-4000-8000-000000000065'::uuid, '分管院长', '演示分管院长', '2025-04-20 15:00:00+08'::timestamptz, '批准')
) AS v(id, lvl, aname, sat, op)
WHERE p.plan_code = 'PP-DEMO-HIST-SUSP' AND COALESCE(p.is_deleted, 0) = 0;

INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_plan', p.id, p.plan_code, v.etype, 'web', v.opname, v.remark, v.at,
       'realtime', 'confirmed', v.at, v.opname, v.at, v.opname, v.at, v.opname
FROM purchase_plan p
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-000000000070'::uuid, 'created', '演示种子', '2025-04-01 09:00:00+08'::timestamptz, '创建挂起演示申请草稿'),
  ('a1000030-0000-4000-8000-000000000071'::uuid, 'submit', '演示种子', '2025-04-02 10:00:00+08'::timestamptz, '提交'),
  ('a1000030-0000-4000-8000-000000000072'::uuid, 'accept', '演示装备受理人', '2025-04-05 09:00:00+08'::timestamptz, '受理'),
  ('a1000030-0000-4000-8000-000000000073'::uuid, 'suspend', '演示种子', '2025-04-08 10:00:00+08'::timestamptz, '挂起：预算待追加'),
  ('a1000030-0000-4000-8000-000000000074'::uuid, 'resume', '演示种子', '2025-04-11 09:00:00+08'::timestamptz, '恢复挂起'),
  ('a1000030-0000-4000-8000-000000000075'::uuid, 'manual_audit_confirm', '演示主任', '2025-04-12 09:15:00+08'::timestamptz, '会签确认 · 科室主任 · 结果：通过'),
  ('a1000030-0000-4000-8000-000000000076'::uuid, 'manual_audit_confirm', '演示装备审核人', '2025-04-15 11:15:00+08'::timestamptz, '会签确认 · 装备部 · 结果：通过'),
  ('a1000030-0000-4000-8000-000000000077'::uuid, 'manual_audit_confirm', '演示分管院长', '2025-04-20 15:15:00+08'::timestamptz, '会签确认 · 分管院长 · 结果：通过'),
  ('a1000030-0000-4000-8000-000000000078'::uuid, 'audit_complete', '演示分管院长', '2025-04-20 16:00:00+08'::timestamptz, '审核完成'),
  ('a1000030-0000-4000-8000-000000000079'::uuid, 'confirm', '演示种子', '2025-04-20 16:30:00+08'::timestamptz, '单据确认')
) AS v(id, etype, opname, at, remark)
WHERE p.plan_code = 'PP-DEMO-HIST-SUSP' AND COALESCE(p.is_deleted, 0) = 0;

-- H6) 作废分支：受理后作废（不进下游）
INSERT INTO purchase_plan (
    id, plan_code, plan_year, campus_id, dept_id, applicant_name,
    total_budget, justification, approval_status,
    submit_status, accept_status, accepted_at, accepted_by_name,
    void_status, voided_at, voided_by_name, void_channel,
    suspend_status, purchase_phase, apply_confirm_status,
    remark, plan_type, device_name, quantity, unit_budget_price,
    fill_date, is_active, is_deleted, create_channel, created_at, created_by_name
)
SELECT 'a1000030-0000-4000-8000-000000000080'::uuid,
       'PP-DEMO-HIST-VOID', 2025,
       (SELECT id FROM campus WHERE campus_code = 'A' LIMIT 1),
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1),
       '演示种子',
       50000.00, '作废演示：需求取消', 'draft',
       'submitted', 'accepted', '2025-05-02 09:00:00+08'::timestamptz, '演示装备受理人',
       'voided', '2025-05-06 14:00:00+08'::timestamptz, '演示种子', 'web',
       'none', 'none', 'draft',
       '受理后作废', 'annual', '输液泵', 2, 25000.00,
       '2025-05-01'::date, true, 0, 'web',
       '2025-05-01 09:00:00+08'::timestamptz, '演示种子';

INSERT INTO purchase_plan_item (
    id, plan_id, device_name, quantity, estimated_price, total_price, priority,
    is_deleted, created_by_name, create_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-000000000081'::uuid, p.id,
       '输液泵', 2, 25000.00, 50000.00, 1, 0, '演示种子', 'web',
       '2025-05-01 09:10:00+08'::timestamptz
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-HIST-VOID' AND COALESCE(p.is_deleted, 0) = 0
LIMIT 1;

INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_plan', p.id, p.plan_code, v.etype, 'web', v.opname, v.remark, v.at,
       'realtime', 'confirmed', v.at, v.opname, v.at, v.opname, v.at, v.opname
FROM purchase_plan p
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-000000000082'::uuid, 'created', '演示种子', '2025-05-01 09:00:00+08'::timestamptz, '创建作废演示草稿'),
  ('a1000030-0000-4000-8000-000000000083'::uuid, 'submit', '演示种子', '2025-05-01 10:00:00+08'::timestamptz, '提交'),
  ('a1000030-0000-4000-8000-000000000084'::uuid, 'accept', '演示装备受理人', '2025-05-02 09:00:00+08'::timestamptz, '受理'),
  ('a1000030-0000-4000-8000-000000000085'::uuid, 'void', '演示种子', '2025-05-06 14:00:00+08'::timestamptz, '作废：需求取消')
) AS v(id, etype, opname, at, remark)
WHERE p.plan_code = 'PP-DEMO-HIST-VOID' AND COALESCE(p.is_deleted, 0) = 0;

-- H7) 单一来源分支：申请→会签→组包→标包(single_source)→定标
INSERT INTO purchase_plan (
    id, plan_code, plan_year, campus_id, dept_id, applicant_name,
    total_budget, justification, approval_status, approved_by_name, approved_at,
    apply_confirm_status, confirmed_at, confirmed_by_name,
    submit_status, accept_status, accepted_at, accepted_by_name,
    void_status, suspend_status, purchase_phase,
    remark, plan_type, device_name, brand, model, quantity, unit_budget_price,
    fill_date, business_chain_no, is_active, is_deleted, create_channel, created_at, created_by_name
)
SELECT 'a1000030-0000-4000-8000-000000000090'::uuid,
       'PP-DEMO-HIST-SS', 2025,
       (SELECT id FROM campus WHERE campus_code = 'A' LIMIT 1),
       (SELECT id FROM department WHERE dept_code = '001' LIMIT 1),
       '演示种子',
       80000.00, '原厂专用耗材（单一来源演示）', 'approved',
       '演示分管院长', '2025-06-10 16:00:00+08'::timestamptz,
       'confirmed', '2025-06-10 16:30:00+08'::timestamptz, '演示种子',
       'submitted', 'accepted', '2025-06-02 09:00:00+08'::timestamptz, '演示装备受理人',
       'normal', 'none', 'awarded',
       '单一来源采购', 'annual', '高压注射器套装', 'DemoDSA', 'DSA-KIT', 1, 80000.00,
       '2025-06-01'::date, 'CH-DEMO-SS', true, 0, 'web',
       '2025-06-01 09:00:00+08'::timestamptz, '演示种子';

INSERT INTO purchase_plan_item (
    id, plan_id, device_name, quantity, estimated_price, total_price,
    specification, brand_intent, priority, is_deleted, created_by_name, create_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-000000000091'::uuid, p.id,
       '高压注射器套装', 1, 80000.00, 80000.00, 'DSA-KIT', 'DemoDSA', 1, 0, '演示种子', 'web',
       '2025-06-01 09:10:00+08'::timestamptz
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-HIST-SS' AND COALESCE(p.is_deleted, 0) = 0
LIMIT 1;

INSERT INTO biz_manual_audit_process (
    id, entity_type, entity_id, biz_no, audit_level, auditor_name,
    signed_at, opinion, audit_result, confirm_status, confirmed_at, confirmed_by_name,
    is_deleted, created_by_name, create_channel, confirm_channel, created_at
)
SELECT v.id, 'purchase_plan', p.id, p.plan_code, v.lvl, v.aname,
       v.sat, v.op, 'passed', 'confirmed', v.sat + INTERVAL '10 minutes', '演示种子',
       0, '演示种子', 'web', 'web', v.sat
FROM purchase_plan p
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-000000000097'::uuid, '科室主任', '演示主任', '2025-06-05 09:00:00+08'::timestamptz, '科室论证通过'),
  ('a1000030-0000-4000-8000-000000000098'::uuid, '装备部', '演示装备审核人', '2025-06-08 11:00:00+08'::timestamptz, '单一来源理由成立'),
  ('a1000030-0000-4000-8000-000000000099'::uuid, '分管院长', '演示分管院长', '2025-06-10 15:30:00+08'::timestamptz, '批准')
) AS v(id, lvl, aname, sat, op)
WHERE p.plan_code = 'PP-DEMO-HIST-SS' AND COALESCE(p.is_deleted, 0) = 0;

INSERT INTO purchase_biz_chain (
    id, chain_no, title, plan_id, dept_id, status, remark,
    is_deleted, created_by_name, create_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-000000000092'::uuid,
       'CH-DEMO-SS', '单一来源采购链（演示）',
       p.id, p.dept_id, 'active', '单一来源演示',
       0, '演示种子', 'web', '2025-06-12 10:00:00+08'::timestamptz
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-HIST-SS' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_chain WHERE id = 'a1000030-0000-4000-8000-000000000092'::uuid)
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_chain WHERE chain_no = 'CH-DEMO-SS' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO purchase_biz_attempt (
    id, chain_id, parent_attempt_id, attempt_no, fork_reason, status, result, remark,
    is_deleted, created_by_name, create_channel, created_at, updated_at
)
SELECT 'a1000030-0000-4000-8000-000000000093'::uuid, c.id, NULL, 1, 'initial',
       'open', 'passed', '单一来源谈判达成',
       0, '演示种子', 'web',
       '2025-06-12 10:00:00+08'::timestamptz, '2025-06-20 16:00:00+08'::timestamptz
FROM purchase_biz_chain c
WHERE c.chain_no = 'CH-DEMO-SS' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_attempt WHERE id = 'a1000030-0000-4000-8000-000000000093'::uuid)
LIMIT 1;

INSERT INTO purchase_package (
    id, package_no, title, package_lock_status, self_check_status,
    suspend_status, void_status, chain_id, chain_no, dept_id, dept_name, remark,
    locked_at, locked_by_name, is_deleted, created_by_name, create_channel, lock_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-000000000094'::uuid,
       'PKG-DEMO-SS', '单一来源组包',
       'locked', 'passed', 'none', 'normal',
       c.id, c.chain_no, p.dept_id, COALESCE(dept.dept_name, '演示科室'),
       '单一来源组包',
       '2025-06-13 11:00:00+08'::timestamptz, '演示种子',
       0, '演示种子', 'web', 'web', '2025-06-12 11:00:00+08'::timestamptz
FROM purchase_plan p
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-SS' AND COALESCE(c.is_deleted, 0) = 0
LEFT JOIN department dept ON dept.id = p.dept_id
WHERE p.plan_code = 'PP-DEMO-HIST-SS' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_package WHERE package_no = 'PKG-DEMO-SS' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO purchase_package_item (
    id, package_id, package_no, sort_order, plan_id, plan_code, plan_item_id,
    device_name, quantity, unit_price, dept_id, dept_name,
    is_deleted, created_by_name, create_channel
)
SELECT 'a1000030-0000-4000-8000-000000000095'::uuid,
       pkg.id, pkg.package_no, 1, p.id, p.plan_code, i.id,
       i.device_name, i.quantity, i.estimated_price, p.dept_id, pkg.dept_name,
       0, '演示种子', 'web'
FROM purchase_package pkg
JOIN purchase_plan p ON p.plan_code = 'PP-DEMO-HIST-SS' AND COALESCE(p.is_deleted, 0) = 0
JOIN purchase_plan_item i ON i.plan_id = p.id AND COALESCE(i.is_deleted, 0) = 0
WHERE pkg.package_no = 'PKG-DEMO-SS' AND COALESCE(pkg.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_package_item WHERE id = 'a1000030-0000-4000-8000-000000000095'::uuid)
LIMIT 1;

INSERT INTO purchase_bid (
    id, bid_no, title, package_id, package_no, purchase_method,
    bid_publish_status, bid_exec_status, self_check_status, suspend_status, void_status,
    chain_id, chain_no, attempt_id, attempt_no, dept_id, dept_name, remark,
    published_at, published_by_name, is_deleted, created_by_name,
    create_channel, publish_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-000000000096'::uuid,
       'BID-DEMO-SS', '单一来源案卷',
       pkg.id, pkg.package_no, 'single_source',
       'published', 'awarded', 'passed', 'none', 'normal',
       c.id, c.chain_no, a.id, 1, pkg.dept_id, pkg.dept_name,
       '谈判达成',
       '2025-06-15 10:00:00+08'::timestamptz, '演示种子',
       0, '演示种子', 'web', 'web', '2025-06-14 10:00:00+08'::timestamptz
FROM purchase_package pkg
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-SS' AND COALESCE(c.is_deleted, 0) = 0
JOIN purchase_biz_attempt a ON a.id = 'a1000030-0000-4000-8000-000000000093'::uuid
WHERE pkg.package_no = 'PKG-DEMO-SS' AND COALESCE(pkg.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_bid WHERE bid_no = 'BID-DEMO-SS' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_plan', p.id, p.plan_code, v.etype, 'web', v.opname, v.remark, v.at,
       'realtime', 'confirmed', v.at, v.opname, v.at, v.opname, v.at, v.opname
FROM purchase_plan p
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-0000000000a0'::uuid, 'created', '演示种子', '2025-06-01 09:00:00+08'::timestamptz, '创建单一来源申请草稿'),
  ('a1000030-0000-4000-8000-0000000000a1'::uuid, 'submit', '演示种子', '2025-06-01 10:00:00+08'::timestamptz, '提交'),
  ('a1000030-0000-4000-8000-0000000000a2'::uuid, 'accept', '演示装备受理人', '2025-06-02 09:00:00+08'::timestamptz, '受理'),
  ('a1000030-0000-4000-8000-0000000000a3'::uuid, 'manual_audit_confirm', '演示主任', '2025-06-05 09:10:00+08'::timestamptz, '会签确认 · 科室主任 · 结果：通过'),
  ('a1000030-0000-4000-8000-0000000000a4'::uuid, 'manual_audit_confirm', '演示装备审核人', '2025-06-08 11:10:00+08'::timestamptz, '会签确认 · 装备部 · 结果：通过'),
  ('a1000030-0000-4000-8000-0000000000a5'::uuid, 'manual_audit_confirm', '演示分管院长', '2025-06-10 15:40:00+08'::timestamptz, '会签确认 · 分管院长 · 结果：通过'),
  ('a1000030-0000-4000-8000-0000000000a6'::uuid, 'audit_complete', '演示分管院长', '2025-06-10 16:00:00+08'::timestamptz, '审核完成'),
  ('a1000030-0000-4000-8000-0000000000a7'::uuid, 'confirm', '演示种子', '2025-06-10 16:30:00+08'::timestamptz, '单据确认'),
  ('a1000030-0000-4000-8000-0000000000a8'::uuid, 'phase_packaged', '演示种子', '2025-06-13 11:00:00+08'::timestamptz, '组包锁定'),
  ('a1000030-0000-4000-8000-0000000000a9'::uuid, 'phase_awarded', '演示种子', '2025-06-20 16:00:00+08'::timestamptz, '单一来源成交')
) AS v(id, etype, opname, at, remark)
WHERE p.plan_code = 'PP-DEMO-HIST-SS' AND COALESCE(p.is_deleted, 0) = 0;

INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_package', pkg.id, pkg.package_no, v.etype, 'web', '演示种子', v.remark, v.at,
       'realtime', 'confirmed', v.at, '演示种子', v.at, '演示种子', v.at, '演示种子'
FROM purchase_package pkg
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-0000000000aa'::uuid, 'self_check_pass', '2025-06-13 10:30:00+08'::timestamptz, '单一来源组包自查通过'),
  ('a1000030-0000-4000-8000-0000000000ab'::uuid, 'package_lock', '2025-06-13 11:00:00+08'::timestamptz, '单一来源组包锁定')
) AS v(id, etype, at, remark)
WHERE pkg.package_no = 'PKG-DEMO-SS' AND COALESCE(pkg.is_deleted, 0) = 0;

INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT v.id, 'purchase', 'purchase_bid', b.id, b.bid_no, v.etype, 'web', '演示种子', v.remark, v.at,
       'realtime', 'confirmed', v.at, '演示种子', v.at, '演示种子', v.at, '演示种子'
FROM purchase_bid b
CROSS JOIN (VALUES
  ('a1000030-0000-4000-8000-0000000000ac'::uuid, 'self_check_pass', '2025-06-14 16:00:00+08'::timestamptz, '单一来源案卷自查通过'),
  ('a1000030-0000-4000-8000-0000000000ad'::uuid, 'bid_publish', '2025-06-15 10:00:00+08'::timestamptz, '单一来源案卷发布'),
  ('a1000030-0000-4000-8000-0000000000ae'::uuid, 'phase_award', '2025-06-20 16:00:00+08'::timestamptz, '单一来源定标')
) AS v(id, etype, at, remark)
WHERE b.bid_no = 'BID-DEMO-SS' AND COALESCE(b.is_deleted, 0) = 0;

-- H8) 组包挂起分支：先建链，再挂未锁定且已挂起的组包
INSERT INTO purchase_biz_chain (
    id, chain_no, title, plan_id, dept_id, status, remark,
    is_deleted, created_by_name, create_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-0000000000b1'::uuid,
       'CH-DEMO-SUSP', '挂起链（演示）',
       p.id, p.dept_id, 'active', '挂起恢复后待组包',
       0, '演示种子', 'web', '2025-04-21 10:00:00+08'::timestamptz
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-HIST-SUSP' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_biz_chain WHERE chain_no = 'CH-DEMO-SUSP' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO purchase_package (
    id, package_no, title, package_lock_status, self_check_status,
    suspend_status, void_status, chain_id, chain_no, dept_id, dept_name, remark,
    is_deleted, created_by_name, create_channel, created_at
)
SELECT 'a1000030-0000-4000-8000-0000000000b0'::uuid,
       'PKG-DEMO-SUSP', '组包挂起演示',
       'unlocked', 'draft', 'suspended', 'normal',
       c.id, c.chain_no, p.dept_id, COALESCE(dept.dept_name, '演示科室'),
       '组包挂起中（尚未锁定）',
       0, '演示种子', 'web', '2025-04-22 10:00:00+08'::timestamptz
FROM purchase_plan p
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-SUSP' AND COALESCE(c.is_deleted, 0) = 0
LEFT JOIN department dept ON dept.id = p.dept_id
WHERE p.plan_code = 'PP-DEMO-HIST-SUSP' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_package WHERE package_no = 'PKG-DEMO-SUSP' AND COALESCE(is_deleted, 0) = 0)
LIMIT 1;

INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT 'a1000030-0000-4000-8000-0000000000b2'::uuid,
       'purchase', 'purchase_package', pkg.id, pkg.package_no, 'suspend', 'web', '演示种子',
       '组包挂起：参数待补', '2025-04-23 10:00:00+08'::timestamptz,
       'realtime', 'confirmed',
       '2025-04-23 10:00:00+08'::timestamptz, '演示种子',
       '2025-04-23 10:00:00+08'::timestamptz, '演示种子',
       '2025-04-23 10:00:00+08'::timestamptz, '演示种子'
FROM purchase_package pkg
WHERE pkg.package_no = 'PKG-DEMO-SUSP' AND COALESCE(pkg.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000b2'::uuid);

-- H8b) 补录事件：已确认进主轴 + 草稿不进主轴（挂 LC-004）；预台账 convert_status 双写
UPDATE purchase_pre_device SET
  convert_status = 'converted',
  updated_at = CURRENT_TIMESTAMP
WHERE pre_no = 'PD-DEMO-004' AND COALESCE(is_deleted, 0) = 0
  AND COALESCE(convert_status, 'none') <> 'converted';

INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status,
    occurred_at, occurred_by_name, recorded_at, recorded_by_name, confirmed_at, confirmed_by_name
)
SELECT 'a1000030-0000-4000-8000-0000000000c0'::uuid,
       'purchase', 'purchase_plan', p.id, p.plan_code, 'accept', 'web', '演示装备受理人',
       '补录受理（已确认）',
       '2025-08-01 10:00:00+08'::timestamptz,
       'backfill', 'confirmed',
       '2025-03-05 09:00:00+08'::timestamptz, '演示装备受理人',
       '2025-08-01 10:00:00+08'::timestamptz, '演示种子',
       '2025-08-01 11:00:00+08'::timestamptz, '演示种子'
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000c0'::uuid);

INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status,
    occurred_at, occurred_by_name, recorded_at, recorded_by_name
)
SELECT 'a1000030-0000-4000-8000-0000000000c1'::uuid,
       'purchase', 'purchase_plan', p.id, p.plan_code, 'submit', 'web', '演示种子',
       '补录草稿（确认前不进入历程）',
       '2025-08-02 10:00:00+08'::timestamptz,
       'backfill', 'draft',
       '2025-03-02 10:00:00+08'::timestamptz, '演示种子',
       '2025-08-02 10:00:00+08'::timestamptz, '演示种子'
FROM purchase_plan p
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000c1'::uuid);

-- H9) 静态基线自检（仅 NOTICE；不阻断迁库）
DO $$
DECLARE
  missing text := '';
  doc_cnt int;
  proc_cnt int;
BEGIN
  IF NOT EXISTS (SELECT 1 FROM purchase_plan WHERE plan_code = 'PP-DEMO-LC-004' AND purchase_phase='closed' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' PP-DEMO-LC-004';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_plan WHERE plan_code = 'PP-DEMO-LC-004' AND create_channel='web' AND submit_status='submitted' AND accept_status='accepted' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' PP-DEMO-LC-004.ortho';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_package WHERE package_no = 'PKG-DEMO-004-OLD' AND void_status='voided' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' PKG-DEMO-004-OLD';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_package WHERE package_no = 'PKG-DEMO-004' AND package_lock_status='locked' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' PKG-DEMO-004';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_bid WHERE bid_no = 'BID-DEMO-004-OLD' AND void_status='voided' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' BID-DEMO-004-OLD';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_bid WHERE bid_no = 'BID-DEMO-004-A2' AND bid_exec_status='awarded' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' BID-DEMO-004-A2';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_acceptance WHERE acceptance_no = 'AC-DEMO-004-ARRIVE' AND acceptance_result='failed' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' AC-DEMO-004-ARRIVE';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_acceptance WHERE acceptance_no = 'AC-DEMO-004' AND origin_acceptance_id IS NOT NULL AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' AC-DEMO-004.origin';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_plan WHERE plan_code = 'PP-DEMO-HIST-SUSP' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' PP-DEMO-HIST-SUSP';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_package WHERE package_no = 'PKG-DEMO-SUSP' AND suspend_status='suspended' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' PKG-DEMO-SUSP';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_plan WHERE plan_code = 'PP-DEMO-HIST-VOID' AND void_status='voided' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' PP-DEMO-HIST-VOID';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_bid WHERE bid_no = 'BID-DEMO-SS' AND purchase_method='single_source' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' BID-DEMO-SS';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM purchase_pre_device WHERE pre_no = 'PD-DEMO-004' AND chain_no = 'CH-DEMO-004' AND COALESCE(is_deleted,0)=0) THEN
    missing := missing || ' PD-DEMO-004';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-000000000032'::uuid AND event_type='return' AND confirm_status='confirmed') THEN
    missing := missing || ' plan_return';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-00000000002e'::uuid AND event_type='withdraw' AND confirm_status='confirmed') THEN
    missing := missing || ' plan_withdraw';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-00000000002c'::uuid AND event_type='resubmit' AND confirm_status='confirmed') THEN
    missing := missing || ' plan_resubmit_after_withdraw';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-000000000033'::uuid AND event_type='resubmit' AND confirm_status='confirmed') THEN
    missing := missing || ' plan_resubmit_after_return';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-00000000002b'::uuid AND event_type='draft' AND confirm_status='confirmed') THEN
    missing := missing || ' plan_draft_after_return';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000c0'::uuid AND entry_mode='backfill' AND confirm_status='confirmed') THEN
    missing := missing || ' backfill_confirmed';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000c1'::uuid AND entry_mode='backfill' AND confirm_status='draft') THEN
    missing := missing || ' backfill_draft';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000e1'::uuid AND event_type='created' AND confirm_status='confirmed') THEN
    missing := missing || ' ct_draft';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000e3'::uuid AND event_type='self_check_return' AND confirm_status='confirmed') THEN
    missing := missing || ' ct_self_check_return';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000e8'::uuid AND event_type='contract_effect' AND confirm_status='confirmed') THEN
    missing := missing || ' ct_effect';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000e9'::uuid AND event_type='arrive_fail' AND confirm_status='confirmed') THEN
    missing := missing || ' ac_arrive_fail';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000ed'::uuid AND event_type='trial_fail' AND confirm_status='confirmed') THEN
    missing := missing || ' ac_trial_fail';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000f0'::uuid AND event_type='final' AND confirm_status='confirmed') THEN
    missing := missing || ' ac_final';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000f1'::uuid AND event_type='bid_pre' AND confirm_status='confirmed') THEN
    missing := missing || ' bid_pre';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000fb'::uuid AND event_type='trial_ing' AND confirm_status='confirmed') THEN
    missing := missing || ' trial_ing';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000f5'::uuid AND event_type='arrive_ing' AND confirm_status='confirmed') THEN
    missing := missing || ' arrive_ing';
  END IF;
  SELECT COUNT(*) INTO doc_cnt FROM sys_doc_change_log
   WHERE id::text LIKE 'a1000030-%' AND COALESCE(confirm_status,'') = 'confirmed';
  IF doc_cnt < 65 THEN
    missing := missing || ' doc_events<' || doc_cnt::text;
  END IF;
  SELECT COUNT(*) INTO proc_cnt FROM biz_manual_audit_process
   WHERE id::text LIKE 'a1000030-%' AND COALESCE(is_deleted,0)=0;
  IF proc_cnt < 7 THEN
    missing := missing || ' audit_proc<' || proc_cnt::text;
  END IF;
  IF missing <> '' THEN
    RAISE NOTICE 'PUR-HIST-SEED-01 baseline gaps:%', missing;
  ELSE
    RAISE NOTICE 'PUR-HIST-SEED-01 baseline OK: full/repack/fail-bid/suspend/void/single_source/reinspect + % doc events + % audit rows', doc_cnt, proc_cnt;
  END IF;
END $$;

-- 演示摘要去掉需求编号，贴近用户侧（已存在行强制覆盖）
UPDATE sys_doc_change_log SET remark = '补录受理（已确认）'
WHERE id = 'a1000030-0000-4000-8000-0000000000c0'::uuid;
UPDATE sys_doc_change_log SET remark = '补录草稿（确认前不进入历程）'
WHERE id = 'a1000030-0000-4000-8000-0000000000c1'::uuid;
UPDATE purchase_plan SET remark = '受理后挂起再恢复' WHERE remark LIKE 'PUR-HIST-SEED：受理后挂起再恢复%';
UPDATE purchase_plan SET remark = '受理后作废' WHERE remark LIKE 'PUR-HIST-SEED：受理后作废%';
UPDATE purchase_plan SET remark = '单一来源采购' WHERE remark LIKE 'PUR-HIST-SEED：④b 单一来源%';


-- =====================================================================
-- AST-LC-DEMO-05 / PUR-HIST-ALIGN-01：跨段回跳 + 台账时间强制对齐历程 Doc
-- 历程流向：申请(03)→前端(03)→旧组包/流标(04)→新组包再招(05)→合同(06)→验收(07)→启用(07-25)
-- =====================================================================

-- U1) 台账日期无条件覆盖（历程 Doc 为真相；禁止启用早于终验/入库）
UPDATE medical_device d SET
  bid_win_date = '2025-05-18'::date,
  contract_sign_date = '2025-05-28'::date,
  purchase_date = '2025-06-01'::date,
  production_date = '2025-06-20'::date,
  first_acceptance_date = '2025-07-08'::date,
  acceptance_date = '2025-07-15'::date,
  second_acceptance_date = '2025-07-15'::date,
  enable_date = '2025-07-25'::date,
  updated_at = NOW(),
  updated_by_name = COALESCE(d.updated_by_name, '演示种子')
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0;

-- U2) 归属/位置区间对齐启用日（与历程流向一致）
UPDATE device_ownership_period h SET
  effective_from = '2025-07-25 00:00:00+08'::timestamptz,
  confirmed_at = COALESCE(h.confirmed_at, '2025-07-25 00:00:00+08'::timestamptz)
WHERE h.device_id = (SELECT id FROM medical_device WHERE device_code = 'DEMO-HIST-004' AND COALESCE(is_deleted,0)=0 LIMIT 1)
  AND COALESCE(h.is_deleted, 0) = 0
  AND h.id = 'a1000020-0000-4000-8000-000000000070'::uuid;

UPDATE device_location_period h SET
  effective_from = '2025-07-25 00:00:00+08'::timestamptz,
  confirmed_at = COALESCE(h.confirmed_at, '2025-07-25 00:00:00+08'::timestamptz)
WHERE h.device_id = (SELECT id FROM medical_device WHERE device_code = 'DEMO-HIST-004' AND COALESCE(is_deleted,0)=0 LIMIT 1)
  AND COALESCE(h.is_deleted, 0) = 0
  AND h.id = 'a1000020-0000-4000-8000-000000000071'::uuid;

-- U3) 新链 Attempt1 fork=repack 备注点明「引用申请确认 + 承接旧链流标」
UPDATE purchase_biz_attempt a SET
  remark = COALESCE(NULLIF(TRIM(a.remark), ''), '流标后重新组包：引用 PP-DEMO-LC-004 申请确认终端；承接 CH-DEMO-004-OLD'),
  fork_reason = COALESCE(NULLIF(TRIM(a.fork_reason), ''), 'repack'),
  created_at = '2025-05-05 10:00:00+08'::timestamptz,
  updated_at = '2025-05-12 18:00:00+08'::timestamptz
FROM purchase_biz_chain c
WHERE a.chain_id = c.id
  AND c.chain_no = 'CH-DEMO-004'
  AND COALESCE(c.is_deleted, 0) = 0
  AND COALESCE(a.is_deleted, 0) = 0
  AND a.attempt_no = 1;

-- U4) 显式 Doc：旧链流标终点 → 新组包（便于历程网/时间轴引用边语义）
INSERT INTO sys_doc_change_log (
    id, module, doc_type, doc_id, doc_no, event_type, client, operator_name, remark, created_at,
    entry_mode, confirm_status, occurred_at, occurred_by_name, recorded_at, recorded_by_name,
    confirmed_at, confirmed_by_name
)
SELECT 'a1000030-0000-4000-8000-0000000000d1'::uuid,
       'purchase', 'purchase_package', pkg.id, pkg.package_no, 'repack_from_failed_bid', 'web', '演示种子',
       '跨段回跳：承接 CH-DEMO-004-OLD 流标后重组；引用申请确认 PP-DEMO-LC-004',
       '2025-05-02 09:30:00+08'::timestamptz,
       'realtime', 'confirmed',
       '2025-05-02 09:30:00+08'::timestamptz, '演示种子',
       '2025-05-02 09:30:00+08'::timestamptz, '演示种子',
       '2025-05-02 09:30:00+08'::timestamptz, '演示种子'
FROM purchase_package pkg
WHERE pkg.package_no = 'PKG-DEMO-004' AND COALESCE(pkg.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM sys_doc_change_log WHERE id = 'a1000030-0000-4000-8000-0000000000d1'::uuid);

-- U5) 确保新旧链均 formal 挂到 DEMO-HIST-004（引用边依赖双链投影）
INSERT INTO device_lifecycle_link (
    id, device_id, device_code, device_name, chain_id, attempt_id,
    link_type, linked_at, remark, created_by_name, is_deleted, create_channel
)
SELECT 'a1000020-0000-4000-8000-000000000062'::uuid,
       d.id, d.device_code, d.device_name, c.id,
       (SELECT a.id FROM purchase_biz_attempt a WHERE a.chain_id = c.id AND COALESCE(a.is_deleted,0)=0 ORDER BY a.attempt_no LIMIT 1),
       'formal', '2025-07-20 12:00:00+08'::timestamptz,
       'AST-LC-DEMO-05：确保旧链挂载以展示跨段回跳',
       '演示种子', 0, 'web'
FROM medical_device d
JOIN purchase_biz_chain c ON c.chain_no = 'CH-DEMO-004-OLD' AND COALESCE(c.is_deleted, 0) = 0
WHERE d.device_code = 'DEMO-HIST-004' AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (
    SELECT 1 FROM device_lifecycle_link l
    WHERE l.device_id = d.id AND l.chain_id = c.id AND COALESCE(l.is_deleted, 0) = 0
  )
  AND NOT EXISTS (SELECT 1 FROM device_lifecycle_link WHERE id = 'a1000020-0000-4000-8000-000000000062'::uuid);

-- =====================================================================
-- AST-LC-UX-CHART-01：演示时序强制覆盖 + 清冒烟残留
-- =====================================================================

UPDATE purchase_biz_attempt SET
  created_at = '2025-04-05 10:00:00+08'::timestamptz,
  updated_at = '2025-04-20 18:00:00+08'::timestamptz
WHERE id = 'a1000020-0000-4000-8000-000000000021'::uuid AND COALESCE(is_deleted, 0) = 0;

UPDATE purchase_biz_attempt SET
  created_at = '2025-04-22 09:00:00+08'::timestamptz,
  updated_at = '2025-04-28 17:00:00+08'::timestamptz
WHERE id = 'a1000020-0000-4000-8000-000000000022'::uuid AND COALESCE(is_deleted, 0) = 0;

UPDATE purchase_biz_attempt SET
  created_at = '2025-05-15 09:00:00+08'::timestamptz,
  updated_at = '2025-05-18 16:00:00+08'::timestamptz
WHERE id = 'a1000020-0000-4000-8000-000000000032'::uuid AND COALESCE(is_deleted, 0) = 0;

UPDATE purchase_package SET
  created_at = '2025-04-01 10:30:00+08'::timestamptz,
  locked_at = '2025-04-02 11:00:00+08'::timestamptz,
  updated_at = '2025-04-20 18:10:00+08'::timestamptz
WHERE package_no = 'PKG-DEMO-004-OLD' AND COALESCE(is_deleted, 0) = 0;

UPDATE purchase_package SET
  created_at = '2025-05-01 11:00:00+08'::timestamptz,
  locked_at = '2025-05-02 11:00:00+08'::timestamptz,
  updated_at = '2025-05-02 11:00:00+08'::timestamptz
WHERE package_no = 'PKG-DEMO-004' AND COALESCE(is_deleted, 0) = 0;

DELETE FROM sys_doc_change_log
 WHERE doc_no LIKE 'AC-SMOKE%'
    OR doc_id IN (SELECT id FROM purchase_acceptance WHERE acceptance_no LIKE 'AC-SMOKE%');

UPDATE purchase_acceptance
   SET origin_acceptance_id = NULL
 WHERE origin_acceptance_id IN (SELECT id FROM purchase_acceptance WHERE acceptance_no LIKE 'AC-SMOKE%');

DELETE FROM purchase_acceptance WHERE acceptance_no LIKE 'AC-SMOKE%';
