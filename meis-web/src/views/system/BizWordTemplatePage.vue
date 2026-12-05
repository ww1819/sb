<template>
  <SystemPageCard
    title="Word 套打模板"
    subtitle="配置院方采购申请 / 高额维修申请 Word 模板；导出优先启用模板占位替换"
    :loading="loading"
    show-pager
    v-model:page="page"
    v-model:size="size"
    :total="total"
    @page-change="load"
  >
    <template #filterBar>
      <PageFilterBar v-model:keyword="keyword" placeholder="标题 / 文件名" @search="onSearch" @reset="onReset">
        <template #filters>
          <el-select v-model="bizType" clearable placeholder="业务类型" style="width: 180px" @change="onSearch">
            <el-option label="采购计划/申请" value="purchase_plan" />
            <el-option label="高额维修申请" value="repair_high_apply" />
            <el-option label="设备参数" value="purchase_param" />
            <el-option label="议价会议记录" value="purchase_bargain" />
          </el-select>
        </template>
        <template #actions>
          <el-button type="primary" @click="openCreate">新增模板</el-button>
        </template>
      </PageFilterBar>
    </template>

    <el-table :data="rows" border stripe class="system-table" :height="tableHeight">
      <el-table-column prop="biz_type" label="业务类型" width="150">
        <template #default="{ row }">{{ bizTypeLabel(row.biz_type) }}</template>
      </el-table-column>
      <el-table-column prop="title" label="标题" min-width="160" show-overflow-tooltip />
      <el-table-column prop="file_name" label="文件名" min-width="160" show-overflow-tooltip />
      <el-table-column prop="is_active" label="启用" width="80" align="center">
        <template #default="{ row }">
          <el-tag :type="row.is_active ? 'success' : 'info'" size="small">
            {{ row.is_active ? '是' : '否' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="updated_at" label="更新时间" width="170" />
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">修改</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <AppModal v-model="visible" :title="form.id ? '编辑 Word 模板' : '新增 Word 模板'" size="md">
      <el-form label-width="100px">
        <el-form-item label="业务类型" required>
          <el-select v-model="form.biz_type" style="width: 100%">
            <el-option label="采购计划/申请" value="purchase_plan" />
            <el-option label="高额维修申请" value="repair_high_apply" />
            <el-option label="设备参数" value="purchase_param" />
            <el-option label="议价会议记录" value="purchase_bargain" />
          </el-select>
        </el-form-item>
        <el-form-item label="标题" required>
          <el-input v-model="form.title" maxlength="200" />
        </el-form-item>
        <el-form-item label="模板文件" required>
          <FileUploadField v-model="form.file_url" placeholder="上传 .docx" :enable-eloam="false" />
        </el-form-item>
        <el-form-item label="文件名">
          <el-input v-model="form.file_name" maxlength="200" placeholder="可选，便于识别" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.is_active" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="模板内可用 ${计划编号}、${设备名称}、${申请单号} 等中文占位符；同类型取最新启用模板。"
        />
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </AppModal>
  </SystemPageCard>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import AppModal from '@/components/AppModal.vue'
import FileUploadField from '@/components/form/FileUploadField.vue'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'

const tableHeight = useSystemTableHeight()
const loading = ref(false)
const saving = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const keyword = ref('')
const bizType = ref('')
const page = ref(1)
const size = ref(20)
const total = ref(0)
const visible = ref(false)

const form = reactive({
  id: '',
  biz_type: 'purchase_plan',
  title: '',
  file_url: '',
  file_name: '',
  is_active: true,
  remark: ''
})

function bizTypeLabel(v: unknown) {
  if (v === 'purchase_plan') return '采购计划/申请'
  if (v === 'repair_high_apply') return '高额维修申请'
  if (v === 'purchase_param') return '设备参数'
  if (v === 'purchase_bargain') return '议价会议记录'
  return String(v || '—')
}

function onSearch() {
  page.value = 1
  load()
}

function onReset() {
  keyword.value = ''
  bizType.value = ''
  onSearch()
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/system/biz-word-template/page', {
      params: {
        page: page.value,
        size: size.value,
        keyword: keyword.value || undefined,
        biz_type: bizType.value || undefined
      }
    })
    rows.value = data.data?.records || []
    total.value = Number(data.data?.total || 0)
  } finally {
    loading.value = false
  }
}

function resetForm() {
  form.id = ''
  form.biz_type = 'purchase_plan'
  form.title = ''
  form.file_url = ''
  form.file_name = ''
  form.is_active = true
  form.remark = ''
}

function openCreate() {
  resetForm()
  visible.value = true
}

function openEdit(row: Record<string, unknown>) {
  form.id = String(row.id || '')
  form.biz_type = String(row.biz_type || 'purchase_plan')
  form.title = String(row.title || '')
  form.file_url = String(row.file_url || '')
  form.file_name = String(row.file_name || '')
  form.is_active = row.is_active !== false
  form.remark = String(row.remark || '')
  visible.value = true
}

async function save() {
  if (!form.biz_type || !form.title.trim() || !form.file_url.trim()) {
    ElMessage.warning('请填写业务类型、标题并上传模板')
    return
  }
  saving.value = true
  try {
    const body = {
      biz_type: form.biz_type,
      title: form.title.trim(),
      file_url: form.file_url,
      file_name: form.file_name || undefined,
      is_active: form.is_active,
      remark: form.remark || undefined
    }
    if (form.id) {
      await http.put(`/system/biz-word-template/${form.id}`, body)
    } else {
      await http.post('/system/biz-word-template', body)
    }
    ElMessage.success('已保存')
    visible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function remove(row: Record<string, unknown>) {
  await ElMessageBox.confirm('确定删除该模板？', '删除', { type: 'warning' })
  await http.delete(`/system/biz-word-template/${row.id}`)
  ElMessage.success('已删除')
  await load()
}

onMounted(load)
</script>
