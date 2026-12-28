"""Validate Fabric artifacts and publish a complete, retryable GitHub release."""

import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import re
import urllib.error
import urllib.request
from zipfile import ZipFile

from target import ROOT, TARGETS


def require(ok, message):
    if not ok:
        raise ValueError(message)


def version():
    base = re.search(r"^mod_version=(\d+\.\d+\.\d+)$", (ROOT / "gradle.properties").read_text(), re.M)
    number = os.environ["GITHUB_RUN_NUMBER"]
    require(base and re.fullmatch("[1-9][0-9]*", number), "Invalid release version or run number")
    return f"{base[1]}.{number}"


def filename(target, release):
    return f"immersive-portals-mc{target}-{release}.jar"


def check_dependencies(meta, embedded, properties):
    # Compare with the prepared project in the build job, before artifact upload.
    props = dict(line.split("=", 1) for line in properties.splitlines() if "=" in line)
    for key, prop in (("fabricloader", "loader_version"), ("fabric-api", "fabric_version")):
        require(meta["depends"][key] == ">=" + props[prop], f"Wrong {key} minimum")
    require(embedded["cloth-config"] == props["cloth_config_version"], "Wrong Cloth Config version")


def validate_jar(path, target, release, properties=None):
    require(path.name == filename(target, release), f"Wrong artifact name: {path}")
    with ZipFile(path) as jar:
        names = set(jar.namelist())
        require(len(names) == len(jar.namelist()) and jar.testzip() is None, f"Invalid ZIP: {path}")
        meta = json.loads(jar.read("fabric.mod.json"))
        require(meta["id"] == "immersive_portals" and meta["version"] == release, f"Wrong mod/version: {path}")
        deps = meta["depends"]
        require(deps["minecraft"] == target and deps["java"] == ">=25", f"Wrong game or Java: {path}")
        for dependency in ("fabricloader", "fabric-api"):
            require(re.fullmatch(r">=\d+\.\d+\.\d+(?:\+[\w.-]+)?", deps[dependency]),
                    f"Invalid {dependency} dependency in {path}")
        require(meta["accessWidener"] in names, f"Missing access widener: {path}")
        for side in ("main", "client", "server"):
            require(meta["entrypoints"][side], f"No {side} entrypoint")
            for entry in meta["entrypoints"][side]:
                require(entry.replace(".", "/") + ".class" in names, f"Missing {entry}")
        required = {"imm_ptl.mixins.json", "imm_ptl_peripheral.mixins.json", "imm_ptl_fabric.mixins.json",
                    "q_misc_util.mixins.json"}
        require(required <= set(meta["mixins"]), f"Missing required mixin configuration: {path}")
        for config in meta["mixins"]:
            mixin = json.loads(jar.read(config))
            for side in ("mixins", "client", "server"):
                for cls in mixin.get(side, []):
                    name = (mixin["package"] + "." + cls).replace(".", "/") + ".class"
                    require(name in names, f"Missing mixin {name}")
        require(not any(name.startswith(("org/immersiveportals/verification/", "org/immersiveportals/loopback/"))
                        or name.endswith((".java", "_smoke.mixins.json")) for name in names), "Test or source files in mod")
        render = jar.read("qouteall/imm_ptl/core/render/SinglePortalView.class")
        require(b"FUSE_VIEW" in render and b"fuseDepthTransform" in render, "Missing fuse renderer")
        shaders = "assets/immersive_portals/shaders/core/portal_composite."
        require(b"gl_FragDepth" in jar.read(shaders + "fsh") and b"FUSE_VIEW" in jar.read(shaders + "vsh"),
                "Missing fuse shaders")
        embedded = {}
        for entry in meta.get("jars", []):
            with ZipFile(io.BytesIO(jar.read(entry["file"]))) as nested:
                require(nested.testzip() is None, f"Corrupt nested JAR: {entry}")
                info = json.loads(nested.read("fabric.mod.json"))
                require(info["id"] not in embedded, f"Duplicate bundled mod in {path}")
                embedded[info["id"]] = info["version"]
        require("cloth-config" in embedded, f"Missing bundled Cloth Config in {path}")
        if properties is not None:
            check_dependencies(meta, embedded, properties)
        require("imm_ptl_sodium.mixins.json" in meta["mixins"], f"Missing Sodium adapter in {path}")
    return "sha256:" + hashlib.sha256(path.read_bytes()).hexdigest()


def validate_set(directory, release):
    paths = [directory / f"mc-{target}" / filename(target, release) for target in TARGETS]
    require(set(paths) == {p for p in directory.rglob("*") if p.is_file()}, "Missing or unexpected release files")
    return {path: validate_jar(path, target, release) for path, target in zip(paths, TARGETS)}


