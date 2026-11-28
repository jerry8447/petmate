import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../core/theme.dart';
import '../models/models.dart';
import '../providers.dart';

/// 我的（原型 S5）：用户卡 + 宠物横排 + 完整度统计 + 功能列表 + 版本号
class ProfilePage extends ConsumerWidget {
  const ProfilePage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final pets = ref.watch(petsProvider).value ?? [];
    final checkins = ref.watch(checkinsProvider).value ?? [];
    final reminders = ref.watch(remindersProvider).value ?? [];
    final pet = ref.watch(activePetProvider);
    final pending = reminders.where((r) => !r.done).length;

    return Scaffold(
      appBar: AppBar(title: const Text('我的')),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(12, 4, 12, 20),
        children: [
          _userCard(),
          const SizedBox(height: 14),
          const Text('我的宠物',
              style: TextStyle(fontSize: 13.5, fontWeight: FontWeight.w700, color: kInk)),
          const SizedBox(height: 8),
          _petsRow(context, ref, pets),
          const SizedBox(height: 12),
          _statsCard(pet, checkins.length, pending),
          const SizedBox(height: 12),
          _menu(context),
          const SizedBox(height: 14),
          const Center(child: Text('宠博士 PetMate · V1.0.0',
              style: TextStyle(fontSize: 11, color: kFaint))),
        ],
      ),
    );
  }

  Widget _userCard() {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
          color: Colors.white, borderRadius: BorderRadius.circular(14),
          border: Border.all(color: kDivider)),
      child: Row(children: [
        ClipRRect(
          borderRadius: BorderRadius.circular(14),
          child: Image.asset('assets/images/avatar_user.png',
              width: 46, height: 46, fit: BoxFit.cover,
              errorBuilder: (_, __, ___) => Container(width: 46, height: 46,
                  color: kTileBg, alignment: Alignment.center,
                  child: const Icon(Icons.person, size: 26, color: kIconGray))),
        ),
        const SizedBox(width: 12),
        Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          const Text('糖糖家长',
              style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700, color: kInk)),
          const SizedBox(height: 3),
          const Text('138****6688', style: TextStyle(fontSize: 11.5, color: kSub)),
          const SizedBox(height: 5),
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
            decoration: BoxDecoration(color: kBadgeBg, borderRadius: BorderRadius.circular(8)),
            child: const Text('体验会员', style: TextStyle(fontSize: 10, color: kOrange)),
          ),
        ])),
        const Icon(Icons.chevron_right, size: 20, color: kIconGray),
      ]),
    );
  }

  Widget _petsRow(BuildContext context, WidgetRef ref, List<Pet> pets) {
    Widget tile(Pet p) {
      return GestureDetector(
        onTap: () => ref.read(activePetIdProvider.notifier).state = p.id,
        child: Container(
          width: 64,
          padding: const EdgeInsets.symmetric(vertical: 10),
          decoration: BoxDecoration(
              color: Colors.white, borderRadius: BorderRadius.circular(14),
              border: Border.all(color: kDivider)),
          child: Column(children: [
            ClipRRect(
              borderRadius: BorderRadius.circular(10),
              child: Image.asset('assets/images/${p.avatarAsset}.png',
                  width: 38, height: 38, fit: BoxFit.cover,
                  errorBuilder: (_, __, ___) => Container(width: 38, height: 38, color: kTileBg)),
            ),
            const SizedBox(height: 6),
            Text(p.nickname, style: const TextStyle(fontSize: 11, color: kInk)),
          ]),
        ),
      );
    }

    return Row(children: [
      for (final p in pets) ...[tile(p), const SizedBox(width: 10)],
      GestureDetector(
        onTap: () => context.push('/pets/new'),
        child: Container(
          width: 64,
          padding: const EdgeInsets.symmetric(vertical: 10),
          decoration: BoxDecoration(
              color: Colors.white, borderRadius: BorderRadius.circular(14),
              border: Border.all(color: kDivider)),
          child: Column(children: [
            Container(
              width: 38, height: 38,
              decoration: BoxDecoration(
                  color: kTileBg, borderRadius: BorderRadius.circular(10)),
              child: const Icon(Icons.add, size: 19, color: kIconGray),
            ),
            const SizedBox(height: 6),
            const Text('添加', style: TextStyle(fontSize: 11, color: kInk)),
          ]),
        ),
      ),
    ]);
  }

  Widget _statsCard(Pet? pet, int checkinDays, int pendingReminders) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
          color: Colors.white, borderRadius: BorderRadius.circular(14),
          border: Border.all(color: kDivider)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          const Text('健康档案完整度',
              style: TextStyle(fontSize: 13.5, fontWeight: FontWeight.w700, color: kInk)),
          const Spacer(),
          Text('${((pet?.completeness ?? 0) * 100).round()}%',
              style: const TextStyle(fontSize: 14, fontWeight: FontWeight.w800, color: kBrand)),
        ]),
        const SizedBox(height: 9),
        ClipRRect(
          borderRadius: BorderRadius.circular(3),
          child: LinearProgressIndicator(
            value: pet?.completeness ?? 0, minHeight: 6,
            backgroundColor: kTileBg, valueColor: const AlwaysStoppedAnimation(kBrand)),
        ),
        const SizedBox(height: 10),
        Row(mainAxisAlignment: MainAxisAlignment.spaceAround, children: [
          _stat('12', '自查记录'),
          _stat('$checkinDays', '打卡天数'),
          _stat('$pendingReminders', '待办提醒'),
        ]),
      ]),
    );
  }

  Widget _stat(String num, String label) {
    return Column(children: [
      Text(num, style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800, color: kInk)),
      const SizedBox(height: 2),
      Text(label, style: const TextStyle(fontSize: 10.5, color: kSub)),
    ]);
  }

  Widget _menu(BuildContext context) {
    final items = [
      ('宠物档案管理', Icons.folder_outlined, '/pets/manage'),
      ('提醒与打卡', Icons.alarm_outlined, '/reminders'),
      ('历史自查记录', Icons.history_outlined, '/history'),
      ('导出档案 PDF', Icons.picture_as_pdf_outlined, '/pets/manage'),
      ('设置与隐私', Icons.settings_outlined, '/settings'),
    ];
    return Container(
      decoration: BoxDecoration(
          color: Colors.white, borderRadius: BorderRadius.circular(14),
          border: Border.all(color: kDivider)),
      child: Column(children: [
        for (var i = 0; i < items.length; i++) ...[
          ListTile(
            onTap: () => context.push(items[i].$3),
            dense: true,
            leading: Icon(items[i].$2, size: 19, color: kBrand),
            title: Text(items[i].$1,
                style: const TextStyle(fontSize: 13.5, color: kInk, fontWeight: FontWeight.w500)),
            trailing: const Icon(Icons.chevron_right, size: 18, color: kIconGray),
          ),
          if (i < items.length - 1) const Divider(height: 1, indent: 46),
        ],
      ]),
    );
  }
}
  
