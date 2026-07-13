# Immersive Portals — Agent Guide

## Project

Minecraft Fabric mod (multiversion). Creates portal mechanics between dimensions/locations.

## Build & Test

- **Build:** `./gradlew build -x test` (tests disabled by default; no test infra configured)
- **Run client:** `./gradlew runClient`
- **Run server:** `./gradlew runServer`
- **Clean:** `./gradlew clean`
- Check `build.gradle` / `gradle.properties` for Minecraft version, mappings channel, loader version — change per branch.

## Commit Rule

After every successful `./gradlew build`, commit. `git status` / `git diff` / `git log --oneline -3`, then stage all and commit with a descriptive message.

## Project Structure

- `src/main/java/qouteall/imm_ptl/core/` — core mod (portal entities, rendering, chunk loading, collision, teleportation, mixins)
- `src/main/java/qouteall/imm_ptl/peripheral/` — peripheral features (wand items, dim stack, alternate dimensions)
- `src/main/java/qouteall/q_misc_util/` — shared utilities, math, dimension ID mapping
- `src/main/resources/` — fabric.mod.json, 6 mixin configs, accesswidener, shaders, lang, textures
- Mixin-heavy: 150+ mixins across `core/mixin/`, `peripheral/mixin/`, `core/compat/mixin/`

## Entrypoints

| Entrypoint | Class |
|---|---|
| `main` | `PeripheralModEntry`, `IPModEntry`, `MiscUtilModEntry` |
| `client` | `PeripheralModEntryClient`, `IPModEntryClient`, `MiscUtilModEntryClient` |
| `server` | `IPModEntryDedicatedServer` |
| `modmenu` | `IPModMenuConfigEntry` |

## Conventions

- Mixins reference obfuscated names — use `@Shadow`, `@Inject`, `@Redirect` consistently.
- Add compat mixins to the correct config JSON + `IPCompatMixinPlugin`.
- `fabric.mod.json` declares entrypoints, 5 mixin configs, accesswidener, and dependency constraints.
- Accesswidener in `imm_ptl.accesswidener` — add entries there for inaccessible members.
- No test infra — two JUnit test files exist but tests are skipped in build.

## Key Commands

| Command | Purpose |
|---|---|
| `./gradlew build -x test` | Full build |
| `./gradlew runClient` | Launch Minecraft with mod |
| `./gradlew runServer` | Launch dedicated server |
