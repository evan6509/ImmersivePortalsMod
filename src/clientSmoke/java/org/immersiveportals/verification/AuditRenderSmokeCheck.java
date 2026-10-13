package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.render.PortalGpuRenderer;
import qouteall.imm_ptl.core.render.RenderViewResources;
import qouteall.imm_ptl.core.render.context_management.PortalRendering;
import qouteall.imm_ptl.core.render.context_management.WorldRenderInfo;
import qouteall.imm_ptl.core.render.context_management.RenderStates;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Real cross-dimension extraction, GPU drawing and texture-mask composition. */
public final class AuditRenderSmokeCheck {
    private AuditRenderSmokeCheck() {}

    public record Session(Path report, int draws, int views) {}

    public static Session runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.audit_repairs") && !Boolean.getBoolean("immptl.clientSmoke.audit_render")) return null;
        Path output = Path.of(System.getProperty("immptl.clientSmoke.output",
            FabricLoader.getInstance().getGameDir().resolve("verification").toString()));
        Fixture fixture = world.getServer().computeOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var source = player.level();
            var end = server.getLevel(Level.END);
            Vec3 origin = player.getEyePosition().add(4, 0, 0);
            Vec3 destination = new Vec3(0, 80, 0);
            for (int y = 77; y <= 84; y++) {
                for (int z = -4; z <= 4; z++) {
                    for (int x = -6; x <= 6; x++) {
                        end.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            for (int y = 78; y <= 82; y++) {
                for (int z = -2; z <= 2; z++) {
                    end.setBlockAndUpdate(new BlockPos(3, y, z), Blocks.DIAMOND_BLOCK.defaultBlockState());
                }
            }
            BlockPos center = BlockPos.containing(origin);
            for (int x = 2; x <= 6; x++) {
                for (int y = -3; y <= 3; y++) {
                    for (int z = -3; z <= 3; z++) {
                        source.setBlockAndUpdate(player.blockPosition().offset(x, y + 1, z), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            Portal portal = Portal.ENTITY_TYPE.create(source, EntitySpawnReason.COMMAND);
            expect(portal != null, "could not create GPU portal fixture");
            portal.setOriginPos(origin);
            portal.setDestinationDimension(Level.END);
            portal.setDestination(destination);
            portal.setOrientationAndSize(new Vec3(0, 0, 1), new Vec3(0, 1, 0), 4, 4);
            source.addFreshEntity(portal);
            Portal sibling = Portal.ENTITY_TYPE.create(source, EntitySpawnReason.COMMAND);
            expect(sibling != null, "could not create portal budget sibling");
            sibling.setOriginPos(origin.add(0, 0, 3));
            sibling.setDestinationDimension(Level.END);
            sibling.setDestination(destination);
            sibling.setOrientationAndSize(new Vec3(0, 0, 1), new Vec3(0, 1, 0), 2, 2);
            source.addFreshEntity(sibling);
            return new Fixture(portal.getUUID(), sibling.getUUID(), new BlockPos(3, 80, 0));
        });
        int oldLimit = context.computeOnClient(client -> IPGlobal.portalRenderLimit);
        int initialDraws = context.computeOnClient(client -> {
            IPGlobal.portalRenderLimit = 1;
            client.options.setCameraType(CameraType.FIRST_PERSON);
            client.player.setYRot(-90);
            client.player.setXRot(0);
            client.player.yRotO = -90;
            client.player.xRotO = 0;
            return PortalGpuRenderer.drawCount;
        });
        context.waitFor(client -> client.level != null && client.level.entitiesForRendering().iterator().hasNext()
            && ClientWorldLoader.getWorld(Level.END).getBlockState(fixture.marker()).is(Blocks.DIAMOND_BLOCK)
            && PortalGpuRenderer.drawCount > initialDraws && RenderViewResources.cachedViewCount() > 0, timeout);
        context.waitTicks(60);
        Path screenshot = context.takeScreenshot(TestScreenshotOptions.of("client-portal-gpu")
            .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        try {
            var image = ImageIO.read(screenshot.toFile());
            int cyan = 0;
            for (int y = image.getHeight() / 4; y < image.getHeight() * 3 / 4; y++) {
                for (int x = image.getWidth() / 4; x < image.getWidth() * 3 / 4; x++) {
                    int color = image.getRGB(x, y);
                    int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
                    if (green > 45 && blue > 45 && green > red * 1.25 && blue > red * 1.25) cyan++;
                }
            }
            expect(cyan > 250, "GPU portal frame did not show its destination diamond marker; cyan pixels=" + cyan);
            int draws = context.computeOnClient(client -> PortalGpuRenderer.drawCount - initialDraws);
            int views = context.computeOnClient(client -> {
                expect(client.level.dimension() == Level.OVERWORLD && client.player.level() == client.level,
                    "drawing a portal moved the physical player/world");
                expect(!PortalRendering.isRendering() && !WorldRenderInfo.isRendering(), "portal drawing left an active scope");
                expect(RenderStates.getRenderedPortalNum() <= 1, "visible siblings exceeded the one-portal GPU budget");
                IPGlobal.portalRenderLimit = oldLimit;
                return RenderViewResources.cachedViewCount();
            });
            Files.writeString(output.resolve("audit-render-report.txt"),
                "PASS: real cross-dimension portal extraction, GPU destination marker and texture-mask composition\n"
                    + "draws=" + draws + "\nviews=" + views + "\ncyanPixels=" + cyan + "\nscreenshot=" + screenshot + "\n");
            world.getServer().runOnServer(server -> {
                var entity = server.getLevel(Level.OVERWORLD).getEntity(fixture.portal());
                if (entity != null) entity.discard();
                var sibling = server.getLevel(Level.OVERWORLD).getEntity(fixture.sibling());
                if (sibling != null) sibling.discard();
            });
            return new Session(output.resolve("audit-render-report.txt"), draws, views);
        }
        catch (java.io.IOException e) {
            throw new AssertionError("could not inspect GPU portal frame", e);
        }
    }

    public static void assertCleanedUp(ClientGameTestContext context, Session session) {
        if (session == null) return;
        context.runOnClient(client -> expect(RenderViewResources.cachedViewCount() == 0,
            "per-view renderers and extractors survived disconnect"));
    }

    private record Fixture(UUID portal, UUID sibling, BlockPos marker) {}

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
