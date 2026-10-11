package org.immersiveportals.verification;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.platform.PolygonMode;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.resources.Identifier;
import qouteall.imm_ptl.core.render.MirrorRendering;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** Verifies mirror policy and deferred pipeline snapshots without a window or GPU. */
public final class MirrorPipelineCheck {
    public static void main(String[] args) throws InterruptedException {
        checkClone(false, false);
        checkClone(true, false);
        checkClone(true, true);
        checkNestedRestoration();
        checkThreadIsolation();
        checkDeferredSnapshot();
        checkIdentityCacheAndDeviceInvalidation();
        checkUnchangedNormalAndNoCullPipelines();
        System.out.println("Mirror pipeline checks passed: 8 cases");
    }

    private static void checkClone(boolean guiFlag, boolean noDepth) {
        RenderPipeline original = new TestPipeline(true, guiFlag, noDepth);
        RenderPipeline variant = inMirror(original);
        require(variant != original && !variant.isCull(), "Odd mirror did not get a no-cull variant");
        require(original.isCull(), "Original pipeline was mutated");
        require(!variant.getLocation().equals(original.getLocation()), "Variant reused original pipeline location");
        require(variant.getLocation().getNamespace().equals("immersive_portals"), "Variant location has wrong namespace");
        require(variant.getVertexShader().equals(original.getVertexShader()), "Vertex shader changed");
        require(variant.getFragmentShader().equals(original.getFragmentShader()), "Fragment shader changed");
        require(variant.getShaderDefines().equals(original.getShaderDefines()), "Shader defines changed");
        require(variant.getBindGroupLayouts().equals(original.getBindGroupLayouts()), "Bind group layouts changed");
        require(Arrays.equals(variant.getColorTargetStates(), original.getColorTargetStates()), "Color targets changed");
        require(variant.getColorTargetStates() != original.getColorTargetStates(), "Color target array is shared");
        require(variant.getDepthStencilState() == original.getDepthStencilState(), "Depth state changed");
        require(variant.getPolygonMode() == original.getPolygonMode(), "Polygon mode changed");
        require(Arrays.equals(variant.getVertexFormatBindings(), original.getVertexFormatBindings()), "Vertex bindings changed");
        require(variant.getVertexFormatBindings() != original.getVertexFormatBindings(), "Vertex binding array is shared");
        require(variant.getPrimitiveTopology() == original.getPrimitiveTopology(), "Primitive topology changed");
        require(variant.getSortKey() == original.getSortKey(), "Pipeline sort key changed");
        require(variant.usePipelineDrawModeForGui() == guiFlag, "Fabric GUI draw mode flag changed");
    }

    private static void checkNestedRestoration() {
        require(!MirrorRendering.shouldDisableCull(), "Initial scope is not normal");
        MirrorRendering.withViewPolicy(true, () -> {
            require(MirrorRendering.shouldDisableCull(), "Outer mirror policy is missing");
            MirrorRendering.withViewPolicy(false, () -> {
                require(!MirrorRendering.shouldDisableCull(), "Nested normal view inherited mirror policy");
                return null;
            });
            require(MirrorRendering.shouldDisableCull(), "Outer mirror policy was not restored");
            try {
                MirrorRendering.withViewPolicy(false, () -> {
                    throw new ExpectedFailure();
                });
                throw new AssertionError("Preparation failure was swallowed");
            }
            catch (ExpectedFailure expected) {
                require(MirrorRendering.shouldDisableCull(), "Exception lost the outer mirror policy");
            }
            return null;
        });
        require(!MirrorRendering.shouldDisableCull(), "Mirror policy escaped its preparation scope");
    }

    private static void checkThreadIsolation() throws InterruptedException {
        AtomicBoolean otherThreadSawMirror = new AtomicBoolean(true);
        Thread thread = MirrorRendering.withViewPolicy(true, () -> {
            Thread other = new Thread(() -> otherThreadSawMirror.set(MirrorRendering.shouldDisableCull()));
            other.start();
            return other;
        });
        thread.join();
        require(!otherThreadSawMirror.get(), "View policy leaked into another thread");
    }

