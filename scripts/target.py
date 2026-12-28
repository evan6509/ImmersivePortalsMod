"""Prepare an isolated Gradle project, or save the source changes for a Minecraft port."""

import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
BASE = "26.2"
TARGETS = (BASE, "26.3", "26.4", "26.4.1")
INPUTS = ("src", "gradle", "gradlew", "gradlew.bat", "build.gradle", "settings.gradle",
          "gradle.properties", "LICENSE")


def copy_inputs(source, dest):
    dest.mkdir(parents=True, exist_ok=True)
    for name in INPUTS:
        item = source / name
        if item.is_dir():
            shutil.copytree(item, dest / name, ignore=shutil.ignore_patterns("immersive_portals.timestamp"))
        else:
            shutil.copy2(item, dest / name)


def fingerprint(project):
    digest = hashlib.sha256()
    for name in INPUTS:
        item = project / name
        for path in sorted(item.rglob("*")) if item.is_dir() else [item]:
            if path.is_file() and path.name != "immersive_portals.timestamp":
                digest.update(path.relative_to(project).as_posix().encode() + b"\0")
                digest.update(hashlib.sha256(path.read_bytes()).digest())
    return digest.hexdigest()


def prepare(version, project, patch):
    # Apply in a temporary directory first. A conflict leaves prior builds intact.
    project.mkdir(parents=True, exist_ok=True)
    stamp = project / ".target-inputs"
    with tempfile.TemporaryDirectory(dir=project.parent) as tmp:
        stage = Path(tmp)
        copy_inputs(ROOT, stage)
        if version != BASE:
            subprocess.run(["git", "apply", "--no-index", "--directory", stage.relative_to(ROOT), patch],
                           cwd=ROOT, check=True)
        properties = (stage / "gradle.properties").read_text().splitlines()
        if "minecraft_version=" + version not in properties:
            raise ValueError(f"Expected minecraft_version={version} in {version} project")
        current = fingerprint(stage)
        if any((project / name).exists() for name in INPUTS):
            saved = stamp.read_text() if stamp.exists() else current
            if fingerprint(project) not in (current, saved):
                raise ValueError(f"Unsaved inputs in {project}. Save the port or move the changes before preparing.")
        # Keep each target's Loom cache, generated classes and game runs separate.
        for name in INPUTS:
            dest = project / name
            if dest.is_dir():
                shutil.rmtree(dest)
            (stage / name).replace(dest)
        shutil.copytree(ROOT / "scripts", project / "scripts", dirs_exist_ok=True)
        stamp.write_text(current)
    print(project)


def save(version, project, patch):
    if version == BASE:
        raise ValueError("Edit 26.2 directly in the checkout")
    with tempfile.TemporaryDirectory() as tmp:
        copy_inputs(ROOT, Path(tmp) / "a")
        copy_inputs(project, Path(tmp) / "b")
        diff = subprocess.run(["git", "diff", "--no-index", "--no-prefix", "--no-renames", "--binary",
                               "--no-color", "a", "b"], cwd=tmp, stdout=subprocess.PIPE)
        if diff.returncode != 1:
            diff.check_returncode()
            raise ValueError("No target changes")
        patch.parent.mkdir(parents=True, exist_ok=True)
        patch.write_bytes(diff.stdout)
        (project / ".target-inputs").write_text(fingerprint(project))
    print(patch)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=["init", "prepare", "save"])
    parser.add_argument("version", choices=TARGETS)
    args = parser.parse_args()
    project = ROOT / "build" / "targets" / args.version
    patch = ROOT / "versions" / args.version / "port.patch"
    if args.command == "init":
        project.mkdir(parents=True, exist_ok=False)
        copy_inputs(ROOT, project)
        shutil.copytree(ROOT / "scripts", project / "scripts")
        print(project)
    elif args.command == "prepare":
        prepare(args.version, project, patch)
    else:
        save(args.version, project, patch)
