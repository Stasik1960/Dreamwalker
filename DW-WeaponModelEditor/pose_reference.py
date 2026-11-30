"""Standing HMG 3.2.8 renderer matrices, relative to IItemRenderer entry.

Matrices are column-major and use the native OpenGL post-multiplication order.
They omit dynamic movement, ADS, reload and externally supplied Forge matrices.
"""
import math


def _multiply(a, b):
    return [sum(a[k * 4 + row] * b[col * 4 + k] for k in range(4))
            for col in range(4) for row in range(4)]


def _identity():
    return [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]


def _rotate(axis, angle):
    c, s = math.cos(math.radians(angle)), math.sin(math.radians(angle))
    m = _identity()
    a, b = {'x': (1, 2), 'y': (2, 0), 'z': (0, 1)}[axis]
    m[a * 4 + a] = m[b * 4 + b] = c
    m[a * 4 + b], m[b * 4 + a] = s, -s
    return m


def _translate(x, y, z):
    m = _identity()
    m[12:15] = [x, y, z]
    return m


def _scale(value):
    m = _identity()
    m[0] = m[5] = m[10] = value
    return m


def _compose(*matrices):
    result = _identity()
    for matrix in matrices:
        result = _multiply(result, matrix)
    return result


def _values(fields, name, defaults):
    values = fields.get(name.casefold())
    if values is None:
        return defaults
    try:
        result = [float(value.rstrip('fFdD')) for value in values[:len(defaults)]]
        if len(result) != len(defaults) or not all(math.isfinite(v) for v in result):
            return defaults
        return result
    except ValueError:
        return defaults


def parse_parts(lines):
    """Parse explicit HMG part hierarchy and default offset matrices."""
    roots, stack = [], []
    parts_scale = 1
    for line in lines:
        values = [v.strip() for v in line.strip().split(',')]
        key = values[0].casefold()
        if key == 'gunparts_offsetscale' and len(values) > 1:
            try:
                parts_scale = float(values[1].rstrip('fFdD'))
            except ValueError:
                pass
        elif key in ('addparts', 'addchildparts') and len(values) > 1:
            node = {'name': values[1], 'children': [], 'normal': False,
                    'matrix': _identity(), 'supported': True, 'attachpart': False,
                    'magazine_ids': [], 'center': [0, 0, 0], 'offset': [0] * 6}
            if key == 'addchildparts' and stack:
                stack[-1]['children'].append(node)
            else:
                roots.append(node)
            if key == 'addparts':
                stack = [node]
            else:
                stack.append(node)
        elif key == 'backparts' and len(stack) > 1:
            stack.pop()
        elif stack and key in ('attachpart', 'sight', 'gripcover', 'turretbase'):
            stack[-1][key] = True
        elif stack and key == 'needdraw_select_magazine_id_list':
            stack[-1]['selected_magazine_ids'] = values[1:]
        elif stack and key == 'needdraw_current_magazine_id_list':
            stack[-1]['magazine_ids'] = values[1:]
        elif stack and key in ('renderonnormal', 'setasnormalparts'):
            stack[-1]['normal'] = True
        elif stack and key in ('addpartsrotationcenterandrotationamount', 'addpartsrotationdefoffset'):
            try:
                v = [float(x.rstrip('fFdD')) for x in values[1:7]]
                if len(v) != 6 or not all(math.isfinite(x) for x in v):
                    raise ValueError('invalid vector')
                stack[-1]['center' if key.endswith('rotationamount') else 'offset'] = v[:3] if key.endswith('rotationamount') else v
            except ValueError:
                stack[-1]['supported'] = False
        elif stack and key == 'addpartsrotationcenterandrotationamount_typevector':
            stack[-1]['supported'] = False
    def finish(nodes):
        for node in nodes:
            x, y, z = (v * parts_scale for v in node['center'])
            dx, dy, dz, rx, ry, rz = node['offset']
            dx, dy, dz = dx * parts_scale, dy * parts_scale, dz * parts_scale
            node['matrix'] = _compose(_translate(dx, dy, dz), _translate(x, y, z),
                                      _rotate('y', ry), _rotate('x', rx), _rotate('z', rz),
                                      _translate(-x, -y, -z))
            finish(node['children'])
    finish(roots)
    return roots


