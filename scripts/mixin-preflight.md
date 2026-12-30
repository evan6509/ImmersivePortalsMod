# Required mixin application checks

Phase20 camera-plane verification uses the separate additive
`-I scripts/camera-plane-smoke.gradle -Pclient_camera_plane_smoke` wiring with the
client/portal flags and validated guard/config preflight. Its two clientSmoke-only
mixins observe the automatic opening path and invoke the separate game regression;
they are excluded from normal preflights and published artifacts. Require the
camera-plane report, original opening/removal PNGs and clipping/disconnect markers.
The independent source-geometry oracle retains the original cyan/magenta predicates
and strict thresholds; see runtime-traversal-light.md and the separate Phase20
evidence report. The init also registers the data-only
`checkPortalOpeningClipping` task for both device depth ranges. Keep all accepted
variants through Phase17 enabled separately, Phase18 resize disabled and Phase19
source-only. The Phase18 tracker/build/harness draft remains byte-identical.
This bounded crossing does not complete general clipping or the renderer/full port.

The phase17 `-Pclient_partial_target_allocation_smoke` variant requires the
cross-world nested, portal/client-smoke flags and validated guard/config preflight.
Require `partialTargetAllocation=true`, `partial-target-allocation-report.txt`,
original `partial-allocation-{baseline,failed-frame,recovered}.png` captures and
both partial-allocation/disconnect markers. The real initial child TextureTarget
construction throws once after its actual depth texture/view are staged in the
provisional receiver, before color allocation and long-lived fb adoption. Require
unchanged sentinel and entry owners, exactly-once acquired-resource close/native
deletion, empty actual FBO membership, zero GL/debug errors, main target alive,
normal baseline disposal and same-view automatic recovery with >=1,000 blue pixels
inside the existing x[400,560),y[190,350) aperture; failed frames allow <=100.
Keep every earlier variant, including phases12–16 as separate checks. The scoped
five-minute full-task budget is retained. The phase17 report records actual
RED/GREEN and gates. These observers stay clientSmoke-only and excluded from
artifacts. Unreturned device-internal/unadopted-return resources, arbitrary resize
and disposal faults, broader renderer ownership and full-port milestones remain
open.

The phase16 `-Pclient_added_empty_smoke` variant requires the cross-world nested,
portal/client-smoke flags and validated guard/config preflight. Require
`addedEmptyReplay=true`, `added-empty-replay-report.txt`, original native
`added-empty-*.png` captures and replay/disconnect markers. Clear the diagnostic
right-half wall AND lantern backing from section (2,12,0), then establish exactly
one real visible cyan block and nonempty graph classification. One ordinary server
last-block removal must produce actual all-air server/client occupancy, the normal
client emptiness callback and the actual view subscription's singleton addition.
Throw immediately AFTER the real claim/flip, before extraction completion/draw.
The same owner's next automatic extraction and graph.update must synchronously
consume that exact addition with one sent/received AIR packet and no second block
or chunk packet, recovery invalidation/reload/cleanup or direct extraction.
EmptySections membership removes nonempty classification; it does not immediately
delete an existing octree node. Observe actual empty compiled-mesh publication
separately: its first following ordinary draw must have <=20 cyan, with the fixed
80-tick settle and >=100 marker/reuse checks retained. Focused/full values are
830 baseline/first-old-mesh draw/reuse and0 after publication/removal. Real RED is
stale graph classification despite the independent dirty mesh clearing pixels.
The source-corrected unchanged-production baseline and eight-line per-extractor
fix are recorded in the phase16 report. All22 full runtime variants pass; keep
phases12–15 and every earlier case separately enabled. Use the prior accepted
five-minute combined-task budget; no assertion/threshold change or suite retry
occurred here. All observers are clientSmoke-only and excluded from artifacts.
Other extraction/rendering/lifecycle and full-port milestones remain incomplete.

