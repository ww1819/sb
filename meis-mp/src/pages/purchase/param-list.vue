<template>
  <view class="page">
    <view class="tabs">
      <button size="mini" @click="load">刷新</button>
      <button size="mini" type="primary" @click="createFromPlan">从申请新建</button>
    </view>
    <view v-if="picking" class="card">
      <text class="no">选择已确认采购申请</text>
      <view v-for="p in plans" :key="String(p.id)" class="plan" @click="pickPlan(p)">
        <text>{{ p.plan_code || '—' }} · {{ p.device_name || '—' }}</text>
        <text class="meta">{{ p.dept_name || '—' }}</text>
      </view>
      <button size="mini" @click="picking = false">取消</button>
    </view>
    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="!rows.length" class="empty">暂无参数单</view>
    <view v-for="r in rows" :key="String(r.id)" class="card">
      <view @click="open(r, true)">
        <text class="no">{{ r.param_no || '草稿' }} · {{ resolveStatusLabel('purchase_param_status', r.status) }}</text>
        <text class="meta">{{ r.plan_code || '—' }} · {{ r.device_name || '—' }}</text>
        <text class="meta">{{ r.dept_name || '—' }} · {{ r.specification || '' }}</text>
      </view>
      <view class="row-ops">
        <button size="mini" @click="open(r, true)">查看</button>
        <button v-if="r.status === 'draft'" size="mini" @click="open(r, false)">编辑</button>
        <button v-if="r.status === 'draft'" size="mini" type="primary" @click="submit(r)">提交</button>
        <button v-if="r.status === 'submitted'" size="mini" @click="revert(r)">撤回</button>
        <button v-if="r.status === 'draft'" size="mini" type="warn" @click="remove(r)">删除</button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { resolveStatusLabel } from '@/utils/statusLabels'

const auth = useAuthStore()
const rows = ref<Record<string, unknown>[]>([])
const plans = ref<Record<string, unknown>[]>([])
const loading = ref(false)
const picking = ref(false)

async function load() {
  loading.value = true
  try {
    const page = await http.get<{ records?: Record<string, unknown>[] }>('/purchase/device-param/page', {
      page: 1,
      size: 50
    })
    rows.value = page.records ?? []
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

function open(r: Record<string, unknown>, readonly: boolean) {
  uni.navigateTo({
    url: `/pages/purchase/param-form?id=${encodeURIComponent(String(r.id))}&readonly=${readonly ? 1 : 0}`
  })
}

async function createFromPlan() {
  try {
    const page = await http.get<{ records?: Record<string, unknown>[] }>('/purchase/plan/page', {
      page: 1,
      size: 30,
      apply_confirm_status: 'confirmed'
    })
    const confirmed = (page.records ?? []).filter((r) => String(r.apply_confirm_status || '') === 'confirmed')
    if (!confirmed.length) {
      uni.showToast({ title: '暂无已确认采购申请', icon: 'none' })
      return
    }
    plans.value = confirmed
    picking.value = true
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载申请失败', icon: 'none' })
  }
}

async function pickPlan(plan: Record<string, unknown>) {
  try {
    const created = await http.post<Record<string, unknown>>(
      `/purchase/device-param/from-plan/${plan.id}`,
      { client: 'mp' }
    )
    picking.value = false
    if (created?.id) {
      uni.navigateTo({ url: `/pages/purchase/param-form?id=${created.id}&readonly=0` })
    } else {
      load()
    }
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '创建失败', icon: 'none' })
  }
}

async function submit(r: Record<string, unknown>) {
  try {
    await http.post(`/purchase/device-param/${r.id}/submit`, { client: 'mp' })
    load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '提交失败', icon: 'none' })
  }
}

async function revert(r: Record<string, unknown>) {
  try {
    await http.post(`/purchase/device-param/${r.id}/revert-draft`, { client: 'mp' })
    load()
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '撤回失败', icon: 'none' })
  }
}

function remove(r: Record<string, unknown>) {
  uni.showModal({
    title: '删除参数单',
    content: '确认删除该草稿参数单？',
    success: async (res) => {
      if (!res.confirm) return
      try {
        await http.delete(`/purchase/device-param/${r.id}`, { client: 'mp' })
        load()
      } catch (e: unknown) {
        uni.showToast({ title: e instanceof Error ? e.message : '删除失败', icon: 'none' })
      }
    }
  })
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
.tabs { display: flex; gap: 16rpx; margin-bottom: 16rpx; }
.card { background: #fff; border: 1px solid $meis-border; border-radius: $meis-radius-lg; padding: 24rpx; margin-bottom: 16rpx; }
.no { display: block; font-weight: 600; }
.meta { display: block; margin-top: 8rpx; color: $meis-text-secondary; font-size: 24rpx; }
.row-ops { display: flex; flex-wrap: wrap; gap: 12rpx; margin-top: 16rpx; }
.empty { text-align: center; padding: 80rpx; color: $meis-text-secondary; }
.plan { padding: 16rpx 0; border-bottom: 1px solid $meis-border; }
</style>
