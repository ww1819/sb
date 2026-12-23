<template>
  <el-form
    label-width="96px"
    class="device-ledger-form"
    :class="{ 'device-ledger-form--view': isView, 'device-ledger-form--side-nav': isView }"
  >
    <FormTabNav v-model="activeTab" :tabs="visibleTabs" :layout="isView ? 'side' : 'top'" />

    <div class="device-ledger-form__panel">
      <div v-show="activeTab === 'basic'">
        <div v-if="!isCreate && !isView" class="device-ledger-form__own-actions">
          <el-button type="primary" plain @click="openChangeDept">变更所属科室</el-button>
          <el-button type="primary" plain @click="openChangeManageDept">变更管理科室</el-button>
          <el-button type="primary" plain @click="openChangeStatus">变更设备状态</el-button>
          <el-button type="primary" plain @click="openChangeLocation">变更安装/存放位置</el-button>
          <el-button type="primary" plain @click="openChangePerson('clinical_owner')">变更临床责任人</el-button>
          <el-button type="primary" plain @click="openChangePerson('asset_manager')">变更资产管理员</el-button>
          <el-button type="primary" plain @click="openChangePerson('receiver')">变更领用人</el-button>
          <el-button
            v-if="!model.is_shared_device"
            type="primary"
            plain
            @click="openMarkShared"
          >设为公用设备</el-button>
          <el-button
            v-else
            type="danger"
            plain
            @click="cancelShared"
          >取消公用设备</el-button>
          <p class="device-ledger-form__own-hint">院区、仓库、使用科室、管理科室、设备状态、楼宇位置、责任人与公用标志请用上方按钮变更；勿在表单中静默修改。</p>
        </div>
        <GroupedFormFields
          table="medical_device"
          :model="model"
          :fields="basicFields"
          :group-columns="{ basic: 6, finance: 6, location: 6, vendor: 6, time: 6, accounting: 6, status: 6, compliance: 6, other: 6 }"
          :group-rows="{ basic: basicFormRows, vendor: vendorFormRows, accounting: accountingFormRows, location: locationFormRows, compliance: complianceFormRows }"
          :group-panels="{ basic: basicFormPanel, status: statusFormPanel }"
          :highlight-labels="highlightLabels"
          :group-titles="{ finance: '折旧信息', time: '合同信息', accounting: '财务信息', status: '设备属性', compliance: '标识与监测' }"
        />
      </div>

      <div v-show="activeTab === 'card'" class="device-ledger-form__card-pane">
        <DeviceAssetCard :model="model" :device-id="deviceId" />
      </div>

      <DeviceArchivePanel v-show="activeTab === 'archive'" :device-id="deviceId" :readonly="isView" />
      <DeviceImagePanel v-show="activeTab === 'images'" :readonly="isView" />
      <DevicePowerMonitorPanel
        v-show="activeTab === 'power_monitor'"
        :device-id="deviceId"
        :device-code="String(model.device_code ?? '')"
        :device-name="String(model.device_name ?? '')"
        :model="model"
        :readonly="isView"
      />
      <DeviceWarrantyPanel
        v-show="activeTab === 'warranty'"
        :device-id="deviceId"
        :device-code="String(model.device_code ?? '')"
        :device-name="String(model.device_name ?? '')"
        :manufacturer-name="String(model.manufacturer_name ?? '')"
        :readonly="isView"
      />
      <DeviceOwnershipBackfillPanel
        v-show="activeTab === 'ownership_backfill'"
        :device-id="deviceId"
      />
      <DeviceLocationBackfillPanel
        v-show="activeTab === 'location_backfill'"
        :device-id="deviceId"
      />
      <DevicePersonBackfillPanel
        v-show="activeTab === 'person_backfill'"
        :device-id="deviceId"
      />
      <DeviceManageDeptBackfillPanel
        v-show="activeTab === 'manage_dept_backfill'"
        :device-id="deviceId"
      />
      <DeviceStatusBackfillPanel
        v-show="activeTab === 'status_backfill'"
        :device-id="deviceId"
      />
      <DevicePurchaseHistoryBackfillPanel
        v-show="activeTab === 'purchase_hist_backfill'"
        :device-id="deviceId"
      />
      <DevicePartReplacementPanel
        v-show="activeTab === 'part_replace_edit'"
        :device-id="deviceId"
      />

      <DeviceLabelPanel
        v-show="activeTab === 'label'"
        :device-id="deviceId"
        :device-code="String(model.device_code ?? '')"
        :device-name="String(model.device_name ?? '')"
      />

      <DeviceLicensePanel
        v-show="activeTab === 'license'"
        :device-id="deviceId"
        :readonly="isView"
      />
      <DeviceAccessoryPanel
        v-show="activeTab === 'accessory'"
        :device-id="deviceId"
        :readonly="isView"
      />
      <DeviceTrainingAuthPanel
        v-show="activeTab === 'training_auth'"
        :device-id="deviceId"
        :readonly="isView"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'udi_hist'"
        :columns="udiHistColumns"
        empty-text="暂无UDI变更历史"
        filter-placeholder="UDI"
        load-url="/asset/device-udi-history/by-device/{deviceId}"
        :device-id="deviceId"
      />

      <DeviceRecordTablePanel
        v-show="activeTab === 'repair'"
        :columns="repairColumns"
        empty-text="暂无维修记录"
        filter-placeholder="工单号 / 故障描述"
        load-url="/repair/workorder/page"
        :device-id="deviceId"
        :drill="repairDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'purchase_contract'"
        :columns="purchaseContractColumns"
        empty-text="暂无采购合同"
        filter-placeholder="合同编号 / 名称"
        load-url="/asset/device/{deviceId}/purchase-contracts"
        :device-id="deviceId"
        :drill="purchaseContractDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'maintenance_contract'"
        :columns="maintenanceContractColumns"
        empty-text="暂无维保合同"
        filter-placeholder="合同编号 / 名称"
        load-url="/asset/device/{deviceId}/maintenance-contracts"
        :device-id="deviceId"
        :drill="maintenanceContractDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'spare_replace'"
        :columns="spareReplaceColumns"
        empty-text="暂无配件更换记录"
        filter-placeholder="配件编码 / 名称 / 工单号"
        load-url="/asset/device/{deviceId}/spare-replacements"
        :device-id="deviceId"
        :drill="spareReplaceDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'maintain'"
        :columns="maintainExecColumns"
        empty-text="暂无保养记录"
        filter-placeholder="执行单号 / 计划单号"
        load-url="/maintain/device/{deviceId}/executions"
        :device-id="deviceId"
        :drill="maintainExecDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'maintain_plan'"
        :columns="opsPlanColumns"
        empty-text="暂无保养计划"
        filter-placeholder="计划单号 / 计划名称"
        load-url="/maintain/device/{deviceId}/plans"
        :device-id="deviceId"
        :drill="maintainPlanDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'inspection'"
        :columns="inspectExecColumns"
        empty-text="暂无巡检记录"
        filter-placeholder="执行单号 / 计划单号"
        load-url="/inspect/device/{deviceId}/executions"
        :device-id="deviceId"
        :drill="inspectExecDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'inspection_plan'"
        :columns="opsPlanColumns"
        empty-text="暂无巡检计划"
        filter-placeholder="计划单号 / 计划名称"
        load-url="/inspect/device/{deviceId}/plans"
        :device-id="deviceId"
        :drill="inspectPlanDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'metrology'"
        :columns="metrologyColumns"
        empty-text="暂无计量记录"
        filter-placeholder="执行单号 / 证书号"
        load-url="/metrology/query/page"
        :device-id="deviceId"
        :drill="metrologyExecDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'metrology_plan'"
        :columns="metrologyPlanColumns"
        empty-text="暂无计量计划"
        filter-placeholder="计划编号 / 计划名称"
        load-url="/metrology/device/{deviceId}/plans"
        :device-id="deviceId"
        :drill="metrologyPlanDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'pm'"
        :columns="pmExecColumns"
        empty-text="暂无PM维护记录"
        filter-placeholder="执行单号 / 计划单号"
        load-url="/pm/device/{deviceId}/executions"
        :device-id="deviceId"
        :drill="pmExecDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'pm_plan'"
        :columns="opsPlanColumns"
        empty-text="暂无PM维护计划"
        filter-placeholder="计划单号 / 计划名称"
        load-url="/pm/device/{deviceId}/plans"
        :device-id="deviceId"
        :drill="pmPlanDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'shared_hist'"
        :columns="sharedHistColumns"
        empty-text="暂无公用标志历史"
        filter-placeholder="备注"
        load-url="/shared/device/{deviceId}/shared-history"
        :device-id="deviceId"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'lock_bind'"
        :columns="lockBindColumns"
        empty-text="暂无绑锁历史"
        filter-placeholder="母端码 / 锁对编号"
        load-url="/shared/lock/by-device/{deviceId}/bind-history"
        :device-id="deviceId"
        :drill="lockBindDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'shared_loan'"
        :columns="sharedLoanColumns"
        empty-text="暂无借调记录"
        filter-placeholder="借调单号"
        load-url="/shared/loan/page"
        :device-id="deviceId"
        :drill="sharedLoanDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'shared_fee'"
        :columns="sharedFeeColumns"
        empty-text="暂无借调费用"
        filter-placeholder="收费单号"
        load-url="/shared/fee/page"
        :device-id="deviceId"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'inventory'"
        :columns="inventoryColumns"
        empty-text="暂无盘点记录"
        filter-placeholder="盘点单号"
        load-url="/asset/inventory/by-device/{deviceId}"
        :device-id="deviceId"
        :drill="inventoryDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'ownership'"
        :columns="ownershipColumns"
        empty-text="暂无归属历史"
        filter-placeholder="科室 / 仓库 / 单号"
        load-url="/asset/ownership-period/by-device/{deviceId}"
        :device-id="deviceId"
        :extra-params="{ include_draft: false }"
        :drill="ownershipDrill"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'location_hist'"
        :columns="locationHistColumns"
        empty-text="暂无位置历史"
        filter-placeholder="楼层 / 房间"
        load-url="/asset/ownership-period/location/by-device/{deviceId}"
        :device-id="deviceId"
        :extra-params="{ include_draft: false }"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'person_hist'"
        :columns="personHistColumns"
        empty-text="暂无责任人历史"
        filter-placeholder="姓名 / 角色"
        load-url="/asset/person-period/by-device/{deviceId}"
        :device-id="deviceId"
        :extra-params="{ include_draft: false }"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'manage_dept_hist'"
        :columns="manageDeptHistColumns"
        empty-text="暂无管理科室历史"
        filter-placeholder="科室编码 / 名称"
        load-url="/asset/ownership-period/manage-dept/by-device/{deviceId}"
        :device-id="deviceId"
        :extra-params="{ include_draft: false }"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'status_hist'"
        :columns="statusHistColumns"
        empty-text="暂无设备状态历史"
        filter-placeholder="状态"
        load-url="/asset/ownership-period/status/by-device/{deviceId}"
        :device-id="deviceId"
        :extra-params="{ include_draft: false }"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'disposition'"
        :columns="dispositionColumns"
        empty-text="暂无处置记录"
        filter-placeholder="单号 / 类型"
        load-url="/asset/device/{deviceId}/dispositions"
        :device-id="deviceId"
      />
      <DeviceLifecyclePanel
        v-show="activeTab === 'lifecycle'"
        :device-id="deviceId"
        :readonly="isView"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'adverse'"
        :columns="adverseColumns"
        empty-text="暂无不良事件"
        filter-placeholder="事件编号"
        load-url="/qc/adverse/page"
        :device-id="deviceId"
      />
      <DeviceCurrentReadingPanel
        v-show="activeTab === 'current'"
        :device-id="deviceId"
      />
      <DeviceRecordTablePanel
        v-show="activeTab === 'current_bind'"
        :columns="currentBindColumns"
        empty-text="暂无电流标签绑定记录"
        filter-placeholder="标签编码 / 备注"
        load-url="/power/device/{deviceId}/bind-log"
        :device-id="deviceId"
      />
    </div>

    <AppModal v-model="deptDialogVisible" title="变更所属科室" size="sm">
      <el-form label-width="96px">
        <el-form-item label="院区">
          <RefSelect v-model="deptForm.campus_id" link-table="campus" placeholder="选择院区" />
        </el-form-item>
        <el-form-item label="仓库">
          <RefSelect v-model="deptForm.warehouse_id" link-table="warehouse" placeholder="选择仓库（与科室互斥）" />
        </el-form-item>
        <el-form-item label="所属科室">
          <RefSelect v-model="deptForm.dept_id" link-table="department" placeholder="选择科室（与仓库互斥）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="deptDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="ownSaving" @click="submitChangeDept">确定</el-button>
      </template>
    </AppModal>

    <AppModal v-model="manageDeptDialogVisible" title="变更管理科室" size="sm">
      <el-form label-width="96px">
        <el-form-item label="管理科室">
          <RefSelect v-model="manageDeptForm.manage_dept_id" link-table="department" placeholder="选择科室（可清空）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="manageDeptDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="ownSaving" @click="submitChangeManageDept">确定</el-button>
      </template>
    </AppModal>

    <AppModal v-model="statusDialogVisible" title="变更设备状态" size="sm">
      <el-form label-width="96px">
        <el-form-item label="设备状态" required>
          <el-select v-model="statusForm.device_status" placeholder="选择设备状态" style="width: 100%">
            <el-option v-for="o in statusOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="statusDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="ownSaving" @click="submitChangeStatus">确定</el-button>
      </template>
    </AppModal>

    <AppModal v-model="locDialogVisible" title="变更安装/存放位置" size="sm">
      <el-form label-width="96px">
        <el-form-item label="楼宇">
          <RefSelect v-model="locForm.building_id" link-table="building" placeholder="选择楼宇" />
        </el-form-item>
        <el-form-item label="楼层">
          <el-input v-model="locForm.location_floor" clearable />
        </el-form-item>
        <el-form-item label="房间">
          <el-input v-model="locForm.room_number" clearable />
        </el-form-item>
        <el-form-item label="位置详情">
          <el-input v-model="locForm.location_detail" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="locDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="ownSaving" @click="submitChangeLocation">确定</el-button>
      </template>
    </AppModal>

    <AppModal v-model="personDialogVisible" :title="personDialogTitle" size="sm">
      <el-form label-width="96px">
        <el-form-item label="人员">
          <RefSelect v-model="personForm.user_id" link-table="sys_user" placeholder="选择人员（可清空）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="personDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="ownSaving" @click="submitChangePerson">确定</el-button>
      </template>
    </AppModal>

    <AppModal v-model="sharedDialogVisible" title="设为公用设备" size="sm">
      <el-form label-width="96px">
        <el-form-item label="计费方式" required>
          <el-select v-model="sharedForm.shared_fee_mode" style="width: 100%">
            <el-option label="按次" value="per_use" />
            <el-option label="计时" value="time" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="sharedForm.shared_fee_mode === 'time'" label="计时单位">
          <el-select v-model="sharedForm.shared_fee_time_unit" style="width: 100%">
            <el-option label="月" value="month" />
            <el-option label="日" value="day" />
            <el-option label="小时" value="hour" />
          </el-select>
        </el-form-item>
        <el-form-item label="单价(元)" required>
          <el-input-number v-model="sharedForm.shared_fee_unit_price" :min="0" :precision="2" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="sharedDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="ownSaving" @click="submitMarkShared">确定</el-button>
      </template>
    </AppModal>
  </el-form>
