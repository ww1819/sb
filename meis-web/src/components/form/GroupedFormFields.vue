<template>
  <div class="grouped-form">
    <template v-if="groups.length">
      <FormSection v-for="g in groups" :key="g.group" :title="sectionTitle(g.group)">
        <template v-if="groupPanel(g.group)">
          <div
            v-if="groupColumns(g.group) && panelOuterFieldRows(g).length"
            class="form-grid-stack"
          >
            <div
              v-for="(row, rowIdx) in panelOuterFieldRows(g)"
              :key="rowIdx"
              class="form-grid"
              :class="formGridClass(g.group)"
              :style="panelOuterGridStyle(g.group)"
            >
              <el-form-item
                v-for="f in row"
                :key="f.prop"
                :label="f.label"
                :required="f.required"
                :class="formItemClass(f.prop)"
                :style="gridItemStyle(f, g.group)"
              >
                <slot :name="`field-${f.prop}`" :field="f" :model="model">
                  <FieldRenderer v-model="model[f.prop]" :field="f" :model="model" />
                </slot>
              </el-form-item>
            </div>
          </div>
          <div
            v-else-if="panelOuterFields(g).length"
            class="form-grid"
            :class="formGridClass(g.group)"
            :style="panelOuterGridStyle(g.group)"
          >
            <el-form-item
              v-for="f in panelOuterFields(g)"
              :key="f.prop"
              :label="f.label"
              :required="f.required"
              :class="formItemClass(f.prop)"
              :style="gridItemStyle(f, g.group)"
            >
              <slot :name="`field-${f.prop}`" :field="f" :model="model">
                <FieldRenderer v-model="model[f.prop]" :field="f" :model="model" />
              </slot>
            </el-form-item>
          </div>
          <div v-if="panelInnerFields(g).length" class="form-group-panel">
            <div class="form-group-panel__row">
              <el-form-item
                v-for="f in panelInnerFields(g)"
                :key="f.prop"
                :label="f.label"
                :required="f.required"
                :class="['form-group-panel__item', formItemClass(f.prop)]"
              >
                <slot :name="`field-${f.prop}`" :field="f" :model="model">
                  <FieldRenderer v-model="model[f.prop]" :field="f" :model="model" />
                </slot>
              </el-form-item>
            </div>
          </div>
        </template>
        <template v-else>
        <div v-if="groupColumns(g.group) && groupFieldRows(g).length" class="form-grid-stack">
          <div
            v-for="(row, rowIdx) in groupFieldRows(g)"
            :key="rowIdx"
            class="form-grid"
            :class="[formGridClass(g.group), rowIdx === 1 ? 'form-grid--tight' : undefined]"
            :style="groupRowGridStyle(g.group, row.length)"
          >
          <el-form-item
            v-for="f in row"
            :key="f.prop"
            :label="f.label"
            :required="f.required"
            :class="formItemClass(f.prop)"
            :style="gridItemStyle(f, g.group)"
          >
              <slot :name="`field-${f.prop}`" :field="f" :model="model">
                <FieldRenderer v-model="model[f.prop]" :field="f" :model="model" />
              </slot>
            </el-form-item>
          </div>
        </div>
        <div
          v-else-if="groupColumns(g.group)"
          class="form-grid"
          :class="formGridClass(g.group)"
          :style="groupGridStyle(g.group)"
        >
          <el-form-item
            v-for="f in g.fields"
            :key="f.prop"
            :label="f.label"
            :required="f.required"
            :class="formItemClass(f.prop)"
            :style="gridItemStyle(f, g.group)"
          >
            <slot :name="`field-${f.prop}`" :field="f" :model="model">
              <FieldRenderer v-model="model[f.prop]" :field="f" :model="model" />
            </slot>
          </el-form-item>
        </div>
        <el-row v-else :gutter="16">
          <el-col v-for="f in g.fields" :key="f.prop" :span="fieldSpan(f, g.group)">
            <el-form-item :label="f.label" :required="f.required" :class="formItemClass(f.prop)">
              <slot :name="`field-${f.prop}`" :field="f" :model="model">
                <FieldRenderer v-model="model[f.prop]" :field="f" :model="model" />
              </slot>
            </el-form-item>
          </el-col>
        </el-row>
        </template>
      </FormSection>
    </template>
    <template v-else>
      <el-form-item v-for="f in flatFields" :key="f.prop" :label="f.label" :required="f.required">
                <FieldRenderer v-model="model[f.prop]" :field="f" :model="model" />
      </el-form-item>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, watch } from 'vue'
