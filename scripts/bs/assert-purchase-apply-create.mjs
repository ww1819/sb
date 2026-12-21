/** PUR-APPLY-CREATE-ITEM-01：明细删除可见、批量删除、默认一行、至少一条、关闭确认。 */

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const form = fs.readFileSync(path.join(root, 'meis-web/src/components/MasterDetailForm.vue'), 'utf8')
const page = fs.readFileSync(path.join(root, 'meis-web/src/components/MasterDetailPage.vue'), 'utf8')
const modal = fs.readFileSync(path.join(root, 'meis-web/src/components/AppModal.vue'), 'utf8')
const apply = fs.readFileSync(path.join(root, 'meis-web/src/views/purchase/PurchaseApplyPage.vue'), 'utf8')
const plan = fs.readFileSync(path.join(root, 'meis-web/src/views/purchase/PurchasePlanPage.vue'), 'utf8')
const rules = fs.readFileSync(
  path.join(root, 'meis-purchase/src/main/java/com/meis/saas/purchase/support/PurchasePlanItemRules.java'),
  'utf8'
)
const controller = fs.readFileSync(
  path.join(root, 'meis-purchase/src/main/java/com/meis/saas/purchase/controller/PurchasePlanController.java'),
  'utf8'
)

let failed = 0
function check(name, ok) {
  if (!ok) {
    failed += 1
    console.error('FAIL', name)
  } else {
    console.log('OK', name)
  }
}

check('操作列加宽', form.includes("$slots['row-actions'] ? 280 : 88"))
check('操作列不裁切', form.includes('td.el-table__cell.col-detail-op') && form.includes('overflow: visible !important'))
check('删除前确认', form.includes('确认删除该明细？') && form.includes('confirmRemove'))
check('批量删除入口', page.includes('删除所选') && page.includes('removeSelectedItems'))
check('批量删除确认', page.includes('确认删除已选'))
check('不挂已选提示条', !page.includes('ListSelectionBar') && !page.includes('全选当页'))
check('采购新增默认一行', page.includes('isPurchasePlanDoc.value ? [defaultItem()] : []'))
check('保存至少一条', page.includes('请至少保留一条明细'))
check('关闭前确认', page.includes('有未保存的修改，确认关闭？') && page.includes('confirmLeaveEditor'))
check('弹窗关闭走确认', modal.includes('beforeClose') && page.includes(':before-close="confirmLeaveEditor"'))
check('申请页挂关联台账', apply.includes('PurchaseItemDeviceLink') && apply.includes('detail-row-actions'))
check('计划页挂关联台账', plan.includes('PurchaseItemDeviceLink') && plan.includes('detail-row-actions'))
check('后端至少一条', rules.includes('请至少保留一条明细') && controller.includes('PurchasePlanItemRules.requireNamedItems'))
check('提交也拦空明细', controller.includes('submitItems') && controller.includes('requireNamedItems(submitItems)'))

if (failed) {
  console.error(`failed ${failed}`)
  process.exit(1)
}
console.log('purchase apply create assertions passed')