</template>

<script setup lang="ts">
import { computed, inject, nextTick, onUnmounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import FormTabNav from '@/components/form/FormTabNav.vue'
import GroupedFormFields from '@/components/form/GroupedFormFields.vue'
import AppModal from '@/components/AppModal.vue'
import RefSelect from '@/components/form/RefSelect.vue'
import DeviceAssetCard from '@/components/asset/DeviceAssetCard.vue'
import DeviceArchivePanel from '@/components/asset/tabs/DeviceArchivePanel.vue'
import DeviceImagePanel from '@/components/asset/tabs/DeviceImagePanel.vue'
import DevicePowerMonitorPanel from '@/components/asset/tabs/DevicePowerMonitorPanel.vue'
import DeviceWarrantyPanel from '@/components/asset/tabs/DeviceWarrantyPanel.vue'
import DeviceOwnershipBackfillPanel from '@/components/asset/tabs/DeviceOwnershipBackfillPanel.vue'
import DeviceLifecyclePanel from '@/components/asset/tabs/DeviceLifecyclePanel.vue'
import DevicePurchaseHistoryBackfillPanel from '@/components/asset/tabs/DevicePurchaseHistoryBackfillPanel.vue'
import DeviceLocationBackfillPanel from '@/components/asset/tabs/DeviceLocationBackfillPanel.vue'
import DevicePersonBackfillPanel from '@/components/asset/tabs/DevicePersonBackfillPanel.vue'
import DeviceManageDeptBackfillPanel from '@/components/asset/tabs/DeviceManageDeptBackfillPanel.vue'
import DeviceStatusBackfillPanel from '@/components/asset/tabs/DeviceStatusBackfillPanel.vue'
import DeviceLicensePanel from '@/components/asset/tabs/DeviceLicensePanel.vue'
import DeviceAccessoryPanel from '@/components/asset/tabs/DeviceAccessoryPanel.vue'
import DeviceTrainingAuthPanel from '@/components/asset/tabs/DeviceTrainingAuthPanel.vue'
import DevicePartReplacementPanel from '@/components/asset/tabs/DevicePartReplacementPanel.vue'
import DeviceRecordTablePanel from '@/components/asset/tabs/DeviceRecordTablePanel.vue'
import DeviceCurrentReadingPanel from '@/components/asset/tabs/DeviceCurrentReadingPanel.vue'
import DeviceLabelPanel from '@/components/asset/tabs/DeviceLabelPanel.vue'
import type {
  RecordColumn,
  SheetDrillConfig
} from '@/components/asset/tabs/DeviceRecordTablePanel.vue'
import { getSchema, type FieldSchema } from '@/config/pageSchemas'
import { toPinyinShortCode } from '@/utils/pinyinCode'
import { useDict } from '@/composables/useDict'

const props = withDefaults(
  defineProps<{
    model: Record<string, unknown>
    fields?: FieldSchema[]
    /** create | edit | view */
    mode?: 'create' | 'edit' | 'view'
  }>(),
  { mode: 'edit' }
)

const activeTab = ref('basic')
const isView = computed(() => props.mode === 'view')
const isCreate = computed(() => props.mode === 'create' || !props.model.id)
const deviceId = computed(() => String(props.model.id ?? ''))

type CrudBeforeSaveApi = {
  register: (fn: () => void | Promise<void>) => void
  unregister: (fn: () => void | Promise<void>) => void
}
const crudBeforeSave = inject<CrudBeforeSaveApi | null>('crudBeforeSave', null)

/** 编辑态 Tab（少而精）；查看态顺序见 viewTabOrder（现场操作习惯） */
const editTabs = [
  { key: 'basic', label: '基本信息' },
  { key: 'archive', label: '设备档案' },
  { key: 'images', label: '设备图片' },
  { key: 'power_monitor', label: '电流监测' },
  { key: 'warranty', label: '维保信息' },
  { key: 'license', label: '设备证照' },
  { key: 'accessory', label: '附属低值品' },
  { key: 'training_auth', label: '培训授权' },
  { key: 'ownership_backfill', label: '补录归属历史' },
  { key: 'location_backfill', label: '补录位置历史' },
  { key: 'person_backfill', label: '补录责任人历史' },
  { key: 'manage_dept_backfill', label: '补录管理科室历史' },
  { key: 'status_backfill', label: '补录设备状态历史' },
  { key: 'purchase_hist_backfill', label: '采购历程补录' },
  { key: 'part_replace_edit', label: '非维修配件更换' }
]

/** AST-UI-24 + AST-LC-UX-01：台账核对（含生命周期总览）→ 证照合规 → 运维闭环 → 流转处置 → 监测 */
const viewTabs = [
  { key: 'basic', label: '基本信息' },
  { key: 'card', label: '资产卡片' },
  { key: 'lifecycle', label: '生命周期' },
  { key: 'license', label: '设备证照' },
  { key: 'training_auth', label: '培训授权' },
  { key: 'accessory', label: '附属低值品' },
  { key: 'udi_hist', label: 'UDI历史' },
  { key: 'archive', label: '设备档案' },
  { key: 'images', label: '设备图片' },
  { key: 'warranty', label: '维保信息' },
  { key: 'purchase_contract', label: '采购合同' },
  { key: 'maintenance_contract', label: '维保合同' },
  { key: 'label', label: '资产标签' },
  { key: 'repair', label: '维修记录' },
  { key: 'spare_replace', label: '配件更换记录' },
  { key: 'maintain', label: '保养记录' },
  { key: 'maintain_plan', label: '保养计划' },
  { key: 'inspection', label: '巡检记录' },
  { key: 'inspection_plan', label: '巡检计划' },
  { key: 'pm', label: 'PM维护记录' },
  { key: 'pm_plan', label: 'PM维护计划' },
  { key: 'metrology', label: '计量记录' },
  { key: 'metrology_plan', label: '计量计划' },
  { key: 'inventory', label: '盘点记录' },
  { key: 'ownership', label: '归属历史' },
  { key: 'location_hist', label: '位置历史' },
  { key: 'person_hist', label: '责任人历史' },
  { key: 'manage_dept_hist', label: '管理科室历史' },
  { key: 'status_hist', label: '设备状态历史' },
  { key: 'disposition', label: '处置记录' },
  { key: 'shared_hist', label: '公用标志历史' },
  { key: 'lock_bind', label: '绑锁历史' },
  { key: 'shared_loan', label: '借调记录' },
  { key: 'shared_fee', label: '借调费用' },
  { key: 'adverse', label: '不良事件' },
  { key: 'current', label: '电流读数' },
  { key: 'current_bind', label: '电流标签绑定记录' }
]

const visibleTabs = computed(() => (isView.value ? viewTabs : editTabs))

watch(
  () => props.mode,
  () => {
    activeTab.value = 'basic'
  }
)

const basicGroupKeys = new Set(['basic', 'finance', 'location', 'vendor', 'time', 'accounting', 'status', 'compliance', 'other', 'attachment'])

/** 基本信息一行 6 个输入框（试排） */
const basicFormRows = [
  ['device_code', 'card_code', 'device_name', 'common_name', 'pinyin_code', 'brand'],
  ['specification', 'model', 'serial_number', 'device_alt_code', 'device_alt_code2', 'unit_id'],
  ['category_id', 'asset_category_id', 'finance_category_id', 'eq_class', 'criticality', 'acquisition_mode'],
  ['country_of_origin', 'production_date', 'expected_scrap_date', 'clinical_owner_user_id', 'asset_manager_user_id', 'receiver_user_id'],
  ['use_dept_head', 'dept_id', 'manage_dept_head', 'manage_dept_id', 'registration_no', 'registration_cert_name'],
  ['registration_expiry', 'voucher_no', 'udi_di', 'udi_pi', 'gs1_gtin', 'lot_no'],
  ['planned_boot_hours', 'planned_use_hours', 'ris_id', 'lis_id']
]

const complianceFormRows = [
  [
    'metrology_type_code',
    'electronic_tag_barcode',
    'rfid_epc',
    'boot_current_min_ma',
    'boot_current_max_ma',
    'standby_current_min_ma'
  ],
  ['standby_current_max_ma', 'shared_fee_mode', 'shared_fee_time_unit', 'shared_fee_unit_price']
]

const basicFormPanel = {
  inner: ['is_imported']
}

const highlightLabels = ['device_code', 'device_name', 'unit_id', 'dept_id']

const vendorFormRows = [
  [
    'supplier_uscc',
    'supplier_id',
    'supplier_contact',
    'supplier_phone',
    'maintenance_uscc',
    'maintenance_company'
  ],
  [
    'maintenance_engineer',
    'maintenance_phone',
    'manufacturer_uscc',
    'manufacturer_id',
    'manufacturer_contact',
    'manufacturer_phone'
  ]
]

const accountingFormRows = [
  [
    'material_category_code',
    'material_group',
    'asset_class_code',
    'asset_class_name',
    'acceptance_date',
    'kingdee_asset_code'
  ],
  [
    'invoice_no',
    'invoice_date',
    'expense_item_code',
    'expense_item_name',
    'fund_source',
    'lease_fee_per_use'
  ],
  ['lease_fee_per_day']
]

const locationFormRows = [
  ['campus_id', 'building_id', 'warehouse_id', 'location_floor', 'room_number', 'location_detail'],
  ['ip_address', 'mac_address', 'energy_class']
]

const statusFormPanel = {
  outer: ['device_status', 'risk_level'],
  inner: [
    'is_life_support',
    'is_emergency',
    'is_metrology',
    'is_shared_device',
    'is_maintain_device',
    'is_inspection_device',
    'is_pm_device',
    'is_special_equipment',
    'is_radiation_device',
    'is_sterilization_device',
    'is_research_device'
  ]
}

watch(
  () => props.model.device_name,
  (name, oldName) => {
    if (isView.value) return
    const next = toPinyinShortCode(String(name ?? ''))
    if (!next) return
    const current = String(props.model.pinyin_code ?? '').trim()
    // 初次加载或名称未变：仅当简码为空时按设备名称回填
    if (oldName === undefined || oldName === name) {
      if (!current) props.model.pinyin_code = next
      return
    }
    // 用户修改设备名称时同步更新简码
    props.model.pinyin_code = next
  },
  { immediate: true }
)

/** 用户是否手工改过分类；为 true 后名称变更/保存前都不再自动识别（AST-UI-11） */
const categoryTouchedByUser = ref(false)
let applyingAutoCategory = false
let categoryMatchTimer: ReturnType<typeof setTimeout> | null = null
let categoryMatchSeq = 0

function canAutoFillCategory() {
  return !categoryTouchedByUser.value
}

async function matchCategoryByDeviceName(deviceName: string) {
  if (isView.value) return
  if (!canAutoFillCategory()) return
  const name = deviceName.trim()
  if (!name) return
  const seq = ++categoryMatchSeq
  try {
    const { data } = await http.get('/system/medical_device_category/match-by-device-name', {
      params: { name }
    })
    if (seq !== categoryMatchSeq) return
    if (!canAutoFillCategory()) return
    const row = data?.data as
      | { id?: string; label?: string; category_code?: string; category_name?: string }
      | undefined
    if (!row?.id) return
    const id = String(row.id)
    const label =
      (row.label && String(row.label).trim()) ||
      `${row.category_code ?? ''} ${row.category_name ?? ''}`.trim()
    applyingAutoCategory = true
    props.model.category_id = id
    if (label) props.model.category_name = label
    await nextTick()
    applyingAutoCategory = false
  } catch {
    applyingAutoCategory = false
    /* 匹配失败不阻断表单编辑 */
  }
}

function scheduleCategoryMatch(deviceName: string) {
  if (categoryMatchTimer != null) clearTimeout(categoryMatchTimer)
  categoryMatchTimer = setTimeout(() => {
    categoryMatchTimer = null
    void matchCategoryByDeviceName(deviceName)
  }, 400)
}

watch(
  () => props.model.device_name,
  (name, oldName) => {
    if (isView.value) return
    if (oldName === name) return
    scheduleCategoryMatch(String(name ?? ''))
  }
)

watch(
  () => props.model.category_id,
  (_id, oldId) => {
    if (oldId === undefined) return
    if (applyingAutoCategory) return
    categoryTouchedByUser.value = true
  }
)

watch(
  () => [props.mode, props.model.id] as const,
  () => {
    categoryTouchedByUser.value = false
    applyingAutoCategory = false
  }
)

async function prepareBeforeSave() {
  if (categoryMatchTimer != null) {
    clearTimeout(categoryMatchTimer)
    categoryMatchTimer = null
  }
  await matchCategoryByDeviceName(String(props.model.device_name ?? ''))
}

if (crudBeforeSave) {
  crudBeforeSave.register(prepareBeforeSave)
  onUnmounted(() => crudBeforeSave.unregister(prepareBeforeSave))
}

defineExpose({ prepareBeforeSave })

const ownershipLockedProps = new Set([
  'dept_id',
  'manage_dept_id',
  'device_status',
  'campus_id',
  'warehouse_id',
  'building_id',
  'location_floor',
  'room_number',
  'location_detail',
  'clinical_owner_user_id',
  'asset_manager_user_id',
  'receiver_user_id'
])

const basicFields = computed(() => {
  const source = props.fields?.length ? props.fields : getSchema('medical_device')
  return source
    .filter((f) => basicGroupKeys.has(f.group ?? 'other') && f.form !== false)
    .map((f) => {
      const lockedCode = f.prop === 'device_code' && !isCreate.value
      const lockedOwn = !isCreate.value && ownershipLockedProps.has(f.prop)
      return {
        ...f,
        readonly: isView.value || lockedCode || lockedOwn || !!f.readonly
      }
    })
})

const repairColumns: RecordColumn[] = [
  { prop: 'wo_no', label: '工单号', minWidth: 140, link: true },
  { prop: 'fault_description', label: '故障描述', minWidth: 180 },
  { prop: 'status', label: '状态', minWidth: 100, dictType: 'wo_status' },
  { prop: 'assigned_user_name', label: '工程师', minWidth: 120 },
  { prop: 'report_time', label: '报修时间', minWidth: 160 }
]

const spareReplaceColumns: RecordColumn[] = [
  { prop: 'replaced_at', label: '更换时间', minWidth: 170 },
  { prop: 'part_code', label: '配件编码', minWidth: 120 },
  { prop: 'part_name', label: '配件名称', minWidth: 140 },
  { prop: 'part_specification', label: '规格', minWidth: 110 },
  { prop: 'quantity', label: '数量', minWidth: 80 },
  { prop: 'unit_price', label: '单价', minWidth: 90 },
  { prop: 'total_price', label: '金额', minWidth: 90 },
  { prop: 'supplier_name', label: '供应商', minWidth: 120 },
  { prop: 'workorder_no', label: '工单号', minWidth: 130, link: true },
  { prop: 'stock_out_ref', label: '出库单号', minWidth: 160 },
  { prop: 'process_type_name', label: '进程类型', minWidth: 100 },
  { prop: 'remark', label: '备注', minWidth: 120 },
  { prop: 'source_mode', label: '生成方式', minWidth: 110, dictType: 'source_mode' }
]

const purchaseContractColumns: RecordColumn[] = [
  { prop: 'contract_code', label: '合同编号', minWidth: 140, link: true },
  { prop: 'contract_name', label: '合同名称', minWidth: 160 },
  { prop: 'approval_status', label: '审核', minWidth: 100, dictType: 'approval_status' },
  { prop: 'sign_date', label: '签订日期', minWidth: 120 },
  { prop: 'contract_amount', label: '合同金额', minWidth: 110 },
  { prop: 'paid_amount', label: '已付金额', minWidth: 110 },
  { prop: 'link_source', label: '关联来源', minWidth: 110 },
  { prop: 'remark', label: '备注', minWidth: 120 }
]

const maintenanceContractColumns: RecordColumn[] = [
  { prop: 'contract_code', label: '合同编号', minWidth: 140, link: true },
  { prop: 'contract_name', label: '合同名称', minWidth: 160 },
  { prop: 'status', label: '状态', minWidth: 100 },
  { prop: 'start_date', label: '开始', minWidth: 120 },
  { prop: 'end_date', label: '结束', minWidth: 120 },
  { prop: 'contract_amount', label: '金额', minWidth: 110 },
  { prop: 'coverage_type', label: '覆盖类型', minWidth: 110, dictType: 'warranty_coverage_type' },
  { prop: 'response_time_hours', label: '响应(小时)', minWidth: 100 },
  { prop: 'remark', label: '备注', minWidth: 120 }
]

function opsExecColumns(execDict: string, itemDict: string, resultDict = 'maintain_result'): RecordColumn[] {
  return [
    { prop: 'execution_no', label: '执行单号', minWidth: 140, link: true },
    { prop: 'plan_no', label: '计划单号', minWidth: 140 },
    { prop: 'execution_status', label: '执行状态', minWidth: 100, dictType: execDict },
    { prop: 'status', label: '明细状态', minWidth: 100, dictType: itemDict },
    { prop: 'overall_result', label: '结果', minWidth: 90, dictType: resultDict },
    { prop: 'planned_date', label: '计划日期', minWidth: 120 }
  ]
}

const maintainExecColumns = opsExecColumns('maintain_exec_status', 'maintain_exec_item_status')
const inspectExecColumns = opsExecColumns('inspect_exec_status', 'inspect_exec_item_status')
const pmExecColumns = opsExecColumns('pm_exec_status', 'pm_exec_item_status')

const opsPlanColumns: RecordColumn[] = [
  { prop: 'plan_no', label: '计划单号', minWidth: 140, link: true },
  { prop: 'plan_name', label: '计划名称', minWidth: 160 },
  { prop: 'approval_status', label: '审核状态', minWidth: 100, dictType: 'approval_status' },
  { prop: 'plan_status', label: '计划状态', minWidth: 100, dictType: 'plan_status' },
  { prop: 'next_due_date', label: '下次到期', minWidth: 120 }
]

const metrologyColumns: RecordColumn[] = [
  { prop: 'execution_no', label: '执行单号', minWidth: 140, link: true },
  { prop: 'template_name', label: '模板', minWidth: 140 },
  { prop: 'overall_result', label: '计量结果', minWidth: 100, dictType: 'metrology_result' },
  { prop: 'org_name', label: '计量机构', minWidth: 140 },
  { prop: 'completed_at', label: '完成时间', minWidth: 160 }
]

const metrologyPlanColumns: RecordColumn[] = [
  { prop: 'plan_code', label: '计划编号', minWidth: 140, link: true },
  { prop: 'plan_name', label: '计划名称', minWidth: 160 },
  { prop: 'approval_status', label: '审核状态', minWidth: 100, dictType: 'approval_status' },
  { prop: 'status', label: '状态', minWidth: 100, dictType: 'plan_status' },
  { prop: 'next_due_date', label: '下次到期', minWidth: 120 },
  { prop: 'org_name', label: '计量机构', minWidth: 140 }
]

const inventoryColumns: RecordColumn[] = [
  { prop: 'check_no', label: '盘点单号', minWidth: 140, link: true },
  { prop: 'check_type', label: '盘点类型', minWidth: 120, dictType: 'check_type' },
  { prop: 'status', label: '状态', minWidth: 100, dictType: 'check_status' },
  { prop: 'dept_name', label: '盘点科室', minWidth: 140 },
  { prop: 'check_date', label: '盘点日期', minWidth: 140 }
]

const sharedLoanColumns: RecordColumn[] = [
  { prop: 'loan_no', label: '借调单号', minWidth: 140, link: true },
  { prop: 'to_dept_name', label: '借入科室', minWidth: 120 },
  { prop: 'status', label: '状态', minWidth: 100, dictType: 'loan_status' },
  { prop: 'fee_mode', label: '计费方式', minWidth: 100, dictType: 'shared_fee_mode' },
  { prop: 'fee_unit_price', label: '单价', minWidth: 90 },
  { prop: 'loan_start', label: '计划开始', minWidth: 120 },
  { prop: 'loan_end', label: '计划结束', minWidth: 120 }
]

const sharedFeeColumns: RecordColumn[] = [
  { prop: 'fee_no', label: '收费单号', minWidth: 140 },
  { prop: 'loan_no', label: '借调单号', minWidth: 140 },
  { prop: 'fee_amount', label: '金额', minWidth: 100 },
  { prop: 'fee_date', label: '收费日期', minWidth: 120 },
  { prop: 'paid_status', label: '状态', minWidth: 100, dictType: 'paid_status' }
]

const repairDrill: SheetDrillConfig = {
  detailUrl: '/repair/workorder/{id}',
  idProp: 'id',
  titleProp: 'wo_no',
  titlePrefix: '维修工单',
  kind: 'repair'
}
const maintainExecDrill: SheetDrillConfig = {
  detailUrl: '/maintain/execution/{id}',
  idProp: 'execution_id',
  titleProp: 'execution_no',
  titlePrefix: '保养执行单',
  kind: 'execution',
  itemStatusDict: 'maintain_exec_item_status',
  resultDict: 'maintain_result'
}
const inspectExecDrill: SheetDrillConfig = {
  detailUrl: '/inspect/execution/{id}',
  idProp: 'execution_id',
  titleProp: 'execution_no',
  titlePrefix: '巡检执行单',
  kind: 'execution',
  itemStatusDict: 'inspect_exec_item_status',
  resultDict: 'maintain_result'
}
const pmExecDrill: SheetDrillConfig = {
  detailUrl: '/pm/execution/{id}',
  idProp: 'execution_id',
  titleProp: 'execution_no',
  titlePrefix: 'PM执行单',
  kind: 'execution',
  itemStatusDict: 'pm_exec_item_status',
  resultDict: 'maintain_result'
}
const metrologyExecDrill: SheetDrillConfig = {
  detailUrl: '/metrology/query/{id}',
  idProp: 'id',
  titleProp: 'execution_no',
  titlePrefix: '计量执行',
  kind: 'item',
  itemStatusDict: 'metrology_exec_item_status',
  resultDict: 'metrology_result'
}
const maintainPlanDrill: SheetDrillConfig = {
  detailUrl: '/maintain/plan/{id}',
  idProp: 'plan_id',
  titleProp: 'plan_no',
  titlePrefix: '保养计划',
  kind: 'plan'
}
const inspectPlanDrill: SheetDrillConfig = {
  detailUrl: '/inspect/plan/{id}',
  idProp: 'plan_id',
  titleProp: 'plan_no',
  titlePrefix: '巡检计划',
  kind: 'plan'
}
const pmPlanDrill: SheetDrillConfig = {
  detailUrl: '/pm/plan/{id}',
  idProp: 'plan_id',
  titleProp: 'plan_no',
  titlePrefix: 'PM计划',
  kind: 'plan'
}
const metrologyPlanDrill: SheetDrillConfig = {
  detailUrl: '/metrology/plan/{id}',
  idProp: 'id',
  titleProp: 'plan_code',
  titlePrefix: '计量计划',
  kind: 'plan'
}
const inventoryDrill: SheetDrillConfig = {
  detailUrl: '/asset/inventory/{id}',
  idProp: 'id',
  titleProp: 'check_no',
  titlePrefix: '盘点单',
  kind: 'inventory'
}
const spareReplaceDrill: SheetDrillConfig = {
  detailUrl: '/repair/workorder/{id}',
  idProp: 'workorder_id',
  titleProp: 'workorder_no',
  titlePrefix: '维修工单',
  kind: 'repair'
}
const purchaseContractDrill: SheetDrillConfig = {
  detailUrl: '/purchase/contract/{id}',
  idProp: 'id',
  titleProp: 'contract_code',
  titlePrefix: '采购合同',
  kind: 'contract'
}
const maintenanceContractDrill: SheetDrillConfig = {
  detailUrl: '/maintenance-contract/{id}',
  idProp: 'id',
  titleProp: 'contract_code',
  titlePrefix: '维保合同',
  kind: 'contract'
}
const ownershipDrill: SheetDrillConfig = {
  idProp: 'source_biz_id',
  titleProp: 'source_biz_no',
  titlePrefix: '来源单据',
  typeProp: 'source_biz_type',
  detailUrlBy: {
    device_outbound: '/asset/outbound/{id}',
    device_entry: '/asset/entry/{id}',
    outbound: '/asset/outbound/{id}',
    entry: '/asset/entry/{id}',
    device_transfer: '/asset/transfer/{id}',
    transfer: '/asset/transfer/{id}'
  },
  kind: 'generic',
  headFields: [
    { prop: 'outbound_no', label: '出库单号' },
    { prop: 'entry_no', label: '入库单号' },
    { prop: 'transfer_no', label: '调拨单号' },
    { prop: 'status', label: '状态' },
    { prop: 'approval_status', label: '审核', dictType: 'approval_status' },
    { prop: 'outbound_date', label: '出库日期' },
    { prop: 'entry_date', label: '入库日期' },
    { prop: 'purpose', label: '用途' },
    { prop: 'remark', label: '备注' }
  ]
}
const lockBindDrill: SheetDrillConfig = {
  detailUrl: '/shared/lock/{id}',
  idProp: 'lock_pair_id',
  titleProp: 'lock_pair_no',
  titlePrefix: '智能锁',
  kind: 'lock'
}
const sharedLoanDrill: SheetDrillConfig = {
  detailUrl: '/shared/loan/{id}',
  idProp: 'id',
  titleProp: 'loan_no',
  titlePrefix: '借调单',
  kind: 'loan'
}

const adverseColumns: RecordColumn[] = [
  { prop: 'event_no', label: '事件编号', minWidth: 140 },
  { prop: 'severity_level', label: '严重等级', minWidth: 120, dictType: 'adverse_severity' },
  { prop: 'event_type', label: '事件类型', minWidth: 120, dictType: 'adverse_event_type' },
  { prop: 'status', label: '处理状态', minWidth: 100, dictType: 'adverse_status' },
  { prop: 'report_time', label: '上报时间', minWidth: 160 }
]

const udiHistColumns: RecordColumn[] = [
  { prop: 'udi_di', label: 'UDI-DI', minWidth: 140 },
  { prop: 'udi_pi', label: 'UDI-PI', minWidth: 140 },
  { prop: 'effective_from', label: '开始', minWidth: 160 },
  { prop: 'effective_to', label: '结束', minWidth: 160 },
  { prop: 'change_reason', label: '原因', minWidth: 120, dictType: 'udi_change_reason' },
  { prop: 'remark', label: '备注', minWidth: 120 }
]

const ownershipColumns: RecordColumn[] = [
  { prop: 'campus_name', label: '院区', minWidth: 100 },
  { prop: 'owner_type', label: '归属类型', minWidth: 100, dictType: 'owner_type' },
  { prop: 'warehouse_name', label: '仓库', minWidth: 120 },
  { prop: 'dept_name', label: '科室', minWidth: 120 },
  { prop: 'effective_from', label: '开始', minWidth: 160 },
  { prop: 'effective_to', label: '结束', minWidth: 160 },
  { prop: 'source_biz_no', label: '来源单号', minWidth: 130, link: true },
  { prop: 'change_reason', label: '原因', minWidth: 110, dictType: 'ownership_change_reason' },
  { prop: 'confirm_status', label: '确认状态', minWidth: 100, dictType: 'confirm_status' },
  { prop: 'source_mode', label: '生成方式', minWidth: 110, dictType: 'source_mode' }
]

const manageDeptHistColumns: RecordColumn[] = [
  { prop: 'manage_dept_code', label: '科室编码', minWidth: 110 },
  { prop: 'manage_dept_name', label: '管理科室', minWidth: 140 },
  { prop: 'effective_from', label: '开始', minWidth: 160 },
  { prop: 'effective_to', label: '结束', minWidth: 160 },
  { prop: 'change_reason', label: '原因', minWidth: 110, dictType: 'ownership_change_reason' },
  { prop: 'confirm_status', label: '确认状态', minWidth: 100, dictType: 'confirm_status' },
  { prop: 'source_mode', label: '生成方式', minWidth: 110, dictType: 'source_mode' }
]

const statusHistColumns: RecordColumn[] = [
  { prop: 'device_status', label: '设备状态', minWidth: 120, dictType: 'device_status' },
  { prop: 'effective_from', label: '开始', minWidth: 160 },
  { prop: 'effective_to', label: '结束', minWidth: 160 },
  { prop: 'change_reason', label: '原因', minWidth: 110, dictType: 'ownership_change_reason' },
  { prop: 'confirm_status', label: '确认状态', minWidth: 100, dictType: 'confirm_status' },
  { prop: 'source_mode', label: '生成方式', minWidth: 110, dictType: 'source_mode' }
]

const locationHistColumns: RecordColumn[] = [
  { prop: 'building_name', label: '楼宇', minWidth: 110 },
  { prop: 'location_floor', label: '楼层', minWidth: 90 },
  { prop: 'room_number', label: '房间', minWidth: 90 },
  { prop: 'location_detail', label: '位置详情', minWidth: 140 },
  { prop: 'effective_from', label: '开始', minWidth: 160 },
  { prop: 'effective_to', label: '结束', minWidth: 160 },
  { prop: 'change_reason', label: '原因', minWidth: 110, dictType: 'ownership_change_reason' },
  { prop: 'confirm_status', label: '确认状态', minWidth: 100, dictType: 'confirm_status' },
  { prop: 'source_mode', label: '生成方式', minWidth: 110, dictType: 'source_mode' }
]

const personHistColumns: RecordColumn[] = [
  { prop: 'person_role', label: '角色', minWidth: 120, dictType: 'device_person_role' },
  { prop: 'user_name', label: '人员', minWidth: 120 },
  { prop: 'effective_from', label: '开始', minWidth: 160 },
  { prop: 'effective_to', label: '结束', minWidth: 160 },
  { prop: 'change_reason', label: '原因', minWidth: 110, dictType: 'ownership_change_reason' },
  { prop: 'confirm_status', label: '确认状态', minWidth: 100, dictType: 'confirm_status' },
  { prop: 'source_mode', label: '生成方式', minWidth: 110, dictType: 'source_mode' }
]

const dispositionColumns: RecordColumn[] = [
  { prop: 'occurred_at', label: '发生时间', minWidth: 160 },
  { prop: 'disposition_type_label', label: '类型', minWidth: 100 },
  { prop: 'biz_no', label: '单号', minWidth: 140 },
  { prop: 'biz_status', label: '单据状态', minWidth: 100, dictType: 'disposition_biz_status' },
  { prop: 'remark', label: '备注', minWidth: 140 },
  { prop: 'source_mode', label: '生成方式', minWidth: 110, dictType: 'source_mode' }
]

const sharedHistColumns: RecordColumn[] = [
  { prop: 'effective_from', label: '设为公用', minWidth: 160 },
  { prop: 'effective_to', label: '取消公用', minWidth: 160 },
  { prop: 'shared_fee_mode', label: '计费方式', minWidth: 100, dictType: 'shared_fee_mode' },
  { prop: 'shared_fee_time_unit', label: '计时单位', minWidth: 90, dictType: 'shared_fee_time_unit' },
  { prop: 'shared_fee_unit_price', label: '单价', minWidth: 90 },
  { prop: 'source_mode', label: '生成方式', minWidth: 110, dictType: 'shared_period_source' },
  { prop: 'remark', label: '备注', minWidth: 120 }
]

const lockBindColumns: RecordColumn[] = [
  { prop: 'lock_pair_no', label: '锁对编号', minWidth: 120, link: true },
  { prop: 'host_code', label: '母端码', minWidth: 120 },
  { prop: 'effective_from', label: '绑锁起', minWidth: 160 },
  { prop: 'effective_to', label: '解绑止', minWidth: 160 },
  { prop: 'source_mode', label: '方式', minWidth: 100, dictType: 'lock_bind_source' },
  { prop: 'remark', label: '备注', minWidth: 120 }
]

const currentBindColumns: RecordColumn[] = [
  { prop: 'tag_code', label: '标签编码', minWidth: 120 },
  { prop: 'tag_name', label: '标签名称', minWidth: 140 },
  { prop: 'bound_at', label: '绑定开始', minWidth: 160 },
  { prop: 'unbound_at', label: '绑定结束', minWidth: 160 },
  { prop: 'remark', label: '备注', minWidth: 120 }
]

const deptDialogVisible = ref(false)
const manageDeptDialogVisible = ref(false)
const statusDialogVisible = ref(false)
const { loadDict } = useDict()
const statusOptions = ref<{ label: string; value: string }[]>([])
const locDialogVisible = ref(false)
const personDialogVisible = ref(false)
const sharedDialogVisible = ref(false)
const ownSaving = ref(false)
const deptForm = reactive({ campus_id: '', warehouse_id: '', dept_id: '' })
const manageDeptForm = reactive({ manage_dept_id: '' as string | null })
const statusForm = reactive({ device_status: '' })
const locForm = reactive({ building_id: '', location_floor: '', room_number: '', location_detail: '' })
const personForm = reactive({ person_role: 'clinical_owner', user_id: '' as string | null })
const sharedForm = reactive({
  shared_fee_mode: 'time',
  shared_fee_time_unit: 'day',
  shared_fee_unit_price: 0 as number
})

const personDialogTitle = computed(() => {
  if (personForm.person_role === 'asset_manager') return '变更资产管理员'
  if (personForm.person_role === 'receiver') return '变更领用人'
  return '变更临床责任人'
})

function openChangeDept() {
  deptForm.campus_id = props.model.campus_id ? String(props.model.campus_id) : ''
  deptForm.warehouse_id = props.model.warehouse_id ? String(props.model.warehouse_id) : ''
  deptForm.dept_id = props.model.dept_id ? String(props.model.dept_id) : ''
  deptDialogVisible.value = true
}

function openChangeManageDept() {
  manageDeptForm.manage_dept_id = props.model.manage_dept_id ? String(props.model.manage_dept_id) : ''
  manageDeptDialogVisible.value = true
}

async function openChangeStatus() {
  if (!statusOptions.value.length) {
    statusOptions.value = await loadDict('device_status')
  }
  statusForm.device_status = props.model.device_status ? String(props.model.device_status) : ''
  statusDialogVisible.value = true
}

function openChangeLocation() {
  locForm.building_id = props.model.building_id ? String(props.model.building_id) : ''
  locForm.location_floor = String(props.model.location_floor ?? '')
  locForm.room_number = String(props.model.room_number ?? '')
  locForm.location_detail = String(props.model.location_detail ?? '')
  locDialogVisible.value = true
}

function openChangePerson(role: 'clinical_owner' | 'asset_manager' | 'receiver') {
  personForm.person_role = role
  const key =
    role === 'clinical_owner'
      ? 'clinical_owner_user_id'
      : role === 'asset_manager'
        ? 'asset_manager_user_id'
        : 'receiver_user_id'
  personForm.user_id = props.model[key] ? String(props.model[key]) : ''
  personDialogVisible.value = true
}

async function pickChangeMode(): Promise<'transfer' | 'correct' | null> {
  try {
    await ElMessageBox.confirm(
      '请选择变更性质：「真变更」将生成历史记录；「纠错」仅修正台账当前值，不新开历史段。',
      '确认变更性质',
      {
        distinguishCancelAndClose: true,
        confirmButtonText: '真变更（生成历史）',
        cancelButtonText: '纠错（不生成历史）',
        type: 'warning'
      }
    )
    return 'transfer'
  } catch (action) {
    if (action === 'cancel') return 'correct'
    return null
  }
}

async function submitChangeDept() {
  if (!deviceId.value) return
  if (deptForm.warehouse_id && deptForm.dept_id) {
    ElMessage.warning('仓库与使用科室不能同时指定')
    return
  }
  const mode = await pickChangeMode()
  if (!mode) return
  ownSaving.value = true
  try {
    await http.post(`/asset/ownership-period/device/${deviceId.value}/change-dept`, {
      campus_id: deptForm.campus_id || null,
      warehouse_id: deptForm.warehouse_id || null,
      dept_id: deptForm.dept_id || null,
      mode
    })
    props.model.campus_id = deptForm.campus_id || null
    props.model.warehouse_id = deptForm.warehouse_id || null
    props.model.dept_id = deptForm.warehouse_id ? null : deptForm.dept_id || null
    if (deptForm.dept_id) props.model.warehouse_id = null
    ElMessage.success(mode === 'transfer' ? '已真变更归属' : '已纠错归属')
    deptDialogVisible.value = false
  } finally {
    ownSaving.value = false
  }
}

async function submitChangeManageDept() {
  if (!deviceId.value) return
  const mode = await pickChangeMode()
  if (!mode) return
  ownSaving.value = true
  try {
    await http.post(`/asset/ownership-period/device/${deviceId.value}/change-manage-dept`, {
      manage_dept_id: manageDeptForm.manage_dept_id || null,
      mode,
      client: 'web'
    })
    props.model.manage_dept_id = manageDeptForm.manage_dept_id || null
    ElMessage.success(mode === 'transfer' ? '已真变更管理科室' : '已纠错管理科室')
    manageDeptDialogVisible.value = false
  } finally {
    ownSaving.value = false
  }
}

async function submitChangeStatus() {
  if (!deviceId.value) return
  if (!statusForm.device_status) {
    ElMessage.warning('请选择设备状态')
    return
  }
  const mode = await pickChangeMode()
  if (!mode) return
  ownSaving.value = true
  try {
    await http.post(`/asset/ownership-period/device/${deviceId.value}/change-status`, {
      device_status: statusForm.device_status,
      mode,
      client: 'web'
    })
    props.model.device_status = statusForm.device_status
    ElMessage.success(mode === 'transfer' ? '已真变更设备状态' : '已纠错设备状态')
    statusDialogVisible.value = false
  } finally {
    ownSaving.value = false
  }
}

async function submitChangeLocation() {
  if (!deviceId.value) return
  const mode = await pickChangeMode()
  if (!mode) return
  ownSaving.value = true
  try {
    await http.post(`/asset/ownership-period/device/${deviceId.value}/change-location`, {
      building_id: locForm.building_id || null,
      location_floor: locForm.location_floor,
      room_number: locForm.room_number,
      location_detail: locForm.location_detail,
      mode
    })
    props.model.building_id = locForm.building_id || null
    props.model.location_floor = locForm.location_floor
    props.model.room_number = locForm.room_number
    props.model.location_detail = locForm.location_detail
    ElMessage.success(mode === 'transfer' ? '已真变更位置' : '已纠错位置')
    locDialogVisible.value = false
  } finally {
    ownSaving.value = false
  }
}

async function submitChangePerson() {
  if (!deviceId.value) return
  const mode = await pickChangeMode()
  if (!mode) return
  ownSaving.value = true
  try {
    await http.post(`/asset/person-period/device/${deviceId.value}/change`, {
      person_role: personForm.person_role,
      user_id: personForm.user_id || null,
      mode
    })
    const role = personForm.person_role
    const idKey =
      role === 'clinical_owner'
        ? 'clinical_owner_user_id'
        : role === 'asset_manager'
          ? 'asset_manager_user_id'
          : 'receiver_user_id'
    const nameKey =
      role === 'clinical_owner'
        ? 'clinical_owner_name'
        : role === 'asset_manager'
          ? 'asset_manager_name'
          : 'receiver_name'
    props.model[idKey] = personForm.user_id || null
    if (!personForm.user_id) props.model[nameKey] = null
    ElMessage.success(mode === 'transfer' ? '已真变更责任人' : '已纠错责任人')
    personDialogVisible.value = false
  } finally {
    ownSaving.value = false
  }
}

function openMarkShared() {
  sharedForm.shared_fee_mode = String(props.model.shared_fee_mode ?? 'time')
  sharedForm.shared_fee_time_unit = String(props.model.shared_fee_time_unit ?? 'day')
  sharedForm.shared_fee_unit_price = Number(props.model.shared_fee_unit_price ?? 0)
  sharedDialogVisible.value = true
}

async function submitMarkShared() {
  if (!deviceId.value || !sharedForm.shared_fee_mode) {
    ElMessage.warning('请选择计费方式')
    return
  }
  ownSaving.value = true
  try {
    await http.post('/shared/device/register', {
      device_id: deviceId.value,
      shared_fee_mode: sharedForm.shared_fee_mode,
      shared_fee_time_unit: sharedForm.shared_fee_time_unit,
      shared_fee_unit_price: sharedForm.shared_fee_unit_price,
      source_mode: 'ledger'
    })
    props.model.is_shared_device = true
    props.model.shared_fee_mode = sharedForm.shared_fee_mode
    props.model.shared_fee_time_unit = sharedForm.shared_fee_time_unit
    props.model.shared_fee_unit_price = sharedForm.shared_fee_unit_price
    ElMessage.success('已设为公用设备')
    sharedDialogVisible.value = false
  } finally {
    ownSaving.value = false
  }
}

async function cancelShared() {
  if (!deviceId.value) return
  await ElMessageBox.confirm('确定取消公用设备资格？将闭合当前公用区间。', '取消公用', { type: 'warning' })
  ownSaving.value = true
  try {
    await http.post(`/shared/device/${deviceId.value}/cancel`, { source_mode: 'ledger' })
    props.model.is_shared_device = false
    props.model.shared_fee_mode = null
    props.model.shared_fee_time_unit = null
    props.model.shared_fee_unit_price = null
    ElMessage.success('已取消公用设备')
  } finally {
    ownSaving.value = false
  }
}
</script>

<style scoped>
.device-ledger-form {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.device-ledger-form--side-nav {
  flex-direction: row;
  align-items: stretch;
  min-width: 0;
}

.device-ledger-form :deep(.form-tab-nav--top) {
  flex-shrink: 0;
}

.device-ledger-form--side-nav :deep(.form-tab-nav--side) {
  flex-shrink: 0;
  max-height: 100%;
}

.device-ledger-form__panel {
  flex: 1;
  min-width: 0;
  min-height: 0;
  overflow-y: auto;
  overflow-x: auto;
  scrollbar-gutter: stable;
  padding-right: 12px;
  padding-bottom: 8px;
}

.device-ledger-form__panel :deep(.device-child-panel__table-wrap) {
  margin-bottom: 4px;
}

.device-ledger-form__card-pane {
  padding-top: 4px;
}

.device-ledger-form__own-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 4px;
}

.device-ledger-form__own-hint {
  flex: 0 0 100%;
  margin: 0 0 12px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.5;
}

.device-ledger-form--view :deep(.el-input__wrapper),
.device-ledger-form--view :deep(.el-select__wrapper),
.device-ledger-form--view :deep(.el-input-number .el-input__wrapper),
.device-ledger-form--view :deep(.el-date-editor .el-input__wrapper),
.device-ledger-form :deep(.el-input.is-disabled .el-input__wrapper),
.device-ledger-form :deep(.el-select__wrapper.is-disabled),
.device-ledger-form :deep(.el-input-number.is-disabled .el-input__wrapper),
.device-ledger-form :deep(.el-date-editor.is-disabled .el-input__wrapper) {
  background-color: #fff !important;
  cursor: default;
}

.device-ledger-form--view :deep(.el-input__inner),
.device-ledger-form--view :deep(.el-select__selected-item),
.device-ledger-form--view :deep(.el-input-number .el-input__inner),
.device-ledger-form :deep(.el-input.is-disabled .el-input__inner),
.device-ledger-form :deep(.el-select__wrapper.is-disabled .el-select__selected-item),
.device-ledger-form :deep(.el-input-number.is-disabled .el-input__inner) {
  color: var(--el-text-color-regular) !important;
  -webkit-text-fill-color: var(--el-text-color-regular);
}
</style>
