"""Assemble the offline editor against the active DreamWalker weapon jar and KMRP archive."""
import base64
from collections import Counter
import hashlib
import io
import json
from pathlib import Path
import re
import sys
from zipfile import ZipFile

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
WORK = ROOT/'.local/weaponeditor'
OUTPUT = WORK/'editor-updated/dist'
EDITOR = OUTPUT/'Editor'
OLD = ROOT/'releases/DW-Weapon-Model-Editor'
KM = WORK/'kmrp-postapoc'
TECH = WORK/'editor-updated/tech'
KM_TECH = WORK/'editor-updated/kmrp-tech'
TEXTURES = {}
POSES = ('firstRelaxed','firstRaised','thirdRelaxed','thirdRaised')
sys.path.insert(0,str(KM))

from render_assets import Assets, rotation
from catalog_custom import gci_jobs
from catalog_extra import OBJ_SCOPES
from erebus_boxes import ITEMS as EREBUS_ITEMS, atlas_size, boxes, mesh


def read_json(path):
    return json.loads(path.read_text(encoding='utf-8-sig'))


def compact(value):
    return json.dumps(value,ensure_ascii=True,separators=(',',':'),allow_nan=False)


def content_hash(value):
    return hashlib.sha256(compact(value).encode('ascii')).hexdigest()


def resource_bytes(relative, data):
    target = EDITOR/relative
    target.parent.mkdir(parents=True,exist_ok=True)
    if not target.is_file() or target.read_bytes() != data:
        target.write_bytes(data)
    return relative.as_posix()


def picture_bytes(data):
    tag = hashlib.sha256(data).hexdigest()[:26]
    if tag not in TEXTURES:
        TEXTURES[tag] = 'data:image/png;base64,' + base64.b64encode(data).decode('ascii')
    return tag


def geometry_file(key, parts):
    if not parts:
        return {}
    for part in parts:
        pos, uv = part['positions'], part['uv']
        if not pos or len(pos)%9 or len(uv)!=len(pos)*2//3:
            raise ValueError(f'Invalid triangle or UV buffer for {key}')
    asset_hash = content_hash(parts)
    asset = Path(f'models/{asset_hash[:28]}.js')
    resource_bytes(asset, f'window.DW_ASSET({compact(asset_hash)},{compact({"parts":parts})});\n'.encode('ascii'))
    return dict(asset=asset.as_posix(),assetId=asset_hash)


def parse_legacy(path):
    if path.suffix == '.json':
        return read_json(path)['parts']
    source = path.read_text(encoding='utf8').strip()
    assert source.startswith('window.DW_ASSET(') and source.endswith(');'),path
    return json.loads('['+source[len('window.DW_ASSET('):-2]+']')[1]['parts']


def current_items():
    by_id={row['id']: (row,OLD/'Editor') for row in read_json(OLD/'catalog-manifest.json')['items']}
    stock=WORK/'catalog-stock'
    by_id.update({row['id']: (row,stock) for row in read_json(stock/'extra.json')['items']})
    active=read_json(WORK/'techguns-import/catalog.json')['rows']
    model_assets=read_json(TECH/'items.json')
    tech_poses=read_json(TECH/'poses.json') if (TECH/'poses.json').exists() else {}
    tech_active={row['id']:row for row in active if row['pack']=='TechGuns'}
    assert set(tech_active)=={row['id'] for row in model_assets}
    for row in active:
        if row['pack']=='TechGuns':
            continue
        old,base=by_id['hmg:'+row['id']]
        parts=parse_legacy(base/(old.get('heldAsset') or old['asset']))
        ident='HandmadeGuns:'+row['id']
        poses=dict(zip(POSES,row['targets'],strict=True))
        yield dict(id=ident,sourceId=ident,name=row['name'],pack=row['pack'],origin='current',
                   sourceLabel=old['pack'],twoHanded=row['kind'] in ('two','bow','mounted'),
                   assetKind='mesh',poseMatrices=poses,digest=content_hash([old['digest'],poses]),
                   **geometry_file(ident,parts))
    flip=rotate('x',180)
    for row in model_assets:
        ident=row['id']
        # Java ModelRenderer geometry has Y down. In the editor's standalone view Y points up.
        parts=transform_verts(row['parts'],flip)
        native=row.get('poseMatrices') or tech_poses.get(ident)
        poses=preview_poses(parts,row['twoHanded'],'firearm')
        if native:
            poses.update({key: flatten(np.reshape(matrix,(4,4),order='F') @ flip) for key,matrix in native.items()})
        for part in parts:
            part['texture']=picture_bytes((TECH/part['texture']).read_bytes())
        source='TechGuns 1.7.10'
        if not native: source += ' · исходная модель, базовая посадка'
        if ident in {'dwstancesample:tg_'+s for s in ('akimbo_pistol','akimbo_revoler','akimbo_goldenrevolver','akimbo_mac10','akimbo_mib_gun')}:
            source += ' · парное расположение приблизительное'
        yield dict(id=ident,sourceId=ident,name=tech_active[ident]['name'],pack='TechGuns',
                   origin='current',sourceLabel=source,twoHanded=row['twoHanded'],
                   assetKind='mesh',poseMatrices=poses,digest=content_hash([parts,poses]),
                   **geometry_file(ident,parts))


