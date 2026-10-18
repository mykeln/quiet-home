#!/usr/bin/env python3
"""Validate reviewed local originals and build a mixed bundled/on-demand catalog."""
import hashlib,json,re,shutil
from pathlib import Path
from PIL import Image
ROOT=Path(__file__).resolve().parents[1];source=ROOT/'art-curation'
entries=json.loads((source/'selection.json').read_text());assert entries,'Empty collection'
seen=set();verified=[];bundled=set()
for entry in entries:
 ident=entry['id'];assert re.fullmatch(r'[a-zA-Z0-9_-]+',ident) and ident not in seen,ident;seen.add(ident)
 path=source/'images'/(ident+'.jpg')
 assert hashlib.sha256(path.read_bytes()).hexdigest()==entry['sha256'],f'Changed source: {ident}'
 assert path.stat().st_size<=32*1024*1024
 with Image.open(path) as image:
  w,h=image.size;assert [w,h]==[entry['width'],entry['height']],ident;image.verify()
 l,t,r,b=entry.get('crop',[0,0,1,1]);assert 0<=l<r<=1 and 0<=t<b<=1,ident
 usable=min(w*(r-l),h*(b-t)*16/9);assert usable>=1920,f'Source below 1080p: {ident}'
 entry['usable16x9Width']=int(usable)
 assert entry.get('bundled') or entry['url'].startswith('https://'),ident
 if entry.get('bundled'):bundled.add(ident);verified.append((path,entry))
# Only the offline seed collection goes into the APK. The rest download on demand.
target=ROOT/'launcher/app/src/main/assets/art/collection';target.mkdir(exist_ok=True)
for path,entry in verified:shutil.copy2(path,target/path.name)
for old in target.glob('*.jpg'):
 if old.stem not in bundled:old.unlink()
(ROOT/'launcher/app/src/main/assets/art/catalog.json').write_text(json.dumps(entries,ensure_ascii=False,indent=2)+'\n')
print(f'Validated {len(entries)} originals; {len(bundled)} bundled, {len(entries)-len(bundled)} on demand; usable crops >=1920×1080')
