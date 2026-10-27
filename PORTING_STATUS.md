# Minecraft 26.2 port checkpoints

Development branch: `codex/development`. Keep `master` for reviewed integration.
Last updated: October 26, 2026.

Phase 18 stopped at an integrated-harness blocker before a real target-resize
fault could be injected. After a rendered 960x540 child baseline (6,332 native blue
pixels), GLFW window resizing to 1024x576 left all 2,055 observed child prepares
at 960x540. The pinned Fabric client-gametest WindowMixin cancels onResize and
onFramebufferResize at HEAD and records native dimensions separately. The focused
attempt timed out without target resize, replacement allocation or sentinel;
this is neither a production RED nor validation-only success. Guard/config proofs
passed and the separate Phase17 startup-allocation case ran successfully. No
production correction, substitute direct resize, further game run or commit was
made. The compiled resize test and observers remain an uncommitted draft; full
serial gates were not run. See the separate phase18 blocker report under
build/runtime-slice-evidence/continuation-20261026. Resize failure recovery and
the broad renderer/full port remain unproved and incomplete.

Phase 17 reproduces a native depth texture/view leak inside initial secondary
TextureTarget construction, after the real depth pair is staged in the provisional
receiver and before color allocation or SecondaryFrameBuffer.fb adoption. The
unchanged-production RED and corrected-observer repeat retain the exact sentinel,
restored parent/main owners, native resource identities and zero close/delete
counts. Only SecondaryFrameBuffer now catches allocation failure, destroys the
partial target's acquired attachments and rethrows the original exception.
Focused GREEN disposes texture/view exactly once, confirms native deletion and
clean GL/debug state, then reuses the same view through ordinary automatic
allocation/drawing (6,332 blue aperture pixels) and disconnect disposal. Native
FBO membership/deletion and a normal leak-free baseline are observed separately.
The test flag is -Pclient_partial_target_allocation_smoke, with cross-world nested,
portal/client-smoke prerequisites and the mandatory validated network/config gate.
See the separate phase17 report for full serial gates, all prior independent
replay cases, original screenshots, counters and exact limits. This covers the
staged initial depth pair, not failures inside an unreturned device allocation,
unadopted device-return values, arbitrary resize/disposal faults or full GPU
ownership. The broad renderer and full Minecraft 26.2 port remain incomplete.

Phase 16 reproduces and fixes lost added-empty notifications after failed extraction.
A real one-block cyan marker in watched destination section (2,12,0) is visible
and graph-nonempty before one ordinary server last-block removal makes it all air.
The real client callback publishes the exact addedEmptySections singleton; a unique
exception after its actual claim/flip leaves unchanged production with stale
nonempty graph classification after 80 ticks. Eight production lines return that
batch only to the failing extractor's next writable subscription. Focused/full
GREEN replay it in the next automatic extraction and graph.update, with no second
block/chunk packet. Async mesh publication is separately observed: frame1 retains
830 cyan pixels, the first post-publication draw has0; reuse/removal is830/0.
RED is graph classification loss, not stale pixels or immediate octree-node eviction.
The first RED's mesh-identity observer correction and a test-only compile failure
are preserved; corrected unchanged-production RED precedes the fix. All22 full
runtime variants and serial gates pass. Phase12 dirty, phase13 removed-empty,
phase14 arrival and phase15 removal remain distinct. See the phase16 evidence
report for guard/config/artifact/preservation proof and limits. Other extraction
stages, broader rendering/lifecycle and the full port remain incomplete.

Phase 15 reproduces and fixes lost real chunk removals after failed extraction.
An ordinary server-created Overworld -> Nether -> Overworld child first watches
chunk (81,0), with 2,703 visible cyan marker pixels and actual live graph membership.
Normal destination retarget/watch expiry sends one real forget packet; its actual
client handler removes the chunk and publishes the destination subscription’s
removedLoadedChunks. A unique exception immediately after the real claim/flip
leaves unchanged production with stale graph membership after 80 ordinary ticks.
Eight added production lines return only that claimed batch to the failing
extractor’s next writable subscription. Focused/full GREEN require its next actual
graph.update to remove membership synchronously, without a second forget/arrival;
normal reuse/expiry restores 2,703 pixels then clears them. Retargeting moves the
camera, so the RED is stale graph membership, not stale marker pixels. Phase12
dirtiness, phase13 removed-empty and phase14 arrivals remain distinct and pass
with every earlier variant: all 21 runtime booleans are true. The first full suite’s
four-minute scheduler timeout is preserved; an isolated five-minute whole-task
budget passes with identical sources and unchanged image/recovery assertions.
See the separate phase15 report for exact gates and limits. Added-empty failure
replay, broader rendering/lifecycle and the full port remain incomplete.

Phase 14 reproduces and fixes lost actual chunk arrivals after failed extraction.
The existing server-owned Nether child retargets distant Overworld chunk (65,0),
previously absent from client cache and its live depth 2 graph. Normal portal-watch
chunk delivery installs a distinct server-prepared cyan wall. A unique exception
immediately after the real addedLoadedChunks claim/flip leaves unchanged production
with no replay and zero cyan after 80 ordinary ticks. Failure now returns claimed
arrivals only to that extractor's next writable subscription. The actual ordinary
graph update consumes the replay; focused GREEN shows 2,703 settled cyan pixels
with one sent/received target packet, then normal watch expiry/reuse/expiry clears,
restores and clears it. The initial focused attempt's camera-animation fixture
failure is preserved; zero-duration server portal animation repeats real RED and
GREEN while retaining exact camera/image assertions. Phase12 section dirtiness and
phase13 removed-empty replay remain separate and enabled in the full gate. See the
separate phase14 report for exact serial-gate disposition. The full guarded suite
passes all 20 runtime variants. Chunk-removal/added-empty
failure replay and the broad renderer/full port remain incomplete.

Phase 13 reproduces and fixes lost empty -> nonempty section membership after a
failed extraction, separately from phase12's solid-block rebuild dirtiness. One
ordinary server AIR -> CYAN packet in a genuinely empty loaded watched section
(2,12,0) reaches the actual depth 2 Overworld view. A unique exception after the
real chunk-set claim/flip leaves unchanged production with no next-frame replay
and zero cyan after 80 ticks. Failure now returns claimed removed-empty entries
only to that extractor's writable subscription. Focused guarded GREEN replays in
the next automatic extraction, the ordinary graph consumes it, and terrain shows
830 cyan pixels by recovery frame 4 without another packet. Removal/reuse/removal
and disconnect pass. A preliminary fixture failure before arming is preserved;
normal preparatory FOV changes establish graph exclusion before mutation, with no
invalidation/reload/cleanup during recovery. The full guarded integrated suite passes all 19 variants; final gate disposition
is in the separate phase13 report. Chunk arrival/removal and added-empty failure replay,
phase11's particle limits, and the remaining full-port milestones stay open.

