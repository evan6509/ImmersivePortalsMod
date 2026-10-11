package org.immersiveportals.verification;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.commands.PortalDebugCommands;

import java.lang.reflect.Method;
import java.util.Map;

/** Checks actual debug command requirements without executing commands or starting a server. */
public final class CommandPermissionCheck {
    private static int assertions;

    public static void main(String[] args) throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        LiteralArgumentBuilder<CommandSourceStack> builder = Commands.literal("portal");
        Method register = PortalDebugCommands.class.getDeclaredMethod(
            "registerDebugCommands", LiteralArgumentBuilder.class);
        register.setAccessible(true);
        register.invoke(null, builder);
        CommandNode<CommandSourceStack> root = builder.build();

        // Thresholds preserved from the original pre-port command registrations.
        Map<String, Integer> thresholds = Map.ofEntries(
            Map.entry("profile/set_lag_logging_threshold", 4),
            Map.entry("profile/gc", 4),
            Map.entry("create_command_stick", 2),
            Map.entry("erase_chunk", 3),
            Map.entry("report_chunk_loaders", 3),
            Map.entry("report_server_entities_nearby", 3),
            Map.entry("report_loaded_portals", 3),
            Map.entry("is_chunk_loaded", 2),
            Map.entry("report_chunk_at", 2),
            Map.entry("list_portals", 3),
            Map.entry("report_resource_consumption", 2),
            Map.entry("report_chunk_ticket_stat", 2),
            Map.entry("report_per_player_chunk_loading", 2),
            Map.entry("save_all_chunks", 2),
            Map.entry("simplify_portal_mesh", 2),
            Map.entry("check_biome_registry", 3)
        );

        for (var entry : thresholds.entrySet()) {
            CommandNode<CommandSourceStack> node = root;
            for (String part : entry.getKey().split("/")) {
                node = node.getChild(part);
                expect(node != null, "missing actual debug command: " + entry.getKey());
            }
            for (int level = 0; level <= 4; level++) {
                PermissionSet permissions = LevelBasedPermissionSet.forLevel(PermissionLevel.byId(level));
                expect(node.canUse(source(permissions)) == (level >= entry.getValue()),
                    entry.getKey() + " changed its original level " + entry.getValue() + " threshold at " + level);
            }
            Permission required = switch (entry.getValue()) {
                case 2 -> Permissions.COMMANDS_GAMEMASTER;
                case 3 -> Permissions.COMMANDS_ADMIN;
                case 4 -> Permissions.COMMANDS_OWNER;
                default -> throw new AssertionError("unexpected threshold");
            };
            expect(node.canUse(source(permission -> permission.equals(required))),
                entry.getKey() + " must accept capability-only permission sets");
            expect(!node.canUse(source(PermissionSet.NO_PERMISSIONS)),
                entry.getKey() + " must reject sources without its capability");
            expect(node.canUse(source(PermissionSet.ALL_PERMISSIONS)),
                entry.getKey() + " must remain available to all-permission sources");
        }
        System.out.println("Command permission verification passed: " + assertions + " assertions");
    }

    private static CommandSourceStack source(PermissionSet permissions) {
        // Only canUse() reads this source. No level, server or entity is needed.
        return new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null,
            permissions, "permission-check", Component.literal("permission-check"), null, null);
    }

    private static void expect(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
