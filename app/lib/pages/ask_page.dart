import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../ai_controller.dart';
import '../core/theme.dart';
import '../models/models.dart';
import '../providers.dart';
import '../widgets/conclusion_card.dart';

/// 问问（默认首页，原型 S1）：问候 + 宠物状态卡/今日待办 + 对话流 + 结论卡 + 输入栏
class AskPage extends ConsumerStatefulWidget {
  const AskPage({super.key});

  @override
  ConsumerState<AskPage> createState() => _AskPageState();
}

class _AskPageState extends ConsumerState<AskPage> {
  final _ctrl = TextEditingController();

  void _send(String text) {
    final pet = ref.read(activePetProvider);
    ref.read(aiControllerProvider.notifier).send(pet, text);
    _ctrl.clear();
    if (ref.read(aiControllerProvider).sessionId != null) {
      track(ref, 'ai_followup_round', page: 'ask');
    }
  }

  @override
  Widget build(BuildContext context) {
    final ai = ref.watch(aiControllerProvider);
    final pet = ref.watch(activePetProvider);
    final degraded = ref.watch(degradedProvider);
    final reminders = ref.watch(remindersProvider).value ?? [];

    return Scaffold(
      body: SafeArea(
        bottom: false,
        child: Column(children: [
          _header(pet, reminders),
          if (degraded)
            Container(
              width: double.infinity,
              color: kBadgeBg,
              padding: const EdgeInsets.symmetric(vertical: 4),
              child: const Text('服务端不可达，已切换本地演示数据（可降级）',
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 11, color: kOrange)),
            ),
          Expanded(
            child: ListView.builder(
              padding: const EdgeInsets.fromLTRB(12, 8, 12, 8),
              itemCount: ai.messages.length,
              itemBuilder: (_, i) => _msg(ai.messages[i], i == 0 ? pet : null),
            ),
          ),
          _inputBar(ai),
        ]),
      ),
    );
  }

  /* ---------------- 顶部：问候 + 宠物卡 ---------------- */

  Widget _header(Pet? pet, List<Reminder> reminders) {
    final pending = reminders.where((r) => r.petId == (pet?.id ?? '') && !r.done).length;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 10, 16, 8),
      child: Column(children: [
        Row(children: [
          Text('Hi，${pet?.nickname ?? ''}家长',
              style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w700, color: kInk)),
          const Spacer(),
          GestureDetector(
            onTap: () => context.push('/reminders'),
            child: const Icon(Icons.notifications_none, size: 22, color: kInk),
          ),
        ]),
        const SizedBox(height: 8),
        _petCard(pet, pending),
      ]),
    );
  }

  Widget _petCard(Pet? pet, int pending) {
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: kDivider),
      ),
      child: Column(children: [
        Row(children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(10),
            child: Image.asset('assets/images/${pet?.avatarAsset ?? 'avatar_cat'}.png',
                width: 42, height: 42, fit: BoxFit.cover,
                errorBuilder: (_, __, ___) => Container(width: 42, height: 42,
                    color: kTileBg, alignment: Alignment.center,
                    child: Text(pet?.species == '犬' ? '🐶' : '🐱', style: const TextStyle(fontSize: 20)))),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(pet?.nickname ?? '还没有宠物',
                  style: const TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: kInk)),
              if (pet != null)
                Text('${pet.breed} · ${pet.ageText} · ${pet.sterilized ? '已绝育' : '未绝育'}',
                    style: const TextStyle(fontSize: 11, color: kSub)),
            ]),
          ),
          const Icon(Icons.chevron_right, size: 18, color: kIconGray),
        ]),
        const Divider(height: 18),
        GestureDetector(
          onTap: () => context.push('/reminders'),
          child: Row(children: [
            const Icon(Icons.check_circle_outline, size: 15, color: kGold),
            const SizedBox(width: 5),
            const Text('今日待办', style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600, color: kInk)),
            const SizedBox(width: 6),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
              decoration: BoxDecoration(color: kBadgeBg, borderRadius: BorderRadius.circular(10)),
              child: Text('$pending 项', style: const TextStyle(fontSize: 10.5, color: kOrange)),
            ),
            const Spacer(),
            const Text('查看全部', style: TextStyle(fontSize: 11.5, color: kBrand)),
          ]),
        ),
      ]),
    );
  }

  /* ---------------- 消息气泡 ---------------- */

  Widget _msg(AiMsg m, Pet? pet) {
    if (m.role == 'user') {
      return Align(
        alignment: Alignment.centerRight,
        child: Container(
          margin: const EdgeInsets.only(top: 10, left: 56),
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 9),
          decoration: BoxDecoration(
              color: kBrand, borderRadius: BorderRadius.circular(12)),
          child: Text(m.text,
              style: const TextStyle(fontSize: 13, color: Colors.white, height: 1.45)),
        ),
      );
    }
    return Container(
      margin: const EdgeInsets.only(top: 10, right: 24),
      child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Container(
          width: 30, height: 30,
          decoration: BoxDecoration(color: kBrand, borderRadius: BorderRadius.circular(9)),
          alignment: Alignment.center,
          child: const Icon(Icons.smart_toy_outlined, size: 17, color: Colors.white),
        ),
        const SizedBox(width: 8),
        Expanded(
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            if (m.isWelcome)
              const Text('宠博士 AI',
                  style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700, color: kBrand)),
            Container(
              width: double.infinity,
              padding: const EdgeInsets.all(10),
              decoration: BoxDecoration(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(color: kDivider)),
              child: Text(m.text,
                  style: const TextStyle(fontSize: 13, color: kInk, height: 1.5)),
            ),
            if (m.card != null) ConclusionCardView(card: m.card!),
            if (m.isWelcome) _quickChips(),
          ]),
        ),
      ]),
    );
  }

  /// 快捷回复（降低演示输入成本；正式采集仍走自由输入）
  static const _quick = [
    '糖糖这两天老是甩头、抓耳朵，还有点异味',
    '已经 2-3 天了',
    '没有其他伴随症状',
    '感觉中等严重',
  ];

  Widget _quickChips() {
    final ai = ref.watch(aiControllerProvider);
    if (ai.messages.length > 1 || ai.busy) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: 8),
      child: Wrap(
        spacing: 6, runSpacing: 6,
        children: [
          for (final q in _quick.take(1))
            GestureDetector(
              onTap: () => _send(q),
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                decoration: BoxDecoration(
                    color: Colors.white,
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(color: kBrand.withOpacity(0.4))),
                child: Text(q, style: const TextStyle(fontSize: 11.5, color: kBrand)),
              ),
            ),
        ],
      ),
    );
  }

  /* ---------------- 输入栏 ---------------- */

  Widget _inputBar(AiState ai) {
    return Container(
      color: kBg,
      padding: const EdgeInsets.fromLTRB(12, 6, 12, 10),
      child: Row(children: [
        const Icon(Icons.mic_none, size: 22, color: kSub),
        const SizedBox(width: 8),
        Expanded(
          child: Container(
            padding: const EdgeInsets.symmetric(horizontal: 12),
            decoration: BoxDecoration(
                color: Colors.white,
                borderRadius: BorderRadius.circular(22),
                border: Border.all(color: kDivider)),
            child: TextField(
              controller: _ctrl,
              enabled: !ai.emergencyLock,
              onSubmitted: ai.emergencyLock ? null : _send,
              style: const TextStyle(fontSize: 13, color: kInk),
              decoration: InputDecoration(
                hintText: ai.emergencyLock ? '急症场景已锁定输入，请尽快就医' : '问问宠博士...',
                hintStyle: const TextStyle(fontSize: 12.5, color: kFaint),
                border: InputBorder.none,
                isDense: true,
                contentPadding: const EdgeInsets.symmetric(vertical: 10),
              ),
            ),
          ),
        ),
        const SizedBox(width: 8),
        GestureDetector(
          onTap: ai.emergencyLock ? null : () => _send(_ctrl.text),
          child: Container(
            width: 38, height: 38,
            decoration: BoxDecoration(
                color: ai.emergencyLock ? kIconGray : kBrand,
                borderRadius: BorderRadius.circular(13)),
            child: const Icon(Icons.arrow_upward, size: 19, color: Colors.white),
          ),
        ),
      ]),
    );
  }
}
  
