"""Package the revised live catalog and corrected prop meshes for offline editing."""
import argparse
import base64
import hashlib
import json
from pathlib import Path
import sys
from zipfile import ZipFile, ZIP_DEFLATED

BASE = Path(__file__).resolve().parents[1]
ROOT = BASE.parents[1]
sys.path.insert(0,str(BASE.parent))
from held_geometry import obj_groups
from package_updated import LAUNCH

MODEL = BASE/'resources/assets/dwstancesample/models/held'
PACK = ROOT/'.local/legacy-1.7.10/client/handmadeguns_Packs/aww2pack/assets/handmadeguns/textures/model'
POSES = BASE/'build-data/editor-poses.json'


def serialize(value):
    return json.dumps(value,ensure_ascii=True,separators=(',',':'),allow_nan=False)


def sha(value):
    return hashlib.sha256(serialize(value).encode('ascii')).hexdigest()


def rebuild_geometry(item, path, texture, groups=None):
    original=obj_groups(path.read_text(encoding='utf8',errors='replace'))
    names=groups or original.keys()
    png='data:image/png;base64,'+base64.b64encode(texture.read_bytes()).decode('ascii')
    parts=[dict(positions=original[name][0],uv=original[name][1],texture=png) for name in names]
    assert all(len(p['positions']) and len(p['uv'])*3==len(p['positions'])*2 for p in parts)
    identity=sha(parts)
    item.update(asset='models/'+identity[:28]+'.js',assetId=identity)
    return ('window.DW_ASSET('+serialize(identity)+','+serialize(dict(parts=parts))+');\n').encode('ascii')


def main(args):
    with ZipFile(args.baseline) as old:
        catalog=json.loads(old.read('catalog-manifest.json'))
        poses=json.loads(POSES.read_text(encoding='utf8'))
        rows=[]
        assets={}
        for item in catalog['items']:
            item_id=item['id']
            if item_id not in poses:
                continue
            item['poseMatrices']=poses[item_id]
            short=item_id.removeprefix('HandmadeGuns:dw_wildwest_')
            if short=='gatling':
                payload=rebuild_geometry(item,MODEL/'gatling.obj',MODEL/'gatling.png')
                assets[item['asset']]=payload
            if item_id=='HandmadeGuns:Enfield Mk 2 Revolver':
                payload=rebuild_geometry(item,PACK/'enfieldrev.obj',PACK/'a_pallete1.png',['mat1','mat3','mat32'])
                assets[item['asset']]=payload
            if short.startswith('bow_'):
                model=short+'_idle'
                payload=rebuild_geometry(item,MODEL/(model+'.obj'),MODEL/(model+'.png'))
                assets[item['asset']]=payload
            item['digest']=sha([item['assetId'],item['poseMatrices']])
            rows.append(item)
        assert len(rows)==len(poses) and {r['id'] for r in rows}==set(poses)
        revised=dict(schema='dw-weapon-catalog-v2',catalogId=sha([(r['id'],r['digest']) for r in rows]),items=rows)
        output=args.output.with_suffix('.pending.zip')
        with ZipFile(output,'w',ZIP_DEFLATED,compresslevel=5) as z:
            z.writestr('Open Editor.cmd',LAUNCH)
            z.writestr('README-RU.txt','Распакуйте ZIP и откройте Open Editor.cmd.\nНастройки правятся отдельно для каждого вида. Правки сохраняются в dw-weapon-edits.json.\n'.encode('utf-8-sig'))
            z.writestr('catalog-manifest.json',json.dumps(revised,ensure_ascii=False,indent=2).encode('utf8'))
            z.writestr('Editor/catalog.js',('window.DW_CATALOG='+serialize(revised)+';\n').encode('ascii'))
            for name in ('style.css','textures.js','vendor/three.min.js','vendor/three.LICENSE'):
                z.writestr('Editor/'+name,old.read('Editor/'+name))
            html=old.read('Editor/index.html').decode('utf8').replace('<button data-pack="kmrp">KMRP</button>','')
            z.writestr('Editor/index.html',html.encode('utf8'))
            for source in ('app.js','pose-scene.js'):
                z.writestr('Editor/'+source,(BASE.parent/'viewer-updated'/source).read_bytes())
            for name in sorted({r['asset'] for r in rows}):
                z.writestr('Editor/'+name,assets[name] if name in assets else old.read('Editor/'+name))
            z.write(args.jar,'dreamwalker-weapon.jar')
        with ZipFile(output) as z:
            assert z.testzip() is None
            assert hashlib.sha256(z.read('dreamwalker-weapon.jar')).digest()==hashlib.sha256(args.jar.read_bytes()).digest()
        output.replace(args.output)
    print(f'{args.output} | {len(rows)} current items')


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--baseline',type=Path,required=True)
    parser.add_argument('--jar',type=Path,required=True)
    parser.add_argument('--output',type=Path,required=True)
    main(parser.parse_args())
