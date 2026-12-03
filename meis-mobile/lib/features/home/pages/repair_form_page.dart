import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../core/storage/app_prefs.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/services/repair_draft_store.dart';
import '../../../shared/utils/barcode_scan.dart';
import '../../../shared/utils/image_pick.dart';
import '../../../shared/widgets/meis_list_card.dart';
import '../../../shared/widgets/meis_section_label.dart';

class RepairFormPage extends ConsumerStatefulWidget {
  const RepairFormPage({super.key, this.workorderId, this.localDraftId});

  final String? workorderId;
  /// 本地 SQLite 草稿 id（MOB.12）
  final String? localDraftId;

  @override
  ConsumerState<RepairFormPage> createState() => _RepairFormPageState();
}

class _RepairFormPageState extends ConsumerState<RepairFormPage> {
  final codeCtrl = TextEditingController();
  final faultCtrl = TextEditingController();
  final contactPhoneCtrl = TextEditingController();
  final remarkCtrl = TextEditingController();

  Map<String, dynamic>? device;
  List<Map<String, dynamic>> candidates = [];
  List<Map<String, dynamic>> faultTypes = [];
  List<String> photos = [];
  String? workorderId;
  String? localDraftId;
  String urgency = 'normal';
  String? faultTypeId;
  var loading = false;
  var looking = false;
  var readonly = false;

  static const urgencyOptions = [
    ('normal', '一般'),
    ('urgent', '紧急'),
    ('critical', '特急'),
  ];

  @override
  void initState() {
    super.initState();
    workorderId = widget.workorderId;
    localDraftId = widget.localDraftId;
    Future.microtask(() async {
      await loadFaultTypes();
      if (workorderId != null) {
        await loadWorkorder(workorderId!);
      } else if (localDraftId != null) {
        await loadLocalDraft(localDraftId!);
      }
    });
  }

  @override
  void dispose() {
    codeCtrl.dispose();
    faultCtrl.dispose();
    contactPhoneCtrl.dispose();
    remarkCtrl.dispose();
    super.dispose();
  }

  ApiService get api => ref.read(apiServiceProvider);

  Future<void> loadFaultTypes() async {
    try {
      final list = await api.getList('/repair/fault_type_dict/list', query: {'limit': 200});
      setState(() {
        faultTypes = list.map((e) => Map<String, dynamic>.from(e as Map)).toList();
      });
    } catch (_) {
      /* 字典失败不阻塞 */
    }
  }

