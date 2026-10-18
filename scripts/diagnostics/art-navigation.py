#!/usr/bin/env python3
"""Verify actual D-pad navigation, exact previous image, forward history, and night level."""
import sys,time,re
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from tv import connect,shell,screenshot

def state(d):
 text=shell(d,'dumpsys activity org.myke.tv')
 return text,re.search(r'current=(\S+)',text).group(1),int(re.search(r'seen=(\d+)',text).group(1))

def move(d,key,expected=None):
 old=state(d)[1];shell(d,'input keyevent '+key)
 for _ in range(30):
  time.sleep(1);text,current,count=state(d)
  if 'status=Ready' in text and current!=old:
   if expected is not None:assert current==expected,(expected,current)
   return text,current,count
 raise AssertionError('Navigation did not finish')

d=connect()
try:
 shell(d,'input keyevent KEYCODE_HOME');time.sleep(1)
 text,a,seen=state(d)
 assert 'window=0.2 ' in text and 'night=0.2' in text,text[-800:]
 b=move(d,'KEYCODE_DPAD_RIGHT')[1];screenshot(d,'screenshots/navigation-right.png')
 text,back,count=move(d,'KEYCODE_DPAD_LEFT',a);screenshot(d,'screenshots/navigation-left.png')
 text,forward,count=move(d,'KEYCODE_DPAD_RIGHT',b);screenshot(d,'screenshots/navigation-forward.png')
 assert count==seen+1,'History revisits changed unique seen count'
 changed=int(re.search(r'changed=(\d+)',text).group(1));nxt=int(re.search(r'next=(\d+)',text).group(1))
 assert nxt-changed==600000,'Interval is not 10 minutes'
 print('PASS: Right new, Left exact previous, Right exact forward, seen history unchanged on revisit, 10-minute interval, scheduled 20%')
finally:d.close()