Phase 12 reproduces a real watched block-update loss after nested extraction claims
its terrain rebuild. One ordinary server BLUE -> CYAN block packet reaches the
Overworld destination of the automatic Overworld -> Nether -> Overworld chain.
An exception immediately after its actual `SectionDirtyState.setNotDirty` leaves
the next same-owner extraction clean; RED has zero cyan pixels after 80 ticks.
Extraction failure now restores only claimed section rebuild requests, preserving
their player-change priority. Focused and full guarded GREEN replay the request in
the next ordinary extraction with no second packet; full-run asynchronous terrain
publication shows 806 cyan pixels by recovery frame 3. Failure/removal leave zero.
This bounds solid-block terrain rebuild replay, not chunk arrival/removal/emptiness
queue replay. Existing tracking/invalidation, third-depth failures and phase11
particle controls remain distinct. See the separate phase12 report under
`build/runtime-slice-evidence/continuation-20261026/`. Full-port milestones remain open.

Phase 11 focused and full guarded integrated validation pass nonempty quad particles in the actual
Overworld -> Nether -> Overworld automatic view chain on unchanged production.
The integrated server emits ordinary level event 2008 through loaded portal
watches: one fixed-position parent particle and two child particles. After normal
engine queue handoff, observers require their actual world/depth, separate retained
quad contents, submission and native child particle pixels in the composed aperture.
Two natural-lifetime generations reuse the same owners/targets; expired objects leave
engine groups and pixels. The first fixture attempt asserted before queue handoff
and is retained as an inconclusive test failure, not a renderer RED/fix. Full-gate
disposition is recorded in the separate phase11 evidence report. This bounded event
path does not establish cross-world `ServerLevel.sendParticles` delivery (that API
addresses physical dimension players), special particle groups or entity projection.
The broad renderer and full port remain incomplete.

This file records resumable implementation checkpoints. Compilation does not
establish startup, working portals, or compatibility with optional renderers.

The separate-process loopback slice now verifies offline TCP login/PLAY, an inactive
portal-watch block update, one input-driven on-foot crossing with server packet
acceptance, and orderly disconnect: 20 client assertions plus 14 independent
process/network/evidence checks. Integrated boat/rotated-return/sign/entity evidence
remains separately scoped. The full port is incomplete. Two same-world depths now preserve pending particle/chunk
outputs and compose a real child aperture after the parent draw. Broader recursion,
broader cross-world nesting, clipping/lifecycle and optional compatibility remain open.
The phase-5 checkpoint below verifies one Overworld -> Nether -> Overworld
child composition and target reuse. The phase-6 checkpoint adds two disjoint
siblings in one parent; broader deeper/sibling recursion remains open.

The authorized local session resolves the previous socket restriction. Latest focused
same-dimension renderer checks pass server-driven terrain replacement, full
invalidation/reload, success/failure restoration and disconnect cleanup. The current
two-depth translation-only composition scope is recorded below; full-port milestones remain open.
Latest focused traversal passes 65 fixture assertions plus shared active-owner
checks, including exact independently mapped feet at the live teleport call. Portal-watch sign/entity
updates also pass 22 assertions across a real input-driven boat crossing. Full-port milestones
remain open; bounded checks below do not establish a complete port.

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
- Scope at this checkpoint: one cross-dimension view, not recursive per-depth
  extraction. Same-dimension views are verified in the later checkpoint below.
  Rotation, scaling/mirrors, global/custom
  portal shapes, camera-plane intersections, translucent foreground composition,
  other destination skyboxes, entity projection, optional renderers and Vulkan
  are unvalidated/unimplemented in this path. It does not establish traversal or
  completion of the full port. This portal-view check used no existing world or
  dedicated server.

## Same-dimension retained-view checkpoint — October 26, 2026

- Continued the preserved Codex diff from `d5fd221` without resetting it. Inspected
  the nested-view order below before editing. Added per-view renderer/extractor/
  state, feature dispatcher, staged buffers and submission storage, including
  independent chunk-arrival/empty-section buffers seeded from already loaded chunks.
  The bounded destination frame is drawn before outer extraction; no recursive
  feature frame or aliased pending particle output is claimed.
- Reproduced the actual stale-geometry RED with the new
  `-Pclient_same_dimension_smoke` flag: exit **1**, `cyan=321, magenta=93082`.
  Client block state had become cyan while compiled view terrain stayed magenta.
  The primary extractor's dirty forwarding hook was disabled. It now forwards
  block/region/light dirty sections once to views of that world, with a primary-owner
  guard preventing rebroadcast. Full `allChanged` invalidation also reaches those
  views. Reload listeners and resize/disposal include live view owners.
- Fresh focused GREEN: exit **0**, with same-dimension, reload and render-scope
  flags. Initial opening: **93,082 magenta / 0 outside**. After ordinary server
  mutations: **73,965 cyan / 0 magenta**. After full geometry invalidation and real
  resource reload: **73,920 cyan / 0 magenta**. Removal leaves **0 magenta / 0 cyan**.
  Cyan is sampled at x `[280,680)`, y `[120,330)` to exclude foreground blocks.
  The test checks 25 entry state values on success and failures immediately before/
  after actual drawing, propagates the exact injected exceptions, then verifies
  detached extractors, absent terrain/dispatchers/chunk subscriptions and closed
  portal GPU targets while the main target/lightmap remain live at disconnect.
- Inspected fresh focused frames under
  `build/runtime-slice-evidence/continuation-20261026/phase2-focused-final/output/`:
  a rectangular magenta destination becomes cyan, remains cyan after invalidation/
  reload, and disappears after removal. The foreground gold block occludes the
  portal image. These captures show the same-world translation fixture, not
  recursive views, through-portal entity projection, mirrors or rotated rendering.
