package org.immersiveportals.verification;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.chunk_loading.PortalLoaderSmokeCheck;
import qouteall.imm_ptl.core.ducks.IEServerPlayerEntity;
import qouteall.imm_ptl.core.portal.LoadingIndicatorEntity;
import qouteall.imm_ptl.core.portal.PortalPlaceholderBlock;
import qouteall.imm_ptl.core.portal.nether_portal.FastBlockAccess;
import qouteall.imm_ptl.peripheral.dim_stack.DimStackManagement;
import qouteall.q_misc_util.my_util.IntBox;

import java.util.List;
import java.util.Map;

/** Review regressions checked on the disposable integrated world's server and client threads. */
public final class ReviewRepairSmokeCheck {
    public static void runIfEnabled(MinecraftServer server, ServerPlayer player) {
        DimStackRejectionSmokeCheck.runIfEnabled(server, player);
        if (!Boolean.getBoolean("immptl.clientSmoke.pr_repairs")) return;
        for (ServerLevel level : server.getAllLevels()) {
            expect(McHelper.getMinSectionY(level) == level.getMinSectionY(),
                "minimum section disagrees with world: " + level.dimension());
            expect(McHelper.getMaxSectionYExclusive(level) == level.getMaxSectionY() + 1,
                "exclusive section bound omits the top section: " + level.dimension());
            expect(McHelper.getYSectionNumber(level) == level.getSectionsCount(),
                "section count disagrees with world: " + level.dimension());
        }
        ServerLevel level = player.level();
        BlockPos top = new BlockPos(player.getBlockX(), level.getMaxY(), player.getBlockZ());
        var previous = level.getBlockState(top);
        try {
            expect(level.setBlock(top, Blocks.GOLD_BLOCK.defaultBlockState(), 2),
                "could not place top-section regression marker");
            int cx = top.getX() >> 4;
            int cz = top.getZ() >> 4;
            FastBlockAccess access = FastBlockAccess.from(level, cx, cx + 1,
                McHelper.getMinSectionY(level), McHelper.getMaxSectionYExclusive(level), cz, cz + 1);
            expect(access.getBlockState(top.getX(), top.getY(), top.getZ()).is(Blocks.GOLD_BLOCK),
                "portal frame search treated the top block as air");
            expect(access.getSection(cx, level.getMaxSectionY(), cz) != null,
                "portal frame search omitted the highest nonempty section");
        }
        finally {
            level.setBlock(top, previous, 2);
        }
        PortalStateSmokeCheck.run(level);
        PortalLoaderSmokeCheck.run(player);
        PlaceholderBlockSmokeCheck.run(PortalPlaceholderBlock.instance.defaultBlockState());
        CommandPermissionSmokeCheck.run(level, player);
        checkBedrockReplacement(level);
        LegacyGlobalPortalStorageSmokeCheck.run(server);
        checkForcedRemount(player);
        System.out.println("ImmPtl PR repair smoke passed: command/wand permissions, portal/mirror/overlay persistence, bounds, placeholder state, top-section access and ceiling bedrock replacement");
    }

