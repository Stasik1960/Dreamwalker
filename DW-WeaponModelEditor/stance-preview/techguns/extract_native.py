import json, re, subprocess, zipfile, shutil
from pathlib import Path
root = Path(r'E:\DreamWalker\.local\weaponeditor')
jar = root / 'techguns-review/Techguns.beta.1.2_alphatest4.1.jar'
out = root / 'techguns-import'
text = (out/'clientproxy.javap.txt').read_text(encoding='utf-8-sig')
blocks = re.split(r'(?m)(?=^\s*\d+: getstatic\s+#\d+\s+// Field techguns/TGuns\.)', text)
items = []
for block in blocks[1:]:
    block = block.split('MinecraftForgeClient.registerItemRenderer:', 1)[0]
    field = re.search(r'Field techguns/TGuns\.(\w+):', block).group(1)
    renderer = re.search(r'// class (techguns/client/renderer/item/\w+)', block)
    models = re.findall(r'// class (techguns/client/models/\w+)', block)
    texture = re.search(r'// String (textures/guns/[^\s]+)', block)
    if not (renderer and models and texture):
        print('UNRESOLVED', field); continue
    slug = re.sub(r'(?<!^)(?=[A-Z])', '_', field).lower()
    items.append(dict(slug=slug, name=field, modelClass=models[0].replace('/','.'), nestedModelClass=models[1].replace('/','.') if len(models)>1 else None, rendererClass=renderer[1].replace('/','.'), texturePath='assets/techguns/'+texture[1], partCount=None, modelArgument='models/guns/grenadelauncher.obj' if models[0].endswith('/ModelModel') else None))
with zipfile.ZipFile(jar) as z:
    names = set(z.namelist())
    classes = {i['modelClass'].replace('.','/') for i in items} | {i['nestedModelClass'].replace('.','/') for i in items if i['nestedModelClass']} | {'techguns/client/models/ModelMultipart'}
    for c in sorted(classes):
        target = out/'native'/f'{c}.class'; target.parent.mkdir(parents=True,exist_ok=True); target.write_bytes(z.read(c+'.class'))
    for i in items:
        p=i['texturePath']
        if p not in names:
            matches = [n for n in names if n.lower() == p.lower()]
            if len(matches) != 1: print('MISSING TEXTURE',i['slug'],p); continue
            i['texturePath'] = p = matches[0]
        target=out/'native'/p; target.parent.mkdir(parents=True,exist_ok=True); target.write_bytes(z.read(p))
    for p in sorted(n for n in names if n == 'assets/techguns/models/guns/grenadelauncher.obj' or n == 'assets/techguns/sounds.json' or n.startswith('assets/techguns/sounds/') and n.endswith('.ogg')):
        target = out/'native'/p; target.parent.mkdir(parents=True,exist_ok=True); target.write_bytes(z.read(p))
    p = 'techguns/client/renderer/TGRenderHelper.class'
    target = out/'native'/p; target.parent.mkdir(parents=True,exist_ok=True); target.write_bytes(z.read(p))
(out/'native_items.json').write_text(json.dumps({'items':items},indent=2),encoding='utf-8')
print('registrations',len(items),'model classes',len(classes),'textures',len({i['texturePath'] for i in items}))
print('classes:', ', '.join(sorted(classes)))
