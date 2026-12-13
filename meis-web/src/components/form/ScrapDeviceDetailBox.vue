<template>
  <div class="scrap-device-detail">
    <div class="scrap-device-detail__head">
      <span class="scrap-device-detail__title">设备明细</span>
      <el-button v-if="!readonly" type="primary" link @click="openPicker">添加明细</el-button>
    </div>
    <el-table :data="items" border size="small" empty-text="暂无数据">
      <el-table-column type="index" label="序号" width="56" align="center" />
      <el-table-column prop="device_code" label="设备编码" min-width="120" show-overflow-tooltip />
      <el-table-column prop="device_name" label="设备名称" min-width="160" show-overflow-tooltip>
        <template #header>
          <span class="col-required">设备名称</span>
        </template>
      </el-table-column>
      <el-table-column prop="original_value" label="账面原值" width="110" align="center" />
      <el-table-column prop="net_value" label="账面净值" width="110" align="center" />
      <el-table-column prop="brand" label="品牌" min-width="100" show-overflow-tooltip />
      <el-table-column prop="specification" label="规格型号" min-width="120" show-overflow-tooltip />
      <el-table-column prop="serial_number" label="序列号" min-width="120" show-overflow-tooltip />
      <el-table-column v-if="!readonly" label="操作" width="80" align="center" fixed="right">
        <template #default="{ $index }">
          <el-button link type="danger" @click="removeAt($index)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <AssetDevicePicker v-model="pickerVisible" multiple @confirm-many="onPickMany" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import AssetDevicePicker from '@/components/form/AssetDevicePicker.vue'
import { deviceLedgerSnapshot } from '@/utils/deviceLedgerSnapshot'

const props = defineProps<{
  form: Record<string, unknown>
  readonly?: boolean
}>()

const pickerVisible = ref(false)

const items = computed({
  get: () => {
    const list = props.form.items
    return Array.isArray(list) ? (list as Record<string, unknown>[]) : []
  },
  set: (v) => {
    props.form.items = v
  }
})

/** 打开时若仅有头表单设备、无 items，则迁移为明细一行（兼容旧单） */
watch(
  () => props.form,
  (f) => {
    if (!f) return
    if (!Array.isArray(f.items)) f.items = []
    const list = f.items as Record<string, unknown>[]
    if (list.length === 0 && f.device_id) {
      list.push({
        device_id: f.device_id,
        device_code: f.device_code,
        device_name: f.device_name,
        original_value: f.original_value,
        net_value: f.net_value,
        brand: f.brand,
        specification: f.specification,
        serial_number: f.serial_number
      })
    }
  },
  { immediate: true }
)

function openPicker() {
  if (props.readonly) return
  pickerVisible.value = true
}

function onPickMany(devices: Record<string, unknown>[]) {
  const list = items.value.slice()
  const exist = new Set(list.map((r) => String(r.device_id ?? '')))
  let added = 0
  for (const device of devices) {
    const snap = deviceLedgerSnapshot(device)
    const id = String(snap.device_id ?? '')
    if (!id || exist.has(id)) continue
    list.push({
      ...snap,
      original_value: device.original_value ?? device.original_cost ?? null,
      net_value: device.net_value ?? device.current_net_value ?? null
    })
    exist.add(id)
    added += 1
  }
  items.value = list
  syncHeaderSummary()
  pickerVisible.value = false
  if (added) ElMessage.success(`已添加 ${added} 台设备`)
  else ElMessage.warning('未添加新设备（可能已在明细中）')
}

function removeAt(index: number) {
  const list = items.value.slice()
  list.splice(index, 1)
  items.value = list
  syncHeaderSummary()
}

/** 头表保留首台快照与原值/净值合计，便于列表展示 */
function syncHeaderSummary() {
  const list = items.value
  const first = list[0]
  if (!first) {
    Object.assign(props.form, {
      device_id: null,
      device_code: null,
      device_name: null,
      original_value: null,
      net_value: null
    })
    return
  }
  let sumO = 0
  let sumN = 0
  for (const r of list) {
    const o = Number(r.original_value)
    const n = Number(r.net_value)
    if (!Number.isNaN(o)) sumO += o
    if (!Number.isNaN(n)) sumN += n
  }
  Object.assign(props.form, {
    device_id: first.device_id,
    device_code: first.device_code,
    device_name: first.device_name,
    original_value: sumO,
    net_value: sumN
  })
}

defineExpose({ openPicker })
</script>

<style scoped>
.scrap-device-detail {
  margin-top: 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  padding: 10px 12px 12px;
}
.scrap-device-detail__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}
.scrap-device-detail__title {
  font-weight: 600;
  font-size: 13px;
}
.col-required::before {
  content: '*';
  color: var(--el-color-danger);
  margin-right: 2px;
}
</style>
