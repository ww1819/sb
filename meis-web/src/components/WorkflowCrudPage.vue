<template>
  <div class="workflow-crud">
    <CrudPage
      ref="crudRef"
      :config="mergedConfig"
      detail-mode
      :hide-add="hideAdd || !!config.hideAdd"
      :can-edit="canEdit"
      :can-delete="canDelete"
      :hide-operation-column="hideOperationColumn"
      :enable-view="true"
      :delete-url="mergedConfig.deleteUrl"
      @detail="openDetail"
      @view="openView"
      @add="openCreate"
    >
      <template v-if="$slots.beforeFilter" #beforeFilter>
        <slot name="beforeFilter" />
      </template>
      <template #toolbar-extra>
        <slot name="list-toolbar-extra" />
      </template>
      <template #extra-columns>
        <slot name="extra-columns" />
      </template>
      <template v-if="$slots['row-actions']" #row-actions="{ row }">
        <slot name="row-actions" :row="row" />
      </template>
    </CrudPage>

    <AppModal v-model="visible" :title="drawerTitle" :size="config.formDrawerSize ?? 'xl'">
      <template #header-actions>
        <slot
          name="toolbar-extra"
          :form="form"
          :save="save"
          :reload="reloadForm"
          :editor-mode="editorMode"
        />
        <el-button v-if="form?.id && changeLogApi" @click="changeLogVisible = true">修改记录</el-button>
        <el-button
          v-if="form?.id && businessType && !headerReadonly && editorMode !== 'view'"
          type="primary"
          @click="submitApproval"
        >
          提交审批
        </el-button>
      </template>
      <template v-if="form">
        <el-form
          class="ops-doc-form"
          :class="{
            'grouped-form': !!config.formDeviceDetailBox || !!config.formFlowLayout,
            'ops-doc-form--flow': !!config.formFlowLayout,
            'ops-doc-form--grid8': (config.formGroupColumns?.basic ?? 0) >= 8
          }"
          :disabled="headerReadonly"
          label-position="right"
          :label-width="headerLabelWidth"
          :size="
            config.formFlowLayout || (config.formGroupColumns?.basic ?? 0) >= 8 ? 'default' : 'small'
          "
        >
          <GroupedFormFields
            :table="config.table"
            :model="form"
            :group-columns="config.formGroupColumns"
            :group-titles="config.formGroupTitles"
            :flow="!!config.formFlowLayout"
          />
        </el-form>
        <ScrapDeviceDetailBox
          v-if="config.formDeviceDetailBox"
          ref="deviceDetailRef"
          :form="form"
          :readonly="headerReadonly"
        />
        <slot name="drawer-extra" :form="form" :reload="reloadForm" :editor-mode="editorMode" />
        <ApprovalPanel
          v-if="businessType && form.id"
          :business-type="businessType"
          :business-id="String(form.id)"
          :readonly="editorMode === 'view' && !reviewing && props.approvalOnView !== true"
          @changed="reloadForm"
        />
      </template>
      <template #footer>
        <el-button
          v-if="config.formDeviceDetailBox && showSave && !headerReadonly"
          type="primary"
          plain
          :icon="Plus"
          @click="deviceDetailRef?.openPicker()"
        >
          添加明细
        </el-button>
        <slot
          name="footer-before"
          :form="form"
          :reload="reloadForm"
          :editor-mode="editorMode"
          :header-readonly="headerReadonly"
          :show-save="showSave"
        />
        <el-button :icon="editorMode === 'view' ? Close : CircleClose" @click="visible = false">
          {{ editorMode === 'view' ? '关闭' : '取消' }}
        </el-button>
        <el-button v-if="showSave" type="primary" :icon="Select" @click="save">保存</el-button>
      </template>
    </AppModal>

    <DocChangeHistoryDrawer v-model="changeLogVisible" :api-url="changeLogApi" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { CircleClose, Close, Plus, Select } from '@element-plus/icons-vue'
import http from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import CrudPage from './CrudPage.vue'
import GroupedFormFields from './form/GroupedFormFields.vue'
import ScrapDeviceDetailBox from './form/ScrapDeviceDetailBox.vue'
import ApprovalPanel from './ApprovalPanel.vue'
import AppModal from './AppModal.vue'
import DocChangeHistoryDrawer from './DocChangeHistoryDrawer.vue'
import { calcItemNextDueDate } from '@/utils/cycleDays'
import { getSchema } from '@/config/pageSchemas'
import type { PageConfig } from '@/config/pageRegistry'