import FormSection from '@/components/form/FormSection.vue'
import FieldRenderer from '@/components/FieldRenderer.vue'
import { getGroupedFields, getSchema, groupTitle, type FieldGroup, type FieldSchema } from '@/config/pageSchemas'
import { syncCycleDays } from '@/utils/cycleDays'

function buildGroups(schema: FieldSchema[]) {
  const groups = new Map<string, FieldSchema[]>()
  for (const f of schema) {
    const g = f.group ?? 'other'
    if (!groups.has(g)) groups.set(g, [])
    groups.get(g)!.push(f)
  }
  const order: FieldGroup[] = [
    'basic',
    'budget',
    'finance',
    'location',
    'vendor',
    'time',
    'accounting',
    'status',
    'workflow',
    'approval',
    'compliance',
    'event',
    'authority',
    'rule',
    'other',
    'attachment',
    'remark'
  ]
  return order.filter((g) => groups.has(g)).map((g) => ({ group: g, fields: groups.get(g)! }))
}

const props = defineProps<{
  table: string
  model: Record<string, unknown>
  fields?: FieldSchema[]
  groupSpan?: Partial<Record<FieldGroup, number>>
  /** 指定分组每行显示的列数（使用 CSS Grid，适用于 5 列等非 24 栅格整除布局） */
  groupColumns?: Partial<Record<FieldGroup, number>>
  /** 流式排布：控件按内容宽度自动换行，缩窄输入框以压低头表高度 */
  flow?: boolean
  /** 覆盖分组标题 */
  groupTitles?: Partial<Record<FieldGroup, string>>
  /** 指定分组内字段分行（每行一组 prop，配合 groupColumns 使用） */
  groupRows?: Partial<Record<FieldGroup, string[][]>>
  /** 分组内嵌面板：outer 为面板外字段，inner 为面板内字段 */
  groupPanels?: Partial<Record<FieldGroup, { outer?: string[]; inner: string[] }>>
  /** 标签高亮显示的字段 prop */
  highlightLabels?: string[]
}>()

function formItemClass(prop: string) {
  const base = props.highlightLabels?.includes(prop) ? 'form-item--highlight-label' : undefined
  const field = (props.fields ?? getSchema(props.table)).find((f) => f.prop === prop)
  const full =
    props.flow && field && (field.type === 'textarea' || (field.span != null && field.span >= 24))
      ? 'form-item--full'
      : undefined
  const compact = field?.controlWidth ? 'form-item--compact' : undefined
  return [base, full, compact].filter(Boolean).join(' ') || undefined
}

function groupPanel(group: FieldGroup) {
  return props.groupPanels?.[group]
}

function panelOuterFields(group: { group: FieldGroup; fields: FieldSchema[] }) {
  const panel = groupPanel(group.group)
  if (!panel) return []
  const innerSet = new Set(panel.inner)
  const outerSet = panel.outer ? new Set(panel.outer) : null
  return group.fields.filter((f) => {
    if (innerSet.has(f.prop)) return false
    if (outerSet) return outerSet.has(f.prop)
    return true
  })
}

function panelInnerFields(group: { group: FieldGroup; fields: FieldSchema[] }) {
  const panel = groupPanel(group.group)
  if (!panel) return []
  const map = new Map(group.fields.map((f) => [f.prop, f]))
  return panel.inner.map((prop) => map.get(prop)).filter((f): f is FieldSchema => !!f)
}

function panelOuterGridStyle(group: FieldGroup) {
  if (props.flow) return undefined
  const cols = groupColumns(group) ?? 2
  return { gridTemplateColumns: `repeat(${cols}, minmax(0, 1fr))` }
}

function panelOuterFieldRows(group: { group: FieldGroup; fields: FieldSchema[] }) {
  const rows = props.groupRows?.[group.group]
  if (!rows?.length) return [] as FieldSchema[][]
  const map = new Map(panelOuterFields(group).map((f) => [f.prop, f]))
  return rows
    .map((row) => row.map((prop) => map.get(prop)).filter((f): f is FieldSchema => !!f))
    .filter((row) => row.length > 0)
}

function groupFieldRows(group: { group: FieldGroup; fields: FieldSchema[] }) {
  const rows = props.groupRows?.[group.group]
  if (!rows?.length) return [] as FieldSchema[][]
  const map = new Map(group.fields.map((f) => [f.prop, f]))
  return rows
    .map((row) => row.map((prop) => map.get(prop)).filter((f): f is FieldSchema => !!f))
    .filter((row) => row.length > 0)
}

