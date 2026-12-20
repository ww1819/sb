<template>
  <SystemPageCard
    title="科室维护"
    :loading="loading"
    show-pager
    v-model:page="page"
    v-model:size="size"
    :total="filteredTotal"
    @page-change="onPageChange"
  >
    <template #filterBar>
      <PageFilterBar hide-keyword @search="applyFilter" @reset="resetFilter">
        <template #filters>
          <el-input
            v-model="filterCode"
            clearable
            placeholder="科室编码"
            style="width: 140px"
            @clear="applyFilter"
            @keyup.enter="applyFilter"
          />
          <el-input
            v-model="filterName"
            clearable
            placeholder="科室名称"
            style="width: 180px"
            @clear="applyFilter"
            @keyup.enter="applyFilter"
          />
        </template>
        <template #ownRow>
          <el-select
            v-model="filterActive"
            clearable
            placeholder="启用"
            style="width: 120px"
            @change="applyFilter"
          >
            <el-option label="启用" :value="true" />
            <el-option label="停用" :value="false" />
          </el-select>
        </template>
      </PageFilterBar>
    </template>

    <template #tableBarActions>
      <el-button type="primary" :icon="Plus" @click="openForm()">新增科室</el-button>
      <el-button @click="importVisible = true">导入</el-button>
      <el-button @click="exportCsv">导出</el-button>
      <el-button @click="openPinyinDialog">生成简码</el-button>
    </template>

    <el-table
      ref="tableRef"
      :data="pagedList"
      border
      stripe
      row-key="id"
      class="system-table dept-table"
      :height="tableHeight"
      @selection-change="onSelectionChange"
    >
      <el-table-column
        type="selection"
        width="48"
        fixed="left"
        reserve-selection
        align="center"
        header-align="center"
        class-name="col-selection"
        label-class-name="col-selection"
      />
      <el-table-column
        label="序号"
        width="64"
        fixed="left"
        align="center"
        header-align="center"
        class-name="col-row-index"
        label-class-name="col-row-index"
      >
        <template #default="{ $index }">{{ indexMethod($index) }}</template>
      </el-table-column>
      <el-table-column prop="dept_code" label="科室编码" width="100" align="center" header-align="center" />
      <el-table-column prop="dept_name" label="科室名称" min-width="140" show-overflow-tooltip header-align="center" />
      <el-table-column prop="pinyin_code" label="拼音简码" width="110" align="center" header-align="center" show-overflow-tooltip />
      <el-table-column prop="campus_name" label="院区" width="120" align="center" header-align="center" show-overflow-tooltip />
      <el-table-column prop="contact_email" label="联系邮箱" min-width="160" show-overflow-tooltip header-align="center" />
      <el-table-column prop="is_clinical" label="临床科室" width="100" align="center" header-align="center">
        <template #default="{ row }">{{ row.is_clinical ? '是' : '否' }}</template>
      </el-table-column>
      <el-table-column prop="is_active" label="启用" width="88" align="center" header-align="center">
        <template #default="{ row }">
          <el-tag :type="row.is_active ? 'success' : 'info'" size="small">
            {{ row.is_active ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="300"
        fixed="right"
        align="center"
        header-align="center"
        class-name="col-operations"
      >
        <template #default="{ row }">
          <div class="table-actions">
            <el-button link type="primary" @click="openForm(row, 'view')">查看</el-button>
            <el-button link type="primary" @click="openForm(row, 'edit')">修改</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
            <el-button link type="primary" @click="openChangeLog(row)">变更记录</el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <AppModal
      v-model="visible"
      :title="modalTitle"
      size="sm"
      placement="right"
      variant="report"
    >
      <el-form :model="form" class="filter-form" label-width="100px" :disabled="formMode === 'view'">
        <el-form-item label="科室编码" required>
          <el-input v-model="form.dept_code" maxlength="3" />
        </el-form-item>
        <el-form-item label="科室名称" required>
          <el-input v-model="form.dept_name" />
        </el-form-item>
        <el-form-item label="拼音简码">
          <el-input v-model="form.pinyin_code" placeholder="留空则按名称自动生成" />
        </el-form-item>
        <el-form-item label="上级科室">
          <el-select v-model="form.parent_id" clearable filterable style="width: 100%">
            <el-option v-for="d in list" :key="d.id" :label="d.dept_name" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="所属院区">
          <el-select v-model="form.campus_id" clearable filterable style="width: 100%">
            <el-option v-for="c in campuses" :key="c.id" :label="c.campus_name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="联系邮箱">
          <el-input v-model="form.contact_email" placeholder="科室联系邮箱" />
        </el-form-item>
        <el-form-item label="临床科室">
          <el-switch v-model="form.is_clinical" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort_order" :min="0" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.is_active" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button v-if="formMode === 'view' && form.id" type="primary" link @click="openChangeLog(form)">
          变更记录
        </el-button>
        <el-button @click="visible = false">{{ formMode === 'view' ? '关闭' : '取消' }}</el-button>
        <el-button v-if="formMode !== 'view'" type="primary" @click="save">保存</el-button>
      </template>
    </AppModal>

    <EntityChangeHistoryDrawer v-model="changeLogVisible" entity-type="department" :entity-id="changeLogId" />
    <ImportDialog
      v-model="importVisible"
      title="科室导入"
      import-url="/system/departments/import"
      template-url="/system/departments/import/template"
      template-filename="department_import_template.xlsx"
      @success="load"
    />
  </SystemPageCard>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import AppModal from '@/components/AppModal.vue'
import ImportDialog from '@/components/ImportDialog.vue'
import EntityChangeHistoryDrawer from '@/components/EntityChangeHistoryDrawer.vue'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'
import { downloadApiFile } from '@/utils/fileDownload'
import { useCrossPageSelection } from '@/composables/useCrossPageSelection'
import { promptListActionScope, assertScopeSelection } from '@/composables/useListActionScope'
import { executePinyinGenerate, promptPinyinScope } from '@/composables/usePinyinGenerate'

const tableHeight = useSystemTableHeight()

const list = ref<Record<string, unknown>[]>([])
const filterCode = ref('')
const filterName = ref('')
const filterActive = ref<boolean | undefined>()
const loading = ref(false)
const campuses = ref<Record<string, unknown>[]>([])
const visible = ref(false)
const formMode = ref<'create' | 'edit' | 'view'>('create')
const importVisible = ref(false)
const changeLogVisible = ref(false)
const changeLogId = ref('')
const form = ref<Record<string, unknown>>({ is_active: true, is_clinical: false, sort_order: 0 })
const tableRef = ref()
const page = ref(1)
const size = ref(10)

const modalTitle = computed(() => {
  if (formMode.value === 'view') return '查看科室'
  if (formMode.value === 'edit') return '修改科室'
  return '新增科室'
})

const { selectedCount, syncFromTable, selectedIds, clearAll } = useCrossPageSelection()

function openChangeLog(row: Record<string, unknown>) {
  changeLogId.value = String(row.id)
  changeLogVisible.value = true
}

function filterKeywordForApi() {
  return [filterCode.value.trim(), filterName.value.trim()].filter(Boolean).join(' ')
}

const filteredList = computed(() => {
  const code = filterCode.value.trim().toLowerCase()
  const name = filterName.value.trim().toLowerCase()
  return list.value.filter((r) => {
    if (code && !String(r.dept_code || '').toLowerCase().includes(code)) return false
    if (name && !String(r.dept_name || '').toLowerCase().includes(name)) return false
    if (filterActive.value === true && !r.is_active) return false
    if (filterActive.value === false && r.is_active) return false
    return true
  })
})

const filteredTotal = computed(() => filteredList.value.length)

const pagedList = computed(() => {
  const start = (page.value - 1) * size.value
  return filteredList.value.slice(start, start + size.value)
})

function indexMethod(index: number) {
  return (page.value - 1) * size.value + index + 1
}

watch(filteredTotal, (total) => {
  const maxPage = Math.max(1, Math.ceil(total / size.value) || 1)
  if (page.value > maxPage) page.value = maxPage
})

onMounted(async () => {
  await load()
  const { data } = await http.get('/system/campuses')
  if (data.code === 0) campuses.value = data.data ?? []
})

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/system/departments')
    if (data.code === 0) list.value = data.data ?? []
  } finally {
    loading.value = false
  }
}

