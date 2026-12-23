-- =============================================================================

-- ?? schema ?????????? R__??? ???????

-- =============================================================================

-- ???R__columns_biz.sql??????columns_audit ? columns_biz ? data_fix?

-- ???

--   1. ??? / ???? ? ?? V1__tables.sql

--   2. ?????????????ALTER TABLE ... ADD COLUMN / FK / RENAME / DROP COLUMN

--   3. ?? CREATE TABLE / CREATE INDEX?? V1 / V2__indexes?

--   4. ????? R__columns_audit.sql?????? R__data_fix.sql

--   5. ?????? COMMENT ON

-- =============================================================================



ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS audit_status VARCHAR(20) DEFAULT 'pending';

-- ---------- repair_workorder?????? ----------

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS repair_sub_status VARCHAR(30);

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS dispatch_started_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS accepted_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS closed_at TIMESTAMP WITH TIME ZONE;

-- ---------- ????????? ----------

ALTER TABLE supplier ADD COLUMN IF NOT EXISTS pinyin_code VARCHAR(50);

ALTER TABLE manufacturer ADD COLUMN IF NOT EXISTS pinyin_code VARCHAR(50);

ALTER TABLE department ADD COLUMN IF NOT EXISTS pinyin_code VARCHAR(50);

ALTER TABLE warehouse ADD COLUMN IF NOT EXISTS warehouse_type VARCHAR(30) DEFAULT 'device';

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS asset_category_id UUID;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS finance_category_id UUID;

ALTER TABLE asset_category ADD COLUMN IF NOT EXISTS depreciation_years INTEGER;

ALTER TABLE asset_category ADD COLUMN IF NOT EXISTS residual_rate DECIMAL(5,2);

ALTER TABLE finance_category ADD COLUMN IF NOT EXISTS account_subject VARCHAR(50);

ALTER TABLE finance_category ADD COLUMN IF NOT EXISTS fund_source VARCHAR(50);

-- ?? 68 ?????? 8 ??? 68010101???? VARCHAR(6) ??

ALTER TABLE medical_device_category ALTER COLUMN category_code TYPE VARCHAR(16);

ALTER TABLE medical_device_category ALTER COLUMN parent_code TYPE VARCHAR(16);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS residual_rate DECIMAL(5,2);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS accrued_disposal_cost DECIMAL(15,2);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS depreciation_start_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS depreciated_months INTEGER;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS estimated_useful_life_months INTEGER;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS monthly_depreciation_rate DECIMAL(8,4);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS depreciation_status VARCHAR(20);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS contract_name VARCHAR(200);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS contract_sign_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS contract_price DECIMAL(15,2);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS contract_submit_time TIMESTAMPTZ;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS bid_win_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS supply_notice_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS delivery_deadline DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS first_acceptance_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS second_acceptance_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS warranty_expiry_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS maintenance_company VARCHAR(200);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS maintenance_phone VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS supplier_phone VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS supplier_contact VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS maintenance_engineer VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS material_category_code VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS material_group VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS asset_class_code VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS asset_class_name VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS kingdee_asset_code VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS invoice_no VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS invoice_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS expense_item_code VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS expense_item_name VARCHAR(200);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS fund_source VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS lease_fee_per_use DECIMAL(12,2);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS lease_fee_per_day DECIMAL(12,2);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS supplier_uscc VARCHAR(30);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS maintenance_uscc VARCHAR(30);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS manufacturer_uscc VARCHAR(30);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS electronic_tag_barcode VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS boot_current_min_ma DECIMAL(10,2);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS boot_current_max_ma DECIMAL(10,2);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS risk_assessment VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS inventory_category VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS after_sales_engineer VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS after_sales_engineer_phone VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS warranty_start_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS warranty_service_end_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS warranty_period_years INTEGER;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS warranty_type VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS has_network_function BOOLEAN;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS same_batch_purchase_count INTEGER;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS standard_function_count INTEGER;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS purchase_expected_benefit VARCHAR(200);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS rated_workload VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS device_unit VARCHAR(30);

-- AST-UI-02?????? FK ? unit_dict??? spare_part??? device_unit ??? R__data_fix ??

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS unit_id UUID;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS manage_dept_id UUID;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS location_floor VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS room_number VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS card_code VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS use_dept_head VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS manage_dept_head VARCHAR(100);

-- ??? finance_category ?? asset ?? category_code/category_name???? finance_code/finance_name

DO $finance_cat_fix$

BEGIN

    IF EXISTS (

        SELECT 1 FROM information_schema.columns

        WHERE table_schema = current_schema() AND table_name = 'finance_category' AND column_name = 'category_code'

    ) AND NOT EXISTS (

        SELECT 1 FROM information_schema.columns

        WHERE table_schema = current_schema() AND table_name = 'finance_category' AND column_name = 'finance_code'

    ) THEN

        ALTER TABLE finance_category RENAME COLUMN category_code TO finance_code;

        ALTER TABLE finance_category RENAME COLUMN category_name TO finance_name;

    END IF;

END $finance_cat_fix$;

-- ---------- ????????????? ----------

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS specification VARCHAR(200);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS registration_no VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS production_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS service_life_years INTEGER;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS calibration_period_days INTEGER;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS last_calibration_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS next_calibration_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS service_expiry_date DATE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS service_expiry_basis VARCHAR(30);

COMMENT ON COLUMN medical_device.service_expiry_basis IS 'AST-EXP-01：使用到期推算锚点 enable/production/acceptance/purchase/created';

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS extension_data JSONB DEFAULT '{}'::jsonb;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS warehouse_id UUID;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS is_metrology BOOLEAN DEFAULT FALSE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS is_maintain_device BOOLEAN DEFAULT FALSE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS is_inspection_device BOOLEAN DEFAULT FALSE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS pinyin_code VARCHAR(50);

COMMENT ON COLUMN medical_device.pinyin_code IS '拼音简码（设备名称首拼；检索）';

CREATE INDEX IF NOT EXISTS idx_medical_device_pinyin_code ON medical_device(pinyin_code);

-- ---------- ????????????? ----------

ALTER TABLE spare_part ADD COLUMN IF NOT EXISTS model VARCHAR(100);

ALTER TABLE spare_part ADD COLUMN IF NOT EXISTS unit_id UUID;

ALTER TABLE spare_part ADD COLUMN IF NOT EXISTS manufacturer_id UUID;

ALTER TABLE spare_part ADD COLUMN IF NOT EXISTS warehouse_id UUID;

ALTER TABLE spare_part_transaction ADD COLUMN IF NOT EXISTS ref_no VARCHAR(50);

ALTER TABLE spare_part_transaction ADD COLUMN IF NOT EXISTS remark TEXT;

-- ---------- ?????????/??/???? ----------

ALTER TABLE maintenance_template ADD COLUMN IF NOT EXISTS template_code VARCHAR(30);

ALTER TABLE maintenance_template ADD COLUMN IF NOT EXISTS maintenance_level_id UUID;

ALTER TABLE maintenance_template ADD COLUMN IF NOT EXISTS description TEXT;

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS cycle_days INTEGER;

COMMENT ON COLUMN maintenance_plan.cycle_days IS '周期天数（由类型×值计算；OPS.15.1）';

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS approval_status VARCHAR(20) DEFAULT 'draft';

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS created_by UUID;

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS approved_by UUID;

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS approved_at TIMESTAMP WITH TIME ZONE;

-- ---------- ?????????/??/???? ----------

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS template_id UUID;

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS inspection_type_id UUID;

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS cycle_days INTEGER;

COMMENT ON COLUMN inspection_plan.cycle_days IS '周期天数（由类型×值计算；OPS.15.1）';

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS next_due_date DATE;

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS last_inspected_at DATE;

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS assigned_inspector_id UUID;

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS approval_status VARCHAR(20) DEFAULT 'draft';

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS created_by UUID;

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS approved_by UUID;

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS approved_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS remark TEXT;

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP;

-- ?????????????? public.metrology_type ????????? search_path ???

ALTER TABLE "${flyway:defaultSchema}".metrology_type DROP CONSTRAINT IF EXISTS metrology_type_parent_id_fkey;

ALTER TABLE "${flyway:defaultSchema}".metrology_type

  ADD CONSTRAINT metrology_type_parent_id_fkey

  FOREIGN KEY (parent_id) REFERENCES "${flyway:defaultSchema}".metrology_type(id);

-- ---------- ????????? ----------

ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS warehouse_id UUID;

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS warehouse_id UUID;

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS status VARCHAR(20) DEFAULT 'draft';

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS approval_status VARCHAR(20) DEFAULT 'draft';

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS remark TEXT;

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS approved_by UUID;

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS approved_at DATE;



ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS specification VARCHAR(200);

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS unit VARCHAR(50);

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS unit_price DECIMAL(15,2);

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS total_price DECIMAL(15,2);

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS manufacturer_id UUID;

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS supplier_id UUID;

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS serial_number VARCHAR(100);

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS brand VARCHAR(100);

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS category_id UUID;

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS category_name VARCHAR(200);

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS asset_category_id UUID;

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS asset_category_name VARCHAR(200);

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS finance_category_id UUID;

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS finance_category_name VARCHAR(200);

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);



-- ---------- ???????/?????WH-UI-22? ----------

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS approved_by UUID;

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS approved_at DATE;

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS specification VARCHAR(200);

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS unit VARCHAR(50);

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS unit_price DECIMAL(15,2);

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS total_price DECIMAL(15,2);

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS manufacturer_id UUID;

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS supplier_id UUID;

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS serial_number VARCHAR(100);

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS brand VARCHAR(100);

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS category_id UUID;

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS category_name VARCHAR(200);

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS asset_category_id UUID;

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS asset_category_name VARCHAR(200);

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS finance_category_id UUID;

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS finance_category_name VARCHAR(200);

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);



ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS from_warehouse_id UUID;

ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS to_warehouse_id UUID;

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS warehouse_id UUID;

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS approved_by UUID;

COMMENT ON COLUMN inventory_check.approved_by IS '审核人';

-- ---------- inventory_check_item / label print AST.INV ----------

ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS need_reprint_label BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS label_printed BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS label_print_count INT NOT NULL DEFAULT 0;

ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS row_version INTEGER DEFAULT 1;

ALTER TABLE device_label_print_log ADD COLUMN IF NOT EXISTS printed_by_name VARCHAR(100);

ALTER TABLE device_label_print_log ADD COLUMN IF NOT EXISTS biz_type VARCHAR(50);

ALTER TABLE device_label_print_log ADD COLUMN IF NOT EXISTS biz_id UUID;

ALTER TABLE device_label_print_log ADD COLUMN IF NOT EXISTS biz_no VARCHAR(50);

ALTER TABLE device_label_print_log ADD COLUMN IF NOT EXISTS biz_item_id UUID;

ALTER TABLE device_label_print_log ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

COMMENT ON COLUMN device_label_print_log.create_channel IS '打印途径：web/app/mp（MOB-CHANNEL-03）';

-- ---------- ??????????? N? ----------

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS is_shared_device BOOLEAN DEFAULT FALSE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS metrology_type_code VARCHAR(50);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS shared_fee_mode VARCHAR(20);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS shared_fee_time_unit VARCHAR(10);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS shared_fee_unit_price DECIMAL(12,2);

ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS fee_mode VARCHAR(20);

ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS fee_time_unit VARCHAR(10);

ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS fee_unit_price DECIMAL(12,2);

ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS billing_start_at TIMESTAMPTZ;

ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS billing_end_at TIMESTAMPTZ;

-- ---------- ??????? ----------

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS is_pm_device BOOLEAN DEFAULT FALSE;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS standby_current_max_ma DECIMAL(10,2);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS standby_current_min_ma DECIMAL(10,2);

ALTER TABLE power_tag ADD COLUMN IF NOT EXISTS device_code VARCHAR(20);

ALTER TABLE power_tag ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

-- ---------- REP-03?????? sys_user + assigned_user_id ----------

ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS is_repair_engineer BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS assigned_user_id UUID;

-- ---------- U.14???????? + ??????? ----------

ALTER TABLE repair_workorder_segment ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE repair_workorder_segment ADD COLUMN IF NOT EXISTS confirmed_by UUID;

ALTER TABLE repair_workorder_segment_user ADD COLUMN IF NOT EXISTS work_content TEXT;

COMMENT ON COLUMN repair_workorder_segment.confirmed_at IS '???????';

COMMENT ON COLUMN repair_workorder_segment.confirmed_by IS '????';

COMMENT ON COLUMN repair_workorder_segment_user.work_content IS '???????????';

-- ---------- U.15 / ?? W???????????????? device_* ----------

ALTER TABLE spare_part ADD COLUMN IF NOT EXISTS pinyin_code VARCHAR(50);

ALTER TABLE repair_workorder_segment_part ADD COLUMN IF NOT EXISTS supplier_id UUID;

ALTER TABLE repair_workorder_segment_part ADD COLUMN IF NOT EXISTS device_id UUID;

ALTER TABLE repair_workorder_segment_part ADD COLUMN IF NOT EXISTS device_code VARCHAR(50);

ALTER TABLE repair_workorder_segment_part ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

ALTER TABLE repair_workorder_segment ADD COLUMN IF NOT EXISTS device_id UUID;

ALTER TABLE repair_workorder_segment ADD COLUMN IF NOT EXISTS device_code VARCHAR(50);

ALTER TABLE repair_workorder_segment ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

ALTER TABLE repair_workorder_event ADD COLUMN IF NOT EXISTS device_id UUID;

ALTER TABLE repair_workorder_event ADD COLUMN IF NOT EXISTS device_code VARCHAR(50);

ALTER TABLE repair_workorder_event ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

ALTER TABLE repair_workorder_process ADD COLUMN IF NOT EXISTS device_id UUID;

ALTER TABLE repair_workorder_process ADD COLUMN IF NOT EXISTS device_code VARCHAR(50);

ALTER TABLE repair_workorder_process ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

ALTER TABLE spare_part_usage ADD COLUMN IF NOT EXISTS device_id UUID;

ALTER TABLE spare_part_usage ADD COLUMN IF NOT EXISTS device_code VARCHAR(50);

ALTER TABLE spare_part_usage ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

ALTER TABLE spare_part_transaction ADD COLUMN IF NOT EXISTS device_id UUID;

ALTER TABLE spare_part_transaction ADD COLUMN IF NOT EXISTS device_code VARCHAR(50);

ALTER TABLE spare_part_transaction ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

-- ---------- ?? W.5???????????? ----------

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS reporter_name VARCHAR(100);

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS assigned_user_name VARCHAR(100);

ALTER TABLE repair_workorder_event ADD COLUMN IF NOT EXISTS operator_name VARCHAR(100);

ALTER TABLE repair_workorder_event ADD COLUMN IF NOT EXISTS user_name VARCHAR(100);

ALTER TABLE repair_workorder_event ADD COLUMN IF NOT EXISTS from_user_name VARCHAR(100);

ALTER TABLE repair_workorder_event ADD COLUMN IF NOT EXISTS to_user_name VARCHAR(100);

ALTER TABLE repair_workorder_process ADD COLUMN IF NOT EXISTS operator_name VARCHAR(100);

ALTER TABLE repair_workorder_process ADD COLUMN IF NOT EXISTS user_name VARCHAR(100);

ALTER TABLE repair_workorder_process ADD COLUMN IF NOT EXISTS from_user_name VARCHAR(100);

ALTER TABLE repair_workorder_process ADD COLUMN IF NOT EXISTS to_user_name VARCHAR(100);

ALTER TABLE repair_workorder_segment ADD COLUMN IF NOT EXISTS user_name VARCHAR(100);

ALTER TABLE repair_workorder_segment ADD COLUMN IF NOT EXISTS confirmed_by_name VARCHAR(100);

ALTER TABLE repair_workorder_segment_user ADD COLUMN IF NOT EXISTS user_name VARCHAR(100);

ALTER TABLE repair_workorder_segment_user ADD COLUMN IF NOT EXISTS labor_cost DECIMAL(10,2);

ALTER TABLE spare_part_usage ADD COLUMN IF NOT EXISTS operator_name VARCHAR(100);

-- ---------- ??????? + ??/?? + ?1~?6 ----------

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS category_code VARCHAR(20);

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS category_name VARCHAR(100);

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS item_code VARCHAR(20);

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS item_name VARCHAR(200);

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS value1 TEXT;

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS value2 TEXT;

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS value3 TEXT;

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS value4 TEXT;

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS value5 TEXT;

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS value6 TEXT;

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS sort_order INTEGER DEFAULT 0;

DO $rep03_drop_wo_eng$

BEGIN

    IF EXISTS (

        SELECT 1 FROM information_schema.columns

        WHERE table_schema = current_schema() AND table_name = 'repair_workorder' AND column_name = 'assigned_engineer_id'

    ) AND EXISTS (

        SELECT 1 FROM information_schema.columns

        WHERE table_schema = current_schema() AND table_name = 'repair_workorder' AND column_name = 'assigned_user_id'

    ) THEN

        ALTER TABLE repair_workorder DROP CONSTRAINT IF EXISTS repair_workorder_assigned_engineer_id_fkey;

        ALTER TABLE repair_workorder DROP COLUMN assigned_engineer_id;

    END IF;

END $rep03_drop_wo_eng$;

DO $rep03_rename_process$

BEGIN

    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_process' AND column_name = 'engineer_id')

       AND NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_process' AND column_name = 'user_id')

    THEN

        ALTER TABLE repair_workorder_process RENAME COLUMN engineer_id TO user_id;

    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_process' AND column_name = 'from_engineer_id')

       AND NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_process' AND column_name = 'from_user_id')

    THEN

        ALTER TABLE repair_workorder_process RENAME COLUMN from_engineer_id TO from_user_id;

    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_process' AND column_name = 'to_engineer_id')

       AND NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_process' AND column_name = 'to_user_id')

    THEN

        ALTER TABLE repair_workorder_process RENAME COLUMN to_engineer_id TO to_user_id;

    END IF;

END $rep03_rename_process$;

DO $rep03_rename_event$

BEGIN

    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_event' AND column_name = 'engineer_id')

       AND NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_event' AND column_name = 'user_id')

    THEN

        ALTER TABLE repair_workorder_event RENAME COLUMN engineer_id TO user_id;

    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_event' AND column_name = 'from_engineer_id')

       AND NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_event' AND column_name = 'from_user_id')

    THEN

        ALTER TABLE repair_workorder_event RENAME COLUMN from_engineer_id TO from_user_id;

    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_event' AND column_name = 'to_engineer_id')

       AND NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = 'repair_workorder_event' AND column_name = 'to_user_id')

    THEN

        ALTER TABLE repair_workorder_event RENAME COLUMN to_engineer_id TO to_user_id;

    END IF;

END $rep03_rename_event$;

-- ---------- purchase_plan??????????? PUR-UI-01? ----------

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS campus_id UUID;

DO $purchase_plan_campus_fk$

BEGIN

    IF NOT EXISTS (

        SELECT 1 FROM pg_constraint

        WHERE conname = 'purchase_plan_campus_id_fkey'

    ) THEN

        ALTER TABLE purchase_plan

            ADD CONSTRAINT purchase_plan_campus_id_fkey

            FOREIGN KEY (campus_id) REFERENCES campus(id);

    END IF;

END $purchase_plan_campus_fk$;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS unit VARCHAR(20);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS model VARCHAR(100);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS fill_date DATE;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS existing_device_status VARCHAR(50);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS existing_device_usage_freq VARCHAR(50);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS reference_manufacturer VARCHAR(200);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS specification TEXT;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS brand VARCHAR(100);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS quantity INTEGER;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS similar_device_count INTEGER;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS demand_level VARCHAR(30);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS product_attribute_req TEXT;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS other_condition_confirm TEXT;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS unit_budget_price DECIMAL(15,2);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS category_id UUID;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS demand_nature VARCHAR(30);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS prefer_import BOOLEAN DEFAULT false;

DO $purchase_plan_category_fk$

BEGIN

    IF NOT EXISTS (

        SELECT 1 FROM information_schema.table_constraints

        WHERE table_schema = current_schema()

          AND table_name = 'purchase_plan'

          AND constraint_name = 'purchase_plan_category_id_fkey'

    ) THEN

        ALTER TABLE purchase_plan

            ADD CONSTRAINT purchase_plan_category_id_fkey

            FOREIGN KEY (category_id) REFERENCES medical_device_category(id);

    END IF;

END $purchase_plan_category_fk$;

-- ---------- purchase_plan_item??????? PUR-UI-01? ----------

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS similar_device_count INTEGER;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS demand_level VARCHAR(30);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS product_attribute_req TEXT;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS fund_source VARCHAR(30);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS demand_nature VARCHAR(30);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS existing_device_status VARCHAR(50);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS existing_device_usage_freq VARCHAR(50);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS other_condition_confirm TEXT;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS is_large_equipment BOOLEAN DEFAULT false;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS large_equipment_class VARCHAR(20);

-- ---------- purchase_plan_item???? / ???? PUR-UI-09? ----------

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS order_no VARCHAR(20);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bidding_no VARCHAR(20);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS order_review_comment TEXT;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS order_reviewed_at TIMESTAMPTZ;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS order_reviewed_by UUID;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS order_reviewed_by_name VARCHAR(100);

CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_plan_item_bidding_no

    ON purchase_plan_item(bidding_no) WHERE bidding_no IS NOT NULL;

-- ---------- purchase_plan_item????????? PUR-UI-10? ----------

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_meeting_location VARCHAR(100);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_meeting_time DATE;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_participant_depts VARCHAR(200);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_dept_opinion TEXT;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_meeting_content TEXT;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_meeting_conclusion TEXT;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_record_url VARCHAR(500);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_review_result VARCHAR(20);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_review_comment VARCHAR(500);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_reviewed_at TIMESTAMPTZ;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_reviewed_by UUID;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_reviewed_by_name VARCHAR(100);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_at TIMESTAMPTZ;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_by UUID;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_by_name VARCHAR(100);

-- ---------- purchase_plan_item????? PUR-UI-21? ----------

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bidding_review_result VARCHAR(20);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bidding_review_comment VARCHAR(500);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bidding_reviewed_at TIMESTAMPTZ;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bidding_reviewed_by UUID;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bidding_reviewed_by_name VARCHAR(100);



-- ---------- purchase_plan_item_bid_supplier?????? PUR-UI-15? ----------

CREATE TABLE IF NOT EXISTS purchase_plan_item_bid_supplier (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    plan_item_id UUID NOT NULL REFERENCES purchase_plan_item(id),

    supplier_id UUID REFERENCES supplier(id),

    supplier_name VARCHAR(200) NOT NULL,

    contact_person VARCHAR(100),

    contact_phone VARCHAR(50),

    brand VARCHAR(100),

    specification VARCHAR(200),

    final_amount DECIMAL(15,2),

    warranty_period VARCHAR(100),

    preferential_terms TEXT,

    bid_doc_url VARCHAR(500),

    is_winner BOOLEAN NOT NULL DEFAULT FALSE,

    sort_order INTEGER DEFAULT 0,

    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,

    created_by UUID,

    created_by_name VARCHAR(100),

    updated_by UUID,

    updated_by_name VARCHAR(100),

    is_deleted SMALLINT NOT NULL DEFAULT 0,

    deleted_at TIMESTAMPTZ,

    deleted_by UUID,

    deleted_by_name VARCHAR(100)

);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS plan_item_id UUID;

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS supplier_name VARCHAR(200);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS contact_person VARCHAR(100);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS contact_phone VARCHAR(50);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS brand VARCHAR(100);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS specification VARCHAR(200);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS final_amount DECIMAL(15,2);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS warranty_period VARCHAR(100);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS preferential_terms TEXT;

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS sort_order INTEGER DEFAULT 0;

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS supplier_id UUID;

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS bid_doc_url VARCHAR(500);

