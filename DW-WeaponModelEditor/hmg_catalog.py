"""Read HandmadeGuns pack definitions and convert their static meshes for the editor.

The three editor transforms are *deltas*. The original pack fields are preserved
in ``nativeTransforms`` and source paths, so applying a future edit can target
the correct renderer configuration. Dynamic parts and animations are not baked.
"""
from __future__ import annotations

import base64
import hashlib
import re
from pathlib import Path

from pose_reference import native_pose, parse_parts
from held_geometry import obj_groups, mqo_groups, resting_mesh, legacy_parts

REGISTRATION = frozenset(('AR', 'SR', 'HG', 'RR', 'LMG', 'GL', 'BP', 'SWORD', 'AMR', 'BOW', 'SG', 'SGF', 'UNIFIED_GUNS'))
TRANSFORM_FIELDS = ('ModelScala', 'InworldScale', 'ModelEquipped', 'ModelHigh',
    'ModelWidthX', 'ModelWidthZ', 'ModelRotationX', 'ModelRotationY', 'ModelRotationZ',
    'ThirdModelEquipped', 'ModelRotationX2', 'ModelRotationY2', 'ModelRotationZ2',
    'ModelArmRotationR', 'ModelArmOffsetR', 'ModelArmRotationL', 'ModelArmOffsetL')


def _text(data):
    for encoding in ('utf-8-sig', 'cp932', 'cp1251'):
        try:
            return data.decode(encoding)
        except UnicodeDecodeError:
            pass
    return data.decode('utf-8', errors='replace')


def _number(value):
    return float(value.rstrip('fFdD'))


def _png_data(data):
    return 'data:image/png;base64,' + base64.b64encode(data).decode('ascii')


def _obj(data):
    vertices, texcoords, positions, uvs = [], [], [], []
    for line in _text(data).splitlines():
        pieces = line.split()
        if not pieces:
            continue
        if pieces[0] == 'v' and len(pieces) >= 4:
            vertices.append([float(v) for v in pieces[1:4]])
        elif pieces[0] == 'vt' and len(pieces) >= 3:
            texcoords.append([float(v) for v in pieces[1:3]])
        elif pieces[0] == 'f' and len(pieces) >= 4:
            face = [v.split('/') for v in pieces[1:]]
            for indices in ((0, i, i + 1) for i in range(1, len(face) - 1)):
                for i in indices:
                    token = face[i]
                    vi = int(token[0])
                    positions.extend(vertices[vi - 1 if vi > 0 else vi])
                    if len(token) > 1 and token[1]:
                        ti = int(token[1])
                        uvs.extend(texcoords[ti - 1 if ti > 0 else ti])
                    else:
                        uvs.extend((0, 0))
    return positions, uvs


def _mqo(data):
    text = _text(data)
    positions, uvs = [], []
    for match in re.finditer(r'\bObject\s+"[^"]*"\s*\{(.*?)(?=\n\}|\Z)', text, re.S):
        body = match.group(1)
        vm = re.search(r'\bvertex\s+\d+\s*\{([^}]*)\}', body, re.S)
        fm = re.search(r'\bface\s+\d+\s*\{([^}]*)\}', body, re.S)
        if not vm or not fm:
            continue
        vertices = []
        for line in vm.group(1).splitlines():
            values = line.split()
            if len(values) >= 3:
                vertices.append([float(v) / 100.0 for v in values[:3]])
        for line in fm.group(1).splitlines():
            face = re.search(r'\bV\(([^)]*)\)', line)
            if not face:
                continue
            indices = [int(v) for v in face.group(1).split()]
            uv_match = re.search(r'\bUV\(([^)]*)\)', line)
            uv_values = [float(v) for v in uv_match.group(1).split()] if uv_match else []
            for triangle in ((0, i, i + 1) for i in range(1, len(indices) - 1)):
                for i in triangle:
                    positions.extend(vertices[indices[i]])
                    uvs.extend((uv_values[i * 2], 1 - uv_values[i * 2 + 1]) if len(uv_values) >= i * 2 + 2 else (0, 0))
    return positions, uvs


def _icon():
    return ([0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 0, 0, 1, 1, 0, 0, 1, 0],
            [0, 0, 1, 0, 1, 1, 0, 0, 1, 1, 0, 1])


def _identity():
    return {'position': [0, 0, 0], 'rotation': [0, 0, 0], 'scale': [1, 1, 1]}


