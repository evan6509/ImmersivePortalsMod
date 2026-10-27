# Integrated traversal and delayed-light verification

Phase20 adds `-I scripts/camera-plane-smoke.gradle -Pclient_camera_plane_smoke`
with the existing client/portal flags and mandatory guard/config preflight. Require
`camera-plane-report.txt`, native `camera-plane-{opening,removed}.png`, and both
clipping/disconnect markers. One server-created translation-only rectangle has two
positive and two negative homogeneous w values. An independent ray/rectangle oracle
derives the visible and behind-camera pixel masks before capture; a separate polygon
recount verifies the native images. Require >=10,000 inside cyan, <=100 cyan outside,
behind or after removal, >=10,000 outside magenta and >=1,000 behind magenta.
The fixture uses depth/render budget1, ordinary portal watches and real destination
extraction/drawing/composition. It restores the earlier forced-switch emerald marker
after temporarily removing that classifier-conflicting foreground block.
`checkPortalOpeningClipping` in the same init verifies both device depth ranges.
The Phase20 report records true RED, fixture failures, focused/full GREEN and audits.
Keep all23 accepted variants through Phase17 independently enabled; exclude the
blocked Phase18 resize flag. Phase19 remains source-only. The preserved Phase18
tracker draft is unchanged. Broader clipping/transforms/visibility and the full port
remain open; this proves one controlled OpenGL camera-plane crossing.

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

The phase12 variant adds `-Pclient_chunk_event_smoke` with
`-Pclient_cross_world_nested_smoke -Pclient_portal_smoke -Pclient_smoke` and the
validated guard/config arguments below. Require `chunkEventReplay=true`,
`chunk-event-replay-report.txt`, replay/disconnect markers and native
`chunk-event-*.png` captures. Keep every earlier variant in the serial full gate.
One ordinary server block update changes (33,201,13), section (2,12,0), from blue
to cyan. Observers correlate the real broadcast/receipt, loaded watch, destination
ClientLevel, live UUID/depth chain and actual extraction claim. A unique throw
follows its real `SectionDirtyState.setNotDirty`, before child extraction returns
or draws. The same owner must replay that rebuild in the next automatic extraction
without another update, invalidation, reload, cleanup or direct extraction call.
Vanilla compiles/uploads terrain after drawing; with ordinary priority NONE the
full run first displays its 806 cyan pixels in recovery frame 3. Failure/removal
show zero. Production RED had zero even after 80 ticks because the dirty request
was lost; extraction exceptions now re-dirty claimed sections with their original
player-change priority. The receiving world is Overworld and its child renderer
is independent at depth 2. This does not newly prove an inactive-Nether packet
receiver or failure replay for chunk arrival/removal/emptiness sets. Full guarded
gates and exact commands are in the separate phase12 report. The full port remains
incomplete; phase10's synchronous same-owner blocker is unchanged.

The phase11 particle variant adds `-Pclient_cross_world_particle_smoke` with
`-Pclient_portal_smoke -Pclient_smoke` and the same mandatory guard/config arguments.
Require `crossWorldParticles=true`, `cross-world-particles-report.txt`, the nonempty
particle isolation marker and the particle owner/GPU disconnect-cleanup marker.
Retain every earlier flag in the serial full gate. Server level event 2008 travels
through ordinary loaded portal watches and creates exactly one fixed-position
explosion quad per event, one in the Nether parent and two in the Overworld child.
Provider objects must first enter actual engine groups through normal ticking;
creation alone is not extraction readiness. Test observers then check the actual
two-depth extraction, attached group contents, submission, parent retention and
automatic drawing/composition. Two generations require fresh particle objects,
reused view/target identities, natural expiration and no stale pixels. Native
`particles-{1,2}-*.png` captures require identical parent bytes around child drawing
and exact child-texture pixels in both the composed parent and game aperture.
Baseline/expired game screenshots distinguish those pixels from diagnostic terrain.
Counts and positions are fixed; vanilla brightness and 6..9-tick lifetimes vary.
This is validation-only on unchanged production. The first queue-readiness failure
is preserved and is not claimed as a renderer RED. The phase11 report records full
gate results and limits. Direct `ServerLevel.sendParticles` does not address remote
portal watches; this check covers the supported world-event path, ordinary opaque
quads and two translation-only views, not all particle networking, special groups,
entity projection, general transparency or full-port completion.

The original traversal/light continuation below was validation-only. The current
phase-4 renderer checkpoint is described at the end of this guide. All historical
game invocations below require the current network guard arguments; do not run
an unguarded Minecraft JVM, including settings-only initialization.