    private static void checkForcedRemount(ServerPlayer player) {
        expect(!player.isPassenger(), "remount smoke requires a dismounted player");
        var vehicle = new ArmorStand(player.level(), player.getX(), player.getY(), player.getZ());
        var helper = (IEServerPlayerEntity) player;
        var previousPose = player.getPose();
        try {
            var cooldown = Entity.class.getDeclaredField("boardingCooldown");
            cooldown.setAccessible(true);
            int previousCooldown = cooldown.getInt(player);
            try {
                var teleportId = player.connection.getClass().getDeclaredField("awaitingTeleport");
                var pendingPosition = player.connection.getClass().getDeclaredField("awaitingPositionFromClient");
                teleportId.setAccessible(true);
                pendingPosition.setAccessible(true);
                int beforeMount = teleportId.getInt(player.connection);
                Object beforePosition = pendingPosition.get(player.connection);
                helper.ip_startRidingWithoutTeleportRequest(vehicle);
                expect(player.getVehicle() == vehicle, "initial force mount failed");
                expect(teleportId.getInt(player.connection) == beforeMount
                    && pendingPosition.get(player.connection) == beforePosition,
                    "remount helper must bypass ServerPlayer's extra teleport correction");
                helper.ip_stopRidingWithoutTeleportRequest();
                expect(cooldown.getInt(player) == 0, "26.2 Player.removeVehicle must clear the dismount cooldown");
                // Players clear the natural cooldown; inject one to verify the force contract too.
                cooldown.setInt(player, 60);
                expect(!player.startRiding(vehicle), "ordinary remount must fail during the boarding cooldown");
                beforeMount = teleportId.getInt(player.connection);
                beforePosition = pendingPosition.get(player.connection);
                helper.ip_startRidingWithoutTeleportRequest(vehicle);
                expect(player.getVehicle() == vehicle && vehicle.getPassengers().contains(player),
                    "dimension-change helper must force remount despite boarding cooldown");
                expect(teleportId.getInt(player.connection) == beforeMount
                    && pendingPosition.get(player.connection) == beforePosition,
                    "forced remount must not create an extra teleport correction");
            }
            finally {
                helper.ip_stopRidingWithoutTeleportRequest();
                cooldown.setInt(player, previousCooldown);
                player.setPose(previousPose);
            }
        }
        catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not verify forced remount", e);
        }
        System.out.println("ImmPtl forced remount smoke passed: no extra teleport correction, passenger relationship restored with an injected cooldown");
    }

    public static void runClientIfEnabled(Minecraft client) {
        if (!Boolean.getBoolean("immptl.clientSmoke.pr_repairs")) return;
        var chat = client.gui.hud.getChat();
        var chatState = chat.storeState();
        try {
            var message = Hud.class.getDeclaredField("overlayMessageString");
            var time = Hud.class.getDeclaredField("overlayMessageTime");
            var color = Hud.class.getDeclaredField("animateOverlayMessageColor");
            var messages = chatState.getClass().getDeclaredField("messages");
            message.setAccessible(true);
            time.setAccessible(true);
            color.setAccessible(true);
            messages.setAccessible(true);
            Object previousMessage = message.get(client.gui.hud);
            int previousTime = time.getInt(client.gui.hud);
            boolean previousColor = color.getBoolean(client.gui.hud);
            int chatCount = ((List<?>) messages.get(chatState)).size();
            try {
                var indicator = new LoadingIndicatorEntity(LoadingIndicatorEntity.entityType, client.level);
                indicator.setPos(client.player.position());
                indicator.setBox(new IntBox(client.player.blockPosition(), client.player.blockPosition()));
                for (int tick = 0; tick < 3; tick++) {
                    // Level advances entity age before tick(); this fixture is not spawned.
                    indicator.tickCount = 41 + tick;
                    Component status = Component.literal("Portal search smoke " + tick);
                    indicator.setText(status);
                    indicator.tick();
                    expect(status.equals(message.get(client.gui.hud)) && time.getInt(client.gui.hud) > 0,
                        "loading status must refresh the current HUD overlay on every tick");
                    expect(((List<?>) messages.get(chat.storeState())).size() == chatCount,
                        "repeated loading status must not append chat entries");
                }
            }
            finally {
                chat.restoreState(chatState);
                message.set(client.gui.hud, previousMessage);
                time.setInt(client.gui.hud, previousTime);
                color.setBoolean(client.gui.hud, previousColor);
            }
        }
        catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not inspect the loading status HUD", e);
        }
        System.out.println("ImmPtl loading indicator smoke passed: repeated status refreshes overlay and preserves chat history");
    }

    private static void checkBedrockReplacement(ServerLevel level) {
        var chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 128),
            PalettedContainerFactory.create(level.registryAccess()), null);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                chunk.setBlockState(new BlockPos(x, 0, z), Blocks.BEDROCK.defaultBlockState());
                chunk.setBlockState(new BlockPos(x, 127, z), Blocks.BEDROCK.defaultBlockState());
            }
        }
        BlockPos stone = new BlockPos(1, 64, 1);
        chunk.setBlockState(stone, Blocks.STONE.defaultBlockState());
        var previous = DimStackManagement.bedrockReplacementMap;
        try {
            DimStackManagement.bedrockReplacementMap = Map.of();
            DimStackManagement.replaceBedrock(level, chunk);
            expect(chunk.getBlockState(new BlockPos(0, 127, 0)).is(Blocks.BEDROCK),
                "unconfigured dimension must retain its bedrock");
            DimStackManagement.bedrockReplacementMap = Map.of(level.dimension(), Blocks.OBSIDIAN.defaultBlockState());
            DimStackManagement.replaceBedrock(level, chunk);
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    expect(chunk.getBlockState(new BlockPos(x, 0, z)).is(Blocks.OBSIDIAN)
                        && chunk.getBlockState(new BlockPos(x, 127, z)).is(Blocks.OBSIDIAN),
                        "replacement must include both floor and maximum valid ceiling Y at " + x + "," + z);
                }
            }
            expect(chunk.getBlockState(stone).is(Blocks.STONE), "replacement must preserve ordinary blocks");
        }
        finally {
            DimStackManagement.bedrockReplacementMap = previous;
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
