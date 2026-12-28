# Immersive Portals — Agent Guide

Minecraft Fabric mod for **Minecraft 26.2, 26.3, 26.4 and 26.4.1**. Creates see-through portals between dimensions/locations.

Mod ID `immersive_portals` (aliases: `iportal`, `imm_ptl_core`, `immersive_portals_core`).

## Current status

Read [PORTING_STATUS.md](PORTING_STATUS.md) first: it lists what works, with evidence, and the
remaining work in order. [AUDIT_REPAIRS.md](AUDIT_REPAIRS.md) tracks the 26 audit findings.

Portal rendering is `SinglePortalView` (choosing, extracting, drawing and composing views) on
top of `PortalViewState` (the renderer, extractor and buffers owned by one view).

Run game tests only as isolated headless clients (`xvfb-run`, own run directory), one at a
time. Do not open a visible game window or touch the user's worlds or servers without asking.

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

The table and source descriptions below refer to the default 26.2 build. Later targets
use `python3 scripts/target.py prepare <version>` and the generated project's wrapper.
See [the build guide](README.md#isolated-targets) for saving version patches before
cleaning. GitHub Actions checks PRs to `main` and publishes on verified pushes to
`main`. The local commit and review rules still apply.

## Architecture — 3 sub-modules + 3 optional compat source sets

| Module | Main entrypoint | Source package |
|---|---|---|
| Core | `IPModEntry` (mod init, RequiemCompat, entity/block reg) | `qouteall.imm_ptl.core` |
| Peripheral | `PeripheralModEntry` (blocks, items, tabs, chunk gen, biome src) | `qouteall.imm_ptl.peripheral` |
| Misc Util | `MiscUtilModEntry` (RPC, networking, dim ID init) | `qouteall.q_misc_util` |
| Sodium compat | `src/sodium/` | compiled only when `enable_sodium=true` (the default) |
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
| `imm_ptl_sodium.mixins.json` | with Sodium | `IPCompatMixinPlugin` | 0 + 5 (one Sodium renderer per view; packaged when `enable_sodium=true`, the default) |
| `imm_ptl_iris.mixins.json` | **no** | `IPCompatMixinPlugin` | 0 + 0 (core adapter supplies view/pipeline integration; packaged when `enable_iris=true`) |
| `q_misc_util.mixins.json` | yes | none | 3 + 2 |

Access widener: `src/main/resources/imm_ptl.accesswidener`.

## Optional dependencies

Enable in `gradle.properties` (Sodium is on by default; it is only needed at compile time):

| Flag | Dependency |
|---|---|
| `enable_sodium=true` | `maven.modrinth:sodium:mc26.2-0.9.1-fabric` |
| `enable_iris=true` | `maven.modrinth:iris:1.11.2+26.2-fabric` |
| `enable_gravity_changer=true` | `maven.modrinth:gravity-changer-unofficial-port:1.5.0-beta.1-mc26.2` |

`dimlib` and the old qouteall JitPack `gravity_changer` dependency are removed. Vanilla loads the five bundled alternate-dimension definitions; GravityChanger integration targets the unofficial 26.2 port's current attribute API. Iris 1.11.1 rejects Sodium 0.9.1; the corrected Iris 1.11.2 combination passed ordinary-world runs, including Complementary Unbound r5.8.1, before the launch restriction. GravityChanger's movement and pose injection collisions are fixed with `WrapOperation` and pass all-mod no-game preflight; the live rerun remains deferred. Portals were run with Sodium 0.9.1, but not with Iris or GravityChanger. Optional compilation, transformation, and ordinary-world shader loading do not establish portal rendering. See `AUDIT_REPAIRS.md` for the verification boundaries.

## Key conventions

- **Mojang mappings** (obf names in mixin targets)
- Mixins use `@Shadow`, `@Inject` (`HEAD`/`RETURN`/`TAIL`), `@Redirect`, `@Unique`, `@Mutable`
- Interface-extending mixins prefixed `IE`, injection mixins prefixed `Mixin`, suffixes indicate purpose (`_C`=client, `_P`=portal_gen, `_CVB`=change_vanilla_behavior, `_Debug`, `_Redirect`)
- `@IPVanillaCopy` annotation on vanilla method copies
- Package naming: `qouteall.imm_ptl.core.mixin.{common,client}.{feature}/`
- `fabric.mod.json` declares mod aliases, Sodium/Iris version pins, Lithium & Dashloader shader disables, Polymer networking disable, and `fabric-renderer-indigo:force_compatibility: true`

## Git workflow

- Use `port/fabric-26.x` for routine work and commits on this fork.
- Keep `main` as the integration branch; submit development changes through a reviewed pull request.
- Do not merge into or push directly to `main`, or publish a release, without explicit user approval.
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
- `PortalViewState` owns the renderer, extractor, buffers and lightmap of one view; `SinglePortalView` extracts, draws and composes views.
- `MyGameRenderer` switches the active world and restores the outer owners through scoped cleanup.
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
