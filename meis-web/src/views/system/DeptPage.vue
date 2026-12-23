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
      <el-table-column prop="manager_name" label="负责人" width="110" align="center" header-align="center" show-overflow-tooltip />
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
      size="md"
      placement="right"
      variant="report"
    >
      <el-tabs v-model="deptTab">
        <el-tab-pane label="基本信息" name="basic">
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
              <template v-if="formMode === 'create'">
                <el-select v-model="form.parent_id" clearable filterable style="width: 100%">
                  <el-option v-for="d in list" :key="String(d.id)" :label="deptOptionLabel(d)" :value="d.id" />
                </el-select>
              </template>
              <div v-else class="org-readonly">
                <el-input :model-value="parentLabel" disabled />
                <el-button v-if="formMode === 'edit'" type="primary" plain @click="openOrgChange('parent')">变更上级科室</el-button>
              </div>
            </el-form-item>
            <el-form-item label="所属院区">
              <template v-if="formMode === 'create'">
                <el-select v-model="form.campus_id" clearable filterable style="width: 100%">
                  <el-option v-for="c in campuses" :key="String(c.id)" :label="campusOptionLabel(c)" :value="c.id" />
                </el-select>
              </template>
              <div v-else class="org-readonly">
                <el-input :model-value="campusLabel" disabled />
                <el-button v-if="formMode === 'edit'" type="primary" plain @click="openOrgChange('campus')">变更所属院区</el-button>
              </div>
            </el-form-item>
            <el-form-item label="负责人">
              <template v-if="formMode === 'create'">
                <RefSelect v-model="form.manager_id" link-table="sys_user" placeholder="选择负责人（可清空）" />
              </template>
              <div v-else class="org-readonly">
                <el-input :model-value="String(form.manager_name || '—')" disabled />
                <el-button v-if="formMode === 'edit'" type="primary" plain @click="openOrgChange('manager')">变更负责人</el-button>
              </div>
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
          <p v-if="formMode === 'edit'" class="org-hint">院区、上级科室、负责人请用变更按钮；修改=纠错当前值，变更=真变更并生成历史。</p>
        </el-tab-pane>
        <el-tab-pane v-if="form.id && formMode === 'view'" label="院区历史" name="campus_hist">
          <MasterOrgPeriodPanel
            :owner-id="String(form.id)"
            target-label="所属院区"
            target-id-prop="campus_id"
            target-name-prop="campus_name"
            target-code-prop="campus_code"
            link-table="campus"
            :list-url="`/system/departments/${form.id}/campus-periods`"
            :backfill-url="`/system/departments/${form.id}/campus-periods/backfill`"
            :item-url-prefix="`/system/departments/${form.id}/campus-periods`"
          />
        </el-tab-pane>
        <el-tab-pane v-if="form.id && formMode === 'view'" label="上级历史" name="parent_hist">
          <MasterOrgPeriodPanel
            :owner-id="String(form.id)"
            target-label="上级科室"
            target-id-prop="parent_id"
            target-name-prop="parent_name"
            target-code-prop="parent_code"
            link-table="department"
            :list-url="`/system/departments/${form.id}/parent-periods`"
            :backfill-url="`/system/departments/${form.id}/parent-periods/backfill`"
            :item-url-prefix="`/system/departments/${form.id}/parent-periods`"
          />
        </el-tab-pane>
        <el-tab-pane v-if="form.id && formMode === 'view'" label="负责人历史" name="manager_hist">
          <MasterOrgPeriodPanel
            :owner-id="String(form.id)"
            target-label="负责人"
            target-id-prop="manager_id"
            target-name-prop="manager_name"
            link-table="sys_user"
            :list-url="`/system/departments/${form.id}/manager-periods`"
            :backfill-url="`/system/departments/${form.id}/manager-periods/backfill`"
            :item-url-prefix="`/system/departments/${form.id}/manager-periods`"
          />
        </el-tab-pane>
        <el-tab-pane v-if="form.id && formMode === 'edit'" label="补录院区历史" name="campus_bf">
          <MasterOrgPeriodPanel
            editable
            include-draft
            :owner-id="String(form.id)"
            target-label="所属院区"
            target-id-prop="campus_id"
            target-name-prop="campus_name"
            target-code-prop="campus_code"
            link-table="campus"
            :list-url="`/system/departments/${form.id}/campus-periods`"
            :backfill-url="`/system/departments/${form.id}/campus-periods/backfill`"
            :item-url-prefix="`/system/departments/${form.id}/campus-periods`"
          />
        </el-tab-pane>
        <el-tab-pane v-if="form.id && formMode === 'edit'" label="补录上级历史" name="parent_bf">
          <MasterOrgPeriodPanel
            editable
            include-draft
            :owner-id="String(form.id)"
            target-label="上级科室"
            target-id-prop="parent_id"
            target-name-prop="parent_name"
            target-code-prop="parent_code"
            link-table="department"
            :list-url="`/system/departments/${form.id}/parent-periods`"
            :backfill-url="`/system/departments/${form.id}/parent-periods/backfill`"
            :item-url-prefix="`/system/departments/${form.id}/parent-periods`"
          />
        </el-tab-pane>
        <el-tab-pane v-if="form.id && formMode === 'edit'" label="补录负责人历史" name="manager_bf">
          <MasterOrgPeriodPanel
            editable
            include-draft
            :owner-id="String(form.id)"
            target-label="负责人"
            target-id-prop="manager_id"
            target-name-prop="manager_name"
            link-table="sys_user"
            :list-url="`/system/departments/${form.id}/manager-periods`"
            :backfill-url="`/system/departments/${form.id}/manager-periods/backfill`"
            :item-url-prefix="`/system/departments/${form.id}/manager-periods`"
          />
        </el-tab-pane>
      </el-tabs>
      <template #footer>
        <el-button v-if="formMode === 'view' && form.id" type="primary" link @click="openChangeLog(form)">
          变更记录
        </el-button>
        <el-button @click="visible = false">{{ formMode === 'view' ? '关闭' : '取消' }}</el-button>
        <el-button v-if="formMode !== 'view'" type="primary" @click="save">保存</el-button>
      </template>
    </AppModal>

    <AppModal v-model="orgDialogVisible" :title="orgDialogTitle" size="sm">
      <el-form label-width="100px">
        <el-form-item :label="orgDialogTitle.replace('变更', '')">
          <RefSelect v-model="orgChangeId" :link-table="orgLinkTable" placeholder="可清空" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="orgDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="orgSaving" @click="submitOrgChange">确定</el-button>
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
import RefSelect from '@/components/form/RefSelect.vue'
import MasterOrgPeriodPanel from '@/components/system/MasterOrgPeriodPanel.vue'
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
const deptTab = ref('basic')
const orgDialogVisible = ref(false)
const orgSaving = ref(false)
const orgAxis = ref<'campus' | 'parent' | 'manager'>('campus')
const orgChangeId = ref<string | null>('')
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

