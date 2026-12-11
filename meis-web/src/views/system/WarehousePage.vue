<template>
  <SystemPageCard
    title="仓库维护"
    :loading="loading"
    show-pager
    v-model:page="page"
    v-model:size="pageSize"
    :total="filteredList.length"
  >
    <template #filterBar>
      <PageFilterBar hide-keyword @search="applyFilter" @reset="resetFilter">
        <template #filters>
          <el-input
            v-model="filterCode"
            clearable
            placeholder="仓库编码"
            style="width: 140px"
            @clear="applyFilter"
            @keyup.enter="applyFilter"
          />
          <el-input
            v-model="filterName"
            clearable
            placeholder="仓库名称"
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
      <el-button type="primary" :icon="Plus" @click="openForm()">新增仓库</el-button>
    </template>

    <el-table
      :data="pagedList"
      row-key="id"
      border
      stripe
      class="system-table warehouse-table"
      :height="tableHeight"
    >
      <el-table-column
        type="selection"
        width="48"
        fixed="left"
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
      <el-table-column prop="warehouse_code" label="仓库编码" width="110" align="center" header-align="center" />
      <el-table-column prop="warehouse_name" label="仓库名称" min-width="140" show-overflow-tooltip header-align="center" />
      <el-table-column prop="campus_name" label="院区" width="120" align="center" header-align="center" show-overflow-tooltip />
      <el-table-column prop="dept_name" label="科室" width="120" align="center" header-align="center" show-overflow-tooltip />
      <el-table-column prop="address" label="地址" min-width="160" show-overflow-tooltip header-align="center" />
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
      <el-form :model="form" class="filter-form" label-width="90px" :disabled="formMode === 'view'">
        <el-form-item label="仓库编码" required>
          <el-input v-model="form.warehouse_code" />
        </el-form-item>
        <el-form-item label="仓库名称" required>
          <el-input v-model="form.warehouse_name" />
        </el-form-item>
        <el-form-item label="所属院区">
          <el-select v-model="form.campus_id" clearable filterable style="width: 100%">
            <el-option v-for="c in campuses" :key="c.id" :label="c.campus_name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="所属科室">
          <el-select v-model="form.dept_id" clearable filterable style="width: 100%">
            <el-option v-for="d in depts" :key="d.id" :label="d.dept_name" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="地址">
          <el-input v-model="form.address" />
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
    <EntityChangeHistoryDrawer v-model="changeLogVisible" entity-type="warehouse" :entity-id="changeLogId" />
  </SystemPageCard>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import AppModal from '@/components/AppModal.vue'
import EntityChangeHistoryDrawer from '@/components/EntityChangeHistoryDrawer.vue'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'

const list = ref<Record<string, unknown>[]>([])
const filterCode = ref('')
const filterName = ref('')
const filterActive = ref<boolean | undefined>()
const loading = ref(false)
const campuses = ref<Record<string, unknown>[]>([])
const depts = ref<Record<string, unknown>[]>([])
const visible = ref(false)
const formMode = ref<'create' | 'edit' | 'view'>('create')
const form = ref<Record<string, unknown>>({ is_active: true, sort_order: 0 })
const changeLogVisible = ref(false)
const changeLogId = ref('')
const page = ref(1)
const pageSize = ref(10)
const tableHeight = useSystemTableHeight()

const modalTitle = computed(() => {
  if (formMode.value === 'view') return '查看仓库'
  if (formMode.value === 'edit') return '修改仓库'
  return '新增仓库'
})

const filteredList = computed(() => {
  const code = filterCode.value.trim().toLowerCase()
  const name = filterName.value.trim().toLowerCase()
  return list.value.filter((r) => {
    if (code && !String(r.warehouse_code || '').toLowerCase().includes(code)) return false
    if (name && !String(r.warehouse_name || '').toLowerCase().includes(name)) return false
    if (filterActive.value === true && !r.is_active) return false
    if (filterActive.value === false && r.is_active) return false
    return true
  })
})

const pagedList = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredList.value.slice(start, start + pageSize.value)
})

function indexMethod(index: number) {
  return (page.value - 1) * pageSize.value + index + 1
}

function openChangeLog(row: Record<string, unknown>) {
  changeLogId.value = String(row.id)
  changeLogVisible.value = true
}

onMounted(async () => {
  await load()
  const [c, d] = await Promise.all([http.get('/system/campuses'), http.get('/system/departments')])
  if (c.data.code === 0) campuses.value = c.data.data ?? []
  if (d.data.code === 0) depts.value = d.data.data ?? []
})

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/system/warehouses')
    if (data.code === 0) list.value = data.data ?? []
  } finally {
    loading.value = false
  }
}

function applyFilter() {
  page.value = 1
}

function resetFilter() {
  filterCode.value = ''
  filterName.value = ''
  filterActive.value = undefined
  page.value = 1
}

function openForm(row?: Record<string, unknown>, mode: 'create' | 'edit' | 'view' = 'create') {
  if (row) {
    formMode.value = mode === 'view' ? 'view' : 'edit'
    form.value = { ...row }
  } else {
    formMode.value = 'create'
    form.value = { warehouse_code: '', warehouse_name: '', is_active: true, sort_order: 0 }
  }
  visible.value = true
}

async function save() {
  const code = String(form.value.warehouse_code ?? '').trim()
  const name = String(form.value.warehouse_name ?? '').trim()
  if (!code || !name) {
    ElMessage.warning('请填写仓库编码和仓库名称')
    return
  }
  const payload = { ...form.value, warehouse_code: code, warehouse_name: name }
  try {
    const { data } = form.value.id
      ? await http.put(`/system/warehouses/${form.value.id}`, payload)
      : await http.post('/system/warehouses', payload)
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
  await ElMessageBox.confirm('确定删除该库房？删除后不可恢复。', '删除库房', { type: 'warning' })
  await http.delete(`/system/warehouses/${row.id}`)
  load()
}
</script>

<style scoped>
.warehouse-table :deep(.el-table__cell) {
  padding-left: 6px;
  padding-right: 6px;
}
.warehouse-table :deep(.el-table__header .el-table__cell) {
  padding-left: 6px;
  padding-right: 6px;
}
.warehouse-table :deep(.col-selection .cell),
.warehouse-table :deep(.col-row-index .cell) {
  padding-left: 0;
  padding-right: 0;
  justify-content: center;
}
</style>
