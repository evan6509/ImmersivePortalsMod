# Integrated traversal and delayed-light verification

This is a validation-only continuation of the 26.2 port. Inspection and new
end-to-end checks found the existing production implementation already satisfies
these bounded integrated-connection contracts. No production behavior, version,
dependency, or optional renderer was changed. The RED runs below are deliberate
negative controls, **not evidence of a newly discovered production defect**.

All commands use the canonical checkout on `codex/development`, with:

```sh
export JAVA_HOME=/path/to/jdk-25
export PATH="$JAVA_HOME/bin:$PATH"
```

## Focused checks

```sh
xvfb-run -a -s '-screen 0 1280x720x24' ./gradlew --no-daemon --offline --max-workers=1 \
  -Pclient_smoke -Pclient_traversal_smoke -Pclient_light_smoke runClientWorldSmoke
```

`PortalTraversalSmokeCheck` creates server portals for an Overworld → Nether →
Overworld round trip. Two controlled eye-position samples cross each opening
through `manageTeleportation`; it never calls a force-teleport or dimension-switch
API. The first leg is translation-only; the return leg has a +90° Y rotation.
For both legs, the fixture computes the expected mapped feet position independently
from the portal transform and asserts it on the client and server. It also checks
the rotated client yaw/pitch, actual `TeleportPacket` acceptance, portal callback,
entity membership, and shared renderer/extractor/state/lightmap ownership.

For light coverage, it reads the server's loaded `PlayerWatchRecord` set and picks
an `isBoundary` chunk in each destination dimension, excluding every chunk in the
client-cache snapshot taken before the portal view. It asserts that the selected
chunk was absent and confirms the player is a loaded boundary watcher at mutation
time. After a two-tick quiet baseline, the server applies the deterministic block
change and timestamps it. The observer accepts only a matching-dimension/chunk
`ClientboundLightUpdatePacket` received after that timestamp whose Y-section mask
and copied `DataLayer` payload contain the exact fixture position/value. Nether
block light is 15 at the sea lantern; Overworld skylight changes 15 → 14 beneath
the roof while the player remains in the Nether. The fixture sends no packets
directly. Focused GREEN: **2 crossings, 42 local assertions plus 10 shared owner
assertions**. This still uses controlled movement, not keyboard-driven gameplay,
collision/vehicle coverage, or remote multiplayer.

`RedirectedLightSmokeCheck` places a real sea lantern in an otherwise unvisited
End chunk and waits for server block light 15. It temporarily forces this
**disposable test chunk** to keep the server light source alive, verifies the
lantern and block light before each send, and releases the force ticket in
`finally`. It sends actual redirected `ClientboundLevelChunkWithLightPacket`,
`ClientboundLightUpdatePacket`, and `ClientboundForgetLevelChunkPacket` messages,
one at a time, over the integrated connection. The verification-only mixin holds
each original vanilla runnable at queue insertion for at least two ticks after
redirect scope exit. It then returns it to the real queue and polls it while the
Overworld remains active. The End light must change 0 → 15, 0 → 15, and 15 → 0;
Overworld light and listener ownership must remain unchanged. Before the standalone
update, the test clears only the receiver's test section, so the preceding chunk
packet cannot satisfy that assertion. The removal must leave the light present
until queue release. The three delayed packet paths have **66 assertions**. A
failure-cleanup regression injects a queue-insertion exception and verifies the
captured tasks remain in the harness list until successfully queued. Further probes
cover failure on the second enqueue, a throwing runnable with a later follow-up, a
throwing pre-existing vanilla queue task ahead of a transferred task, the actual
packet-phase finalizer path, and a self-replenishing queue stopped at the 4096-round
cap while preserving the pending-transfer count, then verifies recovery executes
the remaining task with replenishment disabled in `finally`. A dual-failure probe
verifies the exact packet-body exception object remains primary while cleanup failure is suppressed. The report
names these cleanup probes. This is test-harness
protection; these explicit packet sends are not proof of normal watch-distance streaming.

A prior combined run reached the standalone update with no server light-layer
data (empty block-light mask and no payload), while the focused light-only run
passed. Holding the disposable source chunk and checking it before each send
fixed this test-fixture lifecycle issue; no production code change was needed.

The hook and all verification classes/configuration belong exclusively to
`clientSmoke`. Normal runs and published mod/sources JARs must exclude them.
The official Fabric harness creates a disposable flat integrated world under
`build/client-world-smoke/run/saves`, closes it, and returns to the title screen.
No external server, installed instance, user world, or live mod folder is used by
the integrated-client smoke. The separate settings-only dedicated smoke keeps
`eula=false` and creates no world. A separate loopback-only dedicated-world smoke
was performed only after the user's explicit EULA agreement; no player connected,
no region files were saved, and the process shut down cleanly.

