import 'dart:convert';
import 'dart:typed_data';

/// A named set of apps or domains the user can block together.
class BlockGroup {
  const BlockGroup({required this.id, required this.name, required this.items});

  final String id;
  final String name;
  final List<String> items;

  BlockGroup copyWith({String? name, List<String>? items}) =>
      BlockGroup(id: id, name: name ?? this.name, items: items ?? this.items);

  Map<String, Object?> toJson() => {'id': id, 'name': name, 'items': items};

  static BlockGroup fromJson(Map<String, Object?> json) => BlockGroup(
        id: json['id']! as String,
        name: json['name']! as String,
        items: (json['items']! as List).cast<String>(),
      );
}

/// What the user has set up: app groups, website groups and the last chosen duration.
/// Stored on the device by the native side as opaque JSON.
class FocusConfig {
  const FocusConfig({required this.appGroups, required this.domainGroups, required this.lastMinutes});

  static const int version = 1;

  final List<BlockGroup> appGroups;
  final List<BlockGroup> domainGroups;
  final int lastMinutes;

  FocusConfig copyWith({List<BlockGroup>? appGroups, List<BlockGroup>? domainGroups, int? lastMinutes}) => FocusConfig(
        appGroups: appGroups ?? this.appGroups,
        domainGroups: domainGroups ?? this.domainGroups,
        lastMinutes: lastMinutes ?? this.lastMinutes,
      );

  String encode() => const JsonEncoder.withIndent('  ').convert({
        'version': version,
        'appGroups': appGroups.map((g) => g.toJson()).toList(),
        'domainGroups': domainGroups.map((g) => g.toJson()).toList(),
        'lastMinutes': lastMinutes,
      });

  /// Parses [text], or returns `null` if it is not a Focus Lock configuration.
  static FocusConfig? decode(String text) {
    try {
      final json = jsonDecode(text) as Map<String, Object?>;
      if (json['version'] != version) return null;
      List<BlockGroup> groups(String key) =>
          ((json[key] as List?) ?? const []).map((g) => BlockGroup.fromJson((g as Map).cast<String, Object?>())).toList();
      return FocusConfig(
        appGroups: groups('appGroups'),
        domainGroups: groups('domainGroups'),
        lastMinutes: (json['lastMinutes'] as num?)?.toInt() ?? 60,
      );
    } catch (_) {
      return null;
    }
  }
}

class AppEntry {
  const AppEntry({
    required this.packageName,
    required this.label,
    required this.icon,
    required this.isSystem,
    required this.protectedReason,
    required this.isBlocked,
  });

  final String packageName;
  final String label;
  final Uint8List? icon;
  final bool isSystem;
  final String? protectedReason;
  final bool isBlocked;

  bool get isProtected => protectedReason != null;

  static AppEntry fromMap(Map<Object?, Object?> m) => AppEntry(
        packageName: m['package']! as String,
        label: m['label']! as String,
        icon: m['icon'] as Uint8List?,
        isSystem: m['system'] as bool? ?? false,
        protectedReason: m['protectedReason'] as String?,
        isBlocked: m['suspended'] as bool? ?? false,
      );
}

class ActiveSessionInfo {
  const ActiveSessionInfo({
    required this.id,
    required this.startedAt,
    required this.plannedDuration,
    required this.remaining,
    required this.packages,
    required this.domains,
  });

  final String id;
  final DateTime startedAt;
  final Duration plannedDuration;
  final Duration remaining;
  final List<String> packages;
  final List<String> domains;

  static ActiveSessionInfo fromMap(Map<Object?, Object?> m) => ActiveSessionInfo(
        id: m['id']! as String,
        startedAt: DateTime.fromMillisecondsSinceEpoch((m['startedAtMs']! as num).toInt()),
        plannedDuration: Duration(milliseconds: (m['plannedDurationMs']! as num).toInt()),
        remaining: Duration(milliseconds: (m['remainingMs']! as num).toInt()),
        packages: (m['packages']! as List).cast<String>(),
        domains: (m['domains']! as List).cast<String>(),
      );
}

class ReconcileInfo {
  const ReconcileInfo({required this.at, required this.reason, required this.ok, required this.failures});

  final DateTime at;
  final String reason;
  final bool ok;
  final List<String> failures;