ALTER TABLE purchase_plan_item_bid_supplier ADD COLUMN IF NOT EXISTS is_winner BOOLEAN NOT NULL DEFAULT FALSE;



-- ---------- purchase_contract_item??????? PUR-UI-17? ----------

CREATE TABLE IF NOT EXISTS purchase_contract_item (

    id UUID PRIMARY KEY DEFAULT public.uuid_generate_v4(),

    contract_id UUID NOT NULL REFERENCES purchase_contract(id),

    device_name VARCHAR(200) NOT NULL,

    specification VARCHAR(200),

    brand VARCHAR(100),

    quantity DECIMAL(15,2),

    unit_price DECIMAL(15,2),

    amount DECIMAL(15,2),

    manufacturer_id UUID REFERENCES manufacturer(id),

    manufacturer_name VARCHAR(200),

    sort_order INTEGER DEFAULT 0,

    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,

    created_by UUID,

    created_by_name VARCHAR(100),

    updated_by UUID,

    updated_by_name VARCHAR(100),

    is_deleted SMALLINT NOT NULL DEFAULT 0,

    deleted_at TIMESTAMPTZ,

    deleted_by UUID,

    deleted_by_name VARCHAR(100)

);

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS contract_id UUID;

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS specification VARCHAR(200);

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS brand VARCHAR(100);

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS quantity DECIMAL(15,2);

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS unit_price DECIMAL(15,2);

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS amount DECIMAL(15,2);

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS manufacturer_id UUID;

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS manufacturer_name VARCHAR(200);

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS sort_order INTEGER DEFAULT 0;

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);



-- ---------- purchase_contract ?????PUR-UI-19? ----------

ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS fund_source VARCHAR(30);

-- ---------- contract_payment????? PUR-UI-23? ----------

ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS payment_ratio DECIMAL(8,2);

ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS payment_condition VARCHAR(500);



-- ---------- purchase_acceptance_device??????? PUR-UI-24? ----------

CREATE TABLE IF NOT EXISTS purchase_acceptance_device (

    id UUID PRIMARY KEY DEFAULT public.uuid_generate_v4(),

    acceptance_id UUID NOT NULL REFERENCES purchase_acceptance(id) ON DELETE CASCADE,

    device_name VARCHAR(200) NOT NULL,

    specification VARCHAR(200),

    brand VARCHAR(100),

    quantity DECIMAL(15,2),

    unit_price DECIMAL(15,2),

    amount DECIMAL(15,2),

    manufacturer_id UUID REFERENCES manufacturer(id),

    manufacturer_name VARCHAR(200),

    sort_order INTEGER DEFAULT 0,

    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,

    created_by UUID,

    created_by_name VARCHAR(100),

    updated_by UUID,

    updated_by_name VARCHAR(100),

    is_deleted SMALLINT NOT NULL DEFAULT 0,

    deleted_at TIMESTAMPTZ,

    deleted_by UUID,

    deleted_by_name VARCHAR(100)

);

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS acceptance_id UUID;

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS specification VARCHAR(200);

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS brand VARCHAR(100);

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS quantity DECIMAL(15,2);

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS unit_price DECIMAL(15,2);

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS amount DECIMAL(15,2);

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS manufacturer_id UUID;

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS manufacturer_name VARCHAR(200);

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS sort_order INTEGER DEFAULT 0;

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);



-- ---------- purchase_acceptance_member????? PUR-UI-25? ----------

ALTER TABLE purchase_acceptance_member ADD COLUMN IF NOT EXISTS acceptance_content VARCHAR(500);

ALTER TABLE purchase_acceptance_member ADD COLUMN IF NOT EXISTS acceptance_result VARCHAR(100);



-- ---------- purchase_acceptance ???/?????PUR-UI-30? ----------

ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS approved_by UUID;

ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS approved_at DATE;

-- ???? timestamptz ????? DATE?????

DO $$

BEGIN

  IF EXISTS (

    SELECT 1 FROM information_schema.columns

    WHERE table_name = 'purchase_acceptance' AND column_name = 'approved_at'

      AND data_type = 'timestamp with time zone'

  ) THEN

    ALTER TABLE purchase_acceptance

      ALTER COLUMN approved_at TYPE DATE USING (approved_at AT TIME ZONE 'Asia/Shanghai')::date;

  END IF;

END $$;



-- ---------- device_goods_return ??????WH-UI-01? ----------

CREATE TABLE IF NOT EXISTS device_goods_return (

    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    return_no VARCHAR(30) UNIQUE NOT NULL,

    warehouse_id UUID,

    supplier_id UUID,

    entry_id UUID,

    return_date DATE,

    reason TEXT,

    doc_status VARCHAR(20) DEFAULT 'draft',

    status VARCHAR(20) DEFAULT 'draft',

    approval_status VARCHAR(20) DEFAULT 'draft',

    remark TEXT,

    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,

    created_by UUID,

    updated_by UUID,

    deleted_at TIMESTAMP WITH TIME ZONE,

    deleted_by UUID,

    is_deleted SMALLINT NOT NULL DEFAULT 0,

    created_by_name VARCHAR(100),

    updated_by_name VARCHAR(100),

    deleted_by_name VARCHAR(100)

);

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS return_no VARCHAR(30);

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS warehouse_id UUID;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS supplier_id UUID;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS entry_id UUID;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS return_date DATE;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS reason TEXT;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS doc_status VARCHAR(20) DEFAULT 'draft';

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS status VARCHAR(20) DEFAULT 'draft';

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS approval_status VARCHAR(20) DEFAULT 'draft';

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS remark TEXT;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS created_by UUID;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS updated_by UUID;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS deleted_by UUID;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS is_deleted SMALLINT NOT NULL DEFAULT 0;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS approved_by UUID;

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS approved_at DATE;



CREATE TABLE IF NOT EXISTS device_goods_return_item (

    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    return_id UUID NOT NULL,

    device_id UUID,

    device_code VARCHAR(50),

    device_name VARCHAR(200),

    specification VARCHAR(200),

    unit VARCHAR(50),

    quantity INTEGER DEFAULT 1,

    unit_price DECIMAL(15,2),

    total_price DECIMAL(15,2),

    manufacturer_id UUID,

    serial_number VARCHAR(100),

    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,

    created_by UUID,

    updated_by UUID,

    deleted_at TIMESTAMP WITH TIME ZONE,

    deleted_by UUID,

    is_deleted SMALLINT NOT NULL DEFAULT 0,

    created_by_name VARCHAR(100),

    updated_by_name VARCHAR(100),

    deleted_by_name VARCHAR(100)

);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS return_id UUID;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS device_id UUID;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS device_code VARCHAR(50);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS specification VARCHAR(200);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS unit VARCHAR(50);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS quantity INTEGER DEFAULT 1;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS unit_price DECIMAL(15,2);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS total_price DECIMAL(15,2);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS manufacturer_id UUID;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS serial_number VARCHAR(100);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS brand VARCHAR(100);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS category_id UUID;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS category_name VARCHAR(200);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS asset_category_id UUID;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS asset_category_name VARCHAR(200);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS finance_category_id UUID;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS finance_category_name VARCHAR(200);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS created_by UUID;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS updated_by UUID;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS deleted_by UUID;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS is_deleted SMALLINT NOT NULL DEFAULT 0;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);



-- ---------- device_entry ?????WH-UI-02? ----------

ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS invoice_amount DECIMAL(15,2);

ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS invoice_no VARCHAR(50);

ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS approval_status VARCHAR(20);

ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS approved_by UUID;

ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS approved_at DATE;

UPDATE device_entry SET approval_status = 'approved'

WHERE status = 'completed' AND COALESCE(approval_status, '') IS DISTINCT FROM 'approved';

UPDATE device_entry SET approval_status = 'draft'

WHERE approval_status IS NULL;



-- ---------- device_entry_item ???????WH-UI-02? ----------

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS specification VARCHAR(200);

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS unit VARCHAR(50);

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS dept_id UUID;

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS manufacturer_id UUID;

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS manufacturer_name VARCHAR(200);

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS factory_code VARCHAR(100);

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS financial_code VARCHAR(50);

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS depreciation_years INTEGER;

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS production_date DATE;

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS warranty_period VARCHAR(100);

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS purchase_method VARCHAR(50);

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS storage_location VARCHAR(200);

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS category_id UUID;

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS finance_category_id UUID;

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS asset_category_id UUID;

-- ??????????????

UPDATE device_entry_item SET specification = model

WHERE (specification IS NULL OR specification = '') AND model IS NOT NULL AND model <> '';



-- ---------- ?? OPS????? / ???? / ?????2026-07-21? ----------

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS plan_no VARCHAR(30);

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS template_name VARCHAR(200);

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS maintenance_level_id UUID;

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS assigned_user_id UUID;

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS assigned_user_name VARCHAR(100);

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS campus_id UUID;



ALTER TABLE pm_plan ADD COLUMN IF NOT EXISTS plan_no VARCHAR(30);

ALTER TABLE pm_plan ADD COLUMN IF NOT EXISTS template_name VARCHAR(200);

ALTER TABLE pm_plan ADD COLUMN IF NOT EXISTS assigned_user_id UUID;

ALTER TABLE pm_plan ADD COLUMN IF NOT EXISTS assigned_user_name VARCHAR(100);

ALTER TABLE pm_plan ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

ALTER TABLE pm_plan ADD COLUMN IF NOT EXISTS campus_id UUID;



ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS plan_no VARCHAR(30);

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS template_name VARCHAR(200);



ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS plan_no VARCHAR(30);

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS source_type VARCHAR(20) DEFAULT 'from_plan';

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS template_name VARCHAR(200);

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS maintenance_level VARCHAR(20);

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS assigned_user_id UUID;

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS assigned_user_name VARCHAR(100);

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS executor_name VARCHAR(100);

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS submitter_id UUID;

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS submitter_name VARCHAR(100);

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS submitted_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS auditor_id UUID;

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS auditor_name VARCHAR(100);

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS audited_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS audit_comment TEXT;



ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS plan_no VARCHAR(30);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS source_type VARCHAR(20) DEFAULT 'from_plan';

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS template_name VARCHAR(200);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS assigned_user_id UUID;

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS assigned_user_name VARCHAR(100);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS executor_name VARCHAR(100);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS submitter_id UUID;

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS submitter_name VARCHAR(100);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS submitted_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS auditor_id UUID;

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS auditor_name VARCHAR(100);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS audited_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS audit_comment TEXT;



ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS plan_no VARCHAR(30);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS source_type VARCHAR(20) DEFAULT 'from_plan';

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS template_name VARCHAR(200);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS executor_name VARCHAR(100);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS submitter_id UUID;

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS submitter_name VARCHAR(100);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS submitted_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS auditor_id UUID;

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS auditor_name VARCHAR(100);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS audited_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS audit_comment TEXT;



ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS execution_no VARCHAR(30);

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS plan_item_id UUID;

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS executor_id UUID;

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS executor_name VARCHAR(100);

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS start_time TIMESTAMP WITH TIME ZONE;

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS end_time TIMESTAMP WITH TIME ZONE;

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS issues_found TEXT;

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS photos JSONB;

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS signature_url VARCHAR(500);

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS row_version INTEGER DEFAULT 1;



-- OPS.16.24：执行单/明细 executor_id 统一引用 sys_user（存量库可能仍 FK→engineer）

DO $ops1624_executor_fk$

DECLARE

    tbl text;

    con record;

    ref_table text;

BEGIN

    FOREACH tbl IN ARRAY ARRAY[

        'maintenance_execution', 'pm_execution', 'inspection_execution',

        'maintenance_execution_item', 'pm_execution_item', 'inspection_execution_item'

    ]

    LOOP

        IF NOT EXISTS (

            SELECT 1 FROM information_schema.columns

            WHERE table_schema = current_schema()

              AND table_name = tbl

              AND column_name = 'executor_id'

        ) THEN

            CONTINUE;

        END IF;



        ref_table := NULL;

        FOR con IN

            SELECT c.conname, conf.relname AS ref_rel

            FROM pg_constraint c

            JOIN pg_class t ON t.oid = c.conrelid

            JOIN pg_namespace n ON n.oid = t.relnamespace

            JOIN pg_class conf ON conf.oid = c.confrelid

            JOIN pg_attribute a ON a.attrelid = t.oid

                AND a.attnum = ANY (c.conkey)

                AND NOT a.attisdropped

            WHERE c.contype = 'f'

              AND n.nspname = current_schema()

              AND t.relname = tbl

              AND a.attname = 'executor_id'

        LOOP

            ref_table := con.ref_rel;

            IF ref_table IS DISTINCT FROM 'sys_user' THEN

                EXECUTE format('ALTER TABLE %I DROP CONSTRAINT IF EXISTS %I', tbl, con.conname);

            END IF;

        END LOOP;



        IF ref_table IS DISTINCT FROM 'sys_user' THEN

            -- 旧 engineer.id → engineer.user_id（若可映射）

            IF EXISTS (

                SELECT 1 FROM information_schema.tables

                WHERE table_schema = current_schema() AND table_name = 'engineer'

            ) THEN

                EXECUTE format($q$

                    UPDATE %I t

                    SET executor_id = e.user_id

                    FROM engineer e

                    WHERE t.executor_id = e.id

                      AND t.executor_id IS NOT NULL

                      AND e.user_id IS NOT NULL

                      AND NOT EXISTS (SELECT 1 FROM sys_user u WHERE u.id = t.executor_id)

                $q$, tbl);

            END IF;

            EXECUTE format($q$

                UPDATE %I t

                SET executor_id = NULL

                WHERE t.executor_id IS NOT NULL

                  AND NOT EXISTS (SELECT 1 FROM sys_user u WHERE u.id = t.executor_id)

            $q$, tbl);

            IF NOT EXISTS (

                SELECT 1 FROM pg_constraint c

                JOIN pg_class t ON t.oid = c.conrelid

                JOIN pg_namespace n ON n.oid = t.relnamespace

                JOIN pg_attribute a ON a.attrelid = t.oid

                    AND a.attnum = ANY (c.conkey)

                    AND NOT a.attisdropped

                WHERE c.contype = 'f'

                  AND n.nspname = current_schema()

                  AND t.relname = tbl

                  AND a.attname = 'executor_id'

            ) THEN

                EXECUTE format(

                    'ALTER TABLE %I ADD CONSTRAINT %I FOREIGN KEY (executor_id) REFERENCES sys_user(id)',

                    tbl, tbl || '_executor_id_fkey');

            END IF;

        END IF;

    END LOOP;

END $ops1624_executor_fk$;



ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS execution_no VARCHAR(30);

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS plan_item_id UUID;

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS executor_id UUID;

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS executor_name VARCHAR(100);

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS start_time TIMESTAMP WITH TIME ZONE;

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS end_time TIMESTAMP WITH TIME ZONE;

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS issues_found TEXT;

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS photos JSONB;

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS signature_url VARCHAR(500);

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS row_version INTEGER DEFAULT 1;



ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS execution_no VARCHAR(30);

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS plan_item_id UUID;

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS executor_id UUID;

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS executor_name VARCHAR(100);

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS start_time TIMESTAMP WITH TIME ZONE;

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS end_time TIMESTAMP WITH TIME ZONE;

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS issues_found TEXT;

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS photos JSONB;

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS signature_url VARCHAR(500);

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS row_version INTEGER DEFAULT 1;



ALTER TABLE maintenance_execution_result ADD COLUMN IF NOT EXISTS standard_value VARCHAR(200);

ALTER TABLE maintenance_execution_result ADD COLUMN IF NOT EXISTS check_method VARCHAR(200);

ALTER TABLE maintenance_execution_result ADD COLUMN IF NOT EXISTS sort_order INTEGER DEFAULT 0;

ALTER TABLE maintenance_execution_result ADD COLUMN IF NOT EXISTS is_required BOOLEAN DEFAULT TRUE;

ALTER TABLE maintenance_execution_result ADD COLUMN IF NOT EXISTS photos JSONB;

ALTER TABLE maintenance_execution_result ADD COLUMN IF NOT EXISTS row_version INTEGER DEFAULT 1;



ALTER TABLE pm_execution_result ADD COLUMN IF NOT EXISTS standard_value VARCHAR(200);

ALTER TABLE pm_execution_result ADD COLUMN IF NOT EXISTS check_method VARCHAR(200);

ALTER TABLE pm_execution_result ADD COLUMN IF NOT EXISTS sort_order INTEGER DEFAULT 0;

ALTER TABLE pm_execution_result ADD COLUMN IF NOT EXISTS is_required BOOLEAN DEFAULT TRUE;

ALTER TABLE pm_execution_result ADD COLUMN IF NOT EXISTS photos JSONB;

ALTER TABLE pm_execution_result ADD COLUMN IF NOT EXISTS row_version INTEGER DEFAULT 1;



ALTER TABLE inspection_execution_result ADD COLUMN IF NOT EXISTS standard_value VARCHAR(200);

ALTER TABLE inspection_execution_result ADD COLUMN IF NOT EXISTS check_method VARCHAR(200);

ALTER TABLE inspection_execution_result ADD COLUMN IF NOT EXISTS sort_order INTEGER DEFAULT 0;

ALTER TABLE inspection_execution_result ADD COLUMN IF NOT EXISTS is_required BOOLEAN DEFAULT TRUE;

ALTER TABLE inspection_execution_result ADD COLUMN IF NOT EXISTS photos JSONB;

ALTER TABLE inspection_execution_result ADD COLUMN IF NOT EXISTS row_version INTEGER DEFAULT 1;



-- ---------- MOB-UI-02：个人资料扩展字段（App 个人资料页） ----------

ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS gender VARCHAR(10);

ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS region VARCHAR(100);

ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS wechat_id VARCHAR(64);

COMMENT ON COLUMN sys_user.gender IS '性别：male/female/unknown';

COMMENT ON COLUMN sys_user.region IS '地区（展示用）';

COMMENT ON COLUMN sys_user.wechat_id IS '微信号（展示用）';



-- ---------- MP.3: WeChat mini-program openid (subscribe message) ----------

ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS wx_openid VARCHAR(64);

COMMENT ON COLUMN sys_user.wx_openid IS 'WeChat mini-program openid for subscribe message';

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_wx_openid ON sys_user (wx_openid) WHERE wx_openid IS NOT NULL AND wx_openid <> '';



-- ---------- DASH-UI-06: 用户 UI 偏好（快捷入口等，与 RBAC permissions 分离） ----------

ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS preferences JSONB NOT NULL DEFAULT '{}'::jsonb;

COMMENT ON COLUMN sys_user.preferences IS '用户 UI 偏好 JSON；如 quickEntryPaths 快捷入口 path 列表';

ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS warehouse_id UUID;

COMMENT ON COLUMN sys_user.warehouse_id IS '所属仓库';

DO $sys_user_warehouse_fk$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'sys_user_warehouse_id_fkey'
    ) THEN
        -- 先清空无效引用，再加 FK（老数据可能有脏 UUID）
        UPDATE sys_user u
           SET warehouse_id = NULL
         WHERE u.warehouse_id IS NOT NULL
           AND NOT EXISTS (SELECT 1 FROM warehouse w WHERE w.id = u.warehouse_id);
        ALTER TABLE sys_user
            ADD CONSTRAINT sys_user_warehouse_id_fkey
            FOREIGN KEY (warehouse_id) REFERENCES warehouse(id);
    END IF;
END $sys_user_warehouse_fk$;



-- ---------- 附录 W.6 / BACKLOG-PLT-W03：明细业务单号与主数据冗余（2026-07-22） ----------

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS entry_no VARCHAR(30);

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS device_code VARCHAR(50);

COMMENT ON COLUMN device_entry_item.entry_no IS '入库单号快照（W.6）';

COMMENT ON COLUMN device_entry_item.device_code IS '设备编码快照（W.6；审核生成台账后回写）';



ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS outbound_no VARCHAR(30);

COMMENT ON COLUMN device_outbound_item.outbound_no IS '出库单号快照（W.6）';



ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS return_no VARCHAR(30);

COMMENT ON COLUMN device_return_item.return_no IS '退库单号快照（W.6）';



ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS return_no VARCHAR(30);

COMMENT ON COLUMN device_goods_return_item.return_no IS '退货单号快照（W.6）';



ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS check_no VARCHAR(30);

COMMENT ON COLUMN inventory_check_item.check_no IS '盘点单号快照（W.6）';



ALTER TABLE repair_workorder_event ADD COLUMN IF NOT EXISTS wo_no VARCHAR(30);

ALTER TABLE repair_workorder_process ADD COLUMN IF NOT EXISTS wo_no VARCHAR(30);

ALTER TABLE repair_workorder_segment ADD COLUMN IF NOT EXISTS wo_no VARCHAR(30);

ALTER TABLE repair_workorder_segment_part ADD COLUMN IF NOT EXISTS wo_no VARCHAR(30);

ALTER TABLE spare_part_usage ADD COLUMN IF NOT EXISTS wo_no VARCHAR(30);

COMMENT ON COLUMN repair_workorder_event.wo_no IS '工单号快照（W.6）';

COMMENT ON COLUMN repair_workorder_process.wo_no IS '工单号快照（W.6）';

COMMENT ON COLUMN repair_workorder_segment.wo_no IS '工单号快照（W.6）';

COMMENT ON COLUMN repair_workorder_segment_part.wo_no IS '工单号快照（W.6）';

COMMENT ON COLUMN spare_part_usage.wo_no IS '工单号快照（W.6）';



ALTER TABLE metrology_execution_item ADD COLUMN IF NOT EXISTS execution_no VARCHAR(30);

COMMENT ON COLUMN metrology_execution_item.execution_no IS '计量执行单号快照（W.6）';



ALTER TABLE shared_device_fee ADD COLUMN IF NOT EXISTS loan_no VARCHAR(30);

ALTER TABLE shared_device_fee ADD COLUMN IF NOT EXISTS device_id UUID;

ALTER TABLE shared_device_fee ADD COLUMN IF NOT EXISTS device_code VARCHAR(50);

ALTER TABLE shared_device_fee ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

COMMENT ON COLUMN shared_device_fee.loan_no IS '借调单号快照（W.6）';

COMMENT ON COLUMN shared_device_fee.device_id IS '设备ID冗余（W.6 / AST-W01）';

COMMENT ON COLUMN shared_device_fee.device_code IS '设备编码快照';

COMMENT ON COLUMN shared_device_fee.device_name IS '设备名称快照';



-- ---------- 附录 W.5：维修流程子表姓名快照（PLT-DB-SYNC-01 / 2026-08-01） ----------

ALTER TABLE repair_workorder_process ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE repair_workorder_process ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE repair_workorder_segment_user ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE repair_workorder_segment_user ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

COMMENT ON COLUMN repair_workorder_process.created_by_name IS '创建人姓名快照（W.5）';

COMMENT ON COLUMN repair_workorder_process.updated_by_name IS '更新人姓名快照（W.5）';

COMMENT ON COLUMN repair_workorder_segment_user.created_by_name IS '创建人姓名快照（W.5）';

COMMENT ON COLUMN repair_workorder_segment_user.updated_by_name IS '更新人姓名快照（W.5）';



ALTER TABLE maintenance_plan_item ADD COLUMN IF NOT EXISTS dept_name VARCHAR(100);

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS dept_name VARCHAR(100);

ALTER TABLE inspection_plan_item ADD COLUMN IF NOT EXISTS dept_name VARCHAR(100);

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS dept_name VARCHAR(100);

ALTER TABLE pm_plan_item ADD COLUMN IF NOT EXISTS dept_name VARCHAR(100);

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS dept_name VARCHAR(100);

ALTER TABLE metrology_execution_item ADD COLUMN IF NOT EXISTS dept_name VARCHAR(100);



-- ---------- 附录 W.6 / BACKLOG-PLT-W03 P2（2026-07-22） ----------

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS contract_code VARCHAR(50);

COMMENT ON COLUMN purchase_contract_item.contract_code IS '合同编号快照（W.6）';



