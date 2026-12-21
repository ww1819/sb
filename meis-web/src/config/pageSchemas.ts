import { businessSchemas } from './businessSchemas'

export type FieldGroup =
  | 'basic'
  | 'finance'
  | 'location'
  | 'vendor'
  | 'accounting'
  | 'approval'
  | 'attachment'
  | 'remark'
  | 'detail'
  | 'workflow'
  | 'time'
  | 'status'
  | 'compliance'
  | 'event'
  | 'authority'
  | 'rule'
  | 'budget'
  | 'other'

export interface FieldSchema {
  prop: string
  label: string
  type?: 'text' | 'number' | 'date' | 'datetime' | 'select' | 'textarea' | 'boolean' | 'json' | 'file' | 'imageList'
  /** imageList 最大张数 */
  maxCount?: number
  dictType?: string
  linkTable?: string
  /** 覆盖 RefSelect 的 valueKey（如 unit 存 unit_name） */
  linkValueKey?: string
  /** 外键下拉标签不拼编码，只显示名称（如申报人只显示姓名） */
  linkHideCode?: boolean
  /** 产品定稿允许现场录入列表中没有的名称（约定包 §5.25） */
  linkAllowCreate?: boolean
  /**
   * 外键变更时从关联实体详情回填表单字段（约定包 §5.6）。
   * key=表单 prop，value=关联实体字段名。
   */
  fillFromLink?: Record<string, string>
  widget?: 'repairDevicePicker' | 'devicePicker' | 'stationPicker'
  group?: FieldGroup
  required?: boolean
  readonly?: boolean
  list?: boolean
  detail?: boolean
  /** 明细表是否可本地升/降序 */
  detailSortable?: boolean
  /** 数量等：保存时须严格大于该值（如 0） */
  minExclusive?: number
  /** 数字控件小数位；数量类建议 0 */
  precision?: number
  width?: number
  /** 表单控件固定/最大宽度（px）；未设则随栅格撑满 */
  controlWidth?: number
  span?: number
  placeholder?: string
  /** 列表单元格对齐；未设时走 columnAlign 默认（金额/数字右齐） */
  align?: 'left' | 'center' | 'right'
  /**
   * 明细/列表长文本：左对齐、顶对齐、可换行（设备名称/规格等）
   * 为 true 时默认 align=left，并关闭单行省略
   */
  wrap?: boolean
  /** 列表列固定：left / right */
  fixed?: 'left' | 'right'
  /** 表格列 class（如状态窄列 col-status-fn） */
  className?: string
  /** 是否出现在表单，默认 true；false 仅列表等展示 */
  form?: boolean
  /** textarea 行数，默认 3 */
  rows?: number
  /**
   * 明细行条件展示：任一列为真，或任一列非空，才可编辑。
   * 整列在没有任何命中行时隐藏。
   */
  visibleWhen?: { anyTruthy?: string[]; anyNotBlank?: string[] }
}

