<template>
  <div ref="rootRef" class="sandbox" :class="{ 'is-fs': fullscreen }">
    <div class="sandbox-bar">
      <span>X 时间</span>
      <span>Y 阶段</span>
      <span>Z 交叉抬线</span>
      <label class="axis-scale">
        时间轴
        <input v-model.number="xScale" type="range" min="0.5" max="2.5" step="0.1" aria-label="拉伸时间轴">
      </label>
      <label class="axis-scale">
        阶段轴
        <input v-model.number="yScale" type="range" min="0.5" max="2.5" step="0.1" aria-label="拉伸阶段轴">
      </label>
      <button type="button" class="bar-btn" :class="{ 'is-on': pickingPivot }" @click="startPickPivot">
        设置旋转中心
      </button>
      <button type="button" class="bar-btn" @click="resetPivot">回到原点</button>
      <span class="hint">{{ pickingPivot ? '请在平面上点击旋转中心' : '拖空白处旋转 · 右键平移 · 滚轮缩放 · 点击节点查看详情' }}</span>
      <button type="button" class="fs-btn" @click="toggleChartFullscreen">
        {{ fullscreen ? '退出全屏' : '全屏' }}
      </button>
    </div>
    <el-empty v-if="!layout.nodes.length" description="暂无采购历程时间点" :image-size="56" />
    <div v-else ref="hostRef" class="sandbox-host">
      <div ref="overlayRef" class="sandbox-overlay" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessageBox } from 'element-plus'
import * as THREE from 'three'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import { buildPurchaseSandboxLayout, type SandboxNode, type SandboxPoint } from '@/utils/purchaseSandboxLayout'

const props = withDefaults(
  defineProps<{
    events?: Record<string, unknown>[]
    edges?: Record<string, unknown>[]
    highlightId?: string
  }>(),
  {
    events: () => [],
    edges: () => [],
    highlightId: ''
  }
)

const emit = defineEmits<{
  (e: 'select', row: Record<string, unknown>): void
}>()

const SCALE_MIN = 0.5
const SCALE_MAX = 2.5
const ORIGIN = { x: 0, y: 0, z: 0 }
const NODE_RADIUS = 0.28
const HIT_RADIUS = 0.52
const TARGET_PX = 9

const rootRef = ref<HTMLElement | null>(null)
const hostRef = ref<HTMLElement | null>(null)
const overlayRef = ref<HTMLElement | null>(null)
const fullscreen = ref(false)
const xScale = ref(1)
const yScale = ref(1)
const pickingPivot = ref(false)

const layout = computed(() => buildPurchaseSandboxLayout(props.events, props.edges))

let renderer: THREE.WebGLRenderer | null = null
let scene: THREE.Scene | null = null
let camera: THREE.PerspectiveCamera | null = null
let controls: OrbitControls | null = null
let frame = 0
let nodeMeshes: { mesh: THREE.Mesh; visual: THREE.Mesh; node: SandboxNode; radius: number }[] = []
let liveLinks: { line: THREE.Line; points: SandboxPoint[]; dashed: boolean }[] = []
let pivotMarker: THREE.Mesh | null = null
let resizeObs: ResizeObserver | null = null
const pointerNdc = new THREE.Vector2()
let pointerDown = { x: 0, y: 0, moved: false }
let cameraReady = false
let rotating = false
let customPivot: { x: number; y: number; z: number } | null = null
let confirmingPivot = false

function clampScale(v: number) {
  const n = Number(v)
  if (!Number.isFinite(n)) return 1
  return Math.min(SCALE_MAX, Math.max(SCALE_MIN, n))
}

function scaledX(x: number) {
  return x * clampScale(xScale.value)
}

function scaledY(y: number) {
  return y * clampScale(yScale.value)
}

function pinOrigin() {
  if (!controls) return
  controls.target.set(ORIGIN.x, ORIGIN.y, ORIGIN.z)
}

function pinPivot() {
  if (!controls) return
  if (!customPivot) {
    pinOrigin()
    return
  }
  controls.target.set(customPivot.x, customPivot.y, customPivot.z)
}