ALTER TABLE purchase_acceptance_item ADD COLUMN IF NOT EXISTS acceptance_no VARCHAR(30);

COMMENT ON COLUMN purchase_acceptance_item.acceptance_no IS '验收单号快照（W.6）';



ALTER TABLE maintenance_execution_result ADD COLUMN IF NOT EXISTS execution_no VARCHAR(30);

ALTER TABLE pm_execution_result ADD COLUMN IF NOT EXISTS execution_no VARCHAR(30);

ALTER TABLE inspection_execution_result ADD COLUMN IF NOT EXISTS execution_no VARCHAR(30);

ALTER TABLE metrology_execution_result ADD COLUMN IF NOT EXISTS execution_no VARCHAR(30);

COMMENT ON COLUMN maintenance_execution_result.execution_no IS '执行单号快照（W.6）';

COMMENT ON COLUMN pm_execution_result.execution_no IS '执行单号快照（W.6）';

COMMENT ON COLUMN inspection_execution_result.execution_no IS '执行单号快照（W.6）';

COMMENT ON COLUMN metrology_execution_result.execution_no IS '执行单号快照（W.6）';



ALTER TABLE repair_workorder_segment_user ADD COLUMN IF NOT EXISTS wo_no VARCHAR(30);

COMMENT ON COLUMN repair_workorder_segment_user.wo_no IS '工单号快照（W.6）';



ALTER TABLE inspection_record ADD COLUMN IF NOT EXISTS device_code VARCHAR(50);

ALTER TABLE inspection_record ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

COMMENT ON COLUMN inspection_record.device_code IS '设备编码快照（W.6）';

COMMENT ON COLUMN inspection_record.device_name IS '设备名称快照（W.6）';



-- ---------- OPS.15：运维模板周期（2026-07-23） ----------

ALTER TABLE maintenance_template ADD COLUMN IF NOT EXISTS cycle_type VARCHAR(20);

ALTER TABLE maintenance_template ADD COLUMN IF NOT EXISTS cycle_value INTEGER;

ALTER TABLE maintenance_template ADD COLUMN IF NOT EXISTS cycle_days INTEGER;

COMMENT ON COLUMN maintenance_template.cycle_type IS '周期类型（字典 cycle_type）';

COMMENT ON COLUMN maintenance_template.cycle_value IS '周期值';

COMMENT ON COLUMN maintenance_template.cycle_days IS '周期天数';



ALTER TABLE inspection_template ADD COLUMN IF NOT EXISTS cycle_type VARCHAR(20);

ALTER TABLE inspection_template ADD COLUMN IF NOT EXISTS cycle_value INTEGER;

ALTER TABLE inspection_template ADD COLUMN IF NOT EXISTS cycle_days INTEGER;

COMMENT ON COLUMN inspection_template.cycle_type IS '周期类型（字典 cycle_type）';

COMMENT ON COLUMN inspection_template.cycle_value IS '周期值';

COMMENT ON COLUMN inspection_template.cycle_days IS '周期天数';



ALTER TABLE pm_template ADD COLUMN IF NOT EXISTS cycle_type VARCHAR(20);

ALTER TABLE pm_template ADD COLUMN IF NOT EXISTS cycle_value INTEGER;

ALTER TABLE pm_template ADD COLUMN IF NOT EXISTS cycle_days INTEGER;

COMMENT ON COLUMN pm_template.cycle_type IS '周期类型（字典 cycle_type）';

COMMENT ON COLUMN pm_template.cycle_value IS '周期值';

COMMENT ON COLUMN pm_template.cycle_days IS '周期天数';



ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS cycle_type VARCHAR(20);

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS cycle_value INTEGER;

COMMENT ON COLUMN inspection_plan.cycle_type IS '周期类型（字典 cycle_type；OPS.15）';

COMMENT ON COLUMN inspection_plan.cycle_value IS '周期值（OPS.15）';



-- ---------- OPS.15.3：巡检计划审核人姓名快照（对齐保养/PM） ----------

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

COMMENT ON COLUMN inspection_plan.approved_by_name IS '审核人姓名快照（W.5）';



-- ---------- PLT-AUDIT-01：审核人姓名列补齐（2026-07-23） ----------

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

COMMENT ON COLUMN purchase_plan.approved_by_name IS '审核人姓名快照（W.5）';

ALTER TABLE metrology_plan ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

COMMENT ON COLUMN metrology_plan.approved_by_name IS '审核人姓名快照（W.5）';

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

COMMENT ON COLUMN inventory_check.approved_by_name IS '审核人姓名快照（W.5）';



-- ---------- PLT-AUDIT-01.1：公用借调/归还审核人 + 巡检责任人姓名（2026-07-23） ----------

ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

COMMENT ON COLUMN shared_device_loan.approved_by_name IS '审核人姓名快照（W.5）';

ALTER TABLE shared_device_return ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);

COMMENT ON COLUMN shared_device_return.approved_by_name IS '审核人姓名快照（W.5）';

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS assigned_inspector_name VARCHAR(100);

COMMENT ON COLUMN inspection_plan.assigned_inspector_name IS '责任巡检人姓名快照（W.5）';



-- ---------- PLT-AUDIT-01.2 / BACKLOG-PLT-W02：非维修责任人姓名（2026-07-23） ----------

ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS operator_name VARCHAR(100);

COMMENT ON COLUMN device_entry.operator_name IS '经办人姓名快照（W.5）';

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS operator_name VARCHAR(100);

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS receiver_name VARCHAR(100);

COMMENT ON COLUMN device_outbound.operator_name IS '经办人姓名快照（W.5）';

COMMENT ON COLUMN device_outbound.receiver_name IS '领用人姓名快照（W.5）';

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS operator_name VARCHAR(100);

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS returner_name VARCHAR(100);

COMMENT ON COLUMN device_return.operator_name IS '经办人姓名快照（W.5）';

COMMENT ON COLUMN device_return.returner_name IS '退库人姓名快照（W.5）';

ALTER TABLE adverse_event ADD COLUMN IF NOT EXISTS reporter_name VARCHAR(100);

ALTER TABLE adverse_event ADD COLUMN IF NOT EXISTS handler_name VARCHAR(100);

ALTER TABLE adverse_event ADD COLUMN IF NOT EXISTS reviewer_name VARCHAR(100);

COMMENT ON COLUMN adverse_event.reporter_name IS '上报人姓名快照（W.5）';

COMMENT ON COLUMN adverse_event.handler_name IS '处理人姓名快照（W.5）';

COMMENT ON COLUMN adverse_event.reviewer_name IS '审核人姓名快照（W.5）';



-- ---------- OPS.16：计划/执行制单人姓名快照（2026-07-23） ----------

ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

COMMENT ON COLUMN maintenance_plan.created_by_name IS '制单人姓名快照（W.5）';

ALTER TABLE pm_plan ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

COMMENT ON COLUMN pm_plan.created_by_name IS '制单人姓名快照（W.5）';

ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

COMMENT ON COLUMN inspection_plan.created_by_name IS '制单人姓名快照（W.5）';

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

COMMENT ON COLUMN maintenance_execution.created_by_name IS '制单人姓名快照（W.5）';

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

COMMENT ON COLUMN pm_execution.created_by_name IS '制单人姓名快照（W.5）';

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

COMMENT ON COLUMN inspection_execution.created_by_name IS '制单人姓名快照（W.5）';



-- OPS.16.9 执行途径（头表列保留兼容；16.10 起不再作为业务执行途径）

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS execution_channel VARCHAR(20);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS execution_channel VARCHAR(20);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS execution_channel VARCHAR(20);

COMMENT ON COLUMN maintenance_execution.execution_channel IS '兼容保留（OPS.16.9）；业务途径见 OPS.16.10';

COMMENT ON COLUMN pm_execution.execution_channel IS '兼容保留（OPS.16.9）；业务途径见 OPS.16.10';

COMMENT ON COLUMN inspection_execution.execution_channel IS '兼容保留（OPS.16.9）；业务途径见 OPS.16.10';



-- OPS.16.10 头表途径 + 明细执行/确认途径

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS audit_channel VARCHAR(20);

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS audit_channel VARCHAR(20);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS audit_channel VARCHAR(20);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);



ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS execution_channel VARCHAR(20);

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS execution_channel VARCHAR(20);

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS execution_channel VARCHAR(20);

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);



COMMENT ON COLUMN maintenance_execution.create_channel IS '制单途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN maintenance_execution.submit_channel IS '提交途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN maintenance_execution.audit_channel IS '审核途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN maintenance_execution.delete_channel IS '删除途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN maintenance_execution_item.execution_channel IS '执行途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN maintenance_execution_item.confirm_channel IS '确认途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN pm_execution.create_channel IS '制单途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN pm_execution.submit_channel IS '提交途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN pm_execution.audit_channel IS '审核途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN pm_execution.delete_channel IS '删除途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN pm_execution_item.execution_channel IS '执行途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN pm_execution_item.confirm_channel IS '确认途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN inspection_execution.create_channel IS '制单途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN inspection_execution.submit_channel IS '提交途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN inspection_execution.audit_channel IS '审核途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN inspection_execution.delete_channel IS '删除途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN inspection_execution_item.execution_channel IS '执行途径 web/app/mp（OPS.16.10）';

COMMENT ON COLUMN inspection_execution_item.confirm_channel IS '确认途径 web/app/mp（OPS.16.10）';



-- OPS.16.14 明细确认人/时间

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS confirmed_by UUID;

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS confirmed_by_name VARCHAR(100);

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS confirmed_by UUID;

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS confirmed_by_name VARCHAR(100);

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS confirmed_by UUID;

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS confirmed_by_name VARCHAR(100);

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMP WITH TIME ZONE;

COMMENT ON COLUMN maintenance_execution_item.confirmed_by IS '确认人（OPS.16.14）';

COMMENT ON COLUMN maintenance_execution_item.confirmed_by_name IS '确认人姓名快照（OPS.16.14）';

COMMENT ON COLUMN maintenance_execution_item.confirmed_at IS '确认时间（OPS.16.14）';

COMMENT ON COLUMN pm_execution_item.confirmed_by IS '确认人（OPS.16.14）';

COMMENT ON COLUMN pm_execution_item.confirmed_by_name IS '确认人姓名快照（OPS.16.14）';

COMMENT ON COLUMN pm_execution_item.confirmed_at IS '确认时间（OPS.16.14）';

COMMENT ON COLUMN inspection_execution_item.confirmed_by IS '确认人（OPS.16.14）';

COMMENT ON COLUMN inspection_execution_item.confirmed_by_name IS '确认人姓名快照（OPS.16.14）';

COMMENT ON COLUMN inspection_execution_item.confirmed_at IS '确认时间（OPS.16.14）';



-- OPS.16.15 执行单头表周期（直开/展示；编辑锁定）

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS cycle_type VARCHAR(20);

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS cycle_value INTEGER;

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS cycle_days INTEGER;

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS cycle_type VARCHAR(20);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS cycle_value INTEGER;

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS cycle_days INTEGER;

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS cycle_type VARCHAR(20);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS cycle_value INTEGER;

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS cycle_days INTEGER;

COMMENT ON COLUMN maintenance_execution.cycle_type IS '周期类型（OPS.16.15 直开快照）';

COMMENT ON COLUMN maintenance_execution.cycle_value IS '周期值（OPS.16.15）';

COMMENT ON COLUMN maintenance_execution.cycle_days IS '周期天数（OPS.16.15）';

COMMENT ON COLUMN pm_execution.cycle_type IS '周期类型（OPS.16.15）';

COMMENT ON COLUMN pm_execution.cycle_value IS '周期值（OPS.16.15）';

COMMENT ON COLUMN pm_execution.cycle_days IS '周期天数（OPS.16.15）';

COMMENT ON COLUMN inspection_execution.cycle_type IS '周期类型（OPS.16.15）';

COMMENT ON COLUMN inspection_execution.cycle_value IS '周期值（OPS.16.15）';

COMMENT ON COLUMN inspection_execution.cycle_days IS '周期天数（OPS.16.15）';



-- OPS.16.16 纳入申请表（存量租户）

CREATE TABLE IF NOT EXISTS ops_plan_include_request (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    module VARCHAR(20) NOT NULL,

    plan_id UUID NOT NULL,

    plan_no VARCHAR(30),

    device_id UUID NOT NULL,

    device_code VARCHAR(20),

    device_name VARCHAR(200),

    dept_id UUID,

    dept_name VARCHAR(100),

    status VARCHAR(20) NOT NULL DEFAULT 'pending',

    remark TEXT,

    reject_reason TEXT,

    create_channel VARCHAR(20),

    applicant_id UUID,

    applicant_name VARCHAR(100),

    approved_by UUID,

    approved_by_name VARCHAR(100),

    approved_at TIMESTAMP WITH TIME ZONE,

    result_plan_item_id UUID,

    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,

    created_by UUID,

    updated_by UUID,

    created_by_name VARCHAR(100),

    updated_by_name VARCHAR(100),

    is_deleted SMALLINT NOT NULL DEFAULT 0,

    deleted_at TIMESTAMPTZ,

    deleted_by UUID,

    deleted_by_name VARCHAR(100),

    delete_channel VARCHAR(20)

);

COMMENT ON TABLE ops_plan_include_request IS '运维计划纳入设备申请（OPS.16.16）';

ALTER TABLE ops_plan_include_request ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

COMMENT ON COLUMN ops_plan_include_request.create_channel IS '申请途径 web/app/mp（OPS.16.28）';

COMMENT ON COLUMN ops_plan_include_request.confirm_channel IS '确认途径（通过/驳回）web/app/mp（OPS.16.28）';



-- OPS.16.12 执行类型：到期执行 / 执行补录

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS execution_kind VARCHAR(20) DEFAULT 'due';

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS backfill_next_due_date DATE;

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS execution_kind VARCHAR(20) DEFAULT 'due';

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS backfill_next_due_date DATE;

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS execution_kind VARCHAR(20) DEFAULT 'due';

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS backfill_next_due_date DATE;

COMMENT ON COLUMN maintenance_execution.execution_kind IS 'due=到期执行 backfill=执行补录（OPS.16.12）';

COMMENT ON COLUMN maintenance_execution.backfill_next_due_date IS '补录可选下次到期；空则审核不改计划 next_due（OPS.16.12）';

COMMENT ON COLUMN pm_execution.execution_kind IS 'due=到期执行 backfill=执行补录（OPS.16.12）';

COMMENT ON COLUMN pm_execution.backfill_next_due_date IS '补录可选下次到期（OPS.16.12）';

COMMENT ON COLUMN inspection_execution.execution_kind IS 'due=到期执行 backfill=执行补录（OPS.16.12）';

COMMENT ON COLUMN inspection_execution.backfill_next_due_date IS '补录可选下次到期（OPS.16.12）';



-- OPS.16.29 修改途径 update_channel（最后一次修改端 web/app/mp）

ALTER TABLE maintenance_execution ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE pm_execution ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE inspection_execution ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE ops_plan_include_request ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

COMMENT ON COLUMN maintenance_execution.update_channel IS '修改途径 web/app/mp（OPS.16.29）';

COMMENT ON COLUMN pm_execution.update_channel IS '修改途径 web/app/mp（OPS.16.29）';

COMMENT ON COLUMN inspection_execution.update_channel IS '修改途径 web/app/mp（OPS.16.29）';

COMMENT ON COLUMN maintenance_execution_item.update_channel IS '修改途径 web/app/mp（OPS.16.29）';

COMMENT ON COLUMN pm_execution_item.update_channel IS '修改途径 web/app/mp（OPS.16.29）';

COMMENT ON COLUMN inspection_execution_item.update_channel IS '修改途径 web/app/mp（OPS.16.29）';

COMMENT ON COLUMN ops_plan_include_request.update_channel IS '修改途径 web/app/mp（OPS.16.29）';





-- OPS.16.29 多端业务补列（报修/盘点/计量/不良事件 + 执行明细删除途径）

ALTER TABLE maintenance_execution_item ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

ALTER TABLE pm_execution_item ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

ALTER TABLE inspection_execution_item ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);



ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS audit_channel VARCHAR(20);



ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS audit_channel VARCHAR(20);

ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);



ALTER TABLE metrology_execution ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE metrology_execution ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE metrology_execution ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE metrology_execution ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE metrology_execution ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

ALTER TABLE metrology_execution ADD COLUMN IF NOT EXISTS audit_channel VARCHAR(20);

ALTER TABLE metrology_execution_item ADD COLUMN IF NOT EXISTS execution_channel VARCHAR(20);

ALTER TABLE metrology_execution_item ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE metrology_execution_item ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);



ALTER TABLE adverse_event ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE adverse_event ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE adverse_event ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE adverse_event ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE adverse_event ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

ALTER TABLE adverse_event ADD COLUMN IF NOT EXISTS audit_channel VARCHAR(20);



COMMENT ON COLUMN repair_workorder.create_channel IS '制单途径 web/app/mp（OPS.16.29）';

COMMENT ON COLUMN inventory_check.create_channel IS '制单途径 web/app/mp（OPS.16.29）';

COMMENT ON COLUMN metrology_execution.create_channel IS '制单途径 web/app/mp（OPS.16.29）';

COMMENT ON COLUMN adverse_event.create_channel IS '制单途径 web/app/mp（OPS.16.29）';



-- MOB-PWR-01 电流标签多端途径

ALTER TABLE power_tag ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE power_tag ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

COMMENT ON COLUMN power_tag.create_channel IS '制单途径 web/app/mp（MOB-PWR-01）';

COMMENT ON COLUMN power_tag.update_channel IS '修改途径 web/app/mp（MOB-PWR-01）';



-- MOB-PWR-02 基站多端途径

ALTER TABLE power_base_station ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE power_base_station ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

COMMENT ON COLUMN power_base_station.create_channel IS '制单途径 web/app/mp（MOB-PWR-02）';

COMMENT ON COLUMN power_base_station.update_channel IS '修改途径 web/app/mp（MOB-PWR-02）';



-- OPS.16.29 / MOB-CHANNEL-01 公用借还多端途径

ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE shared_device_return ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE shared_device_return ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE shared_device_return ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE shared_device_return ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

COMMENT ON COLUMN shared_device_loan.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN shared_device_loan.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN shared_device_loan.submit_channel IS '提交途径 web/app/mp';

COMMENT ON COLUMN shared_device_loan.confirm_channel IS '审核/借出途径 web/app/mp';

COMMENT ON COLUMN shared_device_return.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN shared_device_return.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN shared_device_return.submit_channel IS '提交途径 web/app/mp';

COMMENT ON COLUMN shared_device_return.confirm_channel IS '审核途径 web/app/mp';



-- AST-GAP-REVIEW-01 / G1：台账标量补列（老租户）

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS udi_di VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS udi_pi VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS asset_manager_user_id UUID;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS asset_manager_name VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS clinical_owner_user_id UUID;

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS clinical_owner_name VARCHAR(100);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS eq_class VARCHAR(20);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS criticality VARCHAR(20);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS depreciation_method VARCHAR(40);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS acquisition_mode VARCHAR(40);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS ip_address VARCHAR(64);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS mac_address VARCHAR(64);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS gs1_gtin VARCHAR(32);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS lot_no VARCHAR(64);

ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS energy_class VARCHAR(20);

COMMENT ON COLUMN medical_device.udi_di IS 'UDI 产品标识 DI';

COMMENT ON COLUMN medical_device.udi_pi IS 'UDI 生产标识 PI';

COMMENT ON COLUMN medical_device.asset_manager_user_id IS '资产管理员（设备科责任人）';

COMMENT ON COLUMN medical_device.asset_manager_name IS '资产管理员姓名快照';

COMMENT ON COLUMN medical_device.clinical_owner_user_id IS '临床责任人';

COMMENT ON COLUMN medical_device.clinical_owner_name IS '临床责任人姓名快照';

COMMENT ON COLUMN medical_device.eq_class IS '医疗器械管理类别 class_1/2/3';

COMMENT ON COLUMN medical_device.criticality IS '临床关键等级 high/medium/low';

COMMENT ON COLUMN medical_device.depreciation_method IS '折旧方法';

COMMENT ON COLUMN medical_device.acquisition_mode IS '购置方式';

COMMENT ON COLUMN medical_device.ip_address IS '设备 IP 地址';

COMMENT ON COLUMN medical_device.mac_address IS '设备 MAC 地址';

COMMENT ON COLUMN medical_device.gs1_gtin IS 'GS1 GTIN';

COMMENT ON COLUMN medical_device.lot_no IS '生产批号';

COMMENT ON COLUMN medical_device.energy_class IS '能效等级';



-- AST-GAP-REVIEW G5 / P-05：报废处置去向与姓名快照（老租户）

ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS disposal_destination VARCHAR(200);

ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS disposal_proof_url VARCHAR(500);

ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS applicant_name VARCHAR(100);

ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS evaluator_name VARCHAR(100);

ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS approver_name VARCHAR(100);

COMMENT ON COLUMN device_scrap.disposal_destination IS '处置去向（单位/渠道说明）';

COMMENT ON COLUMN device_scrap.disposal_proof_url IS '处置证明附件URL';

COMMENT ON COLUMN device_scrap.applicant_name IS '申请人姓名快照（W.5）';

COMMENT ON COLUMN device_scrap.evaluator_name IS '评估人姓名快照（W.5）';

COMMENT ON COLUMN device_scrap.approver_name IS '审批人姓名快照（W.5）';



-- AST-GAP-REVIEW G5 / P-12：外部财务处置预留（老租户）