const props = defineProps<{
  config: PageConfig
  saveUrl?: string
  businessType?: string
  loadUrl?: string
  /** 为 false 时不展示修改记录按钮（默认有 saveUrl 即展示） */
  enableDocChangeLog?: boolean
  canEdit?: (row: Record<string, unknown>) => boolean
  canDelete?: (row: Record<string, unknown>) => boolean
  hideOperationColumn?: boolean
  /** 隐藏新增（审核/查询页） */
  hideAdd?: boolean
  /** 点行默认只读打开（审核/查询） */
  forceViewMode?: boolean
  /** 查看态仍展示审批写区；默认仅 forceViewMode 且未关此项时开启 */
  approvalOnView?: boolean
}>()

const auth = useAuthStore()
const crudRef = ref<InstanceType<typeof CrudPage> | null>(null)
const deviceDetailRef = ref<InstanceType<typeof ScrapDeviceDetailBox> | null>(null)
const visible = ref(false)
const changeLogVisible = ref(false)
const form = ref<Record<string, unknown> | null>(null)
/** full=头表+明细可编；items=仅调明细；view=整单只读 */
const editorMode = ref<'full' | 'items' | 'view'>('full')

const mergedConfig = computed<PageConfig>(() => ({
  ...props.config,
  saveUrl: props.config.saveUrl ?? props.saveUrl
}))

const headerLabelWidth = computed(() => {
  if (props.config.formFlowLayout) return undefined
  if ((props.config.formGroupColumns?.basic ?? 0) >= 8) return '64px'
  return '100px'
})

const headerReadonly = computed(
  () =>
    editorMode.value === 'view' ||
    editorMode.value === 'items' ||
    form.value?.approval_status === 'approved' ||
    form.value?.approval_status === 'pending' ||
    form.value?.status === 'disposed'
)

const reviewing = ref(false)

const showSave = computed(() => {
  if (!mergedConfig.value.saveUrl) return false
  if (editorMode.value === 'view') return false
  // 审批中不可改，隐藏保存避免点了撞 assertMutable 400
  if (form.value?.approval_status === 'pending') return false
  if (editorMode.value === 'items') return true
  return form.value?.approval_status !== 'approved'
})

const drawerTitle = computed(() => {
  const base = props.config.title
  if (reviewing.value) return `审核${base}`
  if (editorMode.value === 'view') return `查看${base}`
  if (editorMode.value === 'items') return `${base} · 设备明细`
  if (!form.value?.id) return `新增${base}`
  return `${base} 详情`
})

const changeLogApi = computed(() => {
  if (props.enableDocChangeLog === false) return ''
  const base = mergedConfig.value.saveUrl
  const id = form.value?.id
  if (!base || !id) return ''
  return `${base}/${id}/change-logs`
})

function openCreate() {
  reviewing.value = false
  editorMode.value = 'full'
  form.value = {
    approval_status: 'draft',
    status: 'draft',
    items: []
  }
  visible.value = true
}

function fillMissingItemNextDue(f: Record<string, unknown>) {
  const items = f.items
  if (!Array.isArray(items)) return
  for (const raw of items) {
    const item = raw as Record<string, unknown>
    if (item.next_due_date == null || item.next_due_date === '') {
      item.next_due_date = calcItemNextDueDate(f, item.last_done_date)
    }
  }
}

async function loadRow(row: Record<string, unknown>) {
  const url = props.loadUrl ?? mergedConfig.value.saveUrl
  if (url) {
    const loadUrl = props.loadUrl ?? `${url}/${row.id}`
    const { data } = await http.get(loadUrl)
    form.value = data.data ?? { ...row }
  } else {
    form.value = { ...row }
  }
  if (!form.value) return
  if (!Array.isArray(form.value.items)) form.value.items = []
  fillMissingItemNextDue(form.value)
  visible.value = true
}

async function openDetail(row: Record<string, unknown>) {
  reviewing.value = false
  editorMode.value = props.forceViewMode ? 'view' : 'full'
  await loadRow(row)
}

