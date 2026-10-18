#!/usr/bin/env python3
"""Download and decode catalog candidates; retain a local audit copy, not TV bulk assets."""
import os,json,urllib.request,hashlib,time,collections,concurrent.futures,unicodedata,re,threading
from pathlib import Path
from PIL import Image,ImageOps
ROOT=Path(__file__).resolve().parents[1];D=ROOT/'.tools/expanded-art';images=ROOT/'art-curation/images';previews=D/'previews';previews.mkdir(exist_ok=True)
records=D/'validated';records.mkdir(exist_ok=True);failures=D/'failures';failures.mkdir(exist_ok=True)
items=json.loads((D/'candidates.json').read_text())
items=items[int(os.environ.get('ART_MIN_INDEX','0')):]
if os.environ.get('PAINTINGS_ONLY'):items=[e for e in items if e.get('category') not in ['print','drawing','photograph']]
limit=int(os.environ.get('ART_LIMIT','1100'))
def get(e):
 ident=e['id'];record=records/(ident+'.json');path=images/(ident+'.jpg')
 if record.exists():return json.loads(record.read_text())
 if (failures/(ident+'.txt')).exists():return None
 try:
  if not path.exists():
   request=urllib.request.Request(e['url'],headers={'User-Agent':'QuietHome/1.0 (personal artwork display)'})
   with urllib.request.urlopen(request,timeout=90) as r:data=r.read(32*1024*1024+1)
   if len(data)>32*1024*1024:raise ValueError('Image over 32MiB')
   part=path.with_suffix('.part');part.write_bytes(data);part.replace(path)
  with Image.open(path) as im:
   w,h=im.size;im.load();crop=e.get('crop',[0,0,1,1]);l,t,r,b=crop
   usable=min(w*(r-l),h*(b-t)*16/9)
   if usable<1920:raise ValueError(f'Usable crop too small: {w}x{h}')
   im=im.crop((int(l*w),int(t*h),int(r*w),int(b*h)))
   preview=ImageOps.fit(im.convert('RGB'),(400,225),Image.Resampling.LANCZOS);preview.save(previews/(ident+'.jpg'),quality=85)
  e=dict(e,width=w,height=h,usable16x9Width=int(usable),sha256=hashlib.sha256(path.read_bytes()).hexdigest(),verifiedOn='2026-10-17',verification='Full-resolution image downloaded and decoded locally')
  record.write_text(json.dumps(e,ensure_ascii=False,indent=2));return e
 except Exception as ex:
  (failures/(ident+'.txt')).write_text(str(ex));return None
# Keep source priority; cap any fallback artist at 35, while retaining exact named artists.
counts=collections.Counter();jobs=[]
for e in items:
 key=e['artist'];cap=1000 if e.get('requestedArtist') else 35
 if counts[key]>=cap:continue
 counts[key]+=1;jobs.append(e)
results=[];done=0;pool=concurrent.futures.ThreadPoolExecutor(max_workers=10);it=iter(jobs);pending={pool.submit(get,next(it)) for _ in range(min(10,len(jobs)))}
while pending:
 finished,pending=concurrent.futures.wait(pending,return_when=concurrent.futures.FIRST_COMPLETED)
 for f in finished:
  result=f.result();done+=1
  if result:results.append(result)
  if done%25==0:print('Processed',done,'verified',len(results),flush=True)
  if len(results)<limit:
   try:pending.add(pool.submit(get,next(it)))
   except StopIteration:pass
pool.shutdown();results.sort(key=lambda e:(-e['score'],e['id']));(D/'verified.json').write_text(json.dumps(results,ensure_ascii=False,indent=2)+'\n');print('VERIFIED',len(results),flush=True)
