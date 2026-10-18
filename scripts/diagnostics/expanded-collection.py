#!/usr/bin/env python3
"""Representative TV check; preserve brightness and append to existing viewing history."""
import sys,json,time,re,base64,shlex,xml.etree.ElementTree as ET
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from tv import connect,shell,screenshot,ROOT
out=ROOT/'screenshots/expanded-collection';out.mkdir(exist_ok=True)
action=sys.argv[1];expected_count=len(json.loads((ROOT/'art-curation/selection.json').read_text()));d=connect()
try:
 before=shell(d,'dumpsys activity org.myke.tv')
 baseline=re.search(r'Art brightness automatic=(\S+) window=(\S+)',before).groups()
 if action=='select':
  ident=sys.argv[2];entry=next(e for e in json.loads((ROOT/'art-curation/selection.json').read_text()) if e['id']==ident)
  shell(d,'am force-stop org.myke.tv')
  xml=shell(d,'run-as org.myke.tv cat shared_prefs/art_rotation.xml')
  (out/(ident+'-preferences-before.xml')).write_text(xml)
  root=ET.fromstring(xml);fields={e.attrib['name']:e for e in root}
  trail=json.loads(fields['trail'].text);trail.append(ident);trail=trail[-2048:]
  fields['trail'].text=json.dumps(trail);fields['trailPosition'].set('value',str(len(trail)-1))
  fields['currentId'].text=ident;fields['changed'].set('value',str(int(time.time()*1000)))
  seen=fields['seen']
  if ident not in [s.text for s in seen]:ET.SubElement(seen,'string').text=ident
  data=base64.b64encode(ET.tostring(root,encoding='utf-8',xml_declaration=True)).decode()
  cmd='printf %s '+shlex.quote(data)+' | base64 -d > shared_prefs/art_rotation.xml'
  shell(d,'run-as org.myke.tv sh -c '+shlex.quote(cmd))
  shell(d,'am start -W -n org.myke.tv/.MainActivity')
  name=ident
 else:
  shell(d,'input keyevent '+{'left':'KEYCODE_DPAD_LEFT','right':'KEYCODE_DPAD_RIGHT','home':'KEYCODE_HOME'}[action]);name=action
 for _ in range(90):
  time.sleep(1);state=shell(d,'dumpsys activity org.myke.tv')
  if 'status=Ready' in state and ('count='+str(expected_count)+' ') in state:break
 else:raise AssertionError('Playback did not become ready: '+state[-1500:])
 assert re.search(r'Art brightness automatic=(\S+) window=(\S+)',state).groups()==baseline
 assert 'Artwork bitmap=3840x2160' in state
 current=re.search(r'ArtRotation .* current=(\S+)',state).group(1)
 if action=='select':assert current==ident,(ident,current)
 (out/(name+'.txt')).write_text(state)
 screenshot(d,out/(name+'.png'))
 entry=next(e for e in json.loads((ROOT/'art-curation/selection.json').read_text()) if e['id']==current)
 digest=shell(d,'run-as org.myke.tv sha256sum files/art-cache/'+current+'.jpg').split()[0]
 assert digest==entry['sha256']
 print(json.dumps({'action':action,'current':current,'brightness':baseline,'sha256Matches':True,'bitmap':'3840x2160'}))
finally:d.close()
