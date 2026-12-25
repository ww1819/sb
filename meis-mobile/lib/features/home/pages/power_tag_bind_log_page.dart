import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/widgets/meis_list_card.dart';

/// MOB-15：标签绑定历史只读
class PowerTagBindLogPage extends ConsumerStatefulWidget {
  const PowerTagBindLogPage({super.key, required this.tagId, this.tagCode});

  final String tagId;
  final String? tagCode;

  @override
  ConsumerState<PowerTagBindLogPage> createState() => _PowerTagBindLogPageState();
}

class _PowerTagBindLogPageState extends ConsumerState<PowerTagBindLogPage> {
  List<Map<String, dynamic>> rows = [];
  var loading = true;
  String? error;

  @override
  void initState() {
    super.initState();
    load();
  }

  Future<void> load() async {
    setState(() {
      loading = true;
      error = null;
    });
    try {
      final data = await ref.read(apiServiceProvider).getData('/power/tag/${widget.tagId}/bind-log');
      setState(() {
        rows = data is List ? data.map((e) => Map<String, dynamic>.from(e as Map)).toList() : [];
      });
    } on ApiException catch (e) {
      setState(() => error = e.message);
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  String _text(Object? v) {
    final s = v?.toString().trim();
    if (s == null || s.isEmpty || s == 'null') return '—';
    return s;
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text('绑定历史 · ${widget.tagCode ?? ''}')),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : error != null
              ? Center(child: Text(error!, style: const TextStyle(color: AppColors.danger)))
              : rows.isEmpty
                  ? const Center(child: Text('暂无绑定记录', style: TextStyle(color: AppColors.textMuted)))
                  : ListView.builder(
                      padding: const EdgeInsets.all(AppSpacing.pageH),
                      itemCount: rows.length,
                      itemBuilder: (_, i) {
                        final r = rows[i];
                        return MeisListCard(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                '${_text(r['device_code'])} ${_text(r['device_name'])}',
                                style: const TextStyle(fontWeight: FontWeight.w600),
                              ),
                              const SizedBox(height: 4),
                              Text('开始 ${_text(r['bound_at'])}'),
                              Text('结束 ${r['unbound_at'] == null || r['unbound_at'].toString().isEmpty ? '当前有效' : _text(r['unbound_at'])}'),
                              if (_text(r['remark']) != '—') Text(_text(r['remark'])),
                            ],
                          ),
                        );
                      },
                    ),
    );
  }
}
