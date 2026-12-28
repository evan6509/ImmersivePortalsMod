package qouteall.imm_ptl.peripheral.dim_stack;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.Validate;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.api.PortalAPI;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.global_portals.GlobalPortalStorage;
import qouteall.imm_ptl.core.portal.global_portals.VerticalConnectingPortal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// will be serialized by GSON
public class DimStackInfo {
    
    public boolean loop;
    public boolean gravityTransform;
    public List<DimStackEntry> entries;
    
    public DimStackInfo() {
        entries = new ArrayList<>();
        loop = false;
        gravityTransform = false;
    }
    
    public DimStackInfo(List<DimStackEntry> entries, boolean loop, boolean gravityTransform) {
        this.entries = entries;
        this.loop = loop;
        this.gravityTransform = gravityTransform;
    }

    public DimStackInfo copy() {
        List<DimStackEntry> copiedEntries = entries == null ? null : new ArrayList<>();
        if (entries != null) for (DimStackEntry entry : entries) copiedEntries.add(entry == null ? null : entry.copy());
        return new DimStackInfo(copiedEntries, loop, gravityTransform);
    }
    
    public static void initializeFuseViewProperty(Portal portal) {
        // all portals are fuse-view now
        portal.setFuseView(true);
    }
    
    public static void createConnectionBetween(
        DimStackEntry a, DimStackEntry b, boolean gravityChange
    ) {
        for (Portal portal : prepareConnectionBetween(
            McHelper.getServerWorld(a.getDimension()).getServer(), a, b, gravityChange
        )) {
            PortalAPI.addGlobalPortal((ServerLevel) portal.level(), portal);
        }
    }

    private static List<Portal> prepareConnectionBetween(
        MinecraftServer server, DimStackEntry a, DimStackEntry b, boolean gravityChange
    ) {
        if (!a.connectsNext && !b.connectsPrevious) return List.of();
        ServerLevel fromWorld = server.getLevel(a.getDimension());
        ServerLevel toWorld = server.getLevel(b.getDimension());
        double scale = b.scale / a.scale;
        Validate.isTrue(isValidScale(scale), "Invalid connection scale %s", scale);
        
        boolean xorFlipped = a.flipped ^ b.flipped;
        
        int fromWorldMinY = McHelper.getMinY(fromWorld);
        if (a.bottomY != null) {
            fromWorldMinY = a.bottomY;
        }
        int fromWorldMaxY = McHelper.getMaxContentYExclusive(fromWorld);
        if (a.topY != null) {
            fromWorldMaxY = a.topY;
        }
        int toWorldMinY = McHelper.getMinY(toWorld);
        if (b.bottomY != null) {
            toWorldMinY = b.bottomY;
        }
        int toWorldMaxY = McHelper.getMaxContentYExclusive(toWorld);
        if (b.topY != null) {
            toWorldMaxY = b.topY;
        }
        
        VerticalConnectingPortal connectingPortal = VerticalConnectingPortal.createConnectingPortal(
            fromWorld,
            a.flipped ? VerticalConnectingPortal.ConnectorType.ceil :
                VerticalConnectingPortal.ConnectorType.floor,
            toWorld,
            scale,
            xorFlipped,
            b.horizontalRotation - a.horizontalRotation,
            fromWorldMinY, fromWorldMaxY,
            toWorldMinY, toWorldMaxY
        );
        
        VerticalConnectingPortal reverse = PortalAPI.createReversePortal(connectingPortal);
        
        initializeFuseViewProperty(connectingPortal);
        initializeFuseViewProperty(reverse);
        
        if (gravityChange) {
            connectingPortal.setTeleportChangesGravity(true);
            reverse.setTeleportChangesGravity(true);
        }
        
        List<Portal> result = new ArrayList<>();
        if (a.connectsNext) result.add(connectingPortal);
        if (b.connectsPrevious) result.add(reverse);
        return result;
    }

    public record ApplyResult(boolean successful, Component message) {
        private static ApplyResult failure(String reason) {
            return new ApplyResult(false, Component.literal("Failed to apply dimension stack: " + reason)
                .withStyle(ChatFormatting.RED));
        }
    }

    public static boolean isValidScale(double scale) {
        return Double.isFinite(scale) && scale > 0;
    }

