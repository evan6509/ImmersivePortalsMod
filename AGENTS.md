# Immersive Portals — Agent Guide

Minecraft Fabric mod being ported to **Minecraft 26.2**. Creates see-through portals between dimensions/locations.

Mod ID `immersive_portals` (aliases: `iportal`, `imm_ptl_core`, `immersive_portals_core`).

## Current status (October 12, 2026)

Core portal rendering now uses destination extraction, independent resources per active view/depth, GPU portal geometry, and offscreen texture-mask composition. `RendererUsingStencil`, `RendererUsingFrameBuffer`, and `RendererDebug` share this GPU path; the normal renderer no longer enables legacy main-target stencil. Entity projections, overlays, clipping, fog/lightmaps, GUI views, and resource cleanup have current implementations. Runtime verification is still in progress; source implementation and compilation do not establish every rendering scene or mod combination.

The default build includes reflective Sodium chunk-readiness, Iris view-pipeline, and attribute-based GravityChanger adapters. Optional source sets remain disabled by default; they now compile against corrected 26.2 dependencies. Sodium's optional config contains two optimization hooks, and Iris's optional mixin config is empty. Built-in alternate dimensions load through bundled vanilla dimension definitions.

Checkpoint `61b2125` passed a clean default `build -x test` and JAR inspection: verification helpers/stale ` 2` resources are excluded, while all five dimension definitions, portal shaders, and core adapters are included. Default strict mixin preflight passed 66/66 server and 118/118 client targets. All optional source sets compile; all-mod compatibility preflight passed 66/66 server and 120/120 client targets, including both Sodium hooks. Compatibility preflight validates actual injection `require` counts; Iris's alternate optional selectors require disabling debug `expect` checks in that mode. Default preflight retains strict debug checks.

See [AUDIT_REPAIRS.md](AUDIT_REPAIRS.md) for all 26 audit repairs and exact standalone-check results, and [PORTING_STATUS.md](PORTING_STATUS.md) for implementation/history. In particular, GPU portal scenes, shader packs with portals, recursive/split/mirrored/GUI views, Fabulous/Vulkan, mounted round trips, remote multiplayer, and dedicated-world gameplay require separate evidence.

**Current user constraint:** the user is playing Minecraft and has prohibited launching another Minecraft instance. Do not launch a client, server, or game smoke task while this restriction is active. Continue source/documentation and non-launch checks; defer game launches until the user indicates playing has ended or explicitly permits another instance. The launch commands below are references, not authorization to run them now.

The latest integrated GPU fixture failed: its destination readback contained End sky without the marker, and the source screenshot had no portal rectangle. A hidden LWJGL probe of the exact shaders passed (1,196 purple pixels at 64×64, uniform block 160 bytes, GL error 0); a second hidden probe through the actual vanilla GPU framework also drew 1,196 pixels. Neither initialized a Minecraft client/world or opened a visible window. The integrated composition failure remains unresolved. The corrected nested riding fixture and receiving-world client retry checks also need runtime reruns, deferred under the user constraint. Do not claim that all audit findings or portal rendering are verified repaired.

## Build

Build: `./gradlew build -x test` (2 JUnit stubs remain unused; custom Knot, geometry/context, and isolated client GameTest verification tasks are documented in `scripts/mixin-preflight.md`)

Run client: `./gradlew runClient` | Run server: `./gradlew runServer`

Clean: `./gradlew clean`

**Check `git status` before building** — working tree may have uncommitted changes.

| Config | Value |
|---|---|
| Java target | 25 |
| Gradle wrapper | 9.6.1 |
| Minecraft | 26.2 |
| Fabric Loader | 0.19.3 |
| Development branch | `codex/development` |

No CI, no linters, no formatters, no pre-commit hooks.

## Architecture — 3 sub-modules + 3 optional compat source sets

