#!/usr/bin/env python3
"""Exercise the real 10-minute callback by aging only Quiet Home's saved timestamp.
Does not alter the TV clock, brightness, or other applications' settings.
"""
import sys,time,re,base64,shlex,xml.etree.ElementTree as ET
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from tv import connect,shell,screenshot
d=connect()
try:
 before=shell(d,'run-as org.myke.tv cat shared_prefs/art_rotation.xml')
 Path('.tools/rotation-timer-before.xml').write_text(before)
 root=ET.fromstring(before)
 old=root.find("string[@name='currentId']").text
 old_seen={x.text for x in root.find("set[@name='seen']")}
 shell(d,'am start -a android.settings.SETTINGS');time.sleep(1)
 shell(d,'am force-stop org.myke.tv')
 now=int(shell(d,'date +%s').strip())
 root.find("long[@name='changed']").set('value',str((now-575)*1000))
 encoded=base64.b64encode(ET.tostring(root,encoding='utf-8',xml_declaration=True)).decode()
 command='printf %s '+shlex.quote(encoded)+' | base64 -d > shared_prefs/art_rotation.xml'
 shell(d,'run-as org.myke.tv sh -c '+shlex.quote(command))
 shell(d,'am start -W -n org.myke.tv/.MainActivity');time.sleep(2)
 state=shell(d,'dumpsys activity org.myke.tv')
 assert 'current='+old in state,'Restart did not preserve current art'
 screenshot(d,'screenshots/rotation-timer-before.png')
 print('Restart restored history; waiting for the real timer callback',flush=True)
 deadline=time.monotonic()+45
 while time.monotonic()<deadline:
  time.sleep(2);state=shell(d,'dumpsys activity org.myke.tv')
  match=re.search(r'current=(\S+)',state)
  if match and match.group(1)!=old and match.group(1)!='fallback' and 'status=Ready' in state:
   after=ET.fromstring(shell(d,'run-as org.myke.tv cat shared_prefs/art_rotation.xml'))
   seen={x.text for x in after.find("set[@name='seen']")}
   assert old_seen<seen and len(seen)==len(old_seen)+1,'History was lost or repeated'
   screenshot(d,'screenshots/rotation-timer-pass.png');print('PASS: real timer advanced to unseen artwork; history survived restart');break
 else:raise AssertionError('Timer did not advance')
finally:d.close()
