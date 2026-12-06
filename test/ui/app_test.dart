import 'package:flutter_test/flutter_test.dart';
import 'package:focus_lock/src/app.dart';
import 'package:focus_lock/src/state/app_state.dart';
import 'package:focus_lock/src/ui/pages/dashboard_page.dart';
import 'package:material_ui/material_ui.dart';

import 'fake_engine.dart';

Future<(AppState, FakeEngineApi)> pumpApp(WidgetTester tester, {bool deviceOwner = true}) async {
  final api = FakeEngineApi(deviceOwner: deviceOwner);
  final state = AppState(api);
  await tester.pumpWidget(FocusLockApp(state: state));
  await state.start();
  await tester.pump();
  addTearDown(state.dispose);
  return (state, api);
}

void main() {
  testWidgets('shows the one-time setup until the app is Device Owner', (tester) async {
    await pumpApp(tester, deviceOwner: false);
    expect(find.text('One-time setup'), findsOneWidget);
    expect(find.textContaining('dpm set-device-owner'), findsOneWidget);
    await tester.scrollUntilVisible(
      find.text('Start a focus session'),
      200,
      scrollable: find.descendant(of: find.byType(DashboardPage), matching: find.byType(Scrollable)).first,
    );
    final start = tester.widget<ButtonStyleButton>(
      find.ancestor(of: find.text('Start a focus session'), matching: find.byWidgetPredicate((w) => w is ButtonStyleButton)),
    );
    expect(start.onPressed, isNull);
  });

  testWidgets('first launch saves starter website groups', (tester) async {
    final (_, api) = await pumpApp(tester);
    expect(api.savedConfig, contains('youtube.com'));
    expect(find.text('No focus session'), findsOneWidget);
  });

  testWidgets('starting a session blocks the chosen website group', (tester) async {
    final (state, api) = await pumpApp(tester);
    await tester.tap(find.text('Focus'));
    await tester.pumpAndSettle();

    final startButton = find.byType(FloatingActionButton);
    expect(tester.widget<FloatingActionButton>(startButton).onPressed, isNull, reason: 'nothing selected yet');

    await tester.tap(find.text('30 min'));
    await tester.tap(find.textContaining('YouTube ('));
    await tester.pump();
    await tester.tap(startButton);
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, 'Start'));
    await tester.pumpAndSettle();

    expect(api.starts.single.minutes, 30);
    expect(api.starts.single.domains, contains('googlevideo.com'));
    expect(state.status!.session, isNotNull);
    expect(find.text('Focus session active'), findsOneWidget);
  });

  testWidgets('essential apps cannot be selected in the picker', (tester) async {
    await pumpApp(tester);
    await tester.tap(find.text('Focus'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Choose apps'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Show system apps'));
    await tester.pumpAndSettle();

    final settings = tester.widget<CheckboxListTile>(find.widgetWithText(CheckboxListTile, 'Settings'));
    expect(settings.onChanged, isNull);
    final instagram = tester.widget<CheckboxListTile>(find.widgetWithText(CheckboxListTile, 'Instagram'));
    expect(instagram.onChanged, isNotNull);
  });
}
