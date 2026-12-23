<template>
  <div class="user-page">
    <aside class="tree-pane">
      <div class="tree-pane__header">工作组树</div>
      <el-input
        v-model="treeKeyword"
        clearable
        placeholder="筛选工作组"
        class="tree-pane__search"
      />
      <el-tree
        ref="treeRef"
        v-loading="treeLoading"
        class="tree-pane__tree"
        node-key="id"
        :data="treeData"
        :props="{ label: 'label', children: 'children' }"
        :filter-node-method="filterTreeNode"
        :default-expanded-keys="[ALL_ID]"
        highlight-current
        @node-click="onTreeNodeClick"
      />
    </aside>
    <div class="list-pane">
  <SystemPageCard
    title="用户管理"
    :loading="loading"
    show-pager
    v-model:page="page"
    v-model:size="size"
    :total="total"
    @page-change="onPageChange"
  >
    <template #filterBar>
      <PageFilterBar
        v-model:keyword="keyword"
        placeholder="用户名/姓名/工号/手机"
        @search="onSearch"
        @reset="resetSearch"
      >
        <template #filters>
          <el-select
            v-model="filterActive"
            clearable
            placeholder="启用状态"
            style="width: 120px"
            @change="onSearch"
          >
            <el-option label="启用" :value="true" />
            <el-option label="停用" :value="false" />
          </el-select>
          <el-select
            v-model="filterDeptId"
            clearable
            filterable
            placeholder="科室"
            style="width: 180px"
            @change="onSearch"
          >
            <el-option v-for="d in flatDepts" :key="d.id" :label="deptLabel(d)" :value="d.id" />
          </el-select>
          <el-select
            v-model="filterRepairEngineer"
            clearable
            placeholder="维修工程师"
            style="width: 140px"
            @change="onSearch"
          >
            <el-option label="是" :value="true" />
            <el-option label="否" :value="false" />
          </el-select>
          <el-select
            v-model="filterPermissionMode"
            clearable
            placeholder="权限模式"
            style="width: 130px"
            @change="onSearch"
          >
            <el-option label="跟随工作组" value="synced" />
            <el-option label="自定义" value="custom" />
          </el-select>
        </template>
      </PageFilterBar>
    </template>

    <template #tableBarActions>
      <el-button @click="openBatch">批量修改<span v-if="selectedCount">（{{ selectedCount }}）</span></el-button>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增用户</el-button>
    </template>

    <el-table
      v-if="rows.length || loading"
      ref="tableRef"
      :data="rows"
      row-key="id"
      border
      stripe
      class="system-table user-table"
      style="width: 100%"
      :height="tableHeight"
      @selection-change="onSelectionChange"
    >
      <el-table-column
        type="selection"
        width="48"
        fixed="left"
        align="center"
        header-align="center"
        class-name="col-selection"
        label-class-name="col-selection"
        reserve-selection
      />
      <el-table-column
        label="序号"
        width="64"
        fixed="left"
        align="center"
        header-align="center"
        class-name="col-row-index"
        label-class-name="col-row-index"
      >
        <template #default="{ $index }">{{ (page - 1) * size + $index + 1 }}</template>
      </el-table-column>
      <el-table-column prop="username" label="用户名" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">
          <span>{{ row.username || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="employee_no" label="工号" width="100">
        <template #default="{ row }">
          <span class="text-muted">{{ row.employee_no || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="real_name" label="姓名" min-width="120" show-overflow-tooltip>
        <template #default="{ row }">
          <span>{{ row.real_name || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="phone" label="手机" width="130">
        <template #default="{ row }">
          <span class="text-muted">{{ row.phone || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="job_title" label="职务" width="110">
        <template #default="{ row }">
          <span class="text-muted">{{ row.job_title || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="dept_name" label="科室" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="text-muted">{{ deptLabel(row) }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="warehouse_name" label="仓库" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="text-muted">{{ warehouseLabel(row) }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="role_name" label="工作组" min-width="120" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="text-muted">{{ row.role_name || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="维修工程师" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="row.is_repair_engineer ? 'success' : 'info'" effect="light" size="small">
            {{ row.is_repair_engineer ? '是' : '否' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="permission_mode" label="权限模式" width="110">
        <template #default="{ row }">
          <el-tag
            :type="row.permission_mode === 'custom' ? 'warning' : 'primary'"
            effect="light"
            size="small"
          >
            {{ row.permission_mode === 'custom' ? '自定义' : '跟随工作组' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="is_active" label="状态" width="90">
        <template #default="{ row }">
          <span class="status-dot-wrap">
            <span class="status-dot" :class="row.is_active ? 'status-dot--success' : 'status-dot--disabled'" />
            {{ row.is_active ? '启用' : '停用' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="last_login_at" label="最后登录" min-width="160">
        <template #default="{ row }">
          <span class="text-time">{{ formatTime(row.last_login_at) }}</span>
        </template>
      </el-table-column>
      <el-table-column
        label="操作"
        width="280"
        fixed="right"
        header-align="center"
        align="center"
        class-name="col-operations"
      >
        <template #default="{ row }">
          <div class="table-actions">
            <el-button link type="success" @click="openPerm(row)">授权</el-button>
            <el-button link type="primary" @click="openView(row)">查看</el-button>
            <el-button link type="primary" @click="openEdit(row)">修改</el-button>
            <el-button link type="danger" @click="removeUser(row)">删除</el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <template v-if="!rows.length && !loading" #empty>
      <el-empty description="暂无用户">
        <el-button type="primary" :icon="Plus" @click="openCreate">新增用户</el-button>
      </el-empty>
    </template>

    <AppModal
      v-model="formVisible"
      dialog-class="user-form-modal"
      :title="formTitle"
      size="md"
      variant="report"
    >
      <el-tabs v-model="formTab" class="user-form-tabs" @tab-change="onFormTabChange">
        <el-tab-pane label="基础信息" name="basic">
          <el-form :model="form" class="user-form" label-width="110px" :disabled="formMode === 'view'">
            <div class="user-form-grid">
              <el-form-item label="用户名" required>
                <el-input v-model="form.username" class="user-form__control" :disabled="formMode !== 'create'" placeholder="登录账号" />
              </el-form-item>
              <el-form-item v-if="formMode === 'create'" label="密码">
                <el-input v-model="form.password" class="user-form__control" placeholder="默认 123456" show-password />
              </el-form-item>
              <el-form-item label="工号">
                <el-input v-model="form.employee_no" class="user-form__control" placeholder="员工工号" />
              </el-form-item>
              <el-form-item label="姓名" required>
                <el-input v-model="form.real_name" class="user-form__control" placeholder="真实姓名" />
              </el-form-item>
              <el-form-item label="手机">
                <el-input v-model="form.phone" class="user-form__control" placeholder="手机号码" />
              </el-form-item>
              <el-form-item label="邮箱">
                <el-input v-model="form.email" class="user-form__control" placeholder="电子邮箱" />
              </el-form-item>
              <el-form-item label="职务">
                <el-input v-model="form.job_title" class="user-form__control" placeholder="职务" />
              </el-form-item>
              <el-form-item v-if="formMode !== 'create'" label="密码修改时间">
                <el-input :model-value="formatTime(form.password_changed_at)" class="user-form__control" disabled />
              </el-form-item>
              <el-form-item label="科室">
                <el-select
                  v-if="formMode === 'create'"
                  v-model="form.dept_id"
                  class="user-form__control"
                  filterable
                  clearable
                  placeholder="选择科室"
                >
                  <el-option v-for="d in flatDepts" :key="d.id" :label="deptLabel(d)" :value="d.id" />
                </el-select>
                <div v-else class="user-form__dept-readonly">
                  <el-input :model-value="deptLabel(form)" class="user-form__control" disabled />
                  <el-button
                    v-if="formMode === 'edit'"
                    type="primary"
                    plain
                    @click="openChangeDept"
                  >变更所属科室</el-button>
                </div>
              </el-form-item>
              <el-form-item v-if="formMode === 'create'" label="工作组">
                <el-select v-model="form.role_id" class="user-form__control" filterable clearable placeholder="可选">
                  <el-option v-for="r in roleOptions" :key="r.id" :label="r.role_name" :value="r.id" />
                </el-select>
              </el-form-item>
              <el-form-item label="仓库">
                <el-select
                  v-if="formMode === 'create'"
                  v-model="form.warehouse_id"
                  class="user-form__control"
                  filterable
                  clearable
                  placeholder="选择仓库"
                >
                  <el-option
                    v-for="w in warehouseOptions"
                    :key="w.id"
                    :label="warehouseLabel(w)"
                    :value="w.id"
                  />
                </el-select>
                <div v-else class="user-form__dept-readonly">
                  <el-input :model-value="warehouseLabel(form)" class="user-form__control" disabled />
                  <el-button
                    v-if="formMode === 'edit'"
                    type="primary"
                    plain
                    @click="openChangeWarehouse"
                  >变更所属仓库</el-button>
                </div>
              </el-form-item>
              <el-form-item label="启用状态">
                <el-switch v-model="form.is_active" active-text="启用" inactive-text="停用" />
              </el-form-item>
              <el-form-item label="是否维修工程师">
                <el-switch v-model="form.is_repair_engineer" active-text="是" inactive-text="否" />
              </el-form-item>
            </div>
            <p v-if="formMode === 'create'" class="permission-hint">选择工作组后将自动同步该工作组的权限到用户</p>
            <p v-if="formMode === 'edit'" class="permission-hint">所属科室请用「变更所属科室」，所属仓库请用「变更所属仓库」；修改=纠错当前值，变更=真变更并生成历史。</p>
          </el-form>
        </el-tab-pane>
        <el-tab-pane v-if="form.id && formMode === 'view'" label="科室历史" name="dept_history">
          <el-table v-loading="deptPeriodLoading" :data="deptPeriodRows" border stripe size="small" max-height="360">
            <el-table-column label="科室" min-width="140" show-overflow-tooltip>
              <template #default="{ row }">{{ deptLabel(row) }}</template>
            </el-table-column>
            <el-table-column label="开始" min-width="150">
              <template #default="{ row }">{{ formatTime(row.effective_from) }}</template>
            </el-table-column>
            <el-table-column label="结束" min-width="150">
              <template #default="{ row }">{{ row.effective_to ? formatTime(row.effective_to) : '当前' }}</template>
            </el-table-column>
            <el-table-column label="原因" width="110">
              <template #default="{ row }">
                <StatusTag v-if="row.change_reason" :value="row.change_reason" dict-type="ownership_change_reason" />
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column label="确认状态" width="100">
              <template #default="{ row }">
                <StatusTag :value="row.confirm_status" dict-type="confirm_status" />
              </template>
            </el-table-column>
            <el-table-column label="生成方式" width="110">
              <template #default="{ row }">
                <StatusTag :value="row.source_mode" dict-type="source_mode" />
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane v-if="form.id && formMode === 'edit'" label="补录科室历史" name="dept_backfill">
          <div class="batch-field" style="margin-bottom: 12px">
            <el-button type="primary" @click="openBackfillCreate">新增补录</el-button>
            <span class="permission-hint">保存为待确认；确认后生效且不可改删。默认不改写当前所属科室。</span>
          </div>
          <el-table v-loading="deptPeriodLoading" :data="deptPeriodRows" border stripe size="small" max-height="360">
            <el-table-column label="科室" min-width="140" show-overflow-tooltip>
              <template #default="{ row }">{{ deptLabel(row) }}</template>
            </el-table-column>
            <el-table-column label="开始" min-width="150">
              <template #default="{ row }">{{ formatTime(row.effective_from) }}</template>
            </el-table-column>
            <el-table-column label="结束" min-width="150">
              <template #default="{ row }">{{ row.effective_to ? formatTime(row.effective_to) : '当前' }}</template>
            </el-table-column>
            <el-table-column label="原因" width="110">
              <template #default="{ row }">
                <StatusTag v-if="row.change_reason" :value="row.change_reason" dict-type="ownership_change_reason" />
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column label="确认状态" width="100">
              <template #default="{ row }">
                <StatusTag :value="row.confirm_status" dict-type="confirm_status" />
              </template>
            </el-table-column>
            <el-table-column label="生成方式" width="110">
              <template #default="{ row }">
                <StatusTag :value="row.source_mode" dict-type="source_mode" />
              </template>
            </el-table-column>
            <el-table-column label="操作" width="200" fixed="right">
              <template #default="{ row }">
                <template v-if="row.confirm_status === 'draft'">
                  <el-button link type="primary" @click="openBackfillEdit(row)">修改</el-button>
                  <el-button link type="success" @click="confirmBackfill(row)">确认</el-button>
                  <el-button link type="danger" @click="deleteBackfill(row)">删除</el-button>
                </template>
                <span v-else class="permission-hint">已生效</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane v-if="form.id && formMode === 'view'" label="仓库历史" name="wh_history">
          <el-table v-loading="whPeriodLoading" :data="whPeriodRows" border stripe size="small" max-height="360">
            <el-table-column label="仓库" min-width="140" show-overflow-tooltip>
              <template #default="{ row }">{{ warehouseLabel(row) }}</template>
            </el-table-column>
            <el-table-column label="开始" min-width="150">
              <template #default="{ row }">{{ formatTime(row.effective_from) }}</template>
            </el-table-column>
            <el-table-column label="结束" min-width="150">
              <template #default="{ row }">{{ row.effective_to ? formatTime(row.effective_to) : '当前' }}</template>
            </el-table-column>
            <el-table-column label="原因" width="110">
              <template #default="{ row }">
                <StatusTag v-if="row.change_reason" :value="row.change_reason" dict-type="ownership_change_reason" />
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column label="确认状态" width="100">
              <template #default="{ row }">
                <StatusTag :value="row.confirm_status" dict-type="confirm_status" />
              </template>
            </el-table-column>
            <el-table-column label="生成方式" width="110">
              <template #default="{ row }">
                <StatusTag :value="row.source_mode" dict-type="source_mode" />
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane v-if="form.id && formMode === 'edit'" label="补录仓库历史" name="wh_backfill">
          <div class="batch-field" style="margin-bottom: 12px">
            <el-button type="primary" @click="openWhBackfillCreate">新增补录</el-button>
            <span class="permission-hint">保存为待确认；确认后生效且不可改删。默认不改写当前所属仓库。</span>
          </div>
          <el-table v-loading="whPeriodLoading" :data="whPeriodRows" border stripe size="small" max-height="360">
            <el-table-column label="仓库" min-width="140" show-overflow-tooltip>
              <template #default="{ row }">{{ warehouseLabel(row) }}</template>
            </el-table-column>
            <el-table-column label="开始" min-width="150">
              <template #default="{ row }">{{ formatTime(row.effective_from) }}</template>
            </el-table-column>
            <el-table-column label="结束" min-width="150">
              <template #default="{ row }">{{ row.effective_to ? formatTime(row.effective_to) : '当前' }}</template>
            </el-table-column>
            <el-table-column label="原因" width="110">
              <template #default="{ row }">
                <StatusTag v-if="row.change_reason" :value="row.change_reason" dict-type="ownership_change_reason" />
                <span v-else>—</span>
              </template>
            </el-table-column>
            <el-table-column label="确认状态" width="100">
              <template #default="{ row }">
                <StatusTag :value="row.confirm_status" dict-type="confirm_status" />
              </template>
            </el-table-column>
            <el-table-column label="生成方式" width="110">
              <template #default="{ row }">
                <StatusTag :value="row.source_mode" dict-type="source_mode" />
              </template>
            </el-table-column>
            <el-table-column label="操作" width="200" fixed="right">
              <template #default="{ row }">
                <template v-if="row.confirm_status === 'draft'">
                  <el-button link type="primary" @click="openWhBackfillEdit(row)">修改</el-button>
                  <el-button link type="success" @click="confirmWhBackfill(row)">确认</el-button>
                  <el-button link type="danger" @click="deleteWhBackfill(row)">删除</el-button>
                </template>
                <span v-else class="permission-hint">已生效</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="微信账号" name="wx">
          <template v-if="!form.id">
            <el-empty description="请先保存用户，再维护微信账号" :image-size="72" />
          </template>
          <template v-else>
            <p class="permission-hint">
              多微信号与系统用户按<strong>时间区间</strong>关联；解除绑定=闭合当前区间（保留历史），不做启用/停用开关。
            </p>
            <div v-if="formMode !== 'view'" class="batch-field" style="margin-bottom: 12px">
              <el-input v-model="wxForm.wx_openid" placeholder="微信 openid（手动关联）" clearable />
              <el-input v-model="wxForm.remark" placeholder="备注（可选）" clearable style="margin-top: 8px" />
              <el-button type="primary" :loading="wxSaving" style="margin-top: 8px" @click="saveWxBind">关联</el-button>
            </div>
            <el-table v-loading="wxLoading" :data="wxRows" border stripe size="small" max-height="320">
              <el-table-column label="openid" min-width="160">
                <template #default="{ row }">{{ maskOpenid(row.wx_openid) }}</template>
              </el-table-column>
              <el-table-column label="状态" width="88" align="center">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.effective_to ? 'info' : 'success'">
                    {{ row.effective_to ? '已解绑' : '有效' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="effective_from" label="生效起" min-width="150" />
              <el-table-column prop="effective_to" label="生效止" min-width="150" />
              <el-table-column v-if="formMode !== 'view'" label="操作" width="100" fixed="right" align="center">
                <template #default="{ row }">
                  <el-button
                    v-if="!row.effective_to"
                    link
                    type="danger"
                    :loading="wxSaving"
                    @click="unbindWx(row)"
                  >解除绑定</el-button>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </el-tab-pane>
        <el-tab-pane label="变更记录" name="changelog" lazy>
          <template v-if="!form.id">
            <el-empty description="请先保存用户，再查看变更记录" :image-size="72" />
          </template>
          <EntityChangeHistoryDrawer
            v-else
            :key="String(form.id)"
            embedded
            entity-type="sys_user"
            :entity-id="String(form.id)"
            :embed-max-height="420"
          />
        </el-tab-pane>
      </el-tabs>
      <template #footer>
        <el-button plain class="user-form-cancel-btn" @click="formVisible = false">
          {{ formMode === 'view' ? '关闭' : '取消' }}
        </el-button>
        <el-button
          v-if="formTab === 'basic' && formMode !== 'view'"
          type="primary"
          :loading="savingForm"
          @click="saveForm"
        >保存</el-button>
      </template>
    </AppModal>

    <el-dialog v-model="batchVisible" title="批量修改用户" width="520px" destroy-on-close>
      <p class="permission-hint" style="margin-bottom: 12px">
        已选 {{ selectedCount }} 人。仅更新下方<strong>勾选</strong>的字段，未勾选的保持不变。
      </p>
      <div class="batch-fields">
        <div class="batch-field">
          <el-checkbox v-model="batchForm.setDept">修改科室</el-checkbox>
          <el-select
            v-model="batchForm.dept_id"
            :disabled="!batchForm.setDept"
            filterable
            clearable
            placeholder="选择科室（可清空表示无科室）"
            class="batch-field-control"
          >
            <el-option v-for="d in flatDepts" :key="d.id" :label="deptLabel(d)" :value="d.id" />
          </el-select>
          <el-radio-group v-if="batchForm.setDept" v-model="batchForm.mode">
            <el-radio value="correct">修改（纠错，不新开历史段）</el-radio>
            <el-radio value="transfer">变更（真变更，生成历史）</el-radio>
          </el-radio-group>
        </div>
        <div class="batch-field">
          <el-checkbox v-model="batchForm.setActive">修改启用状态</el-checkbox>
          <el-switch
            v-model="batchForm.is_active"
            :disabled="!batchForm.setActive"
            active-text="启用"
            inactive-text="停用"
            class="batch-field-control"
          />
        </div>
        <div class="batch-field">
          <el-checkbox v-model="batchForm.setRepairEngineer">修改是否维修工程师</el-checkbox>
          <el-switch
            v-model="batchForm.is_repair_engineer"
            :disabled="!batchForm.setRepairEngineer"
            active-text="是"
            inactive-text="否"
            class="batch-field-control"
          />
        </div>
      </div>
      <template #footer>
        <el-button @click="batchVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingBatch" @click="saveBatch">确认修改</el-button>
      </template>
    </el-dialog>

    <AppModal
      v-model="permVisible"
      dialog-class="user-perm-modal"
      title="授权"
      size="sm"
      variant="report"
    >
      <div class="user-perm-body">
        <div v-if="currentUser" class="drawer-user-bar drawer-user-bar--compact">
          <div class="user-avatar" :style="avatarStyle(currentUser.real_name || currentUser.username)">
            {{ avatarText(currentUser.real_name || currentUser.username) }}
          </div>
          <div class="user-cell-info">
            <div class="user-cell-name">{{ currentUser.real_name }}</div>
            <div class="drawer-user-meta">
              <span class="user-cell-sub">@{{ currentUser.username }}</span>
              <el-tag v-if="currentUser.role_name" size="small" type="info" effect="light">
                {{ currentUser.role_name }}
              </el-tag>
              <el-tag
                size="small"
                effect="light"
                :type="currentUser.permission_mode === 'custom' ? 'warning' : 'primary'"
              >
                {{ currentUser.permission_mode === 'custom' ? '自定义权限' : '跟随工作组' }}
              </el-tag>
            </div>
          </div>
        </div>
        <PermissionEditor ref="permEditorRef" class="user-perm-editor" :value="permValue" />
      </div>
      <template #footer>
        <el-button @click="permVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingPerm" @click="savePerm">保存权限</el-button>
      </template>
    </AppModal>

    <AppModal v-model="deptDialogVisible" title="变更所属科室" size="sm">
      <el-form label-width="96px">
        <el-form-item label="所属科室">
          <el-select v-model="deptForm.dept_id" filterable clearable placeholder="选择科室（可清空表示无科室）" style="width: 100%">
            <el-option v-for="d in flatDepts" :key="d.id" :label="deptLabel(d)" :value="d.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="deptDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="deptSaving" @click="submitChangeDept">确定</el-button>
      </template>
    </AppModal>

    <AppModal v-model="backfillVisible" :title="backfillForm.id ? '编辑补录科室' : '新增补录科室'" size="md">
      <el-form label-width="110px">
        <el-form-item label="科室">
          <el-select v-model="backfillForm.dept_id" filterable clearable placeholder="选择科室（可清空表示无科室）" style="width: 100%">
            <el-option v-for="d in flatDepts" :key="d.id" :label="deptLabel(d)" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="开始时间" required>
          <el-date-picker
            v-model="backfillForm.effective_from"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="结束时间" required>
          <el-date-picker
            v-model="backfillForm.effective_to"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="backfillForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="backfillVisible = false">取消</el-button>
        <el-button type="primary" :loading="deptSaving" @click="saveBackfill">保存草稿</el-button>
      </template>
    </AppModal>

    <AppModal v-model="whDialogVisible" title="变更所属仓库" size="sm">
      <el-form label-width="96px">
        <el-form-item label="所属仓库">
          <el-select v-model="whForm.warehouse_id" filterable clearable placeholder="选择仓库（可清空表示无仓库）" style="width: 100%">
            <el-option v-for="w in warehouseOptions" :key="w.id" :label="warehouseLabel(w)" :value="w.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="whDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="whSaving" @click="submitChangeWarehouse">确定</el-button>
      </template>
    </AppModal>

    <AppModal v-model="whBackfillVisible" :title="whBackfillForm.id ? '编辑补录仓库' : '新增补录仓库'" size="md">
      <el-form label-width="110px">
        <el-form-item label="仓库">
          <el-select v-model="whBackfillForm.warehouse_id" filterable clearable placeholder="选择仓库（可清空表示无仓库）" style="width: 100%">
            <el-option v-for="w in warehouseOptions" :key="w.id" :label="warehouseLabel(w)" :value="w.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="开始时间" required>
          <el-date-picker
            v-model="whBackfillForm.effective_from"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="结束时间" required>
          <el-date-picker
            v-model="whBackfillForm.effective_to"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="whBackfillForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="whBackfillVisible = false">取消</el-button>
        <el-button type="primary" :loading="whSaving" @click="saveWhBackfill">保存草稿</el-button>
      </template>
    </AppModal>
  </SystemPageCard>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { ElTree } from 'element-plus'
import http from '@/api/http'
import SystemPageCard from '@/components/system/SystemPageCard.vue'
import PageFilterBar from '@/components/system/PageFilterBar.vue'
import { fetchPage, usePagedList } from '@/composables/usePagedList'
import PermissionEditor, { type PermissionModel } from '@/components/PermissionEditor.vue'
import AppModal from '@/components/AppModal.vue'
import EntityChangeHistoryDrawer from '@/components/EntityChangeHistoryDrawer.vue'
import StatusTag from '@/components/table/StatusTag.vue'
import { useSystemTableHeight } from '@/composables/useSystemTableHeight'
import { useCrossPageSelection } from '@/composables/useCrossPageSelection'
import { promptListActionScope, assertScopeSelection, type ListActionScope } from '@/composables/useListActionScope'

interface TreeNode {
  id: string
  label: string
  children?: TreeNode[]
}

const ALL_ID = '__all__'

const tableHeight = useSystemTableHeight()
const tableRef = ref()
const treeRef = ref<InstanceType<typeof ElTree>>()
const treeLoading = ref(false)
const treeKeyword = ref('')
const selectedTreeId = ref(ALL_ID)
const {
  selectedCount,
  syncFromTable,
  selectedIds,
  clearAll
} = useCrossPageSelection()
const batchScope = ref<ListActionScope>('selected')

const filterActive = ref<boolean | ''>('')
const filterDeptId = ref('')
const filterRepairEngineer = ref<boolean | ''>('')
const filterRoleId = ref('')
const filterPermissionMode = ref('')
const roleOptions = ref<any[]>([])
const flatDepts = ref<any[]>([])
const warehouseOptions = ref<any[]>([])

const treeData = computed<TreeNode[]>(() => {
  const children = [...roleOptions.value]
    .sort((a, b) => Number(a.sort_order ?? 0) - Number(b.sort_order ?? 0))
    .map((r) => ({
      id: String(r.id),
      label: String(r.role_name ?? r.role_code ?? r.id)
    }))
  return [{ id: ALL_ID, label: '全部', children }]
})

watch(treeKeyword, (val) => {
  treeRef.value?.filter(val)
})
const formVisible = ref(false)
const formMode = ref<'create' | 'edit' | 'view'>('create')
const formTab = ref<'basic' | 'wx' | 'changelog' | 'dept_history' | 'dept_backfill' | 'wh_history' | 'wh_backfill'>('basic')
const deptPeriodRows = ref<any[]>([])
const deptPeriodLoading = ref(false)
const deptDialogVisible = ref(false)
const deptSaving = ref(false)
const deptForm = reactive({ dept_id: '' as string })
const backfillVisible = ref(false)
const backfillForm = reactive({
  id: '' as string,
  dept_id: '' as string,
  effective_from: '' as string,
  effective_to: '' as string,
  remark: '' as string
})
const whPeriodRows = ref<any[]>([])
const whPeriodLoading = ref(false)
const whDialogVisible = ref(false)
const whSaving = ref(false)
const whForm = reactive({ warehouse_id: '' as string })
const whBackfillVisible = ref(false)
const whBackfillForm = reactive({
  id: '' as string,
  warehouse_id: '' as string,
  effective_from: '' as string,
  effective_to: '' as string,
  remark: '' as string
})
const wxRows = ref<any[]>([])
const wxSaving = ref(false)
const wxLoading = ref(false)
const wxForm = reactive({ wx_openid: '', remark: '' })
const batchVisible = ref(false)
const permVisible = ref(false)
const formTitle = ref('新增用户')
const form = ref<any>({ is_active: true, is_repair_engineer: false })
const currentUser = ref<any>(null)
const batchForm = reactive({
  setDept: false,
  dept_id: '' as string,
  mode: 'correct' as 'correct' | 'transfer',
  setActive: false,
  is_active: true,
  setRepairEngineer: false,
  is_repair_engineer: false
})

function maskOpenid(v: unknown) {
  const s = v == null ? '' : String(v)
  if (s.length < 6) return s || '—'
  return `${s.slice(0, 3)}***${s.slice(-3)}`
}

function deptLabel(row: any) {
  if (!row) return '-'
  let code = row.dept_code ? String(row.dept_code).trim() : ''
  let name = row.dept_name ? String(row.dept_name).trim() : ''
  if (!code && !name && row.dept_id) {
    const hit = flatDepts.value.find((d: any) => String(d.id) === String(row.dept_id))
    if (hit) {
      code = hit.dept_code ? String(hit.dept_code).trim() : ''
      name = hit.dept_name ? String(hit.dept_name).trim() : ''
    }
  }
  const text = `${code} ${name}`.trim()
  return text || '-'
}

function warehouseLabel(row: any) {
  if (!row) return '-'
  let code = row.warehouse_code ? String(row.warehouse_code).trim() : ''
  let name = row.warehouse_name ? String(row.warehouse_name).trim() : ''
  if (!code && !name && row.warehouse_id) {
    const hit = warehouseOptions.value.find((w: any) => String(w.id) === String(row.warehouse_id))
    if (hit) {
      code = hit.warehouse_code ? String(hit.warehouse_code).trim() : ''
      name = hit.warehouse_name ? String(hit.warehouse_name).trim() : ''
    }
  }
  const text = `${code} ${name}`.trim()
  return text || '-'
}

async function onFormTabChange(name: string | number) {
  if (name === 'wx') await loadWxBinds()
  if (name === 'dept_history') await loadDeptPeriods(false)
  if (name === 'dept_backfill') await loadDeptPeriods(true)
  if (name === 'wh_history') await loadWarehousePeriods(false)
  if (name === 'wh_backfill') await loadWarehousePeriods(true)
}

async function loadWxBinds() {
  if (!form.value?.id) {
    wxRows.value = []
    return
  }
  wxLoading.value = true
  try {
    const { data } = await http.get(`/system/user-wx-bind/by-user/${form.value.id}`)
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '加载微信绑定失败')
      wxRows.value = []
      return
    }
    wxRows.value = Array.isArray(data.data) ? data.data : []
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '加载微信绑定失败')
    wxRows.value = []
  } finally {
    wxLoading.value = false
  }
}

async function saveWxBind() {
  if (!form.value?.id) return
  if (!wxForm.wx_openid.trim()) {
    ElMessage.warning('请填写 openid')
    return
  }
  wxSaving.value = true
  try {
    const { data } = await http.post('/system/user-wx-bind', {
      user_id: form.value.id,
      wx_openid: wxForm.wx_openid.trim(),
      remark: wxForm.remark || null,
      client: 'web'
    })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '关联失败')
      return
    }
    ElMessage.success('已关联')
    wxForm.wx_openid = ''
    wxForm.remark = ''
    await loadWxBinds()
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '关联失败')
  } finally {
    wxSaving.value = false
  }
}

async function unbindWx(row: any) {
  await ElMessageBox.confirm('解除绑定将闭合当前有效区间并保留历史，是否继续？', '解除绑定', {
    type: 'warning'
  })
  wxSaving.value = true
  try {
    const { data } = await http.post(`/system/user-wx-bind/${row.id}/unbind`, { client: 'web' })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '解绑失败')
      return
    }
    ElMessage.success('已解除绑定')
    await loadWxBinds()
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '解绑失败')
  } finally {
    wxSaving.value = false
  }
}

const permValue = ref<PermissionModel>()
const permEditorRef = ref<InstanceType<typeof PermissionEditor>>()
const savingForm = ref(false)
const savingBatch = ref(false)
const savingPerm = ref(false)

const { rows, total, page, size, keyword, loading, load, search, onPageChange } = usePagedList((params) => {
  if (filterActive.value !== '') params.set('isActive', String(filterActive.value))
  if (filterDeptId.value) params.set('deptId', filterDeptId.value)
  if (filterRepairEngineer.value !== '') params.set('isRepairEngineer', String(filterRepairEngineer.value))
  if (filterRoleId.value) params.set('roleId', filterRoleId.value)
  if (filterPermissionMode.value) params.set('permissionMode', filterPermissionMode.value)
  return fetchPage('/system/users/page', params)
})
size.value = 10

function onSearch() {
  onClearSelection()
  search()
}

function filterTreeNode(value: string, data: TreeNode) {
  if (!value) return true
  return data.label.toLowerCase().includes(value.trim().toLowerCase())
}

function onTreeNodeClick(data: TreeNode) {
  selectedTreeId.value = data.id
  filterRoleId.value = data.id === ALL_ID ? '' : data.id
  onSearch()
}

function resetSearch() {
  keyword.value = ''
  filterActive.value = ''
  filterDeptId.value = ''
  filterRepairEngineer.value = ''
  filterPermissionMode.value = ''
  // 重置查询条件时保留左侧树当前工作组筛选
  onClearSelection()
  search()
}

function onSelectionChange(selection: Record<string, unknown>[]) {
  syncFromTable(selection)
}

function onClearSelection() {
  clearAll(tableRef.value)
}

function avatarText(name?: string) {
  const n = (name || 'U').trim()
  return n.slice(0, 1).toUpperCase()
}

function avatarHue(name: string) {
  let hash = 0
  for (let i = 0; i < name.length; i++) hash = name.charCodeAt(i) + ((hash << 5) - hash)
  return Math.abs(hash % 360)
}

function avatarStyle(name?: string) {
  const n = name || 'User'
  const h = avatarHue(n)
  return {
    background: `linear-gradient(135deg, hsl(${h}, 65%, 55%), hsl(${(h + 40) % 360}, 70%, 45%))`
  }
}

function formatTime(v?: unknown) {
  if (!v) return '-'
  const d = new Date(v)
  if (Number.isNaN(d.getTime())) return String(v)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

async function loadRoles() {
  treeLoading.value = true
  try {
    const { data } = await http.get('/system/roles')
    if (data.code === 0) roleOptions.value = data.data ?? []
  } finally {
    treeLoading.value = false
  }
}

onMounted(async () => {
  const [, depts, warehouses] = await Promise.all([
    loadRoles(),
    http.get('/system/departments'),
    http.get('/system/warehouses')
  ])
  if (depts.data.code === 0) flatDepts.value = depts.data.data ?? []
  if (warehouses.data.code === 0) {
    const list = Array.isArray(warehouses.data.data) ? warehouses.data.data : []
    warehouseOptions.value = list.filter((w: any) => w.is_active !== false)
  }
  await load()
  await nextTick()
  treeRef.value?.setCurrentKey(ALL_ID)
})

function openCreate() {
  formMode.value = 'create'
  formTitle.value = '新增用户'
  formTab.value = 'basic'
  deptPeriodRows.value = []
  whPeriodRows.value = []
  wxRows.value = []
  wxForm.wx_openid = ''
  wxForm.remark = ''
  form.value = {
    username: '',
    password: '123456',
    real_name: '',
    is_active: true,
    is_repair_engineer: false,
    role_id: filterRoleId.value || undefined
  }
  formVisible.value = true
}

function openView(row: any) {
  formMode.value = 'view'
  formTitle.value = '查看用户'
  formTab.value = 'basic'
  deptPeriodRows.value = []
  whPeriodRows.value = []
  wxRows.value = []
  wxForm.wx_openid = ''
  wxForm.remark = ''
  form.value = {
    ...row,
    is_active: row.is_active ?? true,
    is_repair_engineer: !!row.is_repair_engineer
  }
  formVisible.value = true
}

function openEdit(row: any) {
  formMode.value = 'edit'
  formTitle.value = '编辑用户'
  formTab.value = 'basic'
  deptPeriodRows.value = []
  whPeriodRows.value = []
  wxRows.value = []
  wxForm.wx_openid = ''
  wxForm.remark = ''
  form.value = {
    ...row,
    is_active: row.is_active ?? true,
    is_repair_engineer: !!row.is_repair_engineer
  }
  formVisible.value = true
}

async function removeUser(row: any) {
  const name = row.real_name || row.username || row.id
  await ElMessageBox.confirm(`确认删除用户「${name}」？删除后不可登录。`, '删除用户', {
    type: 'warning'
  })
  try {
    const { data } = await http.delete(`/system/users/${row.id}`)
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '删除失败')
      return
    }
    ElMessage.success('已删除')
    onClearSelection()
    await load()
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '删除失败')
  }
}

async function openBatch() {
  const scope = await promptListActionScope(selectedCount.value, '批量修改')
  if (!scope || !assertScopeSelection(scope, selectedCount.value)) return
  batchScope.value = scope
  batchForm.setDept = false
  batchForm.dept_id = ''
  batchForm.mode = 'correct'
  batchForm.setActive = false
  batchForm.is_active = true
  batchForm.setRepairEngineer = false
  batchForm.is_repair_engineer = false
  batchVisible.value = true
}

async function saveBatch() {
  if (!batchForm.setDept && !batchForm.setActive && !batchForm.setRepairEngineer) {
    ElMessage.warning('请至少勾选一项要修改的字段')
    return
  }
  if (batchForm.setDept && batchForm.mode !== 'correct' && batchForm.mode !== 'transfer') {
    ElMessage.warning('请选择修改或变更')
    return
  }
  const scopeHint =
    batchScope.value === 'all'
      ? '当前查询条件下的全部用户'
      : `已勾选的 ${selectedIds().length} 名用户`
  await ElMessageBox.confirm(`将对${scopeHint}批量修改已勾选字段，是否继续？`, '批量修改', {
    type: 'warning'
  })
  savingBatch.value = true
  try {
    const payload: Record<string, unknown> = {
      setDept: batchForm.setDept,
      dept_id: batchForm.setDept ? (batchForm.dept_id || null) : undefined,
      mode: batchForm.setDept ? batchForm.mode : undefined,
      client: 'web',
      setActive: batchForm.setActive,
      is_active: batchForm.setActive ? batchForm.is_active : undefined,
      setRepairEngineer: batchForm.setRepairEngineer,
      is_repair_engineer: batchForm.setRepairEngineer ? batchForm.is_repair_engineer : undefined
    }
    if (batchScope.value === 'all') {
      payload.all = true
      if (keyword.value) payload.keyword = keyword.value
      if (filterActive.value !== '') payload.isActive = filterActive.value
      if (filterDeptId.value) payload.deptId = filterDeptId.value
      if (filterRepairEngineer.value !== '') payload.isRepairEngineer = filterRepairEngineer.value
      if (filterRoleId.value) payload.roleId = filterRoleId.value
      if (filterPermissionMode.value) payload.permissionMode = filterPermissionMode.value
    } else {
      payload.userIds = selectedIds()
    }
    const { data } = await http.post('/system/users/batch-update', payload)
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '批量修改失败')
      return
    }
    ElMessage.success(`已更新 ${data.data?.updated ?? 0} 名用户`)
    batchVisible.value = false
    onClearSelection()
    await load()
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '批量修改失败')
  } finally {
    savingBatch.value = false
  }
}

async function saveForm() {
  if (!form.value.username || !form.value.real_name) {
    ElMessage.warning('请填写用户名和姓名')
    return
  }
  savingForm.value = true
  try {
    if (form.value.id) {
      const { data } = await http.put(`/system/users/${form.value.id}`, form.value)
      if (data.code !== 0) {
        ElMessage.error(data.message || '保存失败')
        return
      }
    } else {
      const { data } = await http.post('/system/users', form.value)
      if (data.code !== 0) {
        ElMessage.error(data.message || '创建失败')
        return
      }
      if (form.value.role_id) {
        const roleRes = await http.put(`/system/users/${data.data.id}/role`, {
          role_id: form.value.role_id,
          syncPermissions: true
        })
        if (roleRes.data.code !== 0) {
          ElMessage.warning('用户已创建，但工作组分配失败：' + (roleRes.data.message || ''))
        }
      }
    }
    ElMessage.success('保存成功')
    formVisible.value = false
    await load()
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '保存失败')
  } finally {
    savingForm.value = false
  }
}

async function loadDeptPeriods(includeDraft: boolean) {
  if (!form.value?.id) {
    deptPeriodRows.value = []
    return
  }
  deptPeriodLoading.value = true
  try {
    const { data } = await http.get(`/system/users/${form.value.id}/dept-periods`, {
      params: { include_draft: includeDraft }
    })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '加载科室历史失败')
      deptPeriodRows.value = []
      return
    }
    deptPeriodRows.value = Array.isArray(data.data) ? data.data : []
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '加载科室历史失败')
    deptPeriodRows.value = []
  } finally {
    deptPeriodLoading.value = false
  }
}

function openChangeDept() {
  deptForm.dept_id = form.value?.dept_id ? String(form.value.dept_id) : ''
  deptDialogVisible.value = true
}

async function pickChangeMode(): Promise<'transfer' | 'correct' | null> {
  try {
    await ElMessageBox.confirm(
      '请选择变更性质：「变更」将生成历史记录；「修改」仅修正当前值，不新开历史段。',
      '确认变更性质',
      {
        distinguishCancelAndClose: true,
        confirmButtonText: '变更（生成历史）',
        cancelButtonText: '修改（纠错）',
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
  if (!form.value?.id) return
  const mode = await pickChangeMode()
  if (!mode) return
  deptSaving.value = true
  try {
    const { data } = await http.post(`/system/users/${form.value.id}/change-dept`, {
      dept_id: deptForm.dept_id || null,
      mode,
      client: 'web'
    })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '变更所属科室失败')
      return
    }
    form.value = {
      ...form.value,
      ...data.data,
      is_active: data.data?.is_active ?? form.value.is_active,
      is_repair_engineer: !!data.data?.is_repair_engineer
    }
    ElMessage.success(mode === 'transfer' ? '已变更所属科室' : '已修改所属科室')
    deptDialogVisible.value = false
    await load()
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '变更所属科室失败')
  } finally {
    deptSaving.value = false
  }
}

function openBackfillCreate() {
  backfillForm.id = ''
  backfillForm.dept_id = ''
  backfillForm.effective_from = ''
  backfillForm.effective_to = ''
  backfillForm.remark = ''
  backfillVisible.value = true
}

function openBackfillEdit(row: any) {
  backfillForm.id = String(row.id)
  backfillForm.dept_id = row.dept_id ? String(row.dept_id) : ''
  backfillForm.effective_from = toPickerValue(row.effective_from)
  backfillForm.effective_to = toPickerValue(row.effective_to)
  backfillForm.remark = row.remark ? String(row.remark) : ''
  backfillVisible.value = true
}

function toPickerValue(v: unknown) {
  if (!v) return ''
  const s = String(v)
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}/.test(s)) return s.slice(0, 19)
  const d = new Date(s)
  if (Number.isNaN(d.getTime())) return ''
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

async function saveBackfill() {
  if (!form.value?.id) return
  if (!backfillForm.effective_from || !backfillForm.effective_to) {
    ElMessage.warning('请填写闭合起止时间')
    return
  }
  deptSaving.value = true
  try {
    const payload = {
      dept_id: backfillForm.dept_id || null,
      effective_from: backfillForm.effective_from,
      effective_to: backfillForm.effective_to,
      remark: backfillForm.remark || null,
      client: 'web'
    }
    const { data } = backfillForm.id
      ? await http.put(`/system/users/${form.value.id}/dept-periods/${backfillForm.id}`, payload)
      : await http.post(`/system/users/${form.value.id}/dept-periods/backfill`, payload)
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '保存补录失败')
      return
    }
    ElMessage.success('已保存为待确认')
    backfillVisible.value = false
    await loadDeptPeriods(true)
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '保存补录失败')
  } finally {
    deptSaving.value = false
  }
}

