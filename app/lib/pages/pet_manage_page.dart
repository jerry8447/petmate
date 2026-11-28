import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../core/api.dart';
import '../core/theme.dart';
import '../providers.dart';

/// 档案管理（4.1）：多宠列表/切换、体重曲线、档案更新、导出 PDF（二次确认）
class PetManagePage extends ConsumerStatefulWidget {
  const PetManagePage({super.key});

  @override
  ConsumerState<PetManagePage> createState() => _PetManagePageState();
}

class _PetManagePageState extends ConsumerState<PetManagePage> {
  @override
  Widget build(BuildContext context) {
    final pets = ref.watch(petsProvider).value ?? [];
    final activeId = ref.watch(activePetIdProvider);

    return Scaffold(
      appBar: AppBar(title: const Text('宠物档案管理')),
      body: ListView(
        padding: const EdgeInsets.all(12),
        children: [
          for (final p in pets) ...[
            _petCard(p, p.id == activeId),
            const SizedBox(height: 10),
          ],
        ],
      ),
    );
  }

  Widget _petCard(pet, bool active) {
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
          color: Colors.white, borderRadius: BorderRadius.circular(14),
          border: Border.all(color: active ? kBrand : kDivider, width: active ? 1.4 : 1)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(10),
            child: Image.asset('assets/images/${pet.avatarAsset}.png',
                width: 44, height: 44, fit: BoxFit.cover,
                errorBuilder: (_, __, ___) => Container(width: 44, height: 44, color: kTileBg)),
          ),
          const SizedBox(width: 10),
          Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('${pet.nickname} · ${pet.breed}',
                style: const TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: kInk)),
            const SizedBox(height: 2),
            Text('${pet.gender} · ${pet.ageText} · ${pet.weight}kg · ${pet.sterilized ? '已绝育' : '未绝育'}',
                style: const TextStyle(fontSize: 11, color: kSub)),
          ])),
          if (!active)
            TextButton(
                onPressed: () =>
                    ref.read(activePetIdProvider.notifier).state = pet.id,
                child: const Text('切换', style: TextStyle(fontSize: 12))),
          if (active)
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
              decoration: BoxDecoration(color: kEviBg, borderRadius: BorderRadius.circular(7)),
              child: const Text('当前', style: TextStyle(fontSize: 10.5, color: kBrand)),
            ),
        ]),
        const Divider(height: 16),
        Row(children: [
          const Text('档案完整度', style: TextStyle(fontSize: 11.5, color: kSub)),
          const SizedBox(width: 8),
          Expanded(
            child: ClipRRect(
              borderRadius: BorderRadius.circular(3),
              child: LinearProgressIndicator(
                  value: pet.completeness, minHeight: 5,
                  backgroundColor: kTileBg, valueColor: const AlwaysStoppedAnimation(kBrand)),
            ),
          ),
          const SizedBox(width: 8),
          Text('${(pet.completeness * 100).round()}%',
              style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700, color: kBrand)),
        ]),
        if ((pet.weights).isNotEmpty) ...[
          const SizedBox(height: 8),
          Text('体重记录：${pet.weights.map((w) => '${w.loggedAt.substring(5)} ${w.weight}kg').join('  ')}',
              style: const TextStyle(fontSize: 10.5, color: kSub)),
        ],
        const SizedBox(height: 10),
        Row(children: [
          _actionBtn('记录体重', Icons.monitor_weight_outlined, () => _addWeight(pet.id, pet.weight)),
          const SizedBox(width: 8),
          _actionBtn('疫苗本 OCR', Icons.photo_camera_outlined, () => _ocr(pet.id)),
          const SizedBox(width: 8),
          _actionBtn('导出 PDF', Icons.picture_as_pdf_outlined, () => _exportPdf(pet.id)),
        ]),
      ]),
    );
  }

  Widget _actionBtn(String label, IconData icon, VoidCallback onTap) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
        decoration: BoxDecoration(color: kTileBg, borderRadius: BorderRadius.circular(8)),
        child: Row(children: [
          Icon(icon, size: 13, color: kBrand),
          const SizedBox(width: 4),
          Text(label, style: const TextStyle(fontSize: 11, color: kInk)),
        ]),
      ),
    );
  }

  Future<void> _addWeight(String petId, double current) async {
    final ctrl = TextEditingController(text: '$current');
    final ok = await showDialog<bool>(
      context: context,
      builder: (_) => AlertDialog(
        title: const Text('记录体重（kg）'),
        content: TextField(controller: ctrl, keyboardType: TextInputType.number),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('保存')),
        ],
      ),
    );
    if (ok != true) return;
    try {
      await ref.read(apiProvider).post('/api/v1/pets/$petId/weights',
          {'weight': double.tryParse(ctrl.text) ?? current, 'loggedAt': '2026-11-26'});
      ref.invalidate(petsProvider);
    } on ApiException {
      _snack('服务端不可达（演示环境）');
    }
  }

  Future<void> _ocr(String petId) async {
    try {
      final r = await ref.read(apiProvider).post('/api/v1/pets/$petId/vaccine-ocr', {'imageRef': 'demo'});
      final list = (r['data'] as List?) ?? [];
      final names = list.map((e) => Map<String, dynamic>.from(e)['vaccineName']).join('、');
      _snack('OCR 识别（模拟）：$names，请确认后入库');
    } on ApiException {
      _snack('OCR 服务不可达，请手动录入');
    }
  }

  /// 导出 PDF：二次确认后携带令牌重发（11 安全）
  Future<void> _exportPdf(String petId) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (_) => AlertDialog(
        title: const Text('导出健康档案 PDF'),
        content: const Text('将导出档案全量与自查历史摘要。确认导出？'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('取消')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('确认导出')),
        ],
      ),
    );
    if (confirmed != true) return;
    try {
      final r1 = await ref.read(apiProvider).post('/api/v1/pets/$petId/export', {});
      final token = (r1['data'] as Map)['confirmToken'];
      final r2 = await ref.read(apiProvider).post('/api/v1/pets/$petId/export', {'confirmToken': token});
      final url = ((r2['data'] as Map)['url']).toString();
      _snack('已生成：${url.split('/').last}');
    } on ApiException {
      _snack('导出失败（服务端不可达）');
    }
  }

  void _snack(String msg) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
  }
}
  
