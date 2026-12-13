<template>
  <div class="scrap-device-detail">
    <div class="scrap-device-detail__head">
      <span class="scrap-device-detail__title">设备明细</span>
      <el-button v-if="!readonly" type="primary" link @click="pickerVisible = true">添加明细</el-button>
    </div>
    <el-table :data="rows" border size="small" empty-text="暂无数据">
      <el-table-column type="index" label="序号" width="56" align="center" />
      <el-table-column prop="device_code" label="设备编码" min-width="120" show-overflow-tooltip />
      <el-table-column prop="device_name" label="设备名称" min-width="160" show-overflow-tooltip>
        <template #header>
          <span class="col-required">设备名称</span>
        </template>
      </el-table-column>
      <el-table-column prop="dept_name" label="使用科室" min-width="120" show-overflow-tooltip />
      <el-table-column prop="original_value" label="账面原值" width="110" align="center" />
      <el-table-column prop="net_value" label="账面净值" width="110" align="center" />
      <el-table-column prop="brand" label="品牌" min-width="100" show-overflow-tooltip />
      <el-table-column prop="specification" label="规格型号" min-width="120" show-overflow-tooltip />
      <el-table-column v-if="!readonly" label="操作" width="80" align="center" fixed="right">
        <template #default>
          <el-button link type="danger" @click="clearDevice">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <AssetDevicePicker v-model="pickerVisible" @confirm="onPick" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AssetDevicePicker from '@/components/form/AssetDevicePicker.vue'
import { deviceLedgerSnapshot } from '@/utils/deviceLedgerSnapshot'

const props = defineProps<{
  form: Record<string, unknown>
  readonly?: boolean
}>()

const pickerVisible = ref(false)

const rows = computed(() => {
  const f = props.form
  if (!f?.device_id && !f?.device_code && !f?.device_name) return []
  return [
    {
      device_id: f.device_id,
      device_code: f.device_code,
      device_name: f.device_name,
      dept_id: f.dept_id,
      dept_name: f.dept_name,
      original_value: f.original_value,
      net_value: f.net_value,
      brand: f.brand,
      specification: f.specification
    }
  ]
})

function onPick(device: Record<string, unknown>) {
  const snap = deviceLedgerSnapshot(device)
  Object.assign(props.form, snap, {
    original_value: device.original_value ?? device.original_cost ?? props.form.original_value ?? null,
    net_value: device.net_value ?? device.current_net_value ?? props.form.net_value ?? null,
    brand: snap.brand,
    specification: snap.specification
  })
  pickerVisible.value = false
  ElMessage.success('已选用设备')
}

function clearDevice() {
  Object.assign(props.form, {
    device_id: null,
    device_code: null,
    device_name: null,
    dept_id: null,
    dept_name: null,
    original_value: null,
    net_value: null,
    brand: null,
    specification: null
  })
}

function openPicker() {
  if (props.readonly) return
  pickerVisible.value = true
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
