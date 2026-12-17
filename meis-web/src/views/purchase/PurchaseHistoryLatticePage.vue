<template>
  <div class="hist-lattice page-view--scroll">
    <el-alert
      title="立体探索（实验）：同一历程网数据的三维点阵浏览；点击对象展开全关联接续链与平面泳道（PUR-HIST-NET-01 §6）"
      type="warning"
      show-icon
      :closable="false"
      class="mb"
    />
    <el-card shadow="never" class="mb">
      <el-form inline>
        <el-form-item label="ChainId">
          <el-input v-model="chainId" clearable style="width: 300px" />
        </el-form-item>
        <el-form-item label="图层">
          <el-checkbox v-model="showEvents">事件</el-checkbox>
          <el-checkbox v-model="showParties">参与方</el-checkbox>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="reload">加载</el-button>
          <el-button @click="goNetwork">历程网</el-button>
          <el-button @click="goChain">历程链</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <div class="layout">
      <div>
        <div ref="hostRef" class="canvas-host" v-loading="loading" />
        <div class="hint muted">拖拽旋转 · 滚轮缩放 · 点击节点展开关联链与泳道</div>
      </div>
      <el-card shadow="never" class="side">
        <PurchaseHistoryFocusPanel
          :node-id="focusNodeId"
          :node-type="focusNodeType"
          @loaded="onFocusLoaded"
          @clear="clearFocus"
          @open-chain="goChainById"
          @select-node="onSelectNode"
        />
      </el-card>
    </div>

    <el-card v-if="focusPayload?.swimlanes" shadow="never" class="mt">
      <template #header>平面泳道投影（与立体同源）</template>
      <PurchaseHistorySwimlane
        :swimlanes="(focusPayload.swimlanes as SwimLane[]) || []"
        :highlight-node-id="String(focusPayload.highlight_node_id || focusNodeId)"
        @open-chain="goChainById"
        @select-node="onSelectNode"
      />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import * as THREE from 'three'
import http from '@/api/http'
import PurchaseHistoryFocusPanel from '@/components/purchase/PurchaseHistoryFocusPanel.vue'
import PurchaseHistorySwimlane from '@/components/purchase/PurchaseHistorySwimlane.vue'
import type { SwimLane } from '@/components/purchase/PurchaseHistorySwimlane.vue'

const route = useRoute()
const router = useRouter()
const chainId = ref('')
const loading = ref(false)
const hostRef = ref<HTMLDivElement | null>(null)
const focusNodeId = ref('')
const focusNodeType = ref('')
const focusPayload = ref<Record<string, unknown> | null>(null)
const showEvents = ref(false)
const showParties = ref(false)
const lastNodes = ref<Record<string, unknown>[]>([])
const lastEdges = ref<Record<string, unknown>[]>([])

let renderer: THREE.WebGLRenderer | null = null
let scene: THREE.Scene | null = null
let camera: THREE.PerspectiveCamera | null = null
let frame = 0
let meshes: { mesh: THREE.Mesh; raw: Record<string, unknown> }[] = []
let dragging = false
let moved = false
let lastX = 0
let lastY = 0
const rot = { x: 0.4, y: 0.6 }

const colorByType: Record<string, number> = {
  chain: 0x409eff,
  attempt: 0x67c23a,
  doc: 0xe6a23c,
  doc_item: 0x909399,
  split_line: 0xb88230,
  device: 0xf56c6c,
  event: 0x95d475,
  party_person: 0x9b59b6,
  party_supplier: 0x8e44ad,
  party_manufacturer: 0x6c3483
}

