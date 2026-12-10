<template>
  <div class="dashboard page-view--scroll">
    <el-row :gutter="12" class="kpi-row" justify="start">
      <el-col v-for="item in profile.kpis" :key="item.key" :xs="12" :sm="8" :lg="kpiSpan">
        <BorderBeam :color="kpiBorderBeamColor" :duration="2.5" :beam-percent="20" :border-width="2.5">
          <StatCard
            :title="item.title"
            :value="numVal(stats[item.key])"
            :icon="item.icon"
            :color="item.color"
            :bg-color="item.bgColor"
            :hint="item.hint"
          />
        </BorderBeam>
      </el-col>
    </el-row>

    <el-row :gutter="16" class="workspace-panels">
      <el-col :xs="24" :lg="quickEntrySpan">
        <el-card shadow="never" class="panel-card">
          <template #header>
            <div class="panel-header panel-header--with-action">
              <span>快捷入口</span>
              <el-button
                class="panel-header-action"
                text
                type="primary"
                :icon="Setting"
                title="设置快捷入口"
                @click="settingsOpen = true"
              />
            </div>
          </template>
          <QuickEntryGrid :items="quickEntries" @navigate="go" />
        </el-card>
      </el-col>
      <el-col v-if="profile.showTodos" :xs="24" :lg="feedSpan">
        <el-card shadow="never" class="panel-card panel-card--fill">
          <template #header>
            <div class="panel-header">待办事项</div>
          </template>
          <FeedList :items="todos" type-field="todo_type" empty-text="暂无待办事项" :limit="6" />
        </el-card>
      </el-col>
      <el-col v-if="profile.showMessages" :xs="24" :lg="feedSpan">
        <el-card shadow="never" class="panel-card panel-card--fill">
          <template #header>
            <div class="panel-header">
              <span>消息通知</span>
              <el-badge v-if="unreadCount" :value="unreadCount" class="tab-badge" />
            </div>
          </template>
          <FeedList
            :items="messages"
            type-field="message_type"
            unread-field="is_read"
            empty-text="暂无消息"
            :limit="6"
          />
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16" class="bottom-panels progress-panel">
      <el-col :xs="24" :lg="8">
        <AssetDistributionChart :items="deviceByDept" />
      </el-col>
      <el-col :xs="24" :lg="8">
        <ChartCard title="设备状态" :option="deviceStatusOption" height="280px" />
      </el-col>
      <el-col :xs="24" :lg="8">
        <ChartCard title="设备分类" :option="deviceCategoryOption" height="280px" />
      </el-col>
    </el-row>

    <el-row v-if="workspaceCharts.length" :gutter="16" class="charts-row">
      <el-col v-for="chart in workspaceCharts" :key="chart.key" :xs="24" :lg="chart.span">
        <ChartCard :title="chart.title" :option="chart.option" :height="chart.height" />
      </el-col>
    </el-row>

    <QuickEntrySettingsDialog
      v-model="settingsOpen"
      :modules="navModules"
      :selected-paths="displayQuickPaths"
      @saved="onQuickEntrySaved"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch, type Component } from 'vue'
import { useRouter } from 'vue-router'
import type { EChartsOption } from 'echarts'
import { Menu, Setting } from '@element-plus/icons-vue'
import http from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { useTabsStore } from '@/stores/tabs'
import { useLayoutStore } from '@/stores/layout'
import { useDashboardProfile } from '@/composables/useDashboardProfile'
import { ALL_QUICK_ENTRIES, type DashboardChartKey } from '@/config/dashboardProfiles'
import StatCard from '@/components/dashboard/StatCard.vue'
import BorderBeam, { BORDER_BEAM_OCEAN } from '@/components/dashboard/BorderBeam.vue'
import ChartCard from '@/components/dashboard/ChartCard.vue'
import QuickEntryGrid, { type QuickEntryItem } from '@/components/dashboard/QuickEntryGrid.vue'
import QuickEntrySettingsDialog from '@/components/dashboard/QuickEntrySettingsDialog.vue'
import FeedList from '@/components/dashboard/FeedList.vue'
import AssetDistributionChart from '@/components/dashboard/AssetDistributionChart.vue'
import {
  flattenMenus,
  normalizeNavModules,
  type NavModule
} from '@/utils/menuNav'
import {
  buildBarOption,
  buildLineOption,
  buildMultiKpiGaugeOption,
  buildPieOption,
  buildRosePieOption,
  CHART_COLORS,
  type MultiKpiRing
} from '@/composables/useChartTheme'
import { useDict } from '@/composables/useDict'

