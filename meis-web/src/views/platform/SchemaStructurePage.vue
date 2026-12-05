<template>
  <SystemPageCard
    title="库结构补全"
    subtitle="比对后端结构版本与各租户 applied_version；不一致时启动会自动补齐。亦可在此手工执行（仅平台管理员）"
  >
    <template #actions>
      <el-button :loading="loading" @click="load">刷新状态</el-button>
      <el-button type="primary" :loading="running" :disabled="manualRunning" @click="runEnsure(false)">
        按版本补全
      </el-button>
      <el-button type="warning" :loading="running" :disabled="manualRunning" @click="runEnsure(true)">
        强制全量补全
      </el-button>
    </template>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="hint"
      title="按版本补全：仅处理 applied ≠ 后端版本的租户。强制全量：忽略版本一致也会重跑结构脚本，远程库可能需数分钟，建议低峰操作。"
    />

    <div class="summary" v-if="backendVersion">
      <el-tag type="primary" effect="plain">后端结构版本 {{ backendVersion }}</el-tag>
      <el-tag :type="manualRunning ? 'danger' : 'info'" effect="plain">
        {{ manualRunning ? '任务执行中' : '空闲' }}
      </el-tag>
      <el-tag type="success" effect="plain">已对齐 {{ currentCount }}</el-tag>
      <el-tag type="warning" effect="plain">需补齐 {{ needCount }}</el-tag>
    </div>

    <el-table
      :data="tenants"
      border
      stripe
      class="system-table"
      :height="tableHeight"
      v-loading="loading"
    >
      <el-table-column prop="tenantCode" label="租户编码" width="140" />
      <el-table-column prop="schemaName" label="Schema" min-width="160" />
      <el-table-column prop="backendVersion" label="后端版本" width="110" />
      <el-table-column prop="appliedVersion" label="库内 applied" width="120">
        <template #default="{ row }">{{ row.appliedVersion || '（无）' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="120">
        <template #default="{ row }">
          <el-tag :type="row.current ? 'success' : 'warning'" size="small">
            {{ row.current ? '一致' : '需补齐' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button
            link
            type="primary"
            :disabled="running || manualRunning"
            @click="runEnsure(true, row.schemaName)"
          >
            强制补全
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="result-box" v-if="lastResultText">
      <div class="result-title">最近执行结果</div>
      <pre class="result-pre">{{ lastResultText }}</pre>
    </div>
  </SystemPageCard>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'

type TenantRow = {
  tenantCode?: string
  schemaName?: string
  backendVersion?: string
  appliedVersion?: string | null
  current?: boolean
  needsEnsure?: boolean
}

const tableHeight = useSystemTableHeight(360)
const loading = ref(false)
const running = ref(false)
const backendVersion = ref('')
const manualRunning = ref(false)
const tenants = ref<TenantRow[]>([])
const lastManual = ref<Record<string, unknown> | null>(null)

const currentCount = computed(() => tenants.value.filter((t) => t.current).length)
const needCount = computed(() => tenants.value.filter((t) => !t.current).length)

const lastResultText = computed(() => {
  const r = lastManual.value
  if (!r) return ''
  try {
    return JSON.stringify(r, null, 2)
  } catch {
    return String(r)
  }
})

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/tenant/schema-structure/status')
    if (data?.code !== 0) {
      ElMessage.error(data?.message || '加载失败')
      return
    }
    const payload = data?.data ?? {}
    backendVersion.value = String(payload.backendVersion ?? '')
    manualRunning.value = Boolean(payload.manualRunning)
    tenants.value = Array.isArray(payload.tenants) ? payload.tenants : []
    if (payload.lastManual && typeof payload.lastManual === 'object') {
      lastManual.value = payload.lastManual as Record<string, unknown>
    }
  } catch (e: unknown) {
    const msg =
      e && typeof e === 'object' && 'response' in e
        ? (e as { response?: { data?: { message?: string } } }).response?.data?.message
        : undefined
    ElMessage.error(msg || '加载结构版本失败（需平台管理员登录）')
  } finally {
    loading.value = false
  }
}

async function runEnsure(force: boolean, schema?: string) {
  const tip = force
    ? schema
      ? `将强制全量补全租户 schema「${schema}」，可能耗时数分钟。确认继续？`
      : '将强制全量补全所有活跃租户结构（忽略版本一致），远程库可能耗时数分钟。确认继续？'
    : '将仅为版本不一致的租户执行结构补全。确认继续？'
  try {
    await ElMessageBox.confirm(tip, '库结构补全', { type: force ? 'warning' : 'info' })
  } catch {
    return
  }
  running.value = true
  try {
    const body: Record<string, unknown> = { force }
    if (schema) body.schema = schema
    // 远程全量可达数分钟，单独加长超时
    const { data } = await http.post('/tenant/schema-structure/ensure', body, { timeout: 600000 })
    if (data?.code !== 0) {
      ElMessage.error(data?.message || '执行失败')
      if (data?.data) lastManual.value = data.data
      await load()
      return
    }
    lastManual.value = (data?.data as Record<string, unknown>) || null
    ElMessage.success(data?.message || data?.data?.message || '结构补全完成')
    await load()
  } catch (e: unknown) {
    const msg =
      e && typeof e === 'object' && 'response' in e
        ? (e as { response?: { data?: { message?: string } } }).response?.data?.message
        : undefined
    ElMessage.error(msg || '结构补全请求失败')
    await load()
  } finally {
    running.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.hint {
  margin-bottom: 14px;
}
.summary {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
}
.result-box {
  margin-top: 16px;
}
.result-title {
  font-size: 13px;
  color: var(--meis-text-secondary, #909399);
  margin-bottom: 8px;
}
.result-pre {
  margin: 0;
  padding: 12px;
  background: #f5f7fa;
  border-radius: 6px;
  font-size: 12px;
  line-height: 1.5;
  max-height: 240px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
