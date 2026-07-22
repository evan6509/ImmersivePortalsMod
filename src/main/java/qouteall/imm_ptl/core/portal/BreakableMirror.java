package qouteall.imm_ptl.core.portal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.apache.commons.lang3.tuple.Pair;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.portal.nether_portal.BlockPortalShape;
import qouteall.imm_ptl.core.portal.shape.SpecialFlatPortalShape;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.my_util.IntBox;
import qouteall.q_misc_util.my_util.Mesh2D;

import java.util.function.Predicate;

public class BreakableMirror extends Mirror {
    
    public static final EntityType<BreakableMirror> ENTITY_TYPE =
        createPortalEntityType(BreakableMirror::new);
    
    @Nullable
    public IntBox wallArea;
    @Nullable
    public BlockPortalShape blockPortalShape;
    public boolean unbreakable = false;
    
    public BreakableMirror(EntityType<?> entityType, Level world) {
        super(entityType, world);
    }
    
    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        if (input.read("boxXL", CompoundTag.CODEC).isPresent()
            || input.getDoubleOr("boxXL", 0) != 0
        ) {
            wallArea = new IntBox(
                new BlockPos(
                    (int) input.getDoubleOr("boxXL", 0),
                    (int) input.getDoubleOr("boxYL", 0),
                    (int) input.getDoubleOr("boxZL", 0)
                ),
                new BlockPos(
                    (int) input.getDoubleOr("boxXH", 0),
                    (int) input.getDoubleOr("boxYH", 0),
                    (int) input.getDoubleOr("boxZH", 0)
                )
            );
        }
        else {
            wallArea = null;
        }
        input.read("blockPortalShape", CompoundTag.CODEC).ifPresent(shapeTag -> {
            blockPortalShape = BlockPortalShape.fromTag(shapeTag);
        });
        if (blockPortalShape == null) {
            blockPortalShape = null;
        }
        unbreakable = input.getBooleanOr("unbreakable", false);
    }
    
    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (wallArea != null) {
            output.putDouble("boxXL", wallArea.l.getX());
            output.putDouble("boxYL", wallArea.l.getY());
            output.putDouble("boxZL", wallArea.l.getZ());
            output.putDouble("boxXH", wallArea.h.getX());
            output.putDouble("boxYH", wallArea.h.getY());
            output.putDouble("boxZH", wallArea.h.getZ());
        }
        
        if (blockPortalShape != null) {
            CompoundTag shapeTag = blockPortalShape.toTag();
            output.store("blockPortalShape", CompoundTag.CODEC, shapeTag);
        }
        
        output.putBoolean("unbreakable", unbreakable);
    }
    
    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            if (!unbreakable) {
                if (level().getGameTime() % 10 == getId() % 10) {
                    checkWallIntegrity();
                }
            }
        }
    }
    
    @Override
    public boolean isPortalValid() {
        return super.isPortalValid() && (wallArea != null || blockPortalShape != null);
    }
    
    private void checkWallIntegrity() {
        boolean wallValid;
        if (wallArea != null) {
            wallValid = wallArea.fastStream().allMatch(
                blockPos -> isGlass(level(), blockPos)
            );
        }
        else if (blockPortalShape != null) {
            wallValid = blockPortalShape.area.stream().allMatch(
                blockPos -> isGlass(level(), blockPos)
            );
        }
        else {
            wallValid = false;
        }
        if (!wallValid) {
            remove(RemovalReason.KILLED);
        }
    }
    
    public static boolean isGlass(Level world, BlockPos blockPos) {
        Block block = world.getBlockState(blockPos).getBlock();
        return block == Blocks.GLASS
            || block == Blocks.GLASS_PANE
            || block instanceof StainedGlassBlock
            || block instanceof StainedGlassPaneBlock;
    }
    
    private static boolean isGlassPane(Level world, BlockPos blockPos) {
        Block block = world.getBlockState(blockPos).getBlock();
        return block == Blocks.GLASS_PANE || block instanceof StainedGlassPaneBlock;
    }
    
    public static BreakableMirror createMirror(
        ServerLevel world,
        BlockPos glassPos,
        Direction facing
    ) {
        if (!isGlass(world, glassPos)) {
            return null;
        }
        
        boolean isPane = isGlassPane(world, glassPos);
        
        // the top of stick-shape glass pane is too small. should not generate mirror there.
        if (facing.getAxis() == Direction.Axis.Y && isPane) {
            return null;
        }
    
        Predicate<BlockPos> glassWallPredicate = blockPos ->
            isGlass(world, blockPos)
                && (isPane == isGlassPane(world, blockPos))
                && world.getBlockState(blockPos.relative(facing)).isAir();
        BlockPortalShape shape = BlockPortalShape.findArea(
            glassPos, facing.getAxis(),
            glassWallPredicate,
            blockPos -> !glassWallPredicate.test(blockPos)
        );
        
        if (shape == null) {
            return null;
        }
        
        BreakableMirror breakableMirror = BreakableMirror.ENTITY_TYPE.create(world, EntitySpawnReason.COMMAND);
        assert breakableMirror != null;
        double distanceToCenter = isPane ? (1.0 / 16) : 0.5;
        
        breakableMirror.blockPortalShape = shape;
        
        AABB wallBox = McHelper.getWallBox(world, shape.area.stream());
        if (wallBox == null) {
            return null;
        }
        
        Vec3 pos = Helper.getBoxSurfaceInversed(wallBox, facing.getOpposite()).getCenter();
        pos = Helper.putCoordinate(
            //getWallBox is incorrect with corner glass pane so correct the coordinate on the normal axis
            pos, facing.getAxis(),
            Helper.getCoordinate(
                shape.innerAreaBox.getCenterVec().add(
                    Vec3.atLowerCornerOf(facing.getUnitVec3i()).scale(distanceToCenter)
                ),
                facing.getAxis()
            )
        );
        breakableMirror.setPos(pos.x, pos.y, pos.z);
        breakableMirror.setDestination(pos);
        breakableMirror.setDestDim(world.dimension());
        
        Pair<Direction, Direction> perpendicularDirections = Helper.getPerpendicularDirections(facing);
        Direction wDirection = perpendicularDirections.getLeft();
        Direction hDirection = perpendicularDirections.getRight();
        breakableMirror.setWidth(Helper.getCoordinate(Helper.getBoxSize(wallBox), wDirection.getAxis()));
        breakableMirror.setHeight(Helper.getCoordinate(Helper.getBoxSize(wallBox), hDirection.getAxis()));
        breakableMirror.setAxisW(Vec3.atLowerCornerOf(wDirection.getUnitVec3i()));
        breakableMirror.setAxisH(Vec3.atLowerCornerOf(hDirection.getUnitVec3i()));
        
        initializeMirrorGeometryShape(breakableMirror, facing, shape);
        
        breakIntersectedMirror(breakableMirror);
        
        world.addFreshEntity(breakableMirror);
        
        return breakableMirror;
    }
    
    private static void initializeMirrorGeometryShape(
        BreakableMirror breakableMirror, Direction facing, BlockPortalShape shape
    ) {
        if (shape.isRectangle()) {
            // if it's rectangular, no special shape
            // this does not handle the jagged glass pane edge
            breakableMirror.setPortalShapeToDefault();
            return;
        }
        
        Vec3 center = breakableMirror.getOriginPos();
        Level world = breakableMirror.level();
        Vec3 axisW = breakableMirror.getAxisW();
        Vec3 axisH = breakableMirror.getAxisH();
        
        Mesh2D mesh2D = new Mesh2D();
        for (BlockPos blockPos : shape.area) {
            VoxelShape collisionShape = world.getBlockState(blockPos).getCollisionShape(world, blockPos);
            
            if (!collisionShape.isEmpty()) {
                AABB bounds = collisionShape.bounds().move(Vec3.atLowerCornerOf(blockPos));
                Vec3 p1 = new Vec3(bounds.minX, bounds.minY, bounds.minZ);
                Vec3 p2 = new Vec3(bounds.maxX, bounds.maxY, bounds.maxZ);
                double p1LocalX = p1.subtract(center).dot(axisW);
                double p1LocalY = p1.subtract(center).dot(axisH);
                double p2LocalX = p2.subtract(center).dot(axisW);
                double p2LocalY = p2.subtract(center).dot(axisH);
                mesh2D.addQuad(
                    p1LocalX, p1LocalY,
                    p2LocalX, p2LocalY
                );
            }
        }
        
        breakableMirror.setPortalShape(new SpecialFlatPortalShape(mesh2D));
    }
    
    public IntBox getAreaBox() {
        if (wallArea != null) {
            return wallArea;
        }
        else if (blockPortalShape != null) {
            return blockPortalShape.innerAreaBox;
        }
        else {
            throw new RuntimeException();
        }
    }
    
    private static void breakIntersectedMirror(BreakableMirror newMirror) {
        McHelper.getEntitiesNearby(
            newMirror,
            BreakableMirror.class,
            IPGlobal.maxNormalPortalRadius
        ).stream().filter(
            mirror1 -> mirror1.getNormal().dot(newMirror.getNormal()) > 0.5
        ).filter(
            mirror1 -> IntBox.getIntersect(
                mirror1.getAreaBox(), newMirror.getAreaBox()
            ) != null
        ).filter(
            mirror -> mirror != newMirror
        ).forEach(
            e -> e.remove(RemovalReason.KILLED)
        );
    }
    
}
