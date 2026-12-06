import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../../domain/domain_rules.dart';
import '../../domain/models.dart';
import '../../state/app_state.dart';
import '../widgets/common.dart';

/// Website groups. Each group is a list of domain rules the DNS filter blocks during a session.
class WebsitesPage extends StatelessWidget {
  const WebsitesPage({super.key});

  @override
  Widget build(BuildContext context) {
    final state = AppScope.of(context);
    final groups = state.config.domainGroups;
    final active = state.status?.session?.domains.toSet() ?? const <String>{};
    return Scaffold(
      appBar: AppBar(title: const Text('Websites')),
      floatingActionButton: FloatingActionButton.extended(
        heroTag: 'websites-fab',
        onPressed: () async {
          final name = await promptText(context, title: 'New website group', action: 'Create');
          if (name == null || name.isEmpty) return;
          final group = BlockGroup(id: DateTime.now().microsecondsSinceEpoch.toString(), name: name, items: const []);
          await state.updateConfig(state.config.copyWith(domainGroups: [...groups, group]));
        },
        icon: const Icon(Icons.add),
        label: const Text('New group'),
      ),
      body: ListView(padding: const EdgeInsets.only(bottom: 96), children: [
        const Padding(
          padding: EdgeInsets.fromLTRB(16, 12, 16, 0),
          child: Text('"example.com" blocks the site and all its subdomains. "*.example.com" blocks only subdomains. '
              'Blocking works in every app and browser while a session runs.'),
        ),
        if (active.isNotEmpty) ...[
          SectionHeader('Blocked right now (${active.length})'),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: Wrap(spacing: 6, runSpacing: 6, children: [for (final d in active) Chip(label: Text(d))]),
          ),
        ],
        SectionHeader('Groups (${groups.length})'),
        for (final g in groups) _GroupCard(group: g),
      ]),
    );
  }
}

class _GroupCard extends StatefulWidget {
  const _GroupCard({required this.group});

  final BlockGroup group;

  @override
  State<_GroupCard> createState() => _GroupCardState();
}

class _GroupCardState extends State<_GroupCard> {
  final _input = TextEditingController();
  String? _error;

  @override
  void dispose() {
    _input.dispose();
    super.dispose();
  }

  Future<void> _save(AppState state, BlockGroup updated) => state.updateConfig(state.config.copyWith(
        domainGroups: [for (final g in state.config.domainGroups) g.id == updated.id ? updated : g],
      ));

  Future<void> _add(AppState state) async {
    final result = DomainRules.parseList(_input.text);
    if (result.domains.isEmpty) {
      setState(() => _error = 'Enter a domain such as youtube.com');
      return;
    }
    final items = {...widget.group.items, ...result.domains}.toList();
    await _save(state, widget.group.copyWith(items: items));
    setState(() {
      _input.clear();
      _error = result.invalid.isEmpty ? null : 'Skipped: ${result.invalid.join(', ')}';
    });
  }

  @override
  Widget build(BuildContext context) {
    final state = AppScope.of(context);
    final group = widget.group;
    return Card(
      margin: const EdgeInsets.fromLTRB(16, 0, 16, 12),
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 8, 8, 16),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Row(children: [
            Expanded(child: Text('${group.name} (${group.items.length})', style: Theme.of(context).textTheme.titleMedium)),
            PopupMenuButton<String>(
              onSelected: (action) => _menu(context, state, action),
              itemBuilder: (_) => const [
                PopupMenuItem(value: 'rename', child: Text('Rename')),
                PopupMenuItem(value: 'import', child: Text('Import list')),
                PopupMenuItem(value: 'export', child: Text('Copy list')),
                PopupMenuItem(value: 'delete', child: Text('Delete group')),
              ],
            ),
          ]),
          Wrap(spacing: 6, runSpacing: 6, children: [
            for (final d in group.items)
              InputChip(
                label: Text(d),
                onDeleted: () => _save(state, group.copyWith(items: group.items.where((x) => x != d).toList())),
              ),
          ]),
          const SizedBox(height: 8),
          Padding(
            padding: const EdgeInsets.only(right: 8),
            child: TextField(
              controller: _input,
              keyboardType: TextInputType.url,
              autocorrect: false,
              decoration: InputDecoration(
                hintText: 'Add domain, e.g. youtube.com',
                errorText: _error,
                isDense: true,
                suffixIcon: IconButton(icon: const Icon(Icons.add), onPressed: () => _add(state)),
              ),
              onSubmitted: (_) => _add(state),
            ),
          ),
        ]),
      ),
    );
  }

  Future<void> _menu(BuildContext context, AppState state, String action) async {
    final group = widget.group;
    switch (action) {
      case 'rename':
        final name = await promptText(context, title: 'Rename group', initial: group.name);
        if (name != null && name.isNotEmpty) await _save(state, group.copyWith(name: name));
      case 'export':
        await Clipboard.setData(ClipboardData(text: DomainRules.export(group.name, group.items)));
        if (context.mounted) showMessage(context, 'Copied ${group.items.length} domains');
      case 'import':
        final text = await promptText(context, title: 'Paste domains', label: 'One per line, or comma separated', action: 'Import');
        if (text == null || text.isEmpty) return;
        final result = DomainRules.parseList(text);
        await _save(state, group.copyWith(items: {...group.items, ...result.domains}.toList()));
        if (context.mounted) {
          showMessage(context, 'Added ${result.domains.length}${result.invalid.isEmpty ? '' : ', skipped ${result.invalid.length} invalid'}');
        }
      case 'delete':
        if (await confirm(context, title: 'Delete ${group.name}?', message: 'This does not affect a running session.', action: 'Delete')) {
          await state.updateConfig(state.config.copyWith(domainGroups: state.config.domainGroups.where((g) => g.id != group.id).toList()));
        }
    }
  }
}
