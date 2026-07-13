# Immersive Portals — Agent Guide

Minecraft Fabric mod being ported to **Minecraft 26.2**. Creates see-through portals between dimensions/locations.

Mod ID `immersive_portals` (aliases: `iportal`, `imm_ptl_core`, `immersive_portals_core`).

## Build

Build: `./gradlew build -x test` (no test infra — 2 JUnit stubs exist but unused)

Run client: `./gradlew runClient` | Run server: `./gradlew runServer`

Clean: `./gradlew clean`

**Check `git status` before building** — working tree may have uncommitted changes.

| Config | Value |
|---|---|
| Java target | 25 |
| Gradle wrapper | 9.6.1 |
| Minecraft | 26.2 |
| Fabric Loader | 0.19.3 |
| Branch | `26.2` |

No CI, no linters, no formatters, no pre-commit hooks.

## Architecture — 3 sub-modules + 3 optional compat source sets

| Module | Main entrypoint | Source package |
|---|---|---|
| Core | `IPModEntry` (mod init, RequiemCompat, entity/block reg) | `qouteall.imm_ptl.core` |
| Peripheral | `PeripheralModEntry` (blocks, items, tabs, chunk gen, biome src) | `qouteall.imm_ptl.peripheral` |
| Misc Util | `MiscUtilModEntry` (RPC, networking, dim ID init) | `qouteall.q_misc_util` |
| Sodium compat | `src/sodium/` | compiled only when `enable_sodium=true` |
| Iris compat | `src/iris/` | compiled only when `enable_iris=true` |
| GravityChanger compat | `src/gravityChanger/` | compiled only when `enable_gravity_changer=true` |

Client entrypoints: `IPModEntryClient`, `MiscUtilModEntryClient`, `PeripheralModEntryClient` (all exist).

Server: `IPModEntryDedicatedServer` | ModMenu: `IPModMenuConfigEntry`.

## Mixins

| Config | Required | Plugin | Targets (common + client) |
|---|---|---|---|
| `imm_ptl.mixins.json` | yes | `IPMixinPlugin` | 75 + 31 |
| `imm_ptl_peripheral.mixins.json` | yes | `IPPeripheralMixinPlugin` | 10 + 8 |
| `imm_ptl_fabric.mixins.json` | yes | none | 2 + 2 |
| `imm_ptl_compat.mixins.json` | **no** | `IPCompatMixinPlugin` | 0 (legacy, plugin-gated) |
| `imm_ptl_sodium.mixins.json` | **no** | none | 0 + 9 (loaded only when `enable_sodium=true`) |
| `imm_ptl_iris.mixins.json` | **no** | none | 0 + 7 (loaded only when `enable_iris=true`) |
| `q_misc_util.mixins.json` | yes | none | 3 + 2 |

Access widener: `src/main/resources/imm_ptl.accesswidener`.

## Optional dependencies

Enable in `gradle.properties`:

| Flag | Dependency |
|---|---|
| `enable_sodium=true` | `maven.modrinth:sodium:mc26.2-0.9.1` |
| `enable_iris=true` | `maven.modrinth:iris:1.11.1+mc26.2` |
| `enable_gravity_changer=true` | `maven.modrinth:gravity-changer-unofficial-port:1.5.0-beta.1` |

`dimlib` and `gravity_changer` (qouteall JitPack) are removed; dimension API is being internalized and GravityChanger compat targets the unofficial 26.2 port.

## Key conventions

- **Mojang mappings** (obf names in mixin targets)
- Mixins use `@Shadow`, `@Inject` (`HEAD`/`RETURN`/`TAIL`), `@Redirect`, `@Unique`, `@Mutable`
- Interface-extending mixins prefixed `IE`, injection mixins prefixed `Mixin`, suffixes indicate purpose (`_C`=client, `_P`=portal_gen, `_CVB`=change_vanilla_behavior, `_Debug`, `_Redirect`)
- `@IPVanillaCopy` annotation on vanilla method copies
- Package naming: `qouteall.imm_ptl.core.mixin.{common,client}.{feature}/`
- `fabric.mod.json` declares mod aliases, Sodium/Iris version pins, Lithium & Dashloader shader disables, Polymer networking disable, and `fabric-renderer-indigo:force_compatibility: true`

## Commit rule

After every successful `./gradlew build`: `git status && git diff && git log --oneline -3`, then stage all and commit with a descriptive message.

## Current port status

The mod is being ported to MC 26.2. Core compilation and functionality are the first priority; Sodium/Iris/GravityChanger compat source sets are disabled by default and will be ported after core features work.
