"""Package an explicit source allowlist plus installed locked dependencies; never local data."""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

root = Path(__file__).resolve().parent
files = [
    'package.json', 'package-lock.json', 'cli.ts', 'server.ts', 'admin.ts',
    'pairing.ts', 'chunks.ts', 'operator-lock.ts', 'device-settings.ts', 'live-control.ts', 'quota.ts', 'https-config.ts', 'https.example.json', 'HTTPS.md',
    'zerotrust-gui.ps1', 'zerotrust-gui.cmd', 'README.md',
]
if not (root / 'node_modules/qrcode/package.json').is_file():
    raise SystemExit('Run npm ci --ignore-scripts first')
paths = [root / name for name in files]
paths += [p for p in (root / 'node_modules').rglob('*') if p.is_file() and not p.is_symlink() and '.bin' not in p.parts]
if any(not p.is_file() for p in paths):
    raise SystemExit('Missing required package source')
output = root.parent / 'dist'
output.mkdir(exist_ok=True)
target = output / 'zerotrust-windows-qr.zip'
with ZipFile(target, 'w', ZIP_DEFLATED) as archive:
    for path in sorted(paths):
        archive.write(path, 'server/' + path.relative_to(root).as_posix())
with ZipFile(target) as archive:
    assert archive.testzip() is None
    assert all(not name.startswith(('server/storage/', 'server/secrets/')) for name in archive.namelist())
    assert 'server/https.local.json' not in archive.namelist()
print('Created dist/zerotrust-windows-qr.zip (source and locked dependencies only)')
