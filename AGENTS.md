# Immersive Portals — Agent Guide

Minecraft Fabric mod being ported to **Minecraft 26.2**. Creates see-through portals between dimensions/locations.

Mod ID `immersive_portals` (aliases: `iportal`, `imm_ptl_core`, `immersive_portals_core`).

## Build

Build: `./gradlew build -x test` (no test infra — 2 JUnit stubs exist but unused)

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

| Config | Required | Plugin | Targets (common + client) |
|---|---|---|---|
| `imm_ptl.mixins.json` | yes | `IPMixinPlugin` | 75 + 28 |
| `imm_ptl_peripheral.mixins.json` | yes | `IPPeripheralMixinPlugin` | 10 + 8 |
| `imm_ptl_fabric.mixins.json` | yes | none | 2 + 2 |
| `imm_ptl_compat.mixins.json` | **no** | `IPCompatMixinPlugin` | 0 (legacy, plugin-gated) |
| `imm_ptl_sodium.mixins.json` | **no** | none | 0 + 9 (loaded only when `enable_sodium=true`) |
| `imm_ptl_iris.mixins.json` | **no** | none | 0 + 7 (loaded only when `enable_iris=true`) |
| `q_misc_util.mixins.json` | yes | none | 3 + 2 |

Access widener: `src/main/resources/imm_ptl.accesswidener`.

## Optional dependencies

Enable in `gradle.properties`:

| Flag | Dependency |
|---|---|
| `enable_sodium=true` | `maven.modrinth:sodium:mc26.2-0.9.1` |
| `enable_iris=true` | `maven.modrinth:iris:1.11.1+mc26.2` |
| `enable_gravity_changer=true` | `maven.modrinth:gravity-changer-unofficial-port:1.5.0-beta.1` |

`dimlib` and `gravity_changer` (qouteall JitPack) are removed; dimension API is being internalized and GravityChanger compat targets the unofficial 26.2 port.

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

## Current port status (Jul 2026)

The mod is being ported to MC 26.2. Core compilation and functionality are the first priority; Sodium/Iris/GravityChanger compat source sets are disabled by default and will be ported after core features work.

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

### Phase 2 🔜 -- Runtime functionality port
Many rendering methods are now stubs; the following need proper MC 26.2 implementations:
- Portal renderers (`RendererUsingStencil`, `RendererUsingFrameBuffer`, `RendererDebug`)
- Cross-portal entity rendering (stubbed `endBatch` calls)
- Fog/lighting pipeline (`FogRendererContext`, `DimensionRenderHelper`)
- Shader code transformation (`ShaderCodeTransformation`)
- GuiPortalRendering / example GUI rendering
- MixinLevelRenderer_BeforeIris, shader mixins (pipeline-based shader system)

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
