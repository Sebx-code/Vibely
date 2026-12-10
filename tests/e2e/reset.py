"""Reset only this task's local demo project, never a remote Firebase project."""
import urllib.request
from pathlib import Path
for url in ['http://127.0.0.1:9099/emulator/v1/projects/demo-tinder-e2e/accounts','http://127.0.0.1:8085/emulator/v1/projects/demo-tinder-e2e/databases/(default)/documents']:
    with urllib.request.urlopen(urllib.request.Request(url,method='DELETE'),timeout=30) as response:
        assert response.status==200
for path in Path('/tmp/tinder-e2e-photos').glob('*'):
    if path.is_file(): path.unlink()
for name in ['tinder-e2e-accounts.json','tinder-e2e-continue']:
    Path('/tmp',name).unlink(missing_ok=True)
print('Local demo fixtures reset')
