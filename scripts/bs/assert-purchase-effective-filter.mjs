/** AST-LC-PUR-EFFECTIVE-01：仅最终生效链过滤。 */
function chainNoOf(row) {
  return String(row.chainNo || row.chain_no || '').trim()
}
function isPurchaseChainNo(chain) {
  return !!chain && !chain.includes(':')
}
function isPlanPrefixNode(n) {
  const stage = String(n.stage || n.subPhase || n.sub_phase || '')
  return /^(apply_|demand_|engineer_|argumentation|bargain)/.test(stage)
}
function effectivePurchaseChainNos(unitSlots, deviceId) {
  const out = new Set()
  for (const slot of unitSlots || []) {
    const status = String(slot.status || '')
    const slotDevice = String(slot.device_id || slot.deviceId || '')
    const chain = chainNoOf(slot)
    if (status === 'bound' && slotDevice === String(deviceId) && isPurchaseChainNo(chain)) out.add(chain)
  }
  return out
}
function filterEffectivePurchaseNodes(nodes, unitSlots, deviceId, onlyEffective) {
  if (!onlyEffective) return nodes
  const effective = effectivePurchaseChainNos(unitSlots, deviceId)
  if (!effective.size) return nodes
  const ancestors = new Set()
  for (const n of nodes) {
    const chain = chainNoOf(n)
    if (!effective.has(chain)) continue
    const origin = String(n.originChainNo || n.origin_chain_no || '').trim()
    if (isPurchaseChainNo(origin)) ancestors.add(origin)
  }
  return nodes.filter((n) => {
    const chain = chainNoOf(n)
    if (!isPurchaseChainNo(chain)) return true
    if (effective.has(chain)) return true
    return ancestors.has(chain) && isPlanPrefixNode(n)
  })
}

const deviceId = 'dev-1'
const slots = [
  { chain_no: 'CH-NEW', status: 'bound', device_id: deviceId },
  { chain_no: 'CH-OLD', status: 'superseded', device_id: deviceId }
]
const nodes = [
  { chainNo: 'CH-OLD', stage: 'apply_confirm', originChainNo: '' },
  { chainNo: 'CH-OLD', stage: 'bidding', originChainNo: '' },
  { chainNo: 'CH-NEW', stage: 'pack_doc', originChainNo: 'CH-OLD' },
  { chainNo: 'CH-NEW', stage: 'bidding', originChainNo: 'CH-OLD' }
]

const all = filterEffectivePurchaseNodes(nodes, slots, deviceId, false)
if (all.length !== 4) throw new Error('default should keep all')
const filtered = filterEffectivePurchaseNodes(nodes, slots, deviceId, true)
const stages = filtered.map((n) => n.chainNo + ':' + n.stage).join(',')
if (filtered.length !== 3) throw new Error('expected 3 kept, got ' + stages)
if (!filtered.some((n) => n.stage === 'apply_confirm')) throw new Error('shared apply prefix missing')
if (filtered.some((n) => n.chainNo === 'CH-OLD' && n.stage === 'bidding')) throw new Error('old failed chain should hide')
if (!filtered.some((n) => n.chainNo === 'CH-NEW' && n.stage === 'bidding')) throw new Error('effective fail/success nodes missing')
const empty = filterEffectivePurchaseNodes(nodes, [], deviceId, true)
if (empty.length !== 4) throw new Error('no bound slot should keep all')
console.log('assert-purchase-effective-filter ok')
