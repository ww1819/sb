import type { Component } from 'vue'
import {
  Box,
  Calendar,
  Collection,
  DataBoard,
  Document,
  DocumentChecked,
  Flag,
  List,
  Monitor,
  MoreFilled,
  Odometer,
  Refresh,
  Search,
  ShoppingCart,
  Tools,
  WarningFilled
} from '@element-plus/icons-vue'

export type DashboardProfile = 'admin' | 'asset' | 'repair' | 'purchase'

/** 工作台顶部运维摘要卡 */
export type DashboardKpiKey =
  | 'repairingDevices'
  | 'maintainExecuting'
  | 'inspectExecuting'
  | 'metrologyDue'
  | 'maintContracts'
  | 'maintContractsExpiring'
  | 'maintainPlanRemind'
  | 'deviceWarrantyDue'
  | 'deviceServiceExpiryDue'

export type DashboardChartKey =
  | 'trend'
  | 'brand'
  | 'status'
  | 'category'
  | 'origin'
  | 'newDevice'
  | 'deptValue'

export interface DashboardKpiConfig {
  key: DashboardKpiKey
  /** 底部类别名 */
  title: string
  /** 数值前文案，可空 */
  prefix?: string
  /** 数值单位 */
  unit: string
  hint?: string
  icon: Component
  color: string
  bgColor: string
}

export interface DashboardProfileConfig {
  id: DashboardProfile
  title: string
  subtitle: string
  kpis: DashboardKpiConfig[]
  quickPaths: string[]
  charts: DashboardChartKey[]
  showTodos: boolean
  showMessages: boolean
}

const KPI: Record<DashboardKpiKey, Omit<DashboardKpiConfig, 'key'>> = {
  repairingDevices: {
    title: '维修',
    prefix: '维修中',
    unit: '台',
    icon: Odometer,
    color: '#fa8c16',
    bgColor: 'rgba(250, 140, 22, 0.12)'
  },
  maintainExecuting: {
    title: '保养执行单',
    prefix: '保养中',
    unit: '单',
    icon: Collection,
    color: '#52c41a',
    bgColor: 'rgba(82, 196, 26, 0.12)'
  },
  inspectExecuting: {
    title: '巡检执行单',
    prefix: '巡检中',
    unit: '单',
    icon: Search,
    color: '#1677ff',
    bgColor: 'rgba(22, 119, 255, 0.12)'
  },
  metrologyDue: {
    title: '计量到期提醒',
    unit: '台',
    icon: DataBoard,
    color: '#722ed1',
    bgColor: 'rgba(114, 46, 209, 0.12)'
  },
  maintContracts: {
    title: '维保合同',
    unit: '份',
    icon: Refresh,
    color: '#13c2c2',
    bgColor: 'rgba(19, 194, 194, 0.12)'
  },
  maintContractsExpiring: {
    title: '维保合同即将到期',
    unit: '份',
    icon: Document,
    color: '#2f54eb',
    bgColor: 'rgba(47, 84, 235, 0.12)'
  },
  maintainPlanRemind: {
    title: '保养计划提醒',
    unit: '项',
    icon: Calendar,
    color: '#13c2c2',
    bgColor: 'rgba(19, 194, 194, 0.12)'
  },
  deviceWarrantyDue: {
    title: '设备保质期提醒',
    unit: '台',
    icon: Flag,
    color: '#fa8c16',
    bgColor: 'rgba(250, 140, 22, 0.12)'
  },
  deviceServiceExpiryDue: {
    title: '设备使用到期提醒',
    unit: '台',
    icon: MoreFilled,
    color: '#fa8c16',
    bgColor: 'rgba(250, 140, 22, 0.12)'
  }
}

const DEFAULT_KPIS: DashboardKpiKey[] = [
  'repairingDevices',
  'maintainExecuting',
  'inspectExecuting',
  'metrologyDue',
  'maintContracts',
  'maintContractsExpiring',
  'maintainPlanRemind',
  'deviceWarrantyDue',
  'deviceServiceExpiryDue'
]

function kpi(...keys: DashboardKpiKey[]): DashboardKpiConfig[] {
  return keys.map((key) => ({ key, ...KPI[key] }))
}

