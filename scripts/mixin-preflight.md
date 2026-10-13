# Required mixin application checks

The user is playing Minecraft and has prohibited additional instances. Use the
standalone checks below; defer all game-launch commands until that constraint is lifted.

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
visibility/skylight/shape. Follow-up checks cover moderator/gamemaster wand access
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
destination GPU frames. The attachment is set once on an unvisited Nether chunk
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
checks destination owner installation, perturbs scoped state and throws before
invoking the rendering runnable. Both nested levels must restore their entry
state, including fog, particle and dispatcher owners. Normal main-world drawing
and disconnect follow. Require `ImmPtl secondary render scope restoration smoke
passed`, its cleanup marker and `secondary-render-scope-report.txt`. This proves
owner restoration only; no nested extraction or portal draw is performed. Reload,
render-scope and teleport flags can be combined in one isolated world run.