const router = useRouter()
const auth = useAuthStore()
const tabs = useTabsStore()
const layoutStore = useLayoutStore()
const { profile } = useDashboardProfile()
const { loadDict, resolveDictLabel, cacheVersion } = useDict()

const QUICK_ENTRY_COLORS = [
  { color: '#1677ff', bgColor: 'rgba(22, 119, 255, 0.08)' },
  { color: '#13c2c2', bgColor: 'rgba(19, 194, 194, 0.08)' },
  { color: '#722ed1', bgColor: 'rgba(114, 46, 209, 0.08)' },
  { color: '#fa8c16', bgColor: 'rgba(250, 140, 22, 0.08)' },
  { color: '#52c41a', bgColor: 'rgba(82, 196, 26, 0.08)' },
  { color: '#fa541c', bgColor: 'rgba(250, 84, 28, 0.08)' }
]

/** 工作台 KPI 边框流光：antd BorderBeam Ocean 预设 */
const kpiBorderBeamColor = BORDER_BEAM_OCEAN

const stats = ref<Record<string, unknown>>({})
const todos = ref<Record<string, unknown>[]>([])
const messages = ref<Record<string, unknown>[]>([])
const settingsOpen = ref(false)
const navModules = ref<NavModule[]>([])
/** null = 未配置，走角色默认；数组 = 已保存（可为空） */
const savedQuickPaths = ref<string[] | null>(null)

const deviceByDept = computed(() => {
  const raw = stats.value.deviceByDept
  if (!Array.isArray(raw)) return []
  return raw.map((row) => {
    const r = row as Record<string, unknown>
    return {
      dept_name: String(r.dept_name ?? '未分配'),
      count: Number(r.count) || 0
    }
  })
})

/** 4 卡用 4 列更窄（合计 16/24），3 卡用 5 列 */
const kpiSpan = computed(() => (profile.value.kpis.length === 3 ? 5 : 4))

/** 三卡行下方：维修趋势 / 国产进口 / 品牌 TOP10 同一行 */
const WORKSPACE_CHART_ORDER: DashboardChartKey[] = [
  'trend',
  'origin',
  'brand'
]

const allowedMenuByPath = computed(() => {
  const map = new Map<string, { title: string; moduleTitle: string }>()
  for (const item of flattenMenus(navModules.value)) {
    if (!item.path) continue
    map.set(item.path, { title: item.title, moduleTitle: item.moduleTitle })
  }
  return map
})

const displayQuickPaths = computed(() => {
  const allowed = allowedMenuByPath.value
  const source =
    savedQuickPaths.value != null ? savedQuickPaths.value : profile.value.quickPaths
  return source.filter((p) => allowed.has(p))
})

const presetByPath = new Map(ALL_QUICK_ENTRIES.map((e) => [e.path, e]))

function colorForPath(path: string) {
  let hash = 0
  for (let i = 0; i < path.length; i++) hash = (hash * 31 + path.charCodeAt(i)) | 0
  return QUICK_ENTRY_COLORS[Math.abs(hash) % QUICK_ENTRY_COLORS.length]
}

const quickEntries = computed<QuickEntryItem[]>(() => {
  return displayQuickPaths.value.map((path) => {
    const preset = presetByPath.get(path)
    const menu = allowedMenuByPath.value.get(path)
    const palette = colorForPath(path)
    return {
      label: menu?.title ?? preset?.label ?? path,
      desc: preset?.desc,
      path,
      icon: (preset?.icon ?? Menu) as Component,
      color: preset?.color ?? palette.color,
      bgColor: preset?.bgColor ?? palette.bgColor
    }
  })
})

const unreadCount = computed(() =>
  messages.value.filter((m) => !m.is_read).length
)

/** 上行：待办与消息等宽，剩余给快捷入口 */
const feedSpan = computed(() => {
  const hasTodos = profile.value.showTodos
  const hasMsg = profile.value.showMessages
  if (hasTodos && hasMsg) return 6
  if (hasTodos || hasMsg) return 10
  return 0
})
const quickEntrySpan = computed(() => {
  const hasTodos = profile.value.showTodos
  const hasMsg = profile.value.showMessages
  if (hasTodos && hasMsg) return 12
  if (hasTodos || hasMsg) return 14
  return 24
})

const emptyLine: EChartsOption = buildLineOption([], [])
const emptyBar: EChartsOption = buildBarOption([], [])
const emptyPie: EChartsOption = buildPieOption([])
const emptyRose: EChartsOption = buildRosePieOption([])

