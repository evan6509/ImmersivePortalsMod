# Minecraft 26.2 port checkpoints

Development branch: `codex/development`. Keep `master` for reviewed integration.
Last updated: October 11, 2026.

This file records resumable implementation checkpoints. Compilation does not
establish startup, working portals, or compatibility with optional renderers.

## Checkpoints

- Existing documentation changes saved separately in commit `7e692cf`.
- Registry/ticket checkpoint: `05968c9`. Client ownership/server hook/preflight
  checkpoint: `24efeaa`. Interaction/packet/skyland checkpoint: `1e9a584`.
- Screens/frustum checkpoint: `12efa89`. Swept collision/interpolation/picking:
  `9b8190a`. Fog/particles/gizmos/framebuffer allocation: `c855213`.
- Frame lifecycle/camera/mirror pipelines: `74082a1`.
- Dimension correction/client ownership/GPU startup: `2b48344`.
- World registry/chunk rendering/integrated lifecycle: `38974e9`.
- Renderer resource reload/secondary owner cleanup: `c5ac191`.
- Redirect negotiation/forced dimension-switch verification: `1010065`.
- Secondary renderer failure recovery/buffer cleanup: `37004c7`.
- Implemented: registry IDs assigned before block/item construction; removed the
  configured accessor whose target class and `@Mixin` annotation were removed.
- Implemented: chunk ticket inspection uses `TicketStorage`; registered transient
  tickets request loading, simulation and dimension activity. Cleanup removes the
  exact stored tickets. Debug queries use the current ticket list API.
- Implemented: current client world/player ownership, map IDs, framebuffer/render
  buffers, initial screens and transparency hooks. Rendering itself is unfinished.
- Implemented: current server chunk-ready, dimension-stack startup, teleport,
  item-thrower, container-viewer and entity-packet hooks. Teleport corrections
  carry their destination through the existing redirect protocol, preserving the
  correction ID and vanilla relative-position/velocity handling. Permanent client
  switches wait for temporary render/packet contexts to finish. Invalid/stale
  corrections are discarded, and disconnect clears deferred corrections.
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
- Implemented: frame preparation runs before camera update/extraction; current
  hand callbacks and camera projection capture replace removed fields/methods.
  Culling and extracted camera views receive matching transforms without mutating
  the cached vanilla camera rotation. Isometric projection uses reversed depth.
- Implemented: the main world's lightmap is borrowed rather than newly allocated
  or closed by dimension helpers; nested view restoration saves the actual manager.
- Implemented: mirror feature preparation captures a no-cull pipeline in immutable
  prepared draw state. Variants retain all other pipeline properties and survive
  world changes; device cache invalidation clears them. Terrain and direct particle
  pipelines still need mirror policy, and full nested view isolation is unfinished.
- Implemented: block targeting hooks run on current `Minecraft.pick`, after
  vanilla writes block and entity targets. The old GameRenderer hook was removed.
- Implemented: current LevelRenderer ownership duck and persistent per-dimension
  LevelExtractor share the same LevelRenderState. Physical dimension switches
  bind the renderer, extractor and active GameRenderState together. Remote renderers
  retain terrain between ticks, and cleanup closes only inactive owned resources.
  The current lightmap survives active-world cleanup and transfers ownership on
  the next physical switch. Recursive per-view isolation remains unfinished.
- Implemented: all three queued chunk/light update paths capture the receiving
  ClientLevel and restore the listener's original world after execution/failure.
  Temporary redirected scopes install and restore the destination extractor too,
  so biome updates dirty the correct dimension's sections.
- Corrected: splash replacements operate on a new Component collection before
  vanilla stores its immutable list, fixing an actual client resource-load failure.
- Implemented: both custom surface dimension types use the 26.2 registry codec,
  environment attributes and Overworld clock/timelines. Height and spawn limits
  remain unchanged; beds, respawn anchors and disabled raids retain their intended
  settings. The bright variant uses full ambient CPU brightness and white GPU
  ambient light. Actual registry loading passed in the isolated world run.