export const DASHBOARD_PROFILES: Record<DashboardProfile, DashboardProfileConfig> = {
  admin: {
    id: 'admin',
    title: '管理工作台',
    subtitle: '全院设备运营概览',
    kpis: kpi(...DEFAULT_KPIS),
    quickPaths: ['/repair/workorder', '/asset/outbound', '/asset/inventory', '/purchase/plan'],
    charts: ['status', 'category', 'origin', 'brand', 'newDevice', 'trend'],
    showTodos: true,
    showMessages: true
  },
  asset: {
    id: 'asset',
    title: '资产管理工作台',
    subtitle: '设备台账、盘点与流转',
    kpis: kpi(...DEFAULT_KPIS),
    quickPaths: ['/asset/device', '/asset/outbound', '/asset/inventory', '/asset/transfer'],
    charts: ['status', 'brand', 'deptValue', 'newDevice'],
    showTodos: true,
    showMessages: true
  },
  repair: {
    id: 'repair',
    title: '维修工程师工作台',
    subtitle: '工单响应与保养执行',
    kpis: kpi(...DEFAULT_KPIS),
    quickPaths: ['/repair/apply', '/repair/handle', '/repair/verify', '/repair/spare-archive'],
    charts: ['trend', 'status'],
    showTodos: true,
    showMessages: true
  },
  purchase: {
    id: 'purchase',
    title: '采购管理工作台',
    subtitle: '计划编制与审批跟进',
    kpis: kpi(...DEFAULT_KPIS),
    quickPaths: ['/purchase/plan', '/purchase/project', '/purchase/contract', '/asset/device'],
    charts: ['newDevice', 'brand'],
    showTodos: true,
    showMessages: false
  }
}

export const ALL_QUICK_ENTRIES = [
  {
    label: '快速报修',
    desc: '提交设备故障工单',
    path: '/repair/apply',
    icon: WarningFilled,
    color: '#fa541c',
    bgColor: 'rgba(250, 84, 28, 0.08)'
  },
  {
    label: '设备领用',
    desc: '办理出库与领用',
    path: '/asset/outbound',
    icon: Box,
    color: '#1677ff',
    bgColor: 'rgba(22, 119, 255, 0.08)'
  },
  {
    label: '资产盘点',
    desc: '发起盘点任务',
    path: '/asset/inventory',
    icon: List,
    color: '#13c2c2',
    bgColor: 'rgba(19, 194, 194, 0.08)'
  },
  {
    label: '采购计划',
    desc: '编制采购计划',
    path: '/purchase/plan',
    icon: ShoppingCart,
    color: '#fa8c16',
    bgColor: 'rgba(250, 140, 22, 0.08)'
  },
  {
    label: '工单处理',
    desc: '维修工单跟进',
    path: '/repair/handle',
    icon: Tools,
    color: '#722ed1',
    bgColor: 'rgba(114, 46, 209, 0.08)'
  },
  {
    label: '设备台账',
    desc: '查看设备档案',
    path: '/asset/device',
    icon: Monitor,
    color: '#1677ff',
    bgColor: 'rgba(22, 119, 255, 0.08)'
  },
  {
    label: '维保合同',
    desc: '合同台账与到期',
    path: '/maintenance-contract/list',
    icon: DocumentChecked,
    color: '#13c2c2',
    bgColor: 'rgba(19, 194, 194, 0.08)'
  },
  {
    label: '保养计划',
    desc: '保养计划管理',
    path: '/maintain/plan',
    icon: Calendar,
    color: '#52c41a',
    bgColor: 'rgba(82, 196, 26, 0.08)'
  }
]

export function resolveDashboardProfile(roles: string[] | undefined): DashboardProfile {
  const set = new Set((roles ?? []).map((r) => r.toLowerCase()))
  if (set.has('admin') || set.has('tenant_admin') || set.has('equipment_head') || set.has('hospital_leader')) {
    return 'admin'
  }
  if (set.has('purchase_staff')) return 'purchase'
  if (set.has('engineer') || set.has('clinical_user')) return 'repair'
  if (set.has('dept_admin') || set.has('warehouse_keeper')) return 'asset'
  return 'admin'
}