def trs(x,y,z):
    mat=np.eye(4)
    mat[:3,3]=(x,y,z)
    return mat


def scaled(n):
    return np.diag([n,n,n,1.])


def rotate(axis,angle):
    mat=np.eye(4)
    mat[:3,:3]=rotation(axis,angle)
    return mat


def flatten(mat):
    return np.round(mat.flatten(order='F'),9).tolist()


def vertices(parts):
    return np.concatenate([np.asarray(part['positions']).reshape(-1,3) for part in parts])


def transform_verts(parts,matrix):
    result=[]
    for part in parts:
        pts=np.asarray(part['positions']).reshape(-1,3)
        adjusted=(pts@matrix[:3,:3].T+matrix[:3,3]).round(6)
        shaped=dict(part,positions=adjusted.flatten().tolist())
        if part.get('normals'):
            norm=np.asarray(part['normals']).reshape(-1,3)@matrix[:3,:3].T
            shaped['normals']=norm.round(6).flatten().tolist()
        result.append(shaped)
    return result


def preview_poses(parts,two_handed,kind):
    pts=vertices(parts)
    extent=np.ptp(pts,axis=0)
    axis=int(np.argmax(extent))
    orientation=[rotate('y',90),rotate('x',-90),np.eye(4)][axis]
    # Pick the slender end of a long body as the forward end when the source has no display transforms.
    p=pts@orientation[:3,:3].T
    widest=max(.001,np.ptp(p[:,2]))
    back=p[p[:,2]>p[:,2].max()-.17*widest]
    front=p[p[:,2]<p[:,2].min()+.17*widest]
    if axis != 1 and len(back)>4 and len(front)>4 and np.ptp(back[:,1])+np.ptp(back[:,0]) < .66*(np.ptp(front[:,1])+np.ptp(front[:,0])):
        orientation=rotate('y',180)@orientation
        p=pts@orientation[:3,:3].T
    lo,hi=p.min(axis=0),p.max(axis=0)
    size=.90 if two_handed else .44
    if kind=='melee':size=.72
    pivot=(lo+hi)/2
    pivot[2]=hi[2]-(hi[2]-lo[2])*.23
    pivot[1]=lo[1]+(hi[1]-lo[1])*(.24 if kind in ('firearm','ranged') else .47)
    fit=scaled(size/max(.001,float(np.max(hi-lo)))) @ trs(*-pivot) @ orientation
    body=trs(0,1.40625,0) @ np.diag([-.9375,-.9375,.9375,1]) @ trs(-5/16,2/16,0)
    arm_low=body @ rotate('z',np.degrees(.1)) @ rotate('x',-18)
    arm_up=body @ rotate('x',-90)
    palm_low=(arm_low@np.array([-2.3/16,9.6/16,-1.48/16,1]))[:3]
    palm_up=(arm_up@np.array([-2.3/16,9.8/16,-1.68/16,1]))[:3]
    compound=(
        trs(.38,-.36,-.62) @ rotate('x',-12) @ rotate('y',63 if two_handed else 34) @ fit,
        trs(.29,-.33,-.51) @ rotate('y',7) @ fit,
        trs(*palm_low) @ rotate('x',-64) @ fit,
        trs(*palm_up) @ rotate('y',4) @ fit,
    )
    return dict(zip(POSES,map(flatten,compound),strict=True))


