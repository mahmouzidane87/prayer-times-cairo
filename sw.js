/* ==========================================================================
   Service Worker — مواقيت الصلاة
   يخزّن الصفحة والأصول (أيقونات + صور + أصوات) ليعمل التطبيق بدون إنترنت.
   غيّر رقم النسخة في CACHE عند أي تحديث كبير للملفات.
   ========================================================================== */
const CACHE = 'mawaqit-pwa-v1';

const CORE = [
  './',
  './index.html',
  './manifest.webmanifest',
  './icon-192.png',
  './icon-512.png',
  './icon-maskable-512.png',
  './apple-touch-icon.png',
  './splash-1170x2532.png'
];

/* التثبيت: تخزين هيكل التطبيق */
self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE)
      .then((cache) => Promise.all(
        CORE.map((url) => cache.add(new Request(url, { cache: 'reload' })).catch(() => null))
      ))
      .then(() => self.skipWaiting())
  );
});

/* التنشيط: مسح النسخ القديمة */
self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

/* الجلب */
self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET') return;

  let url;
  try { url = new URL(req.url); } catch (e) { return; }
  if (url.protocol !== 'http:' && url.protocol !== 'https:') return;

  /* طلبات التنقل: الشبكة أولاً ثم الكاش (يعمل بدون نت) */
  if (req.mode === 'navigate') {
    event.respondWith(
      fetch(req)
        .then((res) => {
          const copy = res.clone();
          caches.open(CACHE).then((c) => c.put('./index.html', copy)).catch(() => {});
          return res;
        })
        .catch(() => caches.match('./index.html').then((hit) => hit || caches.match('./')))
    );
    return;
  }

  /* بقية الطلبات: الكاش أولاً ثم الشبكة */
  event.respondWith(
    caches.match(req).then((hit) => {
      if (hit) return hit;
      return fetch(req)
        .then((res) => {
          const cacheable = res && (res.ok || res.type === 'opaque') &&
            (url.origin === self.location.origin ||
              /\.(png|jpe?g|webp|gif|svg|woff2?|ttf|mp3|json)$/i.test(url.pathname));
          if (cacheable) {
            const copy = res.clone();
            caches.open(CACHE).then((c) => c.put(req, copy)).catch(() => {});
          }
          return res;
        })
        .catch(() => hit);
    })
  );
});
