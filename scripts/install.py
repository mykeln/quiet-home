#!/usr/bin/env python3
import time
from tv import ROOT,connect,shell,push,screenshot
d=connect()
try:
    push(d,ROOT/'launcher/app/build/outputs/apk/debug/app-debug.apk','/data/local/tmp/quiet-home.apk')
    result=shell(d,'pm install -r /data/local/tmp/quiet-home.apk');print(result)
    if 'Success' not in result:raise RuntimeError('Install failed')
    print(shell(d,'appops set org.myke.tv SYSTEM_ALERT_WINDOW allow'))
    print(shell(d,'am start -W -n org.myke.tv/.MainActivity'))
    time.sleep(5)
    shell(d,'input keyevent KEYCODE_HOME');time.sleep(2)
    screenshot(d,ROOT/'screenshots/launcher-installed.png')
finally:d.close()
