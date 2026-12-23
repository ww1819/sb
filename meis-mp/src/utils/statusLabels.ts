/**
 * 业务状态码 → 中文（与 sys_dict / Web i18n catalog 对齐）。
 * I18N 预留：后续可按 locale 切换。PLT-STATUS-CN-01 / §5.13。
 */

export type AppLocale = 'zh-CN'
export const DEFAULT_LOCALE: AppLocale = 'zh-CN'

const ZH: Record<string, Record<string, string>> = {
  device_status: {
    normal: '正常',
    in_use: '在用',
    maintenance: '维修中',
    scrap: '已报废',
    pending_verify: '已维修待验收',
    returned: '已退货',
    idle: '闲置',
    borrowed: '借出中',
    inventory_loss: '盘亏已核销'
  },
  disposition_type: {
    entry: '入库',
    outbound: '出库',
    return: '退库',
    transfer: '调拨/转仓',
    goods_return: '退货',
    scrap: '报废',
    inventory_loss: '盘亏',
    ownership_transfer: '手工归属变更'
  },
  external_disposition_type: {
    inventory_loss: '盘亏核销',
    scrap: '报废处置',
    transfer_out: '调出/转让',
    revalue: '资产重估',
    other: '其他财务处置'
  },
  disposition_source: {
    manual: '手工登记',
    kingdee: '金蝶',
    other: '其他系统'
  },
  wo_status: {
    draft: '未提交',
    reported: '报修中',
    dispatching: '派单中',
    pending_accept: '待接单',
    accepted: '已接单',
    repairing: '维修中',
    pending_verify: '已维修待验收',
    verify_rejected: '拒绝验收',
    verified: '已验收',
    closed: '已关闭',
    cancelled: '已取消',
    suspended: '已挂起'
  },
  apply_confirm_status: {
    draft: '未确认',
    confirmed: '已确认'
  },
  doc_event_type: {
    created: '创建',
    draft: '草稿',
    submit: '提交',
    resubmit: '重新提交',
    withdraw: '撤回',
    accept: '受理',
    return: '打回',
    reject: '整单不通过',
    audit_complete: '审核完成',
    suspend: '挂起',
    resume: '恢复挂起',
    confirm: '单据确认',
    void: '作废',
    manual_audit: '会签进程',
    manual_audit_confirm: '会签确认',
    manual_audit_abort: '会签中止',
    manual_audit_supersede: '会签取代',
    phase_bargaining: '进入议价',
    phase_packaged: '已组包',
    phase_bidding: '进入招标',
    phase_awarded: '已定标',
    phase_contracted: '已签合同',
    phase_accepting: '验收中',
    phase_closed: '采购闭环',
    phase_aborted: '采购中止'
  },
  self_check_status: {
    draft: '自查草稿',
    submitted: '已交自查',
    passed: '自查通过',
    returned: '自查退回'
  },
  package_lock_status: {
    unlocked: '未锁定',
    locked: '已锁定'
  },
  bid_publish_status: {
    unpublished: '未发布',
    published: '已发布'
  },
  bid_exec_status: {
    none: '未进入执行',
    clarifying: '澄清中',
    bidding: '招标中',
    opened: '已开标',
    evaluating: '评标中',
    awarded: '已定标'
  },
  bargain_lock_status: {
    unlocked: '未办结',
    locked: '已办结'
  },
  contract_effect_status: {
    draft: '草案',
    sent: '已送签',
    sealed: '已盖章',
    effective: '已生效'
  },
  acceptance_close_status: {
    open: '未关闭',
    closed: '已关闭'
  },
  acceptance_structure: {
    single_stage: '一单多阶段',
    multi_stage: '分段多单'
  },
  accept_kind: {
    arrival: '到货验收',
    trial: '试运行验收',
    final: '终验',
    combined: '合并验收',
    reinspect: '整改再验'
  },
  accept_stage: {
    none: '未开始',
    arrival: '到货初验',
    trial: '安装试运行',
    final: '终验办结'
  },
  convert_status: {
    none: '未转正',
    ready: '可转正',
    converted: '已转正'
  },
  purchase_method: {
    public_bidding: '公开招标',
    single_source: '单一来源',
    invite_bid: '邀请招标',
    competitive_negotiation: '竞争性谈判/磋商',
    inquiry: '询价',
    sole_source: '单一来源',
    in_house: '院内自主',
    centralized: '集中采购'
  },
  accept_status: {
    none: '未受理',
    accepted: '已受理'
  },
  suspend_status: {
    none: '否',
    suspended: '已挂起'
  },
  approval_status: {
    draft: '待提交',
    pending: '待审核',
    in_review: '会签中',
    approved: '已通过',
    rejected: '已驳回',
    withdrawn: '已撤回'
  },
  submit_status: {
    draft: '待提交',
    submitted: '已提交',
    withdrawn: '已撤回'
  },
  purchase_phase: {
    none: '未进入采购',
    bargaining: '议价中',
    packaged: '已组包',
    bidding: '招标中',
    awarded: '已定标',
    contracted: '已签合同',
    accepting: '验收中',
    closed: '采购闭环',
    aborted: '采购中止'
  },
  void_status: {
    normal: '否',
    voided: '是'
  },
  loan_status: {
    draft: '草稿',
    pending: '待审批',
    approved: '已审批',
    on_loan: '借出中',
    returned: '已归还',
    rejected: '已驳回'
  },
  return_status: {
    draft: '草稿',
    pending: '待审批',
    approved: '已审批',
    rejected: '已驳回',
    returned: '已退库'
  },
  check_status: {
    planning: '计划中',
    in_progress: '盘点中',
    completed: '已完成'
  },
  audit_status: {
    pending: '待审核',
    approved: '已审核',
    rejected: '已驳回'
  },
  check_type: {
    annual: '年度盘点',
    spot: '抽盘',
    dept: '科室盘点'
  },
  scrap_status: {
    draft: '草稿',
    pending: '审批中',
    approved: '已批准',
    disposed: '已处置',
    rejected: '已驳回'
  },
  eq_class: {
    class_1: 'Ⅰ类',
    class_2: 'Ⅱ类',
    class_3: 'Ⅲ类'
  },
  device_criticality: {
    high: '高',
    medium: '中',
    low: '低'
  },
  acquisition_mode: {
    purchase: '购入',
    donation: '捐赠',
    transfer_in: '划拨',
    finance_lease: '融资租赁',
    other: '其他'
  },
  depreciation_method: {
    straight_line: '平均年限法',
    units_of_production: '工作量法',
    other: '其他'
  },
  unpack_result: {
    intact: '完好',
    damaged: '破损',
    missing_parts: '缺件',
    other: '其他'
  },
  repair_cause: {
    mechanical: '机械故障',
    electrical: '电气故障',
    software: '软件故障',
    human: '人为损坏',
    consumable: '耗材/附件',
    other: '其他'
  },
  verify_result: {
    pass: '通过',
    fail: '不通过',
    passed: '通过',
    failed: '不通过'
  },
  device_license_type: {
    registration: '注册证',
    metrology: '计量证书',
    special: '特种许可',
    inspection: '强检证书',
    installation: '安装验收合格证',
    radiation: '放射许可',
    other: '其他'
  },
  device_archive_type: {
    certificate: '合格证',
    manual: '说明书',
    tech_doc: '技术文档',
    image: '图片',
    other: '其他资料',
    archive: '技术文档'
  },
  device_archive_source: {
    upload: '上传',
    eloam: '高拍仪',
    copy: '复制',
    contract: '合同',
    purchase: '采购归档',
    repair_high: '维修申请归档'
  },
  purchase_chain_status: {
    open: '进行中',
    closed: '已关闭',
    cancelled: '已取消'
  },
  purchase_unit_slot_status: {
    unbound: '待绑定',
    bound: '已绑定',
    superseded: '已折返',
    cancelled: '已取消'
  },
  purchase_attempt_status: {
    open: '进行中',
    closed: '已关闭'
  },
  purchase_fork_reason: {
    initial: '初始',
    rebidding: '再招',
    rejected_retry: '未通过再招',
    repack: '重新组包'
  },
  purchase_attempt_result: {
    in_progress: '进行中',
    passed: '通过',
    rejected: '未通过',
    failed_bid: '流标',
    cancelled: '已取消',
    repacked: '已重新组包',
    completed: '已完成'
  },
  auth_scope: {
    operate: '操作授权',
    maintain: '维保授权',
    operate_maintain: '操作+维护'
  },
  warranty_coverage_type: {
    full: '全保',
    labor: '仅人工',
    parts: '仅配件',
    onsite: '上门服务',
    other: '其他'
  },
  accessory_status: {
    in_use: '在用',
    missing: '缺失',
    damaged: '损坏',
    scrapped: '报废'
  },
  udi_change_reason: {
    update: '更新',
    correct: '纠错',
    import: '导入'
  },
  source_mode: {
    biz_doc: '业务单据',
    biz_op: '业务操作写回',
    manual_backfill: '手工补录',
    system: '系统生成',
    manual_transfer: '手工真变更',
    manual_correct: '手工纠错',
    external: '外部/财务',
    from_workorder: '维修工单',
    excel_import: 'Excel导入',
    manual: '手动登记'
  },
  device_person_role: {
    clinical_owner: '临床责任人',
    asset_manager: '资产管理员',
    receiver: '领用人'
  },
  ownership_change_reason: {
    biz_doc: '业务单据',
    manual_transfer: '手工真变更',
    manual_correct: '手工纠错',
    manual_backfill: '手工补录',
    import: '导入',
    inbound: '入库',
    issue: '发放',
    outbound: '出库',
    transfer: '调拨',
    device_outbound: '出库',
    device_return: '退库',
    device_goods_return: '退货',
    device_scrap: '报废',
    repair_workorder: '维修工单',
    ops_auto_repair: '运维自动报修',
    external_disposition: '外部处置',
    biz_op: '业务操作写回'
  },
  service_expiry_basis: {
    enable: '启用日期+年限',
    production: '生产日期+年限',
    acceptance: '验收日期+年限',
    purchase: '购置日期+年限',
    created: '录入日期+年限'
  },
  maintain_exec_status: {
    draft: '草稿',
    pending: '待执行',
    in_progress: '执行中',
    submitted: '已提交',
    audited: '已审核',
    completed: '已完成'
  },
  inspect_exec_status: {
    draft: '草稿',
    pending: '待执行',
    in_progress: '执行中',
    submitted: '已提交',
    audited: '已审核',
    completed: '已完成'
  },
  maintain_exec_item_status: {
    pending: '待执行',
    in_progress: '执行中',
    completed: '已完成',
    confirmed: '已确认'
  },
  inspect_exec_item_status: {
    pending: '待执行',
    in_progress: '执行中',
    completed: '已完成',
    confirmed: '已确认'
  },
  execution_channel: {
    web: 'Web',
    app: 'App',
    mp: '小程序'
  },
  record_mode: {
    realtime: '实时',
    backfill: '补录'
  },
  ops_execution_status: {
    draft: '草稿',
    pending: '待执行',
    in_progress: '执行中',
    submitted: '已提交',
    audited: '已审核',
    completed: '已完成',
    cancelled: '已取消'
  },
  metrology_result: {
    pass: '合格',
    fail: '不合格',
    na: '不适用',
    pending: '待检'
  },
  inventory_check_status: {
    planning: '计划中',
    in_progress: '盘点中',
    completed: '已完成',
    cancelled: '已取消'
  },
  inventory_item_result: {
    matched: '账实相符',
    mismatch: '不符',
    missing: '未找到',
    surplus: '盘盈',
    pending: '待盘'
  },
  lifecycle_stage: {
    apply: '申请',
    apply_draft: '草稿',
    apply_submit: '提交',
    apply_withdraw: '撤回',
    apply_accept: '受理',
    apply_return: '打回',
    apply_countersign: '会签中',
    apply_cs_pre: '会签前',
    apply_cs_ing: '会签中',
    apply_cs_done: '会签完成',
    apply_final: '会签完成',
    apply_approval: '会签完成',
    apply_suspend: '挂起/恢复',
    apply_confirm: '申请确认',
    apply_approve: '会签完成',
    meeting: '上会',
    demand_research: '需求调研',
    engineer_review: '工程师审核',
    argumentation: '论证',
    demand_submit: '需求提报',
    bargain: '议价',
    project: '采购项目',
    bidding: '招标',
    repack: '重新组包',
    contract: '合同',
    payment: '付款',
    acceptance: '验收',
    pre_device: '预台账',
    entry: '入库',
    issue: '出库',
    in_use: '使用期事件',
    scrap: '报废',
    link: '关联采购过程'
  },
  lifecycle_result: {
    draft: '草稿',
    in_progress: '进行中',
    passed: '通过',
    rejected: '未通过',
    failed_bid: '流标',
    cancelled: '已取消',
    repacked: '已重新组包',
    completed: '已完成',
    submitted: '已提交',
    withdrawn: '已撤回',
    accepted: '已受理',
    returned: '已打回',
    suspend: '挂起',
    resume: '恢复',
    voided: '已作废',
    ended: '已结束',
    continue: '继续',
    discovered: '已发现尚未确认关联',
    formal: '入库时已关联',
    backfill: '事后补关联'
  },
  lifecycle_link_type: {
    formal: '入库时已关联',
    backfill: '事后补关联',
    discovered: '已发现尚未确认关联'
  },
  bargain_review_result: {
    passed: '议价通过',
    rejected: '议价未通过'
  },
  acceptance_check_result: {
    pending: '待检',
    passed: '合格',
    failed: '不合格'
  },
  fin_sync_status: {
    draft: '草稿',
    running: '执行中',
    completed: '已完成',
    failed: '失败'
  },
  fin_sync_action: {
    pending: '待处理',
    create: '新建台账',
    skip: '跳过',
    update: '更新',
    conflict: '冲突'
  },
  fin_sync_conflict_policy: {
    skip_existing: '已有编码跳过',
    overwrite: '覆盖更新（待确认）',
    manual: '人工确认（待确认）'
  },
  bidding_review_result: {
    passed: '招标通过',
    rejected: '招标未通过',
    failed_bid: '流标'
  },
  dept_argument_conclusion: {
    done: '已论证通过',
    pending: '待论证',
    na: '不适用'
  },
  config_license_type: {
    class_a: '甲类',
    class_b: '乙类',
    other: '其他'
  },
  license_handle_status: {
    pending: '未办理',
    processing: '办理中',
    certified: '已获证',
    expired: '已过期',
    na: '不适用'
  },
  annual_budget_listed: {
    yes: '是',
    no: '否',
    unknown: '未知'
  },
  payment_confirm_status: {
    draft: '草稿',
    confirmed: '已确认'
  },
  manual_audit_confirm_status: {
    draft: '草稿',
    confirmed: '已确认',
    aborted: '已中止',
    superseded: '已取代'
  },
  apply_confirm_status: {
    draft: '未确认',
    confirmed: '已确认'
  },
  doc_event_type: {
    created: '创建',
    draft: '草稿',
    submit: '提交',
    resubmit: '重新提交',
    withdraw: '撤回',
    accept: '受理',
    return: '打回',
    reject: '整单不通过',
    audit_complete: '审核完成',
    suspend: '挂起',
    resume: '恢复挂起',
    confirm: '单据确认',
    void: '作废',
    manual_audit: '会签进程',
    manual_audit_confirm: '会签确认',
    manual_audit_abort: '会签中止',
    manual_audit_supersede: '会签取代',
    phase_bargaining: '进入议价',
    phase_packaged: '已组包',
    phase_bidding: '进入招标',
    phase_awarded: '已定标',
    phase_contracted: '已签合同',
    phase_accepting: '验收中',
    phase_closed: '采购闭环',
    phase_aborted: '采购中止'
  },
  self_check_status: {
    draft: '自查草稿',
    submitted: '已交自查',
    passed: '自查通过',
    returned: '自查退回'
  },
  package_lock_status: {
    unlocked: '未锁定',
    locked: '已锁定'
  },
  bid_publish_status: {
    unpublished: '未发布',
    published: '已发布'
  },
  bid_exec_status: {
    none: '未进入执行',
    clarifying: '澄清中',
    bidding: '招标中',
    opened: '已开标',
    evaluating: '评标中',
    awarded: '已定标'
  },
  bargain_lock_status: {
    unlocked: '未办结',
    locked: '已办结'
  },
  contract_effect_status: {
    draft: '草案',
    sent: '已送签',
    sealed: '已盖章',
    effective: '已生效'
  },
  acceptance_close_status: {
    open: '未关闭',
    closed: '已关闭'
  },
  acceptance_structure: {
    single_stage: '一单多阶段',
    multi_stage: '分段多单'
  },
  accept_kind: {
    arrival: '到货验收',
    trial: '试运行验收',
    final: '终验',
    combined: '合并验收',
    reinspect: '整改再验'
  },
  accept_stage: {
    none: '未开始',
    arrival: '到货初验',
    trial: '安装试运行',
    final: '终验办结'
  },
  convert_status: {
    none: '未转正',
    ready: '可转正',
    converted: '已转正'
  },
  purchase_method: {
    public_bidding: '公开招标',
    single_source: '单一来源',
    invite_bid: '邀请招标',
    competitive_negotiation: '竞争性谈判/磋商',
    inquiry: '询价',
    sole_source: '单一来源',
    in_house: '院内自主',
    centralized: '集中采购'
  },
  accept_status: {
    none: '未受理',
    accepted: '已受理'
  },
  suspend_status: {
    none: '否',
    suspended: '已挂起'
  },
  approval_status: {
    draft: '待提交',
    pending: '待审核',
    in_review: '会签中',
    approved: '已通过',
    rejected: '已驳回',
    withdrawn: '已撤回'
  },
  submit_status: {
    draft: '待提交',
    submitted: '已提交',
    withdrawn: '已撤回'
  },
  purchase_phase: {
    none: '未进入采购',
    bargaining: '议价中',
    packaged: '已组包',
    bidding: '招标中',
    awarded: '已定标',
    contracted: '已签合同',
    accepting: '验收中',
    closed: '采购闭环',
    aborted: '采购中止'
  },
  void_status: {
    normal: '否',
    voided: '是'
  },
  contract_status: {
    active: '生效',
    completed: '已完成',
    terminated: '已终止'
  },
  payment_status: {
    pending: '待付款',
    paid: '已付款'
  },
  manual_audit_result: {
    passed: '通过',
    rejected: '不通过',
    record_only: '仅记录'
  },
  yes_no: {
    true: '是',
    false: '否',
    '1': '是',
    '0': '否'
  },
  check_flag: {
    '1': '符合',
    '0': '不符合'
  },
  demo_level: {
    routine: '常规论证',
    class_b: '乙类论证',
    class_a: '甲类论证'
  },
  expert_recommend: {
    agree: '同意',
    disagree: '不同意',
    conditional: '有条件同意'
  },
  acceptance_result: {
    in_progress: '进行中',
    passed: '合格',
    failed: '不合格',
    partial_passed: '部分合格'
  },
  line_accept_result: {
    pending: '待验',
    passed: '合格',
    failed: '不合格'
  },
  pre_device_status: {
    draft: '草稿',
    pending_review: '待审核',
    approved: '已通过',
    converted: '已转正',
    cancelled: '已作废'
  },
  purchase_param_status: {
    draft: '草稿',
    submitted: '已提交'
  }
}

export function resolveStatusLabel(
  dictType: string | undefined,
  value: unknown,
  locale: AppLocale = DEFAULT_LOCALE
): string {
  if (value === null || value === undefined || value === '') return '—'
  const code = String(value)
  if (/[\u4e00-\u9fff]/.test(code)) return code
  const hit = locale === 'zh-CN' && dictType ? ZH[dictType]?.[code] : undefined
  if (hit) return hit
  return `未知(${code})`
}

export function opsExecStatusLabel(value: unknown) {
  return resolveStatusLabel('maintain_exec_status', value)
}

export function opsExecItemStatusLabel(value: unknown) {
  return resolveStatusLabel('maintain_exec_item_status', value)
}
