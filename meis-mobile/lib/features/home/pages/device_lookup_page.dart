import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/services/api_service.dart';
import '../../../shared/services/local_sync_service.dart';
import '../../../shared/utils/barcode_scan.dart';
import '../../../shared/utils/status_labels.dart';
import '../../../shared/widgets/meis_list_card.dart';
import '../../../shared/widgets/meis_section_label.dart';

/// 台账查询：顶部搜索条件 + 下方资产列表；点选查看详情（MOB-GAP-01 / MOB-UI-02）。
class DeviceLookupPage extends ConsumerStatefulWidget {
  const DeviceLookupPage({super.key, this.initialCode});

  final String? initialCode;

  @override
  ConsumerState<DeviceLookupPage> createState() => _DeviceLookupPageState();
}

class _DeviceLookupPageState extends ConsumerState<DeviceLookupPage> {
  final keywordCtrl = TextEditingController();
  List<Map<String, dynamic>> rows = [];
  var page = 1;
  var total = 0;
  var loading = false;
  var loadingMore = false;
  String? error;
  var searched = false;

  static const _pageSize = 20;

  bool get hasMore => rows.length < total;

  @override
  void initState() {
    super.initState();
    final c = widget.initialCode?.trim();
    if (c != null && c.isNotEmpty) {
      keywordCtrl.text = c;
      WidgetsBinding.instance.addPostFrameCallback((_) => search(reset: true));
    }
  }

  @override
  void dispose() {
    keywordCtrl.dispose();
    super.dispose();
  }

  Future<void> scan() async {
    final code = await openBarcodeScanner(context);
    if (code == null) return;
    keywordCtrl.text = code;
    await search(reset: true);
  }

  Future<void> search({bool reset = true}) async {
    if (reset) {
      page = 1;
      setState(() {
        loading = true;
        error = null;
        searched = true;
      });
    } else {
      setState(() => loadingMore = true);
    }
    try {
      final api = ref.read(apiServiceProvider);
      final kw = keywordCtrl.text.trim();
      final data = await api.getPage('/asset/device/page', query: {
        'page': page,
        'size': _pageSize,
        if (kw.isNotEmpty) 'keyword': kw,
      });
      final records = data['records'];
      final list = records is List
          ? records.map((e) => Map<String, dynamic>.from(e as Map)).toList()
          : <Map<String, dynamic>>[];
      final t = data['total'];
      if (!mounted) return;
      setState(() {
        total = t is int ? t : int.tryParse('$t') ?? list.length;
        rows = reset ? list : [...rows, ...list];
      });
    } on ApiException catch (e) {
      if (reset) {
        await _fallbackLocal(e.message);
      } else if (mounted) {
        setState(() => error = e.message);
      }
    } catch (e) {
      if (reset) {
        await _fallbackLocal(e.toString());
      } else if (mounted) {
        setState(() => error = e.toString());
      }
    } finally {
      if (mounted) {
        setState(() {
          loading = false;
          loadingMore = false;
        });
      }
    }
  }

  Future<void> _fallbackLocal(String message) async {
    try {
      final local = await ref.read(localSyncServiceProvider).searchLocalDevices(keywordCtrl.text);
      if (!mounted) return;
      setState(() {
        rows = local;
        total = local.length;
        error = local.isEmpty ? message : '网络不可用，已显示本地台账';
      });
    } catch (_) {
      if (mounted) setState(() => error = message);
    }
  }

  Future<void> loadMore() async {
    if (!hasMore || loading || loadingMore) return;
    page += 1;
    await search(reset: false);
  }

  void openDetail(Map<String, dynamic> row) {
    final id = row['id']?.toString();
    if (id == null || id.isEmpty) return;
    Navigator.push(
      context,
      MaterialPageRoute(builder: (_) => _DeviceLookupDetailPage(deviceId: id)),
    );
  }

