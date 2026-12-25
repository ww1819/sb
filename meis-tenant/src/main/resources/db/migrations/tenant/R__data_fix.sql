-- =============================================================================
-- 租户 schema 数据更正 / 字典与种子（可重复迁移 R__）
-- =============================================================================
-- 槽位：R__data_fix.sql（按字母序：columns_audit → columns_biz → data_fix）
-- 约定：
--   1. 本文件仅 INSERT / UPDATE / DELETE / 以数据为主的 DO 块
--   2. 结构性 ALTER 归 R__columns_biz.sql；审计七列归 R__columns_audit.sql
--   3. 不要 CREATE TABLE / CREATE INDEX；不要 COMMENT ON
-- =============================================================================

-- ---------- 数据修正与字典（非 DDL，可重复） ----------
-- 审批状态 draft 展示为「待提交」（PUR-APPLY-STATUS-FIELDS-01）
UPDATE sys_dict SET dict_label = '待提交'
WHERE dict_type = 'approval_status' AND dict_code = 'draft' AND dict_label IS DISTINCT FROM '待提交';

-- 采购申请确认状态（PLT-APPLY-UI-02/03；界面不用「固化」）
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('apply_confirm_status', 'draft', '未确认', 'draft', 1),
('apply_confirm_status', 'confirmed', '已确认', 'confirmed', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;


-- 采购申请受理状态（PUR-APPLY-ACCEPT-01）
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('accept_status', 'none', '未受理', 'none', 1),
('accept_status', 'accepted', '已受理', 'accepted', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- 采购申请作废状态（PLT-APPLY-UI-07）
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('void_status', 'normal', '否', 'normal', 1),
('void_status', 'voided', '是', 'voided', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- PLT-PUR-CLEAN-01：已确认但无明细 → 回退未确认（可重复）
UPDATE purchase_plan p
SET apply_confirm_status = 'draft',
    confirmed_at = NULL,
    confirmed_by = NULL,
    confirmed_by_name = NULL,
    updated_at = NOW()
WHERE COALESCE(p.is_deleted, 0) = 0
  AND COALESCE(p.apply_confirm_status, '') = 'confirmed'
  AND NOT EXISTS (SELECT 1 FROM purchase_plan_item i WHERE i.plan_id = p.id);

-- 孤儿采购审核进程软删
UPDATE biz_manual_audit_process m
SET is_deleted = 1,
    deleted_at = COALESCE(deleted_at, NOW()),
    deleted_by_name = COALESCE(deleted_by_name, 'cleanup')
WHERE m.entity_type = 'purchase_plan'
  AND COALESCE(m.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM purchase_plan p WHERE p.id = m.entity_id AND COALESCE(p.is_deleted, 0) = 0
  );

-- 设备合同简化审批状态（PUR-UI-27）
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('contract_approval_status', 'draft', '未审批', 'draft', 1),
('contract_approval_status', 'pending', '未审批', 'pending', 2),
('contract_approval_status', 'rejected', '未审批', 'rejected', 3),
('contract_approval_status', 'unapproved', '未审批', 'unapproved', 4),
('contract_approval_status', 'approved', '已审批', 'approved', 5)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
UPDATE sys_dict SET dict_label = '未审批'
WHERE dict_type = 'contract_approval_status' AND dict_code IN ('draft', 'pending', 'rejected', 'unapproved')
  AND dict_label IS DISTINCT FROM '未审批';
UPDATE sys_dict SET dict_label = '已审批'
WHERE dict_type = 'contract_approval_status' AND dict_code = 'approved'
  AND dict_label IS DISTINCT FROM '已审批';

-- 安装验收列表审批状态文案（PUR-UI-29）
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('acceptance_review_status', 'draft', '未审核', 'draft', 1),
('acceptance_review_status', 'pending', '未审核', 'pending', 2),
('acceptance_review_status', 'rejected', '未审核', 'rejected', 3),
('acceptance_review_status', 'approved', '已审核', 'approved', 4)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
UPDATE sys_dict SET dict_label = '未审核'
WHERE dict_type = 'acceptance_review_status' AND dict_code IN ('draft', 'pending', 'rejected')
  AND dict_label IS DISTINCT FROM '未审核';
UPDATE sys_dict SET dict_label = '已审核'
WHERE dict_type = 'acceptance_review_status' AND dict_code = 'approved'
  AND dict_label IS DISTINCT FROM '已审核';

-- 安装验收状态：passed 展示为「已经验收」（PUR-UI-29）
UPDATE sys_dict SET dict_label = '已经验收'
WHERE dict_type = 'acceptance_status' AND dict_code = 'passed'
  AND dict_label IS DISTINCT FROM '已经验收';
UPDATE sys_dict SET dict_label = '待验收'
WHERE dict_type = 'acceptance_status' AND dict_code = 'pending'
  AND dict_label IS DISTINCT FROM '待验收';

-- 已通过采购计划若缺审核人，回填终审记录
UPDATE purchase_plan p
SET approved_by = r.approver_id,
    approved_at = COALESCE(p.approved_at, r.acted_at, NOW())
FROM (
    SELECT DISTINCT ON (i.business_id)
           i.business_id, rec.approver_id, rec.acted_at
    FROM sys_approval_instance i
    JOIN sys_approval_record rec ON rec.instance_id = i.id AND rec.action = 'approve'
    WHERE i.business_type = 'purchase_plan' AND i.status = 'approved'
    ORDER BY i.business_id, rec.acted_at DESC NULLS LAST
) r
WHERE p.id = r.business_id
  AND p.approval_status = 'approved'
  AND p.approved_by IS NULL
  AND r.approver_id IS NOT NULL;

-- 盘点：有审核人则回填审核状态（列可能尚未补齐时跳过）
DO $$
BEGIN
  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = current_schema()
      AND table_name = 'inventory_check'
      AND column_name = 'approved_by'
  ) AND EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = current_schema()
      AND table_name = 'inventory_check'
      AND column_name = 'audit_status'
  ) THEN
    UPDATE inventory_check
    SET audit_status = 'approved'
    WHERE approved_by IS NOT NULL AND COALESCE(audit_status, 'pending') = 'pending';
  END IF;
END $$;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('audit_status', 'pending', '待审核', 'pending', 1),
('audit_status', 'approved', '已审核', 'approved', 2)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
UPDATE repair_workorder SET status = 'pending_accept' WHERE status = 'dispatched';
UPDATE repair_workorder SET status = 'repairing' WHERE status = 'in_progress';
UPDATE repair_workorder SET status = 'pending_verify' WHERE status = 'completed';
UPDATE repair_workorder SET status = 'verified'
WHERE status = 'accepted' AND verify_time IS NOT NULL;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order)
SELECT 'device_status', 'pending_verify', '已维修待验收', 'pending_verify', 5
WHERE NOT EXISTS (
    SELECT 1 FROM sys_dict WHERE dict_type = 'device_status' AND dict_code = 'pending_verify'
);
UPDATE medical_device d
SET device_status = 'pending_verify', updated_at = NOW()
FROM repair_workorder w
WHERE w.device_id = d.id
  AND w.status = 'pending_verify'
  AND COALESCE(d.device_status, '') = 'maintenance';
DELETE FROM sys_dict WHERE dict_type = 'wo_status';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('wo_status', 'draft', '未提交', 'draft', 0),
('wo_status', 'reported', '报修中', 'reported', 1),
('wo_status', 'dispatching', '派单中', 'dispatching', 2),
('wo_status', 'pending_accept', '待接单', 'pending_accept', 3),
('wo_status', 'accepted', '已接单', 'accepted', 4),
('wo_status', 'repairing', '维修中', 'repairing', 5),
('wo_status', 'pending_verify', '已维修待验收', 'pending_verify', 6),
('wo_status', 'verify_rejected', '拒绝验收', 'verify_rejected', 7),
('wo_status', 'verified', '已验收', 'verified', 8),
('wo_status', 'closed', '已关闭', 'closed', 9),
('wo_status', 'cancelled', '已取消', 'cancelled', 10),
('wo_status', 'suspended', '已挂起', 'suspended', 11);
DELETE FROM sys_dict WHERE dict_type = 'repair_sub_status';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('repair_sub_status', 'internal', '院内维修', 'internal', 1),
('repair_sub_status', 'external', '院外维修', 'external', 2),
('repair_sub_status', 'waiting_parts', '等待配件', 'waiting_parts', 3),
('repair_sub_status', 'waiting_approval', '待审批', 'waiting_approval', 4),
('repair_sub_status', 'on_site', '已到场', 'on_site', 5),
('repair_sub_status', 'diagnosing', '诊断中', 'diagnosing', 6),
('repair_sub_status', 'testing', '调试中', 'testing', 7),
('repair_sub_status', 'verified', '已验收', 'verified', 8);
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('warehouse_type', 'device', '设备库', 'device', 1),
('warehouse_type', 'spare', '备件库', 'spare', 2),
('warehouse_type', 'consumable', '耗材库', 'consumable', 3),
('unit_type', 'quantity', '数量', 'quantity', 1),
('unit_type', 'weight', '重量', 'weight', 2),
('unit_type', 'volume', '体积', 'volume', 3)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('depreciation_status', 'not_started', '未开始', 'not_started', 1),
('depreciation_status', 'depreciating', '折旧中', 'depreciating', 2),
('depreciation_status', 'completed', '已提足', 'completed', 3),
('depreciation_status', 'suspended', '暂停折旧', 'suspended', 4)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
INSERT INTO unit_dict (unit_code, unit_name, unit_type, sort_order) VALUES
('pcs', '个', 'quantity', 1),
('set', '套', 'quantity', 2),
('box', '盒', 'quantity', 3),
('piece', '件', 'quantity', 4),
('unit', '台', 'quantity', 5),
('kg', '千克', 'weight', 10),
('g', '克', 'weight', 11),
('l', '升', 'volume', 20),
('ml', '毫升', 'volume', 21)
ON CONFLICT (unit_code) DO NOTHING;
UPDATE medical_device SET extension_data = '{}'::jsonb WHERE extension_data IS NULL;
INSERT INTO maintenance_level (level_code, level_name, sort_order, description) VALUES
('L1', '日常保养', 1, '每日或每周例行保养'),
('L2', '一级保养', 2, '月度基础保养'),
('L3', '二级保养', 3, '季度深度保养'),
('L4', '三级保养', 4, '年度全面保养')
ON CONFLICT (level_code) DO NOTHING;
INSERT INTO inspection_type (type_code, type_name, sort_order, description) VALUES
('ROUTINE', '日常巡检', 1, '每日或每周例行巡检'),
('SAFETY', '安全巡检', 2, '安全隐患排查'),
('DEPT', '科室巡检', 3, '科室责任区巡检'),
('SPECIAL', '专项巡检', 4, '专项检查巡检')
ON CONFLICT (type_code) DO NOTHING;
-- ---------- 计量管理模块：参数/计划/执行（新表由补丁创建，此处仅种子） ----------
INSERT INTO metrology_category (category_code, category_name, sort_order, description) VALUES
('FORCE', '力学计量', 1, '压力、力值等'),
('ELECTRIC', '电学计量', 2, '电压、电流、电阻等'),
('TEMP', '热学计量', 3, '温度、湿度等'),
('LENGTH', '长度计量', 4, '尺寸、量具等')
ON CONFLICT (category_code) DO NOTHING;
-- 计量检定类型（法规属性 / 实施时机 / 执行地点 / 分级管理）
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('metrology_classification_group', 'regulatory', '法规监管属性', 'regulatory', 1),
('metrology_classification_group', 'timing', '实施时机', 'timing', 2),
('metrology_classification_group', 'location', '执行地点', 'location', 3),
('metrology_classification_group', 'grade', '分级管理', 'grade', 4),
('metrology_classification_group', 'device_scope', '适用设备范围', 'device_scope', 5),
('metrology_regulatory_attr', 'mandatory', '强制检定', 'mandatory', 1),
('metrology_regulatory_attr', 'voluntary', '非强制检定', 'voluntary', 2),
('metrology_traceability_mode', 'verification', '检定', 'verification', 1),
('metrology_traceability_mode', 'calibration', '校准', 'calibration', 2),
('metrology_timing_kind', 'first_only', '首次检定（失准报废）', 'first_only', 1),
('metrology_timing_kind', 'periodic', '周期检定', 'periodic', 2),
('metrology_timing_kind', 'after_repair', '修理后检定', 'after_repair', 3),
('metrology_timing_kind', 'arbitration', '临时/仲裁检定', 'arbitration', 4),
('metrology_timing_kind', 'interim', '期间核查', 'interim', 5),
('metrology_location_kind', 'lab', '送检检定', 'lab', 1),
('metrology_location_kind', 'onsite', '现场上门检定', 'onsite', 2),
('metrology_location_kind', 'both', '送检或现场', 'both', 3),
('metrology_management_grade', 'A', 'A级（强检类）', 'A', 1),
('metrology_management_grade', 'B', 'B级（重要非强检）', 'B', 2),
('metrology_management_grade', 'C', 'C级（一般辅助）', 'C', 3),
('metrology_certificate_kind', 'verification_cert', '检定证书', 'verification_cert', 1),
('metrology_certificate_kind', 'calibration_cert', '校准证书', 'calibration_cert', 2),
('metrology_certificate_kind', 'none', '无法定证书', 'none', 3)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
-- 计量检定类型种子：显式限定当前迁移 schema，避免 public.metrology_type 影子表导致 parent_id 外键失败
INSERT INTO "${flyway:defaultSchema}".metrology_type (type_code, type_name, classification_group, regulatory_attr, traceability_mode, certificate_kind, sort_order, legal_basis, executor_scope, cycle_rule, description) VALUES
('MANDATORY', '强制检定（法定强制管理）', 'regulatory', 'mandatory', 'verification', 'verification_cert', 1,
 '《计量法》及《实施强制管理的计量器具目录》', '仅限法定计量技术机构', '按检定规程固定周期，不可自行缩短或延长',
 '用于医疗卫生且标注 V/P+V 的设备，必须按期送法定计量机构检定，超期/不合格严禁临床使用。'),
('VOLUNTARY', '非强制检定（自主溯源）', 'regulatory', 'voluntary', 'calibration', 'calibration_cert', 2,
 '医院自主管理', '法定机构或具备资质第三方校准实验室', '医院结合风险与使用频次自行制定',
 '未列入强检目录但诊疗质控需保证量值准确的设备，可检定或校准，医院自行判定是否可用。')
ON CONFLICT (type_code) DO NOTHING;
INSERT INTO "${flyway:defaultSchema}".metrology_type (type_code, type_name, parent_id, classification_group, regulatory_attr, traceability_mode, timing_kind, certificate_kind, sort_order, cycle_rule, description)
SELECT 'MAND_FIRST_ONCE', '首次检定（失准报废/到期轮换）', id, 'regulatory', 'mandatory', 'verification', 'first_only', 'verification_cert', 1,
 '仅出厂/入库做一次检定，使用中不周期复检，失准直接报废',
 '典型：玻璃水银体温计。'
FROM "${flyway:defaultSchema}".metrology_type WHERE type_code = 'MANDATORY'
ON CONFLICT (type_code) DO NOTHING;
INSERT INTO "${flyway:defaultSchema}".metrology_type (type_code, type_name, parent_id, classification_group, regulatory_attr, traceability_mode, timing_kind, certificate_kind, sort_order, cycle_rule, description)
SELECT 'MAND_PERIODIC', '周期强制检定', id, 'regulatory', 'mandatory', 'verification', 'periodic', 'verification_cert', 2,
 '按检定规程每年/每半年送检，周期不可更改',
 '绝大多数医用强检设备。出具检定证书（合格/不合格结论），带法定计量印记。'
FROM "${flyway:defaultSchema}".metrology_type WHERE type_code = 'MANDATORY'
ON CONFLICT (type_code) DO NOTHING;
INSERT INTO "${flyway:defaultSchema}".metrology_type (type_code, type_name, parent_id, classification_group, regulatory_attr, traceability_mode, timing_kind, sort_order, description)
SELECT v.code, v.name, p.id, 'device_scope', 'mandatory', 'verification', 'periodic', v.ord, v.descr
FROM "${flyway:defaultSchema}".metrology_type p
CROSS JOIN (VALUES
 ('MAND_SCOPE_VITAL', '生命体征类', 1, '电子血压计、水银血压计、电子体温计、多参数监护仪、心电图机、脑电图机'),
 ('MAND_SCOPE_ENT', '眼科耳鼻喉类', 2, '眼压计、纯音听力计、验光仪、验光镜片箱、焦度计'),
 ('MAND_SCOPE_RAD', '放射/核医学类', 3, 'DR/CT/乳腺钼靶、医用诊断X射线机、放射治疗电离室剂量计、医用活度计')
) AS v(code, name, ord, descr)
WHERE p.type_code = 'MAND_PERIODIC'
ON CONFLICT (type_code) DO NOTHING;
INSERT INTO "${flyway:defaultSchema}".metrology_type (type_code, type_name, parent_id, classification_group, regulatory_attr, traceability_mode, sort_order, description)
SELECT 'VOL_SCOPE_COMMON', '常见非强检设备', id, 'device_scope', 'voluntary', 'calibration', 1,
 '呼吸机、麻醉机、注射泵/输液泵、除颤仪、高频电刀、B超/MRI、骨密度仪、肺功能仪、医用激光源、负压压力表、生化分析仪、理疗设备等。'
