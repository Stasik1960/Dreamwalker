"""Extract named HMG model groups for an equipped resting preview."""
from __future__ import annotations

import re


def obj_groups(text):
    vertices, texcoords = [], []
    groups = {}
    name = ''
    for line in text.splitlines():
        pieces = line.split()
        if not pieces:
            continue
        kind = pieces[0]
        if kind in ('g', 'o'):
            name = pieces[1] if len(pieces) > 1 else ''
        elif kind == 'v' and len(pieces) >= 4:
            vertices.append([float(v) for v in pieces[1:4]])
        elif kind == 'vt' and len(pieces) >= 3:
            texcoords.append([float(v) for v in pieces[1:3]])
        elif kind == 'f' and len(pieces) >= 4:
            positions, uvs = groups.setdefault(name, ([], []))
            face = [v.split('/') for v in pieces[1:]]
            for tri in ((0, i, i + 1) for i in range(1, len(face) - 1)):
                for i in tri:
                    token = face[i]
                    vi = int(token[0])
                    positions.extend(vertices[vi - 1 if vi > 0 else vi])
                    if len(token) > 1 and token[1]:
                        ti = int(token[1])
                        uvs.extend(texcoords[ti - 1 if ti > 0 else ti])
                    else:
                        uvs.extend((0, 0))
    return groups


def mqo_groups(text):
    groups = {}
    for match in re.finditer(r'\bObject\s+"([^"]*)"\s*\{(.*?)(?=\n\}|\Z)', text, re.S):
        body = match.group(2)
        vm = re.search(r'\bvertex\s+\d+\s*\{([^}]*)\}', body, re.S)
        fm = re.search(r'\bface\s+\d+\s*\{([^}]*)\}', body, re.S)
        if not vm or not fm:
            continue
        vertices = []
        for line in vm.group(1).splitlines():
            values = line.split()
            if len(values) >= 3:
                vertices.append([float(v) / 100.0 for v in values[:3]])
        positions, uvs = groups.setdefault(match.group(1), ([], []))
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
    return groups


def resting_mesh(groups, roots, multiple_magazines=True):
    """Build an unmodified, unaccompanied gun with the first magazine type.

    Return None when no named group could be resolved; callers retain the
    original asset in that case. Rest offsets outside the shared parser's
    supported subset are deliberately not guessed.
    """
    from pose_reference import _identity, _multiply, visible_at_rest

    positions, uvs = [], []
    unsupported = False

    def visit(nodes, parent, supported):
        nonlocal unsupported
        for node in nodes:
            matrix = _multiply(parent, node['matrix'])
            ok = supported and node['supported']
            if not visible_at_rest(node, multiple_magazines):
                continue
            geometry = groups.get(node['name'])
            if geometry:
                if not ok:
                    unsupported = True
                vertices, texcoords = geometry
                for i in range(0, len(vertices), 3):
                    x, y, z = vertices[i:i + 3]
                    positions.extend((matrix[0]*x + matrix[4]*y + matrix[8]*z + matrix[12],
                                      matrix[1]*x + matrix[5]*y + matrix[9]*z + matrix[13],
                                      matrix[2]*x + matrix[6]*y + matrix[10]*z + matrix[14]))
                uvs.extend(texcoords)
            visit(node['children'], matrix, ok)

    visit(roots, _identity(), True)
    return (positions, uvs, unsupported) if positions else None


def legacy_parts(fields, sword=False):
    """HMGGunMaker's implicit legacy tree, at rest and without attachments."""
    from pose_reference import _identity

    names = ['mat1', 'mat2', 'mat3'] if sword else [
        'mat1', 'mat32', 'mat24', 'mat2', 'mat22', 'mat25', 'mat35']
    if not sword:
        names.append('mat20')  # Legacy sight is visible without an attachment.
        if fields.get('reloadmat31', ['true'])[0].casefold() == 'true':
            names.append('mat31')
        if fields.get('reloadmat3', ['true'])[0].casefold() == 'true':
            names.append('mat3')
    return [{'name': name, 'children': [], 'normal': True, 'matrix': _identity(),
             'supported': True, 'attachpart': False, 'magazine_ids': []}
            for name in names]