  String _text(Object? v) {
    final s = v?.toString().trim();
    if (s == null || s.isEmpty || s == 'null') return '—';
    return s;
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.pageBg,
      appBar: AppBar(title: const Text('台账查询')),
      body: Column(
        children: [
          Container(
            width: double.infinity,
            color: Colors.white,
            padding: const EdgeInsets.fromLTRB(
              AppSpacing.pageH,
              AppSpacing.md,
              AppSpacing.pageH,
              AppSpacing.md,
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Text(
                  '搜索条件',
                  style: TextStyle(
                    fontSize: 13,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textSecondary,
                  ),
                ),
                const SizedBox(height: 10),
                Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Expanded(
                      child: TextField(
                        controller: keywordCtrl,
                        decoration: const InputDecoration(
                          labelText: '关键字',
                          hintText: '设备编码 / 名称 / 序列号',
                          isDense: true,
                          border: OutlineInputBorder(),
                        ),
                        textInputAction: TextInputAction.search,
                        onSubmitted: (_) => search(reset: true),
                      ),
                    ),
                    const SizedBox(width: 8),
                    IconButton.filledTonal(
                      tooltip: '扫码',
                      onPressed: scan,
                      icon: const Icon(Icons.qr_code_scanner),
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                SizedBox(
                  width: double.infinity,
                  child: FilledButton(
                    onPressed: loading ? null : () => search(reset: true),
                    child: const Text('查询'),
                  ),
                ),
              ],
            ),
          ),
          const Divider(height: 1),
          Expanded(child: _buildList()),
        ],
      ),
    );
  }

  Widget _buildList() {
    if (loading && rows.isEmpty) {
      return const Center(child: CircularProgressIndicator());
    }
    if (error != null && rows.isEmpty) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(AppSpacing.xl),
          child: Text(error!, style: const TextStyle(color: AppColors.danger)),
        ),
      );
    }
    if (!searched) {
      return const Center(
        child: Text(
          '请输入条件后查询，或点击扫码',
          style: TextStyle(color: AppColors.textMuted),
        ),
      );
    }
    if (rows.isEmpty) {
      return const Center(
        child: Text('暂无资产台账', style: TextStyle(color: AppColors.textMuted)),
      );
    }

    return RefreshIndicator(
      onRefresh: () => search(reset: true),
      child: ListView.builder(
        padding: const EdgeInsets.fromLTRB(
          AppSpacing.pageH,
          AppSpacing.md,
          AppSpacing.pageH,
          AppSpacing.xxl,
        ),
        itemCount: rows.length + 1,
        itemBuilder: (_, i) {
          if (i == rows.length) {
            if (!hasMore) {
              return const Padding(
                padding: EdgeInsets.symmetric(vertical: 16),
                child: Center(
                  child: Text('没有更多了', style: TextStyle(fontSize: 12, color: AppColors.textMuted)),
                ),
              );
            }
            return Padding(
              padding: const EdgeInsets.symmetric(vertical: 8),
              child: Center(
                child: TextButton(
                  onPressed: loadingMore ? null : loadMore,
                  child: Text(loadingMore ? '加载中…' : '加载更多'),
                ),
              ),
            );
          }
          final row = rows[i];
          return MeisListCard(
            onTap: () => openDetail(row),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        _text(row['device_code']),
                        style: const TextStyle(
                          fontWeight: FontWeight.w600,
                          fontSize: 15,
                          color: AppColors.primary,
                        ),
                      ),
                    ),
                    Text(
                      resolveStatusLabel('device_status', row['device_status']),
                      style: const TextStyle(fontSize: 12, color: AppColors.textSecondary),
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                Text(
                  _text(row['device_name']),
                  style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w500),
                ),
                const SizedBox(height: 4),
                Text(
                  [
                    if (_text(row['model']) != '—') _text(row['model']),
                    if (_text(row['dept_name']) != '—') _text(row['dept_name']),
                    if (_text(row['serial_number']) != '—') 'SN ${_text(row['serial_number'])}',
                  ].join(' · '),
                  style: const TextStyle(fontSize: 12, color: AppColors.textSecondary),
                ),
              ],
            ),
          );
        },
      ),
    );
  }
}