function onSelectionChange(rows: Record<string, unknown>[]) {
  syncFromTable(rows)
}

function onPageChange() {
  // 分页切换后表格勾选由 reserve-selection 维持
}

function applyFilter() {
  page.value = 1
  clearAll(tableRef.value)
}

function resetFilter() {
  filterCode.value = ''
  filterName.value = ''
  filterActive.value = undefined
  page.value = 1
  clearAll(tableRef.value)
}

function openForm(row?: Record<string, unknown>, mode: 'create' | 'edit' | 'view' = 'create') {
  if (row) {
    formMode.value = mode === 'view' ? 'view' : 'edit'
    form.value = { ...row }
  } else {
    formMode.value = 'create'
    form.value = { dept_code: '', dept_name: '', is_active: true, is_clinical: false, sort_order: 0 }
  }
  visible.value = true
}

async function save() {
  const code = String(form.value.dept_code ?? '').trim()
  const name = String(form.value.dept_name ?? '').trim()
  if (!code || !name) {
    ElMessage.warning('请填写科室编码和科室名称')
    return
  }
  const payload = { ...form.value, dept_code: code, dept_name: name }
  try {
    const { data } = form.value.id
      ? await http.put(`/system/departments/${form.value.id}`, payload)
      : await http.post('/system/departments', payload)
    if (data.code !== 0) {
      ElMessage.error(data.message || '保存失败')
      return
    }
    ElMessage.success('保存成功')
    visible.value = false
    await load()
  } catch (e: any) {
    ElMessage.error(e.response?.data?.message || '保存失败')
  }
}