FROM "${flyway:defaultSchema}".metrology_type WHERE type_code = 'VOLUNTARY'
ON CONFLICT (type_code) DO NOTHING;
INSERT INTO "${flyway:defaultSchema}".metrology_type (type_code, type_name, classification_group, timing_kind, traceability_mode, sort_order, description) VALUES
('TIME_FIRST', '首次检定', 'timing', 'first_only', 'verification', 1, '新设备入库、维修后、更换核心传感器后首次计量，合格后方可投入临床。'),
('TIME_PERIODIC', '周期检定（定期检定）', 'timing', 'periodic', 'verification', 2, '强检设备法定周期、非强检设备医院规定周期，到期统一送检/上门检。'),
('TIME_AFTER_REPAIR', '修理后检定', 'timing', 'after_repair', 'verification', 3, '大修、更换探头/传感器、搬迁、故障维修后必须重新计量，合格再使用。'),
('TIME_ARBITRATION', '临时检定（仲裁检定）', 'timing', 'arbitration', 'verification', 4, '医疗纠纷、数据争议、监管抽查异议时申请法定机构仲裁计量，具备法律效力。'),
('TIME_INTERIM', '期间核查', 'timing', 'interim', 'calibration', 5, '两次周期检定之间医院内部简易比对与稳定性核查，仅内部质控，无法定证书。')
ON CONFLICT (type_code) DO NOTHING;
INSERT INTO "${flyway:defaultSchema}".metrology_type (type_code, type_name, classification_group, location_kind, sort_order, description) VALUES
('LOC_LAB', '送检检定', 'location', 'lab', 1, '小型设备（血压计、体温计、验光镜片等）送至计量实验室检测。'),
('LOC_ONSITE', '现场上门检定', 'location', 'onsite', 2, '大型固定设备（CT、DR、监护仪、直线加速器等）计量人员到院内现场检测。')
ON CONFLICT (type_code) DO NOTHING;
INSERT INTO "${flyway:defaultSchema}".metrology_type (type_code, type_name, classification_group, management_grade, regulatory_attr, traceability_mode, sort_order, cycle_rule, description) VALUES
('GRADE_A', 'A级（强检类）', 'grade', 'A', 'mandatory', 'verification', 1, '法定周期，专人台账、证书存档',
 '全部强制检定设备，专人台账、法定周期、证书存档。'),
('GRADE_B', 'B级（重要非强检）', 'grade', 'B', 'voluntary', 'calibration', 2, '建议每年校准',
 '生命支持、急救、影像设备（呼吸机、除颤仪、彩超等），每年校准。'),
('GRADE_C', 'C级（一般辅助设备）', 'grade', 'C', 'voluntary', 'calibration', 3, '2~3年校准 + 内部期间核查',
 '理疗、常规压力表、小型治疗设备等。')
ON CONFLICT (type_code) DO NOTHING;
-- ---------- 不良事件模块：字典种子 ----------
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('adverse_event_type', 'malfunction', '设备故障', 'malfunction', 1),
('adverse_event_type', 'injury', '人员伤害', 'injury', 2),
('adverse_event_type', 'misuse', '使用不当', 'misuse', 3),
('adverse_event_type', 'quality', '质量问题', 'quality', 4),
('adverse_event_type', 'other', '其他', 'other', 5),
('adverse_severity', 'minor', '轻微', 'minor', 1),
('adverse_severity', 'moderate', '一般', 'moderate', 2),
('adverse_severity', 'serious', '严重', 'serious', 3),
('adverse_severity', 'critical', '重大', 'critical', 4),
('adverse_status', 'reported', '已上报', 'reported', 1),
('adverse_status', 'handling', '处理中', 'handling', 2),
('adverse_status', 'reviewed', '已审核', 'reviewed', 3),
('adverse_status', 'closed', '已结案', 'closed', 4)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('return_type', 'unused', '未使用退回', 'unused', 1),
('return_type', 'quality', '质量问题', 'quality', 2),
('return_type', 'damage', '损坏退回', 'damage', 3),
('return_type', 'other', '其他', 'other', 4),
('return_status', 'draft', '草稿', 'draft', 1),
('return_status', 'returned', '已退库', 'returned', 2),
('transfer_type', 'warehouse', '库房间调拨', 'warehouse', 4)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
INSERT INTO sys_approval_flow (flow_code, flow_name, business_type) VALUES
('device_return_default', '设备退库审批', 'device_return')
ON CONFLICT (flow_code) DO UPDATE SET flow_name = EXCLUDED.flow_name;
INSERT INTO sys_approval_node (flow_id, node_order, node_name, approver_role, amount_threshold)
SELECT f.id, 1, '装备部审核', 'equipment_head', 0 FROM sys_approval_flow f WHERE f.flow_code = 'device_return_default'
AND NOT EXISTS (SELECT 1 FROM sys_approval_node n WHERE n.flow_id = f.id AND n.node_order = 1);

-- WH-UI-01：供应商退货状态 + 审批流
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('goods_return_status', 'draft', '草稿', 'draft', 1),
('goods_return_status', 'pending', '待审批', 'pending', 2),
('goods_return_status', 'approved', '已审批', 'approved', 3),
('goods_return_status', 'returned', '已退货', 'returned', 4)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('device_status', 'returned', '已退货', 'returned', 90)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
INSERT INTO sys_approval_flow (flow_code, flow_name, business_type) VALUES
('device_goods_return_default', '设备退货审批', 'device_goods_return')
ON CONFLICT (flow_code) DO NOTHING;
INSERT INTO sys_approval_node (flow_id, node_order, node_name, approver_role, amount_threshold)
SELECT f.id, 1, '装备部审核', 'equipment_head', 0 FROM sys_approval_flow f WHERE f.flow_code = 'device_goods_return_default'
AND NOT EXISTS (SELECT 1 FROM sys_approval_node n WHERE n.flow_id = f.id AND n.node_order = 1);
-- ---------- 特种设备模块：字典种子 ----------
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('special_type', 'radiation', '放射辐射类', 'radiation', 1),
('special_type', 'pressure', '压力容器类', 'pressure', 2),
('special_type', 'elevator', '电梯类', 'elevator', 3),
('special_type', 'other', '其他特种', 'other', 4),
('criticality_level', 'critical', '极高', 'critical', 1),
('criticality_level', 'high', '高', 'high', 2),
('criticality_level', 'medium', '中', 'medium', 3),
('standby_status', 'ready', '待用', 'ready', 1),
('standby_status', 'in_use', '使用中', 'in_use', 2),
('standby_status', 'maintenance', '维护中', 'maintenance', 3),
('lease_status', 'active', '租赁中', 'active', 1),
('lease_status', 'expired', '已到期', 'expired', 2),
('lease_status', 'returned', '已退租', 'returned', 3),
('allocation_status', 'pending', '待审批', 'pending', 1),
('allocation_status', 'approved', '已调配', 'approved', 2),
('allocation_status', 'returned', '已归还', 'returned', 3),
('urgency_level', 'normal', '一般', 'normal', 1),
('urgency_level', 'urgent', '紧急', 'urgent', 2),
('urgency_level', 'critical', '特急', 'critical', 3)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
UPDATE shared_device_loan SET
  fee_mode = COALESCE(fee_mode, 'time'),
  fee_time_unit = COALESCE(fee_time_unit, 'day'),
  fee_unit_price = COALESCE(fee_unit_price, fee_standard, 0)
WHERE fee_unit_price IS NULL OR fee_mode IS NULL;
-- 存量 shared_device 计费合并至台账后删表（附录 N/O）
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'shared_device') THEN
    UPDATE medical_device d SET
      is_shared_device = TRUE,
      shared_fee_mode = COALESCE(d.shared_fee_mode, 'time'),
      shared_fee_time_unit = COALESCE(d.shared_fee_time_unit, 'day'),
      shared_fee_unit_price = COALESCE(d.shared_fee_unit_price, s.fee_standard, 0)
    FROM shared_device s
    WHERE s.device_id = d.id AND COALESCE(s.is_deleted, 0) = 0;
  END IF;
END $$;
DROP TABLE IF EXISTS shared_device CASCADE;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('shared_availability', 'available', '可借', 'available', 1),
('shared_availability', 'on_loan', '借出中', 'on_loan', 2),
('shared_availability', 'maintenance', '维护中', 'maintenance', 3),
('loan_status', 'draft', '草稿', 'draft', 1),
('loan_status', 'pending', '待审批', 'pending', 2),
('loan_status', 'approved', '已审批', 'approved', 3),
('loan_status', 'on_loan', '借出中', 'on_loan', 4),
('loan_status', 'returned', '已归还', 'returned', 5),
('loan_status', 'rejected', '已驳回', 'rejected', 6),
('return_status', 'pending', '待审批', 'pending', 1),
('return_status', 'approved', '已审批', 'approved', 2),
('return_status', 'rejected', '已驳回', 'rejected', 3),
('paid_status', 'unpaid', '未收费', 'unpaid', 1),
('paid_status', 'paid', '已收费', 'paid', 2),
('paid_status', 'waived', '已减免', 'waived', 3),
('shared_fee_mode', 'per_use', '按次收费', 'per_use', 1),
('shared_fee_mode', 'time', '计时收费', 'time', 2),
('shared_fee_time_unit', 'month', '月', 'month', 1),
('shared_fee_time_unit', 'day', '天', 'day', 2),
('shared_fee_time_unit', 'hour', '小时', 'hour', 3),
('shared_period_source', 'register', '公用管理登记', 'register', 1),
('shared_period_source', 'cancel', '取消公用', 'cancel', 2),
('shared_period_source', 'ledger', '台账操作', 'ledger', 3),
('shared_period_source', 'backfill', '历史回填', 'backfill', 4),
('shared_period_source', 'manual', '手动登记', 'manual', 5),
('lock_bind_source', 'manual', '手动登记', 'manual', 5),
('source_mode', 'from_workorder', '维修工单', 'from_workorder', 7),
('source_mode', 'manual', '手动登记', 'manual', 8),
('source_mode', 'excel_import', 'Excel导入', 'excel_import', 9),
('shared_loan_display_status', 'in_stock', '在库', 'in_stock', 1),
('shared_loan_display_status', 'loan_pending', '借调申请中', 'loan_pending', 2),
('shared_loan_display_status', 'on_loan', '已借用', 'on_loan', 3),
('shared_loan_display_status', 'return_pending', '归还申请中', 'return_pending', 4)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
INSERT INTO sys_approval_flow (flow_code, flow_name, business_type) VALUES
('shared_loan_default', '公用设备借调审批', 'shared_device_loan'),
('shared_return_default', '公用设备归还审批', 'shared_device_return')
ON CONFLICT (flow_code) DO NOTHING;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('pm_risk_level', 'low', '低', 'low', 1),
('pm_risk_level', 'medium', '中', 'medium', 2),
('pm_risk_level', 'high', '高', 'high', 3),
('pm_risk_level', 'critical', '极高', 'critical', 4)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

-- QC-UI-04：风险评估状态
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('risk_assessment_status', 'draft', '草稿', 'draft', 1),
('risk_assessment_status', 'completed', '已完成', 'completed', 2)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

-- PLT-DICT-SEED-01：风险等级（与 V3__seed_data / 静态 catalog 对齐）
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('risk_level', 'high', '高风险', 'high', 1),
('risk_level', 'medium', '中风险', 'medium', 2),
('risk_level', 'low', '低风险', 'low', 3)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
-- ---------- 效益分析模块（字典种子） ----------
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('benefit_level', 'excellent', '优秀', 'excellent', 1),
('benefit_level', 'good', '良好', 'good', 2),
('benefit_level', 'normal', '一般', 'normal', 3),
('benefit_level', 'poor', '较差', 'poor', 4),
('cost_type', 'repair', '维修费', 'repair', 1),
('cost_type', 'maintain', '保养费', 'maintain', 2),
('cost_type', 'power', '电费', 'power', 3),
('cost_type', 'depreciation', '折旧', 'depreciation', 4),
('cost_type', 'consumable', '耗材', 'consumable', 5),
('cost_type', 'other', '其他', 'other', 6),
('benefit_data_source', 'manual', '手工录入', 'manual', 1),
('benefit_data_source', 'HIS', 'HIS', 'HIS', 2),
('benefit_data_source', 'PACS', 'PACS', 'PACS', 3),
('benefit_data_source', 'LIS', 'LIS', 'LIS', 4),
('benefit_data_source', 'HRP', 'HRP', 'HRP', 5)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
-- ---------- 电流监测模块 ----------
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('power_protocol_type', 'mqtt', 'MQTT', 'mqtt', 1),
('power_protocol_type', 'modbus', 'Modbus', 'modbus', 2),
('power_protocol_type', 'http', 'HTTP', 'http', 3),
('power_station_status', 'online', '在线', 'online', 1),
('power_station_status', 'offline', '离线', 'offline', 2),
('power_station_status', 'maintenance', '维护中', 'maintenance', 3),
('power_work_state', 'running', '运行中', 'running', 1),
('power_work_state', 'idle', '待机', 'idle', 2),
('power_work_state', 'offline', '离线', 'offline', 3),
('power_work_state', 'alarm', '告警', 'alarm', 4)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
-- ---------- 附录 S/T：报修草稿状态 + 实体变更记录 ----------
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('wo_status', 'draft', '未提交', 'draft', 0)
ON CONFLICT (dict_type, dict_code) DO NOTHING;
UPDATE sys_user u
SET is_repair_engineer = TRUE
FROM engineer e
WHERE e.user_id = u.id
  AND COALESCE(u.is_repair_engineer, FALSE) = FALSE;
DO $rep03_backfill_assigned_user$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'repair_workorder'
          AND column_name = 'assigned_engineer_id'
    ) THEN
        UPDATE repair_workorder w
        SET assigned_user_id = e.user_id
        FROM engineer e
        WHERE w.assigned_engineer_id = e.id
          AND w.assigned_user_id IS NULL;

        UPDATE repair_workorder w
        SET assigned_user_id = w.assigned_engineer_id
        WHERE w.assigned_user_id IS NULL
          AND w.assigned_engineer_id IS NOT NULL
          AND EXISTS (SELECT 1 FROM sys_user u WHERE u.id = w.assigned_engineer_id);
    END IF;
END $rep03_backfill_assigned_user$;
UPDATE repair_workorder_process p
SET user_id = e.user_id
FROM engineer e
WHERE p.user_id = e.id
  AND NOT EXISTS (SELECT 1 FROM sys_user u WHERE u.id = p.user_id);
UPDATE repair_workorder_process p
SET from_user_id = e.user_id
FROM engineer e
WHERE p.from_user_id = e.id
  AND NOT EXISTS (SELECT 1 FROM sys_user u WHERE u.id = p.from_user_id);
UPDATE repair_workorder_process p
SET to_user_id = e.user_id
FROM engineer e
WHERE p.to_user_id = e.id
  AND NOT EXISTS (SELECT 1 FROM sys_user u WHERE u.id = p.to_user_id);
UPDATE repair_workorder_event ev
SET user_id = e.user_id
FROM engineer e
WHERE ev.user_id = e.id
  AND NOT EXISTS (SELECT 1 FROM sys_user u WHERE u.id = ev.user_id);
UPDATE repair_workorder_event ev
SET from_user_id = e.user_id
FROM engineer e
WHERE ev.from_user_id = e.id
  AND NOT EXISTS (SELECT 1 FROM sys_user u WHERE u.id = ev.from_user_id);
UPDATE repair_workorder_event ev
SET to_user_id = e.user_id
FROM engineer e
WHERE ev.to_user_id = e.id
  AND NOT EXISTS (SELECT 1 FROM sys_user u WHERE u.id = ev.to_user_id);
INSERT INTO repair_process_type (type_code, type_name, sort_order, can_add_parts, can_engineer_add, engineer_add_rule)
SELECT v.type_code, v.type_name, v.sort_order, v.can_add_parts, v.can_engineer_add, v.engineer_add_rule
FROM (VALUES
    ('internal', '院内维修中', 1, true, true, NULL),
    ('external', '院外维修中', 2, true, true, NULL),
    ('waiting_parts', '等待配件中', 3, true, true, NULL),
    ('verify_rejected', '拒绝验收', 4, false, false, 'system_only'),
    ('pending_verify', '已维修待验收', 5, false, true, 'verify_rejected_only'),
    ('verified', '已验收', 6, false, false, 'system_only')
) AS v(type_code, type_name, sort_order, can_add_parts, can_engineer_add, engineer_add_rule)
WHERE NOT EXISTS (
    SELECT 1 FROM repair_process_type t WHERE t.type_code = v.type_code
);

-- ---------- 附录 W：维修子表 device_* 历史回填（可重复） ----------
UPDATE repair_workorder_event e
SET device_id = w.device_id, device_code = w.device_code, device_name = w.device_name
FROM repair_workorder w
WHERE e.workorder_id = w.id AND e.device_id IS NULL AND w.device_id IS NOT NULL;

UPDATE repair_workorder_process p
SET device_id = w.device_id, device_code = w.device_code, device_name = w.device_name
FROM repair_workorder w
WHERE p.workorder_id = w.id AND p.device_id IS NULL AND w.device_id IS NOT NULL;

UPDATE repair_workorder_segment s
SET device_id = w.device_id, device_code = w.device_code, device_name = w.device_name
FROM repair_workorder w
WHERE s.workorder_id = w.id AND s.device_id IS NULL AND w.device_id IS NOT NULL;

UPDATE repair_workorder_segment_part sp
SET device_id = w.device_id, device_code = w.device_code, device_name = w.device_name
FROM repair_workorder_segment s
JOIN repair_workorder w ON w.id = s.workorder_id
WHERE sp.segment_id = s.id AND sp.device_id IS NULL AND w.device_id IS NOT NULL;

UPDATE spare_part_usage u
SET device_id = w.device_id, device_code = w.device_code, device_name = w.device_name
FROM repair_workorder w
WHERE u.workorder_id = w.id AND u.device_id IS NULL AND w.device_id IS NOT NULL;

UPDATE spare_part_transaction t
SET device_id = w.device_id, device_code = w.device_code, device_name = w.device_name
FROM repair_workorder w
WHERE t.workorder_id = w.id AND t.device_id IS NULL AND w.device_id IS NOT NULL;

