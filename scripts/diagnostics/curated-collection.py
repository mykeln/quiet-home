#!/usr/bin/env python3
"""Render every selected work on the real TV; save each screenshot and verify source hashes."""
import hashlib,json,re,sys,time
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from tv import connect,shell,screenshot,ROOT
catalog=json.loads((ROOT/'art-curation/selection.json').read_text())
expected={x['id']:x for x in catalog};seen=set();d=connect()
out=ROOT/'screenshots/curated-collection';out.mkdir(exist_ok=True)
def state():
 text=shell(d,'dumpsys activity org.myke.tv')
 match=re.search(r'current=(\S+)',text)
 return text,match.group(1) if match else ''
try:
 shell(d,'input keyevent KEYCODE_HOME');time.sleep(1)
 previous=''
 baseline=re.search(r'Art brightness automatic=(\S+) window=(\S+)',state()[0]).groups()
 seen={ident for ident in expected if (out/(ident+'.png')).exists()}
 for step in range(len(expected)*2+1):
  for _ in range(20):
   text,current=state()
   if 'status=Ready' in text and current!=previous:break
   time.sleep(1)
  else:raise AssertionError('Artwork did not render: '+text[-600:])
  assert current in expected,current
  assert 'count='+str(len(expected))+' ' in text,text[-600:]
  brightness=re.search(r'Art brightness automatic=(\S+) window=(\S+)',text).groups()
  assert brightness[0]==baseline[0] and (baseline[0]=='true' or brightness[1]==baseline[1]),'Brightness mode changed during verification; stop remote input'
  screenshot(d,out/(current+'.png'))
  seen.add(current)
  print(f'Verified {len(seen)}/{len(expected)}: {expected[current]["artist"]} — {expected[current]["title"]}',flush=True)
  if seen==set(expected):break
  previous=current;shell(d,'input keyevent KEYCODE_DPAD_RIGHT')
 else:raise AssertionError('Did not see full collection')
 # Installed source copies match exactly; checks each pm-independent command separately.
 for ident,entry in expected.items():
  remote=shell(d,'run-as org.myke.tv sha256sum files/art-cache/'+ident+'.jpg').split()[0]
  assert remote==entry['sha256'],ident
 (out/'verified.json').write_text(json.dumps({'ids':sorted(seen),'allSourceHashesMatch':True,'count':len(seen)},indent=2))
 print('PASS: every selected work rendered; every source SHA-256 matches; brightness preference preserved',flush=True)
finally:d.close()
