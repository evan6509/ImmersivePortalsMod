# Minecraft 26.2 port checkpoints

Development branch: `codex/development`. Keep `master` for reviewed integration.
Last updated: October 25, 2026.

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

## Bounded portal view checkpoint — October 23, 2026

- Default normal mode now draws one translation-only, unscaled cross-dimension
  rectangular portal. The destination world/renderer/extractor and independent
  level state are installed through the existing restoration scope. Destination
  camera, terrain, sky/background, fog and lightmap are extracted and drawn to an
  offscreen GPU target before outer-world extraction. This sequential ordering
  consumes reusable particle outputs before the outer frame can alias them.
- A separate feature dispatcher/prepared frame, staged geometry, fog/projection/
  global uniforms and render target belong to this view. Destination visibility
  survives between frames. Composition rasterizes the opening with a native
  `RenderPipeline`/render pass and reversed-Z depth; foreground terrain occludes
  the image. The opening itself masks the sampled texture without stencil APIs.
  An oblique reversed-Z near plane removes terrain before the destination exit.
- The portal regression first failed with `Portal destination marker missing: 0`.
  A second RED case added a lime wall before the exit plane; the same marker check
  failed until near clipping was implemented. Latest combined GPU capture has
  **91,102 magenta marker pixels inside the opening, zero outside, and zero after
  removing the portal**. Both portal and removed-portal frames were inspected.
  Success and failures injected immediately before/after destination drawing
  restore world/renderer/extractor/state, camera/lightmap/buffers, GPU target,
  projection/fog/global uniforms, target overrides and feature-dispatcher owners.
- The combined isolated client run passed resource reload, secondary render-scope
  recovery, forced Nether/Overworld corrections, initial attachment delivery,
  portal rendering/removal and disconnect cleanup on Xvfb/Mesa llvmpipe OpenGL 4.5.
  The portal fixture runs after the first-send attachment fixture to keep that
  fixture's unvisited-chunk precondition. Reproduce with the portal command in
  `scripts/mixin-preflight.md`; reports/frames are in `build/client-world-smoke/output/`.
- Projection data checks now pass **338 assertions**, including tilted exit
  planes, both device clip ranges, rejection before the exit and unchanged image
  coordinates/input matrices. The initial offline baseline lacked Cloth Config
  26.2.155 and client assets; online resolution filled the cache. The clean online
  baseline and both required mixin preflights passed before implementation. The
  first client launch lacked DISPLAY; the disposable harness passed under Xvfb.
- Final offline build and all nine requested/relevant verification tasks passed:
  required mixins remain 66/66 server and 117/117 client; projection 338, chunk
  tracking 32, collision 33,849, networking 4,146 and permissions 146 assertions,
  plus mirror-pipeline and gizmo checks. Both mod and sources JARs contain zero
  verification-harness entries. `git diff --check` passed. The isolated disconnect
  also verified portal color/depth GPU views/textures closed while the main target
  stayed live. Generated evidence is excluded from Git and published artifacts.
- Remaining: this establishes one cross-dimension view, not recursive per-depth
  extraction. Same-dimension portals, rotation, scaling/mirrors, global/custom
  portal shapes, camera-plane intersections, translucent foreground composition,
  other destination skyboxes, entity projection, optional renderers and Vulkan
  are unvalidated/unimplemented in this path. It does not establish traversal or
  completion of the full port. This portal-view check used no existing world or
  dedicated server.

## Integrated traversal and queued light checkpoint — October 25, 2026

- Validation-only slice: the new end-to-end checks pass against the existing
  production code. No runtime behavior, dependency tuple, or optional source set
  changed. Starting branch/HEAD and remote HEAD were verified clean and equal at
  `d222ecc7b7e8bb0d3c611be60d7df5f990b8452f` before edits.
- Controlled Overworld → Nether → Overworld crossings now exercise actual
  server-created rectangular portals through `manageTeleportation`, with no
  forced-teleport/dimension-switch API in the fixture. The real `TeleportPacket`
  must reach the server and execute each portal's tag callback. Both legs retain
  the exact connected client player/listener and server player, correct entity
  membership, and renderer/extractor/state, camera/particle/lightmap ownership.
  The first leg is translation-only; the return leg applies +90° around Y. The
  fixture independently derives mapped feet position and checks both client and
  server arrivals plus client yaw/pitch. It also selects a fresh, loaded
  `PlayerWatchRecord.isBoundary` in each destination dimension, confirms it was
  not present in the client chunk cache before the portal view, and observes a
  real `ClientboundLightUpdatePacket` for that exact dimension/chunk. The Nether
  sea-lantern mutation carries block-light data; an Overworld stone roof changes
  skylight from 15 to 14. Focused GREEN: **2 crossings, 42 fixture assertions
  plus 10 shared owner checks**. The packet report records fresh boundary chunks
  in both dimensions, post-mutation receipts, exact section indices and fixture
  values decoded from the actual light-update payloads.