  Future<void> loadWorkorder(String id) async {
    setState(() => loading = true);
    try {
      final data = await api.getData('/repair/workorder/$id');
      final m = Map<String, dynamic>.from(data as Map);
      final status = m['status']?.toString() ?? '';
      setState(() {
        workorderId = m['id']?.toString();
        readonly = status != 'draft';
        codeCtrl.text = m['device_code']?.toString() ?? '';
        faultCtrl.text = m['fault_description']?.toString() ?? '';
        contactPhoneCtrl.text = m['contact_phone']?.toString() ?? '';
        remarkCtrl.text = m['remark']?.toString() ?? '';
        urgency = m['urgency_level']?.toString() ?? 'normal';
        faultTypeId = m['fault_type_id']?.toString();
        final fp = m['fault_photos'];
        photos = fp is List ? fp.map((e) => e.toString()).toList() : <String>[];
        if (m['device_id'] != null) {
          device = {
            'id': m['device_id'],
            'device_code': m['device_code'],
            'device_name': m['device_name'],
            'dept_id': m['report_dept_id'],
            'can_report': true,
          };
        }
      });
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> loadLocalDraft(String id) async {
    setState(() => loading = true);
    try {
      final row = await ref.read(repairDraftStoreProvider).get(id);
      if (row == null) {
        if (mounted) {
          ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('本地草稿不存在')));
        }
        return;
      }
      final payload = row['payload'] is Map
          ? Map<String, dynamic>.from(row['payload'] as Map)
          : <String, dynamic>{};
      setState(() {
        localDraftId = id;
        codeCtrl.text = payload['device_code']?.toString() ?? row['device_code']?.toString() ?? '';
        faultCtrl.text = payload['fault_description']?.toString() ?? '';
        contactPhoneCtrl.text = payload['contact_phone']?.toString() ?? '';
        remarkCtrl.text = payload['remark']?.toString() ?? '';
        urgency = payload['urgency_level']?.toString() ?? 'normal';
        faultTypeId = payload['fault_type_id']?.toString();
        final fp = payload['fault_photos'];
        photos = fp is List ? fp.map((e) => e.toString()).toList() : <String>[];
        if (payload['device_id'] != null || row['device_id'] != null) {
          device = {
            'id': payload['device_id'] ?? row['device_id'],
            'device_code': payload['device_code'] ?? row['device_code'],
            'device_name': payload['device_name'] ?? row['device_name'],
            'dept_id': payload['report_dept_id'],
            'dept_name': payload['dept_name'],
            'can_report': true,
          };
        }
      });
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Map<String, dynamic> _buildBody() {
    final user = ref.read(appPrefsProvider).user;
    return <String, dynamic>{
      'device_id': device!['id'],
      'device_code': device!['device_code'],
      'device_name': device!['device_name'],
      'reporter_id': user?.userId,
      'report_dept_id': device!['dept_id'],
      'report_method': 'app',
      'client': 'app',
      'fault_description': faultCtrl.text.trim(),
      'contact_phone': contactPhoneCtrl.text.trim().isEmpty ? null : contactPhoneCtrl.text.trim(),
      'urgency_level': urgency,
      'fault_type_id': faultTypeId,
      'remark': remarkCtrl.text.trim().isEmpty ? null : remarkCtrl.text.trim(),
      'fault_photos': photos,
      'dept_name': device!['dept_name'],
    };
  }

  Future<void> saveLocal() async {
    if (readonly) return;
    final user = ref.read(appPrefsProvider).user;
    if (user == null || user.userId.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('未登录，无法存本地')));
      return;
    }
    if (faultCtrl.text.trim().isEmpty && device == null) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('请至少填写设备或故障描述')));
      return;
    }
    final payload = <String, dynamic>{
      if (device != null) ...{
        'device_id': device!['id'],
        'device_code': device!['device_code'],
        'device_name': device!['device_name'],
        'report_dept_id': device!['dept_id'],
        'dept_name': device!['dept_name'],
      },
      'fault_description': faultCtrl.text.trim(),
      'contact_phone': contactPhoneCtrl.text.trim().isEmpty ? null : contactPhoneCtrl.text.trim(),
      'urgency_level': urgency,
      'fault_type_id': faultTypeId,
      'remark': remarkCtrl.text.trim().isEmpty ? null : remarkCtrl.text.trim(),
      'fault_photos': photos,
    };
    try {
      final id = await ref.read(repairDraftStoreProvider).upsert(
            id: localDraftId,
            userId: user.userId,
            deviceId: device?['id']?.toString(),
            deviceCode: device?['device_code']?.toString() ?? codeCtrl.text.trim(),
            deviceName: device?['device_name']?.toString(),
            payload: payload,
          );
      setState(() => localDraftId = id);
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('已存本地（无网可稍后再上传）')));
      }
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('存本地失败: $e')));
      }
    }
  }

  Future<void> lookupCode([String? raw]) async {
    final code = (raw ?? codeCtrl.text).trim();
    if (code.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('请输入设备编码、名称或首拼')));
      return;
    }
    setState(() {
      looking = true;
      candidates = [];
      device = null;
    });
    try {
      final list = await api.getList('/repair/workorder/devices/lookup', query: {'q': code});
      final rows = list.map((e) => Map<String, dynamic>.from(e as Map)).toList();
      if (rows.isEmpty) {
        if (mounted) {
          ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(content: Text('没有检索到匹配设备')),
          );
        }
        return;
      }
      if (rows.length == 1) {
        await selectDevice(rows.first);
      } else {
        setState(() => candidates = rows);
      }
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => looking = false);
    }
  }

  Future<void> selectDevice(Map<String, dynamic> d) async {
    final can = d['can_report'] != false;
    setState(() {
      device = d;
      candidates = [];
      codeCtrl.text = d['device_code']?.toString() ?? codeCtrl.text;
    });
    if (!can && mounted) {
      final reason = d['cannot_report_reason']?.toString()
          ?? '设备当前状态为「${d['device_status_label'] ?? d['device_status']}」，不可报修';
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(reason)));
    }
  }

  Future<void> openScan() async {
    if (!mounted) return;
    final code = await openBarcodeScanner(context);
    if (code == null) return; // 用户取消
    codeCtrl.text = code;
    await lookupCode(code);
  }

  Future<void> pickPhoto(ImageSource source) async {
    if (photos.length >= 3) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('故障图片最多 3 张')));
      return;
    }
    final file = await pickImageWithPermission(
      context,
      source: source,
      usage: '拍照上传故障图片',
    );
    if (file == null) return;
    try {
      final url = await api.uploadFile(file.path, filename: file.name);
      setState(() => photos = [...photos, url]);
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    }
  }

  Future<void> saveAndAskSubmit() async {
    if (readonly) return;
    if (device == null || device!['id'] == null) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('请先锁定报修设备')));
      return;
    }
    if (device!['can_report'] == false) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(device!['cannot_report_reason']?.toString() ?? '设备不可报修')),
      );
      return;
    }
    if (faultCtrl.text.trim().isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('请填写故障描述')));
      return;
    }
    if (photos.length > 3) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('故障图片最多 3 张')));
      return;
    }

    final body = _buildBody();
    // 去掉仅本地用的字段
    body.remove('dept_name');

    setState(() => loading = true);
    try {
      final data = workorderId == null
          ? await api.postData('/repair/workorder', body)
          : await api.putData('/repair/workorder/$workorderId', body);
      final saved = Map<String, dynamic>.from(data as Map);
      workorderId = saved['id']?.toString();
      if (localDraftId != null) {
        await ref.read(repairDraftStoreProvider).delete(localDraftId!);
        localDraftId = null;
      }
      if (!mounted) return;
      final submit = await showDialog<bool>(
        context: context,
        builder: (ctx) => AlertDialog(
          title: const Text('是否提交'),
          content: const Text('草稿已保存，是否立即提交报修？'),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('否')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('是')),
          ],
        ),
      );
      if (submit == true && workorderId != null) {
        await api.postData('/repair/workorder/$workorderId/submit', {'client': 'app'});
        if (mounted) {
          ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('已提交')));
          Navigator.pop(context, true);
        }
      } else if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('草稿已保存')));
        Navigator.pop(context, true);
      }
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  bool get canContinue => device != null && device!['can_report'] != false;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(workorderId == null ? '扫码报修' : (readonly ? '报修详情' : '编辑草稿'))),
      body: loading && workorderId != null && device == null
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.fromLTRB(
                AppSpacing.pageH,
                AppSpacing.lg,
                AppSpacing.pageH,
                AppSpacing.xxl,
              ),
              children: [
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        controller: codeCtrl,
                        enabled: !readonly,
                        decoration: const InputDecoration(
                          labelText: '设备（编码/名称/首拼）',
                        ),
                        onSubmitted: (_) => lookupCode(),
                      ),
                    ),
                    const SizedBox(width: 8),
                    if (!readonly) ...[
                      IconButton(
                        tooltip: '查询',
                        onPressed: looking ? null : () => lookupCode(),
                        icon: looking
                            ? const SizedBox(
                                width: 20,
                                height: 20,
                                child: CircularProgressIndicator(strokeWidth: 2),
                              )
                            : const Icon(Icons.search),
                      ),
                      IconButton(
                        tooltip: '扫码',
                        onPressed: openScan,
                        icon: const Icon(Icons.qr_code_scanner),
                      ),
                    ],
                  ],
                ),
                if (candidates.isNotEmpty) ...[
                  const SizedBox(height: AppSpacing.md),
                  Text(
                    '检索到 ${candidates.length} 台，请选择',
                    style: const TextStyle(fontSize: 13, color: AppColors.textSecondary),
                  ),
                  const SizedBox(height: AppSpacing.sm),
                  ...candidates.map(
                    (d) => MeisListCard(
                      onTap: d['can_report'] == false ? null : () => selectDevice(d),
                      child: Row(
                        children: [
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  d['device_name']?.toString() ?? '',
                                  style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15),
                                ),
                                const SizedBox(height: 4),
                                Text(
                                  '${d['device_code'] ?? ''} · ${d['dept_name'] ?? '—'}',
                                  style: const TextStyle(fontSize: 13, color: AppColors.textSecondary),
                                ),
                              ],
                            ),
                          ),
                          if (d['can_report'] == false)
                            const Text('不可报修', style: TextStyle(color: AppColors.danger, fontSize: 12))
                          else
                            const Icon(Icons.chevron_right, color: AppColors.textMuted),
                        ],
                      ),
                    ),
                  ),
                ],
                if (device != null) ...[
                  const SizedBox(height: AppSpacing.md),
                  MeisListCard(
                    color: canContinue
                        ? AppColors.primary.withValues(alpha: 0.06)
                        : AppColors.danger.withValues(alpha: 0.08),
                    child: Row(
                      children: [
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                device!['device_name']?.toString() ?? '',
                                style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15),
                              ),
                              const SizedBox(height: 4),
                              Text(
                                canContinue
                                    ? '${device!['device_code'] ?? ''} · ${device!['dept_name'] ?? '—'} · 可报修'
                                    : (device!['cannot_report_reason']?.toString() ?? '不可报修'),
                                style: TextStyle(
                                  fontSize: 13,
                                  color: canContinue ? AppColors.textSecondary : AppColors.danger,
                                ),
                              ),
                            ],
                          ),
                        ),
                        if (!readonly)
                          TextButton(
                            onPressed: () => setState(() => device = null),
                            child: const Text('更换'),
                          ),
                      ],
                    ),
                  ),
                ],
                const SizedBox(height: AppSpacing.lg),
                const MeisSectionLabel('故障信息'),
                Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Expanded(
                      child: DropdownButtonFormField<String>(
                        value: urgency,
                        isExpanded: true,
                        decoration: const InputDecoration(
                          labelText: '紧急程度',
                          border: OutlineInputBorder(),
                          isDense: true,
                        ),
                        items: [
                          for (final o in urgencyOptions)
                            DropdownMenuItem(value: o.$1, child: Text(o.$2)),
                        ],
                        onChanged: readonly || !canContinue
                            ? null
                            : (v) => setState(() => urgency = v ?? 'normal'),
                      ),
                    ),
                    const SizedBox(width: AppSpacing.sm),
                    Expanded(
                      child: DropdownButtonFormField<String?>(
                        value: faultTypeId,
                        isExpanded: true,
                        decoration: const InputDecoration(
                          labelText: '故障类型',
                          border: OutlineInputBorder(),
                          isDense: true,
                        ),
                        items: [
                          const DropdownMenuItem(value: null, child: Text('未选择')),
                          for (final t in faultTypes)
                            DropdownMenuItem(
                              value: t['id']?.toString(),
                              child: Text(
                                t['fault_name']?.toString() ?? t['id']?.toString() ?? '',
                                overflow: TextOverflow.ellipsis,
                              ),
                            ),
                        ],
                        onChanged: readonly || !canContinue
                            ? null
                            : (v) => setState(() => faultTypeId = v),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: AppSpacing.md),
                TextField(
                  controller: contactPhoneCtrl,
                  enabled: !readonly && canContinue,
                  keyboardType: TextInputType.phone,
                  decoration: const InputDecoration(
                    labelText: '联系电话',
                    hintText: '便于回访（可选）',
                    border: OutlineInputBorder(),
                    isDense: true,
                    prefixIcon: Icon(Icons.phone_outlined, size: 20),
                  ),
                ),
                const SizedBox(height: AppSpacing.md),
                TextField(
                  controller: faultCtrl,
                  enabled: !readonly && canContinue,
                  maxLines: 4,
                  decoration: const InputDecoration(
                    labelText: '故障描述 *',
                    border: OutlineInputBorder(),
                    alignLabelWithHint: true,
                  ),
                ),
                const SizedBox(height: AppSpacing.md),
                TextField(
                  controller: remarkCtrl,
                  enabled: !readonly && canContinue,
                  maxLines: 2,
                  decoration: const InputDecoration(
                    labelText: '备注',
                    border: OutlineInputBorder(),
                    alignLabelWithHint: true,
                    isDense: true,
                  ),
                ),
                const SizedBox(height: AppSpacing.lg),
                const MeisSectionLabel('故障图片'),
                const Text(
                  '最多 3 张',
                  style: TextStyle(fontSize: 12, color: AppColors.textMuted),
                ),
                const SizedBox(height: AppSpacing.sm),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    for (var i = 0; i < photos.length; i++)
                      Chip(
                        label: Text('图片${i + 1}'),
                        onDeleted: readonly
                            ? null
                            : () => setState(() {
                                  photos = [...photos]..removeAt(i);
                                }),
                      ),
                    if (!readonly && canContinue && photos.length < 3) ...[
                      ActionChip(
                        avatar: const Icon(Icons.photo_library, size: 18),
                        label: const Text('相册'),
                        onPressed: () => pickPhoto(ImageSource.gallery),
                      ),
                      ActionChip(
                        avatar: const Icon(Icons.camera_alt, size: 18),
                        label: const Text('拍照'),
                        onPressed: () => pickPhoto(ImageSource.camera),
                      ),
                    ],
                  ],
                ),
                const SizedBox(height: AppSpacing.xl),
                if (!readonly) ...[
                  OutlinedButton(
                    onPressed: loading ? null : saveLocal,
                    child: Text(localDraftId == null ? '存本地（无网）' : '更新本地草稿'),
                  ),
                  const SizedBox(height: AppSpacing.md),
                  FilledButton(
                    onPressed: loading || !canContinue ? null : saveAndAskSubmit,
                    child: loading
                        ? const SizedBox(
                            width: 20,
                            height: 20,
                            child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white),
                          )
                        : Text(localDraftId != null ? '上传到服务器' : '确定'),
                  ),
                ],
              ],
            ),
    );
  }
}