-- =============================================================================
-- 附录 W.5：审计 *_by_name 与维修责任人姓名回填
-- =============================================================================
DO $backfill_audit_by_names$
DECLARE
    r RECORD;
BEGIN
    FOR r IN
        SELECT t.table_name, c.column_name AS by_col, c.column_name || '_name' AS name_col
        FROM information_schema.tables t
        JOIN information_schema.columns c
          ON c.table_schema = t.table_schema AND c.table_name = t.table_name
        JOIN information_schema.columns n
          ON n.table_schema = t.table_schema AND n.table_name = t.table_name
         AND n.column_name = c.column_name || '_name'
        WHERE t.table_schema = current_schema()
          AND t.table_type = 'BASE TABLE'
          AND t.table_name NOT LIKE 'flyway_%'
          AND c.column_name IN ('created_by', 'updated_by', 'deleted_by')
    LOOP
        EXECUTE format(
            'UPDATE %I t SET %I = COALESCE(NULLIF(TRIM(u.real_name), ''''), u.username) '
            || 'FROM sys_user u WHERE t.%I = u.id AND (t.%I IS NULL OR TRIM(t.%I) = '''')',
            r.table_name, r.name_col, r.by_col, r.name_col, r.name_col
        );
    END LOOP;
END $backfill_audit_by_names$;

UPDATE repair_workorder t
SET reporter_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.reporter_id = u.id AND (t.reporter_name IS NULL OR TRIM(t.reporter_name) = '');

UPDATE repair_workorder t
SET assigned_user_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.assigned_user_id = u.id AND (t.assigned_user_name IS NULL OR TRIM(t.assigned_user_name) = '');

UPDATE repair_workorder_event t
SET operator_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.operator_id = u.id AND (t.operator_name IS NULL OR TRIM(t.operator_name) = '');

UPDATE repair_workorder_event t
SET user_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.user_id = u.id AND (t.user_name IS NULL OR TRIM(t.user_name) = '');

UPDATE repair_workorder_event t
SET from_user_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.from_user_id = u.id AND (t.from_user_name IS NULL OR TRIM(t.from_user_name) = '');

UPDATE repair_workorder_event t
SET to_user_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.to_user_id = u.id AND (t.to_user_name IS NULL OR TRIM(t.to_user_name) = '');

UPDATE repair_workorder_process t
SET operator_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.operator_id = u.id AND (t.operator_name IS NULL OR TRIM(t.operator_name) = '');

UPDATE repair_workorder_process t
SET user_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.user_id = u.id AND (t.user_name IS NULL OR TRIM(t.user_name) = '');

UPDATE repair_workorder_process t
SET from_user_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.from_user_id = u.id AND (t.from_user_name IS NULL OR TRIM(t.from_user_name) = '');

UPDATE repair_workorder_process t
SET to_user_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.to_user_id = u.id AND (t.to_user_name IS NULL OR TRIM(t.to_user_name) = '');

UPDATE repair_workorder_segment t
SET user_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.user_id = u.id AND (t.user_name IS NULL OR TRIM(t.user_name) = '');

UPDATE repair_workorder_segment t
SET confirmed_by_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.confirmed_by = u.id AND (t.confirmed_by_name IS NULL OR TRIM(t.confirmed_by_name) = '');

UPDATE repair_workorder_segment_user t
SET user_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.user_id = u.id AND (t.user_name IS NULL OR TRIM(t.user_name) = '');

UPDATE spare_part_usage t
SET operator_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.operator_id = u.id AND (t.operator_name IS NULL OR TRIM(t.operator_name) = '');

-- PLT-AUDIT-01.2 / BACKLOG-PLT-W02：非维修责任人姓名回填
UPDATE device_entry t
SET operator_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.operator_id = u.id AND (t.operator_name IS NULL OR TRIM(t.operator_name) = '');

UPDATE device_outbound t
SET operator_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.operator_id = u.id AND (t.operator_name IS NULL OR TRIM(t.operator_name) = '');

UPDATE device_outbound t
SET receiver_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.receiver_id = u.id AND (t.receiver_name IS NULL OR TRIM(t.receiver_name) = '');

UPDATE device_return t
SET operator_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.operator_id = u.id AND (t.operator_name IS NULL OR TRIM(t.operator_name) = '');

UPDATE device_return t
SET returner_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.returner_id = u.id AND (t.returner_name IS NULL OR TRIM(t.returner_name) = '');

UPDATE adverse_event t
SET reporter_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.reporter_id = u.id AND (t.reporter_name IS NULL OR TRIM(t.reporter_name) = '');

UPDATE adverse_event t
SET handler_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.handler_id = u.id AND (t.handler_name IS NULL OR TRIM(t.handler_name) = '');

UPDATE adverse_event t
SET reviewer_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
FROM sys_user u
WHERE t.reviewer_id = u.id AND (t.reviewer_name IS NULL OR TRIM(t.reviewer_name) = '');

-- AST-UI-02：device_unit 文本按名称/编码匹配 unit_dict → unit_id；匹配不上留空
UPDATE medical_device d
SET unit_id = u.id,
    updated_at = NOW()
FROM unit_dict u
WHERE d.unit_id IS NULL
  AND NULLIF(TRIM(d.device_unit), '') IS NOT NULL
  AND COALESCE(u.is_deleted, 0) = 0
  AND (
    LOWER(TRIM(u.unit_name)) = LOWER(TRIM(d.device_unit))
    OR LOWER(TRIM(u.unit_code)) = LOWER(TRIM(d.device_unit))
  );

-- ---------- WH-UI-19：已发放出库单回填设备科室（可重复） ----------
-- 设备已出库（在用且无仓库）且科室为空时，取最近一次已发放出库单的 dept_id
UPDATE medical_device d
SET dept_id = x.dept_id,
    updated_at = NOW()
FROM (
  SELECT DISTINCT ON (i.device_id)
         i.device_id,
         o.dept_id
  FROM device_outbound_item i
  JOIN device_outbound o ON o.id = i.outbound_id
  WHERE COALESCE(i.is_deleted, 0) = 0
    AND COALESCE(o.is_deleted, 0) = 0
    AND o.dept_id IS NOT NULL
    AND (
      o.status = 'issued'
      OR o.approval_status = 'approved'
      OR o.doc_status IN ('issued', 'approved')
    )
  ORDER BY i.device_id, o.updated_at DESC NULLS LAST, o.created_at DESC NULLS LAST
) x
WHERE d.id = x.device_id
  AND d.dept_id IS NULL
  AND d.warehouse_id IS NULL
  AND d.device_status = 'in_use'
  AND COALESCE(d.is_deleted, 0) = 0;

-- ---------- 附录 OPS：存量计划拆明细 + plan_no 回填（2026-07-21） ----------
UPDATE maintenance_plan SET plan_no = COALESCE(NULLIF(TRIM(plan_no), ''), plan_code) WHERE plan_no IS NULL AND plan_code IS NOT NULL;
UPDATE pm_plan SET plan_no = COALESCE(NULLIF(TRIM(plan_no), ''), plan_code) WHERE plan_no IS NULL AND plan_code IS NOT NULL;
UPDATE inspection_plan SET plan_no = COALESCE(NULLIF(TRIM(plan_no), ''), plan_code) WHERE plan_no IS NULL AND plan_code IS NOT NULL;

INSERT INTO maintenance_plan_item (id, plan_id, plan_no, device_id, device_code, device_name, dept_id, last_done_date, next_due_date, item_status)
SELECT gen_random_uuid(), p.id, COALESCE(p.plan_no, p.plan_code), p.device_id, d.device_code, d.device_name, COALESCE(p.dept_id, d.dept_id),
       p.last_maintained_at, p.next_due_date, 'active'
FROM maintenance_plan p
LEFT JOIN medical_device d ON d.id = p.device_id
WHERE p.device_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM maintenance_plan_item i WHERE i.plan_id = p.id AND i.device_id = p.device_id AND COALESCE(i.is_deleted, 0) = 0);

INSERT INTO pm_plan_item (id, plan_id, plan_no, device_id, device_code, device_name, dept_id, last_done_date, next_due_date, item_status)
SELECT gen_random_uuid(), p.id, COALESCE(p.plan_no, p.plan_code), p.device_id, d.device_code, d.device_name, COALESCE(p.dept_id, d.dept_id),
       p.last_maintained_at, p.next_due_date, 'active'
FROM pm_plan p
LEFT JOIN medical_device d ON d.id = p.device_id
WHERE p.device_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM pm_plan_item i WHERE i.plan_id = p.id AND i.device_id = p.device_id AND COALESCE(i.is_deleted, 0) = 0);

INSERT INTO inspection_plan_item (id, plan_id, plan_no, device_id, device_code, device_name, dept_id, last_done_date, next_due_date, item_status)
SELECT gen_random_uuid(), p.id, COALESCE(p.plan_no, p.plan_code), p.device_id, d.device_code, d.device_name, COALESCE(p.dept_id, d.dept_id),
       p.last_inspected_at, p.next_due_date, 'active'
FROM inspection_plan p
LEFT JOIN medical_device d ON d.id = p.device_id
WHERE p.device_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM inspection_plan_item i WHERE i.plan_id = p.id AND i.device_id = p.device_id AND COALESCE(i.is_deleted, 0) = 0);


-- ---------- 附录 W.6：明细业务单号/主数据历史回填（可重复，2026-07-22） ----------
UPDATE device_entry_item i SET entry_no = e.entry_no
FROM device_entry e WHERE i.entry_id = e.id AND (i.entry_no IS NULL OR TRIM(i.entry_no) = '');

UPDATE device_entry_item i SET device_code = COALESCE(NULLIF(TRIM(i.device_code), ''), NULLIF(TRIM(i.factory_code), ''), d.device_code)
FROM medical_device d WHERE i.device_id = d.id AND (i.device_code IS NULL OR TRIM(i.device_code) = '');

UPDATE device_outbound_item i SET outbound_no = o.outbound_no
FROM device_outbound o WHERE i.outbound_id = o.id AND (i.outbound_no IS NULL OR TRIM(i.outbound_no) = '');

UPDATE device_return_item i SET return_no = r.return_no
FROM device_return r WHERE i.return_id = r.id AND (i.return_no IS NULL OR TRIM(i.return_no) = '');

UPDATE device_goods_return_item i SET return_no = r.return_no
FROM device_goods_return r WHERE i.return_id = r.id AND (i.return_no IS NULL OR TRIM(i.return_no) = '');

UPDATE inventory_check_item i SET check_no = c.check_no
FROM inventory_check c WHERE i.check_id = c.id AND (i.check_no IS NULL OR TRIM(i.check_no) = '');

-- AST-AUDIT-CONV-01：调拨设备编码/名称与申请人姓名历史回填
UPDATE asset_transfer t
SET device_code = COALESCE(NULLIF(TRIM(t.device_code), ''), d.device_code),
    device_name = COALESCE(NULLIF(TRIM(t.device_name), ''), d.device_name)
FROM medical_device d
WHERE t.device_id = d.id
  AND (t.device_code IS NULL OR TRIM(t.device_code) = '' OR t.device_name IS NULL OR TRIM(t.device_name) = '');

-- AST-W01 / W6：仓单明细设备编码/名称历史回填
UPDATE device_outbound_item i
SET device_code = COALESCE(NULLIF(TRIM(i.device_code), ''), d.device_code),
    device_name = COALESCE(NULLIF(TRIM(i.device_name), ''), d.device_name)
FROM medical_device d
WHERE i.device_id = d.id
  AND (i.device_code IS NULL OR TRIM(i.device_code) = '' OR i.device_name IS NULL OR TRIM(i.device_name) = '');

UPDATE device_return_item i
SET device_code = COALESCE(NULLIF(TRIM(i.device_code), ''), d.device_code),
    device_name = COALESCE(NULLIF(TRIM(i.device_name), ''), d.device_name)
FROM medical_device d
WHERE i.device_id = d.id
  AND (i.device_code IS NULL OR TRIM(i.device_code) = '' OR i.device_name IS NULL OR TRIM(i.device_name) = '');

UPDATE device_goods_return_item i
SET device_code = COALESCE(NULLIF(TRIM(i.device_code), ''), d.device_code),
    device_name = COALESCE(NULLIF(TRIM(i.device_name), ''), d.device_name)
FROM medical_device d
WHERE i.device_id = d.id
  AND (i.device_code IS NULL OR TRIM(i.device_code) = '' OR i.device_name IS NULL OR TRIM(i.device_name) = '');

UPDATE asset_transfer t
SET applicant_name = COALESCE(NULLIF(TRIM(t.applicant_name), ''), u.real_name)
FROM sys_user u
WHERE t.applicant_id = u.id
  AND (t.applicant_name IS NULL OR TRIM(t.applicant_name) = '');

-- PUR-PLAN-W5-01：采购申请申请人姓名快照回填
UPDATE purchase_plan p
SET applicant_name = COALESCE(NULLIF(TRIM(p.applicant_name), ''), u.real_name)
FROM sys_user u
WHERE p.applicant_id = u.id
  AND (p.applicant_name IS NULL OR TRIM(p.applicant_name) = '');

UPDATE inventory_check c
SET checker_name = COALESCE(NULLIF(TRIM(c.checker_name), ''), u.real_name)
FROM sys_user u
WHERE c.checker_id = u.id
  AND (c.checker_name IS NULL OR TRIM(c.checker_name) = '');

UPDATE inventory_check c
SET supervisor_name = COALESCE(NULLIF(TRIM(c.supervisor_name), ''), u.real_name)
FROM sys_user u
WHERE c.supervisor_id = u.id
  AND (c.supervisor_name IS NULL OR TRIM(c.supervisor_name) = '');

UPDATE inventory_check_item i
SET checker_name = COALESCE(NULLIF(TRIM(i.checker_name), ''), u.real_name)
FROM sys_user u
WHERE i.checker_id = u.id
  AND (i.checker_name IS NULL OR TRIM(i.checker_name) = '');

UPDATE repair_workorder_event e SET wo_no = w.wo_no
FROM repair_workorder w WHERE e.workorder_id = w.id AND (e.wo_no IS NULL OR TRIM(e.wo_no) = '');

UPDATE repair_workorder_process p SET wo_no = w.wo_no
FROM repair_workorder w WHERE p.workorder_id = w.id AND (p.wo_no IS NULL OR TRIM(p.wo_no) = '');

UPDATE repair_workorder_segment s SET wo_no = w.wo_no
FROM repair_workorder w WHERE s.workorder_id = w.id AND (s.wo_no IS NULL OR TRIM(s.wo_no) = '');

UPDATE repair_workorder_segment_part p SET wo_no = s.wo_no
FROM repair_workorder_segment s WHERE p.segment_id = s.id AND (p.wo_no IS NULL OR TRIM(p.wo_no) = '');

UPDATE spare_part_usage u SET wo_no = w.wo_no
FROM repair_workorder w WHERE u.workorder_id = w.id AND (u.wo_no IS NULL OR TRIM(u.wo_no) = '');

UPDATE metrology_execution_item i SET execution_no = e.execution_no
FROM metrology_execution e WHERE i.execution_id = e.id AND (i.execution_no IS NULL OR TRIM(i.execution_no) = '');

UPDATE shared_device_fee f SET
  loan_no = COALESCE(NULLIF(TRIM(f.loan_no), ''), l.loan_no),
  device_id = COALESCE(f.device_id, l.device_id),
  device_code = COALESCE(NULLIF(TRIM(f.device_code), ''), l.device_code),
  device_name = COALESCE(NULLIF(TRIM(f.device_name), ''), l.device_name)
FROM shared_device_loan l WHERE f.loan_id = l.id
  AND (f.loan_no IS NULL OR f.device_id IS NULL OR f.device_code IS NULL OR f.device_name IS NULL);

UPDATE maintenance_plan_item i SET dept_name = d.dept_name
FROM department d WHERE i.dept_id = d.id AND (i.dept_name IS NULL OR TRIM(i.dept_name) = '');
UPDATE maintenance_execution_item i SET dept_name = d.dept_name
FROM department d WHERE i.dept_id = d.id AND (i.dept_name IS NULL OR TRIM(i.dept_name) = '');
UPDATE inspection_plan_item i SET dept_name = d.dept_name
FROM department d WHERE i.dept_id = d.id AND (i.dept_name IS NULL OR TRIM(i.dept_name) = '');
UPDATE inspection_execution_item i SET dept_name = d.dept_name
FROM department d WHERE i.dept_id = d.id AND (i.dept_name IS NULL OR TRIM(i.dept_name) = '');
UPDATE pm_plan_item i SET dept_name = d.dept_name
FROM department d WHERE i.dept_id = d.id AND (i.dept_name IS NULL OR TRIM(i.dept_name) = '');
UPDATE pm_execution_item i SET dept_name = d.dept_name
FROM department d WHERE i.dept_id = d.id AND (i.dept_name IS NULL OR TRIM(i.dept_name) = '');
UPDATE metrology_execution_item i SET dept_name = d.dept_name
FROM department d WHERE i.dept_id = d.id AND (i.dept_name IS NULL OR TRIM(i.dept_name) = '');

-- ---------- 附录 W.6 P2 历史回填（2026-07-22） ----------
UPDATE purchase_contract_item i SET contract_code = c.contract_code
FROM purchase_contract c WHERE i.contract_id = c.id AND (i.contract_code IS NULL OR TRIM(i.contract_code) = '');

UPDATE purchase_acceptance_item i SET acceptance_no = a.acceptance_no
FROM purchase_acceptance a WHERE i.acceptance_id = a.id AND (i.acceptance_no IS NULL OR TRIM(i.acceptance_no) = '');

UPDATE maintenance_execution_result r SET execution_no = e.execution_no
FROM maintenance_execution_item i
JOIN maintenance_execution e ON e.id = i.execution_id
WHERE r.execution_item_id = i.id AND (r.execution_no IS NULL OR TRIM(r.execution_no) = '');

