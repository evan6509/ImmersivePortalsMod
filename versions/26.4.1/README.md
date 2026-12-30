# Minecraft 26.4.1 on Fabric

Prepare this target from the repository root, then use the generated project with Java 25.

```sh
python3 scripts/target.py prepare 26.4.1
cd build/targets/26.4.1
./gradlew build -x test
```

The jar is `build/libs/immersive-portals-mc26.4.1-6.0.7.jar` within that project.
Pass `-Pmod_version=<version>` to override the version in the filename and mod metadata.

| Component | Version |
| --- | --- |
| Minecraft | 26.4.1 exactly |
| Fabric Loader | 0.20.1 |
| Fabric API | 0.170.1+26.4.1 |
| Loom / Gradle | 1.19.7 / 9.8.0 |
| Cloth Config (bundled) | 26.4.173 |
| Mod Menu (compile only) | 22.0.0-rc.3 |
| Sodium (optional at runtime) | mc26.4-0.9.4-fabric |
| Iris (optional) | 1.12.5+26.4.1-fabric |
| Gravity Changer unofficial port (optional) | 1.5.4-beta.1-mc26.4 |

Sodium and Gravity Changer publish one Fabric artifact for both 26.4 and 26.4.1.
The default build includes the Sodium adapter. Iris and Gravity Changer source sets
remain opt-in.

## Port details

RenderPearl keeps solid terrain and classic transparency in the same pass. The
renderer stages portal openings before the pass and composites them into the active
pass after solid features. Nested and full-screen views use a separate pass. Mirror
variants preserve the render pipeline's shader map, bindings and push constant size.

For non-global portals, Sodium can start the terrain search at the exit when
the exit chunk is ready and the virtual camera chunk is unavailable. The view
and depth calculations keep the actual transformed eye.

Two former mixins are obsolete in this version. RenderPearl's framebuffer cache
already attaches both depth and stencil aspects. The terrain generator owns a local
noise chunk for each terrain pass, so the skyland generator no longer clears a
cached noise chunk on ChunkAccess.

Minecraft now sends entity changes separately from tracking updates. Both steps
run through the mod's existing per-dimension entity sync so packets keep their
redirection context. Command registrations use serializable argument types
and permission predicates for the 26.4.1 command tree.

## Verification

The regenerated project passed `./gradlew build -x test` on Java 25.
A separate `./gradlew -Pmod_version=6.0.7-check jar` produced a matching
filename and mod version. Both jars declare Minecraft 26.4.1 exactly and
bundle Cloth Config 26.4.173.

```sh
./gradlew checkClientMixins checkServerMixins checkCameraProjection checkMirrorPipelines \
    checkCommandPermissions checkPortalCollisionGeometry checkPortalRegressions \
    checkPortalWandGizmos checkNetworkingContexts checkConfigMigration checkGravityCollisionMath
./gradlew -Pcompat_preflight -Pclient_iris_smoke -Pclient_gravity_smoke \
    -Penable_sodium=true -Penable_iris=true -Penable_gravity_changer=true \
    checkClientMixins checkServerMixins
```

The default verification tasks passed, including 118/118 client and 65/65 server
mixin targets and 666 projection assertions. With Sodium, Iris and Gravity
Changer enabled the preflight applied 120/120 client and 65/65 server targets.
The same target counts passed with Sodium alone using
`-Pcompat_preflight -Pclient_sodium_smoke`. The optional preflight checks transformations before
starting the game.

For the isolated Vulkan run, use an X virtual framebuffer and the generated
project's disposable singleplayer world.

```sh
flock /tmp/immptl-desktop-game.lock xvfb-run -a -s '-screen 0 1280x720x24' \
    ./gradlew -Pclient_smoke -Pclient_vulkan_smoke -Pclient_play_smoke=fuse runClientWorldSmoke
```

Repeat with `-Pclient_sodium_smoke` for Sodium. Both configurations on a
GeForce RTX 2070 SUPER passed startup, integrated world creation, eight fuse
pixel checks and disconnect cleanup. The checks cover foreground and background
depth, empty destinations, a nested rotated and scaled view, floor and ceiling
connectors, and the two scaled End portal modes.

Fabric's client GameTest setup sets anisotropy to zero, which Minecraft rejects.
The game also warns about its `minecraft:end_of_frame` post effect. Both runs
continued through frame capture and shutdown. Iris and Gravity Changer were
checked through compilation and mixin application only. These runs do not
establish OpenGL, shader pack or multiplayer behavior.
