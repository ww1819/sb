<template>
  <div class="asset-query-page">
    <SystemPageCard
      title="资产综合查询"
      :loading="loading"
      show-pager
      v-model:page="page"
      v-model:size="size"
      :total="total"
      @page-change="load"
    >
      <template #filterBar>
        <PageFilterBar
          v-model:keyword="keyword"
          placeholder="编码 / 名称 / 品牌 / 型号 / 序列号 / 注册证号"
          @search="onSearch"
          @reset="onReset"
        >
          <template #filters>
            <el-select
              v-model="filters.campusId"
              placeholder="院区"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in campuses" :key="o.id" :label="o.campus_name" :value="o.id" />
            </el-select>
            <el-select
              v-model="filters.deptId"
              placeholder="使用科室"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in departments" :key="o.id" :label="o.dept_name" :value="o.id" />
            </el-select>
            <el-select
              v-model="filters.categoryId"
              placeholder="68码分类"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option
                v-for="o in categories"
                :key="o.id"
                :label="`${o.category_code} ${o.category_name}`"
                :value="o.id"
              />
            </el-select>
            <el-input
              v-model="filters.categoryKw"
              placeholder="分类编码/名称"
              clearable
              class="filter-item"
              @keyup.enter="onSearch"
              @clear="onSearch"
            />
            <el-select
              v-model="filters.assetCategoryId"
              placeholder="资产分类"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in assetCategories" :key="o.id" :label="o.category_name" :value="o.id" />
            </el-select>
            <el-input
              v-model="filters.assetCategoryKw"
              placeholder="资产分类编码/名称"
              clearable
              class="filter-item"
              @keyup.enter="onSearch"
              @clear="onSearch"
            />
            <el-select
              v-model="filters.financeCategoryId"
              placeholder="财务分类"
              clearable
              filterable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in financeCategories" :key="o.id" :label="o.finance_name" :value="o.id" />
            </el-select>
            <el-input
              v-model="filters.financeCategoryKw"
              placeholder="财务分类编码/名称"
              clearable
              class="filter-item"
              @keyup.enter="onSearch"
              @clear="onSearch"
            />
            <el-select
              v-model="filters.deviceStatus"
              placeholder="设备状态"
              clearable
              multiple
              collapse-tags
              collapse-tags-tooltip
              class="filter-item filter-multi"
              @change="onSearch"
            >
              <el-option v-for="o in deviceStatusOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-select v-model="filters.riskLevel" placeholder="风险等级" clearable class="filter-item" @change="onSearch">
              <el-option v-for="o in riskLevelOptions" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-select v-model="filters.flagFilter" placeholder="质控标记" clearable class="filter-item" @change="onSearch">
              <el-option label="计量设备" value="metrology" />
              <el-option label="保养设备" value="maintain" />
              <el-option label="巡检设备" value="inspection" />
              <el-option label="生命支持" value="life" />
              <el-option label="应急设备" value="emergency" />
            </el-select>
          </template>
        </PageFilterBar>
      </template>

      <el-table v-loading="loading" :data="rows" stripe class="system-table" :height="tableHeight" row-key="id" @row-dblclick="openDetail">
        <el-table-column prop="device_code" label="资产编码" min-width="120" show-overflow-tooltip />
        <el-table-column prop="device_name" label="资产名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="brand" label="品牌" min-width="100" show-overflow-tooltip />
        <el-table-column prop="model" label="型号" min-width="100" show-overflow-tooltip />
        <el-table-column prop="dept_name" label="使用科室" min-width="120" show-overflow-tooltip />
        <el-table-column prop="campus_name" label="院区" min-width="100" show-overflow-tooltip />
        <el-table-column prop="category_name" label="68码分类" min-width="140" show-overflow-tooltip />
        <el-table-column prop="asset_category_name" label="资产分类" min-width="120" show-overflow-tooltip />
        <el-table-column prop="device_status" label="状态" width="100">
          <template #default="{ row }">
            <TableCellValue :field="{ prop: 'device_status', dictType: 'device_status' }" :value="row.device_status" />
          </template>
        </el-table-column>
        <el-table-column prop="original_value" label="原值" width="100" align="right" />
        <el-table-column prop="enable_date" label="启用日期" width="110" />
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <PageEmpty description="暂无匹配设备" />
        </template>
      </el-table>
    </SystemPageCard>

    <el-drawer
      v-model="detailVisible"
      title="设备档案详情"
      size="86%"
      destroy-on-close
      class="asset-query-detail-drawer"
    >
      <DeviceLedgerForm
        v-if="detailDevice"
        :model="detailDevice"
        mode="view"
      />
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import PageEmpty from '@/components/table/PageEmpty.vue'
import TableCellValue from '@/components/table/TableCellValue.vue'
import DeviceLedgerForm from '@/components/asset/DeviceLedgerForm.vue'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'
import { useDict } from '@/composables/useDict'

