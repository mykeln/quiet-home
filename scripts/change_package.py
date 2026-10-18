#!/usr/bin/env python3
"""Journal a package disable before executing it; capture its resulting screen."""
import json, re, sys, time
from pathlib import Path
from tv import ROOT, connect, shell, screenshot

package=sys.argv[1]
if not re.fullmatch(r'[A-Za-z0-9_.]+',package):raise SystemExit('Invalid package')
backup=ROOT/(ROOT/'backups/latest.txt').read_text().strip()
original_disabled=set((backup/'disabled-packages.txt').read_text().splitlines())
if 'package:'+package in original_disabled:raise SystemExit('Already disabled before this task; preserved')
journal=backup/'disabled-by-us.json'
items=json.loads(journal.read_text())
if package not in items:items.append(package);journal.write_text(json.dumps(items,indent=2)+'\n')
d=connect()
try:
    output=shell(d,'pm disable-user --user 0 '+package);print(output)
    if 'disabled-user' not in output:raise RuntimeError('Disable failed; inspect journal')
    shell(d,'input keyevent KEYCODE_HOME');time.sleep(1)
    screenshot(d,ROOT/'screenshots'/('disabled-'+package+'.png'))
finally:d.close()
