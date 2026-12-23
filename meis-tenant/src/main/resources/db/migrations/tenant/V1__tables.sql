-- MEIS tenant: CREATE TABLE + COMMENT ON (visible in database catalog)

-- MEIS tenant business schema (per-tenant Flyway)
-- ================================================================================
-- 医院设备固定资产管理系统 (MEIS) - PostgreSQL 数据库设计
-- 版本: V1.0
-- 日期: 2026-06-23
-- 数据库: PostgreSQL 15+
-- ================================================================================
-- 【标准审计/软删字段 — 强制约定】
-- 每张业务表（含新建表）必须包含以下七列，缺一不可：
--   created_at  TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP  -- 创建时间
--   updated_at  TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP  -- 更新时间
--   created_by  UUID                                   -- 创建者
--   updated_by  UUID                                   -- 更新者
--   is_deleted  SMALLINT NOT NULL DEFAULT 0            -- 删除标志：0未删除 / 1已删除
--   deleted_at  TIMESTAMPTZ                            -- 删除时间
--   deleted_by  UUID                                   -- 删除者
-- 配套姓名快照（有对应 *_by 时必有，附录 W.5）：
--   created_by_name / updated_by_name / deleted_by_name  VARCHAR(100)
-- 老租户缺列由 R__columns_audit.sql 幂等补全。
-- 详见 docs/meis-requirements.md 附录 G.0 / W.5。
-- ================================================================================
-- 启用扩展
-- UUID 生成扩展
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
-- 加密/随机数扩展
CREATE EXTENSION IF NOT EXISTS "pgcrypto";
-- ================================================================================
-- 1. 基础数据表
-- ================================================================================
-- 1.1 院区表
CREATE TABLE campus (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    campus_code VARCHAR(1) UNIQUE NOT NULL,
    campus_name VARCHAR(100) NOT NULL,
    address VARCHAR(500),
    contact_phone VARCHAR(20),
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE campus IS '院区表';
COMMENT ON COLUMN campus.id IS '主键';
COMMENT ON COLUMN campus.campus_code IS '院区编码';
COMMENT ON COLUMN campus.campus_name IS '院区名称';
COMMENT ON COLUMN campus.address IS '地址';
COMMENT ON COLUMN campus.contact_phone IS '联系电话';
COMMENT ON COLUMN campus.is_active IS '是否启用';
COMMENT ON COLUMN campus.created_at IS '创建时间';
COMMENT ON COLUMN campus.updated_at IS '更新时间';

-- 1.2 建筑物表
CREATE TABLE building (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    campus_id UUID REFERENCES campus(id),
    building_code VARCHAR(1) UNIQUE NOT NULL,
    building_name VARCHAR(100) NOT NULL,
    floor_count INTEGER,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE building IS '建筑物表';
COMMENT ON COLUMN building.id IS '主键';
COMMENT ON COLUMN building.campus_id IS '所属院区';
COMMENT ON COLUMN building.building_code IS '建筑物编码';
COMMENT ON COLUMN building.building_name IS '建筑物名称';
COMMENT ON COLUMN building.floor_count IS '楼层数';
COMMENT ON COLUMN building.is_active IS '是否启用';
COMMENT ON COLUMN building.created_at IS '创建时间';
COMMENT ON COLUMN building.updated_at IS '更新时间';

-- 1.3 科室表
CREATE TABLE department (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    dept_code VARCHAR(3) UNIQUE NOT NULL,
    dept_name VARCHAR(100) NOT NULL,
    parent_id UUID REFERENCES department(id),
    campus_id UUID REFERENCES campus(id),
    building_id UUID REFERENCES building(id),
    floor_number INTEGER,
    room_number VARCHAR(20),
    manager_id UUID,
    contact_phone VARCHAR(20),
    is_clinical BOOLEAN DEFAULT FALSE,
    sort_order INTEGER DEFAULT 0,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    pinyin_code VARCHAR(50)
);
COMMENT ON TABLE department IS '科室表';
COMMENT ON COLUMN department.id IS '主键';
COMMENT ON COLUMN department.dept_code IS '科室编码';
COMMENT ON COLUMN department.dept_name IS '科室名称';
COMMENT ON COLUMN department.parent_id IS '关联上级';
COMMENT ON COLUMN department.campus_id IS '所属院区';
COMMENT ON COLUMN department.building_id IS '所属建筑物';
COMMENT ON COLUMN department.floor_number IS '所在楼层';
COMMENT ON COLUMN department.room_number IS '房间号';
COMMENT ON COLUMN department.manager_id IS '关联负责人';
COMMENT ON COLUMN department.contact_phone IS '联系电话';
COMMENT ON COLUMN department.is_clinical IS '是否临床科室';
COMMENT ON COLUMN department.sort_order IS '排序号';
COMMENT ON COLUMN department.is_active IS '是否启用';
COMMENT ON COLUMN department.created_at IS '创建时间';
COMMENT ON COLUMN department.updated_at IS '更新时间';
COMMENT ON COLUMN department.pinyin_code IS '拼音简码（检索）';

-- 1.4 用户表
CREATE TABLE sys_user (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    username VARCHAR(50) UNIQUE NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    real_name VARCHAR(50) NOT NULL,
    employee_no VARCHAR(20) UNIQUE,
    phone VARCHAR(20),
    email VARCHAR(100),
    dept_id UUID REFERENCES department(id),
    warehouse_id UUID,
    role_ids UUID[],
    avatar_url VARCHAR(500),
    gender VARCHAR(10),
    region VARCHAR(100),
    wechat_id VARCHAR(64),
    last_login_at TIMESTAMP WITH TIME ZONE,
    last_login_ip VARCHAR(45),
    is_locked BOOLEAN DEFAULT FALSE,
    is_active BOOLEAN DEFAULT TRUE,
    is_repair_engineer BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    permissions JSONB,
    permission_mode VARCHAR(20) DEFAULT 'synced',
    preferences JSONB NOT NULL DEFAULT '{}'::jsonb
);
COMMENT ON TABLE sys_user IS '用户表';
COMMENT ON COLUMN sys_user.id IS '主键';
COMMENT ON COLUMN sys_user.username IS '登录用户名';
COMMENT ON COLUMN sys_user.password_hash IS '密码哈希';
COMMENT ON COLUMN sys_user.real_name IS '真实姓名';
COMMENT ON COLUMN sys_user.employee_no IS '工号';
COMMENT ON COLUMN sys_user.phone IS '手机号';
COMMENT ON COLUMN sys_user.email IS '电子邮箱';
COMMENT ON COLUMN sys_user.dept_id IS '所属科室';
COMMENT ON COLUMN sys_user.warehouse_id IS '所属仓库';
COMMENT ON COLUMN sys_user.role_ids IS '角色ID列表';
COMMENT ON COLUMN sys_user.avatar_url IS '头像地址';
COMMENT ON COLUMN sys_user.gender IS '性别：male/female/unknown';
COMMENT ON COLUMN sys_user.region IS '地区（展示用）';
COMMENT ON COLUMN sys_user.wechat_id IS '微信号（展示用）';
COMMENT ON COLUMN sys_user.last_login_at IS '最后登录时间';
COMMENT ON COLUMN sys_user.last_login_ip IS '最后登录IP';
COMMENT ON COLUMN sys_user.is_locked IS '是否锁定';
COMMENT ON COLUMN sys_user.is_active IS '是否启用';
COMMENT ON COLUMN sys_user.created_at IS '创建时间';
COMMENT ON COLUMN sys_user.updated_at IS '更新时间';
COMMENT ON COLUMN sys_user.permissions IS '权限JSON';
COMMENT ON COLUMN sys_user.permission_mode IS '权限模式（synced/custom）';
COMMENT ON COLUMN sys_user.preferences IS '用户UI偏好JSON（如快捷入口）';

-- 1.5 角色表
CREATE TABLE sys_role (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    role_code VARCHAR(50) UNIQUE NOT NULL,
    role_name VARCHAR(100) NOT NULL,
    description TEXT,
    permissions JSONB,
    sort_order INTEGER DEFAULT 0,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE sys_role IS '工作组表';
COMMENT ON COLUMN sys_role.id IS '主键';
COMMENT ON COLUMN sys_role.role_code IS '工作组编码';
COMMENT ON COLUMN sys_role.role_name IS '工作组名称';
COMMENT ON COLUMN sys_role.description IS '描述';
COMMENT ON COLUMN sys_role.permissions IS '权限JSON';
COMMENT ON COLUMN sys_role.sort_order IS '排序号';
COMMENT ON COLUMN sys_role.is_active IS '是否启用';
COMMENT ON COLUMN sys_role.created_at IS '创建时间';
COMMENT ON COLUMN sys_role.updated_at IS '更新时间';

-- 1.6 操作日志表
CREATE TABLE sys_operation_log (
    id BIGSERIAL PRIMARY KEY,
    user_id UUID REFERENCES sys_user(id),
    operation_type VARCHAR(50) NOT NULL,
    module_name VARCHAR(100),
    operation_desc TEXT,
    request_method VARCHAR(10),
    request_url VARCHAR(500),
    request_params JSONB,
    response_result JSONB,
    ip_address VARCHAR(45),
    user_agent TEXT,
    execution_time INTEGER,
    status VARCHAR(20),
    error_msg TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE sys_operation_log IS '操作日志表';
COMMENT ON COLUMN sys_operation_log.id IS '主键';
COMMENT ON COLUMN sys_operation_log.user_id IS '关联用户';
COMMENT ON COLUMN sys_operation_log.operation_type IS '操作类型';
COMMENT ON COLUMN sys_operation_log.module_name IS '模块名称';
COMMENT ON COLUMN sys_operation_log.operation_desc IS '操作说明';
COMMENT ON COLUMN sys_operation_log.request_method IS 'HTTP方法';
COMMENT ON COLUMN sys_operation_log.request_url IS '请求URL';
COMMENT ON COLUMN sys_operation_log.request_params IS '请求参数JSON';
COMMENT ON COLUMN sys_operation_log.response_result IS '响应结果JSON';
COMMENT ON COLUMN sys_operation_log.ip_address IS '客户端IP';
COMMENT ON COLUMN sys_operation_log.user_agent IS '浏览器UA';
COMMENT ON COLUMN sys_operation_log.execution_time IS '执行耗时(ms)';
COMMENT ON COLUMN sys_operation_log.status IS '状态';
COMMENT ON COLUMN sys_operation_log.error_msg IS '错误信息';
COMMENT ON COLUMN sys_operation_log.created_at IS '创建时间';

-- 1.7 实体变更记录（附录 T）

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

CREATE TABLE sys_entity_change_log (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    entity_type VARCHAR(64) NOT NULL,
    entity_id UUID NOT NULL,
    action VARCHAR(32) NOT NULL,
    changed_fields JSONB,
    snapshot_json JSONB,
    operator_id UUID,
    operator_name VARCHAR(100),
    remark TEXT,
    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ,
    deleted_by UUID
);
COMMENT ON TABLE sys_entity_change_log IS '主数据实体变更记录';
COMMENT ON COLUMN sys_entity_change_log.entity_type IS '实体类型';
COMMENT ON COLUMN sys_entity_change_log.entity_id IS '实体主键';
COMMENT ON COLUMN sys_entity_change_log.action IS '动作（CREATE/UPDATE/DELETE 等）';
COMMENT ON COLUMN sys_entity_change_log.changed_fields IS '变更字段 JSON';
COMMENT ON COLUMN sys_entity_change_log.snapshot_json IS '精简快照 JSON';
COMMENT ON COLUMN sys_entity_change_log.operator_id IS '操作人ID';
COMMENT ON COLUMN sys_entity_change_log.operator_name IS '操作人姓名';
COMMENT ON COLUMN sys_entity_change_log.remark IS '备注';
ALTER TABLE sys_entity_change_log ADD COLUMN IF NOT EXISTS client VARCHAR(20);
COMMENT ON COLUMN sys_entity_change_log.client IS '操作端 web/app/mp（OPS.16.30）';
ALTER TABLE sys_entity_change_log ADD COLUMN IF NOT EXISTS operator_wx_openid VARCHAR(64);
COMMENT ON COLUMN sys_entity_change_log.operator_wx_openid IS '操作时微信 openid（WX-BIND-01）';
ALTER TABLE sys_entity_change_log ADD COLUMN IF NOT EXISTS app_platform VARCHAR(20);
COMMENT ON COLUMN sys_entity_change_log.app_platform IS 'App 平台 android|ios（仅 client=app；MOB-CHANNEL-05）';

-- 1.8 单据变更/事件流水（附录 OPS.6）
CREATE TABLE sys_doc_change_log (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    module VARCHAR(30) NOT NULL,
    doc_type VARCHAR(40) NOT NULL,
    doc_id UUID NOT NULL,
    doc_no VARCHAR(50),
    event_type VARCHAR(40) NOT NULL,
    entity_type VARCHAR(40),
    entity_id UUID,
    field_name VARCHAR(100),
    old_value TEXT,
    new_value TEXT,
    client VARCHAR(20),
    operator_id UUID,
    operator_name VARCHAR(100),
    remark TEXT,
    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE sys_doc_change_log IS '业务单据事件与明细字段变更流水';
COMMENT ON COLUMN sys_doc_change_log.module IS 'maintain/inspect/pm';
COMMENT ON COLUMN sys_doc_change_log.doc_type IS 'execution/plan 等';
COMMENT ON COLUMN sys_doc_change_log.event_type IS '事件或 field_change';
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS operator_wx_openid VARCHAR(64);
COMMENT ON COLUMN sys_doc_change_log.operator_wx_openid IS '操作时微信 openid（WX-BIND-01）';
ALTER TABLE sys_doc_change_log ADD COLUMN IF NOT EXISTS app_platform VARCHAR(20);
COMMENT ON COLUMN sys_doc_change_log.app_platform IS 'App 平台 android|ios（仅 client=app；MOB-CHANNEL-05）';
-- PUR-BACKFILL-01 / PLT-BIZ-EVENT-01：三时三主体 + 补录确认锁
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


-- ================================================================================
-- 2. 医疗器械分类与供应商
-- ================================================================================
-- 2.1 医疗器械分类目录
CREATE TABLE medical_device_category (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    category_code VARCHAR(16) UNIQUE NOT NULL,
    category_name VARCHAR(200) NOT NULL,
    parent_code VARCHAR(16),
    level INTEGER NOT NULL,
    full_path VARCHAR(500),
    sort_order INTEGER DEFAULT 0,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE medical_device_category IS '医疗器械分类目录';
COMMENT ON COLUMN medical_device_category.id IS '主键';
COMMENT ON COLUMN medical_device_category.category_code IS '分类编码';
COMMENT ON COLUMN medical_device_category.category_name IS '分类名称';
COMMENT ON COLUMN medical_device_category.parent_code IS '上级分类编码';
COMMENT ON COLUMN medical_device_category.level IS '层级';
COMMENT ON COLUMN medical_device_category.full_path IS '层级完整路径';
COMMENT ON COLUMN medical_device_category.sort_order IS '排序号';
COMMENT ON COLUMN medical_device_category.is_active IS '是否启用';
COMMENT ON COLUMN medical_device_category.created_at IS '创建时间';
COMMENT ON COLUMN medical_device_category.updated_at IS '更新时间';

-- 2.2 供应商表
CREATE TABLE supplier (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    supplier_code VARCHAR(20) UNIQUE NOT NULL,
    supplier_name VARCHAR(200) NOT NULL,
    unified_social_credit_code VARCHAR(18),
    legal_representative VARCHAR(50),
    contact_person VARCHAR(50),
    contact_phone VARCHAR(20),
    address TEXT,
    bank_account VARCHAR(50),
    bank_name VARCHAR(100),
    qualification_files JSONB,
    rating INTEGER,
    is_authorized BOOLEAN DEFAULT FALSE,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    pinyin_code VARCHAR(50)
);
COMMENT ON TABLE supplier IS '供应商表';
COMMENT ON COLUMN supplier.id IS '主键';
COMMENT ON COLUMN supplier.supplier_code IS '供应商编码';
COMMENT ON COLUMN supplier.supplier_name IS '供应商名称';
COMMENT ON COLUMN supplier.unified_social_credit_code IS 'unifiedsocialcredit编码';
COMMENT ON COLUMN supplier.legal_representative IS 'legal representative';
COMMENT ON COLUMN supplier.contact_person IS 'contact person';
COMMENT ON COLUMN supplier.contact_phone IS '联系电话';
COMMENT ON COLUMN supplier.address IS '地址';
COMMENT ON COLUMN supplier.bank_account IS 'bank account';
COMMENT ON COLUMN supplier.bank_name IS 'bank名称';
COMMENT ON COLUMN supplier.qualification_files IS 'qualification files';
COMMENT ON COLUMN supplier.rating IS 'rating';
COMMENT ON COLUMN supplier.is_authorized IS '是否authorized';
COMMENT ON COLUMN supplier.is_active IS '是否启用';
COMMENT ON COLUMN supplier.created_at IS '创建时间';
COMMENT ON COLUMN supplier.updated_at IS '更新时间';
COMMENT ON COLUMN supplier.pinyin_code IS '拼音简码（检索）';

-- 2.3 生产厂商表
CREATE TABLE manufacturer (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    manufacturer_code VARCHAR(20) UNIQUE NOT NULL,
    manufacturer_name VARCHAR(200) NOT NULL,
    country VARCHAR(50),
    is_domestic BOOLEAN,
    contact_phone VARCHAR(20),
    website VARCHAR(200),
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    pinyin_code VARCHAR(50)
);
COMMENT ON TABLE manufacturer IS '生产厂商表';
COMMENT ON COLUMN manufacturer.id IS '主键';
COMMENT ON COLUMN manufacturer.manufacturer_code IS '生产厂商编码';
COMMENT ON COLUMN manufacturer.manufacturer_name IS '生产厂商名称';
COMMENT ON COLUMN manufacturer.country IS 'country';
COMMENT ON COLUMN manufacturer.is_domestic IS '是否domestic';
COMMENT ON COLUMN manufacturer.contact_phone IS '联系电话';
COMMENT ON COLUMN manufacturer.website IS 'website';
COMMENT ON COLUMN manufacturer.is_active IS '是否启用';
COMMENT ON COLUMN manufacturer.created_at IS '创建时间';
COMMENT ON COLUMN manufacturer.updated_at IS '更新时间';
COMMENT ON COLUMN manufacturer.pinyin_code IS '拼音简码（检索）';

-- 2.4 资产分类（院内）
CREATE TABLE IF NOT EXISTS asset_category (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    category_code VARCHAR(50) UNIQUE NOT NULL,
    category_name VARCHAR(200) NOT NULL,
    parent_id UUID REFERENCES asset_category(id),
    depreciation_years INTEGER,
    residual_rate DECIMAL(5,2),
    sort_order INTEGER DEFAULT 0,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE asset_category IS '资产分类';
COMMENT ON COLUMN asset_category.id IS '主键';
COMMENT ON COLUMN asset_category.category_code IS '资产分类编码';
COMMENT ON COLUMN asset_category.category_name IS '资产分类名称';
COMMENT ON COLUMN asset_category.parent_id IS '上级分类';
COMMENT ON COLUMN asset_category.depreciation_years IS '折旧年限';
COMMENT ON COLUMN asset_category.residual_rate IS '残值率(%)';
COMMENT ON COLUMN asset_category.sort_order IS '排序号';
COMMENT ON COLUMN asset_category.is_active IS '是否启用';
COMMENT ON COLUMN asset_category.created_at IS '创建时间';
COMMENT ON COLUMN asset_category.updated_at IS '更新时间';

-- 2.5 财务分类
CREATE TABLE IF NOT EXISTS finance_category (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    finance_code VARCHAR(50) UNIQUE NOT NULL,
    finance_name VARCHAR(200) NOT NULL,
    parent_id UUID REFERENCES finance_category(id),
    account_subject VARCHAR(50),
    fund_source VARCHAR(50),
    sort_order INTEGER DEFAULT 0,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE finance_category IS '财务分类';
COMMENT ON COLUMN finance_category.id IS '主键';
COMMENT ON COLUMN finance_category.finance_code IS '财务分类编码';
COMMENT ON COLUMN finance_category.finance_name IS '财务分类名称';
COMMENT ON COLUMN finance_category.parent_id IS '上级分类';
COMMENT ON COLUMN finance_category.account_subject IS '会计科目';
COMMENT ON COLUMN finance_category.fund_source IS '资金来源';
COMMENT ON COLUMN finance_category.sort_order IS '排序号';
COMMENT ON COLUMN finance_category.is_active IS '是否启用';
COMMENT ON COLUMN finance_category.created_at IS '创建时间';
COMMENT ON COLUMN finance_category.updated_at IS '更新时间';

-- 2.6 计量单位
CREATE TABLE IF NOT EXISTS unit_dict (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    unit_code VARCHAR(20) UNIQUE NOT NULL,
    unit_name VARCHAR(50) NOT NULL,
    unit_type VARCHAR(20) DEFAULT 'quantity',
    sort_order INTEGER DEFAULT 0,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE unit_dict IS '计量单位';
COMMENT ON COLUMN unit_dict.id IS '主键';
COMMENT ON COLUMN unit_dict.unit_code IS '单位编码';
COMMENT ON COLUMN unit_dict.unit_name IS '单位名称';
COMMENT ON COLUMN unit_dict.unit_type IS '单位类型';
COMMENT ON COLUMN unit_dict.sort_order IS '排序号';
COMMENT ON COLUMN unit_dict.is_active IS '是否启用';
COMMENT ON COLUMN unit_dict.created_at IS '创建时间';
COMMENT ON COLUMN unit_dict.updated_at IS '更新时间';

-- ================================================================================
-- 3. 采购管理模块
-- ================================================================================
-- 3.1 采购计划表
CREATE TABLE purchase_plan (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    plan_code VARCHAR(30) UNIQUE NOT NULL,
    plan_year INTEGER NOT NULL,
    campus_id UUID REFERENCES campus(id),
    dept_id UUID REFERENCES department(id),
    applicant_id UUID REFERENCES sys_user(id),
    applicant_name VARCHAR(100),
    total_budget DECIMAL(15,2),
    justification TEXT,
    approval_status VARCHAR(20) DEFAULT 'draft',
    approved_by UUID REFERENCES sys_user(id),
    approved_by_name VARCHAR(100),
    approved_at TIMESTAMP WITH TIME ZONE,
    remark TEXT,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    plan_type VARCHAR(20) DEFAULT 'annual',
    fund_source VARCHAR(30),
    business_chain_no VARCHAR(40),
    is_large_equipment BOOLEAN DEFAULT false,
    large_equipment_class VARCHAR(20),
    benefit_analysis_url VARCHAR(500),
    dept_argument_url VARCHAR(500),
    version INTEGER DEFAULT 1,
    device_name VARCHAR(200),
    unit VARCHAR(20),
    model VARCHAR(100),
    fill_date DATE,
    existing_device_status VARCHAR(50),
    existing_device_usage_freq VARCHAR(50),
    reference_manufacturer VARCHAR(200),
    specification TEXT,
    brand VARCHAR(100),
    quantity INTEGER,
    similar_device_count INTEGER,
    demand_level VARCHAR(30),
    product_attribute_req TEXT,
    other_condition_confirm TEXT,
    unit_budget_price DECIMAL(15,2),
    category_id UUID REFERENCES medical_device_category(id),
    demand_nature VARCHAR(30),
    prefer_import BOOLEAN DEFAULT false,
    expected_arrival_date DATE
);
COMMENT ON TABLE purchase_plan IS '采购计划表';
COMMENT ON COLUMN purchase_plan.id IS '主键';
COMMENT ON COLUMN purchase_plan.plan_code IS '订阅计划编码';
COMMENT ON COLUMN purchase_plan.plan_year IS '计划年度';
COMMENT ON COLUMN purchase_plan.campus_id IS '所属院区';
COMMENT ON COLUMN purchase_plan.dept_id IS '所属科室';
COMMENT ON COLUMN purchase_plan.applicant_id IS '关联申请人';
COMMENT ON COLUMN purchase_plan.applicant_name IS '申请人姓名快照（W.5）';
COMMENT ON COLUMN purchase_plan.total_budget IS '总预算';
COMMENT ON COLUMN purchase_plan.justification IS '论证/申请理由';
COMMENT ON COLUMN purchase_plan.approval_status IS '审批状态';
COMMENT ON COLUMN purchase_plan.approved_by IS '审核人';
COMMENT ON COLUMN purchase_plan.approved_at IS '审核时间';
COMMENT ON COLUMN purchase_plan.remark IS '备注';
COMMENT ON COLUMN purchase_plan.is_active IS '是否启用';
COMMENT ON COLUMN purchase_plan.created_at IS '创建时间';
COMMENT ON COLUMN purchase_plan.updated_at IS '更新时间';
COMMENT ON COLUMN purchase_plan.plan_type IS '计划类型';
COMMENT ON COLUMN purchase_plan.fund_source IS '资金来源';
COMMENT ON COLUMN purchase_plan.business_chain_no IS '采购业务链编号（计划→入库追溯）';
COMMENT ON COLUMN purchase_plan.is_large_equipment IS '是否大型医用设备';
COMMENT ON COLUMN purchase_plan.large_equipment_class IS '大型设备分类';
COMMENT ON COLUMN purchase_plan.benefit_analysis_url IS '效益分析附件URL';
COMMENT ON COLUMN purchase_plan.dept_argument_url IS '科室论证附件URL';
COMMENT ON COLUMN purchase_plan.version IS '乐观锁版本号';
COMMENT ON COLUMN purchase_plan.device_name IS '设备名称';
COMMENT ON COLUMN purchase_plan.unit IS '单位';
COMMENT ON COLUMN purchase_plan.model IS '型号';
COMMENT ON COLUMN purchase_plan.fill_date IS '填报日期';
COMMENT ON COLUMN purchase_plan.existing_device_status IS '现有设备运行状态';
COMMENT ON COLUMN purchase_plan.existing_device_usage_freq IS '现有设备使用频次';
COMMENT ON COLUMN purchase_plan.reference_manufacturer IS '参考厂家';
COMMENT ON COLUMN purchase_plan.specification IS '规格型号';
COMMENT ON COLUMN purchase_plan.brand IS '品牌';
COMMENT ON COLUMN purchase_plan.quantity IS '数量';
COMMENT ON COLUMN purchase_plan.similar_device_count IS '同类设备数量';
COMMENT ON COLUMN purchase_plan.demand_level IS '需求程度';
COMMENT ON COLUMN purchase_plan.product_attribute_req IS '产品属性要求';
COMMENT ON COLUMN purchase_plan.other_condition_confirm IS '其他条件确认';
COMMENT ON COLUMN purchase_plan.unit_budget_price IS '单价(预算/元)';
COMMENT ON COLUMN purchase_plan.category_id IS '类别';
COMMENT ON COLUMN purchase_plan.demand_nature IS '需求性质';
COMMENT ON COLUMN purchase_plan.prefer_import IS '是否首选进口产品';
COMMENT ON COLUMN purchase_plan.expected_arrival_date IS '期望到货日期';
COMMENT ON COLUMN purchase_plan.approved_by_name IS '审核人姓名快照（W.5）';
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
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS reject_reason TEXT;
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS rejected_at TIMESTAMPTZ;
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS rejected_by UUID;
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS rejected_by_name VARCHAR(100);
COMMENT ON COLUMN purchase_plan.reject_reason IS '整单审核不通过意见（PUR-APPLY-REJECT-01）';
COMMENT ON COLUMN purchase_plan.rejected_at IS '整单不通过时间';
COMMENT ON COLUMN purchase_plan.rejected_by IS '整单不通过操作人';
COMMENT ON COLUMN purchase_plan.rejected_by_name IS '整单不通过操作人姓名快照';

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



-- 3.2 采购计划明细表
CREATE TABLE purchase_plan_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    plan_id UUID REFERENCES purchase_plan(id) ON DELETE CASCADE,
    device_name VARCHAR(200) NOT NULL,
    category_id UUID REFERENCES medical_device_category(id),
    quantity INTEGER NOT NULL,
    estimated_price DECIMAL(15,2),
    total_price DECIMAL(15,2),
    specification TEXT,
    justification TEXT,
    priority INTEGER DEFAULT 1,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    use_dept_id UUID REFERENCES department(id),
    is_imported BOOLEAN DEFAULT false,
    registration_no VARCHAR(100),
    unit VARCHAR(20),
    brand_intent VARCHAR(100),
    is_metrology BOOLEAN DEFAULT false,
    udi_code VARCHAR(100),
    similar_device_count INTEGER,
    demand_level VARCHAR(30),
    product_attribute_req TEXT,
    fund_source VARCHAR(30),
    demand_nature VARCHAR(30),
    existing_device_status VARCHAR(50),
    existing_device_usage_freq VARCHAR(50),
    other_condition_confirm TEXT,
    is_large_equipment BOOLEAN DEFAULT false,
    large_equipment_class VARCHAR(20),
    order_no VARCHAR(20),
    bidding_no VARCHAR(20),
    order_review_comment TEXT,
    order_reviewed_at TIMESTAMPTZ,
    order_reviewed_by UUID,
    order_reviewed_by_name VARCHAR(100),
    bargain_meeting_location VARCHAR(100),
    bargain_meeting_time DATE,
    bargain_participant_depts VARCHAR(200),
    bargain_dept_opinion TEXT,
    bargain_meeting_content TEXT,
    bargain_meeting_conclusion TEXT,
    bargain_record_url VARCHAR(500),
    bargain_review_result VARCHAR(20),
    bargain_review_comment VARCHAR(500),
    bargain_reviewed_at TIMESTAMPTZ,
    bargain_reviewed_by UUID,
    bargain_reviewed_by_name VARCHAR(100),
    bargain_at TIMESTAMPTZ,
    bargain_by UUID,
    bargain_by_name VARCHAR(100),
    bargain_lock_status VARCHAR(20) NOT NULL DEFAULT 'unlocked',
    bargain_locked_at TIMESTAMPTZ,
    bargain_locked_by UUID,
    bargain_locked_by_name VARCHAR(100),
    bidding_review_result VARCHAR(20),
    bidding_review_comment VARCHAR(500),
    bidding_reviewed_at TIMESTAMPTZ,
    bidding_reviewed_by UUID,
    bidding_reviewed_by_name VARCHAR(100),
    expected_arrival_date DATE,
    config_license_no VARCHAR(64),
    is_centralized BOOLEAN DEFAULT false,
    dept_argument_conclusion VARCHAR(30)
);
COMMENT ON TABLE purchase_plan_item IS '采购计划明细表';
COMMENT ON COLUMN purchase_plan_item.id IS '主键';
COMMENT ON COLUMN purchase_plan_item.plan_id IS '采购计划';
COMMENT ON COLUMN purchase_plan_item.device_name IS '设备名称';
COMMENT ON COLUMN purchase_plan_item.category_id IS '设备分类';
COMMENT ON COLUMN purchase_plan_item.quantity IS '数量';
COMMENT ON COLUMN purchase_plan_item.estimated_price IS '预估单价';
COMMENT ON COLUMN purchase_plan_item.total_price IS '合计金额';
COMMENT ON COLUMN purchase_plan_item.specification IS '规格型号';
COMMENT ON COLUMN purchase_plan_item.justification IS '论证/申请理由';
COMMENT ON COLUMN purchase_plan_item.priority IS '优先级';
COMMENT ON COLUMN purchase_plan_item.created_at IS '创建时间';
COMMENT ON COLUMN purchase_plan_item.use_dept_id IS '使用科室';
COMMENT ON COLUMN purchase_plan_item.is_imported IS '是否进口设备';
COMMENT ON COLUMN purchase_plan_item.registration_no IS '医疗器械注册证号';
COMMENT ON COLUMN purchase_plan_item.unit IS '计量单位';
COMMENT ON COLUMN purchase_plan_item.brand_intent IS '意向品牌';
COMMENT ON COLUMN purchase_plan_item.is_metrology IS '是否计量器具';
COMMENT ON COLUMN purchase_plan_item.udi_code IS 'UDI唯一器械标识';
COMMENT ON COLUMN purchase_plan_item.similar_device_count IS '同类设备数量';
COMMENT ON COLUMN purchase_plan_item.demand_level IS '需求程度';
COMMENT ON COLUMN purchase_plan_item.product_attribute_req IS '产品属性要求';
COMMENT ON COLUMN purchase_plan_item.fund_source IS '资金来源';
COMMENT ON COLUMN purchase_plan_item.demand_nature IS '需求性质';
COMMENT ON COLUMN purchase_plan_item.existing_device_status IS '现有设备运行状态';
COMMENT ON COLUMN purchase_plan_item.existing_device_usage_freq IS '现有设备使用频次';
COMMENT ON COLUMN purchase_plan_item.other_condition_confirm IS '其他条件确认';
COMMENT ON COLUMN purchase_plan_item.is_large_equipment IS '是否大型设备';
COMMENT ON COLUMN purchase_plan_item.large_equipment_class IS '大型设备分类';
COMMENT ON COLUMN purchase_plan_item.order_no IS '订单号（DD-yyyyMMdd+4位日流水）';
COMMENT ON COLUMN purchase_plan_item.bidding_no IS '招标单号（ZB-yyyyMMdd+4位日流水）';
COMMENT ON COLUMN purchase_plan_item.order_review_comment IS '订单审核意见';
COMMENT ON COLUMN purchase_plan_item.order_reviewed_at IS '订单审核时间';
COMMENT ON COLUMN purchase_plan_item.order_reviewed_by IS '订单审核人';
COMMENT ON COLUMN purchase_plan_item.order_reviewed_by_name IS '订单审核人姓名快照';
COMMENT ON COLUMN purchase_plan_item.bargain_meeting_location IS '议价会议地点';
COMMENT ON COLUMN purchase_plan_item.bargain_meeting_time IS '议价会议时间';
COMMENT ON COLUMN purchase_plan_item.bargain_participant_depts IS '议价参与部门';
COMMENT ON COLUMN purchase_plan_item.bargain_dept_opinion IS '议价设备科意见';
COMMENT ON COLUMN purchase_plan_item.bargain_meeting_content IS '议价会议内容';
COMMENT ON COLUMN purchase_plan_item.bargain_meeting_conclusion IS '议价会议结论';
COMMENT ON COLUMN purchase_plan_item.bargain_record_url IS '议价记录附件URL';
COMMENT ON COLUMN purchase_plan_item.bargain_review_result IS '议价审核结果(passed/rejected)';
COMMENT ON COLUMN purchase_plan_item.bargain_review_comment IS '议价建议';
COMMENT ON COLUMN purchase_plan_item.bargain_reviewed_at IS '议价审核时间';
COMMENT ON COLUMN purchase_plan_item.bargain_reviewed_by IS '议价审核人';
COMMENT ON COLUMN purchase_plan_item.bargain_reviewed_by_name IS '议价审核人姓名快照';
COMMENT ON COLUMN purchase_plan_item.bargain_at IS '议价保存时间';
COMMENT ON COLUMN purchase_plan_item.bargain_by IS '议价操作人';
COMMENT ON COLUMN purchase_plan_item.bargain_by_name IS '议价操作人姓名快照';
COMMENT ON COLUMN purchase_plan_item.bidding_review_result IS '招标审核结果(passed/rejected)';
COMMENT ON COLUMN purchase_plan_item.bidding_review_comment IS '招标建议';
COMMENT ON COLUMN purchase_plan_item.bidding_reviewed_at IS '招标审核时间';
COMMENT ON COLUMN purchase_plan_item.bidding_reviewed_by IS '招标审核人';
COMMENT ON COLUMN purchase_plan_item.bidding_reviewed_by_name IS '招标审核人姓名快照';
COMMENT ON COLUMN purchase_plan_item.expected_arrival_date IS '期望到货日期';
COMMENT ON COLUMN purchase_plan_item.config_license_no IS '配置许可证号（大型设备必填）';
COMMENT ON COLUMN purchase_plan_item.is_centralized IS '是否集采目录内';
COMMENT ON COLUMN purchase_plan_item.dept_argument_conclusion IS '科内论证结论 done/pending/na';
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

-- 3.2b 计划明细招标供应商（PUR-UI-15）
CREATE TABLE purchase_plan_item_bid_supplier (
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
COMMENT ON TABLE purchase_plan_item_bid_supplier IS '采购计划明细招标供应商';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.id IS '主键';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.plan_item_id IS '计划明细';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.supplier_id IS '供应商';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.supplier_name IS '供应商名称快照';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.contact_person IS '联系人快照';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.contact_phone IS '联系电话快照';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.brand IS '品牌';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.specification IS '规格型号';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.final_amount IS '最终金额';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.warranty_period IS '质保期';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.preferential_terms IS '优惠条款';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.bid_doc_url IS '投标信息附件URL';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.is_winner IS '是否中标';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.sort_order IS '排序号';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.created_at IS '创建时间';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.updated_at IS '更新时间';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.created_by IS '创建人';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.updated_by IS '更新人';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.is_deleted IS '软删标记';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.deleted_at IS '删除时间';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.deleted_by IS '删除人';
COMMENT ON COLUMN purchase_plan_item_bid_supplier.deleted_by_name IS '删除人姓名快照';

-- 3.3 采购项目表
CREATE TABLE purchase_project (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    project_code VARCHAR(30) UNIQUE NOT NULL,
    project_name VARCHAR(200) NOT NULL,
    plan_id UUID REFERENCES purchase_plan(id),
    purchase_method VARCHAR(50),
    supplier_id UUID REFERENCES supplier(id),
    total_amount DECIMAL(15,2),
    bid_open_date DATE,
    award_date DATE,
    status VARCHAR(20) DEFAULT 'planning',
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    bid_sections TEXT,
    bid_evaluation TEXT,
    argument_report_url VARCHAR(500),
    budget_amount DECIMAL(15,2),
    approval_status VARCHAR(20) DEFAULT 'draft',
    business_chain_no VARCHAR(40),
    bid_agency VARCHAR(200),
    notice_date DATE,
    control_price DECIMAL(15,2),
    announcement_media VARCHAR(200),
    bid_deadline TIMESTAMPTZ,
    open_time TIMESTAMPTZ,
    abnormal_low_price_flag BOOLEAN DEFAULT false,
    abnormal_low_price_note TEXT,
    version INTEGER DEFAULT 1
);
COMMENT ON TABLE purchase_project IS '采购项目表';
COMMENT ON COLUMN purchase_project.id IS '主键';
COMMENT ON COLUMN purchase_project.project_code IS '项目编码';
COMMENT ON COLUMN purchase_project.project_name IS '项目名称';
COMMENT ON COLUMN purchase_project.plan_id IS '采购计划';
COMMENT ON COLUMN purchase_project.purchase_method IS 'purchase method';
COMMENT ON COLUMN purchase_project.supplier_id IS '供应商';
COMMENT ON COLUMN purchase_project.total_amount IS 'total金额';
COMMENT ON COLUMN purchase_project.bid_open_date IS 'bidopen日期';
COMMENT ON COLUMN purchase_project.award_date IS 'award日期';
COMMENT ON COLUMN purchase_project.status IS '状态';
COMMENT ON COLUMN purchase_project.created_at IS '创建时间';
COMMENT ON COLUMN purchase_project.updated_at IS '更新时间';
COMMENT ON COLUMN purchase_project.bid_sections IS '招标标段说明';
COMMENT ON COLUMN purchase_project.bid_evaluation IS '评标结果摘要';
COMMENT ON COLUMN purchase_project.argument_report_url IS '论证报告URL';
COMMENT ON COLUMN purchase_project.budget_amount IS '预算金额';
COMMENT ON COLUMN purchase_project.approval_status IS '审批状态';
COMMENT ON COLUMN purchase_project.business_chain_no IS '采购业务链编号（计划→入库追溯）';
COMMENT ON COLUMN purchase_project.bid_agency IS '招标代理机构';
COMMENT ON COLUMN purchase_project.notice_date IS '招标公告日期';
COMMENT ON COLUMN purchase_project.control_price IS '招标控制价';
COMMENT ON COLUMN purchase_project.announcement_media IS '招标公告媒介';
COMMENT ON COLUMN purchase_project.bid_deadline IS '投标截止时间';
COMMENT ON COLUMN purchase_project.open_time IS '开标时间';
COMMENT ON COLUMN purchase_project.abnormal_low_price_flag IS '异常低价标记';
COMMENT ON COLUMN purchase_project.abnormal_low_price_note IS '异常低价说明';
COMMENT ON COLUMN purchase_project.version IS '乐观锁版本号';

-- 3.4 采购合同表
CREATE TABLE purchase_contract (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    contract_code VARCHAR(30) UNIQUE NOT NULL,
    contract_name VARCHAR(200),
    project_id UUID REFERENCES purchase_project(id),
    bid_id UUID,
    bid_no VARCHAR(40),
    package_id UUID,
    package_no VARCHAR(40),
    contract_effect_status VARCHAR(20) NOT NULL DEFAULT 'draft',
    effect_at TIMESTAMPTZ,
    effect_by UUID,
    effect_by_name VARCHAR(100),
    supplier_id UUID REFERENCES supplier(id),
    sign_date DATE,
    start_date DATE,
    end_date DATE,
    contract_amount DECIMAL(15,2),
    warranty_period INTEGER,
    contract_file_url VARCHAR(500),
    payment_terms TEXT,
    status VARCHAR(20) DEFAULT 'active',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    approval_status VARCHAR(20) DEFAULT 'draft',
    acceptance_status VARCHAR(20) DEFAULT 'pending',
    invoice_summary TEXT,
    delivery_deadline DATE,
    acceptance_report_url VARCHAR(500),
    paid_amount DECIMAL(15,2) DEFAULT 0,
    payment_progress DECIMAL(5,2) DEFAULT 0,
    business_chain_no VARCHAR(40),
    contract_type VARCHAR(30) DEFAULT 'purchase',
    performance_bond DECIMAL(15,2),
    registration_cert_url VARCHAR(500),
    fund_source VARCHAR(30),
    version INTEGER DEFAULT 1,
    parent_contract_id UUID,
    amend_no INTEGER DEFAULT 1,
    core_parts_warranty_months INTEGER,
    core_parts_warranty_note TEXT,
    response_hours INTEGER,
    response_sla_note TEXT
);
COMMENT ON TABLE purchase_contract IS '采购合同表';
COMMENT ON COLUMN purchase_contract.id IS '主键';
COMMENT ON COLUMN purchase_contract.contract_code IS '合同编码';
COMMENT ON COLUMN purchase_contract.contract_name IS '合同名称';
COMMENT ON COLUMN purchase_contract.project_id IS '采购项目';
COMMENT ON COLUMN purchase_contract.supplier_id IS '供应商';
COMMENT ON COLUMN purchase_contract.sign_date IS 'sign日期';
COMMENT ON COLUMN purchase_contract.start_date IS '维保日期';
COMMENT ON COLUMN purchase_contract.end_date IS '结束日期';
COMMENT ON COLUMN purchase_contract.contract_amount IS 'contract金额';
COMMENT ON COLUMN purchase_contract.warranty_period IS 'warranty period';
COMMENT ON COLUMN purchase_contract.contract_file_url IS 'contractfile附件地址';
COMMENT ON COLUMN purchase_contract.payment_terms IS 'payment terms';
COMMENT ON COLUMN purchase_contract.status IS '状态';
COMMENT ON COLUMN purchase_contract.remark IS '备注';
COMMENT ON COLUMN purchase_contract.created_at IS '创建时间';
COMMENT ON COLUMN purchase_contract.updated_at IS '更新时间';
COMMENT ON COLUMN purchase_contract.approval_status IS '审批状态';
COMMENT ON COLUMN purchase_contract.acceptance_status IS '安装验收状态';
COMMENT ON COLUMN purchase_contract.invoice_summary IS '发票汇总说明';
COMMENT ON COLUMN purchase_contract.delivery_deadline IS '交货期限';
COMMENT ON COLUMN purchase_contract.acceptance_report_url IS '验收报告URL';
COMMENT ON COLUMN purchase_contract.paid_amount IS '已付金额';
COMMENT ON COLUMN purchase_contract.payment_progress IS '付款进度（%）';
COMMENT ON COLUMN purchase_contract.business_chain_no IS '采购业务链编号（计划→入库追溯）';
COMMENT ON COLUMN purchase_contract.contract_type IS '合同类型';
COMMENT ON COLUMN purchase_contract.performance_bond IS '履约保证金';
COMMENT ON COLUMN purchase_contract.registration_cert_url IS '注册证附件URL';
COMMENT ON COLUMN purchase_contract.fund_source IS '资金来源';
COMMENT ON COLUMN purchase_contract.version IS '乐观锁版本号';
COMMENT ON COLUMN purchase_contract.parent_contract_id IS '变更版本：指向上一版合同（业务版次链，非乐观锁）';
COMMENT ON COLUMN purchase_contract.amend_no IS '业务变更版次（根=1）';
COMMENT ON COLUMN purchase_contract.core_parts_warranty_months IS '核心部件质保期（月）';
COMMENT ON COLUMN purchase_contract.core_parts_warranty_note IS '核心部件质保说明';
COMMENT ON COLUMN purchase_contract.response_hours IS '响应时效（小时）';
COMMENT ON COLUMN purchase_contract.response_sla_note IS '响应时效说明';

-- 3.4b 合同设备明细（PUR-UI-17）
CREATE TABLE purchase_contract_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    contract_id UUID NOT NULL REFERENCES purchase_contract(id),
    device_name VARCHAR(200) NOT NULL,
    specification VARCHAR(200),
    brand VARCHAR(100),
    quantity DECIMAL(15,2),
    unit_price DECIMAL(15,2),
    amount DECIMAL(15,2),
    manufacturer_id UUID REFERENCES manufacturer(id),
    manufacturer_name VARCHAR(200),
    plan_item_id UUID,
    package_item_id UUID,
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
COMMENT ON TABLE purchase_contract_item IS '采购合同设备明细';
COMMENT ON COLUMN purchase_contract_item.id IS '主键';
COMMENT ON COLUMN purchase_contract_item.contract_id IS '采购合同';
COMMENT ON COLUMN purchase_contract_item.device_name IS '设备名称';
COMMENT ON COLUMN purchase_contract_item.specification IS '设备规格型号';
COMMENT ON COLUMN purchase_contract_item.brand IS '品牌';
COMMENT ON COLUMN purchase_contract_item.quantity IS '数量';
COMMENT ON COLUMN purchase_contract_item.unit_price IS '单价';
COMMENT ON COLUMN purchase_contract_item.amount IS '金额';
COMMENT ON COLUMN purchase_contract_item.manufacturer_id IS '生产厂家';
COMMENT ON COLUMN purchase_contract_item.manufacturer_name IS '生产厂家名称快照';
COMMENT ON COLUMN purchase_contract_item.sort_order IS '排序号';
COMMENT ON COLUMN purchase_contract_item.created_at IS '创建时间';
COMMENT ON COLUMN purchase_contract_item.updated_at IS '更新时间';
COMMENT ON COLUMN purchase_contract_item.created_by IS '创建人';
COMMENT ON COLUMN purchase_contract_item.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN purchase_contract_item.updated_by IS '更新人';
COMMENT ON COLUMN purchase_contract_item.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN purchase_contract_item.is_deleted IS '软删标记';
COMMENT ON COLUMN purchase_contract_item.deleted_at IS '删除时间';
COMMENT ON COLUMN purchase_contract_item.deleted_by IS '删除人';
COMMENT ON COLUMN purchase_contract_item.deleted_by_name IS '删除人姓名快照';
ALTER TABLE purchase_contract_item ADD COLUMN IF NOT EXISTS occupied_qty DECIMAL(15,2) NOT NULL DEFAULT 0;
COMMENT ON COLUMN purchase_contract_item.occupied_qty IS '已引入验收数量（PUR-ACCEPT-PROC-01）';

-- 3.5 合同付款记录表
CREATE TABLE contract_payment (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    contract_id UUID REFERENCES purchase_contract(id),
    payment_no VARCHAR(30) UNIQUE NOT NULL,
    payment_stage VARCHAR(50),
    payment_amount DECIMAL(15,2),
    payment_ratio DECIMAL(8,2),
    payment_condition VARCHAR(500),
    payment_date DATE,
    invoice_no VARCHAR(50),
    invoice_url VARCHAR(500),
    payee_account VARCHAR(50),
    status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    approval_status VARCHAR(20) DEFAULT 'draft',
    finance_auditor_id UUID REFERENCES sys_user(id),
    finance_audit_date DATE,
    invoice_type VARCHAR(30),
    tax_amount DECIMAL(15,2),
    voucher_no VARCHAR(50)
);
COMMENT ON TABLE contract_payment IS '合同付款记录表';
COMMENT ON COLUMN contract_payment.id IS '主键';
COMMENT ON COLUMN contract_payment.contract_id IS '采购合同';
COMMENT ON COLUMN contract_payment.payment_no IS '付款编号';
COMMENT ON COLUMN contract_payment.payment_stage IS 'payment stage';
COMMENT ON COLUMN contract_payment.payment_amount IS 'payment金额';
COMMENT ON COLUMN contract_payment.payment_ratio IS '支付比例(%)';
COMMENT ON COLUMN contract_payment.payment_condition IS '付款条件';
COMMENT ON COLUMN contract_payment.payment_date IS 'payment日期';
COMMENT ON COLUMN contract_payment.invoice_no IS '发票编号';
COMMENT ON COLUMN contract_payment.invoice_url IS 'invoice附件地址';
COMMENT ON COLUMN contract_payment.payee_account IS 'payee account';
COMMENT ON COLUMN contract_payment.status IS '状态';
COMMENT ON COLUMN contract_payment.remark IS '备注';
COMMENT ON COLUMN contract_payment.created_at IS '创建时间';
COMMENT ON COLUMN contract_payment.updated_at IS '更新时间';
COMMENT ON COLUMN contract_payment.approval_status IS '审批状态';
COMMENT ON COLUMN contract_payment.finance_auditor_id IS '财务审核人';
COMMENT ON COLUMN contract_payment.finance_audit_date IS '财务审核日期';
COMMENT ON COLUMN contract_payment.invoice_type IS '发票类型';
COMMENT ON COLUMN contract_payment.tax_amount IS '税额';
COMMENT ON COLUMN contract_payment.voucher_no IS '财务凭证号';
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


-- ================================================================================
-- 4. 资产管理模块
-- ================================================================================
-- 4.1 设备档案主表
CREATE TABLE medical_device (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    -- 唯一编码
    device_code VARCHAR(20) UNIQUE NOT NULL,
    -- 基本信息
    device_name VARCHAR(200) NOT NULL,
    brand VARCHAR(100),
    model VARCHAR(100),
    serial_number VARCHAR(100),
    unit_id UUID REFERENCES unit_dict(id),
    category_id UUID REFERENCES medical_device_category(id),
    asset_category_id UUID REFERENCES asset_category(id),
    finance_category_id UUID REFERENCES finance_category(id),
    -- 来源信息
    manufacturer_id UUID REFERENCES manufacturer(id),
    supplier_id UUID REFERENCES supplier(id),
    country_of_origin VARCHAR(50),
    is_imported BOOLEAN,
    -- 财务信息
    original_value DECIMAL(15,2),
    net_value DECIMAL(15,2),
    depreciation_years INTEGER,
    monthly_depreciation DECIMAL(15,2),
    accumulated_depreciation DECIMAL(15,2) DEFAULT 0,
    financial_code VARCHAR(30),
    -- 位置信息
    campus_id UUID REFERENCES campus(id),
    building_id UUID REFERENCES building(id),
    dept_id UUID REFERENCES department(id),
    warehouse_id UUID REFERENCES warehouse(id),
    location_detail VARCHAR(200),
    location_floor VARCHAR(50),
    room_number VARCHAR(50),
    use_dept_head VARCHAR(100),
    -- 时间信息
    purchase_date DATE,
    acceptance_date DATE,
    enable_date DATE,
    warranty_end_date DATE,
    -- 状态信息
    device_status VARCHAR(20) DEFAULT 'normal',
    risk_level VARCHAR(20),
    is_life_support BOOLEAN DEFAULT FALSE,
    is_emergency BOOLEAN DEFAULT FALSE,
    is_metrology BOOLEAN DEFAULT FALSE,
    metrology_type_code VARCHAR(50),
    is_maintain_device BOOLEAN DEFAULT FALSE,
    is_inspection_device BOOLEAN DEFAULT FALSE,
    pinyin_code VARCHAR(50),
    -- 二维码标签
    qr_code_url VARCHAR(500),
    label_printed BOOLEAN DEFAULT FALSE,
    -- 附件
    manual_files JSONB,
    certificate_files JSONB,
    -- 其他
    remark TEXT,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID REFERENCES sys_user(id),
    updated_by UUID REFERENCES sys_user(id),
    contract_id UUID REFERENCES purchase_contract(id),
    extension_data JSONB NOT NULL DEFAULT '{}'::jsonb,
    specification VARCHAR(200),
    registration_no VARCHAR(100),
    production_date DATE,
    service_life_years INTEGER,
    calibration_period_days INTEGER,
    last_calibration_date DATE,
    next_calibration_date DATE,
    service_expiry_date DATE,
    service_expiry_basis VARCHAR(30),
    is_shared_device BOOLEAN DEFAULT FALSE,
    shared_fee_mode VARCHAR(20),
    shared_fee_time_unit VARCHAR(10),
    shared_fee_unit_price DECIMAL(12,2),
    is_pm_device BOOLEAN DEFAULT FALSE,
    standby_current_max_ma DECIMAL(10,2),
    standby_current_min_ma DECIMAL(10,2),
    -- AST-GAP-REVIEW-01 / G1：三甲标量（UDI/责任人/管理类别等）
    udi_di VARCHAR(100),
    udi_pi VARCHAR(100),
    asset_manager_user_id UUID,
    asset_manager_name VARCHAR(100),
    clinical_owner_user_id UUID,
    clinical_owner_name VARCHAR(100),
    eq_class VARCHAR(20),
    criticality VARCHAR(20),
    depreciation_method VARCHAR(40),
    acquisition_mode VARCHAR(40),
    ip_address VARCHAR(64),
    mac_address VARCHAR(64),
    gs1_gtin VARCHAR(32),
    lot_no VARCHAR(64),
    energy_class VARCHAR(20),
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE medical_device IS '设备档案主表';
COMMENT ON COLUMN medical_device.id IS '主键';
COMMENT ON COLUMN medical_device.device_code IS '设备编码';
COMMENT ON COLUMN medical_device.device_name IS '设备名称';
COMMENT ON COLUMN medical_device.brand IS '品牌';
COMMENT ON COLUMN medical_device.model IS '型号';
COMMENT ON COLUMN medical_device.serial_number IS '出厂序列号';
COMMENT ON COLUMN medical_device.unit_id IS '计量单位（unit_dict）';
COMMENT ON COLUMN medical_device.category_id IS '设备分类(68)';
COMMENT ON COLUMN medical_device.manufacturer_id IS '生产厂商';
COMMENT ON COLUMN medical_device.supplier_id IS '供应商';
COMMENT ON COLUMN medical_device.country_of_origin IS '原产国';
COMMENT ON COLUMN medical_device.is_imported IS '是否进口设备';
COMMENT ON COLUMN medical_device.original_value IS '原值';
COMMENT ON COLUMN medical_device.net_value IS '净值';
COMMENT ON COLUMN medical_device.depreciation_years IS '折旧年限';
COMMENT ON COLUMN medical_device.monthly_depreciation IS '月折旧额';
COMMENT ON COLUMN medical_device.accumulated_depreciation IS '累计折旧';
COMMENT ON COLUMN medical_device.financial_code IS '财务编码';
COMMENT ON COLUMN medical_device.campus_id IS '所属院区';
COMMENT ON COLUMN medical_device.building_id IS '所属建筑物';
COMMENT ON COLUMN medical_device.dept_id IS '所属科室';
COMMENT ON COLUMN medical_device.location_detail IS '详细位置';
COMMENT ON COLUMN medical_device.location_floor IS '楼层';
COMMENT ON COLUMN medical_device.room_number IS '房间号';
COMMENT ON COLUMN medical_device.use_dept_head IS '使用科室负责人';
COMMENT ON COLUMN medical_device.purchase_date IS '采购日期';
COMMENT ON COLUMN medical_device.acceptance_date IS '验收日期';
COMMENT ON COLUMN medical_device.enable_date IS '启用日期';
COMMENT ON COLUMN medical_device.warranty_end_date IS '保修截止日期';
COMMENT ON COLUMN medical_device.device_status IS '设备运行状态';
COMMENT ON COLUMN medical_device.risk_level IS '风险等级';
COMMENT ON COLUMN medical_device.is_life_support IS '是否生命支持设备';
COMMENT ON COLUMN medical_device.is_emergency IS '是否应急设备';
COMMENT ON COLUMN medical_device.qr_code_url IS '二维码地址';
COMMENT ON COLUMN medical_device.label_printed IS '是否已打印标签';
COMMENT ON COLUMN medical_device.manual_files IS '说明书附件JSON';
COMMENT ON COLUMN medical_device.certificate_files IS '证书附件JSON';
COMMENT ON COLUMN medical_device.remark IS '备注';
COMMENT ON COLUMN medical_device.is_active IS '是否启用';
COMMENT ON COLUMN medical_device.created_at IS '创建时间';
COMMENT ON COLUMN medical_device.updated_at IS '更新时间';
COMMENT ON COLUMN medical_device.created_by IS '制单人';
COMMENT ON COLUMN medical_device.updated_by IS '最后修改人';
COMMENT ON COLUMN medical_device.contract_id IS '采购合同';
COMMENT ON COLUMN medical_device.extension_data IS '扩展字段JSON（未建模列）';
COMMENT ON COLUMN medical_device.specification IS '规格型号';
COMMENT ON COLUMN medical_device.registration_no IS '医疗器械注册证号';
COMMENT ON COLUMN medical_device.production_date IS '生产日期';
COMMENT ON COLUMN medical_device.service_life_years IS '设计使用年限（年）';
COMMENT ON COLUMN medical_device.calibration_period_days IS '计量检定周期（天）';
COMMENT ON COLUMN medical_device.last_calibration_date IS '上次检定日期';
COMMENT ON COLUMN medical_device.next_calibration_date IS '下次检定日期';
COMMENT ON COLUMN medical_device.service_expiry_date IS '使用年限到期日';
COMMENT ON COLUMN medical_device.service_expiry_basis IS 'AST-EXP-01：使用到期推算锚点 enable/production/acceptance/purchase/created';
COMMENT ON COLUMN medical_device.is_shared_device IS '是否公用设备';
COMMENT ON COLUMN medical_device.is_pm_device IS '是否预防性维护设备';
COMMENT ON COLUMN medical_device.standby_current_max_ma IS '待机电流上限(mA)';
COMMENT ON COLUMN medical_device.standby_current_min_ma IS '待机电流下限(mA)';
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

-- 4.2 设备附属低值品表
CREATE TABLE device_accessory (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID REFERENCES medical_device(id) ON DELETE CASCADE,
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    accessory_name VARCHAR(200) NOT NULL,
    accessory_code VARCHAR(50),
    quantity INTEGER DEFAULT 1,
    unit_price DECIMAL(10,2),
    purchase_date DATE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE device_accessory IS '设备附属低值品表';
COMMENT ON COLUMN device_accessory.id IS '主键';
COMMENT ON COLUMN device_accessory.device_id IS '关联设备';
COMMENT ON COLUMN device_accessory.device_code IS '设备编码快照（W.6）';
COMMENT ON COLUMN device_accessory.device_name IS '设备名称快照（W.6）';
COMMENT ON COLUMN device_accessory.accessory_name IS '附属品名称';
COMMENT ON COLUMN device_accessory.accessory_code IS '附属品编码';
COMMENT ON COLUMN device_accessory.quantity IS '数量';
COMMENT ON COLUMN device_accessory.unit_price IS '单价';
COMMENT ON COLUMN device_accessory.purchase_date IS '采购日期';
COMMENT ON COLUMN device_accessory.remark IS '备注';
COMMENT ON COLUMN device_accessory.created_at IS '创建时间';

-- 4.3 设备入库记录表
CREATE TABLE device_entry (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    entry_no VARCHAR(30) UNIQUE NOT NULL,
    contract_id UUID REFERENCES purchase_contract(id),
    entry_date DATE NOT NULL,
    entry_type VARCHAR(20) DEFAULT 'purchase',
    operator_id UUID REFERENCES sys_user(id),
    operator_name VARCHAR(100),
    quality_check_passed BOOLEAN,
    quality_checker_id UUID REFERENCES sys_user(id),
    quality_check_date DATE,
    quality_check_report_url VARCHAR(500),
    installation_completed BOOLEAN,
    installer_id UUID,
    installation_date DATE,
    installation_report_url VARCHAR(500),
    status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    supplier_id UUID REFERENCES supplier(id),
    acceptance_id UUID,
    project_id UUID REFERENCES purchase_project(id),
    plan_id UUID REFERENCES purchase_plan(id),
    trace_no VARCHAR(60),
    business_chain_no VARCHAR(40),
    warehouse_id UUID REFERENCES warehouse(id),
    invoice_amount DECIMAL(15,2),
    invoice_no VARCHAR(50),
    approval_status VARCHAR(20) DEFAULT 'draft',
    approved_by UUID REFERENCES sys_user(id),
    approved_by_name VARCHAR(100),
    approved_at DATE
);
COMMENT ON TABLE device_entry IS '设备入库记录表';
COMMENT ON COLUMN device_entry.id IS '主键';
COMMENT ON COLUMN device_entry.entry_no IS '入库编号';
COMMENT ON COLUMN device_entry.contract_id IS '采购合同';
COMMENT ON COLUMN device_entry.entry_date IS 'entry日期';
COMMENT ON COLUMN device_entry.entry_type IS 'entry type';
COMMENT ON COLUMN device_entry.operator_id IS '关联操作人';
COMMENT ON COLUMN device_entry.quality_check_passed IS 'quality check passed';
COMMENT ON COLUMN device_entry.quality_checker_id IS '关联qualitychecker';
COMMENT ON COLUMN device_entry.quality_check_date IS 'qualitycheck日期';
COMMENT ON COLUMN device_entry.quality_check_report_url IS 'qualitycheckreport附件地址';
COMMENT ON COLUMN device_entry.installation_completed IS 'installation completed';
COMMENT ON COLUMN device_entry.installer_id IS '关联安装人';
COMMENT ON COLUMN device_entry.installation_date IS 'installation日期';
COMMENT ON COLUMN device_entry.installation_report_url IS 'installationreport附件地址';
COMMENT ON COLUMN device_entry.status IS '状态';
COMMENT ON COLUMN device_entry.remark IS '备注';
COMMENT ON COLUMN device_entry.created_at IS '创建时间';
COMMENT ON COLUMN device_entry.updated_at IS '更新时间';
COMMENT ON COLUMN device_entry.supplier_id IS '供应商';
COMMENT ON COLUMN device_entry.acceptance_id IS '安装验收单';
COMMENT ON COLUMN device_entry.project_id IS '采购项目';
COMMENT ON COLUMN device_entry.plan_id IS '采购计划';
COMMENT ON COLUMN device_entry.trace_no IS '入库追溯编号';
COMMENT ON COLUMN device_entry.business_chain_no IS '采购业务链编号（计划→入库追溯）';
COMMENT ON COLUMN device_entry.warehouse_id IS '仓库';
COMMENT ON COLUMN device_entry.invoice_amount IS '发票金额';
COMMENT ON COLUMN device_entry.invoice_no IS '发票号';
COMMENT ON COLUMN device_entry.approval_status IS '审核状态';
COMMENT ON COLUMN device_entry.approved_by IS '审核人';
COMMENT ON COLUMN device_entry.approved_by_name IS '审核人姓名';
COMMENT ON COLUMN device_entry.approved_at IS '审核日期';
COMMENT ON COLUMN device_entry.operator_name IS '经办人姓名快照（W.5）';


-- 4.4 设备入库明细表
CREATE TABLE device_entry_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    entry_id UUID REFERENCES device_entry(id) ON DELETE CASCADE,
    device_id UUID REFERENCES medical_device(id),
    device_name VARCHAR(200) NOT NULL,
    brand VARCHAR(100),
    model VARCHAR(100),
    specification VARCHAR(200),
    unit VARCHAR(50),
    serial_number VARCHAR(100),
    quantity INTEGER DEFAULT 1,
    unit_price DECIMAL(15,2),
    total_price DECIMAL(15,2),
    dept_id UUID REFERENCES department(id),
    manufacturer_id UUID REFERENCES manufacturer(id),
    manufacturer_name VARCHAR(200),
    factory_code VARCHAR(100),
    financial_code VARCHAR(50),
    depreciation_years INTEGER,
    production_date DATE,
    warranty_period VARCHAR(100),
    purchase_method VARCHAR(50),
    storage_location VARCHAR(200),
    category_id UUID REFERENCES medical_device_category(id),
    finance_category_id UUID REFERENCES finance_category(id),
    asset_category_id UUID REFERENCES asset_category(id),
    is_accepted BOOLEAN DEFAULT FALSE,
    accepted_device_id UUID,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE device_entry_item IS '设备入库明细表';
COMMENT ON COLUMN device_entry_item.id IS '主键';
COMMENT ON COLUMN device_entry_item.entry_id IS '关联入库';
COMMENT ON COLUMN device_entry_item.device_id IS '关联设备';
COMMENT ON COLUMN device_entry_item.device_name IS '设备名称';
COMMENT ON COLUMN device_entry_item.brand IS '品牌';
COMMENT ON COLUMN device_entry_item.model IS '型号';
COMMENT ON COLUMN device_entry_item.specification IS '规格型号';
COMMENT ON COLUMN device_entry_item.unit IS '单位';
COMMENT ON COLUMN device_entry_item.serial_number IS '批次(序列号)';
COMMENT ON COLUMN device_entry_item.quantity IS '数量';
COMMENT ON COLUMN device_entry_item.unit_price IS '单价';
COMMENT ON COLUMN device_entry_item.total_price IS '合计金额';
COMMENT ON COLUMN device_entry_item.dept_id IS '申请科室';
COMMENT ON COLUMN device_entry_item.manufacturer_id IS '生产厂家';
COMMENT ON COLUMN device_entry_item.manufacturer_name IS '生产厂家名称';
COMMENT ON COLUMN device_entry_item.factory_code IS '出厂编码';
COMMENT ON COLUMN device_entry_item.financial_code IS '财务编码';
COMMENT ON COLUMN device_entry_item.depreciation_years IS '折旧年限';
COMMENT ON COLUMN device_entry_item.production_date IS '出厂日期';
COMMENT ON COLUMN device_entry_item.warranty_period IS '保修期限';
COMMENT ON COLUMN device_entry_item.purchase_method IS '采购方式';
COMMENT ON COLUMN device_entry_item.storage_location IS '存放地点';
COMMENT ON COLUMN device_entry_item.category_id IS '设备分类';
COMMENT ON COLUMN device_entry_item.finance_category_id IS '财务分类';
COMMENT ON COLUMN device_entry_item.asset_category_id IS '资产分类';
COMMENT ON COLUMN device_entry_item.is_accepted IS '是否accepted';
COMMENT ON COLUMN device_entry_item.accepted_device_id IS '关联accepteddevice';
COMMENT ON COLUMN device_entry_item.created_at IS '创建时间';

-- 4.5 资产流转记录表
CREATE TABLE asset_transfer (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    transfer_no VARCHAR(30) UNIQUE NOT NULL,
    transfer_type VARCHAR(20) NOT NULL,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    from_dept_id UUID REFERENCES department(id),
    to_dept_id UUID REFERENCES department(id),
    from_campus_id UUID REFERENCES campus(id),
    to_campus_id UUID REFERENCES campus(id),
    from_warehouse_id UUID REFERENCES warehouse(id),
    to_warehouse_id UUID REFERENCES warehouse(id),
    applicant_id UUID REFERENCES sys_user(id),
    applicant_name VARCHAR(100),
    approver_id UUID REFERENCES sys_user(id),
    approved_at TIMESTAMP WITH TIME ZONE,
    transfer_date DATE,
    reason TEXT,
    status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    deleted_by_name VARCHAR(100),
    approval_status VARCHAR(20)
);
COMMENT ON TABLE asset_transfer IS '资产流转记录表';
COMMENT ON COLUMN asset_transfer.id IS '主键';
COMMENT ON COLUMN asset_transfer.transfer_no IS '流转编号';
COMMENT ON COLUMN asset_transfer.transfer_type IS 'transfer type';
COMMENT ON COLUMN asset_transfer.device_id IS '关联设备';
COMMENT ON COLUMN asset_transfer.device_code IS '设备编码快照（W.6）';
COMMENT ON COLUMN asset_transfer.device_name IS '设备名称快照（W.6）';
COMMENT ON COLUMN asset_transfer.from_dept_id IS '关联fromdept';
COMMENT ON COLUMN asset_transfer.to_dept_id IS '关联todept';
COMMENT ON COLUMN asset_transfer.from_campus_id IS '关联fromcampus';
COMMENT ON COLUMN asset_transfer.to_campus_id IS '关联tocampus';
COMMENT ON COLUMN asset_transfer.applicant_id IS '关联申请人';
COMMENT ON COLUMN asset_transfer.applicant_name IS '申请人姓名快照（W.5）';
COMMENT ON COLUMN asset_transfer.approver_id IS '关联审批人';
COMMENT ON COLUMN asset_transfer.approved_at IS '审核时间';
COMMENT ON COLUMN asset_transfer.transfer_date IS 'transfer日期';
COMMENT ON COLUMN asset_transfer.reason IS 'reason';
COMMENT ON COLUMN asset_transfer.status IS '状态';
COMMENT ON COLUMN asset_transfer.remark IS '备注';
COMMENT ON COLUMN asset_transfer.created_at IS '创建时间';
COMMENT ON COLUMN asset_transfer.updated_at IS '更新时间';
COMMENT ON COLUMN asset_transfer.created_by_name IS '制单人姓名快照（W.5）';
COMMENT ON COLUMN asset_transfer.approval_status IS '审批状态';

-- 4.6 资产盘点表
CREATE TABLE inventory_check (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    check_no VARCHAR(30) UNIQUE NOT NULL,
    check_name VARCHAR(200),
    check_year INTEGER,
    check_type VARCHAR(20) DEFAULT 'annual',
    campus_id UUID REFERENCES campus(id),
    dept_id UUID REFERENCES department(id),
    warehouse_id UUID REFERENCES warehouse(id),
    start_date DATE,
    end_date DATE,
    actual_start_at TIMESTAMP WITH TIME ZONE,
    actual_end_at TIMESTAMP WITH TIME ZONE,
    checker_id UUID REFERENCES sys_user(id),
    checker_name VARCHAR(100),
    supervisor_id UUID REFERENCES sys_user(id),
    supervisor_name VARCHAR(100),
    total_count INTEGER,
    checked_count INTEGER DEFAULT 0,
    matched_count INTEGER DEFAULT 0,
    mismatch_count INTEGER DEFAULT 0,
    missing_count INTEGER DEFAULT 0,
    status VARCHAR(20) DEFAULT 'planning',
    audit_status VARCHAR(20) DEFAULT 'pending',
    report_url VARCHAR(500),
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID REFERENCES sys_user(id),
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    deleted_by_name VARCHAR(100),
    approved_by UUID REFERENCES sys_user(id),
    approved_by_name VARCHAR(100),
    approved_at TIMESTAMP WITH TIME ZONE
);
COMMENT ON TABLE inventory_check IS '资产盘点表';
COMMENT ON COLUMN inventory_check.id IS '主键';
COMMENT ON COLUMN inventory_check.check_no IS '盘点单号';
COMMENT ON COLUMN inventory_check.check_name IS '盘点名称';
COMMENT ON COLUMN inventory_check.check_year IS '盘点年度';
COMMENT ON COLUMN inventory_check.check_type IS '盘点类型';
COMMENT ON COLUMN inventory_check.campus_id IS '所属院区';
COMMENT ON COLUMN inventory_check.dept_id IS '所属科室';
COMMENT ON COLUMN inventory_check.start_date IS '开始日期';
COMMENT ON COLUMN inventory_check.end_date IS '结束日期';
COMMENT ON COLUMN inventory_check.actual_start_at IS '实际开始时间';
COMMENT ON COLUMN inventory_check.actual_end_at IS '实际结束时间';
COMMENT ON COLUMN inventory_check.checker_id IS '盘点人';
COMMENT ON COLUMN inventory_check.checker_name IS '盘点人姓名快照（W.5）';
COMMENT ON COLUMN inventory_check.supervisor_id IS '监盘人';
COMMENT ON COLUMN inventory_check.supervisor_name IS '监盘人姓名快照（W.5）';
COMMENT ON COLUMN inventory_check.total_count IS '应盘数量';
COMMENT ON COLUMN inventory_check.checked_count IS '已盘数量';
COMMENT ON COLUMN inventory_check.matched_count IS '盘实相符数量';
COMMENT ON COLUMN inventory_check.mismatch_count IS '盘实不符数量';
COMMENT ON COLUMN inventory_check.missing_count IS '盘亏数量';
COMMENT ON COLUMN inventory_check.status IS '状态';
COMMENT ON COLUMN inventory_check.audit_status IS '审核状态';
COMMENT ON COLUMN inventory_check.report_url IS '报告附件URL';
COMMENT ON COLUMN inventory_check.remark IS '备注';
COMMENT ON COLUMN inventory_check.created_at IS '创建时间';
COMMENT ON COLUMN inventory_check.updated_at IS '更新时间';
COMMENT ON COLUMN inventory_check.created_by IS '制单人';
COMMENT ON COLUMN inventory_check.created_by_name IS '制单人姓名快照（W.5）';
COMMENT ON COLUMN inventory_check.approved_by IS '审核人';
COMMENT ON COLUMN inventory_check.approved_at IS '审核时间';
COMMENT ON COLUMN inventory_check.approved_by_name IS '审核人姓名快照（W.5）';


-- 4.7 资产盘点明细表
CREATE TABLE inventory_check_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    check_id UUID REFERENCES inventory_check(id) ON DELETE CASCADE,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    expected_location VARCHAR(200),
    actual_location VARCHAR(200),
    is_found BOOLEAN,
    is_matched BOOLEAN,
    need_reprint_label BOOLEAN NOT NULL DEFAULT FALSE,
    label_printed BOOLEAN NOT NULL DEFAULT FALSE,
    label_print_count INT NOT NULL DEFAULT 0,
    condition_status VARCHAR(20),
    check_date TIMESTAMP WITH TIME ZONE,
    checker_id UUID REFERENCES sys_user(id),
    checker_name VARCHAR(100),
    photos JSONB,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    deleted_by_name VARCHAR(100)
);
COMMENT ON TABLE inventory_check_item IS '资产盘点明细表';
COMMENT ON COLUMN inventory_check_item.id IS '主键';
COMMENT ON COLUMN inventory_check_item.check_id IS '所属盘点单';
COMMENT ON COLUMN inventory_check_item.device_id IS '关联设备';
COMMENT ON COLUMN inventory_check_item.device_code IS '设备编码';
COMMENT ON COLUMN inventory_check_item.device_name IS '设备名称';
COMMENT ON COLUMN inventory_check_item.expected_location IS '账面位置';
COMMENT ON COLUMN inventory_check_item.actual_location IS '实际位置';
COMMENT ON COLUMN inventory_check_item.is_found IS '是否找到设备';
COMMENT ON COLUMN inventory_check_item.is_matched IS '是否盘实相符';
COMMENT ON COLUMN inventory_check_item.need_reprint_label IS '是否需补打标签';
COMMENT ON COLUMN inventory_check_item.label_printed IS '本明细是否已打印过标签';
COMMENT ON COLUMN inventory_check_item.label_print_count IS '本明细标签打印次数';
COMMENT ON COLUMN inventory_check_item.condition_status IS '设备状况';
COMMENT ON COLUMN inventory_check_item.check_date IS '盘点/巡检日期';
COMMENT ON COLUMN inventory_check_item.checker_id IS '盘点人';
COMMENT ON COLUMN inventory_check_item.checker_name IS '盘点人姓名快照（W.5）';
COMMENT ON COLUMN inventory_check_item.photos IS '现场照片JSON';
COMMENT ON COLUMN inventory_check_item.remark IS '备注';
COMMENT ON COLUMN inventory_check_item.created_at IS '创建时间';

-- 4.8 设备报废表
CREATE TABLE device_scrap (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    scrap_no VARCHAR(30) UNIQUE NOT NULL,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    scrap_reason TEXT NOT NULL,
    scrap_type VARCHAR(20),
    applicant_id UUID REFERENCES sys_user(id),
    application_date DATE,
    evaluator_id UUID REFERENCES sys_user(id),
    evaluation_result TEXT,
    residual_value DECIMAL(15,2),
    approver_id UUID REFERENCES sys_user(id),
    approved_at TIMESTAMP WITH TIME ZONE,
    scrap_date DATE,
    disposal_method VARCHAR(50),
    disposal_destination VARCHAR(200),
    disposal_proof_url VARCHAR(500),
    disposal_date DATE,
    status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    approval_status VARCHAR(20),
    applicant_name VARCHAR(100),
    evaluator_name VARCHAR(100),
    approver_name VARCHAR(100),
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    deleted_by_name VARCHAR(100)
);
COMMENT ON TABLE device_scrap IS '设备报废表';
COMMENT ON COLUMN device_scrap.id IS '主键';
COMMENT ON COLUMN device_scrap.scrap_no IS '报废编号';
COMMENT ON COLUMN device_scrap.device_id IS '关联设备（首台快照；明细见 device_scrap_item）';
COMMENT ON COLUMN device_scrap.device_code IS '设备编码';
COMMENT ON COLUMN device_scrap.device_name IS '设备名称';

-- 4.8.1 设备报废明细（WH-UI-35 一单多设备）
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
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    deleted_by_name VARCHAR(100),
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID,
    row_version INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS idx_device_scrap_item_scrap ON device_scrap_item(scrap_id);
CREATE INDEX IF NOT EXISTS idx_device_scrap_item_device ON device_scrap_item(device_id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_scrap_item_device_alive
    ON device_scrap_item (scrap_id, device_id)
    WHERE COALESCE(is_deleted, 0) = 0 AND device_id IS NOT NULL;
COMMENT ON INDEX uk_scrap_item_device_alive IS '唯一：报废明细未删行(scrap_id,device_id)';
COMMENT ON TABLE device_scrap_item IS '设备报废明细';
COMMENT ON COLUMN device_scrap_item.scrap_id IS '报废主单';
COMMENT ON COLUMN device_scrap_item.scrap_no IS '报废单号快照';
COMMENT ON COLUMN device_scrap_item.device_id IS '台账设备';
COMMENT ON COLUMN device_scrap_item.device_code IS '设备编码快照';
COMMENT ON COLUMN device_scrap_item.device_name IS '设备名称快照';
COMMENT ON COLUMN device_scrap.scrap_reason IS 'scrap reason';
COMMENT ON COLUMN device_scrap.scrap_type IS 'scrap type';
COMMENT ON COLUMN device_scrap.applicant_id IS '关联申请人';
COMMENT ON COLUMN device_scrap.application_date IS 'application日期';
COMMENT ON COLUMN device_scrap.evaluator_id IS '关联evaluator';
COMMENT ON COLUMN device_scrap.evaluation_result IS 'evaluation result';
COMMENT ON COLUMN device_scrap.residual_value IS 'residual value';
COMMENT ON COLUMN device_scrap.approver_id IS '关联审批人';
COMMENT ON COLUMN device_scrap.approved_at IS '审核时间';
COMMENT ON COLUMN device_scrap.scrap_date IS 'scrap日期';
COMMENT ON COLUMN device_scrap.disposal_method IS 'disposal method';
COMMENT ON COLUMN device_scrap.disposal_destination IS '处置去向（单位/渠道说明）';
COMMENT ON COLUMN device_scrap.disposal_proof_url IS '处置证明附件URL';
COMMENT ON COLUMN device_scrap.disposal_date IS 'disposal日期';
COMMENT ON COLUMN device_scrap.status IS '状态';
COMMENT ON COLUMN device_scrap.remark IS '备注';
COMMENT ON COLUMN device_scrap.created_at IS '创建时间';
COMMENT ON COLUMN device_scrap.updated_at IS '更新时间';
COMMENT ON COLUMN device_scrap.approval_status IS '审批状态';
COMMENT ON COLUMN device_scrap.applicant_name IS '申请人姓名快照（W.5）';
COMMENT ON COLUMN device_scrap.evaluator_name IS '评估人姓名快照（W.5）';
COMMENT ON COLUMN device_scrap.approver_name IS '审批人姓名快照（W.5）';
COMMENT ON COLUMN device_scrap.created_by_name IS '制单人姓名快照（W.5）';
COMMENT ON COLUMN device_scrap.updated_by_name IS '最后修改人姓名快照（W.5）';
COMMENT ON COLUMN device_scrap.deleted_by_name IS '删除人姓名快照（W.5）';

-- 4.x 资产标签打印记录（附录 P）
CREATE TABLE device_label_print_log (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(20) NOT NULL,
    device_name VARCHAR(200),
    printed_by UUID REFERENCES sys_user(id),
    printed_by_name VARCHAR(100),
    printed_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    template_code VARCHAR(50) DEFAULT 'default',
    biz_type VARCHAR(50),
    biz_id UUID,
    biz_no VARCHAR(50),
    biz_item_id UUID,
    create_channel VARCHAR(20),
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE device_label_print_log IS '资产标签打印记录（统一流水，可挂业务上下文）';
COMMENT ON COLUMN device_label_print_log.device_code IS '打印时设备编码快照（二维码载荷）';
COMMENT ON COLUMN device_label_print_log.printed_by_name IS '打印人姓名快照';
COMMENT ON COLUMN device_label_print_log.biz_type IS '业务类型：device / inventory_check 等';
COMMENT ON COLUMN device_label_print_log.biz_id IS '业务主单ID';
COMMENT ON COLUMN device_label_print_log.biz_no IS '业务单号快照';
COMMENT ON COLUMN device_label_print_log.biz_item_id IS '业务明细ID';
COMMENT ON COLUMN device_label_print_log.create_channel IS '打印途径：web/app/mp（MOB-CHANNEL-03）';

-- ================================================================================
-- 5. 维修管理模块
-- ================================================================================
-- 5.1 故障类型字典表
CREATE TABLE fault_type_dict (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    fault_code VARCHAR(20) UNIQUE NOT NULL,
    fault_name VARCHAR(100) NOT NULL,
    parent_id UUID REFERENCES fault_type_dict(id),
    level INTEGER,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE fault_type_dict IS '故障类型字典表';
COMMENT ON COLUMN fault_type_dict.id IS '主键';
COMMENT ON COLUMN fault_type_dict.fault_code IS 'fault编码';
COMMENT ON COLUMN fault_type_dict.fault_name IS 'fault名称';
COMMENT ON COLUMN fault_type_dict.parent_id IS '关联上级';
COMMENT ON COLUMN fault_type_dict.level IS '层级';
COMMENT ON COLUMN fault_type_dict.is_active IS '是否启用';
COMMENT ON COLUMN fault_type_dict.created_at IS '创建时间';

-- 5.2 工程师表
CREATE TABLE engineer (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID REFERENCES sys_user(id),
    engineer_no VARCHAR(20) UNIQUE NOT NULL,
    real_name VARCHAR(50) NOT NULL,
    specialty VARCHAR(100),
    skill_levels JSONB,
    phone VARCHAR(20),
    email VARCHAR(100),
    is_on_duty BOOLEAN DEFAULT TRUE,
    workload_score DECIMAL(5,2) DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE engineer IS '工程师表';
COMMENT ON COLUMN engineer.id IS '主键';
COMMENT ON COLUMN engineer.user_id IS '关联用户';
COMMENT ON COLUMN engineer.engineer_no IS '工程师编号';
COMMENT ON COLUMN engineer.real_name IS '真实姓名';
COMMENT ON COLUMN engineer.specialty IS 'specialty';
COMMENT ON COLUMN engineer.skill_levels IS 'skill levels';
COMMENT ON COLUMN engineer.phone IS '手机号';
COMMENT ON COLUMN engineer.email IS '电子邮箱';
COMMENT ON COLUMN engineer.is_on_duty IS '是否onduty';
COMMENT ON COLUMN engineer.workload_score IS 'workload score';
COMMENT ON COLUMN engineer.created_at IS '创建时间';
COMMENT ON COLUMN engineer.updated_at IS '更新时间';

-- 5.3 维修工单表
CREATE TABLE repair_workorder (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    wo_no VARCHAR(30) UNIQUE NOT NULL,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    reporter_id UUID REFERENCES sys_user(id),
    report_dept_id UUID REFERENCES department(id),
    report_method VARCHAR(20),
    report_time TIMESTAMP WITH TIME ZONE NOT NULL,
    fault_description TEXT NOT NULL,
    fault_photos JSONB,
    urgency_level VARCHAR(20) DEFAULT 'normal',
    fault_type_id UUID REFERENCES fault_type_dict(id),
    fault_category VARCHAR(50),
    assigned_user_id UUID REFERENCES sys_user(id),
    assigned_at TIMESTAMP WITH TIME ZONE,
    assigner_id UUID REFERENCES sys_user(id),
    response_time TIMESTAMP WITH TIME ZONE,
    arrival_time TIMESTAMP WITH TIME ZONE,
    repair_type VARCHAR(20),
    repair_start_time TIMESTAMP WITH TIME ZONE,
    repair_end_time TIMESTAMP WITH TIME ZONE,
    repair_duration_hours DECIMAL(10,2),
    downtime_hours DECIMAL(10,2),
    solution_description TEXT,
    spare_parts_used JSONB,
    labor_cost DECIMAL(10,2) DEFAULT 0,
    parts_cost DECIMAL(10,2) DEFAULT 0,
    total_cost DECIMAL(10,2) DEFAULT 0,
    invoice_no VARCHAR(50),
    invoice_url VARCHAR(500),
    verifier_id UUID REFERENCES sys_user(id),
    verify_time TIMESTAMP WITH TIME ZONE,
    verify_result VARCHAR(20),
    verify_comment TEXT,
    satisfaction_rating INTEGER,
    satisfaction_comment TEXT,
    status VARCHAR(20) DEFAULT 'reported',
    repair_sub_status VARCHAR(30),
    dispatch_started_at TIMESTAMP WITH TIME ZONE,
    accepted_at TIMESTAMP WITH TIME ZONE,
    closed_at TIMESTAMP WITH TIME ZONE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE repair_workorder IS '维修工单表';
COMMENT ON COLUMN repair_workorder.id IS '主键';
COMMENT ON COLUMN repair_workorder.wo_no IS '工单编号';
COMMENT ON COLUMN repair_workorder.device_id IS '关联设备';
COMMENT ON COLUMN repair_workorder.device_code IS '设备编码';
COMMENT ON COLUMN repair_workorder.device_name IS '设备名称';
COMMENT ON COLUMN repair_workorder.reporter_id IS '关联reporter';
COMMENT ON COLUMN repair_workorder.report_dept_id IS '关联reportdept';
COMMENT ON COLUMN repair_workorder.report_method IS 'report method';
COMMENT ON COLUMN repair_workorder.report_time IS '报修时间';
COMMENT ON COLUMN repair_workorder.fault_description IS 'fault description';
COMMENT ON COLUMN repair_workorder.fault_photos IS 'fault photos';
COMMENT ON COLUMN repair_workorder.urgency_level IS 'urgency level';
COMMENT ON COLUMN repair_workorder.fault_type_id IS '关联faulttype';
COMMENT ON COLUMN repair_workorder.fault_category IS 'fault category';
COMMENT ON COLUMN repair_workorder.assigned_user_id IS '指派维修负责人';
COMMENT ON COLUMN repair_workorder.assigned_at IS 'assigned时间';
COMMENT ON COLUMN repair_workorder.assigner_id IS '关联assigner';
COMMENT ON COLUMN repair_workorder.response_time IS 'response time';
COMMENT ON COLUMN repair_workorder.arrival_time IS 'arrival time';
COMMENT ON COLUMN repair_workorder.repair_type IS 'repair type';
COMMENT ON COLUMN repair_workorder.repair_start_time IS 'repair start time';
COMMENT ON COLUMN repair_workorder.repair_end_time IS 'repair end time';
COMMENT ON COLUMN repair_workorder.repair_duration_hours IS 'repair duration hours';
COMMENT ON COLUMN repair_workorder.downtime_hours IS 'downtime hours';
COMMENT ON COLUMN repair_workorder.solution_description IS 'solution description';
COMMENT ON COLUMN repair_workorder.spare_parts_used IS 'spare parts used';
COMMENT ON COLUMN repair_workorder.labor_cost IS 'labor cost';
COMMENT ON COLUMN repair_workorder.parts_cost IS 'parts cost';
COMMENT ON COLUMN repair_workorder.total_cost IS 'total cost';
COMMENT ON COLUMN repair_workorder.invoice_no IS '发票编号';
COMMENT ON COLUMN repair_workorder.invoice_url IS 'invoice附件地址';
COMMENT ON COLUMN repair_workorder.verifier_id IS '关联verifier';
COMMENT ON COLUMN repair_workorder.verify_time IS 'verify time';
COMMENT ON COLUMN repair_workorder.verify_result IS 'verify result';
COMMENT ON COLUMN repair_workorder.verify_comment IS 'verify comment';
COMMENT ON COLUMN repair_workorder.satisfaction_rating IS 'satisfaction rating';
COMMENT ON COLUMN repair_workorder.satisfaction_comment IS 'satisfaction comment';
COMMENT ON COLUMN repair_workorder.status IS '状态';
COMMENT ON COLUMN repair_workorder.repair_sub_status IS '维修子状态（仅 repairing 时有效）';
COMMENT ON COLUMN repair_workorder.dispatch_started_at IS '开始派单时间';
COMMENT ON COLUMN repair_workorder.accepted_at IS '工程师接单时间';
COMMENT ON COLUMN repair_workorder.closed_at IS '工单关闭时间';
COMMENT ON COLUMN repair_workorder.remark IS '备注';
COMMENT ON COLUMN repair_workorder.created_at IS '创建时间';
COMMENT ON COLUMN repair_workorder.updated_at IS '更新时间';

-- 5.3.1 维修工单事件流水（时间轴）
CREATE TABLE repair_workorder_event (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    workorder_id UUID NOT NULL REFERENCES repair_workorder(id) ON DELETE CASCADE,
    event_type VARCHAR(40) NOT NULL,
    from_status VARCHAR(30),
    to_status VARCHAR(30),
    from_sub_status VARCHAR(30),
    to_sub_status VARCHAR(30),
    operator_id UUID,
    user_id UUID,
    from_user_id UUID,
    to_user_id UUID,
    remark TEXT,
    extra_json JSONB,
    device_id UUID,
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE repair_workorder_event IS '维修工单事件流水（时间轴）';
COMMENT ON COLUMN repair_workorder_event.id IS '主键';
COMMENT ON COLUMN repair_workorder_event.workorder_id IS '关联维修工单';
COMMENT ON COLUMN repair_workorder_event.event_type IS '事件类型';
COMMENT ON COLUMN repair_workorder_event.from_status IS '变更前主状态';
COMMENT ON COLUMN repair_workorder_event.to_status IS '变更后主状态';
COMMENT ON COLUMN repair_workorder_event.from_sub_status IS '变更前子状态';
COMMENT ON COLUMN repair_workorder_event.to_sub_status IS '变更后子状态';
COMMENT ON COLUMN repair_workorder_event.operator_id IS '操作人';
COMMENT ON COLUMN repair_workorder_event.user_id IS '相关维修负责人';
COMMENT ON COLUMN repair_workorder_event.from_user_id IS '转派前负责人';
COMMENT ON COLUMN repair_workorder_event.to_user_id IS '转派后负责人';
COMMENT ON COLUMN repair_workorder_event.remark IS '备注';
COMMENT ON COLUMN repair_workorder_event.extra_json IS '扩展JSON';
COMMENT ON COLUMN repair_workorder_event.created_at IS '事件时间';

-- 5.3.2 维修工单流程业务记录（派工/接单/转派/维修/验收等操作明细，主单仅维护状态）
CREATE TABLE repair_workorder_process (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    workorder_id UUID NOT NULL REFERENCES repair_workorder(id) ON DELETE CASCADE,
    action_type VARCHAR(40) NOT NULL,
    from_status VARCHAR(30),
    to_status VARCHAR(30),
    from_sub_status VARCHAR(30),
    to_sub_status VARCHAR(30),
    user_id UUID,
    from_user_id UUID,
    to_user_id UUID,
    operator_id UUID,
    solution_description TEXT,
    labor_cost DECIMAL(10,2),
    parts_cost DECIMAL(10,2),
    total_cost DECIMAL(10,2),
    verify_result VARCHAR(20),
    verify_comment TEXT,
    satisfaction_rating INTEGER,
    satisfaction_comment TEXT,
    skip_verify BOOLEAN,
    remark TEXT,
    extra_json JSONB,
    device_id UUID,
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    wo_no VARCHAR(30),
    operator_name VARCHAR(100),
    user_name VARCHAR(100),
    from_user_name VARCHAR(100),
    to_user_name VARCHAR(100),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE repair_workorder_process IS '维修工单流程业务记录（派工/维修/验收等操作明细）';
COMMENT ON COLUMN repair_workorder_process.wo_no IS '工单号快照（W.6）';
COMMENT ON COLUMN repair_workorder_process.created_by_name IS '创建人姓名快照（W.5）';
COMMENT ON COLUMN repair_workorder_process.updated_by_name IS '更新人姓名快照（W.5）';
COMMENT ON COLUMN repair_workorder_process.id IS '主键';
COMMENT ON COLUMN repair_workorder_process.workorder_id IS '关联维修工单';
COMMENT ON COLUMN repair_workorder_process.action_type IS '操作类型：dispatch/accept/transfer/start_repair/sub_status/complete/verify_pass/verify_fail/suspend/resume/cancel';
COMMENT ON COLUMN repair_workorder_process.from_status IS '操作前主状态';
COMMENT ON COLUMN repair_workorder_process.to_status IS '操作后主状态';
COMMENT ON COLUMN repair_workorder_process.from_sub_status IS '操作前子状态';
COMMENT ON COLUMN repair_workorder_process.to_sub_status IS '操作后子状态';
COMMENT ON COLUMN repair_workorder_process.user_id IS '相关维修负责人';
COMMENT ON COLUMN repair_workorder_process.from_user_id IS '转派前负责人';
COMMENT ON COLUMN repair_workorder_process.to_user_id IS '转派后负责人';
COMMENT ON COLUMN repair_workorder_process.operator_id IS '操作人';
COMMENT ON COLUMN repair_workorder_process.device_id IS '设备冗余（附录 W）';
COMMENT ON COLUMN repair_workorder_process.device_code IS '设备编码快照';
COMMENT ON COLUMN repair_workorder_process.device_name IS '设备名称快照';
COMMENT ON COLUMN repair_workorder_process.solution_description IS '处理方案（完工）';
COMMENT ON COLUMN repair_workorder_process.labor_cost IS '人工费';
COMMENT ON COLUMN repair_workorder_process.parts_cost IS '配件费';
COMMENT ON COLUMN repair_workorder_process.total_cost IS '总费用';
COMMENT ON COLUMN repair_workorder_process.verify_result IS '验收结果';
COMMENT ON COLUMN repair_workorder_process.verify_comment IS '验收意见';
COMMENT ON COLUMN repair_workorder_process.satisfaction_rating IS '满意度';
COMMENT ON COLUMN repair_workorder_process.satisfaction_comment IS '满意度备注';
COMMENT ON COLUMN repair_workorder_process.skip_verify IS '是否跳过验收直接结案';
COMMENT ON COLUMN repair_workorder_process.remark IS '备注';
COMMENT ON COLUMN repair_workorder_process.extra_json IS '扩展JSON';
COMMENT ON COLUMN repair_workorder_process.created_at IS '操作时间';
COMMENT ON COLUMN repair_workorder_process.updated_at IS '更新时间';
COMMENT ON COLUMN repair_workorder_process.created_by IS '创建者';
COMMENT ON COLUMN repair_workorder_process.updated_by IS '更新者';
COMMENT ON COLUMN repair_workorder_process.is_deleted IS '删除标志';
COMMENT ON COLUMN repair_workorder_process.deleted_at IS '删除时间';
COMMENT ON COLUMN repair_workorder_process.deleted_by IS '删除者';

-- 5.3.3 维修进程类型（主数据）
CREATE TABLE repair_process_type (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    type_code VARCHAR(40) NOT NULL UNIQUE,
    type_name VARCHAR(100) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    can_add_parts BOOLEAN NOT NULL DEFAULT FALSE,
    can_engineer_add BOOLEAN NOT NULL DEFAULT FALSE,
    engineer_add_rule VARCHAR(40),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE repair_process_type IS '维修进程类型主数据';
COMMENT ON COLUMN repair_process_type.type_code IS '类型编码';
COMMENT ON COLUMN repair_process_type.type_name IS '类型名称';
COMMENT ON COLUMN repair_process_type.can_add_parts IS '是否允许添加配件';
COMMENT ON COLUMN repair_process_type.can_engineer_add IS '工程师是否可主动新增';
COMMENT ON COLUMN repair_process_type.engineer_add_rule IS '工程师新增规则扩展';

-- 5.3.4 维修工单进程段
CREATE TABLE repair_workorder_segment (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    workorder_id UUID NOT NULL REFERENCES repair_workorder(id) ON DELETE CASCADE,
    process_type_id UUID NOT NULL REFERENCES repair_process_type(id),
    user_id UUID REFERENCES sys_user(id),
    started_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ended_at TIMESTAMP WITH TIME ZONE,
    remark TEXT,
    verify_comment TEXT,
    auto_created BOOLEAN NOT NULL DEFAULT FALSE,
    confirmed_at TIMESTAMP WITH TIME ZONE,
    confirmed_by UUID REFERENCES sys_user(id),
    device_id UUID,
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE repair_workorder_segment IS '维修工单进程段';
COMMENT ON COLUMN repair_workorder_segment.workorder_id IS '关联维修工单';
COMMENT ON COLUMN repair_workorder_segment.process_type_id IS '进程类型';
COMMENT ON COLUMN repair_workorder_segment.user_id IS '负责人';
COMMENT ON COLUMN repair_workorder_segment.started_at IS '开始时间';
COMMENT ON COLUMN repair_workorder_segment.ended_at IS '结束时间';
COMMENT ON COLUMN repair_workorder_segment.confirmed_at IS '段确认固化时间';
COMMENT ON COLUMN repair_workorder_segment.confirmed_by IS '段确认人';
COMMENT ON COLUMN repair_workorder_segment.device_id IS '设备冗余（附录 W）';
COMMENT ON COLUMN repair_workorder_segment.device_code IS '设备编码快照';
COMMENT ON COLUMN repair_workorder_segment.device_name IS '设备名称快照';

-- 5.3.4b 维修工单进程段参与工程师（一段可多人）
CREATE TABLE repair_workorder_segment_user (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    segment_id UUID NOT NULL REFERENCES repair_workorder_segment(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES sys_user(id),
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    work_content TEXT,
    labor_cost DECIMAL(10,2),
    user_name VARCHAR(100),
    wo_no VARCHAR(30),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID,
    UNIQUE (segment_id, user_id)
);
COMMENT ON TABLE repair_workorder_segment_user IS '维修进程段参与工程师';
COMMENT ON COLUMN repair_workorder_segment_user.segment_id IS '进程段';
COMMENT ON COLUMN repair_workorder_segment_user.user_id IS '参与工程师';
COMMENT ON COLUMN repair_workorder_segment_user.is_primary IS '是否主责（同步段 user_id）';
COMMENT ON COLUMN repair_workorder_segment_user.work_content IS '工程师工作内容（选填）';
COMMENT ON COLUMN repair_workorder_segment_user.labor_cost IS '工程师人工费（选填）';
COMMENT ON COLUMN repair_workorder_segment_user.user_name IS '工程师姓名快照（W.5）';
COMMENT ON COLUMN repair_workorder_segment_user.wo_no IS '工单号快照（W.6）';
COMMENT ON COLUMN repair_workorder_segment_user.created_by_name IS '创建人姓名快照（W.5）';
COMMENT ON COLUMN repair_workorder_segment_user.updated_by_name IS '更新人姓名快照（W.5）';

-- 5.4 备件库表
CREATE TABLE spare_part (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    part_code VARCHAR(30) UNIQUE NOT NULL,
    part_name VARCHAR(200) NOT NULL,
    category VARCHAR(100),
    specification TEXT,
    applicable_devices JSONB,
    supplier_id UUID REFERENCES supplier(id),
    manufacturer_id UUID REFERENCES manufacturer(id),
    unit_id UUID REFERENCES unit_dict(id),
    model VARCHAR(100),
    unit_price DECIMAL(10,2),
    warehouse_id UUID REFERENCES warehouse(id),
    stock_quantity INTEGER DEFAULT 0,
    min_stock INTEGER,
    max_stock INTEGER,
    storage_location VARCHAR(200),
    pinyin_code VARCHAR(50),
    remark TEXT,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE spare_part IS '备件库表';
COMMENT ON COLUMN spare_part.id IS '主键';
COMMENT ON COLUMN spare_part.part_code IS 'part编码';
COMMENT ON COLUMN spare_part.part_name IS 'part名称';
COMMENT ON COLUMN spare_part.category IS 'category';
COMMENT ON COLUMN spare_part.specification IS '规格型号';
COMMENT ON COLUMN spare_part.applicable_devices IS 'applicable devices';
COMMENT ON COLUMN spare_part.supplier_id IS '供应商';
COMMENT ON COLUMN spare_part.unit_price IS 'unit price';
COMMENT ON COLUMN spare_part.stock_quantity IS 'stock quantity';
COMMENT ON COLUMN spare_part.min_stock IS 'min stock';
COMMENT ON COLUMN spare_part.max_stock IS 'max stock';
COMMENT ON COLUMN spare_part.storage_location IS 'storage location';
COMMENT ON COLUMN spare_part.pinyin_code IS '拼音简码（检索）';
COMMENT ON COLUMN spare_part.remark IS '备注';
COMMENT ON COLUMN spare_part.is_active IS '是否启用';
COMMENT ON COLUMN spare_part.created_at IS '创建时间';
COMMENT ON COLUMN spare_part.updated_at IS '更新时间';

-- 5.5 备件使用记录表
CREATE TABLE spare_part_usage (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    workorder_id UUID REFERENCES repair_workorder(id),
    part_id UUID REFERENCES spare_part(id),
    quantity INTEGER NOT NULL,
    unit_price DECIMAL(10,2),
    total_price DECIMAL(10,2),
    used_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    operator_id UUID REFERENCES sys_user(id),
    device_id UUID,
    device_code VARCHAR(50),
    device_name VARCHAR(200)
);
COMMENT ON TABLE spare_part_usage IS '备件使用记录表';
COMMENT ON COLUMN spare_part_usage.id IS '主键';
COMMENT ON COLUMN spare_part_usage.workorder_id IS '关联workorder';
COMMENT ON COLUMN spare_part_usage.part_id IS '关联part';
COMMENT ON COLUMN spare_part_usage.quantity IS '数量';
COMMENT ON COLUMN spare_part_usage.unit_price IS 'unit price';
COMMENT ON COLUMN spare_part_usage.total_price IS '合计金额';
COMMENT ON COLUMN spare_part_usage.used_at IS 'used时间';
COMMENT ON COLUMN spare_part_usage.operator_id IS '关联操作人';
COMMENT ON COLUMN spare_part_usage.device_id IS '设备冗余（附录 W）';

-- 5.5.1 进程段配件明细
CREATE TABLE repair_workorder_segment_part (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    segment_id UUID NOT NULL REFERENCES repair_workorder_segment(id) ON DELETE CASCADE,
    spare_part_id UUID REFERENCES spare_part(id),
    quantity INTEGER NOT NULL DEFAULT 1,
    unit_price DECIMAL(10,2),
    total_price DECIMAL(10,2),
    supplier_id UUID REFERENCES supplier(id),
    device_id UUID,
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    wo_no VARCHAR(30),
    stock_out_txn_id UUID,
    stock_out_ref VARCHAR(50),
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE repair_workorder_segment_part IS '维修进程段配件明细';
COMMENT ON COLUMN repair_workorder_segment_part.supplier_id IS '配件行供应商';
COMMENT ON COLUMN repair_workorder_segment_part.device_id IS '设备冗余（附录 W）';
COMMENT ON COLUMN repair_workorder_segment_part.wo_no IS '工单号快照（W.6）';
COMMENT ON COLUMN repair_workorder_segment_part.stock_out_txn_id IS '备件出库流水ID（REP-F-02 幂等）';
COMMENT ON COLUMN repair_workorder_segment_part.stock_out_ref IS '备件出库单号快照（LINK-SPARE-01）';

-- ================================================================================
-- 6. 保养管理模块
-- ================================================================================
-- 6.0 保养级别表
CREATE TABLE maintenance_level (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    level_code VARCHAR(30) NOT NULL UNIQUE,
    level_name VARCHAR(100) NOT NULL,
    sort_order INTEGER DEFAULT 0,
    description TEXT,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE maintenance_level IS '保养级别表';
COMMENT ON COLUMN maintenance_level.level_code IS '级别编码';
COMMENT ON COLUMN maintenance_level.level_name IS '级别名称';

-- 6.1 保养模板表
CREATE TABLE maintenance_template (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    template_code VARCHAR(30),
    template_name VARCHAR(200) NOT NULL,
    maintenance_level VARCHAR(20) NOT NULL,
    maintenance_level_id UUID REFERENCES maintenance_level(id),
    category_id UUID REFERENCES medical_device_category(id),
    items JSONB NOT NULL DEFAULT '[]'::jsonb,
    description TEXT,
    estimated_duration INTEGER,
    cycle_type VARCHAR(20),
    cycle_value INTEGER,
    cycle_days INTEGER,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE maintenance_template IS '保养模板表';
COMMENT ON COLUMN maintenance_template.id IS '主键';
COMMENT ON COLUMN maintenance_template.template_name IS 'template名称';
COMMENT ON COLUMN maintenance_template.maintenance_level IS 'maintenance level';
COMMENT ON COLUMN maintenance_template.category_id IS '设备分类';
COMMENT ON COLUMN maintenance_template.items IS 'items';
COMMENT ON COLUMN maintenance_template.estimated_duration IS 'estimated duration';
COMMENT ON COLUMN maintenance_template.is_active IS '是否启用';
COMMENT ON COLUMN maintenance_template.created_at IS '创建时间';
COMMENT ON COLUMN maintenance_template.updated_at IS '更新时间';
COMMENT ON COLUMN maintenance_template.cycle_type IS '周期类型（字典 cycle_type；OPS.15）';
COMMENT ON COLUMN maintenance_template.cycle_value IS '周期值（OPS.15）';
COMMENT ON COLUMN maintenance_template.cycle_days IS '周期天数（由类型×值计算；OPS.15.1）';


-- 6.1.1 保养模板内容项
CREATE TABLE maintenance_template_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    template_id UUID NOT NULL REFERENCES maintenance_template(id) ON DELETE CASCADE,
    item_code VARCHAR(30),
    item_name VARCHAR(200) NOT NULL,
    item_content TEXT,
    standard_value VARCHAR(200),
    check_method VARCHAR(200),
    sort_order INTEGER DEFAULT 0,
    is_required BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE maintenance_template_item IS '保养模板内容项';

-- 6.2 保养计划表
CREATE TABLE maintenance_plan (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    plan_name VARCHAR(200),
    device_id UUID REFERENCES medical_device(id),
    template_id UUID REFERENCES maintenance_template(id),
    maintenance_level VARCHAR(20) NOT NULL,
    cycle_type VARCHAR(20) NOT NULL,
    cycle_value INTEGER,
    cycle_days INTEGER,
    next_due_date DATE,
    reminder_days_before INTEGER DEFAULT 7,
    assigned_engineer_id UUID REFERENCES engineer(id),
    status VARCHAR(20) DEFAULT 'active',
    approval_status VARCHAR(20) DEFAULT 'draft',
    created_by UUID REFERENCES sys_user(id),
    approved_by UUID REFERENCES sys_user(id),
    approved_at TIMESTAMP WITH TIME ZONE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    plan_code VARCHAR(30),
    plan_no VARCHAR(30),
    template_name VARCHAR(200),
    maintenance_level_id UUID REFERENCES maintenance_level(id),
    assigned_user_id UUID REFERENCES sys_user(id),
    assigned_user_name VARCHAR(100),
    approved_by_name VARCHAR(100),
    created_by_name VARCHAR(100),
    campus_id UUID,
    last_maintained_at DATE,
    dept_id UUID REFERENCES department(id)
);
COMMENT ON TABLE maintenance_plan IS '保养计划表';
COMMENT ON COLUMN maintenance_plan.id IS '主键';
COMMENT ON COLUMN maintenance_plan.plan_name IS '计划名称';
COMMENT ON COLUMN maintenance_plan.device_id IS '关联设备';
COMMENT ON COLUMN maintenance_plan.template_id IS '关联template';
COMMENT ON COLUMN maintenance_plan.maintenance_level IS 'maintenance level';
COMMENT ON COLUMN maintenance_plan.cycle_type IS 'cycle type';
COMMENT ON COLUMN maintenance_plan.cycle_value IS 'cycle value';
COMMENT ON COLUMN maintenance_plan.next_due_date IS '下次到期日';
COMMENT ON COLUMN maintenance_plan.reminder_days_before IS 'reminder days before';
COMMENT ON COLUMN maintenance_plan.assigned_engineer_id IS '指派工程师';
COMMENT ON COLUMN maintenance_plan.status IS '状态';
COMMENT ON COLUMN maintenance_plan.remark IS '备注';
COMMENT ON COLUMN maintenance_plan.created_at IS '创建时间';
COMMENT ON COLUMN maintenance_plan.updated_at IS '更新时间';
COMMENT ON COLUMN maintenance_plan.plan_code IS '订阅计划编码';
COMMENT ON COLUMN maintenance_plan.last_maintained_at IS '上次保养日期';
COMMENT ON COLUMN maintenance_plan.dept_id IS '所属科室';
COMMENT ON COLUMN maintenance_plan.cycle_days IS '周期天数（由类型×值计算；OPS.15.1）';
COMMENT ON COLUMN maintenance_plan.approval_status IS '审批状态';
COMMENT ON COLUMN maintenance_plan.created_by IS '创建人';
COMMENT ON COLUMN maintenance_plan.created_by_name IS '制单人姓名快照（W.5）';
COMMENT ON COLUMN maintenance_plan.approved_by IS '审核人';
COMMENT ON COLUMN maintenance_plan.approved_at IS '审核时间';
COMMENT ON COLUMN maintenance_plan.plan_no IS '计划单号（OPS.14）';
COMMENT ON COLUMN maintenance_plan.template_name IS '模板名称快照';
COMMENT ON COLUMN maintenance_plan.maintenance_level_id IS '保养级别';
COMMENT ON COLUMN maintenance_plan.assigned_user_id IS '责任人';
COMMENT ON COLUMN maintenance_plan.assigned_user_name IS '责任人姓名快照（W.5）';
COMMENT ON COLUMN maintenance_plan.approved_by_name IS '审核人姓名快照（W.5）';
COMMENT ON COLUMN maintenance_plan.campus_id IS '院区';


-- 6.2.1 保养计划明细（按设备，权威到期日）
CREATE TABLE maintenance_plan_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    plan_id UUID NOT NULL REFERENCES maintenance_plan(id) ON DELETE CASCADE,
    plan_no VARCHAR(30),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    dept_id UUID REFERENCES department(id),
    last_done_date DATE,
    next_due_date DATE,
    assigned_user_id UUID REFERENCES sys_user(id),
    assigned_user_name VARCHAR(100),
    item_status VARCHAR(20) DEFAULT 'active',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ,
    deleted_by UUID,
    deleted_by_name VARCHAR(100)
);
COMMENT ON TABLE maintenance_plan_item IS '保养计划明细（按设备）';

-- OPS.16.16 运维计划纳入设备申请（共享表，module 区分保养/巡检/PM）
CREATE TABLE IF NOT EXISTS ops_plan_include_request (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    module VARCHAR(20) NOT NULL,
    plan_id UUID NOT NULL,
    plan_no VARCHAR(30),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    dept_id UUID REFERENCES department(id),
    dept_name VARCHAR(100),
    status VARCHAR(20) NOT NULL DEFAULT 'pending',
    remark TEXT,
    reject_reason TEXT,
    create_channel VARCHAR(20),
    confirm_channel VARCHAR(20),
    update_channel VARCHAR(20),
    applicant_id UUID REFERENCES sys_user(id),
    applicant_name VARCHAR(100),
    approved_by UUID REFERENCES sys_user(id),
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
COMMENT ON TABLE ops_plan_include_request IS '运维计划纳入设备申请（OPS.16.16）；确认后写计划明细';
COMMENT ON COLUMN ops_plan_include_request.module IS 'maintain/inspect/pm';
COMMENT ON COLUMN ops_plan_include_request.status IS 'pending/approved/rejected';
COMMENT ON COLUMN ops_plan_include_request.create_channel IS '申请途径 web/app/mp（OPS.16.28）';
COMMENT ON COLUMN ops_plan_include_request.confirm_channel IS '确认途径（通过/驳回）web/app/mp（OPS.16.28）';
COMMENT ON COLUMN ops_plan_include_request.update_channel IS '修改途径 web/app/mp（OPS.16.29）';
CREATE INDEX IF NOT EXISTS idx_ops_plan_include_plan ON ops_plan_include_request(module, plan_id, status);
CREATE INDEX IF NOT EXISTS idx_ops_plan_include_device ON ops_plan_include_request(module, device_id, status);


-- 6.3 保养执行记录表
CREATE TABLE maintenance_record (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    record_no VARCHAR(30) UNIQUE NOT NULL,
    plan_id UUID REFERENCES maintenance_plan(id),
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    maintenance_level VARCHAR(20) NOT NULL,
    template_id UUID REFERENCES maintenance_template(id),
    executor_id UUID REFERENCES engineer(id),
    execute_start_time TIMESTAMP WITH TIME ZONE,
    execute_end_time TIMESTAMP WITH TIME ZONE,
    duration_minutes INTEGER,
    items_result JSONB,
    overall_result VARCHAR(20),
    issues_found TEXT,
    photos JSONB,
    signature_url VARCHAR(500),
    reviewer_id UUID REFERENCES sys_user(id),
    review_time TIMESTAMP WITH TIME ZONE,
    review_comment TEXT,
    status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE maintenance_record IS '保养执行记录表';
COMMENT ON COLUMN maintenance_record.id IS '主键';
COMMENT ON COLUMN maintenance_record.record_no IS '记录编号';
COMMENT ON COLUMN maintenance_record.plan_id IS '采购计划';
COMMENT ON COLUMN maintenance_record.device_id IS '关联设备';
COMMENT ON COLUMN maintenance_record.device_code IS '设备编码';
COMMENT ON COLUMN maintenance_record.device_name IS '设备名称';
COMMENT ON COLUMN maintenance_record.maintenance_level IS 'maintenance level';
COMMENT ON COLUMN maintenance_record.template_id IS '关联template';
COMMENT ON COLUMN maintenance_record.executor_id IS '关联执行人';
COMMENT ON COLUMN maintenance_record.execute_start_time IS '执行开始时间';
COMMENT ON COLUMN maintenance_record.execute_end_time IS 'execute end time';
COMMENT ON COLUMN maintenance_record.duration_minutes IS 'duration minutes';
COMMENT ON COLUMN maintenance_record.items_result IS 'items result';
COMMENT ON COLUMN maintenance_record.overall_result IS 'overall result';
COMMENT ON COLUMN maintenance_record.issues_found IS 'issues found';
COMMENT ON COLUMN maintenance_record.photos IS '现场照片JSON';
COMMENT ON COLUMN maintenance_record.signature_url IS 'signature附件地址';
COMMENT ON COLUMN maintenance_record.reviewer_id IS '关联reviewer';
COMMENT ON COLUMN maintenance_record.review_time IS 'review time';
COMMENT ON COLUMN maintenance_record.review_comment IS 'review comment';
COMMENT ON COLUMN maintenance_record.status IS '状态';
COMMENT ON COLUMN maintenance_record.remark IS '备注';
COMMENT ON COLUMN maintenance_record.created_at IS '创建时间';
COMMENT ON COLUMN maintenance_record.updated_at IS '更新时间';

-- 6.4 保养执行单
CREATE TABLE maintenance_execution (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    execution_no VARCHAR(30) UNIQUE NOT NULL,
    plan_id UUID REFERENCES maintenance_plan(id),
    plan_no VARCHAR(30),
    source_type VARCHAR(20) DEFAULT 'from_plan',
    template_id UUID REFERENCES maintenance_template(id),
    template_name VARCHAR(200),
    maintenance_level_id UUID REFERENCES maintenance_level(id),
    maintenance_level VARCHAR(20),
    planned_date DATE,
    assigned_engineer_id UUID REFERENCES engineer(id),
    assigned_user_id UUID REFERENCES sys_user(id),
    assigned_user_name VARCHAR(100),
    executor_id UUID REFERENCES sys_user(id),
    executor_name VARCHAR(100),
    execute_start_time TIMESTAMP WITH TIME ZONE,
    execute_end_time TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) DEFAULT 'draft',
    submitter_id UUID REFERENCES sys_user(id),
    submitter_name VARCHAR(100),
    submitted_at TIMESTAMP WITH TIME ZONE,
    auditor_id UUID REFERENCES sys_user(id),
    auditor_name VARCHAR(100),
    audited_at TIMESTAMP WITH TIME ZONE,
    audit_comment TEXT,
    execution_channel VARCHAR(20),
    create_channel VARCHAR(20),
    submit_channel VARCHAR(20),
    audit_channel VARCHAR(20),
    delete_channel VARCHAR(20),
    update_channel VARCHAR(20),
    execution_kind VARCHAR(20) DEFAULT 'due',
    backfill_next_due_date DATE,
    cycle_type VARCHAR(20),
    cycle_value INTEGER,
    cycle_days INTEGER,
    created_by UUID REFERENCES sys_user(id),
    created_by_name VARCHAR(100),
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE maintenance_execution IS '保养执行单';
COMMENT ON COLUMN maintenance_execution.created_by_name IS '制单人姓名快照（W.5）';
COMMENT ON COLUMN maintenance_execution.execution_channel IS '兼容保留（OPS.16.9）；业务途径见 OPS.16.10';
COMMENT ON COLUMN maintenance_execution.create_channel IS '制单途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN maintenance_execution.submit_channel IS '提交途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN maintenance_execution.audit_channel IS '审核途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN maintenance_execution.delete_channel IS '删除途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN maintenance_execution.update_channel IS '修改途径 web/app/mp（OPS.16.29）';
COMMENT ON COLUMN maintenance_execution.execution_kind IS 'due=到期执行 backfill=执行补录（OPS.16.12）';
COMMENT ON COLUMN maintenance_execution.backfill_next_due_date IS '补录可选下次到期（OPS.16.12）';
COMMENT ON COLUMN maintenance_execution.cycle_type IS '周期类型（OPS.16.15 直开快照）';
COMMENT ON COLUMN maintenance_execution.cycle_value IS '周期值（OPS.16.15）';
COMMENT ON COLUMN maintenance_execution.cycle_days IS '周期天数（OPS.16.15）';

CREATE TABLE maintenance_execution_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    execution_id UUID NOT NULL REFERENCES maintenance_execution(id) ON DELETE CASCADE,
    execution_no VARCHAR(30),
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    dept_id UUID REFERENCES department(id),
    plan_id UUID REFERENCES maintenance_plan(id),
    plan_item_id UUID,
    executor_id UUID REFERENCES sys_user(id),
    executor_name VARCHAR(100),
    start_time TIMESTAMP WITH TIME ZONE,
    end_time TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) DEFAULT 'pending',
    overall_result VARCHAR(20),
    issues_found TEXT,
    photos JSONB,
    signature_url VARCHAR(500),
    execution_channel VARCHAR(20),
    confirm_channel VARCHAR(20),
    update_channel VARCHAR(20),
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    confirmed_at TIMESTAMP WITH TIME ZONE,
    row_version INTEGER NOT NULL DEFAULT 1,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE maintenance_execution_item IS '保养执行明细（按设备）';
COMMENT ON COLUMN maintenance_execution_item.execution_channel IS '执行途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN maintenance_execution_item.confirm_channel IS '确认途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN maintenance_execution_item.update_channel IS '修改途径 web/app/mp（OPS.16.29）';
COMMENT ON COLUMN maintenance_execution_item.confirmed_by IS '确认人（OPS.16.14）';
COMMENT ON COLUMN maintenance_execution_item.confirmed_by_name IS '确认人姓名快照（OPS.16.14）';
COMMENT ON COLUMN maintenance_execution_item.confirmed_at IS '确认时间（OPS.16.14）';
CREATE TABLE maintenance_execution_result (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    execution_item_id UUID NOT NULL REFERENCES maintenance_execution_item(id) ON DELETE CASCADE,
    template_item_id UUID REFERENCES maintenance_template_item(id),
    item_name VARCHAR(200) NOT NULL,
    item_content TEXT,
    standard_value VARCHAR(200),
    check_method VARCHAR(200),
    sort_order INTEGER DEFAULT 0,
    is_required BOOLEAN DEFAULT TRUE,
    result_value VARCHAR(500),
    result_status VARCHAR(20) DEFAULT 'pending',
    photos JSONB,
    row_version INTEGER NOT NULL DEFAULT 1,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE maintenance_execution_result IS '保养执行结果（按内容项）';

-- ================================================================================
-- 7. 质量控制模块
-- ================================================================================
-- 7.1 风险评估表
CREATE TABLE risk_assessment (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    assessment_no VARCHAR(30) UNIQUE NOT NULL,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    assessor_id UUID REFERENCES sys_user(id),
    assessment_date DATE,
    risk_level VARCHAR(20),
    risk_factors JSONB,
    assessment_result TEXT,
    recommendations TEXT,
    report_url VARCHAR(500),
    status VARCHAR(20) DEFAULT 'completed',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE risk_assessment IS '风险评估表';
COMMENT ON COLUMN risk_assessment.id IS '主键';
COMMENT ON COLUMN risk_assessment.assessment_no IS 'assessment编号';
COMMENT ON COLUMN risk_assessment.device_id IS '关联设备';
COMMENT ON COLUMN risk_assessment.device_code IS '设备编码';
COMMENT ON COLUMN risk_assessment.device_name IS '设备名称';
COMMENT ON COLUMN risk_assessment.assessor_id IS '关联assessor';
COMMENT ON COLUMN risk_assessment.assessment_date IS 'assessment日期';
COMMENT ON COLUMN risk_assessment.risk_level IS '风险等级';
COMMENT ON COLUMN risk_assessment.risk_factors IS 'risk factors';
COMMENT ON COLUMN risk_assessment.assessment_result IS 'assessment result';
COMMENT ON COLUMN risk_assessment.recommendations IS 'recommendations';
COMMENT ON COLUMN risk_assessment.report_url IS '报告附件URL';
COMMENT ON COLUMN risk_assessment.status IS '状态';
COMMENT ON COLUMN risk_assessment.remark IS '备注';
COMMENT ON COLUMN risk_assessment.created_at IS '创建时间';
COMMENT ON COLUMN risk_assessment.updated_at IS '更新时间';

-- 7.2 不良事件表
CREATE TABLE adverse_event (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    event_no VARCHAR(30) UNIQUE NOT NULL,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    reporter_id UUID REFERENCES sys_user(id),
    reporter_name VARCHAR(100),
    report_time TIMESTAMP WITH TIME ZONE NOT NULL,
    event_type VARCHAR(50),
    severity_level VARCHAR(20),
    event_description TEXT NOT NULL,
    cause_analysis TEXT,
    impact_description TEXT,
    photos JSONB,
    -- 处理信息
    handler_id UUID REFERENCES sys_user(id),
    handler_name VARCHAR(100),
    handle_measures TEXT,
    handle_time TIMESTAMP WITH TIME ZONE,
    -- 上报信息
    reported_to_authority BOOLEAN DEFAULT FALSE,
    report_date DATE,
    authority_feedback TEXT,
    -- 审核
    reviewer_id UUID REFERENCES sys_user(id),
    reviewer_name VARCHAR(100),
    review_time TIMESTAMP WITH TIME ZONE,
    review_comment TEXT,
    status VARCHAR(20) DEFAULT 'reported',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE adverse_event IS '不良事件表';
COMMENT ON COLUMN adverse_event.id IS '主键';
COMMENT ON COLUMN adverse_event.event_no IS 'event编号';
COMMENT ON COLUMN adverse_event.device_id IS '关联设备';
COMMENT ON COLUMN adverse_event.device_code IS '设备编码';
COMMENT ON COLUMN adverse_event.device_name IS '设备名称';
COMMENT ON COLUMN adverse_event.reporter_id IS '关联reporter';
COMMENT ON COLUMN adverse_event.report_time IS '报修时间';
COMMENT ON COLUMN adverse_event.event_type IS 'event type';
COMMENT ON COLUMN adverse_event.severity_level IS 'severity level';
COMMENT ON COLUMN adverse_event.event_description IS 'event description';
COMMENT ON COLUMN adverse_event.cause_analysis IS 'cause analysis';
COMMENT ON COLUMN adverse_event.impact_description IS 'impact description';
COMMENT ON COLUMN adverse_event.photos IS '现场照片JSON';
COMMENT ON COLUMN adverse_event.handler_id IS '关联handler';
COMMENT ON COLUMN adverse_event.handle_measures IS 'handle measures';
COMMENT ON COLUMN adverse_event.handle_time IS 'handle time';
COMMENT ON COLUMN adverse_event.reported_to_authority IS 'reported to authority';
COMMENT ON COLUMN adverse_event.report_date IS 'report日期';
COMMENT ON COLUMN adverse_event.authority_feedback IS 'authority feedback';
COMMENT ON COLUMN adverse_event.reviewer_id IS '关联reviewer';
COMMENT ON COLUMN adverse_event.review_time IS 'review time';
COMMENT ON COLUMN adverse_event.review_comment IS 'review comment';
COMMENT ON COLUMN adverse_event.status IS '状态';
COMMENT ON COLUMN adverse_event.remark IS '备注';
COMMENT ON COLUMN adverse_event.created_at IS '创建时间';
COMMENT ON COLUMN adverse_event.updated_at IS '更新时间';
COMMENT ON COLUMN adverse_event.reporter_name IS '上报人姓名快照（W.5）';
COMMENT ON COLUMN adverse_event.handler_name IS '处理人姓名快照（W.5）';
COMMENT ON COLUMN adverse_event.reviewer_name IS '审核人姓名快照（W.5）';


-- 7.3 计量管理表
CREATE TABLE metrology_record (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    metrology_no VARCHAR(30) UNIQUE NOT NULL,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    metrology_type VARCHAR(50),
    metrology_org VARCHAR(200),
    scheduled_date DATE,
    actual_date DATE,
    next_due_date DATE,
    certificate_no VARCHAR(100),
    certificate_url VARCHAR(500),
    result VARCHAR(20),
    measurement_data JSONB,
    inspector_id UUID,
    cost DECIMAL(10,2),
    status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE metrology_record IS '计量管理表';
COMMENT ON COLUMN metrology_record.id IS '主键';
COMMENT ON COLUMN metrology_record.metrology_no IS 'metrology编号';
COMMENT ON COLUMN metrology_record.device_id IS '关联设备';
COMMENT ON COLUMN metrology_record.device_code IS '设备编码';
COMMENT ON COLUMN metrology_record.device_name IS '设备名称';
COMMENT ON COLUMN metrology_record.metrology_type IS 'metrology type';
COMMENT ON COLUMN metrology_record.metrology_org IS 'metrology org';
COMMENT ON COLUMN metrology_record.scheduled_date IS 'scheduled日期';
COMMENT ON COLUMN metrology_record.actual_date IS 'actual日期';
COMMENT ON COLUMN metrology_record.next_due_date IS '下次到期日';
COMMENT ON COLUMN metrology_record.certificate_no IS 'certificate编号';
COMMENT ON COLUMN metrology_record.certificate_url IS 'certificate附件地址';
COMMENT ON COLUMN metrology_record.result IS 'result';
COMMENT ON COLUMN metrology_record.measurement_data IS 'measurement data';
COMMENT ON COLUMN metrology_record.inspector_id IS '关联巡检人';
COMMENT ON COLUMN metrology_record.cost IS 'cost';
COMMENT ON COLUMN metrology_record.status IS '状态';
COMMENT ON COLUMN metrology_record.remark IS '备注';
COMMENT ON COLUMN metrology_record.created_at IS '创建时间';
COMMENT ON COLUMN metrology_record.updated_at IS '更新时间';

-- 7.3.1 计量类别
CREATE TABLE metrology_category (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    category_code VARCHAR(30) NOT NULL UNIQUE,
    category_name VARCHAR(100) NOT NULL,
    sort_order INTEGER DEFAULT 0,
    description TEXT,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE metrology_category IS '计量类别表';

-- 7.3.1b 计量检定类型（法规/时机/地点/分级）
CREATE TABLE metrology_type (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    type_code VARCHAR(50) NOT NULL UNIQUE,
    type_name VARCHAR(200) NOT NULL,
    parent_id UUID REFERENCES metrology_type(id),
    classification_group VARCHAR(30) NOT NULL,
    regulatory_attr VARCHAR(20),
    traceability_mode VARCHAR(20),
    timing_kind VARCHAR(30),
    location_kind VARCHAR(20),
    management_grade VARCHAR(10),
    cycle_rule VARCHAR(200),
    legal_basis TEXT,
    executor_scope VARCHAR(300),
    certificate_kind VARCHAR(50),
    sort_order INTEGER DEFAULT 0,
    description TEXT,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE metrology_type IS '计量检定类型（法规/时机/地点/分级）';
COMMENT ON COLUMN metrology_type.type_code IS '类型编码';
COMMENT ON COLUMN metrology_type.type_name IS '类型名称';
COMMENT ON COLUMN metrology_type.parent_id IS '上级类型';
COMMENT ON COLUMN metrology_type.classification_group IS '分类维度：regulatory/timing/location/grade/device_scope';
COMMENT ON COLUMN metrology_type.regulatory_attr IS '法规属性：mandatory/voluntary';
COMMENT ON COLUMN metrology_type.traceability_mode IS '溯源方式：verification/calibration';
COMMENT ON COLUMN metrology_type.timing_kind IS '实施时机：first_only/periodic/after_repair/arbitration/interim';
COMMENT ON COLUMN metrology_type.location_kind IS '执行地点：lab/onsite/both';
COMMENT ON COLUMN metrology_type.management_grade IS '管理分级：A/B/C';
COMMENT ON COLUMN metrology_type.cycle_rule IS '周期规则说明';
COMMENT ON COLUMN metrology_type.legal_basis IS '法规依据';
COMMENT ON COLUMN metrology_type.executor_scope IS '执行机构范围';
COMMENT ON COLUMN metrology_type.certificate_kind IS '证书类型：verification_cert/calibration_cert/none';

-- 7.3.2 检定机构
CREATE TABLE metrology_org (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    org_code VARCHAR(30) NOT NULL UNIQUE,
    org_name VARCHAR(200) NOT NULL,
    qualification_no VARCHAR(100),
    contact_person VARCHAR(50),
    contact_phone VARCHAR(30),
    address VARCHAR(300),
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE metrology_org IS '检定机构表';

-- 7.3.3 计量模板
CREATE TABLE metrology_template (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    template_code VARCHAR(30),
    template_name VARCHAR(200) NOT NULL,
    category_id UUID REFERENCES metrology_category(id),
    description TEXT,
    estimated_duration INTEGER,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE metrology_template IS '计量模板表';

CREATE TABLE metrology_template_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    template_id UUID NOT NULL REFERENCES metrology_template(id) ON DELETE CASCADE,
    item_code VARCHAR(30),
    item_name VARCHAR(200) NOT NULL,
    item_content TEXT,
    standard_value VARCHAR(200),
    tolerance_range VARCHAR(100),
    sort_order INTEGER DEFAULT 0,
    is_required BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE metrology_template_item IS '计量模板内容项';

-- 7.3.4 计量计划
CREATE TABLE metrology_plan (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    plan_code VARCHAR(30),
    plan_name VARCHAR(200) NOT NULL,
    device_id UUID REFERENCES medical_device(id),
    template_id UUID REFERENCES metrology_template(id),
    category_id UUID REFERENCES metrology_category(id),
    org_id UUID REFERENCES metrology_org(id),
    cycle_days INTEGER,
    next_due_date DATE,
    last_calibrated_at DATE,
    assigned_inspector_id UUID REFERENCES sys_user(id),
    approval_status VARCHAR(20) DEFAULT 'draft',
    created_by UUID REFERENCES sys_user(id),
    approved_by UUID REFERENCES sys_user(id),
    approved_by_name VARCHAR(100),
    approved_at TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) DEFAULT 'active',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE metrology_plan IS '计量计划表';
COMMENT ON COLUMN metrology_plan.approved_by_name IS '审核人姓名快照（W.5）';


-- 7.3.5 计量执行
CREATE TABLE metrology_execution (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    execution_no VARCHAR(30) UNIQUE NOT NULL,
    plan_id UUID REFERENCES metrology_plan(id),
    template_id UUID REFERENCES metrology_template(id),
    category_id UUID REFERENCES metrology_category(id),
    org_id UUID REFERENCES metrology_org(id),
    planned_date DATE,
    assigned_inspector_id UUID REFERENCES sys_user(id),
    executor_id UUID REFERENCES sys_user(id),
    execute_start_time TIMESTAMP WITH TIME ZONE,
    execute_end_time TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) DEFAULT 'pending',
    created_by UUID REFERENCES sys_user(id),
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE metrology_execution IS '计量执行单';

CREATE TABLE metrology_execution_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    execution_id UUID NOT NULL REFERENCES metrology_execution(id) ON DELETE CASCADE,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    dept_id UUID REFERENCES department(id),
    plan_id UUID REFERENCES metrology_plan(id),
    execution_no VARCHAR(30),
    certificate_no VARCHAR(100),
    certificate_url VARCHAR(500),
    cost DECIMAL(10,2),
    measurement_data JSONB DEFAULT '{}'::jsonb,
    status VARCHAR(20) DEFAULT 'pending',
    overall_result VARCHAR(20),
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE metrology_execution_item IS '计量执行明细（按设备）';
COMMENT ON COLUMN metrology_execution_item.execution_no IS '计量执行单号快照（W.6）';

CREATE TABLE metrology_execution_result (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    execution_item_id UUID NOT NULL REFERENCES metrology_execution_item(id) ON DELETE CASCADE,
    template_item_id UUID REFERENCES metrology_template_item(id),
    item_name VARCHAR(200) NOT NULL,
    item_content TEXT,
    result_value VARCHAR(500),
    result_status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE metrology_execution_result IS '计量执行结果（按内容项）';

-- 7.4 性能检测表
CREATE TABLE performance_test (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    test_no VARCHAR(30) UNIQUE NOT NULL,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    test_type VARCHAR(50),
    test_standard VARCHAR(200),
    tester_id UUID REFERENCES sys_user(id),
    test_date DATE,
    test_items JSONB,
    overall_result VARCHAR(20),
    test_report_url VARCHAR(500),
    status VARCHAR(20) DEFAULT 'completed',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE performance_test IS '性能检测表';
COMMENT ON COLUMN performance_test.id IS '主键';
COMMENT ON COLUMN performance_test.test_no IS 'test编号';
COMMENT ON COLUMN performance_test.device_id IS '关联设备';
COMMENT ON COLUMN performance_test.device_code IS '设备编码';
COMMENT ON COLUMN performance_test.device_name IS '设备名称';
COMMENT ON COLUMN performance_test.test_type IS 'test type';
COMMENT ON COLUMN performance_test.test_standard IS 'test standard';
COMMENT ON COLUMN performance_test.tester_id IS '关联tester';
COMMENT ON COLUMN performance_test.test_date IS 'test日期';
COMMENT ON COLUMN performance_test.test_items IS 'test items';
COMMENT ON COLUMN performance_test.overall_result IS 'overall result';
COMMENT ON COLUMN performance_test.test_report_url IS 'testreport附件地址';
COMMENT ON COLUMN performance_test.status IS '状态';
COMMENT ON COLUMN performance_test.remark IS '备注';
COMMENT ON COLUMN performance_test.created_at IS '创建时间';
COMMENT ON COLUMN performance_test.updated_at IS '更新时间';

-- ================================================================================
-- 8. 维保管理模块
-- ================================================================================
-- 8.0 设备维保信息头（AST-WRN-02：不含设备；合同二期挂 contract_id）
CREATE TABLE device_warranty (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    supplier_id UUID REFERENCES supplier(id),
    supplier_name VARCHAR(200),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    total_amount DECIMAL(15,2),
    coverage_content TEXT,
    contract_id UUID,
    contract_code VARCHAR(50),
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
    CONSTRAINT chk_device_warranty_dates CHECK (end_date >= start_date)
);
COMMENT ON TABLE device_warranty IS '设备维保信息（头表，不含设备）';
COMMENT ON COLUMN device_warranty.supplier_id IS '维保公司（供应商；院内可空）';
COMMENT ON COLUMN device_warranty.supplier_name IS '维保公司名称快照';
COMMENT ON COLUMN device_warranty.start_date IS '维保开始日期';
COMMENT ON COLUMN device_warranty.end_date IS '维保结束日期';
COMMENT ON COLUMN device_warranty.total_amount IS '维保总价';
COMMENT ON COLUMN device_warranty.coverage_content IS '维保内容';
COMMENT ON COLUMN device_warranty.contract_id IS '维保合同预留';
COMMENT ON COLUMN device_warranty.contract_code IS '合同编码冗余预留';
COMMENT ON COLUMN device_warranty.remark IS '备注';
COMMENT ON COLUMN device_warranty.created_at IS '创建时间';
COMMENT ON COLUMN device_warranty.updated_at IS '更新时间';
COMMENT ON COLUMN device_warranty.created_by IS '创建人';
COMMENT ON COLUMN device_warranty.updated_by IS '更新人';
COMMENT ON COLUMN device_warranty.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN device_warranty.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN device_warranty.is_deleted IS '软删标志';
COMMENT ON COLUMN device_warranty.deleted_at IS '删除时间';
COMMENT ON COLUMN device_warranty.deleted_by IS '删除人';
COMMENT ON COLUMN device_warranty.deleted_by_name IS '删除人姓名快照';

-- 8.0.1 维保覆盖设备明细（AST-WRN-02）
CREATE TABLE device_warranty_device (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    warranty_id UUID NOT NULL REFERENCES device_warranty(id),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    unit_price DECIMAL(15,2),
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
COMMENT ON TABLE device_warranty_device IS '维保覆盖设备明细';
COMMENT ON COLUMN device_warranty_device.warranty_id IS '维保信息头';
COMMENT ON COLUMN device_warranty_device.device_id IS '设备';
COMMENT ON COLUMN device_warranty_device.device_code IS '设备编码冗余';
COMMENT ON COLUMN device_warranty_device.device_name IS '设备名称冗余';
COMMENT ON COLUMN device_warranty_device.unit_price IS '单台单价';
COMMENT ON COLUMN device_warranty_device.remark IS '备注';
COMMENT ON COLUMN device_warranty_device.created_at IS '创建时间';
COMMENT ON COLUMN device_warranty_device.updated_at IS '更新时间';
COMMENT ON COLUMN device_warranty_device.created_by IS '创建人';
COMMENT ON COLUMN device_warranty_device.updated_by IS '更新人';
COMMENT ON COLUMN device_warranty_device.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN device_warranty_device.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN device_warranty_device.is_deleted IS '软删标志';
COMMENT ON COLUMN device_warranty_device.deleted_at IS '删除时间';
COMMENT ON COLUMN device_warranty_device.deleted_by IS '删除人';
COMMENT ON COLUMN device_warranty_device.deleted_by_name IS '删除人姓名快照';

-- AST-OWN-01 / AST-BF-01：设备归属区间
CREATE TABLE device_ownership_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    campus_id UUID,
    campus_name VARCHAR(100),
    owner_type VARCHAR(20) NOT NULL,
    warehouse_id UUID,
    warehouse_name VARCHAR(100),
    dept_id UUID,
    dept_name VARCHAR(100),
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
    deleted_by_name VARCHAR(100)
);
COMMENT ON TABLE device_ownership_period IS '设备归属区间（AST-OWN-01）';
COMMENT ON COLUMN device_ownership_period.device_id IS '设备';
COMMENT ON COLUMN device_ownership_period.device_code IS '设备编码冗余';
COMMENT ON COLUMN device_ownership_period.device_name IS '设备名称冗余';
COMMENT ON COLUMN device_ownership_period.campus_id IS '院区';
COMMENT ON COLUMN device_ownership_period.campus_name IS '院区名称快照';
COMMENT ON COLUMN device_ownership_period.owner_type IS '归属类型 warehouse|dept';
COMMENT ON COLUMN device_ownership_period.warehouse_id IS '仓库';
COMMENT ON COLUMN device_ownership_period.warehouse_name IS '仓库名称快照';
COMMENT ON COLUMN device_ownership_period.dept_id IS '科室';
COMMENT ON COLUMN device_ownership_period.dept_name IS '科室名称快照';
COMMENT ON COLUMN device_ownership_period.effective_from IS '生效起';
COMMENT ON COLUMN device_ownership_period.effective_to IS '生效止（空=当前开放段）';
COMMENT ON COLUMN device_ownership_period.change_reason IS '变更原因';
COMMENT ON COLUMN device_ownership_period.source_mode IS '生成方式';
COMMENT ON COLUMN device_ownership_period.source_biz_type IS '来源业务类型';
COMMENT ON COLUMN device_ownership_period.source_biz_id IS '来源业务主键';
COMMENT ON COLUMN device_ownership_period.source_biz_no IS '来源业务单号';
COMMENT ON COLUMN device_ownership_period.confirm_status IS '确认状态 draft|confirmed';
COMMENT ON COLUMN device_ownership_period.confirmed_at IS '确认时间';
COMMENT ON COLUMN device_ownership_period.confirmed_by IS '确认人';
COMMENT ON COLUMN device_ownership_period.confirmed_by_name IS '确认人姓名快照';
COMMENT ON COLUMN device_ownership_period.remark IS '备注';
COMMENT ON COLUMN device_ownership_period.created_at IS '创建时间';
COMMENT ON COLUMN device_ownership_period.updated_at IS '更新时间';
COMMENT ON COLUMN device_ownership_period.created_by IS '创建人';
COMMENT ON COLUMN device_ownership_period.updated_by IS '更新人';
COMMENT ON COLUMN device_ownership_period.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN device_ownership_period.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN device_ownership_period.is_deleted IS '软删标志';
COMMENT ON COLUMN device_ownership_period.deleted_at IS '删除时间';
COMMENT ON COLUMN device_ownership_period.deleted_by IS '删除人';
COMMENT ON COLUMN device_ownership_period.deleted_by_name IS '删除人姓名快照';

-- AST-PART-01 / AST-BF-01：非维修配件更换
CREATE TABLE device_part_replacement (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    spare_part_id UUID,
    part_code VARCHAR(50),
    part_name VARCHAR(200),
    part_specification TEXT,
    part_model VARCHAR(100),
    quantity DECIMAL(15,4),
    unit_price DECIMAL(15,2),
    total_price DECIMAL(15,2),
    supplier_id UUID,
    supplier_name VARCHAR(200),
    replaced_at TIMESTAMPTZ NOT NULL,
    source_mode VARCHAR(40) DEFAULT 'manual_backfill',
    confirm_status VARCHAR(20) NOT NULL DEFAULT 'draft',
    confirmed_at TIMESTAMPTZ,
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    part_channel VARCHAR(40),
    cost_bearer VARCHAR(40),
    vendor_company_name VARCHAR(200),
    workorder_id UUID,
    wo_no VARCHAR(30),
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
COMMENT ON TABLE device_part_replacement IS '非维修配件更换（AST-PART-01）';
COMMENT ON COLUMN device_part_replacement.device_id IS '设备';
COMMENT ON COLUMN device_part_replacement.device_code IS '设备编码冗余';
COMMENT ON COLUMN device_part_replacement.device_name IS '设备名称冗余';
COMMENT ON COLUMN device_part_replacement.spare_part_id IS '备件';
COMMENT ON COLUMN device_part_replacement.part_code IS '配件编码冗余';
COMMENT ON COLUMN device_part_replacement.part_name IS '配件名称冗余';
COMMENT ON COLUMN device_part_replacement.part_specification IS '配件规格冗余';
COMMENT ON COLUMN device_part_replacement.part_model IS '配件型号冗余';
COMMENT ON COLUMN device_part_replacement.quantity IS '数量';
COMMENT ON COLUMN device_part_replacement.unit_price IS '单价';
COMMENT ON COLUMN device_part_replacement.total_price IS '金额';
COMMENT ON COLUMN device_part_replacement.supplier_id IS '供应商';
COMMENT ON COLUMN device_part_replacement.supplier_name IS '供应商名称快照';
COMMENT ON COLUMN device_part_replacement.replaced_at IS '更换时间';
COMMENT ON COLUMN device_part_replacement.source_mode IS '生成方式';
COMMENT ON COLUMN device_part_replacement.confirm_status IS '确认状态 draft|confirmed';
COMMENT ON COLUMN device_part_replacement.confirmed_at IS '确认时间';
COMMENT ON COLUMN device_part_replacement.confirmed_by IS '确认人';
COMMENT ON COLUMN device_part_replacement.confirmed_by_name IS '确认人姓名快照';
COMMENT ON COLUMN device_part_replacement.part_channel IS '配件更换途径 repair|warranty|manual|other';
COMMENT ON COLUMN device_part_replacement.cost_bearer IS '费用承担方 hospital|dept|vendor|warranty|other';
COMMENT ON COLUMN device_part_replacement.vendor_company_name IS '维保/服务公司名称';
COMMENT ON COLUMN device_part_replacement.workorder_id IS '关联维修工单（AST-LC-UX-03）';
COMMENT ON COLUMN device_part_replacement.wo_no IS '工单号快照（W.6 / AST-LC-UX-03）';
COMMENT ON COLUMN device_part_replacement.remark IS '备注';
COMMENT ON COLUMN device_part_replacement.created_at IS '创建时间';
COMMENT ON COLUMN device_part_replacement.updated_at IS '更新时间';
COMMENT ON COLUMN device_part_replacement.created_by IS '创建人';
COMMENT ON COLUMN device_part_replacement.updated_by IS '更新人';
COMMENT ON COLUMN device_part_replacement.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN device_part_replacement.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN device_part_replacement.is_deleted IS '软删标志';
COMMENT ON COLUMN device_part_replacement.deleted_at IS '删除时间';
COMMENT ON COLUMN device_part_replacement.deleted_by IS '删除人';
COMMENT ON COLUMN device_part_replacement.deleted_by_name IS '删除人姓名快照';

-- AST-LOC-01：设备位置区间（楼层/房间）
CREATE TABLE device_location_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    location_floor VARCHAR(50),
    room_number VARCHAR(50),
    location_detail VARCHAR(200),
    building_id UUID,
    building_name VARCHAR(100),
    campus_id UUID,
    campus_name VARCHAR(100),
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
    deleted_by_name VARCHAR(100)
);
COMMENT ON TABLE device_location_period IS '设备位置区间（AST-LOC-01）';
COMMENT ON COLUMN device_location_period.device_id IS '设备';
COMMENT ON COLUMN device_location_period.device_code IS '设备编码冗余';
COMMENT ON COLUMN device_location_period.device_name IS '设备名称冗余';
COMMENT ON COLUMN device_location_period.location_floor IS '楼层快照';
COMMENT ON COLUMN device_location_period.room_number IS '房间号快照';
COMMENT ON COLUMN device_location_period.location_detail IS '位置详情快照';
COMMENT ON COLUMN device_location_period.building_id IS '建筑物';
COMMENT ON COLUMN device_location_period.building_name IS '建筑物名称快照';
COMMENT ON COLUMN device_location_period.campus_id IS '院区';
COMMENT ON COLUMN device_location_period.campus_name IS '院区名称快照';
COMMENT ON COLUMN device_location_period.effective_from IS '生效起';
COMMENT ON COLUMN device_location_period.effective_to IS '生效止（空=当前开放段）';
COMMENT ON COLUMN device_location_period.change_reason IS '变更原因';
COMMENT ON COLUMN device_location_period.source_mode IS '生成方式';
COMMENT ON COLUMN device_location_period.source_biz_type IS '来源业务类型';
COMMENT ON COLUMN device_location_period.source_biz_id IS '来源业务主键';
COMMENT ON COLUMN device_location_period.source_biz_no IS '来源业务单号';
COMMENT ON COLUMN device_location_period.confirm_status IS '确认状态 draft|confirmed';
COMMENT ON COLUMN device_location_period.confirmed_at IS '确认时间';
COMMENT ON COLUMN device_location_period.confirmed_by IS '确认人';
COMMENT ON COLUMN device_location_period.confirmed_by_name IS '确认人姓名快照';
COMMENT ON COLUMN device_location_period.remark IS '备注';
COMMENT ON COLUMN device_location_period.created_at IS '创建时间';
COMMENT ON COLUMN device_location_period.updated_at IS '更新时间';
COMMENT ON COLUMN device_location_period.created_by IS '创建人';
COMMENT ON COLUMN device_location_period.updated_by IS '更新人';
COMMENT ON COLUMN device_location_period.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN device_location_period.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN device_location_period.is_deleted IS '软删标志';
COMMENT ON COLUMN device_location_period.deleted_at IS '删除时间';
COMMENT ON COLUMN device_location_period.deleted_by IS '删除人';
COMMENT ON COLUMN device_location_period.deleted_by_name IS '删除人姓名快照';

-- AST-PERSON-01：责任人/保管人/领用人区间
CREATE TABLE device_person_period (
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

-- SHR-SHARED-HIST-01：公用设备标志区间
CREATE TABLE device_shared_period (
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
COMMENT ON COLUMN device_shared_period.remark IS '备注';
COMMENT ON COLUMN device_shared_period.created_at IS '创建时间';
COMMENT ON COLUMN device_shared_period.updated_at IS '更新时间';
COMMENT ON COLUMN device_shared_period.created_by IS '创建人';
COMMENT ON COLUMN device_shared_period.updated_by IS '更新人';
COMMENT ON COLUMN device_shared_period.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN device_shared_period.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN device_shared_period.is_deleted IS '软删标志';
COMMENT ON COLUMN device_shared_period.deleted_at IS '删除时间';
COMMENT ON COLUMN device_shared_period.deleted_by IS '删除人';
COMMENT ON COLUMN device_shared_period.deleted_by_name IS '删除人姓名快照';
COMMENT ON COLUMN device_shared_period.create_channel IS '制单途径 web/app/mp';
COMMENT ON COLUMN device_shared_period.update_channel IS '修改途径 web/app/mp';
COMMENT ON COLUMN device_shared_period.delete_channel IS '删除途径 web/app/mp';
CREATE INDEX IF NOT EXISTS idx_device_shared_period_device ON device_shared_period(device_id) WHERE is_deleted = 0;


-- PUR-CHAIN-01 / AST-LC-01：采购业务链 / 尝试 / 设备生命周期关联
CREATE TABLE purchase_biz_chain (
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

CREATE TABLE purchase_biz_attempt (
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

CREATE TABLE device_lifecycle_link (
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
CREATE TABLE device_lock_pair (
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

CREATE TABLE device_lock_bind_period (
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



-- AST-FIN-SYNC-01：财务台账同步入（软件壳；真接口待院方）
CREATE TABLE finance_asset_sync_batch (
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

CREATE TABLE finance_asset_sync_item (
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

-- SHR-UNMANNED-01：开锁/归还扫母端会话（审计；防重放）
CREATE TABLE device_lock_session (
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

-- SHR-UNMANNED-01 二期：授权名单（开关开启后可免借出审批直接开锁）
CREATE TABLE shared_unmanned_auth (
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

-- PUR-FRONT-01：招标前阶段单据（调研/工程师审核/论证/提报/上会）
CREATE TABLE purchase_front_stage (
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
    delete_channel VARCHAR(20),
    chk_param_ok SMALLINT,
    chk_site_ok SMALLINT,
    chk_qualification_ok SMALLINT,
    utilization_check_note TEXT,
    tco_precheck_note TEXT,
    demo_level VARCHAR(20),
    expected_annual_volume INTEGER,
    equip_original_value DECIMAL(15,2),
    annual_maint_cost DECIMAL(15,2),
    annual_consumable_cost DECIMAL(15,2),
    annual_energy_cost DECIMAL(15,2),
    annual_labor_cost DECIMAL(15,2),
    annual_operating_cost DECIMAL(15,2),
    unit_service_cost DECIMAL(15,4),
    payback_years DECIMAL(8,2),
    complementarity_note TEXT,
    procurement_suggestion VARCHAR(100)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_front_stage_no ON purchase_front_stage(stage_no) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_front_stage_chain ON purchase_front_stage(chain_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_front_stage_plan ON purchase_front_stage(plan_id) WHERE is_deleted = 0;
COMMENT ON TABLE purchase_front_stage IS '采购招标前阶段单据（PUR-FRONT-01）';
COMMENT ON COLUMN purchase_front_stage.stage IS 'demand_research/engineer_review/argumentation/demand_submit/meeting';
COMMENT ON COLUMN purchase_front_stage.result IS 'draft/in_progress/passed/rejected/cancelled/completed';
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

-- AST-GAP-REVIEW-01 / O-02：设备证照
CREATE TABLE device_license (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    license_type VARCHAR(40) NOT NULL,
    license_no VARCHAR(100),
    issue_date DATE,
    expiry_date DATE,
    issuer_name VARCHAR(200),
    file_url VARCHAR(500),
    file_name VARCHAR(200),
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
COMMENT ON TABLE device_license IS '设备证照（AST-GAP O-02）';
COMMENT ON COLUMN device_license.device_id IS '设备';
COMMENT ON COLUMN device_license.device_code IS '设备编码冗余';
COMMENT ON COLUMN device_license.device_name IS '设备名称冗余';
COMMENT ON COLUMN device_license.license_type IS '证照类型 registration|metrology|special|inspection|other';
COMMENT ON COLUMN device_license.license_no IS '证照编号';
COMMENT ON COLUMN device_license.issue_date IS '发证日期';
COMMENT ON COLUMN device_license.expiry_date IS '有效期至';
COMMENT ON COLUMN device_license.issuer_name IS '发证机关';
COMMENT ON COLUMN device_license.file_url IS '附件地址';
COMMENT ON COLUMN device_license.file_name IS '附件文件名';
COMMENT ON COLUMN device_license.remark IS '备注';
COMMENT ON COLUMN device_license.created_at IS '创建时间';
COMMENT ON COLUMN device_license.updated_at IS '更新时间';
COMMENT ON COLUMN device_license.created_by IS '创建人';
COMMENT ON COLUMN device_license.updated_by IS '更新人';
COMMENT ON COLUMN device_license.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN device_license.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN device_license.is_deleted IS '软删标志';
COMMENT ON COLUMN device_license.deleted_at IS '删除时间';
COMMENT ON COLUMN device_license.deleted_by IS '删除人';
COMMENT ON COLUMN device_license.deleted_by_name IS '删除人姓名快照';

-- AST-GAP-REVIEW-01 / O-03：培训与授权使用人
CREATE TABLE device_training_auth (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    user_id UUID,
    user_name VARCHAR(100),
    cert_name VARCHAR(200),
    cert_no VARCHAR(100),
    trained_at DATE,
    expiry_date DATE,
    auth_scope VARCHAR(100),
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
COMMENT ON TABLE device_training_auth IS '设备培训授权（AST-GAP O-03）';
COMMENT ON COLUMN device_training_auth.device_id IS '设备（暂必填；后续可空表示科室级）';
COMMENT ON COLUMN device_training_auth.device_code IS '设备编码冗余';
COMMENT ON COLUMN device_training_auth.device_name IS '设备名称冗余';
COMMENT ON COLUMN device_training_auth.user_id IS '授权人员';
COMMENT ON COLUMN device_training_auth.user_name IS '授权人员姓名快照';
COMMENT ON COLUMN device_training_auth.cert_name IS '证书名称';
COMMENT ON COLUMN device_training_auth.cert_no IS '证书编号';
COMMENT ON COLUMN device_training_auth.trained_at IS '培训/取证日期';
COMMENT ON COLUMN device_training_auth.expiry_date IS '授权有效期至';
COMMENT ON COLUMN device_training_auth.auth_scope IS '授权范围 operate|maintain|operate_maintain';
COMMENT ON COLUMN device_training_auth.remark IS '备注';
COMMENT ON COLUMN device_training_auth.created_at IS '创建时间';
COMMENT ON COLUMN device_training_auth.updated_at IS '更新时间';
COMMENT ON COLUMN device_training_auth.created_by IS '创建人';
COMMENT ON COLUMN device_training_auth.updated_by IS '更新人';
COMMENT ON COLUMN device_training_auth.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN device_training_auth.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN device_training_auth.is_deleted IS '软删标志';
COMMENT ON COLUMN device_training_auth.deleted_at IS '删除时间';
COMMENT ON COLUMN device_training_auth.deleted_by IS '删除人';
COMMENT ON COLUMN device_training_auth.deleted_by_name IS '删除人姓名快照';

-- AST-GAP-REVIEW-01 / O-04：设备档案/图片附件
CREATE TABLE device_archive_file (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    archive_type VARCHAR(40),
    title VARCHAR(200),
    file_url VARCHAR(500) NOT NULL,
    file_name VARCHAR(200),
    file_size BIGINT,
    content_type VARCHAR(100),
    version_no INTEGER DEFAULT 1,
    sort_order INTEGER NOT NULL DEFAULT 0,
    rotate_angle INTEGER NOT NULL DEFAULT 0,
    source VARCHAR(20),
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
COMMENT ON TABLE device_archive_file IS '设备档案附件（AST-GAP O-04）';
COMMENT ON COLUMN device_archive_file.device_id IS '设备';
COMMENT ON COLUMN device_archive_file.device_code IS '设备编码冗余';
COMMENT ON COLUMN device_archive_file.device_name IS '设备名称冗余';
COMMENT ON COLUMN device_archive_file.archive_type IS '档案类型 certificate|manual|tech_doc|other|image';
COMMENT ON COLUMN device_archive_file.title IS '标题';
COMMENT ON COLUMN device_archive_file.file_url IS '文件地址';
COMMENT ON COLUMN device_archive_file.file_name IS '文件名';
COMMENT ON COLUMN device_archive_file.file_size IS '文件大小（字节）';
COMMENT ON COLUMN device_archive_file.content_type IS 'MIME 类型';
COMMENT ON COLUMN device_archive_file.version_no IS '版本号';
COMMENT ON COLUMN device_archive_file.sort_order IS '类型内自定义排序（升序）';
COMMENT ON COLUMN device_archive_file.rotate_angle IS '预览旋转角 0/90/180/270';
COMMENT ON COLUMN device_archive_file.source IS '来源 upload|eloam|copy';
COMMENT ON COLUMN device_archive_file.remark IS '备注';
COMMENT ON COLUMN device_archive_file.created_at IS '创建时间';
COMMENT ON COLUMN device_archive_file.updated_at IS '更新时间';
COMMENT ON COLUMN device_archive_file.created_by IS '创建人';
COMMENT ON COLUMN device_archive_file.updated_by IS '更新人';
COMMENT ON COLUMN device_archive_file.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN device_archive_file.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN device_archive_file.is_deleted IS '软删标志';
COMMENT ON COLUMN device_archive_file.deleted_at IS '删除时间';
COMMENT ON COLUMN device_archive_file.deleted_by IS '删除人';
COMMENT ON COLUMN device_archive_file.deleted_by_name IS '删除人姓名快照';

-- AST-GAP-REVIEW-01 / O-01：UDI 变更历史
CREATE TABLE device_udi_history (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    udi_di VARCHAR(100),
    udi_pi VARCHAR(100),
    effective_from TIMESTAMPTZ NOT NULL,
    effective_to TIMESTAMPTZ,
    change_reason VARCHAR(40),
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
COMMENT ON TABLE device_udi_history IS '设备 UDI 变更历史（AST-GAP O-01）';
COMMENT ON COLUMN device_udi_history.device_id IS '设备';
COMMENT ON COLUMN device_udi_history.device_code IS '设备编码冗余';
COMMENT ON COLUMN device_udi_history.device_name IS '设备名称冗余';
COMMENT ON COLUMN device_udi_history.udi_di IS 'UDI DI 快照';
COMMENT ON COLUMN device_udi_history.udi_pi IS 'UDI PI 快照';
COMMENT ON COLUMN device_udi_history.effective_from IS '生效起';
COMMENT ON COLUMN device_udi_history.effective_to IS '生效止（空=当前开放段）';
COMMENT ON COLUMN device_udi_history.change_reason IS '变更原因';
COMMENT ON COLUMN device_udi_history.remark IS '备注';
COMMENT ON COLUMN device_udi_history.created_at IS '创建时间';
COMMENT ON COLUMN device_udi_history.updated_at IS '更新时间';
COMMENT ON COLUMN device_udi_history.created_by IS '创建人';
COMMENT ON COLUMN device_udi_history.updated_by IS '更新人';
COMMENT ON COLUMN device_udi_history.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN device_udi_history.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN device_udi_history.is_deleted IS '软删标志';
COMMENT ON COLUMN device_udi_history.deleted_at IS '删除时间';
COMMENT ON COLUMN device_udi_history.deleted_by IS '删除人';
COMMENT ON COLUMN device_udi_history.deleted_by_name IS '删除人姓名快照';

-- AST-GAP-REVIEW G5 / P-12：外部财务/金蝶等资产处置预留（不替代 device_scrap）
CREATE TABLE external_asset_disposition (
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
    create_channel VARCHAR(20),
    update_channel VARCHAR(20),
    delete_channel VARCHAR(20),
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
COMMENT ON TABLE external_asset_disposition IS '外部财务资产处置预留（AST-DISP-FIN / P-12；本期手工录入，金蝶对接另议）';
COMMENT ON COLUMN external_asset_disposition.source_system IS '来源系统：manual/kingdee/other';
COMMENT ON COLUMN external_asset_disposition.external_ref IS '外部单号/凭证号';
COMMENT ON COLUMN external_asset_disposition.sync_status IS '同步状态 pending/synced/failed/ignored';
COMMENT ON COLUMN external_asset_disposition.payload IS '原始报文或扩展字段';
COMMENT ON COLUMN external_asset_disposition.create_channel IS '登记途径 web/app/mp（MOB-CHANNEL）';
COMMENT ON COLUMN external_asset_disposition.update_channel IS '修改途径 web/app/mp';
COMMENT ON COLUMN external_asset_disposition.delete_channel IS '删除途径 web/app/mp';

-- 8.1 维保合同表
CREATE TABLE maintenance_contract (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    contract_code VARCHAR(30) UNIQUE NOT NULL,
    contract_name VARCHAR(200),
    supplier_id UUID REFERENCES supplier(id),
    start_date DATE,
    end_date DATE,
    contract_amount DECIMAL(15,2),
    coverage_type VARCHAR(20),
    covered_devices JSONB,
    response_time_hours INTEGER,
    preventive_visits_per_year INTEGER,
    contract_file_url VARCHAR(500),
    status VARCHAR(20) DEFAULT 'active',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE maintenance_contract IS '维保合同表';
COMMENT ON COLUMN maintenance_contract.id IS '主键';
COMMENT ON COLUMN maintenance_contract.contract_code IS '合同编码';
COMMENT ON COLUMN maintenance_contract.contract_name IS '合同名称';
COMMENT ON COLUMN maintenance_contract.supplier_id IS '供应商';
COMMENT ON COLUMN maintenance_contract.start_date IS '开始日期';
COMMENT ON COLUMN maintenance_contract.end_date IS '结束日期';
COMMENT ON COLUMN maintenance_contract.contract_amount IS 'contract金额';
COMMENT ON COLUMN maintenance_contract.coverage_type IS 'coverage type';
COMMENT ON COLUMN maintenance_contract.covered_devices IS 'covered devices';
COMMENT ON COLUMN maintenance_contract.response_time_hours IS 'response time hours';
COMMENT ON COLUMN maintenance_contract.preventive_visits_per_year IS 'preventive visits per year';
COMMENT ON COLUMN maintenance_contract.contract_file_url IS 'contractfile附件地址';
COMMENT ON COLUMN maintenance_contract.status IS '状态';
COMMENT ON COLUMN maintenance_contract.remark IS '备注';
COMMENT ON COLUMN maintenance_contract.created_at IS '创建时间';
COMMENT ON COLUMN maintenance_contract.updated_at IS '更新时间';

-- 8.2 维保履约记录表
CREATE TABLE maintenance_contract_fulfillment (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    contract_id UUID REFERENCES maintenance_contract(id),
    fulfillment_type VARCHAR(20),
    scheduled_date DATE,
    actual_date DATE,
    engineer_id UUID REFERENCES engineer(id),
    service_content TEXT,
    result_description TEXT,
    photos JSONB,
    signature_url VARCHAR(500),
    evaluation_rating INTEGER,
    evaluation_comment TEXT,
    status VARCHAR(20) DEFAULT 'completed',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE maintenance_contract_fulfillment IS '维保履约记录表';
COMMENT ON COLUMN maintenance_contract_fulfillment.id IS '主键';
COMMENT ON COLUMN maintenance_contract_fulfillment.contract_id IS '采购合同';
COMMENT ON COLUMN maintenance_contract_fulfillment.fulfillment_type IS 'fulfillment type';
COMMENT ON COLUMN maintenance_contract_fulfillment.scheduled_date IS 'scheduled日期';
COMMENT ON COLUMN maintenance_contract_fulfillment.actual_date IS 'actual日期';
COMMENT ON COLUMN maintenance_contract_fulfillment.engineer_id IS '关联工程师';
COMMENT ON COLUMN maintenance_contract_fulfillment.service_content IS 'service content';
COMMENT ON COLUMN maintenance_contract_fulfillment.result_description IS 'result description';
COMMENT ON COLUMN maintenance_contract_fulfillment.photos IS '现场照片JSON';
COMMENT ON COLUMN maintenance_contract_fulfillment.signature_url IS 'signature附件地址';
COMMENT ON COLUMN maintenance_contract_fulfillment.evaluation_rating IS 'evaluation rating';
COMMENT ON COLUMN maintenance_contract_fulfillment.evaluation_comment IS 'evaluation comment';
COMMENT ON COLUMN maintenance_contract_fulfillment.status IS '状态';
COMMENT ON COLUMN maintenance_contract_fulfillment.remark IS '备注';
COMMENT ON COLUMN maintenance_contract_fulfillment.created_at IS '创建时间';
COMMENT ON COLUMN maintenance_contract_fulfillment.updated_at IS '更新时间';

-- 8.3 维保付款记录表
CREATE TABLE maintenance_contract_payment (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    contract_id UUID REFERENCES maintenance_contract(id),
    payment_no VARCHAR(30) UNIQUE NOT NULL,
    payment_stage VARCHAR(50),
    payment_amount DECIMAL(15,2),
    payment_date DATE,
    invoice_no VARCHAR(50),
    invoice_url VARCHAR(500),
    status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE maintenance_contract_payment IS '维保付款记录表';
COMMENT ON COLUMN maintenance_contract_payment.id IS '主键';
COMMENT ON COLUMN maintenance_contract_payment.contract_id IS '采购合同';
COMMENT ON COLUMN maintenance_contract_payment.payment_no IS '付款编号';
COMMENT ON COLUMN maintenance_contract_payment.payment_stage IS 'payment stage';
COMMENT ON COLUMN maintenance_contract_payment.payment_amount IS 'payment金额';
COMMENT ON COLUMN maintenance_contract_payment.payment_date IS 'payment日期';
COMMENT ON COLUMN maintenance_contract_payment.invoice_no IS '发票编号';
COMMENT ON COLUMN maintenance_contract_payment.invoice_url IS 'invoice附件地址';
COMMENT ON COLUMN maintenance_contract_payment.status IS '状态';
COMMENT ON COLUMN maintenance_contract_payment.remark IS '备注';
COMMENT ON COLUMN maintenance_contract_payment.created_at IS '创建时间';
COMMENT ON COLUMN maintenance_contract_payment.updated_at IS '更新时间';

-- ================================================================================
-- 9. 特殊设备管理模块
-- ================================================================================
-- 9.1 生命支持类设备表
CREATE TABLE life_support_device (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID REFERENCES medical_device(id) UNIQUE,
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    criticality_level VARCHAR(20),
    backup_required BOOLEAN DEFAULT TRUE,
    standby_status VARCHAR(20) DEFAULT 'ready',
    last_test_date DATE,
    next_test_date DATE,
    emergency_protocol TEXT,
    responsible_person_id UUID REFERENCES sys_user(id),
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE life_support_device IS '生命支持类设备表';
COMMENT ON COLUMN life_support_device.id IS '主键';
COMMENT ON COLUMN life_support_device.device_id IS '关联设备';
COMMENT ON COLUMN life_support_device.device_code IS '设备编码';
COMMENT ON COLUMN life_support_device.device_name IS '设备名称';
COMMENT ON COLUMN life_support_device.criticality_level IS 'criticality level';
COMMENT ON COLUMN life_support_device.backup_required IS 'backup required';
COMMENT ON COLUMN life_support_device.standby_status IS 'standby status';
COMMENT ON COLUMN life_support_device.last_test_date IS 'lasttest日期';
COMMENT ON COLUMN life_support_device.next_test_date IS 'nexttest日期';
COMMENT ON COLUMN life_support_device.emergency_protocol IS 'emergency protocol';
COMMENT ON COLUMN life_support_device.responsible_person_id IS '关联responsibleperson';
COMMENT ON COLUMN life_support_device.remark IS '备注';
COMMENT ON COLUMN life_support_device.created_at IS '创建时间';
COMMENT ON COLUMN life_support_device.updated_at IS '更新时间';

-- 9.2 应急设备库表
CREATE TABLE emergency_device_pool (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    pool_name VARCHAR(200) NOT NULL,
    campus_id UUID REFERENCES campus(id),
    location VARCHAR(200),
    manager_id UUID REFERENCES sys_user(id),
    contact_phone VARCHAR(20),
    devices JSONB,
    is_available BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE emergency_device_pool IS '应急设备库表';
COMMENT ON COLUMN emergency_device_pool.id IS '主键';
COMMENT ON COLUMN emergency_device_pool.pool_name IS 'pool名称';
COMMENT ON COLUMN emergency_device_pool.campus_id IS '所属院区';
COMMENT ON COLUMN emergency_device_pool.location IS 'location';
COMMENT ON COLUMN emergency_device_pool.manager_id IS '关联负责人';
COMMENT ON COLUMN emergency_device_pool.contact_phone IS '联系电话';
COMMENT ON COLUMN emergency_device_pool.devices IS 'devices';
COMMENT ON COLUMN emergency_device_pool.is_available IS '是否available';
COMMENT ON COLUMN emergency_device_pool.remark IS '备注';
COMMENT ON COLUMN emergency_device_pool.created_at IS '创建时间';
COMMENT ON COLUMN emergency_device_pool.updated_at IS '更新时间';

-- 9.3 应急设备调配记录表
CREATE TABLE emergency_device_allocation (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    allocation_no VARCHAR(30) UNIQUE NOT NULL,
    device_id UUID REFERENCES medical_device(id),
    from_pool_id UUID REFERENCES emergency_device_pool(id),
    to_dept_id UUID REFERENCES department(id),
    applicant_id UUID REFERENCES sys_user(id),
    application_time TIMESTAMP WITH TIME ZONE NOT NULL,
    reason TEXT NOT NULL,
    urgency_level VARCHAR(20),
    approved_by UUID REFERENCES sys_user(id),
    approved_at TIMESTAMP WITH TIME ZONE,
    allocation_time TIMESTAMP WITH TIME ZONE,
    return_time TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE emergency_device_allocation IS '应急设备调配记录表';
COMMENT ON COLUMN emergency_device_allocation.id IS '主键';
COMMENT ON COLUMN emergency_device_allocation.allocation_no IS 'allocation编号';
COMMENT ON COLUMN emergency_device_allocation.device_id IS '关联设备';
COMMENT ON COLUMN emergency_device_allocation.from_pool_id IS '关联frompool';
COMMENT ON COLUMN emergency_device_allocation.to_dept_id IS '关联todept';
COMMENT ON COLUMN emergency_device_allocation.applicant_id IS '关联申请人';
COMMENT ON COLUMN emergency_device_allocation.application_time IS 'application time';
COMMENT ON COLUMN emergency_device_allocation.reason IS 'reason';
COMMENT ON COLUMN emergency_device_allocation.urgency_level IS 'urgency level';
COMMENT ON COLUMN emergency_device_allocation.approved_by IS '审核人';
COMMENT ON COLUMN emergency_device_allocation.approved_at IS '审核时间';
COMMENT ON COLUMN emergency_device_allocation.allocation_time IS 'allocation time';
COMMENT ON COLUMN emergency_device_allocation.return_time IS 'return time';
COMMENT ON COLUMN emergency_device_allocation.status IS '状态';
COMMENT ON COLUMN emergency_device_allocation.remark IS '备注';
COMMENT ON COLUMN emergency_device_allocation.created_at IS '创建时间';
COMMENT ON COLUMN emergency_device_allocation.updated_at IS '更新时间';

-- 9.4 特种设备表（放射、辐射类等）
CREATE TABLE special_device (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID REFERENCES medical_device(id) UNIQUE,
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    special_type VARCHAR(50),
    license_no VARCHAR(100),
    license_expiry_date DATE,
    operator_cert_required BOOLEAN DEFAULT TRUE,
    certified_operators UUID[],
    safety_measures TEXT,
    last_inspection_date DATE,
    next_inspection_date DATE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE special_device IS '特种设备表（放射、辐射类等）';
COMMENT ON COLUMN special_device.id IS '主键';
COMMENT ON COLUMN special_device.device_id IS '关联设备';
COMMENT ON COLUMN special_device.device_code IS '设备编码';
COMMENT ON COLUMN special_device.device_name IS '设备名称';
COMMENT ON COLUMN special_device.special_type IS 'special type';
COMMENT ON COLUMN special_device.license_no IS 'license编号';
COMMENT ON COLUMN special_device.license_expiry_date IS 'licenseexpiry日期';
COMMENT ON COLUMN special_device.operator_cert_required IS 'operator cert required';
COMMENT ON COLUMN special_device.certified_operators IS 'certified operators';
COMMENT ON COLUMN special_device.safety_measures IS 'safety measures';
COMMENT ON COLUMN special_device.last_inspection_date IS 'lastinspection日期';
COMMENT ON COLUMN special_device.next_inspection_date IS 'nextinspection日期';
COMMENT ON COLUMN special_device.remark IS '备注';
COMMENT ON COLUMN special_device.created_at IS '创建时间';
COMMENT ON COLUMN special_device.updated_at IS '更新时间';

-- 9.5 租赁设备表
CREATE TABLE leased_device (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID REFERENCES medical_device(id) UNIQUE,
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    lessor_id UUID REFERENCES supplier(id),
    lease_start_date DATE,
    lease_end_date DATE,
    monthly_rent DECIMAL(10,2),
    contract_no VARCHAR(50),
    contract_url VARCHAR(500),
    auto_renewal BOOLEAN DEFAULT FALSE,
    renewal_notice_days INTEGER DEFAULT 30,
    status VARCHAR(20) DEFAULT 'active',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE leased_device IS '租赁设备表';
COMMENT ON COLUMN leased_device.id IS '主键';
COMMENT ON COLUMN leased_device.device_id IS '关联设备';
COMMENT ON COLUMN leased_device.device_code IS '设备编码';
COMMENT ON COLUMN leased_device.device_name IS '设备名称';
COMMENT ON COLUMN leased_device.lessor_id IS '关联lessor';
COMMENT ON COLUMN leased_device.lease_start_date IS 'leasestart日期';
COMMENT ON COLUMN leased_device.lease_end_date IS 'leaseend日期';
COMMENT ON COLUMN leased_device.monthly_rent IS 'monthly rent';
COMMENT ON COLUMN leased_device.contract_no IS '合同编号';
COMMENT ON COLUMN leased_device.contract_url IS 'contract附件地址';
COMMENT ON COLUMN leased_device.auto_renewal IS 'auto renewal';
COMMENT ON COLUMN leased_device.renewal_notice_days IS 'renewal notice days';
COMMENT ON COLUMN leased_device.status IS '状态';
COMMENT ON COLUMN leased_device.remark IS '备注';
COMMENT ON COLUMN leased_device.created_at IS '创建时间';
COMMENT ON COLUMN leased_device.updated_at IS '更新时间';

-- 9.6 公用设备借调单
CREATE TABLE shared_device_loan (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    loan_no VARCHAR(30) UNIQUE NOT NULL,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    from_dept_id UUID REFERENCES department(id),
    to_dept_id UUID REFERENCES department(id),
    applicant_id UUID REFERENCES sys_user(id),
    loan_start DATE,
    loan_end DATE,
    fee_mode VARCHAR(20),
    fee_time_unit VARCHAR(10),
    fee_unit_price DECIMAL(12,2),
    billing_start_at TIMESTAMP WITH TIME ZONE,
    billing_end_at TIMESTAMP WITH TIME ZONE,
    reason TEXT,
    status VARCHAR(20) DEFAULT 'draft',
    approval_status VARCHAR(20) DEFAULT 'draft',
    approved_by UUID REFERENCES sys_user(id),
    approved_by_name VARCHAR(100),
    approved_at TIMESTAMP WITH TIME ZONE,
    loan_time TIMESTAMP WITH TIME ZONE,
    return_time TIMESTAMP WITH TIME ZONE,
    remark TEXT,
    create_channel VARCHAR(20),
    update_channel VARCHAR(20),
    submit_channel VARCHAR(20),
    confirm_channel VARCHAR(20),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE shared_device_loan IS '公用设备借调单';
COMMENT ON COLUMN shared_device_loan.loan_no IS '借调单号';
COMMENT ON COLUMN shared_device_loan.status IS '单据状态';
COMMENT ON COLUMN shared_device_loan.approved_by_name IS '审核人姓名快照（W.5）';
COMMENT ON COLUMN shared_device_loan.create_channel IS '制单途径 web/app/mp';
COMMENT ON COLUMN shared_device_loan.update_channel IS '修改途径 web/app/mp';
COMMENT ON COLUMN shared_device_loan.submit_channel IS '提交途径 web/app/mp';
COMMENT ON COLUMN shared_device_loan.confirm_channel IS '审核/借出途径 web/app/mp';


-- 9.7 公用设备归还单
CREATE TABLE shared_device_return (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    return_no VARCHAR(30) UNIQUE NOT NULL,
    loan_id UUID REFERENCES shared_device_loan(id),
    device_id UUID REFERENCES medical_device(id),
    return_date DATE,
    condition_desc TEXT,
    applicant_id UUID REFERENCES sys_user(id),
    status VARCHAR(20) DEFAULT 'pending',
    approval_status VARCHAR(20) DEFAULT 'pending',
    approved_by UUID REFERENCES sys_user(id),
    approved_by_name VARCHAR(100),
    approved_at TIMESTAMP WITH TIME ZONE,
    remark TEXT,
    create_channel VARCHAR(20),
    update_channel VARCHAR(20),
    submit_channel VARCHAR(20),
    confirm_channel VARCHAR(20),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE shared_device_return IS '公用设备归还单';
COMMENT ON COLUMN shared_device_return.approved_by_name IS '审核人姓名快照（W.5）';
COMMENT ON COLUMN shared_device_return.create_channel IS '制单途径 web/app/mp';
COMMENT ON COLUMN shared_device_return.update_channel IS '修改途径 web/app/mp';
COMMENT ON COLUMN shared_device_return.submit_channel IS '提交途径 web/app/mp';
COMMENT ON COLUMN shared_device_return.confirm_channel IS '审核途径 web/app/mp';


-- 9.8 公用设备借调收费
CREATE TABLE shared_device_fee (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    fee_no VARCHAR(30) UNIQUE NOT NULL,
    loan_id UUID REFERENCES shared_device_loan(id),
    loan_no VARCHAR(30),
    device_id UUID,
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    fee_amount DECIMAL(12,2) NOT NULL,
    fee_date DATE NOT NULL,
    paid_status VARCHAR(20) DEFAULT 'unpaid',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE shared_device_fee IS '公用设备借调收费单';
COMMENT ON COLUMN shared_device_fee.loan_no IS '借调单号快照（W.6）';
COMMENT ON COLUMN shared_device_fee.device_id IS '设备ID冗余（W.6 / AST-W01）';
COMMENT ON COLUMN shared_device_fee.device_code IS '设备编码快照';
COMMENT ON COLUMN shared_device_fee.device_name IS '设备名称快照';

-- 9.9 预防性维护（PM）模块
CREATE TABLE pm_type (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    type_code VARCHAR(30) NOT NULL UNIQUE,
    type_name VARCHAR(100) NOT NULL,
    risk_level VARCHAR(20) DEFAULT 'medium',
    sort_order INTEGER DEFAULT 0,
    description TEXT,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE pm_type IS '预防性维护类型表';

CREATE TABLE pm_template (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    template_code VARCHAR(30),
    template_name VARCHAR(200) NOT NULL,
    pm_type VARCHAR(30),
    pm_type_id UUID REFERENCES pm_type(id),
    category_id UUID REFERENCES medical_device_category(id),
    items JSONB NOT NULL DEFAULT '[]'::jsonb,
    description TEXT,
    estimated_duration INTEGER,
    cycle_type VARCHAR(20),
    cycle_value INTEGER,
    cycle_days INTEGER,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE pm_template IS '预防性维护模板表';
COMMENT ON COLUMN pm_template.cycle_type IS '周期类型（字典 cycle_type；OPS.15）';
COMMENT ON COLUMN pm_template.cycle_value IS '周期值（OPS.15）';
COMMENT ON COLUMN pm_template.cycle_days IS '周期天数（由类型×值计算；OPS.15.1）';


CREATE TABLE pm_template_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    template_id UUID NOT NULL REFERENCES pm_template(id) ON DELETE CASCADE,
    item_code VARCHAR(30),
    item_name VARCHAR(200) NOT NULL,
    item_content TEXT,
    standard_value VARCHAR(200),
    check_method VARCHAR(200),
    sort_order INTEGER DEFAULT 0,
    is_required BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE pm_template_item IS '预防性维护模板内容项';

CREATE TABLE pm_plan (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    plan_code VARCHAR(30),
    plan_no VARCHAR(30),
    plan_name VARCHAR(200),
    template_name VARCHAR(200),
    device_id UUID REFERENCES medical_device(id),
    template_id UUID REFERENCES pm_template(id),
    pm_type VARCHAR(30),
    pm_type_id UUID REFERENCES pm_type(id),
    cycle_type VARCHAR(20) NOT NULL DEFAULT 'month',
    cycle_value INTEGER,
    cycle_days INTEGER,
    next_due_date DATE,
    last_maintained_at DATE,
    reminder_days_before INTEGER DEFAULT 7,
    assigned_engineer_id UUID REFERENCES engineer(id),
    dept_id UUID REFERENCES department(id),
    status VARCHAR(20) DEFAULT 'active',
    approval_status VARCHAR(20) DEFAULT 'draft',
    created_by UUID REFERENCES sys_user(id),
    created_by_name VARCHAR(100),
    approved_by UUID REFERENCES sys_user(id),
    approved_by_name VARCHAR(100),
    approved_at TIMESTAMP WITH TIME ZONE,
    assigned_user_id UUID REFERENCES sys_user(id),
    assigned_user_name VARCHAR(100),
    campus_id UUID,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE pm_plan IS '预防性维护计划表';
COMMENT ON COLUMN pm_plan.cycle_days IS '周期天数（由类型×值计算；OPS.15.1）';
COMMENT ON COLUMN pm_plan.plan_no IS '计划单号（OPS.14）';
COMMENT ON COLUMN pm_plan.template_name IS '模板名称快照';
COMMENT ON COLUMN pm_plan.assigned_user_name IS '责任人姓名快照（W.5）';
COMMENT ON COLUMN pm_plan.approved_by_name IS '审核人姓名快照（W.5）';
COMMENT ON COLUMN pm_plan.created_by_name IS '制单人姓名快照（W.5）';


CREATE TABLE pm_plan_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    plan_id UUID NOT NULL REFERENCES pm_plan(id) ON DELETE CASCADE,
    plan_no VARCHAR(30),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    dept_id UUID REFERENCES department(id),
    last_done_date DATE,
    next_due_date DATE,
    assigned_user_id UUID REFERENCES sys_user(id),
    assigned_user_name VARCHAR(100),
    item_status VARCHAR(20) DEFAULT 'active',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ,
    deleted_by UUID,
    deleted_by_name VARCHAR(100)
);
COMMENT ON TABLE pm_plan_item IS '预防性维护计划明细（按设备）';


CREATE TABLE pm_execution (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    execution_no VARCHAR(30) UNIQUE NOT NULL,
    plan_id UUID REFERENCES pm_plan(id),
    plan_no VARCHAR(30),
    source_type VARCHAR(20) DEFAULT 'from_plan',
    template_name VARCHAR(200),
    template_id UUID REFERENCES pm_template(id),
    pm_type_id UUID REFERENCES pm_type(id),
    planned_date DATE,
    assigned_engineer_id UUID REFERENCES engineer(id),
    executor_id UUID REFERENCES sys_user(id),
    executor_name VARCHAR(100),
    assigned_user_id UUID REFERENCES sys_user(id),
    assigned_user_name VARCHAR(100),
    execute_start_time TIMESTAMP WITH TIME ZONE,
    execute_end_time TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) DEFAULT 'draft',
    submitter_id UUID REFERENCES sys_user(id),
    submitter_name VARCHAR(100),
    submitted_at TIMESTAMP WITH TIME ZONE,
    auditor_id UUID REFERENCES sys_user(id),
    auditor_name VARCHAR(100),
    audited_at TIMESTAMP WITH TIME ZONE,
    audit_comment TEXT,
    execution_channel VARCHAR(20),
    create_channel VARCHAR(20),
    submit_channel VARCHAR(20),
    audit_channel VARCHAR(20),
    delete_channel VARCHAR(20),
    update_channel VARCHAR(20),
    execution_kind VARCHAR(20) DEFAULT 'due',
    backfill_next_due_date DATE,
    cycle_type VARCHAR(20),
    cycle_value INTEGER,
    cycle_days INTEGER,
    created_by UUID REFERENCES sys_user(id),
    created_by_name VARCHAR(100),
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE pm_execution IS '预防性维护执行单';
COMMENT ON COLUMN pm_execution.created_by_name IS '制单人姓名快照（W.5）';
COMMENT ON COLUMN pm_execution.execution_channel IS '兼容保留（OPS.16.9）；业务途径见 OPS.16.10';
COMMENT ON COLUMN pm_execution.create_channel IS '制单途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN pm_execution.submit_channel IS '提交途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN pm_execution.audit_channel IS '审核途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN pm_execution.delete_channel IS '删除途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN pm_execution.update_channel IS '修改途径 web/app/mp（OPS.16.29）';
COMMENT ON COLUMN pm_execution.execution_kind IS 'due=到期执行 backfill=执行补录（OPS.16.12）';
COMMENT ON COLUMN pm_execution.backfill_next_due_date IS '补录可选下次到期（OPS.16.12）';
COMMENT ON COLUMN pm_execution.cycle_type IS '周期类型（OPS.16.15）';
COMMENT ON COLUMN pm_execution.cycle_value IS '周期值（OPS.16.15）';
COMMENT ON COLUMN pm_execution.cycle_days IS '周期天数（OPS.16.15）';

CREATE TABLE pm_execution_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    execution_id UUID NOT NULL REFERENCES pm_execution(id) ON DELETE CASCADE,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    dept_id UUID REFERENCES department(id),
    plan_id UUID REFERENCES pm_plan(id),
    plan_item_id UUID,
    execution_no VARCHAR(30),
    executor_id UUID REFERENCES sys_user(id),
    executor_name VARCHAR(100),
    start_time TIMESTAMP WITH TIME ZONE,
    end_time TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) DEFAULT 'pending',
    overall_result VARCHAR(20),
    issues_found TEXT,
    photos JSONB,
    signature_url VARCHAR(500),
    execution_channel VARCHAR(20),
    confirm_channel VARCHAR(20),
    update_channel VARCHAR(20),
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    confirmed_at TIMESTAMP WITH TIME ZONE,
    row_version INTEGER NOT NULL DEFAULT 1,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE pm_execution_item IS '预防性维护执行明细';
COMMENT ON COLUMN pm_execution_item.execution_channel IS '执行途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN pm_execution_item.confirm_channel IS '确认途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN pm_execution_item.update_channel IS '修改途径 web/app/mp（OPS.16.29）';
COMMENT ON COLUMN pm_execution_item.confirmed_by IS '确认人（OPS.16.14）';
COMMENT ON COLUMN pm_execution_item.confirmed_by_name IS '确认人姓名快照（OPS.16.14）';
COMMENT ON COLUMN pm_execution_item.confirmed_at IS '确认时间（OPS.16.14）';

CREATE TABLE pm_execution_result (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    execution_item_id UUID NOT NULL REFERENCES pm_execution_item(id) ON DELETE CASCADE,
    template_item_id UUID REFERENCES pm_template_item(id),
    item_name VARCHAR(200) NOT NULL,
    item_content TEXT,
    standard_value VARCHAR(200),
    check_method VARCHAR(200),
    sort_order INTEGER DEFAULT 0,
    is_required BOOLEAN DEFAULT TRUE,
    result_value VARCHAR(500),
    photos JSONB,
    row_version INTEGER NOT NULL DEFAULT 1,
    result_status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE pm_execution_result IS '预防性维护执行结果';

-- ================================================================================
-- 10. 效益分析模块
-- ================================================================================
-- 10.1 设备使用记录表（从HIS/PACS/LIS采集）
CREATE TABLE device_usage_record (
    id BIGSERIAL PRIMARY KEY,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    usage_date DATE NOT NULL,
    usage_hours DECIMAL(10,2),
    patient_count INTEGER DEFAULT 0,
    examination_count INTEGER DEFAULT 0,
    revenue DECIMAL(15,2) DEFAULT 0,
    data_source VARCHAR(20),
    source_record_id VARCHAR(100),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE device_usage_record IS '设备使用记录表（从HIS/PACS/LIS采集）';
COMMENT ON COLUMN device_usage_record.id IS '主键';
COMMENT ON COLUMN device_usage_record.device_id IS '关联设备';
COMMENT ON COLUMN device_usage_record.device_code IS '设备编码';
COMMENT ON COLUMN device_usage_record.device_name IS '设备名称';
COMMENT ON COLUMN device_usage_record.usage_date IS 'usage日期';
COMMENT ON COLUMN device_usage_record.usage_hours IS 'usage hours';
COMMENT ON COLUMN device_usage_record.patient_count IS 'patient数量';
COMMENT ON COLUMN device_usage_record.examination_count IS 'examination数量';
COMMENT ON COLUMN device_usage_record.revenue IS 'revenue';
COMMENT ON COLUMN device_usage_record.data_source IS 'data source';
COMMENT ON COLUMN device_usage_record.source_record_id IS '关联sourcerecord';
COMMENT ON COLUMN device_usage_record.created_at IS '创建时间';

-- 10.2 设备成本记录表
CREATE TABLE device_cost_record (
    id BIGSERIAL PRIMARY KEY,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    cost_date DATE NOT NULL,
    cost_type VARCHAR(50) NOT NULL,
    cost_amount DECIMAL(15,2) NOT NULL,
    description TEXT,
    invoice_no VARCHAR(50),
    data_source VARCHAR(20) DEFAULT 'manual',
    source_record_id VARCHAR(100),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE device_cost_record IS '设备成本记录表';
COMMENT ON COLUMN device_cost_record.id IS '主键';
COMMENT ON COLUMN device_cost_record.device_id IS '关联设备';
COMMENT ON COLUMN device_cost_record.device_code IS '设备编码';
COMMENT ON COLUMN device_cost_record.device_name IS '设备名称';
COMMENT ON COLUMN device_cost_record.cost_date IS 'cost日期';
COMMENT ON COLUMN device_cost_record.cost_type IS 'cost type';
COMMENT ON COLUMN device_cost_record.cost_amount IS 'cost金额';
COMMENT ON COLUMN device_cost_record.description IS '描述';
COMMENT ON COLUMN device_cost_record.invoice_no IS '发票编号';
COMMENT ON COLUMN device_cost_record.data_source IS 'data source';
COMMENT ON COLUMN device_cost_record.source_record_id IS '关联sourcerecord';
COMMENT ON COLUMN device_cost_record.created_at IS '创建时间';

-- 10.3 设备效益分析汇总表（按月聚合）
CREATE TABLE device_benefit_summary (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    summary_year INTEGER NOT NULL,
    summary_month INTEGER NOT NULL,
    total_revenue DECIMAL(15,2) DEFAULT 0,
    total_cost DECIMAL(15,2) DEFAULT 0,
    net_profit DECIMAL(15,2) DEFAULT 0,
    profit_rate DECIMAL(10,4),
    usage_hours DECIMAL(10,2),
    patient_count INTEGER,
    utilization_rate DECIMAL(10,4),
    maintenance_cost DECIMAL(15,2),
    repair_cost DECIMAL(15,2),
    depreciation_cost DECIMAL(15,2),
    benefit_level VARCHAR(20),
    benefit_score DECIMAL(10,2),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(device_id, summary_year, summary_month)
);
COMMENT ON TABLE device_benefit_summary IS '设备效益分析汇总表（按月聚合）';
COMMENT ON COLUMN device_benefit_summary.id IS '主键';
COMMENT ON COLUMN device_benefit_summary.device_id IS '关联设备';
COMMENT ON COLUMN device_benefit_summary.device_code IS '设备编码';
COMMENT ON COLUMN device_benefit_summary.device_name IS '设备名称';
COMMENT ON COLUMN device_benefit_summary.summary_year IS 'summary year';
COMMENT ON COLUMN device_benefit_summary.summary_month IS 'summary month';
COMMENT ON COLUMN device_benefit_summary.total_revenue IS 'total revenue';
COMMENT ON COLUMN device_benefit_summary.total_cost IS 'total cost';
COMMENT ON COLUMN device_benefit_summary.net_profit IS 'net profit';
COMMENT ON COLUMN device_benefit_summary.profit_rate IS 'profit rate';
COMMENT ON COLUMN device_benefit_summary.usage_hours IS 'usage hours';
COMMENT ON COLUMN device_benefit_summary.patient_count IS 'patient数量';
COMMENT ON COLUMN device_benefit_summary.utilization_rate IS 'utilization rate';
COMMENT ON COLUMN device_benefit_summary.maintenance_cost IS 'maintenance cost';
COMMENT ON COLUMN device_benefit_summary.repair_cost IS 'repair cost';
COMMENT ON COLUMN device_benefit_summary.depreciation_cost IS 'depreciation cost';
COMMENT ON COLUMN device_benefit_summary.benefit_level IS 'benefit level';
COMMENT ON COLUMN device_benefit_summary.benefit_score IS 'benefit score';
COMMENT ON COLUMN device_benefit_summary.created_at IS '创建时间';
COMMENT ON COLUMN device_benefit_summary.updated_at IS '更新时间';

-- 10.4 HIS收费对照表
CREATE TABLE benefit_mapping (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    his_item_code VARCHAR(50),
    his_item_name VARCHAR(200),
    pacs_modality VARCHAR(50),
    charge_code VARCHAR(50),
    charge_name VARCHAR(200),
    unit_price DECIMAL(12,2) DEFAULT 0,
    revenue_ratio DECIMAL(8,4) DEFAULT 100,
    effective_from DATE,
    effective_to DATE,
    change_reason VARCHAR(500),
    is_active BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE benefit_mapping IS 'HIS收费项目与设备对照表（区间履历 ANA-MAP-PERIOD-01）';
COMMENT ON COLUMN benefit_mapping.revenue_ratio IS '收益比例百分比';
COMMENT ON COLUMN benefit_mapping.effective_from IS '对照生效起（含）';
COMMENT ON COLUMN benefit_mapping.effective_to IS '对照生效止（不含）；空=当前有效';

-- BEN-SEED-01：演示 HIS/LIS/PACS 收费项目与明细
CREATE TABLE IF NOT EXISTS demo_his_charge_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    item_code VARCHAR(50) NOT NULL,
    item_name VARCHAR(200) NOT NULL,
    unit_price DECIMAL(12,2) DEFAULT 0,
    modality VARCHAR(50),
    source_system VARCHAR(20) DEFAULT 'HIS',
    is_active BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE demo_his_charge_item IS '演示收费项目（BEN-SEED-01）';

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
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE demo_his_charge_detail IS '演示收费明细（BEN-SEED-01）';

-- ================================================================================
-- 10.5 电流监测模块
-- ================================================================================
CREATE TABLE power_base_station (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    station_code VARCHAR(50) NOT NULL UNIQUE,
    station_name VARCHAR(200) NOT NULL,
    campus_id UUID REFERENCES campus(id),
    location VARCHAR(200),
    ip_address VARCHAR(50),
    protocol_type VARCHAR(30) DEFAULT 'mqtt',
    status VARCHAR(20) DEFAULT 'online',
    is_active BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE power_base_station IS '电流监测基站表';

CREATE TABLE power_tag (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    tag_code VARCHAR(50) NOT NULL UNIQUE,
    tag_name VARCHAR(200) NOT NULL,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    station_id UUID REFERENCES power_base_station(id),
    rated_power DECIMAL(10,2),
    install_date DATE,
    is_active BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE power_tag IS '电流监测标签表';
COMMENT ON COLUMN power_tag.device_code IS '关联设备编码（冗余）';
COMMENT ON COLUMN power_tag.device_name IS '关联设备名称（冗余）';

CREATE TABLE power_device_status (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID REFERENCES medical_device(id),
    tag_id UUID REFERENCES power_tag(id) UNIQUE,
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    current_amp DECIMAL(10,3),
    voltage DECIMAL(10,2),
    power_watt DECIMAL(10,2),
    work_state VARCHAR(20) DEFAULT 'offline',
    collected_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE power_device_status IS '设备电流实时状态表';

CREATE TABLE power_monitor_record (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID REFERENCES medical_device(id),
    tag_id UUID REFERENCES power_tag(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    record_date DATE NOT NULL,
    run_hours DECIMAL(8,2) DEFAULT 0,
    idle_hours DECIMAL(8,2) DEFAULT 0,
    offline_hours DECIMAL(8,2) DEFAULT 0,
    avg_current DECIMAL(10,3),
    peak_current DECIMAL(10,3),
    energy_kwh DECIMAL(12,3) DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(device_id, record_date)
);
COMMENT ON TABLE power_monitor_record IS '电流监测日记录表';

CREATE TABLE power_current_reading (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    tag_id UUID REFERENCES power_tag(id),
    tag_code VARCHAR(50),
    station_id UUID REFERENCES power_base_station(id),
    station_code VARCHAR(50),
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    current_ma DECIMAL(12,3) NOT NULL,
    read_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE power_current_reading IS '电流原始读数表';
COMMENT ON COLUMN power_current_reading.tag_code IS '标签编码（冗余）';
COMMENT ON COLUMN power_current_reading.station_code IS '基站编码（冗余）';
COMMENT ON COLUMN power_current_reading.current_ma IS '电流读数(mA)';
COMMENT ON COLUMN power_current_reading.read_at IS '读取时间';
COMMENT ON COLUMN power_current_reading.created_at IS '入库时间';

CREATE TABLE power_tag_bind_log (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    tag_id UUID NOT NULL REFERENCES power_tag(id),
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    bound_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    unbound_at TIMESTAMP WITH TIME ZONE,
    operator_id UUID,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE power_tag_bind_log IS '电流标签设备绑定历史';

-- ================================================================================
-- 11. 系统配置与字典表
-- ================================================================================
-- 11.1 系统参数表
CREATE TABLE sys_config (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    config_key VARCHAR(100) UNIQUE NOT NULL,
    config_value TEXT,
    config_type VARCHAR(20),
    description TEXT,
    is_system BOOLEAN DEFAULT FALSE,
    category_code VARCHAR(20),
    category_name VARCHAR(100),
    item_code VARCHAR(20),
    item_name VARCHAR(200),
    value1 TEXT,
    value2 TEXT,
    value3 TEXT,
    value4 TEXT,
    value5 TEXT,
    value6 TEXT,
    sort_order INTEGER DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE sys_config IS '系统参数表';
COMMENT ON COLUMN sys_config.id IS '主键';
COMMENT ON COLUMN sys_config.config_key IS 'config key';
COMMENT ON COLUMN sys_config.config_value IS 'config value';
COMMENT ON COLUMN sys_config.config_type IS 'config type';
COMMENT ON COLUMN sys_config.description IS '描述';
COMMENT ON COLUMN sys_config.is_system IS '是否system';
COMMENT ON COLUMN sys_config.created_at IS '创建时间';
COMMENT ON COLUMN sys_config.updated_at IS '更新时间';

-- 11.2 数据字典表
CREATE TABLE sys_dict (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    dict_type VARCHAR(50) NOT NULL,
    dict_code VARCHAR(50) NOT NULL,
    dict_label VARCHAR(100) NOT NULL,
    dict_value VARCHAR(100),
    sort_order INTEGER DEFAULT 0,
    is_active BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(dict_type, dict_code)
);
COMMENT ON TABLE sys_dict IS '数据字典表';
COMMENT ON COLUMN sys_dict.id IS '主键';
COMMENT ON COLUMN sys_dict.dict_type IS 'dict type';
COMMENT ON COLUMN sys_dict.dict_code IS 'dict编码';
COMMENT ON COLUMN sys_dict.dict_label IS 'dict label';
COMMENT ON COLUMN sys_dict.dict_value IS 'dict value';
COMMENT ON COLUMN sys_dict.sort_order IS '排序号';
COMMENT ON COLUMN sys_dict.is_active IS '是否启用';
COMMENT ON COLUMN sys_dict.remark IS '备注';
COMMENT ON COLUMN sys_dict.created_at IS '创建时间';

-- 11.3 消息通知表
CREATE TABLE sys_notification (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    title VARCHAR(200) NOT NULL,
    content TEXT,
    notification_type VARCHAR(20),
    target_users UUID[],
    target_roles UUID[],
    target_depts UUID[],
    priority VARCHAR(20) DEFAULT 'normal',
    is_read BOOLEAN DEFAULT FALSE,
    read_at TIMESTAMP WITH TIME ZONE,
    read_channel VARCHAR(20),
    related_entity_type VARCHAR(50),
    related_entity_id UUID,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE sys_notification IS 'sys notification';
COMMENT ON COLUMN sys_notification.id IS '主键';
COMMENT ON COLUMN sys_notification.title IS '标题';
COMMENT ON COLUMN sys_notification.content IS '内容';
COMMENT ON COLUMN sys_notification.notification_type IS '通知类型';
COMMENT ON COLUMN sys_notification.target_users IS '通知目标用户列表';
COMMENT ON COLUMN sys_notification.target_roles IS '通知目标角色列表';
COMMENT ON COLUMN sys_notification.target_depts IS '通知目标科室列表';
COMMENT ON COLUMN sys_notification.priority IS '优先级';
COMMENT ON COLUMN sys_notification.is_read IS '是否已读';
COMMENT ON COLUMN sys_notification.read_at IS '已读时间';
COMMENT ON COLUMN sys_notification.read_channel IS '已读途径 web/app/mp';
COMMENT ON COLUMN sys_notification.related_entity_type IS '关联业务类型';
COMMENT ON COLUMN sys_notification.related_entity_id IS '关联业务主键';
COMMENT ON COLUMN sys_notification.created_at IS '创建时间';

-- ================================================================================
-- 12. 视图和函数
-- ================================================================================
-- 12.1 设备完整信息视图
CREATE VIEW v_device_full_info AS
SELECT
    d.id,
    d.device_code,
    d.device_name,
    d.brand,
    d.model,
    d.serial_number,
    mc.category_name,
    m.manufacturer_name,
    s.supplier_name,
    d.original_value,
    d.net_value,
    c.campus_name,
    b.building_name,
    dept.dept_name,
    d.location_detail,
    d.enable_date,
    d.warranty_end_date,
    d.device_status,
    d.risk_level,
    d.is_life_support,
    d.is_emergency,
    d.created_at
FROM medical_device d
LEFT JOIN medical_device_category mc ON d.category_id = mc.id
LEFT JOIN manufacturer m ON d.manufacturer_id = m.id
LEFT JOIN supplier s ON d.supplier_id = s.id
LEFT JOIN campus c ON d.campus_id = c.id
LEFT JOIN building b ON d.building_id = b.id
LEFT JOIN department dept ON d.dept_id = dept.id;

COMMENT ON VIEW v_device_full_info IS '设备完整信息视图';
COMMENT ON COLUMN v_device_full_info.id IS '设备主键';
COMMENT ON COLUMN v_device_full_info.device_code IS '设备编码';
COMMENT ON COLUMN v_device_full_info.device_name IS '设备名称';
COMMENT ON COLUMN v_device_full_info.brand IS '品牌';
COMMENT ON COLUMN v_device_full_info.model IS '型号';
COMMENT ON COLUMN v_device_full_info.serial_number IS '出厂序列号';
COMMENT ON COLUMN v_device_full_info.category_name IS '分类名称';
COMMENT ON COLUMN v_device_full_info.manufacturer_name IS '生产厂商';
COMMENT ON COLUMN v_device_full_info.supplier_name IS '供应商';
COMMENT ON COLUMN v_device_full_info.original_value IS '原值';
COMMENT ON COLUMN v_device_full_info.net_value IS '净值';
COMMENT ON COLUMN v_device_full_info.campus_name IS '院区名称';
COMMENT ON COLUMN v_device_full_info.building_name IS '建筑物名称';
COMMENT ON COLUMN v_device_full_info.dept_name IS '科室名称';
COMMENT ON COLUMN v_device_full_info.location_detail IS '位置详情';
COMMENT ON COLUMN v_device_full_info.enable_date IS '启用日期';
COMMENT ON COLUMN v_device_full_info.warranty_end_date IS '保修截止日期';
COMMENT ON COLUMN v_device_full_info.device_status IS '设备状态';
COMMENT ON COLUMN v_device_full_info.risk_level IS '风险等级';
COMMENT ON COLUMN v_device_full_info.is_life_support IS '是否生命支持设备';
COMMENT ON COLUMN v_device_full_info.is_emergency IS '是否应急设备';
COMMENT ON COLUMN v_device_full_info.created_at IS '创建时间';

-- 12.2 设备效益分析视图
CREATE VIEW v_device_benefit AS
SELECT
    d.device_code,
    d.device_name,
    d.dept_id,
    dept.dept_name,
    bs.summary_year,
    bs.summary_month,
    bs.total_revenue,
    bs.total_cost,
    bs.net_profit,
    bs.profit_rate,
    bs.utilization_rate,
    bs.benefit_level
FROM device_benefit_summary bs
JOIN medical_device d ON bs.device_id = d.id
LEFT JOIN department dept ON d.dept_id = dept.id;

COMMENT ON VIEW v_device_benefit IS '设备效益分析视图';
COMMENT ON COLUMN v_device_benefit.device_code IS '设备编码';
COMMENT ON COLUMN v_device_benefit.device_name IS '设备名称';
COMMENT ON COLUMN v_device_benefit.dept_id IS '所属科室';
COMMENT ON COLUMN v_device_benefit.dept_name IS '科室名称';
COMMENT ON COLUMN v_device_benefit.summary_year IS '汇总年度';
COMMENT ON COLUMN v_device_benefit.summary_month IS '汇总月份';
COMMENT ON COLUMN v_device_benefit.total_revenue IS '总收入';
COMMENT ON COLUMN v_device_benefit.total_cost IS '总成本';
COMMENT ON COLUMN v_device_benefit.net_profit IS '净利润';
COMMENT ON COLUMN v_device_benefit.profit_rate IS '利润率';
COMMENT ON COLUMN v_device_benefit.utilization_rate IS '使用率';
COMMENT ON COLUMN v_device_benefit.benefit_level IS '效益等级';

-- notification table for tenant schema
CREATE TABLE IF NOT EXISTS notification_message (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    title VARCHAR(200) NOT NULL,
    content TEXT,
    message_type VARCHAR(50) DEFAULT 'system',
    is_read BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE notification_message IS '设备效益分析视图';
COMMENT ON COLUMN notification_message.id IS '主键';
COMMENT ON COLUMN notification_message.title IS '标题';
COMMENT ON COLUMN notification_message.content IS '内容';
COMMENT ON COLUMN notification_message.message_type IS '消息类型';
COMMENT ON COLUMN notification_message.is_read IS '是否已读';
COMMENT ON COLUMN notification_message.created_at IS '创建时间';

-- MEIS V2.0 tenant schema extensions
-- device outbound
CREATE TABLE IF NOT EXISTS device_outbound (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    outbound_no VARCHAR(30) UNIQUE NOT NULL,
    outbound_type VARCHAR(30) DEFAULT 'requisition',
    dept_id UUID REFERENCES department(id),
    receiver_id UUID REFERENCES sys_user(id),
    receiver_name VARCHAR(100),
    warehouse_id UUID REFERENCES warehouse(id),
    outbound_date DATE,
    purpose TEXT,
    is_urgent BOOLEAN DEFAULT FALSE,
    doc_status VARCHAR(20) DEFAULT 'draft',
    status VARCHAR(20) DEFAULT 'draft',
    approval_status VARCHAR(20) DEFAULT 'draft',
    operator_id UUID REFERENCES sys_user(id),
    operator_name VARCHAR(100),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE device_outbound IS 'device outbound';
COMMENT ON COLUMN device_outbound.id IS '主键';
COMMENT ON COLUMN device_outbound.outbound_no IS '出库编号';
COMMENT ON COLUMN device_outbound.outbound_type IS 'outbound type';
COMMENT ON COLUMN device_outbound.dept_id IS '所属科室';
COMMENT ON COLUMN device_outbound.receiver_id IS '关联领用人';
COMMENT ON COLUMN device_outbound.outbound_date IS 'outbound日期';
COMMENT ON COLUMN device_outbound.purpose IS 'purpose';
COMMENT ON COLUMN device_outbound.is_urgent IS '是否urgent';
COMMENT ON COLUMN device_outbound.doc_status IS 'doc status';
COMMENT ON COLUMN device_outbound.operator_id IS '关联操作人';
COMMENT ON COLUMN device_outbound.created_at IS '创建时间';
COMMENT ON COLUMN device_outbound.updated_at IS '更新时间';
COMMENT ON COLUMN device_outbound.receiver_name IS '领用人姓名快照（W.5）';
COMMENT ON COLUMN device_outbound.operator_name IS '经办人姓名快照（W.5）';
COMMENT ON COLUMN device_outbound.warehouse_id IS '出库库房';
COMMENT ON COLUMN device_outbound.status IS '业务状态';
COMMENT ON COLUMN device_outbound.approval_status IS '审批状态';



CREATE TABLE IF NOT EXISTS device_outbound_item (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    outbound_id UUID NOT NULL REFERENCES device_outbound(id) ON DELETE CASCADE,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    quantity INTEGER DEFAULT 1,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE device_outbound_item IS 'device outbound item';
COMMENT ON COLUMN device_outbound_item.id IS '主键';
COMMENT ON COLUMN device_outbound_item.outbound_id IS '关联出库';
COMMENT ON COLUMN device_outbound_item.device_id IS '关联设备';
COMMENT ON COLUMN device_outbound_item.device_code IS '设备编码';
COMMENT ON COLUMN device_outbound_item.device_name IS '设备名称';
COMMENT ON COLUMN device_outbound_item.quantity IS '数量';
COMMENT ON COLUMN device_outbound_item.created_at IS '创建时间';

-- approval workflow
CREATE TABLE IF NOT EXISTS sys_approval_flow (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    flow_code VARCHAR(50) UNIQUE NOT NULL,
    flow_name VARCHAR(100) NOT NULL,
    business_type VARCHAR(50) NOT NULL,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE sys_approval_flow IS 'sys approval flow';
COMMENT ON COLUMN sys_approval_flow.id IS '主键';
COMMENT ON COLUMN sys_approval_flow.flow_code IS '流程编码';
COMMENT ON COLUMN sys_approval_flow.flow_name IS '流程名称';
COMMENT ON COLUMN sys_approval_flow.business_type IS '业务类型标识';
COMMENT ON COLUMN sys_approval_flow.is_active IS '是否启用';
COMMENT ON COLUMN sys_approval_flow.created_at IS '创建时间';

CREATE TABLE IF NOT EXISTS sys_approval_node (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    flow_id UUID NOT NULL REFERENCES sys_approval_flow(id) ON DELETE CASCADE,
    node_order INTEGER NOT NULL,
    node_name VARCHAR(100) NOT NULL,
    approver_role VARCHAR(50),
    amount_threshold NUMERIC(18,2),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE sys_approval_node IS 'sys approval node';
COMMENT ON COLUMN sys_approval_node.id IS '主键';
COMMENT ON COLUMN sys_approval_node.flow_id IS '关联flow';
COMMENT ON COLUMN sys_approval_node.node_order IS 'node order';
COMMENT ON COLUMN sys_approval_node.node_name IS 'node名称';
COMMENT ON COLUMN sys_approval_node.approver_role IS 'approver role';
COMMENT ON COLUMN sys_approval_node.amount_threshold IS 'amount threshold';
COMMENT ON COLUMN sys_approval_node.created_at IS '创建时间';

CREATE TABLE IF NOT EXISTS sys_approval_instance (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    flow_id UUID REFERENCES sys_approval_flow(id),
    business_type VARCHAR(50) NOT NULL,
    business_id UUID NOT NULL,
    business_no VARCHAR(50),
    title VARCHAR(200),
    applicant_id UUID REFERENCES sys_user(id),
    status VARCHAR(20) DEFAULT 'pending',
    current_node_order INTEGER DEFAULT 1,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE sys_approval_instance IS 'sys approval instance';
COMMENT ON COLUMN sys_approval_instance.id IS '主键';
COMMENT ON COLUMN sys_approval_instance.flow_id IS '关联flow';
COMMENT ON COLUMN sys_approval_instance.business_type IS '业务类型标识';
COMMENT ON COLUMN sys_approval_instance.business_id IS '业务单据ID';
COMMENT ON COLUMN sys_approval_instance.business_no IS '业务单据编号';
COMMENT ON COLUMN sys_approval_instance.title IS '标题';
COMMENT ON COLUMN sys_approval_instance.applicant_id IS '关联申请人';
COMMENT ON COLUMN sys_approval_instance.status IS '状态';
COMMENT ON COLUMN sys_approval_instance.current_node_order IS 'current node order';
COMMENT ON COLUMN sys_approval_instance.created_at IS '创建时间';
COMMENT ON COLUMN sys_approval_instance.updated_at IS '更新时间';

CREATE TABLE IF NOT EXISTS sys_approval_record (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    instance_id UUID NOT NULL REFERENCES sys_approval_instance(id) ON DELETE CASCADE,
    node_order INTEGER NOT NULL,
    approver_id UUID REFERENCES sys_user(id),
    action VARCHAR(20) NOT NULL,
    comment TEXT,
    acted_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE sys_approval_record IS 'sys approval record';
COMMENT ON COLUMN sys_approval_record.id IS '主键';
COMMENT ON COLUMN sys_approval_record.instance_id IS '关联instance';
COMMENT ON COLUMN sys_approval_record.node_order IS 'node order';
COMMENT ON COLUMN sys_approval_record.approver_id IS '关联审批人';
COMMENT ON COLUMN sys_approval_record.action IS 'action';
COMMENT ON COLUMN sys_approval_record.comment IS 'comment';
COMMENT ON COLUMN sys_approval_record.acted_at IS 'acted时间';

-- inspection (mobile)
-- 5.0 巡检类型
CREATE TABLE IF NOT EXISTS inspection_type (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    type_code VARCHAR(30) NOT NULL UNIQUE,
    type_name VARCHAR(100) NOT NULL,
    sort_order INTEGER DEFAULT 0,
    description TEXT,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE inspection_type IS '巡检类型表';

CREATE TABLE IF NOT EXISTS inspection_template (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    template_code VARCHAR(30),
    template_name VARCHAR(200) NOT NULL,
    inspection_type_id UUID REFERENCES inspection_type(id),
    category_id UUID REFERENCES medical_device_category(id),
    description TEXT,
    estimated_duration INTEGER,
    cycle_type VARCHAR(20),
    cycle_value INTEGER,
    cycle_days INTEGER,
    is_active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE inspection_template IS '巡检模板表';
COMMENT ON COLUMN inspection_template.cycle_type IS '周期类型（字典 cycle_type；OPS.15）';
COMMENT ON COLUMN inspection_template.cycle_value IS '周期值（OPS.15）';
COMMENT ON COLUMN inspection_template.cycle_days IS '周期天数（由类型×值计算；OPS.15.1）';
COMMENT ON COLUMN inspection_template.template_name IS '模板名称';



CREATE TABLE IF NOT EXISTS inspection_template_item (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    template_id UUID NOT NULL REFERENCES inspection_template(id) ON DELETE CASCADE,
    item_code VARCHAR(30),
    item_name VARCHAR(200) NOT NULL,
    item_content TEXT,
    standard_value VARCHAR(200),
    check_method VARCHAR(200),
    sort_order INTEGER DEFAULT 0,
    is_required BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE inspection_template_item IS '巡检模板内容项';

CREATE TABLE IF NOT EXISTS inspection_plan (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    plan_name VARCHAR(200) NOT NULL,
    plan_code VARCHAR(30),
    plan_no VARCHAR(30),
    template_name VARCHAR(200),
    device_id UUID REFERENCES medical_device(id),
    template_id UUID REFERENCES inspection_template(id),
    inspection_type_id UUID REFERENCES inspection_type(id),
    inspection_type VARCHAR(50),
    dept_id UUID REFERENCES department(id),
    cycle_type VARCHAR(20),
    cycle_value INTEGER,
    cycle_days INTEGER,
    plan_date DATE,
    next_due_date DATE,
    last_inspected_at DATE,
    start_date DATE,
    end_date DATE,
    frequency VARCHAR(30),
    assigned_inspector_id UUID REFERENCES sys_user(id),
    assigned_inspector_name VARCHAR(100),
    approval_status VARCHAR(20) DEFAULT 'draft',
    created_by UUID REFERENCES sys_user(id),
    created_by_name VARCHAR(100),
    approved_by UUID REFERENCES sys_user(id),
    approved_by_name VARCHAR(100),
    approved_at TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE inspection_plan IS '巡检计划';
COMMENT ON COLUMN inspection_plan.id IS '主键';
COMMENT ON COLUMN inspection_plan.plan_name IS '计划名称';
COMMENT ON COLUMN inspection_plan.device_id IS '关联设备';
COMMENT ON COLUMN inspection_plan.inspection_type IS 'inspection type';
COMMENT ON COLUMN inspection_plan.plan_date IS 'plan日期';
COMMENT ON COLUMN inspection_plan.status IS '状态';
COMMENT ON COLUMN inspection_plan.created_at IS '创建时间';
COMMENT ON COLUMN inspection_plan.plan_code IS '订阅计划编码';
COMMENT ON COLUMN inspection_plan.dept_id IS '所属科室';
COMMENT ON COLUMN inspection_plan.start_date IS '开始日期';
COMMENT ON COLUMN inspection_plan.end_date IS '结束日期';
COMMENT ON COLUMN inspection_plan.frequency IS '执行频率';
COMMENT ON COLUMN inspection_plan.cycle_type IS '周期类型（字典 cycle_type；OPS.15）';
COMMENT ON COLUMN inspection_plan.cycle_value IS '周期值（OPS.15）';
COMMENT ON COLUMN inspection_plan.assigned_inspector_name IS '责任巡检人姓名快照（W.5）';
COMMENT ON COLUMN inspection_plan.approved_by_name IS '审核人姓名快照（W.5）';
COMMENT ON COLUMN inspection_plan.plan_no IS '计划单号（OPS.14）';
COMMENT ON COLUMN inspection_plan.template_name IS '模板名称快照';
COMMENT ON COLUMN inspection_plan.template_id IS '关联模板';
COMMENT ON COLUMN inspection_plan.inspection_type_id IS '巡检类型';
COMMENT ON COLUMN inspection_plan.cycle_days IS '周期天数（由类型×值计算；OPS.15.1）';
COMMENT ON COLUMN inspection_plan.next_due_date IS '下次到期日';
COMMENT ON COLUMN inspection_plan.last_inspected_at IS '上次巡检时间';
COMMENT ON COLUMN inspection_plan.assigned_inspector_id IS '责任巡检人';
COMMENT ON COLUMN inspection_plan.approval_status IS '审批状态';
COMMENT ON COLUMN inspection_plan.created_by IS '创建人';
COMMENT ON COLUMN inspection_plan.created_by_name IS '制单人姓名快照（W.5）';
COMMENT ON COLUMN inspection_plan.approved_by IS '审核人';
COMMENT ON COLUMN inspection_plan.approved_at IS '审核时间';
COMMENT ON COLUMN inspection_plan.remark IS '备注';
COMMENT ON COLUMN inspection_plan.updated_at IS '更新时间';



CREATE TABLE IF NOT EXISTS inspection_plan_item (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    plan_id UUID NOT NULL REFERENCES inspection_plan(id) ON DELETE CASCADE,
    plan_no VARCHAR(30),
    device_id UUID NOT NULL REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    dept_id UUID REFERENCES department(id),
    last_done_date DATE,
    next_due_date DATE,
    assigned_user_id UUID REFERENCES sys_user(id),
    assigned_user_name VARCHAR(100),
    item_status VARCHAR(20) DEFAULT 'active',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    created_by_name VARCHAR(100),
    updated_by_name VARCHAR(100),
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ,
    deleted_by UUID,
    deleted_by_name VARCHAR(100)
);
COMMENT ON TABLE inspection_plan_item IS '巡检计划明细（按设备）';


CREATE TABLE IF NOT EXISTS inspection_record (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    plan_id UUID REFERENCES inspection_plan(id),
    device_id UUID REFERENCES medical_device(id),
    inspector_id UUID REFERENCES sys_user(id),
    inspection_date TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    result VARCHAR(20),
    remark TEXT,
    status VARCHAR(20) DEFAULT 'completed',
    record_no VARCHAR(30),
    result_summary TEXT,
    inspect_date DATE
);
COMMENT ON TABLE inspection_record IS '巡检记录';
COMMENT ON COLUMN inspection_record.id IS '主键';
COMMENT ON COLUMN inspection_record.plan_id IS '采购计划';
COMMENT ON COLUMN inspection_record.device_id IS '关联设备';
COMMENT ON COLUMN inspection_record.inspector_id IS '关联巡检人';
COMMENT ON COLUMN inspection_record.inspection_date IS 'inspection日期';
COMMENT ON COLUMN inspection_record.result IS 'result';
COMMENT ON COLUMN inspection_record.remark IS '备注';
COMMENT ON COLUMN inspection_record.status IS '状态';
COMMENT ON COLUMN inspection_record.record_no IS '记录编号';
COMMENT ON COLUMN inspection_record.result_summary IS '结果摘要';
COMMENT ON COLUMN inspection_record.inspect_date IS '巡检日期';

CREATE TABLE IF NOT EXISTS inspection_record_item (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    record_id UUID NOT NULL REFERENCES inspection_record(id) ON DELETE CASCADE,
    item_name VARCHAR(200),
    check_result VARCHAR(20),
    remark TEXT
);
COMMENT ON TABLE inspection_record_item IS 'inspection record item';
COMMENT ON COLUMN inspection_record_item.id IS '主键';
COMMENT ON COLUMN inspection_record_item.record_id IS '关联record';
COMMENT ON COLUMN inspection_record_item.item_name IS 'item名称';
COMMENT ON COLUMN inspection_record_item.check_result IS 'check result';
COMMENT ON COLUMN inspection_record_item.remark IS '备注';

CREATE TABLE IF NOT EXISTS inspection_execution (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    execution_no VARCHAR(30) UNIQUE NOT NULL,
    plan_id UUID REFERENCES inspection_plan(id),
    plan_no VARCHAR(30),
    source_type VARCHAR(20) DEFAULT 'from_plan',
    template_name VARCHAR(200),
    template_id UUID REFERENCES inspection_template(id),
    inspection_type_id UUID REFERENCES inspection_type(id),
    planned_date DATE,
    assigned_inspector_id UUID REFERENCES sys_user(id),
    executor_id UUID REFERENCES sys_user(id),
    executor_name VARCHAR(100),
    execute_start_time TIMESTAMP WITH TIME ZONE,
    execute_end_time TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) DEFAULT 'draft',
    submitter_id UUID REFERENCES sys_user(id),
    submitter_name VARCHAR(100),
    submitted_at TIMESTAMP WITH TIME ZONE,
    auditor_id UUID REFERENCES sys_user(id),
    auditor_name VARCHAR(100),
    audited_at TIMESTAMP WITH TIME ZONE,
    audit_comment TEXT,
    execution_channel VARCHAR(20),
    create_channel VARCHAR(20),
    submit_channel VARCHAR(20),
    audit_channel VARCHAR(20),
    delete_channel VARCHAR(20),
    update_channel VARCHAR(20),
    execution_kind VARCHAR(20) DEFAULT 'due',
    backfill_next_due_date DATE,
    cycle_type VARCHAR(20),
    cycle_value INTEGER,
    cycle_days INTEGER,
    created_by UUID REFERENCES sys_user(id),
    created_by_name VARCHAR(100),
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE inspection_execution IS '巡检执行单';
COMMENT ON COLUMN inspection_execution.created_by_name IS '制单人姓名快照（W.5）';
COMMENT ON COLUMN inspection_execution.execution_channel IS '兼容保留（OPS.16.9）；业务途径见 OPS.16.10';
COMMENT ON COLUMN inspection_execution.create_channel IS '制单途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN inspection_execution.submit_channel IS '提交途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN inspection_execution.audit_channel IS '审核途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN inspection_execution.delete_channel IS '删除途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN inspection_execution.update_channel IS '修改途径 web/app/mp（OPS.16.29）';
COMMENT ON COLUMN inspection_execution.execution_kind IS 'due=到期执行 backfill=执行补录（OPS.16.12）';
COMMENT ON COLUMN inspection_execution.backfill_next_due_date IS '补录可选下次到期（OPS.16.12）';
COMMENT ON COLUMN inspection_execution.cycle_type IS '周期类型（OPS.16.15）';
COMMENT ON COLUMN inspection_execution.cycle_value IS '周期值（OPS.16.15）';
COMMENT ON COLUMN inspection_execution.cycle_days IS '周期天数（OPS.16.15）';

CREATE TABLE IF NOT EXISTS inspection_execution_item (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    execution_id UUID NOT NULL REFERENCES inspection_execution(id) ON DELETE CASCADE,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(20),
    device_name VARCHAR(200),
    dept_id UUID REFERENCES department(id),
    plan_id UUID REFERENCES inspection_plan(id),
    plan_item_id UUID,
    execution_no VARCHAR(30),
    executor_id UUID REFERENCES sys_user(id),
    executor_name VARCHAR(100),
    start_time TIMESTAMP WITH TIME ZONE,
    end_time TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) DEFAULT 'pending',
    overall_result VARCHAR(20),
    issues_found TEXT,
    photos JSONB,
    signature_url VARCHAR(500),
    execution_channel VARCHAR(20),
    confirm_channel VARCHAR(20),
    update_channel VARCHAR(20),
    confirmed_by UUID,
    confirmed_by_name VARCHAR(100),
    confirmed_at TIMESTAMP WITH TIME ZONE,
    row_version INTEGER NOT NULL DEFAULT 1,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    is_deleted SMALLINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP WITH TIME ZONE,
    deleted_by UUID
);
COMMENT ON TABLE inspection_execution_item IS '巡检执行明细（按设备）';
COMMENT ON COLUMN inspection_execution_item.execution_channel IS '执行途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN inspection_execution_item.confirm_channel IS '确认途径 web/app/mp（OPS.16.10）';
COMMENT ON COLUMN inspection_execution_item.update_channel IS '修改途径 web/app/mp（OPS.16.29）';
COMMENT ON COLUMN inspection_execution_item.confirmed_by IS '确认人（OPS.16.14）';
COMMENT ON COLUMN inspection_execution_item.confirmed_by_name IS '确认人姓名快照（OPS.16.14）';
COMMENT ON COLUMN inspection_execution_item.confirmed_at IS '确认时间（OPS.16.14）';

CREATE TABLE IF NOT EXISTS inspection_execution_result (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    execution_item_id UUID NOT NULL REFERENCES inspection_execution_item(id) ON DELETE CASCADE,
    template_item_id UUID REFERENCES inspection_template_item(id),
    item_name VARCHAR(200) NOT NULL,
    item_content TEXT,
    standard_value VARCHAR(200),
    check_method VARCHAR(200),
    sort_order INTEGER DEFAULT 0,
    is_required BOOLEAN DEFAULT TRUE,
    result_value VARCHAR(500),
    photos JSONB,
    row_version INTEGER NOT NULL DEFAULT 1,
    result_status VARCHAR(20) DEFAULT 'pending',
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE inspection_execution_result IS '巡检执行结果（按内容项）';

-- spare part transactions
CREATE TABLE IF NOT EXISTS spare_part_transaction (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    spare_part_id UUID REFERENCES spare_part(id),
    txn_type VARCHAR(20) NOT NULL,
    quantity INTEGER NOT NULL,
    unit_price NUMERIC(18,2),
    workorder_id UUID REFERENCES repair_workorder(id),
    operator_id UUID REFERENCES sys_user(id),
    segment_part_id UUID,
    ref_no VARCHAR(50),
    remark TEXT,
    device_id UUID,
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE spare_part_transaction IS 'spare part transaction';
COMMENT ON COLUMN spare_part_transaction.id IS '主键';
COMMENT ON COLUMN spare_part_transaction.spare_part_id IS '关联sparepart';
COMMENT ON COLUMN spare_part_transaction.txn_type IS 'txn type';
COMMENT ON COLUMN spare_part_transaction.quantity IS '数量';
COMMENT ON COLUMN spare_part_transaction.unit_price IS 'unit price';
COMMENT ON COLUMN spare_part_transaction.workorder_id IS '关联workorder';
COMMENT ON COLUMN spare_part_transaction.operator_id IS '关联操作人';
COMMENT ON COLUMN spare_part_transaction.device_id IS '设备冗余（附录 W）';
COMMENT ON COLUMN spare_part_transaction.created_at IS '创建时间';

-- integration sync task
CREATE TABLE IF NOT EXISTS integration_sync_task (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    system_code VARCHAR(20) NOT NULL,
    task_type VARCHAR(50),
    status VARCHAR(20) DEFAULT 'pending',
    payload JSONB,
    result JSONB,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    finished_at TIMESTAMP WITH TIME ZONE
);
COMMENT ON TABLE integration_sync_task IS 'integration sync task';
COMMENT ON COLUMN integration_sync_task.id IS '主键';
COMMENT ON COLUMN integration_sync_task.system_code IS 'system编码';
COMMENT ON COLUMN integration_sync_task.task_type IS 'task type';
COMMENT ON COLUMN integration_sync_task.status IS '状态';
COMMENT ON COLUMN integration_sync_task.payload IS 'payload';
COMMENT ON COLUMN integration_sync_task.result IS 'result';
COMMENT ON COLUMN integration_sync_task.created_at IS '创建时间';
COMMENT ON COLUMN integration_sync_task.finished_at IS 'finished时间';

-- unify notification (use sys_notification if exists, ensure columns)
CREATE TABLE IF NOT EXISTS sys_notification (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title VARCHAR(200) NOT NULL,
    content TEXT,
    message_type VARCHAR(50) DEFAULT 'system',
    priority VARCHAR(20) DEFAULT 'normal',
    is_read BOOLEAN DEFAULT FALSE,
    user_id UUID REFERENCES sys_user(id),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE sys_notification IS 'sys notification';
COMMENT ON COLUMN sys_notification.id IS '主键';
COMMENT ON COLUMN sys_notification.title IS '标题';
COMMENT ON COLUMN sys_notification.content IS '内容';
COMMENT ON COLUMN sys_notification.notification_type IS '通知类型';
COMMENT ON COLUMN sys_notification.target_users IS '通知目标用户列表';
COMMENT ON COLUMN sys_notification.target_roles IS '通知目标角色列表';
COMMENT ON COLUMN sys_notification.target_depts IS '通知目标科室列表';
COMMENT ON COLUMN sys_notification.priority IS '优先级';
COMMENT ON COLUMN sys_notification.is_read IS '是否已读';
COMMENT ON COLUMN sys_notification.read_at IS '已读时间';
COMMENT ON COLUMN sys_notification.related_entity_type IS '关联业务类型';
COMMENT ON COLUMN sys_notification.related_entity_id IS '关联业务主键';
COMMENT ON COLUMN sys_notification.created_at IS '创建时间';

-- System RBAC: warehouse, user permissions snapshot, button permission dict
CREATE TABLE IF NOT EXISTS warehouse (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    warehouse_code VARCHAR(50) UNIQUE NOT NULL,
    warehouse_name VARCHAR(100) NOT NULL,
    campus_id UUID REFERENCES campus(id),
    dept_id UUID REFERENCES department(id),
    warehouse_type VARCHAR(30) DEFAULT 'device',
    address VARCHAR(500),
    manager_id UUID REFERENCES sys_user(id),
    is_active BOOLEAN DEFAULT TRUE,
    sort_order INTEGER DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE warehouse IS '库房';
COMMENT ON COLUMN warehouse.id IS '主键';
COMMENT ON COLUMN warehouse.warehouse_code IS 'warehouse编码';
COMMENT ON COLUMN warehouse.warehouse_name IS 'warehouse名称';
COMMENT ON COLUMN warehouse.campus_id IS '所属院区';
COMMENT ON COLUMN warehouse.dept_id IS '所属科室';
COMMENT ON COLUMN warehouse.warehouse_type IS '库房类型';
COMMENT ON COLUMN warehouse.address IS '地址';
COMMENT ON COLUMN warehouse.manager_id IS '关联负责人';
COMMENT ON COLUMN warehouse.is_active IS '是否启用';
COMMENT ON COLUMN warehouse.sort_order IS '排序号';
COMMENT ON COLUMN warehouse.created_at IS '创建时间';
COMMENT ON COLUMN warehouse.updated_at IS '更新时间';

-- 安装验收表
CREATE TABLE IF NOT EXISTS purchase_acceptance (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    acceptance_no VARCHAR(30) UNIQUE NOT NULL,
    contract_id UUID REFERENCES purchase_contract(id),
    project_id UUID REFERENCES purchase_project(id),
    supplier_id UUID REFERENCES supplier(id),
    acceptance_date DATE,
    acceptance_status VARCHAR(20) DEFAULT 'pending',
    quality_check_passed BOOLEAN,
    quality_checker_id UUID REFERENCES sys_user(id),
    quality_check_date DATE,
    quality_check_report_url VARCHAR(500),
    installation_completed BOOLEAN,
    installer_id UUID REFERENCES sys_user(id),
    installation_date DATE,
    installation_report_url VARCHAR(500),
    clinical_checker_id UUID REFERENCES sys_user(id),
    argument_summary TEXT,
    report_url VARCHAR(500),
    remark TEXT,
    entry_id UUID REFERENCES device_entry(id),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    approval_status VARCHAR(20) DEFAULT 'draft',
    business_chain_no VARCHAR(40),
    approved_by UUID REFERENCES sys_user(id),
    approved_by_name VARCHAR(100),
    approved_at DATE,
    trial_run_days INTEGER,
    rectify_count INTEGER DEFAULT 0,
    rectify_deadline DATE,
    rectify_note TEXT
);
COMMENT ON TABLE purchase_acceptance IS '安装验收';
COMMENT ON COLUMN purchase_acceptance.id IS '主键';
COMMENT ON COLUMN purchase_acceptance.acceptance_no IS 'acceptance编号';
COMMENT ON COLUMN purchase_acceptance.contract_id IS '采购合同';
COMMENT ON COLUMN purchase_acceptance.project_id IS '采购项目';
COMMENT ON COLUMN purchase_acceptance.supplier_id IS '供应商';
COMMENT ON COLUMN purchase_acceptance.acceptance_date IS '验收日期';
COMMENT ON COLUMN purchase_acceptance.acceptance_status IS '安装验收状态';
COMMENT ON COLUMN purchase_acceptance.quality_check_passed IS 'quality check passed';
COMMENT ON COLUMN purchase_acceptance.quality_checker_id IS '关联qualitychecker';
COMMENT ON COLUMN purchase_acceptance.quality_check_date IS 'qualitycheck日期';
COMMENT ON COLUMN purchase_acceptance.quality_check_report_url IS 'qualitycheckreport附件地址';
COMMENT ON COLUMN purchase_acceptance.installation_completed IS 'installation completed';
COMMENT ON COLUMN purchase_acceptance.installer_id IS '关联安装人';
COMMENT ON COLUMN purchase_acceptance.installation_date IS 'installation日期';
COMMENT ON COLUMN purchase_acceptance.installation_report_url IS 'installationreport附件地址';
COMMENT ON COLUMN purchase_acceptance.clinical_checker_id IS '关联clinicalchecker';
COMMENT ON COLUMN purchase_acceptance.argument_summary IS 'argument summary';
COMMENT ON COLUMN purchase_acceptance.report_url IS '报告附件URL';
COMMENT ON COLUMN purchase_acceptance.remark IS '备注';
COMMENT ON COLUMN purchase_acceptance.entry_id IS '关联入库';
COMMENT ON COLUMN purchase_acceptance.created_at IS '创建时间';
COMMENT ON COLUMN purchase_acceptance.updated_at IS '更新时间';
COMMENT ON COLUMN purchase_acceptance.approval_status IS '审批状态';
COMMENT ON COLUMN purchase_acceptance.business_chain_no IS '采购业务链编号（计划→入库追溯）';
COMMENT ON COLUMN purchase_acceptance.approved_by IS '审核人';
COMMENT ON COLUMN purchase_acceptance.approved_by_name IS '审核人姓名';
COMMENT ON COLUMN purchase_acceptance.approved_at IS '审核日期';
COMMENT ON COLUMN purchase_acceptance.trial_run_days IS '试运行时长（天）';
COMMENT ON COLUMN purchase_acceptance.rectify_count IS '整改次数';
COMMENT ON COLUMN purchase_acceptance.rectify_deadline IS '整改期限';
COMMENT ON COLUMN purchase_acceptance.rectify_note IS '整改说明';
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS acceptance_result VARCHAR(20) NOT NULL DEFAULT 'in_progress';
COMMENT ON COLUMN purchase_acceptance.acceptance_result IS '整单验收结果 in_progress|passed|failed|partial_passed（PUR-ACCEPT-PROC-01）';
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS acceptance_close_status VARCHAR(20) NOT NULL DEFAULT 'open';
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS acceptance_structure VARCHAR(20) NOT NULL DEFAULT 'single_stage';
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS accept_kind VARCHAR(30);
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS accept_stage VARCHAR(20) NOT NULL DEFAULT 'none';
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS origin_acceptance_id UUID;
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS closed_at TIMESTAMPTZ;
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS closed_by UUID;
ALTER TABLE purchase_acceptance ADD COLUMN IF NOT EXISTS closed_by_name VARCHAR(100);
COMMENT ON COLUMN purchase_acceptance.acceptance_close_status IS '落实 open|closed（ORTHO acceptance_close）';
COMMENT ON COLUMN purchase_acceptance.acceptance_structure IS 'single_stage|multi_stage（§3.5.2）';
COMMENT ON COLUMN purchase_acceptance.accept_kind IS 'arrival|trial|final|combined|reinspect；多单形态时区分';
COMMENT ON COLUMN purchase_acceptance.accept_stage IS '一单多阶段推进 none|arrival|trial|final';
COMMENT ON COLUMN purchase_acceptance.origin_acceptance_id IS '多单/再验回指来源验收单';

-- MEIS V11: 采购101112阶段 — 验收专用表单、招标结构化、数据权限报表
-- 验收清单项
CREATE TABLE IF NOT EXISTS purchase_acceptance_item (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    acceptance_id UUID NOT NULL REFERENCES purchase_acceptance(id) ON DELETE CASCADE,
    item_name VARCHAR(200) NOT NULL,
    check_standard VARCHAR(500),
    check_result VARCHAR(20) DEFAULT 'pending',
    is_passed BOOLEAN,
    checker_id UUID REFERENCES sys_user(id),
    remark TEXT,
    sort_order INTEGER DEFAULT 0
);
COMMENT ON TABLE purchase_acceptance_item IS 'purchase acceptance item';
COMMENT ON COLUMN purchase_acceptance_item.id IS '主键';
COMMENT ON COLUMN purchase_acceptance_item.acceptance_id IS '安装验收单';
COMMENT ON COLUMN purchase_acceptance_item.item_name IS 'item名称';
COMMENT ON COLUMN purchase_acceptance_item.check_standard IS 'check standard';
COMMENT ON COLUMN purchase_acceptance_item.check_result IS 'check result';
COMMENT ON COLUMN purchase_acceptance_item.is_passed IS '是否passed';
COMMENT ON COLUMN purchase_acceptance_item.checker_id IS '盘点人';
COMMENT ON COLUMN purchase_acceptance_item.remark IS '备注';
COMMENT ON COLUMN purchase_acceptance_item.sort_order IS '排序号';

-- 验收小组成员
CREATE TABLE IF NOT EXISTS purchase_acceptance_member (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    acceptance_id UUID NOT NULL REFERENCES purchase_acceptance(id) ON DELETE CASCADE,
    member_role VARCHAR(50) NOT NULL,
    user_id UUID REFERENCES sys_user(id),
    member_name VARCHAR(200),
    acceptance_content VARCHAR(500),
    acceptance_result VARCHAR(100),
    signed_at TIMESTAMP WITH TIME ZONE,
    signature_url VARCHAR(500),
    remark TEXT
);
COMMENT ON TABLE purchase_acceptance_member IS '安装验收参数';
COMMENT ON COLUMN purchase_acceptance_member.id IS '主键';
COMMENT ON COLUMN purchase_acceptance_member.acceptance_id IS '安装验收单';
COMMENT ON COLUMN purchase_acceptance_member.member_role IS '验收单号（参数行）';
COMMENT ON COLUMN purchase_acceptance_member.user_id IS '关联用户（兼容旧字段）';
COMMENT ON COLUMN purchase_acceptance_member.member_name IS '项目';
COMMENT ON COLUMN purchase_acceptance_member.acceptance_content IS '验收内容';
COMMENT ON COLUMN purchase_acceptance_member.acceptance_result IS '验收结果';
COMMENT ON COLUMN purchase_acceptance_member.signed_at IS 'signed时间';
COMMENT ON COLUMN purchase_acceptance_member.signature_url IS 'signature附件地址';
COMMENT ON COLUMN purchase_acceptance_member.remark IS '备注';

-- 验收设备明细（PUR-UI-24）
CREATE TABLE IF NOT EXISTS purchase_acceptance_device (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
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
COMMENT ON TABLE purchase_acceptance_device IS '安装验收设备明细';
COMMENT ON COLUMN purchase_acceptance_device.id IS '主键';
COMMENT ON COLUMN purchase_acceptance_device.acceptance_id IS '安装验收单';
COMMENT ON COLUMN purchase_acceptance_device.device_name IS '设备名称';
COMMENT ON COLUMN purchase_acceptance_device.specification IS '设备规格型号';
COMMENT ON COLUMN purchase_acceptance_device.brand IS '品牌';
COMMENT ON COLUMN purchase_acceptance_device.quantity IS '数量';
COMMENT ON COLUMN purchase_acceptance_device.unit_price IS '单价';
COMMENT ON COLUMN purchase_acceptance_device.amount IS '金额';
COMMENT ON COLUMN purchase_acceptance_device.manufacturer_id IS '生产厂家';
COMMENT ON COLUMN purchase_acceptance_device.manufacturer_name IS '生产厂家名称快照';
COMMENT ON COLUMN purchase_acceptance_device.sort_order IS '排序号';
COMMENT ON COLUMN purchase_acceptance_device.created_at IS '创建时间';
COMMENT ON COLUMN purchase_acceptance_device.updated_at IS '更新时间';
COMMENT ON COLUMN purchase_acceptance_device.created_by IS '创建人';
COMMENT ON COLUMN purchase_acceptance_device.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN purchase_acceptance_device.updated_by IS '更新人';
COMMENT ON COLUMN purchase_acceptance_device.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN purchase_acceptance_device.is_deleted IS '软删标记';
COMMENT ON COLUMN purchase_acceptance_device.deleted_at IS '删除时间';
COMMENT ON COLUMN purchase_acceptance_device.deleted_by IS '删除人';
COMMENT ON COLUMN purchase_acceptance_device.deleted_by_name IS '删除人姓名快照';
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
DO $$
BEGIN
  IF EXISTS (
    SELECT 1 FROM information_schema.tables
    WHERE table_schema = 'public' AND table_name = 'biz_manual_audit_process'
  ) THEN
    ALTER TABLE biz_manual_audit_process ADD COLUMN IF NOT EXISTS acceptance_device_id UUID;
    COMMENT ON COLUMN biz_manual_audit_process.acceptance_device_id IS '验收设备明细；空=整单进程（PUR-ACCEPT-PROC-01）';
  END IF;
END $$;

-- 投标人（结构化）
CREATE TABLE IF NOT EXISTS purchase_bidder (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    project_id UUID NOT NULL REFERENCES purchase_project(id) ON DELETE CASCADE,
    bidder_name VARCHAR(200) NOT NULL,
    bid_amount DECIMAL(15,2),
    contact_person VARCHAR(100),
    contact_phone VARCHAR(50),
    is_winner BOOLEAN DEFAULT false,
    bid_doc_url VARCHAR(500),
    remark TEXT,
    sort_order INTEGER DEFAULT 0
);
COMMENT ON TABLE purchase_bidder IS 'purchase bidder';
COMMENT ON COLUMN purchase_bidder.id IS '主键';
COMMENT ON COLUMN purchase_bidder.project_id IS '采购项目';
COMMENT ON COLUMN purchase_bidder.bidder_name IS '投标人名称';
COMMENT ON COLUMN purchase_bidder.bid_amount IS 'bid金额';
COMMENT ON COLUMN purchase_bidder.contact_person IS 'contact person';
COMMENT ON COLUMN purchase_bidder.contact_phone IS '联系电话';
COMMENT ON COLUMN purchase_bidder.is_winner IS '是否winner';
COMMENT ON COLUMN purchase_bidder.bid_doc_url IS 'biddoc附件地址';
COMMENT ON COLUMN purchase_bidder.remark IS '备注';
COMMENT ON COLUMN purchase_bidder.sort_order IS '排序号';

-- 质疑投诉记录
CREATE TABLE IF NOT EXISTS purchase_complaint (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    project_id UUID NOT NULL REFERENCES purchase_project(id) ON DELETE CASCADE,
    complaint_date DATE,
    complaint_type VARCHAR(30) DEFAULT 'query',
    complainant VARCHAR(200),
    content TEXT,
    resolution TEXT,
    resolved_at DATE,
    status VARCHAR(20) DEFAULT 'open',
    attachment_url VARCHAR(500)
);
COMMENT ON TABLE purchase_complaint IS 'purchase complaint';
COMMENT ON COLUMN purchase_complaint.id IS '主键';
COMMENT ON COLUMN purchase_complaint.project_id IS '采购项目';
COMMENT ON COLUMN purchase_complaint.complaint_date IS 'complaint日期';
COMMENT ON COLUMN purchase_complaint.complaint_type IS 'complaint type';
COMMENT ON COLUMN purchase_complaint.complainant IS 'complainant';
COMMENT ON COLUMN purchase_complaint.content IS '内容';
COMMENT ON COLUMN purchase_complaint.resolution IS 'resolution';
COMMENT ON COLUMN purchase_complaint.resolved_at IS 'resolved时间';
COMMENT ON COLUMN purchase_complaint.status IS '状态';
COMMENT ON COLUMN purchase_complaint.attachment_url IS 'attachment附件地址';

-- 招标过程事件（时间轴）
CREATE TABLE IF NOT EXISTS purchase_project_event (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    project_id UUID NOT NULL REFERENCES purchase_project(id) ON DELETE CASCADE,
    event_type VARCHAR(30) NOT NULL,
    event_date DATE,
    event_title VARCHAR(200),
    event_desc TEXT,
    attachment_url VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE purchase_project_event IS 'purchase project event';
COMMENT ON COLUMN purchase_project_event.id IS '主键';
COMMENT ON COLUMN purchase_project_event.project_id IS '采购项目';
COMMENT ON COLUMN purchase_project_event.event_type IS 'event type';
COMMENT ON COLUMN purchase_project_event.event_date IS 'event日期';
COMMENT ON COLUMN purchase_project_event.event_title IS 'event title';
COMMENT ON COLUMN purchase_project_event.event_desc IS 'event desc';
COMMENT ON COLUMN purchase_project_event.attachment_url IS 'attachment附件地址';
COMMENT ON COLUMN purchase_project_event.created_at IS '创建时间';

-- MEIS V12: 采购131415阶段 — 看板预警快照去重
CREATE TABLE IF NOT EXISTS purchase_alert_snapshot (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    alert_key VARCHAR(80) NOT NULL UNIQUE,
    alert_type VARCHAR(30) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message TEXT,
    level VARCHAR(20) DEFAULT 'warning',
    ref_code VARCHAR(60),
    notified_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    resolved_at TIMESTAMP WITH TIME ZONE
);
COMMENT ON TABLE purchase_alert_snapshot IS 'purchase alert snapshot';
COMMENT ON COLUMN purchase_alert_snapshot.id IS '主键';
COMMENT ON COLUMN purchase_alert_snapshot.alert_key IS 'alert key';
COMMENT ON COLUMN purchase_alert_snapshot.alert_type IS 'alert type';
COMMENT ON COLUMN purchase_alert_snapshot.title IS '标题';
COMMENT ON COLUMN purchase_alert_snapshot.message IS 'message';
COMMENT ON COLUMN purchase_alert_snapshot.level IS '层级';
COMMENT ON COLUMN purchase_alert_snapshot.ref_code IS 'ref编码';
COMMENT ON COLUMN purchase_alert_snapshot.notified_at IS 'notified时间';
COMMENT ON COLUMN purchase_alert_snapshot.resolved_at IS 'resolved时间';

-- 租户导入模板字段配置（按 business_type + profile_code 扩展）
CREATE TABLE IF NOT EXISTS import_template_field (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    business_type VARCHAR(50) NOT NULL,
    profile_code VARCHAR(50) NOT NULL DEFAULT 'default',
    field_key VARCHAR(100) NOT NULL,
    field_label VARCHAR(200) NOT NULL,
    field_type VARCHAR(20) NOT NULL DEFAULT 'string',
    target_column VARCHAR(100),
    required BOOLEAN DEFAULT FALSE,
    sort_order INTEGER DEFAULT 100,
    is_extension BOOLEAN DEFAULT FALSE,
    is_active BOOLEAN DEFAULT TRUE,
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (business_type, profile_code, field_key)
);
COMMENT ON TABLE import_template_field IS '导入模板字段配置';
COMMENT ON COLUMN import_template_field.id IS '主键';
COMMENT ON COLUMN import_template_field.business_type IS '业务类型标识';
COMMENT ON COLUMN import_template_field.profile_code IS '导入方案编码';
COMMENT ON COLUMN import_template_field.field_key IS '字段键';
COMMENT ON COLUMN import_template_field.field_label IS '字段显示名';
COMMENT ON COLUMN import_template_field.field_type IS '字段数据类型';
COMMENT ON COLUMN import_template_field.target_column IS '映射物理列名';
COMMENT ON COLUMN import_template_field.required IS '是否必填';
COMMENT ON COLUMN import_template_field.sort_order IS '排序号';
COMMENT ON COLUMN import_template_field.is_extension IS '是否扩展字段';
COMMENT ON COLUMN import_template_field.is_active IS '是否启用';
COMMENT ON COLUMN import_template_field.remark IS '备注';
COMMENT ON COLUMN import_template_field.created_at IS '创建时间';
COMMENT ON COLUMN import_template_field.updated_at IS '更新时间';

-- 租户业务导入方案绑定（可选，未配置则使用租户编码作为 profile_code 查找扩展列）
CREATE TABLE IF NOT EXISTS import_profile_binding (
    business_type VARCHAR(50) PRIMARY KEY,
    profile_code VARCHAR(50) NOT NULL DEFAULT 'default',
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE import_profile_binding IS '导入方案绑定';
COMMENT ON COLUMN import_profile_binding.business_type IS '业务类型标识';
COMMENT ON COLUMN import_profile_binding.profile_code IS '导入方案编码';
COMMENT ON COLUMN import_profile_binding.updated_at IS '更新时间';

-- 模块8：库房管理 — 设备退货
CREATE TABLE IF NOT EXISTS device_return (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    return_no VARCHAR(30) UNIQUE NOT NULL,
    outbound_id UUID REFERENCES device_outbound(id),
    warehouse_id UUID REFERENCES warehouse(id),
    dept_id UUID REFERENCES department(id),
    returner_id UUID REFERENCES sys_user(id),
    returner_name VARCHAR(100),
    return_date DATE,
    return_type VARCHAR(20) DEFAULT 'unused',
    reason TEXT,
    doc_status VARCHAR(20) DEFAULT 'draft',
    status VARCHAR(20) DEFAULT 'draft',
    approval_status VARCHAR(20) DEFAULT 'draft',
    operator_id UUID REFERENCES sys_user(id),
    operator_name VARCHAR(100),
    remark TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE device_return IS '设备退库单';
COMMENT ON COLUMN device_return.id IS '主键';
COMMENT ON COLUMN device_return.return_no IS '退库单号';
COMMENT ON COLUMN device_return.outbound_id IS '关联出库单';
COMMENT ON COLUMN device_return.warehouse_id IS '退回库房';
COMMENT ON COLUMN device_return.dept_id IS '退库科室';
COMMENT ON COLUMN device_return.returner_id IS '退库人';
COMMENT ON COLUMN device_return.return_date IS '退库日期';
COMMENT ON COLUMN device_return.return_type IS '退库类型';
COMMENT ON COLUMN device_return.reason IS '退库原因';
COMMENT ON COLUMN device_return.doc_status IS '单据状态';
COMMENT ON COLUMN device_return.status IS '退库状态';
COMMENT ON COLUMN device_return.approval_status IS '审批状态';
COMMENT ON COLUMN device_return.operator_id IS '经办人';
COMMENT ON COLUMN device_return.remark IS '备注';
COMMENT ON COLUMN device_return.returner_name IS '退库人姓名快照（W.5）';
COMMENT ON COLUMN device_return.operator_name IS '经办人姓名快照（W.5）';
COMMENT ON COLUMN device_return.created_at IS '创建时间';
COMMENT ON COLUMN device_return.updated_at IS '更新时间';



CREATE TABLE IF NOT EXISTS device_return_item (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    return_id UUID NOT NULL REFERENCES device_return(id) ON DELETE CASCADE,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    quantity INTEGER DEFAULT 1,
    condition_note TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE device_return_item IS '设备退库明细';
COMMENT ON COLUMN device_return_item.id IS '主键';
COMMENT ON COLUMN device_return_item.return_id IS '所属退库单';
COMMENT ON COLUMN device_return_item.device_id IS '关联设备';
COMMENT ON COLUMN device_return_item.device_code IS '设备编码';
COMMENT ON COLUMN device_return_item.device_name IS '设备名称';
COMMENT ON COLUMN device_return_item.quantity IS '数量';
COMMENT ON COLUMN device_return_item.condition_note IS '设备状况说明';

-- 模块8：库房管理 — 设备退货（供应商，WH-UI-01）
CREATE TABLE IF NOT EXISTS device_goods_return (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    return_no VARCHAR(30) UNIQUE NOT NULL,
    warehouse_id UUID REFERENCES warehouse(id),
    supplier_id UUID REFERENCES supplier(id),
    entry_id UUID REFERENCES device_entry(id),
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
COMMENT ON TABLE device_goods_return IS '设备退货单（供应商）';
COMMENT ON COLUMN device_goods_return.id IS '主键';
COMMENT ON COLUMN device_goods_return.return_no IS '退货单号';
COMMENT ON COLUMN device_goods_return.warehouse_id IS '退货库房';
COMMENT ON COLUMN device_goods_return.supplier_id IS '供应商';
COMMENT ON COLUMN device_goods_return.entry_id IS '关联入库单';
COMMENT ON COLUMN device_goods_return.return_date IS '退货日期';
COMMENT ON COLUMN device_goods_return.reason IS '退货原因';
COMMENT ON COLUMN device_goods_return.doc_status IS '单据状态';
COMMENT ON COLUMN device_goods_return.status IS '退货状态';
COMMENT ON COLUMN device_goods_return.approval_status IS '审批状态';
COMMENT ON COLUMN device_goods_return.remark IS '备注';

CREATE TABLE IF NOT EXISTS device_goods_return_item (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    return_id UUID NOT NULL REFERENCES device_goods_return(id) ON DELETE CASCADE,
    device_id UUID REFERENCES medical_device(id),
    device_code VARCHAR(50),
    device_name VARCHAR(200),
    specification VARCHAR(200),
    unit VARCHAR(50),
    quantity INTEGER DEFAULT 1,
    unit_price DECIMAL(15,2),
    total_price DECIMAL(15,2),
    manufacturer_id UUID REFERENCES manufacturer(id),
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
COMMENT ON TABLE device_goods_return_item IS '设备退货明细（供应商）';
COMMENT ON COLUMN device_goods_return_item.id IS '主键';
COMMENT ON COLUMN device_goods_return_item.return_id IS '所属退货单';
COMMENT ON COLUMN device_goods_return_item.device_id IS '关联设备';
COMMENT ON COLUMN device_goods_return_item.device_code IS '设备编码';
COMMENT ON COLUMN device_goods_return_item.device_name IS '设备名称';
COMMENT ON COLUMN device_goods_return_item.specification IS '规格型号';
COMMENT ON COLUMN device_goods_return_item.unit IS '单位';
COMMENT ON COLUMN device_goods_return_item.quantity IS '数量';
COMMENT ON COLUMN device_goods_return_item.unit_price IS '单价';
COMMENT ON COLUMN device_goods_return_item.total_price IS '金额';
COMMENT ON COLUMN device_goods_return_item.manufacturer_id IS '生产厂家';
COMMENT ON COLUMN device_goods_return_item.serial_number IS '序列号(SN)';

-- PUR-PRELEDGER-01：验收预台账（独立于 medical_device）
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
    converted_at TIMESTAMP WITH TIME ZONE,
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
COMMENT ON COLUMN purchase_pre_device.converted_at IS '预台账转正时间（PUR-PRELEDGER-01 / TRACE-LINK）';
COMMENT ON COLUMN purchase_pre_device.remark IS '备注';
COMMENT ON COLUMN purchase_pre_device.created_by_name IS '创建人姓名快照';
COMMENT ON COLUMN purchase_pre_device.updated_by_name IS '更新人姓名快照';
COMMENT ON COLUMN purchase_pre_device.deleted_by_name IS '删除人姓名快照';
COMMENT ON COLUMN purchase_pre_device.create_channel IS '制单途径 web/app/mp';
COMMENT ON COLUMN purchase_pre_device.update_channel IS '修改途径 web/app/mp';
COMMENT ON COLUMN purchase_pre_device.delete_channel IS '删除途径 web/app/mp';

-- PUR-DOC-GAP-01 D4：论证专家意见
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
CREATE INDEX IF NOT EXISTS idx_purchase_front_expert_stage ON purchase_front_expert(front_stage_id) WHERE is_deleted = 0;
COMMENT ON TABLE purchase_front_expert IS '招标前论证专家意见（PUR-DOC-GAP D4）';
COMMENT ON COLUMN purchase_front_expert.recommend IS 'agree/disagree/conditional';

-- PUR-DOC-GAP-01 D8：集采目录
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
CREATE UNIQUE INDEX IF NOT EXISTS uk_purchase_central_catalog_code ON purchase_central_catalog(catalog_code) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_purchase_central_catalog_name ON purchase_central_catalog(catalog_name) WHERE is_deleted = 0;
COMMENT ON TABLE purchase_central_catalog IS '集采目录主数据（PUR-DOC-GAP D8；院方导入）';

-- PUR-PARAM-01：设备参数单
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
-- PUR-APPLY-SUSPEND-01
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspend_status VARCHAR(20) NOT NULL DEFAULT 'none';
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspended_at TIMESTAMPTZ;
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspended_by UUID;
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspended_by_name VARCHAR(100);
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspend_reason VARCHAR(500);
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS suspend_channel VARCHAR(20);
COMMENT ON COLUMN purchase_plan.suspend_status IS '挂起状态 none|suspended（PUR-APPLY-SUSPEND-01）';

-- PUR-APPLY-STATUS-FIELDS-01
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS submit_status VARCHAR(20) NOT NULL DEFAULT 'draft';
ALTER TABLE purchase_plan ADD COLUMN IF NOT EXISTS purchase_phase VARCHAR(20) NOT NULL DEFAULT 'none';
COMMENT ON COLUMN purchase_plan.submit_status IS '提交态 draft|submitted|withdrawn';
COMMENT ON COLUMN purchase_plan.purchase_phase IS '采购下游阶段';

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

-- PUR-TRACE-SLOT-01：采购台份（一链多台，按台追踪）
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
COMMENT ON TABLE purchase_unit_slot IS '采购台份（PUR-TRACE-SLOT-01）';
COMMENT ON COLUMN purchase_unit_slot.slot_no IS '台份编号';
COMMENT ON COLUMN purchase_unit_slot.chain_id IS '所属采购过程';
COMMENT ON COLUMN purchase_unit_slot.chain_no IS '采购过程编号冗余';
COMMENT ON COLUMN purchase_unit_slot.plan_id IS '来源申请';
COMMENT ON COLUMN purchase_unit_slot.plan_code IS '申请单号冗余';
COMMENT ON COLUMN purchase_unit_slot.plan_item_id IS '来源申请明细';
COMMENT ON COLUMN purchase_unit_slot.unit_seq IS '本过程内序号';
COMMENT ON COLUMN purchase_unit_slot.intended_name IS '意向设备名称';
COMMENT ON COLUMN purchase_unit_slot.status IS 'unbound/bound/superseded/cancelled';
COMMENT ON COLUMN purchase_unit_slot.pre_device_id IS '绑定预台账';
COMMENT ON COLUMN purchase_unit_slot.device_id IS '绑定正式台账';
COMMENT ON COLUMN purchase_unit_slot.serial_number IS '序列号';
COMMENT ON COLUMN purchase_unit_slot.origin_slot_id IS '折返来源台份';
COMMENT ON COLUMN purchase_unit_slot.superseded_by_slot_id IS '被哪一台份取代';

-- SYS-USER-DEPT-PERIOD-01：工作人员所属科室区间
CREATE TABLE sys_user_dept_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID NOT NULL REFERENCES sys_user(id),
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
COMMENT ON TABLE sys_user_dept_period IS '工作人员所属科室区间（SYS-USER-DEPT-PERIOD-01）';
COMMENT ON COLUMN sys_user_dept_period.user_id IS '工作人员';
COMMENT ON COLUMN sys_user_dept_period.username IS '用户名快照';
COMMENT ON COLUMN sys_user_dept_period.real_name IS '姓名快照';
COMMENT ON COLUMN sys_user_dept_period.dept_id IS '所属科室（可空=无科室）';
COMMENT ON COLUMN sys_user_dept_period.dept_code IS '科室编码快照';
COMMENT ON COLUMN sys_user_dept_period.dept_name IS '科室名称快照';
COMMENT ON COLUMN sys_user_dept_period.effective_from IS '生效起';
COMMENT ON COLUMN sys_user_dept_period.effective_to IS '生效止（空=当前开放段）';
COMMENT ON COLUMN sys_user_dept_period.change_reason IS '变更原因';
COMMENT ON COLUMN sys_user_dept_period.source_mode IS '生成方式';
COMMENT ON COLUMN sys_user_dept_period.confirm_status IS '确认状态 draft|confirmed';
COMMENT ON COLUMN sys_user_dept_period.confirmed_at IS '确认时间';
COMMENT ON COLUMN sys_user_dept_period.confirmed_by IS '确认人';
COMMENT ON COLUMN sys_user_dept_period.confirmed_by_name IS '确认人姓名快照';
COMMENT ON COLUMN sys_user_dept_period.remark IS '备注';
COMMENT ON COLUMN sys_user_dept_period.create_channel IS '制单途径 web/app/mp';
COMMENT ON COLUMN sys_user_dept_period.update_channel IS '修改途径 web/app/mp';
COMMENT ON COLUMN sys_user_dept_period.confirm_channel IS '确认途径 web/app/mp';
COMMENT ON COLUMN sys_user_dept_period.delete_channel IS '删除途径 web/app/mp';

-- SYS-USER-WH-PERIOD-01：工作人员所属仓库区间
CREATE TABLE sys_user_warehouse_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID NOT NULL REFERENCES sys_user(id),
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
COMMENT ON TABLE sys_user_warehouse_period IS '工作人员所属仓库区间（SYS-USER-WH-PERIOD-01）';
COMMENT ON COLUMN sys_user_warehouse_period.user_id IS '工作人员';
COMMENT ON COLUMN sys_user_warehouse_period.username IS '用户名快照';
COMMENT ON COLUMN sys_user_warehouse_period.real_name IS '姓名快照';
COMMENT ON COLUMN sys_user_warehouse_period.warehouse_id IS '所属仓库（可空=无仓库）';
COMMENT ON COLUMN sys_user_warehouse_period.warehouse_code IS '仓库编码快照';
COMMENT ON COLUMN sys_user_warehouse_period.warehouse_name IS '仓库名称快照';
COMMENT ON COLUMN sys_user_warehouse_period.effective_from IS '生效起';
COMMENT ON COLUMN sys_user_warehouse_period.effective_to IS '生效止（空=当前开放段）';
COMMENT ON COLUMN sys_user_warehouse_period.change_reason IS '变更原因';
COMMENT ON COLUMN sys_user_warehouse_period.source_mode IS '生成方式';
COMMENT ON COLUMN sys_user_warehouse_period.confirm_status IS '确认状态 draft|confirmed';
COMMENT ON COLUMN sys_user_warehouse_period.confirmed_at IS '确认时间';
COMMENT ON COLUMN sys_user_warehouse_period.confirmed_by IS '确认人';
COMMENT ON COLUMN sys_user_warehouse_period.confirmed_by_name IS '确认人姓名快照';
COMMENT ON COLUMN sys_user_warehouse_period.remark IS '备注';
COMMENT ON COLUMN sys_user_warehouse_period.create_channel IS '制单途径 web/app/mp';
COMMENT ON COLUMN sys_user_warehouse_period.update_channel IS '修改途径 web/app/mp';
COMMENT ON COLUMN sys_user_warehouse_period.confirm_channel IS '确认途径 web/app/mp';
COMMENT ON COLUMN sys_user_warehouse_period.delete_channel IS '删除途径 web/app/mp';

-- AST-MANAGE-DEPT-PERIOD-01
CREATE TABLE device_manage_dept_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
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
COMMENT ON TABLE device_manage_dept_period IS '设备管理科室区间（AST-MANAGE-DEPT-PERIOD-01）';

-- AST-DEVICE-STATUS-PERIOD-01
CREATE TABLE device_status_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    device_id UUID NOT NULL REFERENCES medical_device(id),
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
COMMENT ON TABLE device_status_period IS '设备状态区间（AST-DEVICE-STATUS-PERIOD-01）';

-- SYS-MASTER-ORG-PERIOD-01
CREATE TABLE department_campus_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    dept_id UUID NOT NULL REFERENCES department(id),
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
COMMENT ON TABLE department_campus_period IS '科室所属院区区间（SYS-MASTER-ORG-PERIOD-01）';

CREATE TABLE department_parent_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    dept_id UUID NOT NULL REFERENCES department(id),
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
COMMENT ON TABLE department_parent_period IS '科室上级区间（SYS-MASTER-ORG-PERIOD-01）';

CREATE TABLE department_manager_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    dept_id UUID NOT NULL REFERENCES department(id),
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
COMMENT ON TABLE department_manager_period IS '科室负责人区间（SYS-MASTER-ORG-PERIOD-01）';

CREATE TABLE warehouse_campus_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    warehouse_id UUID NOT NULL REFERENCES warehouse(id),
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
COMMENT ON TABLE warehouse_campus_period IS '仓库所属院区区间（SYS-MASTER-ORG-PERIOD-01）';

CREATE TABLE warehouse_dept_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    warehouse_id UUID NOT NULL REFERENCES warehouse(id),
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
COMMENT ON TABLE warehouse_dept_period IS '仓库所属科室区间（SYS-MASTER-ORG-PERIOD-01）';

CREATE TABLE warehouse_manager_period (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    warehouse_id UUID NOT NULL REFERENCES warehouse(id),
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
COMMENT ON TABLE warehouse_manager_period IS '仓库负责人区间（SYS-MASTER-ORG-PERIOD-01）';



