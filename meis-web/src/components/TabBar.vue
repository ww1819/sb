<template>
  <div
    v-if="tabsStore.tabs.length"
    class="tab-bar"
    @contextmenu.prevent
  >
    <div
      v-for="tab in tabsStore.tabs"
      :key="tab.path"
      class="tab-item"
      :class="{ active: tab.path === tabsStore.activePath }"
      :title="tab.title"
      @click="tabsStore.switchTo(tab.path)"
      @contextmenu.prevent="openContextMenu($event, tab)"
    >
      <span class="tab-title">{{ tab.title }}</span>
      <el-icon
        v-if="tab.closable"
        class="tab-close"
        @click.stop="tabsStore.close(tab.path)"
      >
        <Close />
      </el-icon>
    </div>

    <ul
      v-show="contextMenu.visible"
      class="tab-context-menu"
      :style="{ left: contextMenu.x + 'px', top: contextMenu.y + 'px' }"
    >
      <li @click="handleCloseCurrent">关闭当前</li>
      <li @click="handleCloseOthers">关闭其他</li>
      <li @click="handleCloseAll">关闭全部</li>
    </ul>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, reactive } from 'vue'
import { Close } from '@element-plus/icons-vue'
import { useTabsStore, type TabItem } from '@/stores/tabs'

const tabsStore = useTabsStore()
const contextMenu = reactive({ visible: false, x: 0, y: 0, path: '' })

function openContextMenu(e: MouseEvent, tab: TabItem) {
  contextMenu.visible = true
  contextMenu.x = e.clientX
  contextMenu.y = e.clientY
  contextMenu.path = tab.path
}

function hideContextMenu() {
  contextMenu.visible = false
}

function handleCloseCurrent() {
  if (contextMenu.path) tabsStore.close(contextMenu.path)
  hideContextMenu()
}

function handleCloseOthers() {
  if (contextMenu.path) tabsStore.closeOthers(contextMenu.path)
  hideContextMenu()
}

function handleCloseAll() {
  tabsStore.closeAll()
  hideContextMenu()
}

onMounted(() => document.addEventListener('click', hideContextMenu))
onUnmounted(() => document.removeEventListener('click', hideContextMenu))
</script>

<style scoped>
.tab-bar {
  position: relative;
  z-index: 10;
  display: flex;
  align-items: center;
  gap: 6px;
  /* 上下左右均留 3px */
  padding: 3px;
  box-sizing: border-box;
  background: #d5deea;
  border-bottom: 1px solid #c5d0de;
  overflow-x: auto;
  overflow-y: hidden;
  flex-shrink: 0;
}

.tab-bar::-webkit-scrollbar {
  height: 4px;
}

.tab-item {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  max-width: 180px;
  /* 页签加高，文字仍上下左右居中 */
  min-height: 34px;
  padding: 8px 14px;
  margin: 0;
  box-sizing: border-box;
  background: #fff;
  border: 1px solid #b8c6d8;
  border-radius: 6px;
  /* PLT-UI：顶部页签大一号并加粗 */
  font-size: 15px;
  font-weight: 700;
  line-height: 1.2;
  color: #3a4660;
  cursor: pointer;
  user-select: none;
  transition: background 0.18s ease, color 0.18s ease, border-color 0.18s ease, box-shadow 0.18s ease;
  flex-shrink: 0;
  transform: none;
}

.tab-item:hover {
  background: var(--el-color-primary-light-9, #ecf5ff);
  border-color: var(--el-color-primary-light-5, #a0cfff);
  color: var(--el-color-primary);
}

.tab-item.active {
  background: #fff;
  color: var(--el-color-primary);
  font-weight: 700;
  z-index: 1;
  border-color: var(--el-color-primary-light-5, #a0cfff);
  box-shadow: 0 0 0 1px rgba(22, 119, 255, 0.12), inset 0 -2px 0 var(--el-color-primary);
  transform: none;
}

.tab-title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tab-close {
  font-size: 12px;
  border-radius: 50%;
  padding: 2px;
  flex-shrink: 0;
}

.tab-close:hover {
  background: rgba(0, 0, 0, 0.08);
  color: #f56c6c;
}

.tab-context-menu {
  position: fixed;
  z-index: 3000;
  margin: 0;
  padding: 4px 0;
  list-style: none;
  background: #fff;
  border: 1px solid var(--meis-border-light);
  border-radius: 6px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.12);
  min-width: 120px;
}

.tab-context-menu li {
  padding: 8px 16px;
  font-size: 13px;
  cursor: pointer;
}

.tab-context-menu li:hover {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}
</style>