function sectionTitle(group: FieldGroup) {
  return props.groupTitles?.[group] ?? groupTitle(group)
}

function groupColumns(group: FieldGroup) {
  return props.groupColumns?.[group]
}

function groupGridStyle(group: FieldGroup) {
  if (props.flow) return undefined
  const cols = groupColumns(group)
  if (!cols) return undefined
  return { gridTemplateColumns: `repeat(${cols}, minmax(0, 1fr))` }
}

/** 按当前行字段数铺列，避免短控件在 6 列栅格里留出大空隙 */
function groupRowGridStyle(group: FieldGroup, rowLen: number) {
  if (props.flow) return undefined
  const cols = Math.max(1, rowLen || groupColumns(group) || 2)
  return { gridTemplateColumns: `repeat(${cols}, minmax(0, 1fr))` }
}

function formGridClass(group: FieldGroup) {
  if (props.flow) return 'form-grid--flow'
  const cols = groupColumns(group)
  return cols && cols >= 4 ? 'form-grid--dense' : undefined
}

function gridItemStyle(field: FieldSchema, group: FieldGroup) {
  const compactVars =
    field.controlWidth != null && field.controlWidth > 0
      ? ({ '--meis-control-width': `${field.controlWidth}px` } as Record<string, string>)
      : undefined
  if (props.flow) {
    if (field.type === 'textarea' || (field.span != null && field.span >= 24)) {
      return { flex: '1 1 100%', width: '100%', maxWidth: '100%', ...compactVars }
    }
    return compactVars
  }
  const cols = groupColumns(group)
  if (!cols) return compactVars
  if (field.span && field.span >= 24) return { gridColumn: '1 / -1', ...compactVars }
  if (field.type === 'textarea') {
    if (field.span && field.span < 24) {
      const spanCols = Math.max(1, Math.floor((cols * field.span) / 24))
      return { gridColumn: `span ${spanCols}`, ...compactVars }
    }
    return { gridColumn: '1 / -1', ...compactVars }
  }
  return compactVars
}

function fieldSpan(field: FieldSchema, group: FieldGroup) {
  if (field.span) return field.span
  if (props.groupSpan?.[group]) return props.groupSpan[group]!
  return 12
}

const groups = computed(() => {
  // 显式传入 fields（含空数组）时不再回退全表，避免主从表「基本信息」为空时整表落成「其他」
  if (props.fields != null) return buildGroups(props.fields)
  return getGroupedFields(props.table)
})
const flatFields = computed(() =>
  props.fields != null ? props.fields : getSchema(props.table).filter((f) => !f.readonly)
)

const schemaHasCycleTrio = computed(() => {
  const schema = props.fields != null ? props.fields : getSchema(props.table)
  const propsSet = new Set(schema.map((f) => f.prop))
  return propsSet.has('cycle_type') && propsSet.has('cycle_value') && propsSet.has('cycle_days')
})

watch(
  () =>
    schemaHasCycleTrio.value
      ? [props.model.cycle_type, props.model.cycle_value] as const
      : null,
  () => {
    if (!schemaHasCycleTrio.value) return
    syncCycleDays(props.model)
  },
  { immediate: true }
)
</script>