async function reload() {
  if (!chainId.value) {
    ElMessage.warning('请填写 chainId')
    return
  }
  loading.value = true
  try {
    const { data } = await http.get('/purchase/history/network', {
      params: { chainId: chainId.value, projection: 'chain' }
    })
    const body = (data?.data ?? data) as Record<string, unknown>
    lastNodes.value = (body.nodes as Record<string, unknown>[]) || []
    lastEdges.value = (body.edges as Record<string, unknown>[]) || []
    rebuildFilteredScene()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

function rebuildFilteredScene() {
  const nodes = lastNodes.value.filter((n) => {
    const nt = String(n.node_type || '')
    if (nt === 'event' && !showEvents.value) return false
    if (nt.startsWith('party_') && !showParties.value) return false
    return true
  })
  const allowed = new Set(nodes.map((n) => String(n.id)))
  const edges = lastEdges.value.filter(
    (e) => allowed.has(String(e.from)) && allowed.has(String(e.to))
  )
  buildScene(nodes, edges)
}

function buildScene(nodes: Record<string, unknown>[], edges: Record<string, unknown>[]) {
  disposeSceneContent()
  if (!hostRef.value) return
  if (!renderer) {
    renderer = new THREE.WebGLRenderer({ antialias: true })
    renderer.setPixelRatio(window.devicePixelRatio)
    hostRef.value.appendChild(renderer.domElement)
    scene = new THREE.Scene()
    scene.background = new THREE.Color(0xf5f7fa)
    camera = new THREE.PerspectiveCamera(55, 1, 0.1, 2000)
    camera.position.set(0, 40, 120)
    const light = new THREE.DirectionalLight(0xffffff, 1)
    light.position.set(40, 80, 60)
    scene.add(light)
    scene.add(new THREE.AmbientLight(0xffffff, 0.55))
    bindPointer()
    animate()
  }
  resize()

  const stageIndex: Record<string, number> = {
    apply: 0,
    package: 1,
    bid: 2,
    contract: 3,
    acceptance: 4,
    pre_ledger: 5,
    entry: 6
  }
  const pos = new Map<string, THREE.Vector3>()
  const hl = focusNodeId.value
  nodes.forEach((n, i) => {
    const id = String(n.id)
    const stage = String(n.stage || '')
    const sx = (stageIndex[stage] ?? (String(n.node_type) === 'device' ? 7 : i % 7)) * 18 - 54
    const sy =
      String(n.node_type) === 'attempt'
        ? 20
        : String(n.node_type) === 'device'
          ? -18
          : String(n.node_type) === 'split_line'
            ? -8
            : 0
    const sz = (i % 9) * 10 - 40
    const v = new THREE.Vector3(sx, sy, sz)
    pos.set(id, v)
    const geo = new THREE.SphereGeometry(
      id === hl ? 3.8 : String(n.node_type) === 'chain' ? 3.2 : 2.2,
      16,
      16
    )
    const mat = new THREE.MeshStandardMaterial({
      color: colorByType[String(n.node_type)] ?? 0x909399,
      emissive: id === hl ? 0x224466 : 0x000000,
      emissiveIntensity: id === hl ? 0.35 : 0
    })
    const mesh = new THREE.Mesh(geo, mat)
    mesh.position.copy(v)
    mesh.userData.raw = n
    scene!.add(mesh)
    meshes.push({ mesh, raw: n })
  })
  for (const e of edges) {
    const a = pos.get(String(e.from))
    const b = pos.get(String(e.to))
    if (!a || !b) continue
    const geo = new THREE.BufferGeometry().setFromPoints([a, b])
    const line = new THREE.Line(geo, new THREE.LineBasicMaterial({ color: 0xb0b3b8 }))
    scene!.add(line)
  }
}

function disposeSceneContent() {
  if (!scene) return
  const keep = new Set(['AmbientLight', 'DirectionalLight'])
  const toRemove: THREE.Object3D[] = []
  scene.traverse((o) => {
    if (o === scene) return
    if (keep.has(o.type)) return
    if (o.parent === scene) toRemove.push(o)
  })
  for (const o of toRemove) {
    scene.remove(o)
    if (o instanceof THREE.Mesh) {
      o.geometry.dispose()
      ;(o.material as THREE.Material).dispose()
    }
  }
  meshes = []
}

function animate() {
  frame = requestAnimationFrame(animate)
  if (!renderer || !scene || !camera || !hostRef.value) return
  const g = scene
  g.rotation.y = rot.y
  g.rotation.x = rot.x
  renderer.render(scene, camera)
}

function resize() {
  if (!hostRef.value || !renderer || !camera) return
  const w = hostRef.value.clientWidth
  const h = 520
  renderer.setSize(w, h)
  camera.aspect = w / h
  camera.updateProjectionMatrix()
}

function bindPointer() {
  if (!hostRef.value || !renderer) return
  const el = renderer.domElement
  el.addEventListener('pointerdown', (ev) => {
    dragging = true
    moved = false
    lastX = ev.clientX
    lastY = ev.clientY
  })
  window.addEventListener('pointerup', onUp)
  window.addEventListener('pointermove', onMove)
  el.addEventListener('wheel', (ev) => {
    if (!camera) return
    camera.position.z = Math.min(240, Math.max(40, camera.position.z + ev.deltaY * 0.08))
  })
  el.addEventListener('click', onClick)
}

function onUp() {
  dragging = false
}
function onMove(ev: PointerEvent) {
  if (!dragging) return
  const dx = ev.clientX - lastX
  const dy = ev.clientY - lastY
  if (Math.abs(dx) + Math.abs(dy) > 3) moved = true
  rot.y += dx * 0.005
  rot.x += dy * 0.005
  lastX = ev.clientX
  lastY = ev.clientY
}
function onClick(ev: MouseEvent) {
  if (moved) return
  if (!camera || !renderer || !scene) return
  const rect = renderer.domElement.getBoundingClientRect()
  const x = ((ev.clientX - rect.left) / rect.width) * 2 - 1
  const y = -((ev.clientY - rect.top) / rect.height) * 2 + 1
  const ray = new THREE.Raycaster()
  ray.setFromCamera(new THREE.Vector2(x, y), camera)
  const hits = ray.intersectObjects(meshes.map((m) => m.mesh))
  if (hits[0]) {
    const raw = (hits[0].object.userData.raw as Record<string, unknown>) || null
    if (!raw) return
    onSelectNode(String(raw.id), String(raw.node_type || 'doc'))
  }
}

function onSelectNode(nodeId: string, nodeType: string) {
  focusNodeId.value = nodeId
  focusNodeType.value = nodeType
}

function onFocusLoaded(p: Record<string, unknown>) {
  focusPayload.value = p
  const hl = String(p.highlight_node_id || focusNodeId.value || '')
  if (hl.startsWith('event:')) showEvents.value = true
  if (hl.startsWith('party_')) showParties.value = true
  const nodes = (p.nodes as Record<string, unknown>[]) || []
  const edges = (p.edges as Record<string, unknown>[]) || []
  if (nodes.length) {
    lastNodes.value = nodes
    lastEdges.value = edges
    rebuildFilteredScene()
  }
}

function clearFocus() {
  focusNodeId.value = ''
  focusNodeType.value = ''
  focusPayload.value = null
  void reload()
}

function goNetwork() {
  void router.push({
    path: '/purchase/history/network',
    query: {
      chainId: chainId.value,
      focus: focusNodeId.value || undefined,
      focusType: focusNodeType.value || undefined
    }
  })
}
function goChain() {
  void router.push({ path: '/purchase/history/chain', query: { chainId: chainId.value } })
}
function goChainById(id: string) {
  void router.push({ path: '/purchase/history/chain', query: { chainId: id } })
}

watch([showEvents, showParties], () => {
  if (lastNodes.value.length) rebuildFilteredScene()
})

watch(
  () => route.query,
  (q) => {
    if (q.chainId) {
      chainId.value = String(q.chainId)
      void reload()
    }
    if (q.focus) {
      focusNodeId.value = String(q.focus)
      focusNodeType.value = q.focusType ? String(q.focusType) : ''
    }
  },
  { immediate: true }
)

onMounted(() => {
  window.addEventListener('resize', resize)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  window.removeEventListener('pointerup', onUp)
  window.removeEventListener('pointermove', onMove)
  cancelAnimationFrame(frame)
  disposeSceneContent()
  renderer?.dispose()
  renderer = null
  scene = null
  camera = null
})
</script>

<style scoped>
.mb {
  margin-bottom: 12px;
}
.mt {
  margin-top: 12px;
}
.layout {
  display: grid;
  grid-template-columns: 1fr 360px;
  gap: 12px;
  align-items: start;
}
.side {
  min-height: 520px;
}
.canvas-host {
  width: 100%;
  height: 520px;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  overflow: hidden;
  background: #f5f7fa;
}
.hint {
  margin-top: 8px;
  font-size: 12px;
}
.muted {
  color: var(--el-text-color-secondary);
}
@media (max-width: 1100px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
