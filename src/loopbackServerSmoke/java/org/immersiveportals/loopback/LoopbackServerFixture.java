package org.immersiveportals.loopback;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.portal.Portal;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** All state belongs to the driver's new disposable directory and world. */
public final class LoopbackServerFixture implements ModInitializer {
    private static final BlockPos MARKER = new BlockPos(128, 200, 130);
    private final Path output = Path.of(System.getProperty("immptl.clientSmoke.output"));
    private boolean mutated;
    private boolean arrived;

    @Override
    public void onInitialize() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            var player = handler.player;
            if (!player.getGameProfile().name().equals("LoopbackSmoke") || server.isSingleplayer()
                || !server.getLocalIp().equals("127.0.0.1")) {
                throw new AssertionError("loopback fixture requires its offline test player and loopback dedicated server");
            }
            var destination = server.getLevel(Level.NETHER);
            for (int x = 124; x <= 132; x++) for (int z = 124; z <= 137; z++) {
                destination.setBlockAndUpdate(new BlockPos(x, 199, z), Blocks.STONE.defaultBlockState());
            }
            destination.setBlockAndUpdate(MARKER, Blocks.GOLD_BLOCK.defaultBlockState());
            var portal = new Portal(Portal.ENTITY_TYPE, player.level());
            portal.setPos(player.position().add(0, player.getEyeHeight(), 3));
            portal.setOrientationAndSize(new Vec3(-1, 0, 0), new Vec3(0, 1, 0), 4, 4);
            portal.setDestinationDimension(Level.NETHER);
            portal.setDestination(new Vec3(128.5, 200 + player.getEyeHeight(), 128.5));
            portal.setCommandsOnTeleported(List.of("tag @s add loopback_crossed"));
            if (!player.level().addFreshEntity(portal)) throw new AssertionError("portal fixture rejected");
            write("server-play.properties", "pid=" + ProcessHandle.current().pid() + "\nplayer=" + player.getUUID()
                + "\nportal=" + portal.getUUID() + "\nremote=" + handler.getRemoteAddress() + "\n");
            System.out.println("IMMPTL_LOOPBACK_SERVER_PLAY pid=" + ProcessHandle.current().pid());
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!mutated && Files.exists(output.resolve("mutate.request"))) {
                mutated = true;
                if (!Boolean.getBoolean("immptl.loopbackSmoke.dropUpdate")) {
                    server.getLevel(Level.NETHER).setBlockAndUpdate(MARKER, Blocks.DIAMOND_BLOCK.defaultBlockState());
                    System.out.println("IMMPTL_LOOPBACK_ORDINARY_SERVER_MUTATION");
                }
            }
            if (!arrived && server.getPlayerList().getPlayers().stream().anyMatch(player ->
                player.level().dimension() == Level.NETHER && player.entityTags().contains("loopback_crossed"))) {
                arrived = true;
                write("server-arrival.properties", "portalCallback=true\n");
                System.out.println("IMMPTL_LOOPBACK_PORTAL_PACKET_ACCEPTED");
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            write("server-disconnect.properties", "player=" + handler.player.getUUID() + "\n");
            System.out.println("IMMPTL_LOOPBACK_SERVER_DISCONNECT");
        });
    }

    private void write(String name, String contents) {
        try {
            Files.createDirectories(output);
            Files.writeString(output.resolve(name), contents);
        }
        catch (IOException e) {
            throw new AssertionError("could not record dedicated fixture evidence", e);
        }
    }
}
