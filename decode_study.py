#!/usr/bin/env python3
import base64
import lzma
from pathlib import Path
parts = sorted(Path('.').glob('apply_study_logic.py.lzma.b64.*'))
if not parts:
    raise SystemExit('missing apply_study_logic.py.lzma.b64.*')
b64 = ''.join(p.read_text().strip() for p in parts)
data = base64.b64decode(b64)
Path('apply_study_logic.py').write_bytes(lzma.decompress(data))
print('decoded apply_study_logic.py from', len(parts), 'parts')
