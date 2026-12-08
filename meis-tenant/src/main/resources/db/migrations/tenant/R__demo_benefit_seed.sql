-- BEN-SEED-01 / ANA-MAP-PERIOD-01：演示 HIS 收费项目、明细、对照双段比例（幂等）
-- 设备优先 DEMO-HIST-004，其次 DEMO-HIST-001

INSERT INTO demo_his_charge_item (id, item_code, item_name, unit_price, modality, source_system, is_active, remark)
SELECT 'b1000001-0000-4000-8000-000000000001'::uuid, 'HIS-CT-001', 'CT平扫（头）', 280.00, 'CT', 'HIS', true, 'BEN-SEED'
WHERE NOT EXISTS (
  SELECT 1 FROM demo_his_charge_item WHERE item_code = 'HIS-CT-001' AND COALESCE(is_deleted,0)=0
);

INSERT INTO demo_his_charge_item (id, item_code, item_name, unit_price, modality, source_system, is_active, remark)
SELECT 'b1000001-0000-4000-8000-000000000002'::uuid, 'HIS-CT-002', 'CT增强（头）', 480.00, 'CT', 'HIS', true, 'BEN-SEED'
WHERE NOT EXISTS (
  SELECT 1 FROM demo_his_charge_item WHERE item_code = 'HIS-CT-002' AND COALESCE(is_deleted,0)=0
);

INSERT INTO demo_his_charge_item (id, item_code, item_name, unit_price, modality, source_system, is_active, remark)
SELECT 'b1000001-0000-4000-8000-000000000003'::uuid, 'PACS-XR-001', '数字化摄影', 60.00, 'DX', 'PACS', true, 'BEN-SEED'
WHERE NOT EXISTS (
  SELECT 1 FROM demo_his_charge_item WHERE item_code = 'PACS-XR-001' AND COALESCE(is_deleted,0)=0
);

INSERT INTO demo_his_charge_item (id, item_code, item_name, unit_price, modality, source_system, is_active, remark)
SELECT 'b1000001-0000-4000-8000-000000000004'::uuid, 'LIS-BC-001', '血常规', 25.00, 'LAB', 'LIS', true, 'BEN-SEED'
WHERE NOT EXISTS (
  SELECT 1 FROM demo_his_charge_item WHERE item_code = 'LIS-BC-001' AND COALESCE(is_deleted,0)=0
);

INSERT INTO demo_his_charge_detail (id, item_code, item_name, charge_date, qty, amount, patient_no, dept_name, source_system, source_record_id)
SELECT 'b2000001-0000-4000-8000-000000000001'::uuid, 'HIS-CT-001', 'CT平扫（头）', CURRENT_DATE - 1, 12, 3360.00, 'P-DEMO-01', '影像科', 'HIS', 'DEMO-HIS-D1-CT001'
WHERE NOT EXISTS (SELECT 1 FROM demo_his_charge_detail WHERE source_record_id = 'DEMO-HIS-D1-CT001');

INSERT INTO demo_his_charge_detail (id, item_code, item_name, charge_date, qty, amount, patient_no, dept_name, source_system, source_record_id)
SELECT 'b2000001-0000-4000-8000-000000000002'::uuid, 'HIS-CT-001', 'CT平扫（头）', CURRENT_DATE - 2, 10, 2800.00, 'P-DEMO-02', '影像科', 'HIS', 'DEMO-HIS-D2-CT001'
WHERE NOT EXISTS (SELECT 1 FROM demo_his_charge_detail WHERE source_record_id = 'DEMO-HIS-D2-CT001');

INSERT INTO demo_his_charge_detail (id, item_code, item_name, charge_date, qty, amount, patient_no, dept_name, source_system, source_record_id)
SELECT 'b2000001-0000-4000-8000-000000000003'::uuid, 'HIS-CT-002', 'CT增强（头）', CURRENT_DATE - 1, 5, 2400.00, 'P-DEMO-03', '影像科', 'HIS', 'DEMO-HIS-D1-CT002'
WHERE NOT EXISTS (SELECT 1 FROM demo_his_charge_detail WHERE source_record_id = 'DEMO-HIS-D1-CT002');

INSERT INTO demo_his_charge_detail (id, item_code, item_name, charge_date, qty, amount, patient_no, dept_name, source_system, source_record_id)
SELECT 'b2000001-0000-4000-8000-000000000004'::uuid, 'PACS-XR-001', '数字化摄影', CURRENT_DATE - 1, 20, 1200.00, 'P-DEMO-04', '放射科', 'PACS', 'DEMO-PACS-D1-XR001'
WHERE NOT EXISTS (SELECT 1 FROM demo_his_charge_detail WHERE source_record_id = 'DEMO-PACS-D1-XR001');

