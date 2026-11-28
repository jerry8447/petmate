import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../core/theme.dart';
import '../models/conclusion.dart';

/// 结论卡片（6.5 渲染；6.4 免责声明不可折叠；8.1 三动作位）
class ConclusionCardView extends StatelessWidget {
  const ConclusionCardView({required this.card, super.key});
  final ConclusionCard card;

  @override
  Widget build(BuildContext context) {
    return Container(
      margin: const EdgeInsets.only(top: 10, bottom: 4),
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: kDivider),
      ),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        _header(),
        const SizedBox(height: 10),
        Text('可能的原因：${card.causes.join('或')}',
            style: const TextStyle(fontSize: 13.5, fontWeight: FontWeight.w700, color: kInk)),
        const SizedBox(height: 10),
        if (card.insufficient) _insufficient() else ...[
          _block('判断依据', card.evidences.join('；'), kEviBg, kBrand, Icons.search),
          const SizedBox(height: 8),
          _block('居家可做', card.homeCare.join('；'), kCareBg, kWarm, Icons.home_outlined),
          const SizedBox(height: 8),
          _block('就医红线信号', card.redLines.join('；'), kRedBg, kRed, Icons.warning_amber_rounded),
        ],
        const SizedBox(height: 10),
        _disclaimer(),
        const Divider(height: 18),
        _actions(context),
      ]),
    );
  }

  Widget _header() {
    final emergency = card.isEmergency;
    return Row(children: [
      Container(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
        decoration: BoxDecoration(
            color: emergency ? kRedBg : kBadgeBg, borderRadius: BorderRadius.circular(6)),
        child: Text(card.levelLabel,
            style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700,
                color: emergency ? kRed : kOrange)),
      ),
      const Spacer(),
      const Text('置信度', style: TextStyle(fontSize: 11, color: kSub)),
      const SizedBox(width: 4),
      Text(card.confidence >= 0.8 ? '高' : '中',
          style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w700, color: kGold)),
    ]);
  }

  Widget _block(String title, String body, Color bg, Color titleColor, IconData icon) {
    if (body.isEmpty) return const SizedBox.shrink();
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(9),
      decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(8)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Icon(icon, size: 13, color: titleColor),
          const SizedBox(width: 4),
          Text(title, style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700, color: titleColor)),
        ]),
        const SizedBox(height: 4),
        Text(body, style: const TextStyle(fontSize: 11.5, color: kSub, height: 1.45)),
      ]),
    );
  }

  Widget _insufficient() {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(9),
      decoration: BoxDecoration(color: kCareBg, borderRadius: BorderRadius.circular(8)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const Row(children: [
          Icon(Icons.help_outline, size: 13, color: kWarm),
          SizedBox(width: 4),
          Text('信息不足，暂不给出结论', style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700, color: kWarm)),
        ]),
        const SizedBox(height: 4),
        Text('还缺少：${card.missingInfo.join('、')}。建议补充后重试，或直接线下就诊。',
            style: const TextStyle(fontSize: 11.5, color: kSub, height: 1.45)),
      ]),
    );
  }

  /// 免责声明：强制携带、版本化管理、不可折叠（6.4 / 9.1）
  Widget _disclaimer() {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(8),
      decoration: BoxDecoration(color: kDisBg, borderRadius: BorderRadius.circular(8)),
      child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const Icon(Icons.verified_user_outlined, size: 13, color: kFaint),
        const SizedBox(width: 5),
        Expanded(
          child: Text('${card.disclaimer.text}（${card.disclaimer.version}）',
              style: const TextStyle(fontSize: 10.5, color: Color(0xFF8C8A86), height: 1.5)),
        ),
      ]),
    );
  }

  /// 三动作位（8.1：看经验 / 买好物 / 约服务）
  Widget _actions(BuildContext context) {
    Widget btn(String label, IconData icon, Color fg, Color bg, String route, VoidCallback onTap) {
      return Expanded(
        child: GestureDetector(
          onTap: onTap,
          child: Container(
            height: 34,
            decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(8)),
            child: Row(mainAxisAlignment: MainAxisAlignment.center, children: [
              Icon(icon, size: 14, color: fg),
              const SizedBox(width: 4),
              Text(label, style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: fg)),
            ]),
          ),
        ),
      );
    }

    return Row(children: [
      btn('看经验', Icons.menu_book_outlined, kBrand, kExpBg, '/discover',
          () => context.push('/discover')),
      const SizedBox(width: 8),
      btn('买好物', Icons.shopping_bag_outlined, kAmber, kBuyBg, '/mall',
          () => context.push('/mall')),
      const SizedBox(width: 8),
      btn('约服务', Icons.local_hospital_outlined, Colors.white, kBrand, '/service',
          () => context.push('/service')),
    ]);
  }
}
  