The phase15 `-Pclient_chunk_removal_smoke` variant requires the cross-world nested,
portal/client-smoke flags and validated guard/config preflight. Require
`chunkRemovalReplay=true`, `chunk-removal-replay-report.txt`, original native
`chunk-removal-*.png` captures and its replay/disconnect markers. A real watched
marker chunk (81,0) must first be loaded in the actual destination cache and live
depth2 graph and visible in the game frame. Ordinary server retarget/watch expiry
must send the real forget packet through its actual drop handler. Throw only AFTER
the matching extractor’s real removedLoadedChunks claim/flip, before extraction
completion/draw. Exact unwind must restore all entry owners. With one target
forget/arrival, its next automatic extraction and graph.update must synchronously
remove graph membership; retain the 80-tick settled check and normal reuse/expiry.
Retargeting moves the camera: pixel absence alone is not this removal oracle.
Production graph-membership RED, focused/full GREEN and the minimal per-extractor
replay are recorded in the separate phase15 evidence report. Keep phase12 dirty,
phase13 removed-empty, phase14 arrival and every earlier variant separate/enabled.
The full suite passes all 21 booleans. Its first four-minute task timeout is
preserved; use the report’s scoped five-minute task timeout init for the combined
suite. Test sources, pixel thresholds and recovery bounds are unchanged between
attempts. All observers are clientSmoke-only and excluded from shipped artifacts.
Added-empty failure replay and the broad renderer/full port remain incomplete.

The phase14 `-Pclient_chunk_arrival_smoke` variant requires the cross-world nested,
portal and client-smoke flags plus the validated guard/config preflight. Require
`chunkArrivalReplay=true`, `chunk-arrival-replay-report.txt`, native
`chunk-arrival-*.png` and arrival/disconnect markers. The existing server-owned
Nether child uses zero-duration destination animation and ordinary portal sync to
retarget a distant Overworld chunk (65,0), previously absent from client cache and
the live depth 2 graph. Its server-prepared cyan wall arrives through normal
portal watches and the real chunk packet handler. Throw immediately AFTER the
actual per-extractor arrival claim/flip, before dirty-section claims or child draw.
The next ordinary extraction must replay arrivals to the same owner; the actual
graph consumer and later terrain publication must show cyan with no second target
packet, recovery invalidation, reload or cleanup. Real RED remains cyan=0 after
80 ordinary ticks; focused GREEN settles at 2,703, with first pixels in recovery
frame 4. Normal watch expiry/reuse/expiry clears/restores/clears the marker. The
first focused attempt failed its retained exact camera assertion during normal
10-tick portal animation; the zero-duration server fixture repeats both RED and
GREEN without relaxing camera or image checks. Keep phase12 dirty replay, phase13
removed-empty replay and every earlier variant separately enabled in the full
serial gate. The full guarded integrated suite passes all 20 variants; exact
serial-gate disposition is in the phase14 evidence report. Only
claimed addedLoadedChunks failure rollback is added. Chunk-removal and added-empty
failure replay, other particle/renderer contracts and the full port remain open.
All new observers are clientSmoke-only and excluded from shipped artifacts.

The phase13 variant adds `-Pclient_chunk_set_smoke` with the cross-world nested,
portal and client-smoke flags and the validated guard/config preflight. Require
`chunkSetReplay=true`, `chunk-set-replay-report.txt`, fresh native `chunk-set-*.png`
images, membership-replay and disconnect markers. Keep every earlier variant,
including the separate phase11 particles and phase12 section-dirty replay, in the
serial full gate. The live destination section (2,12,0) must first be truly empty
and excluded by the real graph. Normal FOV changes rebuild the preparatory graph;
FOV is restored before arming. One ordinary server first-block packet generates
the actual removed-empty entry; throw AFTER the real extraction claim/flip,
before any section rebuild claim or destination draw. The same owner's next
automatic extraction must replay it with no duplicate/replacement packet or
recovery invalidation/reload/cleanup. The normal graph consumer and later terrain
publication must show cyan; removal/reuse/removal must clear stale pixels.
Production RED and focused GREEN are documented in the separate phase13 report,
which records final gate disposition. The full guarded integrated suite passes
all 19 variants, including the distinct phase11 and phase12 regressions. This tests empty-membership removals only;
chunk arrival/removal and added-empty failure replay and the full port remain open.
Observers are clientSmoke-only and excluded from shipped artifacts.

