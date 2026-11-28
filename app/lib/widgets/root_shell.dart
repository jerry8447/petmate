import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../core/theme.dart';

/// 底部导航（原型：问问/购物/服务/经验/我的；选中态为绿色胶囊）
class RootShell extends StatelessWidget {
  const RootShell({required this.navigationShell, super.key});
  final StatefulNavigationShell navigationShell;

  static const _tabs = [
    ('问问', Icons.chat_bubble_outline),
    ('购物', Icons.shopping_bag_outlined),
    ('服务', Icons.storefront_outlined),
    ('经验', Icons.menu_book_outlined),
    ('我的', Icons.person_outline),
  ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: navigationShell,
      bottomNavigationBar: SafeArea(
        top: false,
        child: Container(
          decoration: const BoxDecoration(
            color: Colors.white,
            borderRadius: BorderRadius.vertical(top: Radius.circular(18)),
            boxShadow: [BoxShadow(color: Color(0x14000000), blurRadius: 10, offset: Offset(0, -2))],
          ),
          padding: const EdgeInsets.fromLTRB(10, 6, 10, 8),
          child: Row(
            children: [
              for (var i = 0; i < _tabs.length; i++)
                Expanded(child: _tab(context, i, _tabs[i])),
            ],
          ),
        ),
      ),
    );
  }

  Widget _tab(BuildContext context, int i, (String, IconData) tab) {
    final active = navigationShell.currentIndex == i;
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTap: () => navigationShell.goBranch(i, initialLocation: i == navigationShell.currentIndex),
      child: Container(
        height: 46,
        margin: const EdgeInsets.symmetric(horizontal: 2),
        decoration: BoxDecoration(
          color: active ? kBrand : Colors.transparent,
          borderRadius: BorderRadius.circular(16),
        ),
        child: Column(mainAxisAlignment: MainAxisAlignment.center, children: [
          Icon(tab.$2, size: 19, color: active ? Colors.white : kIconGray),
          const SizedBox(height: 1),
          Text(tab.$1, style: TextStyle(fontSize: 10, height: 1.1,
              color: active ? Colors.white : kIconGray,
              fontWeight: active ? FontWeight.w600 : FontWeight.w400)),
        ]),
      ),
    );
  }
}
  