This was a validation-only continuation of the 26.2 port. Inspection and new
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
Overworld round trip. The first crossing is made while riding a disposable oak boat;
the rotated (+90° Y) return is on foot. Both use held forward Fabric `TestInput` and
actual game ticks—no client-player relocation or direct teleport-manager call causes
either crossing. The harness observes +Z progress samples in the source dimension
before accepting destination arrival. It independently computes the mapped feet
position, checks client/server yaw and pitch, actual `TeleportPacket` acceptance and
portal callback, player/vehicle entity membership and ownership, and server/client
passenger transfer with stable boat UUID/entity ID. Cleanup attempts boat dismount,
fixture-only removal, source-water restoration, portal removal, and verification as
independent stages. Setup rollback restores the original destination floor; successful
final fixture cleanup deliberately retains destination footing for the following leg
in the disposable world. Server failures are collected until all client checks have
been independently attempted: passenger dismount, vehicle absence in both worlds,
and portal absence in both worlds. A pre-existing test failure remains primary,
with cleanup failures suppressed. A mode observer filters by the active fixture
portal UUID; it
records `tickPortalTeleports=0`, `renderPortalTeleports=1` for each current crossing,
which does not claim tick-phase teleport processing. Latest verified focused GREEN:
**65 fixture assertions plus shared active-owner checks** (`mapped-feet-focused-green.log`
under `build/runtime-slice-evidence/continuation-20261026/`). Feet captured at entry
and return of the actual teleport call must match an independent translation/+90-degree
Y transform exactly. This replaces a fixed initial-height estimate invalidated when
the boat settles before crossing; later client/server proximity checks remain. This is an integrated
singleplayer connection, not a
remote multiplayer test.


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

## Portal-watch block-entity and entity-data updates

Add `-Pclient_watch_data_smoke` to the traversal command (requires
`-Pclient_traversal_smoke`). `PortalWatchDataSmokeCheck` places a real oak sign
and armor stand in the loaded portal-watched Nether destination. It establishes
baseline sign text and entity name on the inactive client world **before** arming
packet observation. Ordinary server `SignBlockEntity.updateText` and
`Entity.setCustomName` mutations then carry a fresh nonce through vanilla
`ClientboundBlockEntityDataPacket` and `ClientboundSetEntityDataPacket` tracking.
The harness constructs/sends no packets for this slice. A sign is used because
its text has a native block-entity update packet; chest inventory synchronization
has separate container/menu semantics and is not claimed.

The **22 assertions** check the loaded ImmPtl watch record, matching packet
payloads, physical player remaining in the Overworld at both packet handlers,
inactive-world state convergence, source-world isolation, and retention of the
same received sign/entity objects through the real held-input boat crossing.
Server entity removal and block restoration, and the two independent client
cleanup waits, complete before the report is written. Fresh evidence is
`portal-watch-data-report.txt` and `portal-watch-data-after-crossing.png`; the
image shows the matching sign text and armor-stand name after arrival, not a
through-portal entity rendering test. Current focused GREEN: `watch-data-green.log`
under `build/runtime-slice-evidence/continuation-20261026/`.

Two independent receiver sensitivity controls require nonzero exit and the named
assertion; both run through actual vanilla packet handling:

```sh
xvfb-run -a -s '-screen 0 1280x720x24' ./gradlew --no-daemon --offline --max-workers=1 \
  -Pclient_smoke -Pclient_traversal_smoke -Pclient_watch_data_smoke \
  -Pclient_drop_watch_block_entity runClientWorldSmoke

xvfb-run -a -s '-screen 0 1280x720x24' ./gradlew --no-daemon --offline --max-workers=1 \
  -Pclient_smoke -Pclient_traversal_smoke -Pclient_watch_data_smoke \
  -Pclient_drop_watch_entity_data runClientWorldSmoke
```

Require respectively `no post-mutation vanilla block-entity packet reached the
inactive portal-watch sign` and `no post-mutation vanilla entity-data packet reached
the inactive portal-watch armor stand`. Restore by omitting the drop flag; no
production source mutation is involved. Each control failed at its intended
assertion without suppressed cleanup failures. These are sensitivity controls,
not newly discovered production defects. The integrated contract already passes
against existing production code; remote multiplayer remains untested.

Require both new positive run-log markers, the integrated-world cleanup marker,
`portalTraversal=true` and `queuedRedirectedLight=true` in `world-report.txt`, and
these current-run reports under `build/client-world-smoke/output/`:

- `portal-traversal-report.txt`: two crossings; latest verified focused run has
  65 fixture assertions plus shared active-owner checks; reports fresh boundary
  chunks, post-mutation packet receipt,
  exact block-light/skylight section indices and payload values.
- `redirected-light-report.txt`: three explicit delayed packet paths; 66 assertions,
  with named partial-transfer, pre-existing-throw, bounded-drain, actual-finalizer,
  and dual-failure probes.

When watch data is enabled, also require `portalWatchData=true`, its positive
run-log marker and `portal-watch-data-report.txt` with 22 assertions. The latest
full combined run (`final-gate-3.log`) passes all three paths: traversal 65,
delayed light 66 and watch data 22. The watch-data cleanup-failure control also
confirms its own fixture cleanup and all 5/5 traversal client checks before the
intended server sentinel (`watch-data-cleanup-control.log`).

## RED sensitivity controls

