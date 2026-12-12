<template>
  <aside
    class="app-sidebar"
    :class="{ collapsed }"
    :style="{ width: sidebarWidth }"
    @mouseleave="onSidebarLeave"
  >
    <div class="sidebar-brand" @click="emit('home')">
      <span class="brand-logo">M</span>
      <span v-show="!collapsed" class="brand-text">{{ brandTitle }}</span>
    </div>

    <el-scrollbar class="sidebar-scroll">
      <NavMenuState
        v-if="loading || error"
        :loading="loading"
        :error="error"
        variant="side"
        @retry="emit('retry')"
      />

      <nav v-else class="sidebar-nav" aria-label="主导航">
        <template v-for="mod in sidebarModules" :key="mod.id">
          <!-- 无子项：直达 -->
          <button
            v-if="mod.path && !mod.groups?.length"
            type="button"
            class="nav-item"
            :class="{ 'is-active': activePath === mod.path }"
            @click="onSelect(mod.path!)"
            @mouseenter="closeFlyout"
          >
            <el-icon class="nav-item-icon"><component :is="moduleIcon(mod)" /></el-icon>
            <span v-show="!collapsed" class="nav-item-text">{{ mod.title }}</span>
          </button>

          <!-- 有子项：悬停大菜单 -->
          <button
            v-else-if="mod.groups?.length"
            type="button"
            class="nav-item"
            :class="{
              'is-active': isModuleActive(mod),
              'is-open': flyoutModId === mod.id
            }"
            :data-mod-id="mod.id"
            @mouseenter="openFlyout(mod, $event)"
            @focus="openFlyout(mod, $event)"
            @blur="onModuleBlur"
            @click="onModuleClick(mod, $event)"
          >
            <el-icon class="nav-item-icon"><component :is="moduleIcon(mod)" /></el-icon>
            <span v-show="!collapsed" class="nav-item-text">{{ mod.title }}</span>
          </button>
        </template>
      </nav>
    </el-scrollbar>

    <!-- 大菜单弹层（对齐效果图：左竖标 + 分栏） -->
    <Teleport to="body">
      <div
        v-if="flyoutMod && flyoutVisible"
        class="meis-mega-menu"
        :style="flyoutStyle"
        @mouseenter="cancelClose"
        @mouseleave="scheduleClose"
        @focusin="cancelClose"
      >
        <div class="mega-rail">
          <el-icon class="mega-rail-icon"><component :is="moduleIcon(flyoutMod)" /></el-icon>
          <div class="mega-rail-title">{{ flyoutMod.title }}</div>
        </div>
        <div class="mega-body">
          <div
            v-for="(col, ci) in flyoutColumns"
            :key="`${flyoutMod.id}-col-${ci}`"
            class="mega-col"
          >
            <div v-if="col.title" class="mega-col-head">
              <el-icon class="mega-col-icon"><Folder /></el-icon>
              <span class="mega-col-title">{{ col.title }}</span>
            </div>
            <div v-if="col.title" class="mega-col-line" />
            <button
              v-for="item in col.items"
              :key="item.path"
              type="button"
              class="mega-link"
              :class="{ 'is-active': activePath === item.path }"
              @click="onFlyoutSelect(item.path)"
            >
              <span class="mega-dot" aria-hidden="true" />
              <span class="mega-link-text">{{ item.title }}</span>
            </button>
          </div>
        </div>
      </div>
    </Teleport>
  </aside>
</template>

<script setup lang="ts">
import {
  computed,
  nextTick,
  onMounted,
  onUnmounted,
  ref,
  watch,
  type Component,
  type CSSProperties
} from 'vue'
import {
  Cpu,
  DataBoard,
  FirstAidKit,
  Folder,
  Grid,
  House,
  Notebook,
  Odometer,
  Platform,
  Setting,
  ShoppingCart,
  Stamp,
  Tools,
  TrendCharts,
  Van
} from '@element-plus/icons-vue'
import NavMenuState from './NavMenuState.vue'

interface MenuItem {
  id: string
  title: string
  path: string
}

