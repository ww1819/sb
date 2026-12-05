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
    <template #detail-toolbar-extra="{ master, readonly }">
      <el-button v-if="!readonly && master?.id" type="primary" plain @click="fromDevicesVisible = true">
        从台账添加
      </el-button>
    </template>
    <template #detail-row-actions="{ row, readonly, reload }">
      <PurchaseItemDeviceLink
        :item-id="row.id ? String(row.id) : null"
        :readonly="readonly"
        @changed="reload"
      />
    </template>
  </MasterDetailPage>
  <AssetDevicePicker v-model="fromDevicesVisible" multiple @confirm-many="onFromDevices" />
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import MasterDetailPage from '@/components/MasterDetailPage.vue'
import PurchaseItemDeviceLink from '@/components/purchase/PurchaseItemDeviceLink.vue'
import AssetDevicePicker from '@/components/form/AssetDevicePicker.vue'
import { getPageConfig } from '@/config/pageRegistry'
import { printPlanDoc } from '@/utils/printDoc'
import http from '@/api/http'

const config = getPageConfig('/purchase/plan')!
const pageRef = ref<InstanceType<typeof MasterDetailPage>>()
const selectedId = computed(() => pageRef.value?.selectedId)
const fromDevicesVisible = ref(false)

async function onFromDevices(devices: Record<string, unknown>[]) {
  const master = pageRef.value?.master as Record<string, unknown> | undefined
  if (!master?.id || !devices.length) return
  try {
    const { data } = await http.post('/purchase/item-device/from-devices', {
      doc_entity_type: 'purchase_plan',
      doc_id: master.id,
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
    const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ElMessage.error(msg || '添加失败')
  }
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
