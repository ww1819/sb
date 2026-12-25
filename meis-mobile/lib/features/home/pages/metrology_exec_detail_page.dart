import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/services/ops_draft_store.dart';
import '../../../shared/widgets/meis_list_card.dart';
import '../../../shared/widgets/meis_section_label.dart';
import '../../../shared/widgets/meis_status_chip.dart';
import '../../auth/providers/auth_provider.dart';

/// 计量执行明细填写（一期：结果状态 + 证书号）
class MetrologyExecDetailPage extends ConsumerStatefulWidget {
  const MetrologyExecDetailPage({
    super.key,
    required this.executionId,
    required this.itemId,
  });

  final String executionId;
  final String itemId;

  @override
  ConsumerState<MetrologyExecDetailPage> createState() => _MetrologyExecDetailPageState();
}

class _MetrologyExecDetailPageState extends ConsumerState<MetrologyExecDetailPage> {
  Map<String, dynamic>? exec;
  Map<String, dynamic>? item;
  List<_MetroResult> results = [];
  final certCtrl = TextEditingController();
  final remarkCtrl = TextEditingController();
  String overall = 'pass';
  var loading = true;
  var saving = false;
  var hasLocalDraft = false;

  ApiService get api => ref.read(apiServiceProvider);

  @override
  void initState() {
    super.initState();
    load();
  }

  @override
  void dispose() {
    certCtrl.dispose();
    remarkCtrl.dispose();
    super.dispose();
  }