- The first full combination failed a test-fixture color collision: the cyan
  detector counted the forced-switch fixture's foreground emerald block after
  portal removal (9,815 pixels). The inspected frame had no portal image. Sampling
  the unobstructed upper opening fixes this assertion; the original stale-update
  RED still fails under the revised bounds (241 cyan / 93,082 magenta). Both failed
  runs and the pixel-sampling audit are preserved; neither is GREEN evidence.
- Full integrated rerun passes (exit **0**) with all nine variant flags true,
  including `sameDimensionView=true`: same-world opening **91,102 magenta / 0
  outside**, update **73,946 cyan / 0 magenta**, invalidation/reload **73,952 cyan /
  0 magenta**, removal **0 / 0**. The cross-world view passes **90,662 magenta / 0
  outside / 0 after removal**. Traversal remains **65** assertions / two held-input
  crossings, delayed light **66**, watch data **22**, and all ownership/lightmap/GPU
  disconnect markers pass. All twelve fresh full-run frames were inspected under
  `build/runtime-slice-evidence/continuation-20261026/phase2-full-green/output/`.
- Clean static gate passes: mixins **66/66 server / 117/117 client**, projection
  **338**, chunk tracking **42**, collision **33,849**, networking **4,146**,
  permissions **146** assertions; mirrors **8** / gizmos **5** cases. Settings-only
  startup positively initialized settings, retained `eula=false`, and created no
  world. JAR audits find **825 mod / 650 sources entries**, zero verification or
  evidence entries (also checked in nested JARs), and no disabled optional-source-set
  classes/sources. The new view owner is included in both appropriate artifacts.
- Final offline `build -x test` and `git diff --check` pass (exit **0** each).
  This remains an intermediate development checkpoint; no push or publication.
- Reproduction and full gate: `scripts/mixin-preflight.md` and
  `scripts/runtime-traversal-light.md`; the full command now explicitly includes
  `-Pclient_same_dimension_smoke`. Old `phase2-same-dimension-focused` evidence
  without that flag is not same-dimension GREEN evidence. Detailed report:
  `build/runtime-slice-evidence/continuation-20261026/phase2-same-dimension-report-20261026.md`.

## Integrated traversal and queued light checkpoint — October 26, 2026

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
  skylight from 15 to 14. Latest verified focused GREEN: **2 crossings, 61 fixture assertions
  plus shared active-owner checks**. The packet report records fresh boundary chunks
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
  portal GPU rendering/removal and disconnect cleanup. Historical portal capture:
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
- The queue-drain cap regression and its sensitivity control remain independently
  reviewed and green. The latest input-driven traversal source adds independent
  cleanup stages for boat-spawn rollback, portal/floor setup rollback, and success or
  failure cleanup: dismount, fixture-boat discard/verification, source-water restore,
  portal removal and per-dimension absence checks are attempted separately so one
  cleanup exception cannot skip the rest. Setup rollback restores the original
  destination floor; successful final fixture cleanup deliberately retains destination
  footing for the following traversal leg in the disposable world. A three-assertion
  collector regression tests continuation and primary/suppressed error ordering.
- Latest verified focused traversal after the client-check refactor passed
  (`BUILD SUCCESSFUL in 33s`, 61 fixture assertions plus shared active-owner checks).
  The historical five-step full gate before that refactor passed: clean verifier/JAR
  packaging (26s), settings-only startup (11s), integrated
  smoke (49s), final `build -x test` (5s), and `git diff --check`. Evidence log:
  `build/runtime-slice-evidence/` and
  `<local-verification>/final-five-step-gate-after-cleanup-fixtures-20261026.log`.
- That historical full-run traversal report (59 fixture assertions) verifies two
  held-input crossings with source-dimension
  +Z progress samples before arrival: first aboard an oak boat with a player passenger,
  then a +90°-rotated on-foot return. The integrated transfer retained vehicle UUID
  `74c6b381-255e-4ba4-86c5-0e0b6ed1ff44`, entity ID 27 and passenger membership. Both
  fixture portals were individually correlated by UUID in the teleport-mode observer:
  `0e59c4e4-2768-4818-98d0-de7ba732e2bd` and
  `ed9c07f9-18d1-427a-8d73-3458c1512247`. Both recorded
  `tickPortalTeleports=0`, `renderPortalTeleports=1`; movement was input/tick-driven,
  but the actual teleport call was in render mode, so tick-phase teleport processing
  is not claimed. Metrics are `sourceProgressSamples` (threshold samples), not counts
  of consecutive forward-displacement ticks.
- Cleanup controls were restored before green verification. The no-input control failed
  at the source-progress assertion. The collector short-circuit RED control failed at
  `cleanup failure collector skipped a later rollback stage`. A setup-rollback control
  failed after portal/floor creation while injecting a cleanup-stage error; the setup
  exception remained primary, the injected cleanup error was suppressed, and floor
  restoration plus both portal-absence checks completed without further failures. A
  final-fixture cleanup control injected a portal-cleanup-stage failure; boat/passenger,
  source-water and portal checks still completed. A boat-spawn rollback control failed
  after mounting and injected a dismount-stage error; the original setup failure stayed
  primary and boat-removal/source-water verification completed. No Minecraft process
  remained after these disposable integrated runs.
- The full light report records 3 redirected packet paths / 66 assertions and cleanup
  probes for queue insertion, partial transfer, pre-existing queued-task failure,
  bounded drain, drain failure, and dual-failure preservation. A RED cap-sensitivity
  control failed at the intended assertion and was restored. Clean verifier results:
  66/66 server and 117/117 client mixins; projection 338, chunk tracking 32,
  collision 33,849, networking 4,146, permissions 146, mirror 8, gizmo 5. The
  settings-only startup left `eula=false` and created no world; its missing
  `server.properties` diagnostic was recoverable. Historical full-gate JAR audit: mod 824 entries,
  SHA-256 `790ee4dd311a0456fbcac861061092dd35e4aa71baa819311f4f3e519e1043d6`; sources
  649 entries, SHA-256 `1894676cce8a1480c777f6840fe5105c7187873b7ebdd0b9ded99b09920e9725`;
  both contain zero verification-harness files. The latest independent review of the
  cleanup changes is pending. A separate remote-client connection has not been run;
  it needs scoped authorization beyond the EULA-approved loopback world startup.
  Block-entity/entity-data traversal, renderer/lifecycle/compatibility, and other
  full-port milestones remain incomplete. The full runtime port remains unfinished.

## Authorized local continuation — October 26, 2026

- Both loopback TCP and local Unix socket binding now work. Gradle and the local
  Xvfb integrated client run without escalation or a separate remote client JVM.