async function confirmBackfill(row: any) {
  await ElMessageBox.confirm('确认后该区间生效且不可修改或删除，是否继续？', '确认补录', { type: 'warning' })
  try {
    const { data } = await http.post(`/system/users/${form.value.id}/dept-periods/${row.id}/confirm`, { client: 'web' })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '确认失败')
      return
    }
    ElMessage.success('已确认生效')
    await loadDeptPeriods(true)
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '确认失败')
  }
}

async function deleteBackfill(row: any) {
  await ElMessageBox.confirm('确认删除该待确认补录？', '删除补录', { type: 'warning' })
  try {
    const { data } = await http.delete(`/system/users/${form.value.id}/dept-periods/${row.id}`, {
      params: { client: 'web' }
    })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '删除失败')
      return
    }
    ElMessage.success('已删除')
    await loadDeptPeriods(true)
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '删除失败')
  }
}

async function loadWarehousePeriods(includeDraft: boolean) {
  if (!form.value?.id) {
    whPeriodRows.value = []
    return
  }
  whPeriodLoading.value = true
  try {
    const { data } = await http.get(`/system/users/${form.value.id}/warehouse-periods`, {
      params: { include_draft: includeDraft }
    })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '加载仓库历史失败')
      whPeriodRows.value = []
      return
    }
    whPeriodRows.value = Array.isArray(data.data) ? data.data : []
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '加载仓库历史失败')
    whPeriodRows.value = []
  } finally {
    whPeriodLoading.value = false
  }
}

