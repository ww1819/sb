import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/utils/status_labels.dart';
import '../../../shared/widgets/meis_list_card.dart';

/// MOB-17：盘点报表只读
class DeptInventoryReportPage extends ConsumerStatefulWidget {
  const DeptInventoryReportPage({super.key});

  @override
  ConsumerState<DeptInventoryReportPage> createState() => _DeptInventoryReportPageState();
}

class _DeptInventoryReportPageState extends ConsumerState<DeptInventoryReportPage> {
  var summary = false;
  List<Map<String, dynamic>> rows = [];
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
      final path = summary ? '/asset/inventory/report/dept-summary' : '/asset/inventory/report';
      final data = await api.getData(path, query: {'checkYear': DateTime.now().year});
      setState(() {
        rows = data is List ? data.map((e) => Map<String, dynamic>.from(e as Map)).toList() : [];
      });
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  String _deptLabel(Map<String, dynamic> row) {
    final code = row['dept_code']?.toString().trim() ?? '';
    final name = row['dept_name']?.toString().trim() ?? '';
    final label = '$code $name'.trim();
    return label.isEmpty ? '—' : label;
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('盘点报表')),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.all(AppSpacing.pageH),
            child: SegmentedButton<bool>(
              segments: const [
                ButtonSegment(value: false, label: Text('明细')),
                ButtonSegment(value: true, label: Text('科室汇总')),
              ],
              selected: {summary},
              onSelectionChanged: (v) {
                setState(() => summary = v.first);
                load();
              },
            ),
          ),
          Expanded(
            child: loading
                ? const Center(child: CircularProgressIndicator())
                : rows.isEmpty
                    ? const Center(child: Text('暂无报表数据', style: TextStyle(color: AppColors.textMuted)))
                    : ListView.builder(
                        padding: const EdgeInsets.fromLTRB(AppSpacing.pageH, 0, AppSpacing.pageH, AppSpacing.xl),
                        itemCount: rows.length,
                        itemBuilder: (_, i) {
                          final r = rows[i];
                          if (summary) {
                            return MeisListCard(
                              child: Text(
                                '${r['dept_code'] ?? ''} ${r['dept_name'] ?? ''}\n单数 ${r['check_count'] ?? 0} · 应盘 ${r['total_count'] ?? 0} · 已盘 ${r['checked_count'] ?? 0} · 盘亏 ${r['missing_count'] ?? 0}',
                              ),
                            );
                          }
                          return MeisListCard(
                            child: Text(
                              '${r['check_no'] ?? ''} · ${r['check_name'] ?? ''}\n${_deptLabel(r)} · ${resolveStatusLabel('check_type', r['check_type'])} · ${resolveStatusLabel('check_status', r['status'])}\n应盘 ${r['total_count'] ?? 0} · 已盘 ${r['checked_count'] ?? 0} · 盘亏 ${r['missing_count'] ?? 0}',
                            ),
                          );
                        },
                      ),
          ),
        ],
      ),
    );
  }
}
