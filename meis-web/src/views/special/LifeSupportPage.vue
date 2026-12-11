<template>
  <div class="life-support-page">
    <CrudPage ref="crudRef" :config="pageConfig" detail-mode @detail="openDetail" @add="openCreate">
      <template #row-actions="{ row }">
        <el-button link type="primary" @click="openDetail(row)">修改</el-button>
      </template>
    </CrudPage>

    <AppModal v-model="visible" :title="modalTitle" size="lg">
      <template v-if="record">
        <GroupedFormFields :table="pageConfig.table" :model="record" :fields="formFields" />
      </template>
      <template #footer>
        <el-button @click="visible = false">关闭</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import CrudPage from '@/components/CrudPage.vue'
import AppModal from '@/components/AppModal.vue'
import GroupedFormFields from '@/components/form/GroupedFormFields.vue'
import { getPageConfig } from '@/config/pageRegistry'
import { getSchema } from '@/config/pageSchemas'

const pageConfig = getPageConfig('/special/life')!
const crudRef = ref<InstanceType<typeof CrudPage> | null>(null)
const visible = ref(false)
const record = ref<Record<string, unknown> | null>(null)

const modalTitle = computed(() => (record.value?.id ? '编辑生命支持设备' : '登记生命支持设备'))
const formFields = getSchema('life_support_device')

function openCreate() {
  record.value = { criticality_level: 'high', backup_required: true, standby_status: 'ready' }
  visible.value = true
}

async function openDetail(row: Record<string, unknown>) {
  const { data } = await http.get(`/special/life/${row.id}`)
  record.value = data.data
  visible.value = true
}

async function save() {
  if (!record.value) return
  if (!record.value.device_id) {
    ElMessage.warning('请选择关联设备')
    return
  }
  try {
    const { data } = await http.post('/special/life', record.value)
    if (data && typeof data.code === 'number' && data.code !== 0) {
      ElMessage.error(data.message || '保存失败')
      return
    }
    record.value = data.data
    visible.value = false
    ElMessage.success('保存成功')
    crudRef.value?.load()
  } catch (e: unknown) {
    const msg =
      (e as { response?: { data?: { message?: string } }; message?: string })?.response?.data?.message ||
      (e as { message?: string })?.message ||
      '保存失败'
    ElMessage.error(msg)
  }
}
</script>