UPDATE pm_execution_result r SET execution_no = e.execution_no
FROM pm_execution_item i
JOIN pm_execution e ON e.id = i.execution_id
WHERE r.execution_item_id = i.id AND (r.execution_no IS NULL OR TRIM(r.execution_no) = '');

UPDATE inspection_execution_result r SET execution_no = e.execution_no
FROM inspection_execution_item i
JOIN inspection_execution e ON e.id = i.execution_id
WHERE r.execution_item_id = i.id AND (r.execution_no IS NULL OR TRIM(r.execution_no) = '');

UPDATE metrology_execution_result r SET execution_no = e.execution_no
FROM metrology_execution_item i
JOIN metrology_execution e ON e.id = i.execution_id
WHERE r.execution_item_id = i.id AND (r.execution_no IS NULL OR TRIM(r.execution_no) = '');

UPDATE repair_workorder_segment_user u SET wo_no = COALESCE(s.wo_no, w.wo_no)
FROM repair_workorder_segment s
JOIN repair_workorder w ON w.id = s.workorder_id
WHERE u.segment_id = s.id AND (u.wo_no IS NULL OR TRIM(u.wo_no) = '');

UPDATE inspection_record r SET
  device_code = COALESCE(NULLIF(TRIM(r.device_code), ''), d.device_code),
  device_name = COALESCE(NULLIF(TRIM(r.device_name), ''), d.device_name)
FROM medical_device d WHERE r.device_id = d.id
  AND (r.device_code IS NULL OR r.device_name IS NULL OR TRIM(r.device_code) = '' OR TRIM(r.device_name) = '');

