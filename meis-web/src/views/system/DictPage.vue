<template>
  <div class="dict-page">
    <aside class="tree-pane">
      <div class="tree-pane__header">字典类型</div>
      <el-input
        v-model="typeKeyword"
        clearable
        placeholder="筛选字典类型"
        class="tree-pane__search"
      />
      <div v-loading="typesLoading" class="tree-pane__list">
        <button
          v-for="t in filteredTypes"
          :key="t.dict_type"
          type="button"
          class="type-item"
          :class="{ 'is-active': activeType === t.dict_type }"
          :title="`${typeLabel(t.dict_type)}（${t.dict_type}）`"
          @click="onTypeSelect(t.dict_type)"
        >
          <span class="type-item__text">
            <span class="type-item__label">{{ typeLabel(t.dict_type) }}</span>
            <span v-if="hasTypeLabel(t.dict_type)" class="type-item__code">{{ t.dict_type }}</span>
          </span>
          <el-tag size="small" type="info" effect="plain" class="type-item__count">
            {{ t.item_count }}
          </el-tag>
        </button>
        <el-empty
          v-if="!filteredTypes.length && !typesLoading"
          description="暂无字典类型"
          :image-size="64"
        />
      </div>
    </aside>

    <div class="list-pane">
      <SystemPageCard
        title="数据字典"
        :subtitle="
          activeType
            ? `当前类型：${typeLabel(activeType)}（${activeType}）`
            : '请选择左侧字典类型'
        "
        :loading="itemsLoading"
        show-pager
        v-model:page="page"
        v-model:size="size"
        :total="filteredItems.length"
      >
        <template #filterBar>
          <PageFilterBar
            v-model:keyword="itemKeyword"
            placeholder="编码/标签/值"
            @search="onSearch"
            @reset="resetSearch"
          >
            <template #filters>
              <el-select
                v-model="filterActive"
                clearable
                placeholder="启用状态"
                style="width: 120px"
                :disabled="!activeType"
                @change="onSearch"
              >
                <el-option label="启用" :value="true" />
                <el-option label="停用" :value="false" />
              </el-select>
            </template>
          </PageFilterBar>
        </template>

        <template #tableBarActions>
          <el-button type="primary" :icon="Plus" :disabled="!activeType" @click="openCreate">
            新增字典项
          </el-button>
        </template>

        <el-table
          v-if="pagedItems.length || itemsLoading"
          :data="pagedItems"
          row-key="id"
          border
          stripe
          class="system-table dict-table"
          :height="tableHeight"
        >
          <el-table-column
            label="序号"
            width="64"
            fixed="left"
            align="center"
            header-align="center"
            class-name="col-row-index"
            label-class-name="col-row-index"
          >
            <template #default="{ $index }">{{ (page - 1) * size + $index + 1 }}</template>
          </el-table-column>
          <el-table-column
            prop="dict_code"
            label="编码"
            width="140"
            show-overflow-tooltip
            header-align="center"
          />
          <el-table-column
            prop="dict_label"
            label="标签"
            min-width="140"
            show-overflow-tooltip
            header-align="center"
          />
          <el-table-column
            prop="dict_value"
            label="值"
            width="140"
            show-overflow-tooltip
            header-align="center"
          >
            <template #default="{ row }">
              <span class="text-muted">{{ row.dict_value || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column
            prop="sort_order"
            label="排序"
            width="80"
            align="center"
            header-align="center"
          />
          <el-table-column prop="is_active" label="状态" width="90" align="center" header-align="center">
            <template #default="{ row }">
              <span class="status-dot-wrap">
                <span
                  class="status-dot"
                  :class="row.is_active ? 'status-dot--success' : 'status-dot--disabled'"
                />
                {{ row.is_active ? '启用' : '停用' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column
            prop="remark"
            label="备注"
            min-width="140"
            show-overflow-tooltip
            header-align="center"
          >
            <template #default="{ row }">
              <span class="text-muted">{{ row.remark || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column
            label="操作"
            width="180"
            fixed="right"
            align="center"
            header-align="center"
            class-name="col-operations"
          >
            <template #default="{ row }">
              <div class="table-actions">
                <el-button link type="primary" @click="openView(row)">查看</el-button>
                <el-button link type="primary" @click="openEdit(row)">修改</el-button>
                <el-button link type="danger" @click="remove(row)">删除</el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <template v-if="!pagedItems.length && !itemsLoading" #empty>
          <el-empty :description="activeType ? '该类型下暂无字典项' : '请先选择左侧字典类型'">
            <el-button
              v-if="activeType"
              type="primary"
              :icon="Plus"
              @click="openCreate"
            >
              新增字典项
            </el-button>
          </el-empty>
        </template>
      </SystemPageCard>
    </div>

    <AppModal
      v-model="formVisible"
      dialog-class="dict-form-modal"
      :title="formTitle"
      size="sm"
      variant="report"
    >
      <el-form :model="form" label-width="90px" :disabled="formMode === 'view'">
        <el-form-item label="类型">
          <el-input :model-value="typeFieldDisplay" disabled />
        </el-form-item>
        <el-form-item label="编码" required>
          <el-input v-model="form.dict_code" :disabled="formMode !== 'create'" placeholder="字典编码" />
        </el-form-item>
        <el-form-item label="标签" required>
          <el-input v-model="form.dict_label" placeholder="显示标签" />
        </el-form-item>
        <el-form-item label="值">
          <el-input v-model="form.dict_value" placeholder="可选，默认同编码" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort_order" :min="0" controls-position="right" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="可选" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.is_active" active-text="启用" inactive-text="停用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button plain class="dict-form-cancel-btn" @click="formVisible = false">
          {{ formMode === 'view' ? '关闭' : '取消' }}
        </el-button>
        <el-button
          v-if="formMode !== 'view'"
          type="primary"
          :loading="saving"
          @click="save"
        >
          保存
        </el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import AppModal from '@/components/AppModal.vue'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'
import { dictTypeLabel, hasDictTypeLabel } from '@/config/dictTypeLabels'

const tableHeight = useSystemTableHeight()
const types = ref<any[]>([])
const typesLoading = ref(false)
const typeKeyword = ref('')
const activeType = ref('')

const items = ref<any[]>([])
const itemsLoading = ref(false)
const itemKeyword = ref('')
const filterActive = ref<boolean | ''>('')
const page = ref(1)
const size = ref(10)

const formVisible = ref(false)
const formMode = ref<'create' | 'edit' | 'view'>('create')
const formTitle = ref('新增字典项')
const form = ref<any>({ is_active: true, sort_order: 0 })
const saving = ref(false)

function typeLabel(code: string) {
  return dictTypeLabel(code)
}

function hasTypeLabel(code: string) {
  return hasDictTypeLabel(code)
}

const typeFieldDisplay = computed(() => {
  const code = String(form.value?.dict_type || '')
  if (!code) return ''
  const label = typeLabel(code)
  return label === code ? code : `${label}（${code}）`
})

const filteredTypes = computed(() => {
  const kw = typeKeyword.value.trim().toLowerCase()
  const list = !kw
    ? [...types.value]
    : types.value.filter((t) => {
        const code = String(t.dict_type || '')
        const label = typeLabel(code)
        return code.toLowerCase().includes(kw) || label.toLowerCase().includes(kw)
      })
  return list.sort((a, b) => {
    const la = typeLabel(String(a.dict_type))
    const lb = typeLabel(String(b.dict_type))
    const byLabel = la.localeCompare(lb, 'zh-CN')
    if (byLabel !== 0) return byLabel
    return String(a.dict_type).localeCompare(String(b.dict_type))
  })
})

const filteredItems = computed(() => {
  let list = items.value
  if (filterActive.value !== '') {
    list = list.filter((r) => !!r.is_active === filterActive.value)
  }
  const kw = itemKeyword.value.trim().toLowerCase()
  if (kw) {
    list = list.filter((r) =>
      [r.dict_code, r.dict_label, r.dict_value, r.remark].some((v) =>
        String(v || '')
          .toLowerCase()
          .includes(kw)
      )
    )
  }
  return list
})

const pagedItems = computed(() => {
  const start = (page.value - 1) * size.value
  return filteredItems.value.slice(start, start + size.value)
})

watch([itemKeyword, filterActive, activeType], () => {
  page.value = 1
})

onMounted(async () => {
  await loadTypes()
  if (types.value.length) await onTypeSelect(String(types.value[0].dict_type))
})

async function loadTypes() {
  typesLoading.value = true
  try {
    const { data } = await http.get('/system/dict/types')
    if (data.code === 0 || data.code === 200) types.value = data.data ?? []
  } finally {
    typesLoading.value = false
  }
}

async function onTypeSelect(type: string) {
  activeType.value = type
  itemKeyword.value = ''
  filterActive.value = ''
  page.value = 1
  itemsLoading.value = true
  try {
    const { data } = await http.get(`/system/dict/type/${encodeURIComponent(type)}`)
    if (data.code === 0 || data.code === 200) items.value = data.data ?? []
    else items.value = []
  } catch {
    items.value = []
  } finally {
    itemsLoading.value = false
  }
}

function onSearch() {
  page.value = 1
}

function resetSearch() {
  itemKeyword.value = ''
  filterActive.value = ''
  page.value = 1
}

function openCreate() {
  if (!activeType.value) return
  formMode.value = 'create'
  formTitle.value = '新增字典项'
  form.value = {
    dict_type: activeType.value,
    dict_code: '',
    dict_label: '',
    dict_value: '',
    remark: '',
    is_active: true,
    sort_order: 0
  }
  formVisible.value = true
}

function openView(row: any) {
  formMode.value = 'view'
  formTitle.value = '查看字典项'
  form.value = { ...row, is_active: row.is_active ?? true }
  formVisible.value = true
}

function openEdit(row: any) {
  formMode.value = 'edit'
  formTitle.value = '编辑字典项'
  form.value = { ...row, is_active: row.is_active ?? true }
  formVisible.value = true
}

async function save() {
  if (!form.value.dict_code || !form.value.dict_label) {
    ElMessage.warning('请填写编码和标签')
    return
  }
  saving.value = true
  try {
    const payload = {
      ...form.value,
      dict_value: form.value.dict_value || form.value.dict_code
    }
    const { data } = form.value.id
      ? await http.put(`/system/dict/${form.value.id}`, payload)
      : await http.post('/system/dict', payload)
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '保存失败')
      return
    }
    ElMessage.success('保存成功')
    formVisible.value = false
    await Promise.all([loadTypes(), onTypeSelect(activeType.value)])
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function remove(row: any) {
  await ElMessageBox.confirm(`确认删除字典项「${row.dict_label || row.dict_code}」？`, '删除字典项', {
    type: 'warning'
  })
  try {
    const { data } = await http.delete(`/system/dict/${row.id}`)
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '删除失败')
      return
    }
    ElMessage.success('已删除')
    await Promise.all([loadTypes(), onTypeSelect(activeType.value)])
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '删除失败')
  }
}
</script>

<style scoped>
.dict-page {
  display: flex;
  gap: 3px;
  height: 100%;
  min-height: 0;
}

.tree-pane {
  width: 280px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
  background: #fff;
  border: 1px solid var(--meis-border-light);
  border-radius: var(--meis-card-radius);
  box-shadow: var(--meis-card-shadow);
  overflow: hidden;
}

.tree-pane__header {
  flex-shrink: 0;
  padding: 12px 14px;
  font-size: 14px;
  font-weight: 600;
  color: var(--meis-text-primary);
  border-bottom: 1px solid var(--meis-border-light);
}

.tree-pane__search {
  flex-shrink: 0;
  padding: 10px 12px 0;
}

.tree-pane__list {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 8px;
}

.type-item {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  margin: 0 0 4px;
  padding: 8px 10px;
  border: 1px solid transparent;
  border-radius: 6px;
  background: transparent;
  cursor: pointer;
  text-align: left;
  color: var(--meis-text-primary);
  transition: background 0.15s ease, border-color 0.15s ease;
}

.type-item:hover {
  background: var(--el-color-primary-light-9);
}

.type-item.is-active {
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary-light-5);
  color: var(--el-color-primary);
}

.type-item__text {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.type-item__label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  font-weight: 600;
  line-height: 1.3;
}

.type-item__code {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 11px;
  color: var(--meis-text-secondary);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  line-height: 1.2;
}

.type-item.is-active .type-item__code {
  color: var(--el-color-primary-light-3);
}

.type-item__count {
  flex-shrink: 0;
  align-self: center;
}

.list-pane {
  flex: 1;
  min-width: 0;
  min-height: 0;
}

.dict-table .table-actions {
  gap: 10px;
  justify-content: center;
}

.dict-form-cancel-btn.is-plain {
  --el-button-text-color: #f56c6c;
  --el-button-border-color: #f56c6c;
  --el-button-bg-color: #fff;
  color: #f56c6c !important;
  border-color: #f56c6c !important;
  background: #fff !important;
}

.dict-form-cancel-btn.is-plain:hover,
.dict-form-cancel-btn.is-plain:focus {
  color: #fff !important;
  background: #f56c6c !important;
  border-color: #f56c6c !important;
}

.text-muted {
  color: var(--meis-text-secondary);
}
</style>