| Module | Main entrypoint | Source package |
|---|---|---|
| Core | `IPModEntry` (mod init, RequiemCompat, entity/block reg) | `qouteall.imm_ptl.core` |
| Peripheral | `PeripheralModEntry` (blocks, items, tabs, chunk gen, biome src) | `qouteall.imm_ptl.peripheral` |
| Misc Util | `MiscUtilModEntry` (RPC, networking, dim ID init) | `qouteall.q_misc_util` |
| Sodium compat | `src/sodium/` | compiled only when `enable_sodium=true` |
| Iris compat | `src/iris/` | compiled only when `enable_iris=true` |
| GravityChanger compat | `src/gravityChanger/` | compiled only when `enable_gravity_changer=true` |

Client entrypoints: `IPModEntryClient`, `MiscUtilModEntryClient`, `PeripheralModEntryClient` (all exist).

Server: `IPModEntryDedicatedServer` | ModMenu: `IPModMenuConfigEntry`.

## Mixins

| Config | Required | Plugin | Declared mixins (common + client) |
|---|---|---|---|
| `imm_ptl.mixins.json` | yes | `IPMixinPlugin` | 72 + 64 |
| `imm_ptl_peripheral.mixins.json` | yes | `IPPeripheralMixinPlugin` | 10 + 8 |
| `imm_ptl_fabric.mixins.json` | yes | none | 2 + 2 |
| `imm_ptl_compat.mixins.json` | **no** | `IPCompatMixinPlugin` | 0 (legacy, plugin-gated) |
| `imm_ptl_sodium.mixins.json` | **no** | `IPCompatMixinPlugin` | 0 + 2 (FlawlessFrames and occlusion hooks; packaged when `enable_sodium=true`) |
| `imm_ptl_iris.mixins.json` | **no** | `IPCompatMixinPlugin` | 0 + 0 (core adapter supplies view/pipeline integration; packaged when `enable_iris=true`) |
| `q_misc_util.mixins.json` | yes | none | 3 + 2 |

Access widener: `src/main/resources/imm_ptl.accesswidener`.

## Optional dependencies

Enable in `gradle.properties`:

| Flag | Dependency |
|---|---|
| `enable_sodium=true` | `maven.modrinth:sodium:mc26.2-0.9.1-fabric` |
| `enable_iris=true` | `maven.modrinth:iris:1.11.2+26.2-fabric` |
| `enable_gravity_changer=true` | `maven.modrinth:gravity-changer-unofficial-port:1.5.0-beta.1-mc26.2` |

`dimlib` and the old qouteall JitPack `gravity_changer` dependency are removed. Vanilla loads the five bundled alternate-dimension definitions; GravityChanger integration targets the unofficial 26.2 port's current attribute API. Iris 1.11.1 rejects Sodium 0.9.1; the corrected Iris 1.11.2 combination passed ordinary-world runs, including Complementary Unbound r5.8.1, before the launch restriction. GravityChanger's movement and pose injection collisions are fixed with `WrapOperation` and pass all-mod no-game preflight; the live rerun remains deferred. Optional compilation, transformation, and ordinary-world shader loading do not establish portal rendering. See `AUDIT_REPAIRS.md` for the verification boundaries.

## Key conventions

- **Mojang mappings** (obf names in mixin targets)
- Mixins use `@Shadow`, `@Inject` (`HEAD`/`RETURN`/`TAIL`), `@Redirect`, `@Unique`, `@Mutable`
- Interface-extending mixins prefixed `IE`, injection mixins prefixed `Mixin`, suffixes indicate purpose (`_C`=client, `_P`=portal_gen, `_CVB`=change_vanilla_behavior, `_Debug`, `_Redirect`)
- `@IPVanillaCopy` annotation on vanilla method copies
- Package naming: `qouteall.imm_ptl.core.mixin.{common,client}.{feature}/`
- `fabric.mod.json` declares mod aliases, Sodium/Iris version pins, Lithium & Dashloader shader disables, Polymer networking disable, and `fabric-renderer-indigo:force_compatibility: true`

## Git workflow

- Use `codex/development` for routine work and commits.
- Keep `master` as the integration branch; submit development changes through a reviewed pull request.
- Do not merge into or push directly to `master`, or publish a release, without explicit user approval.
- Preserve existing uncommitted work when switching branches or committing changes.

## Commit rule

After every successful `./gradlew build`: `git status && git diff && git log --oneline -3`, then stage all and commit with a descriptive message.

