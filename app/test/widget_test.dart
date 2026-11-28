import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:petmate/main.dart';

void main() {
  testWidgets('App 启动冒烟测试：渲染 5 Tab 导航', (WidgetTester tester) async {
    await tester.pumpWidget(const ProviderScope(child: PetMateApp()));
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('问问'), findsWidgets);
    expect(find.text('我的'), findsWidgets);
  });
}
  
