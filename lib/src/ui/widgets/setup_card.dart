import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import 'common.dart';

/// One-time steps to make Focus Lock the Device Owner. Shown until it is.
class SetupCard extends StatelessWidget {
  const SetupCard({super.key, required this.command, required this.onCheckAgain});

  final String command;
  final VoidCallback onCheckAgain;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Card(
      color: theme.colorScheme.secondaryContainer,
      margin: const EdgeInsets.all(16),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('One-time setup', style: theme.textTheme.titleLarge),
          const SizedBox(height: 8),
          const Text(
            'Android only lets an app block other apps if it is the Device Owner. '
            'You do this once from a computer with a USB cable.',
          ),
          const SizedBox(height: 12),
          const _Step(1, 'On the phone, remove every account in Settings > Passwords & accounts '
              '(you add them back in step 5). Also remove any guest, other user or private space.'),
          const _Step(2, 'Turn on Developer options (tap Build number 7 times in Settings > About phone), '
              'then turn on USB debugging.'),
          const _Step(3, 'Connect the phone to a computer that has Android platform-tools (adb) and allow the prompt.'),
          const _Step(4, 'Run this command on the computer:'),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(12),
            margin: const EdgeInsets.only(left: 32, bottom: 8),
            decoration: BoxDecoration(color: theme.colorScheme.surface, borderRadius: BorderRadius.circular(8)),
            child: SelectableText(command, style: const TextStyle(fontFamily: 'monospace', fontSize: 13)),
          ),
          Padding(
            padding: const EdgeInsets.only(left: 24),
            child: TextButton.icon(
              icon: const Icon(Icons.copy),
              label: const Text('Copy command'),
              onPressed: () {
                Clipboard.setData(ClipboardData(text: command));
                showMessage(context, 'Command copied');
              },
            ),
          ),
          const _Step(5, 'When it prints "Success", add your accounts back and turn USB debugging off.'),
          const SizedBox(height: 8),
          Text(
            'If the command says there are accounts or users on the device, the only remaining option is a '
            'factory reset: set up the phone without adding an account, install Focus Lock, run the command, '
            'then add your accounts.',
            style: theme.textTheme.bodySmall,
          ),
          const SizedBox(height: 12),
          FilledButton.icon(onPressed: onCheckAgain, icon: const Icon(Icons.refresh), label: const Text('Check again')),
        ]),
      ),
    );
  }
}

class _Step extends StatelessWidget {
  const _Step(this.number, this.text);

  final int number;
  final String text;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(bottom: 8),
        child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          CircleAvatar(radius: 12, child: Text('$number', style: const TextStyle(fontSize: 12))),
          const SizedBox(width: 8),
          Expanded(child: Text(text)),
        ]),
      );
}
