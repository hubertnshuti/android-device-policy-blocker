/// Domain rule syntax, identical to the native filter (`DomainRules.kt`):
///
/// * `example.com` blocks example.com and every subdomain.
/// * `*.example.com` blocks subdomains only.
///
/// Pasted URLs are reduced to their host.
class DomainRules {
  DomainRules._();

  static final RegExp _label = RegExp(r'^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$');

  /// The canonical form of [input], or `null` if it is not a valid rule.
  static String? normalize(String input) {
    var value = input.trim().toLowerCase();
    if (value.isEmpty) return null;
    final scheme = value.indexOf('://');
    if (scheme >= 0) value = value.substring(scheme + 3);
    for (final stop in ['/', '?', '#']) {
      final i = value.indexOf(stop);
      if (i >= 0) value = value.substring(0, i);
    }
    final at = value.lastIndexOf('@');
    if (at >= 0) value = value.substring(at + 1);
    if (':'.allMatches(value).length == 1) value = value.substring(0, value.indexOf(':'));
    while (value.endsWith('.')) {
      value = value.substring(0, value.length - 1);
    }
    final wildcard = value.startsWith('*.');
    final host = wildcard ? value.substring(2) : value;
    if (host.length > 253 || !host.contains('.')) return null;
    if (!host.split('.').every(_label.hasMatch)) return null;
    return wildcard ? '*.$host' : host;
  }

  /// Splits pasted text (one per line, or separated by commas or spaces) into valid rules.
  /// Lines starting with `#` are comments, so exported lists can be imported back.
  static ImportResult parseList(String text) {
    final valid = <String>{};
    final invalid = <String>[];
    for (final line in text.split(RegExp(r'[\r\n]+'))) {
      final content = line.trim();
      if (content.isEmpty || content.startsWith('#')) continue;
      for (final token in content.split(RegExp(r'[\s,;]+'))) {
        if (token.isEmpty) continue;
        final rule = normalize(token);
        if (rule == null) {
          invalid.add(token);
        } else {
          valid.add(rule);
        }
      }
    }
    return ImportResult(valid.toList(), invalid);
  }

  /// A plain-text list that [parseList] reads back.
  static String export(String groupName, Iterable<String> domains) =>
      '# Focus Lock domain list: $groupName\n${domains.join('\n')}\n';
}

class ImportResult {
  const ImportResult(this.domains, this.invalid);
  final List<String> domains;
  final List<String> invalid;
}
