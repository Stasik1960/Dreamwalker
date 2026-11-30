"""Package the offline editor and the exact weapon jar staged by build_updated.py."""
import hashlib
import json
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

ROOT = Path(__file__).resolve().parent.parent
WORK = ROOT / '.local/weaponeditor/editor-updated'
DIST = WORK / 'dist'
DEST = WORK / 'dreamwalker-weapon-editor.zip'
APP_FILES = ('index.html', 'style.css', 'app.js', 'pose-scene.js', 'textures.js',
             'catalog.js', 'vendor/three.min.js', 'vendor/three.LICENSE')
LAUNCH = '@echo off\r\nstart "" "%~dp0Editor\\index.html"\r\n'
HELP = """Редактор моделей dreamwalker-weapon

Распакуйте ZIP целиком и откройте Open Editor.cmd или Editor\\index.html.
Редактор работает локально в браузере с WebGL.

Выберите модель и вид: отдельно, от первого лица или от третьего лица.
В видах от лица игрока можно отдельно править опущенное и поднятое оружие.
Поля X, Y, Z задают смещение, поворот в градусах и масштаб выбранного вида.
Значения отсчитываются от исходной посадки. Масштаб 1 сохраняет исходный размер.
В отдельном виде и от третьего лица мышь вращает камеру, колесо приближает.
Вид от первого лица использует неподвижную камеру из глаз с вертикальным FOV 85°.

Пометка на удаление обратима. Кнопка «Скачать изменения» создаёт dw-weapon-edits.json.
Пришлите этот JSON, чтобы применить правки к моду. Браузер хранит черновик для этой папки.
Для переноса правок между папками используйте скачанный JSON.

На вкладке KMRP собраны кандидаты на импорт. Метка 2D означает, что доступен только
спрайт или снимок модели. Для этих записей редактор показывает плоское изображение.

В ZIP включён dreamwalker-weapon.jar для Forge 1.7.10. При установке он заменяет
предыдущий JAR этого же мода. Идентификаторы существующих предметов сохранены.
Четвёртая вкладка креатива KMRP зарегистрирована и ждёт выбранные модели.
"""


def digest(data):
    return hashlib.sha256(data).hexdigest()


def main():
    manifest = json.loads((DIST / 'catalog-manifest.json').read_text(encoding='utf8'))
    assets = {row['asset'] for row in manifest['items'] if 'asset' in row}
    assert all(name.startswith('models/') and '/..' not in name for name in assets)
    for row in manifest['items']:
        if row['origin'] == 'current':
            assert row['assetKind'] == 'mesh' and len(row['poseMatrices']) == 4
    pending = DEST.with_suffix('.pending.zip')
    jar = DIST / 'dreamwalker-weapon.jar'
    with ZipFile(pending, 'w', ZIP_DEFLATED, compresslevel=5) as archive:
        archive.writestr('Open Editor.cmd', LAUNCH)
        archive.writestr('README-RU.txt', HELP.encode('utf-8-sig'))
        archive.write(jar, jar.name)
        archive.write(DIST / 'catalog-manifest.json', 'catalog-manifest.json')
        for name in sorted(assets | set(APP_FILES)):
            archive.write(DIST / 'Editor' / name, 'Editor/' + name)
    with ZipFile(pending) as archive:
        assert archive.testzip() is None
        assert digest(archive.read(jar.name)) == digest(jar.read_bytes())
        assert len(archive.namelist()) == 4 + len(assets) + len(APP_FILES)
    pending.replace(DEST)
    print(f'{DEST} | {DEST.stat().st_size} bytes | {len(manifest["items"])} entries')
    print('jar sha256', digest(jar.read_bytes()))


if __name__ == '__main__':
    main()