const deviceStatusOption = computed(() => {
  void cacheVersion.value
  void layoutStore.themeRevision
  const status = (stats.value.deviceStatus as { device_status: string; count: number }[]) ?? []
  return buildDeviceStatusGauge(status)
})

const deviceCategoryOption = computed(() => {
  void cacheVersion.value
  void layoutStore.themeRevision
  const category =
    (stats.value.deviceCategory as { category_name: string; count: number }[]) ?? []
  if (!category.length) return emptyRose
  return buildRosePieOption(
    category.map((c) => ({ name: c.category_name, value: Number(c.count) })),
    '设备分类'
  )
})

const GAUGE_TRACK_COLORS = ['#D6E7FF', '#D6F5F5', '#E8DFF5', '#FFE8D1', '#D9F5D6', '#FCDCEC']

/** 设备状态 → 同心 KPI 环（占比） */
function buildDeviceStatusGauge(
  rows: { device_status: string; count: number }[]
): EChartsOption {
  const total = rows.reduce((sum, r) => sum + (Number(r.count) || 0), 0)
  if (!total) return emptyPie
  const rings: MultiKpiRing[] = rows.slice(0, 5).map((r, i) => {
    const count = Number(r.count) || 0
    const pct = Math.round((count / total) * 1000) / 10
    return {
      name: resolveDictLabel('device_status', r.device_status) ?? String(r.device_status ?? '未知'),
      value: pct,
      color: CHART_COLORS[i % CHART_COLORS.length],
      trackColor: GAUGE_TRACK_COLORS[i % GAUGE_TRACK_COLORS.length]
    }
  })
  return buildMultiKpiGaugeOption(rings, '设备总数', String(total))
}

function chartOptions() {
  void cacheVersion.value
  const trend = (stats.value.repairTrend as { month: string; count: number }[]) ?? []
  const brands = (stats.value.brandTop10 as { brand: string; count: number }[]) ?? []
  const status = (stats.value.deviceStatus as { device_status: string; count: number }[]) ?? []
  const category =
    (stats.value.deviceCategory as { category_name: string; count: number }[]) ?? []
  const origin = (stats.value.importDomestic as { country: string; count: number }[]) ?? []
  const nd = (stats.value.newDevices as { month: string; count: number }[]) ?? []
  const dept = (stats.value.deptValue as { dept_name: string; total_value: number }[]) ?? []

  return {
    trend: !trend.length
      ? emptyLine
      : buildLineOption(
          trend.map((t) => t.month),
          trend.map((t) => t.count),
          '维修量'
        ),
    brand: !brands.length
      ? emptyBar
      : buildBarOption(
          brands.map((b) => b.brand),
          brands.map((b) => b.count),
          '设备数'
        ),
    status: buildDeviceStatusGauge(status),
    category: !category.length
      ? emptyRose
      : buildRosePieOption(
          category.map((c) => ({ name: c.category_name, value: Number(c.count) })),
          '设备分类'
        ),
    origin: !origin.length
      ? emptyPie
      : buildPieOption(
          origin.map((o) => ({ name: o.country, value: o.count })),
          '来源'
        ),
    newDevice: !nd.length
      ? emptyBar
      : buildBarOption(
          nd.map((n) => n.month),
          nd.map((n) => n.count),
          '新增'
        ),
    deptValue: !dept.length
      ? emptyBar
      : buildBarOption(
          dept.map((d) => d.dept_name),
          dept.map((d) => Number(d.total_value)),
          '资产价值'
        )
  } as Record<DashboardChartKey, EChartsOption>
}

const chartMeta: Record<DashboardChartKey, { title: string; height: string; wide?: boolean }> = {
  trend: { title: '维修趋势', height: '320px', wide: true },
  brand: { title: '品牌 TOP10', height: '320px', wide: true },
  status: { title: '设备状态', height: '300px' },
  category: { title: '设备分类', height: '300px' },
  origin: { title: '国产/进口', height: '300px' },
  newDevice: { title: '新增设备', height: '300px', wide: true },
  deptValue: { title: '科室资产价值', height: '320px', wide: true }
}

/** 维修趋势 / 国产进口 / 品牌 TOP10 同一行三等分 */
const workspaceCharts = computed(() => {
  void layoutStore.themeRevision
  const options = chartOptions()
  return WORKSPACE_CHART_ORDER.map((key) => {
    const meta = chartMeta[key]
    return {
      key,
      title: meta.title,
      height: '280px',
      option: options[key],
      span: 8
    }
  })
})

