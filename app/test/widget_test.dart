import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:petmate/core/api.dart';
import 'package:petmate/main.dart';
import 'package:petmate/pages/product_detail_page.dart';

class _FakeDetailApi extends Api {
  _FakeDetailApi() : super(baseUrl: 'http://test');

  @override
  Future<dynamic> get(String path, [Map<String, String>? query]) async {
    if (path.endsWith('/detail')) {
      return {
        'id': 'g-1',
        'title': '低敏无谷全价猫粮 1.5kg',
        'subtitle': '低敏无谷全价猫粮 1.5kg',
        'spec': '鸡肉配方 · 益生菌 · 无谷',
        'priceLow': 128.0,
        'priceHigh': 138.0,
        'badge': '匹配敏感肤质',
        'imageAsset': 'assets/images/prod_food.png',
        'imageUrl': '',
        'reason': '基于档案：布偶猫 · 2岁 · 已绝育 · 皮肤敏感标签匹配',
        'tags': ['主粮', '布偶猫'],
        'mallName': '拼多多精选',
        'salesTip': '已拼 10万+ 件',
        'couponDiscount': 5.0,
        'desc': '鸡肉配方 · 益生菌 · 无谷',
        'gallery': [],
      };
    }
    return <dynamic>[];
  }

  @override
  Future<Map<String, dynamic>> post(String path, Map<String, dynamic> body) async {
    return {'url': 'https://mobile.yangkeduo.com/', 'mode': 'degraded'};
  }
}

void main() {
  testWidgets('App 启动冒烟测试：渲染 5 Tab 导航', (WidgetTester tester) async {
    await tester.pumpWidget(const ProviderScope(child: PetMateApp()));
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('问问'), findsWidgets);
    expect(find.text('我的'), findsWidgets);
  });

  testWidgets('商品详情页：展示宠物匹配理由与拼多多购买入口', (WidgetTester tester) async {
    await tester.binding.setSurfaceSize(const Size(800, 1400));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await tester.pumpWidget(ProviderScope(
      overrides: [apiProvider.overrideWithValue(_FakeDetailApi())],
      child: const MaterialApp(home: ProductDetailPage(productId: 'g-1')),
    ));
    await tester.pumpAndSettle();

    expect(find.text('低敏无谷全价猫粮 1.5kg'), findsOneWidget);
    expect(find.text('为什么推荐给你'), findsOneWidget);
    expect(find.textContaining('基于档案'), findsWidgets);
    expect(find.text('去拼多多购买'), findsOneWidget);
  });
}
  
