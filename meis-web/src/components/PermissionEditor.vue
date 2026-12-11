<template>
  <div class="permission-editor">
    <el-tabs v-model="activeTab" class="permission-tabs">
      <el-tab-pane label="菜单权限" name="menus">
        <div class="perm-toolbar">
          <el-input
            v-model="menuKeyword"
            clearable
            placeholder="搜索菜单进行授权"
            class="perm-toolbar__search"
          />
          <el-checkbox v-model="allMenus" @change="toggleAllMenus">全选</el-checkbox>
        </div>
        <div class="permission-tree-box">
          <el-tree
            ref="menuTreeRef"
            :data="menuTree"
            show-checkbox
            node-key="id"
            :props="{ label: 'label', children: 'children' }"
            :filter-node-method="filterLabelNode"
            @check="onMenuCheck"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="科室权限" name="depts">
        <div class="perm-toolbar">
          <el-input
            v-model="deptKeyword"
            clearable
            placeholder="搜索科室进行授权"
            class="perm-toolbar__search"
          />
          <el-checkbox v-model="allDepts" @change="toggleAllDepts">全选</el-checkbox>
        </div>
        <div class="permission-tree-box">
          <el-tree
            ref="deptTreeRef"
            :data="deptTree"
            show-checkbox
            node-key="id"
            :props="{ label: 'label', children: 'children' }"
            :filter-node-method="filterLabelNode"
            @check="onDeptCheck"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="库房权限" name="warehouses">
        <div class="perm-toolbar">
          <el-input
            v-model="warehouseKeyword"
            clearable
            placeholder="搜索库房进行授权"
            class="perm-toolbar__search"
          />
          <el-checkbox v-model="allWarehouses" @change="toggleAllWarehouses">全选</el-checkbox>
        </div>
        <div class="permission-tree-box">
          <el-checkbox-group
            v-if="filteredWarehouses.length"
            v-model="model.warehouseIds"
            class="perm-check-list"
            @change="onWarehousesChange"
          >
            <el-checkbox
              v-for="w in filteredWarehouses"
              :key="w.id"
              :label="w.id"
              class="grid-checkbox"
            >
              {{ w.warehouse_name }}（{{ w.warehouse_code }}）
            </el-checkbox>
          </el-checkbox-group>
          <el-empty v-else description="暂无匹配库房" :image-size="64" />
        </div>
      </el-tab-pane>

      <el-tab-pane label="按钮权限" name="buttons">
        <div class="perm-toolbar">
          <el-input
            v-model="buttonKeyword"
            clearable
            placeholder="搜索按钮进行授权"
            class="perm-toolbar__search"
          />
          <el-checkbox v-model="allButtons" @change="toggleAllButtons">全选</el-checkbox>
        </div>
        <div class="permission-tree-box">
          <el-checkbox-group
            v-if="filteredButtons.length"
            v-model="model.buttons"
            class="perm-check-list"
            @change="onButtonsChange"
          >
            <el-checkbox
              v-for="b in filteredButtons"
              :key="b.code"
              :label="b.code"
              class="grid-checkbox"
            >
              {{ b.label }}
            </el-checkbox>
          </el-checkbox-group>
          <el-empty v-else description="暂无匹配按钮" :image-size="64" />
        </div>
      </el-tab-pane>

      <el-tab-pane label="数据范围" name="scope">
        <div class="perm-toolbar">
          <el-input
            v-model="scopeKeyword"
            clearable
            placeholder="搜索数据范围或科室"
            class="perm-toolbar__search"
          />
        </div>
        <div class="permission-tree-box">
          <el-radio-group
            v-model="model.dataScope"
            class="scope-radio-list"
            @change="onDataScopeChange"
          >
            <el-radio
              v-for="opt in filteredScopeOptions"
              :key="opt.value"
              :value="opt.value"
              class="scope-radio"
            >
              {{ opt.label }}
            </el-radio>
          </el-radio-group>
          <template v-if="model.dataScope === 'custom'">
            <div class="scope-custom-divider">自定义科室</div>
            <el-tree
              ref="scopeDeptTreeRef"
              :data="deptTree"
              show-checkbox
              node-key="id"
              :props="{ label: 'label', children: 'children' }"
              :filter-node-method="filterLabelNode"
              @check="emitChange"
            />
          </template>
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import http from '@/api/http'

/** 工作台默认人人有，不参与授权勾选（SYS-PERM-UI-01） */
const DEFAULT_MENU_CODES = new Set(['mod_dashboard', 'dashboard'])

const SCOPE_OPTIONS = [
  { value: 'all', label: '全部数据' },
  { value: 'dept', label: '本科室' },
  { value: 'self', label: '仅本人' },
  { value: 'custom', label: '自定义科室' }
]

export interface PermissionModel {
  menus: string[]
  buttons: string[]
  dataScope: string
  deptIds: string[]
  warehouseIds: string[]
}

