import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/utils/barcode_scan.dart';
import '../../../shared/utils/status_labels.dart';
import '../../../shared/widgets/app_snackbar.dart';
import '../../../shared/widgets/meis_section_label.dart';

/// SHR-UNMANNED-01：扫母端开锁 / 合扣归还
class SharedUnmannedScanPage extends ConsumerStatefulWidget {
  const SharedUnmannedScanPage({super.key});

  @override
  ConsumerState<SharedUnmannedScanPage> createState() => _SharedUnmannedScanPageState();
}

class _SharedUnmannedScanPageState extends ConsumerState<SharedUnmannedScanPage> {
  final _hostCtrl = TextEditingController();
  var busy = false;
  Map<String, dynamic>? preview;

  ApiService get api => ref.read(apiServiceProvider);

  @override
  void dispose() {
    _hostCtrl.dispose();
    super.dispose();
  }

  Future<void> scan() async {
    final code = await openBarcodeScanner(context);
    if (code == null) return;
    _hostCtrl.text = code;
    await loadPreview();
  }

  Future<void> loadPreview() async {
    final code = _hostCtrl.text.trim();
    if (code.isEmpty) {
      showAppSnackBar(context, '请输入母端码');
      return;
    }
    setState(() => busy = true);
    try {
      final data = await api.getData('/shared/lock/unmanned/preview', query: {
        'hostCode': code,
      });
      setState(() => preview = data is Map<String, dynamic> ? data : Map<String, dynamic>.from(data as Map));
    } on ApiException catch (e) {
      setState(() => preview = null);
      if (mounted) showAppSnackBar(context, e.message);
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> unlock() async {
    final code = _hostCtrl.text.trim();
    if (code.isEmpty) return;
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('开锁借出'),
        content: const Text('确认开锁？计费从开锁时刻起算。'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('开锁')),
        ],
      ),
    );
    if (ok != true) return;
    setState(() => busy = true);
    try {
      await api.postData('/shared/lock/unlock', {'host_code': code, 'client': 'app'});
      if (mounted) showAppSnackBar(context, '开锁成功');
      await loadPreview();
    } on ApiException catch (e) {
      if (mounted) showAppSnackBar(context, e.message);
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> returnConfirm() async {
    final code = _hostCtrl.text.trim();
    if (code.isEmpty) return;
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('合扣归还'),
        content: const Text('确认已合扣？将结束计费并生成费用。'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('确认归还')),
        ],
      ),
    );
    if (ok != true) return;
    setState(() => busy = true);
    try {
      await api.postData('/shared/lock/return-confirm', {'host_code': code, 'client': 'app'});
      if (mounted) showAppSnackBar(context, '归还成功');
      await loadPreview();
    } on ApiException catch (e) {
      if (mounted) showAppSnackBar(context, e.message);
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  String _deviceLabel() {
    final pair = preview?['pair'];
    if (pair is! Map) return '';
    final code = pair['device_code']?.toString() ?? '';
    final name = pair['device_name']?.toString() ?? '';
    return '$code $name'.trim();
  }

  String _loanLabel() {
    final onLoan = preview?['on_loan'];
    final approved = preview?['approved_loan'];
    final loan = onLoan is Map ? onLoan : (approved is Map ? approved : null);
    if (loan == null) return '';
    return loan['loan_no']?.toString() ?? '';
  }

  @override
  Widget build(BuildContext context) {
    final action = preview?['suggested_action']?.toString();
    return Scaffold(
      appBar: AppBar(
        title: const Text('扫母端开锁/归还'),
        actions: [
          IconButton(icon: const Icon(Icons.qr_code_scanner), onPressed: busy ? null : scan),
        ],
      ),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(
          AppSpacing.pageH,
          AppSpacing.md,
          AppSpacing.pageH,
          AppSpacing.xl,
        ),
        children: [
          const MeisSectionLabel('母端业务码'),
          Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _hostCtrl,
                  decoration: const InputDecoration(
                    hintText: '扫码或手输',
                    border: OutlineInputBorder(),
                    isDense: true,
                  ),
                  onSubmitted: (_) => loadPreview(),
                ),
              ),
              const SizedBox(width: 8),
              FilledButton.tonal(
                onPressed: busy ? null : loadPreview,
                child: const Text('预览'),
              ),
            ],
          ),
          if (preview != null) ...[
            const SizedBox(height: AppSpacing.md),
            Card(
              child: Padding(
                padding: const EdgeInsets.all(AppSpacing.md),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(preview!['message']?.toString() ?? ''),
                    if (_deviceLabel().isNotEmpty) Text('设备 ${_deviceLabel()}'),
                    if (_loanLabel().isNotEmpty) Text('借调 ${_loanLabel()}'),
                    Text('锁状态 ${resolveStatusLabel('lock_status', preview!['lock_status'])}'),
                  ],
                ),
              ),
            ),
          ],
          const SizedBox(height: AppSpacing.lg),
          FilledButton(
            onPressed: busy || action != 'unlock' ? null : unlock,
            child: const Text('开锁借出'),
          ),
          const SizedBox(height: 12),
          FilledButton.tonal(
            onPressed: busy || action != 'return' ? null : returnConfirm,
            child: const Text('合扣确认归还'),
          ),
          const SizedBox(height: AppSpacing.md),
          Text(
            '一期不免审：须先有批准借出单才可开锁；归还允许代还。',
            style: Theme.of(context).textTheme.bodySmall,
          ),
        ],
      ),
    );
  }
}