const { loadDict } = useDict()
const loading = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const keyword = ref('')
const tableHeight = useSystemTableHeight()

const filters = reactive({
  campusId: [] as string[],
  deptId: [] as string[],
  categoryId: [] as string[],
  categoryKw: '',
  assetCategoryId: [] as string[],
  assetCategoryKw: '',
  financeCategoryId: [] as string[],
  financeCategoryKw: '',
  deviceStatus: [] as string[],
  riskLevel: '',
  flagFilter: ''
})

const campuses = ref<any[]>([])
const departments = ref<any[]>([])
const categories = ref<any[]>([])
const assetCategories = ref<any[]>([])
const financeCategories = ref<any[]>([])
const deviceStatusOptions = ref<{ label: string; value: string }[]>([])
const riskLevelOptions = ref<{ label: string; value: string }[]>([])

const detailVisible = ref(false)
const detailDevice = ref<Record<string, unknown> | null>(null)

function csv(ids: string[]) {
  return ids.filter(Boolean).join(',')
}

async function loadLookups() {
  const [campusRes, deptRes, catRes, acRes, fcRes] = await Promise.all([
    http.get('/system/campuses'),
    http.get('/system/departments'),
    http.get('/system/medical_device_category/list'),
    http.get('/system/asset_category/list'),
    http.get('/system/finance_category/list')
  ])
  if (campusRes.data.code === 0) campuses.value = campusRes.data.data ?? []
  if (deptRes.data.code === 0) departments.value = deptRes.data.data ?? []
  if (catRes.data.code === 0) categories.value = catRes.data.data ?? []
  if (acRes.data.code === 0) assetCategories.value = acRes.data.data ?? []
  if (fcRes.data.code === 0) financeCategories.value = fcRes.data.data ?? []
  deviceStatusOptions.value = await loadDict('device_status')
  riskLevelOptions.value = await loadDict('risk_level')
}

function buildParams() {
  const params: Record<string, string | number | boolean> = {
    page: page.value,
    size: size.value
  }
  if (keyword.value) params.keyword = keyword.value
  const campus = csv(filters.campusId)
  const dept = csv(filters.deptId)
  const cat = csv(filters.categoryId)
  const ac = csv(filters.assetCategoryId)
  const fc = csv(filters.financeCategoryId)
  const st = csv(filters.deviceStatus)
  if (campus) params.campusId = campus
  if (dept) params.deptId = dept
  if (cat) params.categoryId = cat
  if (filters.categoryKw.trim()) params.categoryKw = filters.categoryKw.trim()
  if (ac) params.assetCategoryId = ac
  if (filters.assetCategoryKw.trim()) params.assetCategoryKw = filters.assetCategoryKw.trim()
  if (fc) params.financeCategoryId = fc
  if (filters.financeCategoryKw.trim()) params.financeCategoryKw = filters.financeCategoryKw.trim()
  if (st) params.deviceStatus = st
  if (filters.riskLevel) params.riskLevel = filters.riskLevel
  if (filters.flagFilter === 'metrology') params.isMetrology = true
  if (filters.flagFilter === 'maintain') params.isMaintainDevice = true
  if (filters.flagFilter === 'inspection') params.isInspectionDevice = true
  if (filters.flagFilter === 'life') params.isLifeSupport = true
  if (filters.flagFilter === 'emergency') params.isEmergency = true
  return params
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/asset/medical_device/query/page', { params: buildParams() })
    if (data.code === 0) {
      rows.value = data.data?.records ?? data.data?.items ?? data.data?.list ?? []
      total.value = data.data?.total ?? 0
    }
  } finally {
    loading.value = false
  }
}

function onSearch() {
  page.value = 1
  load()
}

function onReset() {
  keyword.value = ''
  filters.campusId = []
  filters.deptId = []
  filters.categoryId = []
  filters.categoryKw = ''
  filters.assetCategoryId = []
  filters.assetCategoryKw = ''
  filters.financeCategoryId = []
  filters.financeCategoryKw = ''
  filters.deviceStatus = []
  filters.riskLevel = ''
  filters.flagFilter = ''
  onSearch()
}

async function openDetail(row: Record<string, unknown>) {
  try {
    const { data } = await http.get(`/asset/device/${row.id}/detail`)
    if (data.code === 0 && data.data) {
      detailDevice.value = data.data
      detailVisible.value = true
    } else {
      ElMessage.warning(data.message || '未找到设备详情')
    }
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载设备详情失败')
  }
}

onMounted(async () => {
  await loadLookups()
  await load()
})
</script>

<style scoped>
.filter-multi {
  min-width: 160px;
}
</style>

<style>
/* 抽屉内容区给侧栏导航留高，避免裁切滚动条 */
.asset-query-detail-drawer .el-drawer__body {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding-top: 8px;
}
.asset-query-detail-drawer .device-ledger-form {
  flex: 1;
  min-height: 0;
}
</style>
