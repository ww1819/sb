<template>
  <el-select
    v-model="model"
    filterable
    clearable
    teleported
    :multiple="multiple"
    :collapse-tags="multiple"
    :collapse-tags-tooltip="multiple"
    :disabled="disabled"
    :placeholder="placeholder"
    :loading="loading"
    :allow-create="allowCreate"
    :default-first-option="allowCreate"
    :no-data-text="loading ? '加载中…' : '暂无用户'"
    popper-class="meis-ref-select-popper"
    :style="selectStyle"
    @visible-change="onOpen"
  >
    <el-option v-for="o in options" :key="o.value" :label="o.label" :value="o.value" />
  </el-select>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import http from '@/api/http'
import { refSelectConfig } from '@/config/refSelectConfig'
import { formatRefRowLabel } from '@/utils/refLabel'

const props = withDefaults(
  defineProps<{
    modelValue: unknown
    linkTable: string
    placeholder?: string
    disabled?: boolean
    multiple?: boolean
    /** 覆盖默认 width:100%，如「width:140px;max-width:100%」 */
    controlStyle?: string
    /** 覆盖 refSelectConfig.valueKey（如 parent_code 用 category_code） */
    valueKey?: string
    /** 强制只显示名称，不拼编码 */
    hideCode?: boolean
    /** 当前值不在选项中时的回显文案（如详情带回的 *_name） */
    fallbackLabel?: string
    /** 不出现在选项中的值（如编辑时排除自身及子孙，避免成环） */
    excludeValues?: string[]
    /** 产品定稿允许时，可录入列表中没有的名称（约定包 §5.25） */
    allowCreate?: boolean
  }>(),
  { multiple: false, excludeValues: () => [], hideCode: false, fallbackLabel: '', controlStyle: '', allowCreate: false }
)
const emit = defineEmits<{ 'update:modelValue': [v: unknown] }>()

const selectStyle = computed(() => props.controlStyle?.trim() || 'width: 100%')

const loading = ref(false)
const allOptions = ref<{ label: string; value: string }[]>([])
const loaded = ref(false)

const options = computed(() => {
  const ban = new Set((props.excludeValues ?? []).map(String).filter(Boolean))
  let list = allOptions.value
  if (ban.size) list = list.filter((o) => !ban.has(o.value))
  const cur = props.modelValue == null || props.modelValue === '' ? '' : String(props.modelValue)
  const label = (props.fallbackLabel ?? '').trim()
  if (cur && !list.some((o) => o.value === cur)) {
    return [{ value: cur, label: label || cur }, ...list]
  }
  return list
})

const model = computed({
  get: () => {
    if (props.modelValue == null || props.modelValue === '') return props.multiple ? [] : null
    if (props.multiple && Array.isArray(props.modelValue)) return props.modelValue.map(String)
    return String(props.modelValue)
  },
  // 清空时统一为 null，便于后端 UUID 列落库为一级（无上级）
  set: (v) => emit('update:modelValue', v === undefined || v === '' ? null : v)
})

async function load() {
  const meta = refSelectConfig[props.linkTable]
  if (!meta) return
  loading.value = true
  try {
    const { data } = await http.get(meta.url, { params: { limit: 500, size: 500, page: 1 } })
    const raw = data.data?.records ?? data.data ?? []
    const rows = Array.isArray(raw) ? raw : []
    const vk = props.valueKey || meta.valueKey || 'id'
    const hideCode = props.hideCode || meta.showCode === false
    allOptions.value = rows
      .filter((r: Record<string, unknown>) => r && r[vk] != null && String(r[vk]) !== '')
      .map((r: Record<string, unknown>) => ({
        label: formatRefRowLabel(r, meta, hideCode),
        value: String(r[vk])
      }))
    loaded.value = true
  } catch {
    allOptions.value = []
    loaded.value = false
  } finally {
    loading.value = false
  }
}

function onOpen(visible: boolean) {
  if (visible && !loaded.value) void load()
}

onMounted(() => {
  void load()
})

watch(
  () => props.modelValue,
  (v) => {
    if (v != null && v !== '' && !(Array.isArray(v) && v.length === 0) && !loaded.value) void load()
  }
)
</script>