## Initial compilation port (historical)

These phases describe the earlier compilation migration. Current implementation and remaining validation are summarized above.

### Phase 0 ✅ -- Infrastructure
- Source-set gating for Sodium/Iris/GravityChanger compat
- Dependency updates (modmenu 20.0.0-beta.4, gravity_changer unofficial port 1.5.0-beta.1)
- Fabric.mod.json version constraints updated
- Access widener updated (removed Program$Type, GameRules entries, RegistryDataLoader$Loader)

### Phase 1 ✅ -- Compilation port (~200 errors fixed)
- **All core/peripheral/q_misc_util modules compile** against MC 26.2 (180 files, 2104 insertions, 3677 deletions)
- NBT/DataComponent: `CompoundTag`→`ValueInput`/`ValueOutput` across all entity/portal/animation files
- Entity: `EntitySpawnReason` pattern, `EntityRenderer<T,S>`, `EntityRenderState`, record accessors
- Rendering: `ViewArea`→`RotatingSectionStorage`, `MultiBufferSource`→`SubmitNodeCollector`, `GuiGraphics`→`GuiRenderState`
- Shaders: `ShaderInstance`/`Program` stubs (pipeline port deferred), `RenderSystem`→`GlStateManager._*`
- GUI: `setScreen`→`setScreenAndShow`, `keyPressed(KeyEvent)`, new `appendHoverText` signature
- Networking: `PayloadTypeRegistry.{playC2S,playS2C}`→`{serverboundPlay,clientboundPlay}`, `ClientboundSetTimePacket` record
- Items: `InteractionResultHolder`→`InteractionResult`, tooltip changes
- Build: compat source sets gated behind `enable_*` flags (Gradle `sourceSets` + `jar`)
- Mixins: `MixinLevelRenderer`, `MixinLevelRenderer_Clouds`, `MixinSectionBufferBuilderPack` removed from config (obsolete)

### Runtime implementation (October 12)
- `RenderViewResources` owns per-depth state, extractor, renderer, camera, feature dispatcher, buffers, fog, and lightmap resources.
- `MyGameRenderer` extracts the destination view before drawing and restores the outer owners through scoped cleanup.
- `PortalGpuRenderer` and the framebuffer renderer upload portal geometry and compose the destination texture; normal/debug modes use this path without main-target stencil conversion.
- Cross-portal entity projections/overlays use current submission collectors, with clipping adapters; GUI portal views share secondary extraction/rendering.
- Current Sodium/Iris/GravityChanger adapters replace the obsolete integration classes. Legacy `ShaderCodeTransformation` is not the mechanism used by the new core renderer.
- Remaining work is tracked as concrete runtime coverage in `AUDIT_REPAIRS.md`; do not equate the new implementation or successful compilation with complete gameplay/graphics compatibility.

### MC 26.2 API Change Reference

