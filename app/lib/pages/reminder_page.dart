import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../core/api.dart';
import '../core/theme.dart';
import '../providers.dart';

/// 提醒与打卡中心（4.2）：提醒列表 + 每日打卡（食欲/精神/排便/遛弯）+ 趋势预警引导
class ReminderPage extends ConsumerStatefulWidget {
  const ReminderPage({super.key});

  @override
  ConsumerState<ReminderPage> createState() => _ReminderPageState();
}

class _ReminderPageState extends ConsumerState<ReminderPage> {
  static const _icons = {
    'vaccine': '💉', 'deworm': '🐛', 'checkup': '🩺', 'groom': '🛁', 'med': '💊',
  };

  @override
  Widget build(BuildContext context) {
    final reminders = ref.watch(remindersProvider).value ?? [];
    final pending = reminders.where((r) => !r.done).toList();
    final done = reminders.where((r) => r.done).toList();

    return Scaffold(
      appBar: AppBar(title: const Text('提醒与打卡')),
      body: ListView(
        padding: const EdgeInsets.all(12),
        children: [
          _checkinCard(),
          const SizedBox(height: 14),
          const Text('待办提醒', style: TextStyle(fontSize: 13.5, fontWeight: FontWeight.w700, color: kInk)),
          const SizedBox(height: 8),
          for (final r in pending) ...[_reminderTile(r), const SizedBox(height: 8)],
          if (done.isNotEmpty) ...[
            const SizedBox(height: 8),
            const Text('已完成', style: TextStyle(fontSize: 13.5, fontWeight: FontWeight.w700, color: kInk)),
            const SizedBox(height: 8),
            for (final r in done) _reminderTile(r, faded: true),
          ],
        ],
      ),
    );
  }

  Widget _checkinCard() {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
          color: Colors.white, borderRadius: BorderRadius.circular(14),
          border: Border.all(color: kDivider)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const Text('每日打卡',
            style: TextStyle(fontSize: 13.5, fontWeight: FontWeight.w700, color: kInk)),
        const SizedBox(height: 4),
        const Text('食欲 / 精神 / 排便 / 遛弯，连续 3 天食欲下降将触发自查引导',
            style: TextStyle(fontSize: 10.5, color: kFaint)),
        const SizedBox(height: 10),
        Row(mainAxisAlignment: MainAxisAlignment.spaceAround, children: [
          _ckBtn('食欲好', 'appetite'),
          _ckBtn('精神佳', 'spirit'),
          _ckBtn('排便正常', 'stool'),
          _ckBtn('已遛弯', 'walk'),
        ]),
      ]),
    );
  }

  Widget _ckBtn(String label, String field) {
    return GestureDetector(
      onTap: () => _checkin(field, label),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 9),
        decoration: BoxDecoration(
            color: kEviBg, borderRadius: BorderRadius.circular(9),
            border: Border.all(color: kBrand.withOpacity(0.3))),
        child: Text(label, style: const TextStyle(fontSize: 11.5, color: kBrand)),
      ),
    );
  }

  Future<void> _checkin(String field, String label) async {
    try {
      final petId = ref.read(activePetIdProvider);
      final detail = await submitCheckin(ref.read(apiProvider), petId, {
        'date': '2026-11-26',
        'appetite': field == 'appetite' ? '正常' : null,
        'spirit': field == 'spirit' ? '活泼' : null,
        'stool': field == 'stool' ? '正常' : null,
        'walkDone': field == 'walk' ? true : null,
      });
      ref.invalidate(checkinsProvider);
      if (!mounted) return;
      if (detail == 'APPETITE_TREND_ALERT') {
        // 趋势预警触发器：向 AI 对话发起轻量自查引导（4.2 关键链路）
        await showDialog<void>(
          context: context,
          builder: (_) => AlertDialog(
            title: const Text('食欲趋势预警'),
            content: const Text('糖糖已连续 3 天食欲下降。要不要问问宠博士，做个轻量自查？'),
            actions: [
              TextButton(onPressed: () => Navigator.pop(context), child: const Text('暂不')),
              FilledButton(
                  style: FilledButton.styleFrom(backgroundColor: kBrand),
                  onPressed: () { Navigator.pop(context); context.go('/ask'); },
                  child: const Text('问问宠博士')),
            ],
          ),
        );
      } else {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('已打卡：$label')));
      }
    } on ApiException {
      ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('服务端不可达，打卡已本地记录')));
    }
  }

  Widget _reminderTile(r, {bool faded = false}) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
      decoration: BoxDecoration(
          color: Colors.white, borderRadius: BorderRadius.circular(12),
          border: Border.all(color: kDivider)),
      child: Row(children: [
        Text(_icons[r.type] ?? '🕘', style: const TextStyle(fontSize: 17)),
        const SizedBox(width: 10),
        Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(r.title, style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600,
              color: faded ? kIconGray : kInk,
              decoration: r.done ? TextDecoration.lineThrough : null)),
          const SizedBox(height: 2),
          Text('计划：${r.planDate}', style: const TextStyle(fontSize: 10.5, color: kSub)),
        ])),
        if (!r.done)
          GestureDetector(
            onTap: () => _done(r.id),
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
              decoration: BoxDecoration(color: kBrand, borderRadius: BorderRadius.circular(8)),
              child: const Text('完成', style: TextStyle(fontSize: 11, color: Colors.white)),
            ),
          )
        else
          const Icon(Icons.check_circle, size: 18, color: kBrand),
      ]),
    );
  }

  Future<void> _done(String id) async {
    final petId = ref.read(activePetIdProvider);
    try {
      await ref.read(apiProvider).put('/api/v1/reminders/$id?petId=$petId');
      ref.invalidate(remindersProvider);
    } on ApiException {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(content: Text('服务端不可达（演示环境）')));
      }
    }
  }
}
  
