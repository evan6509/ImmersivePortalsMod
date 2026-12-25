package org.immersiveportals.verification;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.Level;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.platform_specific.IPConfig;
import qouteall.imm_ptl.core.portal.global_portals.GlobalPortalStorage;
import qouteall.imm_ptl.core.portal.global_portals.VerticalConnectingPortal;
import qouteall.imm_ptl.peripheral.dim_stack.DimStackEntry;
import qouteall.imm_ptl.peripheral.dim_stack.DimStackInfo;
import qouteall.imm_ptl.peripheral.dim_stack.DimStackManagement;
import qouteall.q_misc_util.Helper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** Real server RPC endpoint, real global portals, and observational response capture. */
public final class DimStackRejectionSmokeCheck {
    private static UUID observedPlayer;
    private static final List<String> messages = new ArrayList<>();

    public static void observeResponse(ServerPlayer player, Component message) {
        if (!player.getUUID().equals(observedPlayer)) return;
        messages.add(message.getContents() instanceof TranslatableContents translated
            ? translated.getKey() : message.getString());
    }

    public static void runIfEnabled(MinecraftServer server, ServerPlayer player) {
        if (!Boolean.getBoolean("immptl.clientSmoke.stackRejection")) return;
        expect(server.isSameThread() && !server.isDedicatedServer(), "requires integrated server thread");
        expect(!DimStackManagement.hasDimStackPortal(server), "fixture must start without a stack");
        for (var level : server.getAllLevels()) {
            expect(GlobalPortalStorage.get(level).data.isEmpty()
                && GlobalPortalStorage.get(level).bedrockReplacement == null, "fixture has existing global state");
        }
        // A world without a replacement is listed with null.
        expect(DimStackManagement.bedrockReplacementMap.values().stream().allMatch(java.util.Objects::isNull), "fixture has existing bedrock map");
        boolean allow = server.getWorldData().isAllowCommands();
        boolean allowAll = server.getPlayerList().isAllowCommandsForAllPlayers();
        Map<String, Object> evidence = new LinkedHashMap<>();
        List<Map<String, Object>> transactions = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        evidence.put("serverThread", Thread.currentThread().getName());
        evidence.put("integrated", true);
        evidence.put("endpoint", "DimStackManagement.RemoteCallables.serverSetupDimStack");
        evidence.put("transactions", transactions);
        try {
            server.getWorldData().setAllowCommands(true);
            server.getPlayerList().setAllowCommandsForAllPlayers(true);
            expect(player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER), "real player lacks permission");
            observedPlayer = player.getUUID();
            for (String rejection : List.of("missing-dimension", "connection-conflict")) {
                submit(player, baseline());
                Snapshot before = snapshot(server);
                expect(before.portalCount() == 2 && before.bedrockMap().size() == 2
                    && messages.contains("imm_ptl.dim_stack_established"), "valid baseline was not established");
                DimStackInfo invalid = rejection.equals("missing-dimension")
                    ? new DimStackInfo(List.of(new DimStackEntry(Level.OVERWORLD),
                        new DimStackEntry(Helper.dimIdToKey("immptl_phase21:missing"))), false, false)
                    : new DimStackInfo(List.of(new DimStackEntry(Level.OVERWORLD), new DimStackEntry(Level.NETHER),
                        new DimStackEntry(Level.OVERWORLD), new DimStackEntry(Level.END)), false, false);
                submit(player, invalid);
                Snapshot after = snapshot(server);
                boolean preserved = before.equals(after);
                boolean failureReported = messages.stream().anyMatch(m -> m.contains("Failed to apply dimension stack"));
                boolean falseSuccess = messages.contains("imm_ptl.dim_stack_established");
                Map<String, Object> transaction = new LinkedHashMap<>();
                transaction.put("case", rejection);
                transaction.put("before", before);
                transaction.put("after", after);
                transaction.put("responses", List.copyOf(messages));
                transaction.put("exactStatePreserved", preserved);
                transaction.put("failureReported", failureReported);
                transaction.put("falseSuccess", falseSuccess);
                transactions.add(transaction);
                if (!preserved || !failureReported || falseSuccess) failures.add(rejection);
            }
            Snapshot prior = snapshot(server);
            DimStackEntry top = new DimStackEntry(Level.OVERWORLD);
            DimStackEntry bottom = new DimStackEntry(Level.END);
            top.bedrockReplacementStr = "minecraft:stone";
            bottom.bedrockReplacementStr = "minecraft:stone";
            bottom.scale = 0.5;
            bottom.horizontalRotation = 90;
            submit(player, new DimStackInfo(List.of(top, bottom), false, false));
            Snapshot replacement = snapshot(server);
            boolean valid = replacement.portalCount() == 2 && !replacement.equals(prior)
                && replacement.bedrockMap().size() == 2
                && replacement.bedrockMap().values().stream().allMatch(v -> v.contains("minecraft:stone"))
                && messages.contains("imm_ptl.dim_stack_established")
                && messages.stream().noneMatch(m -> m.contains("Failed to apply"));
            evidence.put("validReplacementBefore", prior);
            evidence.put("validReplacementAfter", replacement);
            evidence.put("validReplacementResponses", List.copyOf(messages));
            evidence.put("validReplacementSucceeded", valid);
            expect(valid, "valid replacement failed");
            evidence.put("rejectionFailures", failures);
            evidence.put("passed", failures.isEmpty());
            expect(failures.isEmpty(), "dimension stack rejection damaged state and/or reported success: " + failures);
            System.out.println("ImmPtl Phase21 stack rejection passed: exact UUIDs/transforms/storage/bedrock/config preserved for missing dimension and connection conflict; valid replacement succeeded");
        }
        finally {
            // Remove through the same real server endpoint, before other fixture checks render.
            DimStackManagement.RemoteCallables.serverRemoveDimStack(player);
            observedPlayer = null;
            server.getPlayerList().setAllowCommandsForAllPlayers(allowAll);
            server.getWorldData().setAllowCommands(allow);
            evidence.put("cleanupPortalCount", snapshot(server).portalCount());
            try {
                Path output = Path.of(System.getProperty("immptl.clientSmoke.output"));
                Files.createDirectories(output);
                Files.writeString(output.resolve("phase21-stack-rejection.json"), IPGlobal.gson.toJson(evidence));
            }
            catch (Exception error) { throw new RuntimeException("cannot preserve Phase21 evidence", error); }
        }
    }

    private static DimStackInfo baseline() {
        return new DimStackInfo(List.of(new DimStackEntry(Level.OVERWORLD), new DimStackEntry(Level.NETHER)), false, false);
    }

    private static void submit(ServerPlayer player, DimStackInfo info) {
        messages.clear();
        DimStackManagement.RemoteCallables.serverSetupDimStack(player, info);
    }

    private record Snapshot(Map<String, CompoundTag> storage, Map<String, String> portals,
                            Map<String, String> bedrockMap, String preset, String configSha256, int portalCount) {}

    private static Snapshot snapshot(MinecraftServer server) {
        Map<String, CompoundTag> storage = new TreeMap<>();
        Map<String, String> portals = new TreeMap<>();
        Map<String, String> bedrock = new TreeMap<>();
        for (var level : server.getAllLevels()) {
            var gps = GlobalPortalStorage.get(level);
            storage.put(level.dimension().identifier().toString(), gps.save(level.registryAccess()).copy());
            for (var portal : gps.data) {
                expect(portal instanceof VerticalConnectingPortal, "unexpected non-stack global portal");
                portals.put(portal.getUUID().toString(), portal.getPortalState().toTag().toString());
            }
        }
        DimStackManagement.bedrockReplacementMap.forEach((key, value) ->
            bedrock.put(key.identifier().toString(), String.valueOf(value)));
        try {
            Path config = FabricLoader.getInstance().getConfigDir().resolve("immersive_portals.json");
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(config)));
            return new Snapshot(storage, portals, bedrock, IPGlobal.gson.toJson(IPConfig.getConfig().dimStackPreset),
                hash, portals.size());
        }
        catch (Exception error) { throw new RuntimeException(error); }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
