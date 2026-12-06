import 'dart:async';

import 'package:flutter/widgets.dart';

import '../data/engine_api.dart';
import '../domain/default_groups.dart';
import '../domain/models.dart';

/// UI state: the engine status, the user's configuration and the installed apps.
///
/// The native engine is the source of truth for enforcement; this only mirrors it for display and
/// sends requests. Nothing here can block or unblock anything on its own.
class AppState extends ChangeNotifier {
  AppState(this.api);

  final EngineApi api;

  EngineStatus? status;
  FocusConfig config = initialConfig();
  List<AppEntry>? apps;
  String? lastError;

  /// When the active session ends, on this device's clock, for the live countdown.
  DateTime? sessionEndsAt;

  Timer? _poll;
  bool _disposed = false;

  Future<void> start() async {
    await _loadConfig();
    await _guard(api.reconcile);
    await refresh();
    unawaited(loadApps());
    _poll = Timer.periodic(const Duration(seconds: 15), (_) => refresh());
  }

  Future<void> refresh() async {
    final next = await _guard(api.status);
    if (next == null) return;
    status = next;
    final session = next.session;
    sessionEndsAt = session == null ? null : DateTime.now().add(session.remaining);
    _notify();
  }

  /// Called when the app returns to the foreground: re-check enforcement and refresh.
  Future<void> onResumed() async {
    await _guard(api.reconcile);
    await refresh();
  }

  Future<void> loadApps() async {
    final list = await _guard(api.apps);
    if (list == null) return;
    apps = list;
    _notify();
  }

  Map<String, AppEntry> get appsByPackage => {for (final a in apps ?? const <AppEntry>[]) a.packageName: a};

  String labelFor(String packageName) => appsByPackage[packageName]?.label ?? packageName;

  Future<void> updateConfig(FocusConfig next) async {
    config = next;
    _notify();
    await _guard(() => api.saveConfig(next.encode()));
  }

  Future<StartOutcome> startSession({required int minutes, required Set<String> packages, required Set<String> domains}) async {
    final outcome = await _guard(() => api.startSession(minutes: minutes, packages: packages.toList(), domains: domains.toList()));
    await updateConfig(config.copyWith(lastMinutes: minutes));
    await refresh();
    unawaited(loadApps());
    return outcome ?? StartOutcome(ok: false, message: lastError ?? 'The engine did not respond.');
  }

  Future<void> emergencyEnd() async {
    await _guard(api.emergencyEnd);
    await refresh();
    unawaited(loadApps());
  }

  Future<void> _loadConfig() async {
    final text = await _guard(api.loadConfig);
    final parsed = text == null ? null : FocusConfig.decode(text);
    if (parsed != null) {
      config = parsed;
    } else {
      await _guard(() => api.saveConfig(config.encode()));
    }
    _notify();
  }

  Future<T?> _guard<T>(Future<T> Function() call) async {
    try {
      final value = await call();
      lastError = null;
      return value;
    } catch (e) {
      lastError = e.toString();
      _notify();
      return null;
    }
  }

  void _notify() {
    if (!_disposed) notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    _poll?.cancel();
    super.dispose();
  }
}

/// Makes [AppState] available to the widget tree and rebuilds dependents when it changes.
class AppScope extends InheritedNotifier<AppState> {
  const AppScope({super.key, required AppState state, required super.child}) : super(notifier: state);

  static AppState of(BuildContext context) => context.dependOnInheritedWidgetOfExactType<AppScope>()!.notifier!;

  static AppState read(BuildContext context) => context.getInheritedWidgetOfExactType<AppScope>()!.notifier!;
}
