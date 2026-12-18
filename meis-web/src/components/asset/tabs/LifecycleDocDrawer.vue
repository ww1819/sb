<template>
  <AppModal v-model="visible" :title="title" size="xl">
    <div v-loading="loading" class="lc-doc">
      <template v-if="detail">
        <div class="lc-doc__section">
          <div class="lc-doc__section-title">基本信息</div>
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item
              v-for="f in fields"
              :key="f.prop"
              :label="f.label"
            >
              <StatusTag
                v-if="f.dictType && cell(f.prop) != null && cell(f.prop) !== ''"
                :value="cell(f.prop)"
                :prop="f.prop"
                :dict-type="f.dictType"
              />
              <template v-else>{{ formatCell(f.prop, cell(f.prop)) }}</template>
            </el-descriptions-item>
          </el-descriptions>
        </div>

        <div v-for="block in tableBlocks" :key="block.key" class="lc-doc__section">
          <div class="lc-doc__section-title">{{ block.title }}</div>
          <el-table :data="block.rows" border size="small" empty-text="暂无明细">
            <el-table-column
              v-for="col in block.columns"
              :key="col.prop"
              :prop="col.prop"
              :label="col.label"
              :min-width="col.minWidth || 110"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                <StatusTag
                  v-if="col.dictType && row[col.prop] != null && row[col.prop] !== ''"
                  :value="row[col.prop]"
                  :prop="col.prop"
                  :dict-type="col.dictType"
                />
                <template v-else>{{ formatCell(col.prop, row[col.prop]) }}</template>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <div v-if="fileEntityType && entityId" class="lc-doc__section">
          <div class="lc-doc__section-title">过程附件</div>
          <BizDocFilesPanel
            :entity-type="fileEntityType"
            :entity-id="entityId"
            :biz-no="bizNo"
            readonly
          />
        </div>

        <div v-if="auditEntityType && entityId" class="lc-doc__section">
          <div class="lc-doc__section-title">{{ auditTitle }}</div>
          <BizManualAuditPanel
            :entity-type="auditEntityType"
            :entity-id="entityId"
            :biz-no="bizNo"
            readonly
            :header-only="auditHeaderOnly"
            :show-complete-audit="false"
          />
        </div>
      </template>
      <PageEmpty v-else-if="!loading" description="暂无单据详情" :image-size="64" />
    </div>
    <template #footer>
      <el-button type="primary" @click="visible = false">关闭</el-button>
    </template>
  </AppModal>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import PageEmpty from '@/components/table/PageEmpty.vue'
import StatusTag from '@/components/table/StatusTag.vue'
import BizDocFilesPanel from '@/components/biz/BizDocFilesPanel.vue'
import BizManualAuditPanel from '@/components/biz/BizManualAuditPanel.vue'
import { formatDisplayDate, formatDisplayDateTime } from '@/utils/datetime'

export type FieldDef = { prop: string; label: string; dictType?: string }
export type ColDef = { prop: string; label: string; dictType?: string; minWidth?: number }

export type DrillConfig = {
  title: string
  /** 主详情 URL，{id} 占位 */
  url: string
  fields: FieldDef[]
  /** 明细块：从 detail 上取数组 */
  tables?: { key: string; title: string; columns: ColDef[] }[]
  fileEntityType?: string
  auditEntityType?: string
  auditTitle?: string
  auditHeaderOnly?: boolean
  /** bidding：走专用 detail 接口 */
  kind?: 'default' | 'bidding'
}

const props = defineProps<{
  modelValue: boolean
  refTable: string
  refId: string
  bizNo?: string
  config: DrillConfig | null
}>()

const emit = defineEmits<{ 'update:modelValue': [boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const loading = ref(false)
const detail = ref<Record<string, unknown> | null>(null)

const title = computed(() => {
  const t = props.config?.title || '单据'
  return props.bizNo ? `${t} ${props.bizNo}` : t
})

const fields = computed(() => props.config?.fields ?? [])
const entityId = computed(() => {
  if (!detail.value) return props.refId
  const id = detail.value.id
  return id != null && String(id) !== '' ? String(id) : props.refId
})
const bizNo = computed(() => props.bizNo || '')
const fileEntityType = computed(() => props.config?.fileEntityType)
const auditEntityType = computed(() => props.config?.auditEntityType)
const auditTitle = computed(() => props.config?.auditTitle || '审核进程')
const auditHeaderOnly = computed(() => !!props.config?.auditHeaderOnly)

const tableBlocks = computed(() => {
  const cfg = props.config
  const d = detail.value
  if (!cfg?.tables || !d) return []
  return cfg.tables
    .map((t) => ({
      key: t.key,
      title: t.title,
      columns: t.columns,
      rows: Array.isArray(d[t.key]) ? (d[t.key] as Record<string, unknown>[]) : []
    }))
    .filter((b) => b.rows.length > 0 || ['items', 'devices', 'payments', 'suppliers', 'members'].includes(b.key))
})

function cell(prop: string) {
  return detail.value?.[prop]
}

function formatCell(prop: string, value: unknown) {
  if (value == null || value === '') return '—'
  if (typeof value === 'boolean') return value ? '是' : '否'
  const p = prop.toLowerCase()
  if (p.endsWith('_at') || p.endsWith('_time') || p === 'report_time' || p === 'effective_from' || p === 'effective_to') return formatDisplayDateTime(value)
  if (p.endsWith('_date') || p === 'loan_start' || p === 'loan_end') return formatDisplayDate(value)
  return String(value)
}

async function load() {
  if (!props.config || !props.refId) {
    detail.value = null
    return
  }
  loading.value = true
  detail.value = null
  try {
    let url = props.config.url.split('{id}').join(props.refId)
    if (props.config.kind === 'bidding') {
      url = `/purchase/bidding/approved-items/${props.refId}/detail`
    }
    const { data } = await http.get(url)
    const payload = (data.data as Record<string, unknown>) ?? null
    detail.value = payload
    if (!payload || !Object.keys(payload).length) {
      ElMessage.warning('未找到单据详情')
    }
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载单据失败')
  } finally {
    loading.value = false
  }
}

watch(
  () => [props.modelValue, props.refTable, props.refId] as const,
  ([open]) => {
    if (open) void load()
  }
)
</script>

<style scoped>
.lc-doc {
  min-height: 120px;
  max-height: min(72vh, 720px);
  overflow: auto;
  padding-right: 4px;
}
.lc-doc__section {
  margin-bottom: 16px;
}
.lc-doc__section-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  margin-bottom: 8px;
}
</style>
