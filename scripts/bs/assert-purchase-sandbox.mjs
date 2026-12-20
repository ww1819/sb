import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const panel = fs.readFileSync(
  path.join(root, 'meis-web/src/components/asset/tabs/DeviceLifecyclePanel.vue'),
  'utf8'
)
const canvas = fs.readFileSync(
  path.join(root, 'meis-web/src/components/purchase/PurchaseHistorySandboxCanvas.vue'),
  'utf8'
)
const layout = fs.readFileSync(
  path.join(root, 'meis-web/src/utils/purchaseSandboxLayout.ts'),
  'utf8'
)

const checks = [
  ['panel sandbox radio', panel.includes('value="sandbox"') && panel.includes('>沙盘<')],
  ['panel no 斜视图 button', !panel.includes('value="oblique"') && !panel.includes('>斜视图<')],
  ['timeline still default', panel.includes("ref<'timeline' | 'sandbox' | 'matrix' | 'lattice'>('timeline')")],
  ['sandbox canvas mounted', panel.includes('PurchaseHistorySandboxCanvas')],
  ['slot list on sandbox', panel.includes("purchaseViewMode === 'timeline' || purchaseViewMode === 'sandbox'")],
  ['orbit controls', canvas.includes('OrbitControls')],
  ['axes labeled', canvas.includes('X 时间') && canvas.includes('Y 阶段') && canvas.includes('Z 交叉抬线')],
  ['layout keeps nodes on plane', layout.includes('z: 0') && layout.includes('SLOT_Y') && layout.includes('separateConflicts')],
  ['fork fans then runs parallel', layout.includes('FAN_SPAN') && layout.includes('bendX') && layout.includes('SPLIT_Y')],
  ['shared prefix by document fk', layout.includes('identityOf') && layout.includes('SHARED_Y') && layout.includes('SPLIT_Y') && layout.includes('isPlanPrefixStage')],
  ['overlap raises later line', layout.includes('collinearOverlap') && layout.includes('MIN_GAP')],
  ['later chain higher', layout.includes('originChainNo') && layout.includes('chainDepth')],
  ['overlay edges by fk', layout.includes('fromKey') && layout.includes('purchaseOverlayStroke')],
  ['lane labels declutter', canvas.includes('accept(p, 18, lanePlaced)')],
  ['rotate around origin', canvas.includes('pinOrigin') && canvas.includes('ORIGIN')],
  ['pivot picked on plane', canvas.includes('设置旋转中心') && canvas.includes('是否确认选择该点作为旋转中心') && canvas.includes('pickPlanePoint') && canvas.includes('回到原点') && !canvas.includes('当前选中节点')],
  ['wheel zoom keeps node screen size', canvas.includes('keepNodeScreenSize') && canvas.includes('TARGET_PX') && canvas.includes('worldRadiusForDistance')],
  ['links meet node centers', canvas.includes('syncLinksToNodes') && canvas.includes('item.visual.position.y = radius')],
  ['axis stretch sliders', canvas.includes('拉伸时间轴') && canvas.includes('拉伸阶段轴') && canvas.includes('xScale') && canvas.includes('yScale')],
  ['camera looks at origin', canvas.includes('span * 0.72') && canvas.includes('pinOrigin()')]
]

let failed = 0
for (const [name, ok] of checks) {
  if (!ok) {
    failed += 1
    console.error('FAIL', name)
  }
}
if (failed) {
  console.error(`sandbox asserts failed: ${failed}`)
  process.exit(1)
}
console.log(`sandbox asserts passed: ${checks.length}`)