interface MenuGroup {
  id?: string
  title: string
  items: MenuItem[]
  groups?: MenuGroup[]
}

interface TopModule {
  id: string
  title: string
  path?: string
  groups: MenuGroup[]
}

interface FlyoutColumn {
  title: string
  items: MenuItem[]
}

const props = defineProps<{
  modules: TopModule[]
  activePath: string
  collapsed: boolean
  brandTitle: string
  loading?: boolean
  error?: string
}>()

const emit = defineEmits<{
  select: [path: string]
  home: []
  retry: []
}>()

const flyoutModId = ref<string | null>(null)
const flyoutVisible = ref(false)
const flyoutStyle = ref<CSSProperties>({})
let closeTimer: ReturnType<typeof setTimeout> | null = null

const sidebarWidth = computed(() =>
  props.collapsed ? 'var(--meis-sidebar-collapsed-width)' : 'var(--meis-sidebar-width)'
)

/** 工作台不进侧栏树，点左上角 MEIS 回首页 */
const sidebarModules = computed(() =>
  props.modules.filter((m) => {
    if (m.id === 'dashboard') return false
    if (m.path === '/dashboard') return false
    if (m.title === '工作台') return false
    return true
  })
)

const flyoutMod = computed(() => sidebarModules.value.find((m) => m.id === flyoutModId.value) ?? null)

/** 将模块分组展成弹层分栏：有 title 的分组/子分组各占一列；无 title 则并入一列 */
const flyoutColumns = computed<FlyoutColumn[]>(() => {
  const mod = flyoutMod.value
  if (!mod) return []
  const cols: FlyoutColumn[] = []

  function pushCol(title: string, items: MenuItem[]) {
    if (!items.length) return
    cols.push({ title, items })
  }

  function walk(groups: MenuGroup[]) {
    for (const g of groups) {
      if (g.title) {
        pushCol(g.title, [...(g.items ?? [])])
        if (g.groups?.length) walk(g.groups)
      } else {
        // 无分组标题：扁平叶子
        const flat = [...(g.items ?? [])]
        if (g.groups?.length) {
          for (const sub of g.groups) {
            if (sub.title) pushCol(sub.title, [...(sub.items ?? [])])
            else flat.push(...(sub.items ?? []))
          }
        }
        if (flat.length) {
          // 若已有带标题列，无标题项单独一列不写头；若整模块都无标题，也不写头
          pushCol('', flat)
        }
      }
    }
  }

  walk(mod.groups ?? [])
  return cols
})

/** 一级模块图标：每个模块唯一，禁止复用 */
function moduleIcon(mod: { id: string; title?: string }): Component {
  const byId: Record<string, Component> = {
    dashboard: Odometer, // 工作台（侧栏已隐藏）
    dict: Notebook, // 基础字典
    purchase: ShoppingCart, // 采购管理
    warehouse: House, // 库房管理
    asset: Cpu, // 资产管理
    special: FirstAidKit, // 特种设备
    shared: Van, // 调配中心
    ops: Tools, // 运维管理
    quality: Stamp, // 质控合规
    qc: Stamp,
    analytics: TrendCharts, // 数据决策
    screen: DataBoard, // 设备大屏
    system: Setting, // 系统管理
    platform: Platform, // 平台管理
    tenant: Grid
  }
  if (byId[mod.id]) return byId[mod.id]

  const byTitle: Record<string, Component> = {
    工作台: Odometer,
    基础字典: Notebook,
    采购管理: ShoppingCart,
    库房管理: House,
    资产管理: Cpu,
    特种设备: FirstAidKit,
    调配中心: Van,
    运维管理: Tools,
    质控合规: Stamp,
    数据决策: TrendCharts,
    设备大屏: DataBoard,
    系统管理: Setting,
    平台管理: Platform
  }
  if (mod.title && byTitle[mod.title]) return byTitle[mod.title]
  return Grid
}

function isModuleActive(mod: TopModule) {
  if (mod.path && mod.path === props.activePath) return true
  return flyoutColumnsHasPath(mod.groups ?? [], props.activePath)
}

