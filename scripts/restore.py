#!/usr/bin/env python3
"""Re-enable only packages changed by us, restore original HOME, preserve app data."""
import json, sys, time
from pathlib import Path
from tv import ROOT,connect,shell,screenshot
from display_restore import restore_display
backup=Path(sys.argv[1]) if len(sys.argv)>1 else ROOT/(ROOT/'backups/latest.txt').read_text().strip()
d=connect()
try:
    # Stop the artwork wake handler before restoring the stock Home.
    print(shell(d,'am force-stop org.myke.tv'))
    if (backup/'quiet-home-overlay-before.txt').exists():
        print(shell(d,'appops set org.myke.tv SYSTEM_ALERT_WINDOW default'))
    for package in reversed(json.loads((backup/'disabled-by-us.json').read_text())):
        result=shell(d,'pm enable --user 0 '+package);print(result)
        if 'enabled' not in result:raise RuntimeError('Could not re-enable '+package)
    home=[s for s in (backup/'default-home.txt').read_text().splitlines() if '/' in s][-1]
    print(shell(d,'cmd package set-home-activity --user 0 '+home))
    restore_display(d)
    shell(d,'input keyevent KEYCODE_HOME');time.sleep(2)
    screenshot(d,ROOT/'screenshots/restored-home.png')
finally:d.close()
