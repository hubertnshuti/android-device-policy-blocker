import 'package:focus_lock/src/data/engine_api.dart';
import 'package:focus_lock/src/domain/models.dart';

/// In-memory engine for widget tests.
class FakeEngineApi implements EngineApi {
  FakeEngineApi({this.deviceOwner = true});

  bool deviceOwner;
  ActiveSessionInfo? session;
  String? savedConfig;
  final List<({int minutes, List<String> packages, List<String> domains})> starts = [];
  int emergencyEnds = 0;

  static const _filter = FilterStatus(state: FilterState.stopped, error: null, queries: 0, blocked: 0, hasPermission: true);

  @override
  Future<EngineStatus> status() async => EngineStatus(
        isDeviceOwner: deviceOwner,
        sdkInt: 37,
        provisionCommand: 'adb shell dpm set-device-owner io.github.hubertnshuti.focuslock/.admin.FocusAdminReceiver',
        session: session,
        filter: _filter,
        restrictions: const [],
        exactAlarms: true,
        lastReport: ReconcileInfo(at: DateTime(2026), reason: 'test', ok: true, failures: const []),
      );

  @override
  Future<ReconcileInfo> reconcile() async => ReconcileInfo(at: DateTime(2026), reason: 'test', ok: true, failures: const []);

  @override
  Future<List<AppEntry>> apps() async => const [
        AppEntry(packageName: 'com.instagram.android', label: 'Instagram', icon: null, isSystem: false, protectedReason: null, isBlocked: false),
        AppEntry(packageName: 'com.android.settings', label: 'Settings', icon: null, isSystem: true, protectedReason: 'Device settings', isBlocked: false),
      ];

  @override
  Future<StartOutcome> startSession({required int minutes, required List<String> packages, required List<String> domains}) async {
    starts.add((minutes: minutes, packages: packages, domains: domains));
    session = ActiveSessionInfo(
      id: 'test',
      startedAt: DateTime.now(),
      plannedDuration: Duration(minutes: minutes),
      remaining: Duration(minutes: minutes),
      packages: packages,
      domains: domains,
    );
    return const StartOutcome(ok: true, message: 'Session started');
  }

  @override
  Future<ReconcileInfo> emergencyEnd() async {
    emergencyEnds++;
    session = null;
    return reconcile();
  }

  @override
  Future<List<HistoryEntry>> history() async => const [];

  @override
  Future<List<EventEntry>> events() async => const [];

  @override
  Future<String?> loadConfig() async => savedConfig;

  @override
  Future<void> saveConfig(String json) async => savedConfig = json;

  @override
  Future<bool> requestVpnPermission() async => true;

  @override
  Future<({bool ok, String message})> removeDeviceOwner() async => (ok: true, message: 'removed');
}
