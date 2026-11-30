"""Generate held western models from the supplied Blockbench archive.

Usage: python prepare_western_models.py PATH_TO_ARCHIVE.zip
All geometry retains the coordinates and atlas mapping of the original import.
"""
import argparse
import copy
import json
import math
from pathlib import Path
import sys
from zipfile import ZipFile

BASE = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(BASE.parent))
from import_archive import ARCHIVE_MODELS, archive_entries, mesh, wavefront

OUTPUT = BASE / 'resources/assets/dwstancesample/models/held'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('archive', type=Path)
    args = parser.parse_args()
    with ZipFile(args.archive, metadata_encoding='cp866') as archive:
        entries = archive_entries(archive)
        def model(key):
            return json.loads(archive.read(entries[key + '.json']))
        def emit(name, key, data):
            texture = ARCHIVE_MODELS[key][2].casefold()
            png = archive.read(entries[texture])
            if not png.startswith(b'\x89PNG\r\n\x1a\n'):
                raise ValueError('Invalid texture for ' + key)
            positions, uvs = mesh(data)
            OUTPUT.mkdir(parents=True, exist_ok=True)
            (OUTPUT / (name + '.obj')).write_text(wavefront(positions, uvs), encoding='utf8', newline='\n')
            (OUTPUT / (name + '.png')).write_bytes(png)
            print(name, len(data['elements']), len(positions) // 9)

        key = 'gatling_koleso'
        data = model(key)
        data['elements'] = [data['elements'][i] for i in [*range(14, 32), *range(38, 42)]]
        emit('gatling', key, data)
        for number, family, bolt in [(1, 'арбалет_1', {4, 5}), (2, 'арбалет2', {1, 2})]:
            for suffix, variant in [('loaded', 1), ('empty', 3), ('cocking', 2)]:
                key = family + '/' + str(variant)
                data = model(key)
                if suffix == 'cocking':
                    data['elements'] = [e for i, e in enumerate(data['elements']) if i not in bolt]
                emit(f'crossbow_{number}_{suffix}', key, data)
        idle, draw = model('лук/1'), model('лук/2')
        for number in (1, 2):
            # Both source models share the timber; retain that item's own model
            # and substitute only the two source string pieces.
            for suffix, string in [('idle', idle), ('draw', draw)]:
                data = model('лук/' + str(number))
                data['elements'][13:15] = copy.deepcopy(string['elements'][13:15])
                emit(f'bow_{number}_{suffix}', 'лук/' + str(number), data)
        third = model('лук/3')
        emit('bow_3_idle', 'лук/3', third)
        data = copy.deepcopy(third)
        # Third bow has uniquely bent limbs. Keep their attachment points and
        # pull both string segments back to a shared point behind the riser.
        upper, lower = data['elements'][13:15]
        middle_y, middle_z = 12.5, 20.8
        for part, upper_segment in ((upper, True), (lower, False)):
            tip_y = part['to'][1] if upper_segment else part['from'][1]
            tip_z = part['from'][2]
            dy, dz = abs(tip_y - middle_y), middle_z - tip_z
            length = math.hypot(dy, dz)
            part['from'][1] = tip_y - length if upper_segment else tip_y
            part['to'][1] = tip_y if upper_segment else tip_y + length
            part['rotation'] = {'axis': 'x', 'angle': (-1 if upper_segment else 1) * math.degrees(math.atan2(dz, dy)),
                                'origin': [8.25, tip_y, tip_z]}
        emit('bow_3_draw', 'лук/3', data)


if __name__ == '__main__':
    main()