class _DeviceLookupDetailPage extends ConsumerStatefulWidget {
  const _DeviceLookupDetailPage({required this.deviceId});

  final String deviceId;

  @override
  ConsumerState<_DeviceLookupDetailPage> createState() => _DeviceLookupDetailPageState();
}

class _DeviceLookupDetailPageState extends ConsumerState<_DeviceLookupDetailPage> {
  Map<String, dynamic>? device;
  List<Map<String, dynamic>> licenses = [];
  List<Map<String, dynamic>> trainings = [];
  List<Map<String, dynamic>> archives = [];
  List<Map<String, dynamic>> udiHist = [];
  List<Map<String, dynamic>> ownerships = [];
  List<Map<String, dynamic>> locations = [];
  List<Map<String, dynamic>> persons = [];
  List<Map<String, dynamic>> manageDepts = [];
  List<Map<String, dynamic>> statusPeriods = [];
  List<Map<String, dynamic>> accessories = [];
  List<Map<String, dynamic>> spareReplacements = [];
  List<Map<String, dynamic>> changes = [];
  List<Map<String, dynamic>> scraps = [];
  var loading = true;
  var localOnly = false;
  String? error;
  String? childError;
  final failedChildren = <String>{};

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
      final api = ref.read(apiServiceProvider);
      final id = widget.deviceId;
      Map<String, dynamic>? detailMap;
      try {
        final detail = await api.getData('/asset/device/$id/detail');
        detailMap = detail is Map ? Map<String, dynamic>.from(detail) : null;
        localOnly = false;
      } catch (_) {
        detailMap = await ref.read(localSyncServiceProvider).findLocalDeviceById(id);
        localOnly = detailMap != null;
        if (detailMap == null) rethrow;
      }
      if (!mounted) return;
      setState(() {
        device = detailMap;
        childError = null;
        failedChildren.clear();
      });
      if (localOnly) {
        setState(() {
          scraps = [];
          childError = '当前为本地台账，报废进度与明细需联网后查看';
        });
        return;
      }
      String? firstChildError;
      Future<dynamic> take(String key, Future<dynamic> future) async {
        try {
          return await future;
        } on ApiException catch (e) {
          firstChildError ??= e.message;
          failedChildren.add(key);
          return null;
        } catch (e) {
          firstChildError ??= e.toString();
          failedChildren.add(key);
          return null;
        }
      }

