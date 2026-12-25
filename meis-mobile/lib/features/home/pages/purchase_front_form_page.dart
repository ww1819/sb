import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/utils/status_labels.dart';
import '../../../shared/widgets/meis_section_label.dart';

const _stages = [
  'demand_research',
  'engineer_review',
  'argumentation',
  'demand_submit',
  'meeting',
];

const _recommendCodes = ['agree', 'disagree', 'conditional'];

class _ExpertRow {
  _ExpertRow({
    String name = '',
    String organization = '',
    String title = '',
    this.recommend = '',
    String opinion = '',
  })  : nameCtrl = TextEditingController(text: name),
        orgCtrl = TextEditingController(text: organization),
        titleCtrl = TextEditingController(text: title),
        opinionCtrl = TextEditingController(text: opinion);

  final TextEditingController nameCtrl;
  final TextEditingController orgCtrl;
  final TextEditingController titleCtrl;
  final TextEditingController opinionCtrl;
  String recommend;

  bool get isBlank =>
      nameCtrl.text.trim().isEmpty &&
      orgCtrl.text.trim().isEmpty &&
      titleCtrl.text.trim().isEmpty &&
      recommend.isEmpty &&
      opinionCtrl.text.trim().isEmpty;

  Map<String, dynamic> toBody() => {
        'expert_name': nameCtrl.text.trim(),
        'organization': orgCtrl.text.trim().isEmpty ? null : orgCtrl.text.trim(),
        'title': titleCtrl.text.trim().isEmpty ? null : titleCtrl.text.trim(),
        'recommend': recommend.isEmpty ? null : recommend,
        'opinion': opinionCtrl.text.trim().isEmpty ? null : opinionCtrl.text.trim(),
      };

  void dispose() {
    nameCtrl.dispose();
    orgCtrl.dispose();
    titleCtrl.dispose();
    opinionCtrl.dispose();
  }
}

/// 招标前阶段表单（PUR-FRONT-01 / App）
class PurchaseFrontFormPage extends ConsumerStatefulWidget {
  const PurchaseFrontFormPage({super.key, this.stageId});

  final String? stageId;

  @override
  ConsumerState<PurchaseFrontFormPage> createState() => _PurchaseFrontFormPageState();
}

class _PurchaseFrontFormPageState extends ConsumerState<PurchaseFrontFormPage> {
  final titleCtrl = TextEditingController();
  final summaryCtrl = TextEditingController();
  final estimatedAmountCtrl = TextEditingController();
  final attachmentCtrl = TextEditingController();
  final remarkCtrl = TextEditingController();
  final utilizationCtrl = TextEditingController();
  final tcoPrecheckCtrl = TextEditingController();
  final annualVolumeCtrl = TextEditingController();
  final equipOriginalValueCtrl = TextEditingController();
  final annualMaintCtrl = TextEditingController();
  final annualConsumableCtrl = TextEditingController();
  final annualEnergyCtrl = TextEditingController();
  final annualLaborCtrl = TextEditingController();
  final paybackYearsCtrl = TextEditingController();
  final complementarityCtrl = TextEditingController();
  final suggestionCtrl = TextEditingController();

  String? id;
  String stage = 'demand_research';
  String? planId;
  String planLabel = '';
  var loading = false;
  var saving = false;
  var readonly = false;
  String resultCode = '';
  int? chkParamOk;
  int? chkSiteOk;
  int? chkQualOk;
  String demoLevel = '';
  final List<_ExpertRow> experts = [];

  ApiService get api => ref.read(apiServiceProvider);

  double _numOf(TextEditingController c) => double.tryParse(c.text.trim()) ?? 0;

  double _annualOperatingCost() =>
      _numOf(annualMaintCtrl) + _numOf(annualConsumableCtrl) + _numOf(annualEnergyCtrl) + _numOf(annualLaborCtrl);

