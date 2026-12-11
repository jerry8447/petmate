import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:url_launcher/url_launcher.dart';

import '../core/theme.dart';
import '../models/eco_models.dart';
import '../models/models.dart';
import '../providers.dart';

/// 购物（原型 S2）：搜索框 + 千人千面 banner + 分类 chips + 双列拼多多商品流
class MallPage extends ConsumerStatefulWidget {
  const MallPage({super.key});

  @override
  ConsumerState<MallPage> createState() => _MallPageState();
}

class _MallPageState extends ConsumerState<MallPage> {
  String _category = '推荐';
  final _categories = ['推荐', '主粮', '零食', '洗护', '玩具'];

  @override
  Widget build(BuildContext context) {
    final pet = ref.watch(activePetProvider);
    final productsAsync = ref.watch(productsProvider(_category));
    final list = productsAsync.value ?? const <Product>[];

    return Scaffold(
      appBar: AppBar(title: const Text('好物')),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(12, 4, 12, 16),
        children: [
          _search('搜索主粮、零食、洗护...'),
          const SizedBox(height: 10),
          _personalBanner(pet),
          const SizedBox(height: 12),
          Row(children: [
            for (final c in _categories)
              GestureDetector(
                onTap: () => setState(() => _category = c),
                child: Container(
                  margin: const EdgeInsets.only(right: 8),
                  padding: const EdgeInsets.symmetric(horizontal: 13, vertical: 7),
                  decoration: BoxDecoration(
                      color: _category == c ? kBrand : Colors.white,
                      borderRadius: BorderRadius.circular(9)),
                  child: Text(c, style: TextStyle(fontSize: 12.5,
                      color: _category == c ? Colors.white : kInk,
                      fontWeight: _category == c ? FontWeight.w600 : FontWeight.w400)),
                ),
              ),
          ]),
          const SizedBox(height: 12),
          list.isEmpty
              ? const Padding(
                  padding: EdgeInsets.all(32),
                  child: Center(
                      child: Text('该品类暂无匹配商品',
                          style: TextStyle(fontSize: 12.5, color: kFaint))),
                )
              : _grid(list),
        ],
      ),
    );
  }

  Widget _search(String hint) {
    return Container(
      height: 40,
      padding: const EdgeInsets.symmetric(horizontal: 12),
      decoration: BoxDecoration(
          color: Colors.white, borderRadius: BorderRadius.circular(20),
          border: Border.all(color: kDivider)),
      child: Row(children: [
        const Icon(Icons.search, size: 17, color: kIconGray),
        const SizedBox(width: 6),
        Text(hint, style: const TextStyle(fontSize: 12.5, color: kFaint)),
      ]),
    );
  }

  Widget _personalBanner(Pet? pet) {
    final name = pet?.nickname ?? '你的宠物';
    final profile = pet == null
        ? '先在「我的」中完成建档'
        : '基于档案：${pet.breed} · ${pet.ageText}${pet.sterilized ? ' · 已绝育' : ''}';
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
          color: kEviBg, borderRadius: BorderRadius.circular(14)),
      child: Row(children: [
        Container(
          width: 36, height: 36,
          decoration: BoxDecoration(color: kBrand, borderRadius: BorderRadius.circular(10)),
          child: const Icon(Icons.auto_awesome, size: 18, color: Colors.white),
        ),
        const SizedBox(width: 10),
        Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('为$name千人千面精选',
              style: const TextStyle(fontSize: 13.5, fontWeight: FontWeight.w700, color: kInk)),
          const SizedBox(height: 3),
          Text(profile, style: const TextStyle(fontSize: 11, color: kSub)),
        ])),
      ]),
    );
  }

  Widget _grid(List<Product> list) {
    return Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
      Expanded(child: Column(children: [for (var i = 0; i < list.length; i += 2) _card(list[i])])),
      const SizedBox(width: 10),
      Expanded(child: Column(children: [
        for (var i = 1; i < list.length; i += 2) _card(list[i]),
      ])),
    ]);
  }

  /// 买好物 → 拼多多 CPS 转链下单（7.2）：
  /// promote_click → 服务端转链（customParameters.uid=petId 归因）→ 跳转促链 → order_paid 埋点
  Future<void> _buy(Product p) async {
    track(ref, 'promote_click', page: 'mall',
        params: {'skuId': p.id, 'petId': ref.read(activePetIdProvider)});
    final res = await promoteProduct(ref, p);
    final url = (res['url'] ?? '') as String;
    if (url.isEmpty) return;
    if (mounted) {
      final mode = res['mode'] == 'pdd_cps' ? '拼多多 CPS 促链' : '拼多多搜索（演示降级）';
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(
          duration: const Duration(seconds: 2),
          content: Text('已按「${ref.read(activePetProvider)?.nickname ?? '宠物'}」归因跳转拼多多下单 · $mode',
              style: const TextStyle(fontSize: 12))));
    }
    track(ref, 'order_paid', page: 'mall',
        params: {'skuId': p.id, 'mode': res['mode'], 'petId': ref.read(activePetIdProvider)});
    await launchUrl(Uri.parse(url), mode: LaunchMode.externalApplication);
  }

  Widget _cardImage(Product p) {
    final fallback = Image.asset('assets/images/${p.imageAsset}.png',
        width: double.infinity, height: 118, fit: BoxFit.cover,
        errorBuilder: (_, __, ___) => Container(height: 118, color: kTileBg,
            alignment: Alignment.center,
            child: const Icon(Icons.inventory_2_outlined, color: kIconGray, size: 28)));
    if (p.imageUrl.isEmpty) return fallback;
    return Image.network(p.imageUrl,
        width: double.infinity, height: 118, fit: BoxFit.cover,
        errorBuilder: (_, __, ___) => fallback);
  }

  Widget _card(Product p) {
    return GestureDetector(
      onTap: () {
        track(ref, 'product_click', page: 'mall', params: {'skuId': p.id});
        context.push('/products/${p.id}');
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
              child: _cardImage(p),
            ),
            Positioned(
              left: 8, top: 8,
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
                decoration: BoxDecoration(color: Colors.white.withOpacity(0.92),
                    borderRadius: BorderRadius.circular(6)),
                child: Text(p.badge,
                    style: const TextStyle(fontSize: 9.5, color: kBrand, fontWeight: FontWeight.w600)),
              ),
            ),
          ]),
          Padding(
            padding: const EdgeInsets.all(9),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(p.title, maxLines: 1, overflow: TextOverflow.ellipsis,
                  style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600, color: kInk)),
              const SizedBox(height: 3),
              Text(p.spec, maxLines: 1, overflow: TextOverflow.ellipsis,
                  style: const TextStyle(fontSize: 10.5, color: kSub)),
              const SizedBox(height: 5),
              // 推荐理由（7.2 选品因子透传：基于宠物档案的匹配说明）
              Text(p.reason, maxLines: 2, overflow: TextOverflow.ellipsis,
                  style: const TextStyle(fontSize: 10, color: kBrand, height: 1.3)),
              const SizedBox(height: 5),
              Row(children: [
                Text(p.priceText,
                    style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w800, color: kInk)),
                const Spacer(),
                GestureDetector(
                  onTap: () => _buy(p),
                  child: Container(
                    width: 26, height: 26,
                    decoration: BoxDecoration(color: kBrand, borderRadius: BorderRadius.circular(8)),
                    child: const Icon(Icons.shopping_cart_outlined, size: 14, color: Colors.white),
                  ),
                ),
              ]),
            ]),
          ),
        ]),
      ),
    );
  }
}
  