async function remove(row: Record<string, unknown>) {
  await ElMessageBox.confirm('确定删除该科室？删除后不可恢复。', '删除科室', { type: 'warning' })
  await http.delete(`/system/departments/${row.id}`)
  load()
}

async function exportCsv() {
  const scope = await promptListActionScope(selectedCount.value, '导出')
  if (!scope || !assertScopeSelection(scope, selectedCount.value)) return
  try {
    const params = new URLSearchParams()
    if (scope === 'selected') params.set('ids', selectedIds().join(','))
    else {
      const kw = filterKeywordForApi()
      if (kw) params.set('keyword', kw)
    }
    const qs = params.toString()
    await downloadApiFile(
      qs ? `/system/departments/export?${qs}` : '/system/departments/export',
      'department_export.csv'
    )
  } catch {
    ElMessage.error('导出失败')
  }
}

async function openPinyinDialog() {
  const scope = await promptPinyinScope(selectedCount.value)
  if (!scope || !assertScopeSelection(scope, selectedCount.value)) return
  try {
    const ok = await executePinyinGenerate('/system/departments/generate-pinyin', scope, {
      selectedIds: selectedIds(),
      keyword: filterKeywordForApi() || undefined
    })
    if (ok) {
      clearAll(tableRef.value)
      load()
    }
  } catch {
    ElMessage.error('生成拼音简码失败')
  }
}
</script>

<style scoped>
.dept-table :deep(.el-table__cell) {
  padding-left: 6px;
  padding-right: 6px;
}
.dept-table :deep(.el-table__header .el-table__cell) {
  padding-left: 6px;
  padding-right: 6px;
}
.dept-table :deep(.col-selection .cell),
.dept-table :deep(.col-row-index .cell) {
  padding-left: 0;
  padding-right: 0;
  justify-content: center;
}
</style>