CREATE TABLE IF NOT EXISTS external_asset_disposition (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    device_id UUID NOT NULL REFERENCES medical_device(id),

    device_code VARCHAR(50),

    device_name VARCHAR(200),

    source_system VARCHAR(40) NOT NULL DEFAULT 'manual',

    external_ref VARCHAR(100),

    disposition_type VARCHAR(40) NOT NULL DEFAULT 'scrap',

    disposition_type_label VARCHAR(80),

    amount DECIMAL(15,2),

    occurred_at TIMESTAMPTZ,

    sync_status VARCHAR(20) NOT NULL DEFAULT 'pending',

    sync_message TEXT,

    payload JSONB,

    remark TEXT,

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

COMMENT ON TABLE external_asset_disposition IS '外部财务资产处置预留（AST-DISP-FIN / P-12）';



-- AST-YK-01：财务处置登记途径

ALTER TABLE external_asset_disposition ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE external_asset_disposition ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE external_asset_disposition ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN external_asset_disposition.create_channel IS '登记途径 web/app/mp（MOB-CHANNEL）';

COMMENT ON COLUMN external_asset_disposition.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN external_asset_disposition.delete_channel IS '删除途径 web/app/mp';

UPDATE external_asset_disposition SET create_channel = 'web'

 WHERE create_channel IS NULL AND COALESCE(is_deleted, 0) = 0;



-- AST-ARCH-01：设备档案排序/旋转角/来源

ALTER TABLE device_archive_file ADD COLUMN IF NOT EXISTS sort_order INTEGER NOT NULL DEFAULT 0;

ALTER TABLE device_archive_file ADD COLUMN IF NOT EXISTS rotate_angle INTEGER NOT NULL DEFAULT 0;

ALTER TABLE device_archive_file ADD COLUMN IF NOT EXISTS source VARCHAR(20);

COMMENT ON COLUMN device_archive_file.sort_order IS '类型内自定义排序（升序）';

COMMENT ON COLUMN device_archive_file.rotate_angle IS '预览旋转角 0/90/180/270（CSS）';

COMMENT ON COLUMN device_archive_file.source IS '来源 upload|eloam|copy';



-- WX-BIND-01 / PLT-AUDIT-2026-10-26

ALTER TABLE power_tag_bind_log ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

COMMENT ON COLUMN power_tag_bind_log.create_channel IS '绑定/解绑操作途径 web/app/mp（MOB-CHANNEL）';



ALTER TABLE sys_entity_change_log ADD COLUMN IF NOT EXISTS operator_wx_openid VARCHAR(64);

COMMENT ON COLUMN sys_entity_change_log.operator_wx_openid IS '操作时微信 openid（小程序审计，WX-BIND-01）';

ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS operator_wx_openid VARCHAR(64);

COMMENT ON COLUMN sys_doc_change_log.operator_wx_openid IS '操作时微信 openid（小程序审计，WX-BIND-01）';

-- ---------- MOB-CHANNEL-05：App 平台附属标识（结构版本 31；勿并入 client 枚举） ----------
ALTER TABLE sys_entity_change_log ADD COLUMN IF NOT EXISTS app_platform VARCHAR(20);
COMMENT ON COLUMN sys_entity_change_log.app_platform IS 'App 平台 android|ios（仅 client=app；MOB-CHANNEL-05）';
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS app_platform VARCHAR(20);
COMMENT ON COLUMN sys_doc_change_log.app_platform IS 'App 平台 android|ios（仅 client=app；MOB-CHANNEL-05）';



CREATE TABLE IF NOT EXISTS sys_user_wx_bind (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    user_id UUID NOT NULL,

    wx_openid VARCHAR(64) NOT NULL,

    wx_unionid VARCHAR(64),

    mp_app_id VARCHAR(64),

    effective_from TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    effective_to TIMESTAMPTZ,

    bind_channel VARCHAR(20),

    unbind_channel VARCHAR(20),

    remark VARCHAR(500),

    unbound_at TIMESTAMPTZ,

    unbound_by UUID,

    unbound_by_name VARCHAR(100),

    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,

    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,

    created_by UUID,

    created_by_name VARCHAR(100),

    updated_by UUID,

    updated_by_name VARCHAR(100),

    is_deleted SMALLINT NOT NULL DEFAULT 0,

    deleted_at TIMESTAMPTZ,

    deleted_by UUID,

    deleted_by_name VARCHAR(100)

);

COMMENT ON TABLE sys_user_wx_bind IS '系统用户与微信账号区间绑定（多对多历史，WX-BIND-01）';

COMMENT ON COLUMN sys_user_wx_bind.effective_from IS '绑定生效起';

COMMENT ON COLUMN sys_user_wx_bind.effective_to IS '绑定生效止（空=当前有效；解绑时闭合）';

CREATE INDEX IF NOT EXISTS idx_sys_user_wx_bind_user ON sys_user_wx_bind(user_id, effective_from DESC);

CREATE INDEX IF NOT EXISTS idx_sys_user_wx_bind_openid ON sys_user_wx_bind(wx_openid, effective_from DESC);

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_wx_bind_openid_active

    ON sys_user_wx_bind (wx_openid)

    WHERE effective_to IS NULL AND COALESCE(is_deleted, 0) = 0 AND wx_openid <> '';



-- AST-AUDIT-CONV-01 / BACKLOG-AST-W5/W6：调拨设备冗余 + 姓名快照；盘点人员姓名；报废审计姓名

ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS device_code VARCHAR(20);

ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS applicant_name VARCHAR(100);

ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);

COMMENT ON COLUMN asset_transfer.device_code IS '设备编码快照（W.6）';

COMMENT ON COLUMN asset_transfer.device_name IS '设备名称快照（W.6）';

COMMENT ON COLUMN asset_transfer.applicant_name IS '申请人姓名快照（W.5）';

COMMENT ON COLUMN asset_transfer.created_by_name IS '制单人姓名快照（W.5）';

COMMENT ON COLUMN asset_transfer.updated_by_name IS '最后修改人姓名快照（W.5）';

COMMENT ON COLUMN asset_transfer.deleted_by_name IS '删除人姓名快照（W.5）';



ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS checker_name VARCHAR(100);

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS supervisor_name VARCHAR(100);

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);

COMMENT ON COLUMN inventory_check.checker_name IS '盘点人姓名快照（W.5）';

COMMENT ON COLUMN inventory_check.supervisor_name IS '监盘人姓名快照（W.5）';

COMMENT ON COLUMN inventory_check.created_by_name IS '制单人姓名快照（W.5）';



ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS checker_name VARCHAR(100);

ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);

COMMENT ON COLUMN inventory_check_item.checker_name IS '盘点人姓名快照（W.5）';



ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);

ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);

ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);

COMMENT ON COLUMN device_scrap.created_by_name IS '制单人姓名快照（W.5）';

COMMENT ON COLUMN device_scrap.updated_by_name IS '最后修改人姓名快照（W.5）';

COMMENT ON COLUMN device_scrap.deleted_by_name IS '删除人姓名快照（W.5）';



-- AST-DUP-03：仓单/盘点活跃明细业务键唯一 + 乐观锁列

ALTER TABLE device_outbound_item ADD COLUMN IF NOT EXISTS row_version INTEGER NOT NULL DEFAULT 1;

ALTER TABLE device_return_item ADD COLUMN IF NOT EXISTS row_version INTEGER NOT NULL DEFAULT 1;

ALTER TABLE device_goods_return_item ADD COLUMN IF NOT EXISTS row_version INTEGER NOT NULL DEFAULT 1;

ALTER TABLE device_entry_item ADD COLUMN IF NOT EXISTS row_version INTEGER NOT NULL DEFAULT 1;



-- 建唯一索引前软删重复活跃行（保留最早创建）

UPDATE device_outbound_item t SET is_deleted = 1, deleted_at = COALESCE(t.deleted_at, NOW()), updated_at = NOW()

WHERE COALESCE(t.is_deleted, 0) = 0 AND t.device_id IS NOT NULL

  AND t.ctid NOT IN (

    SELECT DISTINCT ON (outbound_id, device_id) ctid FROM device_outbound_item

    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL

    ORDER BY outbound_id, device_id, created_at ASC NULLS LAST, id ASC);

UPDATE device_return_item t SET is_deleted = 1, deleted_at = COALESCE(t.deleted_at, NOW()), updated_at = NOW()

WHERE COALESCE(t.is_deleted, 0) = 0 AND t.device_id IS NOT NULL

  AND t.ctid NOT IN (

    SELECT DISTINCT ON (return_id, device_id) ctid FROM device_return_item

    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL

    ORDER BY return_id, device_id, created_at ASC NULLS LAST, id ASC);

UPDATE device_goods_return_item t SET is_deleted = 1, deleted_at = COALESCE(t.deleted_at, NOW()), updated_at = NOW()

WHERE COALESCE(t.is_deleted, 0) = 0 AND t.device_id IS NOT NULL

  AND t.ctid NOT IN (

    SELECT DISTINCT ON (return_id, device_id) ctid FROM device_goods_return_item

    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL

    ORDER BY return_id, device_id, created_at ASC NULLS LAST, id ASC);

UPDATE inventory_check_item t SET is_deleted = 1, deleted_at = COALESCE(t.deleted_at, NOW()), updated_at = NOW()

WHERE COALESCE(t.is_deleted, 0) = 0 AND t.device_id IS NOT NULL

  AND t.ctid NOT IN (

    SELECT DISTINCT ON (check_id, device_id) ctid FROM inventory_check_item

    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL

    ORDER BY check_id, device_id, created_at ASC NULLS LAST, id ASC);



CREATE UNIQUE INDEX IF NOT EXISTS uk_outbound_item_device_alive

    ON device_outbound_item (outbound_id, device_id)

    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_return_item_device_alive

    ON device_return_item (return_id, device_id)

    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_goods_return_item_device_alive

    ON device_goods_return_item (return_id, device_id)

    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_inventory_item_device_alive

    ON inventory_check_item (check_id, device_id)

    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL;

COMMENT ON INDEX uk_outbound_item_device_alive IS '唯一：出库明细未删行(outbound_id,device_id)';

COMMENT ON INDEX uk_return_item_device_alive IS '唯一：退库明细未删行(return_id,device_id)';

COMMENT ON INDEX uk_goods_return_item_device_alive IS '唯一：退货明细未删行(return_id,device_id)';

COMMENT ON INDEX uk_inventory_item_device_alive IS '唯一：盘点明细未删行(check_id,device_id)';



-- AST-CH-01：仓单/调拨/报废途径列（盘点已有；通用回填见 R__data_fix MOB-CHANNEL-02）

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS audit_channel VARCHAR(20);

ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_outbound.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_outbound.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_outbound.submit_channel IS '提交途径 web/app/mp';

COMMENT ON COLUMN device_outbound.audit_channel IS '审核/发放途径 web/app/mp';

COMMENT ON COLUMN device_outbound.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE device_return ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE device_return ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_return.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_return.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_return.submit_channel IS '提交途径 web/app/mp';

COMMENT ON COLUMN device_return.confirm_channel IS '完成/审核途径 web/app/mp';

COMMENT ON COLUMN device_return.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_goods_return.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_goods_return.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_goods_return.submit_channel IS '提交途径 web/app/mp';

COMMENT ON COLUMN device_goods_return.confirm_channel IS '完成/审核途径 web/app/mp';

COMMENT ON COLUMN device_goods_return.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_entry.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_entry.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_entry.confirm_channel IS '完成入库途径 web/app/mp';

COMMENT ON COLUMN device_entry.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS audit_channel VARCHAR(20);

ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN asset_transfer.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN asset_transfer.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN asset_transfer.submit_channel IS '提交途径 web/app/mp';

COMMENT ON COLUMN asset_transfer.audit_channel IS '审核途径 web/app/mp';

COMMENT ON COLUMN asset_transfer.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS submit_channel VARCHAR(20);

ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS audit_channel VARCHAR(20);

ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_scrap.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_scrap.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_scrap.submit_channel IS '提交途径 web/app/mp';

COMMENT ON COLUMN device_scrap.audit_channel IS '审核途径 web/app/mp';

COMMENT ON COLUMN device_scrap.delete_channel IS '删除途径 web/app/mp';



-- AST-BASELINE-01（2026-12-03）：附属低值品冗余设备编码/名称（W.6）

ALTER TABLE device_accessory ADD COLUMN IF NOT EXISTS device_code VARCHAR(50);

ALTER TABLE device_accessory ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

COMMENT ON COLUMN device_accessory.device_code IS '设备编码快照（W.6）';

COMMENT ON COLUMN device_accessory.device_name IS '设备名称快照（W.6）';

COMMENT ON COLUMN device_accessory.accessory_name IS '附属品名称';

COMMENT ON COLUMN device_accessory.accessory_code IS '附属品编码';

COMMENT ON COLUMN device_accessory.unit_price IS '单价';



-- AST-BASELINE-01.1（2026-12-03）：设备从表多端途径列（§5.10）

ALTER TABLE device_accessory ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_accessory ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_accessory ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_accessory.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_accessory.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_accessory.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE device_license ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_license ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_license ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_license.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_license.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_license.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE device_training_auth ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_training_auth ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_training_auth ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_training_auth.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_training_auth.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_training_auth.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE device_archive_file ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_archive_file ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_archive_file ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_archive_file.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_archive_file.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_archive_file.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE device_udi_history ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_udi_history ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_udi_history ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_udi_history.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_udi_history.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_udi_history.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE device_part_replacement ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_part_replacement ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_part_replacement ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE device_part_replacement ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_part_replacement.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_part_replacement.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_part_replacement.confirm_channel IS '确认途径 web/app/mp';

COMMENT ON COLUMN device_part_replacement.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE device_ownership_period ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_ownership_period ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_ownership_period ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE device_ownership_period ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_ownership_period.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_ownership_period.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_ownership_period.confirm_channel IS '确认途径 web/app/mp';

COMMENT ON COLUMN device_ownership_period.delete_channel IS '删除途径 web/app/mp';



ALTER TABLE device_location_period ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE device_location_period ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE device_location_period ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE device_location_period ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN device_location_period.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN device_location_period.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN device_location_period.confirm_channel IS '确认途径 web/app/mp';

COMMENT ON COLUMN device_location_period.delete_channel IS '删除途径 web/app/mp';





-- SHR-SHARED-HIST-01：公用设备标志区间