watch(() => layoutStore.themeRevision, () => {
  // trigger chart option rebuild via workspaceCharts dependency
})

onMounted(async () => {
  const user = auth.user
  const menuReq =
    user?.userType === 'platform'
      ? http.get('/system/menus/platform-nav')
      : http.get('/system/menus/effective', {
          params: {
            tenantId: user?.tenantId,
            schema: user?.schemaName,
            userId: user?.userId
          }
        })

  const [dash, todoRes, msgRes, menuRes, prefRes] = await Promise.all([
    http.get('/analytics/dashboard'),
    http.get('/analytics/dashboard/todos'),
    http.get('/notification/messages'),
    menuReq.catch(() => ({ data: { data: [] } })),
    user?.userType === 'platform'
      ? Promise.resolve({ data: { data: {} } })
      : http.get('/system/users/me/preferences').catch(() => ({ data: { data: {} } })),
    loadDict('device_status').catch(() => [])
  ])
  stats.value = dash.data.data ?? {}
  todos.value = todoRes.data.data ?? []
  messages.value = msgRes.data.data ?? []
  navModules.value = normalizeNavModules(menuRes.data?.data ?? [])
  const rawPaths = prefRes.data?.data?.quickEntryPaths
  savedQuickPaths.value = Array.isArray(rawPaths) ? (rawPaths as string[]) : null
  nextTick(() => window.dispatchEvent(new Event('resize')))
})

function onQuickEntrySaved(paths: string[]) {
  savedQuickPaths.value = paths
}

function go(path: string) {
  tabs.open(path, path)
  router.push(path)
}

function numVal(v: unknown) {
  const n = Number(v)
  return Number.isFinite(n) ? n : 0
}
</script>

<style scoped>
.dashboard {
  min-height: 0;
  overflow-y: auto;
  padding-right: 4px;
}

.kpi-row {
  margin-bottom: 12px;
}

.kpi-row > .el-col {
  max-width: 220px;
}

.tab-badge {
  margin-left: 6px;
  vertical-align: middle;
}

.tab-badge :deep(.el-badge__content) {
  position: relative;
  top: 0;
  transform: none;
}

.charts-row {
  margin-top: 16px;
  margin-bottom: 8px;
}

.charts-row .el-col {
  margin-bottom: 16px;
}

.panel-card {
  border-radius: var(--meis-card-radius);
  border: 1px solid var(--meis-border-light);
  box-shadow: var(--meis-card-shadow);
}

/* 快捷入口 / 待办事项同行等高，限制高度避免空白过大 */
.workspace-panels {
  margin-bottom: 0;
}

.workspace-panels > .el-col {
  display: flex;
  max-height: 280px;
}

.workspace-panels .panel-card {
  width: 100%;
  height: 100%;
  max-height: 280px;
  display: flex;
  flex-direction: column;
}

.workspace-panels .panel-card :deep(.el-card__body) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding-top: 10px;
  padding-bottom: 10px;
}

.panel-card--fill :deep(.feed-list) {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.panel-card :deep(.el-card__header) {
  padding: 10px 16px;
  border-bottom: 1px solid var(--meis-border-light);
}

.panel-header {
  position: relative;
  padding-left: 10px;
  font-size: 14px;
  font-weight: 600;
  color: var(--meis-text-primary);
}

.panel-header--with-action {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.panel-header-action {
  margin: -4px -8px -4px 0;
  padding: 4px 8px;
}

.panel-header::before {
  content: '';
  position: absolute;
  left: 0;
  top: 2px;
  bottom: 2px;
  width: 3px;
  border-radius: 2px;
  background: var(--el-color-primary);
}

.progress-panel {
  margin-top: 16px;
}

/* 资产分布 + 设备状态 + 设备分类：三卡等宽等高 */
.bottom-panels > .el-col {
  display: flex;
}

.bottom-panels .panel-card,
.bottom-panels :deep(.asset-dist-panel),
.bottom-panels :deep(.chart-card) {
  width: 100%;
  height: 100%;
  min-height: 280px;
  display: flex;
  flex-direction: column;
}

.bottom-panels .panel-card :deep(.el-card__body),
.bottom-panels :deep(.asset-dist-panel .el-card__body),
.bottom-panels :deep(.chart-card .el-card__body) {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.workspace-panels .panel-header {
  display: flex;
  align-items: center;
  gap: 8px;
}

.panel-card--messages {
  max-width: 100%;
}
</style>