function resetPivot() {
  pickingPivot.value = false
  customPivot = null
  pinOrigin()
  controls?.update()
  syncPivotMarker()
  writePivotDataset()
}

function startPickPivot() {
  pickingPivot.value = true
  if (controls) controls.enabled = false
}

function writePivotDataset() {
  if (!rootRef.value || !controls) return
  rootRef.value.dataset.pivotMode = customPivot ? 'picked' : 'origin'
  rootRef.value.dataset.pickingPivot = pickingPivot.value ? '1' : '0'
  rootRef.value.dataset.pivotX = controls.target.x.toFixed(2)
  rootRef.value.dataset.pivotY = controls.target.y.toFixed(2)
  rootRef.value.dataset.pivotZ = controls.target.z.toFixed(2)
  rootRef.value.dataset.targetX = controls.target.x.toFixed(2)
  rootRef.value.dataset.targetY = controls.target.y.toFixed(2)
  rootRef.value.dataset.targetZ = controls.target.z.toFixed(2)
}

function canvasViewHeight() {
  if (!renderer) return 360
  const cssH = renderer.domElement.clientHeight
  if (cssH >= 80) return cssH
  const bufH = renderer.domElement.height / Math.max(1, renderer.getPixelRatio())
  return Math.max(360, bufH)
}

function worldRadiusForDistance(dist: number) {
  if (!camera || !renderer) return NODE_RADIUS
  const h = canvasViewHeight()
  const worldH = 2 * Math.max(dist, 0.2) * Math.tan(THREE.MathUtils.degToRad(camera.fov) / 2)
  return Math.max(0.04, TARGET_PX * (worldH / h))
}

function keepNodeScreenSize() {
  if (!camera) return
  let sample = TARGET_PX
  for (const item of nodeMeshes) {
    const dist = camera.position.distanceTo(item.visual.position)
    const radius = worldRadiusForDistance(dist)
    item.radius = radius
    item.visual.scale.setScalar(radius / NODE_RADIUS)
    item.mesh.scale.setScalar(radius / HIT_RADIUS)
    item.visual.position.y = radius
    item.mesh.position.y = radius
    sample = radius
  }
  syncLinksToNodes()
  if (rootRef.value && nodeMeshes[0] && camera && renderer) {
    camera.updateMatrixWorld()
    const item = nodeMeshes[0]
    const c = item.visual.position.clone().project(camera)
    const edge = item.visual.position.clone()
    edge.y += item.radius
    edge.project(camera)
    const h = canvasViewHeight()
    rootRef.value.dataset.nodeScreenPx = (Math.abs(edge.y - c.y) * 0.5 * h).toFixed(2)
    rootRef.value.dataset.nodeScale = sample.toFixed(3)
    rootRef.value.dataset.nodeCenterY = item.visual.position.y.toFixed(3)
  }
}

function radiusNear(x: number, y: number) {
  let best = nodeMeshes[0]
  let bestD = Infinity
  for (const item of nodeMeshes) {
    const d = Math.hypot(item.node.x - x, item.node.y - y)
    if (d < bestD) {
      bestD = d
      best = item
    }
  }
  return best?.radius || NODE_RADIUS
}

function syncLinksToNodes() {
  for (const item of liveLinks) {
    const pts = item.points
    if (pts.length < 2) continue
    const r0 = radiusNear(pts[0].x, pts[0].y)
    const r1 = radiusNear(pts[pts.length - 1].x, pts[pts.length - 1].y)
    const liftPad = Math.max(r0, r1)
    const pos = item.line.geometry.getAttribute('position') as THREE.BufferAttribute
    for (let i = 0; i < pts.length; i++) {
      const p = pts[i]
      const t = pts.length === 1 ? 0 : i / (pts.length - 1)
      let y = r0 + (r1 - r0) * t
      if (i === 0) y = r0
      else if (i === pts.length - 1) y = r1
      else if (p.z > 0.01) y = p.z + liftPad
      pos.setXYZ(i, scaledX(p.x), y, scaledY(p.y))
    }
    pos.needsUpdate = true
    item.line.geometry.computeBoundingSphere()
    if (item.dashed) item.line.computeLineDistances()
  }
}