INSERT INTO demo_his_charge_detail (id, item_code, item_name, charge_date, qty, amount, patient_no, dept_name, source_system, source_record_id)
SELECT 'b2000001-0000-4000-8000-000000000005'::uuid, 'LIS-BC-001', '血常规', CURRENT_DATE - 1, 30, 750.00, 'P-DEMO-05', '检验科', 'LIS', 'DEMO-LIS-D1-BC001'
WHERE NOT EXISTS (SELECT 1 FROM demo_his_charge_detail WHERE source_record_id = 'DEMO-LIS-D1-BC001');

-- 历史段 60%（已闭合）
INSERT INTO benefit_mapping (
  id, device_id, device_code, device_name, his_item_code, his_item_name, pacs_modality,
  charge_code, charge_name, unit_price, revenue_ratio, effective_from, effective_to, is_active, change_reason, remark
)
SELECT 'b3000001-0000-4000-8000-000000000001'::uuid,
       x.id, x.device_code, x.device_name,
       'HIS-CT-001', 'CT平扫（头）', 'CT',
       'HIS-CT-001', 'CT平扫（头）', 280.00, 60.0000,
       DATE '2025-01-01', DATE '2026-06-01', true,
       '演示：双机分摊期', 'BEN-SEED 历史段 60%'
FROM (
  SELECT d.id, d.device_code, d.device_name
  FROM medical_device d
  WHERE d.device_code IN ('DEMO-HIST-004', 'DEMO-HIST-001') AND COALESCE(d.is_deleted,0)=0
  ORDER BY CASE d.device_code WHEN 'DEMO-HIST-004' THEN 0 ELSE 1 END
  LIMIT 1
) x
WHERE NOT EXISTS (
  SELECT 1 FROM benefit_mapping WHERE id = 'b3000001-0000-4000-8000-000000000001'::uuid
);

-- 当前段 100%
INSERT INTO benefit_mapping (
  id, device_id, device_code, device_name, his_item_code, his_item_name, pacs_modality,
  charge_code, charge_name, unit_price, revenue_ratio, effective_from, effective_to, is_active, change_reason, remark
)
SELECT 'b3000001-0000-4000-8000-000000000002'::uuid,
       x.id, x.device_code, x.device_name,
       'HIS-CT-001', 'CT平扫（头）', 'CT',
       'HIS-CT-001', 'CT平扫（头）', 280.00, 100.0000,
       DATE '2026-06-01', NULL, true,
       '演示：改为单机全额', 'BEN-SEED 当前段 100%'
FROM (
  SELECT d.id, d.device_code, d.device_name
  FROM medical_device d
  WHERE d.device_code IN ('DEMO-HIST-004', 'DEMO-HIST-001') AND COALESCE(d.is_deleted,0)=0
  ORDER BY CASE d.device_code WHEN 'DEMO-HIST-004' THEN 0 ELSE 1 END
  LIMIT 1
) x
WHERE NOT EXISTS (
  SELECT 1 FROM benefit_mapping WHERE id = 'b3000001-0000-4000-8000-000000000002'::uuid
);

-- 增强项目当前对照 100%
INSERT INTO benefit_mapping (
  id, device_id, device_code, device_name, his_item_code, his_item_name, pacs_modality,
  charge_code, charge_name, unit_price, revenue_ratio, effective_from, effective_to, is_active, change_reason, remark
)
SELECT 'b3000001-0000-4000-8000-000000000003'::uuid,
       x.id, x.device_code, x.device_name,
       'HIS-CT-002', 'CT增强（头）', 'CT',
       'HIS-CT-002', 'CT增强（头）', 480.00, 100.0000,
       DATE '2026-01-01', NULL, true,
       NULL, 'BEN-SEED 增强项目'
FROM (
  SELECT d.id, d.device_code, d.device_name
  FROM medical_device d
  WHERE d.device_code IN ('DEMO-HIST-004', 'DEMO-HIST-001') AND COALESCE(d.is_deleted,0)=0
  ORDER BY CASE d.device_code WHEN 'DEMO-HIST-004' THEN 0 ELSE 1 END
  LIMIT 1
) x
WHERE NOT EXISTS (
  SELECT 1 FROM benefit_mapping WHERE id = 'b3000001-0000-4000-8000-000000000003'::uuid
);
