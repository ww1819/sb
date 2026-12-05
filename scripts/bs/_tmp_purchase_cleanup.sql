-- PLT-PUR-CLEAN-01：废弃列清理 + 关联表确保 + 演示数据修正（可重复）

-- 1) 关联表
CREATE TABLE IF NOT EXISTS purchase_doc_item_device (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    item_entity_type VARCHAR(64) NOT NULL,
    item_id UUID NOT NULL,
    doc_entity_type VARCHAR(64) NOT NULL,
    doc_id UUID NOT NULL,
    biz_no VARCHAR(50),
    device_id UUID NOT NULL,
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID,
    deleted_by_name VARCHAR(100),
    create_channel VARCHAR(20),
    update_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_doc_item_device_active
    ON purchase_doc_item_device(item_entity_type, item_id, device_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_doc_item_device_doc
    ON purchase_doc_item_device(doc_entity_type, doc_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_doc_item_device_device
    ON purchase_doc_item_device(device_id) WHERE is_deleted = 0;

-- 2) 废弃列：明细上的 device_id/device_code（关联改走 purchase_doc_item_device）
ALTER TABLE purchase_plan_item DROP COLUMN IF EXISTS device_id;
ALTER TABLE purchase_plan_item DROP COLUMN IF EXISTS device_code;

-- 3) 演示计划补明细（此前仅有头表+审核进程）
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

-- 4) 审核进程已全部确认的演示单：同步申请确认状态（对齐 UI-07）
UPDATE purchase_plan p
SET apply_confirm_status = 'confirmed',
    confirmed_at = COALESCE(p.confirmed_at, NOW()),
    confirmed_by_name = COALESCE(NULLIF(TRIM(p.confirmed_by_name), ''), '演示种子'),
    updated_at = NOW()
WHERE p.plan_code IN ('PP-DEMO-APPROVED')
  AND COALESCE(p.is_deleted, 0) = 0
  AND COALESCE(p.apply_confirm_status, 'draft') <> 'confirmed'
  AND EXISTS (
      SELECT 1 FROM biz_manual_audit_process m
      WHERE m.entity_type = 'purchase_plan' AND m.entity_id = p.id AND COALESCE(m.is_deleted, 0) = 0
  )
  AND NOT EXISTS (
      SELECT 1 FROM biz_manual_audit_process m
      WHERE m.entity_type = 'purchase_plan' AND m.entity_id = p.id AND COALESCE(m.is_deleted, 0) = 0
        AND COALESCE(m.confirm_status, '') <> 'confirmed'
  );

-- 5) 已确认但无明细的历史脏数据：回退为未确认（避免门禁语义矛盾）
UPDATE purchase_plan p
SET apply_confirm_status = 'draft',
    confirmed_at = NULL,
    confirmed_by = NULL,
    confirmed_by_name = NULL,
    updated_at = NOW()
WHERE COALESCE(p.is_deleted, 0) = 0
  AND COALESCE(p.apply_confirm_status, '') = 'confirmed'
  AND NOT EXISTS (SELECT 1 FROM purchase_plan_item i WHERE i.plan_id = p.id);

-- 6) 孤儿审核进程软删
UPDATE biz_manual_audit_process m
SET is_deleted = 1,
    deleted_at = NOW(),
    deleted_by_name = COALESCE(deleted_by_name, 'cleanup')
WHERE m.entity_type = 'purchase_plan'
  AND COALESCE(m.is_deleted, 0) = 0
  AND NOT EXISTS (
      SELECT 1 FROM purchase_plan p WHERE p.id = m.entity_id AND COALESCE(p.is_deleted, 0) = 0
  );

-- 7) 结构版本戳（若表存在）
UPDATE meis_schema_structure SET applied_version = 6, updated_at = NOW()
WHERE EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'meis_schema_structure');
