/** PLT-DOC-CRUD-VIEW-01：单据查看入口、查看态清理、明细删除确认。 */

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const read = (p) => fs.readFileSync(path.join(root, p), 'utf8')

const master = read('meis-web/src/components/MasterDetailPage.vue')
const crud = read('meis-web/src/components/CrudPage.vue')
const workflow = read('meis-web/src/components/WorkflowCrudPage.vue')
const inventory = read('meis-web/src/views/asset/InventoryCheckPage.vue')
const entry = read('meis-web/src/views/asset/DeviceEntryPage.vue')
const outbound = read('meis-web/src/views/asset/DeviceOutboundPage.vue')
const scrap = read('meis-web/src/views/asset/DeviceScrapPage.vue')
const scrapReview = read('meis-web/src/views/warehouse/ScrapReviewPage.vue')
const scrapQuery = read('meis-web/src/views/warehouse/ScrapQueryPage.vue')
const contract = read('meis-web/src/views/purchase/PurchaseContractPage.vue')
const acceptance = read('meis-web/src/views/purchase/PurchaseAcceptancePage.vue')
const approval = read('meis-web/src/views/purchase/PurchaseApprovalPage.vue')
const bid = read('meis-web/src/views/purchase/PurchaseBidPage.vue')
const pkg = read('meis-web/src/views/purchase/PurchasePackagePage.vue')
const project = read('meis-web/src/views/purchase/PurchaseProjectPage.vue')
const bidding = read('meis-web/src/views/purchase/PurchaseBiddingPage.vue')
const metroPlan = read('meis-web/src/views/metrology/MetrologyPlanPage.vue')
const metroExec = read('meis-web/src/views/metrology/MetrologyExecutionPage.vue')
const workorder = read('meis-web/src/views/repair/WorkorderListPage.vue')
const highApply = read('meis-web/src/views/repair/RepairHighApplyPage.vue')
const upload = read('meis-web/src/components/form/FileUploadField.vue')
const files = read('meis-web/src/components/biz/BizDocFilesPanel.vue')
const audit = read('meis-web/src/components/biz/BizManualAuditPanel.vue')
const transfer = read('meis-web/src/views/asset/AssetTransferPage.vue')

let failed = 0
function check(name, ok) {
  if (!ok) {
    failed += 1
    console.error('FAIL', name)
  } else {
    console.log('OK', name)
  }
}

check('主从列表启用查看', master.includes('enable-view'))
check('工作流列表启用查看', workflow.includes(':enable-view="true"'))
check('查看事件始终发出', crud.includes("emit('view', row)"))
check('盘点启用查看', inventory.includes('enable-view') && inventory.includes('@view="openView"'))
check('盘点查看无勾选', inventory.includes('v-if="editable"') && inventory.includes('type="selection"'))
check('盘点删除明细确认', inventory.includes('确认删除该明细？'))
check('入库查看隐藏引用合同', entry.includes("editorMode !== 'view'"))
check('出库查看隐藏确认发放', outbound.includes("editorMode !== 'view'"))
check('报废草稿可编', scrap.includes('canEditScrap') && scrap.includes('处置归档'))
check('报废审核单独入口', scrapReview.includes('openReview') && scrapReview.includes(':approval-on-view="false"'))
check('报废查询查看不挂处置', !scrapQuery.includes('toolbar-extra="{ form, reload }"') && scrapQuery.includes('处置归档'))
check('合同全行可查看', contract.includes('enable-view') && !contract.includes(':can-view="isContractApproved"'))
check('合同付款办理独立入口', contract.includes('openContractPay') && contract.includes('openContractHandle'))
check('合同查看不登记付款', contract.includes('if (contractPay.value) return true') && contract.includes('return false'))
check('合同删除明细确认', contract.includes('确认删除该明细？'))
check('验收全行可查看', acceptance.includes('enable-view') && !acceptance.includes(':can-view="isAcceptancePassed"'))
check('验收删除明细确认', acceptance.includes('确认删除该明细？'))
check('审批查看无勾选', approval.includes(':show-row-selection="false"'))
check('标包查看加载组包明细', bid.includes('/purchase/package/') && bid.includes('viewItems'))
check('组包删除明细确认', pkg.includes('确认删除该明细？'))
check('计划表只读查看', project.includes('openProjectView') && project.includes('bargainFormReadonly'))
check('招标只读查看', bidding.includes('openBidView') && bidding.includes('bidViewOnly'))
check('计量计划查看隐藏生成执行单', metroPlan.includes("editorMode !== 'view'"))
check('计量执行查看入口', metroExec.includes('enable-view') && metroExec.includes('openView'))
check('报修申请启用查看', workorder.includes("pageMode === 'apply'"))
check('处理验收查看只读', workorder.includes('@click.stop="openView(row)"'))
check('高额申请草稿删除', highApply.includes('removeRow') && highApply.includes('/repair/high-apply/'))
check('禁用上传隐藏按钮', upload.includes('v-if="!isDisabled"') && upload.includes('formContextKey'))
check('查看态字段只读', crud.includes('readonly: true'))
check('工单查看标题', workorder.includes("维修工单 查看"))
check('只读附件隐藏上传', files.includes('v-if="!readonly"'))
check('只读审核隐藏添加进程', audit.includes('v-if="!readonly"'))
check('调拨查看隐藏执行', transfer.includes("editorMode !== 'view'"))

if (failed) {
  console.error(`failed ${failed}`)
  process.exit(1)
}
console.log('all passed')
