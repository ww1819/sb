<template>
  <RepairDevicePickerField
    v-if="field.widget === 'repairDevicePicker'"
    :model-value="props.model ?? {}"
    :disabled="field.readonly"
    @update:model-value="onPickerModel"
  />
  <AssetDevicePickerField
    v-else-if="field.widget === 'devicePicker'"
    :model-value="props.model ?? {}"
    :disabled="field.readonly"
    @update:model-value="onPickerModel"
  />
  <PowerStationPickerField
    v-else-if="field.widget === 'stationPicker'"
    :model-value="props.model ?? {}"
    :disabled="field.readonly"
    @update:model-value="onPickerModel"
  />
  <RefSelect
    v-else-if="field.linkTable"
    v-model="model"
    :link-table="field.linkTable"
    :value-key="field.linkValueKey"
    :hide-code="field.linkHideCode"
    :fallback-label="linkFallbackLabel"
    :placeholder="field.placeholder || '请选择' + field.label"
    :disabled="field.readonly"
    :exclude-values="linkExcludeValues"
    :control-style="controlStyle"
    :allow-create="!!field.linkAllowCreate"
  />
  <el-switch
    v-else-if="field.type === 'boolean'"
    v-model="model"
    :disabled="field.readonly"
  />
  <FileUploadField
    v-else-if="field.type === 'file'"
    v-model="fileModel"
    :placeholder="field.label"
    :disabled="field.readonly"
  />
  <ImageListField
    v-else-if="field.type === 'imageList'"
    v-model="imageListModel"
    :disabled="field.readonly"
    :max="field.maxCount ?? 3"
  />
  <span v-else-if="field.readonly && field.dictType" class="field-readonly-text">{{ dictDisplay }}</span>
  <component
    v-else
    :is="inputComponent"
    v-model="model"
    v-bind="attrs"
    :disabled="field.readonly && !useNativeReadonly"
    :readonly="field.readonly && useNativeReadonly"
  >
    <template v-if="useDictSelect && options.length">
      <el-option v-for="o in options" :key="o.value" :label="o.label" :value="o.value" />
    </template>
  </component>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import type { FieldSchema } from '@/config/pageSchemas'
import { useDict } from '@/composables/useDict'
import http from '@/api/http'
import { refSelectConfig } from '@/config/refSelectConfig'
import RefSelect from '@/components/form/RefSelect.vue'
import FileUploadField from '@/components/form/FileUploadField.vue'
import ImageListField from '@/components/form/ImageListField.vue'
import RepairDevicePickerField from '@/components/repair/RepairDevicePickerField.vue'
import AssetDevicePickerField from '@/components/form/AssetDevicePickerField.vue'
import PowerStationPickerField from '@/components/form/PowerStationPickerField.vue'
import { DATE_FMT, DATETIME_FMT } from '@/utils/datetime'

const props = defineProps<{ field: FieldSchema; modelValue: unknown; model?: Record<string, unknown> }>()
const emit = defineEmits<{ 'update:modelValue': [v: unknown] }>()
const { loadDict, resolveLabel } = useDict()
const options = ref<{ label: string; value: string }[]>([])

const model = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

function detailUrlOf(linkTable: string, id: string): string | null {
  const meta = refSelectConfig[linkTable]
  if (!meta?.url) return null
  const base = meta.url.replace(/\/list\/?$/, '').replace(/\/options\/?$/, '')
  return `${base}/${id}`
}

async function applyFillFromLink(id: string) {
  const map = props.field.fillFromLink
  const linkTable = props.field.linkTable
  if (!map || !linkTable || !props.model) return
  const url = detailUrlOf(linkTable, id)
  if (!url) return
  try {
    const { data } = await http.get(url)
    const row = (data?.data ?? null) as Record<string, unknown> | null
    if (!row || typeof row !== 'object') return
    for (const [formKey, srcKey] of Object.entries(map)) {
      if (!formKey || !srcKey) continue
      if (Object.prototype.hasOwnProperty.call(row, srcKey)) {
        props.model[formKey] = row[srcKey]
      }
    }
  } catch {
    /* 回填失败不阻断选择 */
  }
}

