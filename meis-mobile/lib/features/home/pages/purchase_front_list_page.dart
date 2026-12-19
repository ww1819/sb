import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/utils/datetime_format.dart';
import '../../../shared/utils/status_labels.dart';
import '../../../shared/widgets/meis_list_card.dart';
import '../../../shared/widgets/meis_status_chip.dart';
import 'purchase_front_form_page.dart';

/// 招标前阶段列表（PUR-FRONT-01 / App；不强制阶段顺序）
class PurchaseFrontListPage extends ConsumerStatefulWidget {
  const PurchaseFrontListPage({super.key});

  @override
  ConsumerState<PurchaseFrontListPage> createState() => _PurchaseFrontListPageState();
}

class _PurchaseFrontListPageState extends ConsumerState<PurchaseFrontListPage> {
  List<Map<String, dynamic>> items = [];
  var loading = true;

  ApiService get api => ref.read(apiServiceProvider);

  @override
  void initState() {
    super.initState();
    load();
  }

  Future<void> load() async {
    setState(() => loading = true);
    try {
      final page = await api.getPage('/purchase/front-stage/page', query: {
        'page': 1,
        'size': 50,
      });
      final raw = page['records'] ?? page['list'] ?? page['rows'] ?? [];
      setState(() {
        items = raw is List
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

  Future<void> openForm({String? id}) async {
    final changed = await Navigator.push<bool>(
      context,
      MaterialPageRoute(builder: (_) => PurchaseFrontFormPage(stageId: id)),
    );
    if (changed == true) load();
  }

  bool editable(Map<String, dynamic> row) {
    final r = row['result']?.toString();
    return r == 'draft' || r == 'in_progress';
  }

  Future<void> decide(Map<String, dynamic> row, String action) async {
    final id = row['id']?.toString();
    if (id == null) return;
    final title = action == 'pass' ? '通过' : (action == 'reject' ? '驳回' : '取消');
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('$title确认'),
        content: Text('确认将「${row['stage_no'] ?? ''}」标记为$title？'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: Text(title)),
        ],
      ),
    );
    if (ok != true) return;
    try {
      await api.postData('/purchase/front-stage/$id/$action', {'client': 'app'});
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('已$title')));
      }
      load();
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }

  Future<void> remove(Map<String, dynamic> row) async {
    final id = row['id']?.toString();
    if (id == null) return;
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('删除草稿'),
        content: Text('确认删除「${row['stage_no'] ?? ''}」？'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('删除')),
        ],
      ),
    );
    if (ok != true) return;
    try {
      await api.deleteData('/purchase/front-stage/$id', data: {'client': 'app'});
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('已删除')));
      }
      load();
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }

  String _text(Map<String, dynamic> row, String key) {
    final v = row[key]?.toString().trim();
    if (v == null || v.isEmpty || v == 'null') return '—';
    return v;
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('招标前阶段'),
        actions: [IconButton(icon: const Icon(Icons.refresh), onPressed: load)],
      ),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => openForm(),
        icon: const Icon(Icons.add),
        label: const Text('新建'),
      ),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : items.isEmpty
              ? const Center(
                  child: Text('暂无单据，点击右下角新建\n不强制阶段顺序',
                      textAlign: TextAlign.center,
                      style: TextStyle(color: AppColors.textMuted)),
                )
              : RefreshIndicator(
                  onRefresh: load,
                  child: ListView(
                    padding: const EdgeInsets.fromLTRB(
                      AppSpacing.pageH,
                      AppSpacing.md,
                      AppSpacing.pageH,
                      88,
                    ),
                    children: [
                      for (final row in items) _buildCard(row),
                    ],
                  ),
                ),
    );
  }

  Widget _buildCard(Map<String, dynamic> row) {
    final result = row['result']?.toString() ?? '';
    final stage = row['stage']?.toString() ?? '';
    return MeisListCard(
      onTap: () => openForm(id: row['id']?.toString()),
      padding: const EdgeInsets.fromLTRB(14, 12, 14, 6),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(
                child: Text(
                  _text(row, 'stage_no'),
                  style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15),
                ),
              ),
              MeisStatusChip(
                resolveStatusLabel('lifecycle_result', result),
                emphasize: editable(row),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Text(
            '${resolveStatusLabel('lifecycle_stage', stage)} · ${_text(row, 'plan_code')}',
            style: const TextStyle(fontSize: 13, color: AppColors.textPrimary, height: 1.35),
          ),
          const SizedBox(height: 4),
          Text(
            '${_text(row, 'title')} · ${_text(row, 'applicant_name')} · ${formatDisplayDateTime(row['occurred_at'])}'
            ' · ${resolveStatusLabel('record_mode', row['record_mode'] ?? 'realtime')}'
            ' · ${resolveStatusLabel('execution_channel', row['operate_channel'] ?? row['create_channel'])}',
            style: const TextStyle(fontSize: 12, color: AppColors.textSecondary, height: 1.35),
          ),
          if (editable(row)) ...[
            const Divider(height: 16),
            Wrap(
              spacing: 4,
              children: [
                TextButton(
                  onPressed: () => openForm(id: row['id']?.toString()),
                  child: const Text('编辑'),
                ),
                TextButton(onPressed: () => decide(row, 'pass'), child: const Text('通过')),
                TextButton(onPressed: () => decide(row, 'reject'), child: const Text('驳回')),
                TextButton(onPressed: () => remove(row), child: const Text('删除')),
              ],
            ),
          ],
        ],
      ),
    );
  }
}
