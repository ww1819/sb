# -*- coding: utf-8 -*-
from pathlib import Path

biz = Path(r"d:\sb_project\sb\meis-tenant\src\main\resources\db\migrations\tenant\R__columns_biz.sql")
block = """
-- ---------- purchase_plan 受理固化 + 填报快照 PUR-APPLY-ACCEPT-01 ----------

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS accept_status VARCHAR(20) NOT NULL DEFAULT 'none';

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS accepted_at TIMESTAMPTZ;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS accepted_by UUID;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS accepted_by_name VARCHAR(100);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS accept_channel VARCHAR(20);

COMMENT ON COLUMN purchase_plan.accept_status IS '受理状态 none|accepted（PUR-APPLY-ACCEPT-01）';

COMMENT ON COLUMN purchase_plan.accepted_at IS '受理时间';

COMMENT ON COLUMN purchase_plan.accepted_by IS '受理人';

COMMENT ON COLUMN purchase_plan.accepted_by_name IS '受理人姓名快照';

COMMENT ON COLUMN purchase_plan.accept_channel IS '受理途径 web/app/mp';

UPDATE purchase_plan SET accept_status = 'none' WHERE accept_status IS NULL OR TRIM(accept_status) = '';

CREATE TABLE IF NOT EXISTS purchase_plan_fill_snapshot (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    plan_id UUID NOT NULL REFERENCES purchase_plan(id),

    plan_code VARCHAR(30),

    snapshot_type VARCHAR(20) NOT NULL,

    payload JSONB NOT NULL,

    create_channel VARCHAR(20),

    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,

    created_by UUID,

    updated_by UUID,

    created_by_name VARCHAR(100),

    updated_by_name VARCHAR(100),

    is_deleted SMALLINT NOT NULL DEFAULT 0,

    deleted_at TIMESTAMP WITH TIME ZONE,

    deleted_by UUID,

    deleted_by_name VARCHAR(100)

);

COMMENT ON TABLE purchase_plan_fill_snapshot IS '采购申请填报快照（受理/打回；PUR-APPLY-ACCEPT-01）';

COMMENT ON COLUMN purchase_plan_fill_snapshot.snapshot_type IS 'accept|return';

COMMENT ON COLUMN purchase_plan_fill_snapshot.payload IS '主表关键字段+items明细 JSON';

CREATE INDEX IF NOT EXISTS idx_plan_fill_snapshot_plan ON purchase_plan_fill_snapshot (plan_id, created_at DESC);

"""
text = biz.read_text(encoding="utf-8")
if "PUR-APPLY-ACCEPT-01" not in text:
    biz.write_text(text.rstrip() + "\n" + block, encoding="utf-8")
    print("biz OK")
else:
    print("biz already")

fix = Path(r"d:\sb_project\sb\meis-tenant\src\main\resources\db\migrations\tenant\R__data_fix.sql")
dt = fix.read_text(encoding="utf-8")
dict_block = """
-- 采购申请受理状态（PUR-APPLY-ACCEPT-01）
INSERT INTO sys_dict (dict_type, dict_code, dict_label, dict_value, sort_order) VALUES
('accept_status', 'none', '未受理', 'none', 1),
('accept_status', 'accepted', '已受理', 'accepted', 2)
ON CONFLICT (dict_type, dict_code) DO UPDATE SET dict_label = EXCLUDED.dict_label, dict_value = EXCLUDED.dict_value, sort_order = EXCLUDED.sort_order;

"""
if "accept_status" not in dt:
    dt = dt.replace(
        "-- 采购申请作废状态（PLT-APPLY-UI-07）",
        dict_block + "-- 采购申请作废状态（PLT-APPLY-UI-07）",
        1,
    )
    fix.write_text(dt, encoding="utf-8")
    print("dict OK")
else:
    print("dict already")

prop = Path(r"d:\sb_project\sb\meis-tenant\src\main\resources\meis-schema-structure.properties")
pt = prop.read_text(encoding="utf-8")
if "structure-version=22" in pt:
    prop.write_text(pt.replace("structure-version=22", "structure-version=23"), encoding="utf-8")
    print("ver 23")
else:
    print("ver state:", pt.strip())

# V1 sync: append CREATE TABLE IF NOT EXISTS near purchase_plan reject cols
v1 = Path(r"d:\sb_project\sb\meis-tenant\src\main\resources\db\migrations\tenant\V1__tables.sql")
vt = v1.read_text(encoding="utf-8")
if "purchase_plan_fill_snapshot" not in vt:
    v1_block = """
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS accept_status VARCHAR(20) NOT NULL DEFAULT 'none';
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS accepted_at TIMESTAMPTZ;
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS accepted_by UUID;
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS accepted_by_name VARCHAR(100);
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS accept_channel VARCHAR(20);
COMMENT ON COLUMN purchase_plan.accept_status IS '受理状态 none|accepted（PUR-APPLY-ACCEPT-01）';

CREATE TABLE IF NOT EXISTS purchase_plan_fill_snapshot (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    plan_id UUID NOT NULL REFERENCES purchase_plan(id),
    plan_code VARCHAR(30),
    snapshot_type VARCHAR(20) NOT NULL,
    payload JSONB NOT NULL,
    create_channel VARCHAR(20),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID,
    deleted_by_name VARCHAR(100)
);
COMMENT ON TABLE purchase_plan_fill_snapshot IS '采购申请填报快照（受理/打回；PUR-APPLY-ACCEPT-01）';
"""
    marker = "COMMENT ON COLUMN purchase_plan.rejected_by_name IS '整单不通过操作人姓名快照';"
    if marker in vt:
        vt = vt.replace(marker, marker + "\n" + v1_block, 1)
        v1.write_text(vt, encoding="utf-8")
        print("V1 OK")
    else:
        print("V1 marker missing")
else:
    print("V1 already")
