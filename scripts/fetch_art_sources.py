#!/usr/bin/env python3
"""Fetch catalog originals for a fresh clone; preserve source SHA-256 integrity."""
import hashlib,json,urllib.request
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
folder=ROOT/'art-curation/images';folder.mkdir(parents=True,exist_ok=True)
entries=json.loads((ROOT/'art-curation/selection.json').read_text())
for i,e in enumerate(entries,1):
 path=folder/(e['id']+'.jpg')
 if path.exists() and hashlib.sha256(path.read_bytes()).hexdigest()==e['sha256']:continue
 req=urllib.request.Request(e['url'],headers={'User-Agent':'QuietHome/1.0'})
 with urllib.request.urlopen(req,timeout=120) as response:data=response.read(32*1024*1024+1)
 if len(data)>32*1024*1024:raise ValueError('Image exceeds size limit: '+e['id'])
 if hashlib.sha256(data).hexdigest()!=e['sha256']:raise ValueError('Source changed; review before accepting: '+e['id'])
 path.write_bytes(data);print(f'{i}/{len(entries)} {e["id"]}',flush=True)