The phase12 `-Pclient_chunk_event_smoke` variant requires the cross-world nested,
portal and client-smoke flags plus validated guard/config preflight. Require
`chunkEventReplay=true`, `chunk-event-replay-report.txt`, fresh native failure/
recovery/removal images and replay/disconnect markers. It throws after the real
dirty-section claim inside nested extraction for one ordinary watched block packet.
The next same-owner automatic extraction must replay its rebuild with no second
packet. Production RED and the targeted dirty-state restoration fix are documented
in the runtime guide and phase12 report. Compilation/mixin definition alone cannot
establish this contract. All new observers are clientSmoke-only and excluded from
shipped artifacts; chunk arrival/emptiness replay and the full port remain open.

The phase11 nonempty cross-world particle regression is a clientSmoke-only runtime
variant: `-Pclient_cross_world_particle_smoke` requires the portal flag and validated
guard/config preflight. Require `crossWorldParticles=true`, its separate report,
fresh particle/native game captures and isolation/disconnect-cleanup markers.
The observers follow ordinary watched level events into real particle creation,
normal engine group handoff, actual depth-specific extraction/submission and
automatic composition. They are excluded from shipped artifacts and these required
mixin checks. See the runtime guide and phase11 evidence report for exact scope;
no general `sendParticles` delivery, special particle/entity or full-port claim.

Current network boundary: all Minecraft JVM commands in this guide, including
settings-only init, require the validated guard from `smoke-network.gradle`,
disposable Internet-metadata disables and offline test providers. See the phase-4
section of [runtime-traversal-light.md](runtime-traversal-light.md) for required
arguments. Historical unguarded examples below are not safe current invocations.

Run `./gradlew checkServerMixins checkClientMixins` with Java 25. Add `--offline`
when the Minecraft, Fabric, Loom, and library dependencies are already cached.

Each task forks its own JVM, borrows the corresponding Loom run task's selected
runtime classpath and JVM setup, and replaces the Dev Launch Injector entrypoint
with the isolated verification helper. The helper reads processed main resources
and compiled main mixin annotations, selects required configs for that side,
initializes Fabric Knot, and loads their target classes without initializing
them. It does not call Minecraft's main method or create a window or world.
Client asset download and native extraction are not task prerequisites.

Reports are written to `build/mixin-preflight/server/report.tsv` and
`build/mixin-preflight/client/report.tsv`. Their `run` subdirectories contain
Fabric/Mixin logs and failed target dumps. A target-loading or bootstrap failure
fails the task; each fork has a two-minute task timeout.

The helper is in the `mixinAudit` source set and is excluded from the mod JAR and
sources JAR. Optional mixin configs are excluded. Config plugins still control
whether their mixins apply; an `APPLIED` target row means the target class was
defined successfully through Knot, not that a plugin selected every listed
mixin. Dependencies can execute `preLaunch` callbacks during Knot setup.

Add `-Pclient_sodium_smoke` to any client smoke run to repeat it with Sodium 0.9.1. The checks of
vanilla's section lists and terrain buffers (replay, allocation, `client_section_buffers`) do not
apply there, because Sodium replaces both.

For optional integrations without opening the game, run:

```sh
./gradlew --no-daemon --offline -Pclient_iris_smoke -Pclient_gravity_smoke \
  -Penable_sodium=true -Penable_iris=true -Penable_gravity_changer=true \
  -Pcompat_preflight checkServerMixins checkClientMixins
```

This compiles enabled outputs, includes their resources and target annotations,
and adds the pinned integration mods to the runtime classpath. Compatibility mode
enforces Mixin's actual `require` counts while leaving debug `expect` checking off:
Iris deliberately supplies two optional `require=0` selectors for alternate
`addMainPass` signatures, and one is expected to be absent. The default core audit
retains strict debug expectation checking. Neither mode invokes game main.

`checkGravityCollisionMath` checks sideways/up collision ordering with actual
voxel shapes in a plain JVM. `checkConfigMigration` checks current-file precedence,
legacy migration and retained backups in temporary directories. Both avoid game startup.

These checks establish required target transformation, including injection
validation performed by Mixin. They do not establish mod entrypoint startup,
target static initialization, portal rendering, dedicated-server world loading,
multiplayer behavior, or compatibility with optional mods. Continue with normal
`runServer` and `runClient` smoke tests and portal gameplay checks after these
checks pass. The tasks are explicit rather than part of `build` or `check`.