function syncPivotMarker() {
  if (!scene) return
  if (pivotMarker) {
    scene.remove(pivotMarker)
    pivotMarker.geometry.dispose()
    ;(pivotMarker.material as THREE.Material).dispose()
    pivotMarker = null
  }
  if (!customPivot) return
  pivotMarker = new THREE.Mesh(
    new THREE.RingGeometry(0.28, 0.42, 24),
    new THREE.MeshBasicMaterial({ color: 0x1d4ed8, side: THREE.DoubleSide })
  )
  pivotMarker.rotation.x = -Math.PI / 2
  pivotMarker.position.set(customPivot.x, 0.03, customPivot.z)
  pivotMarker.name = 'pivot'
  scene.add(pivotMarker)
}

function clearSceneObjects() {
  if (!scene) return
  const keep = new Set(['amb', 'key'])
  const drop: THREE.Object3D[] = []
  scene.traverse((obj) => {
    if (obj !== scene && !keep.has(obj.name) && obj.parent === scene) drop.push(obj)
  })
  for (const obj of drop) {
    scene.remove(obj)
    obj.traverse((child) => {
      const mesh = child as THREE.Mesh
      mesh.geometry?.dispose?.()
      const mat = mesh.material as THREE.Material | THREE.Material[] | undefined
      if (Array.isArray(mat)) mat.forEach((m) => m.dispose())
      else mat?.dispose?.()
    })
  }
  nodeMeshes = []
  liveLinks = []
  pivotMarker = null
}

function addLine(points: SandboxPoint[], color: number, dashed: boolean) {
  if (!scene || points.length < 2) return
  const verts = points.map((p) => new THREE.Vector3(scaledX(p.x), p.z, scaledY(p.y)))
  const geo = new THREE.BufferGeometry().setFromPoints(verts)
  const mat = dashed
    ? new THREE.LineDashedMaterial({ color, dashSize: 0.35, gapSize: 0.22 })
    : new THREE.LineBasicMaterial({ color })
  const line = new THREE.Line(geo, mat)
  if (dashed) line.computeLineDistances()
  scene.add(line)
  liveLinks.push({ line, points, dashed })
}

function rebuild() {
  if (!scene || !camera || !controls) return
  clearSceneObjects()
  const lay = layout.value
  const width = Math.max(1, scaledX(lay.width))
  const depth = Math.max(1, scaledY(lay.depth))
  const floor = new THREE.Mesh(
    new THREE.PlaneGeometry(width + 4, depth + 4),
    new THREE.MeshBasicMaterial({ color: 0xf7fafc, side: THREE.DoubleSide })
  )
  floor.rotation.x = -Math.PI / 2
  floor.position.set(width / 2, -0.02, depth / 2)
  scene.add(floor)

  const grid = new THREE.GridHelper(Math.max(width, depth) + 4, 16, 0xd0d7e2, 0xe6ebf2)
  grid.position.set(width / 2, 0, depth / 2)
  scene.add(grid)

  for (const lane of lay.lanes) {
    const geo = new THREE.BufferGeometry().setFromPoints([
      new THREE.Vector3(0, 0.01, scaledY(lane.y)),
      new THREE.Vector3(width, 0.01, scaledY(lane.y))
    ])
    scene.add(new THREE.Line(geo, new THREE.LineBasicMaterial({ color: 0xcbd5e1 })))
  }

  for (const link of lay.links) addLine(link.points, link.color, link.dashed)

  for (const node of lay.nodes) {
    const hot = node.id === props.highlightId
    const mat = new THREE.MeshStandardMaterial({
      color: node.color,
      emissive: hot ? 0x1d4ed8 : 0x000000,
      emissiveIntensity: hot ? 0.45 : 0
    })
    const mesh = new THREE.Mesh(new THREE.SphereGeometry(NODE_RADIUS, 16, 12), mat)
    mesh.position.set(scaledX(node.x), NODE_RADIUS, scaledY(node.y))
    mesh.userData.node = node
    scene.add(mesh)
    const hit = new THREE.Mesh(
      new THREE.SphereGeometry(HIT_RADIUS, 8, 6),
      new THREE.MeshBasicMaterial({ visible: false })
    )
    hit.position.copy(mesh.position)
    hit.userData.node = node
    scene.add(hit)
    nodeMeshes.push({ mesh: hit, visual: mesh, node, radius: NODE_RADIUS })
  }

  if (rootRef.value) {
    rootRef.value.dataset.nodeCount = String(lay.nodes.length)
    rootRef.value.dataset.liftCount = String(lay.liftCount)
    rootRef.value.dataset.laneCount = String(lay.lanes.length)
    rootRef.value.dataset.xScale = String(clampScale(xScale.value))
    rootRef.value.dataset.yScale = String(clampScale(yScale.value))
  }
  writePivotDataset()
  keepNodeScreenSize()
  if (!cameraReady) {
    const span = Math.max(width, depth, 28)
    pinPivot()
    camera.position.set(span * 0.55, span * 0.72, span * 0.78)
    camera.far = Math.max(400, span * 8)
    camera.updateProjectionMatrix()
    controls.update()
    cameraReady = true
    keepNodeScreenSize()
  }
  syncPivotMarker()
  updateOverlay()
}

