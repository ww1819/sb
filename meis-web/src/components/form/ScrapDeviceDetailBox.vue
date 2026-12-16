<template>
  <MasterDetailForm
    :items="items"
    detail-title=""
    :show-add-button="false"
    :show-row-selection="!readonly"
    :show-operations="!readonly"
    :allow-delete="!readonly"
    :table-height="320"
  >
    <template #detail-columns>
      <el-table-column prop="device_code" label="设备编码" min-width="120" show-overflow-tooltip />
      <el-table-column prop="device_name" label="设备名称" min-width="140" show-overflow-tooltip>
        <template #header>
          <span class="col-required">设备名称</span>
        </template>
      </el-table-column>
      <el-table-column prop="unit_price" label="单价" width="100" align="center" />
      <el-table-column prop="brand" label="品牌" min-width="90" show-overflow-tooltip />
      <el-table-column prop="specification" label="规格型号" min-width="110" show-overflow-tooltip />
      <el-table-column prop="serial_number" label="序列号" min-width="110" show-overflow-tooltip />
      <el-table-column prop="unit" label="单位" width="72" align="center" />
      <el-table-column prop="quantity" label="数量" width="72" align="center" />
      <el-table-column prop="manufacturer_name" label="生产厂家" min-width="120" show-overflow-tooltip />
      <el-table-column prop="supplier_name" label="供应商" min-width="120" show-overflow-tooltip />
      <el-table-column
        prop="enable_date"
        label="启用日期"
        width="120"
        align="center"
        class-name="col-date-fixed"
        label-class-name="col-date-fixed"
      />
    </template>
  </MasterDetailForm>
  <AssetDevicePicker v-model="pickerVisible" multiple @confirm-many="onPickMany" />
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import AssetDevicePicker from '@/components/form/AssetDevicePicker.vue'
import MasterDetailForm from '@/components/MasterDetailForm.vue'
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
        unit_price: f.unit_price ?? f.original_value,
        quantity: 1,
        brand: f.brand,
        specification: f.specification,
        serial_number: f.serial_number,
        unit: f.unit,
        manufacturer_name: f.manufacturer_name,
        supplier_name: f.supplier_name,
        enable_date: f.enable_date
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
      unit: device.unit_name ?? device.unit ?? null,
      quantity: 1,
      unit_price: device.contract_price ?? device.unit_price ?? device.original_value ?? null,
      manufacturer_name: snap.manufacturer_name,
      supplier_name: snap.supplier_name,
      enable_date: snap.enable_date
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

watch(
  () => items.value.length,
  () => syncHeaderSummary()
)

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
  let sum = 0
  for (const r of list) {
    const price = Number(r.unit_price)
    const qty = Number(r.quantity ?? 1)
    if (!Number.isNaN(price)) sum += price * (Number.isNaN(qty) ? 1 : qty)
  }
  Object.assign(props.form, {
    device_id: first.device_id,
    device_code: first.device_code,
    device_name: first.device_name,
    original_value: sum
  })
}

defineExpose({ openPicker })
</script>

<style scoped>
.col-required::before {
  content: '*';
  color: var(--el-color-danger);
  margin-right: 2px;
}
</style>