-- OPS.16.9 执行途径
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('execution_channel', 'web', 'Web', 'web', 1),
('execution_channel', 'app', 'App', 'app', 2),
('execution_channel', 'mp', '小程序', 'mp', 3)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- PLT-LIST-AUDIT-01 发生方式
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('record_mode', 'realtime', '实时', 'realtime', 1),
('record_mode', 'backfill', '补录', 'backfill', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

UPDATE purchase_plan SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE purchase_project SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE purchase_contract SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE purchase_acceptance SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE purchase_package SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE purchase_bid SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE purchase_front_stage SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE purchase_pre_device SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE contract_payment SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE medical_device SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE device_entry SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE device_outbound SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE asset_transfer SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE inventory_check SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE device_return SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE device_goods_return SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE device_scrap SET record_mode = 'realtime' WHERE record_mode IS NULL OR TRIM(record_mode) = '';
UPDATE medical_device SET create_channel = 'web'
 WHERE create_channel IS NULL AND COALESCE(is_deleted, 0) = 0;
UPDATE purchase_plan p SET has_backfill = 1
 WHERE COALESCE(p.has_backfill, 0) = 0
   AND EXISTS (
     SELECT 1 FROM sys_doc_change_log l
      WHERE l.doc_id = p.id AND l.doc_type = 'purchase_plan'
        AND COALESCE(l.entry_mode, '') = 'backfill'
        AND COALESCE(l.confirm_status, '') = 'confirmed'
   );


-- OPS.16.10 item status confirmed
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('maintain_exec_item_status', 'confirmed', '已确认', 'confirmed', 40),
('inspect_exec_item_status', 'confirmed', '已确认', 'confirmed', 40)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- OPS.16.12 execution kind
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('ops_execution_kind', 'due', '到期执行', 'due', 1),
('ops_execution_kind', 'backfill', '执行补录', 'backfill', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- ========== MOB-CHANNEL-02：历史途径 NULL 回填为 web（仅已发生动作）==========
-- 规则见约定包 §5.10.6：create 一律补；其它动作列仅在有业务证据时补，避免未发生动作显示途径。
DO $$
DECLARE
  r RECORD;
  has_col BOOLEAN;
  cond TEXT;
  sql TEXT;
BEGIN
  FOR r IN
    SELECT c.table_name, c.column_name
    FROM information_schema.columns c
    JOIN information_schema.tables t
      ON t.table_schema = c.table_schema AND t.table_name = c.table_name
    WHERE c.table_schema = current_schema()
      AND t.table_type = 'BASE TABLE'
      AND c.column_name LIKE '%\_channel' ESCAPE '\'
      AND c.data_type IN ('character varying', 'text', 'varchar')
  LOOP
    cond := NULL;

    IF r.column_name = 'create_channel' THEN
      cond := 'TRUE';

    ELSIF r.column_name = 'delete_channel' THEN
      SELECT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'is_deleted'
      ) INTO has_col;
      IF has_col THEN
        cond := 'COALESCE(is_deleted, 0) = 1';
      ELSE
        SELECT EXISTS (
          SELECT 1 FROM information_schema.columns
          WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'deleted_at'
        ) INTO has_col;
        IF has_col THEN
          cond := 'deleted_at IS NOT NULL';
        END IF;
      END IF;

    ELSIF r.column_name = 'update_channel' THEN
      SELECT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'updated_by'
      ) INTO has_col;
      IF has_col THEN
        cond := 'updated_by IS NOT NULL';
      ELSE
        SELECT EXISTS (
          SELECT 1 FROM information_schema.columns x
          WHERE x.table_schema = current_schema() AND x.table_name = r.table_name AND x.column_name = 'updated_at'
        ) AND EXISTS (
          SELECT 1 FROM information_schema.columns x
          WHERE x.table_schema = current_schema() AND x.table_name = r.table_name AND x.column_name = 'created_at'
        ) INTO has_col;
        IF has_col THEN
          cond := 'updated_at IS NOT NULL AND created_at IS NOT NULL AND updated_at > created_at + INTERVAL ''2 seconds''';
        END IF;
      END IF;

    ELSIF r.column_name = 'submit_channel' THEN
      cond := NULL;
      SELECT string_agg(q.frag, ' OR ')
      INTO cond
      FROM (
        SELECT 'submitter_id IS NOT NULL' AS frag
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'submitter_id')
        UNION ALL
        SELECT 'NULLIF(TRIM(submitter_name), '''') IS NOT NULL'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'submitter_name')
        UNION ALL
        SELECT 'submitted_at IS NOT NULL'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'submitted_at')
        UNION ALL
        SELECT 'status IS NOT NULL AND status NOT IN (''draft'', ''planning'', ''reported'', ''open'', ''pending_create'')'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'status')
      ) q;
      -- shared return 无 draft 状态，pending 已算提交后
      IF r.table_name IN ('shared_device_loan', 'shared_device_return') THEN
        cond := 'status IS NOT NULL AND status <> ''draft''';
      END IF;

    ELSIF r.column_name = 'audit_channel' THEN
      SELECT string_agg(q.frag, ' OR ')
      INTO cond
      FROM (
        SELECT 'auditor_id IS NOT NULL' AS frag
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'auditor_id')
        UNION ALL
        SELECT 'NULLIF(TRIM(auditor_name), '''') IS NOT NULL'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'auditor_name')
        UNION ALL
        SELECT 'audited_at IS NOT NULL'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'audited_at')
        UNION ALL
        SELECT 'approved_by IS NOT NULL'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'approved_by')
        UNION ALL
        SELECT 'NULLIF(TRIM(approved_by_name), '''') IS NOT NULL'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'approved_by_name')
        UNION ALL
        SELECT 'approved_at IS NOT NULL'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'approved_at')
        UNION ALL
        SELECT 'audit_status IS NOT NULL AND audit_status NOT IN (''pending'', ''draft'')'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'audit_status')
        UNION ALL
        SELECT 'approval_status IS NOT NULL AND approval_status NOT IN (''pending'', ''draft'')'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'approval_status')
      ) q;

    ELSIF r.column_name = 'confirm_channel' THEN
      SELECT string_agg(q.frag, ' OR ')
      INTO cond
      FROM (
        SELECT 'confirmed_by IS NOT NULL' AS frag
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'confirmed_by')
        UNION ALL
        SELECT 'NULLIF(TRIM(confirmed_by_name), '''') IS NOT NULL'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'confirmed_by_name')
        UNION ALL
        SELECT 'confirmed_at IS NOT NULL'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'confirmed_at')
        UNION ALL
        SELECT 'status IS NOT NULL AND status IN (''confirmed'', ''approved'', ''on_loan'', ''returned'', ''completed'', ''closed'', ''done'', ''rejected'')'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'status')
      ) q;

    ELSIF r.column_name = 'execution_channel' THEN
      SELECT string_agg(q.frag, ' OR ')
      INTO cond
      FROM (
        SELECT 'end_time IS NOT NULL' AS frag
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'end_time')
        UNION ALL
        SELECT 'execute_end_time IS NOT NULL'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'execute_end_time')
        UNION ALL
        SELECT 'status IS NOT NULL AND status NOT IN (''pending'', ''open'', ''draft'', ''waiting'', ''todo'')'
        WHERE EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = r.table_name AND column_name = 'status')
      ) q;

    ELSE
      -- 未知 *\_channel：有行即视为历史 web 制单类字段，一律补（保守避免空白）
      cond := 'TRUE';
    END IF;

    IF cond IS NULL OR cond = '' THEN
      CONTINUE;
    END IF;

    sql := format(
      'UPDATE %I SET %I = ''web'' WHERE %I IS NULL AND (%s)',
      r.table_name, r.column_name, r.column_name, cond
    );
    EXECUTE sql;
  END LOOP;
END $$;

-- ========== MOB-CHANNEL-04：变更/单据日志 client NULL → web ==========
UPDATE sys_entity_change_log SET client = 'web' WHERE client IS NULL;
UPDATE sys_doc_change_log SET client = 'web' WHERE client IS NULL;

-- ========== PLT-STATUS-CN-01：补齐运维执行/招标/健康检查等状态字典 ==========
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('maintain_exec_status', 'draft', '草稿', 'draft', 1),
('maintain_exec_status', 'pending', '待执行', 'pending', 2),
('maintain_exec_status', 'in_progress', '执行中', 'in_progress', 3),
('maintain_exec_status', 'submitted', '已提交', 'submitted', 4),
('maintain_exec_status', 'audited', '已审核', 'audited', 5),
('maintain_exec_status', 'completed', '已完成', 'completed', 6),
('inspect_exec_status', 'draft', '草稿', 'draft', 1),
('inspect_exec_status', 'pending', '待执行', 'pending', 2),
('inspect_exec_status', 'in_progress', '执行中', 'in_progress', 3),
('inspect_exec_status', 'submitted', '已提交', 'submitted', 4),
('inspect_exec_status', 'audited', '已审核', 'audited', 5),
('inspect_exec_status', 'completed', '已完成', 'completed', 6),
('metrology_exec_status', 'draft', '草稿', 'draft', 1),
('metrology_exec_status', 'pending', '待执行', 'pending', 2),
('metrology_exec_status', 'in_progress', '执行中', 'in_progress', 3),
('metrology_exec_status', 'submitted', '已提交', 'submitted', 4),
('metrology_exec_status', 'audited', '已审核', 'audited', 5),
('metrology_exec_status', 'completed', '已完成', 'completed', 6),
('maintain_exec_item_status', 'pending', '待执行', 'pending', 10),
('maintain_exec_item_status', 'in_progress', '执行中', 'in_progress', 20),
('maintain_exec_item_status', 'completed', '已完成', 'completed', 30),
('maintain_exec_item_status', 'confirmed', '已确认', 'confirmed', 40),
('inspect_exec_item_status', 'pending', '待执行', 'pending', 10),
('inspect_exec_item_status', 'in_progress', '执行中', 'in_progress', 20),
('inspect_exec_item_status', 'completed', '已完成', 'completed', 30),
('inspect_exec_item_status', 'confirmed', '已确认', 'confirmed', 40),
('metrology_exec_item_status', 'pending', '待执行', 'pending', 10),
('metrology_exec_item_status', 'in_progress', '执行中', 'in_progress', 20),
('metrology_exec_item_status', 'completed', '已完成', 'completed', 30),
('metrology_exec_item_status', 'confirmed', '已确认', 'confirmed', 40),
('bidding_status', 'passed', '已招标', 'passed', 1),
('bidding_status', 'pending', '未招标', 'pending', 2),
('bidding_status', 'failed', '未招标', 'failed', 3),
('bidding_status', 'not_passed', '未招标', 'not_passed', 4),
('service_health', 'UP', '正常', 'UP', 1),
('service_health', 'DOWN', '异常', 'DOWN', 2),
('tenant_status', 'active', '启用', 'active', 1),
('tenant_status', 'inactive', '停用', 'inactive', 2),
('tenant_status', 'disabled', '停用', 'disabled', 3),
('tenant_status', 'suspended', '已挂起', 'suspended', 4)
ON CONFLICT (dict_type, dict_code) DO UPDATE
SET dict_label = EXCLUDED.dict_label,
    dict_value = EXCLUDED.dict_value,
    sort_order = EXCLUDED.sort_order;

-- AST-WRN-02：废止扁平行维保时段（测试数据可清；头/明细由 V1 SchemaTableEnsuring 建表）
DROP TABLE IF EXISTS device_warranty_term CASCADE;

-- ========== AST-OWN / AST-BF / AST-PART / AST-SRC / AST-DISP：归属/换件/处置字典 ==========
DELETE FROM sys_dict WHERE dict_type = 'confirm_status';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('confirm_status', 'draft', '待确认', 'draft', 1),
('confirm_status', 'confirmed', '已确认', 'confirmed', 2);

DELETE FROM sys_dict WHERE dict_type = 'source_mode';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('source_mode', 'biz_doc', '业务单据', 'biz_doc', 1),
('source_mode', 'biz_op', '业务操作写回', 'biz_op', 2),
('source_mode', 'manual_backfill', '手工补录', 'manual_backfill', 3),
('source_mode', 'system', '系统生成', 'system', 4),
('source_mode', 'manual_transfer', '手工真变更', 'manual_transfer', 5),
('source_mode', 'manual_correct', '手工纠错', 'manual_correct', 10);

DELETE FROM sys_dict WHERE dict_type = 'owner_type';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('owner_type', 'warehouse', '仓库', 'warehouse', 1),
('owner_type', 'dept', '科室', 'dept', 2),
('owner_type', 'department', '科室', 'department', 3);

UPDATE device_ownership_period
SET owner_type = 'dept'
WHERE owner_type = 'department' AND COALESCE(is_deleted, 0) = 0;

DELETE FROM sys_dict WHERE dict_type = 'ownership_change_reason';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('ownership_change_reason', 'biz_doc', '业务单据', 'biz_doc', 1),
('ownership_change_reason', 'manual_transfer', '手工真变更', 'manual_transfer', 2),
('ownership_change_reason', 'manual_correct', '手工纠错', 'manual_correct', 3),
('ownership_change_reason', 'manual_backfill', '手工补录', 'manual_backfill', 4),
('ownership_change_reason', 'import', '导入', 'import', 5),
('ownership_change_reason', 'inbound', '入库', 'inbound', 6),
('ownership_change_reason', 'issue', '发放', 'issue', 7),
('ownership_change_reason', 'outbound', '出库', 'outbound', 8),
('ownership_change_reason', 'transfer', '调拨', 'transfer', 9),
('ownership_change_reason', 'device_outbound', '出库', 'device_outbound', 10),
('ownership_change_reason', 'device_return', '退库', 'device_return', 11),
('ownership_change_reason', 'device_goods_return', '退货', 'device_goods_return', 12),
('ownership_change_reason', 'device_scrap', '报废', 'device_scrap', 13),
('ownership_change_reason', 'repair_workorder', '维修工单', 'repair_workorder', 14),
('ownership_change_reason', 'ops_auto_repair', '运维自动报修', 'ops_auto_repair', 15),
('ownership_change_reason', 'external_disposition', '外部处置', 'external_disposition', 16),
('ownership_change_reason', 'biz_op', '业务操作写回', 'biz_op', 17);

DELETE FROM sys_dict WHERE dict_type = 'ownership_source_biz_type';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('ownership_source_biz_type', 'device_entry', '入库单', 'device_entry', 1),
('ownership_source_biz_type', 'entry', '入库单', 'entry', 2),
('ownership_source_biz_type', 'device_outbound', '出库单', 'device_outbound', 3),
('ownership_source_biz_type', 'outbound', '出库单', 'outbound', 4),
('ownership_source_biz_type', 'device_return', '退库单', 'device_return', 5),
('ownership_source_biz_type', 'asset_transfer', '调拨单', 'asset_transfer', 6),
('ownership_source_biz_type', 'device_transfer', '调拨单', 'device_transfer', 7),
('ownership_source_biz_type', 'transfer', '调拨单', 'transfer', 8);

DELETE FROM sys_dict WHERE dict_type = 'device_person_role';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('device_person_role', 'clinical_owner', '临床责任人', 'clinical_owner', 1),
('device_person_role', 'asset_manager', '资产管理员', 'asset_manager', 2),
('device_person_role', 'receiver', '领用人', 'receiver', 3);

DELETE FROM sys_dict WHERE dict_type = 'disposition_type';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('disposition_type', 'entry', '入库', 'entry', 1),
('disposition_type', 'outbound', '出库', 'outbound', 2),
('disposition_type', 'return', '退库', 'return', 3),
('disposition_type', 'transfer', '调拨/转仓', 'transfer', 4),
('disposition_type', 'goods_return', '退货', 'goods_return', 5),
('disposition_type', 'scrap', '报废', 'scrap', 6),
('disposition_type', 'inventory_loss', '盘亏', 'inventory_loss', 7),
('disposition_type', 'ownership_transfer', '手工归属变更', 'ownership_transfer', 8);

-- ========== AST-GAP-REVIEW-01：三甲标量/证照/档案字典 ==========
DELETE FROM sys_dict WHERE dict_type = 'eq_class';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('eq_class', 'class_1', 'Ⅰ类', 'class_1', 1),
('eq_class', 'class_2', 'Ⅱ类', 'class_2', 2),
('eq_class', 'class_3', 'Ⅲ类', 'class_3', 3);

DELETE FROM sys_dict WHERE dict_type = 'device_criticality';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('device_criticality', 'high', '高', 'high', 1),
('device_criticality', 'medium', '中', 'medium', 2),
('device_criticality', 'low', '低', 'low', 3);

DELETE FROM sys_dict WHERE dict_type = 'depreciation_method';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('depreciation_method', 'straight_line', '平均年限法', 'straight_line', 1),
('depreciation_method', 'units_of_production', '工作量法', 'units_of_production', 2),
('depreciation_method', 'other', '其他', 'other', 9);

DELETE FROM sys_dict WHERE dict_type = 'acquisition_mode';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('acquisition_mode', 'purchase', '购入', 'purchase', 1),
('acquisition_mode', 'donation', '捐赠', 'donation', 2),
('acquisition_mode', 'transfer_in', '划拨', 'transfer_in', 3),
('acquisition_mode', 'finance_lease', '融资租赁', 'finance_lease', 4),
('acquisition_mode', 'other', '其他', 'other', 9);

DELETE FROM sys_dict WHERE dict_type = 'energy_class';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('energy_class', 'A', 'A', 'A', 1),
('energy_class', 'B', 'B', 'B', 2),
('energy_class', 'C', 'C', 'C', 3);

DELETE FROM sys_dict WHERE dict_type = 'device_license_type';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('device_license_type', 'registration', '注册证', 'registration', 1),
('device_license_type', 'metrology', '计量证书', 'metrology', 2),
('device_license_type', 'special', '特种许可', 'special', 3),
('device_license_type', 'inspection', '强检证书', 'inspection', 4),
('device_license_type', 'installation', '安装验收合格证', 'installation', 5),
('device_license_type', 'radiation', '放射许可', 'radiation', 6),
('device_license_type', 'other', '其他', 'other', 9);

DELETE FROM sys_dict WHERE dict_type = 'unpack_result';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('unpack_result', 'intact', '完好', 'intact', 1),
('unpack_result', 'damaged', '破损', 'damaged', 2),
('unpack_result', 'missing_parts', '缺件', 'missing_parts', 3),
('unpack_result', 'other', '其他', 'other', 9);

DELETE FROM sys_dict WHERE dict_type = 'repair_cause';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('repair_cause', 'mechanical', '机械故障', 'mechanical', 1),
('repair_cause', 'electrical', '电气故障', 'electrical', 2),
('repair_cause', 'software', '软件故障', 'software', 3),
('repair_cause', 'human', '人为损坏', 'human', 4),
('repair_cause', 'consumable', '耗材/附件', 'consumable', 5),
('repair_cause', 'other', '其他', 'other', 9);

-- MEIS-NEXT-BATCH-01：验收结果字典与历史码对齐（pass/fail；兼容种子 passed）
DELETE FROM sys_dict WHERE dict_type = 'verify_result';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('verify_result', 'pass', '通过', 'pass', 1),
('verify_result', 'fail', '不通过', 'fail', 2),
('verify_result', 'passed', '通过', 'passed', 3),
('verify_result', 'failed', '不通过', 'failed', 4);
UPDATE repair_workorder SET verify_result = 'pass' WHERE verify_result = 'passed';
UPDATE repair_workorder SET verify_result = 'fail' WHERE verify_result = 'failed';
UPDATE repair_workorder_process SET verify_result = 'pass' WHERE verify_result = 'passed';
UPDATE repair_workorder_process SET verify_result = 'fail' WHERE verify_result = 'failed';

-- MEIS-NEXT-BATCH-01：历史行姓名快照回填
UPDATE risk_assessment r
   SET assessor_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
  FROM sys_user u
 WHERE r.assessor_id = u.id
   AND (r.assessor_name IS NULL OR TRIM(r.assessor_name) = '');
UPDATE leased_device l
   SET lessor_name = s.supplier_name
  FROM supplier s
 WHERE l.lessor_id = s.id
   AND (l.lessor_name IS NULL OR TRIM(l.lessor_name) = '');
UPDATE life_support_device d
   SET responsible_person_name = COALESCE(NULLIF(TRIM(u.real_name), ''), u.username)
  FROM sys_user u
 WHERE d.responsible_person_id = u.id
   AND (d.responsible_person_name IS NULL OR TRIM(d.responsible_person_name) = '');

DELETE FROM sys_dict WHERE dict_type = 'device_archive_type';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('device_archive_type', 'certificate', '合格证', 'certificate', 1),
('device_archive_type', 'manual', '说明书', 'manual', 2),
('device_archive_type', 'tech_doc', '技术文档', 'tech_doc', 3),
('device_archive_type', 'image', '图片', 'image', 8),
('device_archive_type', 'other', '其他资料', 'other', 9);

-- AST-ARCH-01：历史 archive_type / remark 中文类型回填
UPDATE device_archive_file SET archive_type = 'tech_doc' WHERE archive_type = 'archive' AND COALESCE(is_deleted,0)=0;
UPDATE device_archive_file SET archive_type = 'certificate'
 WHERE COALESCE(is_deleted,0)=0 AND remark LIKE '%fileType:合格证%';
UPDATE device_archive_file SET archive_type = 'manual'
 WHERE COALESCE(is_deleted,0)=0 AND remark LIKE '%fileType:说明书%' AND archive_type NOT IN ('certificate');
UPDATE device_archive_file SET archive_type = 'tech_doc'
 WHERE COALESCE(is_deleted,0)=0 AND remark LIKE '%fileType:技术文档%';
UPDATE device_archive_file SET archive_type = 'other'
 WHERE COALESCE(is_deleted,0)=0 AND remark LIKE '%fileType:其他资料%';
UPDATE device_archive_file SET source = 'eloam' WHERE source IS NULL AND remark LIKE '%source:高拍仪%' AND COALESCE(is_deleted,0)=0;
UPDATE device_archive_file SET source = 'upload' WHERE source IS NULL AND COALESCE(is_deleted,0)=0;

DELETE FROM sys_dict WHERE dict_type = 'device_archive_source';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('device_archive_source', 'upload', '上传', 'upload', 1),
('device_archive_source', 'eloam', '高拍仪', 'eloam', 2),
('device_archive_source', 'copy', '复制', 'copy', 3),
('device_archive_source', 'contract', '合同', 'contract', 4),
('device_archive_source', 'purchase', '采购归档', 'purchase', 5);

-- PUR-CHAIN-01：链/尝试状态与分叉原因中文
DELETE FROM sys_dict WHERE dict_type IN ('purchase_chain_status','purchase_attempt_status','purchase_fork_reason','purchase_attempt_result');
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('purchase_chain_status', 'open', '进行中', 'open', 1),
('purchase_chain_status', 'closed', '已关闭', 'closed', 2),
('purchase_chain_status', 'cancelled', '已取消', 'cancelled', 3),
('purchase_attempt_status', 'open', '进行中', 'open', 1),
('purchase_attempt_status', 'closed', '已关闭', 'closed', 2),
('purchase_fork_reason', 'initial', '初始', 'initial', 1),
('purchase_fork_reason', 'rebidding', '再招', 'rebidding', 2),
('purchase_fork_reason', 'rejected_retry', '未通过再招', 'rejected_retry', 3),
('purchase_fork_reason', 'repack', '重新组包', 'repack', 4),
('purchase_attempt_result', 'in_progress', '进行中', 'in_progress', 1),
('purchase_attempt_result', 'passed', '通过', 'passed', 2),
('purchase_attempt_result', 'rejected', '未通过', 'rejected', 3),
('purchase_attempt_result', 'failed_bid', '流标', 'failed_bid', 4),
('purchase_attempt_result', 'cancelled', '已取消', 'cancelled', 5),
('purchase_attempt_result', 'repacked', '已重新组包', 'repacked', 6),
('purchase_attempt_result', 'completed', '已完成', 'completed', 7);

-- AST-GAP-REVIEW G5：报废状态/处置方式补字典
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('scrap_status', 'rejected', '已驳回', 'rejected', 5),
('disposal_method', 'donate', '捐赠', 'donate', 4),
('disposal_method', 'return_supplier', '退供应商', 'return_supplier', 5)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

-- AST-SHEET-DRILL-01 / AST-UI-22：台账 Sheet 状态字典补齐
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('metrology_result', 'qualified', '合格', 'qualified', 1),
('metrology_result', 'unqualified', '不合格', 'unqualified', 2),
('metrology_result', 'pass', '合格', 'pass', 3),
('metrology_result', 'fail', '不合格', 'fail', 4),
('metrology_result', 'pending', '待判定', 'pending', 5),
('ops_result_status', 'pending', '待填', 'pending', 1),
('ops_result_status', 'pass', '合格', 'pass', 2),
('ops_result_status', 'fail', '不合格', 'fail', 3),
('ops_result_status', 'na', '不适用', 'na', 4),
('pm_exec_status', 'draft', '草稿', 'draft', 1),
('pm_exec_status', 'pending', '待执行', 'pending', 2),
('pm_exec_status', 'in_progress', '执行中', 'in_progress', 3),
('pm_exec_status', 'submitted', '已提交', 'submitted', 4),
('pm_exec_status', 'audited', '已审核', 'audited', 5),
('pm_exec_status', 'completed', '已完成', 'completed', 6),
('pm_exec_item_status', 'pending', '待执行', 'pending', 10),
('pm_exec_item_status', 'in_progress', '执行中', 'in_progress', 20),
('pm_exec_item_status', 'completed', '已完成', 'completed', 30),
('pm_exec_item_status', 'confirmed', '已确认', 'confirmed', 40),
('maintain_result', 'qualified', '合格', 'qualified', 3),
('maintain_result', 'unqualified', '不合格', 'unqualified', 4),
('adverse_event_type', 'device_failure', '设备故障', 'device_failure', 6),
('plan_status', 'draft', '草稿', 'draft', 0),
('plan_status', 'active', '进行中', 'active', 1),
('plan_status', 'completed', '已完成', 'completed', 2),
('plan_status', 'cancelled', '已取消', 'cancelled', 3)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

-- AST-STATUS-CN-GAP-01：补齐前端/台账所用字典类型与码值，避免未知(码)
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('maintain_approval_status', 'draft', '未提交', 'draft', 1),
('maintain_approval_status', 'pending', '审批中', 'pending', 2),
('maintain_approval_status', 'approved', '已通过', 'approved', 3),
('maintain_approval_status', 'rejected', '已驳回', 'rejected', 4),
('maintain_approval_status', 'withdrawn', '已撤回', 'withdrawn', 5),
('inspect_approval_status', 'draft', '未提交', 'draft', 1),
('inspect_approval_status', 'pending', '审批中', 'pending', 2),
('inspect_approval_status', 'approved', '已通过', 'approved', 3),
('inspect_approval_status', 'rejected', '已驳回', 'rejected', 4),
('inspect_approval_status', 'withdrawn', '已撤回', 'withdrawn', 5),
('metrology_approval_status', 'draft', '未提交', 'draft', 1),
('metrology_approval_status', 'pending', '审批中', 'pending', 2),
('metrology_approval_status', 'approved', '已通过', 'approved', 3),
('metrology_approval_status', 'rejected', '已驳回', 'rejected', 4),
('metrology_approval_status', 'withdrawn', '已撤回', 'withdrawn', 5),
('inspect_result', 'pass', '合格', 'pass', 1),
('inspect_result', 'fail', '不合格', 'fail', 2),
('inspect_result', 'qualified', '合格', 'qualified', 3),
('inspect_result', 'unqualified', '不合格', 'unqualified', 4),
('inspect_result', 'pending', '待判定', 'pending', 5),
('approval_status', 'withdrawn', '已撤回', 'withdrawn', 5),
('audit_status', 'rejected', '已驳回', 'rejected', 3),
('condition_status', 'normal', '正常', 'normal', 4),
('plan_status', 'paused', '已暂停', 'paused', 4),
('plan_status', 'pending', '待开始', 'pending', 5),
('source_mode', 'external', '外部/财务', 'external', 6),
('device_status', 'idle', '闲置', 'idle', 10),
('device_status', 'borrowed', '借出中', 'borrowed', 11),
('scrap_status', 'rejected', '已驳回', 'rejected', 5),
('outbound_status', 'approved', '已审批', 'approved', 3),
('outbound_status', 'pending', '待审批', 'pending', 4),
('goods_return_status', 'rejected', '已驳回', 'rejected', 5),
('transfer_status', 'rejected', '已驳回', 'rejected', 4),
('transfer_status', 'draft', '草稿', 'draft', 0),
('entry_status', 'approved', '已审批', 'approved', 4),
('disposition_biz_status', 'draft', '草稿', 'draft', 1),
('disposition_biz_status', 'pending', '待处理', 'pending', 2),
('disposition_biz_status', 'approved', '已批准', 'approved', 3),
('disposition_biz_status', 'issued', '已发放', 'issued', 4),
('disposition_biz_status', 'returned', '已退回', 'returned', 5),
('disposition_biz_status', 'completed', '已完成', 'completed', 6),
('disposition_biz_status', 'disposed', '已处置', 'disposed', 7),
('disposition_biz_status', 'confirmed', '已确认', 'confirmed', 8),
('disposition_biz_status', 'planning', '计划中', 'planning', 9),
('disposition_biz_status', 'in_progress', '进行中', 'in_progress', 10),
('disposition_biz_status', 'rejected', '已驳回', 'rejected', 11),
('disposition_biz_status', 'synced', '已同步', 'synced', 12),
('disposition_biz_status', 'failed', '同步失败', 'failed', 13),
('disposition_biz_status', 'ignored', '已忽略', 'ignored', 14),
('sync_status', 'pending', '待同步', 'pending', 1),
('sync_status', 'synced', '已同步', 'synced', 2),
('sync_status', 'failed', '同步失败', 'failed', 3),
('sync_status', 'ignored', '已忽略', 'ignored', 4),
('auth_scope', 'operate', '操作授权', 'operate', 1),
('auth_scope', 'maintain', '维保授权', 'maintain', 2),
('auth_scope', 'operate_maintain', '操作+维护', 'operate_maintain', 3),
('udi_change_reason', 'update', '更新', 'update', 1),
('udi_change_reason', 'correct', '纠错', 'correct', 2),
('udi_change_reason', 'import', '导入', 'import', 3),
('pm_exec_status', 'draft', '草稿', 'draft', 1),
('pm_exec_status', 'pending', '待执行', 'pending', 2),
('pm_exec_status', 'in_progress', '执行中', 'in_progress', 3),
('pm_exec_status', 'submitted', '已提交', 'submitted', 4),
('pm_exec_status', 'audited', '已审核', 'audited', 5),
('pm_exec_status', 'completed', '已完成', 'completed', 6),
('pm_exec_item_status', 'pending', '待执行', 'pending', 10),
('pm_exec_item_status', 'in_progress', '执行中', 'in_progress', 20),
('pm_exec_item_status', 'completed', '已完成', 'completed', 30),
('pm_exec_item_status', 'confirmed', '已确认', 'confirmed', 40),
('metrology_result', 'qualified', '合格', 'qualified', 1),
('metrology_result', 'unqualified', '不合格', 'unqualified', 2),
('metrology_result', 'pass', '合格', 'pass', 3),
('metrology_result', 'fail', '不合格', 'fail', 4),
('metrology_result', 'pending', '待判定', 'pending', 5),
('ops_result_status', 'pending', '待填', 'pending', 1),
('ops_result_status', 'pass', '合格', 'pass', 2),
('ops_result_status', 'fail', '不合格', 'fail', 3),
('ops_result_status', 'na', '不适用', 'na', 4),
('maintain_result', 'qualified', '合格', 'qualified', 3),
('maintain_result', 'unqualified', '不合格', 'unqualified', 4),
('inspection_status', 'pending', '待巡检', 'pending', 1),
('inspection_status', 'completed', '已完成', 'completed', 2),
('inspection_status', 'in_progress', '巡检中', 'in_progress', 3),
('wo_status', 'in_progress', '进行中', 'in_progress', 20),
('wo_status', 'completed', '已完成', 'completed', 21),
-- AST-EXP-01：使用到期推算方式
('service_expiry_basis', 'enable', '启用日期+年限', 'enable', 1),
('service_expiry_basis', 'production', '生产日期+年限', 'production', 2),
('service_expiry_basis', 'acceptance', '验收日期+年限', 'acceptance', 3),
('service_expiry_basis', 'purchase', '购置日期+年限', 'purchase', 4),
('service_expiry_basis', 'created', '录入日期+年限', 'created', 5)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

-- AST-EXP-01：存量台账按默认优先级回填使用到期（有年限且到期为空时）
UPDATE medical_device d
SET service_expiry_date = (
        COALESCE(d.enable_date, d.production_date, d.acceptance_date, d.purchase_date, d.created_at::date)
        + (d.service_life_years * INTERVAL '1 year')
      )::date,
    service_expiry_basis = CASE
        WHEN d.enable_date IS NOT NULL THEN 'enable'
        WHEN d.production_date IS NOT NULL THEN 'production'
        WHEN d.acceptance_date IS NOT NULL THEN 'acceptance'
        WHEN d.purchase_date IS NOT NULL THEN 'purchase'
        ELSE 'created'
      END,
    updated_at = COALESCE(d.updated_at, NOW())
WHERE COALESCE(d.is_deleted, 0) = 0
  AND d.service_life_years IS NOT NULL
  AND d.service_life_years > 0
  AND d.service_expiry_date IS NULL
  AND COALESCE(d.enable_date, d.production_date, d.acceptance_date, d.purchase_date, d.created_at::date) IS NOT NULL;

-- AST-BASELINE-01：附属低值品回填设备编码/名称
UPDATE device_accessory a
SET device_code = COALESCE(NULLIF(TRIM(a.device_code), ''), d.device_code),
    device_name = COALESCE(NULLIF(TRIM(a.device_name), ''), d.device_name)
FROM medical_device d
WHERE a.device_id = d.id
  AND COALESCE(a.is_deleted, 0) = 0
  AND COALESCE(d.is_deleted, 0) = 0
  AND (
    NULLIF(TRIM(COALESCE(a.device_code, '')), '') IS NULL
    OR NULLIF(TRIM(COALESCE(a.device_name, '')), '') IS NULL
  );

-- AST-BASELINE-01.1：设备从表历史途径回填 web（仅已有业务行且 create_channel 为空）
UPDATE device_accessory SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted,0)=0;
UPDATE device_license SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted,0)=0;
UPDATE device_training_auth SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted,0)=0;
UPDATE device_archive_file SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted,0)=0;
UPDATE device_udi_history SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted,0)=0;
UPDATE device_part_replacement SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted,0)=0;
UPDATE device_ownership_period SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted,0)=0;
UPDATE device_location_period SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted,0)=0;


-- SHR-SHARED-HIST-01：当前公用设备补开放区间（无开放段时）
INSERT INTO device_shared_period (
  id, device_id, device_code, device_name, effective_from,
  shared_fee_mode, shared_fee_time_unit, shared_fee_unit_price,
  source_mode, create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), d.id, d.device_code, d.device_name,
       COALESCE(d.updated_at, d.created_at, NOW()),
       d.shared_fee_mode, d.shared_fee_time_unit, d.shared_fee_unit_price,
       'backfill', 'web', 'system', 0
FROM medical_device d
WHERE COALESCE(d.is_shared_device, FALSE) = TRUE
  AND COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (
    SELECT 1 FROM device_shared_period p
    WHERE p.device_id = d.id AND p.effective_to IS NULL AND COALESCE(p.is_deleted, 0) = 0
  );

-- PUR-CHAIN-01 / AST-LC-01：阶段/结果字典 + 链回填
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('lifecycle_stage', 'apply', '申请', 'apply', 10),
('lifecycle_stage', 'apply_draft', '草稿', 'apply_draft', 11),
('lifecycle_stage', 'apply_submit', '提交', 'apply_submit', 12),
('lifecycle_stage', 'apply_withdraw', '撤回', 'apply_withdraw', 13),
('lifecycle_stage', 'apply_accept', '受理', 'apply_accept', 14),
('lifecycle_stage', 'apply_return', '打回', 'apply_return', 15),
('lifecycle_stage', 'apply_countersign', '会签', 'apply_countersign', 16),
('lifecycle_stage', 'apply_final', '审核终态', 'apply_final', 17),
('lifecycle_stage', 'apply_approval', '审核终态', 'apply_approval', 18),
('lifecycle_stage', 'apply_confirm', '申请确认', 'apply_confirm', 19),
('lifecycle_stage', 'apply_approve', '批复', 'apply_approve', 20),
('lifecycle_stage', 'meeting', '上会', 'meeting', 25),
('lifecycle_stage', 'demand_research', '需求调研', 'demand_research', 30),
('lifecycle_stage', 'engineer_review', '工程师审核', 'engineer_review', 40),
('lifecycle_stage', 'argumentation', '论证', 'argumentation', 50),
('lifecycle_stage', 'demand_submit', '需求提报', 'demand_submit', 60),
('lifecycle_stage', 'bargain', '议价', 'bargain', 65),
('lifecycle_stage', 'project', '采购项目', 'project', 68),
('lifecycle_stage', 'bidding', '招标', 'bidding', 70),
('lifecycle_stage', 'repack', '重新组包', 'repack', 80),
('lifecycle_stage', 'contract', '合同', 'contract', 90),
('lifecycle_stage', 'payment', '付款', 'payment', 95),
('lifecycle_stage', 'acceptance', '验收', 'acceptance', 100),
('lifecycle_stage', 'pre_device', '预台账', 'pre_device', 105),
('lifecycle_stage', 'entry', '入库', 'entry', 110),
('lifecycle_stage', 'issue', '出库', 'issue', 120),
('lifecycle_stage', 'in_use', '使用期事件', 'in_use', 130),
('lifecycle_stage', 'scrap', '报废', 'scrap', 140)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('lifecycle_result', 'in_progress', '进行中', 'in_progress', 1),
('lifecycle_result', 'passed', '通过', 'passed', 2),
('lifecycle_result', 'rejected', '未通过', 'rejected', 3),
('lifecycle_result', 'failed_bid', '流标', 'failed_bid', 4),
('lifecycle_result', 'cancelled', '已取消', 'cancelled', 5),
('lifecycle_result', 'repacked', '已重新组包', 'repacked', 6),
('lifecycle_result', 'completed', '已完成', 'completed', 7),
('lifecycle_result', 'discovered', '已发现尚未确认关联', 'discovered', 8),
('lifecycle_result', 'draft', '草稿', 'draft', 9),
('lifecycle_result', 'submitted', '已提交', 'submitted', 10),
('lifecycle_result', 'withdrawn', '已撤回', 'withdrawn', 11),
('lifecycle_result', 'accepted', '已受理', 'accepted', 12),
('lifecycle_result', 'returned', '已打回', 'returned', 13),
('lifecycle_result', 'suspend', '挂起', 'suspend', 14),
('lifecycle_result', 'resume', '恢复', 'resume', 15),
('lifecycle_result', 'voided', '已作废', 'voided', 16),
('lifecycle_result', 'formal', '入库时已关联', 'formal', 17),
('lifecycle_result', 'backfill', '事后补关联', 'backfill', 18)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('lifecycle_link_type', 'formal', '入库时已关联', 'formal', 1),
('lifecycle_link_type', 'backfill', '事后补关联', 'backfill', 2),
('lifecycle_link_type', 'discovered', '已发现尚未确认关联', 'discovered', 3)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

UPDATE sys_dict SET dict_label = '已发现尚未确认关联'
WHERE dict_type IN ('lifecycle_result', 'lifecycle_link_type') AND dict_code = 'discovered'
  AND dict_label IS DISTINCT FROM '已发现尚未确认关联';
UPDATE sys_dict SET dict_label = '入库时已关联'
WHERE dict_type IN ('lifecycle_result', 'lifecycle_link_type') AND dict_code = 'formal'
  AND dict_label IS DISTINCT FROM '入库时已关联';

INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('bidding_review_result', 'passed', '招标通过', 'passed', 1),
('bidding_review_result', 'rejected', '招标未通过', 'rejected', 2),
('bidding_review_result', 'failed_bid', '流标', 'failed_bid', 3)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('bargain_review_result', 'passed', '议价通过', 'passed', 1),
('bargain_review_result', 'rejected', '议价未通过', 'rejected', 2)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('acceptance_check_result', 'pending', '待检', 'pending', 1),
('acceptance_check_result', 'passed', '合格', 'passed', 2),
('acceptance_check_result', 'failed', '不合格', 'failed', 3)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

-- 存量 business_chain_no → purchase_biz_chain + attempt#1
INSERT INTO purchase_biz_chain (id, chain_no, title, plan_id, dept_id, status, create_channel, created_by_name, is_deleted)
SELECT uuid_generate_v4(), x.chain_no, x.title, x.plan_id, x.dept_id, 'open', 'web', 'system', 0
FROM (
  SELECT DISTINCT ON (COALESCE(NULLIF(TRIM(pl.business_chain_no), ''), pl.plan_code))
         COALESCE(NULLIF(TRIM(pl.business_chain_no), ''), 'BC-' || pl.plan_code) AS chain_no,
         COALESCE(pl.plan_code, pl.business_chain_no) AS title,
         pl.id AS plan_id,
         pl.dept_id
  FROM purchase_plan pl
  WHERE COALESCE(pl.is_deleted, 0) = 0
  ORDER BY COALESCE(NULLIF(TRIM(pl.business_chain_no), ''), pl.plan_code), pl.created_at NULLS LAST
) x
WHERE NOT EXISTS (
  SELECT 1 FROM purchase_biz_chain c
  WHERE c.chain_no = x.chain_no AND COALESCE(c.is_deleted, 0) = 0
);

INSERT INTO purchase_biz_attempt (id, chain_id, attempt_no, fork_reason, status, result, create_channel, created_by_name, is_deleted)
SELECT uuid_generate_v4(), c.id, 1, 'initial', 'open', 'in_progress', 'web', 'system', 0
FROM purchase_biz_chain c
WHERE COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (
    SELECT 1 FROM purchase_biz_attempt a
    WHERE a.chain_id = c.id AND COALESCE(a.is_deleted, 0) = 0
  );

-- 已有合同关联的台账 formal 回填
INSERT INTO device_lifecycle_link (
  id, device_id, device_code, device_name, chain_id, attempt_id, link_type, linked_at,
  create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), d.id, d.device_code, d.device_name, c.id, a.id, 'formal',
       COALESCE(d.created_at, NOW()), 'web', 'system', 0
FROM medical_device d
JOIN purchase_contract pc ON pc.id = d.contract_id AND COALESCE(pc.is_deleted, 0) = 0
JOIN purchase_biz_chain c ON c.chain_no = pc.business_chain_no AND COALESCE(c.is_deleted, 0) = 0
LEFT JOIN purchase_biz_attempt a ON a.chain_id = c.id AND a.attempt_no = 1 AND COALESCE(a.is_deleted, 0) = 0
WHERE COALESCE(d.is_deleted, 0) = 0
  AND pc.business_chain_no IS NOT NULL AND TRIM(pc.business_chain_no) <> ''
  AND NOT EXISTS (
    SELECT 1 FROM device_lifecycle_link l
    WHERE l.device_id = d.id AND l.chain_id = c.id AND COALESCE(l.is_deleted, 0) = 0
  );

-- SHR-LOCK-01：锁状态/绑锁方式字典 + 硬件选配开关
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('lock_status', 'closed', '合扣锁闭', 'closed', 1),
('lock_status', 'open', '已开锁', 'open', 2),
('lock_status', 'offline', '离线', 'offline', 3),
('lock_status', 'unknown', '未知', 'unknown', 4)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('lock_bind_source', 'bind', '绑锁', 'bind', 1),
('lock_bind_source', 'unbind', '解绑', 'unbind', 2),
('lock_bind_source', 'ledger', '台账操作', 'ledger', 3),
('lock_bind_source', 'backfill', '历史回填', 'backfill', 4)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

INSERT INTO sys_config (config_key, config_value, config_type, description, is_system, category_code, category_name, item_code, item_name, sort_order)
SELECT 'shared.unmanned.skip_approval.enabled', 'false', 'boolean',
       '无人值守二期：授权名单内可免借出审批直接开锁（默认关；须有 shared_unmanned_auth）', FALSE,
       'integration', '集成选配', 'unmanned_skip', '免审开锁', 32
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'shared.unmanned.skip_approval.enabled');

INSERT INTO sys_config (config_key, config_value, config_type, description, is_system, category_code, category_name, item_code, item_name, sort_order)
SELECT 'feature.lock.enabled', 'true', 'boolean', '智能锁能力开关（PLT-HW-OPT-01；关则仅隐藏入口，主数据可保留）', FALSE,
       'hardware', '硬件选配', 'lock', '智能锁', 20
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'feature.lock.enabled');

INSERT INTO sys_config (config_key, config_value, config_type, description, is_system, category_code, category_name, item_code, item_name, sort_order)
SELECT 'feature.power.enabled', 'true', 'boolean', '电流监测能力开关（PLT-HW-OPT-01）', FALSE,
       'hardware', '硬件选配', 'power', '电流监测', 10
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'feature.power.enabled');

-- SHR-UNMANNED-01：锁会话类型字典
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('lock_session_type', 'unlock', '开锁借出', 'unlock', 1),
('lock_session_type', 'return', '合扣归还', 'return', 2)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

-- AST-FIN-SYNC-01：财务同步能力开关与冲突策略（一期默认 skip_existing）
INSERT INTO sys_config (config_key, config_value, config_type, description, is_system, category_code, category_name, item_code, item_name, sort_order)
SELECT 'feature.fin_sync.enabled', 'true', 'boolean', '财务台账同步入能力开关（AST-FIN-SYNC-01；关则隐藏入口）', FALSE,
       'integration', '集成选配', 'fin_sync', '财务同步建档', 30
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'feature.fin_sync.enabled');

INSERT INTO sys_config (config_key, config_value, config_type, description, is_system, category_code, category_name, item_code, item_name, sort_order)
SELECT 'fin_sync.conflict_policy', 'skip_existing', 'string', '财务同步冲突策略（一期暂定 skip_existing；overwrite/manual 待院方确认）', FALSE,
       'integration', '集成选配', 'fin_sync_policy', '冲突策略', 31
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'fin_sync.conflict_policy');

INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('fin_sync_status', 'draft', '草稿', 'draft', 1),
('fin_sync_status', 'running', '执行中', 'running', 2),
('fin_sync_status', 'completed', '已完成', 'completed', 3),
('fin_sync_status', 'failed', '失败', 'failed', 4),
('fin_sync_action', 'pending', '待处理', 'pending', 1),
('fin_sync_action', 'create', '新建台账', 'create', 2),
('fin_sync_action', 'skip', '跳过', 'skip', 3),
('fin_sync_action', 'update', '更新', 'update', 4),
('fin_sync_action', 'conflict', '冲突', 'conflict', 5),
('fin_sync_conflict_policy', 'skip_existing', '已有编码跳过', 'skip_existing', 1),
('fin_sync_conflict_policy', 'overwrite', '覆盖更新（待确认）', 'overwrite', 2),
('fin_sync_conflict_policy', 'manual', '人工确认（待确认）', 'manual', 3)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

-- AST-YK-01：盘亏不写台账；财务处置登记字典（勿覆盖 disposition_type 仓单/处置 Sheet 码）
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('device_status', 'inventory_loss', '盘亏已核销', 'inventory_loss', 95)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

DELETE FROM sys_dict WHERE dict_type = 'external_disposition_type';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('external_disposition_type', 'inventory_loss', '盘亏核销', 'inventory_loss', 1),
('external_disposition_type', 'scrap', '报废处置', 'scrap', 2),
('external_disposition_type', 'transfer_out', '调出/转让', 'transfer_out', 3),
('external_disposition_type', 'revalue', '资产重估', 'revalue', 4),
('external_disposition_type', 'other', '其他财务处置', 'other', 9),
('disposition_source', 'manual', '手工登记', 'manual', 1),
('disposition_source', 'kingdee', '金蝶', 'kingdee', 2),
('disposition_source', 'other', '其他系统', 'other', 9)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('warranty_coverage_type', 'full', '全保', 'full', 1),
('warranty_coverage_type', 'labor', '仅人工', 'labor', 2),
('warranty_coverage_type', 'parts', '仅配件', 'parts', 3),
('warranty_coverage_type', 'onsite', '上门服务', 'onsite', 4),
('warranty_coverage_type', 'other', '其他', 'other', 9),
('accessory_status', 'in_use', '在用', 'in_use', 1),
('accessory_status', 'missing', '缺失', 'missing', 2),
('accessory_status', 'damaged', '损坏', 'damaged', 3),
('accessory_status', 'scrapped', '报废', 'scrapped', 4)
ON CONFLICT (dict_type, dict_code) DO NOTHING;

-- PUR-DOC-GAP-01 / PUR-PRELEDGER-01 字典
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('dept_argument_conclusion', 'done', '已论证通过', 'done', 1),
('dept_argument_conclusion', 'pending', '待论证', 'pending', 2),
('dept_argument_conclusion', 'na', '不适用', 'na', 3),
('yes_no', 'true', '是', 'true', 1),
('yes_no', 'false', '否', 'false', 2),
('yes_no', '1', '是', '1', 3),
('yes_no', '0', '否', '0', 4),
('check_flag', '1', '符合', '1', 1),
('check_flag', '0', '不符合', '0', 2),
('demo_level', 'routine', '常规论证', 'routine', 1),
('demo_level', 'class_b', '乙类论证', 'class_b', 2),
('demo_level', 'class_a', '甲类论证', 'class_a', 3),
('pre_device_status', 'draft', '草稿', 'draft', 1),
('pre_device_status', 'pending_review', '待审核', 'pending_review', 2),
('pre_device_status', 'approved', '已通过', 'approved', 3),
('pre_device_status', 'converted', '已转正', 'converted', 4),
('pre_device_status', 'cancelled', '已作废', 'cancelled', 5),
('purchase_method', 'centralized', '集中采购', 'centralized', 5)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('expert_recommend', 'agree', '同意', 'agree', 1),
('expert_recommend', 'disagree', '不同意', 'disagree', 2),
('expert_recommend', 'conditional', '有条件同意', 'conditional', 3)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

INSERT INTO sys_config (config_key, config_value, config_type, description, is_system, category_code, category_name, item_code, item_name, value1, sort_order)
SELECT 'purchase.tco.payback_years_warn', '5', 'number',
       '论证 TCO 回收周期预警阈值（年；超过仅预警）', FALSE,
       'purchase', '采购参数', 'tco_payback', '回收周期预警(年)', '5', 10
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'purchase.tco.payback_years_warn');

INSERT INTO sys_config (config_key, config_value, config_type, description, is_system, category_code, category_name, item_code, item_name, value1, sort_order)
SELECT 'purchase.tco.unit_service_cost_warn', '', 'number',
       '论证 TCO 单位服务成本预警阈值（元；空=不预警；超过仅预警）', FALSE,
       'purchase', '采购参数', 'tco_unit_cost', '单位服务成本预警', '', 11
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'purchase.tco.unit_service_cost_warn');

-- PUR-DOC D6：质保金占合同金额比例预警阈值（默认 5%，空或 0=关闭）
INSERT INTO sys_config (config_key, config_value, config_type, description, is_system, category_code, category_name, item_code, item_name, value1, sort_order)
SELECT 'purchase.contract.bond_ratio_warn', '5', 'number',
       '合同履约保证金占合同金额比例下限预警（%），低于则预警不拦截；0 或空关闭', FALSE,
       'purchase', '采购参数', 'bond_ratio', '质保金比例预警(%)', '5', 12
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'purchase.contract.bond_ratio_warn');

INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('purchase_param_status', 'draft', '草稿', 'draft', 1),
('purchase_param_status', 'submitted', '已提交', 'submitted', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
-- PUR-CH-01：历史 create_channel NULL → web
UPDATE purchase_plan_item SET create_channel = 'web' WHERE create_channel IS NULL;
UPDATE purchase_project SET create_channel = 'web' WHERE create_channel IS NULL;
UPDATE purchase_contract SET create_channel = 'web' WHERE create_channel IS NULL;
UPDATE purchase_acceptance SET create_channel = 'web' WHERE create_channel IS NULL;
UPDATE contract_payment SET create_channel = 'web' WHERE create_channel IS NULL;
UPDATE purchase_plan SET create_channel = 'web' WHERE create_channel IS NULL;

-- PUR-APPLY-REJECT-01：手工审核进程结果
DELETE FROM sys_dict WHERE dict_type = 'manual_audit_result';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('manual_audit_result', 'passed', '通过', 'passed', 1),
('manual_audit_result', 'rejected', '不通过', 'rejected', 2),
('manual_audit_result', 'record_only', '仅记录', 'record_only', 3)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- PUR-PAY-CONFIRM-01
DELETE FROM sys_dict WHERE dict_type = 'payment_confirm_status';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('payment_confirm_status', 'draft', '草稿', 'draft', 1),
('payment_confirm_status', 'confirmed', '已确认', 'confirmed', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- PUR-APPLY-REJECT-01：approval_status.in_review
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('approval_status', 'in_review', '审批中', 'in_review', 15)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- PUR-ACCEPT-PROC-01：整单验收结果 / 行验收结果
DELETE FROM sys_dict WHERE dict_type = 'acceptance_result';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('acceptance_result', 'in_progress', '进行中', 'in_progress', 1),
('acceptance_result', 'passed', '合格', 'passed', 2),
('acceptance_result', 'failed', '不合格', 'failed', 3),
('acceptance_result', 'partial_passed', '部分合格', 'partial_passed', 4)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

DELETE FROM sys_dict WHERE dict_type = 'line_accept_result';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('line_accept_result', 'pending', '待验', 'pending', 1),
('line_accept_result', 'passed', '合格', 'passed', 2),
('line_accept_result', 'failed', '不合格', 'failed', 3)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- 一次性回填：历史已验收单视为整单/行合格，并尽量挂上唯一匹配的合同明细（之后不再重跑）
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'purchase.accept_proc.backfill_v1') THEN
    UPDATE purchase_acceptance
    SET acceptance_result = 'passed'
    WHERE COALESCE(acceptance_result, 'in_progress') = 'in_progress'
      AND (acceptance_status = 'passed' OR approval_status = 'approved');

    UPDATE purchase_acceptance_device d
    SET line_accept_result = 'passed'
    FROM purchase_acceptance a
    WHERE d.acceptance_id = a.id
      AND COALESCE(d.is_deleted, 0) = 0
      AND COALESCE(d.line_accept_result, 'pending') = 'pending'
      AND a.acceptance_result = 'passed'
      AND (a.acceptance_status = 'passed' OR a.approval_status = 'approved');

    UPDATE purchase_acceptance_device d
    SET contract_item_id = ci.id,
        contract_id = ci.contract_id,
        contract_code = COALESCE(ci.contract_code, c.contract_code)
    FROM purchase_acceptance a
    JOIN purchase_contract_item ci ON ci.contract_id = a.contract_id AND COALESCE(ci.is_deleted, 0) = 0
    LEFT JOIN purchase_contract c ON c.id = ci.contract_id
    WHERE d.acceptance_id = a.id
      AND d.contract_item_id IS NULL
      AND COALESCE(d.is_deleted, 0) = 0
      AND d.device_name = ci.device_name
      AND COALESCE(d.specification, '') = COALESCE(ci.specification, '')
      AND (
        SELECT COUNT(*) FROM purchase_contract_item ci2
        WHERE ci2.contract_id = a.contract_id
          AND COALESCE(ci2.is_deleted, 0) = 0
          AND ci2.device_name = d.device_name
          AND COALESCE(ci2.specification, '') = COALESCE(d.specification, '')
      ) = 1;

    INSERT INTO sys_config (config_key, config_value, config_type, description, is_system, category_code, category_name, item_code, item_name, value1, sort_order)
    VALUES ('purchase.accept_proc.backfill_v1', 'done', 'text',
            'PUR-ACCEPT-PROC-01 历史验收结果/合同明细关联一次性回填', TRUE,
            'purchase', '采购参数', 'accept_proc_bf', '验收进程回填', 'done', 90);
  END IF;
END $$;

UPDATE purchase_acceptance_device d
SET acceptance_no = a.acceptance_no
FROM purchase_acceptance a
WHERE d.acceptance_id = a.id
  AND d.acceptance_no IS NULL
  AND a.acceptance_no IS NOT NULL;

UPDATE purchase_contract_item ci
SET occupied_qty = COALESCE((
      SELECT SUM(COALESCE(d.quantity, 0))
      FROM purchase_acceptance_device d
      JOIN purchase_acceptance a ON a.id = d.acceptance_id
      WHERE d.contract_item_id = ci.id
        AND COALESCE(d.is_deleted, 0) = 0
        AND COALESCE(a.is_deleted, 0) = 0
    ), 0)
WHERE COALESCE(ci.is_deleted, 0) = 0;

-- PUR-LICENSE-UI-01 / PUR-BUDGET-01 字典与参数
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('config_license_type', 'class_a', '甲类', 'class_a', 1),
('config_license_type', 'class_b', '乙类', 'class_b', 2),
('config_license_type', 'other', '其他', 'other', 3),
('license_handle_status', 'pending', '未办理', 'pending', 1),
('license_handle_status', 'processing', '办理中', 'processing', 2),
('license_handle_status', 'certified', '已获证', 'certified', 3),
('license_handle_status', 'expired', '已过期', 'expired', 4),
('license_handle_status', 'na', '不适用', 'na', 5),
('annual_budget_listed', 'yes', '是', 'yes', 1),
('annual_budget_listed', 'no', '否', 'no', 2),
('annual_budget_listed', 'unknown', '未知', 'unknown', 3)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

INSERT INTO sys_config (config_key, config_value, config_type, description, is_system, category_code, category_name, item_code, item_name, value1, sort_order)
SELECT 'purchase.license.bidding_gate', 'warn', 'text',
       '大型设备未获证进入招标：warn=仅预警（默认），block=硬拦', FALSE,
       'purchase', '采购参数', 'license_gate', '配置许可进招标', 'warn', 20
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'purchase.license.bidding_gate');

-- 仅补空值，不覆盖已录入
UPDATE purchase_plan_item
SET license_handle_status = CASE
  WHEN COALESCE(is_large_equipment, false) = true
    OR COALESCE(NULLIF(BTRIM(large_equipment_class), ''), '') <> ''
  THEN CASE
    WHEN COALESCE(NULLIF(BTRIM(config_license_no), ''), '') <> '' THEN 'certified'
    ELSE 'pending'
  END
  ELSE 'na'
END
WHERE license_handle_status IS NULL;

UPDATE purchase_plan
SET in_annual_budget = 'unknown'
WHERE in_annual_budget IS NULL;

-- 演示单给明确取值，避免列表全是「未知」（仍保留 unknown 字典项供业务未填）
UPDATE purchase_plan
SET in_annual_budget = 'yes'
WHERE plan_code IN ('PP-DEMO-APPROVED', 'PP-DEMO-LC-004')
  AND COALESCE(is_deleted, 0) = 0
  AND COALESCE(in_annual_budget, 'unknown') = 'unknown';

UPDATE purchase_plan
SET in_annual_budget = 'no'
WHERE plan_code = 'PP-DEMO-PENDING'
  AND COALESCE(is_deleted, 0) = 0
  AND COALESCE(in_annual_budget, 'unknown') = 'unknown';

UPDATE purchase_plan
SET budget_occupied_amount = total_budget
WHERE budget_occupied_amount IS NULL AND total_budget IS NOT NULL;

UPDATE purchase_plan
SET budget_year = plan_year
WHERE budget_year IS NULL AND plan_year IS NOT NULL;

UPDATE purchase_plan p
SET license_summary = s.hint
FROM (
  SELECT i.plan_id,
         CASE
           WHEN COUNT(*) FILTER (
             WHERE COALESCE(i.is_large_equipment, false) = true
                OR COALESCE(NULLIF(BTRIM(i.large_equipment_class), ''), '') <> ''
           ) = 0 THEN NULL
           WHEN COUNT(*) FILTER (
             WHERE (COALESCE(i.is_large_equipment, false) = true
                    OR COALESCE(NULLIF(BTRIM(i.large_equipment_class), ''), '') <> '')
               AND COALESCE(i.license_handle_status, 'pending') IS DISTINCT FROM 'certified'
           ) = 0 THEN '大型设备均已获证'
           ELSE '大型设备 ' || COUNT(*) FILTER (
             WHERE (COALESCE(i.is_large_equipment, false) = true
                    OR COALESCE(NULLIF(BTRIM(i.large_equipment_class), ''), '') <> '')
               AND COALESCE(i.license_handle_status, 'pending') IS DISTINCT FROM 'certified'
           ) || ' 行未获证'
         END AS hint
  FROM purchase_plan_item i
  WHERE COALESCE(i.is_deleted, 0) = 0
  GROUP BY i.plan_id
) s
WHERE p.id = s.plan_id
  AND p.license_summary IS NULL
  AND s.hint IS NOT NULL;

-- PUR-PROC-ABORT-01 / PUR-CONTRACT-CLOSE-01
DELETE FROM sys_dict WHERE dict_type = 'manual_audit_confirm_status';
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('manual_audit_confirm_status', 'draft', '草稿', 'draft', 1),
('manual_audit_confirm_status', 'confirmed', '已确认', 'confirmed', 2),
('manual_audit_confirm_status', 'aborted', '已中止', 'aborted', 3),
('manual_audit_confirm_status', 'superseded', '已取代', 'superseded', 4)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- WH-UI-35：历史单设备报废主单回填明细（可重复）
INSERT INTO device_scrap_item (
    id, scrap_id, scrap_no, device_id, device_code, device_name,
    original_value, net_value, created_at, updated_at, is_deleted
)
SELECT uuid_generate_v4(), s.id, s.scrap_no, s.device_id, s.device_code, s.device_name,
       s.original_value, s.net_value, COALESCE(s.created_at, NOW()), NOW(), 0
FROM device_scrap s
WHERE COALESCE(s.is_deleted, 0) = 0
  AND s.device_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM device_scrap_item i
      WHERE i.scrap_id = s.id
        AND COALESCE(i.is_deleted, 0) = 0
        AND i.device_id = s.device_id
  );

-- PUR-APPLY-SUSPEND-01：挂起字典 + 审批中文拆分
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('suspend_status', 'none', '否', 'none', 1),
('suspend_status', 'suspended', '已挂起', 'suspended', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

UPDATE sys_dict SET dict_label = '会签中'
WHERE dict_type = 'approval_status' AND dict_code = 'in_review' AND dict_label IS DISTINCT FROM '会签中';

-- PUR-APPLY-STATUS-FIELDS-01 字典 + 审核文案
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('submit_status', 'draft', '待提交', 'draft', 1),
('submit_status', 'submitted', '已提交', 'submitted', 2),
('submit_status', 'withdrawn', '已撤回', 'withdrawn', 3),
('purchase_phase', 'none', '未进入采购', 'none', 1),
('purchase_phase', 'bargaining', '议价中', 'bargaining', 2),
('purchase_phase', 'packaged', '已组包', 'packaged', 3),
('purchase_phase', 'bidding', '招标中', 'bidding', 4),
('purchase_phase', 'awarded', '已定标', 'awarded', 5),
('purchase_phase', 'contracted', '已签合同', 'contracted', 6),
('purchase_phase', 'accepting', '验收中', 'accepting', 7),
('purchase_phase', 'closed', '采购闭环', 'closed', 8),
('purchase_phase', 'aborted', '采购中止', 'aborted', 9)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

UPDATE sys_dict SET dict_label = '待审核'
WHERE dict_type = 'approval_status' AND dict_code = 'pending' AND dict_label IS DISTINCT FROM '待审核';

-- PUR-STATUS-ORTHO-01 批次1 字典
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('self_check_status', 'draft', '自查草稿', 'draft', 1),
('self_check_status', 'submitted', '已交自查', 'submitted', 2),
('self_check_status', 'passed', '自查通过', 'passed', 3),
('self_check_status', 'returned', '自查退回', 'returned', 4)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('package_lock_status', 'unlocked', '未锁定', 'unlocked', 1),
('package_lock_status', 'locked', '已锁定', 'locked', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('bid_publish_status', 'unpublished', '未发布', 'unpublished', 1),
('bid_publish_status', 'published', '已发布', 'published', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('purchase_method', 'public_bidding', '公开招标', 'public_bidding', 1),
('purchase_method', 'single_source', '单一来源', 'single_source', 2),
('purchase_method', 'invite_bid', '邀请招标', 'invite_bid', 3),
('purchase_method', 'competitive_negotiation', '竞争性谈判/磋商', 'competitive_negotiation', 4),
('purchase_method', 'inquiry', '询价', 'inquiry', 5),
('purchase_method', 'sole_source', '单一来源', 'sole_source', 6),
('purchase_method', 'in_house', '院内自主', 'in_house', 7),
('purchase_method', 'centralized', '集中采购', 'centralized', 8)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
-- §5.11：标包执行轴（与 bid_publish_status 正交）
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('bid_exec_status', 'none', '未进入执行', 'none', 1),
('bid_exec_status', 'clarifying', '澄清中', 'clarifying', 2),
('bid_exec_status', 'bidding', '招标中', 'bidding', 3),
('bid_exec_status', 'opened', '已开标', 'opened', 4),
('bid_exec_status', 'evaluating', '评标中', 'evaluating', 5),
('bid_exec_status', 'awarded', '已定标', 'awarded', 6)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('bargain_lock_status', 'unlocked', '未办结', 'unlocked', 1),
('bargain_lock_status', 'locked', '已办结', 'locked', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('contract_effect_status', 'draft', '草案', 'draft', 1),
('contract_effect_status', 'sent', '已送签', 'sent', 2),
('contract_effect_status', 'sealed', '已盖章', 'sealed', 3),
('contract_effect_status', 'effective', '已生效', 'effective', 4)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('acceptance_close_status', 'open', '未关闭', 'open', 1),
('acceptance_close_status', 'closed', '已关闭', 'closed', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('acceptance_structure', 'single_stage', '一单多阶段', 'single_stage', 1),
('acceptance_structure', 'multi_stage', '分段多单', 'multi_stage', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('accept_kind', 'arrival', '到货验收', 'arrival', 1),
('accept_kind', 'trial', '试运行验收', 'trial', 2),
('accept_kind', 'final', '终验', 'final', 3),
('accept_kind', 'combined', '合并验收', 'combined', 4),
('accept_kind', 'reinspect', '整改再验', 'reinspect', 5)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('accept_stage', 'none', '未开始', 'none', 1),
('accept_stage', 'arrival', '到货初验', 'arrival', 2),
('accept_stage', 'trial', '安装试运行', 'trial', 3),
('accept_stage', 'final', '终验办结', 'final', 4)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('convert_status', 'none', '未转正', 'none', 1),
('convert_status', 'ready', '可转正', 'ready', 2),
('convert_status', 'converted', '已转正', 'converted', 3)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
-- ORTHO §5.10：采购业务动作权限码（通用七钮之外）
-- PLT-BIZ-EVENT-01 / PUR-BACKFILL：申请域 + 会签 L2 事件码
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('doc_event_type', 'created', '创建', 'created', 1),
('doc_event_type', 'submit', '提交', 'submit', 2),
('doc_event_type', 'withdraw', '撤回', 'withdraw', 3),
('doc_event_type', 'accept', '受理', 'accept', 4),
('doc_event_type', 'return', '打回', 'return', 5),
('doc_event_type', 'reject', '整单不通过', 'reject', 6),
('doc_event_type', 'audit_complete', '审核完成', 'audit_complete', 7),
('doc_event_type', 'suspend', '挂起', 'suspend', 8),
('doc_event_type', 'resume', '恢复挂起', 'resume', 9),
('doc_event_type', 'confirm', '单据确认', 'confirm', 10),
('doc_event_type', 'void', '作废', 'void', 11),
('doc_event_type', 'manual_audit_confirm', '会签确认', 'manual_audit_confirm', 40),
('doc_event_type', 'manual_audit_abort', '会签中止', 'manual_audit_abort', 41),
('doc_event_type', 'manual_audit_supersede', '会签取代', 'manual_audit_supersede', 42),
('doc_event_type', 'package_lock', '组包锁定', 'package_lock', 50),
('doc_event_type', 'self_check_submit', '提交自查', 'self_check_submit', 51),
('doc_event_type', 'self_check_pass', '自查通过', 'self_check_pass', 52),
('doc_event_type', 'self_check_return', '自查退回', 'self_check_return', 53),
('doc_event_type', 'bid_publish', '标包发布', 'bid_publish', 54),
('doc_event_type', 'clarify', '澄清', 'clarify', 55),
('doc_event_type', 'bid_open', '开标', 'bid_open', 56),
('doc_event_type', 'bid_eval', '评标', 'bid_eval', 57),
('doc_event_type', 'phase_award', '定标', 'phase_award', 58),
('doc_event_type', 'phase_bidding', '招标中', 'phase_bidding', 59),
('doc_event_type', 'notice', '公示', 'notice', 60),
('doc_event_type', 'prequal', '预审', 'prequal', 61),
('doc_event_type', 'negotiate', '谈判', 'negotiate', 62),
('doc_event_type', 'bid_pre', '招标前', 'bid_pre', 63),
('doc_event_type', 'bid_ing', '招标中', 'bid_ing', 64),
('doc_event_type', 'bid_done', '招标完成', 'bid_done', 65),
('doc_event_type', 'contract_sign', '送签', 'contract_sign', 66),
('doc_event_type', 'contract_seal', '盖章', 'contract_seal', 67),
('doc_event_type', 'contract_effect', '合同生效', 'contract_effect', 68),
('doc_event_type', 'budget_source', '预算来源', 'budget_source', 69),
('doc_event_type', 'budget_verify', '预算核验', 'budget_verify', 70),
('doc_event_type', 'budget_occupy', '预算占用', 'budget_occupy', 71),
('doc_event_type', 'draft', '草稿', 'draft', 12),
('doc_event_type', 'resubmit', '重新提交', 'resubmit', 13),
('doc_event_type', 'manual_audit', '会签进程', 'manual_audit', 39),
('doc_event_type', 'phase_bargaining', '进入议价', 'phase_bargaining', 72),
('doc_event_type', 'phase_packaged', '已组包', 'phase_packaged', 73),
('doc_event_type', 'phase_awarded', '已定标', 'phase_awarded', 74),
('doc_event_type', 'phase_contracted', '已签合同', 'phase_contracted', 75),
('doc_event_type', 'phase_accepting', '验收中', 'phase_accepting', 76),
('doc_event_type', 'phase_closed', '采购闭环', 'phase_closed', 77),
('doc_event_type', 'phase_aborted', '采购中止', 'phase_aborted', 78)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('button_perm', 'pur_package_lock', '组包锁定', 'pur_package_lock', 100),
('button_perm', 'pur_self_check_submit', '提交办内自查', 'pur_self_check_submit', 101),
('button_perm', 'pur_self_check_pass', '办内自查通过/退回', 'pur_self_check_pass', 102),
('button_perm', 'pur_bid_publish', '标包发布', 'pur_bid_publish', 103),
('button_perm', 'pur_bid_exec', '标包执行推进', 'pur_bid_exec', 104),
('button_perm', 'pur_acceptance_stage', '验收阶段推进', 'pur_acceptance_stage', 105),
('button_perm', 'pur_acceptance_close', '验收办结关闭', 'pur_acceptance_close', 106)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- PUR-TRACE-SLOT-01：台份状态
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('purchase_unit_slot_status', 'unbound', '待绑定', 'unbound', 1),
('purchase_unit_slot_status', 'bound', '已绑定', 'bound', 2),
('purchase_unit_slot_status', 'superseded', '已折返', 'superseded', 3),
('purchase_unit_slot_status', 'cancelled', '已取消', 'cancelled', 4)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

-- PUR-TRACE-SLOT-01：已确认申请若尚无台份，按明细数量幂等补齐（链行须已存在）
INSERT INTO purchase_unit_slot (
    id, slot_no, chain_id, chain_no, plan_id, plan_code, plan_item_id, unit_seq,
    intended_name, status, is_deleted, created_by_name, create_channel
)
SELECT uuid_generate_v4(),
       x.chain_no || '-U' || LPAD(x.unit_seq::text, 2, '0'),
       x.chain_id, x.chain_no, x.plan_id, x.plan_code, x.plan_item_id, x.unit_seq,
       x.intended_name, 'unbound', 0, '数据修补', 'web'
FROM (
    SELECT c.id AS chain_id, c.chain_no, p.id AS plan_id, p.plan_code, i.id AS plan_item_id,
           COALESCE(i.device_name, p.device_name) AS intended_name,
           ROW_NUMBER() OVER (PARTITION BY c.id ORDER BY i.id NULLS LAST, gs.n) AS unit_seq
    FROM purchase_plan p
    JOIN purchase_biz_chain c ON c.chain_no = p.business_chain_no AND COALESCE(c.is_deleted, 0) = 0
      AND COALESCE(c.status, 'open') <> 'cancelled'
    LEFT JOIN purchase_plan_item i ON i.plan_id = p.id AND COALESCE(i.is_deleted, 0) = 0
    JOIN LATERAL generate_series(
        1,
        GREATEST(1, ROUND(COALESCE(i.quantity, p.quantity, 1))::int)
    ) AS gs(n) ON TRUE
    WHERE COALESCE(p.is_deleted, 0) = 0
      AND COALESCE(p.apply_confirm_status, '') = 'confirmed'
      AND NOT EXISTS (
          SELECT 1 FROM purchase_unit_slot s
          WHERE s.chain_id = c.id AND COALESCE(s.is_deleted, 0) = 0
      )
) x
WHERE NOT EXISTS (
    SELECT 1 FROM purchase_unit_slot s2
    WHERE s2.slot_no = x.chain_no || '-U' || LPAD(x.unit_seq::text, 2, '0')
      AND COALESCE(s2.is_deleted, 0) = 0
);

-- 已绑定正式关联的台账：把本链第一台未绑定台份绑上
UPDATE purchase_unit_slot s
SET status = 'bound',
    device_id = l.device_id,
    device_code = l.device_code,
    device_name = l.device_name,
    serial_number = d.serial_number,
    updated_at = NOW()
FROM device_lifecycle_link l
JOIN medical_device d ON d.id = l.device_id AND COALESCE(d.is_deleted, 0) = 0
WHERE s.chain_id = l.chain_id
  AND COALESCE(s.is_deleted, 0) = 0
  AND COALESCE(l.is_deleted, 0) = 0
  AND l.link_type = 'formal'
  AND s.status = 'unbound'
  AND s.unit_seq = (
      SELECT MIN(s2.unit_seq) FROM purchase_unit_slot s2
      WHERE s2.chain_id = s.chain_id AND COALESCE(s2.is_deleted, 0) = 0 AND s2.status = 'unbound'
  )
  AND NOT EXISTS (
      SELECT 1 FROM purchase_unit_slot sx
      WHERE sx.device_id = l.device_id AND COALESCE(sx.is_deleted, 0) = 0 AND sx.status = 'bound'
  );

-- PUR-TRACE-SLOT-01：演示折返链按当前有效台份回写取代关系（勿写死种子 UUID）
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

-- SYS-USER-DEPT-PERIOD-01：无已确认段的未删用户按当前科室回填开放段
INSERT INTO sys_user_dept_period (
  id, user_id, username, real_name, dept_id, dept_code, dept_name,
  effective_from, effective_to, change_reason, source_mode, confirm_status,
  confirmed_at, confirmed_by_name, create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), u.id, u.username, u.real_name, u.dept_id, d.dept_code, d.dept_name,
       COALESCE(u.created_at, NOW()), NULL, NULL, 'system', 'confirmed',
       NOW(), 'system', 'web', 'system', 0
FROM sys_user u
LEFT JOIN department d ON d.id = u.dept_id AND COALESCE(d.is_deleted, 0) = 0
WHERE COALESCE(u.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM sys_user_dept_period p
      WHERE p.user_id = u.id
        AND p.confirm_status = 'confirmed'
        AND COALESCE(p.is_deleted, 0) = 0
  );

-- SYS-USER-WH-PERIOD-01：无已确认段的未删用户按当前仓库回填开放段
INSERT INTO sys_user_warehouse_period (
  id, user_id, username, real_name, warehouse_id, warehouse_code, warehouse_name,
  effective_from, effective_to, change_reason, source_mode, confirm_status,
  confirmed_at, confirmed_by_name, create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), u.id, u.username, u.real_name, u.warehouse_id, w.warehouse_code, w.warehouse_name,
       COALESCE(u.created_at, NOW()), NULL, NULL, 'system', 'confirmed',
       NOW(), 'system', 'web', 'system', 0
FROM sys_user u
LEFT JOIN warehouse w ON w.id = u.warehouse_id AND COALESCE(w.is_deleted, 0) = 0
WHERE COALESCE(u.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM sys_user_warehouse_period p
      WHERE p.user_id = u.id
        AND p.confirm_status = 'confirmed'
        AND COALESCE(p.is_deleted, 0) = 0
  );

-- AST-MANAGE-DEPT-PERIOD-01
INSERT INTO device_manage_dept_period (
  id, device_id, device_code, device_name, manage_dept_id, manage_dept_code, manage_dept_name,
  effective_from, effective_to, change_reason, source_mode, confirm_status,
  confirmed_at, confirmed_by_name, create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), d.id, d.device_code, d.device_name, d.manage_dept_id, mgr.dept_code, mgr.dept_name,
       COALESCE(d.created_at, NOW()), NULL, NULL, 'system', 'confirmed',
       NOW(), 'system', 'web', 'system', 0
FROM medical_device d
LEFT JOIN department mgr ON mgr.id = d.manage_dept_id AND COALESCE(mgr.is_deleted, 0) = 0
WHERE COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM device_manage_dept_period p
      WHERE p.device_id = d.id AND p.confirm_status = 'confirmed' AND COALESCE(p.is_deleted, 0) = 0
  );

-- AST-DEVICE-STATUS-PERIOD-01
INSERT INTO device_status_period (
  id, device_id, device_code, device_name, device_status,
  effective_from, effective_to, change_reason, source_mode, confirm_status,
  confirmed_at, confirmed_by_name, create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), d.id, d.device_code, d.device_name, d.device_status,
       COALESCE(d.created_at, NOW()), NULL, NULL, 'system', 'confirmed',
       NOW(), 'system', 'web', 'system', 0
FROM medical_device d
WHERE COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM device_status_period p
      WHERE p.device_id = d.id AND p.confirm_status = 'confirmed' AND COALESCE(p.is_deleted, 0) = 0
  );

INSERT INTO department_campus_period (
  id, dept_id, dept_code, dept_name, campus_id, campus_code, campus_name,
  effective_from, effective_to, source_mode, confirm_status, confirmed_at, confirmed_by_name, create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), d.id, d.dept_code, d.dept_name, d.campus_id, c.campus_code, c.campus_name,
       COALESCE(d.created_at, NOW()), NULL, 'system', 'confirmed', NOW(), 'system', 'web', 'system', 0
FROM department d
LEFT JOIN campus c ON c.id = d.campus_id
WHERE COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM department_campus_period p
      WHERE p.dept_id = d.id AND p.confirm_status = 'confirmed' AND COALESCE(p.is_deleted, 0) = 0
  );

INSERT INTO department_parent_period (
  id, dept_id, dept_code, dept_name, parent_id, parent_code, parent_name,
  effective_from, effective_to, source_mode, confirm_status, confirmed_at, confirmed_by_name, create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), d.id, d.dept_code, d.dept_name, d.parent_id, pdept.dept_code, pdept.dept_name,
       COALESCE(d.created_at, NOW()), NULL, 'system', 'confirmed', NOW(), 'system', 'web', 'system', 0
FROM department d
LEFT JOIN department pdept ON pdept.id = d.parent_id AND COALESCE(pdept.is_deleted, 0) = 0
WHERE COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM department_parent_period p
      WHERE p.dept_id = d.id AND p.confirm_status = 'confirmed' AND COALESCE(p.is_deleted, 0) = 0
  );

INSERT INTO department_manager_period (
  id, dept_id, dept_code, dept_name, manager_id, manager_name,
  effective_from, effective_to, source_mode, confirm_status, confirmed_at, confirmed_by_name, create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), d.id, d.dept_code, d.dept_name, d.manager_id, u.real_name,
       COALESCE(d.created_at, NOW()), NULL, 'system', 'confirmed', NOW(), 'system', 'web', 'system', 0
FROM department d
LEFT JOIN sys_user u ON u.id = d.manager_id AND COALESCE(u.is_deleted, 0) = 0
WHERE COALESCE(d.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM department_manager_period p
      WHERE p.dept_id = d.id AND p.confirm_status = 'confirmed' AND COALESCE(p.is_deleted, 0) = 0
  );

INSERT INTO warehouse_campus_period (
  id, warehouse_id, warehouse_code, warehouse_name, campus_id, campus_code, campus_name,
  effective_from, effective_to, source_mode, confirm_status, confirmed_at, confirmed_by_name, create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), w.id, w.warehouse_code, w.warehouse_name, w.campus_id, c.campus_code, c.campus_name,
       COALESCE(w.created_at, NOW()), NULL, 'system', 'confirmed', NOW(), 'system', 'web', 'system', 0
FROM warehouse w
LEFT JOIN campus c ON c.id = w.campus_id
WHERE COALESCE(w.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM warehouse_campus_period p
      WHERE p.warehouse_id = w.id AND p.confirm_status = 'confirmed' AND COALESCE(p.is_deleted, 0) = 0
  );

INSERT INTO warehouse_dept_period (
  id, warehouse_id, warehouse_code, warehouse_name, dept_id, dept_code, dept_name,
  effective_from, effective_to, source_mode, confirm_status, confirmed_at, confirmed_by_name, create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), w.id, w.warehouse_code, w.warehouse_name, w.dept_id, d.dept_code, d.dept_name,
       COALESCE(w.created_at, NOW()), NULL, 'system', 'confirmed', NOW(), 'system', 'web', 'system', 0
FROM warehouse w
LEFT JOIN department d ON d.id = w.dept_id AND COALESCE(d.is_deleted, 0) = 0
WHERE COALESCE(w.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM warehouse_dept_period p
      WHERE p.warehouse_id = w.id AND p.confirm_status = 'confirmed' AND COALESCE(p.is_deleted, 0) = 0
  );

INSERT INTO warehouse_manager_period (
  id, warehouse_id, warehouse_code, warehouse_name, manager_id, manager_name,
  effective_from, effective_to, source_mode, confirm_status, confirmed_at, confirmed_by_name, create_channel, created_by_name, is_deleted
)
SELECT uuid_generate_v4(), w.id, w.warehouse_code, w.warehouse_name, w.manager_id, u.real_name,
       COALESCE(w.created_at, NOW()), NULL, 'system', 'confirmed', NOW(), 'system', 'web', 'system', 0
FROM warehouse w
LEFT JOIN sys_user u ON u.id = w.manager_id AND COALESCE(u.is_deleted, 0) = 0
WHERE COALESCE(w.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM warehouse_manager_period p
      WHERE p.warehouse_id = w.id AND p.confirm_status = 'confirmed' AND COALESCE(p.is_deleted, 0) = 0
  );

-- MOB-14：存量角色按对应 Web 菜单码回填独立移动菜单码
DO $$
DECLARE
  rec RECORD;
  menus jsonb;
  mapping text[][] := ARRAY[
    ARRAY['asset_device','mob_device_lookup'],
    ARRAY['ops_repair','mob_repair'],
    ARRAY['ops_repair','mob_my_repair'],
    ARRAY['ops_repair','mob_repair_verify'],
    ARRAY['ops_repair','mob_engineer'],
    ARRAY['asset_inventory','mob_inventory'],
    ARRAY['warehouse_inventory','mob_inventory'],
    ARRAY['asset_dept_inventory_apply','mob_inventory'],
    ARRAY['asset_inventory','mob_label_reprint'],
    ARRAY['qc_adverse_report','mob_adverse'],
    ARRAY['qc_adverse_query','mob_adverse'],
    ARRAY['qc_adverse','mob_adverse'],
    ARRAY['shared_loan','mob_shared'],
    ARRAY['shared_return','mob_shared'],
    ARRAY['purchase_front','mob_purchase_front'],
    ARRAY['purchase_device_param','mob_purchase_param'],
    ARRAY['power_tag','mob_power_tag'],
    ARRAY['power_station','mob_power_station'],
    ARRAY['ops_maintain','mob_maintain'],
    ARRAY['ops_inspect','mob_inspect'],
    ARRAY['pm_execution','mob_pm'],
    ARRAY['ops_metrology','mob_metrology'],
    ARRAY['asset_dept_inventory_apply','mob_dept_inventory'],
    ARRAY['asset_dept_inventory_report','mob_dept_inventory_report']
  ];
  pair text[];
BEGIN
  FOR rec IN SELECT id, permissions FROM sys_role WHERE COALESCE(is_deleted, 0) = 0 LOOP
    menus := COALESCE(rec.permissions->'menus', '[]'::jsonb);
    IF menus @> '"*"'::jsonb THEN
      CONTINUE;
    END IF;
    FOREACH pair SLICE 1 IN ARRAY mapping LOOP
      IF menus @> to_jsonb(pair[1]) AND NOT (menus @> to_jsonb(pair[2])) THEN
        menus := menus || to_jsonb(pair[2]);
      END IF;
    END LOOP;
    -- 原先工作台未按菜单码隐藏的入口：角色只要有任意菜单即回填
    IF jsonb_array_length(menus) > 0 THEN
      FOREACH pair SLICE 1 IN ARRAY ARRAY[
        ARRAY['mob_device_lookup'], ARRAY['mob_repair'], ARRAY['mob_my_repair'],
        ARRAY['mob_repair_verify'], ARRAY['mob_engineer'], ARRAY['mob_inventory'],
        ARRAY['mob_label_reprint'], ARRAY['mob_adverse'], ARRAY['mob_maintain'],
        ARRAY['mob_inspect'], ARRAY['mob_pm'], ARRAY['mob_metrology']
      ] LOOP
        IF NOT (menus @> to_jsonb(pair[1])) THEN
          menus := menus || to_jsonb(pair[1]);
        END IF;
      END LOOP;
    END IF;
    UPDATE sys_role
    SET permissions = jsonb_set(COALESCE(permissions, '{}'::jsonb), '{menus}', menus, true),
        updated_at = NOW()
    WHERE id = rec.id
      AND COALESCE(permissions->'menus', '[]'::jsonb) IS DISTINCT FROM menus;
  END LOOP;
END $$;




