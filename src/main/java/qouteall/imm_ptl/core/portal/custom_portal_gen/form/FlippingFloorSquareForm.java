package qouteall.imm_ptl.core.portal.custom_portal_gen.form;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.portal.PortalExtension;
import qouteall.imm_ptl.core.portal.PortalManipulation;
import qouteall.imm_ptl.core.portal.custom_portal_gen.CustomPortalGeneration;
import qouteall.imm_ptl.core.portal.custom_portal_gen.SimpleBlockPredicate;
import qouteall.imm_ptl.core.portal.nether_portal.BlockPortalShape;
import qouteall.imm_ptl.core.portal.nether_portal.GeneralBreakablePortal;
import qouteall.imm_ptl.core.portal.nether_portal.NetherPortalGeneration;
import qouteall.q_misc_util.my_util.DQuaternion;
import qouteall.q_misc_util.my_util.IntBox;

import java.util.List;
import java.util.function.Predicate;

public class FlippingFloorSquareForm extends PortalGenForm {
    
    public static final Codec<List<Block>> blockListCodec =
        BuiltInRegistries.BLOCK.byNameCodec().listOf();
    
    public static final MapCodec<FlippingFloorSquareForm> CODEC = RecordCodecBuilder.mapCodec(instance -> {
        return instance.group(
            Codec.INT.fieldOf("length").forGetter(o -> o.length),
            
            SimpleBlockPredicate.CODEC.fieldOf("frame_block").forGetter(o -> o.frameBlock),
            SimpleBlockPredicate.CODEC.fieldOf("area_block").forGetter(o -> o.areaBlock),
            SimpleBlockPredicate.CODEC.optionalFieldOf("up_frame_block", SimpleBlockPredicate.pass)
                .forGetter(o -> o.upFrameBlock),
            SimpleBlockPredicate.CODEC.optionalFieldOf("bottom_block", SimpleBlockPredicate.pass)
                .forGetter(o -> o.bottomBlock)
        
        ).apply(instance, instance.stable(FlippingFloorSquareForm::new));
    });
    
    public final int length;
    public final SimpleBlockPredicate frameBlock;
    public final SimpleBlockPredicate areaBlock;
    public final SimpleBlockPredicate upFrameBlock;
    public final SimpleBlockPredicate bottomBlock;
    
    public FlippingFloorSquareForm(
        int length,
        SimpleBlockPredicate frameBlock, SimpleBlockPredicate areaBlock,
        SimpleBlockPredicate upFrameBlock, SimpleBlockPredicate bottomBlock
    ) {
        this.length = length;
        this.frameBlock = frameBlock;
        this.areaBlock = areaBlock;
        this.upFrameBlock = upFrameBlock;
        this.bottomBlock = bottomBlock;
    }
    
    @Override
    public MapCodec<? extends PortalGenForm> getCodec() {
        return CODEC;
    }
    
    @Override
    public PortalGenForm getReverse() {
        return this;
    }
    
    @Override
    public boolean perform(
        CustomPortalGeneration cpg,
        ServerLevel fromWorld, BlockPos startingPos,
        ServerLevel toWorld,
        @Nullable Entity triggeringEntity
    ) {
        Predicate<BlockState> areaPredicate = areaBlock;
        Predicate<BlockState> framePredicate = frameBlock;
        Predicate<BlockState> bottomPredicate = bottomBlock;
        
        if (!areaPredicate.test(fromWorld.getBlockState(startingPos))) {
            return false;
        }
        
        if (!bottomPredicate.test(fromWorld.getBlockState(startingPos.below()))) {
            return false;
        }
        
        BlockPortalShape fromShape = BlockPortalShape.findArea(
            startingPos,
            Direction.Axis.Y,
            blockPos -> areaPredicate.test(fromWorld.getBlockState(blockPos)),
            blockPos -> framePredicate.test(fromWorld.getBlockState(blockPos))
        );
        
        if (fromShape == null) {
            return false;
        }
        
        if (!checkFromShape(fromWorld, fromShape) || !safeOpening(fromWorld, fromShape)) {
            return false;
        }
        
        BlockPos areaSize = fromShape.totalAreaBox.getSize();
        
        BlockPos toPos = cpg.mapPosition(fromShape.innerAreaBox.l, fromWorld, toWorld);
        
        if (toPos == null) return false;
        IntBox placingBox = findPortalPlacement(toWorld, areaSize, toPos);
        
        if (placingBox == null) return false;
        BlockPos offset = placingBox.l.subtract(fromShape.totalAreaBox.l);
        BlockPortalShape toShape = fromShape.getShapeWithMovedAnchor(
            fromShape.anchor.offset(offset)
        );
        
        // clone the frame into the destination
        fromShape.frameAreaWithoutCorner.forEach(fromWorldPos -> {
            BlockPos toWorldPos = fromWorldPos.offset(offset);
            toWorld.setBlockAndUpdate(toWorldPos, fromWorld.getBlockState(fromWorldPos));
            toWorld.setBlockAndUpdate(toWorldPos.above(), fromWorld.getBlockState(fromWorldPos.above()));
        });
        NetherPortalGeneration.fillInPlaceHolderBlocks(fromWorld, fromShape);
        NetherPortalGeneration.fillInPlaceHolderBlocks(toWorld, toShape);
        
        GeneralBreakablePortal[] portals = createPortals(fromWorld, toWorld, fromShape, toShape);
        
        cpg.onPortalsGenerated(portals);
        
        return true;
    }
    