- Implemented: the custom client chunk cache publishes per-world added/removed
  chunks and empty sections through the 26.2 double-buffered extraction handoff.
  Packet arrival/replacement, block emptiness changes and unloads update these
  sets. Light updates dirty the receiving world's section instead of destroying
  its terrain graph. Chunk throttling waits for ticket propagation and the requested
  ticking status; GPU warning detection reads the actual vendor.
- Implemented: resource reload listeners resolve current owners and preserve
  their original Fabric identities/order edges. Cloud PNG preparation crosses
  the reload barrier once; its CPU data is shared with independent per-world cloud
  renderers. Secondary clouds receive initial data before first use. All loaded
  extractors receive reload flags and post-upload terrain invalidation. Inactive
  extractors detach their worlds on cleanup. Remote uploads skip terrain dispatchers
  that have not been initialized or were released during invalidation.
- Corrected: the redirect payload has a Fabric client receiver as well as its
  pre-dispatch packet handler. This advertises the channel to the server; without
  it, the negotiated-support check sent dimension corrections as vanilla packets.
- Implemented: secondary render scopes restore the exact entry world, renderer,
  extractor and level state, camera/lightmap/particle owners, dispatcher cameras,
  targeting, culling, visibility lists, buffers, model-view and fog state after
  failures. Recovery attempts all registered actions and preserves the original
  exception. Cold terrain dispatchers retain owned terrain buffers; idle borrowed
  buffers close at cleanup. This establishes scoped ownership, while independent
  per-depth extraction, submission, GPU targets and drawing remain unfinished.
- Implemented: initial Fabric chunk attachments are sent after their owning
  chunk, within the same dimension redirection scope. The custom chunk sender
  bypasses Fabric's vanilla send hook, so it must invoke the current attachment
  synchronization helper itself. Negotiated attachment support remains filtered
  by Fabric.

## Validation

- PR #1 repairs restore exact gamemaster command-source elevation and capability
  checks at the original debug-command thresholds; wrapping-zone primitives and
  legacy player UUID restrictions now load correctly. Portal geometry supplies
  immediate bounds after movement, resize, shape changes and animation. Section
  searches include the highest section. Placeholder invisibility already used a
  valid override; its skylight method now explicitly overrides the 26.2 signature.
- Follow-up PR #1 repairs retain the wand's gamemaster threshold and configured
  creative/survival exceptions, load zero-valued quaternion components and legacy
  mirror walls at X=0, preserve overlay rotations, refresh loading status through
  the HUD overlay, and replace bedrock at the maximum valid block height.
- Legacy global portal storage now imports unnamespaced files from the old
  per-dimension folders or the relocated dimension data folder. The original file
  is retained, future saves use the namespaced 26.2 path, and current files take
  precedence. Unreadable files prevent empty or stale data from overwriting them.
  Player remounting calls the three-argument superclass overload with force
  enabled, bypassing ServerPlayer's extra teleport correction. The review's
  natural-cooldown premise does not apply: 26.2 Player.removeVehicle clears it.
- `checkCommandPermissions` passed 146 assertions, and required mixin preflights
  passed 66/66 server and 117/117 client targets after these repairs. The isolated
  `-Pclient_smoke -Ppr_repair_smoke runClientWorldSmoke` passed real non-operator
  command-stick and player/entity command-source checks (gamemaster allowed,
  admin/owner denied), moderator/gamemaster wand thresholds and configured
  exceptions, 36 portal/mirror/overlay save/load and bounds assertions including
  an actual animation tick and legacy mirror survival, highest-section block
  access, placeholder state checks, all floor/ceiling bedrock columns in a
  128-block-high chunk, repeated loading status with unchanged chat history,
  legacy storage import/save/reload for the Overworld, Nether and End (both old
  and relocated folders), retained wrapping/bedrock data, current-file precedence
  and corrupt-file protection. Remount checks confirm no extra teleport correction
  and restore the passenger relationship with an injected cooldown. Normal world
  rendering and disconnect cleanup also passed. These are regression checks in a
  disposable integrated world; portal traversal/drawing and remote multiplayer
  remain unvalidated.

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
- The isolated Fabric client GameTest passed mod registration, client renderer
  initialization, resource loading, onboarding controls and title-screen loading.
  Its captured 960x540 GPU frame was inspected and shows the loaded title menu.
  Reproduce with `./gradlew --no-daemon --offline -Pclient_smoke runClientSmoke`;
  the report and image are under `build/client-smoke/output/`.
