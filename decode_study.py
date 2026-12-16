#!/usr/bin/env python3
import base64
from pathlib import Path
parts = sorted(Path('.').glob('apply_study_logic.part.*'))
if not parts:
    raise SystemExit('missing apply_study_logic.part.*')
b64 = ''.join(p.read_text().strip() for p in parts)
Path('apply_study_logic.py').write_bytes(base64.b64decode(b64))
print('decoded apply_study_logic.py from', len(parts), 'parts')
