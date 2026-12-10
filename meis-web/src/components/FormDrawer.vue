<template>
  <AppModal
    :model-value="modelValue"
    :title="title"
    :size="size"
    :placement="placement"
    :variant="variant"
    @update:model-value="$emit('update:modelValue', $event)"
  >
    <template #header-actions>
      <slot name="header-actions" />
    </template>
    <slot />
    <template #footer>
      <div class="form-drawer-footer">
        <slot name="footer-before" />
        <el-button
          :icon="showSave ? Close : CircleClose"
          class="form-drawer-btn--danger-plain"
          @click="$emit('update:modelValue', false)"
        >
          {{ showSave ? '取消' : '关闭' }}
        </el-button>
        <el-button v-if="showSave" type="primary" :icon="Check" @click="$emit('save')">保存</el-button>
        <slot name="footer-after" />
      </div>
    </template>
  </AppModal>
</template>

<script setup lang="ts">
import { Check, CircleClose, Close } from '@element-plus/icons-vue'
import AppModal from './AppModal.vue'

withDefaults(
  defineProps<{
    modelValue: boolean
    title: string
    size?: 'sm' | 'md' | 'lg' | 'xl'
    placement?: 'center' | 'right'
    showSave?: boolean
    variant?: 'default' | 'report'
  }>(),
  { size: 'md', placement: 'center', showSave: true, variant: 'report' }
)

defineEmits<{ 'update:modelValue': [v: boolean]; save: [] }>()
</script>

<style scoped>
.form-drawer-footer {
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 12px;
  width: 100%;
}

/* 取消/关闭：默认红字；悬停整钮红底白字 */
.form-drawer-btn--danger-plain {
  --el-button-text-color: #f56c6c;
  --el-button-border-color: #f56c6c;
  --el-button-bg-color: #fff;
  --el-button-hover-text-color: #fff;
  --el-button-hover-bg-color: #f56c6c;
  --el-button-hover-border-color: #f56c6c;
  --el-button-active-text-color: #fff;
  --el-button-active-bg-color: #dd6161;
  --el-button-active-border-color: #dd6161;
  color: #f56c6c !important;
  border-color: #f56c6c !important;
  background: #fff !important;
}

.form-drawer-btn--danger-plain:hover,
.form-drawer-btn--danger-plain:focus {
  color: #fff !important;
  background: #f56c6c !important;
  border-color: #f56c6c !important;
}
</style>