`./gradlew checkPortalCollisionGeometry` checks the portal-active swept AABB
math without starting Minecraft. It exercises fully clipped endpoints with an
active middle interval, diagonal motion, rotated clipping planes, thin overlaps,
partial blocks, fluid heights, and multiple ordered planes. It also compares
unclipped sweeps with Minecraft's AABB implementation. This establishes geometry
behavior only; it does not exercise block callbacks, entity movement, or a world.

`./gradlew checkPortalWandGizmos` checks the native line primitives emitted by
the wand adapter: world coordinates near the world border, color/alpha/width,
separate pairs and circle strips, transparent delimiters, and overlay properties.
It uses a local collector and does not create a game, window or GPU. Visual
appearance and interaction still need a running client.

`./gradlew checkMirrorPipelines` checks that odd-mirror feature preparation
captures an independent no-cull pipeline without changing other shader, vertex,
depth, blend or Fabric GUI properties. It also checks nested failure restoration,
thread isolation, deferred snapshots and cache cleanup. This data-only check does
not draw on a GPU; terrain and direct particle pipelines remain separate work.

`./gradlew checkCameraProjection` checks orthographic reversed depth, aspect
bounds, both GPU clip ranges and matching view/culling transforms for rotation,
mirrors and scaling. It verifies the math without a window, world or GPU.

`./gradlew checkNetworkingContexts` checks position corrections against vanilla's
relative position/velocity/rotation calculation, finite-value rejection, delayed
packet receiver capture, exception restoration, FIFO ordering and cleanup during
preparation. It does not open a connection or load a world.

`./gradlew checkPortalRegressions` runs the standalone cluster UUID migration,
tracking and distance limits, mounted transfer, view lifecycle and visibility
checks. It also runs `checkClientChunkTracking`, including 10,000 load/unload
cycles with a dormant primary extractor and an active portal view.

`./gradlew checkClientChunkTracking` checks per-world chunk/empty-section arrivals,
replacements, unloads, distant coordinates and double-buffer ownership. It does
not load chunks or initialize Minecraft; the world check below covers the actual
client chunk/light/render path.

`./gradlew checkCommandPermissions` checks the actual portal debug command tree
against the original level 2/3/4 thresholds and capability-based permission sets.
It does not execute commands or start a server.

For real dedicated-server bootstrap and Fabric initializer coverage, run
`./gradlew --no-daemon --offline -I scripts/server-init-smoke.gradle runServer`.
The script uses `build/server-init-smoke/run` and `--initSettings`, then exits
before loading a world or opening a server. It generates `eula=false` without
accepting the EULA. Require the positive `Initialized ...server.properties...
and ...eula.txt` message: Minecraft catches some startup errors and returns
normally, so Gradle success alone is insufficient. Missing settings files produce
an expected first-run error before they are generated. This mode does not exercise
server-start callbacks, dimensions, chunk loading, clients or gameplay.

For real client startup, run
`./gradlew --no-daemon --offline -I scripts/client-startup-smoke.gradle runClient`.
This opens a window using `build/client-startup-smoke/run` and a three-minute
timeout. Inspect the live title/setup screen and current log, then close the
window. Reaching that screen establishes client initialization and menu drawing;
it does not establish world loading or portal rendering.

For an automatic client startup check and GPU frame capture, run
`./gradlew --no-daemon --offline -Pclient_smoke runClientSmoke`.
This uses Fabric's client GameTest runner with a separate verification mod and
`build/client-smoke/run`. It completes the mod's onboarding in that isolated
config, checks registration, client renderer initialization and resource loading,
waits for the title screen, captures a 960x540 GPU frame and verifies its dimensions
and sampled colors. Require the positive `ImmPtl client startup smoke passed`
message and `build/client-smoke/output/report.txt`; the runner stops Minecraft
on its client thread after the check. The test mod is discovered only when the
property is present and is excluded from published mod and sources JARs.
This check does not load a world or compile/draw the portal pipelines.

