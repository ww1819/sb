import type { FieldGroup } from './pageSchemas'

export interface ListFilterOption {
  value: string
  label: string
}

export interface MoreSearchField {
  key: string
  label: string
  placeholder?: string
  /** 关联表：输入时远程下拉联想，选中后以 ID 查询 */
  linkTable?: string
  /** 外键/字典多选：值以逗号分隔提交（PLT-UI-02） */
  multiple?: boolean
}

export interface ListFilter {
  key: string
  label: string
  dictType?: string
  type?: 'select' | 'number' | 'text' | 'date' | 'datetime' | 'daterange' | 'datetimerange'
  /** 字典多选（如状态） */
  multiple?: boolean
  /** 外键下拉（RefSelect） */
  linkTable?: string
  /** 静态选项（与 dictType 二选一） */
  options?: ListFilterOption[]
  /** 字典子集：仅展示这些 value */
  dictValues?: string[]
  /** 显示在关键词搜索框之前 */
  prepend?: boolean
  /** 显示在操作栏（新增按钮前） */
  actionBar?: boolean
  /** 单独占一行（如日期起止） */
  ownRow?: boolean
}

export interface PageConfig {
  title: string
  apiBase: string
  table: string
  columns?: string[]
  masterDetail?: boolean
  detailTable?: string
  foreignKey?: string
  listPageUrl?: string
  listFilters?: ListFilter[]
  /** 更多搜索字段（替换关键词搜索，支持组合查询） */
  moreSearchFields?: MoreSearchField[]
  /** 隐藏关键词框（仅用 listFilters 时也可设 true） */
  hideKeywordSearch?: boolean
  importable?: boolean
  importUrl?: string
  importTemplateUrl?: string
  pinyinCode?: boolean
  pinyinCodeUrl?: string
  exportUrl?: string
  /** 列表分页接口附加模式：apply / handle / verify */
  listMode?: string
  /** 列表分页固定查询参数 */
  listParams?: Record<string, string | number | boolean | undefined>
  /** 保存接口（POST，支持新增/编辑合一） */
  saveUrl?: string
  /** 删除接口前缀（默认 `${apiBase}/${table}`；专用软删/状态校验须显式指定） */
  deleteUrl?: string
  /** 启用查看（只读） */
  enableView?: boolean
  /** 是否提供变更记录（默认跟随 enableView） */
  enableChangeLog?: boolean
  /** 列表首列显示分页序号 */
  showRowIndex?: boolean
  /** 序号列是否固定左侧（默认 true；false 时随表格横滚，AST-UI-12） */
  rowIndexFixed?: boolean
  /** 序号列前显示多选框 */
  showRowSelection?: boolean
  /**
   * 工具栏布局：
   * - standard（默认）：导入/生成简码在搜索行，查询/重置/新增/导出在第二行（原行为）
   * - actions-row：查询/重置跟搜索框；新增/导出/导入/生成简码单独第二行（如供应商维护）
   */
  toolbarLayout?: 'standard' | 'actions-row'
  /** 表单抽屉位置：center（默认）| right（右侧贴边，不挡顶栏） */
  formPlacement?: 'center' | 'right'
  /** 支持表头升序/降序的列 prop */
  sortableColumns?: string[]
  /** 分组表单每行列数（如基本信息 5 列） */
  formGroupColumns?: Partial<Record<FieldGroup, number>>
  /** 覆盖分组标题；传空串可隐藏该组标题（如设备入库去掉「基本信息」） */
  formGroupTitles?: Partial<Record<FieldGroup, string>>
  /** 主从明细区标题；传空串隐藏「明细信息」 */
  detailSectionTitle?: string
  /** 头表流式排布：控件按内容宽度换行，压低高度（运维计划/执行等） */
  formFlowLayout?: boolean
  /** 表单抽屉标题（create/edit/view） */
  formTitles?: { create?: string; edit?: string; view?: string }
  /** 保存成功后是否保持表单抽屉打开（默认关闭） */
  keepFormOpenAfterSave?: boolean
  /** 表单抽屉尺寸（默认 lg） */
  formDrawerSize?: 'sm' | 'md' | 'lg' | 'xl' | 'xxl'
  /**
   * 单设备主单：头表下方「设备明细」框选设备并回填主单字段（报废等，WH-UI-35）
   * 仍无明细表；仅 UI 对齐入库主从观感。
   */
  formDeviceDetailBox?: boolean
  /**
   * 编辑/查看时按 saveUrl/{id} 拉取完整详情（含主从 items 等），
   * 避免列表行字段不全导致保存丢明细。
   */
  loadFormDetail?: boolean
  /** 隐藏新增按钮（过滤列表等） */
  hideAdd?: boolean
  /**
   * 列表底栏汇总（AST-UI-18 / AST-UI-27）：
   * 展示「总数量 / 总金额 / 当前页数量 / 当前页金额」；
   * 金额取首项 prop 的当前页求和 + 接口 aggregates.sum_{prop}
   */
  listValueSummary?: { prop: string; label: string }[]
}

