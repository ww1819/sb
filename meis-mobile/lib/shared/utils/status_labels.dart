// 业务状态码 → 中文（与 sys_dict / Web i18n catalog 对齐）。
// I18N 预留：后续可按 locale 切换文案包。PLT-STATUS-CN-01 / §5.13。

const String defaultLocale = 'zh-CN';

const Map<String, Map<String, String>> _zhCatalog = {
  'device_status': {
    'normal': '正常',
    'in_use': '在用',
    'maintenance': '维修中',
    'scrap': '已报废',
    'pending_verify': '已维修待验收',
    'returned': '已退货',
    'idle': '闲置',
    'borrowed': '借出中',
    'inventory_loss': '盘亏已核销',
  },
  'external_disposition_type': {
    'inventory_loss': '盘亏核销',
    'scrap': '报废处置',
    'transfer_out': '调出/转让',
    'revalue': '资产重估',
    'other': '其他财务处置',
  },
  'disposition_source': {
    'manual': '手工登记',
    'kingdee': '金蝶',
    'other': '其他系统',
  },
  'wo_status': {
    'draft': '未提交',
    'reported': '报修中',
    'dispatching': '派单中',
    'pending_accept': '待接单',
    'accepted': '已接单',
    'repairing': '维修中',
    'pending_verify': '已维修待验收',
    'verify_rejected': '拒绝验收',
    'verified': '已验收',
    'closed': '已关闭',
    'cancelled': '已取消',
    'suspended': '已挂起',
  },
  'loan_status': {
    'draft': '草稿',
    'pending': '待审批',
    'approved': '已审批',
    'on_loan': '借出中',
    'returned': '已归还',
    'rejected': '已驳回',
  },
  'lock_session_type': {
    'unlock': '开锁借出',
    'return': '合扣归还',
  },
  'lock_status': {
    'closed': '合扣锁闭',
    'open': '已开锁',
    'offline': '离线',
    'unknown': '未知',
  },
  'return_status': {
    'draft': '草稿',
    'pending': '待审批',
    'approved': '已审批',
    'rejected': '已驳回',
    'returned': '已退库',
  },
  'check_status': {
    'planning': '计划中',
    'in_progress': '盘点中',
    'completed': '已完成',
  },
  'audit_status': {
    'pending': '待审核',
    'approved': '已审核',
    'rejected': '已驳回',
  },
  'apply_confirm_status': {
    'draft': '未确认',
    'confirmed': '已确认',
  },
  'check_type': {
    'annual': '年度盘点',
    'spot': '抽盘',
    'dept': '科室盘点',
  },
  'scrap_status': {
    'draft': '草稿',
    'pending': '审批中',
    'approved': '已批准',
    'disposed': '已处置',
    'rejected': '已驳回',
  },
  'eq_class': {
    'class_1': 'Ⅰ类',
    'class_2': 'Ⅱ类',
    'class_3': 'Ⅲ类',
  },
  'device_criticality': {
    'high': '高',
    'medium': '中',
    'low': '低',
  },
  'risk_level': {
    'high': '高风险',
    'medium': '中风险',
    'low': '低风险',
  },
  'power_station_status': {
    'online': '在线',
    'offline': '离线',
    'fault': '故障',
    'maintenance': '维护中',
  },
  'entity_change_action': {
    'create': '创建',
    'update': '修改',
    'delete': '删除',
    'submit': '提交',
    'withdraw': '撤回',
    'cancel': '取消',
  },
  'inventory_check_status': {
    'planning': '计划中',
    'in_progress': '盘点中',
    'completed': '已完成',
    'cancelled': '已取消',
  },
  'inventory_item_result': {
    'matched': '账实相符',
    'mismatch': '不符',
    'missing': '未找到',
    'surplus': '盘盈',
    'pending': '待盘',
  },
  'ops_execution_status': {
    'draft': '草稿',
    'pending': '待执行',
    'in_progress': '执行中',
    'submitted': '已提交',
    'audited': '已审核',
    'completed': '已完成',
    'cancelled': '已取消',
  },
  'ops_source_type': {
    'from_plan': '计划生成',
    'ad_hoc': '直开',
  },
  'doc_event_type': {
    'created': '创建',
    'draft': '草稿',
    'submit': '提交',
    'resubmit': '重新提交',
    'withdraw': '撤回',
    'accept': '受理',
    'return': '打回',
    'reject': '整单不通过',
    'audit_complete': '审核完成',
    'suspend': '挂起',
    'resume': '恢复挂起',
    'confirm': '单据确认',
    'void': '作废',
  },
  'acquisition_mode': {
    'purchase': '购入',
    'donation': '捐赠',
    'transfer_in': '划拨',
    'finance_lease': '融资租赁',
    'other': '其他',
  },
  'depreciation_method': {
    'straight_line': '平均年限法',
    'units_of_production': '工作量法',
    'other': '其他',
  },
  'device_license_type': {
    'registration': '注册证',
    'metrology': '计量证书',
    'special': '特种许可',
    'inspection': '强检证书',
    'installation': '安装验收合格证',
    'radiation': '放射许可',
    'other': '其他',
  },
  'device_archive_type': {
    'certificate': '合格证',
    'manual': '说明书',
    'tech_doc': '技术文档',
    'image': '图片',
    'other': '其他资料',
    'archive': '技术文档',
  },
  'device_archive_source': {
    'upload': '上传',
    'eloam': '高拍仪',
    'copy': '复制',
    'contract': '合同',
  },
  'auth_scope': {
    'operate': '操作授权',
    'maintain': '维保授权',
    'operate_maintain': '操作+维护',
  },
  'warranty_coverage_type': {
    'full': '全保',
    'labor': '仅人工',
    'parts': '仅配件',
    'onsite': '上门服务',
    'other': '其他',
  },
  'accessory_status': {
    'in_use': '在用',
    'missing': '缺失',
    'damaged': '损坏',
    'scrapped': '报废',
  },
  'udi_change_reason': {
    'update': '更新',
    'correct': '纠错',
    'import': '导入',
  },
  'source_mode': {
    'biz_doc': '业务单据',
    'biz_op': '业务操作写回',
    'manual_backfill': '手工补录',
    'system': '系统生成',
    'manual_transfer': '手工真变更',
    'manual_correct': '手工纠错',
    'external': '外部/财务',
    'from_workorder': '维修工单',
    'excel_import': 'Excel导入',
    'manual': '手动登记',
  },
  'device_person_role': {
    'clinical_owner': '临床责任人',
    'asset_manager': '资产管理员',
    'receiver': '领用人',
  },
  'ownership_change_reason': {
    'biz_doc': '业务单据',
    'manual_transfer': '手工真变更',
    'manual_correct': '手工纠错',
    'manual_backfill': '手工补录',
    'import': '导入',
    'inbound': '入库',
    'issue': '发放',
    'outbound': '出库',
    'transfer': '调拨',
    'device_outbound': '出库',
    'device_return': '退库',
    'device_goods_return': '退货',
    'device_scrap': '报废',
    'repair_workorder': '维修工单',
    'ops_auto_repair': '运维自动报修',
    'external_disposition': '外部处置',
    'biz_op': '业务操作写回',
  },
  'service_expiry_basis': {
    'enable': '启用日期+年限',
    'production': '生产日期+年限',
    'acceptance': '验收日期+年限',
    'purchase': '购置日期+年限',
    'created': '录入日期+年限',
  },
  'maintain_exec_status': {
    'draft': '草稿',
    'pending': '待执行',
    'in_progress': '执行中',
    'submitted': '已提交',
    'audited': '已审核',
    'completed': '已完成',
  },
  'inspect_exec_status': {
    'draft': '草稿',
    'pending': '待执行',
    'in_progress': '执行中',
    'submitted': '已提交',
    'audited': '已审核',
    'completed': '已完成',
  },
  'maintain_exec_item_status': {
    'pending': '待执行',
    'in_progress': '执行中',
    'completed': '已完成',
    'confirmed': '已确认',
  },
  'inspect_exec_item_status': {
    'pending': '待执行',
    'in_progress': '执行中',
    'completed': '已完成',
    'confirmed': '已确认',
  },
  'execution_channel': {
    'web': 'Web',
    'app': 'App',
    'mp': '小程序',
  },
  'record_mode': {
    'realtime': '实时',
    'backfill': '补录',
  },
  'lifecycle_stage': {
    'apply': '申请',
    'apply_approve': '批复',
    'meeting': '上会',
    'demand_research': '需求调研',
    'engineer_review': '工程师审核',
    'argumentation': '论证',
    'demand_submit': '需求提报',
    'bidding': '招标',
    'repack': '重新组包',
    'contract': '合同',
    'acceptance': '验收',
    'entry': '入库',
    'issue': '出库',
    'in_use': '使用期事件',
    'scrap': '报废',
    'link': '关联采购链',
  },
  'lifecycle_result': {
    'draft': '草稿',
    'in_progress': '进行中',
    'passed': '通过',
    'rejected': '未通过',
    'failed_bid': '流标',
    'cancelled': '已取消',
    'repacked': '已重新组包',
    'completed': '已完成',
  },
  'dept_argument_conclusion': {
    'done': '已论证通过',
    'pending': '待论证',
    'na': '不适用',
  },
  'config_license_type': {
    'class_a': '甲类',
    'class_b': '乙类',
    'other': '其他',
  },
  'license_handle_status': {
    'pending': '未办理',
    'processing': '办理中',
    'certified': '已获证',
    'expired': '已过期',
    'na': '不适用',
  },
  'annual_budget_listed': {
    'yes': '是',
    'no': '否',
    'unknown': '未知',
  },
  'payment_confirm_status': {
    'draft': '草稿',
    'confirmed': '已确认',
  },
  'manual_audit_confirm_status': {
    'draft': '草稿',
    'confirmed': '已确认',
    'aborted': '已中止',
    'superseded': '已取代',
  },
  'void_status': {
    'normal': '正常',
    'voided': '已作废',
  },
  'contract_status': {
    'active': '生效',
    'completed': '已完成',
    'terminated': '已终止',
  },
  'payment_status': {
    'pending': '待付款',
    'paid': '已付款',
  },
  'manual_audit_result': {
    'passed': '通过',
    'rejected': '不通过',
    'record_only': '仅记录',
  },
  'yes_no': {
    'true': '是',
    'false': '否',
    '1': '是',
    '0': '否',
  },
  'check_flag': {
    '1': '符合',
    '0': '不符合',
  },
  'demo_level': {
    'routine': '常规论证',
    'class_b': '乙类论证',
    'class_a': '甲类论证',
  },
  'expert_recommend': {
    'agree': '同意',
    'disagree': '不同意',
    'conditional': '有条件同意',
  },
  'acceptance_result': {
    'in_progress': '进行中',
    'passed': '合格',
    'failed': '不合格',
    'partial_passed': '部分合格',
  },
  'line_accept_result': {
    'pending': '待验',
    'passed': '合格',
    'failed': '不合格',
  },
  'pre_device_status': {
    'draft': '草稿',
    'pending_review': '待审核',
    'approved': '已通过',
    'converted': '已转正',
    'cancelled': '已作废',
  },
  'purchase_param_status': {
    'draft': '草稿',
    'submitted': '已提交',
  },
};