class GitHub:
    def __init__(self, repo, token):
        self.repo = repo
        self.token = token

    def __call__(self, method, route, data=None):
        upload = isinstance(data, Path)
        host = "uploads.github.com" if upload else "api.github.com"
        headers = {"Accept": "application/vnd.github+json", "Authorization": f"Bearer {self.token}"}
        if upload:
            headers["Content-Type"] = "application/java-archive"
            data = data.read_bytes()
        elif data is not None:
            headers["Content-Type"] = "application/json"
            data = json.dumps(data).encode()
        request = urllib.request.Request(f"https://{host}/repos/{self.repo}/{route}", data, headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=90) as response:
                return json.loads(response.read() or b"null")
        except urllib.error.HTTPError as error:
            if error.code == 404 and method == "GET" and route.startswith("git/ref/"):
                return None
            raise


def publish(api, release, sha, run_id, files):
    tag = f"v{release}"
    marker = f"<!-- immersive-portals run={run_id} commit={sha} -->"
    ref = f"git/ref/tags/{tag}"
    # Listing with push access includes unfinished drafts, unlike lookup by tag.
    page = 1
    while True:
        items = api("GET", f"releases?per_page=100&page={page}")
        matches = [item for item in items if item["tag_name"] == tag]
        if matches or len(items) < 100:
            break
        page += 1
    tag_ref = api("GET", ref)
    require(not tag_ref or tag_ref["object"]["sha"] == sha, "Tag belongs to a different commit")
    if matches:
        require(len(matches) == 1 and marker in (matches[0]["body"] or ""), "Release belongs to another run")
        item = matches[0]
        require(item["target_commitish"] == sha, "Unexpected release target")
    else:
        require(tag_ref is None, "Refusing to take over an existing tag")
        item = api("POST", "releases", {
            "tag_name": tag, "target_commitish": sha, "name": f"Immersive Portals {release}",
            "draft": True, "generate_release_notes": True,
            "body": f"{marker}\nInstall the JAR matching your Minecraft version with Fabric Loader and Fabric API.",
        })
    route = f"releases/{item['id']}"
    expected = {path.name: digest for path, digest in files.items()}

    def assets():
        result = api("GET", route + "/assets?per_page=100")
        found = {asset["name"]: asset for asset in result}
        require(len(found) == len(result) and found.keys() <= expected.keys(), "Unexpected release assets")
        return found

    present = assets()
    if item["draft"]:
        for path, digest in files.items():
            previous = present.get(path.name)
            if previous:
                if previous["state"] == "uploaded" and previous.get("digest") == digest:
                    continue
                # A failed upload can leave an empty 'starter' in our own draft.
                api("DELETE", f"releases/assets/{previous['id']}")
            api("POST", route + "/assets?name=" + path.name, path)
        present = assets()
    require({name: a.get("digest") for name, a in present.items() if a["state"] == "uploaded"} == expected,
            "GitHub assets do not match all verified local JARs")
    if item["draft"]:
        tag_ref = api("GET", ref)
        require(not tag_ref or tag_ref["object"]["sha"] == sha, "Tag changed during upload")
        item = api("PATCH", route, {"draft": False, "target_commitish": sha, "make_latest": "legacy"})
    require(not item["draft"] and api("GET", ref)["object"]["sha"] == sha, "Release or tag verification failed")
    print(item["html_url"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=["version", "check", "verify", "publish"])
    parser.add_argument("--target", choices=TARGETS)
    parser.add_argument("--directory", type=Path, default=ROOT / "build" / "release")
    args = parser.parse_args()
    release = version()
    if args.command == "version":
        print(release)
    elif args.command == "check":
        require(args.target, "--target required")
        project = ROOT / "build" / "targets" / args.target
        path = project / "build" / "libs" / filename(args.target, release)
        print(path, validate_jar(path, args.target, release, (project / "gradle.properties").read_text()))
    else:
        files = validate_set(args.directory, release)
        if args.command == "publish":
            require(os.environ.get("GITHUB_EVENT_NAME") == "push" and os.environ.get("GITHUB_REF") == "refs/heads/master",
                    "Publication requires an integration push")
            api = GitHub(os.environ["GITHUB_REPOSITORY"], os.environ["GH_TOKEN"])
            publish(api, release, os.environ["GITHUB_SHA"], os.environ["GITHUB_RUN_ID"], files)
        else:
            for path, digest in files.items():
                print(path, digest)


if __name__ == "__main__":
    main()