    private static void checkDeferredSnapshot() {
        RenderPipeline original = new TestPipeline(true, true, false);
        PreparedRenderType mirrored = MirrorRendering.withViewPolicy(true, () -> new PreparedRenderType(
            MirrorRendering.getPipelineForCurrentView(original), null, null, null, List.of()
        ));
        require(!MirrorRendering.shouldDisableCull(), "Preparation left live mirror scope enabled");
        MirrorRendering.withViewPolicy(false, () -> {
            require(!mirrored.pipeline().isCull(), "Deferred mirror draw lost its captured no-cull policy");
            require(MirrorRendering.getPipelineForCurrentView(original) == original, "Following normal view retained mirror variant");
            return null;
        });
    }

    private static void checkIdentityCacheAndDeviceInvalidation() {
        MirrorRendering.clearCache();
        RenderPipeline first = new TestPipeline(true, false, false);
        RenderPipeline second = new TestPipeline(true, false, false);
        RenderPipeline firstVariant = inMirror(first);
        require(inMirror(first) == firstVariant, "A new variant was created for every prepared draw");
        MirrorRendering.withViewPolicy(false, () -> {
            require(MirrorRendering.getPipelineForCurrentView(first) == first, "Normal view retained mirror variant");
            return null;
        });
        require(inMirror(first) == firstVariant, "Leaving a mirrored view discarded its cached pipeline identity");
        RenderPipeline secondVariant = inMirror(second);
        require(secondVariant != firstVariant, "Distinct pipeline instances shared a variant");
        require(!secondVariant.getLocation().equals(firstVariant.getLocation()), "Distinct variants share a location");
        MirrorRendering.clearCache();
        RenderPipeline afterCleanup = inMirror(first);
        require(afterCleanup != firstVariant, "Device cache invalidation retained a cached variant");
        require(!afterCleanup.getLocation().equals(firstVariant.getLocation()), "Device cache invalidation reused variant location");
        require(!firstVariant.isCull(), "Device cache invalidation changed an already prepared pipeline snapshot");
    }

    private static void checkUnchangedNormalAndNoCullPipelines() {
        RenderPipeline culled = new TestPipeline(true, false, false);
        RenderPipeline unculled = new TestPipeline(false, false, false);
        require(MirrorRendering.getPipelineForCurrentView(culled) == culled, "Normal view pipeline changed");
        require(inMirror(unculled) == unculled, "Already unculled pipeline got an unnecessary variant");
        MirrorRendering.withViewPolicy(false, () -> {
            require(MirrorRendering.getPipelineForCurrentView(culled) == culled, "Even mirror policy changed pipeline");
            return null;
        });
    }

    private static RenderPipeline inMirror(RenderPipeline original) {
        return MirrorRendering.withViewPolicy(true, () -> MirrorRendering.getPipelineForCurrentView(original));
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static final class ExpectedFailure extends RuntimeException {}

    /** Overrides the Fabric method so these data checks need no mixin bootstrap. */
    private static final class TestPipeline extends RenderPipeline {
        private final boolean guiFlag;

        private TestPipeline(boolean cull, boolean guiFlag, boolean noDepth) {
            super(
                Identifier.fromNamespaceAndPath("test", "mirror_policy"),
                Identifier.fromNamespaceAndPath("test", "vertex"),
                Identifier.fromNamespaceAndPath("test", "fragment"),
                new ShaderDefines(Map.of("STRING_DEFINE", "vec3(1.0, 2.0, 3.0)", "NUMBER_DEFINE", "7"), Set.of("FLAG")),
                List.of(BindGroupLayout.builder().withSampler("Sampler0").withUniform("TestUniform", UniformType.UNIFORM_BUFFER).build()),
                new ColorTargetState[] {
                    new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_COLOR),
                    null,
                    new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA16_FLOAT, ColorTargetState.WRITE_ALPHA)
                },
                noDepth ? null : new DepthStencilState(CompareOp.GREATER_THAN, false, 0.25f, 1.5f),
                PolygonMode.WIREFRAME, cull, vertexBindings(), PrimitiveTopology.TRIANGLE_STRIP, 917
            );
            this.guiFlag = guiFlag;
        }

        @Override
        public boolean usePipelineDrawModeForGui() {
            return guiFlag;
        }

        private static VertexFormat[] vertexBindings() {
            VertexFormat[] formats = new VertexFormat[16];
            formats[0] = DefaultVertexFormat.POSITION_COLOR;
            formats[2] = DefaultVertexFormat.POSITION;
            return formats;
        }
    }
}
