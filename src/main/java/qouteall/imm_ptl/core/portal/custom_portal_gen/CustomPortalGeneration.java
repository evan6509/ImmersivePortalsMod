package qouteall.imm_ptl.core.portal.custom_portal_gen;

import com.google.common.collect.Lists;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Lifecycle;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
// // Util removed in MC 26.2  // removed in MC 26.2
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.util.profiling.Profiler;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.custom_portal_gen.form.PortalGenForm;
import qouteall.q_misc_util.Helper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public class CustomPortalGeneration {
    public static final ResourceKey<Level> THE_SAME_DIMENSION = ResourceKey.create(
        Registries.DIMENSION,
        McHelper.newResourceLocation("imm_ptl:the_same_dimension")
    );
    
    public static final ResourceKey<Level> ANY_DIMENSION = ResourceKey.create(
        Registries.DIMENSION,
        McHelper.newResourceLocation("imm_ptl:any_dimension")
    );
    
    public static final Codec<List<ResourceKey<Level>>> DIMENSION_LIST_CODEC =
        Level.RESOURCE_KEY_CODEC.listOf();
    
    public static final Codec<List<String>> STRING_LIST_CODEC =
        Codec.STRING.listOf();
    
    public static final Codec<List<List<String>>> STRING_LIST_LIST_CODEC =
        STRING_LIST_CODEC.listOf();
    
    public static final ResourceKey<Registry<MapCodec<CustomPortalGeneration>>> SCHEMA_KEY = ResourceKey.createRegistryKey(
        McHelper.newResourceLocation("imm_ptl:custom_portal_gen_schema")
    );
    
    // the contents are in /data/<namespace>/immersive_portals/custom_portal_generation/
    public static final ResourceKey<Registry<CustomPortalGeneration>> REGISTRY_KEY =
        ResourceKey.createRegistryKey(McHelper.newResourceLocation("immersive_portals:custom_portal_generation"));
    
    // for old datapacks, the contents are in /data/<namespace>/custom_portal_generation/
    public static final ResourceKey<Registry<CustomPortalGeneration>> LEGACY_REGISTRY_KEY =
        ResourceKey.createRegistryKey(McHelper.newResourceLocation("custom_portal_generation"));
    
    public static final MapCodec<CustomPortalGeneration> codecV1 =
        RecordCodecBuilder.mapCodec(instance -> {
            return instance.group(
                DIMENSION_LIST_CODEC.fieldOf("from").forGetter(o -> o.fromDimensions),
                Level.RESOURCE_KEY_CODEC.fieldOf("to").forGetter(o -> o.toDimension),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("space_ratio_from", 1).forGetter(o -> o.spaceRatioFrom),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("space_ratio_to", 1).forGetter(o -> o.spaceRatioTo),
                Codec.BOOL.optionalFieldOf("reversible", true).forGetter(o -> o.reversible),
                PortalGenForm.GENERAL_CODEC.fieldOf("form").forGetter(o -> o.form),
                PortalGenTrigger.triggerCodec.fieldOf("trigger").forGetter(o -> o.trigger),
                STRING_LIST_CODEC.optionalFieldOf("post_invoke_commands", Collections.emptyList())
                    .forGetter(o -> o.postInvokeCommands),
                STRING_LIST_LIST_CODEC.optionalFieldOf("commands_on_generated", Collections.emptyList())
                    .forGetter(o -> o.commandsOnGenerated)
            ).apply(instance, instance.stable(CustomPortalGeneration::new));
        });
    
    private static final MappedRegistry<MapCodec<CustomPortalGeneration>> SCHEMA_REGISTRY =
        createSchemaRegistry();

    private static MappedRegistry<MapCodec<CustomPortalGeneration>> createSchemaRegistry() {
        MappedRegistry<MapCodec<CustomPortalGeneration>> registry = new MappedRegistry<>(
            SCHEMA_KEY, Lifecycle.stable()
        );
        Registry.register(
            registry, McHelper.newResourceLocation("imm_ptl:v1"), codecV1
        );
        return registry;
    }
    
    public static final MapCodec<CustomPortalGeneration> MAP_CODEC =
        SCHEMA_REGISTRY.byNameCodec().dispatchMap(
            "schema_version", e -> codecV1, Function.identity()
        );
    
    public static final Codec<CustomPortalGeneration> CODEC = MAP_CODEC.codec();
    
    public final List<ResourceKey<Level>> fromDimensions;
    public final ResourceKey<Level> toDimension;
    public final int spaceRatioFrom;
    public final int spaceRatioTo;
    public final boolean reversible;
    public final PortalGenForm form;
    public final PortalGenTrigger trigger;
    public final List<String> postInvokeCommands;
    public final List<List<String>> commandsOnGenerated;
    
    public Identifier identifier = null;
    
    public CustomPortalGeneration(
        List<ResourceKey<Level>> fromDimensions, ResourceKey<Level> toDimension,
        int spaceRatioFrom, int spaceRatioTo, boolean reversible,
        PortalGenForm form, PortalGenTrigger trigger,
        List<String> postInvokeCommands,
        List<List<String>> commandsOnGenerated
    ) {
        this.fromDimensions = fromDimensions;
        this.toDimension = toDimension;
        this.spaceRatioFrom = spaceRatioFrom;
        this.spaceRatioTo = spaceRatioTo;
        this.reversible = reversible;
        this.form = form;
        this.trigger = trigger;
        this.postInvokeCommands = postInvokeCommands;
        this.commandsOnGenerated = commandsOnGenerated;
    }
    
    @Nullable
    public CustomPortalGeneration getReverse() {
        if (toDimension == THE_SAME_DIMENSION) {
            return new CustomPortalGeneration(
                fromDimensions,
                THE_SAME_DIMENSION,
                spaceRatioTo,
                spaceRatioFrom,
                false,
                form.getReverse(),
                trigger,
                postInvokeCommands,
                commandsOnGenerated
            );
        }
        
        if (!fromDimensions.isEmpty()) {
            return new CustomPortalGeneration(
                Lists.newArrayList(toDimension),
                fromDimensions.get(0),
                spaceRatioTo,
                spaceRatioFrom,
                false,
                form.getReverse(),
                trigger,
                postInvokeCommands,
                commandsOnGenerated
            );
        }
        
        Helper.err("Cannot get reverse custom portal gen");
        return null;
    }
    
    @Nullable
    public BlockPos mapPosition(
        BlockPos from,
        ServerLevel fromWorld, ServerLevel toWorld
    ) {
        BlockPos mapped = PortalCoordinates.scale(from, spaceRatioFrom, spaceRatioTo);
        if (mapped == null) return null;
        var border = toWorld.getWorldBorder();
        if (border.isWithinBounds(mapped)) return mapped;
        BlockPos edge = border.clampToBounds(mapped.getX(), mapped.getY(), mapped.getZ());
        BlockPos inward = BlockPos.containing(
            border.getCenterX() + (edge.getX() - border.getCenterX()) * 0.9,
            mapped.getY(), border.getCenterZ() + (edge.getZ() - border.getCenterZ()) * 0.9
        );
        return border.isWithinBounds(inward) ? inward : null;
    }

    public record InvalidRatio() implements InitializationResult {}

    public static sealed interface InitializationResult {}
    
    public static record InitializationOk() implements InitializationResult {}
    
    public static record NotLoadedBecauseOfDstDimensionInvalid(
        ResourceKey<Level> dimId
    ) implements InitializationResult {
        @Override
        public String toString() {
            return "Destination dimension %s not loaded".formatted(dimId.identifier());
        }
    }
    
    public static record NotLoadedBecauseNoSrcDimensionValid(
        Collection<ResourceKey<Level>> srcDimIds
    ) implements InitializationResult {
        @Override
        public String toString() {
            return "No source dimension is loaded %s"
                .formatted(srcDimIds.stream().map(ResourceKey::identifier).collect(Collectors.toList()));
        }
    }
    
    public InitializationResult initAndCheck(MinecraftServer server) {
        if (spaceRatioFrom <= 0 || spaceRatioTo <= 0) return new InvalidRatio();
        // if from dimension is not present, nothing happens
        
        ResourceKey<Level> toDimension = this.toDimension;
        if (toDimension != THE_SAME_DIMENSION) {
            if (server.getLevel(toDimension) == null) {
                return new NotLoadedBecauseOfDstDimensionInvalid(toDimension);
            }
        }
        
        Set<ResourceKey<Level>> effectiveSrcDimensions = fromDimensions.stream()
            .filter(dim -> dim == ANY_DIMENSION || server.getLevel(dim) != null)
            .collect(Collectors.toSet());
        
        if (effectiveSrcDimensions.isEmpty()) {
            return new NotLoadedBecauseNoSrcDimensionValid(fromDimensions);
        }
        
        return new InitializationOk();
    }
    
    @Override
    public String toString() {
        return McHelper.serializeToJson(
            this,
            MAP_CODEC.codec()
        );
    }
    
    public boolean perform(
        ServerLevel world,
        BlockPos startPos,
        @Nullable Entity triggeringEntity
    ) {
        return perform(world, startPos, triggeringEntity, () -> true, () -> {});
    }

    boolean perform(ServerLevel world, BlockPos startPos, @Nullable Entity triggeringEntity,
                    java.util.function.BooleanSupplier valid, Runnable onSuccess) {
        if (!valid.getAsBoolean()) return false;
        if (!fromDimensions.contains(world.dimension())) {
            if (fromDimensions.get(0) != ANY_DIMENSION) {
                return false;
            }
        }
        
        if (!world.hasChunkAt(startPos)) {
            Helper.log("Skip custom portal generation because chunk not loaded");
            return false;
        }
        
        ResourceKey<Level> destDimension = this.toDimension;
        
        if (destDimension == THE_SAME_DIMENSION) {
            destDimension = world.dimension();
        }
        
        ServerLevel toWorld = world.getServer().getLevel(destDimension);
        
        if (toWorld == null) {
            Helper.err("Missing dimension " + destDimension.identifier());
            return false;
        }
        
        Profiler.get().push("custom_portal_gen_perform");
        try {
            if (form instanceof qouteall.imm_ptl.core.portal.custom_portal_gen.form.NetherPortalLikeForm deferred) {
                return deferred.perform(this, world, startPos, toWorld, triggeringEntity, valid, onSuccess);
            }
            boolean result = form.perform(this, world, startPos, toWorld, triggeringEntity);
            if (result) onSuccess.run();
            return result;
        }
        finally {
            Profiler.get().pop();
        }
    }

    public void onPortalsGenerated(Portal[] portals) {
        for (int i = 0; i < portals.length; i++) {
            Portal portal = portals[i];
            if (identifier != null) {
                portal.portalTag = identifier.toString();
            }
            
            if (!postInvokeCommands.isEmpty()) {
                McHelper.invokeCommandAs(portal, postInvokeCommands);
            }
            
            if (i < commandsOnGenerated.size()) {
                List<String> commandsForThisPortal = commandsOnGenerated.get(i);
                McHelper.invokeCommandAs(portal, commandsForThisPortal);
            }
        }
        
        
    }
}
