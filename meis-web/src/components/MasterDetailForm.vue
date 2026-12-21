<template>
  <div class="master-detail">
    <FormSection v-if="$slots.master" title="主表信息">
      <slot name="master" />
    </FormSection>
    <FormSection :title="detailTitle" class="master-detail__section">
      <slot name="detail" />
      <div ref="wrapRef" class="detail-table-wrap meis-table-wrap">
        <el-table
          :data="items"
          border
          class="detail-table system-table"
          style="width: 100%"
          :height="tablePixelHeight"
          @selection-change="onSelectionChange"
        >
          <el-table-column
            v-if="showRowSelection"
            type="selection"
            width="48"
            align="center"
            fixed="left"
            class-name="col-selection"
            label-class-name="col-selection"
          />
          <el-table-column
            v-if="showRowIndex"
            label="序号"
            width="56"
            align="center"
            fixed="left"
            class-name="col-row-index"
            label-class-name="col-row-index"
          >
            <template #default="{ $index }">{{ $index + 1 }}</template>
          </el-table-column>
          <slot name="detail-columns" />
          <el-table-column
            v-if="showOperations || $slots['row-actions']"
            label="操作"
            :min-width="$slots['row-actions'] ? 280 : 88"
            align="center"
            fixed="right"
            class-name="col-detail-op"
            label-class-name="col-detail-op"
          >
            <template #default="{ row, $index }">
              <span class="detail-op-actions">
                <slot name="row-actions" :row="row" :index="$index" />
                <el-button
                  v-if="showOperations"
                  link
                  type="danger"
                  :disabled="!allowDelete"
                  @click="confirmRemove($index)"
                >
                  删除
                </el-button>
              </span>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <el-button v-if="showAddButton" class="add-btn" :icon="Plus" @click="$emit('add-item')">添加明细</el-button>
    </FormSection>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessageBox } from 'element-plus'
import FormSection from '@/components/form/FormSection.vue'

const props = withDefaults(
  defineProps<{
    items: Record<string, unknown>[]
    detailTitle?: string
    showRowIndex?: boolean
    showRowSelection?: boolean
    showAddButton?: boolean
    showOperations?: boolean
    allowDelete?: boolean
    /** 未铺满时的兜底高度；优先按容器剩余高度铺满，使横滚条贴底 */
    tableHeight?: number
  }>(),
  {
    detailTitle: '明细信息',
    showRowIndex: true,
    showRowSelection: false,
    showAddButton: true,
    showOperations: true,
    allowDelete: true,
    tableHeight: 420
  }
)
const emit = defineEmits<{
  'add-item': []
  'selection-change': [rows: Record<string, unknown>[]]
}>()

function onSelectionChange(rows: Record<string, unknown>[]) {
  emit('selection-change', rows)
}

async function confirmRemove(index: number) {
  if (!props.allowDelete) return
  try {
    await ElMessageBox.confirm('确认删除该明细？', '删除明细', { type: 'warning' })
  } catch {
    return
  }
  props.items.splice(index, 1)
}

const wrapRef = ref<HTMLElement | null>(null)
const tablePixelHeight = ref(props.tableHeight)
let resizeObserver: ResizeObserver | null = null

function syncTableHeight() {
  const el = wrapRef.value
  if (!el) return
  const h = Math.floor(el.getBoundingClientRect().height)
  tablePixelHeight.value = h > 120 ? h : props.tableHeight
}

onMounted(() => {
  nextTick(() => {
    syncTableHeight()
    if (wrapRef.value && typeof ResizeObserver !== 'undefined') {
      resizeObserver = new ResizeObserver(() => syncTableHeight())
      resizeObserver.observe(wrapRef.value)
    }
  })
  window.addEventListener('resize', syncTableHeight)
})

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  window.removeEventListener('resize', syncTableHeight)
})

watch(
  () => props.items.length,
  () => nextTick(syncTableHeight)
)
</script>

<style scoped>
.master-detail {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  width: 100%;
}
.master-detail :deep(.master-detail__section),
.master-detail :deep(.form-section.master-detail__section) {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  margin-bottom: 0;
}
.master-detail :deep(.form-section__body) {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  width: 100%;
  max-width: 100%;
}
.master-detail :deep(.form-section__title) {
  padding-left: 16px;
  padding-right: 16px;
  flex-shrink: 0;
}
/* 铺满剩余高度，横滚条贴明细区底部（靠近底栏「添加明细」） */
.detail-table-wrap {
  flex: 1 1 auto;
  width: 100%;
  max-width: 100%;
  min-width: 0;
  min-height: 180px;
  margin-bottom: 0;
  border-radius: 0;
  border-left: none;
  border-right: none;
  overflow: hidden;
}
/* 列间隙收紧；默认可换行列顶对齐，非 wrap 仍单行省略 */
.detail-table-wrap :deep(.el-table th.el-table__cell),
.detail-table-wrap :deep(.el-table td.el-table__cell) {
  padding: 8px 6px !important;
  height: auto !important;
  min-height: 44px !important;
  box-sizing: border-box !important;
  vertical-align: top !important;
}
.detail-table-wrap :deep(.el-table__row) {
  height: auto !important;
}
.detail-table-wrap :deep(.el-table th.el-table__cell) {
  background-color: var(--meis-report-header-bg, #d6ebf8) !important;
  color: #303133 !important;
  font-weight: 700;
  vertical-align: middle !important;
}
.detail-table-wrap :deep(.el-table th.el-table__cell .cell),
.detail-table-wrap :deep(.el-table td.el-table__cell .cell) {
  line-height: 24px;
  min-height: 24px;
  color: #303133;
  white-space: nowrap !important;
  overflow: hidden;
  text-overflow: ellipsis;
}
.detail-table-wrap :deep(.el-table th.el-table__cell .cell) {
  font-weight: 700;
}
/* 设备名称/规格等长文本：左上对齐、可换行 */
.detail-table-wrap :deep(td.col-cell-wrap.el-table__cell) {
  vertical-align: top !important;
}
.detail-table-wrap :deep(.col-cell-wrap .cell) {
  white-space: normal !important;
  overflow: visible !important;
  text-overflow: clip !important;
  word-break: break-word;
  line-height: 1.4;
  text-align: left;
}
.detail-table-wrap :deep(.el-table .col-selection .cell) {
  display: flex;
  justify-content: center;
  align-items: center;
  overflow: visible;
  padding: 0 !important;
}
.detail-table-wrap :deep(.el-table th.el-table__cell.col-detail-op .cell),
.detail-table-wrap :deep(.el-table td.el-table__cell.col-detail-op .cell) {
  overflow: visible !important;
  white-space: nowrap !important;
  text-overflow: clip;
}
.detail-op-actions {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-wrap: nowrap;
  gap: 4px;
  white-space: nowrap;
}
.detail-table {
  width: 100%;
}
.add-btn {
  margin-top: 8px;
  margin-left: 16px;
  flex-shrink: 0;
}
</style>
