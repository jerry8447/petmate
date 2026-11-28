import 'package:flutter/material.dart';

/// 品牌主题（取自原型图填充色）
const Color kBg = Color(0xFFFAF6F0);        // 页面底 暖米白
const Color kBrand = Color(0xFF3D8A5A);     // 墨绿主色
const Color kInk = Color(0xFF1A1918);       // 主文字
const Color kSub = Color(0xFF6D6C6A);       // 次文字
const Color kFaint = Color(0xFFA5A39E);     // 占位文字
const Color kIconGray = Color(0xFF9C9A96);  // 未选中图标
const Color kDivider = Color(0xFFEFEDE8);   // 分隔线
const Color kOrange = Color(0xFFC97B4F);    // L2 徽章 / 待办数
const Color kBadgeBg = Color(0xFFFBEFE7);   // 徽章底
const Color kGold = Color(0xFFD4A64A);      // 置信度金
const Color kAmber = Color(0xFFC08A3E);     // 买好物 / 居家可做
const Color kWarm = Color(0xFFB08968);      // 居家可做标题
const Color kRed = Color(0xFFC06A57);       // 红线信号
const Color kRedBg = Color(0xFFFCF1EF);     // 红线底
const Color kEviBg = Color(0xFFF5F8F4);     // 判断依据底
const Color kCareBg = Color(0xFFFAF8F4);    // 居家可做底
const Color kDisBg = Color(0xFFF5F4F1);     // 免责声明底
const Color kExpBg = Color(0xFFF0F5F0);     // 看经验按钮底
const Color kBuyBg = Color(0xFFFBF3EA);     // 买好物按钮底
const Color kTileBg = Color(0xFFEFEDE8);    // 头像底/搜索框底

ThemeData buildTheme() {
  final base = ThemeData(
    useMaterial3: true,
    colorScheme: ColorScheme.fromSeed(seedColor: kBrand),
    scaffoldBackgroundColor: kBg,
  );
  return base.copyWith(
    appBarTheme: const AppBarTheme(
      backgroundColor: kBg,
      foregroundColor: kInk,
      elevation: 0,
      centerTitle: false,
      titleTextStyle: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: kInk),
    ),
    cardTheme: CardThemeData(
      color: Colors.white,
      elevation: 0,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
      margin: EdgeInsets.zero,
    ),
    dividerTheme: const DividerThemeData(color: kDivider, thickness: 1, space: 1),
  );
}
  