def visible_at_rest(node, multiple_magazines):
    if not node['normal'] or node.get('turretbase'):
        return False
    if node['attachpart'] and not (node.get('sight') or node.get('gripcover')):
        return False
    if multiple_magazines:
        for key in ('magazine_ids', 'selected_magazine_ids'):
            flags = node.get(key)
            if flags and flags[0].casefold() != 'true':
                return False
    return True


def native_pose(fields, kind, has_model=True, part_roots=()):
    """Build static held-model matrices; fields use lower-case HMG keys."""
    if not has_model:
        return {'kind': 'icon', 'first': _identity(), 'third': _identity(), 'arms': []}
    scale = _values(fields, 'ModelScala', [1])[0]
    if kind == 'SWORD':
        first = _compose(_rotate('x', 180), _rotate('y', 50), _rotate('z', 180),
                         _translate(-.7, .7, -.2), _scale(scale))
        third = _compose(_rotate('x', 110), _rotate('z', 120),
                         _translate(.2, -1, -.7), _scale(.5 * scale))
        return {'kind': 'HMGRenderItemGun_S', 'first': first, 'third': third, 'arms': []}
    x, y, z = -1.4, -1.1, 0
    for key in fields:
        if key == 'modelequipped':
            x, y, z = _values(fields, key, [x + .694, y + 1.8, z])
            x, y = x - .694, y - 1.8
        elif key == 'modelequipped_simple':
            x, y, z = _values(fields, key, [x, y, z])
    # Registered legacy client options: 70 + 40 * .375 = 85 degrees.
    fov_factor = 85 / 95
    x, y, z = x * fov_factor, y * fov_factor, z * fov_factor
    tx, ty, tz = _values(fields, 'ThirdModelEquipped', [0, 0, 0])
    world_scale = _values(fields, 'InworldScale', [1])[0]
    first = _compose(_rotate('x', 180), _rotate('z', 180),
                     _translate(x, y, z + 1.4), _scale(scale))
    third = _compose(_scale(.5), _rotate('x', 110), _rotate('y', -20),
                     _rotate('z', 135), _translate(.2 + tx, -1.75 + ty, -1.55 + tz),
                     _scale(scale * world_scale))
    arms = []
    multiple_magazines = len(fields.get('multimagazine', [])) > 1
    arm_sides = []
    unsupported = False
    if part_roots:
        def visit(nodes, parent_matrix, chain_ok=True):
            nonlocal unsupported
            for node in nodes:
                if not visible_at_rest(node, multiple_magazines):
                    continue
                ok = chain_ok and node['supported']
                part_matrix = _multiply(parent_matrix, node['matrix'])
                if node['name'] in ('Larm', 'Rarm') and node['normal']:
                    if ok:
                        arm_sides.append(('left' if node['name'] == 'Larm' else 'right', part_matrix))
                    else:
                        unsupported = True
                visit(node['children'], part_matrix, ok)
        visit(part_roots, _identity())
    elif 'addparts' not in fields:
        arm_sides = [('right', _identity()), ('left', _identity())]
    if scale:
        arm_scale = _values(fields, 'armoffsetScale', [1])[0]
        for side, suffix, default_offset, default_rotation, pivot_x in (
            ('right', 'R', [.5, .5, .5], [-1.57, 0, 0], -5 / 16),
            ('left', 'L', [.1, .3, -1], [-.8, 0, 90], 5 / 16),
        ):
            matching = [matrix for name, matrix in arm_sides if name == side]
            if not matching:
                continue
            offset = _values(fields, 'ModelArmOffset' + suffix, default_offset)
            rotation = _values(fields, 'ModelArmRotation' + suffix, default_rotation)
            arm = _compose(first, matching[0], _scale(1 / scale), _rotate('x', 180),
                           _translate(0, -.5, 0),
                           _translate(*(v * arm_scale for v in offset)),
                           _translate(pivot_x, 2 / 16, 0),
                           _rotate('y', math.degrees(rotation[1])),
                           _rotate('x', math.degrees(rotation[2])))
            arms.append({'side': side, 'matrix': arm})
    return {'kind': 'HMGRenderItemGun_U_NEW', 'first': first, 'third': third,
            'arms': arms, 'armsSupported': not unsupported}