    /** Also usable before all ServerLevels exist, so invalid presets cannot replace spawn bedrock. */
    public @Nullable String validateConfiguration(MinecraftServer server) {
        try {
            if (entries == null || entries.isEmpty()) return "No dimensions selected";
            if (entries.size() > 64) return "Too many dimensions selected";
            for (int i = 0; i < entries.size(); i++) {
                DimStackEntry entry = entries.get(i);
                if (entry == null) return "Missing dimension entry";
                if (!isValidScale(entry.scale)) return "Scale must be finite and greater than zero";
                if (!Double.isFinite(entry.horizontalRotation)) return "Rotation must be finite";
                ServerLevel level = server.getLevel(entry.getDimension());
                LevelStem stem = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getValue(
                    ResourceKey.create(Registries.LEVEL_STEM, entry.getDimension().identifier())
                );
                if (level == null && stem == null) return "Missing dimension " + entry.dimensionIdStr;
                int minY = level == null ? stem.type().value().minY() : level.getMinY();
                int bottom = entry.bottomY == null ? minY : entry.bottomY;
                int top = entry.topY == null ? (level == null ? stem.type().value().minY() + stem.type().value().height() : level.getMaxY() + 1) : entry.topY;
                if (bottom >= top) return "Bottom height must be below top height in " + entry.dimensionIdStr;
                if ((isEffectivelyConnectingFloor(i) && (long) bottom <= (long) minY - 100)
                    || (isEffectivelyConnectingCeil(i) && (long) top <= (long) minY - 100)) {
                    return "Connection height is too far below " + entry.dimensionIdStr;
                }
                if (entry.bedrockReplacementStr != null && !entry.bedrockReplacementStr.isEmpty()
                    && parseBlockString(entry.bedrockReplacementStr) == null) {
                    return "Unknown bedrock replacement " + entry.bedrockReplacementStr;
                }
            }
            for (int i = 0; i < entries.size(); i++) {
                if (i + 1 == entries.size() && !loop) break;
                DimStackEntry a = entries.get(i), b = entries.get((i + 1) % entries.size());
                if (a.connectsNext || b.connectsPrevious) {
                    double ratio = b.scale / a.scale;
                    if (!isValidScale(ratio) || !isValidScale(1.0 / ratio)
                        || !Double.isFinite(VerticalConnectingPortal.PORTAL_SIZE * ratio)
                        || VerticalConnectingPortal.PORTAL_SIZE * ratio == 0) return "Invalid connection scale";
                    if (!Double.isFinite(b.horizontalRotation - a.horizontalRotation)) return "Invalid connection rotation";
                }
            }
            for (var connection : getPortalInfoMap().entrySet()) {
                if (connection.getValue().size() > 1) {
                    return "Multiple connections in the " + connection.getKey().connectorType()
                        + " of " + connection.getKey().dimension().identifier();
                }
            }
            return null;
        }
        catch (RuntimeException e) {
            return e.getMessage() == null ? "Invalid settings" : e.getMessage();
        }
    }

    public ApplyResult apply(MinecraftServer server) {
        return apply(server, false);
    }

