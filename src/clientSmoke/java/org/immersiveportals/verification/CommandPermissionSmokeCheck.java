package org.immersiveportals.verification;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.platform_specific.IPConfig;
import qouteall.imm_ptl.peripheral.CommandStickItem;
import qouteall.imm_ptl.peripheral.wand.PortalWandInteraction;

import java.util.List;

/** Exercises the real command source paths using harmless commands in a disposable integrated world. */
public final class CommandPermissionSmokeCheck {
    private static final String COMMAND = "immptl_permission_smoke";

    /** Call on the disposable integrated server's thread after its player joins. */
    public static void run(ServerLevel level, ServerPlayer player) {
        var server = level.getServer();
        expect(server.isSameThread(), "permission smoke must run on the server thread");
        expect(player.level() == level, "permission smoke player is in a different level");
        expect(server.getPlayerList().getOps().get(player.nameAndId()) == null,
            "permission smoke requires the disposable world's player to have no stored operator entry");
        expect(server.getCommands().getDispatcher().getRoot().getChild(COMMAND) == null,
            "permission smoke fixture already registered");

        int[] executions = new int[3];
        Entity[] expectedEntity = new Entity[1];
        boolean[] expectedSilent = new boolean[1];
        server.getCommands().getDispatcher().register(Commands.literal(COMMAND)
            .then(Commands.literal("gamemaster")
                .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                .executes(context -> {
                    checkSource(context.getSource(), expectedEntity[0], expectedSilent[0], level);
                    executions[0]++;
                    return 1;
                }))
            .then(Commands.literal("admin")
                .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_ADMIN))
                .executes(context -> { executions[1]++; return 1; }))
            .then(Commands.literal("owner")
                .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_OWNER))
                .executes(context -> { executions[2]++; return 1; })));

        boolean originalAllowCommands = server.getWorldData().isAllowCommands();
        boolean originalAllowAll = server.getPlayerList().isAllowCommandsForAllPlayers();
        boolean originalEase = IPGlobal.easeCommandStickPermission;
        GameType originalMode = player.gameMode();
        ItemStack originalHand = player.getItemInHand(InteractionHand.MAIN_HAND);
        try {
            server.getWorldData().setAllowCommands(false);
            server.getPlayerList().setAllowCommandsForAllPlayers(false);
            IPGlobal.easeCommandStickPermission = true;
            player.setGameMode(GameType.CREATIVE);
            expect(player.isCreative(), "permission smoke player must be creative");
            expect(!player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER),
                "permission smoke player must begin without gamemaster permission");

            List<String> commands = List.of(COMMAND + " gamemaster", COMMAND + " admin", COMMAND + " owner");
            expectedEntity[0] = player;
            for (String command : commands) {
                ItemStack stick = new ItemStack(CommandStickItem.instance);
                stick.set(CommandStickItem.COMPONENT_TYPE, new CommandStickItem.Data(
                    command, "immptl.permission_smoke", List.of()));
                player.setItemInHand(InteractionHand.MAIN_HAND, stick);
                CommandStickItem.instance.use(level, player, InteractionHand.MAIN_HAND);
            }
            expectExecutions(executions, 1, "nonoperator command stick");

            expectedSilent[0] = true;
            McHelper.invokeCommandAs(player, commands);
            expectExecutions(executions, 2, "nonoperator teleport-triggered command");

            ArmorStand ordinaryEntity = new ArmorStand(level, player.getX(), player.getY(), player.getZ());
            expect(!ordinaryEntity.createCommandSourceStackForNameResolution(level).permissions()
                .hasPermission(Permissions.COMMANDS_GAMEMASTER),
                "ordinary entity fixture must begin without gamemaster permission");
            expectedEntity[0] = ordinaryEntity;
            McHelper.invokeCommandAs(ordinaryEntity, commands);
            expectExecutions(executions, 3, "nonplayer teleport-triggered command");
            expect(!player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER),
                "executing stored commands must not elevate the player's own permissions");
            checkWandPermissions(player);
        }
        finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, originalHand);
            player.setGameMode(originalMode);
            IPGlobal.easeCommandStickPermission = originalEase;
            server.getPlayerList().setAllowCommandsForAllPlayers(originalAllowAll);
            server.getWorldData().setAllowCommands(originalAllowCommands);
        }
        System.out.println("ImmPtl command permission smoke passed: nonoperator creative stick, "
            + "player/entity teleport command elevation, admin/owner denial, sender preservation and wand thresholds");
    }

    private static void checkWandPermissions(ServerPlayer player) {
        var ops = player.level().getServer().getPlayerList().getOps();
        boolean originalCreative = IPGlobal.easeCreativePermission;
        boolean originalSurvival = IPConfig.getConfig().portalWandUsableOnSurvivalMode;
        try {
            var allowed = PortalWandInteraction.class.getDeclaredMethod("canPlayerUsePortalWand", ServerPlayer.class);
            allowed.setAccessible(true);
            IPGlobal.easeCreativePermission = false;
            IPConfig.getConfig().portalWandUsableOnSurvivalMode = false;
            player.setGameMode(GameType.SURVIVAL);
            ops.add(new ServerOpListEntry(player.nameAndId(), LevelBasedPermissionSet.MODERATOR, false));
            expect(player.level().getServer().getPlayerList().isOp(player.nameAndId())
                && !player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER),
                "wand fixture must be a level-1 operator without gamemaster capability");
            expect(!(boolean) allowed.invoke(null, player), "survival moderator must not gain wand access");
            ops.add(new ServerOpListEntry(player.nameAndId(), LevelBasedPermissionSet.GAMEMASTER, false));
            expect((boolean) allowed.invoke(null, player), "survival gamemaster must retain wand access");
            ops.remove(player.nameAndId());
            expect(!(boolean) allowed.invoke(null, player), "ordinary survival player must be denied by default");
            IPConfig.getConfig().portalWandUsableOnSurvivalMode = true;
            expect((boolean) allowed.invoke(null, player), "configured survival exception must retain wand access");
            IPConfig.getConfig().portalWandUsableOnSurvivalMode = false;
            player.setGameMode(GameType.CREATIVE);
            expect(!(boolean) allowed.invoke(null, player), "creative exception must respect its setting");
            IPGlobal.easeCreativePermission = true;
            expect((boolean) allowed.invoke(null, player), "configured creative exception must retain wand access");
        }
        catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not check the wand permission gate", e);
        }
        finally {
            ops.remove(player.nameAndId());
            IPGlobal.easeCreativePermission = originalCreative;
            IPConfig.getConfig().portalWandUsableOnSurvivalMode = originalSurvival;
        }
    }

    private static void checkSource(CommandSourceStack source, Entity entity, boolean silent, ServerLevel level) {
        expect(source.getEntity() == entity && source.getLevel() == level
            && source.getPosition().equals(entity.position()),
            "stored command source must preserve the entity, dimension and position");
        expect(source.isSilent() == silent, "stored command source changed output suppression");
        expect(!source.permissions().hasPermission(Permissions.COMMANDS_ADMIN)
            && !source.permissions().hasPermission(Permissions.COMMANDS_OWNER),
            "stored command source must stop at gamemaster permission");
    }

    private static void expectExecutions(int[] executions, int gamemaster, String path) {
        expect(executions[0] == gamemaster && executions[1] == 0 && executions[2] == 0,
            path + " must execute gamemaster commands and reject admin/owner commands");
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
