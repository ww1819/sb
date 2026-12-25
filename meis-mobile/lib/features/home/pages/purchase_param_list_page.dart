import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/utils/status_labels.dart';
import '../../../shared/widgets/meis_list_card.dart';
import 'purchase_param_form_page.dart';

/// PUR-PARAM-MOB-01：设备参数单列表
class PurchaseParamListPage extends ConsumerStatefulWidget {
  const PurchaseParamListPage({super.key});

  @override
  ConsumerState<PurchaseParamListPage> createState() => _PurchaseParamListPageState();
}

class _PurchaseParamListPageState extends ConsumerState<PurchaseParamListPage> {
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
      final page = await api.getPage('/purchase/device-param/page', query: {'page': 1, 'size': 50});
      final raw = page['records'] ?? page['list'] ?? [];
      setState(() {
        items = raw is List ? raw.map((e) => Map<String, dynamic>.from(e as Map)).toList() : [];
      });
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> openForm({String? id, bool readonly = false}) async {
    final changed = await Navigator.push<bool>(
      context,
      MaterialPageRoute(builder: (_) => PurchaseParamFormPage(paramId: id, readonly: readonly)),
    );
    if (changed == true) load();
  }

  Future<void> createFromPlan() async {
    try {
      final page = await api.getPage('/purchase/plan/page', query: {
        'page': 1,
        'size': 30,
        'apply_confirm_status': 'confirmed',
      });
      final raw = page['records'] ?? [];
      final plans = raw is List
          ? raw
              .map((e) => Map<String, dynamic>.from(e as Map))
              .where((r) => r['apply_confirm_status']?.toString() == 'confirmed')
              .toList()
          : <Map<String, dynamic>>[];
      if (!mounted) return;
      if (plans.isEmpty) {
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('暂无已确认采购申请')));
        return;
      }
      final picked = await showModalBottomSheet<Map<String, dynamic>>(
        context: context,
        builder: (ctx) => SafeArea(
          child: ListView(
            children: [
              const ListTile(title: Text('选择已确认采购申请')),
              ...plans.map(
                (p) => ListTile(
                  title: Text('${p['plan_code'] ?? ''} · ${p['device_name'] ?? ''}'),
                  subtitle: Text(p['dept_name']?.toString() ?? ''),
                  onTap: () => Navigator.pop(ctx, p),
                ),
              ),
            ],
          ),
        ),
      );
      if (picked == null) return;
      final created = await api.postData('/purchase/device-param/from-plan/${picked['id']}', {'client': 'app'});
      if (created is Map && created['id'] != null) {
        await openForm(id: created['id'].toString());
      } else {
        await load();
      }
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }

  Future<void> submit(Map<String, dynamic> row) async {
    try {
      await api.postData('/purchase/device-param/${row['id']}/submit', {'client': 'app'});
      await load();
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  Future<void> revert(Map<String, dynamic> row) async {
    try {
      await api.postData('/purchase/device-param/${row['id']}/revert-draft', {'client': 'app'});
      await load();
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  Future<void> remove(Map<String, dynamic> row) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('删除参数单'),
        content: const Text('确认删除该草稿参数单？'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('删除')),
        ],
      ),
    );
    if (ok != true) return;
    try {
      await api.deleteData('/purchase/device-param/${row['id']}', data: {'client': 'app'});
      await load();
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('设备参数'),
        actions: [
          IconButton(onPressed: load, icon: const Icon(Icons.refresh)),
        ],
      ),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: createFromPlan,
        icon: const Icon(Icons.add),
        label: const Text('从申请新建'),
      ),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : items.isEmpty
              ? const Center(child: Text('暂无参数单', style: TextStyle(color: AppColors.textMuted)))
              : ListView.builder(
                  padding: const EdgeInsets.fromLTRB(AppSpacing.pageH, AppSpacing.md, AppSpacing.pageH, 88),
                  itemCount: items.length,
                  itemBuilder: (_, i) {
                    final r = items[i];
                    final draft = r['status']?.toString() == 'draft';
                    final submitted = r['status']?.toString() == 'submitted';
                    return MeisListCard(
                      onTap: () => openForm(id: r['id']?.toString(), readonly: true),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            '${r['param_no'] ?? '草稿'} · ${resolveStatusLabel('purchase_param_status', r['status'])}',
                            style: const TextStyle(fontWeight: FontWeight.w600),
                          ),
                          const SizedBox(height: 4),
                          Text('${r['plan_code'] ?? '—'} · ${r['device_name'] ?? '—'}'),
                          Text('${r['dept_name'] ?? '—'} · ${r['specification'] ?? ''}',
                              style: const TextStyle(color: AppColors.textSecondary, fontSize: 12)),
                          const SizedBox(height: 8),
                          Wrap(
                            spacing: 8,
                            children: [
                              TextButton(onPressed: () => openForm(id: r['id']?.toString(), readonly: true), child: const Text('查看')),
                              if (draft)
                                TextButton(onPressed: () => openForm(id: r['id']?.toString()), child: const Text('编辑')),
                              if (draft) TextButton(onPressed: () => submit(r), child: const Text('提交')),
                              if (submitted) TextButton(onPressed: () => revert(r), child: const Text('撤回')),
                              if (draft) TextButton(onPressed: () => remove(r), child: const Text('删除')),
                            ],
                          ),
                        ],
                      ),
                    );
                  },
                ),
    );
  }
}