def triangle_parts(faces,unit_scale):
    buckets={}
    for pts,uv,texture,normal,_ in faces:
        key=id(texture)
        if key not in buckets:
            buckets[key]=[texture,[],[],[]]
        _,position,tex,normals=buckets[key]
        position.append(pts)
        tex.append(uv)
        normals.append(normal)
    parts=[]
    for texture,position,uv,normals in buckets.values():
        target=io.BytesIO()
        Image.fromarray(texture,'RGBA').save(target,format='PNG')
        parts.append(dict(
            positions=(np.asarray(position)*unit_scale).round(6).ravel().tolist(),
            uv=(np.asarray(uv)*[1,-1]+[0,1]).round(6).ravel().tolist(),
            normals=np.repeat(np.asarray(normals),3,axis=0).round(6).ravel().tolist(),
            texture=picture_bytes(target.getvalue()),
        ))
    return parts


def sprite_part(image):
    pic=Image.open(io.BytesIO(image)).convert('RGBA')
    bounds=pic.getchannel('A').getbbox()
    if not bounds:
        return []
    pic=pic.crop(bounds)
    stream=io.BytesIO()
    pic.save(stream,format='PNG')
    side=max(pic.width,pic.height)
    x,y=pic.width/side/2,pic.height/side/2
    pos=[-x,-y,0, x,-y,0, x,y,0, -x,-y,0, x,y,0, -x,y,0]
    uv=[0,0,1,0,1,1,0,0,1,1,0,1]
    return [dict(positions=pos,uv=uv,texture=picture_bytes(stream.getvalue()))]


def model_archive(outer,entry):
    return ZipFile(io.BytesIO(outer.read('mods/1.12.2/'+entry)))


def kmrp_rows():
    source=(KM/'gallery/catalog.js').read_text(encoding='utf-8').strip()
    items=json.loads(source.removeprefix('window.KMRP_CATALOG=').removesuffix(';'))['items']
    by_id={row['id']:dict(row, image_root=KM/'gallery') for row in items}
    late=KM/'standard'
    for row in read_json(late/'items.json'):
        if row['id'] not in by_id and row['image']:
            by_id[row['id']]=dict(row,image_root=late)
    return list(by_id.values())


def kmrp_mesh_sources(outer):
    custom=[]
    with model_archive(outer,'KMRPItems.jar') as jar:
        for assets,identifier,_name,_mod,_kind,paths,_detail in gci_jobs(jar):
            faces,_=assets.json_faces(paths)
            if faces:
                custom.append((identifier,triangle_parts(faces,1/16)))
    for spec in OBJ_SCOPES:
        file,domain,item,path,groups,textures,*_=spec
        with model_archive(outer,file) as jar:
            assets=Assets(jar)
            paths=(path,) if isinstance(path,str) else path
            faces=[f for p in paths for f in assets.obj_faces(p,textures,groups)]
            if domain=='dawnoftimebuilder':
                faces=[(p,uv*[1,-1]+[0,1],t,n,s) for p,uv,t,n,s in faces]
            if faces: custom.append((domain+':'+item,triangle_parts(faces,1)))
    for modfile,domain in (('HarleyItems.jar','gatlingheavy'),('KMRPMisc.jar','kmrpitems2')):
        with model_archive(outer,modfile) as jar:
            assets=Assets(jar)
            for src in read_json(KM/'custom/items.json'):
                if not src['id'].startswith(domain+':') or src['kind']!='firearm':
                    continue
                short=src['id'].split(':',1)[1]
                faces,_=assets.json_faces([f'assets/{domain}/models/item/{short}.json'])
                if faces: custom.append((src['id'],triangle_parts(faces,1/16)))
    bytecode=(KM/'erebus-models.javap.txt').read_text(encoding='utf-8-sig')
    classes=dict(re.findall(r'^public class erebus\.client\.model\.item\.(\w+) .*?\{\n(.+?)(?=^public class |\Z)',bytecode,re.M|re.S))
    with ZipFile(KM/'Erebus-1.0.32.jar') as jar:
        for model,item,texture,count in EREBUS_ITEMS:
            ctor=classes[model].split('Code:',1)[1].split('\n\n',1)[0]
            pieces=boxes(ctor)
            assert len(pieces)==count, model
            with Image.open(io.BytesIO(jar.read(f'assets/erebus/textures/special/items/{texture}.png'))) as image:
                faces=mesh(pieces,np.asarray(image.convert('RGBA')),atlas_size(ctor))
            if faces: custom.append(('erebus:'+item,triangle_parts(faces,1/16)))
    if (KM_TECH/'items.json').is_file():
        for row in read_json(KM_TECH/'items.json'):
            parts=[dict(part,texture=picture_bytes((KM_TECH/part['texture']).read_bytes())) for part in row['parts']]
            custom.append((row['id'],parts))
    return dict(custom)