CREATE TABLE IF NOT EXISTS device_shared_period (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    device_id UUID NOT NULL REFERENCES medical_device(id),

    device_code VARCHAR(50),

    device_name VARCHAR(200),

    effective_from TIMESTAMPTZ NOT NULL,

    effective_to TIMESTAMPTZ,

    shared_fee_mode VARCHAR(20),

    shared_fee_time_unit VARCHAR(10),

    shared_fee_unit_price DECIMAL(12,2),

    source_mode VARCHAR(40),

    remark TEXT,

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

COMMENT ON TABLE device_shared_period IS '设备公用标志区间（SHR-SHARED-HIST-01）';

COMMENT ON COLUMN device_shared_period.device_id IS '设备';

COMMENT ON COLUMN device_shared_period.device_code IS '设备编码冗余';

COMMENT ON COLUMN device_shared_period.device_name IS '设备名称冗余';

COMMENT ON COLUMN device_shared_period.effective_from IS '设为公用起';

COMMENT ON COLUMN device_shared_period.effective_to IS '取消公用止（空=当前仍为公用）';

COMMENT ON COLUMN device_shared_period.shared_fee_mode IS '设为公用时计费方式快照';

COMMENT ON COLUMN device_shared_period.shared_fee_time_unit IS '计时单位快照';

COMMENT ON COLUMN device_shared_period.shared_fee_unit_price IS '单价快照';

COMMENT ON COLUMN device_shared_period.source_mode IS '生成方式 register|cancel|backfill|ledger';

CREATE INDEX IF NOT EXISTS idx_device_shared_period_device ON device_shared_period(device_id) WHERE is_deleted = 0;





-- MOB 3.3-a：消息已读途径

ALTER TABLE sys_notification ADD COLUMN IF NOT EXISTS read_channel VARCHAR(20);

COMMENT ON COLUMN sys_notification.read_channel IS '已读途径 web/app/mp';





-- PUR-CHAIN-01 / AST-LC-01：采购业务链 / 尝试 / 设备生命周期关联

CREATE TABLE IF NOT EXISTS purchase_biz_chain (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    chain_no VARCHAR(40) NOT NULL,

    title VARCHAR(200),

    plan_id UUID,

    dept_id UUID,

    status VARCHAR(20) NOT NULL DEFAULT 'open',

    origin_chain_id UUID,

    remark TEXT,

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

CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_biz_chain_no ON purchase_biz_chain(chain_no) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_purchase_biz_chain_plan ON purchase_biz_chain(plan_id) WHERE is_deleted = 0;

COMMENT ON TABLE purchase_biz_chain IS '采购业务链（PUR-CHAIN-01）';

COMMENT ON COLUMN purchase_biz_chain.chain_no IS '业务链编号（对齐 business_chain_no）';

COMMENT ON COLUMN purchase_biz_chain.title IS '链标题';

COMMENT ON COLUMN purchase_biz_chain.plan_id IS '来源采购计划';

COMMENT ON COLUMN purchase_biz_chain.dept_id IS '科室';

COMMENT ON COLUMN purchase_biz_chain.status IS 'open/closed/cancelled';

COMMENT ON COLUMN purchase_biz_chain.origin_chain_id IS '重新组包时指向原链';



CREATE TABLE IF NOT EXISTS purchase_biz_attempt (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    chain_id UUID NOT NULL,

    parent_attempt_id UUID,

    attempt_no INT NOT NULL,

    fork_reason VARCHAR(40),

    status VARCHAR(20) NOT NULL DEFAULT 'open',

    result VARCHAR(30) NOT NULL DEFAULT 'in_progress',

    remark TEXT,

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

CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_biz_attempt_no ON purchase_biz_attempt(chain_id, attempt_no) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_purchase_biz_attempt_chain ON purchase_biz_attempt(chain_id) WHERE is_deleted = 0;

COMMENT ON TABLE purchase_biz_attempt IS '采购业务链尝试（流标再招等同链新 Attempt）';

COMMENT ON COLUMN purchase_biz_attempt.chain_id IS '所属业务链';

COMMENT ON COLUMN purchase_biz_attempt.parent_attempt_id IS '父尝试';

COMMENT ON COLUMN purchase_biz_attempt.attempt_no IS '尝试序号（从 1 起）';

COMMENT ON COLUMN purchase_biz_attempt.fork_reason IS 'initial/rebidding/rejected_retry/repack';

COMMENT ON COLUMN purchase_biz_attempt.status IS 'open/closed';

COMMENT ON COLUMN purchase_biz_attempt.result IS 'in_progress/passed/rejected/failed_bid/cancelled/repacked';



CREATE TABLE IF NOT EXISTS device_lifecycle_link (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    device_id UUID NOT NULL REFERENCES medical_device(id),

    device_code VARCHAR(50),

    device_name VARCHAR(200),

    chain_id UUID NOT NULL,

    attempt_id UUID,

    link_type VARCHAR(20) NOT NULL,

    linked_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    remark TEXT,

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

CREATE UNIQUE INDEX IF NOT EXISTS uk_device_lifecycle_link_dev_chain ON device_lifecycle_link(device_id, chain_id) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_device_lifecycle_link_device ON device_lifecycle_link(device_id) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_device_lifecycle_link_chain ON device_lifecycle_link(chain_id) WHERE is_deleted = 0;

COMMENT ON TABLE device_lifecycle_link IS '设备与采购业务链关联（formal/backfill，AST-LC-01）';

COMMENT ON COLUMN device_lifecycle_link.link_type IS 'formal=入库自动 / backfill=事后补关联';

COMMENT ON COLUMN device_lifecycle_link.attempt_id IS '可选：关联到具体 Attempt';





-- SHR-LOCK-01：智能锁对主数据 + 设备绑锁区间（软件壳；硬件选配）

CREATE TABLE IF NOT EXISTS device_lock_pair (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    lock_pair_no VARCHAR(40) NOT NULL,

    host_code VARCHAR(80) NOT NULL,

    tag_code VARCHAR(80),

    lock_name VARCHAR(200),

    location_detail VARCHAR(500),

    device_id UUID REFERENCES medical_device(id),

    device_code VARCHAR(50),

    device_name VARCHAR(200),

    lock_status VARCHAR(20) NOT NULL DEFAULT 'closed',

    is_active BOOLEAN NOT NULL DEFAULT TRUE,

    vendor_code VARCHAR(40),

    hardware_enabled BOOLEAN NOT NULL DEFAULT FALSE,

    remark TEXT,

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

CREATE UNIQUE INDEX IF NOT EXISTS uk_device_lock_pair_no ON device_lock_pair(lock_pair_no) WHERE is_deleted = 0;

CREATE UNIQUE INDEX IF NOT EXISTS uk_device_lock_host_code ON device_lock_pair(host_code) WHERE is_deleted = 0;

CREATE UNIQUE INDEX IF NOT EXISTS uk_device_lock_device_open ON device_lock_pair(device_id) WHERE is_deleted = 0 AND device_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_device_lock_pair_device ON device_lock_pair(device_id) WHERE is_deleted = 0;

COMMENT ON TABLE device_lock_pair IS '设备智能锁对（SHR-LOCK-01；子母端一对一）';

COMMENT ON COLUMN device_lock_pair.lock_pair_no IS '锁对编号';

COMMENT ON COLUMN device_lock_pair.host_code IS '母端业务码（开锁/归还必扫）';

COMMENT ON COLUMN device_lock_pair.tag_code IS '子端运维码（可选）';

COMMENT ON COLUMN device_lock_pair.lock_name IS '锁对名称';

COMMENT ON COLUMN device_lock_pair.location_detail IS '存放点/挂座位置';

COMMENT ON COLUMN device_lock_pair.device_id IS '当前绑定设备';

COMMENT ON COLUMN device_lock_pair.lock_status IS 'closed/open/offline/unknown（软件态；硬件回写可覆盖）';

COMMENT ON COLUMN device_lock_pair.hardware_enabled IS '是否启用真实硬件（选配；否=仅主数据+Mock）';

COMMENT ON COLUMN device_lock_pair.vendor_code IS '厂商适配码预留';



CREATE TABLE IF NOT EXISTS device_lock_bind_period (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    lock_pair_id UUID NOT NULL,

    lock_pair_no VARCHAR(40),

    host_code VARCHAR(80),

    device_id UUID NOT NULL REFERENCES medical_device(id),

    device_code VARCHAR(50),

    device_name VARCHAR(200),

    effective_from TIMESTAMPTZ NOT NULL,

    effective_to TIMESTAMPTZ,

    source_mode VARCHAR(40),

    remark TEXT,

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

CREATE INDEX IF NOT EXISTS idx_device_lock_bind_lock ON device_lock_bind_period(lock_pair_id) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_device_lock_bind_device ON device_lock_bind_period(device_id) WHERE is_deleted = 0;

CREATE UNIQUE INDEX IF NOT EXISTS uk_device_lock_bind_open_lock ON device_lock_bind_period(lock_pair_id) WHERE is_deleted = 0 AND effective_to IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_device_lock_bind_open_device ON device_lock_bind_period(device_id) WHERE is_deleted = 0 AND effective_to IS NULL;

COMMENT ON TABLE device_lock_bind_period IS '锁-设备绑定区间（锁侧与台账侧同源，SHR-LOCK-01）';

COMMENT ON COLUMN device_lock_bind_period.effective_from IS '绑锁起';

COMMENT ON COLUMN device_lock_bind_period.effective_to IS '解绑止（空=当前仍绑定）';

COMMENT ON COLUMN device_lock_bind_period.source_mode IS 'bind/unbind/ledger/backfill';





-- SHR-UNMANNED-01：开锁/归还扫母端会话（审计；防重放）

CREATE TABLE IF NOT EXISTS device_lock_session (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    lock_pair_id UUID NOT NULL,

    lock_pair_no VARCHAR(40),

    host_code VARCHAR(80) NOT NULL,

    device_id UUID,

    device_code VARCHAR(50),

    device_name VARCHAR(200),

    loan_id UUID,

    loan_no VARCHAR(40),

    session_type VARCHAR(20) NOT NULL,

    operator_id UUID,

    operator_name VARCHAR(100),

    result_status VARCHAR(20) NOT NULL DEFAULT 'success',

    result_message VARCHAR(500),

    occurred_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    client VARCHAR(20),

    remark TEXT,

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

CREATE INDEX IF NOT EXISTS idx_device_lock_session_lock ON device_lock_session(lock_pair_id) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_device_lock_session_device ON device_lock_session(device_id) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_device_lock_session_loan ON device_lock_session(loan_id) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_device_lock_session_host_time ON device_lock_session(host_code, occurred_at DESC) WHERE is_deleted = 0;

COMMENT ON TABLE device_lock_session IS '锁开/关扫母端会话（SHR-UNMANNED-01）';

COMMENT ON COLUMN device_lock_session.session_type IS 'unlock=开锁借出 / return=合扣归还';

COMMENT ON COLUMN device_lock_session.result_status IS 'success/rejected';

COMMENT ON COLUMN device_lock_session.operator_id IS '扫码操作人（借出人或归还人）';





-- AST-FIN-SYNC-01：财务台账同步入（软件壳；真接口待院方）

CREATE TABLE IF NOT EXISTS finance_asset_sync_batch (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    batch_no VARCHAR(40) NOT NULL,

    source_system VARCHAR(40) NOT NULL DEFAULT 'mock',

    sync_mode VARCHAR(20) NOT NULL DEFAULT 'pull',

    status VARCHAR(20) NOT NULL DEFAULT 'draft',

    conflict_policy VARCHAR(40) NOT NULL DEFAULT 'skip_existing',

    total_count INT NOT NULL DEFAULT 0,

    created_count INT NOT NULL DEFAULT 0,

    skipped_count INT NOT NULL DEFAULT 0,

    conflict_count INT NOT NULL DEFAULT 0,

    started_at TIMESTAMPTZ,

    finished_at TIMESTAMPTZ,

    remark TEXT,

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

CREATE UNIQUE INDEX IF NOT EXISTS uk_finance_asset_sync_batch_no ON finance_asset_sync_batch(batch_no) WHERE is_deleted = 0;

COMMENT ON TABLE finance_asset_sync_batch IS '财务台账同步批次（AST-FIN-SYNC-01）';

COMMENT ON COLUMN finance_asset_sync_batch.conflict_policy IS 'skip_existing=已有编码跳过（一期默认）；overwrite/manual 待院方确认';

COMMENT ON COLUMN finance_asset_sync_batch.source_system IS 'mock/finance/kd/...';



CREATE TABLE IF NOT EXISTS finance_asset_sync_item (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    batch_id UUID NOT NULL,

    batch_no VARCHAR(40),

    external_ref VARCHAR(100),

    device_code VARCHAR(50),

    device_name VARCHAR(200),

    brand VARCHAR(100),

    model VARCHAR(100),

    serial_number VARCHAR(100),

    match_device_id UUID,

    action VARCHAR(20) NOT NULL DEFAULT 'pending',

    conflict_reason VARCHAR(200),

    payload_json TEXT,

    status VARCHAR(20) NOT NULL DEFAULT 'pending',

    remark TEXT,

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

CREATE INDEX IF NOT EXISTS idx_finance_asset_sync_item_batch ON finance_asset_sync_item(batch_id) WHERE is_deleted = 0;

COMMENT ON TABLE finance_asset_sync_item IS '财务台账同步明细（AST-FIN-SYNC-01）';

COMMENT ON COLUMN finance_asset_sync_item.action IS 'create/skip/update/conflict/pending';



CREATE TABLE IF NOT EXISTS shared_unmanned_auth (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    user_id UUID NOT NULL,

    user_name VARCHAR(100),

    device_id UUID,

    device_code VARCHAR(50),

    device_name VARCHAR(200),

    is_active BOOLEAN NOT NULL DEFAULT TRUE,

    remark TEXT,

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

CREATE UNIQUE INDEX IF NOT EXISTS uk_shared_unmanned_auth_user_device

    ON shared_unmanned_auth(user_id, COALESCE(device_id, '00000000-0000-0000-0000-000000000000'::uuid))

    WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_shared_unmanned_auth_user ON shared_unmanned_auth(user_id) WHERE is_deleted = 0;

COMMENT ON TABLE shared_unmanned_auth IS '无人值守免审授权名单（SHR-UNMANNED 二期）';

COMMENT ON COLUMN shared_unmanned_auth.device_id IS '空=该用户对所有绑锁公用设备可免审开锁；非空=仅该设备';



CREATE TABLE IF NOT EXISTS purchase_front_stage (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    stage_no VARCHAR(40) NOT NULL,

    stage VARCHAR(40) NOT NULL,

    chain_id UUID,

    chain_no VARCHAR(40),

    plan_id UUID,

    plan_code VARCHAR(40),

    title VARCHAR(200),

    summary TEXT,

    result VARCHAR(20) NOT NULL DEFAULT 'draft',

    occurred_at TIMESTAMPTZ,

    attachment_url VARCHAR(500),

    attachment_name VARCHAR(200),

    dept_id UUID,

    dept_name VARCHAR(100),

    applicant_id UUID,

    applicant_name VARCHAR(100),

    remark TEXT,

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

CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_front_stage_no ON purchase_front_stage(stage_no) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_purchase_front_stage_chain ON purchase_front_stage(chain_id) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_purchase_front_stage_plan ON purchase_front_stage(plan_id) WHERE is_deleted = 0;

COMMENT ON TABLE purchase_front_stage IS '采购招标前阶段单据（PUR-FRONT-01）';

COMMENT ON COLUMN purchase_front_stage.stage IS 'demand_research/engineer_review/argumentation/demand_submit/meeting';

COMMENT ON COLUMN purchase_front_stage.result IS 'draft/in_progress/passed/rejected/cancelled/completed';





-- AST-FIELD-ENRICH-01：业务记录字段充实（2026-12-03）
ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS original_value DECIMAL(15,2);
ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS net_value DECIMAL(15,2);
ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS dept_id UUID;
ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS dept_name VARCHAR(100);
ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS evaluation_date DATE;
COMMENT ON COLUMN device_scrap.original_value IS '报废时账面原值快照';
COMMENT ON COLUMN device_scrap.net_value IS '报废时账面净值快照';
COMMENT ON COLUMN device_scrap.dept_id IS '报废时使用科室';
COMMENT ON COLUMN device_scrap.dept_name IS '报废时使用科室名称快照（W.6）';
COMMENT ON COLUMN device_scrap.evaluation_date IS '技术鉴定/评估日期';

ALTER TABLE device_license ADD COLUMN IF NOT EXISTS next_inspect_date DATE;
COMMENT ON COLUMN device_license.next_inspect_date IS '下次检定/检验日期（可与有效期不同）';

ALTER TABLE device_training_auth ADD COLUMN IF NOT EXISTS file_url VARCHAR(500);
ALTER TABLE device_training_auth ADD COLUMN IF NOT EXISTS file_name VARCHAR(200);
ALTER TABLE device_training_auth ADD COLUMN IF NOT EXISTS trainer_name VARCHAR(100);
COMMENT ON COLUMN device_training_auth.file_url IS '证书扫描件地址';
COMMENT ON COLUMN device_training_auth.file_name IS '证书扫描件文件名';
COMMENT ON COLUMN device_training_auth.trainer_name IS '培训机构/讲师';

ALTER TABLE device_warranty ADD COLUMN IF NOT EXISTS contact_phone VARCHAR(50);
ALTER TABLE device_warranty ADD COLUMN IF NOT EXISTS contact_person VARCHAR(100);
ALTER TABLE device_warranty ADD COLUMN IF NOT EXISTS coverage_type VARCHAR(20);
ALTER TABLE device_warranty ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE device_warranty ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
COMMENT ON COLUMN device_warranty.contact_phone IS '维保服务电话';
COMMENT ON COLUMN device_warranty.contact_person IS '维保联系人';
COMMENT ON COLUMN device_warranty.coverage_type IS '维保范围 full/labor/parts/onsite/other';
COMMENT ON COLUMN device_warranty.create_channel IS '制单途径 web/app/mp';
COMMENT ON COLUMN device_warranty.update_channel IS '修改途径 web/app/mp';

ALTER TABLE inventory_check_item ADD COLUMN IF NOT EXISTS serial_number VARCHAR(100);
COMMENT ON COLUMN inventory_check_item.serial_number IS '盘点时序列号快照';

ALTER TABLE external_asset_disposition ADD COLUMN IF NOT EXISTS scrap_id UUID;
ALTER TABLE external_asset_disposition ADD COLUMN IF NOT EXISTS scrap_no VARCHAR(30);
ALTER TABLE external_asset_disposition ADD COLUMN IF NOT EXISTS dept_id UUID;
ALTER TABLE external_asset_disposition ADD COLUMN IF NOT EXISTS dept_name VARCHAR(100);
ALTER TABLE external_asset_disposition ADD COLUMN IF NOT EXISTS voucher_url VARCHAR(500);
COMMENT ON COLUMN external_asset_disposition.scrap_id IS '关联报废单';
COMMENT ON COLUMN external_asset_disposition.scrap_no IS '报废单号冗余';
COMMENT ON COLUMN external_asset_disposition.dept_id IS '设备使用科室快照';
COMMENT ON COLUMN external_asset_disposition.dept_name IS '科室名称快照';
COMMENT ON COLUMN external_asset_disposition.voucher_url IS '财务凭证附件URL';

ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS contact_phone VARCHAR(50);
COMMENT ON COLUMN repair_workorder.contact_phone IS '报修联系电话';

ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS applicant_name VARCHAR(100);
ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS from_dept_name VARCHAR(100);
ALTER TABLE shared_device_loan ADD COLUMN IF NOT EXISTS to_dept_name VARCHAR(100);
COMMENT ON COLUMN shared_device_loan.applicant_name IS '申请人姓名快照（W.5）';
COMMENT ON COLUMN shared_device_loan.from_dept_name IS '出借科室名称快照（W.6）';
COMMENT ON COLUMN shared_device_loan.to_dept_name IS '借入科室名称快照（W.6）';

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS estimated_amount DECIMAL(15,2);
COMMENT ON COLUMN purchase_front_stage.estimated_amount IS '论证/会议预算金额';

ALTER TABLE device_accessory ADD COLUMN IF NOT EXISTS status VARCHAR(20);
ALTER TABLE device_accessory ADD COLUMN IF NOT EXISTS specification VARCHAR(200);
ALTER TABLE device_accessory ADD COLUMN IF NOT EXISTS serial_number VARCHAR(100);
ALTER TABLE device_accessory ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);
ALTER TABLE device_accessory ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);
COMMENT ON COLUMN device_accessory.status IS '附属品状态 in_use/missing/damaged/scrapped';
COMMENT ON COLUMN device_accessory.specification IS '规格型号';
COMMENT ON COLUMN device_accessory.serial_number IS '序列号';



-- DEV-BATCH-01：通用业务附件 / 手工审核进程 / 高额维修申请 / 配件途径字段（2026-12-05）

CREATE TABLE IF NOT EXISTS biz_doc_file (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    entity_type VARCHAR(64) NOT NULL,

    entity_id UUID NOT NULL,

    biz_no VARCHAR(50),

    title VARCHAR(200),

    file_url VARCHAR(500) NOT NULL,

    file_name VARCHAR(200),

    content_type VARCHAR(100),

    file_size BIGINT,

    rotate_angle INT NOT NULL DEFAULT 0,

    sort_order INT DEFAULT 0,

    remark TEXT,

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

CREATE INDEX IF NOT EXISTS idx_biz_doc_file_entity ON biz_doc_file(entity_type, entity_id) WHERE is_deleted = 0;

COMMENT ON TABLE biz_doc_file IS '通用业务附件（DEV-BATCH-01 / PLT-APPLY）';

COMMENT ON COLUMN biz_doc_file.entity_type IS '业务实体类型（如 purchase_plan / repair_high_apply）';

COMMENT ON COLUMN biz_doc_file.entity_id IS '业务实体主键';

COMMENT ON COLUMN biz_doc_file.biz_no IS '业务单号冗余';

COMMENT ON COLUMN biz_doc_file.rotate_angle IS '预览旋转角 0/90/180/270';

COMMENT ON COLUMN biz_doc_file.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN biz_doc_file.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN biz_doc_file.delete_channel IS '删除途径 web/app/mp';



CREATE TABLE IF NOT EXISTS biz_manual_audit_process (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    entity_type VARCHAR(64) NOT NULL,

    entity_id UUID NOT NULL,

    biz_no VARCHAR(50),

    audit_level VARCHAR(100),

    auditor_name VARCHAR(100),

    signed_at TIMESTAMPTZ,

    opinion TEXT,

    signature_file_url VARCHAR(500),

    confirm_status VARCHAR(20) NOT NULL DEFAULT 'draft',

    confirmed_at TIMESTAMPTZ,

    confirmed_by UUID,

    confirmed_by_name VARCHAR(100),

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

CREATE INDEX IF NOT EXISTS idx_biz_manual_audit_entity ON biz_manual_audit_process(entity_type, entity_id) WHERE is_deleted = 0;

COMMENT ON TABLE biz_manual_audit_process IS '申请单手工审核进程（PLT-APPLY-01/02）';

COMMENT ON COLUMN biz_manual_audit_process.audit_level IS '审批级别';

COMMENT ON COLUMN biz_manual_audit_process.auditor_name IS '审核人姓名';

COMMENT ON COLUMN biz_manual_audit_process.signed_at IS '签字时间';

COMMENT ON COLUMN biz_manual_audit_process.confirm_status IS '确认状态 draft|confirmed';

COMMENT ON COLUMN biz_manual_audit_process.signature_file_url IS '签字件附件地址';



-- PLT-APPLY-UI-03：手工审核进程审核人 FK

ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS auditor_id UUID;

COMMENT ON COLUMN biz_manual_audit_process.auditor_id IS '审核人用户ID（选择，姓名冗余 auditor_name）';



-- PUR-APPLY-REJECT-01：进程行审核结果 + 申请头驳回意见

ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS audit_result VARCHAR(20) NOT NULL DEFAULT 'passed';

COMMENT ON COLUMN biz_manual_audit_process.audit_result IS '审核结果 passed|rejected|record_only（PUR-APPLY-REJECT-01）';



-- PUR-PROC-ABORT-01：进程旁路态 aborted/superseded（confirm_status 扩展）+ 中止快照

ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS abort_reason TEXT;

ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS aborted_at TIMESTAMPTZ;

ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS aborted_by UUID;

ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS aborted_by_name VARCHAR(100);

COMMENT ON COLUMN biz_manual_audit_process.confirm_status IS '确认状态 draft|confirmed|aborted|superseded（PUR-PROC-ABORT-01）';

COMMENT ON COLUMN biz_manual_audit_process.abort_reason IS '中止/被取代原因';

COMMENT ON COLUMN biz_manual_audit_process.aborted_at IS '中止/被取代时间';

COMMENT ON COLUMN biz_manual_audit_process.aborted_by IS '中止操作人';

COMMENT ON COLUMN biz_manual_audit_process.aborted_by_name IS '中止操作人姓名快照';



-- PUR-QA-LAYOUT-02 / MOB-CHANNEL：手工审核进程途径

ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN biz_manual_audit_process.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN biz_manual_audit_process.update_channel IS '修改/中止途径 web/app/mp';

COMMENT ON COLUMN biz_manual_audit_process.confirm_channel IS '确认途径 web/app/mp';

COMMENT ON COLUMN biz_manual_audit_process.delete_channel IS '删除途径 web/app/mp';



-- PUR-CONTRACT-CLOSE-01：合同完结/终止快照

ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS closed_at TIMESTAMPTZ;

ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS closed_by UUID;

ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS closed_by_name VARCHAR(100);

ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS close_reason TEXT;

COMMENT ON COLUMN purchase_contract.closed_at IS '完结/终止时间（PUR-CONTRACT-CLOSE-01）';

COMMENT ON COLUMN purchase_contract.closed_by IS '完结/终止操作人';

COMMENT ON COLUMN purchase_contract.closed_by_name IS '完结/终止操作人姓名快照';

COMMENT ON COLUMN purchase_contract.close_reason IS '终止原因（完结可空）';



ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS reject_reason TEXT;

COMMENT ON COLUMN purchase_plan.reject_reason IS '整单审核不通过意见（PUR-APPLY-REJECT-01）';

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS rejected_at TIMESTAMPTZ;

COMMENT ON COLUMN purchase_plan.rejected_at IS '整单不通过时间';

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS rejected_by UUID;

COMMENT ON COLUMN purchase_plan.rejected_by IS '整单不通过操作人';

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS rejected_by_name VARCHAR(100);

COMMENT ON COLUMN purchase_plan.rejected_by_name IS '整单不通过操作人姓名快照';



CREATE TABLE IF NOT EXISTS repair_high_apply (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    apply_no VARCHAR(30) NOT NULL,

    device_id UUID,

    device_code VARCHAR(50),

    device_name VARCHAR(200),

    workorder_id UUID,

    wo_no VARCHAR(40),

    estimated_amount DECIMAL(15,2),

    fault_scope TEXT,

    repair_goal TEXT,

    economy_assess VARCHAR(40),

    purchase_method VARCHAR(40),

    sole_source_reason TEXT,

    status VARCHAR(20) NOT NULL DEFAULT 'draft',

    confirmed_at TIMESTAMPTZ,

    confirmed_by UUID,

    confirmed_by_name VARCHAR(100),

    remark TEXT,

    campus_id UUID,

    dept_id UUID,

    dept_name VARCHAR(100),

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

    delete_channel VARCHAR(20),

    confirm_channel VARCHAR(20)

);

CREATE UNIQUE INDEX IF NOT EXISTS uk_repair_high_apply_no ON repair_high_apply(apply_no) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_repair_high_apply_device ON repair_high_apply(device_id) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_repair_high_apply_wo ON repair_high_apply(workorder_id) WHERE is_deleted = 0;

COMMENT ON TABLE repair_high_apply IS '高额维修申请（REP-HIGH-01）';

COMMENT ON COLUMN repair_high_apply.apply_no IS '申请单号';

COMMENT ON COLUMN repair_high_apply.economy_assess IS '经济性评估结论 repair|replace|other';

COMMENT ON COLUMN repair_high_apply.purchase_method IS '拟采购方式';

COMMENT ON COLUMN repair_high_apply.sole_source_reason IS '单一来源说明';

COMMENT ON COLUMN repair_high_apply.status IS '状态 draft|confirmed|cancelled';

COMMENT ON COLUMN repair_high_apply.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN repair_high_apply.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN repair_high_apply.delete_channel IS '删除途径 web/app/mp';

COMMENT ON COLUMN repair_high_apply.confirm_channel IS '确认途径 web/app/mp';



ALTER TABLE device_part_replacement ADD COLUMN IF NOT EXISTS part_channel VARCHAR(40);

ALTER TABLE device_part_replacement ADD COLUMN IF NOT EXISTS cost_bearer VARCHAR(40);

ALTER TABLE device_part_replacement ADD COLUMN IF NOT EXISTS vendor_company_name VARCHAR(200);

COMMENT ON COLUMN device_part_replacement.part_channel IS '配件更换途径 repair|warranty|manual|other';

COMMENT ON COLUMN device_part_replacement.cost_bearer IS '费用承担方 hospital|dept|vendor|warranty|other';

COMMENT ON COLUMN device_part_replacement.vendor_company_name IS '维保/服务公司名称';

-- AST-LC-UX-03：配件更换挂维修工单（结构化，禁止只写备注）

ALTER TABLE device_part_replacement ADD COLUMN IF NOT EXISTS workorder_id UUID;

ALTER TABLE device_part_replacement ADD COLUMN IF NOT EXISTS wo_no VARCHAR(30);

COMMENT ON COLUMN device_part_replacement.workorder_id IS '关联维修工单（AST-LC-UX-03）';

COMMENT ON COLUMN device_part_replacement.wo_no IS '工单号快照（W.6 / AST-LC-UX-03）';


-- AST-SNJ-FIELD-01 / AST-PERSON-01：神农架对照台账字段 + 责任人区间
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS common_name VARCHAR(200);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS device_alt_code VARCHAR(50);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS device_alt_code2 VARCHAR(50);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS rfid_epc VARCHAR(100);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS registration_cert_name VARCHAR(200);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS registration_expiry DATE;
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS manufacturer_contact VARCHAR(100);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS manufacturer_phone VARCHAR(50);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS expected_scrap_date DATE;
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS planned_boot_hours DECIMAL(12,2);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS planned_use_hours DECIMAL(12,2);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS is_special_equipment BOOLEAN DEFAULT FALSE;
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS is_radiation_device BOOLEAN DEFAULT FALSE;
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS is_sterilization_device BOOLEAN DEFAULT FALSE;
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS is_research_device BOOLEAN DEFAULT FALSE;
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS receiver_user_id UUID;
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS receiver_name VARCHAR(100);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS ris_id VARCHAR(50);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS lis_id VARCHAR(50);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS voucher_no VARCHAR(50);
COMMENT ON COLUMN medical_device.common_name IS '常用名（AST-SNJ-FIELD-01 / CYM）';
COMMENT ON COLUMN medical_device.device_alt_code IS '设备代号1（SBDH）';
COMMENT ON COLUMN medical_device.device_alt_code2 IS '设备代号2（SBDH2）';
COMMENT ON COLUMN medical_device.rfid_epc IS 'RFID EPC（区别于电子标签条码）';
COMMENT ON COLUMN medical_device.registration_cert_name IS '医疗器械注册证名称';
COMMENT ON COLUMN medical_device.registration_expiry IS '注册证有效期';
COMMENT ON COLUMN medical_device.manufacturer_contact IS '生产厂家联系人';
COMMENT ON COLUMN medical_device.manufacturer_phone IS '生产厂家电话';
COMMENT ON COLUMN medical_device.expected_scrap_date IS '预计报废日期';
COMMENT ON COLUMN medical_device.planned_boot_hours IS '计划开机时长(小时)';
COMMENT ON COLUMN medical_device.planned_use_hours IS '计划使用时长(小时)';
COMMENT ON COLUMN medical_device.is_special_equipment IS '特种设备标志';
COMMENT ON COLUMN medical_device.is_radiation_device IS '放射设备标志';
COMMENT ON COLUMN medical_device.is_sterilization_device IS '灭菌设备标志';
COMMENT ON COLUMN medical_device.is_research_device IS '科研设备标志';
COMMENT ON COLUMN medical_device.receiver_user_id IS '领用人';
COMMENT ON COLUMN medical_device.receiver_name IS '领用人姓名快照';
COMMENT ON COLUMN medical_device.ris_id IS 'RIS对照号';
COMMENT ON COLUMN medical_device.lis_id IS 'LIS对照号';
COMMENT ON COLUMN medical_device.voucher_no IS '凭证号';

CREATE TABLE IF NOT EXISTS device_person_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    person_role VARCHAR(40) NOT NULL,
    user_id UUID,
    user_name VARCHAR(100),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
    source_mode VARCHAR(40),
    source_biz_type VARCHAR(40),
    source_biz_id UUID,
    source_biz_no VARCHAR(50),
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    remark TEXT,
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
    confirm_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE INDEX IF NOT EXISTS idx_device_person_period_device ON device_person_period(device_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_device_person_period_role ON device_person_period(device_id, person_role) WHERE is_deleted = 0;
COMMENT ON TABLE device_person_period IS '设备责任人/保管人/领用人区间（AST-PERSON-01）';
COMMENT ON COLUMN device_person_period.person_role IS '角色 clinical_owner|asset_manager|receiver';
COMMENT ON COLUMN device_person_period.user_id IS '人员用户';
COMMENT ON COLUMN device_person_period.user_name IS '人员姓名快照';
COMMENT ON COLUMN device_person_period.effective_from IS '生效起';
COMMENT ON COLUMN device_person_period.effective_to IS '生效止（空=当前开放段）';
COMMENT ON COLUMN device_person_period.confirm_status IS '确认状态 draft|confirmed';
COMMENT ON COLUMN device_person_period.source_mode IS '生成方式';
COMMENT ON COLUMN device_person_period.create_channel IS '制单途径 web/app/mp';
COMMENT ON COLUMN device_person_period.update_channel IS '修改途径 web/app/mp';
COMMENT ON COLUMN device_person_period.confirm_channel IS '确认途径 web/app/mp';
COMMENT ON COLUMN device_person_period.delete_channel IS '删除途径 web/app/mp';



-- DEV-BATCH-02：院方 Word 模板 + 高额维修挂采购计划
CREATE TABLE IF NOT EXISTS biz_word_template (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    biz_type VARCHAR(40) NOT NULL,
    title VARCHAR(200) NOT NULL,
    file_url TEXT NOT NULL,
    file_name VARCHAR(200),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    remark TEXT,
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
CREATE INDEX IF NOT EXISTS idx_biz_word_template_type ON biz_word_template(biz_type) WHERE is_deleted = 0 AND is_active = TRUE;
COMMENT ON TABLE biz_word_template IS '院方 Word 套打模板（PLT-APPLY-01 / DEV-BATCH-02）';
COMMENT ON COLUMN biz_word_template.biz_type IS '业务类型 purchase_plan|repair_high_apply';
COMMENT ON COLUMN biz_word_template.file_url IS '模板文件 URL（docx）';
COMMENT ON COLUMN biz_word_template.is_active IS '是否启用（同类型可多条，导出取最新启用）';

ALTER TABLE repair_high_apply ADD COLUMN IF NOT EXISTS purchase_plan_id UUID;
ALTER TABLE repair_high_apply ADD COLUMN IF NOT EXISTS plan_code VARCHAR(50);
ALTER TABLE repair_high_apply ADD COLUMN IF NOT EXISTS chain_id UUID;
ALTER TABLE repair_high_apply ADD COLUMN IF NOT EXISTS chain_no VARCHAR(50);
COMMENT ON COLUMN repair_high_apply.purchase_plan_id IS '关联采购计划/申请（REP-HIGH-02）';
COMMENT ON COLUMN repair_high_apply.plan_code IS '采购计划单号冗余';
COMMENT ON COLUMN repair_high_apply.chain_id IS '采购业务链快照';
COMMENT ON COLUMN repair_high_apply.chain_no IS '业务链号冗余';


-- ---------- purchase_plan 申请单确认固化 PLT-APPLY-UI-02 / PLT-APPLY-01 ----------

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS apply_confirm_status VARCHAR(20) NOT NULL DEFAULT 'draft';

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMPTZ;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS confirmed_by UUID;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS confirmed_by_name VARCHAR(100);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS confirm_channel VARCHAR(20);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

COMMENT ON COLUMN purchase_plan.apply_confirm_status IS '申请单确认状态 draft|confirmed（PLT-APPLY-01/03；界面称确认状态）';

COMMENT ON COLUMN purchase_plan.confirmed_at IS '确认时间';

COMMENT ON COLUMN purchase_plan.confirmed_by IS '确认人';

COMMENT ON COLUMN purchase_plan.confirmed_by_name IS '确认人姓名快照';

COMMENT ON COLUMN purchase_plan.confirm_channel IS '确认途径 web/app/mp';

COMMENT ON COLUMN purchase_plan.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN purchase_plan.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN purchase_plan.delete_channel IS '删除途径 web/app/mp';

UPDATE purchase_plan SET apply_confirm_status = 'draft' WHERE apply_confirm_status IS NULL OR TRIM(apply_confirm_status) = '';



-- ---------- purchase_plan 作废 + 明细挂台账 PLT-APPLY-UI-07/08 ----------

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS void_status VARCHAR(20) NOT NULL DEFAULT 'normal';

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS voided_at TIMESTAMPTZ;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS voided_by UUID;

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS voided_by_name VARCHAR(100);

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS void_channel VARCHAR(20);

COMMENT ON COLUMN purchase_plan.void_status IS '作废状态 normal|voided（PLT-APPLY-UI-07）';

COMMENT ON COLUMN purchase_plan.voided_at IS '作废时间';

COMMENT ON COLUMN purchase_plan.voided_by IS '作废人';

COMMENT ON COLUMN purchase_plan.voided_by_name IS '作废人姓名快照';

COMMENT ON COLUMN purchase_plan.void_channel IS '作废途径 web/app/mp';

UPDATE purchase_plan SET void_status = 'normal' WHERE void_status IS NULL OR TRIM(void_status) = '';



-- PUR-PLAN-W5-01：申请人姓名快照（有 applicant_id 必有 applicant_name）

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS applicant_name VARCHAR(100);

COMMENT ON COLUMN purchase_plan.applicant_name IS '申请人姓名快照（W.5 / PUR-PLAN-W5-01）';



-- PLT-PUR-CLEAN-01：废止明细直挂 device_id（改走 purchase_doc_item_device）

ALTER TABLE purchase_plan_item DROP COLUMN IF EXISTS device_id;

ALTER TABLE purchase_plan_item DROP COLUMN IF EXISTS device_code;



-- ---------- 采购单据明细↔台账关联 PLT-PUR-DEV-LINK-01 ----------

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

COMMENT ON TABLE purchase_doc_item_device IS '采购单据明细与台账关联（一行一台账；PLT-PUR-DEV-LINK-01）';

COMMENT ON COLUMN purchase_doc_item_device.item_entity_type IS '明细表名，如 purchase_plan_item';

COMMENT ON COLUMN purchase_doc_item_device.item_id IS '明细行ID';

COMMENT ON COLUMN purchase_doc_item_device.doc_entity_type IS '单据表名，如 purchase_plan';

COMMENT ON COLUMN purchase_doc_item_device.doc_id IS '单据头ID';

COMMENT ON COLUMN purchase_doc_item_device.device_id IS '台账设备ID';



-- ---------- PUR-DOC-GAP-01 D1：申请/明细补字段 ----------

ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS expected_arrival_date DATE;

COMMENT ON COLUMN purchase_plan.expected_arrival_date IS '期望到货日期';

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS expected_arrival_date DATE;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS config_license_no VARCHAR(64);

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS is_centralized BOOLEAN DEFAULT false;

ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS dept_argument_conclusion VARCHAR(30);

COMMENT ON COLUMN purchase_plan_item.expected_arrival_date IS '期望到货日期';

COMMENT ON COLUMN purchase_plan_item.config_license_no IS '配置许可证号（大型设备必填）';

COMMENT ON COLUMN purchase_plan_item.is_centralized IS '是否集采目录内';

COMMENT ON COLUMN purchase_plan_item.dept_argument_conclusion IS '科内论证结论 done/pending/na';



-- ---------- PUR-DOC-GAP-01 D3/D4：工程师审核清单 + 论证 TCO ----------

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS chk_param_ok SMALLINT;

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS chk_site_ok SMALLINT;

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS chk_qualification_ok SMALLINT;

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS utilization_check_note TEXT;

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS tco_precheck_note TEXT;

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS demo_level VARCHAR(20);

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS expected_annual_volume INTEGER;

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS equip_original_value DECIMAL(15,2);

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS annual_maint_cost DECIMAL(15,2);

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS annual_consumable_cost DECIMAL(15,2);

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS annual_energy_cost DECIMAL(15,2);

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS annual_labor_cost DECIMAL(15,2);

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS annual_operating_cost DECIMAL(15,2);

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS unit_service_cost DECIMAL(15,4);

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS payback_years DECIMAL(8,2);

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS complementarity_note TEXT;

ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS procurement_suggestion VARCHAR(100);

COMMENT ON COLUMN purchase_front_stage.chk_param_ok IS '工程师审核：参数符合 1/0/空';

COMMENT ON COLUMN purchase_front_stage.chk_site_ok IS '工程师审核：场地符合 1/0/空';

COMMENT ON COLUMN purchase_front_stage.chk_qualification_ok IS '工程师审核：资质符合 1/0/空';

COMMENT ON COLUMN purchase_front_stage.utilization_check_note IS '利用率初审说明';

COMMENT ON COLUMN purchase_front_stage.tco_precheck_note IS 'TCO 初审说明';

COMMENT ON COLUMN purchase_front_stage.demo_level IS '论证等级 routine/class_b/class_a';

COMMENT ON COLUMN purchase_front_stage.expected_annual_volume IS '预计年服务量';

COMMENT ON COLUMN purchase_front_stage.equip_original_value IS '设备原值（论证）';

COMMENT ON COLUMN purchase_front_stage.annual_maint_cost IS '年维保成本';

COMMENT ON COLUMN purchase_front_stage.annual_consumable_cost IS '年耗材成本';

COMMENT ON COLUMN purchase_front_stage.annual_energy_cost IS '年能耗成本';

COMMENT ON COLUMN purchase_front_stage.annual_labor_cost IS '年人工成本';

COMMENT ON COLUMN purchase_front_stage.annual_operating_cost IS '年运行成本（四项之和）';

COMMENT ON COLUMN purchase_front_stage.unit_service_cost IS '单位服务成本';

COMMENT ON COLUMN purchase_front_stage.payback_years IS '回收周期（年）';

COMMENT ON COLUMN purchase_front_stage.complementarity_note IS '与现有设备互补性说明';

COMMENT ON COLUMN purchase_front_stage.procurement_suggestion IS '采购方式建议';



-- ---------- PUR-DOC-GAP-01 D5：招标结构化字段（控制价预警复用 control_price） ----------

ALTER TABLE purchase_project ADD COLUMN IF NOT EXISTS announcement_media VARCHAR(200);

ALTER TABLE purchase_project ADD COLUMN IF NOT EXISTS bid_deadline TIMESTAMPTZ;

ALTER TABLE purchase_project ADD COLUMN IF NOT EXISTS open_time TIMESTAMPTZ;

ALTER TABLE purchase_project ADD COLUMN IF NOT EXISTS abnormal_low_price_flag BOOLEAN DEFAULT false;

ALTER TABLE purchase_project ADD COLUMN IF NOT EXISTS abnormal_low_price_note TEXT;

COMMENT ON COLUMN purchase_project.announcement_media IS '招标公告媒介';

COMMENT ON COLUMN purchase_project.bid_deadline IS '投标截止时间';

COMMENT ON COLUMN purchase_project.open_time IS '开标时间';

COMMENT ON COLUMN purchase_project.abnormal_low_price_flag IS '异常低价标记';

COMMENT ON COLUMN purchase_project.abnormal_low_price_note IS '异常低价说明';



-- ---------- PUR-PRELEDGER-01：验收预台账独立表 ----------

CREATE TABLE IF NOT EXISTS purchase_pre_device (

    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),

    pre_no VARCHAR(40) NOT NULL,

    acceptance_id UUID,

    acceptance_device_id UUID,

    contract_id UUID,

    plan_id UUID,

    chain_no VARCHAR(40),

    device_name VARCHAR(200) NOT NULL,

    specification VARCHAR(200),

    brand VARCHAR(100),

    model VARCHAR(100),

    quantity INTEGER NOT NULL DEFAULT 1,

    unit_price DECIMAL(15,2),

    serial_number VARCHAR(100),

    udi_code VARCHAR(100),

    registration_no VARCHAR(100),

    supplier_id UUID,

    supplier_name VARCHAR(200),

    status VARCHAR(20) NOT NULL DEFAULT 'draft',

    device_id UUID,

    remark TEXT,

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

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS pre_no VARCHAR(40);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS acceptance_id UUID;

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS acceptance_device_id UUID;

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS contract_id UUID;

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS plan_id UUID;

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS chain_no VARCHAR(40);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS device_name VARCHAR(200);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS specification VARCHAR(200);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS brand VARCHAR(100);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS model VARCHAR(100);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS quantity INTEGER;

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS unit_price DECIMAL(15,2);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS serial_number VARCHAR(100);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS udi_code VARCHAR(100);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS registration_no VARCHAR(100);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS supplier_id UUID;

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS supplier_name VARCHAR(200);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS status VARCHAR(20);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS device_id UUID;

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS converted_at TIMESTAMPTZ;
COMMENT ON COLUMN purchase_pre_device.converted_at IS '预台账转正时间（PUR-PRELEDGER-01 / TRACE-LINK）';

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS remark TEXT;

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_pre_device_no ON purchase_pre_device(pre_no) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_purchase_pre_device_acc ON purchase_pre_device(acceptance_id) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_purchase_pre_device_acc_item ON purchase_pre_device(acceptance_device_id) WHERE is_deleted = 0;

CREATE INDEX IF NOT EXISTS idx_purchase_pre_device_status ON purchase_pre_device(status) WHERE is_deleted = 0;

COMMENT ON TABLE purchase_pre_device IS '采购验收预台账（PUR-PRELEDGER-01）';

COMMENT ON COLUMN purchase_pre_device.pre_no IS '预台账单号';

COMMENT ON COLUMN purchase_pre_device.acceptance_id IS '安装验收单';

COMMENT ON COLUMN purchase_pre_device.acceptance_device_id IS '验收设备明细行';

COMMENT ON COLUMN purchase_pre_device.contract_id IS '关联合同';

COMMENT ON COLUMN purchase_pre_device.plan_id IS '关联采购计划';

COMMENT ON COLUMN purchase_pre_device.chain_no IS '采购业务链编号冗余';

COMMENT ON COLUMN purchase_pre_device.device_name IS '设备名称';

COMMENT ON COLUMN purchase_pre_device.specification IS '规格型号';

COMMENT ON COLUMN purchase_pre_device.brand IS '品牌';

COMMENT ON COLUMN purchase_pre_device.model IS '型号';

COMMENT ON COLUMN purchase_pre_device.quantity IS '数量（拆行后默认1）';

COMMENT ON COLUMN purchase_pre_device.unit_price IS '单价';

COMMENT ON COLUMN purchase_pre_device.serial_number IS '出厂序列号';

COMMENT ON COLUMN purchase_pre_device.udi_code IS 'UDI编码';

COMMENT ON COLUMN purchase_pre_device.registration_no IS '注册证号';

COMMENT ON COLUMN purchase_pre_device.supplier_id IS '供应商';

COMMENT ON COLUMN purchase_pre_device.supplier_name IS '供应商名称快照';

COMMENT ON COLUMN purchase_pre_device.status IS 'draft/pending_review/approved/converted/cancelled';

COMMENT ON COLUMN purchase_pre_device.device_id IS '转正后正式台账ID';

COMMENT ON COLUMN purchase_pre_device.remark IS '备注';

COMMENT ON COLUMN purchase_pre_device.create_channel IS '制单途径 web/app/mp';

COMMENT ON COLUMN purchase_pre_device.update_channel IS '修改途径 web/app/mp';

COMMENT ON COLUMN purchase_pre_device.delete_channel IS '删除途径 web/app/mp';




-- ---------- PUR-DOC-GAP-01 D4：论证专家意见子表 ----------
CREATE TABLE IF NOT EXISTS purchase_front_expert (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    front_stage_id UUID NOT NULL,
    expert_name VARCHAR(100) NOT NULL,
    organization VARCHAR(200),
    title VARCHAR(100),
    recommend VARCHAR(20),
    opinion TEXT,
    sort_order INTEGER DEFAULT 0,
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
ALTER TABLE purchase_front_expert ADD COLUMN IF NOT EXISTS front_stage_id UUID;
ALTER TABLE purchase_front_expert ADD COLUMN IF NOT EXISTS expert_name VARCHAR(100);
ALTER TABLE purchase_front_expert ADD COLUMN IF NOT EXISTS organization VARCHAR(200);
ALTER TABLE purchase_front_expert ADD COLUMN IF NOT EXISTS title VARCHAR(100);
ALTER TABLE purchase_front_expert ADD COLUMN IF NOT EXISTS recommend VARCHAR(20);
ALTER TABLE purchase_front_expert ADD COLUMN IF NOT EXISTS opinion TEXT;
ALTER TABLE purchase_front_expert ADD COLUMN IF NOT EXISTS sort_order INTEGER;
ALTER TABLE purchase_front_expert ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE purchase_front_expert ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE purchase_front_expert ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);
CREATE INDEX IF NOT EXISTS idx_purchase_front_expert_stage ON purchase_front_expert(front_stage_id) WHERE is_deleted = 0;
COMMENT ON TABLE purchase_front_expert IS '招标前论证专家意见（PUR-DOC-GAP D4）';
COMMENT ON COLUMN purchase_front_expert.recommend IS 'agree/disagree/conditional';

-- ---------- PUR-DOC-GAP-01 D8：集采目录主数据 ----------
CREATE TABLE IF NOT EXISTS purchase_central_catalog (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    catalog_code VARCHAR(64) NOT NULL,
    catalog_name VARCHAR(200) NOT NULL,
    match_keyword VARCHAR(200),
    category_id UUID,
    category_name VARCHAR(200),
    is_active BOOLEAN NOT NULL DEFAULT true,
    remark TEXT,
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
ALTER TABLE purchase_central_catalog ADD COLUMN IF NOT EXISTS catalog_code VARCHAR(64);
ALTER TABLE purchase_central_catalog ADD COLUMN IF NOT EXISTS catalog_name VARCHAR(200);
ALTER TABLE purchase_central_catalog ADD COLUMN IF NOT EXISTS match_keyword VARCHAR(200);
ALTER TABLE purchase_central_catalog ADD COLUMN IF NOT EXISTS category_id UUID;
ALTER TABLE purchase_central_catalog ADD COLUMN IF NOT EXISTS category_name VARCHAR(200);
ALTER TABLE purchase_central_catalog ADD COLUMN IF NOT EXISTS is_active BOOLEAN;
ALTER TABLE purchase_central_catalog ADD COLUMN IF NOT EXISTS remark TEXT;
ALTER TABLE purchase_central_catalog ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE purchase_central_catalog ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE purchase_central_catalog ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);
CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_central_catalog_code ON purchase_central_catalog(catalog_code) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_central_catalog_name ON purchase_central_catalog(catalog_name) WHERE is_deleted = 0;
COMMENT ON TABLE purchase_central_catalog IS '集采目录主数据（PUR-DOC-GAP D8；院方导入）';
COMMENT ON COLUMN purchase_central_catalog.match_keyword IS '匹配关键词（设备名包含则提示集采）';


-- ---------- PUR-DOC-GAP-01 D6：合同变更版本 / 核心部件质保 / 响应时效 ----------
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS parent_contract_id UUID;
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS amend_no INTEGER DEFAULT 1;
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS core_parts_warranty_months INTEGER;
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS core_parts_warranty_note TEXT;
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS response_hours INTEGER;
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS response_sla_note TEXT;
COMMENT ON COLUMN purchase_contract.parent_contract_id IS '变更版本：指向上一版合同（业务版次链，非乐观锁）';
COMMENT ON COLUMN purchase_contract.amend_no IS '业务变更版次（根=1）';
COMMENT ON COLUMN purchase_contract.core_parts_warranty_months IS '核心部件质保期（月）';
COMMENT ON COLUMN purchase_contract.core_parts_warranty_note IS '核心部件质保说明';
COMMENT ON COLUMN purchase_contract.response_hours IS '响应时效（小时）';
COMMENT ON COLUMN purchase_contract.response_sla_note IS '响应时效说明';
CREATE INDEX IF NOT EXISTS idx_purchase_contract_parent ON purchase_contract(parent_contract_id) WHERE parent_contract_id IS NOT NULL;

-- ---------- PUR-DOC-GAP-01 D7：验收试运行 / 整改 ----------
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS trial_run_days INTEGER;
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS rectify_count INTEGER DEFAULT 0;
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS rectify_deadline DATE;
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS rectify_note TEXT;
COMMENT ON COLUMN purchase_acceptance.trial_run_days IS '试运行时长（天）';
COMMENT ON COLUMN purchase_acceptance.rectify_count IS '整改次数';
COMMENT ON COLUMN purchase_acceptance.rectify_deadline IS '整改期限';
COMMENT ON COLUMN purchase_acceptance.rectify_note IS '整改说明';

-- ---------- PUR-PARAM-01：设备参数单 ----------
CREATE TABLE IF NOT EXISTS purchase_device_param (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    param_no VARCHAR(40) NOT NULL,
    plan_id UUID NOT NULL,
    plan_code VARCHAR(50),
    plan_item_id UUID,
    device_name VARCHAR(200) NOT NULL,
    specification VARCHAR(200),
    dept_id UUID,
    dept_name VARCHAR(200),
    status VARCHAR(20) NOT NULL DEFAULT 'draft',
    submitted_at TIMESTAMPTZ,
    submitted_by UUID,
    submitted_by_name VARCHAR(100),
    remark TEXT,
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
    delete_channel VARCHAR(20),
    submit_channel VARCHAR(20)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_device_param_no ON purchase_device_param(param_no) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_device_param_plan ON purchase_device_param(plan_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_device_param_status ON purchase_device_param(status) WHERE is_deleted = 0;
COMMENT ON TABLE purchase_device_param IS '采购设备参数单（PUR-PARAM-01）';
COMMENT ON COLUMN purchase_device_param.param_no IS '参数单单号 CS-yyyyMMdd####';
COMMENT ON COLUMN purchase_device_param.plan_id IS '关联已确认采购申请';
COMMENT ON COLUMN purchase_device_param.plan_code IS '采购申请单号冗余';
COMMENT ON COLUMN purchase_device_param.plan_item_id IS '可选：申请明细行';
COMMENT ON COLUMN purchase_device_param.device_name IS '设备名称';
COMMENT ON COLUMN purchase_device_param.status IS 'draft|submitted';
COMMENT ON COLUMN purchase_device_param.submit_channel IS '提交途径 web/app/mp';

CREATE TABLE IF NOT EXISTS purchase_device_param_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    param_id UUID NOT NULL,
    param_no VARCHAR(40),
    sort_order INTEGER NOT NULL DEFAULT 0,
    param_name VARCHAR(200) NOT NULL,
    requirement TEXT,
    is_core BOOLEAN NOT NULL DEFAULT FALSE,
    remark TEXT,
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
CREATE INDEX IF NOT EXISTS idx_purchase_device_param_item_param ON purchase_device_param_item(param_id) WHERE is_deleted = 0;
COMMENT ON TABLE purchase_device_param_item IS '设备参数明细（PUR-PARAM-01）';
COMMENT ON COLUMN purchase_device_param_item.param_no IS '参数单单号冗余';
COMMENT ON COLUMN purchase_device_param_item.param_name IS '参数名称';
COMMENT ON COLUMN purchase_device_param_item.requirement IS '要求/指标';
COMMENT ON COLUMN purchase_device_param_item.is_core IS '是否核心参数';


COMMENT ON COLUMN biz_word_template.biz_type IS '业务类型 purchase_plan|repair_high_apply|purchase_param';

-- ---------- PUR-BARGAIN-TPL-01：议价供应商补录 ----------
CREATE TABLE IF NOT EXISTS purchase_plan_item_bargain_supplier (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    plan_item_id UUID NOT NULL,
    plan_id UUID,
    plan_code VARCHAR(50),
    order_no VARCHAR(50),
    sort_order INTEGER NOT NULL DEFAULT 0,
    supplier_id UUID,
    supplier_name VARCHAR(200) NOT NULL,
    contact_name VARCHAR(100),
    contact_phone VARCHAR(50),
    quoted_price DECIMAL(15,2),
    brand_model VARCHAR(200),
    remark TEXT,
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
CREATE INDEX IF NOT EXISTS idx_plan_item_bargain_supplier_item ON purchase_plan_item_bargain_supplier(plan_item_id) WHERE is_deleted = 0;
COMMENT ON TABLE purchase_plan_item_bargain_supplier IS '议价供应商补录（PUR-BARGAIN-TPL-01；院方录入）';
COMMENT ON COLUMN purchase_plan_item_bargain_supplier.plan_code IS '采购申请/计划单号冗余';
COMMENT ON COLUMN purchase_plan_item_bargain_supplier.order_no IS '明细订单号冗余';
COMMENT ON COLUMN purchase_plan_item_bargain_supplier.supplier_id IS '供应商主数据（PUR-BARGAIN-SUP-01）';
COMMENT ON COLUMN purchase_plan_item_bargain_supplier.supplier_name IS '供应商名称快照';
COMMENT ON COLUMN purchase_plan_item_bargain_supplier.quoted_price IS '报价';
COMMENT ON COLUMN purchase_plan_item_bargain_supplier.brand_model IS '品牌型号';
COMMENT ON COLUMN biz_word_template.biz_type IS '业务类型 purchase_plan|repair_high_apply|purchase_param|purchase_bargain';

-- ---------- PUR-CH-01：采购从表/单据途径列 ----------
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);
COMMENT ON COLUMN purchase_plan_item.create_channel IS '制单途径 web/app/mp（PUR-CH-01）';
COMMENT ON COLUMN purchase_plan_item.update_channel IS '修改途径 web/app/mp（PUR-CH-01）';
COMMENT ON COLUMN purchase_plan_item.delete_channel IS '删除途径 web/app/mp（PUR-CH-01）';

ALTER TABLE purchase_project ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE purchase_project ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE purchase_project ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);
COMMENT ON COLUMN purchase_project.create_channel IS '制单途径 web/app/mp（PUR-CH-01）';
COMMENT ON COLUMN purchase_project.update_channel IS '修改途径 web/app/mp（PUR-CH-01）';
COMMENT ON COLUMN purchase_project.delete_channel IS '删除途径 web/app/mp（PUR-CH-01）';

ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);
COMMENT ON COLUMN purchase_contract.create_channel IS '制单途径 web/app/mp（PUR-CH-01）';
COMMENT ON COLUMN purchase_contract.update_channel IS '修改途径 web/app/mp（PUR-CH-01）';
COMMENT ON COLUMN purchase_contract.delete_channel IS '删除途径 web/app/mp（PUR-CH-01）';

ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);
COMMENT ON COLUMN purchase_acceptance.create_channel IS '制单途径 web/app/mp（PUR-CH-01）';
COMMENT ON COLUMN purchase_acceptance.update_channel IS '修改途径 web/app/mp（PUR-CH-01）';
COMMENT ON COLUMN purchase_acceptance.delete_channel IS '删除途径 web/app/mp（PUR-CH-01）';

ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);
COMMENT ON COLUMN contract_payment.create_channel IS '制单途径 web/app/mp（PUR-CH-01）';
COMMENT ON COLUMN contract_payment.update_channel IS '修改途径 web/app/mp（PUR-CH-01）';
COMMENT ON COLUMN contract_payment.delete_channel IS '删除途径 web/app/mp（PUR-CH-01）';

-- PUR-PAY-CONFIRM-01：付款行确认固化
ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS confirm_status VARCHAR(20) NOT NULL DEFAULT 'draft';
ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMPTZ;
ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS confirmed_by UUID;
ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS confirmed_by_name VARCHAR(100);
ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS actual_payment_date DATE;
ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS paid_flag SMALLINT NOT NULL DEFAULT 0;
COMMENT ON COLUMN contract_payment.confirm_status IS '付款确认状态 draft|confirmed（PUR-PAY-CONFIRM-01）';
COMMENT ON COLUMN contract_payment.confirmed_at IS '付款确认时间';
COMMENT ON COLUMN contract_payment.confirmed_by IS '付款确认人';
COMMENT ON COLUMN contract_payment.confirmed_by_name IS '付款确认人姓名快照';
COMMENT ON COLUMN contract_payment.actual_payment_date IS '实际支付日';
COMMENT ON COLUMN contract_payment.paid_flag IS '是否已支付 0/1';

-- PUR-ACCEPT-PROC-01：部分引入合同明细、行结果、整单结果、进程可挂明细
ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS occupied_qty DECIMAL(15,2) NOT NULL DEFAULT 0;
COMMENT ON COLUMN purchase_contract_item.occupied_qty IS '已引入验收数量（PUR-ACCEPT-PROC-01）';

ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS acceptance_result VARCHAR(20) NOT NULL DEFAULT 'in_progress';
COMMENT ON COLUMN purchase_acceptance.acceptance_result IS '整单验收结果 in_progress|passed|failed|partial_passed（PUR-ACCEPT-PROC-01）';

ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS contract_item_id UUID;
ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS contract_id UUID;
ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS contract_code VARCHAR(50);
ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS acceptance_no VARCHAR(30);
ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS line_accept_result VARCHAR(20) NOT NULL DEFAULT 'pending';
ALTER TABLE purchase_acceptance_device ADD COLUMN IF NOT EXISTS line_accept_reason TEXT;
COMMENT ON COLUMN purchase_acceptance_device.contract_item_id IS '来源合同明细';
COMMENT ON COLUMN purchase_acceptance_device.contract_id IS '来源合同';
COMMENT ON COLUMN purchase_acceptance_device.contract_code IS '合同编号快照（W.6）';
COMMENT ON COLUMN purchase_acceptance_device.acceptance_no IS '验收单号快照（W.6）';
COMMENT ON COLUMN purchase_acceptance_device.line_accept_result IS '行验收结果 pending|passed|failed（PUR-ACCEPT-PROC-01）';
COMMENT ON COLUMN purchase_acceptance_device.line_accept_reason IS '行验收原因/整改';
CREATE INDEX IF NOT EXISTS idx_acc_device_contract_item
  ON purchase_acceptance_device(contract_item_id) WHERE is_deleted = 0;

ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS acceptance_device_id UUID;
COMMENT ON COLUMN biz_manual_audit_process.acceptance_device_id IS '验收设备明细；空=整单进程（PUR-ACCEPT-PROC-01）';
CREATE INDEX IF NOT EXISTS idx_manual_audit_acc_device
  ON biz_manual_audit_process(acceptance_device_id) WHERE is_deleted = 0 AND acceptance_device_id IS NOT NULL;

-- ---------- PUR-BUDGET-01：申请头预算情况（形态 A） ----------
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS in_annual_budget VARCHAR(20);
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS budget_year INTEGER;
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS budget_occupied_amount DECIMAL(15,2);
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS budget_subject VARCHAR(200);
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS budget_remark TEXT;
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS license_summary VARCHAR(500);
COMMENT ON COLUMN purchase_plan.in_annual_budget IS '是否已列入年度预算 yes/no/unknown（PUR-BUDGET-01）';
COMMENT ON COLUMN purchase_plan.budget_year IS '预算年度（PUR-BUDGET-01）';
COMMENT ON COLUMN purchase_plan.budget_occupied_amount IS '申报占用金额，默认同总预算（PUR-BUDGET-01）';
COMMENT ON COLUMN purchase_plan.budget_subject IS '预算科目/项目名称（文本，PUR-BUDGET-01）';
COMMENT ON COLUMN purchase_plan.budget_remark IS '预算情况备注（PUR-BUDGET-01）';
COMMENT ON COLUMN purchase_plan.license_summary IS '大型设备配置许可汇总提示（PUR-LICENSE-UI-01）';

-- ---------- PUR-LICENSE-UI-01：明细配置许可（大型设备行） ----------
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS license_type VARCHAR(20);
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS license_issuing_authority VARCHAR(200);
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS license_issue_date DATE;
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS license_valid_until DATE;
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS license_handle_status VARCHAR(20);
COMMENT ON COLUMN purchase_plan_item.license_type IS '配置许可类型 class_a/class_b/other（PUR-LICENSE-UI-01）';
COMMENT ON COLUMN purchase_plan_item.license_issuing_authority IS '配置许可发证机关（PUR-LICENSE-UI-01）';
COMMENT ON COLUMN purchase_plan_item.license_issue_date IS '配置许可发证日（PUR-LICENSE-UI-01）';
COMMENT ON COLUMN purchase_plan_item.license_valid_until IS '配置许可有效期至（PUR-LICENSE-UI-01）';
COMMENT ON COLUMN purchase_plan_item.license_handle_status IS '办理状态 pending/processing/certified/expired/na（PUR-LICENSE-UI-01）';

-- ---------- REP-F-02：维修换件出库回写（结构版本 20） ----------
ALTER TABLE repair_workorder_segment_part ADD COLUMN IF NOT EXISTS stock_out_txn_id UUID;
ALTER TABLE repair_workorder_segment_part ADD COLUMN IF NOT EXISTS stock_out_ref VARCHAR(50);
COMMENT ON COLUMN repair_workorder_segment_part.stock_out_txn_id IS '备件出库流水ID（REP-F-02 幂等）';
COMMENT ON COLUMN repair_workorder_segment_part.stock_out_ref IS '备件出库单号快照（LINK-SPARE-01）';
ALTER TABLE spare_part_transaction ADD COLUMN IF NOT EXISTS segment_part_id UUID;
COMMENT ON COLUMN spare_part_transaction.segment_part_id IS '关联进程段配件明细（REP-F-02）';

-- ---------- ANA-MAP-PERIOD-01 / BEN-SEED-01：对照区间+演示源（结构版本 21） ----------
ALTER TABLE benefit_mapping ADD COLUMN IF NOT EXISTS revenue_ratio DECIMAL(8,4) DEFAULT 100;
ALTER TABLE benefit_mapping ADD COLUMN IF NOT EXISTS effective_from DATE;
ALTER TABLE benefit_mapping ADD COLUMN IF NOT EXISTS effective_to DATE;
ALTER TABLE benefit_mapping ADD COLUMN IF NOT EXISTS change_reason VARCHAR(500);
ALTER TABLE benefit_mapping ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);
ALTER TABLE benefit_mapping ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);
ALTER TABLE benefit_mapping ADD COLUMN IF NOT EXISTS deleted_by_name VARCHAR(100);
COMMENT ON COLUMN benefit_mapping.revenue_ratio IS '收益比例百分比（ANA-MAP-PERIOD-01）';
COMMENT ON COLUMN benefit_mapping.effective_from IS '对照生效起（含）';
COMMENT ON COLUMN benefit_mapping.effective_to IS '对照生效止（不含）；空=当前有效';
COMMENT ON COLUMN benefit_mapping.change_reason IS '修正/变更原因';

CREATE TABLE IF NOT EXISTS demo_his_charge_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    item_code VARCHAR(50) NOT NULL,
    item_name VARCHAR(200) NOT NULL,
    unit_price DECIMAL(12,2) DEFAULT 0,
    modality VARCHAR(50),
    source_system VARCHAR(20) DEFAULT 'HIS',
    is_active BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ,
    deleted_by UUID
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_demo_his_charge_item_code ON demo_his_charge_item(item_code) WHERE COALESCE(is_deleted,0)=0;
COMMENT ON TABLE demo_his_charge_item IS '演示HIS/LIS/PACS收费项目（BEN-SEED-01）';

CREATE TABLE IF NOT EXISTS demo_his_charge_detail (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    item_code VARCHAR(50) NOT NULL,
    item_name VARCHAR(200),
    charge_date DATE NOT NULL,
    qty INTEGER DEFAULT 1,
    amount DECIMAL(14,2) DEFAULT 0,
    patient_no VARCHAR(50),
    dept_name VARCHAR(100),
    source_system VARCHAR(20) DEFAULT 'HIS',
    source_record_id VARCHAR(100),
    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ,
    deleted_by UUID
);
CREATE INDEX IF NOT EXISTS idx_demo_his_charge_detail_date ON demo_his_charge_detail(charge_date, item_code);
COMMENT ON TABLE demo_his_charge_detail IS '演示收费明细（BEN-SEED-01 / LINK-BEN-01）';

ALTER TABLE demo_his_charge_item ADD COLUMN IF NOT EXISTS is_deleted SMALLINT NOT NULL DEFAULT 0;
ALTER TABLE demo_his_charge_item ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;
ALTER TABLE demo_his_charge_item ADD COLUMN IF NOT EXISTS deleted_by UUID;
ALTER TABLE demo_his_charge_item ADD COLUMN IF NOT EXISTS created_by UUID;
ALTER TABLE demo_his_charge_item ADD COLUMN IF NOT EXISTS updated_by UUID;
ALTER TABLE demo_his_charge_detail ADD COLUMN IF NOT EXISTS is_deleted SMALLINT NOT NULL DEFAULT 0;
ALTER TABLE demo_his_charge_detail ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;
ALTER TABLE demo_his_charge_detail ADD COLUMN IF NOT EXISTS deleted_by UUID;
ALTER TABLE demo_his_charge_detail ADD COLUMN IF NOT EXISTS item_name VARCHAR(200);
ALTER TABLE demo_his_charge_detail ADD COLUMN IF NOT EXISTS amount DECIMAL(14,2) DEFAULT 0;
ALTER TABLE demo_his_charge_detail ADD COLUMN IF NOT EXISTS patient_no VARCHAR(50);
ALTER TABLE demo_his_charge_detail ADD COLUMN IF NOT EXISTS dept_name VARCHAR(100);
ALTER TABLE demo_his_charge_detail ADD COLUMN IF NOT EXISTS source_system VARCHAR(20) DEFAULT 'HIS';
ALTER TABLE demo_his_charge_detail ADD COLUMN IF NOT EXISTS source_record_id VARCHAR(100);

-- ---------- device_scrap_item 报废明细（WH-UI-35 一单多设备） ----------
CREATE TABLE IF NOT EXISTS device_scrap_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    scrap_id UUID NOT NULL REFERENCES device_scrap(id),
    scrap_no VARCHAR(30),
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    brand VARCHAR(100),
    specification VARCHAR(200),
    model VARCHAR(100),
    serial_number VARCHAR(100),
    original_value DECIMAL(15,2),
    net_value DECIMAL(15,2),
    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    deleted_by_name VARCHAR(100),
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ,
    deleted_by UUID,
    row_version INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS idx_device_scrap_item_scrap ON device_scrap_item(scrap_id);
CREATE INDEX IF NOT EXISTS idx_device_scrap_item_device ON device_scrap_item(device_id);
COMMENT ON TABLE device_scrap_item IS '设备报废明细（WH-UI-35；主单号+设备冗余 W.6）';
COMMENT ON COLUMN device_scrap_item.scrap_id IS '报废主单';
COMMENT ON COLUMN device_scrap_item.scrap_no IS '报废单号快照（W.6）';
COMMENT ON COLUMN device_scrap_item.device_id IS '台账设备';
COMMENT ON COLUMN device_scrap_item.device_code IS '设备编码快照';
COMMENT ON COLUMN device_scrap_item.device_name IS '设备名称快照';
COMMENT ON COLUMN device_scrap_item.original_value IS '账面原值快照（列表金额可汇总单价）';
COMMENT ON COLUMN device_scrap_item.net_value IS '账面净值快照';
ALTER TABLE device_scrap_item ADD COLUMN IF NOT EXISTS unit VARCHAR(50);
ALTER TABLE device_scrap_item ADD COLUMN IF NOT EXISTS quantity INTEGER DEFAULT 1;
ALTER TABLE device_scrap_item ADD COLUMN IF NOT EXISTS unit_price DECIMAL(15,2);
ALTER TABLE device_scrap_item ADD COLUMN IF NOT EXISTS manufacturer_name VARCHAR(200);
ALTER TABLE device_scrap_item ADD COLUMN IF NOT EXISTS supplier_name VARCHAR(200);
ALTER TABLE device_scrap_item ADD COLUMN IF NOT EXISTS enable_date DATE;
COMMENT ON COLUMN device_scrap_item.unit IS '单位';
COMMENT ON COLUMN device_scrap_item.quantity IS '数量';
COMMENT ON COLUMN device_scrap_item.unit_price IS '单价';
COMMENT ON COLUMN device_scrap_item.manufacturer_name IS '生产厂家';
COMMENT ON COLUMN device_scrap_item.supplier_name IS '供应商';
COMMENT ON COLUMN device_scrap_item.enable_date IS '启用日期';
COMMENT ON COLUMN device_scrap_item.created_by_name IS '制单人姓名快照（W.5）';
COMMENT ON COLUMN device_scrap_item.updated_by_name IS '修改人姓名快照（W.5）';
COMMENT ON COLUMN device_scrap_item.deleted_by_name IS '删除人姓名快照（W.5）';

-- 同单设备唯一（存活行）；建索引前软删重复
UPDATE device_scrap_item t SET is_deleted = 1, deleted_at = COALESCE(t.deleted_at, NOW()), updated_at = NOW()
WHERE COALESCE(t.is_deleted, 0) = 0 AND t.device_id IS NOT NULL
  AND t.ctid NOT IN (
    SELECT DISTINCT ON (scrap_id, device_id) ctid FROM device_scrap_item
    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL
    ORDER BY scrap_id, device_id, created_at ASC NULLS LAST, id ASC);

CREATE UNIQUE INDEX IF NOT EXISTS uk_scrap_item_device_alive
    ON device_scrap_item (scrap_id, device_id)
    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL;

COMMENT ON INDEX uk_scrap_item_device_alive IS '唯一：报废明细未删行(scrap_id,device_id)';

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

-- ---------- PUR-APPLY-SUSPEND-01：采购申请挂起（结构版本 24） ----------
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspend_status VARCHAR(20) NOT NULL DEFAULT 'none';
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspended_at TIMESTAMPTZ;
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspended_by UUID;
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspended_by_name VARCHAR(100);
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspend_reason VARCHAR(500);
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspend_channel VARCHAR(20);
COMMENT ON COLUMN purchase_plan.suspend_status IS '挂起状态 none|suspended（PUR-APPLY-SUSPEND-01；正交于 approval_status）';
COMMENT ON COLUMN purchase_plan.suspended_at IS '挂起时间';
COMMENT ON COLUMN purchase_plan.suspended_by IS '挂起人';
COMMENT ON COLUMN purchase_plan.suspended_by_name IS '挂起人姓名快照';
COMMENT ON COLUMN purchase_plan.suspend_reason IS '挂起原因';
COMMENT ON COLUMN purchase_plan.suspend_channel IS '挂起途径 web/app/mp';
UPDATE purchase_plan SET suspend_status = 'none' WHERE suspend_status IS NULL OR TRIM(suspend_status) = '';

-- ---------- PUR-APPLY-STATUS-FIELDS-01（结构版本 25） ----------
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS submit_status VARCHAR(20) NOT NULL DEFAULT 'draft';
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS purchase_phase VARCHAR(20) NOT NULL DEFAULT 'none';
COMMENT ON COLUMN purchase_plan.submit_status IS '提交态 draft|submitted|withdrawn（PUR-APPLY-STATUS-FIELDS-01）';
COMMENT ON COLUMN purchase_plan.purchase_phase IS '采购下游阶段 none|bargaining|packaged|bidding|awarded|contracted|accepting|closed|aborted';
-- backfill from approval_status
UPDATE purchase_plan SET submit_status = 'draft' WHERE COALESCE(submit_status,'') = '' OR submit_status = 'draft';
UPDATE purchase_plan SET submit_status = 'submitted'
 WHERE COALESCE(approval_status,'') IN ('pending','in_review','approved','rejected')
   AND COALESCE(submit_status,'draft') IN ('draft','');
UPDATE purchase_plan SET submit_status = 'withdrawn'
 WHERE COALESCE(approval_status,'') = 'withdrawn'
   AND COALESCE(submit_status,'draft') IN ('draft','');
UPDATE purchase_plan SET purchase_phase = 'none' WHERE purchase_phase IS NULL OR TRIM(purchase_phase) = '';

-- ---------- PUR-STATUS-ORTHO-01 批次1：独立组包头 / 标包头 / 办内自查 ----------
CREATE TABLE IF NOT EXISTS purchase_package (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    package_no VARCHAR(40) NOT NULL,
    title VARCHAR(200),
    package_lock_status VARCHAR(20) NOT NULL DEFAULT 'unlocked',
    self_check_status VARCHAR(20) NOT NULL DEFAULT 'draft',
    suspend_status VARCHAR(20) NOT NULL DEFAULT 'none',
    void_status VARCHAR(20) NOT NULL DEFAULT 'normal',
    chain_id UUID,
    chain_no VARCHAR(40),
    dept_id UUID,
    dept_name VARCHAR(200),
    remark TEXT,
    locked_at TIMESTAMPTZ,
    locked_by UUID,
    locked_by_name VARCHAR(100),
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
    delete_channel VARCHAR(20),
    void_channel VARCHAR(20),
    lock_channel VARCHAR(20)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_package_no ON purchase_package(package_no) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_package_lock ON purchase_package(package_lock_status) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_package_self_check ON purchase_package(self_check_status) WHERE is_deleted = 0;
COMMENT ON TABLE purchase_package IS '采购组包单头（PUR-STATUS-ORTHO-01）';
COMMENT ON COLUMN purchase_package.package_no IS '组包单号 PKG-yyyyMMdd####';
COMMENT ON COLUMN purchase_package.package_lock_status IS '落实 unlocked|locked';
COMMENT ON COLUMN purchase_package.self_check_status IS '办内自查 draft|submitted|passed|returned（组包可选）';
COMMENT ON COLUMN purchase_package.suspend_status IS '挂起 none|suspended';
COMMENT ON COLUMN purchase_package.void_status IS '作废 normal|voided';

CREATE TABLE IF NOT EXISTS purchase_package_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    package_id UUID NOT NULL,
    package_no VARCHAR(40),
    sort_order INTEGER NOT NULL DEFAULT 0,
    plan_id UUID,
    plan_code VARCHAR(50),
    plan_item_id UUID NOT NULL,
    order_no VARCHAR(50),
    device_name VARCHAR(200),
    specification VARCHAR(200),
    quantity DECIMAL(15,4),
    unit_price DECIMAL(15,2),
    dept_id UUID,
    dept_name VARCHAR(200),
    remark TEXT,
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
CREATE INDEX IF NOT EXISTS idx_purchase_package_item_pkg ON purchase_package_item(package_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_package_item_plan_item ON purchase_package_item(plan_item_id) WHERE is_deleted = 0;
COMMENT ON TABLE purchase_package_item IS '组包明细（挂已确认申请明细）';
COMMENT ON COLUMN purchase_package_item.package_no IS '组包单号冗余';
COMMENT ON COLUMN purchase_package_item.plan_code IS '申请单号冗余';
COMMENT ON COLUMN purchase_package_item.plan_item_id IS '采购申请明细';

CREATE TABLE IF NOT EXISTS purchase_bid (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    bid_no VARCHAR(40) NOT NULL,
    title VARCHAR(200),
    package_id UUID,
    package_no VARCHAR(40),
    purchase_method VARCHAR(40) NOT NULL DEFAULT 'public_bidding',
    bid_publish_status VARCHAR(20) NOT NULL DEFAULT 'unpublished',
    bid_exec_status VARCHAR(20) NOT NULL DEFAULT 'none',
    self_check_status VARCHAR(20) NOT NULL DEFAULT 'draft',
    suspend_status VARCHAR(20) NOT NULL DEFAULT 'none',
    void_status VARCHAR(20) NOT NULL DEFAULT 'normal',
    chain_id UUID,
    chain_no VARCHAR(40),
    attempt_id UUID,
    attempt_no INTEGER NOT NULL DEFAULT 1,
    dept_id UUID,
    dept_name VARCHAR(200),
    remark TEXT,
    published_at TIMESTAMPTZ,
    published_by UUID,
    published_by_name VARCHAR(100),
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
    delete_channel VARCHAR(20),
    void_channel VARCHAR(20),
    publish_channel VARCHAR(20)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_bid_no ON purchase_bid(bid_no) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_bid_package ON purchase_bid(package_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_bid_method ON purchase_bid(purchase_method) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_bid_self_check ON purchase_bid(self_check_status) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_bid_publish ON purchase_bid(bid_publish_status) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_bid_exec ON purchase_bid(bid_exec_status) WHERE is_deleted = 0;
COMMENT ON TABLE purchase_bid IS '采购标包头/采购方式单（PUR-STATUS-ORTHO-01；④a～④e）';
COMMENT ON COLUMN purchase_bid.bid_no IS '标包单号 BID-yyyyMMdd####';
COMMENT ON COLUMN purchase_bid.package_id IS '来源组包';
COMMENT ON COLUMN purchase_bid.package_no IS '组包单号冗余';
COMMENT ON COLUMN purchase_bid.purchase_method IS 'public_bidding|single_source|invite_bid|competitive_negotiation|inquiry';
COMMENT ON COLUMN purchase_bid.bid_publish_status IS '落实 unpublished|published';
COMMENT ON COLUMN purchase_bid.bid_exec_status IS '执行推进 none|clarifying|bidding|opened|evaluating|awarded；失败走 Attempt 分码';
COMMENT ON COLUMN purchase_bid.self_check_status IS '办内自查 draft|submitted|passed|returned（标包必做）';

-- 存量库补列（CREATE IF NOT EXISTS 不会改已有表）
ALTER TABLE purchase_bid ADD COLUMN IF NOT EXISTS bid_exec_status VARCHAR(20) NOT NULL DEFAULT 'none';
UPDATE purchase_bid SET bid_exec_status = 'none' WHERE bid_exec_status IS NULL OR TRIM(bid_exec_status) = '';

-- PUR-STATUS-ORTHO-01 批次2：议价落实轴（挂申请明细；升格头表前过渡）
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_lock_status VARCHAR(20) NOT NULL DEFAULT 'unlocked';
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_locked_at TIMESTAMPTZ;
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_locked_by UUID;
ALTER TABLE purchase_plan_item ADD COLUMN IF NOT EXISTS bargain_locked_by_name VARCHAR(100);
CREATE INDEX IF NOT EXISTS idx_plan_item_bargain_lock ON purchase_plan_item(bargain_lock_status)
  WHERE COALESCE(is_deleted, 0) = 0;
COMMENT ON COLUMN purchase_plan_item.bargain_lock_status IS '议价落实 unlocked|locked（PUR-ORTHO §5.5 bargain_lock）';
UPDATE purchase_plan_item SET bargain_lock_status = 'unlocked'
 WHERE bargain_lock_status IS NULL OR TRIM(bargain_lock_status) = '';

-- PUR-STATUS-ORTHO-01 批次3：合同挂标包 + 落实轴；停写头 acceptance_status（列保留只读兼容）
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS bid_id UUID;
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS bid_no VARCHAR(40);
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS package_id UUID;
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS package_no VARCHAR(40);
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS contract_effect_status VARCHAR(20) NOT NULL DEFAULT 'draft';
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS effect_at TIMESTAMPTZ;
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS effect_by UUID;
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS effect_by_name VARCHAR(100);
CREATE INDEX IF NOT EXISTS idx_purchase_contract_bid ON purchase_contract(bid_id) WHERE COALESCE(is_deleted, 0) = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_contract_effect ON purchase_contract(contract_effect_status) WHERE COALESCE(is_deleted, 0) = 0;
COMMENT ON COLUMN purchase_contract.bid_id IS '来源标包（ORTHO §5.12 B）';
COMMENT ON COLUMN purchase_contract.bid_no IS '标包单号冗余';
COMMENT ON COLUMN purchase_contract.package_id IS '来源组包冗余';
COMMENT ON COLUMN purchase_contract.package_no IS '组包单号冗余';
COMMENT ON COLUMN purchase_contract.contract_effect_status IS '落实 draft|sent|sealed|effective；验收勿写本表 acceptance_status';
COMMENT ON COLUMN purchase_contract.acceptance_status IS '【停写】历史兼容；验收态以 purchase_acceptance 为准';
UPDATE purchase_contract SET contract_effect_status = 'draft'
 WHERE contract_effect_status IS NULL OR TRIM(contract_effect_status) = '';

ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS plan_item_id UUID;
ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS package_item_id UUID;
COMMENT ON COLUMN purchase_contract_item.plan_item_id IS '可选回指申请明细（ORTHO §5.12）';
COMMENT ON COLUMN purchase_contract_item.package_item_id IS '可选回指组包明细';

-- PUR-STATUS-ORTHO-01 批次3 余量：验收落实轴 + 结构；预台账 convert/void（旧 status 暂双写兼容）
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS acceptance_close_status VARCHAR(20) NOT NULL DEFAULT 'open';
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS acceptance_structure VARCHAR(20) NOT NULL DEFAULT 'single_stage';
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS accept_kind VARCHAR(30);
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS closed_at TIMESTAMPTZ;
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS closed_by UUID;
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS closed_by_name VARCHAR(100);
COMMENT ON COLUMN purchase_acceptance.acceptance_close_status IS '落实 open|closed（ORTHO acceptance_close）';
COMMENT ON COLUMN purchase_acceptance.acceptance_structure IS 'single_stage|multi_stage（§3.5.2）';
COMMENT ON COLUMN purchase_acceptance.accept_kind IS 'arrival|trial|final|combined；多单形态时区分';
UPDATE purchase_acceptance SET acceptance_close_status = 'open'
 WHERE acceptance_close_status IS NULL OR TRIM(acceptance_close_status) = '';
UPDATE purchase_acceptance SET acceptance_structure = 'single_stage'
 WHERE acceptance_structure IS NULL OR TRIM(acceptance_structure) = '';
UPDATE purchase_acceptance SET acceptance_close_status = 'closed'
 WHERE COALESCE(approval_status, '') = 'approved'
   AND COALESCE(acceptance_result, 'in_progress') IN ('passed', 'failed', 'partial_passed')
   AND COALESCE(acceptance_close_status, 'open') = 'open';

ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS convert_status VARCHAR(20) NOT NULL DEFAULT 'none';
ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS void_status VARCHAR(20) NOT NULL DEFAULT 'normal';
COMMENT ON COLUMN purchase_pre_device.convert_status IS '转正落实 none|ready|converted（ORTHO；旧 status=converted 双写）';
COMMENT ON COLUMN purchase_pre_device.void_status IS '作废 normal|voided；旧 status=cancelled 双写';
UPDATE purchase_pre_device SET convert_status = 'converted' WHERE status = 'converted'
  AND COALESCE(convert_status, 'none') <> 'converted';
UPDATE purchase_pre_device SET convert_status = 'ready'
 WHERE status IN ('approved', 'pending_review') AND COALESCE(convert_status, 'none') = 'none';
UPDATE purchase_pre_device SET void_status = 'voided' WHERE status = 'cancelled'
  AND COALESCE(void_status, 'normal') <> 'voided';

-- ---------- MOB-CHANNEL-05 P1：组包/标包途径列 ALTER（CREATE IF NOT EXISTS 不改已有表；结构版本 32） ----------
ALTER TABLE purchase_package ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE purchase_package ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE purchase_package ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);
ALTER TABLE purchase_package ADD COLUMN IF NOT EXISTS void_channel VARCHAR(20);
ALTER TABLE purchase_package ADD COLUMN IF NOT EXISTS lock_channel VARCHAR(20);
COMMENT ON COLUMN purchase_package.void_channel IS '作废途径 web/app/mp';
COMMENT ON COLUMN purchase_package.lock_channel IS '落实锁定途径 web/app/mp';

ALTER TABLE purchase_package_item ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE purchase_package_item ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE purchase_package_item ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

ALTER TABLE purchase_bid ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE purchase_bid ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE purchase_bid ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);
ALTER TABLE purchase_bid ADD COLUMN IF NOT EXISTS void_channel VARCHAR(20);
ALTER TABLE purchase_bid ADD COLUMN IF NOT EXISTS publish_channel VARCHAR(20);
COMMENT ON COLUMN purchase_bid.void_channel IS '作废途径 web/app/mp';
COMMENT ON COLUMN purchase_bid.publish_channel IS '发布落实途径 web/app/mp';

ALTER TABLE purchase_plan_item_bargain_supplier ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE purchase_plan_item_bargain_supplier ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE purchase_plan_item_bargain_supplier ADD COLUMN IF NOT EXISTS delete_channel VARCHAR(20);

-- 有制单证据的历史行回填 web（未发生动作保持 NULL）
UPDATE purchase_package SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted, 0) = 0;
UPDATE purchase_package_item SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted, 0) = 0;
UPDATE purchase_bid SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted, 0) = 0;
UPDATE purchase_plan_item_bargain_supplier SET create_channel = 'web' WHERE create_channel IS NULL AND COALESCE(is_deleted, 0) = 0;
UPDATE purchase_package SET void_channel = 'web' WHERE void_status = 'voided' AND void_channel IS NULL;
UPDATE purchase_bid SET void_channel = 'web' WHERE void_status = 'voided' AND void_channel IS NULL;
UPDATE purchase_package SET lock_channel = 'web' WHERE package_lock_status = 'locked' AND lock_channel IS NULL;
UPDATE purchase_bid SET publish_channel = 'web' WHERE bid_publish_status = 'published' AND publish_channel IS NULL;

-- ---------- PUR-STATUS-ORTHO-01 下批：验收阶段轴 + 多单串联回指（结构版本 33） ----------
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS accept_stage VARCHAR(20) NOT NULL DEFAULT 'none';
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS origin_acceptance_id UUID;
COMMENT ON COLUMN purchase_acceptance.accept_stage IS '一单多阶段推进 none|arrival|trial|final（ORTHO §3.5.2）';
COMMENT ON COLUMN purchase_acceptance.origin_acceptance_id IS '多单/再验回指来源验收单';
UPDATE purchase_acceptance SET accept_stage = 'none'
 WHERE accept_stage IS NULL OR TRIM(accept_stage) = '';
UPDATE purchase_acceptance SET accept_stage = 'final'
 WHERE COALESCE(acceptance_close_status, 'open') = 'closed'
   AND COALESCE(accept_stage, 'none') = 'none';

-- ---------- PUR-BACKFILL-01 路径 A：Doc 事件三时三主体（结构版本 34） ----------
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS entry_mode VARCHAR(20) NOT NULL DEFAULT 'realtime';
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed';
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS occurred_at TIMESTAMPTZ;
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS occurred_by UUID;
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS occurred_by_name VARCHAR(100);
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS recorded_at TIMESTAMPTZ;
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS recorded_by UUID;
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS recorded_by_name VARCHAR(100);
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS confirmed_at TIMESTAMPTZ;
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS confirmed_by UUID;
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS confirmed_by_name VARCHAR(100);
COMMENT ON COLUMN sys_doc_change_log.entry_mode IS 'realtime|backfill（PUR-BACKFILL-01）';
COMMENT ON COLUMN sys_doc_change_log.confirm_status IS '补录 draft|confirmed；实时默认 confirmed';
UPDATE sys_doc_change_log SET entry_mode = 'realtime'
 WHERE entry_mode IS NULL OR TRIM(entry_mode) = '';
UPDATE sys_doc_change_log SET confirm_status = 'confirmed'
 WHERE confirm_status IS NULL OR TRIM(confirm_status) = '';
UPDATE sys_doc_change_log SET occurred_at = COALESCE(occurred_at, created_at),
                            recorded_at = COALESCE(recorded_at, created_at),
                            confirmed_at = COALESCE(confirmed_at, created_at)
 WHERE COALESCE(entry_mode, 'realtime') = 'realtime'
   AND (occurred_at IS NULL OR recorded_at IS NULL OR confirmed_at IS NULL);
UPDATE sys_doc_change_log SET occurred_by = COALESCE(occurred_by, operator_id),
                            occurred_by_name = COALESCE(occurred_by_name, operator_name),
                            recorded_by = COALESCE(recorded_by, operator_id),
                            recorded_by_name = COALESCE(recorded_by_name, operator_name),
                            confirmed_by = COALESCE(confirmed_by, operator_id),
                            confirmed_by_name = COALESCE(confirmed_by_name, operator_name)
 WHERE COALESCE(entry_mode, 'realtime') = 'realtime'
   AND operator_id IS NOT NULL;

-- PUR-TRACE-SLOT-01：老租户缺表时补建（与 V1 对齐；SchemaTableEnsuring 跳过时仍可落表）
CREATE TABLE IF NOT EXISTS purchase_unit_slot (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    slot_no VARCHAR(60) NOT NULL,
    chain_id UUID NOT NULL,
    chain_no VARCHAR(40) NOT NULL,
    plan_id UUID,
    plan_code VARCHAR(40),
    plan_item_id UUID,
    unit_seq INT NOT NULL,
    intended_name VARCHAR(200),
    status VARCHAR(20) NOT NULL DEFAULT 'unbound',
    pre_device_id UUID,
    pre_no VARCHAR(40),
    device_id UUID,
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    serial_number VARCHAR(100),
    origin_slot_id UUID,
    superseded_by_slot_id UUID,
    remark TEXT,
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
CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_unit_slot_no ON purchase_unit_slot(slot_no) WHERE is_deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_unit_slot_chain_seq ON purchase_unit_slot(chain_id, unit_seq) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_unit_slot_chain ON purchase_unit_slot(chain_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_unit_slot_plan ON purchase_unit_slot(plan_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_unit_slot_device ON purchase_unit_slot(device_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_unit_slot_pre ON purchase_unit_slot(pre_device_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_unit_slot_serial ON purchase_unit_slot(serial_number) WHERE is_deleted = 0;

-- PLT-LIST-AUDIT-01：发生方式 / 申请含补录（结构版本 36）
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS has_backfill SMALLINT NOT NULL DEFAULT 0;
ALTER TABLE purchase_project ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE purchase_package ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE purchase_bid ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE purchase_front_stage ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE purchase_pre_device ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE contract_payment ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE device_entry ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE device_outbound ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE asset_transfer ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE inventory_check ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE device_return ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE device_goods_return ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';
ALTER TABLE device_scrap ADD COLUMN IF NOT EXISTS record_mode VARCHAR(20) DEFAULT 'realtime';

-- PLT-LIST-AUDIT-01：资产台账补途径列，列表才能展示操作途径（结构版本 37）
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE medical_device ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
COMMENT ON COLUMN medical_device.create_channel IS '制单途径 web/app/mp';
COMMENT ON COLUMN medical_device.update_channel IS '修改途径 web/app/mp';

-- MEIS-NEXT-BATCH-01：姓名快照 + 确认加列（结构版本 38）
ALTER TABLE demo_his_charge_item ADD COLUMN IF NOT EXISTS created_by_name VARCHAR(100);
ALTER TABLE demo_his_charge_item ADD COLUMN IF NOT EXISTS updated_by_name VARCHAR(100);
ALTER TABLE emergency_device_allocation ADD COLUMN IF NOT EXISTS approved_by_name VARCHAR(100);
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS demand_dept_contact VARCHAR(50);
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS demand_dept_phone VARCHAR(30);
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS sign_place VARCHAR(100);
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS our_signer_name VARCHAR(100);
ALTER TABLE purchase_contract ADD COLUMN IF NOT EXISTS supplier_signer_name VARCHAR(100);
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS accept_place VARCHAR(100);
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS unpack_result VARCHAR(30);
ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS sla_due_at TIMESTAMPTZ;
ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS cause_code VARCHAR(40);
ALTER TABLE repair_workorder ADD COLUMN IF NOT EXISTS vendor_ticket_no VARCHAR(60);
ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE maintenance_plan ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE inspection_plan ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE pm_plan ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE pm_plan ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE metrology_plan ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE metrology_plan ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE maintenance_contract ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE maintenance_contract ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE maintenance_contract ADD COLUMN IF NOT EXISTS our_signer_name VARCHAR(100);
ALTER TABLE supplier ADD COLUMN IF NOT EXISTS license_expiry DATE;
ALTER TABLE supplier ADD COLUMN IF NOT EXISTS contact_email VARCHAR(100);
ALTER TABLE manufacturer ADD COLUMN IF NOT EXISTS contact_person VARCHAR(50);
ALTER TABLE manufacturer ADD COLUMN IF NOT EXISTS contact_email VARCHAR(100);
ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS job_title VARCHAR(50);
ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMPTZ;
ALTER TABLE risk_assessment ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE risk_assessment ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE risk_assessment ADD COLUMN IF NOT EXISTS assessor_name VARCHAR(100);
ALTER TABLE leased_device ADD COLUMN IF NOT EXISTS lessor_name VARCHAR(100);
ALTER TABLE leased_device ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE leased_device ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE life_support_device ADD COLUMN IF NOT EXISTS responsible_person_name VARCHAR(100);
ALTER TABLE life_support_device ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE life_support_device ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE special_device ADD COLUMN IF NOT EXISTS create_channel VARCHAR(20);
ALTER TABLE special_device ADD COLUMN IF NOT EXISTS update_channel VARCHAR(20);
ALTER TABLE department ADD COLUMN IF NOT EXISTS contact_email VARCHAR(100);
ALTER TABLE engineer ADD COLUMN IF NOT EXISTS cert_expiry DATE;
ALTER TABLE metrology_org ADD COLUMN IF NOT EXISTS qualification_expiry DATE;
UPDATE demo_his_charge_item SET created_by_name = COALESCE(NULLIF(TRIM(created_by_name), ''), '演示种子')
 WHERE created_by_name IS NULL OR TRIM(created_by_name) = '';
UPDATE demo_his_charge_item SET updated_by_name = COALESCE(NULLIF(TRIM(updated_by_name), ''), created_by_name, '演示种子')
 WHERE updated_by IS NOT NULL AND (updated_by_name IS NULL OR TRIM(updated_by_name) = '');
UPDATE emergency_device_allocation a
   SET approved_by_name = u.real_name
  FROM sys_user u
 WHERE a.approved_by = u.id
   AND (a.approved_by_name IS NULL OR TRIM(a.approved_by_name) = '');
COMMENT ON COLUMN purchase_plan.demand_dept_contact IS '需求科室联系人';
COMMENT ON COLUMN purchase_plan.demand_dept_phone IS '需求科室联系电话';
COMMENT ON COLUMN purchase_contract.sign_place IS '签订地点';
COMMENT ON COLUMN purchase_contract.our_signer_name IS '本院签订人';
COMMENT ON COLUMN purchase_contract.supplier_signer_name IS '供应商签订人';
COMMENT ON COLUMN purchase_acceptance.accept_place IS '验收地点';
COMMENT ON COLUMN purchase_acceptance.unpack_result IS '开箱结果';
COMMENT ON COLUMN repair_workorder.sla_due_at IS 'SLA到期时间';
COMMENT ON COLUMN repair_workorder.cause_code IS '故障原因码';
COMMENT ON COLUMN repair_workorder.vendor_ticket_no IS '厂家工单号';
COMMENT ON COLUMN sys_user.job_title IS '职务';
COMMENT ON COLUMN sys_user.password_changed_at IS '密码修改时间';

-- PUR-BARGAIN-SUP-01：议价供应商补录挂主数据
ALTER TABLE purchase_plan_item_bargain_supplier ADD COLUMN IF NOT EXISTS supplier_id UUID;
COMMENT ON COLUMN purchase_plan_item_bargain_supplier.supplier_id IS '供应商主数据（PUR-BARGAIN-SUP-01）';
COMMENT ON COLUMN purchase_plan_item_bargain_supplier.supplier_name IS '供应商名称快照';
UPDATE purchase_plan_item_bargain_supplier b
   SET supplier_id = s.id
  FROM (
        SELECT DISTINCT ON (TRIM(supplier_name)) id, TRIM(supplier_name) AS n
          FROM supplier
         WHERE COALESCE(is_deleted, 0) = 0
         ORDER BY TRIM(supplier_name), COALESCE(is_active, TRUE) DESC, created_at ASC NULLS LAST
       ) s
 WHERE b.supplier_id IS NULL
   AND COALESCE(b.is_deleted, 0) = 0
   AND TRIM(b.supplier_name) = s.n;

-- SYS-USER-DEPT-PERIOD-01：老租户缺表时补建（与 V1 对齐）
CREATE TABLE IF NOT EXISTS sys_user_dept_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID NOT NULL,
    username VARCHAR(50),
    real_name VARCHAR(50),
    dept_id UUID,
    dept_code VARCHAR(50),
    dept_name VARCHAR(100),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
    source_mode VARCHAR(40),
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    remark TEXT,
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
    confirm_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE INDEX IF NOT EXISTS idx_user_dept_period_user ON sys_user_dept_period(user_id);
CREATE INDEX IF NOT EXISTS idx_user_dept_period_from ON sys_user_dept_period(effective_from);
CREATE INDEX IF NOT EXISTS idx_user_dept_period_confirm ON sys_user_dept_period(confirm_status);
CREATE INDEX IF NOT EXISTS idx_user_dept_period_dept ON sys_user_dept_period(dept_id);

-- SYS-USER-WH-PERIOD-01：老租户缺表时补建（与 V1 对齐）
CREATE TABLE IF NOT EXISTS sys_user_warehouse_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID NOT NULL,
    username VARCHAR(50),
    real_name VARCHAR(50),
    warehouse_id UUID,
    warehouse_code VARCHAR(50),
    warehouse_name VARCHAR(100),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
    source_mode VARCHAR(40),
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    remark TEXT,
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
    confirm_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE INDEX IF NOT EXISTS idx_user_wh_period_user ON sys_user_warehouse_period(user_id);
CREATE INDEX IF NOT EXISTS idx_user_wh_period_from ON sys_user_warehouse_period(effective_from);
CREATE INDEX IF NOT EXISTS idx_user_wh_period_confirm ON sys_user_warehouse_period(confirm_status);
CREATE INDEX IF NOT EXISTS idx_user_wh_period_wh ON sys_user_warehouse_period(warehouse_id);

CREATE TABLE IF NOT EXISTS device_manage_dept_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL,
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    manage_dept_id UUID,
    manage_dept_code VARCHAR(50),
    manage_dept_name VARCHAR(100),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
    source_mode VARCHAR(40),
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    remark TEXT,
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
    confirm_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE INDEX IF NOT EXISTS idx_dev_mgr_dept_period_dev ON device_manage_dept_period(device_id);
CREATE INDEX IF NOT EXISTS idx_dev_mgr_dept_period_from ON device_manage_dept_period(effective_from);
CREATE INDEX IF NOT EXISTS idx_dev_mgr_dept_period_confirm ON device_manage_dept_period(confirm_status);

CREATE TABLE IF NOT EXISTS device_status_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL,
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    device_status VARCHAR(40),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
    source_mode VARCHAR(40),
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    remark TEXT,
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
    confirm_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE INDEX IF NOT EXISTS idx_dev_status_period_dev ON device_status_period(device_id);
CREATE INDEX IF NOT EXISTS idx_dev_status_period_from ON device_status_period(effective_from);
CREATE INDEX IF NOT EXISTS idx_dev_status_period_confirm ON device_status_period(confirm_status);

CREATE TABLE IF NOT EXISTS department_campus_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    dept_id UUID NOT NULL,
    dept_code VARCHAR(50),
    dept_name VARCHAR(100),
    campus_id UUID,
    campus_code VARCHAR(50),
    campus_name VARCHAR(100),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
    source_mode VARCHAR(40),
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    remark TEXT,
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
    confirm_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE INDEX IF NOT EXISTS idx_dept_campus_period_dept ON department_campus_period(dept_id);

CREATE TABLE IF NOT EXISTS department_parent_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    dept_id UUID NOT NULL,
    dept_code VARCHAR(50),
    dept_name VARCHAR(100),
    parent_id UUID,
    parent_code VARCHAR(50),
    parent_name VARCHAR(100),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
    source_mode VARCHAR(40),
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    remark TEXT,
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
    confirm_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE INDEX IF NOT EXISTS idx_dept_parent_period_dept ON department_parent_period(dept_id);

CREATE TABLE IF NOT EXISTS department_manager_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    dept_id UUID NOT NULL,
    dept_code VARCHAR(50),
    dept_name VARCHAR(100),
    manager_id UUID,
    manager_name VARCHAR(100),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
    source_mode VARCHAR(40),
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    remark TEXT,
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
    confirm_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE INDEX IF NOT EXISTS idx_dept_manager_period_dept ON department_manager_period(dept_id);

CREATE TABLE IF NOT EXISTS warehouse_campus_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    warehouse_id UUID NOT NULL,
    warehouse_code VARCHAR(50),
    warehouse_name VARCHAR(100),
    campus_id UUID,
    campus_code VARCHAR(50),
    campus_name VARCHAR(100),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
    source_mode VARCHAR(40),
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    remark TEXT,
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
    confirm_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE INDEX IF NOT EXISTS idx_wh_campus_period_wh ON warehouse_campus_period(warehouse_id);

CREATE TABLE IF NOT EXISTS warehouse_dept_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    warehouse_id UUID NOT NULL,
    warehouse_code VARCHAR(50),
    warehouse_name VARCHAR(100),
    dept_id UUID,
    dept_code VARCHAR(50),
    dept_name VARCHAR(100),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
    source_mode VARCHAR(40),
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    remark TEXT,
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
    confirm_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE INDEX IF NOT EXISTS idx_wh_dept_period_wh ON warehouse_dept_period(warehouse_id);

CREATE TABLE IF NOT EXISTS warehouse_manager_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    warehouse_id UUID NOT NULL,
    warehouse_code VARCHAR(50),
    warehouse_name VARCHAR(100),
    manager_id UUID,
    manager_name VARCHAR(100),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
    source_mode VARCHAR(40),
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'confirmed',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    remark TEXT,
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
    confirm_channel VARCHAR(20),
    delete_channel VARCHAR(20)
);
CREATE INDEX IF NOT EXISTS idx_wh_manager_period_wh ON warehouse_manager_period(warehouse_id);






