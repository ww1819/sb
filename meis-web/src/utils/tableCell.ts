import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

export type StatusTagType = '' | 'success' | 'warning' | 'danger' | 'info'

/** 仅匹配独立词段，避免 station_name 被 state 误伤（PLT-STATUS-CN-01 修订） */
const STATUS_PROP_PATTERN = /(^|_)(status|state|urgency|priority|phase|stage)(_|$)/i
const STATUS_DICT_PATTERN = /(^|_)(status|state|urgency|priority|phase|stage)(_|$)/i
const AMOUNT_PROP_PATTERN = /amount|budget|price|total|cost|fee|quantity|num|count|value/i

const EXTRA_STATUS_DICTS = new Set(['acceptance_result', 'line_accept_result'])

export function isStatusField(prop: string, dictType?: string) {
  if (dictType && EXTRA_STATUS_DICTS.has(dictType)) return true
  if (dictType && STATUS_DICT_PATTERN.test(dictType)) return true
  if (prop === 'is_active' || prop === 'is_clinical') return true
  return STATUS_PROP_PATTERN.test(prop)
}

export function isAmountField(prop: string, type?: string) {
  if (/(^|_)year$/i.test(prop)) return false
  // 台数/条数/数量：禁止按金额两位小数（设备数量显示 1 而非 1.00）
  if (
    /_count$/i.test(prop) ||
    /(^|_)(item_count|qty_count|quantity)(_|$)/i.test(prop) ||
    /^quantity$/i.test(prop)
  ) {
    return false
  }
  // 含 budget 但非金额：列入年度预算 / 科目 / 备注 / 年度
  if (/^(in_annual_budget|budget_subject|budget_remark|budget_year)$/i.test(prop)) return false
  if (type === 'number' && AMOUNT_PROP_PATTERN.test(prop)) return true
  // 勿用裸 /budget/：否则 in_annual_budget 会被当成金额直出英文码
  return /(^|_)(amount|price|cost|fee)(_|$)|total_budget|unit_budget|budget_occupied/i.test(prop)
}

export function isNumericField(prop: string, type?: string) {
  if (type === 'date' || type === 'datetime' || type === 'file') return false
  // 年度按普通文本展示，避免 toLocaleString 千分位（如 2,026）
  if (/(^|_)year$/i.test(prop)) return false
  if (type === 'number') return true
  // 用边界匹配，避免 fill_date 被 day、plan_year 以外误伤
  return /(^|_)(sort_order|month|day|count|quantity|num)(_|$)/i.test(prop)
}

export function isBooleanField(prop: string, value: unknown) {
  if (prop.startsWith('is_')) return true
  return typeof value === 'boolean'
}

export function formatCellNumber(value: unknown, asAmount = false) {
  if (value === null || value === undefined || value === '') return '-'
  const n = Number(value)
  if (!Number.isFinite(n)) return String(value)
  if (asAmount) {
    return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
  }
  // 整数数量等：不显示小数位
  if (Number.isInteger(n)) {
    return n.toLocaleString('zh-CN', { maximumFractionDigits: 0 })
  }
  return n.toLocaleString('zh-CN')
}

export function statusTagType(value: unknown): StatusTagType {
  if (value === true || value === 'true' || value === 1 || value === '1') return 'success'
  if (value === false || value === 'false' || value === 0 || value === '0') return 'info'

  const s = String(value ?? '').toLowerCase()
  if (s === 'passed') return 'success'
  if (s === 'partial_passed' || s === 'in_progress') return 'warning'
  // 未提交/草稿：中性灰蓝，与「审批中」橙色区分（须先于泛匹配「待」）
  if (s === 'draft' || s.includes('未提交') || s.includes('待提交') || s === '草稿') return 'info'
  if (['active', 'enabled', 'approved', 'completed', 'done', 'normal', '在用', '启用', '正常', '已通过', '已完成'].some((k) => s.includes(k))) {
    return 'success'
  }
  if (['pending', 'processing', 'waiting', '审批中', '处理中', '进行中', '待'].some((k) => s.includes(k))) {
    return 'warning'
  }
  if (['disabled', 'rejected', 'cancelled', 'failed', 'closed', 'scrap', 'returned', '停用', '驳回', '取消', '报废', '关闭', '退货', '已退货'].some((k) => s.includes(k))) {
    return 'danger'
  }
  return 'info'
}

export function formatStatusLabel(value: unknown, prop?: string, dictType?: string) {
  if (prop === 'is_active') {
    if (value === true || value === 'true' || value === 1 || value === '1') return '启用'
    if (value === false || value === 'false' || value === 0 || value === '0') return '停用'
  }
  if (prop === 'is_clinical') {
    if (value === true || value === 'true' || value === 1 || value === '1') return '临床'
    if (value === false || value === 'false' || value === 0 || value === '0') return '非临床'
  }
  if (value === null || value === undefined || value === '') return '-'
  // 其余布尔 / is_*：统一是/否，避免列表直接显示 true/false
  if (prop?.startsWith('is_') || typeof value === 'boolean') {
    if (value === true || value === 'true' || value === 1 || value === '1') return '是'
    if (value === false || value === 'false' || value === 0 || value === '0') return '否'
  }
  // 仅状态/字典码走解析；属性类字段禁止套「未知(码)」
  if (dictType || (prop && isStatusField(prop, dictType))) {
    return resolveCodedLabel({ value, prop, dictType })
  }
  return String(value)
}

export function columnAlign(prop: string, type?: string) {
  if (isAmountField(prop, type) || isNumericField(prop, type)) return 'right'
  return undefined
}
