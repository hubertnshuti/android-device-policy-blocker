import 'package:material_ui/material_ui.dart';

import '../../domain/models.dart';
import '../../state/app_state.dart';
import 'common.dart';

/// Full-screen multi-select list of installed apps. Returns the chosen package names, or null.
Future<Set<String>?> pickApps(BuildContext context, {required Set<String> initial, String title = 'Choose apps'}) =>
    Navigator.of(context).push<Set<String>>(
      MaterialPageRoute(fullscreenDialog: true, builder: (_) => AppPickerPage(initial: initial, title: title)),
    );

class AppPickerPage extends StatefulWidget {
  const AppPickerPage({super.key, required this.initial, required this.title});

  final Set<String> initial;
  final String title;

  @override
  State<AppPickerPage> createState() => _AppPickerPageState();
}

class _AppPickerPageState extends State<AppPickerPage> {
  late final Set<String> _selected = {...widget.initial};
  String _query = '';
  bool _showSystem = false;

  @override
  Widget build(BuildContext context) {
    final state = AppScope.of(context);
    final apps = state.apps;
    return Scaffold(
      appBar: AppBar(
        title: Text(widget.title),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, _selected),
            child: Text('Done (${_selected.length})'),
          ),
        ],
      ),
      body: apps == null
          ? const Center(child: CircularProgressIndicator())
          : Column(children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
                child: TextField(
                  decoration: const InputDecoration(prefixIcon: Icon(Icons.search), hintText: 'Search apps', border: OutlineInputBorder()),
                  onChanged: (v) => setState(() => _query = v.trim().toLowerCase()),
                ),
              ),
              SwitchListTile(
                title: const Text('Show system apps'),
                subtitle: const Text('Preinstalled apps such as YouTube and Chrome'),
                value: _showSystem,
                onChanged: (v) => setState(() => _showSystem = v),
              ),
              Expanded(child: _list(apps)),
            ]),
    );
  }

  Widget _list(List<AppEntry> apps) {
    final visible = apps.where((a) {
      if (!_showSystem && a.isSystem && !_selected.contains(a.packageName)) return false;
      if (_query.isEmpty) return true;
      return a.label.toLowerCase().contains(_query) || a.packageName.contains(_query);
    }).toList();
    if (visible.isEmpty) return const Center(child: Text('No matching apps'));
    return ListView.builder(
      itemCount: visible.length,
      itemBuilder: (context, i) {
        final app = visible[i];
        final checked = _selected.contains(app.packageName);
        return CheckboxListTile(
          secondary: AppIcon(app: app),
          title: Text(app.label),
          subtitle: Text(app.isProtected ? 'Always available: ${app.protectedReason}' : app.packageName),
          value: checked,
          onChanged: app.isProtected
              ? null
              : (v) => setState(() => v == true ? _selected.add(app.packageName) : _selected.remove(app.packageName)),
        );
      },
    );
  }
}
