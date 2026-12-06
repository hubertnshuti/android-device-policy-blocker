import 'dart:math';

import 'package:material_ui/material_ui.dart';

/// Characters that are easy to tell apart when typed by hand.
const String _alphabet = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';

String generateExitCode({Random? random, int length = 32}) {
  final r = random ?? Random.secure();
  return List.generate(length, (_) => _alphabet[r.nextInt(_alphabet.length)]).join();
}

/// Groups a code in blocks of four so it can be read while typing it.
String groupCode(String code) => [for (var i = 0; i < code.length; i += 4) code.substring(i, min(i + 4, code.length))].join(' ');

bool codeMatches(String code, String typed) => typed.replaceAll(RegExp(r'\s'), '').toUpperCase() == code;

/// Ending a session early is possible but deliberately slow: type a random 32-character code by
/// hand. Pasting is disabled. Returns true if the user completed it.
Future<bool> showEmergencyExit(BuildContext context, {String? code}) async =>
    await showDialog<bool>(context: context, builder: (_) => EmergencyExitDialog(code: code ?? generateExitCode())) ?? false;

class EmergencyExitDialog extends StatefulWidget {
  const EmergencyExitDialog({super.key, required this.code});

  final String code;

  @override
  State<EmergencyExitDialog> createState() => _EmergencyExitDialogState();
}

class _EmergencyExitDialogState extends State<EmergencyExitDialog> {
  final _controller = TextEditingController();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final matches = codeMatches(widget.code, _controller.text);
    return AlertDialog(
      title: const Text('End session early?'),
      content: SingleChildScrollView(
        child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
          const Text('This is for real emergencies. If you just feel the urge, it will pass; the session ends on its own.'),
          const SizedBox(height: 16),
          const Text('To end it now, type this code:'),
          const SizedBox(height: 8),
          SelectionContainer.disabled(
            child: Text(
              groupCode(widget.code),
              key: const Key('exit-code'),
              style: const TextStyle(fontFamily: 'monospace', fontSize: 18, letterSpacing: 1.5, fontWeight: FontWeight.w600),
            ),
          ),
          const SizedBox(height: 12),
          TextField(
            key: const Key('exit-input'),
            controller: _controller,
            enableInteractiveSelection: false, // no paste
            autocorrect: false,
            enableSuggestions: false,
            textCapitalization: TextCapitalization.characters,
            decoration: const InputDecoration(labelText: 'Type the code', border: OutlineInputBorder()),
            onChanged: (_) => setState(() {}),
          ),
        ]),
      ),
      actions: [
        FilledButton.tonal(onPressed: () => Navigator.pop(context, false), child: const Text('Keep focusing')),
        TextButton(
          key: const Key('exit-confirm'),
          onPressed: matches ? () => Navigator.pop(context, true) : null,
          child: const Text('End session'),
        ),
      ],
    );
  }
}
