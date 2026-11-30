"""Stage the permitted TechGuns held models inside the combined DreamWalker build."""
import json
import re
import subprocess
import sys
from pathlib import Path
from zipfile import ZipFile

BASE = Path(__file__).resolve().parents[1]
ROOT = BASE.parents[1]
WORK = ROOT / '.local/weaponeditor/techguns-import'
TECH = 'techguns/client/'
ASSETS = 'assets/dwstancesample/'
SOURCE = 'assets/techguns/'
JDK = ROOT/'.local/tools/jdk-17/bin'
sys.path.insert(0,str(BASE/'techguns'))
from renderer_arguments import original_arguments


def stage(addon, assets_jar, manifest_path, capture_manifest):
    manifest_rows = json.loads(manifest_path.read_text(encoding='utf-8'))['items']
    if not manifest_rows:
        raise ValueError('No TechGuns items to stage')
    existing_rows = []
    timings = dict((parts[0], (int(parts[1]), int(parts[2]))) for parts in (
        line.split('\t') for line in (BASE/'resources/stance/actions.tsv').read_text(encoding='utf-8').splitlines()))
    if capture_manifest:
        existing_rows = json.loads((ROOT / '.local/weaponeditor/catalog-all/poses.json').read_text(encoding='utf-8'))['rows']
        existing_rows = [row for row in existing_rows if row['id'] in timings]
        for row in existing_rows:
            row['pack'] = 'Дикий Запад' if row['id'].startswith('dw_wildwest_') else 'HandmadeGuns'
            row['fire'], row['reload'] = timings[row['id']]

    fields, actions = [], []
    selected_classes = set()
    files, events = {}, {}
    seen = set()
    native_parameters = {key.lower().replace('_',''): val for key,val in original_arguments(assets_jar,JDK/'javap.exe').items()}
    with ZipFile(assets_jar) as original:
        choices = original.namelist()
        labels = dict(line.split('=', 1) for line in
            original.read(SOURCE+'lang/en_US.lang').decode('utf-8-sig').splitlines() if '=' in line and not line.startswith('#'))
        source_events = json.loads(original.read(SOURCE+'sounds.json'))
        for row in manifest_rows:
            slug = row['slug']
            if not re.fullmatch(r'[a-z0-9_]+', slug) or slug in seen:
                raise ValueError(f'Unsafe or duplicate TechGuns slug {slug!r}')
            seen.add(slug)
            item = 'tg_' + slug
            model = row['modelClass'].split('.')[-1]
            if row.get('nestedModelClass'):
                model += ':' + row['nestedModelClass'].split('.')[-1]
            renderer = row['rendererClass'].split('.')[-1]
            selected_classes.add(renderer)
            expected, signature, values = native_parameters[slug.replace('_','')]
            if expected != renderer:
                raise ValueError(f'{slug}: {renderer} does not match original {expected}')
            constructor = ':'.join([signature,*values])
            name = row.get('name') or slug
            english = labels.get('techguns.item.' + name + '.name',name)
            if english == name and name.isidentifier():
                english = name.replace('_',' ').title()
            icon = row.get('iconPath')
            if not icon:
                keys = [name.lower(), slug.replace('_',''), slug]
                icon = next((p for key in keys for p in choices if p.startswith(SOURCE+'textures/items/')
                             and Path(p).stem.lower() == key),None)
            texture = original.read(row['texturePath'])
            files[ASSETS+f'techguns/{item}/texture.png'] = texture
            if icon:
                files[ASSETS+f'textures/items/techguns/{item}.png'] = original.read(icon)
            hands = 2 if row.get('twoHanded',True) else 1
            fire = int(row.get('fire') or 1)
            reload = int(row.get('reload') or 0)
            visual_fire = max(1,int(row.get('recoil') or fire))
            if model in ('ModelStielgranate','ModelFragGrenade'):
                fire = visual_fire = 20
            elif model == 'ModelNeutrinoGun':
                fire = visual_fire = 12
                reload = 50
            auto = bool(row.get('automatic',False)) and fire <= 8
            cooldown = fire if auto else max(fire,visual_fire)
            capacity = int(row.get('capacity') or 0)
            sound_keys = []
            for action in ('fire','reload'):
                raw = (row.get(action+'Sound') or '').split(':')[-1]
                if raw and raw in source_events:
                    key = f'techguns.{item}.{action}'
                    event = dict(source_events[raw])
                    sounds = []
                    for value in event['sounds']:
                        stem = value if isinstance(value,str) else value['name']
                        stem = stem.split(':')[-1]
                        output_stem = 'techguns/' + stem
                        files[ASSETS+f'sounds/{output_stem}.ogg'] = original.read(SOURCE+f'sounds/{stem}.ogg')
                        sounds.append(output_stem if isinstance(value,str) else dict(value,name=output_stem))
                    events[key] = dict(event,sounds=sounds)
                    sound_keys.append('dwstancesample:' + key)
                else:
                    sound_keys.append('')
            fields.append('\t'.join([item,str(hands),english,model,renderer,*sound_keys,str(capacity),constructor]))
            actions.append('\t'.join(map(str,[item,cooldown,reload,0,visual_fire,fire,int(auto)])))
            existing_rows.append(dict(id='dwstancesample:'+item,slug=item,name=english,pack='TechGuns',fire=visual_fire,reload=reload))

        for name in ['models/guns/grenadelauncher.obj']:
            files[ASSETS+name] = original.read(SOURCE+name)

        required_renderers = selected_classes | {'RenderGunBase','RenderGunAkimbo','RenderGrenade'}
        model_names = {entry['modelClass'].replace('.','/').removeprefix(TECH+'models/') for entry in manifest_rows}
        model_names |= {entry['nestedModelClass'].split('.')[-1] for entry in manifest_rows if entry.get('nestedModelClass')}
        # DWTechModel directly references these classes even with a filtered catalog.
        model_names.update(('ModelMultipart', 'ModelAkimbo', 'ModelFragGrenade', 'ModelModel'))
        entries = [p for p in choices if p.endswith('.class') and p.startswith(TECH) and (
            (p.startswith(TECH+'models/') and p.removeprefix(TECH+'models/').split('$')[0].removesuffix('.class') in model_names)
            or (p.startswith(TECH+'renderer/item/') and Path(p).stem.split('$')[0] in required_renderers)
            or (p.startswith(TECH+'renderer/TGRenderHelper')))]

    files['stance/techguns.tsv'] = ('\n'.join(fields)+'\n').encode()
    files['stance/techguns-actions.tsv'] = ('\n'.join(actions)+'\n').encode()
    if events:
        files[ASSETS+'sounds.json'] = json.dumps(events,ensure_ascii=False).encode()

    work = WORK/'packaging'
    work.mkdir(parents=True,exist_ok=True)
    (work/'classes.txt').write_text('\n'.join(sorted(entries))+'\n',encoding='ascii')
    asm = ROOT/'.local/legacy-1.7.10/client/libraries/forge/asm-all-5.2.jar'
    java = ROOT/'.local/tools/jdk-17/bin'
    subprocess.run([java/'javac.exe','-cp',asm,'-d',work,BASE/'techguns/IsolateAssets.java'],check=True)
    out = work/'isolated.zip'
    subprocess.run([java/'java.exe','-cp',f'{asm};{work}','IsolateAssets',addon,assets_jar,work/'classes.txt',out],check=True)
    with ZipFile(out) as isolated:
        files.update({p:isolated.read(p) for p in isolated.namelist()})
    if capture_manifest:
        capture_manifest.write_text(json.dumps({'rows':existing_rows},ensure_ascii=False),encoding='utf-8')
    print(f'TechGuns: {len(manifest_rows)} items and {len(entries)} isolated original classes')
    return files
