# Immersive Portals for Minecraft 26.3

The patch applies to the shared 26.2 inputs. From the checkout root with JDK 25 on PATH, run

```sh
python3 scripts/target.py prepare 26.3
cd build/targets/26.3
./gradlew build -x test
```

The output is `build/libs/immersive-portals-mc26.3-6.0.7.jar` inside that project.
`-Pmod_version=...` changes both the filename and the version in `fabric.mod.json`.
For further edits, change the generated inputs and run `python3 scripts/target.py save 26.3`
from the checkout root before preparing again.

## Dependencies

| Component | Pin | Use |
| --- | --- | --- |
| Minecraft | 26.3 | Exact game dependency |
| Java / Gradle / Fabric Loom | 25 / 9.8.0 / 1.19.7 | Build |
| Fabric Loader | 0.20.1 | Minimum runtime version |
| [Fabric API](https://modrinth.com/mod/fabric-api/version/uim1dISX) | 0.170.0+26.3 | Minimum runtime version |
| [Cloth Config](https://modrinth.com/mod/cloth-config/version/vlfDgGDj) | 26.3.172 | Bundled |
| [Mod Menu](https://modrinth.com/mod/modmenu/version/l3vdx2pJ) | 21.0.3 | Compile only |
| [Sodium](https://modrinth.com/mod/sodium/version/WpLMZKBh) | mc26.3-0.9.4-fabric | Adapter included by default, mod optional |
| [Iris](https://modrinth.com/mod/iris/version/fvZhQOqk) | 1.12.3+26.3-fabric | Optional |
| [Gravity Changer unofficial port](https://modrinth.com/mod/gravity-changer-unofficial-port/version/eog8A80e) | 1.5.3-beta.1-mc26.3 | Optional |

## Port details

- The RenderPearl compositor uploads portal geometry before the main pass and draws it
  after solid geometry, before transparency. Nested and full-screen views use separate
  passes. Both shader variants declare explicit input and output locations for SPIR-V.
- When a non-global portal places the camera outside Sodium's ready chunks and
  the exit chunk is ready, the search starts at the exit. The frustum still uses the true camera
  position. This matters for nested portals with rotation and scale.
- The 26.3 terrain pass owns and closes its noise data. A required hook on
  `NoiseBasedChunkGenerator.doFill` replaces the obsolete per-chunk noise cache accessor.
  Chaos terrain uses vanilla's section locks, surface generation and carvers.
- Client chunk handling reads the 26.3 packet data directly. Entity interpolation
  uses the path endpoint and keeps the handler's last position in sync after a snap.

## Verification

Run the following commands from the generated project.

```sh
./gradlew -I scripts/camera-plane-smoke.gradle checkPortalOpeningClipping \
  checkPortalCollisionGeometry checkPortalRegressions checkPortalWandGizmos \
  checkMirrorPipelines checkCameraProjection checkNetworkingContexts \
  checkCommandPermissions checkConfigMigration checkGravityCollisionMath \
  checkClientMixins checkServerMixins clientSmokeClasses loopbackServerSmokeClasses
./gradlew -Pcompat_preflight -Pclient_sodium_smoke checkClientMixins
./gradlew -Pcompat_preflight -Penable_iris=true -Penable_gravity_changer=true \
  -Pclient_iris_smoke -Pclient_gravity_smoke checkClientMixins checkServerMixins
uv run --with moderngl scripts/check-fuse-shader.py
```

The standalone checks passed, including 666 camera and 54 clipping assertions.
Strict Knot preflight applied 119/119 client and 66/66 server targets. With Sodium,
121/121 client targets applied. With Sodium, Iris and Gravity Changer enabled together,
121/121 client and 66/66 server targets applied. Both standalone OpenGL shader
variants previously passed on an NVIDIA GeForce RTX 2070 SUPER.

The isolated client command uses the generated project's disposable world.

```sh
flock /tmp/immptl-desktop-game.lock xvfb-run -a -s '-screen 0 1280x720x24' \
  ./gradlew -Pclient_smoke -Pclient_vulkan_smoke -Pclient_play_smoke=fuse runClientWorldSmoke
```

For Sodium add `-Pclient_sodium_smoke` to the same Gradle invocation. Look for
`normal-play-report.txt` and `world-report.txt` under `build/client-world-smoke/output`.
Each run replaces these reports.

The 26.3 Vulkan run without Sodium passed all eight pixel checks on the RTX 2070 SUPER
and returned to the title screen after disconnect. It covered a nearer destination,
occlusion by a local block, preservation of a local wall through an empty view,
a nested rotated and scaled portal, floor and ceiling connectors, and a scaled
End view both stationary and rotating. The initial Sodium run failed the nested
view with sky in place of blue terrain. The transformed eye was in chunk (-2, 0),
outside the destination's ready 3×3 region, and the view drew 0 of 144 sections.
After correcting the traversal origin, the Sodium 0.9.4 run passed all eight checks
and disconnect cleanup. Both runs sampled `#181634` inside the nested opening.
After adding the exit-readiness guard during integration, the expanded Sodium
test passed all ten checks and disconnect. The nested opening sampled `#181633`
and the rotating marker moved from y=268.5 to y=335.2.
The driver was NVIDIA 595.112.07. During startup Minecraft logged an invalid
anisotropic filtering value of 0 and a missing `minecraft:end_of_frame` effect in
both configurations. Neither prevented the checks from completing.

The Minecraft 26.3 client used by Loom had SHA-1
`e877b6a07acd633fb3bb475002175cec036e7b87`. A separate
`./gradlew -Pmod_version=6.0.7-verify jar` produced the requested filename and
metadata version. The jar contained the Sodium adapter, both shader stages and
Cloth Config 26.3.172, with no smoke-test classes.

Iris and Gravity Changer were checked through compilation and mixin application
only. Live shader packs, alternate terrain generation, other GPUs, a full OpenGL
client and remote multiplayer remain untested here.