- The retained cleanup-failure control reports `negative control client cleanup
  completed 5/5`, followed by only the intended server-cleanup sentinel and exit 1.
- The first normal run exposed a harness assumption: a floating boat can settle
  vertically after setup, invalidating the fixed initial-height arrival estimate.
  The test now observes feet at entry/return of the actual teleport call, computes
  translation/+90-degree Y mapping independently, and checks exact immediate mapping
  plus later client/server proximity. No production teleport code changed. Focused
  GREEN passes two crossings and **65 fixture assertions plus shared owner checks**.
- Evidence, commands and failures are retained under
  `build/runtime-slice-evidence/continuation-20261026/`. The earlier report is preserved
  there as `prior-report-before-authorized-rerun.md`.
- Fresh clean verifiers/JAR packaging, settings-only startup and combined integrated
  smoke pass in this session: required mixins 66/66 server and 117/117 client,
  static assertion totals unchanged, traversal 65 and delayed light 66. Settings
  startup initializes with `eula=false`. The cleanup control passes again after
  the mapped-feet correction (`mapped-feet-cleanup-control.log`).

### Previous restricted-session attempts (historical)

- Retained the existing finalizer fix: server cleanup failures are aggregated only
  after independent client passenger, source/destination vehicle, and source/destination
  portal checks. A pre-existing test failure remains primary with cleanup suppressed.
- Verified the earlier temporary injected-server-failure log reports `negative control
  client cleanup completed 5/5`, then the expected sentinel/Gradle failure. The restored
  focused log reports 61 fixture assertions plus shared active-owner checks. These
  supplied logs were inspected; they are not new runs by this continuation.
- Added the verification-only `-Pclient_cleanup_failure_control` flag so the same
  finalizer control can be reproduced without source edits. Require both `5/5` and
  the injected sentinel/nonzero exit. Its runtime rerun is pending; normal runs leave
  the control disabled. See `scripts/runtime-traversal-light.md`.
- Fresh focused startup is technically blocked: the default wrapper cache is read-only;
  the writable-home retry fails before project configuration in
  `FileLockContentionHandler` / `Could not determine a usable wildcard IP for this machine`.
  Both loopback and Unix socket bind probes return `Operation not permitted`.
  No fresh integrated GREEN, full gate, JAR build or screenshots are claimed.
- All four Gradle gate commands and the retained failure control were attempted;
  each exited 1 before project configuration at that environment error.
  `git diff --check` passed. As a limited fallback, direct Java 25 compilation of the
  changed smoke sources and existing static check sources passed. Running those
  checks directly passed collector 3, projection 338, chunk tracking 32, collision
  33,849, networking 4,146 and permissions 146 assertions, plus mirror 8 and gizmo
  5 cases. This uses existing compiled production classes and is not a clean build,
  mixin application, or integrated finalizer regression result.
- The final five-step gate must be rerun after the cleanup/control changes. All next
  milestones below remain open; prioritize real watch-stream block-entity/entity-data
  verification when integrated execution is available. The separate client JVM remains
  unauthorized. The full port is unfinished.
- Continuation report: ignored
  `build/runtime-slice-evidence/continuation-20261026/codex-port-continuation-report-20261026.md`.
  Writing the requested report in the sibling `immptl-final-verify-20261025` directory
  failed with `Read-only file system`; it is outside the session's writable roots.

## Portal-watch data checkpoint — October 26, 2026

- Existing production tracking passes a new bounded integrated contract with no
  explicit packet sends: a real sign's text and armor stand's custom name update
  in the portal-watched inactive Nether, then survive a held-input boat crossing.
  Initial baseline state must arrive before observation is armed; the mutation
  nonce must appear in actual vanilla block-entity/entity-data packet payloads.
- **22 assertions** cover loaded watch records, physical player source dimension
  at receipt, inactive state convergence, active world/listener ownership, source
  isolation, and the same sign/entity objects retained after arrival. Independent
  server/entity/block and client cleanup stages complete before report generation.
  Traversal remains **65 fixture assertions plus shared owner checks**.
- The separate block-entity and entity-data drop controls each fail at their
  intended delivery assertion with no suppressed cleanup errors. Normal mode
  passes. A fresh post-crossing image visibly shows matching sign text and armor
  stand name; it does not establish projected entities through a portal.
- The full clean verifier/JAR step and settings-only startup pass again. The fresh
  combined Xvfb smoke passes reload, render-scope recovery, forced corrections,
  initial attachments, PR repairs, portal GPU view/removal, traversal 65, delayed
  light 66, watch data 22 and disconnect/GPU cleanup. With watch data enabled, the
  cleanup-failure control still completes its fixture cleanup and all 5/5 traversal
  client checks before reporting only the intended injected server sentinel.
  Exact commands/exits and fresh captures are retained in
  `build/runtime-slice-evidence/continuation-20261026/` (`final-gate-*` logs).
- Reproduce with `-Pclient_smoke -Pclient_traversal_smoke -Pclient_watch_data_smoke
  runClientWorldSmoke`; see `scripts/runtime-traversal-light.md`. Harness classes,
  mixins and controls stay in `clientSmoke`, excluded from published artifacts.
- This validates the existing integrated production path; no production behavior,
  version or dependency changed. Chest inventories/menus and other entity types
  are outside this bounded contract. Separate-client delivery, nested/same-dimension
  renderer state, lifecycle/GUI/migration and optional compatibility remain open.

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
- `checkClientChunkTracking` passed **42 assertions** covering extracted buffer
  stability/recycling, empty-section transitions, distant coordinates, replacement,
  unload completeness, independent dimension/view buffers, unequal extraction
  counts and released view subscriptions.
- Before implementation, a partial static audit flagged obsolete targets/members
  in 36 of 149 configured required mixins. It did not check every injection
  instruction or callback signature, so additional runtime failures are expected.

## Next milestones

1. Extend the bounded two-depth pending-output/aperture checkpoint to deeper and
   cross-world nesting, additional same-world views and broader output/lifetime
   contracts. One pending extraction per owner is supported; repeated pending
   extractions of that same owner are not established.
   Separate-process loopback networking is now bounded-GREEN (see checkpoint below).
2. Broaden the verified sign/armor-stand integrated portal-watch data contract to
   containers/menus and other entities. The separate JVM verifies an inactive
   block update and one on-foot crossing; boat/passenger, rotated return and
   sign/entity updates have not been repeated over TCP.