function project(x: number, y: number, z: number) {
  if (!camera || !renderer) return null
  const v = new THREE.Vector3(scaledX(x), z, scaledY(y))
  v.project(camera)
  if (v.z > 1) return null
  const w = renderer.domElement.clientWidth
  const h = renderer.domElement.clientHeight
  return { x: (v.x * 0.5 + 0.5) * w, y: (-v.y * 0.5 + 0.5) * h }
}

function escapeHtml(s: string) {
  return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
}

function updateOverlay() {
  const overlay = overlayRef.value
  if (!overlay) return
  const lay = layout.value
  const parts: string[] = []
  const hostW = overlay.clientWidth
  const hostH = overlay.clientHeight
  const accept = (p: { x: number; y: number } | null, gap: number, placed: { x: number; y: number }[]) => {
    if (!p || p.x < 8 || p.y < 8 || p.x > hostW - 8 || p.y > hostH - 8) return false
    if (placed.some((q) => Math.hypot(p.x - q.x, p.y - q.y) < gap)) return false
    placed.push(p)
    return true
  }
  const lanePlaced: { x: number; y: number }[] = []
  const tickPlaced: { x: number; y: number }[] = []
  const xPad = 1.2 / Math.max(clampScale(xScale.value), 0.5)
  const yPad = 1.1 / Math.max(clampScale(yScale.value), 0.5)
  for (const lane of lay.lanes) {
    const p = project(-xPad, lane.y, 0)
    if (!accept(p, 18, lanePlaced) || !p) continue
    parts.push(`<div class="lane-label" style="left:${p.x}px;top:${p.y}px">${escapeHtml(lane.label)}</div>`)
  }
  for (const tick of lay.ticks) {
    const p = project(tick.x, -yPad, 0)
    if (!accept(p, 36, tickPlaced) || !p) continue
    parts.push(`<div class="tick-label" style="left:${p.x}px;top:${p.y}px">${escapeHtml(tick.label)}</div>`)
  }
  const axisX = project(lay.width + 0.8 / Math.max(clampScale(xScale.value), 0.5), -yPad, 0)
  const axisY = project(-xPad, lay.depth + 0.8 / Math.max(clampScale(yScale.value), 0.5), 0)
  if (accept(axisX, 28, tickPlaced) && axisX) parts.push(`<div class="axis-label" style="left:${axisX.x}px;top:${axisX.y}px">时间</div>`)
  if (accept(axisY, 28, lanePlaced) && axisY) parts.push(`<div class="axis-label" style="left:${axisY.x}px;top:${axisY.y}px">阶段</div>`)
  overlay.innerHTML = parts.join('')
}

function resize() {
  if (!renderer || !camera || !hostRef.value) return
  const w = Math.max(320, hostRef.value.clientWidth)
  const h = Math.max(360, hostRef.value.clientHeight)
  camera.aspect = w / h
  camera.updateProjectionMatrix()
  renderer.setSize(w, h, false)
}