| Old (removed) | New (MC 26.2) |
|---|---|
| `com.mojang.blaze3d.platform.GlStateManager` | `com.mojang.blaze3d.opengl.GlStateManager` |
| `com.mojang.blaze3d.shaders.Uniform` | `com.mojang.blaze3d.opengl.Uniform` |
| `com.mojang.blaze3d.platform.GlDebug` | `com.mojang.blaze3d.opengl.GlDebug` |
| `com.mojang.blaze3d.platform.GlUtil` | `com.mojang.blaze3d.opengl.GlUtil` |
| `net.minecraft.client.renderer.LightTexture` | `net.minecraft.client.renderer.Lightmap` |
| `net.minecraft.client.renderer.FogRenderer` | `net.minecraft.client.renderer.fog.FogRenderer` |
| `net.minecraft.client.renderer.block.model.BakedQuad` | `net.minecraft.client.resources.model.geometry.BakedQuad` |
| `net.minecraft.client.renderer.BlockRenderDispatcher` | REMOVED -- use `ModelBlockRenderer` / `SubmitNodeCollector.submitBlockModel()` |
| `net.minecraft.client.renderer.ShaderInstance` | REMOVED -- use `RenderPipeline` / `ShaderManager` / `GlProgram` |
| `com.mojang.blaze3d.shaders.Program` | REMOVED -- `GlShaderModule` (compiled) + `RenderPipeline` (declarative) |
| `com.mojang.blaze3d.shaders.Program$Type` | `com.mojang.blaze3d.shaders.ShaderType` (VERTEX/FRAGMENT enum) |
| `com.mojang.blaze3d.shaders.Shader` | REMOVED |
| `net.minecraft.client.renderer.MultiBufferSource` | `net.minecraft.client.renderer.SubmitNodeCollector` |
| `net.minecraft.client.renderer.MultiBufferSource.BufferSource` | `net.minecraft.client.renderer.SubmitNodeStorage` |
| `net.minecraft.client.renderer.RenderType` | `net.minecraft.client.renderer.rendertype.RenderType` |
| `net.minecraft.client.renderer.RenderTypes` (static factories) | `net.minecraft.client.renderer.rendertype.RenderTypes` (same API, new package) |
| `com.mojang.blaze3d.vertex.BufferUploader` | REMOVED -- use `StagedVertexBuffer` |
| `com.mojang.blaze3d.vertex.Tesselator` | REMOVED -- use `BufferBuilder` + `ByteBufferBuilder` |
| `com.mojang.blaze3d.vertex.VertexBuffer` | `net.minecraft.client.renderer.StagedVertexBuffer` |
| `net.minecraft.client.resources.model.BakedModel` | REMOVED -- use `BlockStateModel` / `UnbakedModel` |
| `net.minecraft.client.gui.GuiGraphics` | REMOVED -- new GUI rendering via `GuiRenderState` |
| `net.minecraft.client.gui.screens.ReceivingLevelScreen` | `net.minecraft.client.gui.screens.LevelLoadingScreen` |
| `net.minecraft.Util` | REMOVED -- `backgroundExecutor()` → `ForkJoinPool.commonPool()` |
| `net.minecraft.util.Tuple` | REMOVED -- use `org.apache.commons.lang3.tuple.Pair` |
| `net.minecraft.world.InteractionResultHolder<A>` | `net.minecraft.world.InteractionResult` (interface) |
| `net.minecraft.server.level.progress.ChunkProgressListener` | `net.minecraft.server.level.progress.LevelLoadListener` |
| `net.minecraft.server.level.ChunkTaskPriorityQueueSorter` | REMOVED |
| `net.minecraft.util.thread.ProcessorMailbox` | REMOVED |
| `net.minecraft.world.level.GameRules` | `net.minecraft.world.level.gamerules.GameRules` |
| `net.minecraft.world.level.levelgen.GenerationStep$Carving` | REMOVED from `ChunkGenerator.applyCarvers()` signature |
| `net.minecraft.util.random.WeightedRandomList` | `net.minecraft.util.random.WeightedList` |
| `EntityRenderer<T>` (1 type param) | `EntityRenderer<T extends Entity, S extends EntityRenderState>` (2 type params) |

### New rendering flow

**Entity rendering (old → new):**
```java
// OLD: EntityRenderer<T>
class MyRenderer extends EntityRenderer<MyEntity> {
    void render(MyEntity entity, float yaw, float tick,
                PoseStack stack, MultiBufferSource src, int light) {}
}
// NEW: EntityRenderer<T, S>
class MyRenderer extends EntityRenderer<MyEntity, EntityRenderState> {
    EntityRenderState createRenderState() { return new EntityRenderState(); }
    void extractRenderState(MyEntity entity, EntityRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
    }
    void submit(EntityRenderState state, PoseStack stack,
                SubmitNodeCollector collector, CameraRenderState camera) {}
}
```

**Shader (old → new):**
```java
// OLD: ShaderInstance shader = new ShaderInstance(...);
// NEW: RenderPipeline pipeline = RenderPipeline.builder()
//     .withLocation("my_shader")
//     .withVertexShader("core/my_shader")
//     .withFragmentShader("core/my_shader")
//     .build();
```

**Delta time:**
```java
// OLD: float partialTick
// NEW: DeltaTracker delta
//     delta.getGameTimeDeltaPartialTick(false)
//     delta.getGameTimeDeltaTicks()
```
