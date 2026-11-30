"""Standing imported-model poses, in HMG's renderer-entry coordinate frame.

Model coordinates are blocks centred at Blockbench (8,8,8), +Y up. Authored
right-hand display matrices are composed in Minecraft XYZ Euler order. In the
preview's camera/player frame, -Z is forward. Forge supplies different first
and third person entry matrices; these are removed here so both the editor and
PoseBridge use the same native renderer-local matrices.
"""
import math

from pose_reference import _compose, _identity, _multiply, _rotate, _translate


def _scale(x, y, z):
    result = _identity()
    result[0], result[5], result[10] = x, y, z
    return result


def inverse(matrix):
    rows = [[matrix[c * 4 + r] for c in range(4)] + [float(r == c) for c in range(4)] for r in range(4)]
    for col in range(4):
        pivot = max(range(col, 4), key=lambda row: abs(rows[row][col]))
        if abs(rows[pivot][col]) < 1e-12:
            raise ValueError('Singular pose matrix')
        rows[col], rows[pivot] = rows[pivot], rows[col]
        value = rows[col][col]
        rows[col] = [v / value for v in rows[col]]
        for row in range(4):
            if row != col:
                value = rows[row][col]
                rows[row] = [v - value * w for v, w in zip(rows[row], rows[col])]
    return [rows[r][c + 4] for c in range(4) for r in range(4)]


def _display(data):
    x, y, z = data['rotation']
    return _compose(_translate(*data['position']), _rotate('x', x), _rotate('y', y),
                    _rotate('z', z), _scale(*data['scale']))


def _wrist():
    return _compose(_translate(0, 1.40625, 0), _scale(-.9375, -.9375, .9375),
                    _translate(-5/16, 2/16, 0), _rotate('z', math.degrees(.1)),
                    _rotate('x', -18), _translate(-1/16, 7/16, 1/16))


def _entries():
    first = _compose(_translate(.56, -.52, -.72), _rotate('y', 45),
                     _scale(.4, .4, .4), _translate(-.5, -.5, -.5))
    wrist = _wrist()
    third = _compose(wrist, _translate(0, .1875, -.3125), _rotate('x', 20),
                     _rotate('y', 45), _scale(-.375, -.375, .375), _translate(-.5, -.5, -.5))
    return first, third, wrist


def imported_pose(item_key, first, third):
    """Return proposed static standing pose (first-person camera, third-person wrist)."""
    entry_first, entry_third, wrist = _entries()
    # Position the first-person grip in the lower right of eye space. Reserve
    # more depth for large props so their near surfaces do not cross the eye.
    first_anchor = (.31, -.27, -.68)
    first_size, third_size = .64, .68
    third_anchor = (wrist[12], wrist[13] - .05, wrist[14] - .10)
    first_rotation = third_rotation = _identity()
    if item_key == 'gatling':
        first_size = third_size = .36
        first_anchor = (.23, -.12, -.88)
    elif item_key.startswith('crossbow'):
        first_size, third_size = .58, .62
        first_anchor = (.29, -.22, -.78)
    elif item_key.startswith('bow'):
        first_size, third_size = .62, .68
        first_anchor = (.30, -.20, -.86)
        first_rotation = _rotate('y', -15)
        # The authored 31-degree tilt intersects the biped's forearm.
        # Cant the upper limb outwards about the hand while keeping the grip.
        third_rotation = _compose(_rotate('z', -28), _rotate('x', -46))
        third_anchor = (wrist[12] + .055, wrist[13] - .045, wrist[14] - .15)
    elif item_key in ('newspaper', 'grenade', 'fire_prop', 'tnt_prop'):
        first_size, third_size = .62, .68
        first_anchor = (.28, -.21, -.78)
        if item_key == 'newspaper':
            first_rotation = _rotate('y', -32)
    target_first = _compose(_translate(*first_anchor), first_rotation,
                            _scale(first_size, first_size, first_size), _display(first))
    target_third = _compose(_translate(*third_anchor), third_rotation,
                            _scale(third_size, third_size, third_size), _display(third))
    return {'kind': 'HMGRenderItemGun_S', 'first': _multiply(inverse(entry_first), target_first),
            'third': _multiply(inverse(entry_third), target_third), 'arms': []}


def corrections(desired, stock):
    return {mode: _multiply(desired[mode], inverse(stock[mode])) for mode in ('first', 'third')}