3. Complete additional same-dimension multiple-view and nested composition cases;
   sequential same-dimension success does not establish recursion.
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
| Verified bounded | Separate loopback client | Offline TCP login/PLAY, inactive block update, on-foot portal packet and orderly disconnect; no external or simultaneous two-player claim. |
| 1 | Broader portal-watch data cases | Bounded sign/armor-stand updates now pass; container/menu semantics and separate-client sign/entity coverage remain. |
| 1 | Nested renderer state | Extend verified same-world two-depth pending outputs and aperture composition to deeper/cross-world nesting and remaining lifetime contracts. |

Dimension-aware position correction and queued light receiver capture are now
implemented and pass data/context checks. The integrated smoke also verifies held-key
on-foot/vehicle crossings, fresh watch-driven block-light and skylight packets, and
world cleanup. Bounded sign/armor-stand data updates now pass through a real crossing.
Broader separate-client/sign/entity/container cases, skyland generation,
remote container reach, projectile ownership
and portal-ticket behavior still need world-level validation.

The rendering redesign must account for extraction preceding drawing and the
26.2 reversed-Z convention. The current render-pass API lacks the stencil
reference/operations required by the old recursive renderer; choose a texture
mask approach or implement suitable backend support. Optional Vulkan support
also requires replacing raw OpenGL calls or explicitly limiting initial support.

### Nested view implementation order

1. Give each active render depth a matching `LevelRenderState`, `LevelExtractor`
   and `LevelRenderer`. Per-dimension renderer/extractor state matching is restored,
   and the one-view same-dimension path now uses an independent triple, feature
   dispatcher, staged buffers and chunk tracking. The post-draw checkpoint below
   adds active-depth triples and owned lightmaps. The phase-4 checkpoint below adds
   bounded pending outputs; broader constructor-owner validation remains open.
   Swapping only `GameRenderer.gameRenderState`
   is insufficient, especially for recursive views of the same dimension.
2. Each active depth now retains its own feature dispatcher/prepared frame and
   staged buffers for the bounded post-draw path. A parent prepared frame held open
   during real child drawing passes. Phase 4 also verifies child extraction/drawing
   while a parent extraction is pending; each owner still has one pending frame.
3. Extract destination camera, entities, blocks, terrain visibility, sky/weather,
   fog and lightmap into that view before drawing. Prepare destination lightmap
   render state with the destination world's extractor, then update its GPU texture.
   The bounded path calls the destination extractor explicitly. The legacy
   `renderLevel` call after only swapping a camera still redraws outer data.
4. Avoid mutable extracted-state aliases. `QuadParticleGroup` reuses one
   `QuadParticleRenderState`; subsequent extraction can overwrite an outer view's
   particles before that view is drawn. Phase 4 allocates fresh quad outputs per
   extraction and tests parent data across child extraction/draw/reset. Chunk
   subscriptions are independent per extractor. Their double buffers still assume
   one pending extraction per owner; same-owner overlapping extraction is unverified.
5. Restore world, camera, all render-state owners, targets, buffers, lightmaps,
   particle ownership and view contexts with `try/finally`, including failed
   extraction/draw. Two-depth same-world post-draw restoration now checks owned
   GPU targets/lightmaps too; phase 4 adds pending-output and actual extraction
   failure cases. Nested cross-world cases remain.
   Validate actual same-dimension and cross-dimension views before composition.
6. Implement the portal GPU geometry and composition path, then stencil/masking,
   clipping, reversed-Z depth, split entities, mirrors and resource disposal.
   The current renderer methods and shader transformation still contain stubs.

## Separate-process loopback checkpoint — October 26, 2026

- `scripts/run-loopback-smoke.py` owns a disposable dedicated JVM and a separate
  Xvfb client JVM, with independent PIDs and a non-memory `127.0.0.1` TCP PLAY
  connection. It creates a new ignored `build/client-loopback-smoke/<UTC>/`
  directory for every run, including its only `eula=true`, world and output.
  The settings-only EULA is preserved. No external account or live world is used.
- Fresh focused GREEN has **20 client assertions** and **14 independent evidence
  assertions**. Ordinary server GOLD→DIAMOND block mutation arrives in the inactive
  Nether through a real portal watch; the client remains in the Overworld. Held
  forward input then crosses the real portal on foot, and the server's portal
  command callback proves acceptance of its actual packet. The same player and
  PLAY listener survive. No test-only packet is constructed for the block update.
- RED first rejected the missing TCP PLAY connection. A stricter artifact regression
  then rejected a superficially passing run whose socket remained open until a
  server timeout. Explicit socket disconnect fixes it; server `Disconnected` and
  empty process/listener snapshots are now required. Withholding the server mutation
  fails at the named inactive-watch assertion and still closes both JVMs cleanly.
- Minecraft's offline developer mode, a test-only offline server Authlib provider,
  disabled disposable update-info config, and an exact-address test-only blocklist
  substitute remove unnecessary services. A libc loopback guard and syscall traces
  retain evidence. An initial unguarded RED accidentally received an external mod
  metadata HTTP 404; this boundary breach is recorded, not represented as an offline
  run. Later metadata/blocklist attempts were blocked and aborted; accepted GREEN
  has no guard denials. No account authentication was performed.
- A prematurely overlapping clean invalidated one client bring-up. Its failure is
  preserved; final verification runs sequentially. The smoke-preserving clean now
  refuses to run while a recorded smoke launcher remains alive.
- Evidence report: ignored
  `build/runtime-slice-evidence/continuation-20261026/phase3-loopback-report-20261026.md`.
  Final clean/static, settings, integrated and repeated loopback gates pass, as do
  `build -x test`, whitespace and extended JAR audits. Required mixins remain
  66/66 server and 117/117 client; static and integrated assertion totals are
  unchanged. Both JAR hashes match the preceding production checkpoint.
  The new harness/server mixins stay out
  of normal game runs and both published JARs.
- Scope: one offline test player on this host, not two simultaneous players or an
  external/WAN server. The new still shows a received diamond block after arrival;
  movement and connection evidence comes from logs/assertions. Integrated boat,
  rotated return, sign/armor-stand and diagnostic magenta/cyan view evidence remain
  distinct. Nested extraction/drawing, broader lifecycle/GUI/migration, gameplay,
  optional renderers and Vulkan remain incomplete.

## Bounded per-depth post-draw checkpoint — October 26, 2026