  Future<void> load() async {
    setState(() => loading = true);
    try {
      final data = await api.getData('/metrology/execution/${widget.executionId}');
      if (data is! Map) throw ApiException('执行单无效');
      final map = Map<String, dynamic>.from(data);
      final items = map['items'] is List ? map['items'] as List : [];
      Map<String, dynamic>? found;
      for (final it in items) {
        if (it is Map && it['id']?.toString() == widget.itemId) {
          found = Map<String, dynamic>.from(it);
          break;
        }
      }
      if (found == null) throw ApiException('明细不存在');
      final itemMap = found;
      final rawResults = itemMap['results'] is List ? itemMap['results'] as List : [];
      setState(() {
        exec = map;
        item = itemMap;
        certCtrl.text = itemMap['certificate_no']?.toString() ?? '';
        remarkCtrl.text = itemMap['remark']?.toString() ?? '';
        overall = itemMap['overall_result']?.toString() ?? 'pass';
        results = rawResults.map((e) {
          final m = Map<String, dynamic>.from(e as Map);
          return _MetroResult(
            id: m['id']?.toString() ?? '',
            name: m['item_name']?.toString() ?? '检定项',
            status: m['result_status']?.toString() ?? 'pending',
            value: m['result_value']?.toString() ?? '',
            remark: m['remark']?.toString() ?? '',
          );
        }).toList();
      });
      await _restoreDraft();
    } on ApiException catch (e) {
      final restored = await _restoreDraft();
      if (!restored && mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> saveLocalDraft() async {
    final userId = ref.read(authProvider).user?.userId;
    if (userId == null) return;
    await ref.read(opsDraftStoreProvider).upsert(
          userId: userId,
          module: 'metrology',
          executionId: widget.executionId,
          itemId: widget.itemId,
          payload: {
            'overall': overall,
            'certificate_no': certCtrl.text,
            'remark': remarkCtrl.text,
            'results': results
                .map((r) => {
                      'id': r.id,
                      'name': r.name,
                      'status': r.status,
                      'value': r.value,
                      'remark': r.remark,
                    })
                .toList(),
          },
        );
    if (mounted) {
      setState(() => hasLocalDraft = true);
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('已保存本地草稿')));
    }
  }

  Future<bool> _restoreDraft() async {
    final draft = await ref.read(opsDraftStoreProvider).get('metrology', widget.itemId);
    final payload = draft?['payload'];
    if (payload is! Map) {
      if (mounted) setState(() => hasLocalDraft = false);
      return false;
    }
    final map = Map<String, dynamic>.from(payload);
    if (!mounted) return true;
    setState(() {
      hasLocalDraft = true;
      overall = map['overall']?.toString() ?? overall;
      certCtrl.text = map['certificate_no']?.toString() ?? certCtrl.text;
      remarkCtrl.text = map['remark']?.toString() ?? remarkCtrl.text;
      final raw = map['results'] is List ? map['results'] as List : [];
      if (raw.isNotEmpty) {
        results = raw.map((e) {
          final m = Map<String, dynamic>.from(e as Map);
          return _MetroResult(
            id: m['id']?.toString() ?? '',
            name: m['name']?.toString() ?? '检定项',
            status: m['status']?.toString() ?? 'pending',
            value: m['value']?.toString() ?? '',
            remark: m['remark']?.toString() ?? '',
          );
        }).toList();
      }
      item ??= {'id': widget.itemId, 'status': 'pending'};
      exec ??= {'status': 'in_progress'};
    });
    return true;
  }

  bool get editable {
    final st = exec?['status']?.toString();
    final ist = item?['status']?.toString();
    return (st == 'draft' || st == 'in_progress' || st == 'pending') && ist != 'completed';
  }

  Future<void> complete() async {
    if (!editable) return;
    setState(() => saving = true);
    try {
      final st = exec?['status']?.toString();
      if (st == 'draft' || st == 'pending') {
        await api.postData('/metrology/execution/${widget.executionId}/start', {'client': 'app'});
      }
      await api.postData('/metrology/execution/item/${widget.itemId}/complete', {
        'client': 'app',
        'overall_result': overall,
        'certificate_no': certCtrl.text.trim().isEmpty ? null : certCtrl.text.trim(),
        'remark': remarkCtrl.text.trim().isEmpty ? null : remarkCtrl.text.trim(),
        'results': results
            .map((r) => {
                  'id': r.id,
                  'result_status': r.status,
                  'result_value': r.value,
                  'remark': r.remark,
                })
            .toList(),
      });
      await ref.read(opsDraftStoreProvider).delete('metrology', widget.itemId);
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('已完成该项')));
        Navigator.pop(context, true);
      }
    } on ApiException catch (e) {
      await saveLocalDraft();
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('提交失败，已写入本地草稿：${e.message}')));
      }
    } finally {
      if (mounted) setState(() => saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(item?['device_name']?.toString() ?? '计量执行')),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.fromLTRB(
                AppSpacing.pageH,
                AppSpacing.md,
                AppSpacing.pageH,
                AppSpacing.xl,
              ),
              children: [
                MeisListCard(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Expanded(
                            child: Text(
                              '执行单：${exec?['execution_no'] ?? widget.executionId}',
                              style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15),
                            ),
                          ),
                          MeisStatusChip(
                            overall == 'pass'
                                ? '合格'
                                : overall == 'fail'
                                    ? '不合格'
                                    : overall == 'na'
                                        ? '不适用'
                                        : overall,
                            emphasize: true,
                          ),
                        ],
                      ),
                      const SizedBox(height: 6),
                      Text(
                        '设备：${item?['device_code'] ?? '—'} · ${item?['device_name'] ?? ''}',
                        style: const TextStyle(fontSize: 13, color: AppColors.textSecondary),
                      ),
                    ],
                  ),
                ),
                const MeisSectionLabel('填写结果'),
                DropdownButtonFormField<String>(
                  value: overall,
                  decoration: const InputDecoration(labelText: '总体结果', border: OutlineInputBorder()),
                  items: const [
                    DropdownMenuItem(value: 'pass', child: Text('合格')),
                    DropdownMenuItem(value: 'fail', child: Text('不合格')),
                    DropdownMenuItem(value: 'na', child: Text('不适用')),
                  ],
                  onChanged: editable ? (v) => setState(() => overall = v ?? 'pass') : null,
                ),
                const SizedBox(height: AppSpacing.md),
                TextField(
                  controller: certCtrl,
                  enabled: editable,
                  decoration: const InputDecoration(labelText: '证书编号', border: OutlineInputBorder()),
                ),
                const SizedBox(height: AppSpacing.md),
                TextField(
                  controller: remarkCtrl,
                  enabled: editable,
                  maxLines: 2,
                  decoration: const InputDecoration(labelText: '备注', border: OutlineInputBorder()),
                ),
                const MeisSectionLabel('检定项'),
                if (results.isEmpty)
                  const Padding(
                    padding: EdgeInsets.symmetric(vertical: AppSpacing.md),
                    child: Text(
                      '无检定项明细（可直接填总体结果完成）',
                      style: TextStyle(color: AppColors.textMuted),
                    ),
                  )
                else
                  for (final r in results)
                    MeisListCard(
                      padding: const EdgeInsets.fromLTRB(14, 12, 14, 10),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(r.name, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15)),
                          const SizedBox(height: 8),
                          DropdownButtonFormField<String>(
                            value: r.status == 'pending' ? 'pass' : r.status,
                            decoration: const InputDecoration(
                              labelText: '结果',
                              border: OutlineInputBorder(),
                              isDense: true,
                            ),
                            items: const [
                              DropdownMenuItem(value: 'pass', child: Text('合格')),
                              DropdownMenuItem(value: 'fail', child: Text('不合格')),
                              DropdownMenuItem(value: 'na', child: Text('不适用')),
                            ],
                            onChanged: editable
                                ? (v) => setState(() => r.status = v ?? 'pass')
                                : null,
                          ),
                          const SizedBox(height: 8),
                          TextFormField(
                            initialValue: r.value,
                            enabled: editable,
                            decoration: const InputDecoration(
                              labelText: '测定值',
                              border: OutlineInputBorder(),
                              isDense: true,
                            ),
                            onChanged: (v) => r.value = v,
                          ),
                        ],
                      ),
                    ),
                if (hasLocalDraft)
                  const Padding(
                    padding: EdgeInsets.only(bottom: 8),
                    child: Text('存在未回传本地草稿，完成后将自动清除。'),
                  ),
                const SizedBox(height: AppSpacing.lg),
                if (editable)
                  OutlinedButton(
                    onPressed: saving ? null : saveLocalDraft,
                    child: const Text('保存本地草稿'),
                  ),
                if (editable) const SizedBox(height: AppSpacing.sm),
                if (editable)
                  FilledButton(
                    onPressed: saving ? null : complete,
                    child: saving
                        ? const SizedBox(
                            width: 20,
                            height: 20,
                            child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white),
                          )
                        : const Text('完成该项'),
                  ),
              ],
            ),
    );
  }
}

class _MetroResult {
  _MetroResult({
    required this.id,
    required this.name,
    required this.status,
    required this.value,
    required this.remark,
  });

  final String id;
  final String name;
  String status;
  String value;
  String remark;
}
