<template>
  <div class="central-catalog-page">
    <el-card shadow="never" class="toolbar">
      <el-form inline @submit.prevent="load">
        <el-form-item label="关键词">
          <el-input v-model="keyword" clearable placeholder="编码/名称/关键词" style="width: 200px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="load">查询</el-button>
          <el-button type="primary" plain @click="openForm()">新增</el-button>
          <el-button @click="downloadTemplate">下载模板</el-button>
          <el-upload :show-file-list="false" accept=".xlsx,.xls,.csv" :http-request="onImport">
            <el-button type="success" plain>导入 Excel</el-button>
          </el-upload>
        </el-form-item>
      </el-form>
      <p class="hint">院方集采目录导入后，采购申请明细按名称/关键词自动勾选「集采目录」；采购方式非集采时仅预警。</p>
    </el-card>

    <el-table v-loading="loading" :data="rows" size="small" stripe>
      <el-table-column prop="catalog_code" label="目录编码" min-width="120" />
      <el-table-column prop="catalog_name" label="目录名称" min-width="160" show-overflow-tooltip />
      <el-table-column prop="match_keyword" label="匹配关键词" min-width="120" show-overflow-tooltip />
      <el-table-column prop="category_name" label="分类名称" min-width="120" show-overflow-tooltip />
      <el-table-column label="启用" width="80">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'yes_no', value: row.is_active }) }}
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openForm(row, true)">查看</el-button>
          <el-button link type="primary" @click="openForm(row, false)">编辑</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div class="pager">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="pageSize"
        :total="total"
        layout="total, sizes, prev, pager, next"
        :page-sizes="[20, 50, 100]"
        background
        @current-change="load"
        @size-change="onPageSizeChange"
      />
    </div>

    <AppModal
      v-model="formVisible"
      :title="formReadonly ? '查看集采目录' : form.id ? '编辑集采目录' : '新增集采目录'"
      width="560px"
    >
      <el-form label-width="100px" :disabled="formReadonly">
        <el-form-item label="目录编码" required>
          <el-input v-model="form.catalog_code" maxlength="64" />
        </el-form-item>
        <el-form-item label="目录名称" required>
          <el-input v-model="form.catalog_name" maxlength="200" />
        </el-form-item>
        <el-form-item label="匹配关键词">
          <el-input v-model="form.match_keyword" placeholder="设备名包含则命中" />
        </el-form-item>
        <el-form-item label="分类名称">
          <el-input v-model="form.category_name" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.is_active" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">{{ formReadonly ? '关闭' : '取消' }}</el-button>
        <el-button v-if="!formReadonly" type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { downloadApiFile } from '@/utils/fileDownload'

const loading = ref(false)
const saving = ref(false)
const keyword = ref('')
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const pageSize = ref(50)
const total = ref(0)
const formVisible = ref(false)
const formReadonly = ref(false)
const form = reactive({
  id: '',
  catalog_code: '',
  catalog_name: '',
  match_keyword: '',
  category_name: '',
  is_active: true,
  remark: ''
})

function onPageSizeChange() {
  page.value = 1
  void load()
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/purchase/central-catalog/page', {
      params: { page: page.value, size: pageSize.value, keyword: keyword.value || undefined }
    })
    rows.value = data.data?.records ?? []
    total.value = Number(data.data?.total ?? rows.value.length)
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

function openForm(row?: Record<string, unknown>, readonly = false) {
  formReadonly.value = !!readonly
  form.id = row?.id ? String(row.id) : ''
  form.catalog_code = row?.catalog_code ? String(row.catalog_code) : ''
  form.catalog_name = row?.catalog_name ? String(row.catalog_name) : ''
  form.match_keyword = row?.match_keyword ? String(row.match_keyword) : ''
  form.category_name = row?.category_name ? String(row.category_name) : ''
  form.is_active = row?.is_active == null ? true : Boolean(row.is_active)
  form.remark = row?.remark ? String(row.remark) : ''
  formVisible.value = true
}

async function save() {
  if (!form.catalog_code.trim() || !form.catalog_name.trim()) {
    ElMessage.warning('目录编码与名称必填')
    return
  }
  saving.value = true
  try {
    await http.post('/purchase/central-catalog', {
      id: form.id || undefined,
      catalog_code: form.catalog_code.trim(),
      catalog_name: form.catalog_name.trim(),
      match_keyword: form.match_keyword || undefined,
      category_name: form.category_name || undefined,
      is_active: form.is_active,
      remark: form.remark || undefined,
      client: 'web'
    })
    ElMessage.success('已保存')
    formVisible.value = false
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm(`确认删除目录「${row.catalog_name}」？`, '集采目录', { type: 'warning' })
  } catch {
    return
  }
  try {
    await http.delete(`/purchase/central-catalog/${row.id}`, { data: { client: 'web' } })
    ElMessage.success('已删除')
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '删除失败')
  }
}

async function downloadTemplate() {
  try {
    await downloadApiFile('/purchase/central-catalog/import/template', '集采目录导入模板.xlsx')
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '下载失败')
  }
}

async function onImport(opt: UploadRequestOptions) {
  const fd = new FormData()
  fd.append('file', opt.file)
  fd.append('client', 'web')
  try {
    const { data } = await http.post('/purchase/central-catalog/import', fd)
    const r = data.data ?? data
    ElMessage.success(`导入完成：成功 ${r.successCount ?? 0}，失败 ${r.failCount ?? 0}`)
    if (Array.isArray(r.errors) && r.errors.length) {
      await ElMessageBox.alert(r.errors.slice(0, 8).join('\n'), '导入错误', { type: 'warning' })
    }
    await load()
    opt.onSuccess?.(data as never)
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '导入失败')
    opt.onError?.(e as never)
  }
}

onMounted(load)
</script>

<style scoped>
.central-catalog-page {
  padding: 12px;
  min-width: 0;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
.toolbar {
  margin-bottom: 12px;
}
.toolbar :deep(.el-form-item) {
  margin-bottom: 8px;
}
.hint {
  margin: 8px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.4;
}
.central-catalog-page :deep(.el-table) {
  width: 100%;
}
</style>
