"""Convert the supplied Blockbench item models into a HandmadeGuns pack."""
from __future__ import annotations

import base64
import hashlib
import json
import math
import zipfile
from pathlib import Path, PurePosixPath

from pose_reference import native_pose
from import_poses import imported_pose, corrections


PACK_NAME = "DWWildWestModels"
PACK_LABEL = "Дикий Запад"
ITEM_PREFIX = "dw_wildwest_"
# The archive reuses generic texture references. Pair the actual atlases explicitly.
ARCHIVE_MODELS = {
    "gatling_koleso": ("gatling", "Гатлинг", "Гатлинг_колесо.png"),
    "автомат": ("automatic", "Автомат", "Автомат.png"),
    "арбалет2/1": ("crossbow_2_1", "Арбалет II · вариант 1", "арбалет2/арбалет2.png"),
    "арбалет2/2": ("crossbow_2_2", "Арбалет II · вариант 2", "арбалет2/арбалет2.png"),
    "арбалет2/3": ("crossbow_2_3", "Арбалет II · вариант 3", "арбалет2/арбалет2.png"),
    "арбалет_1/1": ("crossbow_1_1", "Арбалет I · вариант 1", "арбалет_1/арбалет1.png"),
    "арбалет_1/2": ("crossbow_1_2", "Арбалет I · вариант 2", "арбалет_1/арбалет1.png"),
    "арбалет_1/3": ("crossbow_1_3", "Арбалет I · вариант 3", "арбалет_1/арбалет1.png"),
    "арбалет_1/model": ("crossbow_1", "Арбалет I · основной", "арбалет_1/арбалет1.png"),
    "винчестер": ("winchester", "Винчестер", "винчестер.png"),
    "газета": ("newspaper", "Газета", "Газета.png"),
    "граната": ("grenade", "Граната", "граната.png"),
    "дробик1": ("shotgun_1", "Дробовик I", "дробик1.png"),
    "дробик2": ("shotgun_2", "Дробовик II", "дробик2.png"),
    "дробик3": ("shotgun_3", "Дробовик III", "дробик3.png"),
    "лук/1": ("bow_1", "Лук · вариант 1", "лук/лук.png"),
    "лук/2": ("bow_2", "Лук · вариант 2", "лук/лук.png"),
    "лук/3": ("bow_3", "Лук · вариант 3", "лук/лук.png"),
    "мосина+": ("mosin_plus", "Винтовка Мосина +", "мосина+.png"),
    "мосина": ("mosin", "Винтовка Мосина", "мосина+.png"),
    "огонь": ("fire_prop", "Огонь", "Огонь.png"),
    "револьвер": ("revolver_1", "Револьвер I", "Револьвер.png"),
    "револьвер2": ("revolver_2", "Револьвер II", "Револьвер2.png"),
    "револьвер3": ("revolver_3", "Револьвер III", "револьвер3.png"),
    "револьвер4": ("revolver_4", "Револьвер IV", "револьвер4.png"),
    "тnt": ("tnt_prop", "Динамит", "TNT.png"),
}
TRIANGLES = (0, 1, 2, 0, 2, 3)
MAX_ENTRY_BYTES = 4 * 1024 * 1024


def faces(start, end):
    x0, y0, z0 = start
    x1, y1, z1 = end
    return {
        "north": ((x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)),
        "south": ((x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)),
        "west": ((x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)),
        "east": ((x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)),
        "up": ((x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)),
        "down": ((x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)),
    }


def rotate(point, rotation):
    if not rotation or not rotation.get("angle"):
        return point
    origin = rotation["origin"]
    axis = "xyz".index(rotation["axis"])
    angle = math.radians(rotation["angle"])
    cosine, sine = math.cos(angle), math.sin(angle)
    values = [v - o for v, o in zip(point, origin)]
    a, b = (axis + 1) % 3, (axis + 2) % 3
    u, v = values[a], values[b]
    factor = 1 / cosine if rotation.get("rescale") else 1
    values[a] = (cosine * u - sine * v) * factor
    values[b] = (sine * u + cosine * v) * factor
    return tuple(v + o for v, o in zip(values, origin))