    /** Prepare and validate every connection before replacing any saved portal data. */
    public ApplyResult apply(MinecraftServer server, boolean replaceExistingStack) {
        List<Portal> portals = new ArrayList<>();
        Map<ResourceKey<Level>, BlockState> replacements = new HashMap<>();
        Map<ServerLevel, GlobalPortalStorage> storages = new HashMap<>();
        try {
            String error = validateConfiguration(server);
            if (error != null) return ApplyResult.failure(error);
            for (DimStackEntry entry : entries) {
                ServerLevel level = server.getLevel(entry.getDimension());
                if (level == null) return ApplyResult.failure("Missing dimension " + entry.dimensionIdStr);
                BlockState replacement = parseBlockString(entry.bedrockReplacementStr);
                replacements.put(entry.getDimension(), replacement);
            }
            ServerLevel firstLevel = server.getLevel(entries.getFirst().getDimension());
            if (GlobalPortalStorage.get(firstLevel).data.stream().anyMatch(
                p -> !replaceExistingStack || !(p instanceof VerticalConnectingPortal)
            )) return ApplyResult.failure("There are already other global portals in " + firstLevel.dimension().identifier());

            for (int i = 0; i + 1 < entries.size(); i++) {
                portals.addAll(prepareConnectionBetween(server, entries.get(i), entries.get(i + 1), gravityTransform));
            }
            if (loop) portals.addAll(prepareConnectionBetween(server, entries.getLast(), entries.getFirst(), gravityTransform));
            for (Portal portal : portals) {
                if (!portal.isPortalValid() || !isValidScale(portal.getScaling())
                    || !Double.isFinite(portal.getWidth()) || !Double.isFinite(portal.getHeight())
                    || !Double.isFinite(portal.getThickness())) {
                    return ApplyResult.failure("Invalid portal geometry or connection scale");
                }
            }
            // Load storage before the commit, so a corrupt file cannot interrupt a replacement.
            for (ServerLevel level : server.getAllLevels()) storages.put(level, GlobalPortalStorage.get(level));
        }
        catch (RuntimeException e) {
            return ApplyResult.failure(e.getMessage() == null ? "Invalid settings" : e.getMessage());
        }

        if (replaceExistingStack) {
            for (GlobalPortalStorage storage : storages.values()) {
                storage.removePortals(p -> p instanceof VerticalConnectingPortal);
                storage.bedrockReplacement = null;
            }
        }
        for (Portal portal : portals) storages.get((ServerLevel) portal.level()).addPortal(portal);
        Map<ResourceKey<Level>, BlockState> activeReplacements = new HashMap<>();
        for (var replacement : replacements.entrySet()) {
            GlobalPortalStorage storage = storages.get(server.getLevel(replacement.getKey()));
            storage.bedrockReplacement = replacement.getValue();
            storage.onDataChanged();
            if (replacement.getValue() != null) activeReplacements.put(replacement.getKey(), replacement.getValue());
        }
        DimStackManagement.bedrockReplacementMap = activeReplacements;
        return new ApplyResult(true, Component.translatable("imm_ptl.dim_stack_initialized"));
    }
    
    public boolean isEffectivelyConnectingPrevious(int index) {
        DimStackEntry entry = entries.get(index);
        if (!entry.connectsPrevious) {
            return false;
        }
        
        if (index == 0) {
            return loop;
        }
        return true;
    }
    
    public boolean isEffectivelyConnectionNext(int index) {
        DimStackEntry entry = entries.get(index);
        if (!entry.connectsNext) {
            return false;
        }
        
        if (index == entries.size() - 1) {
            return loop;
        }
        return true;
    }
    
    public boolean isEffectivelyConnectingCeil(int index) {
        DimStackEntry entry = entries.get(index);
        
        if (!entry.flipped) {
            return isEffectivelyConnectingPrevious(index);
        }
        else {
            return isEffectivelyConnectionNext(index);
        }
    }
    
    public boolean isEffectivelyConnectingFloor(int index) {
        DimStackEntry entry = entries.get(index);
        
        if (!entry.flipped) {
            return isEffectivelyConnectionNext(index);
        }
        else {
            return isEffectivelyConnectingPrevious(index);
        }
    }
    
    public static record PortalInfo(
        ResourceKey<Level> dimension,
        VerticalConnectingPortal.ConnectorType connectorType
    ) {}
    
    public Map<PortalInfo, List<DimStackEntry>> getPortalInfoMap() {
        Map<PortalInfo, List<DimStackEntry>> map = new HashMap<>();
        
        for (int i = 0; i < entries.size(); i++) {
            DimStackEntry entry = entries.get(i);
            
            if (isEffectivelyConnectingCeil(i)) {
                PortalInfo portalInfo = new PortalInfo(
                    entry.getDimension(),
                    VerticalConnectingPortal.ConnectorType.ceil
                );
                map.computeIfAbsent(portalInfo, k -> new ArrayList<>()).add(entry);
            }
            
            if (isEffectivelyConnectingFloor(i)) {
                PortalInfo portalInfo = new PortalInfo(
                    entry.getDimension(),
                    VerticalConnectingPortal.ConnectorType.floor
                );
                map.computeIfAbsent(portalInfo, k -> new ArrayList<>()).add(entry);
            }
        }
        
        return map;
    }
    
    @Nullable
    public static BlockState parseBlockString(@Nullable String str) {
        if (str == null) {
            return null;
        }
        if (str.isEmpty()) {
            return null;
        }
        
        try {
            Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(McHelper.newResourceLocation(str));
            return block.map(Block::defaultBlockState).orElse(null);
        }
        catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    
    public boolean hasDimension(ResourceKey<Level> dimension) {
        return entries.stream().anyMatch(e -> e.getDimension() == dimension);
    }
}
