# Immersive Portals — Agent Guide

Minecraft Fabric mod (multiversion, **no longer maintained**). Creates see-through portals between dimensions/locations.

Mod ID `immersive_portals` (aliases: `iportal`, `imm_ptl_core`, `immersive_portals_core`).

## Build

Build: `./gradlew build -x test` (no test infra — 2 JUnit stubs exist but unused)

Run client: `./gradlew runClient` | Run server: `./gradlew runServer`

Clean: `./gradlew clean`

**Check `git status` before building** — working tree may have uncommitted deletions that break compilation. Restore with `git checkout -- <file>`.

| Config | Value |
|---|---|
| Java target | 25 |
| Gradle wrapper | 9.6.1 |
| Minecraft | 26.2 |
| Fabric Loader | 0.19.3 |
| Branch | `26.2` |

No CI, no linters, no formatters, no pre-commit hooks.

## Architecture — 3 sub-modules

| Module | Main entrypoint | Source package |
|---|---|---|
| Core | `IPModEntry` (mod init, RequiemCompat, entity/block reg) | `qouteall.imm_ptl.core` |
| Peripheral | `PeripheralModEntry` (blocks, items, tabs, chunk gen, biome src) | `qouteall.imm_ptl.peripheral` |
| Misc Util | `MiscUtilModEntry` (RPC, networking, dim ID init) | `qouteall.q_misc_util` |

Client entrypoints: `IPModEntryClient`, `MiscUtilModEntryClient` (both exist). `PeripheralModEntryClient` is declared in `fabric.mod.json` but **deleted in working tree**.

Server: `IPModEntryDedicatedServer` | ModMenu: `IPModMenuConfigEntry`.

## Mixins — 133 declared targets, 5 configs, 3 plugins

| Config | Required | Plugin | Targets (common + client) |
|---|---|---|---|
| `imm_ptl.mixins.json` | yes | `IPMixinPlugin` | 75 + 31 (parsed from JSON) |
| `imm_ptl_peripheral.mixins.json` | yes | `IPPeripheralMixinPlugin` | 10 + 8 (sources deleted in tree) |
| `imm_ptl_fabric.mixins.json` | yes | none | 2 + 2 |
| `imm_ptl_compat.mixins.json` | **no** | `IPCompatMixinPlugin` | 0 (all plugin-gated by mod check) |
| `q_misc_util.mixins.json` | yes | none | 3 + 2 |

Compat mixins are **opt-in**: `IPCompatMixinPlugin.shouldApplyMixin()` checks for sodium, iris, flywheel, cardinal-components via `FabricLoader`. Config is `required: false`.

Access widener: `src/main/resources/imm_ptl.accesswidener` (13 active entries).

## Key conventions

- **Mojang mappings** (obf names in mixin targets)
- Mixins use `@Shadow`, `@Inject` (`HEAD`/`RETURN`/`TAIL`), `@Redirect`, `@Unique`, `@Mutable`
- Interface-extending mixins prefixed `IE`, injection mixins prefixed `Mixin`, suffixes indicate purpose (`_C`=client, `_P`=portal_gen, `_CVB`=change_vanilla_behavior, `_Debug`, `_Redirect`)
- `@IPVanillaCopy` annotation on vanilla method copies
- Package naming: `qouteall.imm_ptl.core.mixin.{common,client}.{feature}/`
- `fabric.mod.json` declares mod aliases, Sodium/Iris version pins, Lithium & Dashloader shader disables, Polymer networking disable, and `fabric-renderer-indigo:force_compatibility: true`

## Commit rule

After every successful `./gradlew build`: `git status && git diff && git log --oneline -3`, then stage all and commit with a descriptive message.
