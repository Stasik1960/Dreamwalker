"""Apply a DW editor export to the previously assembled weapon bundle and stage its build data."""
import argparse
import json
import math
from pathlib import Path
import sys
from zipfile import ZipFile

import numpy as np

BASE = Path(__file__).resolve().parents[1]
ROOT = BASE.parents[1]
WORK = ROOT / '.local/weaponeditor'
DATA = BASE / 'build-data'
RESOURCES = BASE / 'resources/stance'
sys.path.insert(0, str(BASE.parent))
from import_poses import _entries
from import_archive import ARCHIVE_MODELS, archive_entries, mesh
from pose_reference import native_pose

WEST = 'dw_wildwest_'
VIEWS = ('firstRelaxed', 'firstRaised', 'thirdRelaxed', 'thirdRaised')
NEUTRAL = dict(position=[0, 0, 0], rotation=[0, 0, 0], scale=[1, 1, 1])
WEST_MELEE = {'newspaper', 'grenade', 'fire_prop', 'tnt_prop'}
STOCK_MELEE = {'LongSword', 'byfrou01_Bayonet', 'M1943 Shovel', 'HGR_sample',
               'Stielhandgranate Concentrated Charge', 'M26'}


def load(path):
    return json.loads(path.read_text(encoding='utf-8-sig'))


def write_json(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2)+'\n', encoding='utf8')


def matrix(values):
    return np.reshape(values,(4,4),order='F')


def move(position):
    out = np.eye(4)
    out[:3,3] = position
    return out


def scale(values):
    return np.diag([*values, 1.])


def turn(axis, angle):
    angle = math.radians(angle)
    c, s = math.cos(angle), math.sin(angle)
    out = np.eye(4)
    a, b = (axis+1)%3, (axis+2)%3
    out[a,a] = out[b,b] = c
    out[a,b], out[b,a] = -s, s
    return out


def delta(edit):
    x,y,z = edit['rotation']
    return move(edit['position']) @ turn(0,x) @ turn(1,y) @ turn(2,z) @ scale(edit['scale'])


def point(transform, position):
    return (transform @ np.asarray([*position,1.]))[:3]


def unit(direction):
    return direction / np.linalg.norm(direction)


def shortest_turn(from_vector, to_vector):
    a,b=unit(from_vector),unit(to_vector)
    cross=np.cross(a,b)
    out=np.eye(4)
    cos=float(a@b)
    if cos < -.99999:
        raise ValueError('Unexpected backwards aim; check the model axis')
    x,y,z=cross
    skew=np.array([[0,-z,y],[z,0,-x],[-y,x,0]])
    out[:3,:3]+=skew+skew@skew/(1+cos)
    return out


def bio_eye_pose(view, eye):
    # RenderBiogun multiplies its forward translations after Rx(180), Ry(-45)
    # and a scale of two. At rest recoil progress is zero.
    native = turn(0,180) @ turn(1,-45) @ scale((2,2,2)) @ move((0,-.35,-.4))
    if view == 'firstRelaxed':
        axis = np.array([1.,0.,1.]) / math.sqrt(2)
        x,y,z = axis
        skew = np.array([[0,-z,y],[z,0,-x],[-y,x,0]])
        angle = math.radians(-14)
        lean = np.eye(4)
        lean[:3,:3] += math.sin(angle)*skew + (1-math.cos(angle))*(skew@skew)
        native = move((.08,-.10,.02)) @ lean @ turn(1,62) @ native
    # The editor's standalone mesh has Rx(180) baked into its vertices.
    return eye @ native @ turn(0,180)


