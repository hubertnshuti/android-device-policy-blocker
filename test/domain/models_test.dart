import 'package:flutter_test/flutter_test.dart';
import 'package:focus_lock/src/domain/default_groups.dart';
import 'package:focus_lock/src/domain/domain_rules.dart';
import 'package:focus_lock/src/domain/models.dart';

void main() {
  test('configuration survives encode and decode', () {
    final config = initialConfig().copyWith(
      appGroups: [const BlockGroup(id: 'a', name: 'Social', items: ['com.instagram.android'])],
      lastMinutes: 90,
    );
    final decoded = FocusConfig.decode(config.encode())!;
    expect(decoded.lastMinutes, 90);
    expect(decoded.appGroups.single.items, ['com.instagram.android']);
    expect(decoded.domainGroups.map((g) => g.name), config.domainGroups.map((g) => g.name));
  });

  test('foreign or broken text is not accepted as configuration', () {
    expect(FocusConfig.decode('hello'), isNull);
    expect(FocusConfig.decode('{"version": 2}'), isNull);
    expect(FocusConfig.decode('[1,2]'), isNull);
  });

  test('every default domain is a valid rule', () {
    for (final group in defaultDomainGroups) {
      for (final d in group.items) {
        expect(DomainRules.normalize(d), d, reason: '${group.name}: $d');
      }
    }
  });

  test('engine status parses from the channel map', () {
    final status = EngineStatus.fromMap({
      'deviceOwner': true,
      'sdkInt': 37,
      'provisionCommand': 'adb shell dpm set-device-owner x/.y',
      'session': {
        'id': 's',
        'startedAtMs': 1000,
        'plannedDurationMs': 7200000,
        'remainingMs': 3600000,
        'packages': ['a.b'],
        'domains': ['youtube.com'],
      },
      'filter': {'state': 'RUNNING', 'error': null, 'queries': 10, 'blocked': 3, 'permission': true},
      'restrictions': ['VPN settings'],
      'exactAlarms': true,
      'lastReport': {'atMs': 5, 'reason': 'boot', 'ok': false, 'failures': ['x']},
    });
    expect(status.session!.remaining, const Duration(hours: 1));
    expect(status.filter.state, FilterState.running);
    expect(status.lastReport!.failures, ['x']);
  });
}
