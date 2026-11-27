"""Compile the current v22 source changes against the archived NPC Patrols release."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
from zipfile import ZIP_DEFLATED, ZipFile

BASELINE_SHA = "0fc440ce7981d712c50ef42c1920447c7f2a3b2c4bae9d8af9faa30bde6dc5d6"
PREFIX = "dev/dreamwalker/bloodbornedw"
SOURCES = {
    "DW-City-Visuals/src/main/java": (
        "composite/GridCubePlacement", "composite/PlacementRotation",
        "composite/overlaymixin/CompactPlacementRotationMixin",
        "composite/overlaymixin/GridCubeUseMixin", "composite/overlaymixin/GridCubeArtMixin",
        "composite/studiomixin/StudioOrdinaryPlacementMixin", "editor/catalogue/EditorCatalogue",
    ),
    "DW-City-Visuals/src/client/java": (
        "visual/ExcaliburVisualPack", "visual/mixin/ExcaliburVisualPackMixin",
        "visual/mixin/GridCubeHandMixin", "tool/NoCollideKeyClient",
    ),
    "bloodborne complete/src/architecture/java": (
        "architecture/NoCollidePlacement", "building/mixin/PaintingSupportMixin",
        "tool/ToolTarget", "tool/StageDirectorActors",
    ),
}
CONFIGS = {
    "dw-city-visuals.mixins.json": {"client": ("ExcaliburVisualPackMixin", "GridCubeHandMixin")},
    "dw-placement-rotation.mixins.json": {"mixins": ("GridCubeUseMixin", "GridCubeArtMixin")},
    "bloodborne_dw.building-fixes.mixins.json": {"mixins": ("PaintingSupportMixin",)},
}


def sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def call(*argv):
    subprocess.run(argv, check=True)


def encoded(data):
    return (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def package(baseline, remapped, output, suffix):
    classes = {p.relative_to(remapped).as_posix(): p.read_bytes() for p in remapped.rglob("*.class")}
    required = {f"{PREFIX}/{stem}.class" for group in SOURCES.values() for stem in group}
    if not required.issubset(classes):
        raise ValueError(f"Missing compiled classes: {sorted(required - classes.keys())}")

    with ZipFile(baseline) as release:
        manifest = json.loads(release.read("fabric.mod.json"))
        if not manifest["version"].endswith(".forms.6"):
            raise ValueError("Unexpected NPC Patrols manifest version")
        manifest["version"] = manifest["version"].removesuffix(".forms.6") + suffix
        replacements = {"fabric.mod.json": encoded(manifest), **classes}
        for config, entries in CONFIGS.items():
            content = json.loads(release.read(config))
            for side, mixins in entries.items():
                targets = content.setdefault(side, [])
                targets.extend(mixin for mixin in mixins if mixin not in targets)
            replacements[config] = encoded(content)

        temporary = output.with_suffix(".jar.part")
        with ZipFile(temporary, "w", compression=ZIP_DEFLATED) as built:
            for member in release.infolist():
                override = replacements.pop(member.filename, None)
                built.writestr(member, release.read(member) if override is None else override)
            for name, data in sorted(replacements.items()):
                built.writestr(name, data)
    with ZipFile(temporary) as built:
        if built.testzip() is not None or len(built.namelist()) != len(set(built.namelist())):
            raise ValueError("Output failed ZIP validation")
    temporary.replace(output)
    print(f"{output}: {manifest['version']}, {sha(output)}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--baseline", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--scratch", type=Path, required=True)
    parser.add_argument("--compile-classpath-file", type=Path, required=True)
    parser.add_argument("--remapper-classpath-file", type=Path, required=True)
    parser.add_argument("--mappings", type=Path, required=True)
    parser.add_argument("--remap-classpath", type=Path, nargs="+", required=True)
    parser.add_argument("--version-suffix", default=".forms.7")
    args = parser.parse_args()
    if sha(args.baseline) != BASELINE_SHA:
        parser.error("Wrong NPC Patrols input JAR")
    if args.output.exists():
        parser.error("Output already exists")
    root = Path(__file__).resolve().parents[2]
    named = args.scratch / "named"
    remapped = args.scratch / "intermediary"
    named.mkdir(parents=True)
    remapped.mkdir()
    args.output.parent.mkdir(parents=True, exist_ok=True)

    toolchain = Path(os.environ["JAVA_HOME"]) / "bin"
    sources = [root / source_set / PREFIX / f"{stem}.java"
               for source_set, stems in SOURCES.items() for stem in stems]
    classpath = args.compile_classpath_file.read_text("utf-8-sig").strip()
    argv = ["-proc:none", "--release", "17", "-encoding", "UTF-8", "-cp", classpath,
            "-d", str(named), *map(str, sources)]
    argfile = args.scratch / "javac.args"
    argfile.write_text("\n".join(json.dumps(arg.replace("\\", "/")) for arg in argv), encoding="utf-8")
    call(toolchain / "javac", "@" + str(argfile))

    remapper = args.remapper_classpath_file.read_text("utf-8-sig").strip()
    call(toolchain / "java", "-Xmx2g", "-cp", remapper, "net.fabricmc.tinyremapper.Main",
         named, remapped, args.mappings, "named", "intermediary", *args.remap_classpath,
         "--mixin", "--threads=2", "--ignoreConflicts")
    package(args.baseline, remapped, args.output, args.version_suffix)


if __name__ == "__main__":
    main()