- The isolated flat singleplayer world check passed server creation, dimension
  login sync, a server-written block reaching the client, player-centered chunk
  arrival, terrain/light rendering, renderer/extractor/state ownership, server
  ticking and disconnect cleanup back to the title screen. The captured GPU frame
  shows grass terrain and the received gold block. The borrowed main lightmap
  remains live after cleanup. Reports/images are under `build/client-world-smoke/`.
  This establishes an integrated-server connection; dedicated-server world loading,
  portal views remain unvalidated; forced dimension switches are checked below.
- The real resource-reload variant passed with an independent secondary Nether
  world. It checked renderer/extractor/state pairing, distinct cloud uniform-buffer
  owners, initial and newly prepared shared CPU cloud data, restoration after an
  intentional temporary-world exception, and both saved extractors detaching on
  disconnect. The refreshed world GPU frame was inspected. The reload completed
  in 18 harness ticks; this is one run, not a performance bound. Secondary cloud
  drawing remains separate validation.
- The forced dimension-switch variant passed Overworld → Nether → Overworld
  through the real integrated connection. Both vanilla correction requests were
  observed pending on the server, then acknowledged. Destination player chunks
  and server markers arrived; renderer/extractor/state, camera, packet listener,
  particles and live lightmaps matched their active dimension. Both captured GPU
  frames were inspected. Disconnect detached both saved extractors, closed the
  inactive Nether lightmap and preserved the restored active Overworld manager.
  Reports/images are under `build/client-world-smoke/output/`. This checks forced
  corrections, not portal traversal or a remote multiplayer connection.
- The secondary-render scope variant passed six failure cases through eight
  wrapper entries: cross-world, same-world and nested scopes, each with incoming
  culling enabled/disabled. It used a cold End renderer, perturbed actual particle,
  dispatcher, targeting, model-view and fog state, propagated the exact injected
  exception, and checked restoration at both nested levels. A normal world GPU
  frame drawn afterward was inspected. Combined reload and forced dimension-switch
  checks also passed; disconnect cleared the extra End owners. The wrapper never
  invokes the rendering runnable, so this does not establish nested portal drawing.
- Initial chunk attachment delivery passed over the integrated connection. A
  sync-only test value was set on an unvisited Nether chunk with zero ImmPtl/Fabric
  watchers, before the teleport requested its first send. The value was never
  mutated afterward or serialized into chunk NBT. The client received it alongside
  the destination chunk. The same test failed before restoring the missing send
  call, then passed with combined reload, render-scope, correction and cleanup
  checks. This establishes initial synchronization rather than a later mutation.
- The first real Knot preflight completed on both sides: 49/67 server targets
  and 59/107 client targets defined successfully. Failed targets can share an
  underlying mixin failure; these counts are not counts of distinct bugs.
- Latest preflight: **66/66 server targets and 117/117 client targets** defined
  successfully. Both checks pass. Removed legacy targets and added current owners
  changed the target totals. Run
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
- `checkMirrorPipelines` passed eight cases covering copied GPU/Fabric properties,
  deferred state, nested failure restoration, thread isolation and cache lifetime.
  `checkCameraProjection` passed 242 assertions for aspect bounds, reversed depth,
  both clip ranges and rotated/reflected/scaled culling. These checks do not draw
  on a GPU or establish portal rendering.
- `checkNetworkingContexts` passed **4,146 assertions** for vanilla-relative
  correction resolution, finite-value validation, delayed receiver capture,
  exception restoration, FIFO ordering and cleanup during queue preparation.
  This check does not establish connected-client packet delivery.
