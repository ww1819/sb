<template>
  <MasterDetailPage
    ref="pageRef"
    :config="config"
    save-url="/purchase/plan"
    business-type="purchase_plan"
  >
    <template #toolbar-extra>
      <el-button v-if="selectedId" @click="printPlan">打印计划</el-button>
    </template>
    <template #detail-toolbar-extra="{ readonly }">
      <el-button
        v-if="!readonly"
        type="primary"
        plain
        @click="openFromDevices"
      >
        从台账添加
      </el-button>
    </template>
    <template #detail-row-actions="{ row, readonly, reload }">
      <PurchaseItemDeviceLink
        :item-id="row.id ? String(row.id) : null"
        :readonly="readonly"
        :pending-links="Array.isArray(row._pending_links) ? row._pending_links : []"
        :initial-links="Array.isArray(row.linked_devices) ? row.linked_devices : []"
        :exclude-ids="docLinkedDeviceIds"
        @before-pick="refreshDocLinkedDeviceIds"
        @changed="reload"
        @stage="(devs) => stageItemDevices(row, devs)"
        @unstage="(id) => unstageItemDevice(row, id)"
      />
    </template>
  </MasterDetailPage>
  <AssetDevicePicker
    v-model="fromDevicesVisible"
    multiple
    :exclude-ids="docLinkedDeviceIds"
    @confirm-many="onFromDevices"
  />
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import MasterDetailPage from '@/components/MasterDetailPage.vue'
import PurchaseItemDeviceLink from '@/components/purchase/PurchaseItemDeviceLink.vue'
import AssetDevicePicker from '@/components/form/AssetDevicePicker.vue'
import { collectLinkedDeviceIds } from '@/utils/collectLinkedDeviceIds'
import { getPageConfig } from '@/config/pageRegistry'
import { printPlanDoc } from '@/utils/printDoc'
import http from '@/api/http'

const config = getPageConfig('/purchase/plan')!
const pageRef = ref<InstanceType<typeof MasterDetailPage>>()
const selectedId = computed(() => pageRef.value?.selectedId)
const docLinkedDeviceIds = ref<string[]>([])
function refreshDocLinkedDeviceIds() {
  const fromApi = pageRef.value?.linkedDeviceIds?.()
  docLinkedDeviceIds.value =
    fromApi ?? collectLinkedDeviceIds(pageRef.value?.items as Record<string, unknown>[] | undefined)
}
const fromDevicesVisible = ref(false)

function openFromDevices() {
  refreshDocLinkedDeviceIds()
  fromDevicesVisible.value = true
}

function stageItemDevices(row: Record<string, unknown>, devices: Record<string, unknown>[]) {
  const idSet = new Set<string>(
    (Array.isArray(row.linked_device_ids) ? row.linked_device_ids : [])
      .map((v) => String(v))
      .filter(Boolean)
  )
  const pending = Array.isArray(row._pending_links)
    ? [...(row._pending_links as Record<string, unknown>[])]
    : []
  for (const d of devices) {
    const id = d.id != null ? String(d.id) : ''
    if (!id || idSet.has(id)) continue
    idSet.add(id)
    pending.push({
      device_id: id,
      device_code: d.device_code ?? '',
      device_name: d.device_name ?? ''
    })
  }
  row.linked_device_ids = [...idSet]
  row.linked_device_count = idSet.size
  row._pending_links = pending
  row.linked_devices = pending.map((p) => ({ ...p, _pending: true }))
}

function unstageItemDevice(row: Record<string, unknown>, deviceId: string) {
  const id = String(deviceId || '')
  if (!id) return
  row.linked_device_ids = (Array.isArray(row.linked_device_ids) ? row.linked_device_ids : [])
    .map((v) => String(v))
    .filter((v) => v && v !== id)
  row._pending_links = (Array.isArray(row._pending_links) ? row._pending_links : []).filter(
    (p) => String((p as Record<string, unknown>).device_id ?? '') !== id
  )
  row.linked_device_count = (row.linked_device_ids as string[]).length
  row.linked_devices = (row._pending_links as Record<string, unknown>[]).map((p) => ({
    ...p,
    _pending: true
  }))
}

async function onFromDevices(devices: Record<string, unknown>[]) {
  if (!devices.length) return
  const savedId = selectedId.value
  if (savedId) {
    try {
      const { data } = await http.post('/purchase/item-device/from-devices', {
        doc_entity_type: 'purchase_plan',
        doc_id: savedId,
        device_ids: devices.map((d) => d.id),
        client: 'web'
      })
      if (data.code !== 0 && data.code !== 200) {
        ElMessage.error(data.message || '添加失败')
        return
      }
      ElMessage.success('已从台账添加明细')
      await pageRef.value?.reloadMaster?.()
    } catch (e: unknown) {
      if ((e as { isBizError?: boolean })?.isBizError) return
      const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
      ElMessage.error(msg || '添加失败')
    }
    return
  }
  const result = pageRef.value?.appendItemsFromDevices?.(devices) ?? { added: 0, skipped: 0 }
  if (result.added === 0 && result.skipped > 0) {
    ElMessage.warning(`所选设备均已在本单明细中（跳过 ${result.skipped} 台）`)
    return
  }
  ElMessage.success(
    result.skipped
      ? `已添加 ${result.added} 条明细（跳过 ${result.skipped} 台），保存后写入台账关联`
      : `已添加 ${result.added} 条明细，保存后写入台账关联`
  )
}

async function printPlan() {
  const id = selectedId.value
  if (!id) return
  const { data } = await http.get(`/purchase/plan/${id}`)
  if (data.code !== 0 || !data.data) return
  const p = data.data
  printPlanDoc(p)
}
</script>