For ordinary world startup and cleanup, run
`./gradlew --no-daemon --offline -Pclient_smoke runClientWorldSmoke`.
This runs the startup check, then creates a disposable flat singleplayer world
under `build/client-world-smoke/run/saves`. It verifies dimension login sync,
server block updates, chunks around the player, render-state ownership, GPU world
drawing, and disconnect cleanup with a live borrowed lightmap. The report and
world/return-title frames are under `build/client-world-smoke/output`. Require
`ImmPtl integrated world smoke passed` and `world-report.txt`. The official harness
closes the world/server and returns to the title screen before stopping Minecraft.
The four-minute task timeout bounds failed runs. This does not establish a
dedicated-server world, portal views, physical dimension switches or multiplayer
behavior with a remote client.

Add `-Ppr_repair_smoke` to the world command for PR #1 regression checks. On the
disposable server, these exercise command sticks and teleport-triggered command
sources with harmless counters (gamemaster allowed, admin/owner denied), legacy
player UUID migration and wrapping-zone save/load, immediate moved/resized and
animated portal bounds, top-section block searches, and placeholder block state
visibility/skylight/shape. The loader fixtures check a scaled and rotated dimension
stack, forced entity synchronization outside simulation range, and stale watch
cleanup when datapack generation is disabled. Follow-up checks cover moderator/gamemaster wand access
and configured exceptions, half-turn quaternion save/load, legacy mirrors at
X=0, overlay quaternion persistence, floor/ceiling bedrock replacement in a
128-block-high chunk, and repeated client loading status without chat entries.
Legacy saved-data fixtures check both old and relocated dimension folders for
the Overworld, Nether and End, retained wrapping/bedrock data, namespaced saving,
reload precedence and corrupt-file protection. The remount helper is checked for
the absence of an extra ServerPlayer teleport correction and with an injected
boarding cooldown (26.2 players clear their natural dismount cooldown).
Require `ImmPtl PR repair smoke passed` and `ImmPtl loading indicator smoke passed`
plus `ImmPtl legacy global portal storage smoke passed` and
`ImmPtl forced remount smoke passed` in the run log and `pullRequestRepairs=true`
in `world-report.txt`. Fixtures restore
the world's cheat flags, player mode/held item and temporary operator entry, mod
permission settings, bedrock replacement map, and client chat/overlay state. This
also restores the player's boarding cooldown and pose and removes temporary
saved-data directories. This does not establish a mounted dimension round trip,
actual portal traversal, portal drawing, or remote multiplayer.

Add `-Pclient_reload_smoke` to the world command for the real resource-reload
variant. It creates a secondary Nether client world, checks independent render
owners and initial cloud data, verifies temporary-world failure restoration,
performs a normal resource-pack reload, checks new shared CPU cloud data and
retained ownership, then verifies both saved extractors detach at disconnect.
Require the renderer reload marker, the final integrated-world marker and
`resourceReload=true` in `world-report.txt`. It does not draw a nested portal view
or validate clouds in the secondary dimension.

Add `-Pclient_teleport_smoke` to the world command for a server-forced
Overworld → Nether → Overworld round trip. The check requires Fabric redirect
channel negotiation, observes pending vanilla correction requests and their
acknowledgments, waits for destination player chunks and server marker blocks,
checks renderer/extractor/state, camera, packet listener, particle and lightmap
ownership, verifies initial Fabric attachment delivery and captures both
destination GPU frames. It compares the new world's sea level with the login
metadata and verifies Nether biome packet handling from both sides of the switch.
The attachment is set once on an unvisited Nether chunk
with zero tracking viewers before its first send, so a later mutation cannot
satisfy the check. Disconnect must close the
inactive Nether lightmap while preserving the restored active Overworld manager.
Require both `ImmPtl forced dimension switch smoke passed` and
`ImmPtl forced dimension lightmap and ownership cleanup passed`, the final world
marker, `ImmPtl initial Fabric chunk attachment smoke passed`, and
`initialFabricChunkAttachment=true` in `dimension-switch-report.txt`.
This checks forced corrections through
the integrated connection; portal traversal and remote multiplayer remain separate.

