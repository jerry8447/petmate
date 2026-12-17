/// 三端标准模型（7.1）：商品/门店/内容
library eco_models;

class Product {
  Product({required this.id, required this.title, required this.subtitle, required this.spec,
      required this.priceLow, required this.priceHigh, required this.badge,
      required this.imageAsset, this.imageUrl = '', required this.reason, required this.tags,
      this.mallName = '拼多多精选', this.salesTip = '', this.couponDiscount = 0,
      this.desc = '', this.gallery = const [], this.platform = 'pdd'});
  final String id, title, subtitle, spec, badge, imageAsset, reason;
  final String imageUrl; // 多多进宝商品实拍图（本地兜底为空，用 imageAsset）
  final double priceLow, priceHigh;
  final List<String> tags;
  final String mallName, salesTip, desc, platform;
  final double couponDiscount;
  final List<String> gallery;

  String get priceText => '¥${priceLow.toStringAsFixed(0)}';

  factory Product.fromJson(Map<String, dynamic> j) => Product(
      id: j['id'] ?? '', title: j['title'] ?? '', subtitle: j['subtitle'] ?? '',
      spec: j['spec'] ?? '',
      priceLow: ((j['priceLow'] ?? j['price'] ?? 0) as num).toDouble(),
      priceHigh: ((j['priceHigh'] ?? j['price'] ?? 0) as num).toDouble(),
      badge: j['badge'] ?? '拼多多好物',
      imageAsset: j['imageAsset'] ?? 'prod_food', imageUrl: j['imageUrl'] ?? '',
      reason: j['reason'] ?? '',
      tags: List<String>.from((j['tags'] as List?) ?? []),
      mallName: j['mallName'] ?? '拼多多精选', salesTip: j['salesTip'] ?? '',
      couponDiscount: ((j['couponDiscount'] ?? 0) as num).toDouble(),
      desc: j['desc'] ?? '',
      gallery: List<String>.from((j['gallery'] as List?) ?? []),
      platform: j['platform'] ?? 'pdd');
}

class Store {
  Store({required this.id, required this.name, required this.category, required this.rating,
      required this.distanceKm, required this.packageName, required this.priceFrom,
      required this.licenseVerified, required this.imageAsset});
  final String id, name, category, packageName, imageAsset;
  final double rating, distanceKm, priceFrom;
  final bool licenseVerified;

  factory Store.fromJson(Map<String, dynamic> j) => Store(
      id: j['id'] ?? '', name: j['name'] ?? '', category: j['category'] ?? '',
      rating: (j['rating'] as num?)?.toDouble() ?? 0,
      distanceKm: (j['distanceKm'] as num?)?.toDouble() ?? 0,
      packageName: j['packageName'] ?? '', priceFrom: (j['priceFrom'] as num?)?.toDouble() ?? 0,
      licenseVerified: j['licenseVerified'] == true, imageAsset: j['imageAsset'] ?? 'store_1');
}

class ContentItem {
  ContentItem({required this.id, required this.title, required this.badge, required this.author,
      required this.likes, required this.tags, required this.imageAsset,
      this.platform = 'xhs', this.coverUrl = '', this.videoUrl = '', this.noteUrl = '',
      this.reason = '', this.durationSec = 0});
  final String id, title, badge, author, imageAsset, platform;
  final String coverUrl, videoUrl, noteUrl, reason;
  final int likes, durationSec;
  final List<String> tags;

  String get likesText => likes >= 1000 ? '${(likes / 1000).toStringAsFixed(1)}k' : '$likes';
  bool get isVideo => videoUrl.isNotEmpty || platform == 'xhs_video';

  factory ContentItem.fromJson(Map<String, dynamic> j) => ContentItem(
      id: j['id'] ?? '', title: j['title'] ?? '', badge: j['badge'] ?? '经验分享',
      author: j['author'] ?? '', likes: (j['likes'] as num?)?.toInt() ?? 0,
      tags: List<String>.from((j['tags'] as List?) ?? []),
      imageAsset: j['imageAsset'] ?? 'content_1', platform: j['platform'] ?? 'xhs',
      coverUrl: j['coverUrl'] ?? '', videoUrl: j['videoUrl'] ?? '',
      noteUrl: j['noteUrl'] ?? '', reason: j['reason'] ?? '',
      durationSec: (j['durationSec'] as num?)?.toInt() ?? 0);
}
  