export const tableSchemas: Record<string, FieldSchema[]> = {
  ...businessSchemas,
  sys_user: [
    { prop: 'username', label: '用户名', list: true },
    { prop: 'real_name', label: '姓名', list: true },
    { prop: 'employee_no', label: '工号', list: true },
    { prop: 'phone', label: '电话', list: true },
    { prop: 'email', label: '邮箱' },
    { prop: 'job_title', label: '职务', list: true },
    { prop: 'password_changed_at', label: '密码修改时间', type: 'datetime', readonly: true },
    { prop: 'is_active', label: '启用', list: true }
  ],
  sys_role: [
    { prop: 'role_code', label: '工作组编码', list: true },
    { prop: 'role_name', label: '工作组名称', list: true },
    { prop: 'description', label: '描述', list: true }
  ],
  campus: [
    { prop: 'campus_code', label: '院区编码', list: true, required: true, width: 110 },
    { prop: 'campus_name', label: '院区名称', list: true, required: true, width: 140 },
    { prop: 'address', label: '地址', list: true, width: 180 },
    { prop: 'contact_phone', label: '联系电话', list: true, width: 140 },
    { prop: 'is_active', label: '启用', type: 'boolean', list: true, width: 90, align: 'center' }
  ],
  department: [
    { prop: 'dept_code', label: '科室编码', list: true, required: true },
    { prop: 'dept_name', label: '科室名称', list: true, required: true },
    { prop: 'pinyin_code', label: '拼音简码', list: true },
    { prop: 'campus_id', label: '院区', linkTable: 'campus' },
    { prop: 'building_id', label: '建筑物', linkTable: 'building' },
    { prop: 'contact_email', label: '联系邮箱' },
    { prop: 'is_clinical', label: '临床科室', list: true },
    { prop: 'sort_order', label: '排序', type: 'number', list: true },
    { prop: 'is_active', label: '启用', list: true }
  ],
  warehouse: [
    { prop: 'warehouse_code', label: '库房编码', list: true, required: true },
    { prop: 'warehouse_name', label: '库房名称', list: true, required: true },
    { prop: 'warehouse_type', label: '库房类型', dictType: 'warehouse_type', list: true },
    { prop: 'campus_id', label: '院区', linkTable: 'campus', list: true },
    { prop: 'dept_id', label: '归属科室', linkTable: 'department', list: true },
    { prop: 'manager_id', label: '管理员', linkTable: 'sys_user' },
    { prop: 'address', label: '地址', list: true },
    { prop: 'sort_order', label: '排序', type: 'number', list: true },
    { prop: 'is_active', label: '启用', list: true }
  ],
  sys_dict: [
    { prop: 'dict_type', label: '字典类型', list: true, required: true },
    { prop: 'dict_code', label: '编码', list: true, required: true },
    { prop: 'dict_label', label: '标签', list: true, required: true },
    { prop: 'dict_value', label: '值', list: true },
    { prop: 'sort_order', label: '排序', type: 'number', list: true }
  ],
  sys_operation_log: [
    { prop: 'created_at', label: '时间', list: true },
    { prop: 'module_name', label: '模块', list: true },
    { prop: 'operation_desc', label: '操作', list: true },
    { prop: 'ip_address', label: 'IP', list: true }
  ]
}

export function getSchema(table: string): FieldSchema[] {
  return tableSchemas[table] ?? []
}

/** 收集表 schema 中所有外键 linkTable，用于预加载显示名称 */
export function collectLinkTables(...tables: string[]): string[] {
  const set = new Set<string>()
  for (const table of tables) {
    if (!table) continue
    for (const f of getSchema(table)) {
      if (f.linkTable) set.add(f.linkTable)
    }
  }
  return [...set]
}

export function fieldSchemaByProp(table: string, prop: string): FieldSchema {
  return getSchema(table).find((f) => f.prop === prop) ?? { prop, label: prop }
}

export function getListFields(table: string): FieldSchema[] {
  const schema = getSchema(table)
  const listed = schema.filter((f) => f.list)
  return listed.length ? listed : schema.slice(0, 12)
}

export function getDetailFields(table: string): FieldSchema[] {
  const schema = getSchema(table)
  const detail = schema.filter((f) => f.detail)
  return detail.length ? detail : schema.filter((f) => !f.readonly).slice(0, 10)
}

export function getGroupedFields(table: string): { group: FieldGroup; fields: FieldSchema[] }[] {
  const schema = getSchema(table)
  const groups = new Map<FieldGroup, FieldSchema[]>()
  for (const f of schema) {
    if (f.form === false) continue
    const g = f.group ?? 'other'
    if (!groups.has(g)) groups.set(g, [])
    groups.get(g)!.push(f)
  }
  const order: FieldGroup[] = [
    'basic',
    'budget',
    'finance',
    'location',
    'vendor',
    'time',
    'accounting',
    'status',
    'workflow',
    'approval',
    'compliance',
    'event',
    'authority',
    'rule',
    'other',
    'attachment',
    'remark'
  ]
  return order.filter((g) => groups.has(g)).map((g) => ({ group: g, fields: groups.get(g)! }))
}

const groupTitleMap: Record<FieldGroup, string> = {
  basic: '基本信息',
  budget: '预算情况',
  finance: '财务信息',
  location: '位置信息',
  vendor: '厂家信息',
  time: '合同信息',
  accounting: '财务信息',
  status: '状态信息',
  workflow: '执行与途径',
  approval: '制单审核',
  compliance: '合规信息',
  event: '事件信息',
  authority: '监管信息',
  rule: '规则信息',
  attachment: '附件',
  remark: '备注',
  detail: '明细',
  other: '其他'
}

export function groupTitle(g: FieldGroup) {
  return groupTitleMap[g] ?? g
}
