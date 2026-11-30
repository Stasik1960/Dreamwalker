"""Read the active HMG pack definitions and bake the animation timing for both game sides."""
import json
import math
import re
from pathlib import Path

root = Path(__file__).resolve().parents[2]
rows = json.loads((root/'.local/weaponeditor/catalog-all/poses.json').read_text(encoding='utf8'))['rows']
packs = root/'.local/legacy-1.7.10/client/handmadeguns_Packs'

def value(text, default=0):
    try:
        return max(0,min(1200,math.ceil(float(text.strip().rstrip('FfDd')))))
    except ValueError:
        return default

def last_key(fields, key):
    end = 0
    for values in fields.get(key, []):
        index = 2 if len(values)==3 else 7
        if len(values)>index:
            end=max(end,value(values[index]))
    return end

def timings(row):
    source=(packs/row['definition']).read_text(encoding='utf-8-sig',errors='replace')
    fields={}
    for line in source.splitlines():
        tokens=[s.strip() for s in line.split('//',1)[0].split(',')]
        if len(tokens)>1:
            fields.setdefault(tokens[0].lower(),[]).append(tokens[1:])
    def first(key, default='0'):
        return fields.get(key,[[default]])[0][0]
    def active_offset(key):
        return any(any(value(x.lstrip('-')) for x in offsets) for offsets in fields.get(key, []))
    model=packs/row['pack']/'assets/handmadeguns/textures/model'/first('objmodel','')
    groups=set()
    if model.is_file():
        for mqo,obj in re.findall(r'^\s*(?:Object\s+"([^"]+)"|g\s+(\S+))',
                                  model.read_text(encoding='utf8',errors='replace'),re.M):
            groups.add((mqo or obj).lower())
    keys=last_key(fields,'addreloadmotionkey')
    legacy_reload=re.search(r'^\s*ReloadMotion\s*\r?\n\s*\{',source,re.I|re.M) is not None
    has_reload=keys or legacy_reload or 'mat24' in groups or active_offset('addpartsonreloadoffsetandrotation')
    reload_ticks=max(value(first('reloadtime')),keys) if has_reload else 0
    cock=max(value(first('cockingtime')),last_key(fields,'addcockmotionkey'))
    recoil=last_key(fields,'addrecoilmotionkey')
    bursts=fields.get('bursts',[[]])[0]
    automatic='-1' in bursts or (not bursts and ('ar' in fields or 'lmg' in fields)) or row['id'] in ('dw_wildwest_gatling','dw_wildwest_automatic')
    rates=fields.get('rates',[[]])[0]
    i=bursts.index('-1') if '-1' in bursts else 0
    cycle=value(rates[i],1) if i<len(rates) else value(first('cycle','1'),1)
    cycle=max(1,cycle)
    return max(cycle,cock),reload_ticks,cock,recoil,cycle,int(automatic)

lines=['\t'.join([r['id'],*map(str,timings(r))]) for r in rows]
assert len(lines)==70
(root/'DW-WeaponModelEditor/stance-preview/resources/stance/actions.tsv').write_text('\n'.join(lines)+'\n',encoding='utf8')
print(f'Generated timings for {len(lines)} items.')