async function openView(row: Record<string, unknown>) {
  reviewing.value = false
  editorMode.value = 'view'
  await loadRow(row)
}

async function openReview(row: Record<string, unknown>) {
  reviewing.value = true
  editorMode.value = 'view'
  await loadRow(row)
}

async function openItemsOnly(row: Record<string, unknown>) {
  editorMode.value = 'items'
  await loadRow(row)
}

async function reloadForm() {
  if (!form.value?.id) return
  const url = mergedConfig.value.saveUrl
  if (!url) return
  const loadUrl = props.loadUrl ?? `${url}/${form.value.id}`
  const { data } = await http.get(loadUrl)
  form.value = data.data ?? form.value
  if (form.value && !Array.isArray(form.value.items)) form.value.items = []
  crudRef.value?.load()
}

async function save() {
  if (!form.value) return
  const url = mergedConfig.value.saveUrl
  if (!url) return
  const missing = getSchema(props.config.table).filter((f) => {
    if (!f.required || f.readonly || f.form === false) return false
    const v = form.value?.[f.prop]
    return v === undefined || v === null || v === ''
  })
  if (missing.length) {
    ElMessage.warning(`请填写：${missing.map((f) => f.label).join('、')}`)
    return
  }
  if (props.config.formDeviceDetailBox) {
    const list = form.value.items
    if (!Array.isArray(list) || list.length === 0) {
      ElMessage.warning('请在明细中添加至少一台设备')
      return
    }
  }
  try {
    const { data } = await http.post(url, form.value)
    if (data && typeof data.code === 'number' && data.code !== 0) {
      ElMessage.error(data.message || '保存失败')
      return
    }
    form.value = data.data ?? form.value
    if (form.value && !Array.isArray(form.value.items)) form.value.items = []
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

async function submitApproval() {
  if (!form.value?.id) return
  const url = mergedConfig.value.saveUrl
  if (!url) return
  await http.post(`${url}/${form.value.id}/submit`, { applicantId: auth.user?.userId })
  await reloadForm()
}

function load() {
  crudRef.value?.load()
}

function remove(row: Record<string, unknown>) {
  return crudRef.value?.remove?.(row)
}

defineExpose({
  openDetail,
  openView,
  openReview,
  openCreate,
  openItemsOnly,
  form,
  reloadForm,
  load,
  remove,
  editorMode
})
</script>

<style scoped>
.ops-doc-form :deep(.form-section) {
  margin-bottom: 6px;
}
.ops-doc-form :deep(.form-section__title) {
  font-size: 13px;
  padding-bottom: 2px;
  margin-bottom: 4px;
}
.ops-doc-form :deep(.form-grid--flow .el-form-item) {
  margin-bottom: 2px;
}
.ops-doc-form--flow :deep(.el-form-item) {
  margin-right: 0;
}
.ops-doc-form--flow :deep(.el-input__wrapper),
.ops-doc-form--flow :deep(.el-select__wrapper) {
  min-height: 32px;
}
.ops-doc-form :deep(.el-form-item--default),
.ops-doc-form :deep(.el-form-item--small) {
  margin-bottom: 2px;
}
.ops-doc-form--grid8 :deep(.form-grid) {
  gap: 4px 8px;
}
.ops-doc-form--grid8 :deep(.el-form-item__label) {
  width: 64px !important;
  min-width: 64px !important;
  max-width: 72px;
  font-size: 13px;
  line-height: 32px;
  padding-right: 6px;
}
.ops-doc-form--grid8 :deep(.el-input__wrapper),
.ops-doc-form--grid8 :deep(.el-select__wrapper) {
  min-height: 32px;
}
.ops-doc-form--grid8 :deep(.el-select),
.ops-doc-form--grid8 :deep(.el-input),
.ops-doc-form--grid8 :deep(.el-input-number),
.ops-doc-form--grid8 :deep(.el-date-editor),
.ops-doc-form--grid8 :deep(.form-item--compact .el-select),
.ops-doc-form--grid8 :deep(.form-item--compact .el-input),
.ops-doc-form--grid8 :deep(.form-item--compact .el-date-editor) {
  width: 100% !important;
  max-width: 100% !important;
}
</style>