watch(
  () => props.modelValue,
  (v, oldV) => {
    if (!props.field.fillFromLink || !props.field.linkTable) return
    const next = v == null || v === '' ? '' : String(v)
    const prev = oldV == null || oldV === '' ? '' : String(oldV)
    if (!next || next === prev) return
    if (!/^[0-9a-fA-F-]{36}$/.test(next)) return
    void applyFillFromLink(next)
  }
)

/** 自引用上级字段编辑时排除自身，避免选成自己的上级 */
const linkExcludeValues = computed(() => {
  if (!props.field.linkTable || props.field.prop !== 'parent_id') return []
  const id = props.model?.id
  return id != null && id !== '' ? [String(id)] : []
})

/** 详情带回的名称快照，供下拉在选项未加载/未命中时回显（强业务可拼编码） */
const linkFallbackLabel = computed(() => {
  if (!props.field.linkTable || !props.model) return ''
  const prop = props.field.prop
  if (!prop.endsWith('_id')) return ''
  const nameKey = prop.slice(0, -3) + '_name'
  const codeKey = prop.slice(0, -3) + '_code'
  const name = props.model[nameKey]
  const code = props.model[codeKey]
  const nameStr = name != null && String(name).trim() !== '' ? String(name).trim() : ''
  if (!nameStr) return ''
  if (props.field.linkHideCode) return nameStr
  const codeStr = code != null && String(code).trim() !== '' ? String(code).trim() : ''
  const meta = refSelectConfig[props.field.linkTable]
  if (meta?.showCode !== false && codeStr) return `${codeStr} ${nameStr}`
  return nameStr
})

function onPickerModel(v: Record<string, unknown>) {
  if (!props.model) return
  Object.assign(props.model, v)
}

const fileModel = computed({
  get: () => (props.modelValue == null ? '' : String(props.modelValue)),
  set: (v) => emit('update:modelValue', v)
})

const imageListModel = computed({
  get: () => {
    const v = props.modelValue
    if (Array.isArray(v)) return v.map(String)
    return [] as string[]
  },
  set: (v: string[]) => emit('update:modelValue', v)
})

const useDictSelect = computed(() => !!props.field.dictType && !props.field.readonly)

const dictDisplay = computed(() => {
  const raw = props.modelValue
  if (raw == null || raw === '') return '—'
  const hit = options.value.find((o) => String(o.value) === String(raw))
  if (hit?.label) return hit.label
  return resolveLabel(props.field.dictType, raw, props.field.prop)
})

const useNativeReadonly = computed(() => {
  if (props.field.dictType || props.field.type === 'select') return false
  if (props.field.type === 'number' || props.field.type === 'date' || props.field.type === 'datetime') return false
  return true
})

const inputComponent = computed(() => {
  if (props.field.dictType) return 'el-select'
  if (props.field.type === 'textarea') return 'el-input'
  if (props.field.type === 'select') return 'el-select'
  if (props.field.type === 'number') return 'el-input-number'
  if (props.field.type === 'date') return 'el-date-picker'
  if (props.field.type === 'datetime') return 'el-date-picker'
  return 'el-input'
})

const controlStyle = computed(() => {
  const w = props.field.controlWidth
  return w != null && w > 0 ? `width:${w}px;max-width:100%` : 'width:100%'
})

const attrs = computed(() => {
  const base: Record<string, unknown> = {}
  if (props.field.placeholder) base.placeholder = props.field.placeholder
  const style = controlStyle.value
  if (props.field.type === 'textarea') {
    return { ...base, type: 'textarea', rows: props.field.rows ?? 3, style }
  }
  if (props.field.type === 'date') {
    return { ...base, type: 'date', valueFormat: DATE_FMT, format: DATE_FMT, style }
  }
  if (props.field.type === 'datetime') {
    return {
      ...base,
      type: 'datetime',
      valueFormat: DATETIME_FMT,
      format: DATETIME_FMT,
      style
    }
  }
  if (props.field.type === 'number') {
    return { ...base, controls: false, style }
  }
  if (props.field.dictType) return { ...base, clearable: true, style }
  return { ...base, style }
})

onMounted(async () => {
  if (props.field.dictType) options.value = await loadDict(props.field.dictType)
})
</script>

<style scoped>
.field-readonly-text {
  display: inline-block;
  min-height: 24px;
  line-height: 24px;
  color: var(--el-text-color-regular);
  word-break: break-all;
}
</style>
