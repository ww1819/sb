<template>
  <div class="shared-lock-page">
    <CrudPage ref="crudRef" :config="pageConfig" detail-mode @add="openCreate" @detail="openEdit">
      <template #row-actions="{ row }">
        <el-button v-if="!row.device_id" link type="primary" @click="openBind(row)">绑设备</el-button>
        <el-button v-else link type="danger" @click="doUnbind(row)">解绑</el-button>
        <el-button link type="primary" @click="openHistory(row)">绑定历史</el-button>
      </template>
    </CrudPage>

    <AppModal v-model="formVisible" :title="formTitle" size="md">
      <el-form v-if="record" label-width="120px">
        <GroupedFormFields table="device_lock_pair" :model="record" :fields="formFields" />
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </AppModal>

    <AppModal v-model="bindVisible" title="绑锁到设备" size="sm">
      <el-form label-width="96px">
        <el-form-item label="设备" required>
          <AssetDevicePickerField :model-value="bindModel" @update:model-value="onBindDevice" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="bindRemark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :loading="binding" @click="submitBind">确定</el-button>
      </template>
    </AppModal>

    <AppModal v-model="histVisible" title="绑锁历史" size="lg">
      <el-table :data="histRows" size="small" max-height="420" empty-text="暂无绑定历史">
        <el-table-column prop="device_code" label="设备编码" min-width="110" />
        <el-table-column prop="device_name" label="设备名称" min-width="140" />
        <el-table-column prop="effective_from" label="绑锁起" min-width="150" />
        <el-table-column prop="effective_to" label="解绑止" min-width="150" />
        <el-table-column prop="source_mode" label="方式" width="100">
          <template #default="{ row }">
            {{ resolveCodedLabel({ dictType: 'lock_bind_source', value: row.source_mode }) }}
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip />
      </el-table>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import CrudPage from '@/components/CrudPage.vue'
import AppModal from '@/components/AppModal.vue'
import GroupedFormFields from '@/components/form/GroupedFormFields.vue'
import AssetDevicePickerField from '@/components/form/AssetDevicePickerField.vue'
import { getPageConfig } from '@/config/pageRegistry'
import { getSchema } from '@/config/pageSchemas'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const baseConfig = getPageConfig('/shared/lock')!
const pageConfig = { ...baseConfig }
const schema = getSchema('device_lock_pair') || []
const formFields = computed(() => schema.filter((f) => f.form !== false && !f.listOnly))

const crudRef = ref<{ load: () => void } | null>(null)
const formVisible = ref(false)
const saving = ref(false)
const record = ref<Record<string, unknown> | null>(null)
const formTitle = computed(() => (record.value?.id ? '编辑锁对' : '新建锁对'))

const bindVisible = ref(false)
const binding = ref(false)
const bindRow = ref<Record<string, unknown> | null>(null)
const bindModel = ref<Record<string, unknown>>({})
const bindRemark = ref('')

const histVisible = ref(false)
const histRows = ref<Record<string, unknown>[]>([])

function openCreate() {
  record.value = {
    lock_status: 'closed',
    is_active: true,
    hardware_enabled: false
  }
  formVisible.value = true
}

function openEdit(row: Record<string, unknown>) {
  record.value = { ...row }
  formVisible.value = true
}

async function save() {
  if (!record.value) return
  if (!record.value.lock_pair_no || !record.value.host_code) {
    ElMessage.warning('请填写锁对编号与母端业务码')
    return
  }
  saving.value = true
  try {
    await http.post('/shared/lock', { ...record.value, client: 'web' })
    ElMessage.success('已保存')
    formVisible.value = false
    crudRef.value?.load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

function openBind(row: Record<string, unknown>) {
  bindRow.value = row
  bindModel.value = {}
  bindRemark.value = ''
  bindVisible.value = true
}

function onBindDevice(v: Record<string, unknown>) {
  bindModel.value = v
}

async function submitBind() {
  const deviceId = bindModel.value.device_id || bindModel.value.id
  if (!bindRow.value?.id || !deviceId) {
    ElMessage.warning('请选择设备')
    return
  }
  binding.value = true
  try {
    await http.post(`/shared/lock/${bindRow.value.id}/bind`, {
      device_id: deviceId,
      source_mode: 'bind',
      remark: bindRemark.value || null,
      client: 'web'
    })
    ElMessage.success('已绑锁')
    bindVisible.value = false
    crudRef.value?.load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '绑锁失败')
  } finally {
    binding.value = false
  }
}

async function doUnbind(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm(`确认解绑设备 ${row.device_code || ''}？`, '解绑', { type: 'warning' })
    await http.post(`/shared/lock/${row.id}/unbind`, { source_mode: 'unbind', client: 'web' })
    ElMessage.success('已解绑')
    crudRef.value?.load()
  } catch (e: unknown) {
    if (e === 'cancel') return
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '解绑失败')
  }
}

async function openHistory(row: Record<string, unknown>) {
  histVisible.value = true
  histRows.value = []
  try {
    const { data } = await http.get(`/shared/lock/${row.id}/bind-history`)
    histRows.value = data.data ?? []
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载失败')
  }
}
</script>
