<template>
  <div class="finance-sync-page">
    <el-card shadow="never" class="toolbar-card">
      <div class="hdr">
        <span>财务同步建档（软件壳）</span>
        <el-tag type="info" size="small">冲突策略默认：已有编码跳过</el-tag>
      </div>
      <p class="hint">
        真院方接口未接前可用 Mock 拉取联调；关闭入口见系统配置
        <code>feature.fin_sync.enabled</code>。
      </p>
      <div class="actions">
        <el-button :loading="acting === 'preview'" @click="run(true)">Mock 预览</el-button>
        <el-button type="primary" :loading="acting === 'pull'" @click="run(false)">Mock 拉取执行</el-button>
        <el-button :loading="loading" @click="load">刷新批次</el-button>
      </div>
    </el-card>

    <el-table v-loading="loading" :data="rows" size="small" stripe @row-click="openDetail">
      <el-table-column prop="batch_no" label="批次号" min-width="140" />
      <el-table-column prop="source_system" label="来源" width="90" />
      <el-table-column prop="status" label="状态" width="100">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'fin_sync_status', value: row.status }) }}
        </template>
      </el-table-column>
      <el-table-column prop="conflict_policy" label="冲突策略" min-width="120">
        <template #default="{ row }">
          {{ resolveCodedLabel({ dictType: 'fin_sync_conflict_policy', value: row.conflict_policy }) }}
        </template>
      </el-table-column>
      <el-table-column prop="total_count" label="总数" width="70" />
      <el-table-column prop="created_count" label="新建" width="70" />
      <el-table-column prop="skipped_count" label="跳过" width="70" />
      <el-table-column prop="conflict_count" label="冲突" width="70" />
      <el-table-column prop="created_at" label="时间" min-width="150" />
    </el-table>

    <AppModal v-model="detailVisible" title="同步批次明细" size="lg">
      <el-descriptions v-if="detail" :column="2" border size="small">
        <el-descriptions-item label="批次">{{ detail.batch_no }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          {{ resolveCodedLabel({ dictType: 'fin_sync_status', value: detail.status }) }}
        </el-descriptions-item>
        <el-descriptions-item label="策略">
          {{ resolveCodedLabel({ dictType: 'fin_sync_conflict_policy', value: detail.conflict_policy }) }}
        </el-descriptions-item>
        <el-descriptions-item label="备注">{{ detail.remark || '—' }}</el-descriptions-item>
      </el-descriptions>
      <el-table :data="(detail?.items as Record<string, unknown>[]) || []" size="small" class="mt" max-height="360">
        <el-table-column prop="device_code" label="编码" min-width="120" />
        <el-table-column prop="device_name" label="名称" min-width="140" />
        <el-table-column prop="action" label="动作" width="100">
          <template #default="{ row }">
            {{ resolveCodedLabel({ dictType: 'fin_sync_action', value: row.action }) }}
          </template>
        </el-table-column>
        <el-table-column prop="conflict_reason" label="说明" min-width="160" show-overflow-tooltip />
      </el-table>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const loading = ref(false)
const acting = ref<'preview' | 'pull' | null>(null)
const rows = ref<Record<string, unknown>[]>([])
const detailVisible = ref(false)
const detail = ref<Record<string, unknown> | null>(null)

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/asset/finance-sync/page', { params: { page: 1, size: 50 } })
    rows.value = data.data?.records ?? []
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

async function run(dryRun: boolean) {
  try {
    await ElMessageBox.confirm(
      dryRun ? '仅预览动作，不新建台账。继续？' : '将按 skip_existing 新建不存在的设备台账。继续？',
      dryRun ? 'Mock 预览' : 'Mock 执行',
      { type: dryRun ? 'info' : 'warning' }
    )
  } catch {
    return
  }
  acting.value = dryRun ? 'preview' : 'pull'
  try {
    const url = dryRun ? '/asset/finance-sync/pull-mock/preview' : '/asset/finance-sync/pull-mock'
    const { data } = await http.post(url, { client: 'web' })
    ElMessage.success(dryRun ? '预览完成' : '执行完成')
    detail.value = data.data
    detailVisible.value = true
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '操作失败')
  } finally {
    acting.value = null
  }
}

async function openDetail(row: Record<string, unknown>) {
  try {
    const { data } = await http.get(`/asset/finance-sync/${row.id}`)
    detail.value = data.data
    detailVisible.value = true
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载明细失败')
  }
}

onMounted(load)
</script>

<style scoped>
.finance-sync-page {
  padding: 12px;
}
.toolbar-card {
  margin-bottom: 12px;
}
.hdr {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 6px;
  font-weight: 600;
}
.hint {
  margin: 0 0 12px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.5;
}
.actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.mt {
  margin-top: 12px;
}
</style>
