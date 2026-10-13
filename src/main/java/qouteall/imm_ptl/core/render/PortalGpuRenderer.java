package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;

import java.util.Optional;
import java.util.OptionalDouble;

/** Backend-independent portal texture composition. World views use vanilla D32 depth. */
public final class PortalGpuRenderer {
    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
        .withLocation(Identifier.parse("immersive_portals:portal_composite"))
        .withVertexShader(Identifier.parse("immersive_portals:core/portal_composite"))
        .withFragmentShader(Identifier.parse("immersive_portals:core/portal_composite"))
        .withBindGroupLayout(BindGroupLayout.builder()
            .withUniform("PortalDraw", UniformType.UNIFORM_BUFFER)
            .withSampler("PortalTexture").withSampler("PortalDepth").build())
        .withVertexBinding(0, DefaultVertexFormat.POSITION)
        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withColorTargetState(ColorTargetState.DEFAULT)
        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true))
        .withCull(false)
        .build();
    private static StagedVertexBuffer vertices;
    private static MappableRingBuffer uniforms;
    private static GpuSampler sampler;
    private static GpuSampler depthSampler;
    public static int drawCount;
    private static boolean capturedAuditTarget;

    private PortalGpuRenderer() {}

    public static void drawPortal(Portal portal, RenderTarget texture, Matrix4f modelView, Matrix4f projection) {
        ensureResources();
        var draw = vertices.appendDraw(DefaultVertexFormat.POSITION, PrimitiveTopology.TRIANGLES);
        var builder = vertices.getVertexBuilder(draw);
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.mainCamera().position();
        portal.renderViewAreaMesh(portal.getOriginPos().subtract(cameraPos),
            (ax, ay, az, bx, by, bz, cx, cy, cz) -> {
                builder.addVertex((float) ax, (float) ay, (float) az);
                builder.addVertex((float) bx, (float) by, (float) bz);
                builder.addVertex((float) cx, (float) cy, (float) cz);
            });
        vertices.upload();
        try {
            var execute = vertices.getExecuteInfo(draw);
            if (execute == null) {
                return;
            }
            Vector4f clip = new Vector4f();
            if (PortalRendering.isRendering()) {
                var plane = PortalRendering.getActiveClippingPlane();
                if (plane != null) {
                    Vec3 normal = plane.normal();
                    clip.set((float) normal.x, (float) normal.y, (float) normal.z,
                        (float) -normal.dot(plane.pos().subtract(cameraPos)));
                }
            }
            try (var mapped = uniforms.currentBuffer().map(false, true)) {
                Matrix4f mvp = new Matrix4f(projection).mul(modelView);
                if (Boolean.getBoolean("immptl.clientSmoke.audit_render") && drawCount < 3) {
                    Vec3 relative = portal.getOriginPos().subtract(cameraPos);
                    Vector4f center = mvp.transform(new Vector4f((float) relative.x, (float) relative.y, (float) relative.z, 1));
                    org.slf4j.LoggerFactory.getLogger("PortalGpuAudit").info(
                        "Portal draw camera={} origin={} clipCenter={} indices={} target={}x{} projection={} modelView={}",
                        cameraPos, portal.getOriginPos(), center, execute.indexCount(), texture.width, texture.height, projection, modelView);
                }
                Vec3 vx = portal.inverseTransformLocalVec(new Vec3(1, 0, 0));
                Vec3 vy = portal.inverseTransformLocalVec(new Vec3(0, 1, 0));
                Vec3 vz = portal.inverseTransformLocalVec(new Vec3(0, 0, 1));
                Vec3 translation = portal.inverseTransformPoint(RenderViewResources.lastViewCamera()).subtract(cameraPos);
                Matrix4f inversePortal = new Matrix4f()
                    .setColumn(0, new Vector4f((float) vx.x, (float) vx.y, (float) vx.z, 0))
                    .setColumn(1, new Vector4f((float) vy.x, (float) vy.y, (float) vy.z, 0))
                    .setColumn(2, new Vector4f((float) vz.x, (float) vz.y, (float) vz.z, 0))
                    .setColumn(3, new Vector4f((float) translation.x, (float) translation.y, (float) translation.z, 1));
                PortalDrawUniforms.write(mapped.data(), mvp, clip,
                    new Matrix4f(mvp).mul(inversePortal).mul(RenderViewResources.lastViewMvp().invert()),
                    portal.isFuseView(), RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
            }
            RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "Immersive Portals composition", target.getColorTextureView(), Optional.empty(),
                target.getDepthTextureView(), OptionalDouble.empty()
            )) {
                pass.setPipeline(PIPELINE);
                pass.setUniform("PortalDraw", uniforms.currentBuffer());
                pass.bindTexture("PortalTexture", texture.getColorTextureView(), sampler);
                pass.bindTexture("PortalDepth", texture.getDepthTextureView(), depthSampler);
                pass.setVertexBuffer(0, execute.vertexBuffer().slice());
                pass.setIndexBuffer(execute.indexBuffer(), execute.indexType());
                pass.drawIndexed(execute.indexCount(), 1, execute.firstIndex(), execute.baseVertex(), 0);
                drawCount++;
            }
            uniforms.rotate();
            if (Boolean.getBoolean("immptl.clientSmoke.audit_render") && drawCount > 30 && !capturedAuditTarget) {
                capturedAuditTarget = true;
                net.minecraft.client.Screenshot.takeScreenshot(texture, image -> {
                    try (image) {
                        java.nio.file.Path output = java.nio.file.Path.of(System.getProperty("immptl.clientSmoke.output"));
                        image.writeToFile(output.resolve("portal-destination-debug.png"));
                    }
                    catch (java.io.IOException e) {
                        throw new RuntimeException(e);
                    }
                });
            }
        }
        finally {
            vertices.endFrame();
        }
    }

    private static void ensureResources() {
        if (vertices == null) {
            vertices = new StagedVertexBuffer(() -> "Portal composition vertices", 4096);
            uniforms = new MappableRingBuffer(() -> "Portal composition matrices", 130, PortalDrawUniforms.SIZE);
            sampler = RenderSystem.getDevice().createSampler(
                AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty()
            );
            depthSampler = RenderSystem.getDevice().createSampler(
                AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.NEAREST, FilterMode.NEAREST, 1, OptionalDouble.empty()
            );
        }
    }

    public static GpuSampler sampler() {
        ensureResources();
        return sampler;
    }

    public static void close() {
        if (vertices != null) {
            vertices.close();
            uniforms.close();
            sampler.close();
            depthSampler.close();
            vertices = null;
            uniforms = null;
            sampler = null;
            depthSampler = null;
        }
    }
}
