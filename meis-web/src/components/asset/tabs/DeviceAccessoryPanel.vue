<template>
  <div class="device-child-panel">
    <el-alert
      v-if="!deviceId"
      type="warning"
      :closable="false"
      show-icon
      title="请先保存设备后再维护附属低值品"
    />
    <template v-else>
      <div class="device-child-panel__toolbar">
        <el-button v-if="!readonly" type="primary" @click="openCreate">新增附属品</el-button>
        <el-button :icon="Refresh" @click="load">刷新</el-button>
      </div>
      <div class="device-child-panel__table-wrap">
        <el-table v-loading="loading" :data="rows" border stripe class="system-table" size="small">
          <el-table-column prop="accessory_name" label="附属品名称" min-width="140" show-overflow-tooltip />
          <el-table-column prop="accessory_code" label="编码" width="110" show-overflow-tooltip />
          <el-table-column prop="specification" label="规格型号" min-width="110" show-overflow-tooltip />
          <el-table-column prop="serial_number" label="序列号" min-width="110" show-overflow-tooltip />
          <el-table-column prop="status" label="状态" width="88">
            <template #default="{ row }">
              <StatusTag :value="row.status" dict-type="accessory_status" />
            </template>
          </el-table-column>
          <el-table-column prop="quantity" label="数量" width="72" align="right" />
          <el-table-column prop="unit_price" label="单价" width="96" align="right" />
          <el-table-column label="操作" :width="readonly ? 88 : 168" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openChangeLog(row)">变更</el-button>
              <template v-if="!readonly">
                <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
                <el-button link type="danger" @click="onDelete(row)">删除</el-button>
              </template>
            </template>
          </el-table-column>
          <template #empty>
            <PageEmpty description="暂无附属低值品" :image-size="72" />
          </template>
        </el-table>
      </div>
    </template>

    <EntityChangeHistoryDrawer
      v-model="changeLogVisible"
      entity-type="device_accessory"
      :entity-id="changeLogId"
    />

    <AppModal v-model="visible" :title="form.id ? '编辑附属品' : '新增附属品'" size="lg">
      <el-form label-width="96px" class="device-child-panel__form form-grid--2">
        <el-form-item label="附属品名称" required class="form-span-2">
          <el-input v-model="form.accessory_name" />
        </el-form-item>
        <el-form-item label="附属品编码">
          <el-input v-model="form.accessory_code" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status">
            <el-option label="在用" value="in_use" />
            <el-option label="缺失" value="missing" />
            <el-option label="损坏" value="damaged" />
            <el-option label="报废" value="scrapped" />
          </el-select>
        </el-form-item>
        <el-form-item label="规格型号">
          <el-input v-model="form.specification" />
        </el-form-item>
        <el-form-item label="序列号">
          <el-input v-model="form.serial_number" />
        </el-form-item>
        <el-form-item label="数量">
          <el-input-number v-model="form.quantity" :min="1" :controls="true" />
        </el-form-item>
        <el-form-item label="单价">
          <el-input-number v-model="form.unit_price" :min="0" :precision="2" :controls="false" />
        </el-form-item>
        <el-form-item label="采购日期" class="form-span-2">
          <el-date-picker
            v-model="form.purchase_date"
            type="date"
            value-format="YYYY-MM-DD"
          />
        </el-form-item>
        <el-form-item label="备注" class="form-span-2">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import PageEmpty from '@/components/table/PageEmpty.vue'
import StatusTag from '@/components/table/StatusTag.vue'
import EntityChangeHistoryDrawer from '@/components/EntityChangeHistoryDrawer.vue'

const props = defineProps<{ deviceId?: string; readonly?: boolean }>()
const loading = ref(false)
const saving = ref(false)
const visible = ref(false)
const changeLogVisible = ref(false)
const changeLogId = ref('')
const rows = ref<Record<string, unknown>[]>([])
const form = reactive({
  id: '',
  accessory_name: '',
  accessory_code: '',
  specification: '',
  serial_number: '',
  status: 'in_use',
  quantity: 1 as number | undefined,
  unit_price: undefined as number | undefined,
  purchase_date: '',
  remark: ''
})

async function load() {
  if (!props.deviceId) return
  loading.value = true
  try {
    const { data } = await http.get(`/asset/device-accessory/by-device/${props.deviceId}`)
    rows.value = data.data ?? []
  } finally {
    loading.value = false
  }
}

function reset() {
  Object.assign(form, {
    id: '',
    accessory_name: '',
    accessory_code: '',
    specification: '',
    serial_number: '',
    status: 'in_use',
    quantity: 1,
    unit_price: undefined,
    purchase_date: '',
    remark: ''
  })
}

function openChangeLog(row: Record<string, unknown>) {
  changeLogId.value = String(row.id ?? '')
  changeLogVisible.value = true
}

function openCreate() {
  reset()
  visible.value = true
}

function openEdit(row: Record<string, unknown>) {
  form.id = String(row.id ?? '')
  form.accessory_name = String(row.accessory_name ?? '')
  form.accessory_code = String(row.accessory_code ?? '')
  form.specification = String(row.specification ?? '')
  form.serial_number = String(row.serial_number ?? '')
  form.status = String(row.status ?? 'in_use')
  form.quantity = row.quantity != null ? Number(row.quantity) : 1
  form.unit_price = row.unit_price != null ? Number(row.unit_price) : undefined
  form.purchase_date = row.purchase_date ? String(row.purchase_date).slice(0, 10) : ''
  form.remark = String(row.remark ?? '')
  visible.value = true
}

async function save() {
  if (!props.deviceId || !form.accessory_name?.trim()) {
    ElMessage.warning('请填写附属品名称')
    return
  }
  saving.value = true
  try {
    const body = {
      ...form,
      device_id: props.deviceId,
      quantity: form.quantity ?? 1
    }
    if (form.id) await http.put(`/asset/device-accessory/${form.id}`, body)
    else await http.post('/asset/device-accessory', body)
    ElMessage.success('已保存')
    visible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function onDelete(row: Record<string, unknown>) {
  await ElMessageBox.confirm('确定删除该附属品？', '删除', { type: 'warning' })
  await http.delete(`/asset/device-accessory/${row.id}`)
  ElMessage.success('已删除')
  await load()
}

onMounted(load)
watch(() => props.deviceId, load)
</script>