const props = defineProps<{ value?: PermissionModel }>()
const emit = defineEmits<{ change: [v: PermissionModel] }>()

const activeTab = ref('menus')
const menuKeyword = ref('')
const deptKeyword = ref('')
const warehouseKeyword = ref('')
const buttonKeyword = ref('')
const scopeKeyword = ref('')

const menuTree = ref<any[]>([])
const deptTree = ref<any[]>([])
const warehouses = ref<any[]>([])
const buttonOptions = ref<{ code: string; label: string }[]>([])
const menuTreeRef = ref()
const deptTreeRef = ref()
const scopeDeptTreeRef = ref()

const allMenus = ref(false)
const allDepts = ref(false)
const allWarehouses = ref(false)
const allButtons = ref(false)

const model = reactive<PermissionModel>({
  menus: [],
  buttons: [],
  dataScope: 'self',
  deptIds: [],
  warehouseIds: []
})

const filteredWarehouses = computed(() => {
  const kw = warehouseKeyword.value.trim().toLowerCase()
  if (!kw) return warehouses.value
  return warehouses.value.filter((w) =>
    [w.warehouse_name, w.warehouse_code].some((v) => String(v || '').toLowerCase().includes(kw))
  )
})

const filteredButtons = computed(() => {
  const kw = buttonKeyword.value.trim().toLowerCase()
  if (!kw) return buttonOptions.value
  return buttonOptions.value.filter((b) =>
    [b.code, b.label].some((v) => String(v || '').toLowerCase().includes(kw))
  )
})

const filteredScopeOptions = computed(() => {
  const kw = scopeKeyword.value.trim().toLowerCase()
  if (!kw) return SCOPE_OPTIONS
  const matched = SCOPE_OPTIONS.filter((o) => o.label.toLowerCase().includes(kw))
  // 搜到科室名时仍保留「自定义科室」入口，便于继续勾选
  if (!matched.some((o) => o.value === 'custom') && model.dataScope === 'custom') {
    return [...matched, SCOPE_OPTIONS.find((o) => o.value === 'custom')!]
  }
  return matched.length ? matched : SCOPE_OPTIONS
})

watch(menuKeyword, (val) => menuTreeRef.value?.filter(val))
watch(deptKeyword, (val) => deptTreeRef.value?.filter(val))
watch(scopeKeyword, (val) => {
  if (model.dataScope === 'custom') scopeDeptTreeRef.value?.filter(val)
})

onMounted(async () => {
  const [menus, depts, wh, buttons] = await Promise.all([
    http.get('/system/menus/permission-tree'),
    http.get('/system/org/dept-tree'),
    http.get('/system/warehouses'),
    http.get('/system/permission/buttons')
  ])
  if (menus.data.code === 0) menuTree.value = stripDefaultMenus(menus.data.data ?? [])
  if (depts.data.code === 0) deptTree.value = depts.data.data
  if (wh.data.code === 0) warehouses.value = wh.data.data
  if (buttons.data.code === 0) buttonOptions.value = buttons.data.data
  applyValue(props.value)
})

watch(() => props.value, applyValue, { deep: true })

function isDefaultMenu(code: unknown) {
  return DEFAULT_MENU_CODES.has(String(code ?? ''))
}

function stripDefaultMenus(nodes: any[]): any[] {
  return (nodes || [])
    .filter((n) => !isDefaultMenu(n.id) && !isDefaultMenu(n.menuCode) && n.label !== '工作台')
    .map((n) => ({
      ...n,
      children: n.children?.length ? stripDefaultMenus(n.children) : []
    }))
}

function filterLabelNode(value: string, data: { label?: string }) {
  if (!value) return true
  return String(data.label || '')
    .toLowerCase()
    .includes(value.trim().toLowerCase())
}

function applyValue(v?: PermissionModel) {
  if (!v) return
  model.menus = [...(v.menus || [])].filter((c) => !isDefaultMenu(c))
  model.buttons = [...(v.buttons || [])].filter((c) => c !== '*')
  model.dataScope = v.dataScope || 'self'
  model.deptIds = [...(v.deptIds || [])]
  model.warehouseIds = [...(v.warehouseIds || [])]
  allMenus.value = (v.menus || []).includes('*')
  allButtons.value = (v.buttons || []).includes('*')
  if (allButtons.value) model.buttons = buttonOptions.value.map((b) => b.code)
  allWarehouses.value =
    warehouses.value.length > 0 && model.warehouseIds.length >= warehouses.value.length
  setTimeout(async () => {
    if (menuTreeRef.value && !allMenus.value) menuTreeRef.value.setCheckedKeys(leafMenuKeys(model.menus))
    if (allMenus.value) menuTreeRef.value?.setCheckedKeys(collectAllIds(menuTree.value))
    allDepts.value = false
    if (deptTreeRef.value) deptTreeRef.value.setCheckedKeys(model.deptIds)
    menuTreeRef.value?.filter(menuKeyword.value)
    deptTreeRef.value?.filter(deptKeyword.value)
    if (model.dataScope === 'custom') {
      await nextTick()
      scopeDeptTreeRef.value?.setCheckedKeys(model.deptIds)
      scopeDeptTreeRef.value?.filter(scopeKeyword.value)
    }
  }, 100)
}