function openChangeWarehouse() {
  whForm.warehouse_id = form.value?.warehouse_id ? String(form.value.warehouse_id) : ''
  whDialogVisible.value = true
}

async function submitChangeWarehouse() {
  if (!form.value?.id) return
  const mode = await pickChangeMode()
  if (!mode) return
  whSaving.value = true
  try {
    const { data } = await http.post(`/system/users/${form.value.id}/change-warehouse`, {
      warehouse_id: whForm.warehouse_id || null,
      mode,
      client: 'web'
    })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '变更所属仓库失败')
      return
    }
    form.value = {
      ...form.value,
      ...data.data,
      is_active: data.data?.is_active ?? form.value.is_active,
      is_repair_engineer: !!data.data?.is_repair_engineer
    }
    ElMessage.success(mode === 'transfer' ? '已变更所属仓库' : '已修改所属仓库')
    whDialogVisible.value = false
    await load()
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '变更所属仓库失败')
  } finally {
    whSaving.value = false
  }
}

function openWhBackfillCreate() {
  whBackfillForm.id = ''
  whBackfillForm.warehouse_id = ''
  whBackfillForm.effective_from = ''
  whBackfillForm.effective_to = ''
  whBackfillForm.remark = ''
  whBackfillVisible.value = true
}

function openWhBackfillEdit(row: any) {
  whBackfillForm.id = String(row.id)
  whBackfillForm.warehouse_id = row.warehouse_id ? String(row.warehouse_id) : ''
  whBackfillForm.effective_from = toPickerValue(row.effective_from)
  whBackfillForm.effective_to = toPickerValue(row.effective_to)
  whBackfillForm.remark = row.remark ? String(row.remark) : ''
  whBackfillVisible.value = true
}