- Real redirected chunk-with-light, standalone light-update and chunk-forget
  packets now run over the integrated connection with their original vanilla
  runnables held for at least two ticks after redirect scope exit. Draining
  the real queue while Overworld remains active must change inactive End block
  light **0 → 15, 0 → 15, 15 → 0**, preserving active-world light and restoring
  the listener. The standalone update resets only the test receiver section to
  distinguish it from initial chunk lighting. The harness pins the disposable End
  source chunk, verifies its sea lantern and block light before each packet, and
  removes the force ticket in `finally`. A failure-cleanup probe injects both
  queue-insertion failure and a runnable failure during drain; captured tasks remain
  recoverable until each queue insertion succeeds, and later tasks still drain
  after a partial transfer and a throwing runnable. The actual packet-phase finally
  path is exercised, including simultaneous body/cleanup failures; cleanup is
  attached as suppressed so the original body failure remains primary. Focused
  GREEN: **3 packet paths, 66 assertions**. The named cleanup probes cover the actual
  finalizer, dual failure, a throwing pre-existing vanilla queue task, partial
  second-insertion failure, and a replenishing queue stopped at the bounded-drain cap;
  the cap probe also proves cleanup executes the final queued task after disabling
  replenishment in `finally`.
  These are explicit packet sends, not the normal watch-stream
  evidence above.
- RED sensitivity controls temporarily bypassed queued receiver capture and
  suppressed client `TeleportPacket` sending; each real run exited 1 with its
  intended assertion. The new queue-insertion regression also went RED against
  clear-before-requeue cleanup, which discarded the holding-list copies when the
  injected queue operation threw. Removing each task only after successful queue
  insertion fixed it; partial-transfer and drain-failure probes confirm later tasks
  still execute before the injected runnable exception is rethrown. A dual-failure
  control went RED when cleanup masked the packet-body exception, then GREEN after
  preserving the body failure and suppressing cleanup failure. These checks found
  no production defect; they harden the disposable smoke harness.
- Reproduction commands, harness boundaries and exact negative mutations are in
  `scripts/runtime-traversal-light.md`. New reports are
  `portal-traversal-report.txt` and `redirected-light-report.txt` under the ignored
  `build/client-world-smoke/output/` directory. No live server, user world or
  installed mod folder was accessed. Separately, after the user's specific EULA
  agreement, an isolated loopback-only dedicated-world smoke reached `Done`, saved
  `level.dat`, and shut down cleanly; no player connected or region data was saved.
  The unrelated settings-smoke EULA remains false.
- Clean verification passed: required mixins **66/66 server, 117/117 client**;
  projection **338**, chunk tracking **32**, collision **33,849**, networking
  **4,146**, permissions **146** assertions; mirror **8** and gizmo **5** cases.
  The combined Xvfb/Mesa OpenGL run passed the new checks with PR repairs,
  reload, render-scope failure recovery, forced corrections, initial attachments,
  portal GPU rendering/removal and disconnect cleanup. Current portal capture:
  **90,662 magenta pixels inside, zero outside, zero after removal**. Both portal
  frames, forced-dimension frames, ordinary world and return-title frames were
  inspected. Dedicated `--initSettings` positively initialized settings and left
  **eula=false**; no dedicated world was loaded.
- Cleanly generated `immersive-portals-6.0.7.jar` (**824 entries**) and
  `immersive-portals-6.0.7-sources.jar` (**649 entries**) were inspected; both have
  **zero verification-harness entries**, including the test-only mixin config.
  `git diff --check` passed. Exact commands/results are recorded in
  `scripts/runtime-traversal-light.md`; ignored logs are copied under
  `build/runtime-slice-evidence/`.
