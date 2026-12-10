<template>
  <div class="page-filter-bar">
    <div v-if="showFilterFields" class="filter-fields">
      <slot name="prepend" />
      <slot v-if="!hideKeyword" name="keyword">
        <el-input
          :model-value="keyword"
          :placeholder="placeholder"
          clearable
          class="filter-keyword"
          :prefix-icon="Search"
          @update:model-value="$emit('update:keyword', $event)"
          @clear="$emit('search')"
          @keyup.enter="$emit('search')"
        />
      </slot>
      <slot name="filters" />
      <div v-if="showSearchButtons" class="filter-search-btns">
        <el-button type="primary" :icon="Search" @click="$emit('search')">查询</el-button>
        <el-button :icon="RefreshLeft" @click="$emit('reset')">重置</el-button>
      </div>
      <slot name="trailing" />
    </div>
    <div v-if="$slots.ownRow" class="filter-own-row">
      <slot name="ownRow" />
    </div>
    <div v-if="$slots.moreFields" class="filter-more-fields">
      <slot name="moreFields" />
    </div>
    <div v-if="$slots.actions" class="filter-actions">
      <slot name="actions" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, useSlots } from 'vue'
import { RefreshLeft, Search } from '@element-plus/icons-vue'

const props = withDefaults(
  defineProps<{
    keyword?: string
    placeholder?: string
    /** 是否在筛选区显示查询/重置（可改由 actions 槽自行放置） */
    showSearchButtons?: boolean
    /** 隐藏关键词框（如改用更多检索 / 专用筛选项） */
    hideKeyword?: boolean
  }>(),
  { placeholder: '用户名 / 姓名 / 工号 / 手机', showSearchButtons: true, hideKeyword: false }
)

const slots = useSlots()
/** 无关键词且无筛选项时不占空行 */
const showFilterFields = computed(
  () =>
    !!slots.prepend ||
    !!slots.filters ||
    !!slots.trailing ||
    props.showSearchButtons ||
    !props.hideKeyword
)

defineEmits<{
  search: []
  reset: []
  'update:keyword': [value: string]
}>()
</script>

<style scoped>
.page-filter-bar {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 0;
  background: transparent;
  border: none;
  border-radius: 0;
  margin-bottom: 0;
}

.filter-own-row,
.filter-more-fields,
.filter-fields,
.filter-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.filter-own-row,
.filter-more-fields {
  width: 100%;
  margin-top: 0;
}

.filter-actions {
  margin-top: 0;
}

.filter-keyword {
  width: 280px;
}

/* 查询/重置成组，避免 flex gap + EP 默认 margin 叠成过宽 */
.filter-search-btns {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.filter-search-btns :deep(.el-button + .el-button) {
  margin-left: 0;
}
</style>
