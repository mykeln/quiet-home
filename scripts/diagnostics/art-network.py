#!/usr/bin/env python3
"""Device regression: Next painting must download and render an unseen catalog image."""
import sys,time,re
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from tv import connect,shell,screenshot
with_device=connect()
try:
 before=shell(with_device,'dumpsys activity org.myke.tv')
 old=re.search(r'current=(\S+)',before)
 for key in ['KEYCODE_HOME','KEYCODE_DPAD_CENTER','KEYCODE_DPAD_DOWN','KEYCODE_DPAD_DOWN','KEYCODE_DPAD_CENTER']:
  shell(with_device,'input keyevent '+key);time.sleep(.3)
 for _ in range(20):
  time.sleep(1);state=shell(with_device,'dumpsys activity org.myke.tv')
  new=re.search(r'current=(\S+)',state)
  if new and new.group(1)!='fallback' and (not old or new.group(1)!=old.group(1)) and 'status=Ready' in state:
   screenshot(with_device,Path('screenshots/rotation-network-pass.png'));print('PASS: unseen museum image rendered',new.group(1));break
 else:
  screenshot(with_device,Path('screenshots/rotation-network-fail.png'))
  raise SystemExit('FAIL: no new museum image rendered')
finally:with_device.close()
