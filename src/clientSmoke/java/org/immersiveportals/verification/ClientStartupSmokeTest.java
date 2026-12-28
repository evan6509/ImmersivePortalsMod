package org.immersiveportals.verification;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import qouteall.imm_ptl.core.IPCGlobal;
import qouteall.imm_ptl.core.miscellaneous.IPortalInitialScreen;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/** Runs only in the separate clientSmoke verification mod, with a real GPU. */
public final class ClientStartupSmokeTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.waitFor(client -> client.isGameLoadFinished() && client.gui.overlay() == null);
        // The official test harness disables accessibility onboarding at startup.
        // Complete the mod's own four-page onboarding in this isolated run's config.
        if (context.computeOnClient(client -> client.gui.screen() instanceof IPortalInitialScreen)) {
            for (int page = 0; page < 4; page++) {
                context.clickScreenButton("iportal.initial_screen.i_know");
                context.waitTick();
            }
        }
        context.waitForScreen(TitleScreen.class);
        context.runOnClient(client -> {
            expect(FabricLoader.getInstance().isModLoaded("immersive_portals"), "main mod was not loaded");
            expect(BuiltInRegistries.ENTITY_TYPE.containsKey(
                Identifier.fromNamespaceAndPath("immersive_portals", "portal")
            ), "portal entity registration did not run");
            expect(IPCGlobal.renderer != null && IPCGlobal.rendererUsingStencil != null
                && IPCGlobal.rendererUsingFrameBuffer != null, "client renderer initialization did not finish");
            expect(client.getResourceManager().getResource(
                Identifier.fromNamespaceAndPath("immersive_portals", "lang/en_us.json")
            ).isPresent(), "mod language resources were not loaded");
            expect(client.getResourceManager().getResource(
                Identifier.fromNamespaceAndPath("immersive_portals", "shaders/core/portal_area.vsh")
            ).isPresent(), "portal shader resources were not loaded");
            expect(client.level == null && !client.gui.screen().children().isEmpty(),
                "title screen was not initialized with controls");
        });
        context.waitTicks(40); // Let the initial title fade complete before capturing it.

        Path output = Path.of(System.getProperty(
            "immptl.clientSmoke.output", FabricLoader.getInstance().getGameDir().resolve("verification").toString()
        ));
        Path screenshot = context.takeScreenshot(TestScreenshotOptions.of("client-title")
            .disableCounterPrefix().withDestinationDir(output).withSize(960, 540));
        try {
            BufferedImage image = ImageIO.read(screenshot.toFile());
            expect(image != null && image.getWidth() == 960 && image.getHeight() == 540,
                "GPU frame capture did not produce the requested image");
            Set<Integer> colors = new HashSet<>();
            for (int y = 0; y < image.getHeight() && colors.size() < 16; y += 8) {
                for (int x = 0; x < image.getWidth() && colors.size() < 16; x += 8) {
                    colors.add(image.getRGB(x, y) & 0x00FFFFFF);
                }
            }
            expect(colors.size() >= 16, "captured title frame was blank or nearly uniform");
            context.runOnClient(client -> {
                expect(client.isGameLoadFinished() && client.gui.overlay() == null
                    && client.gui.screen() instanceof TitleScreen, "client left the loaded title screen during capture");
            });
            Files.writeString(output.resolve("report.txt"),
                "PASS: mod registration, client renderer initialization, resources, title controls and GPU frame capture\n"
                    + "screen=net.minecraft.client.gui.screens.TitleScreen\n"
                    + "screenshot=" + screenshot.toAbsolutePath() + "\n"
                    + "size=" + image.getWidth() + "x" + image.getHeight() + "\n"
                    + "sampledDistinctColorsAtLeast=" + colors.size() + "\n");
            System.out.println("ImmPtl client startup smoke passed: " + screenshot.toAbsolutePath());
        }
        catch (IOException e) {
            throw new AssertionError("Could not verify or report the captured client frame", e);
        }
        // The Fabric runner verifies the final title screen and stops Minecraft
        // on its client thread after all tests, including when an assertion fails.
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