The portal/packet contracts were exercised in the integrated test. Two production-path
negative controls were separately applied and restored byte-for-byte. Queue failure,
bounded cleanup and no-input controls below exercise only the verification harness;
they do not claim a newly discovered production defect.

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
6. For the movement assertion, temporarily replace the held `keyUp` input with a
   `releaseKey(keyUp)` no-input control. The focused traversal run exits 1 at
   `held forward input did not advance the player in source dimension`. The leg's
   `finally` cleanup completes without a suppressed failure; restoring `holdKey`
   returns the traversal smoke to GREEN (59 assertions in that historical run).
   This tests source-side motion,
   not whether portal teleport processing runs in the client tick hook.
7. For the cleanup-collector RED control, temporarily short-circuit `attempt` after
   its first recorded failure. The focused run exits 1 at
   `cleanup failure collector skipped a later rollback stage`. Restore the collector;
   the in-harness three-assertion probe then passes.
8. For setup rollback, temporarily fail after portal and destination-floor setup, then
   inject a vehicle-cleanup-stage error. The run exits at the injected primary setup
   assertion; the cleanup-stage error is suppressed, with no later floor or portal
   absence assertion failures. Restore both injections before green verification.
9. For final fixture cleanup, inject a portal-cleanup-stage failure after discarding
   the source/destination portals. The run exits with the sentinel, while vehicle,
   water, and portal-absence checks complete without additional cleanup failures.
10. For boat-spawn rollback, inject a failure after mounting and a second failure at
    the dismount stage. The run exits with the original setup failure primary and the
    dismount failure suppressed; fixture-boat absence and source-water restoration
    checks still pass. All four cleanup RED controls were removed before the focused
    green and five-step full gate; no Minecraft process remained afterward.
11. The retained finalizer control requires no source mutation. Run:

    ```sh
    xvfb-run -a -s '-screen 0 1280x720x24' ./gradlew --no-daemon --offline --max-workers=1 \
      -Pclient_smoke -Pclient_traversal_smoke -Pclient_cleanup_failure_control runClientWorldSmoke
    ```

    This verification-only flag records `negative control: injected server cleanup
    failure` after real server cleanup on the boat leg. Require both the expected
    nonzero exit with that sentinel and `negative control client cleanup completed
    5/5` before the exception. A failure exit alone does not pass the control. Remove
    only `-Pclient_cleanup_failure_control` and rerun for GREEN. The earlier temporary
    injection produced both required markers in
    `<local-verification>/client-checks-after-server-cleanup-failure-red-20261026.log`;
    the restored focused run passed 61 fixture assertions plus shared active-owner
    checks. The retained flag is now runtime-verified in the authorized local session:
    `authorized-cleanup-control.log` records 5/5 and only the sentinel, exit 1. This control
    exercises the actual finalizer, beyond the collector's small self-test.

Initial harness bring-up also caught two 26.2 test API mismatches, an overly broad
Mixin package, and the old cleanup fixture's assumption that a one-way traversal
ends in the Overworld. These were harness failures, not production RED evidence.
The round trip preserves the cleanup precondition.

## Full verification commands

Run sequentially, with the environment above. Check `git status` before building.

