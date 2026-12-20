<template>
  <div class="lattice-wrap">
    <div ref="hostRef" class="canvas-host" :style="{ height: `${height}px` }">
      <div ref="overlayRef" class="overlay" />
    </div>
    <div v-if="selectedCaption" class="selected-cap">
      <span>类型 {{ selectedCaption.typeLabel }}</span>
      <span>名称 {{ selectedCaption.name }}</span>
      <span>历程链 {{ selectedCaption.chainNo }}</span>
    </div>
    <div class="hint">拖拽旋转 · 滚轮缩放 · 悬停或点击可看类型、名称、历程链</div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as THREE from 'three'
import { latticeNodeCaption } from '@/utils/purchaseHistory'

const props = withDefaults(
  defineProps<{
    nodes?: Record<string, unknown>[] | null
    edges?: Record<string, unknown>[] | null
    highlightId?: string
    height?: number
    showEvents?: boolean
    showParties?: boolean
  }>(),
  {
    nodes: () => [],
    edges: () => [],
    highlightId: '',
    height: 420,
    showEvents: false,
    showParties: false
  }
)

const emit = defineEmits<{
  (e: 'select-node', nodeId: string, nodeType: string): void
}>()

const hostRef = ref<HTMLDivElement | null>(null)
const overlayRef = ref<HTMLDivElement | null>(null)

let renderer: THREE.WebGLRenderer | null = null
let scene: THREE.Scene | null = null
let camera: THREE.PerspectiveCamera | null = null
let frame = 0
let meshes: { mesh: THREE.Mesh; raw: Record<string, unknown> }[] = []
let dragging = false
let moved = false
let lastX = 0
let lastY = 0
let hoverId = ''
const rot = { x: 0.4, y: 0.6 }
const pointerNdc = new THREE.Vector2()
let pointerInside = false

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

const selectedCaption = computed(() => {
  const id = props.highlightId
  if (!id) return null
  const raw = (props.nodes || []).find((n) => String(n.id) === id)
  return raw ? latticeNodeCaption(raw, props.nodes, props.edges) : null
})

function visibleNodes() {
  return (props.nodes || []).filter((n) => {
    const nt = String(n.node_type || '')
    if (nt === 'event' && !props.showEvents) return false
    if (nt.startsWith('party_') && !props.showParties) return false
    return true
  })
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
    if (o instanceof THREE.Line) {
      o.geometry.dispose()
      ;(o.material as THREE.Material).dispose()
    }
  }
  meshes = []
}

function resize() {
  if (!hostRef.value || !renderer || !camera) return
  const w = hostRef.value.clientWidth || 640
  const h = props.height
  renderer.setSize(w, h)
  camera.aspect = w / h
  camera.updateProjectionMatrix()
}

function ensureRenderer() {
  if (!hostRef.value) return
  if (!renderer) {
    renderer = new THREE.WebGLRenderer({ antialias: true })
    renderer.setPixelRatio(window.devicePixelRatio)
    hostRef.value.insertBefore(renderer.domElement, overlayRef.value)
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
}

function buildScene() {
  ensureRenderer()
  disposeSceneContent()
  if (!scene) return
  const nodes = visibleNodes()
  const allowed = new Set(nodes.map((n) => String(n.id)))
  const edges = (props.edges || []).filter(
    (e) => allowed.has(String(e.from)) && allowed.has(String(e.to))
  )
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
  const hl = props.highlightId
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
    scene.add(line)
  }
}

function projectMesh(mesh: THREE.Mesh) {
  if (!camera || !renderer) return null
  const v = mesh.position.clone()
  if (scene) v.applyEuler(scene.rotation)
  v.project(camera)
  if (v.z > 1) return null
  const w = renderer.domElement.clientWidth
  const h = renderer.domElement.clientHeight
  return {
    x: (v.x * 0.5 + 0.5) * w,
    y: (-v.y * 0.5 + 0.5) * h
  }
}

