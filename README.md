# Immersive Portals Mod (MC 26.2 Port)

**Experimental, unreleased Minecraft 26.2 Fabric port.** This fork is based on [Immersive Portals by qouteall and contributors](https://github.com/iPortalTeam/ImmersivePortalsMod). It is unofficial and is not endorsed by the upstream project. See [LICENSE](LICENSE) (Apache-2.0).

Immersive Portals is designed to provide see-through portals, seamless teleportation, and "Non-Euclidean" space effects. These upstream features are the goal of this port; full gameplay compatibility on 26.2 is not established.

![immptl.png](https://i.loli.net/2021/09/30/chHMG45dsnZNqep.png)

Upstream project links (not downloads of this fork):

[On CurseForge](https://www.curseforge.com/minecraft/mc-mods/immersive-portals-mod)     [On Modrinth](https://modrinth.com/mod/immersiveportals)     [Website](https://qouteall.fun/immptl/)

## Development status

The current development branch, `codex/development`, targets **Minecraft 26.2 only**, using Fabric. The broader `minecraft >=26.2` metadata predicate does not establish support for 26.3 or later. This repository is the Fabric port; the [separate Forge/NeoForge project](https://github.com/iPortalTeam/ImmersivePortalsModForNeo) is not built here.

[AGENTS.md](AGENTS.md) records completion of the core, peripheral, and miscellaneous utility compilation port. Compilation does not establish client startup, portal rendering, multiplayer behavior, or playable runtime support. Phase 2 runtime work remains pending: source still contains incomplete shader/framebuffer helpers, cross-portal entity submission, and GUI rendering paths. Some rendering paths have been updated, but full portal rendering is not verified.

Portals work with Sodium 0.9.1, whose support is part of the default build but does not require Sodium. The Iris and GravityChanger compatibility source sets are disabled by default (`enable_iris` and `enable_gravity_changer` in `gradle.properties`); their dependency coordinates and opt-in flags are not evidence of working 26.2 compatibility. Upstream features such as nested portals, scale/gravity changes, and multi-dimension rendering should not be assumed to work in this port. [Upstream implementation details](https://qouteall.fun/immptl/wiki/Implementation-Details).

This fork has no published GitHub Release. The configured project version `6.0.7` is a development build version, not a published 26.2 release. No GitHub Actions workflow or artifact-download path is configured in this checkout.


## API

The source retains APIs intended to support the following upstream capabilities; their runtime behavior on 26.2 is not fully verified:

* Manage see-through portals
* Dynamically add dimensions
* Synchronize remote chunks to client
* Render the world into GUI
* Other utilities

[API description](https://qouteall.fun/immptl/wiki/API-for-Other-Mods.html).

## Build and development

Use JDK **25**. The checked-in Gradle wrapper selects **9.6.1**. Build dependencies target Minecraft **26.2**, Fabric Loader **0.19.3**, and Fabric API **0.154.2+26.2**. Runtime metadata requires Java >=25, Loader >=0.19.0, and Fabric API >=0.152.0; use the build's target versions for development. Cloth Config **26.2.155** is bundled; Mod Menu is optional.

```sh
./gradlew build -x test
```

The configured main artifact is `build/libs/immersive-portals-6.0.7.jar`; this is a local development artifact, not a verified release download. For experimental local installation, use the main JAR with Fabric Loader and Fabric API for Minecraft 26.2 in the instance's `mods` directory. This mod includes client rendering and networking code and is not a server-only mod; modded multiplayer requires it on clients as well as the server. Installation does not establish gameplay support.

Developer launch tasks are `./gradlew runClient` and `./gradlew runServer`. [Fabric setup guide](https://fabricmc.net/wiki/tutorial:setup).

### Verification boundaries (2026-10-24)

With Java 25, `./gradlew --no-daemon --max-workers=1 --console=plain build -x test` passed and produced `build/libs/immersive-portals-6.0.7.jar`. This is compilation/package evidence only, not proof of playable portal functionality or a release.

`-x test` skips automated tests. Mixin checks (`checkClientMixins`, `checkServerMixins`), focused geometry/camera/networking checks, and client smoke-test source are present; the checks are not wired into `build` and were not run here. No client/server runtime launch, connected-client session, or gameplay test was performed. Full 26.2 rendering and gameplay support remains unverified.

## Other

[Wiki](https://qouteall.fun/immptl/wiki/)

[Discord Server](https://discord.gg/BZxgURK)

[Support qouteall on Patreon](https://www.patreon.com/qouteall)

