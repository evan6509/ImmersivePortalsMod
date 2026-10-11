# Minecraft 26.2 port checkpoints

Development branch: `codex/development`. Keep `master` for reviewed integration.
Last updated: October 10, 2026.

This file records resumable implementation checkpoints. Compilation does not
establish startup, working portals, or compatibility with optional renderers.

## Checkpoints

- Existing documentation changes saved separately in commit `7e692cf`.
- Implemented: registry IDs assigned before block/item construction; removed the
  configured accessor whose target class and `@Mixin` annotation were removed.
- Implemented: chunk ticket inspection uses `TicketStorage`; registered transient
  tickets request loading, simulation and dimension activity. Cleanup removes the
  exact stored tickets. Debug queries use the current ticket list API.

## Validation

- `./gradlew --no-daemon build -x test` passed for the first code checkpoint
  (Java 25; October 10, 2026). The initial offline attempt needed two uncached
  Cloth Config dependencies; the online build resolved them.
- Client/server startup and portal gameplay have not yet been validated.
- Before implementation, a partial static audit flagged obsolete targets/members
  in 36 of 149 configured required mixins. It did not check every injection
  instruction or callback signature, so additional runtime failures are expected.

## Next milestones

1. Apply required mixins on both client and dedicated server; load a new world.
2. Restore dimension-aware teleport corrections, chunk/entity synchronization and
   initial Fabric chunk attachment synchronization.
3. Implement coherent per-view extraction/render state and an offscreen portal
   render with GPU upload, draw and composition; verify one cross-dimension portal.
4. Finish clipping, reversed-Z depth, fog/lightmaps, visibility, transparency,
   recursion, mirrors/scaling, split entities and GPU resource disposal.
5. Replace removed DimLib dimension lifecycle hooks; restore alternate dimensions,
   stacks, legacy portal-shape migration, overlays, indicators and GUI rendering.
6. Port and test optional Sodium/Iris/GravityChanger source sets; correct build
   wiring, runtime gating and support metadata.

## Known startup contracts still needing repair

The initial audit found stale hooks in level weather, chunk-ready callbacks,
minecart/entity collision, container viewers, entity broadcasts, item throwers,
server teleportation, client world/player ownership, debug display, interpolation,
Minecraft/GameRenderer fields, picking, ambient sounds, fog, particles, camera,
submission buffers, screen effects, isometric projection and dimension-stack
startup. Port behavior to actual 26.2 APIs rather than disabling required hooks.

The rendering redesign must account for extraction preceding drawing and the
26.2 reversed-Z convention. The current render-pass API lacks the stencil
reference/operations required by the old recursive renderer; choose a texture
mask approach or implement suitable backend support. Optional Vulkan support
also requires replacing raw OpenGL calls or explicitly limiting initial support.
