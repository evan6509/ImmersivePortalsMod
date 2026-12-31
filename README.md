# Immersive Portals for Fabric

**Experimental Minecraft 26.x port.** This fork is based on [Immersive Portals by qouteall and contributors](https://github.com/iPortalTeam/ImmersivePortalsMod). It is unofficial and is not endorsed by the upstream project. See [LICENSE](LICENSE) (Apache-2.0).

Immersive Portals is designed to provide see-through portals, seamless teleportation, and "Non-Euclidean" space effects. These upstream features are the goal of this port; full gameplay compatibility on 26.2 is not established.

![immptl.png](https://i.loli.net/2021/09/30/chHMG45dsnZNqep.png)

Upstream project links (not downloads of this fork):

[On CurseForge](https://www.curseforge.com/minecraft/mc-mods/immersive-portals-mod)     [On Modrinth](https://modrinth.com/mod/immersiveportals)     [Website](https://qouteall.fun/immptl/)

## Choosing a build

Use the JAR with your exact Minecraft version in its filename. Install it with matching
Fabric Loader and Fabric API on the client and server. Cloth Config is bundled. Sodium
is optional. Check each version's notes for tested dependencies and known limitations.

| Minecraft build and notes | Fabric Loader minimum | Fabric API minimum | Tested Sodium |
| --- | --- | --- | --- |
| [26.2](PORTING_STATUS.md#fuse-views-on-262) (default) | 0.19.3 | 0.154.2+26.2 | 0.9.1 |
| [26.3](versions/26.3/README.md) | 0.20.1 | 0.170.0+26.3 | 0.9.4 |
| [26.4](versions/26.4/README.md) | 0.20.1 | 0.169.4+26.4 | 0.9.4 |
| [26.4.1](versions/26.4.1/README.md) | 0.20.1 | 0.170.1+26.4.1 | 0.9.4 |

[Porting status](PORTING_STATUS.md)
records which gameplay and graphics checks have passed. [Audit repairs](AUDIT_REPAIRS.md)
covers the earlier porting findings. Iris and GravityChanger integration remain experimental.
This repository builds Fabric. The [Forge/NeoForge project](https://github.com/iPortalTeam/ImmersivePortalsModForNeo)
is separate.

## API

The source retains APIs intended to support the following upstream capabilities; their runtime behavior on 26.2 is not fully verified:

* Manage see-through portals
* Dynamically add dimensions
* Synchronize remote chunks to client
* Render the world into GUI
* Other utilities

[API description](https://qouteall.fun/immptl/wiki/API-for-Other-Mods.html).

## Upgrading an existing configuration

The hidden options `sharedBlockMeshBufferOptimization` and `saveMemoryInBufferPack`
had no effect on retained views. Remove them from existing JSON if desired. The
`shared_block_mesh_builder` debug switch has also been removed. The scale limit
now accepts 4 through 128, including saved values below 8.

Portal generation rules require positive space ratios. Floor generators need
a clear frame and opening above solid support and fail if no safe site exists.
For consumable rules, keep the triggering stack in hand until generation completes.
Moving it or picking up a pending thrown item cancels the attempt without a charge.

Wand cuts keep the original ordinary portal cluster until placement succeeds.
Mirrors, framed portals and unloaded linked faces cannot be cut. Repeat border
clearing within 600 ticks for the same zone and bounds to confirm the edit.

## Build and development

Use JDK 25 and the Gradle wrapper. The default build uses Fabric Loader 0.19.3,
Fabric API 0.154.2+26.2 and Cloth Config 26.2.155.

```sh
./gradlew build
```

The installable default artifact is `build/libs/immersive-portals-mc26.2-6.0.7.jar`.
The `-sources.jar` is for development. The build runs the JUnit suite.
Run the separate [verification tasks](scripts/mixin-preflight.md) to check
mixins, geometry, camera math and headless rendering.

### Isolated targets

Each later version has a patch under `versions/<minecraft>/port.patch`. To build one
target, prepare it from the shared source tree, then run its own wrapper.

```sh
python3 scripts/target.py prepare 26.4.1
cd build/targets/26.4.1
./gradlew build
```

The generated project keeps its own `.gradle`, `build/libs` and test runs. Edit common
code in the checkout. For a version-specific change, edit the prepared project, then
run `python3 scripts/target.py save 26.4.1` from the checkout root **before** preparing
again. Commit the resulting patch. A conflicting patch stops preparation. The top-level
`build` directory is disposable, so save changes before running a top-level clean.

### Automatic releases

[GitHub Actions](.github/workflows/release.yml) checks pull requests to `main` and
pushes to `main`. Only a successful push build can publish. The workflow takes
`mod_version` from the root Gradle properties and appends the workflow run number.
For example, run 123 builds version `6.0.7.123` for every target and tags the integration
commit `v6.0.7.123`. A rerun keeps that version.

The build jobs run the non-game checks and validate the packaged mods. A separate
write-enabled job checks the complete set, uploads only installable JARs to a draft,
and verifies the uploaded SHA-256 digests before publishing. An interrupted run can
resume its draft. A matching published release needs no changes. A conflicting tag,
foreign draft or mismatched published artifact stops publication. Headless Minecraft
tests remain a separate desktop check.

Run `python3 -m unittest discover -s scripts -p "test_*.py"` to test target isolation
and publication recovery without contacting GitHub.

## Other

[Wiki](https://qouteall.fun/immptl/wiki/)

[Discord Server](https://discord.gg/BZxgURK)

[Support qouteall on Patreon](https://www.patreon.com/qouteall)

