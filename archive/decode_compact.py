#!/usr/bin/env python3
import base64
from pathlib import Path
parts = sorted(Path('.').glob('apply_four_compact.part.*'))
if not parts:
    raise SystemExit('missing apply_four_compact.part.*')
b64 = ''.join(p.read_text().strip() for p in parts)
Path('apply_four_compact.py').write_bytes(base64.b64decode(b64))
print('decoded apply_four_compact.py from', len(parts), 'parts')
