import 'package:flutter/material.dart';

import '../core/theme.dart';

/// 历史自查记录（P1）：按宠物归档的历史问答回溯（MVP 演示数据）
class HistoryPage extends StatelessWidget {
  const HistoryPage({super.key});

  static const _records = [
    ('2026-11-26', '耳道 · 甩头抓挠', 2, '外耳炎或耳螨', '建议 3 天内线下检查（置信度 中）'),
    ('2026-11-10', '消化道 · 软便', 1, '换粮应激', '居家观察 24-48h（置信度 高）'),
    ('2026-10-28', '皮肤 · 瘙痒掉毛', 2, '过敏性皮炎可能', '建议预约皮肤检查（置信度 中）'),
  ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('历史自查记录')),
      body: ListView(
        padding: const EdgeInsets.all(12),
        children: [
          for (final r in _records) ...[_card(r), const SizedBox(height: 10)],
        ],
      ),
    );
  }

  Widget _card((String, String, int, String, String) r) {
    final level = r.$3;
    final color = level == 3 ? kRed : level == 2 ? kOrange : kBrand;
    final bg = level == 3 ? kRedBg : level == 2 ? kBadgeBg : kEviBg;
    final label = level == 3 ? 'L3 立即就医' : level == 2 ? 'L2 建议就诊' : 'L1 居家观察';
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
          color: Colors.white, borderRadius: BorderRadius.circular(14),
          border: Border.all(color: kDivider)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Text(r.$1, style: const TextStyle(fontSize: 11.5, color: kSub)),
          const SizedBox(width: 8),
          Text(r.$2, style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: kInk)),
          const Spacer(),
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
            decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(6)),
            child: Text(label, style: TextStyle(fontSize: 10.5, fontWeight: FontWeight.w600, color: color)),
          ),
        ]),
        const SizedBox(height: 7),
        Text('结论：${r.$4}', style: const TextStyle(fontSize: 12, color: kInk)),
        const SizedBox(height: 3),
        Text(r.$5, style: const TextStyle(fontSize: 11, color: kSub)),
      ]),
    );
  }
}
  
