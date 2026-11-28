import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../core/theme.dart';
import '../models/eco_models.dart';
import '../providers.dart';

/// 服务（原型 S3）：定位 + 搜索 + 类目圆标 + 排序 + 门店卡片（资质已验/立即预约）
class ServicePage extends ConsumerStatefulWidget {
  const ServicePage({super.key});

  @override
  ConsumerState<ServicePage> createState() => _ServicePageState();
}

class _ServicePageState extends ConsumerState<ServicePage> {
  String _sort = 'distance';
  String _category = '全部';
  final _categories = ['全部', '宠物医院', '洗护美容', '疫苗驱虫', '寄养'];

  @override
  Widget build(BuildContext context) {
    final stores = ref.watch(storesProvider).value ?? [];
    var list = stores
        .where((s) => _category == '全部' || s.category == _category)
        .toList();
    list.sort((a, b) => switch (_sort) {
          'rating' => b.rating.compareTo(a.rating),
          'price' => a.priceFrom.compareTo(b.priceFrom),
          _ => a.distanceKm.compareTo(b.distanceKm),
        });

    return Scaffold(
      appBar: AppBar(
        title: const Text('服务'),
        actions: [
          const Icon(Icons.place_outlined, size: 16, color: kSub),
          const SizedBox(width: 2),
          const Padding(
            padding: EdgeInsets.only(right: 16),
            child: Text('上海·徐汇', style: TextStyle(fontSize: 12.5, color: kInk)),
          ),
        ],
      ),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(12, 4, 12, 16),
        children: [
          _search(),
          const SizedBox(height: 14),
          Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
            for (final c in _categories.skip(1)) _categoryIcon(c),
          ]),
          const SizedBox(height: 14),
          Row(children: [
            const Text('附近门店',
                style: TextStyle(fontSize: 14.5, fontWeight: FontWeight.w700, color: kInk)),
            const Spacer(),
            _sortChip('距离', 'distance'),
            _sortChip('评分', 'rating'),
            _sortChip('价格', 'price'),
          ]),
          const SizedBox(height: 10),
          for (final s in list) _storeCard(s),
        ],
      ),
    );
  }

  Widget _search() {
    return Container(
      height: 40,
      padding: const EdgeInsets.symmetric(horizontal: 12),
      decoration: BoxDecoration(
          color: Colors.white, borderRadius: BorderRadius.circular(20),
          border: Border.all(color: kDivider)),
      child: const Row(children: [
        Icon(Icons.search, size: 17, color: kIconGray),
        SizedBox(width: 6),
        Text('搜索医院、洗护、门店...', style: TextStyle(fontSize: 12.5, color: kFaint)),
      ]),
    );
  }

  Widget _categoryIcon(String name) {
    const icons = {
      '宠物医院': Icons.local_hospital_outlined,
      '洗护美容': Icons.content_cut_outlined,
      '疫苗驱虫': Icons.vaccines_outlined,
      '寄养': Icons.home_outlined,
    };
    final active = _category == name;
    return GestureDetector(
      onTap: () => setState(() => _category = name),
      child: Column(children: [
        Container(
          width: 46, height: 46,
          decoration: BoxDecoration(
              color: active ? kBrand : kTileBg, borderRadius: BorderRadius.circular(15)),
          child: Icon(icons[name] ?? Icons.circle_outlined, size: 21,
              color: active ? Colors.white : kBrand),
        ),
        const SizedBox(height: 5),
        Text(name, style: TextStyle(fontSize: 10.5,
            color: active ? kBrand : kInk, fontWeight: active ? FontWeight.w600 : FontWeight.w400)),
      ]),
    );
  }

  Widget _sortChip(String label, String key) {
    final active = _sort == key;
    return GestureDetector(
      onTap: () => setState(() => _sort = key),
      child: Container(
        margin: const EdgeInsets.only(left: 6),
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
        decoration: BoxDecoration(
            color: active ? kBrand : Colors.white,
            borderRadius: BorderRadius.circular(6)),
        child: Text(label, style: TextStyle(fontSize: 10.5,
            color: active ? Colors.white : kSub)),
      ),
    );
  }

  Widget _storeCard(Store s) {
    return GestureDetector(
      onTap: () => track(ref, 'service_click', page: 'service', params: {'poiId': s.id}),
      child: Container(
        margin: const EdgeInsets.only(bottom: 10),
        padding: const EdgeInsets.all(10),
        decoration: BoxDecoration(
            color: Colors.white, borderRadius: BorderRadius.circular(14),
            border: Border.all(color: kDivider)),
        child: Row(children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(10),
            child: Image.asset('assets/images/${s.imageAsset}.png',
                width: 64, height: 64, fit: BoxFit.cover,
                errorBuilder: (_, __, ___) => Container(width: 64, height: 64, color: kTileBg)),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Row(children: [
                Expanded(child: Text(s.name, maxLines: 1, overflow: TextOverflow.ellipsis,
                    style: const TextStyle(fontSize: 13.5, fontWeight: FontWeight.w700, color: kInk))),
                if (s.licenseVerified)
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                    decoration: BoxDecoration(color: kEviBg, borderRadius: BorderRadius.circular(5)),
                    child: const Text('资质已验',
                        style: TextStyle(fontSize: 9.5, color: kBrand)),
                  ),
              ]),
              const SizedBox(height: 4),
              Row(children: [
                Text('${s.rating} 分',
                    style: const TextStyle(fontSize: 11, color: kGold, fontWeight: FontWeight.w600)),
                const SizedBox(width: 10),
                Text('${s.distanceKm}km', style: const TextStyle(fontSize: 11, color: kSub)),
              ]),
              const SizedBox(height: 4),
              Text('${s.packageName} · 可预约',
                  maxLines: 1, overflow: TextOverflow.ellipsis,
                  style: const TextStyle(fontSize: 11, color: kSub)),
              const SizedBox(height: 4),
              Row(children: [
                Text('¥${s.priceFrom.toStringAsFixed(0)} 起',
                    style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w800, color: kOrange)),
                const Spacer(),
                GestureDetector(
                  onTap: () => track(ref, 'booking_submit', page: 'service', params: {'poiId': s.id}),
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 13, vertical: 7),
                    decoration: BoxDecoration(color: kBrand, borderRadius: BorderRadius.circular(8)),
                    child: const Text('立即预约',
                        style: TextStyle(fontSize: 11.5, color: Colors.white, fontWeight: FontWeight.w600)),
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
  
