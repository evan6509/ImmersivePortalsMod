# Fabric for Minecraft 26.4

From the checkout root, run `python3 scripts/target.py prepare 26.4`. In
`build/targets/26.4`, use Java 25 and `./gradlew build -x test`. The default jar is
`build/libs/immersive-portals-mc26.4-6.0.7.jar`. Pass `-Pmod_version=<version>`
to change both its filename and its Fabric version. The Minecraft requirement
stays exactly `26.4`. The `-Pmod_version=6.0.7-check` jar was inspected for
the version, exact Minecraft dependency, nested Cloth Config, and exclusion
of the verification classes.

| Component | Version | Use |
| --- | --- | --- |
| Gradle / Fabric Loom | 9.8.0 / 1.19.7 | Wrapper and build plugin |
| Fabric Loader / Fabric API | 0.20.1 / 0.169.4+26.4 | Required |
| Cloth Config | 26.4.173 | Bundled |
| Mod Menu | 22.0.0-rc.3 | Optional, compile only |
| Sodium | mc26.4-0.9.4-fabric | Optional, adapter included by default |
| Iris | 1.12.5+26.4.1-fabric | Published for both 26.4 and 26.4.1, opt in with `-Penable_iris=true` |
| Gravity Changer unofficial port | 1.5.4-beta.1-mc26.4 | Opt in with `-Penable_gravity_changer=true` |

## Port details

- RenderPearl uploads portal geometry before the outer level pass, composites
  into the solid subpass before translucency, and releases staging after the
  pass closes. Nested views and full-screen replacement use their own passes.
- If the transformed eye is outside Sodium's ready chunks, a finite portal
  can start the visibility search at its loaded exit. Culling, projection and
  depth still use the transformed eye.
- Commands use serializable arguments and permission predicates. The portal
  command retains its configurable creative-mode exception.
- Vanilla split tracking and entity packet sends across two methods. Both are
  handled by the mod's per-dimension entity synchronization.
- Terrain generation now runs through `buildTerrain`. Vanilla creates and
  closes a local noise chunk for each call, replacing the old mixin that
  cleared a cached noise chunk on `ChunkAccess`.

## Verification

After regenerating the target from the patch, these checks passed on Java 25.
Run them in the generated project.

```sh
./gradlew -I scripts/camera-plane-smoke.gradle checkPortalOpeningClipping \
  checkCameraProjection checkPortalCollisionGeometry checkPortalRegressions \
  checkPortalWandGizmos checkMirrorPipelines checkNetworkingContexts \
  checkCommandPermissions checkConfigMigration checkGravityCollisionMath \
  checkClientMixins checkServerMixins compileClientSmokeJava compileLoopbackServerSmokeJava
uv run --with moderngl scripts/check-fuse-shader.py
./gradlew -Pclient_sodium_smoke -Pcompat_preflight checkClientMixins checkServerMixins
./gradlew -Pclient_iris_smoke -Pclient_gravity_smoke -Penable_iris=true \
  -Penable_gravity_changer=true -Pcompat_preflight checkClientMixins checkServerMixins checkCommandPermissions
```

The strict Knot checks applied 119/119 client and 65/65 server targets. With
Sodium, Iris and Gravity Changer together, 121/121 client and 65/65 server
targets applied. The offscreen OpenGL test previously passed both shader paths on an
NVIDIA GeForce RTX 2070 SUPER.

```sh
flock /tmp/immptl-desktop-game.lock xvfb-run -a -s '-screen 0 1280x720x24' \
  ./gradlew -Pclient_smoke -Pclient_vulkan_smoke -Pclient_play_smoke=fuse runClientWorldSmoke
```

Repeat the same command with `-Pclient_sodium_smoke` for Sodium. Both runs
passed all eight fuse pixel checks, including local occlusion, an empty
destination, the nested rotated and scaled view, floor and ceiling connectors,
and both 96× End views. The off-center lime End marker also moved from about
(412, 269) to (440, 335) in the captured 960×540 frames.

## Limits

Iris and Gravity Changer were checked through compilation and mixin application
only. The smoke scenario uses an integrated singleplayer server. Dedicated
multiplayer gameplay, a full OpenGL client, shader packs, and exploration of
the alternate dimensions remain unverified. Fabric's client GameTest setup
sets anisotropic filtering to 0, which Minecraft logs as an invalid option
during startup. The client continues to the title screen and world checks.
