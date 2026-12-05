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
