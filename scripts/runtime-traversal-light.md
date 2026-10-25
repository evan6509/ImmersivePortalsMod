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
API. A server-side portal command tags the player only after the actual
`TeleportPacket` is accepted. Both legs require the original server player,
client player and listener, correct entity membership in both worlds, a live
connection across subsequent ticks, and the shared renderer/extractor/state,
camera/particle/listener/lightmap ownership assertions. This is a controlled
crossing test, not keyboard-driven gameplay, collision/vehicle coverage, or a
remote multiplayer connection.

`RedirectedLightSmokeCheck` places a real sea lantern in an otherwise unvisited
End chunk and waits for server block light 15. It sends actual redirected
`ClientboundLevelChunkWithLightPacket`, `ClientboundLightUpdatePacket`, and
`ClientboundForgetLevelChunkPacket` messages, one at a time, over the integrated
connection. The verification-only mixin holds each original vanilla runnable
at queue insertion for at least two ticks after redirect scope exit. It then
returns it to the real queue and polls it while the Overworld remains active.
The End light must change 0 → 15, 0 → 15, and 15 → 0; Overworld light and listener
ownership must remain unchanged. Before the standalone update, the test clears
only the receiver's test section, so the preceding chunk packet cannot satisfy
that assertion. The removal must leave the light present until queue release.
These are explicit test packet sends, not proof of normal server watch-distance
streaming, sky light, or all light-engine failure paths.

The hook and all verification classes/configuration belong exclusively to
`clientSmoke`. Normal runs and published mod/sources JARs must exclude them.
The official Fabric harness creates a disposable flat integrated world under
`build/client-world-smoke/run/saves`, closes it, and returns to the title screen.
No external server, installed instance, user world, or live mod folder is used.
No EULA is accepted; dedicated initialization below generates `eula=false`.

Require both new positive run-log markers, the integrated-world cleanup marker,
`portalTraversal=true` and `queuedRedirectedLight=true` in `world-report.txt`, and
these current-run reports under `build/client-world-smoke/output/`:

- `portal-traversal-report.txt`: two crossings; 12 local assertions plus shared
  active-owner assertions (five per leg).
- `redirected-light-report.txt`: three delayed packet paths; 24 assertions.

## RED sensitivity controls

After writing the tests and observing the existing implementation pass, two
controlled production mutations were tested separately and immediately restored
byte-for-byte in `finally` blocks. Neither mutation is part of the committed diff.
This establishes test sensitivity without inventing a production change for a
contract that already passed.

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
3. Restore both production files, confirm `git diff -- src/main` is empty, and
   run the unmodified focused command: GREEN.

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
inspection and commit policy after the successful build. Do not push.

Remaining: dedicated-server world initialization, a deterministic disposable
remote client, ordinary movement/vehicles and entity/chunk synchronization,
normal watch-driven and sky-light delivery, nested/same-dimension/rotated/scaled
views, transparency/split entities/mirrors, lifecycle/GUI work, optional renderers
and Vulkan. The integrated evidence does not establish full-port completion.


## October 25, 2026 results

All five verification command groups above passed: focused GREEN, clean/package
plus nine checks, settings initialization, combined runtime, and final `build -x
test`. The two intentional RED commands exited 1 with the exact assertions above.

| Check | Result |
| --- | --- |
| Required server/client mixins | 66/66 and 117/117 |
| Projection / chunk tracking | 338 / 32 assertions |
| Collision / networking / permissions | 33,849 / 4,146 / 146 assertions |
| Mirror / gizmos | 8 / 5 cases |
| New traversal / light | 2 crossings, 12 + 10 owner assertions / 3 paths, 24 assertions |
| Combined runtime | PR repairs (22 portal state assertions), reload (15 harness ticks), scope recovery, forced corrections, initial attachments, portal GPU view/removal, new slice and cleanup passed |
| GPU portal marker | 90,662 inside; 0 outside; 0 after removal |
| Dedicated settings | Positive initialized-settings message, `eula=false`; no world |
| Mod / sources JAR | 824 / 649 entries; 0 verification entries each |
| Whitespace | `git diff --check` passed |

The six current-run frames inspected were `portal-view.png`,
`portal-removed.png`, `client-forced-nether.png`,
`client-forced-overworld-return.png`, `client-world.png` and
`client-world-return-title.png`. The permission-denial text visible in some
frames belongs to the explicit non-operator admin/owner rejection checks.

Raw logs (including both negative controls and the pre-negative passing baseline)
are copied under ignored `build/runtime-slice-evidence/`; the current reports and
GPU captures remain under `build/client-world-smoke/output/`. Historical and
bring-up logs are evidence only, not additional passing test counts. The full
port remains unfinished; see `PORTING_STATUS.md` for remaining milestones.
