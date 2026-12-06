import 'package:flutter_test/flutter_test.dart';
import 'package:focus_lock/src/domain/domain_rules.dart';

void main() {
  group('DomainRules.normalize', () {
    test('lowercases and trims', () => expect(DomainRules.normalize('  YouTube.COM. '), 'youtube.com'));

    test('reduces URLs to their host', () {
      expect(DomainRules.normalize('https://www.youtube.com/watch?v=abc'), 'www.youtube.com');
      expect(DomainRules.normalize('http://user@reddit.com:443/r/all'), 'reddit.com');
    });

    test('keeps the wildcard prefix', () => expect(DomainRules.normalize('*.Example.com'), '*.example.com'));

    test('rejects invalid input', () {
      for (final bad in ['', 'localhost', 'bad_domain.com', '-start.com', 'a..b.com', '*.com']) {
        expect(DomainRules.normalize(bad), isNull, reason: bad);
      }
    });

    test('matches the Kotlin implementation on the brief examples', () {
      const input = ['youtube.com', 'www.youtube.com', 'instagram.com', 'tiktok.com', 'reddit.com', 'x.com'];
      expect(input.map(DomainRules.normalize), input);
    });
  });

  group('DomainRules.parseList', () {
    test('accepts lines, commas and spaces and removes duplicates', () {
      final r = DomainRules.parseList('youtube.com\nreddit.com, x.com  tiktok.com\nyoutube.com');
      expect(r.domains, ['youtube.com', 'reddit.com', 'x.com', 'tiktok.com']);
      expect(r.invalid, isEmpty);
    });

    test('reports invalid entries and ignores comments', () {
      final r = DomainRules.parseList('# my list\nyoutube.com\nnot_valid\n\n');
      expect(r.domains, ['youtube.com']);
      expect(r.invalid, ['not_valid']);
    });

    test('export output imports back unchanged', () {
      const domains = ['youtube.com', '*.reddit.com'];
      expect(DomainRules.parseList(DomainRules.export('Test', domains)).domains, domains);
    });
  });
}