- The current boundary-packet revision passed the focused traversal smoke
  (`BUILD SUCCESSFUL in 31s`), then the expanded focused light smoke passed with
  **3 paths / 66 assertions** (`BUILD SUCCESSFUL in 27s`). After the final cap-test
  recovery assertion was added, the full combined teleport, portal, reload,
  renderer-scope, PR-repair, traversal and light integrated smoke passed
  (`BUILD SUCCESSFUL in 48s`), logged all expected markers, and saved and closed the
  isolated integrated world. The cap probe's `finally` recovery disables replenishment,
  retries the remaining task, and asserts that the execution counter advances.
  The latest full-run traversal report shows 42 assertions plus shared owner checks;
  it records fresh Nether block-light and Overworld skylight boundary packets with
  post-mutation exact section values. The focused light report records 3 explicit
  redirected-light paths / 66 assertions including queue-insertion, partial-transfer,
  pre-existing-queue-failure, bounded-drain, drain-failure and dual-failure cleanup.
  The report names the cleanup probes. A RED sensitivity control temporarily omitted
  the bounded-drain error and failed at the intended assertion; the cap implementation
  was restored before final verification. Headless account/Realms 401 messages and one
  integrated-server tick-behind warning were non-fatal. The fresh clean verifier passed
  in 26s: 66/66 server and 117/117 client mixins; projection 338, chunk tracking 32,
  collision 33,849, networking 4,146, permissions 146; mirror 8 and gizmo 5. The
  dedicated `--initSettings` smoke initialized with `eula=false` and wrote no world;
  it emitted a recoverable missing `server.properties` diagnostic before creating the
  settings file. Final `build -x test` passed in 5s, `git diff --check` passed, and the
  main-source diff is empty. Latest JARs were audited: mod 824 entries (SHA-256
  `790ee4dd311a0456fbcac861061092dd35e4aa71baa819311f4f3e519e1043d6`), sources
  649 entries (SHA-256
  `1894676cce8a1480c777f6840fe5105c7187873b7ebdd0b9ded99b09920e9725`); both
  contain zero verification-harness files. The independent source review of the
  final recovery-in-`finally` assertion passed with no findings. Remote movement/
  vehicle traversal, remote-client delivery, and attachment updates during real portal
  crossing remain unverified; renderer/lifecycle/compatibility milestones are also
  pending. The full runtime port remains unfinished.

## Validation

- PR #1 repairs restore exact gamemaster command-source elevation and capability
  checks at the original debug-command thresholds; wrapping-zone primitives and
  legacy player UUID restrictions now load correctly. Portal geometry supplies
  immediate bounds after movement, resize, shape changes and animation. Section
  searches include the highest section. Placeholder invisibility already used a
  valid override; its skylight method now explicitly overrides the 26.2 signature.
- `checkCommandPermissions` passed 146 assertions, and required mixin preflights
  passed 66/66 server and 117/117 client targets after these repairs. The isolated
  `-Pclient_smoke -Ppr_repair_smoke runClientWorldSmoke` passed real non-operator
  command-stick and player/entity command-source checks (gamemaster allowed,
  admin/owner denied), 22 portal save/load and bounds assertions including an
  actual animation tick, highest-section block access, placeholder state checks,
  normal world rendering and disconnect cleanup. These are regression checks in
  a disposable integrated world; portal traversal/drawing and remote multiplayer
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
  This establishes an integrated-server connection. A separate, EULA-authorized
  loopback dedicated-world smoke later reached `Done` and shut down cleanly, but no
  client connected; separate-process client delivery remains unvalidated. Portal
  views and forced dimension switches are checked below.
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

1. Connect a separate client process to an isolated loopback dedicated server. The
   EULA-authorized dedicated-world smoke already reached `Done` and shut down cleanly,
   but it had no player; it is not remote-client connection evidence.
2. Extend the passing controlled integrated portal traversal and delayed block
   lighting checks to ordinary movement/vehicles, remote multiplayer, sky light
   and normal watch-driven streaming; finish chunk/entity synchronization checks.
3. Extend the verified bounded cross-dimension GPU view to coherent independent
   per-depth extraction/render state, including same-dimension and nested views.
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
| 1 | Remote connection ownership and broader traversal | Controlled integrated round trip passes; next verify ordinary movement/vehicles and a disposable remote client. |
| 1 | Broader redirected light delivery | Three delayed block-light packet paths pass on an inactive dimension over the integrated connection; next verify watch-driven streaming, sky light and remote delivery. |
| 1 | Nested renderer state | Implement the per-view ownership sequence below before treating secondary rendering as functional. |

Dimension-aware position correction and queued light receiver capture are now
implemented and pass data/context checks; forced corrections, controlled portal
traversal and three delayed block-light packet paths also pass with the integrated
connection. Remote multiplayer validation remains.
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