function flyoutColumnsHasPath(groups: MenuGroup[], path: string): boolean {
  for (const g of groups) {
    if (g.items?.some((i) => i.path === path)) return true
    if (g.groups?.length && flyoutColumnsHasPath(g.groups, path)) return true
  }
  return false
}

function cancelClose() {
  if (closeTimer != null) {
    clearTimeout(closeTimer)
    closeTimer = null
  }
}

function scheduleClose() {
  cancelClose()
  closeTimer = setTimeout(() => {
    flyoutVisible.value = false
    flyoutModId.value = null
  }, 220)
}

function closeFlyout() {
  cancelClose()
  flyoutVisible.value = false
  flyoutModId.value = null
}

function onSidebarLeave() {
  scheduleClose()
}

function onModuleBlur(ev: FocusEvent) {
  const next = ev.relatedTarget as Node | null
  const mega = document.querySelector('.meis-mega-menu')
  if (mega && next && mega.contains(next)) {
    cancelClose()
    return
  }
  scheduleClose()
}

function onDocPointerDown(ev: Event) {
  if (!flyoutVisible.value) return
  const t = ev.target as Node | null
  if (!t) return
  const sidebar = document.querySelector('.app-sidebar')
  const mega = document.querySelector('.meis-mega-menu')
  if (sidebar?.contains(t) || mega?.contains(t)) return
  closeFlyout()
}

function onDocKeydown(ev: KeyboardEvent) {
  if (ev.key === 'Escape' && flyoutVisible.value) closeFlyout()
}

async function openFlyout(mod: TopModule, ev: Event) {
  cancelClose()
  flyoutModId.value = mod.id
  flyoutVisible.value = true
  await nextTick()
  positionFlyout(ev.currentTarget as HTMLElement | null)
}

function onModuleClick(mod: TopModule, ev: MouseEvent) {
  // 有子菜单时点击也打开弹层（触屏友好），不直接跳转
  openFlyout(mod, ev)
}

function positionFlyout(anchor: HTMLElement | null) {
  if (!anchor) return
  const rect = anchor.getBoundingClientRect()
  const gap = 2
  const top = Math.max(8, Math.min(rect.top, window.innerHeight - 120))
  const left = rect.right + gap
  flyoutStyle.value = {
    top: `${top}px`,
    left: `${left}px`,
    maxHeight: `${Math.max(200, window.innerHeight - top - 16)}px`
  }
}

function onSelect(path: string) {
  closeFlyout()
  emit('select', path)
}

function onFlyoutSelect(path: string) {
  onSelect(path)
}

watch(
  () => props.collapsed,
  () => closeFlyout()
)

watch(
  () => props.activePath,
  () => closeFlyout()
)

onMounted(() => {
  document.addEventListener('pointerdown', onDocPointerDown, true)
  document.addEventListener('keydown', onDocKeydown)
})

onUnmounted(() => {
  cancelClose()
  document.removeEventListener('pointerdown', onDocPointerDown, true)
  document.removeEventListener('keydown', onDocKeydown)
})
</script>

<style scoped>
.app-sidebar {
  position: relative;
  display: flex;
  flex-direction: column;
  height: 100vh;
  background: linear-gradient(180deg, var(--meis-header-gradient-start) 0%, var(--meis-sidebar-deep) 100%);
  box-shadow: 2px 0 8px rgba(0, 0, 0, 0.08);
  transition: width 0.2s ease;
  flex-shrink: 0;
  z-index: 210;
}

.sidebar-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  height: var(--meis-header-height);
  padding: 0 16px;
  cursor: pointer;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  flex-shrink: 0;
}

.brand-logo {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: var(--el-color-primary);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  flex-shrink: 0;
}

.brand-text {
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sidebar-scroll {
  flex: 1;
}

.sidebar-scroll :deep(.el-scrollbar__bar.is-vertical) {
  width: 3px !important;
  right: 1px;
}

.sidebar-scroll :deep(.el-scrollbar__bar.is-horizontal) {
  height: 3px !important;
}

.sidebar-scroll :deep(.el-scrollbar__thumb) {
  border-radius: 2px;
  opacity: 0.55;
}

.sidebar-nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 8px 8px 16px;
}