def read_hmg(packs: Path, emit_asset, exclude=()):
    """Return weapon items found in the pack root; never modify its contents."""
    packs = Path(packs)
    if not packs.is_dir():
        raise FileNotFoundError(packs)
    # Resource packs use one shared domain. Prefer assets in the same pack,
    # then search the others, matching the historical case-insensitive packs.
    pack_dirs = [path for path in packs.iterdir() if path.is_dir() and path.name not in exclude]
    all_files = [path for pack in pack_dirs for path in pack.rglob("*") if path.is_file()]
    by_name = {}
    for p in all_files:
        by_name.setdefault(p.name.casefold(), []).append(p)
    cache = {}
    entries = []
    seen = set()
    definitions = sorted(path for pack in pack_dirs for path in (pack / "guns").glob("*.txt"))
    for definition in definitions:
        raw = definition.read_bytes()
        fields = {}
        registrations = []
        for line in _text(raw).splitlines():
            line = line.strip()
            if not line or line.startswith('//') or ',' not in line:
                continue
            values = [v.strip() for v in line.split(',')]
            key = values[0]
            if key.upper() in REGISTRATION and values[1]:
                registrations.append((key.upper(), values[1]))
            fields[key.casefold()] = values[1:]
        if not registrations:
            continue
        pack = definition.relative_to(packs).parts[0]
        def resource(name, category):
            name = name.replace('\\', '/').split('/')[-1]
            found = by_name.get(name.casefold(), [])
            found = [p for p in found if '/assets/' in p.as_posix().casefold() and category in p.as_posix().casefold()]
            found.sort(key=lambda p: (p.relative_to(packs).parts[0] != pack, p.as_posix().casefold()))
            return found[0] if found else None
        model_name = fields.get('objmodel', [''])[0]
        tex_name = fields.get('objtexture', [''])[0]
        icon_name = fields.get('texture', [''])[0]
        model = resource(model_name, '/model/') if model_name else None
        texture = resource(tex_name, '/model/') if tex_name else None
        icon = resource(icon_name + '.png', '/items/') if icon_name else None
        notes = []
        if model_name and model is None:
            notes.append('Не найдена модель: ' + model_name)
        if tex_name and texture is None:
            notes.append('Не найдена текстура: ' + tex_name)
        assets = [p for p in (model, texture, icon) if p is not None]
        content = hashlib.sha256(raw)
        for path in assets:
            content.update(path.read_bytes())
        digest = content.hexdigest()
        asset = None
        asset_id = None
        if model is not None:
            asset_id = hashlib.sha256(model.read_bytes() + (texture.read_bytes() if texture else b'')).hexdigest()
            if asset_id not in cache:
                try:
                    geometry = _obj(model.read_bytes()) if model.suffix.casefold() == '.obj' else _mqo(model.read_bytes())
                    if not geometry[0]:
                        raise ValueError('Пустая геометрия')
                    part = {'positions': geometry[0], 'uv': geometry[1]}
                    if texture:
                        part['texture'] = _png_data(texture.read_bytes())
                    cache[asset_id] = emit_asset(asset_id, [part])
                except (ValueError, IndexError, OverflowError) as exc:
                    notes.append('Ошибка чтения модели: ' + str(exc))
                    cache[asset_id] = None
            asset = cache[asset_id]
        elif icon:
            asset_id = 'icon-' + hashlib.sha256(icon.read_bytes()).hexdigest()
            if asset_id not in cache:
                geometry = _icon()
                cache[asset_id] = emit_asset(asset_id, [{'positions': geometry[0], 'uv': geometry[1], 'texture': _png_data(icon.read_bytes())}])
            asset = cache[asset_id]
            notes.append('Доступна только иконка предмета')
        else:
            notes.append('Геометрия и иконка не найдены')
        roots = parse_parts(_text(raw).splitlines())
        groups = None
        if model is not None and asset and fields.get('canobj', ['true'])[0].casefold() == 'true':
            try:
                model_text = _text(model.read_bytes())
                groups = obj_groups(model_text) if model.suffix.casefold() == '.obj' else mqo_groups(model_text)
            except (ValueError, IndexError, OverflowError) as exc:
                notes.append('Ошибка чтения частей модели: ' + str(exc))
        for kind, identifier in registrations:
            held_asset = held_id = None
            held_empty = False
            entry_notes = notes.copy()
            if groups is not None:
                selected_roots = legacy_parts(fields, sword=True) if kind == 'SWORD' else (roots or legacy_parts(fields))
                resting = resting_mesh(groups, selected_roots, len(fields.get('multimagazine', [])) > 1)
                if resting:
                    held_id = 'held-' + hashlib.sha256(model.read_bytes() + (texture.read_bytes() if texture else b'') + raw + (b'sword' if kind == 'SWORD' else b'gun')).hexdigest()
                    if held_id not in cache:
                        part = {'positions': resting[0], 'uv': resting[1]}
                        if texture:
                            part['texture'] = _png_data(texture.read_bytes())
                        cache[held_id] = emit_asset(held_id, [part])
                    held_asset = cache[held_id]
                    if resting[2]:
                        entry_notes.append('Статическое положение некоторых частей приближённое')
                else:
                    held_empty = True
            item_id = 'hmg:' + identifier
            if item_id in seen:
                item_id += ':' + definition.relative_to(packs).as_posix()
            seen.add(item_id)
            display_name = fields.get('name', [identifier])[0] or identifier
            entry = {
                'id': item_id, 'name': display_name, 'pack': pack,
                'asset': asset, 'assetId': asset_id, 'digest': digest,
                'source': {'definition': definition.relative_to(packs).as_posix(),
                           'registry': identifier, 'kind': kind,
                           'model': model.relative_to(packs).as_posix() if model else model_name,
                           'texture': texture.relative_to(packs).as_posix() if texture else tex_name},
                'transforms': {view: _identity() for view in ('model', 'first', 'third')},
                'nativeTransforms': {key: fields[key.casefold()] for key in TRANSFORM_FIELDS if key.casefold() in fields},
                'nativePose': native_pose(fields, kind, model is not None and fields.get('canobj', ['true'])[0].casefold() == 'true', roots),
            }
            if held_asset:
                entry['heldAsset'] = held_asset
                entry['heldAssetId'] = held_id
            elif held_empty:
                entry['heldEmpty'] = True
                entry['heldStatus'] = 'Нативные имена частей не найдены в модели; в руках оружие не отображается'
            if fields.get('canobj', ['true'])[0].casefold() != 'true' and icon is not None:
                icon_id = 'icon-' + hashlib.sha256(icon.read_bytes()).hexdigest()
                if icon_id not in cache:
                    geometry = _icon()
                    cache[icon_id] = emit_asset(icon_id, [{'positions': geometry[0], 'uv': geometry[1], 'texture': _png_data(icon.read_bytes())}])
                entry['nativeIcon'] = cache[icon_id]
                entry['nativeIconId'] = icon_id
            if entry_notes:
                entry['status'] = '; '.join(entry_notes)
            entries.append(entry)
    return entries