function animate() {
  frame = requestAnimationFrame(animate)
  if (rotating) pinPivot()
  controls?.update()
  keepNodeScreenSize()
  if (renderer && scene && camera) renderer.render(scene, camera)
  writePivotDataset()
  updateOverlay()
}

function setRay(clientX: number, clientY: number) {
  if (!camera || !renderer) return null
  const rect = renderer.domElement.getBoundingClientRect()
  pointerNdc.x = ((clientX - rect.left) / rect.width) * 2 - 1
  pointerNdc.y = -((clientY - rect.top) / rect.height) * 2 + 1
  const ray = new THREE.Raycaster()
  ray.setFromCamera(pointerNdc, camera)
  return ray
}

function raycast(clientX: number, clientY: number) {
  const ray = setRay(clientX, clientY)
  if (!ray) return null
  const hits = ray.intersectObjects(nodeMeshes.map((m) => m.mesh))
  const node = hits[0]?.object.userData.node as SandboxNode | undefined
  return node || null
}

function pickPlanePoint(clientX: number, clientY: number) {
  const ray = setRay(clientX, clientY)
  if (!ray) return null
  const hit = new THREE.Vector3()
  const plane = new THREE.Plane(new THREE.Vector3(0, 1, 0), 0)
  if (!ray.ray.intersectPlane(plane, hit)) return null
  return { x: hit.x, y: 0, z: hit.z }
}

async function confirmPickedPivot(clientX: number, clientY: number) {
  if (confirmingPivot) return
  const point = pickPlanePoint(clientX, clientY)
  if (!point) return
  confirmingPivot = true
  try {
    await ElMessageBox.confirm('是否确认选择该点作为旋转中心？', '设置旋转中心', {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      type: 'info'
    })
    customPivot = point
    pickingPivot.value = false
    if (controls) controls.enabled = true
    pinPivot()
    controls?.update()
    syncPivotMarker()
    writePivotDataset()
  } catch {
    pickingPivot.value = true
    if (controls) controls.enabled = false
  } finally {
    confirmingPivot = false
  }
}

function focusHighlight() {
  if (!controls) return
  if (!cameraReady) pinPivot()
  controls.update()
}

function mountScene() {
  if (!hostRef.value || renderer) return
  const w = Math.max(320, hostRef.value.clientWidth)
  const h = Math.max(360, hostRef.value.clientHeight || 420)
  scene = new THREE.Scene()
  scene.background = new THREE.Color(0xf8fafc)
  camera = new THREE.PerspectiveCamera(42, w / h, 0.1, 200)
  renderer = new THREE.WebGLRenderer({ antialias: true })
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2))
  renderer.setSize(w, h, false)
  renderer.domElement.setAttribute('aria-label', '采购沙盘')
  renderer.domElement.tabIndex = 0
  hostRef.value.appendChild(renderer.domElement)
  controls = new OrbitControls(camera, renderer.domElement)
  controls.enableDamping = true
  controls.dampingFactor = 0.08
  controls.screenSpacePanning = true
  controls.maxPolarAngle = Math.PI * 0.49
  const amb = new THREE.AmbientLight(0xffffff, 0.85)
  amb.name = 'amb'
  scene.add(amb)
  const key = new THREE.DirectionalLight(0xffffff, 0.7)
  key.name = 'key'
  key.position.set(8, 16, 10)
  scene.add(key)

  const el = renderer.domElement
  el.addEventListener(
    'pointerdown',
    (ev) => {
      pointerDown = { x: ev.clientX, y: ev.clientY, moved: false }
      if (pickingPivot.value) return
      if (ev.button === 0) {
        rotating = true
        pinPivot()
        controls?.update()
      }
    },
    true
  )
  el.addEventListener('pointermove', (ev) => {
    if (Math.abs(ev.clientX - pointerDown.x) + Math.abs(ev.clientY - pointerDown.y) > 4) {
      pointerDown.moved = true
    }
  })
  const stopRotate = () => {
    rotating = false
  }
  el.addEventListener('pointerup', stopRotate)
  el.addEventListener('pointercancel', stopRotate)
  el.addEventListener('click', (ev) => {
    if (pointerDown.moved) return
    if (pickingPivot.value) {
      void confirmPickedPivot(ev.clientX, ev.clientY)
      return
    }
    const node = raycast(ev.clientX, ev.clientY)
    if (node) emit('select', node.raw)
  })

  resizeObs = new ResizeObserver(() => resize())
  resizeObs.observe(hostRef.value)
  rebuild()
  animate()
}

