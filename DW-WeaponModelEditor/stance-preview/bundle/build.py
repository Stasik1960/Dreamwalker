"""Compose HMG and the built addon with a filtered embedded pack archive.

Run from the project root, providing paths to HMG, addon and output JAR.
No existing source pack or external game directory is modified.
"""
import argparse
import hashlib
import io
import json
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED
from techguns import stage as stage_techguns

ROOT = Path(__file__).resolve().parents[3]
PACKS = ROOT / '.local/legacy-1.7.10/client/handmadeguns_Packs'
ACTIVE = Path(__file__).resolve().parents[1] / 'build-data/active.json'
ALLOWED = {'.txt', '.json', '.js', '.png', '.obj', '.mqo', '.ogg', '.wav', '.lang'}
EMBEDDED = 'assets/dwstancesample/bundle/packs.zip'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--hmg', type=Path, required=True)
    parser.add_argument('--addon', type=Path, required=True)
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--techguns', type=Path, required=True)
    parser.add_argument('--techguns-manifest', type=Path, required=True)
    parser.add_argument('--capture-manifest', type=Path)
    args = parser.parse_args()
    techguns = stage_techguns(args.addon,args.techguns,args.techguns_manifest,args.capture_manifest)
    rows = json.loads(ACTIVE.read_text(encoding='utf8'))['rows']
    definitions = [row['definition'] for row in rows]
    ids = [row['id'] for row in rows]
    if not rows or len(set(definitions)) != len(rows) or len(set(ids)) != len(rows):
        raise ValueError('Expected distinct active definitions and IDs')
    active = set(definitions)
    for name in active:
        p = Path(name)
        if p.is_absolute() or '..' in p.parts or not (PACKS / p).is_file():
            raise ValueError('Missing or unsafe definition: ' + name)
    western = PACKS / 'DWWildWestModels/guns'
    hidden = [p for p in western.glob('*.txt') if p.relative_to(PACKS).as_posix() not in active]
    if len(hidden) != 5 or any('crossbow' not in p.name.lower() for p in hidden):
        raise ValueError('Expected five inactive western crossbow definitions')
    archive = io.BytesIO()
    included = []
    with ZipFile(archive, 'w', compression=ZIP_DEFLATED, compresslevel=6) as z:
        for source in sorted(PACKS.rglob('*')):
            if not source.is_file() or source.is_symlink():
                continue
            relative = source.relative_to(PACKS)
            if source.suffix.lower() not in ALLOWED:
                continue
            if len(relative.parts) >= 2 and relative.parts[1].lower() == 'guns':
                if relative.as_posix() not in active:
                    continue
                included.append(relative.as_posix())
                if relative.parts[0] != 'DWWildWestModels':
                    data = source.read_bytes()
                    normal = b''.join(line for line in data.splitlines(keepends=True)
                                      if line.lstrip().lower().split(b',',1)[0].strip() != b'tabname')
                    if data != normal:
                        z.writestr(ZipInfo.from_file(source,relative.as_posix()),normal,compress_type=ZIP_DEFLATED,compresslevel=6)
                        continue
            z.write(source, relative.as_posix())
    if set(included) != active:
        raise ValueError('Pack contents do not match active manifest')
    output = args.output.resolve()
    if output in (args.hmg.resolve(), args.addon.resolve()):
        raise ValueError('Output must not replace an input JAR')
    output.parent.mkdir(parents=True, exist_ok=True)
    temp = output.with_name(output.name + '.tmp')
    seen = set()
    try:
        with ZipFile(temp, 'w', compression=ZIP_DEFLATED, compresslevel=6) as target:
            # Keep the addon manifest: it declares the Forge core plugin.
            for source_path, addon in ((args.addon, True), (args.hmg, False)):
                with ZipFile(source_path) as source:
                    for entry in source.infolist():
                        name = entry.filename
                        if (addon and name.endswith(".class")) or entry.is_dir() or (not addon and name.upper() == 'META-INF/MANIFEST.MF'):
                            continue
                        if name.upper().startswith('META-INF/') and name.upper().endswith(('.SF', '.RSA', '.DSA')):
                            continue
                        if name in seen:
                            raise ValueError('Conflicting JAR entry: ' + name)
                        seen.add(name)
                        target.writestr(name, source.read(entry))
            for name, data in techguns.items():
                if name in seen:
                    raise ValueError('Conflicting TechGuns resource: ' + name)
                seen.add(name)
                target.writestr(name,data)
            if EMBEDDED in seen:
                raise ValueError('Embedded archive already exists')
            target.writestr(EMBEDDED, archive.getvalue(), compress_type=0)
            target.writestr(EMBEDDED.replace('packs.zip','packs.sha256'), hashlib.sha256(archive.getvalue()).hexdigest())
            for source in hidden:
                target.write(source, 'assets/dwstancesample/bundle/inactive/' + source.name)
        temp.replace(output)
    finally:
        if temp.exists():
            temp.unlink()
    print(f'{output}: {len(included)} active definitions, {len(hidden)} inactive archived definitions')


if __name__ == '__main__':
    main()
