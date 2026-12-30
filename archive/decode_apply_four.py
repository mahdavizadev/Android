#!/usr/bin/env python3
import base64
from pathlib import Path
parts = sorted(Path('.').glob('apply_four_features.py.b64.*'))
b64 = ''.join(p.read_text().strip() for p in parts)
Path('apply_four_features.py').write_bytes(base64.b64decode(b64))
print('Decoded apply_four_features.py from', len(parts), 'parts,', len(b64), 'b64 chars')
