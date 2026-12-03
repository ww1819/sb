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

  String? id;
  String stage = 'demand_research';
  String? planId;
  String planLabel = '';
  var loading = false;
  var saving = false;
  var readonly = false;

  ApiService get api => ref.read(apiServiceProvider);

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
    super.dispose();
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
        readonly = result != 'draft' && result != 'in_progress';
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
        title: Text(id == null ? '新建招标前阶段' : '编辑招标前阶段'),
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