- `SinglePortalView` now retains a separate frame at each active call depth, with
  independent world-keyed renderer/extractor/state, features, staged/submission
  buffers, GPU target, projection, fog and global resources. Every view owns its
  lightmap. The outer active lightmap remains borrowed by dimension helpers.
- Two same-world depths now perform actual offscreen terrain draws, after the
  parent extraction has been consumed. A parent feature prepared frame stays open
  while the child's distinct dispatcher prepares/draws. The held parent frame is
  empty because its real submissions were already consumed. Root/parent owners restore
  on success and exact injected exceptions before/after child drawing (25 values
  per entry snapshot). Parent GPU PNG bytes remain identical across child drawing;
  the child target shows more than 77,000 controlled blue-wall pixels.
- Test-first REDs include borrowed lightmap ownership and reuse of the parent
  renderer/extractor/state/target. Bring-up also exposed a shared lightmap GPU-ring
  fence failure and an allocation-time fog uniform leak: `FogRenderer` installs a
  global empty uniform in its constructor, so new-depth allocation must preserve it.
  Final checks retain exact constructor fog identity.
- **Pending parent extraction is still unsupported.** Child entry before the
  parent draw now throws explicitly. Removing only that guard makes the retained
  regression fail at `pending parent extraction accepted a child view`; the guard
  was restored byte-for-byte. This protects the still-mutable particle output; it
  does not implement independent pending outputs or recursive aperture composition.
- The probe suppresses automatic portal drawing only while performing its manual
  GPU calls, preventing extra same-submit uploads from obscuring the assertions.
  Its predicate is restored before the ordinary same-dimension view checks. Three
  native GPU readbacks must complete in the current run; old PNG presence cannot
  satisfy the test. Cleanup checks both depths' detached extractors, absent terrain,
  destroyed targets and closed color/depth/lightmap textures and views, with the
  main target/lightmap retained. Reload/restoration checks also pass in the focused run.
- Reproduce using `-Pclient_smoke -Pclient_same_dimension_smoke
  -Pclient_nested_owner_smoke -Pclient_reload_smoke -Pclient_render_scope_smoke
  runClientWorldSmoke`, with the documented loopback network guard. Flag selection
  without `client_same_dimension_smoke` fails explicitly.
- Evidence/report: ignored
  `build/runtime-slice-evidence/continuation-20261026/phase3-nested-report-20261026.md`.
  Child and parent images are offscreen diagnostic terrain captures, not a nested
  portal seen inside another aperture. Cross-dimension nested drawing, arbitrary
  depth, pending particles/entities/chunk snapshots and automatic recursive
  composition remain unverified/unimplemented; all later full-port milestones
  above remain open. No milestone is marked fully complete by this bounded slice.

- Final per-depth combined gates pass: clean required mixins/static checks,
  settings-only startup, all ten Xvfb runtime variants, repeated separate-client
  TCP smoke, `build -x test`, whitespace and extended JAR audits. Assertion totals
  above remain unchanged; final nested blue pixels are **77,006** and both parent
  captures are byte-identical. All game JVMs/Xvfb and test listeners are absent.
  No further milestone is marked complete. This run stops at the verified bounded
  checkpoint within model capacity; no fallback model or publishing is used.


## Bounded pending outputs and child aperture — October 26, 2026 (phase 4)

This supersedes the phase-3 pending-parent rejection and offscreen-only boundary;
it does not complete the broad nested renderer/lifecycle milestone.

- Fresh REDs reached `pending child particle output aliases parent`, then the
  existing pending-parent guard. `MixinQuadParticleGroup` now returns a fresh
  mutable output for every extraction. Later extraction/reset cannot clear an
  earlier view's data. This chooses correctness over the old single-object reuse;
  allocation/performance tuning has not been measured.
- Actual engine particles and a nonempty chunk-section update are retained in a
  pending parent while a same-world child extracts/draws/resets. Particle data and
  all five chunk-set identities/contents survive; existing per-extractor chunk
  subscriptions need no production change. Twenty warmups precede success and
  exact injected failures before/after child drawing, both pending and post-draw.
  Actual particle extraction throws at parent and child depths also restore all
  25 entry values, propagate the sentinel through vanilla's ReportedException,
  and recover for subsequent normal drawing.
- Automatic normal-mode drawing consumes the parent, discovers one supported
  child, draws its independent texture, then composites the child's aperture into
  the restored parent target. Discovery skips ancestors, continues past offscreen
  candidates, and respects depth/render limits. Readiness requires an actual draw.
  Child geometry uses the parent's clipped projection for compatible reversed-Z
  depth. Cleanup uses the shared restoration collector so all actions are attempted
  and cleanup errors are suppressed under the primary failure.
- Composition RED had 52 incidental crosshair blue pixels. Focused GREEN has
  **6,372** blue pixels bounded inside the child opening, magenta parent surround
  and a gold foreground occluder in the parent's virtual world. Depth cap, budget
  cap and removal each leave **52**, below the unchanged 100-pixel tolerance.
  Fresh images were opened: the blue child is now visibly inside the magenta
  aperture. This is diagnostic terrain; general recursive landscape rendering remains open.
- Focused and full integrated reload/scope/GPU-disposal checks pass. All sequential
  gates pass: clean/static, guarded settings-only initialization, combined Xvfb
  runtime, `build -x test`, whitespace and JAR/source/process audits. Required
  mixins remain 66/66 server and 117/117 client; prior assertion totals are unchanged.
  Full runtime repeats 6,372 child blue / 52 each negative-control pixels. The
  offscreen child has 77,006 blue pixels; parent captures remain byte-identical.
  JAR entries are 825 mod / 650 sources with zero verification/evidence/disabled
  optional-source-set leaks, including nested JARs. No Java/Xvfb or tested listener
  remains; the settings EULA is byte-identical and false, with no world. Details:
  `build/runtime-slice-evidence/continuation-20261026/phase4-nested-report-20261026.md`.
- Final game runs use the proven libc guard in zero-IP-connect mode (native Netty
  disabled), disabled optional Internet metadata and offline developer providers.
  Settings-only initialization uses the same guard/config. No new dedicated-world
  or EULA-acceptance run is authorized/performed. Syscall evidence distinguishes
  Gradle IPC wildcard binds from the game process; no external connect is accepted.
