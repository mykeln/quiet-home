#!/usr/bin/env python3
"""Stream encoded 4K stills to Quiet Home's storage on the TV; only missing or changed files are sent."""
import json, socket, sys, tarfile, threading, time
from pathlib import Path
from tv import ROOT, connect, shell

REMOTE='/sdcard/Android/data/org.myke.tv/files/art-4k'
PORT=5566
local=Path(sys.argv[1]) if len(sys.argv)>1 else ROOT/'art-4k'
files={p.name:p for p in sorted(local.glob('*.mp4'))}
if not files:raise SystemExit(f'No encoded stills in {local}; run encode_art_4k first')
host=json.loads((ROOT/'preferences.json').read_text())['device']['ip']
d=connect()
try:
    shell(d,'mkdir -p '+REMOTE)
    remote={}
    for line in shell(d,f'cd {REMOTE} && stat -c "%n %s" *.mp4 2>/dev/null').splitlines():
        name,_,size=line.rpartition(' ')
        if size.isdigit():remote[name]=int(size)
    send=[p for n,p in files.items() if remote.get(n)!=p.stat().st_size]
    total=sum(p.stat().st_size for p in send)
    free=int(shell(d,f'df -k {REMOTE} | tail -1').split()[3])*1024
    print(f'{len(files)} local, {len(remote)} on TV, sending {len(send)} ({total/1e6:.0f} MB); {free/1e6:.0f} MB free on TV',flush=True)
    if not send:raise SystemExit(0)
    if total>free-300e6:raise SystemExit('Not enough free space on the TV; keep at least 300 MB free')
    result={}
    listener=threading.Thread(target=lambda:result.update(out=d.shell(f'nc -l -p {PORT} < /dev/null | tar -x -C {REMOTE}; echo rc=$?',read_timeout_s=7200,timeout_s=7200)))
    listener.start();time.sleep(2)
    started=time.time()
    with socket.create_connection((host,PORT),timeout=60) as sock:
        with sock.makefile('wb') as stream, tarfile.open(fileobj=stream,mode='w|') as tar:
            for i,path in enumerate(send,1):
                tar.add(path,arcname=path.name)
                if i%50==0:print(f'{i}/{len(send)}',flush=True)
        sock.shutdown(socket.SHUT_WR)
    listener.join()
    print(result.get('out','listener still running').strip(),f'{total/1e6/(time.time()-started):.1f} MB/s',flush=True)
finally:d.close()
d=connect()
try:
    after={}
    for line in shell(d,f'cd {REMOTE} && stat -c "%n %s" *.mp4').splitlines():
        name,_,size=line.rpartition(' ');after[name]=int(size)
finally:d.close()
mismatched=[n for n,p in files.items() if after.get(n)!=p.stat().st_size]
print(f'Verified {len(files)-len(mismatched)}/{len(files)} stills by size on the TV')
if mismatched:raise SystemExit('Mismatched: '+', '.join(mismatched[:20]))
