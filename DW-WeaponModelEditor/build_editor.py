"""Create an offline model editor and the Wild West HandmadeGuns content pack."""
from __future__ import annotations

import argparse
import hashlib
import json
import shutil
from pathlib import Path

from hmg_catalog import read_hmg
from import_archive import PACK_NAME, import_models, write_text


def compact(data):
    return json.dumps(data, ensure_ascii=True, separators=(",", ":"), allow_nan=False)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--packs", required=True, type=Path)
    parser.add_argument("--archive", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    root = Path(__file__).resolve().parent
    parser.add_argument("--bridge-jar", type=Path,
                        default=root / "pose-bridge" / "build" / "DW-PoseBridge-1.0.0.jar",
                        help="Built Forge 1.7.10 client renderer for the imported pack")
    args = parser.parse_args()
    if not args.bridge_jar.is_file():
        parser.error("Build pose-bridge/build.ps1 or specify the released client JAR with --bridge-jar")
    output = args.output.resolve()
    viewer = output / "Editor"
    emit_paths = {}

    for file in ("index.html", "style.css", "app.js", "pose-scene.js", "vendor/three.min.js", "vendor/three.LICENSE"):
        target = viewer / file
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(root / "viewer" / file, target)

    def emit_asset(key, parts):
        if key in emit_paths:
            return emit_paths[key]
        short_id = hashlib.sha256(key.encode("utf-8")).hexdigest()[:24]
        path = f"models/{short_id}.js"
        for part in parts:
            vertices, uv = part["positions"], part["uv"]
            if len(vertices) % 9 or len(uv) != len(vertices) * 2 // 3:
                raise ValueError(f"Invalid mesh indices for {key}")
        write_text(viewer / path, f"window.DW_ASSET({compact(key)},{compact({'parts': parts})});\n")
        emit_paths[key] = path
        return path

    client_mods = output / "ClientMods"
    client_mods.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(args.bridge_jar, client_mods / "DW-PoseBridge-1.0.0.jar")
    pack = output / "Pack" / PACK_NAME
    originals = read_hmg(args.packs, emit_asset, exclude={PACK_NAME})
    imported = import_models(args.archive, pack, emit_asset)
    items = imported + originals
    if len({item["id"] for item in items}) != len(items):
        raise ValueError("Duplicate item IDs in catalog")
    build_id = hashlib.sha256(compact([(item["id"], item["digest"]) for item in items]).encode("ascii")).hexdigest()
    catalog = {"schema": "dw-weapon-catalog-v1", "catalogId": build_id, "items": items}
    write_text(viewer / "catalog.js", "window.DW_CATALOG=" + compact(catalog) + ";\n")
    write_text(
        output / "catalog-manifest.json",
        json.dumps(catalog, ensure_ascii=False, indent=2, allow_nan=False) + "\n",
    )
    write_text(output / "Open Editor.cmd", '@echo off\nstart "" "%~dp0Editor\\index.html"\n')
    print(f"Catalog {build_id}; {len(originals)} installed + {len(imported)} imported; {len(emit_paths)} assets")


if __name__ == "__main__":
    main()
