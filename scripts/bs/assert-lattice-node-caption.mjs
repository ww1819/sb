import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const util = fs.readFileSync(path.join(root, 'meis-web/src/utils/purchaseHistory.ts'), 'utf8')
const canvas = fs.readFileSync(
  path.join(root, 'meis-web/src/components/purchase/PurchaseHistoryLatticeCanvas.vue'),
  'utf8'
)
const page = fs.readFileSync(path.join(root, 'meis-web/src/views/purchase/PurchaseHistoryLatticePage.vue'), 'utf8')

const checks = [
  ['util exports latticeNodeCaption', util.includes('export function latticeNodeCaption')],
  ['util walks graph edges for chain', util.includes('export function latticeNodeChainNos')],
  ['type 采购过程', util.includes("chain: '采购过程'")],
  ['type 单据', util.includes("doc: '单据'")],
  ['type 招标轮次', util.includes("attempt: '招标轮次'")],
  ['canvas always labels chain', canvas.includes("!== 'chain'") && canvas.includes('chain-label')],
  ['canvas hover shows 类型/名称/历程链', canvas.includes('类型 ') && canvas.includes('名称 ') && canvas.includes('历程链 ')],
  ['canvas selected caption', canvas.includes('selected-cap')],
  ['independent page reuses canvas', page.includes('PurchaseHistoryLatticeCanvas')],
  ['independent page no longer owns Three scene', !page.includes("from 'three'")]
]

let failed = 0
for (const [name, ok] of checks) {
  if (!ok) {
    failed += 1
    console.error('FAIL', name)
  }
}
if (failed) {
  console.error(`lattice caption asserts failed: ${failed}`)
  process.exit(1)
}
console.log(`lattice caption asserts passed: ${checks.length}`)