- `checkClientChunkTracking` passed **32 assertions** covering extracted buffer
  stability/recycling, empty-section transitions, distant coordinates, replacement,
  unload completeness and independent dimension buffers.
- Before implementation, a partial static audit flagged obsolete targets/members
  in 36 of 149 configured required mixins. It did not check every injection
  instruction or callback signature, so additional runtime failures are expected.

## Next milestones

1. Validate dedicated-server world loading after the passing required mixin,
   flat-world, resource-reload and forced dimension-switch checks.
2. Validate portal traversal and delayed redirected lighting in a world;
   finish remaining chunk/entity synchronization checks.
3. Implement coherent per-view extraction/render state and an offscreen portal
   render with GPU upload, draw and composition; verify one cross-dimension portal.
4. Finish clipping, reversed-Z depth, fog/lightmaps, visibility, transparency,
   recursion, mirrors/scaling, split entities and GPU resource disposal.
5. Replace removed DimLib dimension lifecycle hooks; restore alternate dimensions,
   stacks, legacy portal-shape migration, overlays, indicators and GUI rendering.
6. Port and test optional Sodium/Iris/GravityChanger source sets; correct build
   wiring, runtime gating and support metadata.

## Remaining runtime contracts

The required transformation run now passes. Successful target definition does not
run static initializers or mod entrypoints. Client/world runtime checks remain.

| Priority | Remaining contract | Next implementation step |
| --- | --- | --- |
| 1 | Portal traversal and remote connection ownership | Extend the passing forced switch to actual portal traversal and a remote client. |
| 1 | Queued redirected light delivery | Verify delayed lighting on an inactive dimension with an active connection. |
| 1 | Nested renderer state | Implement the per-view ownership sequence below before treating secondary rendering as functional. |

Dimension-aware position correction and queued light receiver capture are now
implemented and pass data/context checks; forced corrections also pass with the
integrated connection. Remote multiplayer validation remains.
Skyland generation, remote container
reach, projectile ownership and portal tickets also need world-level checks.

The rendering redesign must account for extraction preceding drawing and the
26.2 reversed-Z convention. The current render-pass API lacks the stencil
reference/operations required by the old recursive renderer; choose a texture
mask approach or implement suitable backend support. Optional Vulkan support
also requires replacing raw OpenGL calls or explicitly limiting initial support.

### Nested view implementation order

1. Give each active render depth a matching `LevelRenderState`, `LevelExtractor`
   and `LevelRenderer`. Per-dimension renderer/extractor state matching is restored,
   but nested views still need independent outputs and all constructor-captured
   state owners rebound together. Swapping only `GameRenderer.gameRenderState`
   is insufficient, especially for recursive views of the same dimension.
2. Give each active render depth its own feature dispatcher/prepared frame and
   staged buffers. `FeatureRenderDispatcher.begin` rejects nesting while the outer
   prepared frame is open. Reusing `RenderBuffers` alone cannot solve this.
3. Extract destination camera, entities, blocks, terrain visibility, sky/weather,
   fog and lightmap into that view before drawing. Prepare destination lightmap
   render state with the destination world's extractor, then update its GPU texture.
   Calling `renderLevel` after swapping a camera currently redraws outer data.
4. Avoid mutable extracted-state aliases. `QuadParticleGroup` reuses one
   `QuadParticleRenderState`; subsequent extraction can overwrite an outer view's
   particles before that view is drawn. Keep independent extracted outputs.
   Chunk-update buffers also assume one extraction per world per rendered frame;
   multiple nested views need a shared published snapshot or independent copies.
5. Restore world, camera, all render-state owners, targets, buffers, lightmaps,
   particle ownership and view contexts with `try/finally`, including failed
   extraction/draw. Entry-owner restoration now passes nested failure checks;
   extend it to the additional per-view GPU targets and extracted/submitted state.
   Validate actual same-dimension and cross-dimension views before composition.
6. Implement the portal GPU geometry and composition path, then stencil/masking,
   clipping, reversed-Z depth, split entities, mirrors and resource disposal.
   The current renderer methods and shader transformation still contain stubs.