Require both new positive run-log markers, the integrated-world cleanup marker,
`portalTraversal=true` and `queuedRedirectedLight=true` in `world-report.txt`, and
these current-run reports under `build/client-world-smoke/output/`:

- `portal-traversal-report.txt`: two crossings; 42 fixture assertions plus 10 shared
  owner assertions; reports fresh boundary chunks, post-mutation packet receipt,
  exact block-light/skylight section indices and payload values.
- `redirected-light-report.txt`: three explicit delayed packet paths; 66 assertions,
  with named partial-transfer, pre-existing-throw, bounded-drain, actual-finalizer,
  and dual-failure probes.

## RED sensitivity controls

The portal and delayed-light contracts passed on existing production code. Two
production-path mutations were then tested separately and restored byte-for-byte.
A third RED cycle exercised the test-only failure-cleanup path; it does not claim a
production defect.

1. In `MixinClientPacketListener.ip_captureLightUpdateWorld`, temporarily replace
   `original.call(world, CapturedContextTask.wrap(world, () -> level, this::ip_setWorld, task));`
   with `original.call(world, task);`. Run the focused command with only
   `-Pclient_smoke -Pclient_light_smoke`. It exits 1 with
   `delayed light phase 0 expected 15 in inactive End, got 0`.
   This control detects missing receiver capture on the chunk-light path;
   standalone update/removal have positive coverage, not independent mutations.
2. In `ClientTeleportationManager.teleportPlayer`, temporarily guard the
   `player.connection.send(ClientPlayNetworking.createServerboundPacket(...))`
   call with `if (false)`. Run the focused command with only
   `-Pclient_smoke -Pclient_traversal_smoke`. It exits 1 with
   `server did not accept the portal TeleportPacket and execute the portal callback`.
   Client-only switching cannot satisfy the server assertion.
3. For the queue-failure sensitivity control, temporarily replace the transfer loop
   in `restoreHeldTasks` with a snapshot-copy followed by `heldTasks.clear()` before
   enqueueing the copies. Run `-Pclient_smoke -Pclient_light_smoke`; it exits 1 with
   `failed queue insertion discarded untransferred vanilla tasks`.
4. Restore the remove-after-success transfer loop. The same focused light command
   passes both injected failure probes: failed requeue retains both untransferred
   tasks for retry, and a throwing runnable is rethrown only after the next queued
   task has been drained. No production source change is involved.
5. For the bounded-drain control, temporarily remove the incomplete-queue `else`
   failure in `RedirectedLightSmokeCheck.restoreHeldTasks`. Run
   `-Pclient_smoke -Pclient_light_smoke`; it exits 1 with
   `replenishing vanilla queue did not fail explicitly at its drain cap`. Restore
   the failure report. The probe disables replenishment and retries cleanup in
   `finally`, so this negative control cannot leave its self-enqueuing task queued.

Initial harness bring-up also caught two 26.2 test API mismatches, an overly broad
Mixin package, and the old cleanup fixture's assumption that a one-way traversal
ends in the Overworld. These were harness failures, not production RED evidence.
The round trip preserves the cleanup precondition.

## Full verification commands

Run sequentially, with the environment above. Check `git status` before building.

```sh
./gradlew --no-daemon --offline --max-workers=1 clean \
  checkServerMixins checkClientMixins checkCameraProjection checkClientChunkTracking \
  checkPortalCollisionGeometry checkNetworkingContexts checkCommandPermissions \
  checkMirrorPipelines checkPortalWandGizmos jar sourcesJar

./gradlew --no-daemon --offline --max-workers=1 -I scripts/server-init-smoke.gradle runServer

xvfb-run -a -s '-screen 0 1280x720x24' ./gradlew --no-daemon --offline --max-workers=1 \
  -Pclient_smoke -Pclient_portal_smoke -Pclient_reload_smoke \
  -Pclient_render_scope_smoke -Pclient_teleport_smoke -Ppr_repair_smoke \
  -Pclient_traversal_smoke -Pclient_light_smoke runClientWorldSmoke

./gradlew --no-daemon --offline --max-workers=1 build -x test

git diff --check
```

The server command must positively report initialized settings and leave
`build/server-init-smoke/run/eula.txt` false; it does not load a dedicated world.
Inspect current-run frames and both `immersive-portals-6.0.7.jar` and
`immersive-portals-6.0.7-sources.jar`, including absence of verification classes
and `immptl_client_smoke.mixins.json`. Follow the mandatory status/diff/history
inspection and commit policy after the successful build. Do not push this
intermediate checkpoint; publish only to `codex/development` after all remaining
milestones, review and final verification are complete.

Remaining: a separate client connection to an isolated dedicated server (the prior
EULA-authorized loopback world smoke had no player), ordinary
movement/vehicles and block-entity/entity data synchronization during portal
traversal, nested/same-dimension/rotated/scaled views, transparency/split
entities/mirrors, lifecycle/GUI work, optional renderers and Vulkan. The integrated
evidence does not establish full-port completion.


