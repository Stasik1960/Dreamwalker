"""Publish the existing bytecode-checked Combat Shotgun probe; no other gun is inferred."""
from pathlib import Path
import json
import shutil
import zipfile

root = Path(r'E:\DreamWalker\.local\weaponeditor')
review = root / 'techguns-review'
out = root / 'techguns-import'
dest = out / 'assets' / 'combat_shotgun'
dest.mkdir(parents=True, exist_ok=True)
obj = (review / 'probe' / 'combat_shotgun.obj').read_text(encoding='utf-8')
obj = obj.replace('mtllib combat_shotgun.mtl', 'mtllib model.mtl').replace('g body', 'g part_0').replace('g pump', 'g part_1')
assert {line for line in obj.splitlines() if line.startswith('g ')} == {'g part_0', 'g part_1'}
(dest / 'model.obj').write_text(obj, encoding='utf-8')
(dest / 'model.mtl').write_text('newmtl texture\nKd 1 1 1\nmap_Kd texture.png\n', encoding='utf-8')
with zipfile.ZipFile(review / 'Techguns.beta.1.2_alphatest4.1.jar') as jar:
    png = jar.read('assets/techguns/textures/guns/combatShotgun.png')
assert png == (review / 'probe' / 'combatShotgun.png').read_bytes()
(dest / 'texture.png').write_bytes(png)
data = json.loads((review / 'motion' / 'tracks.json').read_text(encoding='utf-8'))
for name, groups in data['clips'].items():
    data['clips'][name] = {'part_0': groups['body'], 'part_1': groups['pump']}
assert set(data['clips']) == {'Fire_1P', 'Fire_3P', 'Reload_1P', 'Reload_3P'}
assert len(data['times']) == 210
assert all(len(frames) == 210 and all(len(m) == 16 for m in frames) for groups in data['clips'].values() for frames in groups.values())
(dest / 'tracks.json').write_text(json.dumps(data, separators=(',', ':')), encoding='utf-8')
items = {'items': [{'slug': 'combat_shotgun', 'name': 'Combat Shotgun', 'twoHanded': True, 'fire': 12, 'reload': 50, 'automatic': False, 'front': [1, 0, 0]}]}
(out / 'items.json').write_text(json.dumps(items, separators=(',', ':')), encoding='utf-8')
print('PASS: Combat Shotgun: 2 groups; original texture matches JAR; 4 clips x 2 groups x 210 matrices.')
