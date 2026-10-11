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
- Implemented: current client world/player ownership, map IDs, framebuffer/render
  buffers, initial screens and transparency hooks. Rendering itself is unfinished.
- Implemented: current server chunk-ready, dimension-stack startup, teleport,
  item-thrower, container-viewer and entity-packet hooks. Teleport corrections
  preserve vanilla relative-position/velocity handling; dimension metadata still
  needs a dedicated protocol.
- Added: `checkServerMixins` and `checkClientMixins`, which define required target
  classes through Fabric Knot without invoking Minecraft main. See
  `scripts/mixin-preflight.md` for scope and reports.
- Implemented: visible chunk-holder access, portal-aware dimension activity and
  container reach, projectile owner lookup via `EntityReference`, current block
  interaction signatures, client movement/light/packet-processing signatures,
  ambient sound world ownership and Fabric invalidation callback dispatch.
- Implemented: skyland noise router construction preserving the old climate
  noise rather than invoking removed `NoiseRouterData.noNewCaves`.

## Validation

- `./gradlew --no-daemon build -x test` passed for the first code checkpoint
  (Java 25; October 10, 2026). The initial offline attempt needed two uncached
  Cloth Config dependencies; the online build resolved them.
- `./gradlew --no-daemon --offline build -x test compileMixinAuditJava` passed
  for the second and third code checkpoints. The preflight dry-run graph contains neither
  game launch tasks nor client asset/native setup tasks.
- Client/server startup and portal gameplay have not yet been validated.
- The first real Knot preflight completed on both sides: 49/67 server targets
  and 59/107 client targets defined successfully. Failed targets can share an
  underlying mixin failure; these counts are not counts of distinct bugs.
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

Remaining initial-audit findings include minecart/entity collision, debug display,
interpolation, GameRenderer hooks, picking, ambient sounds, fog, particles,
camera, submission buffers, screen effects and isometric projection. Run the
headless checks to establish the next concrete startup failures. Port behavior
to actual 26.2 APIs rather than disabling required hooks.

The rendering redesign must account for extraction preceding drawing and the
26.2 reversed-Z convention. The current render-pass API lacks the stencil
reference/operations required by the old recursive renderer; choose a texture
mask approach or implement suitable backend support. Optional Vulkan support
also requires replacing raw OpenGL calls or explicitly limiting initial support.
