# Immersive Portals — Agent Guide

## Project

Minecraft Fabric mod (multiversion). Creates portal mechanics between dimensions/locations.

## Build & Test

- **Build:** `./gradlew build`
- **Run client:** `./gradlew runClient`
- **Run server:** `./gradlew runServer`
- **Clean:** `./gradlew clean`
- Check `build.gradle` / `gradle.properties` for the Minecraft version, mappings channel, and Fabric loader version — these change per branch.

## Project Structure (expected)

- `src/main/java/` — main source
- `src/main/resources/` — mod metadata (`fabric.mod.json`), mixin configs
- `versions/` or `src/main/java/.../versions/` — cross-version compatibility shims
- Mixin-heavy: look for `@Mixin` targets in `src/main/java/.../mixin/`

## Conventions

- Follow existing code style (tabs vs spaces, import order) observed in neighboring files.
- Mixins reference obfuscated names — use `@Shadow`, `@Inject`, `@Redirect` patterns consistently.
- `fabric.mod.json` declares entrypoints, mixin configs, and dependencies.

## Key Commands

| Command | Purpose |
|---|---|
| `./gradlew build` | Full build |
| `./gradlew runClient` | Launch Minecraft with mod |
| `./gradlew runServer` | Launch dedicated server |

Update this file as the project evolves.