- Scope remains two same-world translation-only, unscaled rectangular levels,
  one root and one selected child per view. Arbitrary-depth and nested cross-world
  rendering, simultaneous sibling textures, repeated pending frames of the same
  owner, comprehensive entity/special-particle projection and failed-extraction
  chunk-event replay remain open. Camera-plane clipping, full fog/lightmap policy,
  transparency/visibility, scaling/mirrors/split entities, broader GPU disposal,
  lifecycle/alternate dimensions/migration/GUI, world contracts and optional
  Sodium/Iris/GravityChanger/Vulkan requirements remain open. No compatibility
  metadata-only or full-port completion claim is made.

- This run stops at a verified capacity checkpoint without a model fallback.
  Only gpt-6.1-sol ultra was requested/used; Bob inspected read-only, and the primary
  agent alone edited, ran tests, inspected visuals and wrote reports. One local
  phase-4 commit follows the mandatory successful-build review; no push occurs.
  The remaining tracker requirements retain their open status.


## Bounded cross-world child composition — October 26, 2026 (phase 5)

- New verification-only flag `-Pclient_cross_world_nested_smoke` requires
  `-Pclient_portal_smoke`. The integrated server creates an actual child in the
  Nether whose destination is the Overworld. Ordinary portal-watch synchronization
  delivers the child and terrain; the physical player/listener stay in the Overworld.
  No client world assignment, unattached-target shortcut or label-only proof is used.
- Existing production drawing already supports this bounded path. A temporary
  cross-world-only omission of child `drawOpening()` goes RED at the actual game
  screenshot assertion (`blue=12`). Restoring production bytes exactly gives focused
  GREEN: 6,332 blue child pixels, 12 for depth cap/budget cap/removal, 6,332 after
  depth re-enable. Reusing that depth for a different destination world produces
  6,324 cyan pixels, no stale blue; replacement removal leaves 4 cyan crosshair pixels.
  This is sensitivity-control RED -> restored GREEN, not a newly fixed runtime defect.
- Parent Nether and child Overworld have independent renderer/extractor/state,
  buffers/lightmaps/targets. Pending and post-draw success/before-/after-child-draw
  exceptions preserve 25 entry identities at root/parent boundaries and retained
  parent particle/chunk contents. Current-run native readbacks require parent PNG
  byte equality and actual blue destination terrain in the child. Disconnect asserts
  detached terrain/extractors and closed owned color/depth/lightmap resources.
  Nonempty pending particles remain evidenced by the separate same-world test;
  special particles/entities and extraction-failure replay are still open.
- Fresh focused and final integrated evidence, exact gates, network/process/JAR
  audits, visuals and local commit are recorded in
  `build/runtime-slice-evidence/continuation-20261026/phase5-cross-world-report-20261026.md`.
  Production source and dependency/support metadata are unchanged. The full port
  remains incomplete; this is two translation-only rectangular depths on OpenGL.
- Next renderer priority: deeper/sibling and additional cross-world arrangements,
  clipping/reversed-Z/depth/fog/lightmap, visibility/transparency, scaling/rotation/
  mirrors/split entities, GPU allocation/disposal failures and more same-world views.
  Dimension lifecycle/alternate stacks/migration/GUI/overlays and remaining world
  gameplay contracts follow; optional Sodium/Iris/GravityChanger and Vulkan/backend
  requirements stay open. Separate client/server and new EULA tests are excluded
  from this run. Historical phase-3 metadata HTTP 404 remains acknowledged; current
  game runs require the verified guard/offline config with zero public-IP calls and
  zero game denials. No publication or full nested-rendering claim.

- Final phase-5 sequential gates pass: smoke-preserving clean/static/mixins,
  guarded settings-only init, all eleven integrated variants, offline `build -x
  test`, whitespace and extended JAR/source/network/process audits. Full-run
  counts repeat 6,332 blue / 12 cap-budget-removal / 6,324 replacement cyan; final
  replacement removal is 0 cyan. Mod/source JAR hashes equal phase 4, and both
  artifacts including nested JARs exclude all verification/evidence/disabled optional
  entries. All 29 fresh images were inspected on contact sheets; the cross-world
  aperture was also opened at native size. Zero game IP calls/denials, no remaining
  Java/Xvfb/test listener, no new EULA and all historical EULA bytes/mtimes unchanged.


## Bounded third aperture — October 26, 2026 (phase-5 continuation)

- After the verified cross-world slice/local commit, continued with
  `-Pclient_deeper_smoke` (requires the cross-world flag). Server-created geometry
  and ordinary received terrain yield Overworld -> Nether -> Overworld -> Overworld:
  a red third aperture inside blue inside magenta. No client world replacement,
  direct target composition shortcut or separate client/server is used.
- Temporary omission of composition at the third depth gives the precise RED
  `third aperture missing from actual child image: red=0`. Restoring production
  bytes gives focused GREEN: 1,136 red pixels; max depth=2 / budget=2 each leave 0;
  re-enable restores 1,136; actual grandchild removal leaves 0. Blue/magenta surrounds
  are required. This extends validation of existing code, not a runtime defect fix.
- This only verifies one third translation-only rectangular composition plus its
  depth/budget/removal/reuse. The two-depth cross-world owner/failure-output checks
  remain separately scoped; third-depth failure ownership/GPU allocation/disposal,
  arbitrary recursion, siblings and other arrangements remain open. The exact
  phase-5 report includes focused/full gates and native images. No broad milestone
  or optional compatibility is complete. Next are siblings/additional nesting,
  clipping/depth/fog/lightmap and the rest of the unchanged open tracker.

- Final follow-on clean/static, guarded settings and all twelve integrated variants
  pass. The third-aperture counts repeat 1,136/0/0/1,136/0, and old same-world,
  cross-world, traversal/light/watch, reload and cleanup contracts remain GREEN.
  The final build/audits and local-only commit are in the phase-5 report. This is
  a model-context checkpoint after two bounded validation slices; no provider
  capacity error, fallback model or reasoning-level change occurred. Larger sibling
  and remaining tracker work is deliberately left open for the next run.


## Bounded sibling apertures — October 26, 2026

- The automatic rectangular path now consumes each eligible child and composites
  its opening into the restored parent before reusing the next-depth target.
  Candidate order stays nearest first, ancestor exclusion and depth caps remain,
  and the total render budget is checked before each child. Root selection is
  still limited to one supported root. No additional pending extraction is added.
