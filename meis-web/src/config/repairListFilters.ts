import type { ListFilter } from './pageRegistry'

const WO_STATUS_APPLY = [
  'draft',
  'reported',
  'dispatching',
  'pending_accept',
  'accepted',
  'repairing',
  'pending_verify',
  'verify_rejected',
  'verified',
  'closed',
  'cancelled',
  'suspended'
] as const

const WO_STATUS_HANDLE = [
  'reported',
  'dispatching',
  'pending_accept',
  'accepted',
  'repairing',
  'suspended',
  'verify_rejected',
  'pending_verify',
  'verified'
] as const

const ASSIGNMENT_FILTER: ListFilter = {
  key: 'assignment',
  label: '指派',
  type: 'select',
  ownRow: true,
  options: [
    { value: 'unassigned', label: '未指派' },
    { value: 'assigned', label: '已指派' }
  ]
}

const COMMON_TEXT_FILTERS: ListFilter[] = [
  { key: 'wo_no', label: '工单号', type: 'text' },
  { key: 'device_code', label: '设备编码', type: 'text' },
  { key: 'reportDeptId', label: '报修科室', linkTable: 'department', multiple: true },
  { key: 'assignedUserId', label: '负责人', linkTable: 'repair_engineer', multiple: true }
]

const DATE_STATUS_BASE: ListFilter[] = [
  { key: 'reportTimeFrom', label: '日期', type: 'date', ownRow: true },
  { key: 'reportTimeTo', label: '止', type: 'date', ownRow: true },
  { key: 'urgencyLevel', label: '紧急程度', dictType: 'urgency', multiple: true, ownRow: true }
]

/** 报修申请：未删全量，状态可多选（REP-UI-02） */
export const REPAIR_APPLY_FILTERS: ListFilter[] = [
  ...COMMON_TEXT_FILTERS,
  ...DATE_STATUS_BASE,
  {
    key: 'statuses',
    label: '状态',
    dictType: 'wo_status',
    multiple: true,
    ownRow: true,
    dictValues: [...WO_STATUS_APPLY]
  },
  ASSIGNMENT_FILTER
]

/** 维修处理：默认范围见 mode=handle；状态筛选为子集多选 */
export const REPAIR_HANDLE_FILTERS: ListFilter[] = [
  ...COMMON_TEXT_FILTERS,
  ...DATE_STATUS_BASE,
  {
    key: 'statuses',
    label: '状态',
    dictType: 'wo_status',
    multiple: true,
    ownRow: true,
    dictValues: [...WO_STATUS_HANDLE]
  },
  ASSIGNMENT_FILTER
]

/** 维修验收 */
export const REPAIR_VERIFY_FILTERS: ListFilter[] = [
  ...COMMON_TEXT_FILTERS,
  ...DATE_STATUS_BASE,
  {
    key: 'statuses',
    label: '状态',
    dictType: 'wo_status',
    multiple: true,
    ownRow: true,
    dictValues: ['pending_verify', 'verified', 'closed']
  }
]

export const REPAIR_APPLY_COLUMNS = [
  'wo_no',
  'device_code',
  'device_name',
  'contact_phone',
  'report_time',
  'fault_description',
  'urgency_level',
  'status'
] as const

export const REPAIR_HANDLE_COLUMNS = [
  'wo_no',
  'device_code',
  'device_name',
  'assigned_user_id',
  'report_time',
  'fault_description',
  'urgency_level',
  'status'
] as const

export const REPAIR_VERIFY_COLUMNS = [
  'wo_no',
  'device_code',
  'device_name',
  'assigned_user_id',
  'report_time',
  'fault_description',
  'urgency_level',
  'status'
] as const
