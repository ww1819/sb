<template>
  <view class="page">
    <button type="primary" size="mini" @click="openCreate">新建申请</button>
    <view v-if="creating" class="card">
      <text class="no">新建科室盘点申请</text>
      <input class="input" v-model="checkName" placeholder="盘点名称" />
      <picker :range="deptLabels" :value="deptIndex" @change="onDeptChange">
        <view class="meta">科室：{{ deptLabels[deptIndex] || '请选择科室' }}</view>
      </picker>
      <view class="row-ops">
        <button size="mini" @click="creating = false">取消</button>
        <button size="mini" type="primary" @click="create">保存</button>
      </view>
    </view>
    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="!rows.length" class="empty">暂无科室盘点申请</view>
    <view v-for="r in rows" :key="String(r.id)" class="card" @click="openView(r)">
      <text class="no">{{ r.check_no || '—' }} · {{ r.check_name || '' }}</text>
      <text class="meta">
        {{ deptLabel(r) }} · {{ resolveStatusLabel('check_status', r.status) }} ·
        {{ resolveStatusLabel('audit_status', r.audit_status) }}
      </text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { resolveStatusLabel } from '@/utils/statusLabels'

const auth = useAuthStore()
const rows = ref<Record<string, unknown>[]>([])
const loading = ref(false)
const creating = ref(false)
const checkName = ref('')
const depts = ref<Record<string, unknown>[]>([])
const deptIndex = ref(0)
const deptLabels = computed(() =>
  depts.value.map((d) => `${d.dept_code || ''} ${d.dept_name || ''}`.trim() || '未命名科室')
)

function deptLabel(row: Record<string, unknown>) {
  const label = `${row.dept_code || ''} ${row.dept_name || ''}`.trim()
  return label || '—'
}

async function load() {
  loading.value = true
  try {
    const page = await http.get<{ records?: Record<string, unknown>[] }>('/asset/inventory/page', {
      page: 1,
      size: 50,
      check_type: 'dept'
    })
    rows.value = page.records ?? []
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

function onDeptChange(e: { detail: { value: string } }) {
  deptIndex.value = Number(e.detail.value || 0)
}

async function openCreate() {
  try {
    const list = await http.get<Record<string, unknown>[]>('/system/departments')
    depts.value = Array.isArray(list) ? list : []
    if (!depts.value.length) {
      uni.showToast({ title: '暂无科室', icon: 'none' })
      return
    }
    checkName.value = ''
    deptIndex.value = 0
    creating.value = true
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载科室失败', icon: 'none' })
  }
}

async function create() {
  const dept = depts.value[deptIndex.value]
  const name = checkName.value.trim()
  if (!name || !dept?.id) {
    uni.showToast({ title: '请填写盘点名称并选择科室', icon: 'none' })
    return
  }
  try {
    const cand = await http.get<{ records?: Record<string, unknown>[] }>(
      '/asset/inventory/devices/candidates',
      { page: 1, size: 200, deptId: String(dept.id) }
    )
    const items = (cand.records ?? []).map((d) => ({
      device_id: d.id,
      device_code: d.device_code,
      device_name: d.device_name,
      expected_location: d.location_detail || ''
    }))
    await http.post('/asset/inventory', {
      check_name: name,
      check_year: new Date().getFullYear(),
      check_type: 'dept',
      dept_id: dept.id,
      status: 'planning',
      audit_status: 'pending',
      client: 'mp',
      items
    })
    creating.value = false
    load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '保存失败', icon: 'none' })
  }
}

async function openView(r: Record<string, unknown>) {
  try {
    const detail = await http.get<Record<string, unknown>>(`/asset/inventory/${r.id}`)
    const items = Array.isArray(detail.items) ? detail.items : []
    const lines = items
      .slice(0, 8)
      .map((e) => {
        const it = e as Record<string, unknown>
        return `${it.device_code || ''} ${it.device_name || ''}`
      })
      .join('\n')
    uni.showModal({
      title: '查看科室盘点',
      content: `单号 ${detail.check_no || '—'}\n科室 ${deptLabel(detail)}\n状态 ${resolveStatusLabel('check_status', detail.status)}\n审核 ${resolveStatusLabel('audit_status', detail.audit_status)}\n明细 ${items.length} 台\n${lines}`,
      confirmText: '去盘点',
      success: (res) => {
        if (res.confirm) uni.navigateTo({ url: `/pages/inventory/detail?id=${r.id}` })
      }
    })
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  }
}

onShow(() => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  load()
})
</script>

<style lang="scss" scoped>
@import '../../uni.scss';
.page { padding: 24rpx; min-height: 100vh; background: $meis-page-bg; }
.card { background: #fff; border: 1px solid $meis-border; border-radius: $meis-radius-lg; padding: 24rpx; margin: 16rpx 0; }
.no { display: block; font-weight: 600; }
.meta { display: block; margin-top: 8rpx; color: $meis-text-secondary; font-size: 24rpx; }
.empty { text-align: center; padding: 80rpx; color: $meis-text-secondary; }
.input { margin-top: 12rpx; background: #fff; }
.row-ops { display: flex; gap: 12rpx; margin-top: 16rpx; }
</style>