```sh
./gradlew --no-daemon --offline --max-workers=1 -I scripts/preserve-smoke-output.gradle clean \
  checkServerMixins checkClientMixins checkCameraProjection checkClientChunkTracking \
  checkPortalCollisionGeometry checkNetworkingContexts checkCommandPermissions \
  checkMirrorPipelines checkPortalWandGizmos jar sourcesJar

./gradlew --no-daemon --offline --max-workers=1 -I scripts/server-init-smoke.gradle \
  -I scripts/smoke-network.gradle -Psmoke_network_guard="$IMMPTL_SMOKE_GUARD" \
  -Psmoke_network_denials="$PWD/build/runtime-slice-evidence/continuation-20261026/settings-denials.log" runServer

xvfb-run -a -s '-screen 0 1280x720x24' ./gradlew --no-daemon --offline --max-workers=1 \
  -Pclient_smoke -Pclient_portal_smoke -Pclient_reload_smoke \
  -Pclient_same_dimension_smoke -Pclient_nested_owner_smoke \
  -Pclient_render_scope_smoke -Pclient_teleport_smoke -Ppr_repair_smoke \
  -Pclient_traversal_smoke -Pclient_light_smoke -Pclient_watch_data_smoke runClientWorldSmoke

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

The same-dimension flag is required for the retained-view renderer slice. Require
`sameDimensionView=true` in the current `world-report.txt`, the positive
`ImmPtl same-dimension view smoke passed` and GPU cleanup markers, and the fresh
`same-dimension-view-report.txt`. The fixture checks magenta inside the opening,
ordinary server updates changing it to cyan, full geometry invalidation and real
resource reload retaining cyan, removal clearing both colors, and restoration of
25 entry state values after success and failures before/after drawing. See
`mixin-preflight.md` for the bounded rendering scope. Older combined runs without
this flag do not verify same-dimension rendering.

Remaining: a separately authorized client connection to an isolated dedicated server,
broader container/entity cases beyond the bounded sign/armor-stand contract, nested/
rotated/scaled views, transparency/split entities/mirrors, lifecycle/GUI work, optional
renderers and Vulkan. The integrated input/vehicle evidence does not establish remote
multiplayer or full-port completion.


## October 26, 2026 historical full gate before the client-check refactor

Before the final client-check refactor, all five verification commands passed:
clean preflights/JAR packaging (26s),
settings-only dedicated startup (11s), full integrated smoke (49s), `build -x test`
(5s), and `git diff --check`. A targeted post-run check found no Minecraft process
or game-port listener. The settings-only run left `eula=false` and created no world;
its missing `server.properties` diagnostic was recoverable. A separate remote-client
JVM was not started because that needs scoped authorization beyond the earlier
EULA-approved loopback world startup smoke. Full log:
`<local-verification>/final-five-step-gate-after-cleanup-fixtures-20261026.log`.

| Check | Historical result |
| --- | --- |
| Required server/client mixins | 66/66 and 117/117 applied |
| Projection / chunk tracking | 338 / 32 assertions |
| Collision / networking / permissions | 33,849 / 4,146 / 146 assertions |
| Mirror / gizmos | 8 / 5 cases |
| Traversal | 2 held-input crossings, 59 fixture assertions plus shared owner checks |
| Redirected light | 3 packet paths, 66 assertions and named cleanup probes |
| Portal GPU fixture | 90,662 magenta pixels inside; 0 outside; 0 after removal |
| Mod / sources JAR | 824 / 649 entries; no verification harness files |
| Whitespace | `git diff --check` passed |

That historical `portal-traversal-report.txt` verified source-dimension +Z progress samples before
arrival, actual `TeleportPacket` acceptance and portal callback, mapped client/server
position and orientation, player ownership, and an oak-boat passenger transfer with
stable server/client vehicle UUID `74c6b381-255e-4ba4-86c5-0e0b6ed1ff44` and entity ID
27. The fixture portal UUIDs are `0e59c4e4-2768-4818-98d0-de7ba732e2bd` (boat leg)
and `ed9c07f9-18d1-427a-8d73-3458c1512247` (rotated return); the observer filters
teleport calls by those UUIDs. The first crossing took 19 ticks (16 source-progress
samples); the return took 11 ticks (9 source-progress samples). Both recorded
`tickPortalTeleports=0`, `renderPortalTeleports=1`: input movement advanced on actual
ticks, while the teleport call was observed in render mode. Tick-phase teleport
processing is not claimed.

Setup rollback, boat-spawn rollback, and success/failure fixture cleanup now run
independent boat/passenger, portal, floor and water cleanup/verification stages. The
collector self-test checks continuation plus primary/suppressed error ordering. Its
short-circuit RED control failed at `cleanup failure collector skipped a later rollback
stage`. Additional controlled failure-path RED runs after setup/floor creation, during
final fixture cleanup, and after boat mounting confirmed later cleanup stages still
ran; each original injected error was reported and no later floor/portal/boat/water
verification failure appeared. The no-input control also failed at the source-progress
assertion. All negative code was restored before the focused traversal GREEN run
(`BUILD SUCCESSFUL in 33s`, 59 assertions) and the five-step full gate.

`redirected-light-report.txt` records three delayed packet paths / 66 assertions. It
observes a fresh Nether block-light boundary packet (section 12, value 15) and an
Overworld skylight boundary packet after the server changed 15 → 14 (section 13,
value 14). Queue cleanup probes include partial transfer, pre-existing queue failure,
bounded replenish cap, finalizer path, and dual-failure preservation. The full integrated
run passed reload, render-scope, forced-dimension, PR-repair, portal-view, traversal,
redirected-light and cleanup markers in `world-report.txt`.

The audited `immersive-portals-6.0.7.jar` is 2,868,088 bytes, 824 entries, SHA-256
`790ee4dd311a0456fbcac861061092dd35e4aa71baa819311f4f3e519e1043d6`; the
1,067,496-byte sources JAR has 649 entries, SHA-256
`1894676cce8a1480c777f6840fe5105c7187873b7ebdd0b9ded99b09920e9725`. Neither
contains verification classes or `immptl_client_smoke.mixins.json`. Non-fatal
ThreadDeath/JOML `Unsafe` deprecation warnings, profile/Realms 401s, and an
integrated-server tick-behind warning appeared; none failed the five build/test steps.
The cleanup diff is awaiting fresh independent source review. Remote-client connection
and block-entity/entity-data updates during a real crossing remain unverified;
renderer/lifecycle/compatibility milestones are still open. The full port remains
unfinished; see `PORTING_STATUS.md`.

Visual inspection of those historical full-gate captures confirms `portal-view.png` shows a
magenta diagnostic destination marker through the aperture, not a normal landscape;
`portal-removed.png` shows that marker gone. `client-forced-nether.png` shows the client
in the Nether, not an active portal. These stills support render/removal and dimension
state checks, but do not visually prove the boat crossing or remote multiplayer.

Raw logs (including both negative controls and the pre-negative passing baseline)
are copied under ignored `build/runtime-slice-evidence/`; the current reports and
GPU captures remain under `build/client-world-smoke/output/`. Historical and
bring-up logs are evidence only, not additional passing test counts. The full
port remains unfinished; see `PORTING_STATUS.md` for remaining milestones.

## Continuation verification blocker — October 26, 2026

The source already contained the client-check ordering fix. It is retained, and the
negative control above is now selectable without editing source. The latest verified
focused result remains **61 fixture assertions plus shared active-owner checks**.
The complete gate above must be rerun after the retained control/docs changes.
No fresh runtime GREEN or screenshots are claimed in this continuation.

The initial focused command failed before launch because the default Gradle wrapper
lock is on a read-only filesystem. A retry with the cached wrapper copied into a
writable project-local `GRADLE_USER_HOME` failed before project configuration with
`Could not create service of type FileLockContentionHandler` / `Could not determine
a usable wildcard IP for this machine`. Direct loopback and Unix socket bind probes
both returned `Operation not permitted`. This is an execution-environment blocker,
not a test assertion failure. The earlier full-gate log, JARs and captures remain
historical evidence. Remote-client execution remains unauthorized. No next runtime
slice should be marked complete until its real integrated tests can run.

All four Gradle gate commands and the retained failure control were attempted;
each exited 1 before project configuration with the environment error above.
`git diff --check` passed. Direct Java 25 compilation of the changed smoke sources
and the existing static checks passed. Direct execution passed the collector's
3-assertion self-test, projection 338, chunk tracking 32, collision 33,849,
networking 4,146 and permissions 146 assertions, plus mirror 8 and gizmo 5 cases.
The fallback classpath uses existing compiled production classes; this does not
replace a clean build, required mixin application, or integrated finalizer test.
Exact commands/classpath and outputs are saved with the continuation logs. The
first direct static compilation omitted ASM from that manual classpath; adding
the exact dependencies from Fabric Loader 0.19.3's `fabric-installer.json` resolved
it. The initial dependency error is retained in `direct-checks-compile-before-asm.log`.

Continuation logs and the fallback report are under the ignored
`build/runtime-slice-evidence/continuation-20261026/` directory.
The report is `codex-port-continuation-report-20261026.md`; writing its requested
sibling-directory destination failed with `Read-only file system` under this
session's filesystem profile. No escalation is available.

## Separate JVM loopback networking — October 26, 2026

Run sequentially; never run clean/build while either game JVM is live:

```sh
python3 scripts/run-loopback-smoke.py
python3 scripts/run-loopback-smoke.py --drop-update
```

The first command must exit 0. The second is a sensitivity control: require exit 1,
`loopback inactive portal-watch mutation did not arrive` in its new `client.log`,
`cleanupErrors=[]`, no Java/Xvfb process or listener in `cleanup.json`, and server
`lost connection: Disconnected`. Each new output is under
`build/client-loopback-smoke/<UTC>/`; no output/world/EULA is reused or deleted.
Only that directory gets the user's disposable-run `eula=true`. The server is
explicitly bound to `127.0.0.1` on an unused port at least 49152, with online mode,
query, RCON, management and transfers disabled. The offline test name is
`LoopbackSmoke`. The Python driver owns both process groups in `finally`.

The client requires actual TCP (not a memory channel), PLAY, player chunks, mod
login ownership, different live JVM PIDs and matching server/client UUIDs. Its 20
assertions also verify a normal server block mutation in an inactive portal-watched
Nether, source isolation, actual input progress, on-foot crossing, same connected
player/listener, server portal packet acceptance and cleanup. The independent
`scripts/check-loopback-evidence.py <run-directory>` adds 14 evidence assertions,
including syscall/listener/PID records and **orderly** server disconnect (timeout
is a failure). This is one separate offline player, not two simultaneous players,
boat/rotated-return or sign/entity/menu delivery over TCP.

Minecraft uses `--offlineDeveloperMode`. The disposable configs disable the mod's
optional metadata fetch; server-only Authlib and client-only address-check mixins
avoid external keys/blocklists. The address substitute accepts only the exact
`127.0.0.1:<test-port>` endpoint. Published artifacts must exclude both test mods,
all `org/immersiveportals/{verification,loopback}` classes and their mixin configs.
A libc guard rejects external names/addresses, native Netty transport is disabled,
and `strace` preserves actual game socket calls. A guard denial aborts the run.
The initial missing-connection RED preceded that protection and accidentally fetched
an external metadata URL (HTTP 404); it is preserved as a boundary breach, not an
offline pass. Later blocked attempts and an invalidated overlapping-clean run are
also retained in the detailed phase-3 report.

For the combined integrated gate, keep the earlier flags and additionally apply
`-I scripts/smoke-network.gradle -Psmoke_network_guard=<absolute guard.so from a
completed loopback run> -Psmoke_network_denials=<new absolute evidence log path>`.
This installs the same guard only in the game JVM, leaving Gradle's local IPC alone.
Use `-I scripts/preserve-smoke-output.gradle clean` for the static clean gate: it
cleans generated code/artifacts while preserving historical smoke worlds, all EULA
files and evidence. It refuses clean during a recorded live smoke launcher.

The verified network slice does not complete the renderer port. Next is active-depth
ownership and actual nested drawing in `PORTING_STATUS.md`'s documented order.

## Two active view depths after parent drawing

Add `-Pclient_nested_owner_smoke` with `-Pclient_same_dimension_smoke` to the current
combined command and keep the network guard. Require `nestedPostDrawOwners=true`
in `world-report.txt`, `ImmPtl nested post-draw owner smoke passed`,
`ImmPtl nested post-draw cleanup passed` and `nested-post-draw-report.txt`.

The server creates a second same-world portal at the parent's virtual destination
and a blue wall at a different destination. Twenty warm-up nested draws precede
success/before-child-draw-failure/after-child-draw-failure cases. The parent is drawn
first; pending parent extraction must reject child entry before allocation. Each
entry snapshot checks 25 owner values. Actual child drawing occurs while a parent
feature prepared frame stays open on its separate dispatcher. That held frame is
empty; the actual parent submissions were already consumed. Three current-run
native GPU callbacks write `nested-parent-before.png`, `nested-child.png` and
`nested-parent-after.png`; the two parent PNGs must be byte-identical, and the child
must contain at least 10,000 blue diagnostic-wall pixels. The test restores its
manual-draw predicate before ordinary aperture/reload/removal checks.

A preserved RED checks shared per-view lightmaps; another checks reuse of parent
renderer/extractor/state/target. A temporary removal of the pending-parent guard
fails at `pending parent extraction accepted a child view`; restore it byte-for-byte
before GREEN. Captures and source hashes are in the phase-3 nested report. Cleanup
requires detached extractors/terrain and destroyed target, color/depth/lightmap
texture views plus textures at both depths, while retaining the main target/lightmap.

This verifies actual nested **offscreen post-draw** work at two same-world depths.
It does not show a child portal composited into a parent aperture, independent
pending extracted output, arbitrary depth, or cross-world nested rendering. Those
remain next in `PORTING_STATUS.md`; the full port remains incomplete.


## Phase 4: pending outputs and actual child-aperture composition

The same `-Pclient_same_dimension_smoke -Pclient_nested_owner_smoke` flags now
require both `nested-post-draw-report.txt` and `nested-composition-report.txt`.
The phase-3 rejection assertion was replaced only after the real particle-alias
RED and pending-parent-rejection RED. The new fixture retains nonempty actual
engine quad data plus five chunk sets while a child extracts/draws/resets. All
parent contents and owners must survive, including named before/after draw failures.
Two actual particle-extraction throws verify parent/child cleanup and subsequent
recovery. One pending extraction per owner is the supported lifetime.

The original three offscreen callbacks still require current-run completion and
parent byte equality. A separate actual game screenshot now must show at least
1,000 blue pixels in the smaller inner opening, with no escaped blue, magenta
parent surround and at least 500 gold pixels in the virtual-parent occluder sample
x[450,510),y[211,270). Depth cap=1, render budget=1 and actual child removal must
clear the aperture to at most 100 blue pixels. Current focused counts are 6,372
and 52/52/52; the residual is crosshair color. Images are
`nested-{aperture,depth-capped,budget-capped,child-removed}.png`. A production-depth
sensitivity control uses a fresh vanilla projection for child geometry and must
fail the aperture assertion; restore source bytes before GREEN.

Use the compiled guard only after validating it with the local socket probe and
its syscall trace. `scripts/smoke-network.gradle` now guards both client JavaExec
and settings-only runServer; integrated/settings default to
`IMMPTL_LOOPBACK_PORT=0` (no IP connects). `-Psmoke_network_port=<port>` is solely
for an explicitly authorized exact IPv4 loopback socket test. The guard must not
be removed on failure. Preserve denied logs and trace `network,process` to separate
game JVM threads from Gradle's local IPC. A denial fails the gate. The optional
metadata flags are disabled in each disposable run config, and offline providers
remain in use. No new dedicated-world/EULA run is part of this slice.

Set `IMMPTL_SMOKE_GUARD` to the validated absolute `.so` path. Every client command
must include (with a fresh evidence denial-log path):

```sh
-I scripts/smoke-network.gradle -Psmoke_network_guard="$IMMPTL_SMOKE_GUARD" \
-Psmoke_network_denials="$PWD/build/runtime-slice-evidence/continuation-20261026/current-denials.log"
```

Run clean/static, guarded settings, guarded Xvfb full integrated flags, build,
whitespace, JAR/source audit, fresh visual inspection and process/listener cleanup
sequentially. The phase-4 report records exact argv/exits/hashes and final counts.
This establishes a bounded two-depth same-world child aperture; deeper/cross-world
nesting, simultaneous siblings, same-owner overlapping pending extraction, failed
extraction chunk-event replay, rotation/scaling/mirrors, camera-plane clipping,
transparency/entities, full fog/lifecycle/GUI/world and optional/backend contracts
remain open. Do not mark the broad nested/lifecycle task or full port complete.


Final phase-4 combined gate passes all ten selected variants, with 66/66 server /
117/117 client mixins and unchanged static/traversal/light/watch assertion totals.
Full capture counts repeat 6,372 nested blue and 52/52/52 controls; the independent
offscreen child remains 77,006 blue, with byte-identical parent before/after frames.
All 19 current captures were reviewed on contact sheets; nested composition and
watch-arrival frames were also opened at full size. Artifact leaks are zero,
settings EULA remains unchanged/false, and final Java/Xvfb/listener checks are empty.
The full port and broad nested/lifecycle milestone remain incomplete at this local,
unpushed capacity checkpoint. Exact commands, exits, artifact/report hashes and
remaining milestones are in `phase4-nested-report-20261026.md` under the evidence folder.


## Phase 5: bounded cross-world child composition

Add `-Pclient_cross_world_nested_smoke -Pclient_portal_smoke` to the guarded
integrated command. Retain every old variant in the full gate. Require
`crossWorldNested=true`, `cross-world-nested-report.txt`, the positive cross-world
composition and GPU-cleanup markers, and fresh `cross-world-*.png` captures.

The root is Overworld -> Nether and its real, watch-delivered child is Nether ->
Overworld. The player/listener remain in the physical Overworld. Tests use actual
composited game frames, with a magenta surround and Nether gold occluder. Depth/
budget/removal controls clear blue; depth re-enable restores it; replacing the
child with a Nether destination reuses the same depth for cyan with no stale blue.
Independent offscreen parent/child captures additionally check GPU output isolation;
those captures alone are not the composition proof. Six pending/post-draw cases
check exact 25-value restoration and retained parent outputs. Special/nonempty
cross-world particles and broader fog/entity behavior are not established.

Existing production code passes this path. The RED is an explicitly temporary
control that omits child `drawOpening()` only when destination dimension differs
from source, yielding `cross-world child aperture missing from actual parent image:
blue=12`. Production is restored byte for byte before GREEN; no defect/fix is
invented. New harness code remains solely in `clientSmoke`, excluded from both JARs.
The phase-5 report records precise commands/exits, hashes, images and limits. All
network safeguards above apply unchanged; separate-client/dedicated-world/EULA
runs are not authorized for this phase. Full-port milestones remain open.


The follow-on `-Pclient_deeper_smoke` requires the cross-world flag and adds one
third same-world aperture inside that child. Require `thirdAperture=true`,
`deeper-portal-report.txt`, the third-aperture marker and fresh
`deeper-{aperture,depth-capped,budget-capped,restored,removed}.png`. Its temporary
omission control (`if (automaticPath.size() < 2) parent.nextDepth.drawOpening()`)
must fail with `third aperture missing from actual child image: red=0`; restore
production bytes before GREEN. Focused expected counts are 1,136/0/0/1,136/0.
This is three actual translation-only apertures, not arbitrary recursion, sibling
composition or third-depth exception/disposal-failure proof. Keep all existing
flags and the validated guard in the final integrated gate.


## Bounded sibling composition

Add `-Pclient_sibling_smoke` with `-Pclient_portal_smoke` and all validated
network/offline arguments. Require `siblingComposition=true`, the simultaneous
sibling composition marker, `sibling-composition-report.txt` and fresh
`siblings-*.png` images. The server creates two disjoint Nether children with
blue/red Overworld destinations, delivered by ordinary portal watches. Actual
child `drawOpening()` calls must occur within the same parent invocation, and the
real game frame must contain both colors. Facing +Z reverses world X on screen.
Depth cap 1 and budget 1 clear both children; budget 2 retains only the nearer
child. Individual removal, cyan/blue replacements and complete removal check
survivors and stale pixels. Thresholds remain 1,000 visible pixels, at most 100
stale blue/cyan and at most 20 stale red; the cyan classifier excludes the greener
lantern/crosshair. No screenshot painting or manual client-world assignment occurs.

The precise guarded RED was 5,304 blue / 0 red. Removing the first-child stop and
checking the render budget before each candidate gives focused GREEN at 5,304
blue / 5,226 red. The depth target is consumed before sequential sibling reuse.
Retain all twelve prior variants plus siblings in the final full gate. Consult
`phase6-sibling-attempt4-report-20261026.md` for that gate's actual disposition.
This bounded fixture does not complete the broad renderer/full port.

The config writer resolves Loom's actual `runDirectory`. The final provider in
`smoke-network.gradle` requires matching canonical working/run directories and
`config/immersive_portals.json` with both `checkModInfoFromInternet=false` and
`enableUpdateNotification=false`. It records path, flags, SHA-256 and timestamp
immediately before launch, after task preparation. Supply an exact
`-Psmoke_expected_run_directory=<absolute path>` and fresh
`-Psmoke_config_attestation=<absolute evidence path>`. Offline developer/auth mode
alone does not disable metadata. Actively monitor the game denial log and stop
on an unexpected denial; retain every raw trace and fail closed on ambiguous
attribution. The attempt-4 evidence parser matches resumed calls by TID/syscall,
retains terminal records and requires their exact TID exit; regression coverage
includes the preserved attempt-3 wait4 failure and both policy probes.

## Bounded overlapping sibling validation

Add `-Pclient_overlap_smoke` with `-Pclient_portal_smoke -Pclient_smoke` and the
validated guard/offline/config arguments above. Keep every previous variant in
the final integrated gate, including `-Pclient_sibling_smoke`. Require
`overlapComposition=true`, `overlap-composition-report.txt`, the overlapping
sibling marker and seven fresh `overlap-*.png` frames.

`OverlapPortalSmokeCheck` registers the farther child before the nearer child
on the disposable Nether server. Ordinary portal watches deliver the entities
and distinct Overworld concrete walls. The player and connection remain in the
Overworld. Independent projection of the fixture corners through the parent
clipped matrix defines overlap, far-only and near-only regions. Real child
`drawOpening()` calls must occur nearest first within one completed root draw.
The reversed depth pipeline writes near depth before rejecting the later far
fragments in the shared region. The first unchanged-production run passes:
8,412 blue overlap samples, 3,745 red far-only samples and 5,886 blue near-only
samples. Every region has at least 500 samples and requires 97% expected color;
unwanted destination colors are limited to 20 pixels and escaped colors to 100.
These bounds were fixed before the first game; observed samples are 100% correct
with zero escaped pixels. A small crosshair region and a four-pixel aperture
edge margin are excluded from sampling.

Near removal must reveal far red in the original overlap. Near cyan replacement,
far removal/blue replacement, near replacement removal and complete removal
check visibility and stale target reuse against those same regions. No production
fix or renderer RED is claimed: this is validation-only. The evidence runner's
historical `red` label is the first baseline run, which actually exits zero.
The phase7 attempt2 report retains its exact commands and all final gates.
This is flat diagnostic terrain, parallel translation-only rectangles and one
integrated connection on Mesa/OpenGL; broader renderer/full-port work remains.

## Bounded third-depth exception restoration and target cleanup

Add `-Pclient_third_depth_failure_smoke` with `-Pclient_deeper_smoke` and its
cross-world/portal prerequisites, using the exact guard/offline/config preflight
above. Require `thirdDepthFailure=true`, `third-depth-failure-report.txt`, both
third-depth restoration/disconnect markers and fresh
`third-failure-{unwound,recovered}.png`. Keep every prior flag, including disjoint
and overlapping siblings, in the serial full gate.

The test observer wraps actual automatic game frames and the production
`renderDestination` scopes. After the watched grandchild terrain draw, while
three scopes are active, it throws an exact primary sentinel. A second sentinel
after the real grandchild buffer finalization must remain suppressed once while
the renderer/resource-pool/fog finalizers still execute. Each depth compares its
entry owners, projection, fog stack/color, visible sections/fixed buffers and
camera matrices; parent snapshots must match again after each child unwinds.
The outside test boundary catches the primary only after production restoration.

Further frames with the fixture's rendering predicate blocked must show no stale
apertures. The test calls production cleanup after unwind, verifies all saved
target attachments and color/depth/lightmap textures are destroyed and extractors
detached, then allows a fresh automatic frame. Recovery requires at least 500 red,
1,000 blue and 10,000 magenta pixels in the existing bounded apertures; observed
grandchild red is 1,136. The original depth/budget/removal/reuse controls follow.
Disconnect verifies the saved recovery resources too. Cached targets are retained
until the explicit lifecycle cleanup, not asserted to be disposable per exception.

Unchanged production passes this regression on its first run: validation-only,
with no renderer RED/fix claimed. This is a post-draw third-depth exception plus
one post-buffer-finalization throw and ordinary disposal, not GPU allocation or
disposal-fault proof, earlier third-depth extraction failure, arbitrary recursion,
normal landscapes, optional renderers or full-port completion. The phase8 report
retains exact preflight/gate results and native screenshots.


## Bounded third-depth internal extraction failure

Add `-Pclient_third_depth_extract_smoke` with `-Pclient_deeper_smoke`,
`-Pclient_cross_world_nested_smoke`, `-Pclient_portal_smoke` and `-Pclient_smoke`,
using the validated guard/config preflight above. Require `thirdDepthExtract=true`,
`third-depth-extract-report.txt`, extraction restoration/disconnect markers and
fresh `third-extract-{unwound,recovered}.png`. Keep the separate phase8
`-Pclient_third_depth_failure_smoke` and every earlier flag in the serial full gate.

A test-only LevelExtractor wrapper invokes the real body. An internal AFTER
injection following the real particle extraction call validates the live third
extractor and exact server-created UUID chain before throwing a unique sentinel.
The report records the actual extraction stack, completed parent extractions/draws
and incomplete third extraction with no third draw. All three resource scopes are
already installed with distinct allocated targets/lightmaps/buffers/features.
The exact primary propagates through all three production unwinds; real independent
finalizers and extended entry/parent snapshots must match. This new test adds no
secondary finalizer throw; that phase8 regression remains separately exercised.

Blocked-selection frames must clear stale aperture colors. Explicit production
cached-chain cleanup closes every saved attachment/view/texture and detaches
extractors/terrain before a fresh ordinary frame rebuilds and composes all three
views. The first baseline passes unchanged production (validation-only, no renderer
RED/fix); recovery red is 1,136 and sampled failed red/blue/magenta are zero. Existing
image bounds/thresholds remain fixed. Disconnect checks recovery resources too.
This proves one particle-phase interruption inside third-depth extraction, ordinary
cleanup and recovery on Mesa/OpenGL. Earlier extraction phases, nonempty special
outputs, failed chunk-event replay, allocation/disposal faults and broader renderer/
full-port milestones remain open. See the separate phase9 report for final gates.
