# Minecraft 26.2 port checkpoints

Development branch: `codex/development`. Keep `master` for reviewed integration.
Last updated: October 10, 2026.

This file records resumable implementation checkpoints. Compilation does not
establish startup, working portals, or compatibility with optional renderers.

## Checkpoints

- Existing documentation changes saved separately in commit `7e692cf`.
- Registry/ticket checkpoint: `05968c9`. Client ownership/server hook/preflight
  checkpoint: `24efeaa`. Interaction/packet/skyland checkpoint: `1e9a584`.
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
- Corrected: accessor interfaces must contain only accessors/invokers when
  targeting a class. The debug command obtains chunk holders from accessor map
  values directly; a default helper method caused real Mixin preparation failure.
- Implemented: current dimension-stack screen constructor/tab capture, OpenGL
  hook selectors and instance callback, right-column debug text extraction, and
  integer frustum classification. Shadow-map frustums discard portal culling
  state, and unprepared frustums use vanilla visibility.
- Implemented: portal-active block effects follow the 26.2 per-segment swept
  traversal. Ordered clipping planes are shared with position validation; vanilla
  traversal limits, raw-box exposure, partial block shapes and fluid heights are
  retained. The sweep can preserve an active middle interval with clipped endpoints.
- Implemented: living-entity and normal minecart interpolation guards use
  `InterpolationHandler`; experimental minecarts preserve their queued rotation
  and motion while the debug setting snaps position.
- Implemented: middle-click block picking sends a dimension-aware server request
  and uses vanilla creative/block-data/inventory handling with portal reach checks.
- Implemented: camera position adjustment runs after entity alignment and before
  frustum construction; chunk cancellation access targets the `SectionTask` owner.
- Implemented: particle extraction filters quad, elder-guardian and item-pickup
  groups; particle ticking follows the particle's dimension. Overlay suppression
  targets block-sprite submission, and forced rebuilds use vanilla `compileSync`.
- Implemented: portal wand creation/drag/copy markings emit native per-frame gizmos,
  preserving animation, circles, colors and through-block frames/locks at actual
  world coordinates. The adapter retains double-precision camera origins.
- Implemented: fog policy is captured in extracted `FogData`, and portal background
  color snapshots no longer shadow removed static biome/RGB fields. Fog queries
  seed a camera environment probe in the destination world and reuse the existing
  renderer instead of allocating GPU buffers. Alternate-dimension darkness uses
  the explicitly supplied view world.
- Implemented: stencil texture allocation uses `GpuFormat`; OpenGL framebuffer
  caching attaches the stencil aspect and restores draw-buffer binding. Stencil
  passes/clears and mixed-format depth copies remain part of the renderer port.

## Validation

- `./gradlew --no-daemon build -x test` passed for the first code checkpoint
  (Java 25; October 10, 2026). The initial offline attempt needed two uncached
  Cloth Config dependencies; the online build resolved them.
- `./gradlew --no-daemon --offline build -x test compileMixinAuditJava` passed
  for the later code checkpoints. The preflight dry-run graph contains neither
  game launch tasks nor client asset/native setup tasks. The verification helper
  is absent from both the built mod JAR and sources JAR.
- Actual dedicated-server bootstrap and all Fabric main/server entrypoints passed
  with `--initSettings` in `build/server-init-smoke/run`, evidenced by the positive
  initialized-settings message and generated `eula=false`. No world was loaded.
  Reproduce with the isolated script in `scripts/mixin-preflight.md`.
- Client startup, server world loading and portal gameplay remain unvalidated.
- The first real Knot preflight completed on both sides: 49/67 server targets
  and 59/107 client targets defined successfully. Failed targets can share an
  underlying mixin failure; these counts are not counts of distinct bugs.
- Latest preflight: **66/66 server targets and 111/113 client targets** defined
  successfully. The server check passes; the client check still fails because
  required rendering mixins remain invalid. Removed legacy interpolation targets
  and added current owners changed the target totals. Run
  `./gradlew --no-daemon --offline checkServerMixins checkClientMixins --continue`
  to regenerate full TSV reports and logs under `build/mixin-preflight/`.
- `checkPortalCollisionGeometry` passed **33,849 assertions**, including 24,436
  active static probes in six-portal/eighteen-plane stress cases and 1,000
  comparisons against vanilla's unclipped swept AABB method. The maximum observed
  affine piece count, including partial plane lists, was 68. This is representative
  stress evidence, not a proof of a worst-case performance bound.
- Swept block effects still need world-level checks of damage, fluids and callbacks.
  Planes use the current portal orientation and current box-face selection; temporal
  portal rotation and custom nonlinear active shapes are outside this implementation.
- `checkPortalWandGizmos` passed five cases for native primitive attributes,
  line/strip boundaries, overlay properties and world-border precision. Visual
  appearance still needs a running client.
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

The latest transformation run found these root causes. Fixing the first error on
a class may expose another one; successful target definition does not run its
static initializer or mod entrypoints.

| Priority | Remaining contract | Next implementation step |
| --- | --- | --- |
| 1 | `MixinGameRenderer` | Migrate frame lifecycle, lightmap ownership, camera/projection transforms and hand callbacks to `update`/`extract`/`render` and current render states. The first remaining failure is the removed `resetProjectionMatrix` shadow. |
| 1 | `MixinMultiBufferSourceBufferSource` | Preserve mirror culling with the current pipeline draw owner and per-view state. `SubmitNodeStorage.endBatch` was removed; raw GL toggles alone are overwritten by pipeline state. |

The updated packet hooks transform successfully, but dimension-aware position
correction and queued light updates capturing their destination world still need
implementation and multiplayer validation. Skyland generation, remote container
reach, projectile ownership and portal tickets also need world-level checks.

The rendering redesign must account for extraction preceding drawing and the
26.2 reversed-Z convention. The current render-pass API lacks the stencil
reference/operations required by the old recursive renderer; choose a texture
mask approach or implement suitable backend support. Optional Vulkan support
also requires replacing raw OpenGL calls or explicitly limiting initial support.