def centered_aim(base, target, points, muzzle=None):
    if muzzle is None:
        # Use the long model axis and its previously visible forward end.
        extent=np.ptp(points,axis=0)
        axis=int(np.argmax(extent*np.abs(base[2,:3])))
        direction=np.eye(3)[axis]*(-1 if base[2,axis]>0 else 1)
        projection=points@direction
        tip=points[projection>=np.max(projection)-max(.001,np.ptp(projection)*.055)]
        muzzle=np.median(tip,axis=0)
    else:
        # The catalog's measured muzzle fixes the axial direction. Use the
        # native fore/aft axis to avoid treating a pistol grip as a second sight.
        axis=int(np.argmax(np.ptp(points,axis=0)*np.abs(base[2,:3])))
        direction=np.eye(3)[axis]*(-1 if base[2,axis]>0 else 1)
    tip=point(target,muzzle)
    # The muzzle is slightly below the crosshair. Aim its axis through the
    # center of the screen at 5 blocks while keeping the rear off the camera.
    if tip[2]>-.15:
        target=move((0,0,-.17-tip[2]))@target
        tip=point(target,muzzle)
    vertical=-min(.065,abs(tip[2])*.1)
    target=move((-tip[0],vertical-tip[1],0))@target
    tip=point(target,muzzle)
    change=shortest_turn(target[:3,:3]@direction,np.array([0,0,-5.])-tip)
    return move(tip)@change@move(-tip)@target, muzzle, direction


def third_mount(pitch,yaw=0):
    body=move((0,1.40625,0))@scale((-.9375,-.9375,.9375))
    arm=body@move((-5/16,2/16,0))@turn(1,yaw)@turn(0,pitch)
    return arm@move((-1/16,7/16,1/16))@move((0,.1875,-.3125))@turn(0,20)@turn(1,45)@scale((-.375,-.375,.375))@move((-.5,-.5,-.5)), arm


def bow_target(view, arm, points):
    # The long axis is vertical. The right hand grips the wooden riser close
    # to the lower-right screen corner, or at the normal vanilla wrist offset.
    grip=np.array((.02,.29,.12))
    if view.startswith('first'):
        center=(.38,-.29,-.75) if view.endswith('Relaxed') else (.36,-.22,-.83)
        angle=-37 if view.endswith('Relaxed') else -20
        return move(center)@turn(2,angle)@turn(1,-12)@scale((.63,)*3)@move(-grip)
    palm=point(arm,(-2.3/16,9.5/16,-1.5/16))
    angle=-57 if view.endswith('Relaxed') else -16
    return move(palm)@turn(2,angle)@turn(1,-10)@scale((.61,)*3)@move(-grip)


def numbers(values):
    return ' '.join(format(float(v),'.10g') for v in values)


def read_asset(z, item):
    raw=z.read('Editor/'+item['asset']).decode('ascii').strip()
    return json.loads('['+raw[len('window.DW_ASSET('):-2]+']')[1]['parts']


def vertices(parts):
    return np.concatenate([np.asarray(x['positions']).reshape(-1,3) for x in parts])