function leafMenuKeys(codes: string[]) {
  if (codes.includes('*')) return collectAllIds(menuTree.value)
  return codes.filter((c) => !isDefaultMenu(c))
}

function collectAllIds(nodes: any[]): string[] {
  const ids: string[] = []
  for (const n of nodes) {
    ids.push(String(n.id))
    if (n.children?.length) ids.push(...collectAllIds(n.children))
  }
  return ids
}

function toggleAllMenus(v: boolean) {
  if (v) {
    model.menus = ['*']
    menuTreeRef.value?.setCheckedKeys(collectAllIds(menuTree.value))
  } else {
    model.menus = []
    menuTreeRef.value?.setCheckedKeys([])
  }
  emitChange()
}

function toggleAllDepts(v: boolean) {
  if (v) {
    const ids = collectAllIds(deptTree.value)
    deptTreeRef.value?.setCheckedKeys(ids)
  } else {
    deptTreeRef.value?.setCheckedKeys([])
  }
  emitChange()
}

function toggleAllWarehouses(v: boolean) {
  model.warehouseIds = v ? warehouses.value.map((w) => w.id) : []
  emitChange()
}

function toggleAllButtons(v: boolean) {
  model.buttons = v ? buttonOptions.value.map((b) => b.code) : []
  emitChange()
}

function onMenuCheck() {
  allMenus.value = false
  emitChange()
}

function onDeptCheck() {
  allDepts.value = false
  emitChange()
}

function onWarehousesChange() {
  allWarehouses.value =
    warehouses.value.length > 0 && model.warehouseIds.length >= warehouses.value.length
  emitChange()
}

function onButtonsChange() {
  allButtons.value = false
  emitChange()
}

async function onDataScopeChange() {
  emitChange()
  if (model.dataScope === 'custom') {
    await nextTick()
    scopeDeptTreeRef.value?.setCheckedKeys(model.deptIds)
    scopeDeptTreeRef.value?.filter(scopeKeyword.value)
  }
}

function collectCheckedMenus(): string[] {
  if (allMenus.value) return ['*']
  const checked = menuTreeRef.value?.getCheckedKeys(false) || []
  const half = menuTreeRef.value?.getHalfCheckedKeys() || []
  return [...new Set([...checked, ...half])].filter((c) => !isDefaultMenu(c))
}

function collectCheckedDepts(): string[] {
  return (deptTreeRef.value?.getCheckedKeys(false) || []).map(String)
}

function collectScopeDepts(): string[] {
  if (model.dataScope !== 'custom') return []
  return (scopeDeptTreeRef.value?.getCheckedKeys(false) || []).map(String)
}

function buildModel(): PermissionModel {
  const menus = collectCheckedMenus()
  const deptIds = model.dataScope === 'custom' ? collectScopeDepts() : collectCheckedDepts()
  const buttons = allButtons.value
    ? ['*']
    : model.buttons.filter((c) => c !== '*')
  return {
    menus: allMenus.value ? ['*'] : menus,
    buttons,
    dataScope: model.dataScope,
    deptIds,
    warehouseIds: [...model.warehouseIds]
  }
}

function emitChange() {
  emit('change', buildModel())
}

defineExpose({ getPermissions: buildModel, emitChange })
</script>

<style scoped>
.permission-editor {
  padding: 0;
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.permission-tabs {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.permission-tabs :deep(.el-tabs__header) {
  margin-bottom: 8px;
  flex-shrink: 0;
}

.permission-tabs :deep(.el-tabs__nav-wrap) {
  margin-top: 0;
}

.permission-tabs :deep(.el-tabs__content) {
  flex: 1 1 auto;
  min-height: 0;
  overflow: hidden;
}

.permission-tabs :deep(.el-tab-pane) {
  height: 100%;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.perm-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
  flex-shrink: 0;
}

.perm-toolbar__search {
  width: 260px;
  flex: 0 0 260px;
}

.perm-check-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
}

.grid-checkbox {
  display: flex;
  margin-right: 0;
  margin-bottom: 4px;
  white-space: normal;
  height: auto;
  line-height: 1.5;
}

.scope-radio-list {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  width: 100%;
}

.scope-radio {
  margin-right: 0;
  height: auto;
  line-height: 1.5;
}

.scope-custom-divider {
  margin: 12px 0 8px;
  font-size: 12px;
  color: var(--meis-text-secondary);
}

.permission-tree-box {
  flex: 1 1 auto;
  min-height: 280px;
  max-height: none;
  height: auto;
}
</style>
