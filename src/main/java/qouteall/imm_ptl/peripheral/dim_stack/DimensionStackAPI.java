package qouteall.imm_ptl.peripheral.dim_stack;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

public class DimensionStackAPI {
    public static interface DimensionCollectionCallback {
        Collection<ResourceKey<Level>> getExtraDimensionKeys(
            RegistryAccess.Frozen registryAccess,
            WorldOptions options
        );
    }
    
    /**
     * See {@link DimensionStackAPI#DIMENSION_STACK_PRE_UPDATE_EVENT}
     */
    public static interface DimensionStackPreUpdateCallback {
        void run(MinecraftServer server, @Nullable DimStackInfo dimStackInfo);
    }
    
    public static final Event<DimensionCollectionCallback> DIMENSION_STACK_CANDIDATE_COLLECTION_EVENT =
        EventFactory.createArrayBacked(
            DimensionCollectionCallback.class,
            (listeners) -> ((registryAccess, options) -> {
                Set<ResourceKey<Level>> totalResult = new LinkedHashSet<>();
                for (DimensionCollectionCallback listener : listeners) {
                    totalResult.addAll(
                        listener.getExtraDimensionKeys(registryAccess, options)
                    );
                }
                return totalResult;
            })
        );
    
    /**
     * Called before validating and applying a stack. For a new world this runs before
     * spawn generation, when only the Overworld ServerLevel exists; other dimension
     * definitions are available through the level-stem registry. Changes made by a
     * listener are snapshotted before selecting the spawn bedrock replacement.
     * For command edits and existing-world presets, all ServerLevels already exist.
     * Dimension definitions must be supplied through datapacks before world creation.
     */
    public static final Event<DimensionStackPreUpdateCallback> DIMENSION_STACK_PRE_UPDATE_EVENT =
        EventFactory.createArrayBacked(
            DimensionStackPreUpdateCallback.class,
            (listeners) -> ((server, dimStackInfo) -> {
                for (DimensionStackPreUpdateCallback listener : listeners) {
                    listener.run(server, dimStackInfo);
                }
            })
        );
}