    public boolean checkFromShape(ServerLevel fromWorld, BlockPortalShape fromShape) {
        boolean areaSizeTest = BlockPortalShape.isSquareShape(fromShape, length);
        if (!areaSizeTest) {
            return false;
        }
        
        return fromShape.frameAreaWithoutCorner.stream().allMatch(
            blockPos -> (upFrameBlock).test(fromWorld.getBlockState(blockPos.above()))
        ) && fromShape.area.stream().allMatch(
            blockPos -> (bottomBlock).test(fromWorld.getBlockState(blockPos.below()))
        );
    }
    
    static boolean safeOpening(ServerLevel world, BlockPortalShape shape) {
        return world.getWorldBorder().isWithinBounds(shape.totalAreaBox.l) &&
            world.getWorldBorder().isWithinBounds(shape.totalAreaBox.h) &&
            shape.area.stream().noneMatch(pos -> world.getBlockEntity(pos) != null);
    }

    @Nullable
    public static IntBox findPortalPlacement(ServerLevel toWorld, BlockPos areaSize, BlockPos toPos) {
        int bottom = McHelper.getMinY(toWorld) + 5;
        int top = McHelper.getMaxContentYExclusive(toWorld) - 5 - areaSize.getY();
        for (int x = toPos.getX() - 8; x < toPos.getX() + 8; x++) {
            for (int z = toPos.getZ() - 8; z < toPos.getZ() + 8; z++) {
                for (int y = top; y >= bottom; y--) {
                    BlockPos base = new BlockPos(x, y, z);
                    if (!toWorld.getBlockState(base.below()).isSolid()) continue;
                    IntBox box = IntBox.fromBasePointAndSize(base, areaSize);
                    if (!toWorld.getWorldBorder().isWithinBounds(base) ||
                        !toWorld.getWorldBorder().isWithinBounds(box.h)) continue;
                    // Keep the supporting floor intact. Both the ring and its upper layer are written.
                    if (box.stream().allMatch(pos ->
                        toWorld.getBlockState(pos.below()).isSolid() &&
                        clear(toWorld, pos) && clear(toWorld, pos.above()))) return box;
                }
            }
        }
        return null;
    }

    private static boolean clear(ServerLevel world, BlockPos pos) {
        return world.isEmptyBlock(pos) && world.getBlockEntity(pos) == null;
    }

    public static GeneralBreakablePortal[] createPortals(
        ServerLevel fromWorld, ServerLevel toWorld,
        BlockPortalShape fromShape, BlockPortalShape toShape
    ) {
        GeneralBreakablePortal pa = GeneralBreakablePortal.ENTITY_TYPE.create(fromWorld, EntitySpawnReason.COMMAND);
        fromShape.initPortalPosAxisShape(pa, Direction.AxisDirection.POSITIVE);
        
        pa.setDestination(toShape.innerAreaBox.getCenterVec());
        pa.setDestDim(toWorld.dimension());
        pa.setRotation(DQuaternion.rotationByDegrees(
            new Vec3(1, 0, 0),
            180
        ));
        
        GeneralBreakablePortal pb = (GeneralBreakablePortal)
            PortalManipulation.createReversePortal(pa, GeneralBreakablePortal.ENTITY_TYPE);
        
        pa.blockPortalShape = fromShape;
        pb.blockPortalShape = toShape;
        pa.reversePortalId = pb.getUUID();
        pb.reversePortalId = pa.getUUID();
        
        PortalExtension.get(pa).motionAffinity = 0.1;
        PortalExtension.get(pb).motionAffinity = 0.1;
        
        return qouteall.imm_ptl.core.portal.custom_portal_gen.PortalGenInfo.spawnCluster(
            new GeneralBreakablePortal[]{pa, pb}
        );
    }
    
}
