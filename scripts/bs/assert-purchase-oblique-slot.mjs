import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const panel = fs.readFileSync(
  path.join(root, 'meis-web/src/components/asset/tabs/DeviceLifecyclePanel.vue'),
  'utf8'
)
const timeline = fs.readFileSync(
  path.join(root, 'meis-web/src/components/purchase/PurchaseHistoryFreezeTimeline.vue'),
  'utf8'
)
const svc = fs.readFileSync(
  path.join(root, 'meis-asset/src/main/java/com/meis/saas/asset/service/DeviceLifecycleService.java'),
  'utf8'
)

const checks = [
  ['panel has 沙盘', panel.includes('value="sandbox"') && panel.includes('沙盘')],
  ['timeline default remains', panel.includes("purchaseViewMode = ref<'timeline' | 'sandbox' | 'matrix' | 'lattice'>('timeline')")],
  ['timeline layoutMode oblique', timeline.includes("layoutMode?: 'flat' | 'oblique'") && timeline.includes("props.layoutMode === 'oblique'")],
  ['oblique fans early down later up', timeline.includes('(chainOrder.length - 1) / 2 - cIdx')],
  ['oblique fan step 48', timeline.includes('oblique ? 48 : 36')],
  ['oblique raises later lines', timeline.includes('raisedPath')],
  ['slot list heading', panel.includes('节点台份')],
  ['slot locate', panel.includes('locateSlot') && panel.includes('firstSlotChain')],
  ['locate scrolls highlight', timeline.includes('hit.x - vw / 2')],
  ['backend enrich items', svc.includes('enrichPurchaseNodeItems')],
  ['slot status 已绑定', svc.includes('已绑定')],
  ['origin chain for fan order', svc.includes('originChainNo') && timeline.includes('originChainNo')],
  ['chain device slot fallback', svc.includes('slotsForChainDevice')]
]

let failed = 0
for (const [name, ok] of checks) {
  if (!ok) {
    failed += 1
    console.error('FAIL', name)
  }
}
if (failed) {
  console.error(`oblique/slot asserts failed: ${failed}`)
  process.exit(1)
}
console.log(`oblique/slot asserts passed: ${checks.length}`)