- The guarded integrated sibling RED reached the actual screenshot assertion:
  5,304 blue / 0 red, one observed child composition. Only afterward was the
  first-successful-child stop removed. Focused GREEN shows 5,304 blue / 5,226 red,
  with both distinct server-created children drawn inside one parent invocation.
  Normal loaded portal watches supply both entities and destination terrain;
  the physical player/listener stay in the Overworld. Caps, each removal,
  cyan/blue replacement and target reuse clear the expected stale pixels.
- Run `-Pclient_sibling_smoke -Pclient_portal_smoke -Pclient_smoke` with the
  validated network guard and exact isolated runDirectory config assertion.
  Require `siblingComposition=true`, `sibling-composition-report.txt` and fresh
  `siblings-*.png` frames. The final full gate must retain every earlier variant.
  See the attempt-4 report under `build/runtime-slice-evidence/continuation-20261026/`
  for final gate disposition and evidence; focused GREEN alone is not a full gate.
- Both metadata flags must be false in the actual configured run directory.
  The final JVM argument provider checks path/working-directory agreement and
  records the config hash after preparation. The invalid earlier retry's blocked
  metadata DNS lookup and all failed parser traces remain preserved.
- Scope: two disjoint translation-only rectangular children and sequential depth
  reuse on OpenGL. This does not establish arbitrary overlapping siblings,
  recursion, repeated pending extraction, third-depth failure/disposal contracts,
  other shapes/transforms/entities, optional renderers or Vulkan. The broad
  renderer and full port remain incomplete; the remaining milestones above apply.

## Bounded overlapping siblings — October 26, 2026

- Validation-only against the accepted sibling renderer: two server-created
  Nether children at distinct depths partially overlap in the real parent image.
  The farther child is registered first, but observed child `drawOpening()` calls
  occur nearest first within one completed parent invocation. Normal loaded
  portal watches deliver both entities and destination terrain.
- Independently projected fixture corners define overlap and exclusive sample
  regions. The near blue image owns all 8,412 overlap samples, far red remains
  in 3,745 exclusive samples, and near removal reveals red in the old overlap.
  Cyan/blue replacement and each removal reveal the expected image or parent
  surround without stale destination colors. Production sources are unchanged.
- Add `-Pclient_overlap_smoke -Pclient_portal_smoke -Pclient_smoke` using the
  validated guard/config preflight. Require `overlapComposition=true`,
  `overlap-composition-report.txt`, the overlapping sibling marker and fresh
  `overlap-*.png` captures. Retain the disjoint sibling and every earlier variant
  in the serial full gate. The phase7 attempt2 report records final gate results.
- This proves one translation-only parallel rectangular overlap on Mesa/OpenGL.
  Arbitrary transforms, camera-plane clipping, general depth/fog policy, repeated
  pending extraction, broader recursion and the remaining full-port milestones
  stay open. The broad renderer and full port remain incomplete.

## Bounded third-depth exception restoration — October 26, 2026

- Validation-only: `-Pclient_third_depth_failure_smoke` extends the existing watched
  third aperture (requires `client_deeper_smoke` and its prerequisites). The normal
  automatic Overworld -> Nether -> Overworld -> Overworld path draws all three
  actual destinations before a test-only observer throws in the grandchild's
  `drawWithChildren`. No production renderer or network policy changes.
- A second sentinel follows the real grandchild buffer `endFrame`. All three
  depths still run buffers/renderer/resource-pool/fog finalizers. The exact primary
  reaches each unwind and the outside test boundary with that one suppressed
  sentinel. Entry snapshots check the 25 existing owner values plus projection
  type, fog color/stack, visible-section owner, fixed buffers and camera matrices.
- Failed apertures leave zero red pixels. Production lifecycle cleanup explicitly
  disposes the cached chain after unwind; saved color/depth/lightmap views and
  textures close, target attachments disappear and extractors detach. A fresh
  automatic frame rebuilds three owners and restores 1,136 red pixels. Existing
  third-depth cap/budget/removal checks remain separate and unchanged in meaning;
  disconnect additionally verifies every saved failure/recovery target.
- The first unmodified-production run passes, so there is no renderer RED or
  invented fix. The phase8 report records the focused/full gate disposition.
  Disjoint/overlap tests are untouched. This covers one translation-only third
  draw failure and one post-buffer-finalization failure, followed by ordinary
  disposal. Allocation/disposal faults, earlier extraction failures at third
  depth, arbitrary recursion, broader fog/entity/backend and full-port work remain
  open. The broad renderer and full port are incomplete.


## Bounded third-depth extraction failure — October 26, 2026

- Validation-only: `-Pclient_third_depth_extract_smoke`, with the existing watched
  third-aperture prerequisites, interrupts the actual third `LevelExtractor.extract`
  after its real `ParticleEngine.extract` call returns and before cloud/debug/return.
  The test wrapper calls the production body; an internal AFTER injection verifies
  the active extractor, exact server-created UUID chain, three live scopes and
  distinct real depth-owned targets, buffers, render states, features and lightmaps.
  Parents have already drawn; third extraction has entered but has neither returned
  nor drawn. No fabricated state, unattached target or pre-extraction throw is used.
- The first unchanged-production baseline passes: no renderer RED or production
  fix. The exact primary sentinel reaches all three restored owners and the outside
  boundary. Each real buffer/renderer/resource-pool/fog finalizer runs. The existing
  25 owner values and extended projection/fog/sections/fixed-buffer/matrix snapshots
  match at each unwind, including resumed parent snapshots.
- Failed apertures show zero sampled red/blue/magenta pixels. Explicit production
  cleanup then closes the cached targets/attachments/color/depth/lightmap views and
  textures and detaches extractors/terrain. A fresh ordinary automatic frame extracts
  and draws all three destinations and restores 1,136 red pixels inside blue/magenta.
  Disconnect checks saved failure/recovery resources. Cached resources remain owned
  until explicit cleanup; per-exception disposal is not claimed.
- The phase8 after-draw and post-buffer-finalization tests remain separate and their
  source is unchanged. The phase9 report records focused/full gate disposition and
  native screenshots. This covers one internal particle-phase extraction interruption
  in the translation-only Overworld -> Nether -> Overworld -> Overworld fixture.
  Earlier internal phases, nonempty special particle/entity output failures, chunk
  event replay after failure, allocation/disposal faults, arbitrary recursion,
  broader fog/sky/transparency/transforms/entities and optional/backend work remain
  open. The broad renderer and full port remain incomplete.