  static ReconcileInfo fromMap(Map<Object?, Object?> m) => ReconcileInfo(
        at: DateTime.fromMillisecondsSinceEpoch((m['atMs']! as num).toInt()),
        reason: m['reason']! as String,
        ok: m['ok']! as bool,
        failures: (m['failures']! as List).cast<String>(),
      );
}

enum FilterState { stopped, running, needsPermission, failed }

class FilterStatus {
  const FilterStatus({
    required this.state,
    required this.error,
    required this.queries,
    required this.blocked,
    required this.hasPermission,
  });

  final FilterState state;
  final String? error;
  final int queries;
  final int blocked;
  final bool hasPermission;

  static FilterStatus fromMap(Map<Object?, Object?> m) => FilterStatus(
        state: switch (m['state']) {
          'RUNNING' => FilterState.running,
          'NEEDS_PERMISSION' => FilterState.needsPermission,
          'FAILED' => FilterState.failed,
          _ => FilterState.stopped,
        },
        error: m['error'] as String?,
        queries: (m['queries'] as num?)?.toInt() ?? 0,
        blocked: (m['blocked'] as num?)?.toInt() ?? 0,
        hasPermission: m['permission'] as bool? ?? false,
      );
}

class EngineStatus {
  const EngineStatus({
    required this.isDeviceOwner,
    required this.sdkInt,
    required this.provisionCommand,
    required this.session,
    required this.filter,
    required this.restrictions,
    required this.exactAlarms,
    required this.lastReport,
  });

  final bool isDeviceOwner;
  final int sdkInt;
  final String provisionCommand;
  final ActiveSessionInfo? session;
  final FilterStatus filter;
  final List<String> restrictions;
  final bool exactAlarms;
  final ReconcileInfo? lastReport;

  static EngineStatus fromMap(Map<Object?, Object?> m) => EngineStatus(
        isDeviceOwner: m['deviceOwner']! as bool,
        sdkInt: (m['sdkInt'] as num?)?.toInt() ?? 0,
        provisionCommand: m['provisionCommand'] as String? ?? '',
        session: m['session'] == null ? null : ActiveSessionInfo.fromMap(m['session']! as Map),
        filter: FilterStatus.fromMap(m['filter']! as Map),
        restrictions: (m['restrictions'] as List? ?? const []).cast<String>(),
        exactAlarms: m['exactAlarms'] as bool? ?? true,
        lastReport: m['lastReport'] == null ? null : ReconcileInfo.fromMap(m['lastReport']! as Map),
      );
}

class StartOutcome {
  const StartOutcome({required this.ok, required this.message, this.skipped = const {}, this.failures = const []});

  final bool ok;
  final String message;
  final Map<String, String> skipped;
  final List<String> failures;

  static StartOutcome fromMap(Map<Object?, Object?> m) => StartOutcome(
        ok: m['ok']! as bool,
        message: m['message']! as String,
        skipped: ((m['skipped'] as Map?) ?? const {}).cast<String, String>(),
        failures: ((m['failures'] as List?) ?? const []).cast<String>(),
      );
}

class HistoryEntry {
  const HistoryEntry({
    required this.startedAt,
    required this.endedAt,
    required this.planned,
    required this.appCount,
    required this.domainCount,
    required this.endedEarly,
  });

  final DateTime startedAt;
  final DateTime endedAt;
  final Duration planned;
  final int appCount;
  final int domainCount;
  final bool endedEarly;

  static HistoryEntry fromMap(Map<Object?, Object?> m) => HistoryEntry(
        startedAt: DateTime.fromMillisecondsSinceEpoch((m['startedAtMs']! as num).toInt()),
        endedAt: DateTime.fromMillisecondsSinceEpoch((m['endedAtMs']! as num).toInt()),
        planned: Duration(milliseconds: (m['plannedDurationMs']! as num).toInt()),
        appCount: (m['packageCount']! as num).toInt(),
        domainCount: (m['domainCount']! as num).toInt(),
        endedEarly: m['outcome'] == 'EMERGENCY_EXIT',
      );
}

class EventEntry {
  const EventEntry({required this.at, required this.isWarning, required this.message});

  final DateTime at;
  final bool isWarning;
  final String message;

  static EventEntry fromMap(Map<Object?, Object?> m) => EventEntry(
        at: DateTime.fromMillisecondsSinceEpoch((m['atMs']! as num).toInt()),
        isWarning: m['level'] == 'WARN',
        message: m['message']! as String,
      );
}