async function saveWhBackfill() {
  if (!form.value?.id) return
  if (!whBackfillForm.effective_from || !whBackfillForm.effective_to) {
    ElMessage.warning('请填写闭合起止时间')
    return
  }
  whSaving.value = true
  try {
    const payload = {
      warehouse_id: whBackfillForm.warehouse_id || null,
      effective_from: whBackfillForm.effective_from,
      effective_to: whBackfillForm.effective_to,
      remark: whBackfillForm.remark || null,
      client: 'web'
    }
    const { data } = whBackfillForm.id
      ? await http.put(`/system/users/${form.value.id}/warehouse-periods/${whBackfillForm.id}`, payload)
      : await http.post(`/system/users/${form.value.id}/warehouse-periods/backfill`, payload)
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '保存补录失败')
      return
    }
    ElMessage.success('已保存为待确认')
    whBackfillVisible.value = false
    await loadWarehousePeriods(true)
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '保存补录失败')
  } finally {
    whSaving.value = false
  }
}

async function confirmWhBackfill(row: any) {
  await ElMessageBox.confirm('确认后该区间生效且不可修改或删除，是否继续？', '确认补录', { type: 'warning' })
  try {
    const { data } = await http.post(`/system/users/${form.value.id}/warehouse-periods/${row.id}/confirm`, { client: 'web' })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '确认失败')
      return
    }
    ElMessage.success('已确认生效')
    await loadWarehousePeriods(true)
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '确认失败')
  }
}