export const pageRegistry: Record<string, PageConfig> = {
  '/purchase/plan': {
    title: '采购计划',
    apiBase: '/purchase',
    table: 'purchase_plan',
    masterDetail: true,
    detailTable: 'purchase_plan_item',
    foreignKey: 'plan_id',
    listPageUrl: '/purchase/plan/page',
    saveUrl: '/purchase/plan',
    formDrawerSize: 'xl',
    formFlowLayout: true,
    formGroupTitles: { basic: '', budget: '', compliance: '', approval: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    columns: [
      'plan_code',
      'campus_name',
      'dept_name',
      'applicant_name',
      'fill_date',
      'total_budget',
      'in_annual_budget',
      'budget_occupied_amount',
      'budget_subject',
      'license_summary',
      'plan_year',
      'plan_type',
      'approved_by_name',
      'approved_at',
      'approval_status',
      'create_channel',
      'benefit_analysis_url',
      'dept_argument_url'
    ],
    listFilters: [
      { key: 'approval_status', label: '审批状态', dictType: 'approval_status', multiple: true },
      { key: 'plan_type', label: '计划类型', dictType: 'plan_type', multiple: true },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true }
    ],
    formGroupColumns: { basic: 6, budget: 4 }
  },
  '/purchase/apply': {
    title: '采购申请',
    apiBase: '/purchase',
    table: 'purchase_plan',
    masterDetail: true,
    detailTable: 'purchase_plan_item',
    foreignKey: 'plan_id',
    listPageUrl: '/purchase/plan/page',
    saveUrl: '/purchase/plan',
    formDrawerSize: 'xl',
    formFlowLayout: true,
    formGroupTitles: { basic: '', budget: '', compliance: '', approval: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    listMode: 'apply',
    columns: [
      'plan_code',
      'campus_name',
      'dept_name',
      'applicant_name',
      'fill_date',
      'total_budget',
      'in_annual_budget',
      'budget_occupied_amount',
      'budget_subject',
      'license_summary',
      'plan_year',
      'plan_type',
      'approved_at',
      'flow_stage_label',
      'submit_status',
      'approval_status',
      'accept_status',
      'purchase_phase',
      'suspend_status'
    ],
    listFilters: [
      { key: 'plan_code', label: '单号', type: 'text' },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true },
      { key: 'campus_id', label: '院区', linkTable: 'campus', multiple: true },
      { key: 'fill_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'fill_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'submit_status', label: '提交', dictType: 'submit_status', multiple: true, ownRow: true },
      { key: 'approval_status', label: '审核', dictType: 'approval_status', multiple: true, ownRow: true },
      { key: 'accept_status', label: '受理', dictType: 'accept_status', multiple: true, ownRow: true },
      { key: 'purchase_phase', label: '采购阶段', dictType: 'purchase_phase', multiple: true, ownRow: true },
      { key: 'suspend_status', label: '挂起', dictType: 'suspend_status', multiple: true, ownRow: true },
      { key: 'plan_type', label: '计划类型', dictType: 'plan_type', multiple: true, ownRow: true }
    ],
    formGroupColumns: { basic: 6, budget: 4 }
  },
  // PUR-APPLY-SPLIT-01：设备科处理（会签/台账/确认/作废）
  '/purchase/apply-handle': {
    title: '采购申请处理',
    apiBase: '/purchase',
    table: 'purchase_plan',
    masterDetail: true,
    detailTable: 'purchase_plan_item',
    foreignKey: 'plan_id',
    listPageUrl: '/purchase/plan/page',
    saveUrl: '/purchase/plan',
    formDrawerSize: 'xl',
    formFlowLayout: true,
    formGroupTitles: { basic: '', budget: '', compliance: '', approval: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    hideAdd: true,
    listMode: 'handle',
    columns: [
      'plan_code',
      'campus_name',
      'dept_name',
      'applicant_name',
      'fill_date',
      'total_budget',
      'in_annual_budget',
      'budget_occupied_amount',
      'budget_subject',
      'license_summary',
      'plan_year',
      'plan_type',
      'approved_at',
      'flow_stage_label',
      'submit_status',
      'approval_status',
      'accept_status',
      'purchase_phase',
      'suspend_status',
      'apply_confirm_status',
      'void_status'
    ],
    listFilters: [
      { key: 'plan_code', label: '单号', type: 'text' },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true },
      { key: 'campus_id', label: '院区', linkTable: 'campus', multiple: true },
      { key: 'fill_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'fill_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'submit_status', label: '提交', dictType: 'submit_status', multiple: true, ownRow: true },
      { key: 'approval_status', label: '审核', dictType: 'approval_status', multiple: true, ownRow: true },
      { key: 'accept_status', label: '受理', dictType: 'accept_status', multiple: true, ownRow: true },
      { key: 'purchase_phase', label: '采购阶段', dictType: 'purchase_phase', multiple: true, ownRow: true },
      { key: 'suspend_status', label: '挂起', dictType: 'suspend_status', multiple: true, ownRow: true },
      { key: 'apply_confirm_status', label: '确认', dictType: 'apply_confirm_status', multiple: true, ownRow: true },
      { key: 'void_status', label: '作废', dictType: 'void_status', multiple: true, ownRow: true },
      { key: 'plan_type', label: '计划类型', dictType: 'plan_type', multiple: true, ownRow: true }
    ],
    formGroupColumns: { basic: 6, budget: 4 }
  },
  '/purchase/approval': {
    title: '采购申请审批',
    apiBase: '/purchase',
    table: 'sys_approval_instance',
    listPageUrl: '/purchase/approval/page'
  },
  '/purchase/project': {
    title: '设备采购计划表',
    apiBase: '/purchase',
    table: 'purchase_plan_item',
    listPageUrl: '/purchase/project/page'
  },
  '/purchase/bidding': {
    title: '招标管理',
    apiBase: '/purchase',
    table: 'purchase_plan_item',
    listPageUrl: '/purchase/bidding/page',
    showRowSelection: true
  },
  '/purchase/contract': {
    title: '设备合同管理',
    apiBase: '/purchase',
    table: 'purchase_contract',
    listPageUrl: '/purchase/contract/page',
    saveUrl: '/purchase/contract',
    showRowSelection: true,
    showRowIndex: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 4 },
    formDrawerSize: 'xl',
    loadFormDetail: true,
    formTitles: {
      create: '新增(设备购置合同)',
      edit: '编辑(设备购置合同)',
      view: '查看(设备购置合同)'
    },
    columns: [
      'business_chain_no',
      'contract_code',
      'contract_name',
      'bid_no',
      'project_name',
      'supplier_name',
      'sign_date',
      'contract_amount',
      'contract_effect_status',
      'paid_amount',
      'payment_progress',
      'approval_status',
      'status'
    ],
    listFilters: [
      { key: 'contract_code', label: '合同编号', type: 'text' },
      { key: 'supplier_id', label: '供应商', linkTable: 'supplier', multiple: true },
      { key: 'contract_name', label: '合同名称', type: 'text' },
      { key: 'sign_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'sign_dateTo', label: '止', type: 'date', ownRow: true },
      {
        key: 'approval_status',
        label: '审批状态',
        multiple: true,
        ownRow: true,
        options: [
          { value: 'unapproved', label: '未审批' },
          { value: 'approved', label: '已审批' }
        ]
      },
      {
        key: 'contract_effect_status',
        label: '落实状态',
        dictType: 'contract_effect_status',
        multiple: true,
        ownRow: true
      },
      { key: 'status', label: '合同状态', dictType: 'contract_status', multiple: true, ownRow: true }
    ]
  },
  '/purchase/acceptance': {
    title: '安装验收',
    apiBase: '/purchase',
    table: 'purchase_acceptance',
    listPageUrl: '/purchase/acceptance/page',
    saveUrl: '/purchase/acceptance',
    showRowSelection: true,
    showRowIndex: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 4 },
    formDrawerSize: 'xl',
    loadFormDetail: true,
    formTitles: {
      create: '新增(设备验收)',
      edit: '编辑(设备验收)',
      view: '查看(设备验收)'
    },
    columns: [
      'acceptance_no',
      'contract_code',
      'supplier_name',
      'acceptance_date',
      'acceptance_result',
      'approval_status',
      'approved_by_name',
      'approved_at',
      'create_channel'
    ],
    listFilters: [
      { key: 'acceptance_no', label: '验收单号', type: 'text' },
      { key: 'contract_code', label: '合同编号', type: 'text' },
      { key: 'supplier_id', label: '供应商', linkTable: 'supplier', multiple: true },
      { key: 'acceptance_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'acceptance_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'approval_status', label: '审批状态', dictType: 'acceptance_review_status', multiple: true, ownRow: true },
      { key: 'acceptance_result', label: '整单结果', dictType: 'acceptance_result', multiple: true, ownRow: true }
    ]
  },
  '/purchase/supplier': {
    title: '供应商管理',
    apiBase: '/system',
    table: 'supplier',
    importable: true,
    pinyinCode: true,
    formPlacement: 'right',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    sortableColumns: ['supplier_code', 'supplier_name'],
    enableView: true,
    listFilters: [
      { key: 'supplier_code', label: '供应商编码', type: 'text' },
      { key: 'supplier_name', label: '供应商名称', type: 'text' },
      {
        key: 'is_active',
        label: '启用',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '启用' },
          { value: 'false', label: '停用' }
        ]
      }
    ]
  },
  '/purchase/category': {
    title: '设备分类',
    apiBase: '/system',
    table: 'medical_device_category',
    formPlacement: 'right',
    showRowIndex: true,
    importable: true,
    sortableColumns: ['category_code', 'category_name', 'parent_code'],
    enableView: true
  },
  '/purchase/manufacturer': {
    title: '生产厂商',
    apiBase: '/system',
    table: 'manufacturer',
    importable: true,
    pinyinCode: true,
    formPlacement: 'right',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    sortableColumns: ['manufacturer_code', 'manufacturer_name'],
    enableView: true,
    listFilters: [
      { key: 'manufacturer_code', label: '厂商编码', type: 'text' },
      { key: 'manufacturer_name', label: '厂商名称', type: 'text' },
      {
        key: 'is_active',
        label: '启用',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '启用' },
          { value: 'false', label: '停用' }
        ]
      }
    ]
  },
  '/dict/supplier': {
    title: '供应商管理',
    apiBase: '/system',
    table: 'supplier',
    importable: true,
    pinyinCode: true,
    formPlacement: 'right',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    sortableColumns: ['supplier_code', 'supplier_name'],
    enableView: true,
    listFilters: [
      { key: 'supplier_code', label: '供应商编码', type: 'text' },
      { key: 'supplier_name', label: '供应商名称', type: 'text' },
      {
        key: 'is_active',
        label: '启用',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '启用' },
          { value: 'false', label: '停用' }
        ]
      }
    ]
  },
  '/dict/manufacturer': {
    title: '生产厂商',
    apiBase: '/system',
    table: 'manufacturer',
    importable: true,
    pinyinCode: true,
    formPlacement: 'right',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    sortableColumns: ['manufacturer_code', 'manufacturer_name'],
    enableView: true,
    listFilters: [
      { key: 'manufacturer_code', label: '厂商编码', type: 'text' },
      { key: 'manufacturer_name', label: '厂商名称', type: 'text' },
      {
        key: 'is_active',
        label: '启用',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '启用' },
          { value: 'false', label: '停用' }
        ]
      }
    ]
  },
  '/dict/category': {
    title: '设备分类',
    apiBase: '/system',
    table: 'medical_device_category',
    formPlacement: 'right',
    showRowIndex: true,
    importable: true,
    sortableColumns: ['category_code', 'category_name', 'parent_code'],
    enableView: true
  },
  '/dict/campus': {
    title: '院区管理',
    apiBase: '/system',
    table: 'campus',
    enableView: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: ['campus_code', 'campus_name', 'address', 'contact_phone', 'is_active'],
    listFilters: [
      { key: 'campus_code', label: '院区编码', type: 'text' },
      { key: 'campus_name', label: '院区名称', type: 'text' },
      {
        key: 'is_active',
        label: '启用',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '启用' },
          { value: 'false', label: '停用' }
        ]
      }
    ]
  },
  '/dict/asset-category': {
    title: '资产分类',
    apiBase: '/system',
    table: 'asset_category',
    formPlacement: 'right',
    showRowIndex: true,
    sortableColumns: ['category_code', 'category_name'],
    enableView: true
  },
  '/dict/finance-category': {
    title: '财务分类',
    apiBase: '/system',
    table: 'finance_category',
    formPlacement: 'right',
    showRowIndex: true,
    enableView: true
  },
  '/dict/dept': {
    title: '科室维护',
    apiBase: '/system',
    table: 'department',
    pinyinCode: true,
    enableView: true,
    showRowSelection: true,
    showRowIndex: true
  },
  '/dict/warehouse': {
    title: '仓库维护',
    apiBase: '/system',
    table: 'warehouse',
    enableView: true,
    showRowSelection: true,
    showRowIndex: true
  },
  '/dict/unit': {
    title: '单位维护',
    apiBase: '/system',
    table: 'unit_dict',
    formPlacement: 'right',
    showRowSelection: true,
    showRowIndex: true,
    hideKeywordSearch: true,
    sortableColumns: ['unit_code', 'unit_name'],
    enableView: true,
    listFilters: [
      { key: 'unit_code', label: '单位编码', type: 'text' },
      { key: 'unit_name', label: '单位名称', type: 'text' },
      {
        key: 'is_active',
        label: '启用',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '启用' },
          { value: 'false', label: '停用' }
        ]
      }
    ]
  },
  '/purchase/dashboard': { title: '采购看板', apiBase: '/purchase', table: 'purchase_plan' },
  '/purchase/trace': { title: '历程链', apiBase: '/purchase', table: 'purchase_plan' },
  '/purchase/history/chain': { title: '历程链', apiBase: '/purchase', table: 'purchase_plan' },
  '/purchase/history/network': { title: '历程网', apiBase: '/purchase', table: 'purchase_plan' },
  '/purchase/history/lattice': { title: '立体探索（实验）', apiBase: '/purchase', table: 'purchase_plan' },
  '/purchase/front-stage': {
    title: '招标前阶段',
    apiBase: '/purchase',
    table: 'purchase_front_stage',
    listPageUrl: '/purchase/front-stage/page'
  },
  '/purchase/pre-device': {
    title: '验收预台账',
    apiBase: '/purchase',
    table: 'purchase_pre_device',
    listPageUrl: '/purchase/pre-device/page'
  },
  '/purchase/package': {
    title: '组包管理',
    apiBase: '/purchase',
    table: 'purchase_package',
    listPageUrl: '/purchase/package/page'
  },
  '/purchase/bid': {
    title: '采购方式/标包',
    apiBase: '/purchase',
    table: 'purchase_bid',
    listPageUrl: '/purchase/bid/page'
  },
  '/purchase/central-catalog': {
    title: '集采目录',
    apiBase: '/purchase',
    table: 'purchase_central_catalog',
    listPageUrl: '/purchase/central-catalog/page'
  },
  '/asset/query': { title: '资产综合查询', apiBase: '/asset', table: 'medical_device' },
  '/asset/dynamic-stats': { title: '资产动态统计', apiBase: '/asset', table: 'medical_device' },
  '/asset/dept-inventory-apply': {
    title: '科室盘点申请',
    apiBase: '/asset',
    table: 'inventory_check',
    masterDetail: true,
    detailTable: 'inventory_check_item',
    foreignKey: 'check_id',
    listPageUrl: '/asset/inventory/page',
    saveUrl: '/asset/inventory',
    deleteUrl: '/asset/inventory',
    listParams: { check_type: 'dept' },
    formDrawerSize: 'xl',
    formGroupColumns: { basic: 6 },
    formGroupTitles: { basic: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'check_no',
      'check_name',
      'check_year',
      'check_type',
      'campus_id',
      'dept_id',
      'warehouse_id',
      'start_date',
      'checker_name',
      'created_by_name',
      'created_at',
      'approved_by_name',
      'approved_at',
      'audit_status',
      'total_count',
      'checked_count',
      'mismatch_count',
      'status'
    ],
    listFilters: [
      { key: 'check_no', label: '单号', type: 'text' },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true },
      { key: 'campus_id', label: '院区', linkTable: 'campus', multiple: true },
      { key: 'start_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'start_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'audit_status', label: '审核状态', dictType: 'audit_status', multiple: true, ownRow: true },
      {
        key: 'status',
        label: '盘点状态',
        options: [
          { value: 'planning', label: '计划中' },
          { value: 'in_progress', label: '盘点中' },
          { value: 'completed', label: '已完成' }
        ],
        multiple: true,
        ownRow: true
      }
    ]
  },
  '/asset/dept-inventory-report': {
    title: '设备盘点报表',
    apiBase: '/asset',
    table: 'inventory_check'
  },
  '/asset/import': {
    title: '资产导入',
    apiBase: '/asset',
    table: 'medical_device',
    importable: true,
    importUrl: '/asset/medical_device/import',
    importTemplateUrl: '/asset/medical_device/import/template'
  },
  '/asset/finance-sync': {
    title: '财务同步建档',
    apiBase: '/asset',
    table: 'finance_asset_sync_batch',
    listPageUrl: '/asset/finance-sync/page'
  },
  '/asset/external-disposition': {
    title: '财务处置登记',
    apiBase: '/asset',
    table: 'external_asset_disposition',
    listPageUrl: '/asset/external-disposition/page',
    saveUrl: '/asset/external-disposition',
    deleteUrl: '/asset/external-disposition',
    enableView: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formDrawerSize: 'lg',
    formGroupColumns: { basic: 2 },
    formTitles: {
      create: '登记财务处置',
      edit: '编辑财务处置',
      view: '查看财务处置'
    },
    columns: [
      'device_code',
      'device_name',
      'disposition_type',
      'scrap_no',
      'dept_name',
      'external_ref',
      'amount',
      'occurred_at',
      'created_by_name'
    ],
    listFilters: [
      { key: 'device_code', label: '设备编码', type: 'text' },
      { key: 'scrap_no', label: '报废单号', type: 'text' },
      { key: 'dept_id', label: '使用科室', linkTable: 'department', multiple: true },
      { key: 'occurred_atFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'occurred_atTo', label: '止', type: 'date', ownRow: true },
      { key: 'disposition_type', label: '处置类型', dictType: 'external_disposition_type', multiple: true, ownRow: true },
      { key: 'sync_status', label: '同步状态', dictType: 'sync_status', multiple: true, ownRow: true }
    ]
  },
  '/asset/device': {
    title: '资产登记',
    apiBase: '/asset',
    table: 'medical_device',
    listPageUrl: '/asset/device/page',
    pinyinCode: true,
    showRowIndex: true,
    rowIndexFixed: false,
    showRowSelection: true,
    keepFormOpenAfterSave: true,
    sortableColumns: ['device_code', 'device_name', 'specification', 'dept_name'],
    listParams: { hide_returned: true },
    /** AST-UI-26：上行供应商等；下行日期+设备状态 */
    listFilters: [
      { key: 'supplier_id', label: '供应商', linkTable: 'supplier' },
      { key: 'device_name', label: '设备名称', type: 'text' },
      { key: 'specification', label: '规格型号', type: 'text' },
      { key: 'warehouse_id', label: '仓库', linkTable: 'warehouse' },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true },
      { key: 'enable_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'enable_dateTo', label: '止', type: 'date', ownRow: true },
      {
        key: 'device_status',
        label: '设备状态',
        dictType: 'device_status',
        multiple: true,
        ownRow: true,
        dictValues: ['normal', 'in_use', 'maintenance', 'scrap', 'pending_verify']
      }
    ],
    moreSearchFields: [
      { key: 'device_code', label: '资产编码', placeholder: '资产编码模糊' },
      { key: 'power_tag_code', label: '电流监测标签编码', placeholder: '标签编码模糊' },
      { key: 'manufacturer_id', label: '生产厂家', placeholder: '生产厂家名称/编码', linkTable: 'manufacturer' },
      { key: 'model', label: '型号', placeholder: '型号模糊' },
      { key: 'manage_dept_id', label: '管理科室', placeholder: '科室名称/编码', linkTable: 'department', multiple: true },
      { key: 'category_id', label: '设备分类', placeholder: '多选分类', linkTable: 'medical_device_category', multiple: true },
      { key: 'category_kw', label: '设备分类模糊', placeholder: '编码/名称' },
      { key: 'asset_category_id', label: '资产分类', placeholder: '多选分类', linkTable: 'asset_category', multiple: true },
      { key: 'asset_category_kw', label: '资产分类模糊', placeholder: '编码/名称' },
      { key: 'finance_category_id', label: '财务分类', placeholder: '多选分类', linkTable: 'finance_category', multiple: true },
      { key: 'finance_category_kw', label: '财务分类模糊', placeholder: '编码/名称' },
      { key: 'serial_number', label: '序列号(SN)', placeholder: '序列号模糊' }
    ],
    enableView: true,
    listValueSummary: [{ prop: 'original_value', label: '金额' }]
  },
  '/asset/entry': {
    title: '设备入库',
    apiBase: '/asset',
    table: 'device_entry',
    masterDetail: true,
    detailTable: 'device_entry_item',
    foreignKey: 'entry_id',
    listPageUrl: '/asset/entry/page',
    saveUrl: '/asset/entry',
    formDrawerSize: 'xl',
    formFlowLayout: true,
    formGroupColumns: { basic: 6 },
    formGroupTitles: { basic: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'entry_no',
      'warehouse_name',
      'entry_date',
      'entry_type',
      'contract_code',
      'supplier_name',
      'created_by_name',
      'created_at',
      'total_amount',
      'approval_status',
      'approved_by_name',
      'approved_at'
    ],
    listFilters: [
      { key: 'supplier_id', label: '供应商', linkTable: 'supplier', multiple: true },
      { key: 'entry_no', label: '单号', type: 'text' },
      { key: 'warehouse_id', label: '仓库', linkTable: 'warehouse', multiple: true },
      { key: 'entry_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'entry_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'approval_status', label: '状态', dictType: 'acceptance_review_status', multiple: true, ownRow: true }
    ]
  },
  '/asset/stock': {
    title: '库存查询',
    apiBase: '/asset',
    table: 'medical_device',
    listPageUrl: '/asset/device/page',
    showRowIndex: true,
    showRowSelection: true,
    sortableColumns: ['device_code', 'device_name', 'specification'],
    listParams: { stock_scope: 'warehouse' },
    columns: [
      'device_code',
      'device_name',
      'brand',
      'specification',
      'model',
      'warehouse_name',
      'stock_quantity',
      'original_value',
      'net_value',
      'enable_date',
      'device_status'
    ],
    listFilters: [
      { key: 'warehouse_id', label: '仓库', linkTable: 'warehouse', prepend: true },
      { key: 'enable_dateFrom', label: '起', type: 'date', actionBar: true },
      { key: 'enable_dateTo', label: '止', type: 'date', actionBar: true }
    ],
    moreSearchFields: [
      { key: 'supplier_id', label: '供应商', placeholder: '供应商名称/编码', linkTable: 'supplier' },
      { key: 'manufacturer_id', label: '生产厂家', placeholder: '生产厂家名称/编码', linkTable: 'manufacturer' },
      { key: 'device_name', label: '资产名称', placeholder: '资产名称/简码' },
      { key: 'specification', label: '规格', placeholder: '规格模糊' },
      { key: 'model', label: '型号', placeholder: '型号模糊' },
      { key: 'manage_dept_id', label: '管理科室', placeholder: '科室名称/编码', linkTable: 'department', multiple: true },
      { key: 'category_id', label: '设备分类', placeholder: '多选分类', linkTable: 'medical_device_category', multiple: true },
      { key: 'category_kw', label: '设备分类模糊', placeholder: '编码/名称' },
      { key: 'asset_category_id', label: '资产分类', placeholder: '多选分类', linkTable: 'asset_category', multiple: true },
      { key: 'asset_category_kw', label: '资产分类模糊', placeholder: '编码/名称' },
      { key: 'finance_category_id', label: '财务分类', placeholder: '多选分类', linkTable: 'finance_category', multiple: true },
      { key: 'finance_category_kw', label: '财务分类模糊', placeholder: '编码/名称' },
      { key: 'serial_number', label: '序列号(SN)', placeholder: '序列号模糊' }
    ],
    enableView: true
  },
  '/asset/outbound': {
    title: '设备出库',
    apiBase: '/asset',
    table: 'device_outbound',
    masterDetail: true,
    detailTable: 'device_outbound_item',
    foreignKey: 'outbound_id',
    listPageUrl: '/asset/outbound/page',
    saveUrl: '/asset/outbound',
    formDrawerSize: 'xl',
    formFlowLayout: true,
    formGroupColumns: { basic: 6 },
    formGroupTitles: { basic: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'outbound_no',
      'warehouse_name',
      'dept_id',
      'created_by_name',
      'outbound_date',
      'receiver_id',
      'total_amount',
      'approved_by_name',
      'approved_at',
      'approval_status',
      'remark'
    ],
    listFilters: [
      { key: 'warehouse_id', label: '仓库', linkTable: 'warehouse', multiple: true },
      { key: 'outbound_no', label: '单号', type: 'text' },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true },
      { key: 'outbound_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'outbound_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'approval_status', label: '审批状态', dictType: 'acceptance_review_status', multiple: true, ownRow: true }
    ]
  },
  '/asset/transfer': {
    title: '资产流转',
    apiBase: '/asset',
    table: 'asset_transfer',
    listPageUrl: '/asset/transfer/page',
    saveUrl: '/asset/transfer',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    enableView: true,
    columns: [
      'transfer_no',
      'transfer_type',
      'device_code',
      'device_name',
      'from_dept_id',
      'to_dept_id',
      'from_warehouse_id',
      'to_warehouse_id',
      'transfer_date',
      'applicant_name',
      'created_by_name',
      'status'
    ],
    listFilters: [
      { key: 'transfer_no', label: '单号', type: 'text' },
      { key: 'from_warehouse_id', label: '转出库房', linkTable: 'warehouse', multiple: true },
      { key: 'to_warehouse_id', label: '转入库房', linkTable: 'warehouse', multiple: true },
      { key: 'transfer_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'transfer_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'transfer_status', multiple: true, ownRow: true },
      { key: 'transfer_type', label: '流转类型', dictType: 'transfer_type', multiple: true, ownRow: true }
    ]
  },
  '/asset/inventory': {
    title: '资产盘点',
    apiBase: '/asset',
    table: 'inventory_check',
    masterDetail: true,
    detailTable: 'inventory_check_item',
    foreignKey: 'check_id',
    listPageUrl: '/asset/inventory/page',
    saveUrl: '/asset/inventory',
    deleteUrl: '/asset/inventory',
    formDrawerSize: 'xl',
    formGroupColumns: { basic: 6 },
    formGroupTitles: { basic: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'check_no',
      'check_name',
      'check_year',
      'check_type',
      'campus_id',
      'dept_id',
      'warehouse_id',
      'start_date',
      'checker_name',
      'created_by_name',
      'created_at',
      'approved_by_name',
      'approved_at',
      'audit_status',
      'total_count',
      'checked_count',
      'mismatch_count',
      'status'
    ],
    listFilters: [
      { key: 'check_no', label: '单号', type: 'text' },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true },
      { key: 'campus_id', label: '院区', linkTable: 'campus', multiple: true },
      { key: 'start_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'start_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'audit_status', label: '审批状态', dictType: 'audit_status', multiple: true, ownRow: true }
    ]
  },
  '/asset/scrap': {
    title: '设备报废',
    apiBase: '/asset',
    table: 'device_scrap',
    listPageUrl: '/asset/scrap/page',
    saveUrl: '/asset/scrap',
    deleteUrl: '/asset/scrap',
    formDrawerSize: 'xl',
    formFlowLayout: false,
    formGroupColumns: { basic: 8 },
    formGroupTitles: { basic: '', approval: '', other: '' },
    formDeviceDetailBox: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'scrap_no',
      'dept_name',
      'item_count',
      'device_summary',
      'original_value',
      'scrap_type',
      'application_date',
      'applicant_name',
      'approver_name',
      'status',
      'approval_status'
    ],
    listFilters: [
      { key: 'scrap_no', label: '单号', type: 'text' },
      { key: 'dept_id', label: '申请科室', linkTable: 'department', multiple: true },
      { key: 'application_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'application_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'scrap_status', multiple: true, ownRow: true },
      { key: 'scrap_type', label: '报废类型', dictType: 'scrap_type', multiple: true, ownRow: true }
    ]
  },
  '/warehouse/setting': { title: '库房维护', apiBase: '/system', table: 'warehouse',
  enableView: true
},
  '/warehouse/entry': {
    title: '设备入库',
    apiBase: '/asset',
    table: 'device_entry',
    masterDetail: true,
    detailTable: 'device_entry_item',
    foreignKey: 'entry_id',
    listPageUrl: '/asset/entry/page',
    saveUrl: '/asset/entry',
    formDrawerSize: 'xl',
    formFlowLayout: true,
    formGroupColumns: { basic: 6 },
    formGroupTitles: { basic: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'entry_no',
      'warehouse_name',
      'entry_date',
      'entry_type',
      'contract_code',
      'supplier_name',
      'created_by_name',
      'created_at',
      'total_amount',
      'approval_status',
      'approved_by_name',
      'approved_at'
    ],
    listFilters: [
      { key: 'supplier_id', label: '供应商', linkTable: 'supplier', multiple: true },
      { key: 'entry_no', label: '单号', type: 'text' },
      { key: 'warehouse_id', label: '仓库', linkTable: 'warehouse', multiple: true },
      { key: 'entry_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'entry_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'approval_status', label: '状态', dictType: 'acceptance_review_status', multiple: true, ownRow: true }
    ]
  },
  '/warehouse/outbound': {
    title: '设备出库',
    apiBase: '/asset',
    table: 'device_outbound',
    masterDetail: true,
    detailTable: 'device_outbound_item',
    foreignKey: 'outbound_id',
    listPageUrl: '/asset/outbound/page',
    saveUrl: '/asset/outbound',
    formDrawerSize: 'xl',
    formFlowLayout: true,
    formGroupColumns: { basic: 6 },
    formGroupTitles: { basic: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'outbound_no',
      'warehouse_name',
      'dept_id',
      'created_by_name',
      'outbound_date',
      'receiver_id',
      'total_amount',
      'approved_by_name',
      'approved_at',
      'approval_status',
      'remark'
    ],
    listFilters: [
      { key: 'warehouse_id', label: '仓库', linkTable: 'warehouse', multiple: true },
      { key: 'outbound_no', label: '单号', type: 'text' },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true },
      { key: 'outbound_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'outbound_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'approval_status', label: '审批状态', dictType: 'acceptance_review_status', multiple: true, ownRow: true }
    ]
  },
  '/warehouse/return': {
    title: '设备退库',
    apiBase: '/asset',
    table: 'device_return',
    masterDetail: true,
    detailTable: 'device_return_item',
    foreignKey: 'return_id',
    listPageUrl: '/asset/return/page',
    saveUrl: '/asset/return',
    formDrawerSize: 'xl',
    formFlowLayout: true,
    formGroupColumns: { basic: 6 },
    formGroupTitles: { basic: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'return_no',
      'warehouse_name',
      'dept_id',
      'return_date',
      'created_by_name',
      'total_amount',
      'approved_by_name',
      'approved_at',
      'approval_status',
      'reason',
      'remark'
    ],
    listFilters: [
      { key: 'warehouse_id', label: '仓库', linkTable: 'warehouse', multiple: true },
      { key: 'return_no', label: '单号', type: 'text' },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true },
      { key: 'return_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'return_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'approval_status', label: '审批状态', dictType: 'acceptance_review_status', multiple: true, ownRow: true }
    ]
  },
  '/warehouse/goods-return': {
    title: '设备退货',
    apiBase: '/asset',
    table: 'device_goods_return',
    masterDetail: true,
    detailTable: 'device_goods_return_item',
    foreignKey: 'return_id',
    listPageUrl: '/asset/goods-return/page',
    saveUrl: '/asset/goods-return',
    formDrawerSize: 'xl',
    formFlowLayout: true,
    formGroupColumns: { basic: 6 },
    formGroupTitles: { basic: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'return_no',
      'warehouse_name',
      'supplier_name',
      'created_by_name',
      'created_at',
      'total_amount',
      'approval_status',
      'approved_by_name',
      'approved_at',
      'reason'
    ],
    listFilters: [
      { key: 'supplier_id', label: '供应商', linkTable: 'supplier', multiple: true },
      { key: 'warehouse_id', label: '仓库', linkTable: 'warehouse', multiple: true },
      { key: 'return_no', label: '单号', type: 'text' },
      { key: 'return_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'return_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'approval_status', label: '审批状态', dictType: 'acceptance_review_status', multiple: true, ownRow: true }
    ]
  },
  '/warehouse/transfer': {
    title: '库房调拨',
    apiBase: '/asset',
    table: 'asset_transfer',
    listPageUrl: '/asset/transfer/page',
    saveUrl: '/asset/transfer',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    enableView: true,
    columns: [
      'transfer_no',
      'transfer_type',
      'device_code',
      'device_name',
      'from_dept_id',
      'to_dept_id',
      'from_warehouse_id',
      'to_warehouse_id',
      'transfer_date',
      'applicant_name',
      'created_by_name',
      'status'
    ],
    listFilters: [
      { key: 'transfer_no', label: '单号', type: 'text' },
      { key: 'from_warehouse_id', label: '转出库房', linkTable: 'warehouse', multiple: true },
      { key: 'to_warehouse_id', label: '转入库房', linkTable: 'warehouse', multiple: true },
      { key: 'transfer_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'transfer_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'transfer_status', multiple: true, ownRow: true },
      { key: 'transfer_type', label: '流转类型', dictType: 'transfer_type', multiple: true, ownRow: true }
    ]
  },
  '/warehouse/inventory': {
    title: '库存盘点',
    apiBase: '/asset',
    table: 'inventory_check',
    masterDetail: true,
    detailTable: 'inventory_check_item',
    foreignKey: 'check_id',
    listPageUrl: '/asset/inventory/page',
    saveUrl: '/asset/inventory',
    deleteUrl: '/asset/inventory',
    formDrawerSize: 'xl',
    formGroupColumns: { basic: 6 },
    formGroupTitles: { basic: '', other: '' },
    detailSectionTitle: '',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'check_no',
      'check_name',
      'check_year',
      'check_type',
      'campus_id',
      'dept_id',
      'warehouse_id',
      'start_date',
      'checker_name',
      'created_by_name',
      'created_at',
      'approved_by_name',
      'approved_at',
      'audit_status',
      'total_count',
      'checked_count',
      'mismatch_count',
      'status'
    ],
    listFilters: [
      { key: 'check_no', label: '单号', type: 'text' },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true },
      { key: 'campus_id', label: '院区', linkTable: 'campus', multiple: true },
      { key: 'start_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'start_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'audit_status', label: '审批状态', dictType: 'audit_status', multiple: true, ownRow: true }
    ]
  },
  '/warehouse/scrap': {
    title: '报废申请',
    apiBase: '/asset',
    table: 'device_scrap',
    listPageUrl: '/asset/scrap/page',
    saveUrl: '/asset/scrap',
    deleteUrl: '/asset/scrap',
    formDrawerSize: 'xl',
    formFlowLayout: false,
    formGroupColumns: { basic: 8 },
    formGroupTitles: { basic: '', approval: '', other: '' },
    formDeviceDetailBox: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'scrap_no',
      'dept_name',
      'item_count',
      'device_summary',
      'original_value',
      'scrap_type',
      'application_date',
      'applicant_name',
      'approver_name',
      'status',
      'approval_status'
    ],
    listFilters: [
      { key: 'scrap_no', label: '单号', type: 'text' },
      { key: 'dept_id', label: '申请科室', linkTable: 'department', multiple: true },
      { key: 'application_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'application_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'scrap_status', multiple: true, ownRow: true },
      { key: 'scrap_type', label: '报废类型', dictType: 'scrap_type', multiple: true, ownRow: true }
    ]
  },
  '/warehouse/scrap-review': {
    title: '报废审核',
    apiBase: '/asset',
    table: 'device_scrap',
    listPageUrl: '/asset/scrap/page',
    saveUrl: '/asset/scrap',
    hideAdd: true,
    enableView: true,
    formDrawerSize: 'xl',
    formFlowLayout: false,
    formGroupColumns: { basic: 8 },
    formGroupTitles: { basic: '', approval: '', other: '' },
    formDeviceDetailBox: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    listParams: { status: 'pending' },
    columns: [
      'scrap_no',
      'dept_name',
      'item_count',
      'device_summary',
      'original_value',
      'scrap_type',
      'application_date',
      'applicant_name',
      'approver_name',
      'status',
      'approval_status'
    ],
    listFilters: [
      { key: 'scrap_no', label: '单号', type: 'text' },
      { key: 'dept_id', label: '申请科室', linkTable: 'department', multiple: true },
      { key: 'application_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'application_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'scrap_type', label: '报废类型', dictType: 'scrap_type', multiple: true, ownRow: true }
    ]
  },
  '/warehouse/scrap-query': {
    title: '报废查询',
    apiBase: '/asset',
    table: 'device_scrap',
    listPageUrl: '/asset/scrap/page',
    saveUrl: '/asset/scrap',
    hideAdd: true,
    enableView: true,
    formDrawerSize: 'xl',
    formFlowLayout: false,
    formGroupColumns: { basic: 8 },
    formGroupTitles: { basic: '', approval: '', other: '' },
    formDeviceDetailBox: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'scrap_no',
      'dept_name',
      'item_count',
      'device_summary',
      'original_value',
      'scrap_type',
      'application_date',
      'applicant_name',
      'approver_name',
      'status',
      'approval_status'
    ],
    listFilters: [
      { key: 'status', label: '状态', dictType: 'scrap_status', multiple: true },
      { key: 'scrap_type', label: '报废类型', dictType: 'scrap_type', multiple: true }
    ],
    moreSearchFields: [
      { key: 'scrap_no', label: '报废单号' },
      { key: 'dept_id', label: '申请科室', linkTable: 'department' }
    ]
  },
  // AST-INSP-DUAL-01：旧 /asset/inspection 已废弃，统一 /inspect/*
  '/repair/high-apply': {
    title: '高额维修申请',
    apiBase: '/repair',
    table: 'repair_high_apply',
    listPageUrl: '/repair/high-apply/page',
    enableView: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'apply_no',
      'device_code',
      'device_name',
      'estimated_amount',
      'purchase_method',
      'status',
      'plan_code'
    ],
    listFilters: [
      { key: 'apply_no', label: '申请单号', type: 'text' },
      { key: 'device_code', label: '设备编码', type: 'text' },
      {
        key: 'status',
        label: '状态',
        type: 'select',
        multiple: true,
        ownRow: true,
        options: [
          { value: 'draft', label: '草稿' },
          { value: 'confirmed', label: '已确认' }
        ]
      }
    ]
  },
  '/repair/apply': {
    title: '报修申请',
    apiBase: '/repair',
    table: 'repair_workorder',
    listPageUrl: '/repair/workorder/page',
    listMode: 'apply',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    enableView: true
  },
  '/repair/handle': {
    title: '维修处理',
    apiBase: '/repair',
    table: 'repair_workorder',
    listPageUrl: '/repair/workorder/page',
    listMode: 'handle',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true
  },
  '/repair/verify': {
    title: '维修验收',
    apiBase: '/repair',
    table: 'repair_workorder',
    listPageUrl: '/repair/workorder/page',
    listMode: 'verify',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true
  },
  '/repair/workorder': {
    title: '维修工单',
    apiBase: '/repair',
    table: 'repair_workorder',
    listPageUrl: '/repair/workorder/page',
    saveUrl: '/repair/workorder',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    listFilters: [{ key: 'statuses', label: '状态', dictType: 'wo_status', multiple: true, ownRow: true }]
  },
  '/repair/engineer': { title: '维修工程师管理', apiBase: '/repair', table: 'sys_user' },
  '/repair/spare-archive': {
    title: '配件档案管理',
    apiBase: '/repair',
    table: 'spare_part',
    pinyinCode: true,
    listPageUrl: '/repair/spare/page',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'part_code',
      'part_name',
      'pinyin_code',
      'specification',
      'model',
      'unit_id',
      'unit_price',
      'stock_quantity',
      'min_stock',
      'max_stock',
      'storage_location',
      'warehouse_id',
      'manufacturer_id',
      'category',
      'is_active'
    ],
    listFilters: [
      { key: 'part_code', label: '配件编码', type: 'text' },
      { key: 'part_name', label: '配件名称', type: 'text' },
      { key: 'category', label: '分类', type: 'text' },
      { key: 'manufacturer_id', label: '生产厂家', linkTable: 'manufacturer', multiple: true, ownRow: true },
      {
        key: 'is_active',
        label: '启用',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '启用' },
          { value: 'false', label: '停用' }
        ]
      }
    ]
  },
  '/repair/fault': { title: '故障库', apiBase: '/repair', table: 'fault_type_dict',
  enableView: true
},
  '/repair/process-type': { title: '维修进程类型', apiBase: '/repair', table: 'repair_process_type', enableView: true },
  '/maintain/param': { title: '保养参数设置', apiBase: '/maintain', table: 'maintenance_level' },
  '/maintain/plan': {
    title: '保养计划',
    apiBase: '/maintain',
    table: 'maintenance_plan',
    listPageUrl: '/maintain/plan/page',
    saveUrl: '/maintain/plan',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formDrawerSize: 'xl',
    formGroupColumns: { basic: 6, approval: 6 },
    formGroupTitles: { basic: '', approval: '' },
    formFlowLayout: true,
    columns: [
      'plan_no',
      'plan_name',
      'template_name',
      'maintenance_level',
      'dept_id',
      'assigned_user_name',
      'cycle_days',
      'next_due_date',
      'approval_status',
      'status'
    ],
    listFilters: [
      { key: 'plan_no', label: '计划单号', type: 'text' },
      { key: 'plan_name', label: '计划名称', type: 'text' },
      { key: 'dept_id', label: '责任科室', linkTable: 'department', multiple: true },
      { key: 'template_id', label: '保养模板', linkTable: 'maintenance_template' },
      { key: 'next_due_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'next_due_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'approval_status', label: '审核状态', dictType: 'maintain_approval_status', multiple: true, ownRow: true },
      { key: 'status', label: '计划状态', dictType: 'maintain_plan_status', multiple: true, ownRow: true }
    ]
  },
  '/maintain/execution': {
    title: '保养执行',
    apiBase: '/maintain',
    table: 'maintenance_execution',
    listPageUrl: '/maintain/execution/page',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 4, workflow: 4, approval: 4 },
    formFlowLayout: true,
    columns: [
      'execution_no',
      'plan_no',
      'source_type',
      'execution_kind',
      'template_name',
      'maintenance_level',
      'planned_date',
      'status',
      'executor_name'
    ],
    listFilters: [
      { key: 'execution_no', label: '执行单号', type: 'text' },
      { key: 'plan_no', label: '计划单号', type: 'text' },
      { key: 'planned_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'planned_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'maintain_exec_status', multiple: true, ownRow: true },
      {
        key: 'source_type',
        label: '来源',
        multiple: true,
        ownRow: true,
        options: [
          { value: 'from_plan', label: '计划生成' },
          { value: 'ad_hoc', label: '直开' }
        ]
      },
      { key: 'execution_kind', label: '执行类型', dictType: 'ops_execution_kind', multiple: true, ownRow: true }
    ]
  },
  '/maintain/query': {
    title: '保养记录查询',
    apiBase: '/maintain',
    table: 'maintenance_execution_item',
    listPageUrl: '/maintain/query/page',
    showRowIndex: true,
    showRowSelection: true,
    listFilters: [
      { key: 'resultStatus', label: '保养结果', dictType: 'maintain_result', multiple: true },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true }
    ]
  },
  '/maintain/template': { title: '保养模板', apiBase: '/maintain', table: 'maintenance_template', saveUrl: '/maintain/template' },
  '/maintain/record': { title: '保养记录', apiBase: '/maintain', table: 'maintenance_record', saveUrl: '/maintain/record' },
  '/maintain/device': {
    title: '保养设备管理',
    apiBase: '/maintain',
    table: 'ops_maintain_device',
    listPageUrl: '/maintain/device/page',
    hideAdd: true
  },
  '/inspect/param': { title: '巡检参数设置', apiBase: '/inspect', table: 'inspection_type' },
  '/inspect/plan': {
    title: '巡检计划',
    apiBase: '/inspect',
    table: 'inspection_plan',
    listPageUrl: '/inspect/plan/page',
    saveUrl: '/inspect/plan',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formDrawerSize: 'xl',
    formGroupColumns: { basic: 6, approval: 6 },
    formGroupTitles: { basic: '', approval: '' },
    formFlowLayout: true,
    columns: [
      'plan_no',
      'plan_name',
      'template_name',
      'inspection_type_id',
      'dept_id',
      'assigned_inspector_name',
      'cycle_days',
      'next_due_date',
      'approval_status',
      'status'
    ],
    listFilters: [
      { key: 'plan_no', label: '计划单号', type: 'text' },
      { key: 'plan_name', label: '计划名称', type: 'text' },
      { key: 'dept_id', label: '责任科室', linkTable: 'department', multiple: true },
      { key: 'template_id', label: '巡检模板', linkTable: 'inspection_template' },
      { key: 'next_due_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'next_due_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'approval_status', label: '审核状态', dictType: 'inspect_approval_status', multiple: true, ownRow: true },
      { key: 'status', label: '计划状态', dictType: 'plan_status', multiple: true, ownRow: true }
    ]
  },
  '/inspect/execution': {
    title: '巡检执行',
    apiBase: '/inspect',
    table: 'inspection_execution',
    listPageUrl: '/inspect/execution/page',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 4, workflow: 4, approval: 4 },
    formFlowLayout: true,
    columns: [
      'execution_no',
      'plan_no',
      'source_type',
      'execution_kind',
      'template_name',
      'planned_date',
      'status',
      'executor_name'
    ],
    listFilters: [
      { key: 'execution_no', label: '执行单号', type: 'text' },
      { key: 'plan_no', label: '计划单号', type: 'text' },
      { key: 'planned_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'planned_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'inspect_exec_status', multiple: true, ownRow: true },
      {
        key: 'source_type',
        label: '来源',
        multiple: true,
        ownRow: true,
        options: [
          { value: 'from_plan', label: '计划生成' },
          { value: 'ad_hoc', label: '直开' }
        ]
      },
      { key: 'execution_kind', label: '执行类型', dictType: 'ops_execution_kind', multiple: true, ownRow: true }
    ]
  },
  '/inspect/query': {
    title: '巡检记录查询',
    apiBase: '/inspect',
    table: 'inspection_execution_item',
    listPageUrl: '/inspect/query/page',
    showRowIndex: true,
    showRowSelection: true,
    listFilters: [
      { key: 'resultStatus', label: '巡检结果', dictType: 'inspect_result', multiple: true },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true }
    ]
  },
  '/inspect/device': {
    title: '巡检设备管理',
    apiBase: '/inspect',
    table: 'ops_inspect_device',
    listPageUrl: '/inspect/device/page',
    hideAdd: true
  },
  '/metrology/param': { title: '计量参数设置', apiBase: '/metrology', table: 'metrology_category' },
  '/metrology/plan': {
    title: '计量计划',
    apiBase: '/metrology',
    table: 'metrology_plan',
    listPageUrl: '/metrology/plan/page',
    saveUrl: '/metrology/plan',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 4, workflow: 4, approval: 4 },
    formFlowLayout: true,
    columns: [
      'plan_code',
      'plan_name',
      'template_name',
      'device_code',
      'device_name',
      'category_id',
      'org_id',
      'cycle_days',
      'next_due_date',
      'approval_status',
      'status'
    ],
    listFilters: [
      { key: 'plan_code', label: '计划编号', type: 'text' },
      { key: 'plan_name', label: '计划名称', type: 'text' },
      { key: 'template_id', label: '计量模板', linkTable: 'metrology_template' },
      { key: 'org_id', label: '检定机构', linkTable: 'metrology_org' },
      { key: 'next_due_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'next_due_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'approval_status', label: '审核状态', dictType: 'metrology_approval_status', multiple: true, ownRow: true },
      { key: 'status', label: '计划状态', dictType: 'plan_status', multiple: true, ownRow: true }
    ]
  },
  '/metrology/execution': {
    title: '计量执行',
    apiBase: '/metrology',
    table: 'metrology_execution',
    listPageUrl: '/metrology/execution/page',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 4, workflow: 4, approval: 4 },
    formFlowLayout: true,
    columns: [
      'execution_no',
      'plan_code',
      'template_name',
      'org_id',
      'planned_date',
      'status',
      'assigned_inspector_name'
    ],
    listFilters: [
      { key: 'execution_no', label: '执行单号', type: 'text' },
      { key: 'plan_code', label: '计划编号', type: 'text' },
      { key: 'planned_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'planned_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'metrology_exec_status', multiple: true, ownRow: true },
      { key: 'org_id', label: '检定机构', linkTable: 'metrology_org', ownRow: true }
    ]
  },
  '/metrology/query': {
    title: '计量记录查询',
    apiBase: '/metrology',
    table: 'metrology_execution_item',
    listPageUrl: '/metrology/query/page',
    showRowIndex: true,
    showRowSelection: true,
    listFilters: [
      { key: 'resultStatus', label: '检定结果', dictType: 'metrology_result', multiple: true },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true }
    ]
  },
  '/qc/risk': {
    title: '风险评估',
    apiBase: '/qc',
    table: 'risk_assessment',
    listPageUrl: '/qc/risk/page',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'assessment_no',
      'device_code',
      'device_name',
      'assessment_date',
      'assessor_name',
      'risk_level',
      'assessment_result',
      'status'
    ],
    listFilters: [
      { key: 'assessment_no', label: '评估单号', type: 'text' },
      { key: 'device_code', label: '设备编码', type: 'text' },
      { key: 'device_name', label: '设备名称', type: 'text' },
      { key: 'assessment_dateFrom', label: '评估日', type: 'date', ownRow: true },
      { key: 'assessment_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'risk_level', label: '风险等级', dictType: 'risk_level', multiple: true, ownRow: true },
      { key: 'status', label: '状态', dictType: 'risk_assessment_status', multiple: true, ownRow: true }
    ]
  },
  '/qc/adverse': { title: '不良事件', apiBase: '/qc', table: 'adverse_event' },
  '/qc/adverse/report': {
    title: '不良事件上报',
    apiBase: '/qc',
    table: 'adverse_event',
    listPageUrl: '/qc/adverse/page',
    saveUrl: '/qc/adverse',
    listParams: { openOnly: true },
    listFilters: [
      { key: 'status', label: '状态', dictType: 'adverse_status', multiple: true },
      { key: 'severityLevel', label: '严重等级', dictType: 'adverse_severity', multiple: true }
    ]
  },
  '/qc/adverse/query': {
    title: '不良事件查询',
    apiBase: '/qc',
    table: 'adverse_event',
    listPageUrl: '/qc/adverse/page',
    showRowIndex: true,
    showRowSelection: true,
    enableView: true,
    listFilters: [
      { key: 'status', label: '状态', dictType: 'adverse_status', multiple: true },
      { key: 'severityLevel', label: '严重等级', dictType: 'adverse_severity', multiple: true },
      { key: 'eventType', label: '事件类型', dictType: 'adverse_event_type', multiple: true }
    ]
  },
  '/qc/metrology': { title: '计量管理', apiBase: '/qc', table: 'metrology_record' },
  '/qc/performance': { title: '性能检测', apiBase: '/qc', table: 'performance_test' },
  '/asset/warranty-term': {
    title: '设备维保信息',
    apiBase: '/asset',
    table: 'device_warranty',
    listPageUrl: '/asset/warranty/page',
    saveUrl: '/asset/warranty',
    loadFormDetail: true,
    enableView: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formDrawerSize: 'xl',
    formGroupColumns: { basic: 2, remark: 1 },
    columns: [
      'supplier_name',
      'contact_phone',
      'coverage_type',
      'start_date',
      'end_date',
      'under_warranty',
      'total_amount',
      'device_count',
      'created_by_name'
    ],
    listFilters: [
      { key: 'supplier_id', label: '维保公司', linkTable: 'supplier', multiple: true },
      { key: 'coverage_type', label: '维保范围', dictType: 'warranty_coverage_type', multiple: true },
      { key: 'end_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'end_dateTo', label: '止', type: 'date', ownRow: true },
      {
        key: 'under_warranty',
        label: '是否在保',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '在保' },
          { value: 'false', label: '不在保' }
        ]
      }
    ]
  },
  '/asset/device-license': {
    title: '设备证照',
    apiBase: '/asset',
    table: 'device_license',
    listPageUrl: '/asset/device-license/page',
    saveUrl: '/asset/device-license',
    deleteUrl: '/asset/device-license',
    enableView: true,
    showRowIndex: true,
    formDrawerSize: 'lg',
    formGroupColumns: { basic: 2 },
    listFilters: [
      { key: 'license_type', label: '证照类型', dictType: 'device_license_type', actionBar: true }
    ]
  },
  '/asset/expiry-board': {
    title: '证照与培训到期',
    apiBase: '/asset',
    table: 'device_license'
  },
  '/asset/device-training-auth': {
    title: '培训授权',
    apiBase: '/asset',
    table: 'device_training_auth',
    listPageUrl: '/asset/device-training-auth/page',
    saveUrl: '/asset/device-training-auth',
    deleteUrl: '/asset/device-training-auth',
    enableView: true,
    showRowIndex: true,
    formDrawerSize: 'lg',
    formGroupColumns: { basic: 2 },
    listFilters: [
      { key: 'auth_scope', label: '授权范围', dictType: 'auth_scope', actionBar: true }
    ]
  },
  '/maintenance-contract/list': {
    title: '维保合同',
    apiBase: '/maintenance-contract',
    table: 'maintenance_contract',
    listPageUrl: '/maintenance-contract/page',
    saveUrl: '/maintenance-contract/maintenance_contract',
    enableView: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 2 },
    columns: [
      'contract_code',
      'contract_name',
      'supplier_id',
      'start_date',
      'end_date',
      'contract_amount',
      'coverage_type',
      'status'
    ],
    listFilters: [
      { key: 'contract_code', label: '合同编码', type: 'text' },
      { key: 'contract_name', label: '合同名称', type: 'text' },
      { key: 'supplier_id', label: '供应商', linkTable: 'supplier', multiple: true },
      { key: 'start_dateFrom', label: '开始', type: 'date', ownRow: true },
      { key: 'start_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'end_dateFrom', label: '结束', type: 'date', ownRow: true },
      { key: 'end_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'contract_status', multiple: true, ownRow: true }
    ]
  },
  '/maintenance-contract/fulfillment': {
    title: '履约记录',
    apiBase: '/maintenance-contract',
    table: 'maintenance_contract_fulfillment',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true
  },
  '/special/life': {
    title: '生命支持设备',
    apiBase: '/special',
    table: 'life_support_device',
    listPageUrl: '/special/life/page',
    saveUrl: '/special/life',
    enableView: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 2, status: 2, compliance: 2 },
    columns: [
      'device_code',
      'device_name',
      'dept_name',
      'criticality_level',
      'standby_status',
      'next_test_date',
      'responsible_person_name'
    ],
    listFilters: [
      { key: 'device_code', label: '设备编码', type: 'text' },
      { key: 'device_name', label: '设备名称', type: 'text' },
      { key: 'dept_id', label: '所属科室', linkTable: 'department', multiple: true },
      { key: 'next_test_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'next_test_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'criticality_level', label: '关键等级', dictType: 'criticality_level', multiple: true, ownRow: true },
      { key: 'standby_status', label: '备用状态', dictType: 'standby_status', multiple: true, ownRow: true },
      {
        key: 'expiringOnly',
        label: '待测筛选',
        type: 'select',
        ownRow: true,
        options: [{ value: 'true', label: '仅30天内待测' }]
      }
    ]
  },
  '/special/radiation': {
    title: '特种设备登记',
    apiBase: '/special',
    table: 'special_device',
    listPageUrl: '/special/radiation/page',
    saveUrl: '/special/radiation',
    enableView: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 2, compliance: 2 },
    columns: [
      'device_code',
      'device_name',
      'dept_name',
      'special_type',
      'license_no',
      'license_expiry_date',
      'next_inspection_date'
    ],
    listFilters: [
      { key: 'device_code', label: '设备编码', type: 'text' },
      { key: 'device_name', label: '设备名称', type: 'text' },
      { key: 'dept_id', label: '所属科室', linkTable: 'department', multiple: true },
      { key: 'license_expiry_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'license_expiry_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'special_type', label: '特种类型', dictType: 'special_type', multiple: true, ownRow: true },
      {
        key: 'expiringOnly',
        label: '证照筛选',
        type: 'select',
        ownRow: true,
        options: [{ value: 'true', label: '仅30天内证照到期' }]
      }
    ]
  },
  '/special/emergency': {
    title: '应急设备库',
    apiBase: '/special',
    table: 'emergency_device_pool',
    listPageUrl: '/special/emergency/page'
  },
  '/special/leased': {
    title: '租赁设备',
    apiBase: '/special',
    table: 'leased_device',
    listPageUrl: '/special/leased/page',
    enableView: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 2, finance: 2, time: 2, status: 2 },
    columns: [
      'device_code',
      'device_name',
      'dept_name',
      'lessor_name',
      'contract_no',
      'lease_start_date',
      'lease_end_date',
      'monthly_rent',
      'status'
    ],
    listFilters: [
      { key: 'device_code', label: '设备编码', type: 'text' },
      { key: 'contract_no', label: '合同编号', type: 'text' },
      { key: 'lessor_id', label: '出租方', linkTable: 'supplier', multiple: true },
      { key: 'lease_end_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'lease_end_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'lease_status', multiple: true, ownRow: true },
      {
        key: 'expiringOnly',
        label: '到期筛选',
        type: 'select',
        ownRow: true,
        options: [{ value: 'true', label: '仅30天内到期' }]
      }
    ]
  },
  '/special/alerts': { title: '证照到期提醒', apiBase: '/special', table: 'special_device' },
  '/shared/device': {
    title: '公用设备管理',
    apiBase: '/shared',
    table: 'shared_device',
    listPageUrl: '/shared/device/page',
    saveUrl: '/shared/device',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'device_code',
      'device_name',
      'dept_name',
      'shared_loan_status',
      'shared_fee_mode',
      'shared_fee_unit_price',
      'location_detail'
    ],
    listFilters: [
      { key: 'device_code', label: '设备编码', type: 'text' },
      { key: 'device_name', label: '设备名称', type: 'text' },
      { key: 'dept_id', label: '归属科室', linkTable: 'department', multiple: true },
      {
        key: 'shared_loan_status',
        label: '借调状态',
        dictType: 'shared_loan_display_status',
        multiple: true,
        ownRow: true
      },
      { key: 'shared_fee_mode', label: '计费方式', dictType: 'shared_fee_mode', multiple: true, ownRow: true }
    ]
  },
  '/shared/lock': {
    title: '智能锁对',
    apiBase: '/shared',
    table: 'device_lock_pair',
    listPageUrl: '/shared/lock/page',
    saveUrl: '/shared/lock',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'lock_pair_no',
      'host_code',
      'tag_code',
      'lock_name',
      'location_detail',
      'device_code',
      'device_name',
      'lock_status',
      'is_active',
      'hardware_enabled'
    ],
    listFilters: [
      { key: 'lock_pair_no', label: '锁对编号', type: 'text' },
      { key: 'host_code', label: '母端业务码', type: 'text' },
      { key: 'device_code', label: '设备编码', type: 'text' },
      { key: 'lock_status', label: '锁状态', dictType: 'lock_status', multiple: true, ownRow: true },
      {
        key: 'unboundOnly',
        label: '绑定筛选',
        type: 'select',
        ownRow: true,
        options: [{ value: 'true', label: '仅未绑定' }]
      },
      {
        key: 'activeOnly',
        label: '启用筛选',
        type: 'select',
        ownRow: true,
        options: [{ value: 'true', label: '仅启用' }]
      }
    ]
  },
  '/shared/unmanned': {
    title: '无人值守开锁',
    apiBase: '/shared',
    table: 'device_lock_session'
  },
  '/shared/loan': {
    title: '借调申请',
    apiBase: '/shared',
    table: 'shared_device_loan',
    listPageUrl: '/shared/loan/page',
    saveUrl: '/shared/loan',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'loan_no',
      'device_code',
      'device_name',
      'from_dept_name',
      'to_dept_name',
      'loan_start',
      'loan_end',
      'fee_mode',
      'fee_unit_price',
      'applicant_name',
      'status'
    ],
    listFilters: [
      { key: 'loan_no', label: '借调单号', type: 'text' },
      { key: 'device_code', label: '设备编码', type: 'text' },
      { key: 'to_dept_id', label: '借入科室', linkTable: 'department', multiple: true },
      { key: 'loan_startFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'loan_startTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'loan_status', multiple: true, ownRow: true }
    ]
  },
  '/shared/loan-approve': {
    title: '借调审批',
    apiBase: '/shared',
    table: 'shared_device_loan',
    listPageUrl: '/shared/loan/page',
    listParams: { pendingOnly: true },
    hideAdd: true,
    enableView: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'loan_no',
      'device_code',
      'device_name',
      'from_dept_name',
      'to_dept_name',
      'loan_start',
      'loan_end',
      'fee_mode',
      'fee_unit_price',
      'applicant_name',
      'status'
    ],
    listFilters: [
      { key: 'loan_no', label: '借调单号', type: 'text' },
      { key: 'device_code', label: '设备编码', type: 'text' },
      { key: 'to_dept_id', label: '借入科室', linkTable: 'department', multiple: true },
      { key: 'loan_startFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'loan_startTo', label: '止', type: 'date', ownRow: true }
    ]
  },
  '/shared/return': {
    title: '归还申请',
    apiBase: '/shared',
    table: 'shared_device_return',
    listPageUrl: '/shared/return/page',
    saveUrl: '/shared/return',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'return_no',
      'loan_no',
      'device_name',
      'return_date',
      'applicant_name',
      'status'
    ],
    listFilters: [
      { key: 'return_no', label: '归还单号', type: 'text' },
      { key: 'loan_no', label: '借调单号', type: 'text' },
      { key: 'device_name', label: '设备名称', type: 'text' },
      { key: 'return_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'return_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'return_status', multiple: true, ownRow: true }
    ]
  },
  '/shared/return-approve': {
    title: '归还审批',
    apiBase: '/shared',
    table: 'shared_device_return',
    listPageUrl: '/shared/return/page',
    listParams: { pendingOnly: true },
    hideAdd: true,
    enableView: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'return_no',
      'loan_no',
      'device_name',
      'return_date',
      'applicant_name',
      'status'
    ],
    listFilters: [
      { key: 'return_no', label: '归还单号', type: 'text' },
      { key: 'loan_no', label: '借调单号', type: 'text' },
      { key: 'device_name', label: '设备名称', type: 'text' },
      { key: 'return_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'return_dateTo', label: '止', type: 'date', ownRow: true }
    ]
  },
  '/shared/fee': {
    title: '借调收费',
    apiBase: '/shared',
    table: 'shared_device_fee',
    listPageUrl: '/shared/fee/page',
    saveUrl: '/shared/fee',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'fee_no',
      'loan_no',
      'device_code',
      'device_name',
      'fee_amount',
      'fee_date',
      'paid_status'
    ],
    listFilters: [
      { key: 'fee_no', label: '收费单号', type: 'text' },
      { key: 'loan_no', label: '借调单号', type: 'text' },
      { key: 'device_code', label: '设备编码', type: 'text' },
      { key: 'fee_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'fee_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'paidStatus', label: '收费状态', dictType: 'paid_status', multiple: true, ownRow: true }
    ]
  },
  '/shared/record': {
    title: '借调记录查询',
    apiBase: '/shared',
    table: 'shared_device_loan',
    listPageUrl: '/shared/record/page',
    listFilters: [{ key: 'status', label: '状态', dictType: 'loan_status', multiple: true }]
  },
  '/pm/param': { title: '预防性维护参数', apiBase: '/pm', table: 'pm_type' },
  '/pm/plan': {
    title: '预防性维护计划',
    apiBase: '/pm',
    table: 'pm_plan',
    listPageUrl: '/pm/plan/page',
    saveUrl: '/pm/plan',
    loadFormDetail: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 4, workflow: 4, approval: 4 },
    formFlowLayout: true,
    columns: [
      'plan_no',
      'plan_name',
      'template_name',
      'pm_type_id',
      'dept_id',
      'assigned_user_name',
      'cycle_days',
      'next_due_date',
      'approval_status',
      'status'
    ],
    listFilters: [
      { key: 'plan_no', label: '计划单号', type: 'text' },
      { key: 'plan_name', label: '计划名称', type: 'text' },
      { key: 'dept_id', label: '责任科室', linkTable: 'department', multiple: true },
      { key: 'template_id', label: 'PM模板', linkTable: 'pm_template' },
      { key: 'next_due_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'next_due_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'approval_status', label: '审核状态', dictType: 'maintain_approval_status', multiple: true, ownRow: true },
      { key: 'status', label: '计划状态', dictType: 'maintain_plan_status', multiple: true, ownRow: true }
    ]
  },
  '/pm/execution': {
    title: '预防性维护执行',
    apiBase: '/pm',
    table: 'pm_execution',
    listPageUrl: '/pm/execution/page',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    formGroupColumns: { basic: 4, workflow: 4, approval: 4 },
    formFlowLayout: true,
    columns: [
      'execution_no',
      'plan_no',
      'source_type',
      'execution_kind',
      'template_name',
      'planned_date',
      'status',
      'executor_name'
    ],
    listFilters: [
      { key: 'execution_no', label: '执行单号', type: 'text' },
      { key: 'plan_no', label: '计划单号', type: 'text' },
      { key: 'planned_dateFrom', label: '日期', type: 'date', ownRow: true },
      { key: 'planned_dateTo', label: '止', type: 'date', ownRow: true },
      { key: 'status', label: '状态', dictType: 'maintain_exec_status', multiple: true, ownRow: true },
      {
        key: 'source_type',
        label: '来源',
        multiple: true,
        ownRow: true,
        options: [
          { value: 'from_plan', label: '计划生成' },
          { value: 'ad_hoc', label: '直开' }
        ]
      },
      { key: 'execution_kind', label: '执行类型', dictType: 'ops_execution_kind', multiple: true, ownRow: true }
    ]
  },
  '/pm/query': {
    title: '预防性维护记录',
    apiBase: '/pm',
    table: 'pm_execution_item',
    listPageUrl: '/pm/query/page',
    showRowIndex: true,
    showRowSelection: true,
    listFilters: [
      { key: 'resultStatus', label: '维护结果', dictType: 'maintain_result', multiple: true },
      { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true }
    ]
  },
  '/pm/device': {
    title: '预防性维护设备管理',
    apiBase: '/pm',
    table: 'ops_pm_device',
    listPageUrl: '/pm/device/page',
    hideAdd: true,
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true
  },
  '/analytics/mapping': {
    title: '效益分析对照',
    apiBase: '/analytics',
    table: 'benefit_mapping',
    listPageUrl: '/analytics/mapping/page',
    saveUrl: '/analytics/mapping'
  },
  '/analytics/efficiency': { title: '效率分析', apiBase: '/analytics', table: 'medical_device' },
  '/analytics/benefit-query': { title: '效益分析查询', apiBase: '/analytics', table: 'medical_device' },
  '/analytics/charge-audit': { title: '收费项目审核', apiBase: '/analytics', table: 'medical_device' },
  '/analytics/sync': { title: '效益分析提取', apiBase: '/analytics', table: 'integration_sync_task' },
  '/analytics/summary': {
    title: '效益分析报表',
    apiBase: '/analytics',
    table: 'device_benefit_summary',
    listPageUrl: '/analytics/summary/page',
    listFilters: [{ key: 'benefitLevel', label: '效益等级', dictType: 'benefit_level' }]
  },
  '/analytics/cost': {
    title: '效益分析上报',
    apiBase: '/analytics',
    table: 'device_cost_record',
    listPageUrl: '/analytics/cost/page',
    saveUrl: '/analytics/cost',
    listFilters: [{ key: 'costType', label: '成本类型', dictType: 'cost_type' }]
  },
  '/analytics/device': { title: '单机效益分析', apiBase: '/analytics', table: 'medical_device', listPageUrl: '/analytics/benefit/device/page' },
  '/power/station': {
    title: '基站维护',
    apiBase: '/power',
    table: 'power_base_station',
    listPageUrl: '/power/station/page',
    saveUrl: '/power/station',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'station_code',
      'station_name',
      'campus_id',
      'location',
      'ip_address',
      'protocol_type',
      'status',
      'is_active'
    ],
    listFilters: [
      { key: 'station_code', label: '基站编码', type: 'text' },
      { key: 'station_name', label: '基站名称', type: 'text' },
      { key: 'campus_id', label: '院区', linkTable: 'campus', multiple: true },
      { key: 'location', label: '安装位置', type: 'text' },
      { key: 'status', label: '状态', dictType: 'power_station_status', multiple: true, ownRow: true },
      { key: 'protocol_type', label: '协议', dictType: 'power_protocol_type', multiple: true, ownRow: true },
      {
        key: 'is_active',
        label: '启用',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '启用' },
          { value: 'false', label: '停用' }
        ]
      }
    ]
  },
  '/power/tag': {
    title: '标签维护',
    apiBase: '/power',
    table: 'power_tag',
    listPageUrl: '/power/tag/page',
    saveUrl: '/power/tag',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    columns: [
      'tag_code',
      'tag_name',
      'device_code',
      'device_name',
      'station_name',
      'rated_power',
      'standby_current_max_ma',
      'standby_current_min_ma',
      'install_date',
      'is_active'
    ],
    listFilters: [
      { key: 'tag_code', label: '标签编码', type: 'text' },
      { key: 'tag_name', label: '标签名称', type: 'text' },
      { key: 'device_code', label: '设备编码', type: 'text' },
      { key: 'station_id', label: '所属基站', linkTable: 'power_base_station' },
      {
        key: 'is_active',
        label: '启用',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '启用' },
          { value: 'false', label: '停用' }
        ]
      },
      { key: 'install_dateFrom', label: '安装日', type: 'date', ownRow: true },
      { key: 'install_dateTo', label: '止', type: 'date', ownRow: true }
    ]
  },
  '/power/status': { title: '设备运行状态', apiBase: '/power', table: 'power_device_status', listPageUrl: '/power/status/page' },
  '/power/stats': { title: '设备运行统计', apiBase: '/power', table: 'power_monitor_record' },
  '/power/record': {
    title: '监测记录',
    apiBase: '/power',
    table: 'power_monitor_record',
    listPageUrl: '/power/record/page'
  },
  '/screen/equipment': { title: '设备运营大屏', apiBase: '/screen', table: 'medical_device' },
  '/screen/warehouse-twin': { title: '数字孪生大屏', apiBase: '/screen', table: 'warehouse' },
  '/system/campus': {
    title: '院区管理',
    apiBase: '/system',
    table: 'campus',
    enableView: true,
    showRowIndex: true,
    hideKeywordSearch: true
  },
  '/system/warehouse': { title: '仓库维护', apiBase: '/system', table: 'warehouse',
  enableView: true
},
  '/system/dept': { title: '科室管理', apiBase: '/system', table: 'department',
  enableView: true
},
  '/system/user': { title: '用户管理', apiBase: '/system', table: 'sys_user',
  enableView: true,
  showRowIndex: true,
  showRowSelection: true
},
  '/system/role': { title: '工作组管理', apiBase: '/system', table: 'sys_role',
  enableView: true
},
  '/system/dict': { title: '数据字典', apiBase: '/system', table: 'sys_dict' },
  '/system/log': { title: '操作日志', apiBase: '/system', table: 'sys_operation_log' },
  '/system/approval': { title: '审批配置', apiBase: '/system', table: 'sys_approval_flow' },
  '/system/supplier': {
    title: '供应商管理',
    apiBase: '/system',
    table: 'supplier',
    importable: true,
    pinyinCode: true,
    formPlacement: 'right',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    sortableColumns: ['supplier_code', 'supplier_name'],
    enableView: true,
    listFilters: [
      { key: 'supplier_code', label: '供应商编码', type: 'text' },
      { key: 'supplier_name', label: '供应商名称', type: 'text' },
      {
        key: 'is_active',
        label: '启用',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '启用' },
          { value: 'false', label: '停用' }
        ]
      }
    ]
  },
  '/system/category': {
    title: '设备分类',
    apiBase: '/system',
    table: 'medical_device_category',
    formPlacement: 'right',
    showRowIndex: true,
    importable: true,
    sortableColumns: ['category_code', 'category_name', 'parent_code'],
    enableView: true
  },
  '/system/manufacturer': {
    title: '生产厂商',
    apiBase: '/system',
    table: 'manufacturer',
    importable: true,
    pinyinCode: true,
    formPlacement: 'right',
    showRowIndex: true,
    showRowSelection: true,
    hideKeywordSearch: true,
    sortableColumns: ['manufacturer_code', 'manufacturer_name'],
    enableView: true,
    listFilters: [
      { key: 'manufacturer_code', label: '厂商编码', type: 'text' },
      { key: 'manufacturer_name', label: '厂商名称', type: 'text' },
      {
        key: 'is_active',
        label: '启用',
        type: 'select',
        ownRow: true,
        options: [
          { value: 'true', label: '启用' },
          { value: 'false', label: '停用' }
        ]
      }
    ]
  },
  '/system/config': { title: '系统配置', apiBase: '/system', table: 'sys_config',
  enableView: true
},
  '/system/camera-debug': { title: '高拍仪调试', apiBase: '/system', table: 'sys_config' }
}

export function getPageConfig(path: string): PageConfig | undefined {
  return pageRegistry[path]
}
