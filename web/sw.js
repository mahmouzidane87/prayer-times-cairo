/* يعمل بدون إنترنت: الشبكة أولًا حتى تصل التحديثات، ثم النسخة المخزنة */
const CACHE='mawaqit-v2';
const SHELL=['./','index.html','privacy.html','manifest.webmanifest','icons/icon-192.png','icons/icon-512.png','adhan_main.mp3','adhan_fajr.mp3'];
self.addEventListener('install',e=>{e.waitUntil(caches.open(CACHE).then(c=>c.addAll(SHELL)).then(()=>self.skipWaiting()));});
self.addEventListener('activate',e=>{e.waitUntil(caches.keys().then(k=>Promise.all(k.filter(n=>n.startsWith('mawaqit-')&&n!==CACHE).map(n=>caches.delete(n)))).then(()=>self.clients.claim()));});
self.addEventListener('fetch',e=>{
  const r=e.request;
  const u=new URL(r.url);
  if(r.method!=='GET'||u.origin!==location.origin)return;
  if(u.pathname.endsWith('.mp3')){e.respondWith(audio(r));return;}
  if(r.headers.has('range'))return;
  e.respondWith(fetch(r).then(res=>{if(res.ok){const copy=res.clone();e.waitUntil(caches.open(CACHE).then(c=>c.put(r,copy)));}return res;})
    .catch(()=>caches.match(r,{ignoreSearch:true}).then(m=>m||(r.mode==='navigate'?caches.match('index.html'):Response.error()))));
});
/* المتصفح يطلب الصوت على أجزاء، فنقتطعها من النسخة المخزنة ليعمل دون إنترنت */
async function audio(r){
  const hit=await caches.match(r.url,{ignoreSearch:true});
  if(!hit)return fetch(r);
  const m=/bytes=(\d+)-(\d*)/.exec(r.headers.get('range')||'');
  if(!m)return hit;
  const b=await hit.blob(),from=+m[1],to=m[2]?Math.min(+m[2],b.size-1):b.size-1;
  return new Response(b.slice(from,to+1),{status:206,headers:{'Content-Type':'audio/mpeg','Content-Range':'bytes '+from+'-'+to+'/'+b.size,'Content-Length':String(to-from+1)}});
}
