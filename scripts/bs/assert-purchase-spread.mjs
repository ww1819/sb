import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const timeline = fs.readFileSync(
  path.join(root, 'meis-web/src/components/purchase/PurchaseHistoryFreezeTimeline.vue'),
  'utf8'
)
const panel = fs.readFileSync(
  path.join(root, 'meis-web/src/components/asset/tabs/DeviceLifecyclePanel.vue'),
  'utf8'
)

const checks = [
  ['spread path helper', timeline.includes('function spreadOrthoPath')],
  ['purchase spread flag', timeline.includes("props.domain !== 'hospital'")],
  ['flat fan wider than halo', timeline.includes('oblique ? 48 : 36')],
  ['purchase row taller', timeline.includes('oblique ? 96 : 80')],
  ['purchase cols wider', timeline.includes('purchaseSpread ? 136 : colWDay') && timeline.includes('purchaseSpread ? 160 : colWTime')],
  ['fan both views', timeline.includes('purchaseSpread && chainOrder.length > 1')],
  ['hop channel offset', timeline.includes('hopChannel')],
  ['flat purchase uses fan route', timeline.includes('fanThenParallel(a.x, a.y, b.x, b.y)')],
  ['oblique still uses spread path', timeline.includes('spreadOrthoPath(a.x, a.y, b.x, b.y, yOff)')],
  ['hospital keeps compact row', timeline.includes('const rowH = 52') && timeline.includes("purchaseSpread ? (oblique ? 96 : 80) : rowH")],
  ['timeline still default', panel.includes("purchaseViewMode = ref<'timeline' | 'sandbox' | 'matrix' | 'lattice'>('timeline')")],
  ['sandbox replaces oblique', panel.includes('value="sandbox"') && !panel.includes('value="oblique"')]
]

let failed = 0
for (const [name, ok] of checks) {
  if (!ok) {
    failed += 1
    console.error('FAIL', name)
  }
}
if (failed) {
  console.error(`spread asserts failed: ${failed}`)
  process.exit(1)
}
console.log(`spread asserts passed: ${checks.length}`)
