<template>
  <view class="detail-page">
    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="!device" class="empty">设备不存在</view>
    <view v-else>
      <view v-if="childError" class="child-error">部分明细加载失败：{{ childError }}</view>
      <view class="card">
        <view class="section-title">基本信息</view>
        <view class="row" v-for="f in basicFields" :key="f.key">
          <text class="label">{{ f.label }}</text>
          <text class="value">{{ display(f) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">证照与合规</view>
        <view class="row" v-for="f in certFields" :key="f.key">
          <text class="label">{{ f.label }}</text>
          <text class="value">{{ display(f) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">厂商与财务</view>
        <view class="row" v-for="f in vendorFields" :key="f.key">
          <text class="label">{{ f.label }}</text>
          <text class="value">{{ display(f) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">标识与责任</view>
        <view class="row" v-for="f in idFields" :key="f.key">
          <text class="label">{{ f.label }}</text>
          <text class="value">{{ display(f) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">管理标志</view>
        <view class="row" v-for="f in flagFields" :key="f.key">
          <text class="label">{{ f.label }}</text>
          <text class="value">{{ display(f) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">附属低值品（只读）</view>
        <view v-if="accessories.length === 0" class="sub-empty">{{ childEmpty('accessories', '暂无附属低值品') }}</view>
        <view v-for="(row, i) in accessories" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ text(row.accessory_name) }} · {{ text(row.accessory_code) }}</text>
          <text class="sub-meta">数量 {{ text(row.quantity) }} · 单价 {{ text(row.unit_price) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">换件履历（只读）</view>
        <view v-if="spareReplacements.length === 0" class="sub-empty">{{ childEmpty('spareReplacements', '暂无换件记录') }}</view>
        <view v-for="(row, i) in spareReplacements" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ text(row.part_name || row.spare_part_name) }} · {{ text(row.part_code || row.spare_part_code) }}</text>
          <text class="sub-meta">{{ text(row.replaced_at || row.created_at) }} · {{ resolveStatusLabel('source_mode', row.source_mode || row.row_kind) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">报废进度（只读）</view>
        <view v-if="scraps.length === 0" class="sub-empty">{{ childEmpty('scraps', '暂无报废申请') }}</view>
        <view v-for="(row, i) in scraps" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ text(row.scrap_no) }} · {{ resolveStatusLabel('scrap_status', row.status) }}</text>
          <text class="sub-meta">申请 {{ text(row.application_date || row.created_at) }} · 完成 {{ scrapDoneAt(row) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">证照（只读）</view>
        <view v-if="licenses.length === 0" class="sub-empty">{{ childEmpty('licenses', '暂无证照') }}</view>
        <view v-for="(row, i) in licenses" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ resolveStatusLabel('device_license_type', row.license_type) }} · {{ text(row.license_no) }}</text>
          <text class="sub-meta">有效期 {{ text(row.expiry_date) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">培训授权（只读）</view>
        <view v-if="trainings.length === 0" class="sub-empty">{{ childEmpty('trainings', '暂无授权记录') }}</view>
        <view v-for="(row, i) in trainings" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ text(row.user_name) }} · {{ resolveStatusLabel('auth_scope', row.auth_scope) }}</text>
          <text class="sub-meta">有效期至 {{ text(row.expiry_date) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">设备档案（只读）</view>
        <view v-if="archives.length === 0" class="sub-empty">{{ childEmpty('archives', '暂无档案附件') }}</view>
        <view v-for="(row, i) in archives" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ text(row.title || row.file_name) }}</text>
          <text class="sub-meta">{{ resolveStatusLabel('device_archive_type', row.archive_type) }} · {{ text(row.created_at) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">UDI 变更史（只读）</view>
        <view v-if="udiHist.length === 0" class="sub-empty">{{ childEmpty('udiHist', '暂无 UDI 变更') }}</view>
        <view v-for="(row, i) in udiHist" :key="row.id || i" class="sub-row">
          <text class="sub-main">DI {{ text(row.udi_di) }} · PI {{ text(row.udi_pi) }}</text>
          <text class="sub-meta">{{ fmtRange(row.effective_from, row.effective_to) }} · {{ resolveStatusLabel('udi_change_reason', row.change_reason) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">归属历史（只读）</view>
        <view v-if="ownerships.length === 0" class="sub-empty">{{ childEmpty('ownerships', '暂无归属区间') }}</view>
        <view v-for="(row, i) in ownerships" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ text(row.dept_name || row.warehouse_name) }}</text>
          <text class="sub-meta">{{ fmtRange(row.effective_from, row.effective_to) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">位置历史（只读）</view>
        <view v-if="locations.length === 0" class="sub-empty">{{ childEmpty('locations', '暂无位置区间') }}</view>
        <view v-for="(row, i) in locations" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ locLabel(row) }}</text>
          <text class="sub-meta">{{ fmtRange(row.effective_from, row.effective_to) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">管理科室历史（只读）</view>
        <view v-if="manageDepts.length === 0" class="sub-empty">{{ childEmpty('manageDepts', '暂无管理科室区间') }}</view>
        <view v-for="(row, i) in manageDepts" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ text(row.manage_dept_name) }}</text>
          <text class="sub-meta">{{ fmtRange(row.effective_from, row.effective_to) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">设备状态历史（只读）</view>
        <view v-if="statusPeriods.length === 0" class="sub-empty">{{ childEmpty('statusPeriods', '暂无设备状态区间') }}</view>
        <view v-for="(row, i) in statusPeriods" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ resolveStatusLabel('device_status', row.device_status) }}</text>
          <text class="sub-meta">{{ fmtRange(row.effective_from, row.effective_to) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">责任人历史（只读）</view>
        <view v-if="persons.length === 0" class="sub-empty">{{ childEmpty('persons', '暂无责任人区间') }}</view>
        <view v-for="(row, i) in persons" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ resolveStatusLabel('device_person_role', row.person_role) }} · {{ text(row.user_name) }}</text>
          <text class="sub-meta">{{ fmtRange(row.effective_from, row.effective_to) }}</text>
        </view>
      </view>

      <view class="card">
        <view class="section-title">变更记录（只读）</view>
        <view v-if="changes.length === 0" class="sub-empty">{{ childEmpty('changes', '暂无变更记录') }}</view>
        <view v-for="(row, i) in changes" :key="row.id || i" class="sub-row">
          <text class="sub-main">{{ entityChangeActionLabel(row.action) }} · {{ text(row.operator_name) }}</text>
          <text class="sub-meta">{{ text(row.created_at) }} · {{ channelLabel(row.client) }}</text>
        </view>
      </view>

      <button class="btn-repair" @click="goRepair">去报修</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { entityChangeActionLabel, resolveStatusLabel } from '@/utils/statusLabels'

type Field = { key: string; label: string; dictType?: string }

const auth = useAuthStore()
const deviceId = ref('')
const device = ref<Record<string, unknown> | null>(null)
const childError = ref('')
const childFailed = ref<Record<string, boolean>>({})
const licenses = ref<Record<string, unknown>[]>([])
const trainings = ref<Record<string, unknown>[]>([])
const archives = ref<Record<string, unknown>[]>([])
const udiHist = ref<Record<string, unknown>[]>([])
const ownerships = ref<Record<string, unknown>[]>([])
const locations = ref<Record<string, unknown>[]>([])
const persons = ref<Record<string, unknown>[]>([])
const manageDepts = ref<Record<string, unknown>[]>([])
const statusPeriods = ref<Record<string, unknown>[]>([])
const accessories = ref<Record<string, unknown>[]>([])
const spareReplacements = ref<Record<string, unknown>[]>([])
const changes = ref<Record<string, unknown>[]>([])
const scraps = ref<Record<string, unknown>[]>([])
const loading = ref(false)

const basicFields: Field[] = [
  { key: 'device_code', label: '设备编码' },
  { key: 'device_name', label: '设备名称' },
  { key: 'common_name', label: '常用名' },
  { key: 'device_alt_code', label: '设备代号' },
  { key: 'device_alt_code2', label: '设备代号2' },
  { key: 'brand', label: '品牌' },
  { key: 'model', label: '型号' },
  { key: 'specification', label: '规格' },
  { key: 'serial_number', label: '序列号' },
  { key: 'dept_name', label: '使用科室' },
  { key: 'manage_dept_name', label: '管理科室' },
  { key: 'category_name', label: '设备分类' },
  { key: 'asset_category_name', label: '资产分类' },
  { key: 'device_status', label: '设备状态', dictType: 'device_status' },
  { key: 'risk_level', label: '风险等级', dictType: 'risk_level' },
  { key: 'warehouse_name', label: '仓库' },
  { key: 'campus_name', label: '院区' },
  { key: '_location', label: '位置' },
  { key: 'enable_date', label: '启用日期' },
  { key: 'production_date', label: '生产日期' },
  { key: 'acceptance_date', label: '验收日期' },
  { key: 'expected_scrap_date', label: '预计报废' },
  { key: 'service_expiry_date', label: '使用到期日期' },
  { key: 'service_expiry_basis', label: '使用到期推算方式', dictType: 'service_expiry_basis' },
  { key: '_expiry_reached', label: '使用日期是否已到' },
  { key: '_expiry_remaining', label: '使用到期剩余天数' },
  { key: 'planned_boot_hours', label: '计划开机(h)' },
  { key: 'planned_use_hours', label: '计划使用(h)' }
]

const certFields: Field[] = [
  { key: 'registration_no', label: '注册证号' },
  { key: 'registration_cert_name', label: '注册证名称' },
  { key: 'registration_expiry', label: '注册证有效期' },
  { key: 'rfid_epc', label: 'RFID EPC' },
  { key: 'electronic_tag_barcode', label: '电子标签条码' },
  { key: 'voucher_no', label: '凭证号' },
  { key: 'ris_id', label: 'RIS对照号' },
  { key: 'lis_id', label: 'LIS对照号' }
]

const vendorFields: Field[] = [
  { key: '_manufacturer', label: '生产厂家' },
  { key: 'manufacturer_contact', label: '厂家联系人' },
  { key: 'manufacturer_phone', label: '厂家电话' },
  { key: '_supplier', label: '供应商' },
  { key: 'supplier_contact', label: '供应商联系人' },
  { key: 'supplier_phone', label: '供应商电话' },
  { key: 'original_value', label: '原值' }
]

const idFields: Field[] = [
  { key: 'udi_di', label: 'UDI-DI' },
  { key: 'udi_pi', label: 'UDI-PI' },
  { key: 'lot_no', label: '生产批号' },
  { key: 'asset_manager_name', label: '资产管理员' },
  { key: 'clinical_owner_name', label: '临床责任人' },
  { key: 'receiver_name', label: '领用人' },
  { key: 'eq_class', label: '器械类别', dictType: 'eq_class' },
  { key: 'criticality', label: '关键等级', dictType: 'device_criticality' },
  { key: 'acquisition_mode', label: '购置方式', dictType: 'acquisition_mode' },
  { key: 'depreciation_method', label: '折旧方法', dictType: 'depreciation_method' },
  { key: 'create_channel', label: '制单途径', dictType: 'execution_channel' },
  { key: 'update_channel', label: '修改途径', dictType: 'execution_channel' },
  { key: 'ip_address', label: 'IP' },
  { key: 'mac_address', label: 'MAC' }
]

const flagFields: Field[] = [
  { key: 'is_life_support', label: '生命支持' },
  { key: 'is_emergency', label: '应急设备' },
  { key: 'is_metrology', label: '计量设备' },
  { key: 'is_shared_device', label: '公用设备' },
  { key: 'is_special_equipment', label: '特种设备' },
  { key: 'is_radiation_device', label: '放射设备' },
  { key: 'is_sterilization_device', label: '灭菌设备' },
  { key: 'is_research_device', label: '科研设备' }
]

function text(v: unknown) {
  if (v === null || v === undefined || v === '') return '—'
  return String(v)
}

function deviceLocation(d: Record<string, unknown>) {
  const parts = [d.building_name, d.location_floor, d.room_number, d.location_detail, d.install_location]
    .map((x) => (x == null || x === '' ? '' : String(x)))
    .filter(Boolean)
  return parts.length ? parts.join(' / ') : '—'
}

function display(f: Field) {
  if (!device.value) return '—'
  if (f.key === '_location') return deviceLocation(device.value)
  if (f.key === '_expiry_reached') return expiryReached(device.value)
  if (f.key === '_expiry_remaining') return expiryRemaining(device.value)
  if (f.key === '_manufacturer') {
    const code = text(device.value.manufacturer_code)
    const name = text(device.value.manufacturer_name)
    if (code === '—' && name === '—') return '—'
    return [code !== '—' ? code : '', name !== '—' ? name : ''].filter(Boolean).join(' ')
  }
  if (f.key === '_supplier') {
    const code = text(device.value.supplier_code)
    const name = text(device.value.supplier_name)
    if (code === '—' && name === '—') return '—'
    return [code !== '—' ? code : '', name !== '—' ? name : ''].filter(Boolean).join(' ')
  }
  const v = device.value[f.key]
  if (v === null || v === undefined || v === '') return '—'
  if (typeof v === 'boolean' || v === true || v === false || v === 'true' || v === 'false') {
    return v === true || v === 'true' ? '是' : '否'
  }
  if (f.dictType) return resolveStatusLabel(f.dictType, v)
  return String(v)
}

function fmtRange(from: unknown, to: unknown) {
  const a = text(from)
  const b = to == null || to === '' ? '至今' : text(to)
  return `${a} ~ ${b}`
}

function locLabel(row: Record<string, unknown>) {
  const parts = [row.building_name, row.location_floor, row.room_number, row.location_detail]
    .map((x) => (x == null || x === '' ? '' : String(x)))
    .filter(Boolean)
  return parts.length ? parts.join(' / ') : '—'
}

function scrapDoneAt(row: Record<string, unknown>) {
  return text(row.disposal_date || row.scrap_date || row.approved_at)
}

function channelLabel(v: unknown) {
  const s = v == null ? '' : String(v)
  if (s === 'web') return 'Web'
  if (s === 'app') return 'App'
  if (s === 'mp') return '小程序'
  return s || '—'
}

function childEmpty(key: string, emptyText: string) {
  return childFailed.value[key] ? '加载失败' : emptyText
}

function parseDate(v: unknown): Date | null {
  const s = v == null ? '' : String(v).trim()
  const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(s)
  if (!m) return null
  return new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]))
}

function expiryReached(d: Record<string, unknown>) {
  const raw = d.service_expiry_reached
  if (raw === true || raw === 'true' || raw === 1 || raw === '1') return '是'
  if (raw === false || raw === 'false' || raw === 0 || raw === '0') return '否'
  const date = parseDate(d.service_expiry_date)
  if (!date) return '—'
  const today = new Date()
  const d0 = new Date(today.getFullYear(), today.getMonth(), today.getDate())
  return date.getTime() > d0.getTime() ? '否' : '是'
}

function expiryRemaining(d: Record<string, unknown>) {
  const raw = d.service_expiry_remaining_days
  if (raw !== null && raw !== undefined && String(raw).trim() !== '') return String(raw)
  const date = parseDate(d.service_expiry_date)
  if (!date) return '—'
  const today = new Date()
  const d0 = new Date(today.getFullYear(), today.getMonth(), today.getDate())
  const days = Math.round((date.getTime() - d0.getTime()) / 86400000)
  return String(days < 0 ? 0 : days)
}

async function loadChildren(id: string) {
  childFailed.value = {}
  const results = await Promise.allSettled([
    http.get<Record<string, unknown>[]>(`/asset/device-license/by-device/${id}`),
    http.get<Record<string, unknown>[]>(`/asset/device-training-auth/by-device/${id}`),
    http.get<Record<string, unknown>[]>(`/asset/device-archive/by-device/${id}`),
    http.get<Record<string, unknown>[]>(`/asset/device-udi-history/by-device/${id}`),
    http.get<Record<string, unknown>[]>(`/asset/ownership-period/by-device/${id}`),
    http.get<Record<string, unknown>[]>(`/asset/ownership-period/location/by-device/${id}`),
    http.get<Record<string, unknown>[]>(`/asset/person-period/by-device/${id}`),
    http.get<Record<string, unknown>[]>(`/asset/ownership-period/manage-dept/by-device/${id}`),
    http.get<Record<string, unknown>[]>(`/asset/ownership-period/status/by-device/${id}`),
    http.get<Record<string, unknown>[]>(`/asset/device-accessory/by-device/${id}`),
    http.get<Record<string, unknown>[]>(`/asset/device/${id}/spare-replacements`),
    http.get<{ records?: Record<string, unknown>[] }>('/system/entity-change-log', {
      entityType: 'medical_device',
      entityId: id,
      page: 1,
      size: 20
    }),
    http.get<Record<string, unknown>[]>(`/asset/scrap/by-device/${id}`)
  ])
  const failed = results.filter((r) => r.status === 'rejected')
  const keys = [
    'licenses',
    'trainings',
    'archives',
    'udiHist',
    'ownerships',
    'locations',
    'persons',
    'manageDepts',
    'statusPeriods',
    'accessories',
    'spareReplacements',
    'changes',
    'scraps'
  ]
  const failedMap: Record<string, boolean> = {}
  keys.forEach((key, i) => {
    if (results[i].status === 'rejected') failedMap[key] = true
  })
  childFailed.value = failedMap
  const val = <T,>(i: number, fallback: T): T =>
    results[i].status === 'fulfilled' ? ((results[i] as PromiseFulfilledResult<T>).value ?? fallback) : fallback
  const lic = val(0, [] as Record<string, unknown>[])
  const tr = val(1, [] as Record<string, unknown>[])
  const arch = val(2, [] as Record<string, unknown>[])
  const udi = val(3, [] as Record<string, unknown>[])
  const own = val(4, [] as Record<string, unknown>[])
  const loc = val(5, [] as Record<string, unknown>[])
  const person = val(6, [] as Record<string, unknown>[])
  const manageDept = val(7, [] as Record<string, unknown>[])
  const statusHist = val(8, [] as Record<string, unknown>[])
  const acc = val(9, [] as Record<string, unknown>[])
  const spare = val(10, [] as Record<string, unknown>[])
  const ch = val(11, { records: [] as Record<string, unknown>[] })
  const scrap = val(12, [] as Record<string, unknown>[])
  licenses.value = Array.isArray(lic) ? lic : []
  trainings.value = Array.isArray(tr) ? tr : []
  archives.value = Array.isArray(arch)
    ? arch.filter((r) => String(r.row_kind || 'archive') !== 'ref')
    : []
  udiHist.value = Array.isArray(udi) ? udi : []
  ownerships.value = Array.isArray(own) ? own : []
  locations.value = Array.isArray(loc) ? loc : []
  persons.value = Array.isArray(person) ? person : []
  manageDepts.value = Array.isArray(manageDept) ? manageDept : []
  statusPeriods.value = Array.isArray(statusHist) ? statusHist : []
  accessories.value = Array.isArray(acc) ? acc : []
  spareReplacements.value = Array.isArray(spare) ? spare : []
  changes.value = Array.isArray(ch?.records) ? ch.records : []
  scraps.value = Array.isArray(scrap) ? scrap : []
  if (failed.length) {
    const first = failed[0] as PromiseRejectedResult
    childError.value = first.reason instanceof Error ? first.reason.message : '部分明细加载失败'
    uni.showToast({ title: childError.value, icon: 'none' })
  } else {
    childError.value = ''
  }
}

async function load() {
  if (!deviceId.value) return
  loading.value = true
  try {
    const data = await http.get<Record<string, unknown>>(`/asset/device/${deviceId.value}/detail`)
    device.value = data
    await loadChildren(deviceId.value)
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

function goRepair() {
  const code = device.value?.device_code
  if (!code) {
    uni.showToast({ title: '无设备编码', icon: 'none' })
    return
  }
  uni.navigateTo({ url: `/pages/repair/scan?code=${encodeURIComponent(String(code))}` })
}

onLoad((query) => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  deviceId.value = String(query?.id || '')
  load()
})
</script>

<style lang="scss" scoped>
@import '../../uni.scss';

.detail-page {
  padding: 24rpx;
  min-height: 100vh;
  background: $meis-page-bg;
  box-sizing: border-box;
}
.child-error {
  color: #f56c6c;
  font-size: 24rpx;
  margin-bottom: 16rpx;
}
.card {
  background: #fff;
  border-radius: $meis-radius-lg;
  padding: 8rpx 24rpx 24rpx;
  border: 1px solid $meis-border;
  margin-bottom: 20rpx;
}
.section-title {
  padding: 20rpx 0 8rpx;
  font-weight: 600;
  color: $meis-text;
}
.row {
  display: flex;
  justify-content: space-between;
  padding: 20rpx 0;
  border-bottom: 1px solid $meis-border;
  gap: 24rpx;
}
.label {
  color: $meis-text-secondary;
  flex-shrink: 0;
  max-width: 42%;
  font-size: 26rpx;
}
.value {
  text-align: right;
  color: $meis-text;
  word-break: break-all;
  flex: 1;
  min-width: 0;
  font-size: 26rpx;
}
.sub-empty {
  color: $meis-text-secondary;
  padding: 16rpx 0 8rpx;
  font-size: 26rpx;
}
.sub-row {
  padding: 16rpx 0;
  border-bottom: 1px solid $meis-border;
}
.sub-main {
  display: block;
  color: $meis-text;
  font-size: 28rpx;
}
.sub-meta {
  display: block;
  margin-top: 6rpx;
  color: $meis-text-secondary;
  font-size: 24rpx;
}
.btn-repair {
  margin-top: 8rpx;
  margin-bottom: 40rpx;
  background: $meis-primary;
  color: #fff;
  border-radius: $meis-radius;
  border: none;
}
.empty {
  text-align: center;
  padding: 80rpx;
  color: $meis-text-secondary;
}
</style>