.nav-item {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  min-height: 48px;
  padding: 0 12px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: rgba(255, 255, 255, 0.86);
  font-size: 18px;
  font-weight: 700;
  text-align: left;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease;
}

.nav-item-icon {
  flex-shrink: 0;
  font-size: 24px;
  width: 24px;
  height: 24px;
}

.nav-item-text {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.nav-item:hover,
.nav-item.is-open,
.nav-item.is-active {
  background: #fff;
  color: var(--el-color-primary);
}

.nav-item:hover .nav-item-icon,
.nav-item.is-open .nav-item-icon,
.nav-item.is-active .nav-item-icon {
  color: var(--el-color-primary);
}

.collapsed .sidebar-nav {
  padding: 8px 6px 16px;
}

.collapsed .nav-item {
  min-height: 52px;
  justify-content: center;
  padding: 0;
}

.collapsed .nav-item-icon {
  font-size: 26px;
  width: 26px;
  height: 26px;
}

.collapsed .brand-text {
  display: none;
}
</style>

<style>
.meis-mega-menu {
  position: fixed;
  z-index: 4000;
  display: flex;
  min-width: 280px;
  max-width: min(920px, calc(100vw - 80px));
  overflow: auto;
  background: #fff;
  border-radius: 10px;
  box-shadow: 0 10px 28px rgba(15, 35, 80, 0.18);
  border: 1px solid rgba(22, 119, 255, 0.12);
}

.mega-rail {
  flex: 0 0 52px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 18px 8px;
  background: #f3f7ff;
  border-right: 1px solid #e8eef8;
  color: var(--el-color-primary);
}

.mega-rail-icon {
  font-size: 24px;
  width: 24px;
  height: 24px;
}

.mega-rail-title {
  writing-mode: vertical-rl;
  text-orientation: mixed;
  font-size: 17px;
  font-weight: 700;
  letter-spacing: 4px;
  line-height: 1.2;
  color: var(--el-color-primary);
}

.mega-body {
  display: flex;
  flex-wrap: wrap;
  /* 行距加大：同列上下分组（如资产增减 / 维保管理）不挤在一起 */
  gap: 22px 28px;
  padding: 16px 20px 18px;
  min-width: 0;
  align-content: flex-start;
}

.mega-col {
  flex: 0 0 auto;
  min-width: 148px;
  max-width: 220px;
}

.mega-col-head {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--el-color-primary);
  font-size: 16px;
  font-weight: 700;
}

.mega-col-icon {
  font-size: 17px;
  width: 17px;
  height: 17px;
}

.mega-col-title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mega-col-line {
  height: 1px;
  margin: 8px 0 6px;
  background: linear-gradient(90deg, var(--el-color-primary), rgba(22, 119, 255, 0.15));
}

.mega-link {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 8px 4px;
  border: none;
  background: transparent;
  color: #4a5a78;
  font-size: 15px;
  font-weight: 700;
  text-align: left;
  cursor: pointer;
  border-radius: 4px;
  transform-origin: left center;
  transition:
    background 0.15s ease,
    color 0.15s ease,
    transform 0.18s ease,
    box-shadow 0.18s ease;
}

.mega-link:hover {
  background: #f3f7ff;
  color: var(--el-color-primary);
  transform: scale(1.08);
  box-shadow: 0 2px 10px rgba(22, 119, 255, 0.12);
  z-index: 1;
}

.mega-link.is-active {
  color: var(--el-color-primary);
  font-weight: 600;
}

.mega-dot {
  flex-shrink: 0;
  width: 8px;
  height: 8px;
  border: 1.5px solid var(--el-color-primary);
  border-radius: 50%;
  background: transparent;
}

.mega-link.is-active .mega-dot,
.mega-link:hover .mega-dot {
  background: var(--el-color-primary);
}

.mega-link-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