async function deleteWhBackfill(row: any) {
  await ElMessageBox.confirm('确认删除该待确认补录？', '删除补录', { type: 'warning' })
  try {
    const { data } = await http.delete(`/system/users/${form.value.id}/warehouse-periods/${row.id}`, {
      params: { client: 'web' }
    })
    if (data.code !== 0 && data.code !== 200) {
      ElMessage.error(data.message || '删除失败')
      return
    }
    ElMessage.success('已删除')
    await loadWarehousePeriods(true)
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '删除失败')
  }
}

async function openPerm(row: any) {
  currentUser.value = row
  const { data } = await http.get(`/system/users/${row.id}/permissions`)
  if (data.code === 0) {
    permValue.value = data.data.permissions as PermissionModel
    permVisible.value = true
  }
}

async function savePerm() {
  if (!currentUser.value || !permEditorRef.value) return
  savingPerm.value = true
  try {
    const perms = permEditorRef.value.getPermissions()
    await http.put(`/system/users/${currentUser.value.id}/permissions`, perms)
    ElMessage.success('用户权限已保存')
    permVisible.value = false
    load()
  } catch (e: any) {
    ElMessage.error(e?.response?.data?.message || '保存失败')
  } finally {
    savingPerm.value = false
  }
}

</script>

<style scoped>
.user-page {
  display: flex;
  gap: 3px;
  height: 100%;
  min-height: 0;
}

