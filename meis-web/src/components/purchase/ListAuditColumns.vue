<template>
  <el-table-column label="发生方式" width="80">
    <template #default="{ row }">
      {{ resolveCodedLabel({ dictType: 'record_mode', value: row.record_mode || 'realtime' }) }}
    </template>
  </el-table-column>
  <el-table-column label="操作人" width="90" show-overflow-tooltip>
    <template #default="{ row }">{{ row.operate_by_name || row.updated_by_name || row.created_by_name || '—' }}</template>
  </el-table-column>
  <el-table-column label="操作时间" min-width="150">
    <template #default="{ row }">{{ formatDisplayDateTime(row.operate_at || row.updated_at || row.created_at) }}</template>
  </el-table-column>
  <el-table-column label="操作途径" width="90">
    <template #default="{ row }">
      {{ resolveCodedLabel({ dictType: 'execution_channel', value: row.operate_channel || row.update_channel || row.create_channel }) }}
    </template>
  </el-table-column>
  <el-table-column label="制单人" width="90" show-overflow-tooltip>
    <template #default="{ row }">{{ row.created_by_name || '—' }}</template>
  </el-table-column>
</template>

<script setup lang="ts">
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'
import { formatDisplayDateTime } from '@/utils/datetime'
</script>
