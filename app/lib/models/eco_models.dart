/// 三端标准模型（7.1）：商品/门店/内容
library eco_models;

class Product {
  Product({required this.id, required this.title, required this.subtitle, required this.spec,
      required this.priceLow, required this.priceHigh, required this.badge,
      required this.imageAsset, this.imageUrl = '', required this.reason, required this.tags});
  final String id, title, subtitle, spec, badge, imageAsset, reason;
  final String imageUrl; // 京东联盟 SKU 实拍图（本地兜底为空，用 imageAsset）
  final double priceLow, priceHigh;
  final List<String> tags;

  String get priceText => '¥${priceLow.toStringAsFixed(0)}';

  factory Product.fromJson(Map<String, dynamic> j) => Product(
      id: j['id'] ?? '', title: j['title'] ?? '', subtitle: j['subtitle'] ?? '',
      spec: j['spec'] ?? '', priceLow: (j['priceLow'] as num?)?.toDouble() ?? 0,
      priceHigh: (j['priceHigh'] as num?)?.toDouble() ?? 0, badge: j['badge'] ?? '',
      imageAsset: j['imageAsset'] ?? 'prod_food', imageUrl: j['imageUrl'] ?? '',
      reason: j['reason'] ?? '',
      tags: List<String>.from((j['tags'] as List?) ?? []));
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
      required this.likes, required this.tags, required this.imageAsset});
  final String id, title, badge, author, imageAsset;
  final int likes;
  final List<String> tags;

  String get likesText => likes >= 1000 ? '${(likes / 1000).toStringAsFixed(1)}k' : '$likes';

  factory ContentItem.fromJson(Map<String, dynamic> j) => ContentItem(
      id: j['id'] ?? '', title: j['title'] ?? '', badge: j['badge'] ?? '经验分享',
      author: j['author'] ?? '', likes: (j['likes'] as num?)?.toInt() ?? 0,
      tags: List<String>.from((j['tags'] as List?) ?? []),
      imageAsset: j['imageAsset'] ?? 'content_1');
}
  
