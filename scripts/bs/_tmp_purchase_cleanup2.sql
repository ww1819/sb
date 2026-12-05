-- 无明细且非演示种子的申请单软删（脏数据）
UPDATE purchase_plan p
SET is_deleted = 1,
    deleted_at = NOW(),
    deleted_by_name = COALESCE(deleted_by_name, 'cleanup'),
    updated_at = NOW()
WHERE COALESCE(p.is_deleted, 0) = 0
  AND p.plan_code NOT LIKE 'PP-DEMO-%'
  AND NOT EXISTS (SELECT 1 FROM purchase_plan_item i WHERE i.plan_id = p.id);

-- 无明细单据上的审核进程一并软删
UPDATE biz_manual_audit_process m
SET is_deleted = 1,
    deleted_at = COALESCE(deleted_at, NOW()),
    deleted_by_name = COALESCE(deleted_by_name, 'cleanup')
WHERE m.entity_type = 'purchase_plan'
  AND COALESCE(m.is_deleted, 0) = 0
  AND EXISTS (
    SELECT 1 FROM purchase_plan p
    WHERE p.id = m.entity_id AND COALESCE(p.is_deleted, 0) = 1
  );