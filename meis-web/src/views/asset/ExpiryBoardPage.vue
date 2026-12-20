<template>
  <div class="expiry-board">
    <el-form inline class="filter-bar">
      <el-form-item label="范围">
        <el-select v-model="kind" style="width: 140px" @change="load">
          <el-option label="全部" value="all" />
          <el-option label="证照" value="license" />
          <el-option label="培训授权" value="training" />
        </el-select>
      </el-form-item>
      <el-form-item label="到期窗口">
        <el-select v-model="days" style="width: 140px" @change="load">
          <el-option label="30 天内（含已过期）" :value="30" />
          <el-option label="60 天内（含已过期）" :value="60" />
          <el-option label="90 天内（含已过期）" :value="90" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="load">查询</el-button>
      </el-form-item>
    </el-form>
    <el-row :gutter="12" class="summary-row">
      <el-col :span="8"><el-statistic title="到期合计" :value="board.total_count ?? 0" /></el-col>
      <el-col :span="8"><el-statistic title="证照" :value="board.license_count ?? 0" /></el-col>
      <el-col :span="8"><el-statistic title="培训授权" :value="board.training_count ?? 0" /></el-col>
    </el-row>
    <el-tabs v-model="activeTab">
      <el-tab-pane label="证照到期" name="license">
        <el-table :data="board.licenses ?? []" stripe border>
          <el-table-column prop="device_code" label="资产编码" width="130" />
          <el-table-column prop="device_name" label="资产名称" min-width="140" />
          <el-table-column label="证照类型" width="140">
            <template #default="{ row }">{{ licenseTypeLabel(row.license_type) }}</template>
          </el-table-column>
          <el-table-column prop="license_no" label="证号" min-width="130" />
          <el-table-column label="有效期至" width="120">
            <template #default="{ row }">{{ formatDisplayDate(row.expiry_date) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">{{ dueLabel(row.due_status) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
      <el-tab-pane label="培训授权到期" name="training">
        <el-table :data="board.trainings ?? []" stripe border>
          <el-table-column prop="device_code" label="资产编码" width="130" />
          <el-table-column prop="device_name" label="资产名称" min-width="140" />
          <el-table-column prop="user_name" label="人员" width="100" />
          <el-table-column prop="cert_name" label="证书名称" min-width="140" />
          <el-table-column label="有效期至" width="120">
            <template #default="{ row }">{{ formatDisplayDate(row.expiry_date) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">{{ dueLabel(row.due_status) }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import http from '@/api/http'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { formatDisplayDate } from '@/utils/datetime'

type Board = {
  total_count?: number
  license_count?: number
  training_count?: number
  licenses?: Record<string, unknown>[]
  trainings?: Record<string, unknown>[]
}

const kind = ref('all')
const days = ref(30)
const activeTab = ref('license')
const board = ref<Board>({})

function licenseTypeLabel(v: unknown) {
  return resolveCodedLabel({ dictType: 'device_license_type', value: v })
}
function dueLabel(v: unknown) {
  return v === 'expired' ? '已过期' : '即将到期'
}

async function load() {
  const { data } = await http.get('/asset/expiry-board', {
    params: { days: days.value, kind: kind.value === 'all' ? undefined : kind.value }
  })
  board.value = data.data ?? {}
}

onMounted(load)
</script>

<style scoped>
.expiry-board {
  height: 100%;
  overflow: auto;
}
.filter-bar {
  margin-bottom: 8px;
}
.summary-row {
  margin-bottom: 12px;
}
</style>