def run(args):
    with ZipFile(args.baseline) as z, ZipFile(args.western,metadata_encoding='cp866') as western:
        catalog=json.loads(z.read('catalog-manifest.json'))
        export=load(args.edits)
        if export['schema']!='dw-weapon-edits-v2' or export['catalogId']!=catalog['catalogId']:
            raise ValueError('Editor export must match the baseline archive')
        entries={item['id']:item for item in catalog['items']}
        items={item['id']:item for item in catalog['items'] if item['origin']=='current'}
        edits={}
        for edit in export['entries']:
            row=entries[edit['id']]
            if edit['id'] in edits or any(edit[key]!=row[key] for key in ('digest','origin','sourceId')):
                raise ValueError('Duplicate or mismatched editor export entry: '+edit['id'])
            for view in ('model',*VIEWS):
                transform=edit['transforms'][view]
                if not all(len(transform[key])==3 and np.isfinite(transform[key]).all() for key in NEUTRAL):
                    raise ValueError('Invalid transform in '+edit['id'])
                if min(transform['scale'])<=0:
                    raise ValueError('Nonpositive scale in '+edit['id'])
            edits[edit['id']]=edit
        keep={key for key in items if not edits.get(key,{}).get('remove',False)}
        from io import BytesIO
        with ZipFile(BytesIO(z.read('dreamwalker-weapon.jar'))) as jar:
            hmg=jar.read('stance/poses.tsv').decode().splitlines()
            tech=jar.read('stance/techguns.tsv').decode().splitlines()
        stock=load(WORK/'catalog-stock/stock.json')
        stock.update(load(WORK/'catalog-stock/extra.json')['poses'])
        active=load(WORK/'catalog-all/active.json')['rows']
        archive=archive_entries(western)
        western_models={item:json.loads(western.read(archive[key+'.json']))
                        for key,(item,_,__) in ARCHIVE_MODELS.items()}
        eye,low,_=map(matrix,_entries())
        high,arm_up=third_mount(-90)
        _,arm_down=third_mount(-18)
        paper_mount,paper_arm=third_mount(-104,-22)
        source_hmg=ROOT/'.local/legacy-1.7.10/client/handmadeguns_Packs'
        definitions={row['id']:row['definition'] for row in active}
        correction_lines=[]
        tech_corrections=[]
        native_west=[]
        audit=[]
        editor_poses={}
        for line in hmg:
            identity,hands,raw,decorated=line.split('\t')
            game_id='HandmadeGuns:'+identity
            if game_id not in keep:
                continue
            row=items[game_id]
            short=identity.removeprefix(WEST) if identity.startswith(WEST) else None
            edits_for_item=edits.get(game_id,{}).get('transforms',{})
            base=[matrix(row['poseMatrices'][view]) for view in VIEWS]
            changed=[base[i]@delta(edits_for_item.get(view,NEUTRAL)) for i,view in enumerate(VIEWS)]
            geometry=vertices(read_asset(z,row))
            # Apply the explicit hand posture requests after the exported edits.
            mounts=[eye,eye,low,high]
            if short and short.startswith('bow_'):
                for i,view in enumerate(VIEWS):
                    changed[i]=bow_target(view,arm_up if i==3 else arm_down,geometry)@delta(edits_for_item.get(view,NEUTRAL))
            elif short=='newspaper':
                grip=np.array((-.018,-.31,.10))
                palm=point(paper_arm,(-2.3/16,9.6/16,-1.48/16))
                changed[3]=move(palm)@turn(0,-29)@turn(1,-6)@scale((.75,)*3)@move(-grip)
                mounts[3]=paper_mount
            if (short is not None and short not in WEST_MELEE and not short.startswith('bow_')) or (short is None and identity not in STOCK_MELEE):
                changed[1],tip,forward=centered_aim(base[1],changed[1],geometry,(stock.get(identity) or {}).get('muzzle'))
                audit.append(dict(id=game_id,tip=point(changed[1],tip).tolist(),direction=unit(changed[1][:3,:3]@forward).tolist()))
            def correct(serial):
                matrices=np.asarray([float(x) for x in serial.split()]).reshape(4,16)
                results=[]
                for i,prior in enumerate(matrices):
                    old_mount=(eye,eye,low,high)[i]
                    m=np.linalg.inv(mounts[i])@changed[i]@np.linalg.inv(base[i])@old_mount@matrix(prior)
                    results.extend(m.flatten(order='F'))
                return numbers(results)
            editor_poses[game_id]={view:changed[i].flatten(order='F').tolist() for i,view in enumerate(VIEWS)}
            correction_lines.append('\t'.join((identity,hands,correct(raw),correct(decorated) if decorated!='-' else '-')))
            if short and (short in ('gatling',) or short.startswith(('bow_','crossbow_'))):
                file=source_hmg/definitions[identity]
                fields={}
                for part in file.read_text(encoding='utf8',errors='replace').splitlines():
                    key,*values=part.strip().split(',')
                    if values: fields[key.lower()]=values
                original=native_pose(fields,'SWORD')
                native_west.append('\t'.join((identity,numbers(original['first']),numbers(original['third']))))
        native_tech=load(WORK/'editor-updated/tech/poses.json')
        active_tech=[]
        for line in tech:
            identity,_,_,_,renderer,*_=line.split('\t')
            game_id='dwstancesample:'+identity
            if game_id not in keep: continue
            row=items[game_id]
            active_tech.append(identity.removeprefix('tg_'))
            changes=edits.get(game_id,{}).get('transforms',{})
            correction=[]
            editor_poses[game_id]={}
            for view in VIEWS:
                base=matrix(row['poseMatrices'][view])
                exact=game_id in native_tech
                if identity=='tg_biogun' and view.startswith('first'):
                    base=bio_eye_pose(view,eye)
                    exact=True
                changed=base@delta(changes.get(view,NEUTRAL))
                if view=='firstRaised' and not identity.endswith(('frag_grenade','stiel_granate')) and renderer!='RenderGrenade' and not identity.startswith(('tg_chainsaw','tg_power_hammer')):
                    changed,tip,forward=centered_aim(base,changed,vertices(read_asset(z,row)))
                    if identity=='tg_biogun':
                        # The native model is over two blocks long. Keep its rear
                        # clear of the eye plane when moving it onto the aim line.
                        front=point(changed,tip)
                        anchor=np.array([0.,-.10,-1.02])
                        rotate=shortest_turn(changed[:3,:3]@forward,np.array([0,0,-5.])-anchor)
                        changed=move(anchor)@rotate@scale((.42,)*3)@move(-front)@changed
                    audit.append(dict(id=game_id,tip=point(changed,tip).tolist(),direction=unit(changed[:3,:3]@forward).tolist(),
                                      extracted_native=exact))
                editor_poses[game_id][view]=changed.flatten(order='F').tolist()
                mount=dict(zip(VIEWS,(eye,eye,low,high)))[view]
                correction.extend((np.linalg.inv(mount)@changed@np.linalg.inv(base)@mount).flatten(order='F'))
            tech_corrections.append('\t'.join((identity,numbers(correction))))
        DATA.mkdir(exist_ok=True)
        write_json(DATA/'active.json',{'rows':[r for r in active if 'HandmadeGuns:'+r['id'] in keep]})
        write_json(DATA/'native-techguns.json',{'items':[r for r in load(WORK/'techguns-import/native_items.json')['items'] if r['slug'] in active_tech]})
        write_json(DATA/'centering.json',audit)
        write_json(DATA/'editor-poses.json',editor_poses)
        (RESOURCES/'poses.tsv').write_text('\n'.join(correction_lines)+'\n',encoding='utf8')
        (RESOURCES/'tech-poses.tsv').write_text('\n'.join(tech_corrections)+'\n',encoding='utf8')
        (RESOURCES/'western-native.tsv').write_text('\n'.join(native_west)+'\n',encoding='utf8')
        with ZipFile(BytesIO(z.read('dreamwalker-weapon.jar'))) as jar:
            timings=jar.read('stance/actions.tsv').decode().splitlines()
        (RESOURCES/'actions.tsv').write_text('\n'.join(line for line in timings if 'HandmadeGuns:'+line.split('\t')[0] in keep)+'\n',encoding='utf8')
        if len(keep)!=len(correction_lines)+len(tech_corrections):
            raise ValueError('Some retained items have no runtime catalog')
        print(f'{len(keep)} retained, {len(items)-len(keep)} removed, {len(audit)} aimed')
        print('TechGun native-pose estimates:',[a['id'] for a in audit if a.get('extracted_native') is False])


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--baseline',type=Path,required=True)
    parser.add_argument('--edits',type=Path,required=True)
    parser.add_argument('--western',type=Path,required=True)
    run(parser.parse_args())