  String _unitServiceCostText() {
    final vol = int.tryParse(annualVolumeCtrl.text.trim()) ?? 0;
    if (vol <= 0) return '—';
    return (_annualOperatingCost() / vol).toStringAsFixed(4);
  }

  @override
  void initState() {
    super.initState();
    id = widget.stageId;
    if (id != null) {
      Future.microtask(() => load(id!));
    }
  }

  @override
  void dispose() {
    titleCtrl.dispose();
    summaryCtrl.dispose();
    estimatedAmountCtrl.dispose();
    attachmentCtrl.dispose();
    remarkCtrl.dispose();
    utilizationCtrl.dispose();
    tcoPrecheckCtrl.dispose();
    annualVolumeCtrl.dispose();
    equipOriginalValueCtrl.dispose();
    annualMaintCtrl.dispose();
    annualConsumableCtrl.dispose();
    annualEnergyCtrl.dispose();
    annualLaborCtrl.dispose();
    paybackYearsCtrl.dispose();
    complementarityCtrl.dispose();
    suggestionCtrl.dispose();
    for (final e in experts) {
      e.dispose();
    }
    super.dispose();
  }

  void _replaceExperts(List<_ExpertRow> next) {
    for (final e in experts) {
      e.dispose();
    }
    experts
      ..clear()
      ..addAll(next);
  }

