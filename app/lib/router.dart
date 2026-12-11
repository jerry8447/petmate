import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'pages/ask_page.dart';
import 'pages/discover_page.dart';
import 'pages/history_page.dart';
import 'pages/mall_page.dart';
import 'pages/pet_form_page.dart';
import 'pages/pet_manage_page.dart';
import 'pages/profile_page.dart';
import 'pages/product_detail_page.dart';
import 'pages/reminder_page.dart';
import 'pages/service_page.dart';
import 'pages/settings_page.dart';
import 'widgets/root_shell.dart';

/// 路由：5 Tab（原型 S1-S5）+ 我的页功能子页（S5 列表入口）
final routerProvider = Provider<GoRouter>((ref) {
  return GoRouter(
    initialLocation: '/ask',
    routes: [
      StatefulShellRoute.indexedStack(
        builder: (context, state, shell) => RootShell(navigationShell: shell),
        branches: [
          StatefulShellBranch(routes: [GoRoute(path: '/ask', builder: (_, __) => const AskPage())]),
          StatefulShellBranch(routes: [GoRoute(path: '/mall', builder: (_, __) => const MallPage())]),
          StatefulShellBranch(routes: [GoRoute(path: '/service', builder: (_, __) => const ServicePage())]),
          StatefulShellBranch(routes: [GoRoute(path: '/discover', builder: (_, __) => const DiscoverPage())]),
          StatefulShellBranch(routes: [GoRoute(path: '/profile', builder: (_, __) => const ProfilePage())]),
        ],
      ),
      GoRoute(path: '/products/:id', builder: (_, state) => ProductDetailPage(
          productId: state.pathParameters['id'] ?? '')),
      GoRoute(path: '/pets/manage', builder: (_, __) => const PetManagePage()),
      GoRoute(path: '/pets/new', builder: (_, __) => const PetFormPage()),
      GoRoute(path: '/reminders', builder: (_, __) => const ReminderPage()),
      GoRoute(path: '/history', builder: (_, __) => const HistoryPage()),
      GoRoute(path: '/settings', builder: (_, __) => const SettingsPage()),
    ],
  );
});
  
