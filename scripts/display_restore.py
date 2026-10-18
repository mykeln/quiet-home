#!/usr/bin/env python3
"""Restore the display overrides recorded before the 4K experiment."""
import re,time
from tv import ROOT,connect,shell,screenshot

def restore_display(d):
    folder=ROOT/'backups/4k-before'
    for setting in ('size','density'):
        path=folder/(setting+'.txt')
        if not path.exists():continue
        match=re.search(r'Override '+setting+r': ([0-9x]+)',path.read_text())
        print(shell(d,'wm '+setting+' '+(match.group(1) if match else 'reset')))

if __name__=='__main__':
    d=connect()
    try:
        restore_display(d)
        shell(d,'input keyevent KEYCODE_HOME');time.sleep(2)
        screenshot(d,ROOT/'screenshots/display-restored.png')
    finally:d.close()