/// [dictType] 如 wo_status；未命中返回「未知(码)」。
String resolveStatusLabel(
  String? dictType,
  Object? value, {
  String locale = defaultLocale,
}) {
  if (value == null) return '—';
  final code = value.toString();
  if (code.isEmpty) return '—';
  if (RegExp(r'[\u4e00-\u9fff]').hasMatch(code)) return code;
  final map = locale == 'zh-CN' ? _zhCatalog[dictType] : null;
  final hit = map?[code];
  if (hit != null) return hit;
  return '未知($code)';
}

/// 运维执行头状态（巡检/保养/PM 共用码表语义）。
String opsExecStatusLabel(Object? value) =>
    resolveStatusLabel('maintain_exec_status', value);

String opsExecItemStatusLabel(Object? value) =>
    resolveStatusLabel('maintain_exec_item_status', value);

String resolveStatusLabelAny(List<String> dictTypes, Object? value) {
  if (value == null) return '—';
  final code = value.toString();
  if (code.isEmpty) return '—';
  if (RegExp(r'[\u4e00-\u9fff]').hasMatch(code)) return code;
  for (final dictType in dictTypes) {
    final hit = _zhCatalog[dictType]?[code];
    if (hit != null) return hit;
  }
  return '未知($code)';
}

String entityChangeActionLabel(Object? value) =>
    resolveStatusLabel('entity_change_action', value);

String stationStatusLabel(Object? value) =>
    resolveStatusLabel('power_station_status', value);

String inventoryCheckStatusLabel(Object? value) =>
    resolveStatusLabelAny(const ['inventory_check_status', 'check_status'], value);
