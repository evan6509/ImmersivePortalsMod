package qouteall.imm_ptl.core.portal.nether_portal;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.chunk_loading.ChunkLoader;
import qouteall.imm_ptl.core.chunk_loading.DimensionalChunkPos;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlChunkTracking;
import qouteall.imm_ptl.core.mc_utils.ServerTaskList;
import qouteall.imm_ptl.core.platform_specific.IPConfig;
import qouteall.imm_ptl.core.platform_specific.O_O;
import qouteall.imm_ptl.core.portal.LoadingIndicatorEntity;
import qouteall.imm_ptl.core.portal.PortalPlaceholderBlock;
import qouteall.imm_ptl.core.portal.custom_portal_gen.PortalGenInfo;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.my_util.IntBox;
import qouteall.q_misc_util.my_util.LimitedLogger;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class NetherPortalGeneration {
    
    private static final Logger LOGGER = LogUtils.getLogger();
    
    @Nullable
    public static IntBox findAirCubePlacement(
        ServerLevel toWorld,
        BlockPos mappedPosInOtherDimension,
        Direction.Axis axis,
        BlockPos neededAreaSize,
        boolean allowForcePlacement
    ) {
        BlockPos randomShift = new BlockPos(
            toWorld.getRandom().nextBoolean() ? 1 : -1,
            0,
            toWorld.getRandom().nextBoolean() ? 1 : -1
        );
        
        IntBox foundAirCube =
            axis == Direction.Axis.Y ?
                NetherPortalMatcher.findHorizontalPortalPlacement(
                    neededAreaSize, toWorld, mappedPosInOtherDimension.offset(randomShift)
                ) :
                NetherPortalMatcher.findVerticalPortalPlacement(
                    neededAreaSize, toWorld, mappedPosInOtherDimension.offset(randomShift)
                );
        
        if (foundAirCube == null) {
            LOGGER.info("Cannot find normal portal placement");
            foundAirCube = NetherPortalMatcher.findCubeAirAreaAtAnywhere(
                neededAreaSize, toWorld, mappedPosInOtherDimension, 32
            );
            
            if (foundAirCube != null) {
                if (isFloating(toWorld, foundAirCube)) {
                    foundAirCube = NetherPortalMatcher.levitateBox(toWorld, foundAirCube, 50);
                }
            }
        }
        
        if (foundAirCube == null) {
            if (allowForcePlacement) {
                Helper.err("Cannot find air cube within 32 blocks? " +
                    "Force placed portal. It will occupy normal blocks.");
    
                return IntBox.fromBasePointAndSize(mappedPosInOtherDimension, neededAreaSize);
            }
            else {
                return null;
            }
        }
        return foundAirCube;
    }
    
    private static boolean isFloating(ServerLevel toWorld, IntBox foundAirCube) {
        return foundAirCube.getSurfaceLayer(Direction.DOWN).stream().noneMatch(
            blockPos -> toWorld.getBlockState(blockPos.below()).isSolid()
        );
    }
    
    public static void setPortalContentBlock(
        ServerLevel world,
        BlockPos pos,
        Direction.Axis normalAxis
    ) {
        world.setBlockAndUpdate(
            pos,
            PortalPlaceholderBlock.instance.defaultBlockState().setValue(
                PortalPlaceholderBlock.AXIS, normalAxis
            )
        );
    }
    
    public static void startGeneratingPortal(
        ServerLevel fromWorld, ServerLevel toWorld,
        BlockPortalShape fromShape,
        BlockPos toPos,
        int existingFrameSearchingRadius,
        Predicate<BlockState> otherSideFramePredicate,
        Consumer<BlockPortalShape> newFrameGenerateFunc,
        Consumer<PortalGenInfo> portalEntityGeneratingFunc,
        //return null for not generate new frame
        Supplier<PortalGenInfo> newFramePlacer,
        BooleanSupplier portalIntegrityChecker,

        FrameSearching.FrameSearchingFunc<PortalGenInfo> matchShapeByFramePos
    ) {
        tryStartGeneratingPortal(fromWorld, toWorld, fromShape, toPos, existingFrameSearchingRadius,
            otherSideFramePredicate, newFrameGenerateFunc, portalEntityGeneratingFunc, newFramePlacer,
            portalIntegrityChecker, matchShapeByFramePos);
    }

    public static boolean tryStartGeneratingPortal(
        ServerLevel fromWorld, ServerLevel toWorld,
        BlockPortalShape fromShape,
        BlockPos toPos,
        int existingFrameSearchingRadius,
        Predicate<BlockState> otherSideFramePredicate,
        Consumer<BlockPortalShape> newFrameGenerateFunc,
        Consumer<PortalGenInfo> portalEntityGeneratingFunc,
        //return null for not generate new frame
        Supplier<PortalGenInfo> newFramePlacer,
        BooleanSupplier portalIntegrityChecker,

        FrameSearching.FrameSearchingFunc<PortalGenInfo> matchShapeByFramePos
    ) {
        if (!IPConfig.getConfig().enableImmPtlChunkLoading) return false;
        ResourceKey<Level> toDimension = toWorld.dimension();
        
        MinecraftServer server = fromWorld.getServer();
        
        Vec3 indicatorPos = fromShape.innerAreaBox.getCenterVec();
        
        LoadingIndicatorEntity indicatorEntity =
            LoadingIndicatorEntity.entityType.create(fromWorld, EntitySpawnReason.COMMAND);
        indicatorEntity.isValid = true;
        indicatorEntity.setPos(
            indicatorPos.x, indicatorPos.y, indicatorPos.z
        );
        indicatorEntity.setBox(fromShape.innerAreaBox);

        
        Runnable onGenerateNewFrame = () -> {
            indicatorEntity.inform(Component.translatable(
                "imm_ptl.generating_new_frame"
            ));
            
            PortalGenInfo info = newFramePlacer.get();
            
            if (info != null && insideBorder(toWorld, info.toShape) && portalIntegrityChecker.getAsBoolean()) {
                newFrameGenerateFunc.accept(info.toShape);
                
                portalEntityGeneratingFunc.accept(info.bind(server));
                
                O_O.postPortalSpawnEventForge(info);
            }
        };
        
        boolean otherSideChunkAlreadyGenerated = McHelper.getDoesRegionFileExist(server, toDimension, toPos);
        
        int frameSearchingRadius = Math.floorDiv(existingFrameSearchingRadius, 16) + 1;
        
        /**
         * if the other side chunk is already generated, generate 128 range for searching the frame
         * if the other side chunk is not yet generated, generate 1 or 2 chunk range for searching the frame placing position
         * when generating chunks by getBlockState, subsequent setBlockState may leave lighting issues
         * {@link net.minecraft.server.world.ServerLightingProvider#light(Chunk, boolean)}
         *  may get invoked twice for a chunk.
         * Maybe related to https://bugs.mojang.com/browse/MC-170010
         * Rough experiments shows that the lighting issue won't possibly manifest when manipulating blocks
         *  after the chunk has been fully generated.
         */
        int loaderRadius = otherSideChunkAlreadyGenerated ?
            frameSearchingRadius :
            (fromShape.getShapeInnerLength() < 16 ? 1 : 2);
        ChunkLoader chunkLoader = new ChunkLoader(
            new DimensionalChunkPos(toDimension, ChunkPos.containing(toPos)), loaderRadius
        );
        
        if (!fromWorld.addFreshEntity(indicatorEntity)) return false;

        class Generation implements qouteall.q_misc_util.my_util.MyTaskList.MyTask {
            FrameSearching.Search<PortalGenInfo> search;
            int ticks;
            boolean closed;

            @Override
            public void onCancelled() {
                if (closed) return;
                closed = true;
                try {
                    indicatorEntity.discard();
                }
                finally {
                    ImmPtlChunkTracking.removeGlobalAdditionalChunkLoader(server, chunkLoader);
                }
            }

            @Override
            public boolean runAndGetIsFinished() {
                boolean finished = true;
                try {
                    finished = advance();
                    return finished;
                }
                finally {
                    if (finished) onCancelled();
                }
            }

            private boolean advance() {
                if (++ticks > 1200 || !server.isRunning() || indicatorEntity.isRemoved() ||
                    server.getLevel(fromWorld.dimension()) != fromWorld || server.getLevel(toDimension) != toWorld ||
                    !IPConfig.getConfig().enableImmPtlChunkLoading ||
                    !portalIntegrityChecker.getAsBoolean()) return true;

                int loaded = chunkLoader.getLoadedChunkNum(server);
                if (loaded < chunkLoader.getChunkNum()) {
                    search = null;
                    indicatorEntity.inform(Component.translatable(
                        "imm_ptl.loading_chunks", loaded, chunkLoader.getChunkNum()
                    ));
                    return false;
                }
                if (otherSideChunkAlreadyGenerated) {
                    if (search == null) {
                        indicatorEntity.inform(Component.translatable("imm_ptl.searching_for_frame"));
                        search = new FrameSearching.Search<>(chunkLoader.createFastBlockAccess(toWorld),
                            toPos, frameSearchingRadius - 1);
                    }
                    PortalGenInfo info = search.step(otherSideFramePredicate, matchShapeByFramePos);
                    if (info != null) {
                        if (!insideBorder(toWorld, info.toShape)) return true;
                        portalEntityGeneratingFunc.accept(info.bind(server));
                        O_O.postPortalSpawnEventForge(info);
                        return true;
                    }
                    if (!search.finished()) return false;
                }
                onGenerateNewFrame.run();
                return true;
            }
        }
        Generation job = new Generation();
        try {
            ImmPtlChunkTracking.addGlobalAdditionalChunkLoader(server, chunkLoader);
            ServerTaskList.of(server).addTask(job);
            return true;
        }
        catch (Throwable failure) {
            job.onCancelled();
            throw failure;
        }
    }

    private static boolean insideBorder(ServerLevel world, BlockPortalShape shape) {
        return world.getWorldBorder().isWithinBounds(shape.totalAreaBox.l) &&
            world.getWorldBorder().isWithinBounds(shape.totalAreaBox.h);
    }

    public static boolean isOtherGenerationRunning(ServerLevel fromWorld, Vec3 indicatorPos) {
        
        boolean isOtherGenerationRunning = McHelper.getEntitiesNearby(
            fromWorld, indicatorPos, LoadingIndicatorEntity.class, 1
        ).stream().findAny().isPresent();
        if (isOtherGenerationRunning) {
            Helper.log(
                "Aborted Portal Generation Because Another Generation is Running Nearby"
            );
            return true;
        }
        return false;
    }
    
    private static final LimitedLogger limitedLogger = new LimitedLogger(50);
    
    public static boolean checkPortalGeneration(ServerLevel fromWorld, BlockPos startingPos) {
        if (!fromWorld.hasChunkAt(startingPos)) {
            Helper.log("Cancel Portal Generation Because Chunk Not Loaded");
            return false;
        }
        
        limitedLogger.log(String.format("Portal Generation Attempted %s %s %s %s",
            fromWorld.dimension().identifier(), startingPos.getX(), startingPos.getY(), startingPos.getZ()
        ));
        return true;
    }
    
    public static BlockPortalShape findFrameShape(
        ServerLevel fromWorld, BlockPos startingPos,
        Predicate<BlockState> thisSideAreaPredicate,
        Predicate<BlockState> thisSideFramePredicate
    ) {
        return Arrays.stream(Direction.Axis.values())
            .map(
                axis -> {
                    return BlockPortalShape.findShapeWithoutRegardingStartingPos(
                        startingPos,
                        axis,
                        (pos) -> thisSideAreaPredicate.test(fromWorld.getBlockState(pos)),
                        (pos) -> thisSideFramePredicate.test(fromWorld.getBlockState(pos))
                    );
                }
            ).filter(
                Objects::nonNull
            ).findFirst().orElse(null);
    }
    
    public static void embodyNewFrame(
        ServerLevel toWorld,
        BlockPortalShape toShape,
        BlockState frameBlockState
    ) {
        toShape.frameAreaWithCorner.forEach(blockPos ->
            toWorld.setBlockAndUpdate(blockPos, frameBlockState)
        );
    }
    
    public static void fillInPlaceHolderBlocks(
        ServerLevel world,
        BlockPortalShape blockPortalShape
    ) {
        blockPortalShape.area.forEach(
            blockPos -> setPortalContentBlock(
                world, blockPos, blockPortalShape.axis
            )
        );
    }
    
    
}
