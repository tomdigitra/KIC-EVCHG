// EV 충전기록 service worker
// 이 사이트(GitHub Pages)의 화면 파일만 캐시합니다.
// Apps Script, ImgBB, 잔디, CDN 등 다른 주소로 가는 요청은 건드리지 않습니다.
const CACHE = 'evchg-v1.2';
const SHELL = ['./', './index.html', './manifest.webmanifest',
  './icons/icon-192.png', './icons/icon-512.png', './icons/apple-touch-icon.png'];

self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', e => {
  e.waitUntil(caches.keys()
    .then(keys => Promise.all(keys.filter(k => k !== CACHE).map(k => caches.delete(k))))
    .then(() => self.clients.claim()));
});

self.addEventListener('fetch', e => {
  const req = e.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;   // 외부 요청은 그대로 통과
  if (!url.pathname.startsWith('/KIC-EVCHG/')) return;
  // 항상 최신 파일을 먼저 받고, 인터넷이 안 될 때만 저장본 사용
  e.respondWith(
    fetch(req).then(res => {
      if (res.ok) { const copy = res.clone(); caches.open(CACHE).then(c => c.put(req, copy)); }
      return res;
    }).catch(() => caches.match(req, { ignoreSearch: true }).then(r => r || caches.match('./index.html')))
  );
});
