// Busca sempre a versão nova na internet; usa a cópia salva só se estiver sem conexão.
const CACHE='cyber-v155';
self.addEventListener('install',e=>self.skipWaiting());
self.addEventListener('activate',e=>e.waitUntil(caches.keys().then(ks=>Promise.all(ks.filter(k=>k!==CACHE).map(k=>caches.delete(k)))).then(()=>self.clients.claim())));
self.addEventListener('fetch',e=>{
  // testes de ping e pedidos ao servidor não são guardados: enchiam a memória do navegador
  if(e.request.method!=='GET'||e.request.cache==='no-store')return;
  const u=new URL(e.request.url);if(u.origin!==location.origin&&!/(^|\.)(jsdelivr\.net|cloudflare\.com|unpkg\.com|googleapis\.com|gstatic\.com)$/.test(u.hostname))return;
  e.respondWith(fetch(e.request).then(r=>{const c=r.clone();caches.open(CACHE).then(k=>k.put(e.request,c)).catch(()=>{});return r}).catch(()=>caches.match(e.request)));
});