<style scoped>
.form-grid-stack {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.form-grid {
  display: grid;
  gap: 4px 16px;
}

.form-grid--tight {
  gap: 2px 8px;
}

.form-grid--tight :deep(.el-form-item) {
  margin-bottom: 4px;
}

.form-grid :deep(.el-form-item) {
  margin-bottom: 12px;
  min-width: 0;
}

.form-grid :deep(.el-form-item__label) {
  width: 128px !important;
  padding-right: 6px;
  white-space: nowrap;
  flex-shrink: 0;
}

.form-grid--dense :deep(.el-form-item) {
  display: flex;
  flex-direction: row;
  align-items: center;
  margin-bottom: 10px;
}

.form-grid--dense :deep(.el-form-item__label) {
  width: auto !important;
  max-width: none;
  min-width: 64px;
  padding: 0 4px 0 0;
  line-height: 1.25;
  white-space: nowrap;
  text-align: right;
  font-size: 12px;
  height: auto !important;
  flex-shrink: 0;
}

.form-grid--dense :deep(.el-form-item__content) {
  margin-left: 0 !important;
  flex: 1;
  min-width: 0;
}

.form-grid :deep(.el-form-item__content) {
  flex: 1;
  min-width: 0;
}

.form-grid :deep(.el-select),
.form-grid :deep(.el-input),
.form-grid :deep(.el-input-number),
.form-grid :deep(.el-date-editor) {
  width: 100%;
}

.form-grid :deep(.form-item--compact .el-select),
.form-grid :deep(.form-item--compact .el-input),
.form-grid :deep(.form-item--compact .el-input-number),
.form-grid :deep(.form-item--compact .el-date-editor),
.form-grid :deep(.form-item--compact .field-readonly-text) {
  width: var(--meis-control-width, 140px) !important;
  max-width: 100%;
}

/* 多列栅格（如报废头表 8 列）控件铺满单元格，避免定宽撑破一行 */
.form-grid--dense :deep(.form-item--compact .el-select),
.form-grid--dense :deep(.form-item--compact .el-input),
.form-grid--dense :deep(.form-item--compact .el-input-number),
.form-grid--dense :deep(.form-item--compact .el-date-editor),
.form-grid--dense :deep(.form-item--compact .field-readonly-text) {
  width: 100% !important;
  max-width: 100% !important;
}

.form-grid--flow {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px 10px;
}

.form-grid--flow :deep(.el-form-item) {
  display: inline-flex;
  flex-direction: row;
  align-items: center;
  margin-bottom: 2px;
  flex: 0 0 auto;
  width: auto;
  min-width: 0;
}

.form-grid--flow :deep(.el-form-item__label) {
  width: auto !important;
  min-width: unset;
  max-width: none;
  padding: 0 4px 0 0;
  font-size: 13px;
  line-height: 32px;
  height: auto !important;
  white-space: nowrap;
  text-align: right;
  flex-shrink: 0;
}

.form-grid--flow :deep(.el-form-item__content) {
  margin-left: 0 !important;
  flex: 0 0 auto;
  min-width: 0;
}

.form-grid--flow :deep(.el-select),
.form-grid--flow :deep(.el-input),
.form-grid--flow :deep(.el-input-number),
.form-grid--flow :deep(.el-date-editor) {
  width: 132px !important;
}

.form-grid--flow :deep(.el-date-editor.el-input),
.form-grid--flow :deep(.el-date-editor .el-input__wrapper) {
  width: 128px !important;
}

.form-grid--flow :deep(.el-date-editor--datetime) {
  width: 168px !important;
}

/* controlWidth 优先于 flow 默认宽度；标签贴控件、整行靠左 */
.form-grid--flow :deep(.form-item--compact .el-select),
.form-grid--flow :deep(.form-item--compact .el-input),
.form-grid--flow :deep(.form-item--compact .el-input-number),
.form-grid--flow :deep(.form-item--compact .el-date-editor),
.form-grid--flow :deep(.form-item--compact .el-date-editor.el-input),
.form-grid--flow :deep(.form-item--compact .field-readonly-text) {
  width: var(--meis-control-width, 132px) !important;
  max-width: 100%;
}

.form-grid--flow :deep(.el-form-item__label) {
  padding-right: 2px;
}

.form-grid--flow :deep(.field-readonly-text) {
  display: inline-block;
  max-width: 148px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  line-height: 32px;
  vertical-align: middle;
}

.form-grid--flow :deep(.form-item--full) {
  flex: 1 1 100%;
  width: 100%;
  max-width: 100%;
}

.form-grid--flow :deep(.form-item--full .el-textarea),
.form-grid--flow :deep(.form-item--full .el-input),
.form-grid--flow :deep(.form-item--full .el-select) {
  width: 100% !important;
  max-width: 100%;
}

.form-group-panel {
  margin-top: 4px;
  padding: 12px 16px 4px;
  background: var(--meis-surface-muted);
  border: 1px solid var(--meis-border-light);
  border-radius: var(--meis-card-radius);
}

.form-group-panel__row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-start;
  gap: 4px 20px;
}

.form-group-panel__row :deep(.el-form-item) {
  margin-bottom: 8px;
  flex: 0 0 auto;
  width: auto;
}

.form-group-panel__row :deep(.el-form-item__label) {
  width: auto !important;
  padding-right: 4px;
  white-space: nowrap;
  flex-shrink: 0;
}

.form-group-panel__row :deep(.el-form-item__content) {
  flex: 0 0 auto;
}

.form-group-panel__item {
  margin-bottom: 0;
}

:deep(.form-item--highlight-label .el-form-item__label) {
  color: #d03030 !important;
}
</style>
