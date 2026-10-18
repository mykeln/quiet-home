#!/usr/bin/env python3
"""Small Python ADB client. Each shell request is a separate ADB call."""
import argparse, base64, hashlib, json, shlex, sys, time
from pathlib import Path
from adb_shell.adb_device import AdbDeviceTcp
from adb_shell.auth.sign_pythonrsa import PythonRSASigner

ROOT = Path(__file__).resolve().parents[1]

def connect():
    key = ROOT / '.adbkeys/adbkey'
    signer = PythonRSASigner(Path(str(key)+'.pub').read_text(), key.read_text())
    host = json.loads((ROOT/'preferences.json').read_text())['device']['ip']
    device = AdbDeviceTcp(host, 5555, default_transport_timeout_s=30)
    device.connect(rsa_keys=[signer], auth_timeout_s=60)
    return device

def shell(d, command):
    return d.shell(command, read_timeout_s=60, timeout_s=180)

def screenshot(d, path):
    path = Path(path); path.parent.mkdir(parents=True, exist_ok=True)
    data = d.shell('screencap -p', decode=False, read_timeout_s=60, timeout_s=120)
    if not data.startswith(b'\x89PNG\r\n\x1a\n'):
        raise RuntimeError('Screenshot did not return PNG data')
    path.write_bytes(data)
    print(path)

def push(d, local, remote):
    data = Path(local).read_bytes()
    temp = remote+'.b64'
    shell(d, 'printf %s '+shlex.quote('')+' > '+shlex.quote(temp))
    encoded = base64.b64encode(data).decode()
    for i in range(0,len(encoded),48000):
        shell(d, 'printf %s '+shlex.quote(encoded[i:i+48000])+' >> '+shlex.quote(temp))
        if i % 480000 == 0: print(f'Transferred {i}/{len(encoded)} base64 bytes', flush=True)
    shell(d, 'base64 -d '+shlex.quote(temp)+' > '+shlex.quote(remote))
    actual = shell(d, 'md5sum '+shlex.quote(remote)).split()[0]
    expected = hashlib.md5(data).hexdigest()
    if actual != expected: raise RuntimeError(f'MD5 mismatch: {actual} != {expected}')
    shell(d, 'rm '+shlex.quote(temp))
    print('MD5 verified:',actual)

def main():
    p=argparse.ArgumentParser(); s=p.add_subparsers(dest='action',required=True)
    a=s.add_parser('shell');a.add_argument('command')
    a=s.add_parser('screenshot');a.add_argument('path')
    a=s.add_parser('push');a.add_argument('local');a.add_argument('remote')
    a=s.add_parser('key');a.add_argument('key');a.add_argument('--screenshot')
    args=p.parse_args();d=connect()
    try:
        if args.action=='shell': print(shell(d,args.command),end='')
        elif args.action=='screenshot': screenshot(d,args.path)
        elif args.action=='push': push(d,args.local,args.remote)
        elif args.action=='key':
            print(shell(d,'input keyevent '+shlex.quote(args.key)),end='')
            if args.screenshot: time.sleep(1);screenshot(d,args.screenshot)
    finally:d.close()

if __name__=='__main__':main()