Add `-Pclient_render_scope_smoke` to the world command for secondary-render owner
and failure recovery checks. It creates a cold End renderer and runs cross-world,
same-world and nested wrappers for both incoming culling settings. Each wrapper
checks remote clock isolation, camera recovery after a simulated particle failure,
destination distance and owner installation, perturbs scoped state and throws before
invoking the rendering runnable. Both nested levels must restore their entry
state, including fog, particle and dispatcher owners. Normal main-world drawing
and disconnect follow. Require `ImmPtl secondary render scope restoration smoke
passed`, its cleanup marker and `secondary-render-scope-report.txt`. This proves
owner restoration only; no nested extraction or portal draw is performed. Reload,
render-scope and teleport flags can be combined in one isolated world run.

For the bounded default-renderer portal view, add `-Pclient_portal_smoke` to the
world command. With no desktop display, use:

```sh
xvfb-run -a -s '-screen 0 1280x720x24' ./gradlew --no-daemon --offline \
  -Pclient_smoke -Pclient_portal_smoke -Pclient_reload_smoke \
  -Pclient_render_scope_smoke -Pclient_teleport_smoke runClientWorldSmoke
```

The fixture runs after the existing first-send attachment check, which needs an
unvisited Nether chunk. It streams a server-created rectangular portal and a
Nether-only magenta wall, with a lime decoy before the exit plane and lights in
front of the marker. It requires destination extraction owners/camera/sky type,
scoped GPU target and owner restoration on success and failures immediately
before/after drawing. Frame-separated failure cases respect GPU ring reuse.
`portal-view.png` must contain at least 10,000 marker pixels inside the fixture's
opening bounds and at most 100 outside. Removing the portal must leave at most
100 marker pixels in `portal-removed.png`. Require the positive portal marker,
`portalView=true` in `world-report.txt`, and `portal-view-report.txt` under
`build/client-world-smoke/output/`. Inspect both frames; a passing build alone is
not portal-rendering evidence. All worlds/captures/classes remain in ignored
build output; verification sources are excluded from published JARs.