      final lic = await take('licenses', api.getData('/asset/device-license/by-device/$id'));
      final tr = await take('trainings', api.getData('/asset/device-training-auth/by-device/$id'));
      final arch = await take('archives', api.getData('/asset/device-archive/by-device/$id'));
      final udi = await take('udiHist', api.getData('/asset/device-udi-history/by-device/$id'));
      final own = await take('ownerships', api.getData('/asset/ownership-period/by-device/$id'));
      final loc = await take('locations', api.getData('/asset/ownership-period/location/by-device/$id'));
      final person = await take('persons', api.getData('/asset/person-period/by-device/$id'));
      final manageDept = await take('manageDepts', api.getData('/asset/ownership-period/manage-dept/by-device/$id'));
      final statusHist = await take('statusPeriods', api.getData('/asset/ownership-period/status/by-device/$id'));
      final acc = await take('accessories', api.getData('/asset/device-accessory/by-device/$id'));
      final spare = await take('spareReplacements', api.getData('/asset/device/$id/spare-replacements'));
      final ch = await take('changes', api.getData('/system/entity-change-log', query: {
        'entityType': 'medical_device',
        'entityId': id,
        'page': '1',
        'size': '20',
      }));
      final scrap = await take('scraps', api.getData('/asset/scrap/by-device/$id'));
      if (!mounted) return;
      setState(() {
        childError = firstChildError;
        licenses = lic is List
            ? lic.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : <Map<String, dynamic>>[];
        trainings = tr is List
            ? tr.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : <Map<String, dynamic>>[];
        archives = arch is List
            ? arch
                .map((e) => Map<String, dynamic>.from(e as Map))
                .where((e) => (e['row_kind']?.toString() ?? 'archive') != 'ref')
                .toList()
            : <Map<String, dynamic>>[];
        udiHist = udi is List
            ? udi.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : <Map<String, dynamic>>[];
        ownerships = own is List
            ? own.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : <Map<String, dynamic>>[];
        locations = loc is List
            ? loc.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : <Map<String, dynamic>>[];
        persons = person is List
            ? person.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : <Map<String, dynamic>>[];
        manageDepts = manageDept is List
            ? manageDept.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : <Map<String, dynamic>>[];
        statusPeriods = statusHist is List
            ? statusHist.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : <Map<String, dynamic>>[];
        accessories = acc is List
            ? acc.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : <Map<String, dynamic>>[];
        spareReplacements = spare is List
            ? spare.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : <Map<String, dynamic>>[];
        if (ch is Map && ch['records'] is List) {
          changes = (ch['records'] as List)
              .map((e) => Map<String, dynamic>.from(e as Map))
              .toList();
        } else {
          changes = <Map<String, dynamic>>[];
        }
        scraps = scrap is List
            ? scrap.map((e) => Map<String, dynamic>.from(e as Map)).toList()
            : <Map<String, dynamic>>[];
      });
    } on ApiException catch (e) {
      if (mounted) setState(() => error = e.message);
    } catch (e) {
      if (mounted) setState(() => error = e.toString());
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  String _childEmpty(String key, String emptyText) {
    return failedChildren.contains(key) ? '加载失败' : emptyText;
  }

  String _text(Object? v) {
    final s = v?.toString().trim();
    if (s == null || s.isEmpty || s == 'null') return '—';
    return s;
  }

  Widget _row(String label, String value) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 108,
            child: Text(label, style: const TextStyle(color: AppColors.textSecondary, fontSize: 12)),
          ),
          Expanded(
            child: Text(value, style: const TextStyle(fontSize: 13, height: 1.35)),
          ),
        ],
      ),
    );
  }

  String _boolText(Object? v) {
    if (v == true || v?.toString() == 'true') return '是';
    if (v == false || v?.toString() == 'false') return '否';
    return '—';
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('台账详情')),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : error != null
              ? Center(child: Text(error!, style: const TextStyle(color: AppColors.danger)))
              : device == null
                  ? const Center(child: Text('未找到设备', style: TextStyle(color: AppColors.textMuted)))
                  : ListView(
                      padding: const EdgeInsets.fromLTRB(
                        AppSpacing.pageH,
                        AppSpacing.md,
                        AppSpacing.pageH,
                        AppSpacing.xxl,
                      ),
                      children: [
                        if (localOnly) ...[
                          const Text(
                            '当前为本地台账，仅展示已同步的 G1 字段',
                            style: TextStyle(color: AppColors.textSecondary, fontSize: 13),
                          ),
                          const SizedBox(height: AppSpacing.md),
                        ],
                        if (childError != null) ...[
                          Text(
                            localOnly ? childError! : '部分明细加载失败：$childError',
                            style: const TextStyle(color: AppColors.danger, fontSize: 13),
                          ),
                          const SizedBox(height: AppSpacing.md),
                        ],
                        const MeisSectionLabel('基本信息'),
                        _row('设备编码', _text(device!['device_code'])),
                        _row('设备名称', _text(device!['device_name'])),
                        _row('常用名', _text(device!['common_name'])),
                        _row('设备代号', _text(device!['device_alt_code'])),
                        _row('设备代号2', _text(device!['device_alt_code2'])),
                        _row('品牌', _text(device!['brand'])),
                        _row('型号', _text(device!['model'])),
                        _row('规格', _text(device!['specification'])),
                        _row('序列号', _text(device!['serial_number'])),
                        _row('使用科室', _text(device!['dept_name'])),
                        _row('管理科室', _text(device!['manage_dept_name'])),
                        _row('设备分类', _text(device!['category_name'])),
                        _row('资产分类', _text(device!['asset_category_name'])),
                        _row('设备状态', resolveStatusLabel('device_status', device!['device_status'])),
                        _row('风险等级', resolveStatusLabel('risk_level', device!['risk_level'])),
                        _row('仓库', _text(device!['warehouse_name'])),
                        _row('院区', _text(device!['campus_name'])),
                        _row('位置', _deviceLocation(device!)),
                        _row('启用日期', _text(device!['enable_date'])),
                        _row('生产日期', _text(device!['production_date'])),
                        _row('验收日期', _text(device!['acceptance_date'])),
                        _row('预计报废', _text(device!['expected_scrap_date'])),
                        _row('使用到期日期', _text(device!['service_expiry_date'])),
                        _row('使用到期推算方式', resolveStatusLabel('service_expiry_basis', device!['service_expiry_basis'])),
                        _row('使用日期是否已到', _expiryReached(device!)),
                        _row('使用到期剩余天数', _expiryRemaining(device!)),
                        _row('计划开机(h)', _text(device!['planned_boot_hours'])),
                        _row('计划使用(h)', _text(device!['planned_use_hours'])),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('报废进度（只读）'),
                        if (scraps.isEmpty)
                          Text(_childEmpty('scraps', '暂无报废申请'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...scraps.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${_text(r['scrap_no'])} · ${resolveStatusLabel('scrap_status', r['status'])}\n申请 ${_text(r['application_date'] ?? r['created_at'])} · 完成 ${_scrapDoneAt(r)}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('证照与合规'),
                        _row('注册证号', _text(device!['registration_no'])),
                        _row('注册证名称', _text(device!['registration_cert_name'])),
                        _row('注册证有效期', _text(device!['registration_expiry'])),
                        _row('RFID EPC', _text(device!['rfid_epc'])),
                        _row('电子标签条码', _text(device!['electronic_tag_barcode'])),
                        _row('凭证号', _text(device!['voucher_no'])),
                        _row('RIS对照号', _text(device!['ris_id'])),
                        _row('LIS对照号', _text(device!['lis_id'])),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('厂商与财务'),
                        _row(
                          '生产厂家',
                          [
                            if (_text(device!['manufacturer_code']) != '—')
                              _text(device!['manufacturer_code']),
                            _text(device!['manufacturer_name']),
                          ].where((e) => e != '—').join(' '),
                        ),
                        _row('厂家联系人', _text(device!['manufacturer_contact'])),
                        _row('厂家电话', _text(device!['manufacturer_phone'])),
                        _row(
                          '供应商',
                          [
                            if (_text(device!['supplier_code']) != '—') _text(device!['supplier_code']),
                            _text(device!['supplier_name']),
                          ].where((e) => e != '—').join(' '),
                        ),
                        _row('供应商联系人', _text(device!['supplier_contact'])),
                        _row('供应商电话', _text(device!['supplier_phone'])),
                        _row('原值', _text(device!['original_value'])),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('标识与责任'),
                        _row('UDI-DI', _text(device!['udi_di'])),
                        _row('UDI-PI', _text(device!['udi_pi'])),
                        _row('生产批号', _text(device!['lot_no'])),
                        _row('资产管理员', _text(device!['asset_manager_name'])),
                        _row('临床责任人', _text(device!['clinical_owner_name'])),
                        _row('领用人', _text(device!['receiver_name'])),
                        _row('器械类别', resolveStatusLabel('eq_class', device!['eq_class'])),
                        _row('关键等级', resolveStatusLabel('device_criticality', device!['criticality'])),
                        _row('购置方式', resolveStatusLabel('acquisition_mode', device!['acquisition_mode'])),
                        _row('折旧方法', resolveStatusLabel('depreciation_method', device!['depreciation_method'])),
                        _row('制单途径', resolveStatusLabel('execution_channel', device!['create_channel'])),
                        _row('修改途径', resolveStatusLabel('execution_channel', device!['update_channel'])),
                        _row('IP', _text(device!['ip_address'])),
                        _row('MAC', _text(device!['mac_address'])),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('管理标志'),
                        _row('生命支持', _boolText(device!['is_life_support'])),
                        _row('应急设备', _boolText(device!['is_emergency'])),
                        _row('计量设备', _boolText(device!['is_metrology'])),
                        _row('公用设备', _boolText(device!['is_shared_device'])),
                        _row('特种设备', _boolText(device!['is_special_equipment'])),
                        _row('放射设备', _boolText(device!['is_radiation_device'])),
                        _row('灭菌设备', _boolText(device!['is_sterilization_device'])),
                        _row('科研设备', _boolText(device!['is_research_device'])),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('附属低值品（只读）'),
                        if (accessories.isEmpty)
                          Text(_childEmpty('accessories', '暂无附属低值品'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...accessories.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${_text(r['accessory_name'])} · ${_text(r['accessory_code'])}\n数量 ${_text(r['quantity'])} · 单价 ${_text(r['unit_price'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('换件履历（只读）'),
                        if (spareReplacements.isEmpty)
                          Text(_childEmpty('spareReplacements', '暂无换件记录'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...spareReplacements.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${_text(r['part_name'] ?? r['spare_part_name'])} · ${_text(r['part_code'] ?? r['spare_part_code'])}\n${_text(r['replaced_at'] ?? r['created_at'])} · ${resolveStatusLabel('source_mode', r['source_mode'] ?? r['row_kind'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('证照（只读）'),
                        if (licenses.isEmpty)
                          Text(_childEmpty('licenses', '暂无证照'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...licenses.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${resolveStatusLabel('device_license_type', r['license_type'])} · ${_text(r['license_no'])}\n有效期 ${_text(r['expiry_date'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('培训授权（只读）'),
                        if (trainings.isEmpty)
                          Text(_childEmpty('trainings', '暂无授权记录'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...trainings.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${_text(r['user_name'])} · ${resolveStatusLabel('auth_scope', r['auth_scope'])}\n有效期至 ${_text(r['expiry_date'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('设备档案（只读）'),
                        if (archives.isEmpty)
                          Text(_childEmpty('archives', '暂无档案附件'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...archives.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${_text(r['title'] ?? r['file_name'])}\n${resolveStatusLabel('device_archive_type', r['archive_type'])} · ${_text(r['created_at'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('UDI 变更史（只读）'),
                        if (udiHist.isEmpty)
                          Text(_childEmpty('udiHist', '暂无 UDI 变更'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...udiHist.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                'DI ${_text(r['udi_di'])} · PI ${_text(r['udi_pi'])}\n${_fmtRange(r['effective_from'], r['effective_to'])} · ${resolveStatusLabel('udi_change_reason', r['change_reason'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('归属历史（只读）'),
                        if (ownerships.isEmpty)
                          Text(_childEmpty('ownerships', '暂无归属区间'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...ownerships.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${_text(r['dept_name'] ?? r['warehouse_name'])}\n${_fmtRange(r['effective_from'], r['effective_to'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('位置历史（只读）'),
                        if (locations.isEmpty)
                          Text(_childEmpty('locations', '暂无位置区间'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...locations.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${_locLabel(r)}\n${_fmtRange(r['effective_from'], r['effective_to'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('管理科室历史（只读）'),
                        if (manageDepts.isEmpty)
                          Text(_childEmpty('manageDepts', '暂无管理科室区间'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...manageDepts.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${_text(r['manage_dept_name'])}\n${_fmtRange(r['effective_from'], r['effective_to'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('设备状态历史（只读）'),
                        if (statusPeriods.isEmpty)
                          Text(_childEmpty('statusPeriods', '暂无设备状态区间'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...statusPeriods.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${resolveStatusLabel('device_status', r['device_status'])}\n${_fmtRange(r['effective_from'], r['effective_to'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('责任人历史（只读）'),
                        if (persons.isEmpty)
                          Text(_childEmpty('persons', '暂无责任人区间'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...persons.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${resolveStatusLabel('device_person_role', r['person_role'])} · ${_text(r['user_name'])}\n${_fmtRange(r['effective_from'], r['effective_to'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                        const SizedBox(height: AppSpacing.md),
                        const MeisSectionLabel('变更记录（只读）'),
                        if (changes.isEmpty)
                          Text(_childEmpty('changes', '暂无变更记录'), style: const TextStyle(color: AppColors.textMuted))
                        else
                          ...changes.map(
                            (r) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Text(
                                '${entityChangeActionLabel(r['action'])} · ${_text(r['operator_name'])}\n${_text(r['created_at'])} · ${_channel(r['client'])}',
                                style: const TextStyle(fontSize: 13, height: 1.4),
                              ),
                            ),
                          ),
                      ],
                    ),
    );
  }

  String _deviceLocation(Map<String, dynamic> d) {
    final parts = [
      d['building_name'],
      d['location_floor'],
      d['room_number'],
      d['location_detail'],
      d['install_location'],
    ].map(_text).where((s) => s != '—').toList();
    return parts.isEmpty ? '—' : parts.join(' / ');
  }

  String _fmtRange(Object? from, Object? to) {
    final a = _text(from);
    final b = (to == null || to.toString().trim().isEmpty || to.toString() == 'null') ? '至今' : _text(to);
    return '$a ~ $b';
  }

  String _locLabel(Map<String, dynamic> r) {
    final parts = [
      r['building_name'],
      r['location_floor'],
      r['room_number'],
      r['location_detail'],
    ].map(_text).where((s) => s != '—').toList();
    return parts.isEmpty ? '—' : parts.join(' / ');
  }

  String _expiryReached(Map<String, dynamic> d) {
    final raw = d['service_expiry_reached'];
    if (raw == true || raw == 'true' || raw == 1 || raw == '1') return '是';
    if (raw == false || raw == 'false' || raw == 0 || raw == '0') return '否';
    final date = _parseDate(d['service_expiry_date']);
    if (date == null) return '—';
    final today = DateTime.now();
    final d0 = DateTime(today.year, today.month, today.day);
    return date.isAfter(d0) ? '否' : '是';
  }

  String _expiryRemaining(Map<String, dynamic> d) {
    final raw = d['service_expiry_remaining_days'];
    if (raw != null && raw.toString().trim().isNotEmpty && raw.toString() != 'null') {
      return raw.toString();
    }
    final date = _parseDate(d['service_expiry_date']);
    if (date == null) return '—';
    final today = DateTime.now();
    final d0 = DateTime(today.year, today.month, today.day);
    final days = date.difference(d0).inDays;
    return (days < 0 ? 0 : days).toString();
  }

  DateTime? _parseDate(Object? v) {
    final s = v?.toString().trim() ?? '';
    if (s.isEmpty || s == 'null') return null;
    final parsed = DateTime.tryParse(s.length >= 10 ? s.substring(0, 10) : s);
    if (parsed == null) return null;
    return DateTime(parsed.year, parsed.month, parsed.day);
  }

  String _scrapDoneAt(Map<String, dynamic> r) {
    for (final k in ['disposal_date', 'scrap_date', 'approved_at']) {
      final t = _text(r[k]);
      if (t != '—') return t;
    }
    return '—';
  }

  String _channel(Object? v) {
    final s = v?.toString() ?? '';
    return switch (s) {
      'web' => 'Web',
      'app' => 'App',
      'mp' => '小程序',
      _ => s.isEmpty ? '—' : s,
    };
  }
}