.tree-pane {
  width: 280px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
  background: #fff;
  border: 1px solid var(--meis-border-light);
  border-radius: var(--meis-card-radius);
  box-shadow: var(--meis-card-shadow);
  overflow: hidden;
}

.tree-pane__header {
  flex-shrink: 0;
  padding: 12px 14px;
  font-size: 14px;
  font-weight: 600;
  color: var(--meis-text-primary);
  border-bottom: 1px solid var(--meis-border-light);
}

.tree-pane__search {
  flex-shrink: 0;
  padding: 10px 12px 0;
}

.tree-pane__tree {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 8px 8px 12px;
}

.list-pane {
  flex: 1;
  min-width: 0;
  min-height: 0;
}

.user-form-tabs {
  height: 100%;
}

.user-form-tabs :deep(.el-tabs__content) {
  padding-top: 8px;
}

.user-form-cancel-btn.is-plain {
  --el-button-text-color: #f56c6c;
  --el-button-border-color: #f56c6c;
  --el-button-bg-color: #fff;
  color: #f56c6c !important;
  border-color: #f56c6c !important;
  background: #fff !important;
}

.user-form-cancel-btn.is-plain:hover,
.user-form-cancel-btn.is-plain:focus {
  color: #fff !important;
  background: #f56c6c !important;
  border-color: #f56c6c !important;
}

.user-form-grid {
  display: grid;
  grid-template-columns: repeat(2, max-content);
  column-gap: 20px;
  row-gap: 0;
  justify-content: start;
}

.user-form :deep(.el-form-item) {
  margin-bottom: 14px;
}

.user-form__control {
  width: 160px;
}

.user-form__dept-readonly {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.user-form :deep(.user-form__control.el-select),
.user-form :deep(.user-form__control.el-input) {
  width: 160px;
}

.user-table :deep(.col-operations .cell) {
  overflow: visible;
  padding-left: 8px;
  padding-right: 8px;
}

.drawer-user-bar--compact {
  padding: 8px 12px;
  margin-bottom: 6px;
  flex-shrink: 0;
}

.user-perm-body {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.user-perm-editor {
  flex: 1 1 auto;
  min-height: 0;
}

.user-table .table-actions {
  gap: 10px;
  width: 100%;
  justify-content: center;
}

.user-table .table-actions :deep(.el-button) {
  padding-left: 2px;
  padding-right: 2px;
  margin-left: 0;
}

.batch-fields {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.batch-field {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  padding: 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.batch-field-control {
  width: 100%;
  max-width: 100%;
}
</style>