def source_image(row):
    if not row['image']:
        return None
    root=row['image_root']
    path=root/row['image']
    if not path.is_file():
        path=root/'images'/Path(row['image']).name
    return path.read_bytes()


def kmrp_items():
    with ZipFile(KM/'mods.zip') as outer:
        meshes=kmrp_mesh_sources(outer)
    for row in kmrp_rows():
        key=row['id']
        ident='kmrp:'+key
        mesh_parts=meshes.get(key)
        picture=None if mesh_parts else source_image(row)
        notes=row['mod']+' · '+key
        if mesh_parts:
            parts,kind=mesh_parts,'mesh'
        elif picture:
            kind='sprite' if row['preview']=='sprite' else 'reference'
            parts=sprite_part(picture)
        else:
            parts,kind=[],'missing'
        two=row['kind']=='firearm' and not any(w in key for w in ('pistol','revolver','grenade','gun_pm','uzi'))
        poses=preview_poses(parts,two,row['kind']) if parts else None
        digest=content_hash([parts,poses,kind])
        yield dict(id=ident,sourceId=key,name=row['name'],sourceLabel=notes,pack='KMRP',origin='kmrp',
                   assetKind=kind,twoHanded=two,poseMatrices=poses,digest=digest,
                   **geometry_file(ident,parts))


def validate_jar():
    jar=OUTPUT/'dreamwalker-weapon.jar'
    with ZipFile(jar) as z:
        hmg=z.read('stance/poses.tsv').decode('utf8').splitlines()
        tech=z.read('stance/techguns.tsv').decode('utf8').splitlines()
        assert len(hmg)==70 and len(tech)==46
        assert b'itemGroup.dwKMRP=KMRP' in z.read('assets/dwstancesample/lang/ru_RU.lang')
        assert b'dreamwalker-weapon' in z.read('stance/Sample.class')
        return {'HandmadeGuns:'+line.split('\t',1)[0] for line in hmg} | {
            'dwstancesample:'+line.split('\t',1)[0] for line in tech}


def main():
    for rel in ('index.html','style.css','app.js','pose-scene.js','vendor/three.min.js','vendor/three.LICENSE'):
        resource_bytes(Path(rel),(HERE/'viewer-updated'/rel).read_bytes())
    registered=validate_jar()
    current=list(current_items())
    assert registered=={row['sourceId'] for row in current} and len(current)==116
    print('Packaged current game models:', len(current),flush=True)
    kmrp=list(kmrp_items())
    items=current+kmrp
    ids=[x['id'] for x in items]
    assert len(ids)==len(set(ids)) and len(kmrp)>=518
    schema={'schema':'dw-weapon-catalog-v2','catalogId':content_hash([(x['id'],x['digest']) for x in items]),'items':items}
    resource_bytes(Path('textures.js'),('window.DW_TEXTURES='+compact(TEXTURES)+';\n').encode('ascii'))
    resource_bytes(Path('catalog.js'),('window.DW_CATALOG='+compact(schema)+';\n').encode('ascii'))
    (OUTPUT/'catalog-manifest.json').write_text(json.dumps(schema,ensure_ascii=False,indent=2),encoding='utf8')
    print(Counter((x['pack'],x['assetKind']) for x in items),flush=True)

if __name__=='__main__':
    main()
