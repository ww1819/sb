import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { createServer } from '../../meis-web/node_modules/vite/dist/node/index.js'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const webRoot = path.join(root, 'meis-web')

const server = await createServer({
  root: webRoot,
  configFile: path.join(webRoot, 'vite.config.ts'),
  server: { middlewareMode: true },
  appType: 'custom',
  logLevel: 'error'
})

let failed = 0
function check(name, ok) {
  if (!ok) {
    failed += 1
    console.error('FAIL', name)
  }
}

function uniqueXY(points) {
  const out = []
  for (const p of points || []) {
    const last = out[out.length - 1]
    if (!last || Math.hypot(p.x - last.x, p.y - last.y) > 0.02) out.push(p)
  }
  return out
}

function fansThenParallel(link) {
  const pts = uniqueXY(link.points)
  if (pts.length < 3) return false
  const start = pts[0]
  const end = pts[pts.length - 1]
  const bend = pts[1]
  const rest = pts.slice(1)
  const diagonal = Math.abs(bend.y - start.y) > 0.05 && Math.abs(bend.x - start.x) > 0.05
  const parallel = rest.every((p) => Math.abs(p.y - end.y) < 0.05)
  return diagonal && parallel
}

try {
  const mod = await server.ssrLoadModule('/src/utils/purchaseSandboxLayout.ts')
  const { buildPurchaseSandboxLayout, segmentsConflict } = mod

  check(
    'cross detected',
    segmentsConflict({ x: 0, y: 0, z: 0 }, { x: 2, y: 2, z: 0 }, { x: 0, y: 2, z: 0 }, { x: 2, y: 0, z: 0 })
  )
  check(
    'collinear overlap detected',
    segmentsConflict({ x: 0, y: 1, z: 0 }, { x: 4, y: 1, z: 0 }, { x: 2, y: 1, z: 0 }, { x: 6, y: 1, z: 0 })
  )
  check(
    'shared endpoint is not overlap',
    !segmentsConflict({ x: 0, y: 0, z: 0 }, { x: 2, y: 0, z: 0 }, { x: 2, y: 0, z: 0 }, { x: 2, y: 2, z: 0 })
  )

  const layout = buildPurchaseSandboxLayout(
    [
      {
        nodeKey: 'a1',
        chainNo: 'CH-OLD',
        occurred_at: '2025-03-01 09:00:00',
        subPhase: 'apply',
        stageLabel: '申请确认'
      },
      {
        nodeKey: 'a2',
        chainNo: 'CH-OLD',
        occurred_at: '2025-03-02 09:00:00',
        subPhase: 'research',
        stageLabel: '需求调研'
      },
      {
        nodeKey: 'b1',
        chainNo: 'CH-NEW',
        originChainNo: 'CH-OLD',
        occurred_at: '2025-03-01 10:00:00',
        subPhase: 'research',
        stageLabel: '需求调研'
      },
      {
        nodeKey: 'b2',
        chainNo: 'CH-NEW',
        originChainNo: 'CH-OLD',
        occurred_at: '2025-03-03 09:00:00',
        subPhase: 'apply',
        stageLabel: '申请确认'
      }
    ],
    []
  )

  const oldNode = layout.nodes.find((n) => n.id === 'a1')
  const newNode = layout.nodes.find((n) => n.id === 'b1')
  check('nodes stay on plane', layout.nodes.every((n) => Math.abs(n.z) < 0.01))
  check('later chain sits outward on stage axis', !!oldNode && !!newNode && newNode.y > oldNode.y + 0.2)

  const oldLink = layout.links.find((l) => l.chainIndex === 0)
  const newLink = layout.links.find((l) => l.chainIndex === 1)
  const cruise = (link) => Math.max(...link.points.map((p) => p.z))
  check(
    'line starts at node height',
    !!oldLink && !!oldNode && Math.abs(oldLink.points[0].z - oldNode.z) < 0.01
  )
  check(
    'conflict raises later line only',
    !oldLink || !newLink || !oldLink.lifted || cruise(newLink) >= cruise(oldLink)
  )
  check('chain links fan then run parallel', !!oldLink && fansThenParallel(oldLink))

  const same = buildPurchaseSandboxLayout(
    [
      { nodeKey: 's1', chainNo: 'CH-A', occurred_at: '2025-03-01 09:00:00', subPhase: 'p1', stageLabel: '一' },
      { nodeKey: 's2', chainNo: 'CH-A', occurred_at: '2025-03-04 09:00:00', subPhase: 'p3', stageLabel: '三' },
      { nodeKey: 's3', chainNo: 'CH-A', occurred_at: '2025-03-02 09:00:00', subPhase: 'p3', stageLabel: '三' },
      { nodeKey: 's4', chainNo: 'CH-A', occurred_at: '2025-03-03 09:00:00', subPhase: 'p1', stageLabel: '一' }
    ],
    [{ fromKey: 's2', toKey: 's1', edgeType: 'ref_apply' }]
  )
  const sameNodes = same.nodes
  check(
    'same chain nodes share plane',
    sameNodes.every((n) => Math.abs(n.z) < 0.01)
  )
  check('same chain later crossing raised', same.liftCount >= 1)
  check(
    'raised lines leave nodes on plane',
    same.links.some((l) => l.lifted) && same.links.every((l) => Math.abs(l.points[0].z) < 0.01 && Math.abs(l.points[l.points.length - 1].z) < 0.01)
  )

  const shared = buildPurchaseSandboxLayout(
    [
      {
        nodeKey: 'p-old',
        chainNo: 'CH-OLD',
        occurred_at: '2025-03-01 09:00:00',
        subPhase: 'apply',
        stageLabel: '申请确认',
        refTable: 'purchase_plan',
        refId: 'plan-1'
      },
      {
        nodeKey: 'p-new',
        chainNo: 'CH-NEW',
        originChainNo: 'CH-OLD',
        occurred_at: '2025-03-01 09:00:00',
        subPhase: 'apply',
        stageLabel: '申请确认',
        refTable: 'purchase_plan',
        refId: 'plan-1'
      },
      {
        nodeKey: 'a-old',
        chainNo: 'CH-OLD',
        occurred_at: '2025-04-01 09:00:00',
        subPhase: 'accept',
        stageLabel: '验收',
        refTable: 'purchase_acceptance',
        refId: 'acc-old'
      },
      {
        nodeKey: 'a-new',
        chainNo: 'CH-NEW',
        originChainNo: 'CH-OLD',
        occurred_at: '2025-04-01 09:00:00',
        subPhase: 'accept',
        stageLabel: '验收',
        refTable: 'purchase_acceptance',
        refId: 'acc-new'
      }
    ],
    []
  )
  const sharedOld = shared.nodes.find((n) => n.id === 'p-old')
  const sharedNew = shared.nodes.find((n) => n.id === 'p-new')
  const splitOld = shared.nodes.find((n) => n.id === 'a-old')
  const splitNew = shared.nodes.find((n) => n.id === 'a-new')
  check(
    'shared prefix stays close',
    !!sharedOld && !!sharedNew
      && Math.abs(sharedNew.y - sharedOld.y) < 0.4
      && Math.abs(sharedNew.z - sharedOld.z) < 0.01
  )
  check(
    'forked later nodes split only on y',
    !!splitOld && !!splitNew
      && splitNew.y > splitOld.y + 0.4
      && Math.abs(splitNew.z - splitOld.z) < 0.01
  )
  const oldFork = shared.links.find((l) => l.chainIndex === 0)
  const newFork = shared.links.find((l) => l.chainIndex === 1)
  check('shared fork fans then runs parallel', !!oldFork && fansThenParallel(oldFork) && !!newFork && fansThenParallel(newFork))

  const restart = buildPurchaseSandboxLayout(
    [
      {
        nodeKey: 'pre',
        chainNo: 'CH-NEW',
        originChainNo: 'CH-OLD',
        occurred_at: '2025-03-01 09:00:00',
        stage: 'apply_draft',
        subPhase: 'apply_draft',
        stageLabel: '草稿',
        refTable: 'sys_doc_change_log',
        refId: 'log-1'
      },
      {
        nodeKey: 'old-pack',
        chainNo: 'CH-OLD',
        occurred_at: '2025-04-01 09:00:00',
        stage: 'pack_doc',
        subPhase: 'pack_doc',
        stageLabel: '组包',
        refTable: 'purchase_package',
        refId: 'pkg-old'
      },
      {
        nodeKey: 'new-pack',
        chainNo: 'CH-NEW',
        originChainNo: 'CH-OLD',
        occurred_at: '2025-05-01 09:00:00',
        stage: 'pack_doc',
        subPhase: 'pack_doc',
        stageLabel: '组包',
        refTable: 'purchase_package',
        refId: 'pkg-new'
      }
    ],
    []
  )
  const pre = restart.nodes.find((n) => n.id === 'pre')
  const oldPack = restart.nodes.find((n) => n.id === 'old-pack')
  const newPack = restart.nodes.find((n) => n.id === 'new-pack')
  check('restart prefix stays near shared path', !!pre && Math.abs(pre.z) < 0.01)
  check(
    'restart later packs split after prefix',
    !!oldPack && !!newPack && newPack.y > oldPack.y + 0.4 && Math.abs(newPack.z - oldPack.z) < 0.01
  )
} finally {
  await server.close()
}

if (failed) {
  console.error(`sandbox layer asserts failed: ${failed}`)
  process.exit(1)
}
console.log('sandbox layer asserts passed')
