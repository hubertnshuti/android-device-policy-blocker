import 'package:flutter/services.dart';

import '../domain/models.dart';

/// Everything the UI can ask of the native enforcement engine.
abstract interface class EngineApi {
  Future<EngineStatus> status();
  Future<ReconcileInfo> reconcile();
  Future<List<AppEntry>> apps();
  Future<StartOutcome> startSession({required int minutes, required List<String> packages, required List<String> domains});
  Future<ReconcileInfo> emergencyEnd();
  Future<List<HistoryEntry>> history();
  Future<List<EventEntry>> events();
  Future<String?> loadConfig();
  Future<void> saveConfig(String json);
  Future<bool> requestVpnPermission();
  Future<({bool ok, String message})> removeDeviceOwner();
}

/// [EngineApi] over the `FocusChannel` method channel implemented in Kotlin.
class MethodChannelEngineApi implements EngineApi {
  MethodChannelEngineApi([MethodChannel? channel])
      : _channel = channel ?? const MethodChannel('io.github.hubertnshuti.focuslock/engine');

  final MethodChannel _channel;

  Future<Map<Object?, Object?>> _map(String method, [Object? args]) async =>
      (await _channel.invokeMethod<Map<Object?, Object?>>(method, args))!;

  Future<List<Map<Object?, Object?>>> _list(String method) async =>
      ((await _channel.invokeMethod<List<Object?>>(method)) ?? const []).cast<Map<Object?, Object?>>();

  @override
  Future<EngineStatus> status() async => EngineStatus.fromMap(await _map('status'));

  @override
  Future<ReconcileInfo> reconcile() async => ReconcileInfo.fromMap(await _map('reconcile'));

  @override
  Future<List<AppEntry>> apps() async => (await _list('apps')).map(AppEntry.fromMap).toList();

  @override
  Future<StartOutcome> startSession({required int minutes, required List<String> packages, required List<String> domains}) async =>
      StartOutcome.fromMap(await _map('startSession', {'minutes': minutes, 'packages': packages, 'domains': domains}));

  @override
  Future<ReconcileInfo> emergencyEnd() async => ReconcileInfo.fromMap(await _map('emergencyEnd'));

  @override
  Future<List<HistoryEntry>> history() async => (await _list('history')).map(HistoryEntry.fromMap).toList();

  @override
  Future<List<EventEntry>> events() async => (await _list('events')).map(EventEntry.fromMap).toList();

  @override
  Future<String?> loadConfig() => _channel.invokeMethod<String>('loadConfig');

  @override
  Future<void> saveConfig(String json) => _channel.invokeMethod<bool>('saveConfig', {'json': json});

  @override
  Future<bool> requestVpnPermission() async => await _channel.invokeMethod<bool>('requestVpnConsent') ?? false;

  @override
  Future<({bool ok, String message})> removeDeviceOwner() async {
    final m = await _map('removeDeviceOwner');
    return (ok: m['ok']! as bool, message: m['message']! as String);
  }
}
