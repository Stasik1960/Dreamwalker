import json,re,zipfile
from pathlib import Path
root=Path(r'E:\DreamWalker\.local\weaponeditor\techguns-import')
jar=root.parent/'techguns-review/Techguns.beta.1.2_alphatest4.1.jar'
data=json.loads((root/'native_items.json').read_text(encoding='utf-8'))
text=(root/'tguns.javap.txt').read_text(encoding='utf-8-sig')
blocks=re.split(r'(?m)^\s*\d+: putstatic\s+#\d+\s+// Field (\w+):Lnet/minecraft/item/Item;',text)
byfield={blocks[i]:blocks[i-1] for i in range(1,len(blocks),2)}
with zipfile.ZipFile(jar) as z:
    names=set(z.namelist())
    lang=dict(line.split('=',1) for line in z.read('assets/techguns/lang/en_US.lang').decode('utf-8').splitlines() if '=' in line and not line.startswith('#'))
proxy=(root/'clientproxy.javap.txt').read_text(encoding='utf-8-sig')
fields=re.findall(r'Field techguns/TGuns\.(\w+):Lnet/minecraft/item/Item;',proxy)
assert len(fields)==len(data['items'])
for item,field in zip(data['items'],fields):
    block=byfield.get(field,'')
    if field == 'handcannon': block=block.split('public static void init();',1)[-1]
    first=block.split('invokespecial',1)[0]
    ident=re.search(r'// String ([\w]+)\s*\n',first)
    if ident:
        item['name']=lang.get('techguns.item.'+ident[1]+'.name',field)
    spec=r'Method techguns/items/guns/\w+\."<init>":\(Ljava/lang/String;Lnet/minecraft/item/ItemStack;ZIIIFLjava/lang/String;Ljava/lang/String;(?:IF)?\)V'
    if re.search(spec,block):
        lines=first.splitlines()
        start=next((i for i,x in enumerate(lines) if '// Field techguns/TGItems.' in x),None)
        if start is not None:
            vals=[]
            for line in lines[start+1:]:
                m=re.search(r':\s+(iconst_[0-5]|bipush|sipush)\s*(-?\d+)?',line)
                if m: vals.append(int(m[1][-1]) if m[1].startswith('iconst') else int(m[2]))
                if len(vals)==4: break
            if len(vals)==4:
                semi,fire,capacity,reload=vals
                item.update(automatic=not bool(semi),fire=fire,capacity=capacity,reload=reload)
                recoil=re.search(r'(?m)^\s*\d+:\s+(?:bipush\s+(\d+)|iconst_([0-5]))\s*\n\s*\d+: invokevirtual[^\n]*setRecoiltime:',block)
                item['recoil']=int(next(x for x in recoil.groups() if x is not None)) if recoil else 5
        sound=re.findall(r'// String techguns:([\w.]+)',first)
        if len(sound)>=2: item['fireSound'],item['reloadSound']=sound[:2]
    item['dual'] = field.startswith('akimbo_')
    item['twoHanded'] = field not in {'handcannon','pistol','sawedoff','revolver','goldenrevolver','alienBlaster','mac10','mibGun','stielGranate','fragGrenade'} and not item['dual']
    if field in {'stielGranate','fragGrenade'}: item['metadataException']='Throwable item; firearm timing and capacity do not apply.'
    if field == 'neutrinoGun': item['metadataException']='Declared but not initialized or registered in TGuns.init.'
    if field in {'biogun','powerHammer','powerHammerAdv'}: item['metadataException']='Charged weapon; charge time is distinct from fire and recoil timing.'
    if field == 'biogun': item['chargeTicks']=30
    if field in {'powerHammer','powerHammerAdv'}: item['chargeTicks']=20
    item['iconPath']=None
(root/'native_items.json').write_text(json.dumps(data,indent=2),encoding='utf-8')
print('labels',sum(i['name'] != i['slug'] for i in data['items']), 'generic constructors',sum('fire' in i for i in data['items']))
print(next(i for i in data['items'] if i['slug']=='combat_shotgun'))
