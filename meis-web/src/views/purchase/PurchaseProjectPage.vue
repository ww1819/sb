<template>
  <div class="purchase-project-page">
    <SystemPageCard
      title="设备采购计划表"
      :loading="loading"
      show-pager
      v-model:page="page"
      v-model:size="size"
      :total="total"
      @page-change="load"
    >
      <template #filterBar>
        <PageFilterBar hide-keyword @search="onSearch" @reset="onReset">
          <template #filters>
            <CrudListFilterField :filter="orderNoFilter" v-model="orderNo" @change="onSearch" />
            <CrudListFilterField :filter="planCodeFilter" v-model="planCode" @change="onSearch" />
            <CrudListFilterField :filter="deptFilter" v-model="deptId" @change="onSearch" />
          </template>
          <template #ownRow>
            <span class="filter-own-label">日期:</span>
            <CrudListFilterField :filter="dateFromFilter" v-model="dateFrom" @change="onSearch" />
            <CrudListFilterField :filter="dateToFilter" v-model="dateTo" @change="onSearch" />
            <CrudListFilterField :filter="deviceNameFilter" v-model="deviceName" @change="onSearch" />
            <CrudListFilterField :filter="campusFilter" v-model="campusId" @change="onSearch" />
            <el-select
              v-model="bargainStatus"
              placeholder="议价状态"
              clearable
              class="filter-item"
              @change="onSearch"
            >
              <el-option label="已议价" value="bargained" />
              <el-option label="未议价" value="unbargained" />
            </el-select>
            <el-select
              v-model="bargainReviewFilter"
              placeholder="议价审核"
              clearable
              class="filter-item"
              @change="onSearch"
            >
              <el-option label="未审核" value="unreviewed" />
              <el-option label="通过" value="passed" />
              <el-option label="未通过" value="rejected" />
            </el-select>
          </template>
        </PageFilterBar>
      </template>

      <template #tableBarActions>
        <el-button type="primary" :icon="CircleCheck" @click="openBatchReview">审核</el-button>
        <el-button type="primary" :icon="Download" @click="exportCsv">导出</el-button>
      </template>

      <el-table
        ref="tableRef"
        v-loading="loading"
        :data="rows"
        border
        stripe
        class="system-table"
        row-key="id"
        :height="tableHeight"
        @selection-change="onSelectionChange"
      >
        <el-table-column
          type="selection"
          width="48"
          fixed="left"
          reserve-selection
          align="center"
          header-align="center"
          class-name="col-selection"
          label-class-name="col-selection"
        />
        <el-table-column
          type="index"
          label="序号"
          width="72"
          min-width="72"
          align="center"
          header-align="center"
          :index="rowSerial"
          fixed="left"
          class-name="col-row-index"
          label-class-name="col-row-index"
        />
        <el-table-column prop="order_no" label="订单号" min-width="150" show-overflow-tooltip header-align="center">
          <template #default="{ row }">{{ row.order_no || '-' }}</template>
        </el-table-column>
        <el-table-column prop="plan_code" label="计划单号" min-width="150" show-overflow-tooltip header-align="center" />
        <el-table-column prop="plan_year" label="年度" width="90" align="center" header-align="center" />
        <el-table-column prop="dept_name" label="申请科室" min-width="120" show-overflow-tooltip header-align="center" />
        <el-table-column prop="device_name" label="设备名称" min-width="140" show-overflow-tooltip header-align="center" />
        <el-table-column prop="specification" label="规格型号" min-width="130" show-overflow-tooltip header-align="center" />
        <el-table-column prop="estimated_price" label="预算单价" min-width="110" align="center" header-align="center">
          <template #default="{ row }">
            <TableCellValue :field="priceField" :value="row.estimated_price" />
          </template>
        </el-table-column>
        <el-table-column prop="quantity" label="数量" width="90" align="center" header-align="center">
          <template #default="{ row }">
            <TableCellValue :field="qtyField" :value="row.quantity" />
          </template>
        </el-table-column>
        <el-table-column prop="total_price" label="总价值" min-width="120" align="center" header-align="center">
          <template #default="{ row }">
            <TableCellValue :field="totalField" :value="row.total_price" />
          </template>
        </el-table-column>
        <el-table-column prop="submitted_at" label="提交日期" width="130" min-width="130" align="center" header-align="center">
          <template #default="{ row }">{{ formatDay(row.submitted_at) }}</template>
        </el-table-column>
        <el-table-column prop="fund_source" label="经费来源" min-width="110" show-overflow-tooltip header-align="center">
          <template #default="{ row }">
            <TableCellValue :field="fundField" :value="row.fund_source" />
          </template>
        </el-table-column>
        <el-table-column prop="purchase_purpose" label="购买用途" min-width="140" show-overflow-tooltip header-align="center" />
        <el-table-column label="制单途径" width="100" align="center" header-align="center">
          <template #default="{ row }">
            {{ resolveCodedLabel({ dictType: 'execution_channel', value: row.create_channel }) }}
          </template>
        </el-table-column>
        <el-table-column label="议价状态" width="100" align="center" header-align="center">
          <template #default="{ row }">
            <el-tag :type="isBargained(row) ? 'success' : 'info'" size="small" effect="plain">
              {{ isBargained(row) ? '已议价' : '未议价' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="议价审核" width="100" align="center" header-align="center">
          <template #default="{ row }">
            {{
              row.bargain_review_result === 'passed'
                ? '通过'
                : row.bargain_review_result === 'rejected'
                  ? '未通过'
                  : '未审核'
            }}
          </template>
        </el-table-column>
        <el-table-column label="议价办结" width="90" align="center" header-align="center">
          <template #default="{ row }">
            {{
              resolveCodedLabel({
                dictType: 'bargain_lock_status',
                value: row.bargain_lock_status || 'unlocked'
              })
            }}
          </template>
        </el-table-column>
        <el-table-column label="议价记录" width="140" align="center" header-align="center">
          <template #default="{ row }">
            <TableFileCell
              :value="row.bargain_record_url"
              prop="bargain_record_url"
              :row-id="String(row.id)"
              :save-base="
                row.bargain_lock_status === 'locked' ||
                row.bargain_review_result === 'passed' ||
                row.bargain_review_result === 'rejected'
                  ? undefined
                  : '/purchase/project/approved-items'
              "
              @updated="(url) => onBargainFileUpdated(row, url)"
            />
          </template>
        </el-table-column>
        <el-table-column prop="fill_date" label="申请日期" width="130" min-width="130" align="center" header-align="center">
          <template #default="{ row }">{{ formatDay(row.fill_date) }}</template>
        </el-table-column>
        <el-table-column prop="approval_comment" label="审核建议" min-width="140" show-overflow-tooltip header-align="center">
          <template #default="{ row }">{{ row.approval_comment || '-' }}</template>
        </el-table-column>
        <el-table-column prop="order_review_comment" label="订单审核意见" min-width="140" show-overflow-tooltip header-align="center">
          <template #default="{ row }">{{ row.order_review_comment || '-' }}</template>
        </el-table-column>
        <el-table-column prop="brand_intent" label="品牌意向" min-width="120" show-overflow-tooltip header-align="center" />
        <el-table-column prop="plan_remark" label="备注" min-width="140" show-overflow-tooltip header-align="center">
          <template #default="{ row }">{{ row.plan_remark || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="360" fixed="right" align="center" header-align="center" class-name="col-operations">
          <template #default="{ row }">
            <div class="table-actions">
              <el-button link type="primary" @click="openProjectView(row)">查看</el-button>
              <el-button v-if="!isOrderReviewed(row)" link type="primary" @click="openReview(row)">审核</el-button>
              <el-button
                v-if="row.bargain_lock_status !== 'locked'"
                link
                type="primary"
                @click="openBargainReview(row)"
              >议价审核</el-button>
              <el-button link type="primary" @click="openBargain(row)">议价</el-button>
              <el-button
                v-if="row.bargain_review_result === 'passed' && row.bargain_lock_status !== 'locked'"
                link
                type="success"
                @click="lockBargain(row)"
              >办结</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </SystemPageCard>

    <AppModal v-model="reviewVisible" title="订单审核" size="sm">
      <el-form label-width="110px">
        <el-form-item v-if="reviewMode === 'single'" label="订单号">
          <span>{{ reviewRow?.order_no || '-' }}</span>
        </el-form-item>
        <el-form-item v-else label="已选">
          <span>{{ selectedCount }} 条明细</span>
        </el-form-item>
        <el-form-item label="订单审核意见" required>
          <el-input
            v-model="reviewComment"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            placeholder="请填写订单审核意见"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="primary" :loading="reviewSubmitting" @click="submitReview">确认审核</el-button>
      </template>
    </AppModal>

    <AppModal v-model="bargainReviewVisible" title="议价审核" size="sm">
      <el-form label-width="110px">
        <el-form-item label="订单号">
          <span>{{ bargainReviewRow?.order_no || '-' }}</span>
        </el-form-item>
        <el-form-item label="审核结果" required>
          <el-radio-group v-model="bargainReviewResult" @change="onBargainReviewResultChange">
            <el-radio value="passed">议价通过</el-radio>
            <el-radio value="rejected">议价未通过</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="议价建议" required>
          <el-input
            v-model="bargainReviewComment"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            placeholder="请填写议价建议"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="bargainReviewVisible = false">取消</el-button>
        <el-button type="primary" :loading="bargainReviewSubmitting" @click="submitBargainReview">
          确认
        </el-button>
      </template>
    </AppModal>

    <AppModal v-model="bargainVisible" :title="bargainFormReadonly ? '询价议价 查看' : '询价议价'" size="xl">
      <template #header-actions>
        <el-button plain :disabled="!bargainItemId" @click="exportBargainWord">导出 Word</el-button>
        <el-button plain @click="downloadBargainTemplate">本机模板</el-button>
        <el-button plain @click="printBargainTemplate">打印</el-button>
      </template>
      <div class="bargain-split">
        <div class="bargain-left">
          <div class="bargain-left-scroll">
            <el-table
              ref="bargainTableRef"
              :data="bargainItems"
              size="small"
              border
              highlight-current-row
              row-key="id"
              class="bargain-item-table"
              style="width: 784px"
            >
              <el-table-column type="index" label="序号" width="52" align="center" />
              <el-table-column label="状态" width="78" align="center">
                <template #default="{ row }">
                  <span :class="isBargained(row) ? 'st-done' : 'st-todo'">
                    {{ isBargained(row) ? '已议价' : '未议价' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column prop="dept_name" label="申请科室" width="110" show-overflow-tooltip />
              <el-table-column prop="device_name" label="设备名称" width="140" show-overflow-tooltip />
              <el-table-column prop="estimated_price" label="预计单价" width="100" align="right">
                <template #default="{ row }">
                  <TableCellValue :field="priceField" :value="row.estimated_price" />
                </template>
              </el-table-column>
              <el-table-column prop="quantity" label="数量" width="72" align="right">
                <template #default="{ row }">
                  <TableCellValue :field="qtyField" :value="row.quantity" />
                </template>
              </el-table-column>
              <el-table-column prop="unit" label="单位" width="72" align="center" show-overflow-tooltip>
                <template #default="{ row }">{{ row.unit || '-' }}</template>
              </el-table-column>
              <el-table-column prop="specification" label="规格型号" width="160" show-overflow-tooltip />
            </el-table>
          </div>
        </div>
        <div class="bargain-right">
          <div class="bargain-a4">
            <h3 class="bargain-a4__title">设备购置询价议价会议记录</h3>
            <table class="bargain-table">
              <tbody>
                <tr>
                  <th>会议地点</th>
                  <td>
                    <el-input v-model="bargainForm.bargain_meeting_location" placeholder="会议地点" :disabled="bargainFormReadonly" />
                  </td>
                  <th>会议时间</th>
                  <td>
                    <el-date-picker
                      v-model="bargainForm.bargain_meeting_time"
                      type="date"
                      value-format="YYYY-MM-DD"
                      placeholder="选择日期"
                      style="width: 100%"
                      :disabled="bargainFormReadonly"
                    />
                  </td>
                </tr>
                <tr>
                  <th>申请科室</th>
                  <td>{{ bargainForm.dept_name || '-' }}</td>
                  <th>设备名称</th>
                  <td>{{ bargainForm.device_name || '-' }}</td>
                </tr>
                <tr>
                  <th>参与部门</th>
                  <td colspan="3">
                    <el-input v-model="bargainForm.bargain_participant_depts" placeholder="参与部门" :disabled="bargainFormReadonly" />
                  </td>
                </tr>
                <tr class="bargain-tall">
                  <th>设备科意见</th>
                  <td colspan="3">
                    <el-input
                      v-model="bargainForm.bargain_dept_opinion"
                      type="textarea"
                      :rows="6"
                      placeholder="请填写设备科意见"
                      :disabled="bargainFormReadonly"
                    />
                  </td>
                </tr>
                <tr class="bargain-tall">
                  <th>会议内容</th>
                  <td colspan="3">
                    <el-input
                      v-model="bargainForm.bargain_meeting_content"
                      type="textarea"
                      :rows="8"
                      placeholder="请填写会议内容"
                      :disabled="bargainFormReadonly"
                    />
                  </td>
                </tr>
                <tr class="bargain-tall">
                  <th>会议结论</th>
                  <td colspan="3">
                    <el-input
                      v-model="bargainForm.bargain_meeting_conclusion"
                      type="textarea"
                      :rows="8"
                      placeholder="请填写会议结论"
                      :disabled="bargainFormReadonly"
                    />
                  </td>
                </tr>
                <tr>
                  <th>供应商补录</th>
                  <td colspan="3">
                    <div class="bargain-sup-toolbar">
                      <p class="bargain-sup-hint">由院方录入供应商报价；建议不少于 1 家、最多 5 家。</p>
                      <el-radio-group v-model="bargainSupView" size="small">
                        <el-radio-button value="edit">录入</el-radio-button>
                        <el-radio-button value="compare">比价</el-radio-button>
                      </el-radio-group>
                    </div>
                    <template v-if="bargainSupView === 'edit'">
                      <el-table :data="bargainSuppliers" size="small" border>
                        <el-table-column label="供应商" min-width="200">
                          <template #default="{ row }">
                            <el-select
                              :model-value="bargainSupplierSelectValue(row)"
                              filterable
                              allow-create
                              default-first-option
                              clearable
                              :placeholder="bargainFormReadonly ? '供应商' : '编码 名称，可录入'"
                              :disabled="bargainFormReadonly"
                              style="width: 100%"
                              @change="(v: string | number | boolean | undefined) => onBargainSupplierChange(row, v)"
                            >
                              <el-option
                                v-for="s in bargainSupplierOptionsFor(row)"
                                :key="s.id"
                                :label="s.label"
                                :value="s.id"
                              />
                            </el-select>
                          </template>
                        </el-table-column>
                        <el-table-column label="品牌型号" min-width="110">
                          <template #default="{ row }">
                            <el-input v-model="row.brand_model" :disabled="bargainFormReadonly" />
                          </template>
                        </el-table-column>
                        <el-table-column label="报价" width="110">
                          <template #default="{ row }">
                            <el-input v-model="row.quoted_price" placeholder="元" :disabled="bargainFormReadonly" />
                          </template>
                        </el-table-column>
                        <el-table-column label="联系人" width="90">
                          <template #default="{ row }">
                            <el-input v-model="row.contact_name" :disabled="bargainFormReadonly" />
                          </template>
                        </el-table-column>
                        <el-table-column label="电话" width="110">
                          <template #default="{ row }">
                            <el-input v-model="row.contact_phone" :disabled="bargainFormReadonly" />
                          </template>
                        </el-table-column>
                        <el-table-column label="备注" min-width="100">
                          <template #default="{ row }">
                            <el-input v-model="row.remark" :disabled="bargainFormReadonly" />
                          </template>
                        </el-table-column>
                        <el-table-column v-if="!bargainFormReadonly" label="操作" width="60" fixed="right">
                          <template #default="{ $index }">
                            <el-button link type="danger" @click="bargainSuppliers.splice($index, 1)">删</el-button>
                          </template>
                        </el-table-column>
                      </el-table>
                      <el-button
                        v-if="!bargainFormReadonly"
                        class="bargain-sup-add"
                        size="small"
                        :disabled="bargainSuppliers.length >= 5"
                        @click="addBargainSupplier"
                      >
                        添加供应商
                      </el-button>
                    </template>
                    <div v-else class="bargain-compare">
                      <p v-if="!bargainCompareCols.length" class="bargain-sup-hint">请先在「录入」中填写至少一家供应商。</p>
                      <table v-else class="bargain-compare-table">
                        <thead>
                          <tr>
                            <th class="sticky-metric">对比项</th>
                            <th
                              v-for="(col, i) in bargainCompareCols"
                              :key="`h-${i}`"
                              :class="{ 'is-best': col.isBest }"
                            >
                              {{ col.supplier_name || `供应商${i + 1}` }}
                              <span v-if="col.isBest" class="best-tag">最低</span>
                            </th>
                          </tr>
                        </thead>
                        <tbody>
                          <tr>
                            <th class="sticky-metric">品牌型号</th>
                            <td v-for="(col, i) in bargainCompareCols" :key="`bm-${i}`">{{ col.brand_model || '—' }}</td>
                          </tr>
                          <tr>
                            <th class="sticky-metric">报价(元)</th>
                            <td
                              v-for="(col, i) in bargainCompareCols"
                              :key="`qp-${i}`"
                              :class="{ 'is-best': col.isBest }"
                            >
                              {{ formatMoney(col.priceNum) }}
                            </td>
                          </tr>
                          <tr>
                            <th class="sticky-metric">相对预计单价</th>
                            <td
                              v-for="(col, i) in bargainCompareCols"
                              :key="`df-${i}`"
                              :class="deltaClass(col.delta)"
                            >
                              {{ formatDelta(col.delta) }}
                            </td>
                          </tr>
                          <tr>
                            <th class="sticky-metric">联系人</th>
                            <td v-for="(col, i) in bargainCompareCols" :key="`cn-${i}`">{{ col.contact_name || '—' }}</td>
                          </tr>
                          <tr>
                            <th class="sticky-metric">电话</th>
                            <td v-for="(col, i) in bargainCompareCols" :key="`cp-${i}`">{{ col.contact_phone || '—' }}</td>
                          </tr>
                          <tr>
                            <th class="sticky-metric">备注</th>
                            <td v-for="(col, i) in bargainCompareCols" :key="`rm-${i}`">{{ col.remark || '—' }}</td>
                          </tr>
                        </tbody>
                      </table>
                      <p v-if="bargainEstimatePrice != null" class="bargain-sup-hint">
                        预计单价参考：{{ formatMoney(bargainEstimatePrice) }} 元
                      </p>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="bargainVisible = false">{{ bargainFormReadonly ? '关闭' : '取消' }}</el-button>
        <el-button
          v-if="!bargainFormReadonly"
          type="primary"
          :loading="bargainSubmitting"
          @click="submitBargain"
        >保存</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { CircleCheck, Download } from '@element-plus/icons-vue'
import { ElMessage, type TableInstance } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import CrudListFilterField from '@/components/CrudListFilterField.vue'
import TableCellValue from '@/components/table/TableCellValue.vue'
import AppModal from '@/components/AppModal.vue'
import type { FieldSchema } from '@/config/pageSchemas'
import type { ListFilter } from '@/config/pageRegistry'
import { useDict } from '@/composables/useDict'
import { useCrossPageSelection } from '@/composables/useCrossPageSelection'
import { promptListActionScope } from '@/composables/useListActionScope'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'
import {
  downloadBargainMeetingDoc,
  printBargainMeetingDoc
} from '@/utils/bargainMeetingDoc'
import TableFileCell from '@/components/table/TableFileCell.vue'
import { downloadApiFile } from '@/utils/fileDownload'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const { loadDict, resolveDictLabel } = useDict()
const { selectedCount, selectedIds, syncFromTable, clearAll } = useCrossPageSelection()

const loading = ref(false)
const rows = ref<Record<string, unknown>[]>([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const orderNo = ref('')
const planCode = ref('')
const deptId = ref<string | string[] | undefined>()
const campusId = ref<string | string[] | undefined>()
const deviceName = ref('')
const dateFrom = ref<string | undefined>()
const dateTo = ref<string | undefined>()
const bargainStatus = ref<string | undefined>()
const bargainReviewFilter = ref<string | undefined>()
const tableRef = ref<TableInstance | null>(null)
const selectedRowMap = ref<Map<string, Record<string, unknown>>>(new Map())
const tableHeight = useSystemTableHeight()

const orderNoFilter: ListFilter = { key: 'order_no', label: '订单号', type: 'text' }
const planCodeFilter: ListFilter = { key: 'plan_code', label: '计划单号', type: 'text' }
const deptFilter: ListFilter = { key: 'dept_id', label: '科室', linkTable: 'department', multiple: true }
const campusFilter: ListFilter = { key: 'campus_id', label: '院区', linkTable: 'campus', multiple: true }
const deviceNameFilter: ListFilter = { key: 'device_name', label: '设备名称', type: 'text' }
const dateFromFilter: ListFilter = { key: 'dateFrom', label: '自', type: 'date' }
const dateToFilter: ListFilter = { key: 'dateTo', label: '至', type: 'date' }

watch(tableHeight, () => {
  nextTick(() => tableRef.value?.doLayout?.())
})

const reviewVisible = ref(false)
const reviewSubmitting = ref(false)
const reviewMode = ref<'single' | 'batch'>('single')
const reviewRow = ref<Record<string, unknown> | null>(null)
const reviewComment = ref('同意审核')

const bargainVisible = ref(false)
const bargainViewOnly = ref(false)
const bargainFormReadonly = computed(
  () => bargainViewOnly.value || bargainItems.value[0]?.bargain_lock_status === 'locked'
)
const bargainSubmitting = ref(false)
const bargainItemId = ref('')
const bargainDeptName = ref('')
const bargainItems = ref<Record<string, unknown>[]>([])
const bargainTableRef = ref<TableInstance | null>(null)
type BargainSupplierRow = {
  supplier_id: string
  supplier_name: string
  brand_model: string
  quoted_price: string
  contact_name: string
  contact_phone: string
  remark: string
}
type BargainSupplierOption = {
  id: string
  label: string
  supplier_name: string
  contact_person: string
  contact_phone: string
}

const bargainForm = reactive({
  dept_name: '',
  device_name: '',
  bargain_meeting_location: '设备科',
  bargain_meeting_time: '',
  bargain_participant_depts: '',
  bargain_dept_opinion: '',
  bargain_meeting_content: '',
  bargain_meeting_conclusion: ''
})
const bargainSuppliers = ref<BargainSupplierRow[]>([])
const bargainSupplierOptions = ref<BargainSupplierOption[]>([])
/** PUR-OSS-LEARN-01：录入 | 比价 */
const bargainSupView = ref<'edit' | 'compare'>('edit')
const bargainEstimatePrice = ref<number | null>(null)

type BargainCompareCol = BargainSupplierRow & {
  priceNum: number | null
  delta: number | null
  isBest: boolean
}

const bargainCompareCols = computed((): BargainCompareCol[] => {
  const named = bargainSuppliers.value.filter((s) => s.supplier_name.trim())
  const prices = named.map((s) => parseMoney(s.quoted_price))
  const valid = prices.filter((p): p is number => p != null && !Number.isNaN(p))
  const min = valid.length ? Math.min(...valid) : null
  return named.map((s, i) => {
    const priceNum = prices[i]
    const delta =
      priceNum != null && bargainEstimatePrice.value != null
        ? priceNum - bargainEstimatePrice.value
        : null
    return {
      ...s,
      priceNum,
      delta,
      isBest: min != null && priceNum != null && priceNum === min
    }
  })
})

function parseMoney(v: unknown): number | null {
  if (v == null || v === '') return null
  const n = Number(String(v).replace(/,/g, '').trim())
  return Number.isFinite(n) ? n : null
}

function formatMoney(v: number | null): string {
  if (v == null) return '—'
  return v.toLocaleString('zh-CN', { minimumFractionDigits: 0, maximumFractionDigits: 2 })
}

function formatDelta(d: number | null): string {
  if (d == null) return '—'
  if (d === 0) return '持平'
  const abs = formatMoney(Math.abs(d))
  return d > 0 ? `+${abs}` : `−${abs}`
}

function deltaClass(d: number | null): string {
  if (d == null) return ''
  if (d < 0) return 'delta-down'
  if (d > 0) return 'delta-up'
  return 'delta-flat'
}

const bargainReviewVisible = ref(false)
const bargainReviewSubmitting = ref(false)
const bargainReviewRow = ref<Record<string, unknown> | null>(null)
const bargainReviewResult = ref<'passed' | 'rejected'>('passed')
const bargainReviewComment = ref('议价通过')

const priceField: FieldSchema = { prop: 'estimated_price', label: '预算单价', type: 'number', align: 'center' }
const qtyField: FieldSchema = { prop: 'quantity', label: '数量', type: 'number', align: 'center' }
const totalField: FieldSchema = { prop: 'total_price', label: '总价值', type: 'number', align: 'center' }
const fundField: FieldSchema = { prop: 'fund_source', label: '经费来源', dictType: 'fund_source' }

function csvParam(v: unknown): string | undefined {
  if (Array.isArray(v)) {
    const parts = v.map((x) => String(x).trim()).filter(Boolean)
    return parts.length ? parts.join(',') : undefined
  }
  if (v == null || v === '') return undefined
  const s = String(v).trim()
  return s || undefined
}

function listQueryParams(extra?: Record<string, unknown>) {
  return {
    page: page.value,
    size: size.value,
    order_no: orderNo.value.trim() || undefined,
    plan_code: planCode.value.trim() || undefined,
    dept_id: csvParam(deptId.value),
    campus_id: csvParam(campusId.value),
    device_name: deviceName.value.trim() || undefined,
    dateFrom: dateFrom.value || undefined,
    dateTo: dateTo.value || undefined,
    bargain_status: bargainStatus.value || undefined,
    bargain_review_result: bargainReviewFilter.value || undefined,
    ...extra
  }
}

const today = computed(() => {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
})

function formatDay(v: unknown) {
  if (v == null || v === '') return '-'
  const s = String(v)
  const m = s.match(/^(\d{4}-\d{2}-\d{2})/)
  if (m) return m[1]
  const d = new Date(s)
  if (Number.isNaN(d.getTime())) return s
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

function rowSerial(index: number) {
  return (page.value - 1) * size.value + index + 1
}

function onSelectionChange(selection: Record<string, unknown>[]) {
  syncFromTable(selection)
  const next = new Map(selectedRowMap.value)
  const idSet = new Set(selection.map((r) => String(r.id)))
  for (const [id] of next) {
    if (!idSet.has(id)) next.delete(id)
  }
  for (const row of selection) {
    if (row.id != null) next.set(String(row.id), row)
  }
  selectedRowMap.value = next
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/purchase/project/page', {
      params: listQueryParams()
    })
    rows.value = data.data?.records ?? []
    total.value = data.data?.total ?? 0
    await nextTick()
    tableRef.value?.doLayout?.()
  } finally {
    loading.value = false
  }
}

function onSearch() {
  page.value = 1
  clearAll(tableRef.value)
  selectedRowMap.value = new Map()
  load()
}

function onReset() {
  orderNo.value = ''
  planCode.value = ''
  deptId.value = undefined
  campusId.value = undefined
  deviceName.value = ''
  dateFrom.value = undefined
  dateTo.value = undefined
  bargainStatus.value = undefined
  bargainReviewFilter.value = undefined
  onSearch()
}

function pendingReviewIds() {
  return selectedIds().filter((id) => {
    const row = selectedRowMap.value.get(id)
    return row ? !isOrderReviewed(row) : true
  })
}

function openReview(row: Record<string, unknown>) {
  if (isOrderReviewed(row)) {
    ElMessage.warning('该订单已审核，不能重复审核')
    return
  }
  reviewMode.value = 'single'
  reviewRow.value = row
  reviewComment.value = '同意审核'
  reviewVisible.value = true
}

function openBatchReview() {
  if (selectedCount.value === 0) {
    ElMessage.warning('请先勾选要审核的明细')
    return
  }
  const pending = pendingReviewIds()
  if (!pending.length) {
    ElMessage.warning('勾选的明细均已审核，无需重复审核')
    return
  }
  if (pending.length < selectedCount.value) {
    ElMessage.info(`已跳过 ${selectedCount.value - pending.length} 条已审核明细`)
  }
  reviewMode.value = 'batch'
  reviewRow.value = null
  reviewComment.value = '同意审核'
  reviewVisible.value = true
}

async function submitReview() {
  const comment = reviewComment.value.trim()
  if (!comment) {
    ElMessage.warning('请填写订单审核意见')
    return
  }
  const targets =
    reviewMode.value === 'single'
      ? reviewRow.value?.id
        ? [String(reviewRow.value.id)]
        : []
      : pendingReviewIds()
  if (!targets.length) {
    ElMessage.warning(
      reviewMode.value === 'batch' ? '勾选的明细均已审核，无需重复审核' : '没有可审核的明细'
    )
    return
  }
  reviewSubmitting.value = true
  let ok = 0
  try {
    for (const id of targets) {
      await http.post(`/purchase/project/approved-items/${id}/order-review`, { comment })
      ok++
    }
    ElMessage.success(reviewMode.value === 'batch' ? `已审核 ${ok} 条` : '已保存订单审核意见')
    reviewVisible.value = false
    if (reviewMode.value === 'batch') {
      clearAll(tableRef.value)
      selectedRowMap.value = new Map()
    }
    load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || `审核失败（已成功 ${ok} 条）`)
    if (ok > 0) load()
  } finally {
    reviewSubmitting.value = false
  }
}

function isOrderReviewed(row: Record<string, unknown> | undefined) {
  if (!row) return false
  return !!(row.order_reviewed_at || (row.order_review_comment && String(row.order_review_comment).trim()))
}

function isBargained(row: Record<string, unknown> | undefined) {
  if (!row) return false
  return !!(
    row.bargain_at ||
    row.bargain_meeting_content ||
    row.bargain_dept_opinion ||
    row.bargain_meeting_conclusion
  )
}

function hasBargainRecordFile(row: Record<string, unknown> | undefined) {
  if (!row) return false
  return !!(row.bargain_record_url && String(row.bargain_record_url).trim())
}

function onBargainFileUpdated(row: Record<string, unknown>, url: string) {
  row.bargain_record_url = url
}

function onBargainReviewResultChange(v: string | number | boolean | undefined) {
  const result = String(v)
  const defaults = { passed: '议价通过', rejected: '议价未通过' } as const
  const prevDefaults = Object.values(defaults)
  const cur = bargainReviewComment.value.trim()
  if (!cur || prevDefaults.includes(cur as '议价通过' | '议价未通过')) {
    bargainReviewComment.value = result === 'rejected' ? defaults.rejected : defaults.passed
  }
}

async function lockBargain(row: Record<string, unknown>) {
  if (!row?.id) return
  if (row.bargain_review_result !== 'passed') {
    ElMessage.warning('仅议价审核通过后可办结')
    return
  }
  try {
    await http.post(`/purchase/project/approved-items/${row.id}/bargain-lock`, { client: 'web' })
    ElMessage.success('议价已办结')
    await load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '办结失败')
  }
}

function openBargainReview(row: Record<string, unknown>) {
  if (row.bargain_lock_status === 'locked') {
    ElMessage.warning('议价已办结，不可再审核')
    return
  }
  if (!isOrderReviewed(row)) {
    ElMessage.warning('请先完成订单审核后再议价审核')
    return
  }
  if (!isBargained(row)) {
    ElMessage.warning('请先完成议价会议记录后再议价审核')
    return
  }
  if (!hasBargainRecordFile(row)) {
    ElMessage.warning('请先上传议价记录附件后再议价审核')
    return
  }
  bargainReviewRow.value = row
  const savedResult = String(row.bargain_review_result || '')
  if (savedResult === 'rejected') {
    bargainReviewResult.value = 'rejected'
    bargainReviewComment.value = String(row.bargain_review_comment || '议价未通过')
  } else if (savedResult === 'passed') {
    bargainReviewResult.value = 'passed'
    bargainReviewComment.value = String(row.bargain_review_comment || '议价通过')
  } else {
    bargainReviewResult.value = 'passed'
    bargainReviewComment.value = '议价通过'
  }
  bargainReviewVisible.value = true
}

async function submitBargainReview() {
  const row = bargainReviewRow.value
  if (!row?.id) return
  if (!bargainReviewComment.value.trim()) {
    ElMessage.warning('请填写议价建议')
    return
  }
  bargainReviewSubmitting.value = true
  try {
    const { data } = await http.post(`/purchase/project/approved-items/${row.id}/bargain-review`, {
      result: bargainReviewResult.value,
      comment: bargainReviewComment.value.trim()
    })
    const saved = data.data ?? {}
    Object.assign(row, saved)
    ElMessage.success('议价审核已保存')
    bargainReviewVisible.value = false
    load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '议价审核失败')
  } finally {
    bargainReviewSubmitting.value = false
  }
}

function emptyBargainSupplier(): BargainSupplierRow {
  return {
    supplier_id: '',
    supplier_name: '',
    brand_model: '',
    quoted_price: '',
    contact_name: '',
    contact_phone: '',
    remark: ''
  }
}

function addBargainSupplier() {
  if (bargainSuppliers.value.length >= 5) return
  bargainSuppliers.value.push(emptyBargainSupplier())
}

function bargainSupplierSelectValue(row: BargainSupplierRow) {
  return row.supplier_id || row.supplier_name || undefined
}

function bargainSupplierOptionsFor(row: BargainSupplierRow) {
  const name = row.supplier_name.trim()
  if (!row.supplier_id && name && !bargainSupplierOptions.value.some((s) => s.supplier_name.trim() === name)) {
    return [
      ...bargainSupplierOptions.value,
      {
        id: name,
        label: name,
        supplier_name: name,
        contact_person: '',
        contact_phone: ''
      }
    ]
  }
  return bargainSupplierOptions.value
}

function onBargainSupplierChange(row: BargainSupplierRow, raw: string | number | boolean | undefined) {
  const value = raw == null || raw === false ? '' : String(raw).trim()
  const found = bargainSupplierOptions.value.find((s) => s.id === value)
  if (found) {
    row.supplier_id = found.id
    row.supplier_name = found.supplier_name
    if (!row.contact_name) row.contact_name = found.contact_person
    if (!row.contact_phone) row.contact_phone = found.contact_phone
    return
  }
  row.supplier_id = ''
  row.supplier_name = value
}

async function loadBargainSupplierOptions() {
  const { data } = await http.get('/system/supplier/list', { params: { limit: 500 } })
  const list = (data.data?.records ?? data.data ?? []) as Record<string, unknown>[]
  bargainSupplierOptions.value = list
    .filter((r) => r.id != null)
    .map((r) => {
      const name = String(r.supplier_name ?? '')
      const code = r.supplier_code != null ? String(r.supplier_code) : ''
      return {
        id: String(r.id),
        label: code ? `${code} ${name}` : name,
        supplier_name: name,
        contact_person: String(r.contact_person ?? ''),
        contact_phone: String(r.contact_phone ?? '')
      }
    })
}

function bindBargainSupplierIdsFromNames() {
  for (const row of bargainSuppliers.value) {
    if (row.supplier_id) {
      const found = bargainSupplierOptions.value.find((s) => s.id === row.supplier_id)
      if (found) row.supplier_name = found.supplier_name || row.supplier_name
      continue
    }
    const name = row.supplier_name.trim()
    if (!name) continue
    const found = bargainSupplierOptions.value.find((s) => s.supplier_name.trim() === name)
    if (found) {
      row.supplier_id = found.id
      row.supplier_name = found.supplier_name
    }
  }
}

function mapSuppliers(raw: unknown): BargainSupplierRow[] {
  if (!Array.isArray(raw) || raw.length === 0) {
    return [emptyBargainSupplier()]
  }
  return raw.map((it: Record<string, unknown>) => ({
    supplier_id: it.supplier_id != null ? String(it.supplier_id) : '',
    supplier_name: String(it.supplier_name || ''),
    brand_model: String(it.brand_model || ''),
    quoted_price: it.quoted_price == null ? '' : String(it.quoted_price),
    contact_name: String(it.contact_name || ''),
    contact_phone: String(it.contact_phone || ''),
    remark: String(it.remark || '')
  }))
}

function fillBargainForm(row: Record<string, unknown>) {
  bargainItemId.value = String(row.id ?? '')
  const dept = String(row.dept_name ?? bargainDeptName.value ?? '')
  const device = String(row.device_name ?? '')
  bargainForm.dept_name = dept
  bargainForm.device_name = device
  bargainForm.bargain_meeting_location = String(row.bargain_meeting_location || '设备科')
  bargainForm.bargain_meeting_time = formatDay(row.bargain_meeting_time)
  if (bargainForm.bargain_meeting_time === '-') bargainForm.bargain_meeting_time = today.value
  bargainForm.bargain_participant_depts = String(
    row.bargain_participant_depts || (dept ? `设备科，${dept}` : '设备科')
  )
  bargainForm.bargain_dept_opinion = String(row.bargain_dept_opinion || '')
  bargainForm.bargain_meeting_content = String(
    row.bargain_meeting_content || (device ? `${device} 议价` : '')
  )
  bargainForm.bargain_meeting_conclusion = String(row.bargain_meeting_conclusion || '')
  bargainSuppliers.value = mapSuppliers(row.suppliers)
  bindBargainSupplierIdsFromNames()
  bargainEstimatePrice.value = parseMoney(row.estimated_price)
  bargainSupView.value = 'edit'
  nextTick(() => {
    bargainTableRef.value?.setCurrentRow(row)
  })
}

function currentBargainDoc() {
  return {
    meetingLocation: bargainForm.bargain_meeting_location,
    meetingTime: bargainForm.bargain_meeting_time,
    deptName: bargainForm.dept_name,
    deviceName: bargainForm.device_name,
    participantDepts: bargainForm.bargain_participant_depts,
    deptOpinion: bargainForm.bargain_dept_opinion,
    meetingContent: bargainForm.bargain_meeting_content,
    meetingConclusion: bargainForm.bargain_meeting_conclusion
  }
}

function printBargainTemplate() {
  const ok = printBargainMeetingDoc(currentBargainDoc())
  if (!ok) ElMessage.warning('无法打开打印窗口，请检查浏览器是否拦截弹窗')
}

function downloadBargainTemplate() {
  downloadBargainMeetingDoc(currentBargainDoc(), '设备购置询价议价会议记录表.doc')
  ElMessage.success('已开始下载本机模板')
}

async function exportBargainWord() {
  if (!bargainItemId.value) {
    ElMessage.warning('请先打开一条议价明细')
    return
  }
  try {
    await downloadApiFile(
      `/purchase/project/approved-items/${bargainItemId.value}/export-bargain-word`,
      `议价会议记录_${bargainItemId.value}.docx`
    )
    ElMessage.success('已导出 Word（优先院方套打模板）')
  } catch (e: unknown) {
    ElMessage.error(e instanceof Error ? e.message : '导出失败')
  }
}

async function openProjectView(row: Record<string, unknown>) {
  bargainViewOnly.value = true
  await openBargain(row, true)
}

async function openBargain(row: Record<string, unknown>, viewOnly = false) {
  bargainViewOnly.value = viewOnly
  if (!viewOnly && !isOrderReviewed(row)) {
    ElMessage.warning('请先完成订单审核后再议价')
    return
  }
  if (!viewOnly && row.bargain_lock_status === 'locked') {
    ElMessage.info('议价已办结，打开为只读查看')
  }
  bargainDeptName.value = String(row.dept_name ?? '')
  bargainVisible.value = true
  bargainItems.value = [{ ...row, dept_name: bargainDeptName.value }]
  fillBargainForm(bargainItems.value[0])
  try {
    await loadBargainSupplierOptions()
  } catch {
    bargainSupplierOptions.value = []
  }
  bindBargainSupplierIdsFromNames()
  try {
    const { data } = await http.get(`/purchase/project/approved-items/${row.id}/bargain`)
    const detail = data.data as Record<string, unknown>
    if (detail) {
      bargainItems.value = [{ ...row, ...detail, dept_name: detail.dept_name || bargainDeptName.value }]
      fillBargainForm(bargainItems.value[0])
    }
  } catch {
    /* 新建议价无历史数据时忽略 */
  }
}

async function submitBargain() {
  if (!bargainItemId.value) return
  if (bargainItems.value[0]?.bargain_lock_status === 'locked') {
    ElMessage.warning('议价已办结，不可修改')
    return
  }
  if (!bargainForm.bargain_meeting_location.trim()) {
    ElMessage.warning('请填写会议地点')
    return
  }
  if (!bargainForm.bargain_meeting_time) {
    ElMessage.warning('请选择会议时间')
    return
  }
  const suppliers = bargainSuppliers.value
    .filter((s) => s.supplier_name.trim())
    .map((s) => ({
      ...s,
      supplier_id: s.supplier_id || null,
      supplier_name: s.supplier_name.trim()
    }))
  bargainSubmitting.value = true
  try {
    const { data } = await http.post(`/purchase/project/approved-items/${bargainItemId.value}/bargain`, {
      bargain_meeting_location: bargainForm.bargain_meeting_location,
      bargain_meeting_time: bargainForm.bargain_meeting_time,
      bargain_participant_depts: bargainForm.bargain_participant_depts,
      bargain_dept_opinion: bargainForm.bargain_dept_opinion,
      bargain_meeting_content: bargainForm.bargain_meeting_content,
      bargain_meeting_conclusion: bargainForm.bargain_meeting_conclusion,
      suppliers,
      client: 'web'
    })
    const saved = (data.data ?? {}) as Record<string, unknown>
    // 同步左侧状态与供应商
    const idx = bargainItems.value.findIndex((it) => String(it.id) === bargainItemId.value)
    if (idx >= 0) {
      bargainItems.value[idx] = {
        ...bargainItems.value[idx],
        ...saved,
        dept_name: bargainForm.dept_name,
        device_name: bargainForm.device_name
      }
    }
    try {
      await loadBargainSupplierOptions()
    } catch {
      /* 保存后刷新下拉失败不影响已保存结果 */
    }
    bargainSuppliers.value = mapSuppliers(saved.suppliers)
    bindBargainSupplierIdsFromNames()
    ElMessage.success('议价记录已保存')
    load()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '保存失败')
  } finally {
    bargainSubmitting.value = false
  }
}

