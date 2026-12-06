import 'models.dart';

/// Starter website groups created on first launch. Each covers the main site plus the domains
/// its apps and embedded players load from, so blocking the group actually stops the content.
const List<BlockGroup> defaultDomainGroups = [
  BlockGroup(id: 'youtube', name: 'YouTube', items: [
    'youtube.com', 'youtu.be', 'youtube-nocookie.com', 'youtubei.googleapis.com', 'googlevideo.com', 'ytimg.com',
  ]),
  BlockGroup(id: 'instagram', name: 'Instagram', items: ['instagram.com', 'cdninstagram.com', 'ig.me']),
  BlockGroup(id: 'tiktok', name: 'TikTok', items: [
    'tiktok.com', 'tiktokv.com', 'tiktokcdn.com', 'tiktokcdn-us.com', 'byteoversea.com', 'ibytedtos.com', 'musical.ly',
  ]),
  BlockGroup(id: 'reddit', name: 'Reddit', items: ['reddit.com', 'redd.it', 'redditmedia.com', 'redditstatic.com']),
  BlockGroup(id: 'x', name: 'X (Twitter)', items: ['x.com', 'twitter.com', 'twimg.com', 't.co']),
  BlockGroup(id: 'facebook', name: 'Facebook', items: ['facebook.com', 'fb.com', 'fbcdn.net', 'fb.watch', 'messenger.com']),
];

FocusConfig initialConfig() => const FocusConfig(appGroups: [], domainGroups: defaultDomainGroups, lastMinutes: 60);