  Future<void> load(String stageId) async {
    setState(() => loading = true);
    try {
      final data = await api.getData('/purchase/front-stage/$stageId');
      final m = Map<String, dynamic>.from(data as Map);
      final result = m['result']?.toString() ?? '';
      setState(() {
        id = m['id']?.toString();
        stage = m['stage']?.toString() ?? 'demand_research';
        planId = m['plan_id']?.toString();
        planLabel = m['plan_code']?.toString() ?? planId ?? '';
        titleCtrl.text = m['title']?.toString() ?? '';
        summaryCtrl.text = m['summary']?.toString() ?? '';
        estimatedAmountCtrl.text = m['estimated_amount']?.toString() ?? '';
        attachmentCtrl.text = m['attachment_url']?.toString() ?? '';
        remarkCtrl.text = m['remark']?.toString() ?? '';
        chkParamOk = _flagOf(m['chk_param_ok']);
        chkSiteOk = _flagOf(m['chk_site_ok']);
        chkQualOk = _flagOf(m['chk_qualification_ok']);
        utilizationCtrl.text = m['utilization_check_note']?.toString() ?? '';
        tcoPrecheckCtrl.text = m['tco_precheck_note']?.toString() ?? '';
        demoLevel = m['demo_level']?.toString() ?? '';
        annualVolumeCtrl.text = m['expected_annual_volume']?.toString() ?? '';
        equipOriginalValueCtrl.text = m['equip_original_value']?.toString() ?? '';
        annualMaintCtrl.text = m['annual_maint_cost']?.toString() ?? '';
        annualConsumableCtrl.text = m['annual_consumable_cost']?.toString() ?? '';
        annualEnergyCtrl.text = m['annual_energy_cost']?.toString() ?? '';
        annualLaborCtrl.text = m['annual_labor_cost']?.toString() ?? '';
        paybackYearsCtrl.text = m['payback_years']?.toString() ?? '';
        complementarityCtrl.text = m['complementarity_note']?.toString() ?? '';
        suggestionCtrl.text = m['procurement_suggestion']?.toString() ?? '';
        resultCode = result;
        readonly = result != 'draft' && result != 'in_progress';
        final rawExperts = m['experts'];
        final loaded = <_ExpertRow>[];
        if (rawExperts is List) {
          for (final item in rawExperts) {
            if (item is! Map) continue;
            final e = Map<String, dynamic>.from(item);
            loaded.add(_ExpertRow(
              name: e['expert_name']?.toString() ?? '',
              organization: e['organization']?.toString() ?? '',
              title: e['title']?.toString() ?? '',
              recommend: e['recommend']?.toString() ?? '',
              opinion: e['opinion']?.toString() ?? '',
            ));
          }
        }
        _replaceExperts(loaded);
      });
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> pickPlan() async {
    if (readonly) return;
    final picked = await showModalBottomSheet<Map<String, dynamic>>(
      context: context,
      isScrollControlled: true,
      builder: (ctx) => const _PlanPickerSheet(),
    );
    if (picked == null) return;
    setState(() {
      planId = picked['id']?.toString();
      planLabel = picked['plan_code']?.toString() ?? planId ?? '';
    });
  }

  Future<void> save() async {
    if (planId == null || planId!.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('请选择采购计划')));
      return;
    }
    final expertPayload = <Map<String, dynamic>>[];
    for (var i = 0; i < experts.length; i++) {
      final row = experts[i];
      if (row.isBlank) continue;
      if (row.nameCtrl.text.trim().isEmpty) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('专家意见第 ${i + 1} 行：姓名必填')),
        );
        return;
      }
      expertPayload.add(row.toBody());
    }
    setState(() => saving = true);
    try {
      final amountRaw = estimatedAmountCtrl.text.trim();
      final body = <String, dynamic>{
        if (id != null) 'id': id,
        'stage': stage,
        'plan_id': planId,
        'title': titleCtrl.text.trim().isEmpty ? null : titleCtrl.text.trim(),
        'summary': summaryCtrl.text.trim().isEmpty ? null : summaryCtrl.text.trim(),
        if (amountRaw.isNotEmpty) 'estimated_amount': double.tryParse(amountRaw),
        'attachment_url': attachmentCtrl.text.trim().isEmpty ? null : attachmentCtrl.text.trim(),
        'remark': remarkCtrl.text.trim().isEmpty ? null : remarkCtrl.text.trim(),
        'chk_param_ok': chkParamOk,
        'chk_site_ok': chkSiteOk,
        'chk_qualification_ok': chkQualOk,
        'utilization_check_note': utilizationCtrl.text.trim().isEmpty ? null : utilizationCtrl.text.trim(),
        'tco_precheck_note': tcoPrecheckCtrl.text.trim().isEmpty ? null : tcoPrecheckCtrl.text.trim(),
        'demo_level': demoLevel.isEmpty ? null : demoLevel,
        if (annualVolumeCtrl.text.trim().isNotEmpty)
          'expected_annual_volume': int.tryParse(annualVolumeCtrl.text.trim()),
        if (equipOriginalValueCtrl.text.trim().isNotEmpty)
          'equip_original_value': double.tryParse(equipOriginalValueCtrl.text.trim()),
        if (annualMaintCtrl.text.trim().isNotEmpty)
          'annual_maint_cost': double.tryParse(annualMaintCtrl.text.trim()),
        if (annualConsumableCtrl.text.trim().isNotEmpty)
          'annual_consumable_cost': double.tryParse(annualConsumableCtrl.text.trim()),
        if (annualEnergyCtrl.text.trim().isNotEmpty)
          'annual_energy_cost': double.tryParse(annualEnergyCtrl.text.trim()),
        if (annualLaborCtrl.text.trim().isNotEmpty)
          'annual_labor_cost': double.tryParse(annualLaborCtrl.text.trim()),
        if (paybackYearsCtrl.text.trim().isNotEmpty)
          'payback_years': double.tryParse(paybackYearsCtrl.text.trim()),
        'complementarity_note':
            complementarityCtrl.text.trim().isEmpty ? null : complementarityCtrl.text.trim(),
        'procurement_suggestion': suggestionCtrl.text.trim().isEmpty ? null : suggestionCtrl.text.trim(),
        'experts': expertPayload,
        'client': 'app',
      };
      final data = await api.postData('/purchase/front-stage', body);
      if (data is Map && data['id'] != null) {
        id = data['id'].toString();
      }
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('已保存')));
        Navigator.pop(context, true);
      }
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: Text(id == null ? '新建招标前阶段' : (readonly ? '查看招标前阶段' : '编辑招标前阶段')),
      ),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.fromLTRB(
                AppSpacing.pageH,
                AppSpacing.md,
                AppSpacing.pageH,
                AppSpacing.xxl,
              ),
              children: [
                const Text(
                  '不强制阶段顺序；保存后可在列表裁定通过/驳回。',
                  style: TextStyle(fontSize: 12, color: AppColors.textMuted, height: 1.4),
                ),
                const SizedBox(height: AppSpacing.md),
                if (readonly) ...[
                  Text(
                    '裁定结果：${resolveStatusLabel('lifecycle_result', resultCode)}',
                    style: const TextStyle(fontSize: 13, color: AppColors.textSecondary),
                  ),
                  const SizedBox(height: AppSpacing.md),
                ],
                const MeisSectionLabel('基本信息'),
                DropdownButtonFormField<String>(
                  value: stage,
                  isExpanded: true,
                  items: [
                    for (final s in _stages)
                      DropdownMenuItem(
                        value: s,
                        child: Text(resolveStatusLabel('lifecycle_stage', s)),
                      ),
                  ],
                  onChanged: readonly ? null : (v) => setState(() => stage = v ?? stage),
                  decoration: const InputDecoration(
                    labelText: '阶段',
                    border: OutlineInputBorder(),
                    isDense: true,
                  ),
                ),
                const SizedBox(height: AppSpacing.md),
                Material(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(AppSpacing.radiusMd),
                  child: ListTile(
                    contentPadding: const EdgeInsets.symmetric(horizontal: 12, vertical: 2),
                    title: Text(planLabel.isEmpty ? '点击选择计划' : planLabel),
                    subtitle: Text(planId == null ? '采购计划（必填）' : '采购计划'),
                    trailing: readonly ? null : const Icon(Icons.search),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(AppSpacing.radiusMd),
                      side: const BorderSide(color: AppColors.borderLight),
                    ),
                    onTap: pickPlan,
                  ),
                ),
                const SizedBox(height: AppSpacing.md),
                TextField(
                  controller: estimatedAmountCtrl,
                  enabled: !readonly,
                  keyboardType: const TextInputType.numberWithOptions(decimal: true),
                  decoration: const InputDecoration(
                    labelText: '预算金额',
                    hintText: '可选',
                    suffixText: '元',
                    border: OutlineInputBorder(),
                    isDense: true,
                  ),
                ),
                if (stage == 'engineer_review') ...[
                  const SizedBox(height: AppSpacing.lg),
                  const MeisSectionLabel('工程师审核清单'),
                  _flagDropdown('参数符合', chkParamOk, readonly, (v) => setState(() => chkParamOk = v)),
                  const SizedBox(height: AppSpacing.md),
                  _flagDropdown('场地符合', chkSiteOk, readonly, (v) => setState(() => chkSiteOk = v)),
                  const SizedBox(height: AppSpacing.md),
                  _flagDropdown('资质符合', chkQualOk, readonly, (v) => setState(() => chkQualOk = v)),
                  const SizedBox(height: AppSpacing.md),
                  TextField(
                    controller: utilizationCtrl,
                    enabled: !readonly,
                    maxLines: 2,
                    decoration: const InputDecoration(
                      labelText: '利用率说明',
                      border: OutlineInputBorder(),
                      alignLabelWithHint: true,
                    ),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  TextField(
                    controller: tcoPrecheckCtrl,
                    enabled: !readonly,
                    maxLines: 2,
                    decoration: const InputDecoration(
                      labelText: 'TCO 初审',
                      border: OutlineInputBorder(),
                      alignLabelWithHint: true,
                    ),
                  ),
                ],
                if (stage == 'argumentation') ...[
                  const SizedBox(height: AppSpacing.lg),
                  const MeisSectionLabel('论证 TCO'),
                  DropdownButtonFormField<String>(
                    value: demoLevel.isEmpty ? null : demoLevel,
                    isExpanded: true,
                    items: [
                      for (final s in ['routine', 'class_b', 'class_a'])
                        DropdownMenuItem(
                          value: s,
                          child: Text(resolveStatusLabel('demo_level', s)),
                        ),
                    ],
                    onChanged: readonly ? null : (v) => setState(() => demoLevel = v ?? ''),
                    decoration: const InputDecoration(
                      labelText: '论证等级',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  TextField(
                    controller: annualVolumeCtrl,
                    enabled: !readonly,
                    keyboardType: TextInputType.number,
                    decoration: const InputDecoration(
                      labelText: '年服务量',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  TextField(
                    controller: equipOriginalValueCtrl,
                    enabled: !readonly,
                    keyboardType: const TextInputType.numberWithOptions(decimal: true),
                    decoration: const InputDecoration(
                      labelText: '设备原值',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  TextField(
                    controller: annualMaintCtrl,
                    enabled: !readonly,
                    keyboardType: const TextInputType.numberWithOptions(decimal: true),
                    decoration: const InputDecoration(
                      labelText: '年维保成本',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  TextField(
                    controller: annualConsumableCtrl,
                    enabled: !readonly,
                    keyboardType: const TextInputType.numberWithOptions(decimal: true),
                    decoration: const InputDecoration(
                      labelText: '年耗材成本',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  TextField(
                    controller: annualEnergyCtrl,
                    enabled: !readonly,
                    keyboardType: const TextInputType.numberWithOptions(decimal: true),
                    decoration: const InputDecoration(
                      labelText: '年能耗成本',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  TextField(
                    controller: annualLaborCtrl,
                    enabled: !readonly,
                    keyboardType: const TextInputType.numberWithOptions(decimal: true),
                    decoration: const InputDecoration(
                      labelText: '年人工成本',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  InputDecorator(
                    decoration: const InputDecoration(
                      labelText: '年运行成本',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                    child: Text(_annualOperatingCost().toStringAsFixed(2)),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  InputDecorator(
                    decoration: const InputDecoration(
                      labelText: '单位服务成本',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                    child: Text(_unitServiceCostText()),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  TextField(
                    controller: paybackYearsCtrl,
                    enabled: !readonly,
                    keyboardType: const TextInputType.numberWithOptions(decimal: true),
                    decoration: const InputDecoration(
                      labelText: '回收周期(年)',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  TextField(
                    controller: complementarityCtrl,
                    enabled: !readonly,
                    maxLines: 2,
                    decoration: const InputDecoration(
                      labelText: '互补性说明',
                      border: OutlineInputBorder(),
                      alignLabelWithHint: true,
                    ),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  TextField(
                    controller: suggestionCtrl,
                    enabled: !readonly,
                    decoration: const InputDecoration(
                      labelText: '采购方式建议',
                      border: OutlineInputBorder(),
                      isDense: true,
                    ),
                  ),
                  const SizedBox(height: AppSpacing.lg),
                  Row(
                    children: [
                      const Expanded(child: MeisSectionLabel('专家意见')),
                      if (!readonly)
                        TextButton.icon(
                          onPressed: () => setState(() => experts.add(_ExpertRow())),
                          icon: const Icon(Icons.add, size: 18),
                          label: const Text('添加'),
                        ),
                    ],
                  ),
                  if (experts.isEmpty)
                    const Padding(
                      padding: EdgeInsets.only(bottom: AppSpacing.sm),
                      child: Text(
                        '暂无专家意见',
                        style: TextStyle(fontSize: 13, color: AppColors.textMuted),
                      ),
                    ),
                  for (var i = 0; i < experts.length; i++) ...[
                    if (i > 0) const SizedBox(height: AppSpacing.md),
                    _buildExpertCard(i, experts[i]),
                  ],
                ],
                const SizedBox(height: AppSpacing.lg),
                const MeisSectionLabel('说明与附件'),
                TextField(
                  controller: titleCtrl,
                  enabled: !readonly,
                  decoration: const InputDecoration(
                    labelText: '标题',
                    border: OutlineInputBorder(),
                    isDense: true,
                  ),
                ),
                const SizedBox(height: AppSpacing.md),
                TextField(
                  controller: summaryCtrl,
                  enabled: !readonly,
                  maxLines: 3,
                  decoration: const InputDecoration(
                    labelText: '摘要',
                    border: OutlineInputBorder(),
                    alignLabelWithHint: true,
                  ),
                ),
                const SizedBox(height: AppSpacing.md),
                TextField(
                  controller: attachmentCtrl,
                  enabled: !readonly,
                  decoration: const InputDecoration(
                    labelText: '附件 URL',
                    hintText: '可选',
                    border: OutlineInputBorder(),
                    isDense: true,
                  ),
                ),
                const SizedBox(height: AppSpacing.md),
                TextField(
                  controller: remarkCtrl,
                  enabled: !readonly,
                  maxLines: 2,
                  decoration: const InputDecoration(
                    labelText: '备注',
                    border: OutlineInputBorder(),
                    alignLabelWithHint: true,
                    isDense: true,
                  ),
                ),
                if (!readonly) ...[
                  const SizedBox(height: AppSpacing.xl),
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton(
                      onPressed: saving ? null : save,
                      child: saving
                          ? const SizedBox(
                              width: 20,
                              height: 20,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Text('保存'),
                    ),
                  ),
                ],
              ],
            ),
    );
  }

  int? _flagOf(Object? v) {
    if (v == null || v.toString().isEmpty) return null;
    if (v is bool) return v ? 1 : 0;
    final n = int.tryParse(v.toString());
    if (n == 0 || n == 1) return n;
    return null;
  }

  Widget _flagDropdown(String label, int? value, bool readonly, ValueChanged<int?> onChanged) {
    return DropdownButtonFormField<int?>(
      value: value,
      isExpanded: true,
      items: const [
        DropdownMenuItem(value: null, child: Text('未填')),
        DropdownMenuItem(value: 1, child: Text('符合')),
        DropdownMenuItem(value: 0, child: Text('不符合')),
      ],
      onChanged: readonly ? null : onChanged,
      decoration: InputDecoration(
        labelText: label,
        border: const OutlineInputBorder(),
        isDense: true,
      ),
    );
  }

  Widget _buildExpertCard(int index, _ExpertRow row) {
    final recommendValue =
        _recommendCodes.contains(row.recommend) ? row.recommend : null;
    return Material(
      color: Colors.white,
      borderRadius: BorderRadius.circular(AppSpacing.radiusMd),
      child: Container(
        padding: const EdgeInsets.fromLTRB(12, 10, 12, 12),
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(AppSpacing.radiusMd),
          border: Border.all(color: AppColors.borderLight),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Expanded(
                  child: Text(
                    '专家 ${index + 1}',
                    style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13),
                  ),
                ),
                if (!readonly)
                  IconButton(
                    tooltip: '删除',
                    onPressed: () => setState(() {
                      final removed = experts.removeAt(index);
                      removed.dispose();
                    }),
                    icon: const Icon(Icons.delete_outline, size: 20),
                    visualDensity: VisualDensity.compact,
                  ),
              ],
            ),
            TextField(
              controller: row.nameCtrl,
              enabled: !readonly,
              decoration: const InputDecoration(
                labelText: '姓名（必填）',
                border: OutlineInputBorder(),
                isDense: true,
              ),
            ),
            const SizedBox(height: AppSpacing.sm),
            TextField(
              controller: row.orgCtrl,
              enabled: !readonly,
              decoration: const InputDecoration(
                labelText: '单位',
                border: OutlineInputBorder(),
                isDense: true,
              ),
            ),
            const SizedBox(height: AppSpacing.sm),
            TextField(
              controller: row.titleCtrl,
              enabled: !readonly,
              decoration: const InputDecoration(
                labelText: '职称',
                border: OutlineInputBorder(),
                isDense: true,
              ),
            ),
            const SizedBox(height: AppSpacing.sm),
            DropdownButtonFormField<String?>(
              value: recommendValue,
              isExpanded: true,
              items: [
                const DropdownMenuItem(value: null, child: Text('未填')),
                for (final code in _recommendCodes)
                  DropdownMenuItem(
                    value: code,
                    child: Text(resolveStatusLabel('expert_recommend', code)),
                  ),
              ],
              onChanged: readonly
                  ? null
                  : (v) => setState(() => row.recommend = v ?? ''),
              decoration: const InputDecoration(
                labelText: '建议',
                border: OutlineInputBorder(),
                isDense: true,
              ),
            ),
            const SizedBox(height: AppSpacing.sm),
            TextField(
              controller: row.opinionCtrl,
              enabled: !readonly,
              maxLines: 2,
              decoration: const InputDecoration(
                labelText: '意见',
                border: OutlineInputBorder(),
                alignLabelWithHint: true,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _PlanPickerSheet extends ConsumerStatefulWidget {
  const _PlanPickerSheet();

  @override
  ConsumerState<_PlanPickerSheet> createState() => _PlanPickerSheetState();
}

class _PlanPickerSheetState extends ConsumerState<_PlanPickerSheet> {
  final kwCtrl = TextEditingController();
  List<Map<String, dynamic>> plans = [];
  var loading = true;

  ApiService get api => ref.read(apiServiceProvider);

  @override
  void initState() {
    super.initState();
    search();
  }

  @override
  void dispose() {
    kwCtrl.dispose();
    super.dispose();
  }

  Future<void> search() async {
    setState(() => loading = true);
    try {
      final page = await api.getPage('/purchase/plan/page', query: {
        'page': 1,
        'size': 30,
        if (kwCtrl.text.trim().isNotEmpty) 'keyword': kwCtrl.text.trim(),
      });
      final raw = page['records'] ?? page['list'] ?? page['rows'] ?? [];
      setState(() {
        plans = raw is List
            ? raw.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : [];
      });
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final height = MediaQuery.of(context).size.height * 0.7;
    return SafeArea(
      child: SizedBox(
        height: height,
        child: Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
              child: Row(
                children: [
                  const Expanded(
                    child: Text('选择采购计划', style: TextStyle(fontWeight: FontWeight.w600)),
                  ),
                  IconButton(onPressed: () => Navigator.pop(context), icon: const Icon(Icons.close)),
                ],
              ),
            ),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16),
              child: TextField(
                controller: kwCtrl,
                decoration: InputDecoration(
                  hintText: '计划编号/名称',
                  border: const OutlineInputBorder(),
                  suffixIcon: IconButton(icon: const Icon(Icons.search), onPressed: search),
                ),
                onSubmitted: (_) => search(),
              ),
            ),
            const SizedBox(height: 8),
            Expanded(
              child: loading
                  ? const Center(child: CircularProgressIndicator())
                  : plans.isEmpty
                      ? const Center(child: Text('无计划', style: TextStyle(color: AppColors.textMuted)))
                      : ListView.separated(
                          itemCount: plans.length,
                          separatorBuilder: (_, __) => const Divider(height: 1),
                          itemBuilder: (ctx, i) {
                            final p = plans[i];
                            final code = p['plan_code']?.toString() ?? '—';
                            final name = p['plan_name']?.toString() ?? '';
                            return ListTile(
                              title: Text(code),
                              subtitle: name.isEmpty ? null : Text(name),
                              onTap: () => Navigator.pop(ctx, p),
                            );
                          },
                        ),
            ),
          ],
        ),
      ),
    );
  }
}