async function exportCsv() {
  const scope = await promptListActionScope(selectedCount.value, '导出')
  if (!scope) return
  try {
    let list: Record<string, unknown>[] = []
    if (scope === 'selected') {
      list = selectedIds()
        .map((id) => selectedRowMap.value.get(id))
        .filter((r): r is Record<string, unknown> => !!r)
    } else {
      const { data } = await http.get('/purchase/project/page', {
        params: listQueryParams({ page: 1, size: 5000 })
      })
      list = (data.data?.records ?? []) as Record<string, unknown>[]
    }
    const headers = [
      '订单号',
      '计划单号',
      '年度',
      '申请科室',
      '设备名称',
      '规格型号',
      '预算单价',
      '数量',
      '总价值',
      '提交日期',
      '经费来源',
      '购买用途',
      '议价状态',
      '议价记录',
      '议价审核结果',
      '议价建议',
      '申请日期',
      '审核建议',
      '订单审核意见',
      '品牌意向',
      '备注',
      '会议地点',
      '会议时间',
      '参与部门',
      '设备科意见',
      '会议内容',
      '会议结论'
    ]
    const lines = [headers.join(',')]
    for (const r of list) {
      const fund =
        resolveDictLabel('fund_source', r.fund_source) || String(r.fund_source ?? '')
      const reviewResult =
        r.bargain_review_result === 'passed'
          ? '议价通过'
          : r.bargain_review_result === 'rejected'
            ? '议价未通过'
            : ''
      const cells = [
        r.order_no,
        r.plan_code,
        r.plan_year,
        r.dept_name,
        r.device_name,
        r.specification,
        r.estimated_price,
        r.quantity,
        r.total_price,
        formatDay(r.submitted_at),
        fund,
        r.purchase_purpose,
        isBargained(r) ? '已议价' : '未议价',
        r.bargain_record_url,
        reviewResult,
        r.bargain_review_comment,
        formatDay(r.fill_date),
        r.approval_comment,
        r.order_review_comment,
        r.brand_intent,
        r.plan_remark,
        r.bargain_meeting_location,
        formatDay(r.bargain_meeting_time),
        r.bargain_participant_depts,
        r.bargain_dept_opinion,
        r.bargain_meeting_content,
        r.bargain_meeting_conclusion
      ].map((v) => {
        const s = v == null ? '' : String(v).replace(/"/g, '""')
        return `"${s}"`
      })
      lines.push(cells.join(','))
    }
    const blob = new Blob(['\uFEFF' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
    const a = document.createElement('a')
    a.href = URL.createObjectURL(blob)
    a.download = `purchase_approved_items_export.csv`
    a.click()
    URL.revokeObjectURL(a.href)
    ElMessage.success(`已导出 ${list.length} 条`)
  } catch {
    ElMessage.error('导出失败')
  }
}

onMounted(async () => {
  await loadDict('fund_source')
  load()
})
</script>

<style scoped>
.filter-item {
  width: 160px;
}
.filter-own-label {
  color: var(--el-text-color-regular);
  font-size: 14px;
  white-space: nowrap;
  line-height: 32px;
}
:deep(.filter-item.filter-date) {
  width: 150px;
}
:deep(.filter-item.filter-text) {
  width: 160px;
}
:deep(.filter-item.filter-ref) {
  width: 180px;
}
:deep(.el-table .cell) {
  padding-left: 14px;
  padding-right: 14px;
}
:deep(.col-selection.el-table__cell),
:deep(th.col-selection) {
  padding-left: 0 !important;
  padding-right: 0 !important;
}
:deep(.col-selection .cell) {
  display: flex;
  justify-content: center;
  align-items: center;
  height: 100%;
  padding: 0 !important;
  overflow: visible;
}
:deep(.col-row-index.el-table__cell),
:deep(th.col-row-index) {
  padding-left: 4px !important;
  padding-right: 4px !important;
}
:deep(.col-row-index .cell) {
  padding-left: 0 !important;
  padding-right: 0 !important;
  white-space: nowrap;
  overflow: visible;
  text-overflow: clip;
  text-align: center;
}
:deep(.el-table__fixed),
:deep(.el-table__fixed-right) {
  height: auto !important;
  bottom: 12px !important;
}
:deep(.col-operations .cell) {
  padding-left: 8px;
  padding-right: 8px;
  white-space: nowrap;
}
.table-actions {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  white-space: nowrap;
}
.bargain-split {
  display: grid;
  grid-template-columns: minmax(320px, 40%) minmax(480px, 1fr);
  gap: 16px;
  align-items: start;
}
.bargain-left {
  min-width: 0;
  height: 280px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  overflow: hidden;
}
.bargain-left-scroll {
  width: 100%;
  height: 100%;
  overflow-x: scroll;
  overflow-y: auto;
  /* 始终显示滚动条，避免悬停才出现 */
  scrollbar-gutter: stable;
}
.bargain-left-scroll::-webkit-scrollbar {
  height: 10px;
  width: 10px;
}
.bargain-left-scroll::-webkit-scrollbar-thumb {
  background: #c0c4cc;
  border-radius: 5px;
}
.bargain-left-scroll::-webkit-scrollbar-track {
  background: #f0f2f5;
}
.bargain-item-table :deep(.el-table__row) {
  cursor: pointer;
}
.st-todo {
  color: var(--el-color-warning);
}
.st-done {
  color: var(--el-color-success);
}
.bargain-right {
  min-width: 0;
  height: 640px;
  max-height: 70vh;
  overflow: auto;
  display: flex;
  justify-content: center;
  align-items: flex-start;
  padding: 8px;
  background: #eceff3;
  border-radius: 4px;
  scrollbar-gutter: stable;
}
.bargain-right::-webkit-scrollbar {
  width: 10px;
}
.bargain-right::-webkit-scrollbar-thumb {
  background: #c0c4cc;
  border-radius: 5px;
}
.bargain-right::-webkit-scrollbar-track {
  background: #f0f2f5;
}
.bargain-a4 {
  /* 在弹窗原尺寸内尽量接近 A4 纸面；超出右侧框可上下滚动 */
  width: 100%;
  max-width: 680px;
  min-height: 960px;
  background: #fff;
  border: 1px solid #1a1a1a;
  padding: 24px 28px 32px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
  box-sizing: border-box;
}
.bargain-a4__title {
  margin: 4px 0 18px;
  text-align: center;
  font-size: 20px;
  font-weight: 700;
  letter-spacing: 2px;
  color: #111;
  line-height: 1.4;
}
.bargain-table {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
}
.bargain-table th,
.bargain-table td {
  border: 1px solid #222;
  padding: 10px 12px;
  vertical-align: middle;
  font-size: 14px;
  line-height: 1.5;
  color: #222;
}
.bargain-table th {
  width: 110px;
  background: #f5f5f5;
  font-weight: 600;
  text-align: center;
  white-space: nowrap;
}
.bargain-tall th,
.bargain-tall td {
  vertical-align: top;
}
.bargain-table :deep(.el-input__wrapper),
.bargain-table :deep(.el-textarea__inner) {
  box-shadow: none;
  background: transparent;
}
.bargain-table :deep(.el-textarea__inner) {
  padding: 0;
}
.bargain-sup-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 6px;
  flex-wrap: wrap;
}
.bargain-compare {
  overflow-x: auto;
  max-width: 100%;
}
.bargain-compare-table {
  width: 100%;
  min-width: 420px;
  border-collapse: collapse;
  table-layout: auto;
  font-size: 13px;
}
.bargain-compare-table th,
.bargain-compare-table td {
  border: 1px solid #d0d5dd;
  padding: 8px 10px;
  text-align: center;
  vertical-align: middle;
}
.bargain-compare-table .sticky-metric {
  text-align: left;
  background: #f7f8fa;
  font-weight: 600;
  white-space: nowrap;
  min-width: 96px;
}
.bargain-compare-table .is-best {
  background: #ecf9f0;
  color: #06723a;
  font-weight: 600;
}
.bargain-compare-table .best-tag {
  display: inline-block;
  margin-left: 4px;
  padding: 0 4px;
  font-size: 11px;
  font-weight: 600;
  color: #06723a;
  background: #d8f3e2;
  border-radius: 2px;
}
.bargain-compare-table .delta-down {
  color: #06723a;
}
.bargain-compare-table .delta-up {
  color: #b42318;
}
.bargain-compare-table .delta-flat {
  color: #667085;
}
.bargain-sup-hint {
  margin: 0 0 8px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.4;
}
.bargain-sup-add {
  margin-top: 8px;
}
@media (max-width: 1100px) {
  .bargain-split {
    grid-template-columns: 1fr;
  }
  .bargain-left {
    height: 220px;
  }
  .bargain-right {
    height: 480px;
    max-height: 60vh;
  }
}
</style>