## October 25, 2026 prior full-checkpoint results

The five command groups below passed on the prior test-only snapshot, before the
boundary light-packet observer was added. They remain historical evidence; the
new observer and boundary fixtures still need the clean full-build/mixin/JAR gate
before this revision can be considered verified.

| Check | Result |
| --- | --- |
| Required server/client mixins | 66/66 and 117/117 |
| Projection / chunk tracking | 338 / 32 assertions |
| Collision / networking / permissions | 33,849 / 4,146 / 146 assertions |
| Mirror / gizmos | 8 / 5 cases |
| New traversal / light | 2 crossings, 20 + 10 owner assertions / 3 paths, 27 assertions |
| Combined runtime | PR repairs (22 portal state assertions), reload (15 harness ticks), scope recovery, forced corrections, initial attachments, portal GPU view/removal, new slice and cleanup passed |
| GPU portal marker | 90,662 inside; 0 outside; 0 after removal |
| Dedicated settings | Positive initialized-settings message, `eula=false`; no world |
| Mod / sources JAR | 824 / 649 entries; 0 verification entries each |
| Whitespace | `git diff --check` passed |

## Current boundary-packet test-only revision

The focused traversal smoke and a combined teleport + traversal + explicit
redirected-light smoke passed with the test-only
`ObservePortalLightPacketMixin` and `PortalWatchLightPacketObserver`:

```sh
xvfb-run -a -s '-screen 0 1280x720x24' ./gradlew --no-daemon --offline --max-workers=1 -Pclient_smoke -Pclient_traversal_smoke runClientWorldSmoke

xvfb-run -a -s '-screen 0 1280x720x24' ./gradlew --no-daemon --offline --max-workers=1 -Pclient_smoke -Pclient_teleport_smoke -Pclient_traversal_smoke -Pclient_light_smoke runClientWorldSmoke
```

Both produced `BUILD SUCCESSFUL`; the prior combined run completed in 36s. After
adding partial-transfer and dual-failure checks, focused light smoke passed in 27s
and the expanded combined integrated run passed in 50s. The additional regression
for a throwing pre-existing vanilla queue task went RED against the earlier drain
budget, then the accessor-based drain fix passed focused light smoke in 28s with 57
assertions. A self-replenishing queue test now confirms the 4096-round cap reports
remaining work without clearing the transfer sentinel. Its `finally` disables further
replenishment, recovery executes the remaining queued task, and the test asserts the
execution counter advances. The focused smoke now passes with 66 assertions; the
latest full combined run passed in 48s and logged the queued-light,
portal-traversal, forced-dimension, renderer-scope, and world-cleanup markers before
closing the integrated world. `portal-traversal-report.txt` records **42 fixture
assertions plus shared owner checks**, fresh boundary chunks in both dimensions,
post-mutation packet receipts, Nether block-light section **12 / payload 15**, and
Overworld skylight section **13 / payload 14**, matching server change 15 → 14.
`redirected-light-report.txt` records **3 explicit paths / 66 assertions** and names
the partial-transfer, pre-existing-throw, bounded-drain, actual-finalizer, and
dual-failure probes.
Non-fatal profile/Realms 401s and an integrated-server tick-behind warning remain in
the log. No production source was changed. The accessor-based revision then passed
the fresh clean verifier: mixins 66/66 server and 117/117 client; projection 338,
chunk tracking 32, collision 33,849, networking 4,146, permissions 146, mirror 8
and gizmo 5. Dedicated settings initialization kept `eula=false` and created no world.
Final build and `git diff --check` passed. The mod/sources JARs (824/649 entries,
SHA-256 `790ee4dd311a0456fbcac861061092dd35e4aa71baa819311f4f3e519e1043d6` /
`1894676cce8a1480c777f6840fe5105c7187873b7ebdd0b9ded99b09920e9725`) contained no
verification harness. The fresh independent source review passed with no findings.
The full port remains unfinished; see `PORTING_STATUS.md` for remaining milestones.

The prior full-checkpoint screenshot review inspected `portal-view.png`,
`portal-removed.png`, `client-forced-nether.png`,
`client-forced-overworld-return.png`, `client-world.png` and
`client-world-return-title.png`. The permission-denial text visible in some
frames belongs to the explicit non-operator admin/owner rejection checks.

Raw logs (including both negative controls and the pre-negative passing baseline)
are copied under ignored `build/runtime-slice-evidence/`; the current reports and
GPU captures remain under `build/client-world-smoke/output/`. Historical and
bring-up logs are evidence only, not additional passing test counts. The full
port remains unfinished; see `PORTING_STATUS.md` for remaining milestones.