function updateOverlays() {
  const overlay = overlayRef.value
  if (!overlay || !renderer) return
  const parts: string[] = []
  for (const item of meshes) {
    if (String(item.raw.node_type || '') !== 'chain') continue
    const pos = projectMesh(item.mesh)
    if (!pos) continue
    const cap = latticeNodeCaption(item.raw, props.nodes, props.edges)
    parts.push(
      `<div class="chain-label" style="left:${pos.x}px;top:${pos.y}px">${escapeHtml(cap.chainNo)}</div>`
    )
  }
  if (pointerInside && hoverId && !dragging) {
    const hit = meshes.find((m) => String(m.raw.id) === hoverId)
    if (hit) {
      const pos = projectMesh(hit.mesh)
      if (pos) {
        const cap = latticeNodeCaption(hit.raw, props.nodes, props.edges)
        parts.push(
          `<div class="hover-tip" style="left:${pos.x + 12}px;top:${pos.y + 12}px">` +
            `<div>类型 ${escapeHtml(cap.typeLabel)}</div>` +
            `<div>名称 ${escapeHtml(cap.name)}</div>` +
            `<div>历程链 ${escapeHtml(cap.chainNo)}</div>` +
            `</div>`
        )
      }
    }
  }
  overlay.innerHTML = parts.join('')
}

function escapeHtml(text: string) {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

function raycastAt(clientX: number, clientY: number) {
  if (!camera || !renderer) return null
  const rect = renderer.domElement.getBoundingClientRect()
  pointerNdc.x = ((clientX - rect.left) / rect.width) * 2 - 1
  pointerNdc.y = -((clientY - rect.top) / rect.height) * 2 + 1
  const ray = new THREE.Raycaster()
  ray.setFromCamera(pointerNdc, camera)
  const hits = ray.intersectObjects(meshes.map((m) => m.mesh))
  if (!hits[0]) return null
  return (hits[0].object.userData.raw as Record<string, unknown>) || null
}

function animate() {
  frame = requestAnimationFrame(animate)
  if (!renderer || !scene || !camera) return
  scene.rotation.y = rot.y
  scene.rotation.x = rot.x
  renderer.render(scene, camera)
  updateOverlays()
}

function bindPointer() {
  if (!renderer) return
  const el = renderer.domElement
  el.addEventListener('pointerdown', (ev) => {
    dragging = true
    moved = false
    lastX = ev.clientX
    lastY = ev.clientY
  })
  window.addEventListener('pointerup', onUp)
  window.addEventListener('pointermove', onMove)
  el.addEventListener('pointermove', onHoverMove)
  el.addEventListener('pointerleave', onHoverLeave)
  el.addEventListener('wheel', (ev) => {
    if (!camera) return
    ev.preventDefault()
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
function onHoverMove(ev: PointerEvent) {
  pointerInside = true
  if (dragging) {
    hoverId = ''
    return
  }
  const raw = raycastAt(ev.clientX, ev.clientY)
  hoverId = raw ? String(raw.id) : ''
}
function onHoverLeave() {
  pointerInside = false
  hoverId = ''
}
function onClick(ev: MouseEvent) {
  if (moved) return
  const raw = raycastAt(ev.clientX, ev.clientY)
  if (!raw) return
  emit('select-node', String(raw.id), String(raw.node_type || 'doc'))
}

watch(
  () => [props.nodes, props.edges, props.highlightId, props.showEvents, props.showParties, props.height],
  () => buildScene(),
  { deep: true }
)

onMounted(() => {
  window.addEventListener('resize', resize)
  buildScene()
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  window.removeEventListener('pointerup', onUp)
  window.removeEventListener('pointermove', onMove)
  cancelAnimationFrame(frame)
  disposeSceneContent()
  renderer?.dispose()
  if (renderer?.domElement.parentElement) {
    renderer.domElement.parentElement.removeChild(renderer.domElement)
  }
  renderer = null
  scene = null
  camera = null
})
</script>

<style scoped>
.lattice-wrap {
  width: 100%;
}
.canvas-host {
  position: relative;
  width: 100%;
  border: 1px solid var(--el-border-color);
  border-radius: 6px;
  overflow: hidden;
  background: #f5f7fa;
}
.overlay {
  position: absolute;
  inset: 0;
  pointer-events: none;
}
.overlay :deep(.chain-label) {
  position: absolute;
  transform: translate(-50%, -140%);
  padding: 1px 6px;
  border-radius: 4px;
  background: rgba(64, 158, 255, 0.92);
  color: #fff;
  font-size: 12px;
  line-height: 18px;
  white-space: nowrap;
}
.overlay :deep(.hover-tip) {
  position: absolute;
  z-index: 2;
  min-width: 140px;
  padding: 6px 8px;
  border-radius: 4px;
  background: rgba(48, 49, 51, 0.92);
  color: #fff;
  font-size: 12px;
  line-height: 18px;
  white-space: nowrap;
}
.selected-cap {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}
.hint {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
