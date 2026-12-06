import 'dart:math';

import 'package:flutter_test/flutter_test.dart';
import 'package:focus_lock/src/ui/widgets/emergency_exit.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  test('codes are long and use only unambiguous characters', () {
    final code = generateExitCode(random: Random(1));
    expect(code.length, 32);
    expect(RegExp(r'^[A-HJKMNP-Z2-9]+$').hasMatch(code), isTrue);
    expect(generateExitCode(random: Random(2)), isNot(code));
  });

  test('typed code may include spaces and lowercase', () {
    expect(codeMatches('ABCD2345', 'abcd 2345'), isTrue);
    expect(codeMatches('ABCD2345', 'ABCD234'), isFalse);
  });

  testWidgets('session can only be ended after typing the exact code', (tester) async {
    bool? result;
    await tester.pumpWidget(MaterialApp(
      home: Builder(
        builder: (context) => TextButton(
          onPressed: () async => result = await showEmergencyExit(context, code: 'ABCDEFGH'),
          child: const Text('open'),
        ),
      ),
    ));
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();

    TextButton confirmButton() => tester.widget<TextButton>(find.byKey(const Key('exit-confirm')));
    expect(confirmButton().onPressed, isNull);

    await tester.enterText(find.byKey(const Key('exit-input')), 'ABCDEFG');
    await tester.pump();
    expect(confirmButton().onPressed, isNull);

    await tester.enterText(find.byKey(const Key('exit-input')), 'ABCD EFGH');
    await tester.pump();
    expect(confirmButton().onPressed, isNotNull);

    await tester.tap(find.byKey(const Key('exit-confirm')));
    await tester.pumpAndSettle();
    expect(result, isTrue);
  });
}