function disposeScene() {
  cancelAnimationFrame(frame)
  resizeObs?.disconnect()
  resizeObs = null
  controls?.dispose()
  controls = null
  clearSceneObjects()
  renderer?.dispose()
  renderer?.domElement.remove()
  renderer = null
  scene = null
  camera = null
  cameraReady = false
  rotating = false
  pickingPivot.value = false
}

function toggleChartFullscreen() {
  const el = rootRef.value
  if (!el) return
  if (document.fullscreenElement === el) void document.exitFullscreen()
  else void el.requestFullscreen?.()
}

function onFsChange() {
  fullscreen.value = document.fullscreenElement === rootRef.value
  nextTick(() => resize())
}

onMounted(() => {
  document.addEventListener('fullscreenchange', onFsChange)
  nextTick(() => mountScene())
})

onBeforeUnmount(() => {
  document.removeEventListener('fullscreenchange', onFsChange)
  if (document.fullscreenElement === rootRef.value) void document.exitFullscreen()
  disposeScene()
})

watch(
  () => [props.events, props.edges],
  () => {
    cameraReady = false
    if (!renderer) nextTick(() => mountScene())
    else rebuild()
    focusHighlight()
  }
)

watch(
  () => props.highlightId,
  () => {
    if (!renderer) return
    rebuild()
    focusHighlight()
  }
)

watch([xScale, yScale], () => {
  const nx = clampScale(xScale.value)
  const ny = clampScale(yScale.value)
  if (nx !== xScale.value) xScale.value = nx
  if (ny !== yScale.value) yScale.value = ny
  if (!renderer) return
  rebuild()
  pinPivot()
  controls?.update()
})

watch(pickingPivot, (on) => {
  if (controls) controls.enabled = !on
  if (rootRef.value) rootRef.value.dataset.pickingPivot = on ? '1' : '0'
})

defineExpose({ toggleChartFullscreen })
</script>

<style scoped>
.sandbox {
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
  min-height: 420px;
}
.sandbox.is-fs {
  background: #fff;
  padding: 8px;
}
.sandbox-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  padding: 8px 10px;
  font-size: 12px;
  color: #334155;
}
.axis-scale {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.axis-scale input {
  width: 88px;
}
.hint {
  color: #64748b;
}
.bar-btn,
.fs-btn {
  border: 1px solid #d0d7e2;
  background: #fff;
  border-radius: 4px;
  padding: 2px 8px;
  cursor: pointer;
}
.bar-btn.is-on {
  border-color: #1d4ed8;
  color: #1d4ed8;
}
.fs-btn {
  margin-left: auto;
}
.sandbox-host {
  position: relative;
  height: 460px;
}
.sandbox.is-fs .sandbox-host {
  height: calc(100vh - 56px);
}
.sandbox-host :deep(canvas) {
  display: block;
  width: 100%;
  height: 100%;
}
.sandbox-overlay {
  position: absolute;
  inset: 0;
  pointer-events: none;
  overflow: hidden;
}
.sandbox-overlay :deep(.lane-label),
.sandbox-overlay :deep(.tick-label),
.sandbox-overlay :deep(.axis-label) {
  position: absolute;
  transform: translate(-50%, -50%);
  font-size: 11px;
  color: #334155;
  white-space: nowrap;
  background: rgba(255, 255, 255, 0.72);
  padding: 0 3px;
  border-radius: 3px;
}
.sandbox-overlay :deep(.axis-label) {
  color: #1d4ed8;
  font-weight: 600;
}
</style>
