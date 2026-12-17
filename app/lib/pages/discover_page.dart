import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:url_launcher/url_launcher.dart';

import '../core/theme.dart';
import '../models/eco_models.dart';
import '../providers.dart';

/// 经验（原型 S4）：搜索 + 四维筛选 chips + 排序 tabs + 双列内容卡（小红书接入）
class DiscoverPage extends ConsumerStatefulWidget {
  const DiscoverPage({super.key});

  @override
  ConsumerState<DiscoverPage> createState() => _DiscoverPageState();
}

class _DiscoverPageState extends ConsumerState<DiscoverPage> {
  String _tab = '推荐';
  String _filter = '';
  final _tabs = ['推荐', '最新', '关注', '同城'];
  final _filters = ['品种', '症状', '生命周期', '同城'];

  @override
  Widget build(BuildContext context) {
    final contents = ref.watch(contentsProvider(_tab)).value ?? [];
    final list = _filter.isEmpty
        ? contents
        : contents.where((c) => c.tags.any((t) => t.contains(_filter) || _filter.contains(t))).toList();

    return Scaffold(
      appBar: AppBar(title: const Text('经验')),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(12, 4, 12, 16),
        children: [
          Container(
            height: 40,
            padding: const EdgeInsets.symmetric(horizontal: 12),
            decoration: BoxDecoration(
                color: Colors.white, borderRadius: BorderRadius.circular(20),
                border: Border.all(color: kDivider)),
            child: const Row(children: [
              Icon(Icons.search, size: 17, color: kIconGray),
              SizedBox(width: 6),
              Text('搜索养宠经验、症状护理...', style: TextStyle(fontSize: 12.5, color: kFaint)),
            ]),
          ),
          const SizedBox(height: 10),
          Row(children: [
            for (final f in _filters)
              GestureDetector(
                onTap: () => setState(() => _filter = _filter == f ? '' : f),
                child: Container(
                  margin: const EdgeInsets.only(right: 8),
                  padding: const EdgeInsets.symmetric(horizontal: 13, vertical: 7),
                  decoration: BoxDecoration(
                      color: _filter == f ? kBadgeBg : Colors.white,
                      borderRadius: BorderRadius.circular(9),
                      border: Border.all(color: _filter == f ? kOrange : kDivider)),
                  child: Row(children: [
                    Text(f, style: TextStyle(fontSize: 12.5,
                        color: _filter == f ? kOrange : kInk)),
                    const SizedBox(width: 3),
                    Icon(Icons.keyboard_arrow_down, size: 13,
                        color: _filter == f ? kOrange : kIconGray),
                  ]),
                ),
              ),
          ]),
          const SizedBox(height: 10),
          Row(children: [
            for (final t in _tabs)
              GestureDetector(
                onTap: () => setState(() => _tab = t),
                child: Padding(
                  padding: const EdgeInsets.only(right: 18),
                  child: Column(children: [
                    Text(t, style: TextStyle(fontSize: 13,
                        color: _tab == t ? kInk : kSub,
                        fontWeight: _tab == t ? FontWeight.w700 : FontWeight.w400)),
                    const SizedBox(height: 3),
                    Container(height: 2.5, width: 16,
                        decoration: BoxDecoration(
                            color: _tab == t ? kBrand : Colors.transparent,
                            borderRadius: BorderRadius.circular(2))),
                  ]),
                ),
              ),
          ]),
          const SizedBox(height: 12),
          _waterfall(list),
        ],
      ),
    );
  }

  Widget _waterfall(List<ContentItem> list) {
    return Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
      Expanded(child: Column(children: [for (var i = 0; i < list.length; i += 2) _card(list[i])])),
      const SizedBox(width: 10),
      Expanded(child: Column(children: [
        for (var i = 1; i < list.length; i += 2) _card(list[i]),
      ])),
    ]);
  }

  Widget _cover(ContentItem c) {
    final fallback = Image.asset('assets/images/${c.imageAsset}.png',
        width: double.infinity, height: 108, fit: BoxFit.cover,
        errorBuilder: (_, __, ___) => Container(height: 108, color: kTileBg));
    if (c.coverUrl.isEmpty) return fallback;
    return Image.network(c.coverUrl,
        width: double.infinity, height: 108, fit: BoxFit.cover,
        errorBuilder: (_, __, ___) => fallback);
  }

  Widget _card(ContentItem c) {
    return GestureDetector(
      onTap: () async {
        track(ref, 'content_click', page: 'discover',
            params: {'contentId': c.id, 'petId': ref.read(activePetIdProvider)});
        final url = c.videoUrl.isNotEmpty ? c.videoUrl : c.noteUrl;
        if (url.isNotEmpty) {
          await launchUrl(Uri.parse(url), mode: LaunchMode.externalApplication);
        }
      },
      child: Container(
        margin: const EdgeInsets.only(bottom: 10),
        decoration: BoxDecoration(
            color: Colors.white, borderRadius: BorderRadius.circular(14),
            border: Border.all(color: kDivider)),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Stack(children: [
            ClipRRect(
              borderRadius: const BorderRadius.vertical(top: Radius.circular(14)),
              child: _cover(c),
            ),
            Positioned(
              left: 8, top: 8,
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
                decoration: BoxDecoration(color: Colors.white.withOpacity(0.92),
                    borderRadius: BorderRadius.circular(6)),
                child: Text(c.badge,
                    style: const TextStyle(fontSize: 9.5, color: kBrand, fontWeight: FontWeight.w600)),
              ),
            ),
            if (c.isVideo)
              const Positioned(
                right: 8, bottom: 8,
                child: Icon(Icons.play_circle_fill, size: 24, color: Colors.white70),
              ),
          ]),
          Padding(
            padding: const EdgeInsets.all(9),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(c.title, maxLines: 2, overflow: TextOverflow.ellipsis,
                  style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600,
                      color: kInk, height: 1.35)),
              const SizedBox(height: 6),
              Wrap(spacing: 4, runSpacing: 4, children: [
                for (final t in c.tags.take(2))
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                    decoration: BoxDecoration(color: kTileBg, borderRadius: BorderRadius.circular(5)),
                    child: Text(t, style: const TextStyle(fontSize: 9.5, color: kSub)),
                  ),
              ]),
              const SizedBox(height: 7),
              Row(children: [
                Expanded(child: Text(c.author, maxLines: 1, overflow: TextOverflow.ellipsis,
                    style: const TextStyle(fontSize: 10.5, color: kSub))),
                const Icon(Icons.favorite_border, size: 11, color: kIconGray),
                const SizedBox(width: 2),
                Text(c.likesText, style: const TextStyle(fontSize: 10.5, color: kSub)),
              ]),
            ]),
          ),
        ]),
      ),
    );
  }
}
  
