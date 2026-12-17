import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'core/api.dart';
import 'models/mock.dart';
import 'models/models.dart';
import 'models/eco_models.dart';

/// 档案（多宠切换以 pet_id 全局贯穿，4.1）
final activePetIdProvider = StateProvider<String>((ref) => 'p-001');

final petsProvider = FutureProvider<List<Pet>>((ref) async {
  try {
    final list = await ref.watch(apiProvider).get('/api/v1/pets') as List;
    return list.map((e) => Pet.fromJson(Map<String, dynamic>.from(e))).toList();
  } on ApiException {
    return mockPets; // 降级
  }
});

final activePetProvider = Provider<Pet?>((ref) {
  final id = ref.watch(activePetIdProvider);
  final pets = ref.watch(petsProvider).value ?? mockPets;
  return pets.where((p) => p.id == id).firstOrNull ?? (pets.isEmpty ? null : pets.first);
});

/// 提醒与打卡（4.2）
final remindersProvider = FutureProvider<List<Reminder>>((ref) {
  final petId = ref.watch(activePetIdProvider);
  return ref.watch(apiProvider).get('/api/v1/reminders', {'petId': petId}).then((list) {
    return (list as List).map((e) => Reminder.fromJson(Map<String, dynamic>.from(e))).toList();
  }).catchError((_) => mockReminders.where((r) => r.petId == petId).toList());
});

final checkinsProvider = FutureProvider<List<Checkin>>((ref) {
  final petId = ref.watch(activePetIdProvider);
  return ref.watch(apiProvider).get('/api/v1/checkins', {'petId': petId}).then((list) {
    return (list as List).map((e) => Checkin.fromJson(Map<String, dynamic>.from(e))).toList();
  }).catchError((_) => mockCheckins.toList());
});

/// 三端标准模型（7.1）：绑定宠物取品（京东联盟 + 档案标签兜底）
/// 按品类 family：切分类 tab 时各自缓存并独立请求
final productsProvider =
    FutureProvider.family<List<Product>, String>((ref, category) {
  final petId = ref.watch(activePetIdProvider);
  return ref.watch(apiProvider).get('/api/v1/pets/$petId/products', {
    'category': category,
  }).then((list) {
    return (list as List).map((e) => Product.fromJson(Map<String, dynamic>.from(e))).toList();
  }).catchError((_) => _mockByCategory(category));
});

List<Product> _mockByCategory(String category) {
  if (category == '推荐') return mockProducts;
  return mockProducts.where((p) => p.tags.contains(category)).toList();
}

/// 商品明细（详情页）：服务端聚合多多进宝 goods.detail + 宠物匹配理由，失败走降级详情
final productDetailProvider = FutureProvider.family<Product, String>((ref, skuId) async {
  final petId = ref.read(activePetIdProvider);
  try {
    final data = await ref.read(apiProvider).get('/api/v1/products/$skuId/detail', {
      'petId': petId,
    });
    return Product.fromJson(Map<String, dynamic>.from(data));
  } on ApiException {
    // 服务端不可达：从列表缓存或 mock 构造明细
    final cached = ref.read(productsProvider('推荐')).value ?? mockProducts;
    final p = cached.where((e) => e.id == skuId).firstOrNull;
    return Product(
      id: skuId, title: p?.title ?? '拼多多好物', subtitle: p?.subtitle ?? '',
      spec: p?.spec ?? '', priceLow: p?.priceLow ?? 0, priceHigh: p?.priceHigh ?? 0,
      badge: p?.badge ?? '拼多多好物', imageAsset: p?.imageAsset ?? 'prod_food',
      imageUrl: p?.imageUrl ?? '', reason: p?.reason ?? '完成建档后获得精准匹配',
      tags: p?.tags ?? const [], mallName: '拼多多精选', salesTip: '已拼 10万+ 件',
      couponDiscount: 5, desc: p?.spec ?? '',
      gallery: p?.imageUrl != null && p!.imageUrl.isNotEmpty
          ? [p.imageUrl] : [p?.imageAsset ?? 'prod_food'],
    );
  }
});

/// 拼多多 CPS 转链（7.2 → 8.x 买好物动作位）：
/// 服务端促链失败/降级时回落拼多多搜索页，跳转前埋点 promote_click / 跳转后 order_paid。
Future<Map<String, dynamic>> promoteProduct(dynamic ref, Product p) async {
  final pet = ref.read(activePetProvider);
  Map<String, dynamic> res;
  try {
    final resp = await ref
        .read(apiProvider)
        .post('/api/v1/products/${p.id}/promote?petId=${pet?.id ?? ''}', {});
    res = Map<String, dynamic>.from(resp);
  } on ApiException {
    res = {
      'url': 'https://mobile.yangkeduo.com/search_result.html?search_key=${Uri.encodeComponent(p.title)}',
      'mode': 'degraded',
    };
  }
  return res;
}

final storesProvider = FutureProvider<List<Store>>((ref) {
  return ref.watch(apiProvider).get('/api/v1/stores').then((list) {
    return (list as List).map((e) => Store.fromJson(Map<String, dynamic>.from(e))).toList();
  }).catchError((_) => mockStores);
});

/// 经验内容流：按当前宠物档案匹配小红书视频，服务端失败时回落本地种子内容
final contentsProvider = FutureProvider.family<List<ContentItem>, String>((ref, tab) {
  final petId = ref.watch(activePetIdProvider);
  return ref.watch(apiProvider).get('/api/v1/contents', {
    'petId': petId,
    'tab': tab,
  }).then((list) {
    return (list as List).map((e) => ContentItem.fromJson(Map<String, dynamic>.from(e))).toList();
  }).catchError((_) => mockContents);
});

/// 降级状态（用于顶部提示条）
final degradedProvider = StateProvider<bool>((ref) => false);

/// 埋点（10：入口—交互—动作—转化，全部携带 pet_id）
/// 接受 WidgetRef（页面内）或 Ref（StateNotifier 内），二者均有 .read。
void track(dynamic ref, String eventCode, {String page = '', Map<String, Object> params = const {}}) {
  final pet = ref.read(activePetProvider);
  ref.read(apiProvider).post('/api/v1/tracking/events', {
    'eventCode': eventCode,
    'userId': 'u-001',
    'petId': pet?.id ?? '',
    'page': page,
    'params': params,
  }).catchError((_) => <String, dynamic>{}); // 埋点失败静默
}

/// 打卡写入；返回 detail 事件码（APPETITE_TREND_ALERT 触发轻量自查引导，4.2）
Future<String?> submitCheckin(Api api, String petId, Map<String, dynamic> body) async {
  final resp = await api.post('/api/v1/checkins?petId=$petId', body);
  return resp['detail'] as String?;
}
  
