package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.portal.Portal;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** One actual third aperture; no arbitrary-depth or simultaneous sibling claim. */
final class DeeperPortalSmokeCheck {
    static void runIfEnabled(ClientGameTestContext context, TestSingleplayerContext world, UUID root, UUID child, Path output, int timeout) {
        if (!Boolean.getBoolean("immptl.clientSmoke.deeper")) return;
        UUID id = world.getServer().computeOnServer(server -> {
            var level = server.overworld();
            for (int x = 44; x <= 52; x++) for (int y = 198; y <= 206; y++) {
                level.setBlockAndUpdate(new BlockPos(x, y, 17), Blocks.CONCRETE.pick(DyeColor.RED).defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x, y, 18), Blocks.SEA_LANTERN.defaultBlockState());
            }
            Portal portal = new Portal(Portal.ENTITY_TYPE, level);
            portal.setPos(new Vec3(32.5, 202, 12.5));
            portal.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 1.5, 1.5);
            portal.setDestinationDimension(Level.OVERWORLD);
            portal.setDestination(new Vec3(48.5, 202, 12.5));
            if (!level.addFreshEntity(portal)) throw new AssertionError("third aperture rejected by server");
            return portal.getUUID();
        });
        int limit = context.computeOnClient(client -> IPGlobal.maxPortalLayer);
        int budget = context.computeOnClient(client -> IPGlobal.portalRenderLimit);
        Throwable primary = null;
        try {
            context.runOnClient(client -> { IPGlobal.maxPortalLayer = 3; IPGlobal.portalRenderLimit = 3; });
            context.waitFor(client -> find(client.level, id) != null
                && client.level.getBlockState(new BlockPos(48, 202, 17)).is(Blocks.CONCRETE.pick(DyeColor.RED)), timeout);
            context.waitTicks(80);
            int red = frame(context, output, "aperture");
            if (red < 500) throw new AssertionError("third aperture missing from actual child image: red=" + red);
            ThirdDepthFailureSmokeCheck.runIfEnabled(context, root, child, id, output, timeout);
            ThirdDepthExtractSmokeCheck.runIfEnabled(context, root, child, id, output, timeout);
            context.runOnClient(client -> IPGlobal.maxPortalLayer = 2);
            context.waitTicks(4);
            int capped = frame(context, output, "depth-capped");
            if (capped > 20) throw new AssertionError("third depth cap retained grandchild pixels");
            context.runOnClient(client -> { IPGlobal.maxPortalLayer = 3; IPGlobal.portalRenderLimit = 2; });
            context.waitTicks(4);
            int budgetCapped = frame(context, output, "budget-capped");
            if (budgetCapped > 20) throw new AssertionError("third render budget retained grandchild pixels");
            context.runOnClient(client -> IPGlobal.portalRenderLimit = 3);
            context.waitTicks(4);
            int reused = frame(context, output, "restored");
            if (reused < 500) throw new AssertionError("third depth reuse lost grandchild image");
            world.getServer().runOnServer(server -> server.overworld().getEntity(id).discard());
            context.waitFor(client -> find(client.level, id) == null, timeout);
            context.waitTicks(4);
            int removed = frame(context, output, "removed");
            if (removed > 20) throw new AssertionError("third aperture removal retained pixels");
            try {
                Files.writeString(output.resolve("deeper-portal-report.txt"), "PASS: one third rectangular aperture through Overworld -> Nether -> Overworld -> Overworld\n"
                    + "red=" + red + "\ndepthCapRed=" + capped + "\nbudgetCapRed=" + budgetCapped
                    + "\nrestoredRed=" + reused + "\nremovedRed=" + removed
                    + "\nscope=three translation-only apertures, actual game composition/cap/budget/removal/reuse; no arbitrary recursion/siblings/failure ownership claim\n");
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        } catch (RuntimeException | Error e) { primary = e; throw e; }
        finally {
            var cleanup = new PortalTraversalSmokeCheck.CleanupFailureCollector();
            cleanup.attempt(() -> context.runOnClient(client -> { IPGlobal.maxPortalLayer = limit; IPGlobal.portalRenderLimit = budget; }));
            cleanup.attempt(() -> world.getServer().runOnServer(server -> {
                var entity = server.overworld().getEntity(id); if (entity != null) entity.discard();
            }));
            cleanup.attempt(() -> context.waitFor(client -> find(client.level, id) == null, timeout));
            if (primary != null) cleanup.suppressInto(primary); else cleanup.throwIfAny();
        }
        System.out.println("ImmPtl third aperture composition smoke passed");
    }

    private static Portal find(net.minecraft.client.multiplayer.ClientLevel level, UUID id) {
        for (var entity : level.entitiesForRendering()) if (entity instanceof Portal portal && entity.getUUID().equals(id)) return portal;
        return null;
    }
    private static int frame(ClientGameTestContext context, Path output, String name) {
        Path path = context.takeScreenshot(TestScreenshotOptions.of("deeper-" + name).disableCounterPrefix()
            .withDestinationDir(output).withSize(960, 540));
        try {
            var image = ImageIO.read(path.toFile()); int red = 0, blue = 0, magenta = 0;
            for (int y = 120; y < 330; y++) for (int x = 280; x < 680; x++) {
                int rgb = image.getRGB(x, y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                if (r > 45 && r > g * 1.7 && r > b * 1.7) {
                    if (x < 450 || x >= 510 || y < 240 || y >= 305) throw new AssertionError("third color escaped grandchild opening");
                    red++;
                }
                if (b > 40 && b > r * 1.5 && b > g * 1.5) blue++;
                if (r > 55 && b > 45 && r > g * 1.7 && b > g * 1.5) magenta++;
            }
            if (blue < 1000 || magenta < 10000) throw new AssertionError("third aperture lost parent/child surrounds");
            return red;
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }
}
