<template>
  <view class="page">
    <view v-if="loading" class="empty">加载中…</view>
    <view v-else>
      <view class="hint">状态：{{ resolveStatusLabel('purchase_param_status', status) }}</view>
      <view class="field"><text class="label">采购申请</text><text>{{ planCode || '—' }}</text></view>
      <view class="field"><text class="label">科室</text><text>{{ deptName || '—' }}</text></view>
      <view class="field">
        <text class="label">设备名称</text>
        <input class="input" v-model="deviceName" :disabled="readonly" />
      </view>
      <view class="field">
        <text class="label">规格型号</text>
        <input class="input" v-model="specification" :disabled="readonly" />
      </view>
      <view class="field">
        <text class="label">备注</text>
        <textarea class="input" v-model="remark" :disabled="readonly" />
      </view>
      <view class="section">参数明细</view>
      <view v-for="(it, i) in items" :key="i" class="card">
        <input class="input" v-model="it.param_name" :disabled="readonly" placeholder="参数名称" />
        <textarea class="input" v-model="it.requirement" :disabled="readonly" placeholder="要求 / 指标" />
        <label class="core">
          <switch :checked="it.is_core" :disabled="readonly" @change="(e: any) => (it.is_core = !!e.detail.value)" />
          核心参数
        </label>
        <button v-if="!readonly" size="mini" type="warn" @click="items.splice(i, 1)">删除本行</button>
      </view>
      <button v-if="!readonly" size="mini" @click="items.push({ param_name: '', requirement: '', is_core: false })">添加参数行</button>
      <button v-if="!readonly" type="primary" :disabled="saving" @click="save">保存</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { http } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { resolveStatusLabel } from '@/utils/statusLabels'

type Item = { param_name: string; requirement: string; is_core: boolean }

const auth = useAuthStore()
const paramId = ref('')
const readonly = ref(false)
const loading = ref(false)
const saving = ref(false)
const status = ref('draft')
const planId = ref('')
const planCode = ref('')
const deptId = ref('')
const deptName = ref('')
const deviceName = ref('')
const specification = ref('')
const remark = ref('')
const items = ref<Item[]>([])

async function load() {
  if (!paramId.value) return
  loading.value = true
  try {
    const row = await http.get<Record<string, unknown>>(`/purchase/device-param/${paramId.value}`)
    status.value = String(row.status || 'draft')
    readonly.value = readonly.value || status.value === 'submitted'
    planId.value = String(row.plan_id || '')
    planCode.value = String(row.plan_code || '')
    deptId.value = String(row.dept_id || '')
    deptName.value = String(row.dept_name || '')
    deviceName.value = String(row.device_name || '')
    specification.value = String(row.specification || '')
    remark.value = String(row.remark || '')
    const raw = Array.isArray(row.items) ? row.items : []
    items.value = raw.map((e) => {
      const m = e as Record<string, unknown>
      return {
        param_name: String(m.param_name || ''),
        requirement: String(m.requirement || ''),
        is_core: m.is_core === true || m.is_core === 1 || m.is_core === 'true'
      }
    })
    uni.setNavigationBarTitle({ title: readonly.value ? '查看设备参数' : '编辑设备参数' })
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

async function save() {
  if (readonly.value) return
  if (!planId.value || !deviceName.value.trim()) {
    uni.showToast({ title: '请填写设备名称', icon: 'none' })
    return
  }
  saving.value = true
  try {
    await http.post('/purchase/device-param', {
      id: paramId.value,
      plan_id: planId.value,
      device_name: deviceName.value.trim(),
      specification: specification.value.trim(),
      dept_id: deptId.value || undefined,
      dept_name: deptName.value || undefined,
      remark: remark.value,
      items: items.value,
      client: 'mp'
    })
    uni.showToast({ title: '已保存', icon: 'success' })
    setTimeout(() => uni.navigateBack(), 400)
  } catch (e: unknown) {
    uni.showToast({ title: e instanceof Error ? e.message : '保存失败', icon: 'none' })
  } finally {
    saving.value = false
  }
}

onLoad((q) => {
  auth.restore()
  if (!auth.isLoggedIn) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  paramId.value = String(q?.id || '')
  readonly.value = String(q?.readonly || '') === '1'
  load()
})
</script>

<style lang="scss" scoped>
@import '../../uni.scss';
.page { padding: 24rpx; min-height: 100vh; background: $meis-page-bg; }
.hint, .section { margin: 12rpx 0; color: $meis-text-secondary; }
.field, .card { background: #fff; border: 1px solid $meis-border; border-radius: $meis-radius-md; padding: 20rpx; margin-bottom: 16rpx; }
.label { display: block; color: $meis-text-secondary; font-size: 24rpx; margin-bottom: 8rpx; }
.input { width: 100%; font-size: 28rpx; margin-top: 8rpx; }
.core { display: flex; align-items: center; gap: 12rpx; margin-top: 12rpx; }
.empty { text-align: center; padding: 80rpx; color: $meis-text-secondary; }
</style>
