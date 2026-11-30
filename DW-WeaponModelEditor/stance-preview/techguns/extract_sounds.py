import json,re
from pathlib import Path
root=Path(r'E:\DreamWalker\.local\weaponeditor\techguns-import')
data=json.loads((root/'native_items.json').read_text())
text=(root/'tguns.javap.txt').read_text(encoding='utf-8-sig')
blocks=re.split(r'(?m)^\s*\d+: putstatic\s+#\d+\s+// Field (\w+):Lnet/minecraft/item/Item;',text)
found={}
for idx in range(1,len(blocks),2):
    name=blocks[idx]; block=blocks[idx-1]
    sounds=re.findall(r'// String (techguns:guns\.[\w.]+)',block)
    if sounds: found[name]=sounds
for item in data['items']:
    sounds=found.get(item['name'],[])
    if sounds: item['soundEvents']=sounds
(root/'native_items.json').write_text(json.dumps(data,indent=2),encoding='utf-8')
print('sound event associations:',sum('soundEvents' in i for i in data['items']),'of',len(data['items']))
