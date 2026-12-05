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
       '2025-08-01'::date, '2025-05-01'::date,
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
  ('a1000020-0000-4000-8000-000000000040'::uuid, 'FS-DEMO-004-1', 'demand_research', '需求调研', '手术室麻醉机需求调研完成', '2025-03-05 10:00:00+08'::timestamptz),
  ('a1000020-0000-4000-8000-000000000041'::uuid, 'FS-DEMO-004-2', 'engineer_review', '工程师审核', '技术参数审核通过', '2025-03-08 14:00:00+08'::timestamptz),
  ('a1000020-0000-4000-8000-000000000042'::uuid, 'FS-DEMO-004-3', 'argumentation', '论证', '院内论证会通过', '2025-03-12 09:30:00+08'::timestamptz),
  ('a1000020-0000-4000-8000-000000000043'::uuid, 'FS-DEMO-004-4', 'demand_submit', '需求提报', '正式提报采购', '2025-03-18 11:00:00+08'::timestamptz)
) AS v(id, sno, stg, title, summary, at)
WHERE p.plan_code = 'PP-DEMO-LC-004' AND COALESCE(p.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM purchase_front_stage WHERE id = v.id);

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
       '演示：入库正式关联成功链', 0, '演示种子', 'web'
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

-- G8) 归属 / 位置当前段
INSERT INTO device_ownership_period (
    id, device_id, device_code, device_name, campus_id, campus_name,
    owner_type, dept_id, dept_name,
    effective_from, effective_to, change_reason, source_mode, confirm_status,
    confirmed_at, confirmed_by_name, remark, is_deleted, created_by_name
)
SELECT 'a1000020-0000-4000-8000-000000000070'::uuid,
       d.id, d.device_code, d.device_name, c.id, c.campus_name,
       'department', dept.id, dept.dept_name,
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
       'department', dept.id, dept.dept_name,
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