def mesh(model):
    positions, uv = [], []
    for element in model["elements"]:
        sides = faces(element["from"], element["to"])
        for name, face in element["faces"].items():
            u0, v0, u1, v1 = (v / 16 for v in face["uv"])
            texels = [(u0, 1 - v0), (u0, 1 - v1), (u1, 1 - v1), (u1, 1 - v0)]
            steps = face.get("rotation", 0) // 90
            corners = [rotate(v, element.get("rotation")) for v in sides[name]]
            for index in TRIANGLES:
                positions.extend(round((v - 8) / 16, 6) for v in corners[index])
                uv.extend(texels[(index + steps) % 4])
    if not positions:
        raise ValueError("Empty model")
    return positions, uv


def wavefront(positions, uv):
    vertices, vertex_ids, coords, coord_ids, triangles = [], {}, [], {}, []
    for i in range(0, len(positions), 9):
        triangle = []
        for j in range(3):
            p = tuple(positions[i + 3 * j:i + 3 * (j + 1)])
            offset = (i // 3 + j) * 2
            t = tuple(uv[offset:offset + 2])
            if p not in vertex_ids:
                vertices.append(p)
                vertex_ids[p] = len(vertices)
            if t not in coord_ids:
                coords.append(t)
                coord_ids[t] = len(coords)
            triangle.append(f"{vertex_ids[p]}/{coord_ids[t]}")
        if len({vertex.split("/")[0] for vertex in triangle}) == 3:
            triangles.append("f " + " ".join(triangle))
    if not triangles:
        raise ValueError("Model contains no OBJ triangles")
    lines = ["# Converted from the supplied Blockbench model"]
    lines.extend("v " + " ".join(f"{v:.6f}" for v in p) for p in vertices)
    lines.extend("vt " + " ".join(f"{v:.6f}" for v in t) for t in coords)
    lines.extend(("g mat1", *triangles, ""))
    return "\n".join(lines)


def display(model, mode):
    values = model.get("display", {}).get(mode + "person_righthand", {})
    return {
        "position": [v / 16 for v in values.get("translation", (0, 0, 0))],
        "rotation": values.get("rotation", [0, 0, 0]),
        "scale": values.get("scale", [1, 1, 1]),
    }


def number(value):
    return format(value, ".7g")


def weapon_definition(item_name, first, third):
    def vector(values):
        return ",".join(number(value) for value in values)

    # The SWORD item branch gives these assets a held 3D item and a creative entry.
    # HMG 3.2.8 exposes a shared scalar and separate offsets. Export keeps the
    # complete Blockbench preview transforms so further edits can be applied later.
    return "\n".join((
        "guerrila_cant_use_this",
        "Dont_Be_Inside_Root_Chest",
        "BulletPower,0",
        "BulletSpeed,0",
        "BlletSpread,0",
        "Recoil,0",
        "Attacking,0",
        "CanObj,true",
        f"Texture,{item_name}",
        f"ObjModel,{item_name}.obj",
        f"ObjTexture,{item_name}.png",
        "Tabname,DW_WildWest_Models",
        "ModelScala," + number(sum(first["scale"]) / 3),
        "InworldScale," + number(sum(third["scale"]) / 3),
        "ModelEquipped," + vector(first["position"]),
        "ThirdModelEquipped," + vector(third["position"]),
        *(f"ModelRotation{axis}," + vector([angle] * 3) for axis, angle in zip("XYZ", first["rotation"])),
        *(f"ModelRotation{axis}2," + vector([angle] * 3) for axis, angle in zip("XYZ", third["rotation"])),
        "ModelArm,false",
        "RenderCross,false",
        "RightType,0",
        f"SWORD,{item_name}",
        "",
    ))


def archive_entries(bundle):
    entries = {}
    for info in bundle.infolist():
        if info.is_dir():
            continue
        path = PurePosixPath(info.filename)
        if path.is_absolute() or ".." in path.parts or len(path.parts) < 2:
            raise ValueError(f"Invalid archive entry: {info.filename}")
        name = "/".join(path.parts[1:]).casefold()
        if name in entries or info.file_size > MAX_ENTRY_BYTES:
            raise ValueError(f"Duplicate or oversized archive entry: {name}")
        entries[name] = info
    return entries


def write_text(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(value, encoding="utf-8", newline="\n")


def import_models(archive: Path, pack: Path, emit_asset):
    entries = []
    languages = []
    pose_corrections = {}
    assets = pack / "assets" / "handmadeguns"
    geometry = assets / "textures" / "model"
    icons = assets / "textures" / "items"
    geometry.mkdir(parents=True, exist_ok=True)
    icons.mkdir(parents=True, exist_ok=True)

    with zipfile.ZipFile(archive, metadata_encoding="cp866") as bundle:
        files = archive_entries(bundle)
        actual_models = {name[:-5] for name in files if name.endswith(".json")}
        if actual_models != set(ARCHIVE_MODELS):
            raise ValueError(f"Unexpected archive model inventory: {actual_models ^ set(ARCHIVE_MODELS)}")
        for key, (item_key, title, texture_name) in ARCHIVE_MODELS.items():
            model_file = files[key + ".json"]
            raw = bundle.read(model_file)
            model = json.loads(raw)
            texture = bundle.read(files[texture_name.casefold()])
            if not texture.startswith(b"\x89PNG\r\n\x1a\n"):
                raise ValueError(f"Invalid texture: {texture_name}")
            vertices, uvs = mesh(model)
            png = "data:image/png;base64," + base64.b64encode(texture).decode("ascii")
            item_name = ITEM_PREFIX + item_key
            item_id = "hmg:" + item_name
            asset = emit_asset(item_id, [{"positions": vertices, "uv": uvs, "texture": png}])
            first, third = display(model, "first"), display(model, "third")
            write_text(geometry / (item_name + ".obj"), wavefront(vertices, uvs))
            (geometry / (item_name + ".png")).write_bytes(texture)
            # A scaled atlas is a usable inventory fallback when 3D items are disabled.
            (icons / (item_name + ".png")).write_bytes(texture)
            definition = weapon_definition(item_name, first, third)
            stock_pose = native_pose({"modelscala": [number(sum(first["scale"]) / 3)]}, "SWORD")
            desired_pose = imported_pose(item_key, first, third)
            pose_corrections[item_name] = corrections(desired_pose, stock_pose)
            write_text(pack / "guns" / (item_name + ".txt"), definition)
            languages.append(f"item.{item_name}.name={title}")
            entries.append({
                "id": item_id,
                "name": title,
                "pack": PACK_LABEL,
                "asset": asset,
                "assetId": item_id,
                "digest": hashlib.sha256(raw + texture + definition.encode("ascii")).hexdigest(),
                "source": {
                    "definition": f"{PACK_NAME}/guns/{item_name}.txt",
                    "model": f"{PACK_NAME}/assets/handmadeguns/textures/model/{item_name}.obj",
                    "archiveModel": model_file.filename,
                    "archiveTexture": texture_name,
                    "kind": "archive",
                },
                "transforms": {"first": first, "third": third},
                "nativePose": desired_pose,
            })

    write_text(pack / "assets" / "dwposebridge" / "wildwest_poses.json",
               json.dumps(pose_corrections, ensure_ascii=True, separators=(",", ":"), allow_nan=False) + "\n")
    write_text(pack / "addTab" / "WildWest.txt", "\n".join((
        "name,DW_WildWest_Models", f"Icon,HandmadeGuns:{ITEM_PREFIX}revolver_1", "End", "",
    )))
    write_text(assets / "lang" / "ru_RU.lang", "\n".join(("itemGroup.DW_WildWest_Models=Дикий Запад", *languages, "")))
    return entries