This path supports one translation-only, unscaled rectangle in
normal mode. It consumes destination extraction/drawing before outer extraction,
uses an independent feature dispatcher/staged buffers and target, and composites
through portal geometry with reversed-Z depth. This avoids needing recursive
stencil operations. Add `-Pclient_same_dimension_smoke` to check a view into the
same world using its own renderer/extractor/state and chunk-update buffers. The
fixture changes an already compiled magenta wall to cyan through ordinary server
updates, checks full geometry invalidation and (with `-Pclient_reload_smoke`) real
reload, and verifies removal and disconnect disposal. Require
`sameDimensionView=true`, `same-dimension-view-report.txt`, and the fresh
`same-dimension-{view,updated,invalidated,removed}.png` frames. Inspect the images;
the invalidated frame includes resource reload only when that flag is enabled.
Per-view chunk arrivals/emptiness and dirty/full invalidations are forwarded
independently; outputs are still consumed sequentially before outer extraction.
Rotations, camera-plane intersections,
recursion, translucent foreground composition, other skyboxes and optional
renderers/backends remain separate work. API signatures were checked in generated
26.2 sources (`genSources`) and the official
[Fabric 26.2 rendering guide](https://docs.fabricmc.net/develop/rendering/world).


For controlled integrated portal traversal and delayed redirected block lighting,
add `-Pclient_traversal_smoke -Pclient_light_smoke` to the world command. See
[runtime-traversal-light.md](runtime-traversal-light.md) for exact commands,
negative-control RED/GREEN evidence, reports, counts and coverage boundaries.
Both flags can be combined with all variants above. They do not establish remote
multiplayer, dedicated-server world loading, or full-port completion.


For phase-5 cross-world nesting, add `-Pclient_cross_world_nested_smoke` with
`-Pclient_portal_smoke` and the validated guard/offline arguments. Require actual
Overworld -> Nether -> Overworld child composition, cap/removal/reuse images,
`crossWorldNested=true`, `cross-world-nested-report.txt` and both cross-world
composition/cleanup markers. See [runtime-traversal-light.md](runtime-traversal-light.md)
for the sensitivity-control RED and exact scope. The old same-world nested flag
remains enabled independently in the full gate. This does not establish arbitrary
recursion, optional compatibility or full-port completion.

The bounded third-aperture follow-on adds `-Pclient_deeper_smoke`, requiring the
cross-world flag, `thirdAperture=true` and `deeper-portal-report.txt`. The runtime
guide documents its actual composition RED/GREEN and narrower three-aperture scope.


For two disjoint children in one actual parent view, add
`-Pclient_sibling_smoke` with the portal flag and validated guard/config arguments.
Require `siblingComposition=true`, `sibling-composition-report.txt`, the sibling
composition marker, and fresh cap/removal/replacement `siblings-*.png` frames.
See [runtime-traversal-light.md](runtime-traversal-light.md) for the exact bounded
contract and actual-run-directory config assertions. Keep every prior runtime
variant in the final combined gate; full-port completion remains open.

For actual three-depth exception restoration, add
`-Pclient_third_depth_failure_smoke -Pclient_deeper_smoke` with the cross-world and
portal prerequisites and validated guard/config arguments. Require
`thirdDepthFailure=true`, `third-depth-failure-report.txt`, the restoration and
disconnect GPU-cleanup markers, and fresh failure/recovery frames. The runtime
guide documents the real automatic grandchild draw/finalization injection and
its validation-only scope. These observers exist only in `clientSmoke`; the
ordinary required-mixin preflight does not execute this game contract.


For an exception inside actual third-depth extraction, add
`-Pclient_third_depth_extract_smoke` with the deeper/cross-world/portal prerequisites
and validated guard/config arguments. Require `thirdDepthExtract=true`,
`third-depth-extract-report.txt`, extraction restoration and disconnect markers,
and fresh `third-extract-{unwound,recovered}.png`. The runtime guide describes the
internal AFTER-particle injection, exact sentinel propagation, owned-resource
cleanup and fresh automatic recovery. Keep the phase8 after-draw/finalizer flag
separately enabled. These clientSmoke-only mixins are excluded from normal runs,
required-mixin preflight and shipped artifacts. Full-port completion remains open.


For what a player sees first, add `-Pclient_play_smoke=gallery`, `nether` or `cameras` to the
world command (one per run). `gallery` looks at plain, turned, scaled, round and mirror portals,
glass in front of a portal and an open screen. `nether` lights a frame, walks through and
returns. `cameras` checks third person behind a portal, a GUI view, two sky portals whose
order changes, and a side step in front of a portal. Each writes `normal-play-report.txt` and
`play-*.png`; look at the images as well, because the checks sample only a few pixels.

`-Pclient_play_smoke=terrain` measures instead of checking: it times complete frames in a
natural world with zero to five portals and writes `terrain-report.txt` (OpenGL only).
`-Pclient_section_buffers=1` leaves one buffer for building terrain, so that the main view and
the portal views have to wait for each other; `gallery` must still finish.

These run on a real card under Xvfb as well. Vulkan needs only the game argument
`--graphicsBackend vulkan` and a driver that matches the loaded kernel module. OpenGL needs
VirtualGL's EGL back end (`VGL_DISPLAY=egl`) and, on NVIDIA, `__GL_THREADED_OPTIMIZATIONS=0`;
otherwise VirtualGL often fails while the game closes its window.

### Fuse-view regression

Run the following from a fresh isolated test checkout or generated target on a Vulkan-capable
Linux host. The lock serializes desktop game runs across all worktrees. Add
`-Pclient_sodium_smoke` for the Sodium build. Omit `-Pclient_vulkan_smoke` to test OpenGL.

```sh
flock /tmp/immptl-desktop-game.lock xvfb-run -a -s '-screen 0 1280x720x24' \
  ./gradlew --offline -Pclient_smoke -Pclient_vulkan_smoke -Pclient_play_smoke=fuse runClientWorldSmoke
```

Require ten passes in `build/client-world-smoke/output/normal-play-report.txt`, the
integrated world disconnect check, and the five `play-fuse*.png` images. The wall behind
the opening must be blue in front of the virtual wall, green where the virtual wall is
closer, and red through the empty sky view. The nested destination is blue. The global
floor and ceiling show green and magenta markers. Both End captures show a magenta
center. The last two checks locate the off-center lime marker and require it to move
down by more than 25 pixels in the rotating view.

Without launching Minecraft, `./gradlew checkCameraProjection` tests the two clip-depth
conventions and nested projection math. `uv run --no-project --with moderngl python
scripts/check-fuse-shader.py` exercises both shader variants on a standalone EGL context.
