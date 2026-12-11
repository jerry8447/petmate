import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:url_launcher/url_launcher.dart';

import '../core/theme.dart';
import '../models/eco_models.dart';
import '../providers.dart';

/// 拼多多商品详情（多多进宝 goods.detail + 宠物档案匹配理由）：
/// 点击商品卡进入；「去拼多多购买」触发 CPS 转链并跳转平台商品页。
class ProductDetailPage extends ConsumerStatefulWidget {
  const ProductDetailPage({required this.productId, super.key});
  final String productId;

  @override
  ConsumerState<ProductDetailPage> createState() => _ProductDetailPageState();
}

class _ProductDetailPageState extends ConsumerState<ProductDetailPage> {
  final _pageCtrl = PageController();
  int _page = 0;

  Future<void> _buy(Product p) async {
    track(ref, 'promote_click', page: 'product_detail',
        params: {'skuId': p.id, 'petId': ref.read(activePetIdProvider)});
    final res = await promoteProduct(ref, p);
    final url = (res['url'] ?? '') as String;
    if (url.isEmpty) return;
    final mode = res['mode'] == 'pdd_cps' ? '拼多多 CPS 促链' : '拼多多搜索（演示降级）';
    if (mounted) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(
          content: Text('已按「${ref.read(activePetProvider)?.nickname ?? '宠物'}」归因跳转 · $mode',
              style: const TextStyle(fontSize: 12))));
    }
    track(ref, 'order_paid', page: 'product_detail',
        params: {'skuId': p.id, 'mode': res['mode'], 'petId': ref.read(activePetIdProvider)});
    await launchUrl(Uri.parse(url), mode: LaunchMode.externalApplication);
  }

  Widget _image(String url, {double height = 280}) {
    final fallback = Container(
      height: height, color: kTileBg, alignment: Alignment.center,
      child: const Icon(Icons.inventory_2_outlined, color: kIconGray, size: 40));
    if (url.startsWith('assets/')) {
      return Image.asset(url, height: height, width: double.infinity,
          fit: BoxFit.cover, errorBuilder: (_, __, ___) => fallback);
    }
    if (url.isEmpty) return fallback;
    return Image.network(url, height: height, width: double.infinity,
        fit: BoxFit.cover, errorBuilder: (_, __, ___) => fallback);
  }

  @override
  Widget build(BuildContext context) {
    final async = ref.watch(productDetailProvider(widget.productId));

    return Scaffold(
      backgroundColor: kBg,
      appBar: AppBar(title: const Text('商品详情'), leading: IconButton(
        icon: const Icon(Icons.arrow_back), onPressed: () => context.pop())),
      bottomNavigationBar: async.when(
        data: (p) => SafeArea(
          child: Container(
            padding: const EdgeInsets.fromLTRB(12, 8, 12, 8),
            decoration: const BoxDecoration(color: Colors.white,
                boxShadow: [BoxShadow(color: Color(0x12000000), blurRadius: 8, offset: Offset(0, -2))]),
            child: Row(children: [
              const Icon(Icons.storefront_outlined, size: 18, color: kBrand),
              const SizedBox(width: 6),
              Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                Text('拼多多 · ${p.mallName}',
                    style: const TextStyle(fontSize: 10.5, color: kSub)),
                Text(p.priceText,
                    style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w800, color: kRed)),
              ]),
              const Spacer(),
              FilledButton(
                style: FilledButton.styleFrom(
                    backgroundColor: kBrand, minimumSize: const Size(150, 44),
                    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12))),
                onPressed: () => _buy(p),
                child: const Text('去拼多多购买', style: TextStyle(fontSize: 14)),
              ),
            ]),
          ),
        ),
        loading: () => const SizedBox(height: 60),
        error: (_, __) => const SizedBox(height: 60),
      ),
      body: async.when(
        loading: () => const Center(child: CircularProgressIndicator(color: kBrand)),
        error: (e, _) => Center(child: Text('加载失败：$e', style: const TextStyle(color: kSub))),
        data: (p) {
          final gallery = p.gallery.isEmpty
              ? (p.imageUrl.isEmpty ? <String>[] : [p.imageUrl]) : p.gallery;
          return ListView(
            padding: const EdgeInsets.fromLTRB(12, 8, 12, 90),
            children: [
              // 主图轮播
              Container(
                height: 280,
                decoration: BoxDecoration(color: Colors.white,
                    borderRadius: BorderRadius.circular(14), border: Border.all(color: kDivider)),
                clipBehavior: Clip.antiAlias,
                child: gallery.isEmpty
                    ? _image(p.imageAsset)
                    : Stack(children: [
                        PageView.builder(
                          controller: _pageCtrl,
                          onPageChanged: (i) => setState(() => _page = i),
                          itemCount: gallery.length,
                          itemBuilder: (_, i) => _image(gallery[i]),
                        ),
                        Positioned(
                          right: 10, bottom: 10,
                          child: Container(
                            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                            decoration: BoxDecoration(color: Colors.black54,
                                borderRadius: BorderRadius.circular(10)),
                            child: Text('${_page + 1}/${gallery.length}',
                                style: const TextStyle(fontSize: 10.5, color: Colors.white)),
                          ),
                        ),
                      ]),
              ),
              const SizedBox(height: 12),
              _infoCard(p),
              const SizedBox(height: 10),
              _reasonCard(p),
              const SizedBox(height: 10),
              _descCard(p),
              if (gallery.length > 1) ...[
                const SizedBox(height: 10),
                _galleryCard(gallery),
              ],
              const SizedBox(height: 12),
              const Text('本商品由拼多多商家发货，价格与库存以平台实时页面为准。',
                  style: TextStyle(fontSize: 10.5, color: kFaint)),
            ],
          );
        },
      ),
    );
  }

  Widget _infoCard(Product p) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(14),
          border: Border.all(color: kDivider)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
            decoration: BoxDecoration(color: kBadgeBg, borderRadius: BorderRadius.circular(6)),
            child: const Text('拼多多', style: TextStyle(fontSize: 10, color: kOrange, fontWeight: FontWeight.w700)),
          ),
          const SizedBox(width: 6),
          Text(p.badge, style: const TextStyle(fontSize: 10.5, color: kBrand)),
        ]),
        const SizedBox(height: 8),
        Text(p.title, style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w700,
            color: kInk, height: 1.4)),
        const SizedBox(height: 8),
        Row(crossAxisAlignment: CrossAxisAlignment.baseline,
            textBaseline: TextBaseline.alphabetic, children: [
          Text(p.priceText, style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w800, color: kRed)),
          if (p.couponDiscount > 0) ...[
            const SizedBox(width: 8),
            Text('券减¥${p.couponDiscount.toStringAsFixed(0)}',
                style: const TextStyle(fontSize: 11.5, color: kOrange)),
          ],
        ]),
        const SizedBox(height: 6),
        Row(children: [
          const Icon(Icons.local_offer_outlined, size: 13, color: kOrange),
          const SizedBox(width: 4),
          Text(p.spec.isEmpty ? p.mallName : p.spec,
              style: const TextStyle(fontSize: 11, color: kSub)),
        ]),
        const SizedBox(height: 5),
        Row(children: [
          const Icon(Icons.storefront_outlined, size: 13, color: kSub),
          const SizedBox(width: 4),
          Text('${p.mallName}   ${p.salesTip}',
              style: const TextStyle(fontSize: 11, color: kSub)),
        ]),
      ]),
    );
  }

  Widget _reasonCard(Product p) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(color: kEviBg, borderRadius: BorderRadius.circular(14),
          border: Border.all(color: kBrand.withValues(alpha: 0.2))),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const Row(children: [
          Icon(Icons.auto_awesome, size: 14, color: kBrand),
          SizedBox(width: 5),
          Text('为什么推荐给你', style: TextStyle(fontSize: 12.5,
              fontWeight: FontWeight.w700, color: kBrand)),
        ]),
        const SizedBox(height: 5),
        Text(p.reason, style: const TextStyle(fontSize: 11.5, color: kSub, height: 1.5)),
      ]),
    );
  }

  Widget _descCard(Product p) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(14),
          border: Border.all(color: kDivider)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const Text('商品明细', style: TextStyle(fontSize: 13.5,
            fontWeight: FontWeight.w700, color: kInk)),
        const SizedBox(height: 8),
        Text(p.desc.isEmpty ? '点击「去拼多多购买」查看平台完整商品详情。' : p.desc,
            style: const TextStyle(fontSize: 12, color: kSub, height: 1.6)),
      ]),
    );
  }

  Widget _galleryCard(List<String> gallery) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(color: Colors.white, borderRadius: BorderRadius.circular(14),
          border: Border.all(color: kDivider)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const Text('商品图集', style: TextStyle(fontSize: 13.5,
            fontWeight: FontWeight.w700, color: kInk)),
        const SizedBox(height: 8),
        GridView.builder(
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
              crossAxisCount: 3, mainAxisSpacing: 6, crossAxisSpacing: 6),
          itemCount: gallery.length,
          itemBuilder: (_, i) => ClipRRect(
            borderRadius: BorderRadius.circular(8),
            child: _image(gallery[i], height: 90),
          ),
        ),
      ]),
    );
  }
}