function deptOptionLabel(d: Record<string, unknown>) {
  const code = String(d.dept_code ?? '').trim()
  const name = String(d.dept_name ?? '').trim()
  return code && name ? `${code} ${name}` : name || code
}

function campusOptionLabel(c: Record<string, unknown>) {
  const code = String(c.campus_code ?? '').trim()
  const name = String(c.campus_name ?? '').trim()
  return code && name ? `${code} ${name}` : name || code
}

const parentLabel = computed(() => {
  const pid = form.value.parent_id
  const hit = list.value.find((d) => String(d.id) === String(pid ?? ''))
  return hit ? deptOptionLabel(hit) : '—'
})

const campusLabel = computed(() => {
  const cid = form.value.campus_id
  const hit = campuses.value.find((c) => String(c.id) === String(cid ?? ''))
  if (hit) return campusOptionLabel(hit)
  return String(form.value.campus_name || '—')
})

const orgDialogTitle = computed(() => {
  if (orgAxis.value === 'parent') return '变更上级科室'
  if (orgAxis.value === 'manager') return '变更负责人'
  return '变更所属院区'
})

const orgLinkTable = computed(() => {
  if (orgAxis.value === 'parent') return 'department'
  if (orgAxis.value === 'manager') return 'sys_user'
  return 'campus'
})

function openForm(row?: Record<string, unknown>, mode: 'create' | 'edit' | 'view' = 'create') {
  deptTab.value = 'basic'
  if (row) {
    formMode.value = mode === 'view' ? 'view' : 'edit'
    form.value = { ...row }
  } else {
    formMode.value = 'create'
    form.value = { dept_code: '', dept_name: '', is_active: true, is_clinical: false, sort_order: 0 }
  }
  visible.value = true
}

function openOrgChange(axis: 'campus' | 'parent' | 'manager') {
  orgAxis.value = axis
  const key = axis === 'campus' ? 'campus_id' : axis === 'parent' ? 'parent_id' : 'manager_id'
  orgChangeId.value = form.value[key] ? String(form.value[key]) : ''
  orgDialogVisible.value = true
}

async function pickChangeMode(): Promise<'transfer' | 'correct' | null> {
  try {
    await ElMessageBox.confirm(
      '请选择变更性质：「真变更」将生成历史记录；「纠错」仅修正当前值，不新开历史段。',
      '确认变更性质',
      {
        distinguishCancelAndClose: true,
        confirmButtonText: '真变更（生成历史）',
        cancelButtonText: '纠错（不生成历史）',
        type: 'warning'
      }
    )
    return 'transfer'
  } catch (action) {
    if (action === 'cancel') return 'correct'
    return null
  }
}

async function submitOrgChange() {
  if (!form.value.id) return
  const mode = await pickChangeMode()
  if (!mode) return
  orgSaving.value = true
  try {
    const id = String(form.value.id)
    const payload: Record<string, unknown> = { mode, client: 'web' }
    let url = ''
    if (orgAxis.value === 'campus') {
      url = `/system/departments/${id}/change-campus`
      payload.campus_id = orgChangeId.value || null
    } else if (orgAxis.value === 'parent') {
      url = `/system/departments/${id}/change-parent`
      payload.parent_id = orgChangeId.value || null
    } else {
      url = `/system/departments/${id}/change-manager`
      payload.manager_id = orgChangeId.value || null
    }
    const { data } = await http.post(url, payload)
    if (data.code !== 0) {
      ElMessage.error(data.message || '变更失败')
      return
    }
    ElMessage.success(mode === 'transfer' ? '已真变更' : '已纠错')
    orgDialogVisible.value = false
    await load()
    const fresh = list.value.find((r) => String(r.id) === id)
    if (fresh) form.value = { ...fresh }
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '变更失败')
  } finally {
    orgSaving.value = false
  }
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
.org-readonly {
  display: flex;
  gap: 8px;
  width: 100%;
}
.org-hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  margin: 0 0 8px;
}
</style>
