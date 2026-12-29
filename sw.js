const cacheName='sgl-iphone-09147a20a6a08c77';
const local=new URL('./',self.location.href);
self.addEventListener('install',event=>event.waitUntil((async()=>{
  const response=await fetch('files.json',{cache:'reload'});
  if(!response.ok) throw Error('Missing offline file list');
  const files=await response.json();
  const cache=await caches.open(cacheName);
  await cache.addAll(files.map(name=>new Request(new URL(name,local),{cache:'reload'})));
})()));
self.addEventListener('activate',event=>event.waitUntil((async()=>{
  for(const key of await caches.keys()) if(key.startsWith('sgl-iphone-') && key!==cacheName) await caches.delete(key);
  await self.clients.claim();
})()));
self.addEventListener('fetch',event=>{
  const req=event.request;
  if(req.method!=='GET'||!req.url.startsWith(local.href))return;
  event.respondWith((async()=>{
    const cache=await caches.open(cacheName);
    const hit=await cache.match(req,{ignoreSearch:true});
    if(!hit)return fetch(req);
    // Safari requests audio using byte ranges, including when offline.
    const range=req.headers.get('Range');
    if(!range)return hit;
    const body=await hit.arrayBuffer(),size=body.byteLength;
    const parts=/^bytes=(\d*)-(\d*)$/.exec(range);
    if(!parts)return fetch(req);
    const start=parts[1]?Number(parts[1]):Math.max(0,size-Number(parts[2]));
    const end=parts[1]&&parts[2]?Math.min(Number(parts[2]),size-1):size-1;
    if(start>end)return new Response(null,{status:416,headers:{'Content-Range':'bytes */'+size}});
    return new Response(body.slice(start,end+1),{status:206,headers:{
      'Content-Type':hit.headers.get('Content-Type')||'audio/mp4',
      'Content-Length':String(end-start+1),'Content-Range':'bytes '+start+'-'+end+'/'+size,'Accept-Ranges':'bytes'
    }});
  })());
});
