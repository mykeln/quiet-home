#!/usr/bin/env bash
# Physical-light reproduction loop, adapted from diagnosing-bugs HITL template.
set -euo pipefail
cd "$(dirname "$0")/../.."
step() { printf '\n>>> %s\n' "$1"; read -r -p '    [Enter when done] ' reply; }
mkdir -p .tools/ambient-repro
step 'Confirm the room lights are ON.'
.venv/bin/python scripts/tv.py shell 'dumpsys activity org.myke.tv' > .tools/ambient-repro/on.txt
.venv/bin/python - <<'CHECK'
import re
from pathlib import Path
text=Path('.tools/ambient-repro/on.txt').read_text()
m=re.search(r'ArtLight active=true.*lux=([0-9.]+)',text)
if not m or float(m[1])<=0:
 raise SystemExit('FAIL: confirmed illuminated room still reports 0 lux; automatic mode is pinned to its darkness floor')
CHECK
step 'Turn the room lights OFF and confirm.'
sleep 8
.venv/bin/python scripts/tv.py shell 'dumpsys activity org.myke.tv' > .tools/ambient-repro/off.txt
.venv/bin/python - <<'PY'
import re
from pathlib import Path
values=[]
for state in ['on','off']:
 text=Path('.tools/ambient-repro/'+state+'.txt').read_text()
 m=re.search(r'ArtLight active=true.*lux=([0-9.]+).*applied=([0-9.]+)',text)
 if not m:raise SystemExit('FAIL: active artwork sensor state unavailable')
 values.append(tuple(map(float,m.groups())))
 print(state, 'lux=',values[-1][0], 'brightness=',values[-1][1])
if values[0][0]<=values[1][0] or values[0][1]<=values[1][1]:
 raise SystemExit('FAIL: switching lights off did not lower sensor lux and artwork brightness')
print('PASS: light change reached sensor and artwork brightness')
PY
