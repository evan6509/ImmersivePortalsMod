package qouteall.imm_ptl.core.mixin.common.collision;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.IPMcHelper;
import qouteall.imm_ptl.core.api.ImmPtlEntityExtension;
import qouteall.imm_ptl.core.collision.ActiveCollisionSweep;
import qouteall.imm_ptl.core.collision.PortalCollisionHandler;
import qouteall.imm_ptl.core.compat.GravityChangerInterface;
import qouteall.imm_ptl.core.ducks.IEEntity;
import qouteall.imm_ptl.core.miscellaneous.IPVanillaCopy;
import qouteall.imm_ptl.core.portal.EndPortalEntity;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.q_misc_util.Helper;
import qouteall.q_misc_util.my_util.CountDownInt;
import qouteall.q_misc_util.my_util.Plane;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@Mixin(Entity.class)
public abstract class MixinEntity implements IEEntity, ImmPtlEntityExtension {
    
    @Nullable
    @Unique
    private PortalCollisionHandler ip_portalCollisionHandler;

    @Unique private @Nullable ActiveCollisionSweep ip_blockEffectSweep;
    @Unique private @Nullable Vec3 ip_blockEffectFrom;
    @Unique private @Nullable Vec3 ip_blockEffectTo;

    @Shadow
    protected abstract AABB makeBoundingBox(Vec3 position);
    
    @Shadow
    private Level level;
    
    @Shadow
    public abstract Component getName();
    
    @Shadow
    public abstract double getX();
    
    @Shadow
    public abstract double getY();
    
    @Shadow
    public abstract double getZ();
    
    
    @Shadow
    public int tickCount;
    
    @Shadow
    protected abstract void unsetRemoved();
    
    @Shadow
    private Vec3 position;
    
    @Shadow
    private BlockPos blockPosition;
    
    @Shadow
    private ChunkPos chunkPosition;
    
    @Shadow @Final private static Logger LOGGER;
    @Shadow private @Nullable BlockState inBlockState;
    @Unique
    private static final CountDownInt IMM_PTL_LOG_COUNTER = new CountDownInt(20);
    
    @WrapOperation(
        method = "Lnet/minecraft/world/entity/Entity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"
        )
    )
    private Vec3 ip_handleCollisions(Entity entity, Vec3 attemptedMove, Operation<Vec3> original) {
        if (!IPGlobal.enableServerCollision) {
            if (!entity.level().isClientSide()) {
                if (entity instanceof Player) {
                    return ip_recordCustomCollision(entity, attemptedMove, attemptedMove);
                }
                else {
                    return ip_recordCustomCollision(entity, attemptedMove, Vec3.ZERO);
                }
            }
        }
        
        if (attemptedMove.lengthSqr() > 60 * 60) {
            // avoid loading too many chunks in collision calculation and lag the server
            if (IMM_PTL_LOG_COUNTER.tryDecrement()) {
                LOGGER.error(
                    "[ImmPtl] Skipping collision calculation because entity moves too fast {} {} {}",
                    entity, attemptedMove, entity.level().getGameTime(),
                    new Throwable()
                );
            }
            
            return ip_recordCustomCollision(entity, attemptedMove, Vec3.ZERO);
        }
        
        if (!IPGlobal.crossPortalCollision
            || ip_portalCollisionHandler == null
            || !ip_portalCollisionHandler.hasCollisionEntry()
        ) {
            return original.call(entity, attemptedMove);
        }
        
        Vec3 result = ip_portalCollisionHandler.handleCollision(
            (Entity) (Object) this, attemptedMove
        );
        
        if (result.lengthSqr() > 20 * 20) {
            if (IMM_PTL_LOG_COUNTER.tryDecrement()) {
                LOGGER.error(
                    "[ImmPtl] cross portal collision result too large {} {} {}",
                    this, attemptedMove, result
                );
            }
            return ip_recordCustomCollision(entity, attemptedMove, Vec3.ZERO);
        }
        
        return ip_recordCustomCollision(entity, attemptedMove, result);
    }

    @Unique
    private static Vec3 ip_recordCustomCollision(Entity entity, Vec3 attemptedMove, Vec3 result) {
        GravityChangerInterface.invoker.recordCollisionMovement(entity, attemptedMove, result);
        return result;
    }
    
    //don't burn when jumping into end portal
    // TODO make it work for all portals
    @Inject(
        method = "Lnet/minecraft/world/entity/Entity;fireImmune()Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private void onIsFireImmune(CallbackInfoReturnable<Boolean> cir) {
        if (ip_getCollidingPortal() instanceof EndPortalEntity) {
            cir.setReturnValue(true);
            cir.cancel();
        }
    }
    
    @WrapOperation(
        method = "checkInsideBlocks(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/InsideBlockEffectApplier$StepBasedCollector;Lit/unimi/dsi/fastutil/longs/LongSet;I)I",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/BlockGetter;forEachBlockIntersectedBetween(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/world/level/BlockGetter$BlockStepVisitor;)Z"
        )
    )
    private boolean ip_checkActiveBlockEffects(
        Vec3 from, Vec3 to, AABB deflatedTargetBox, BlockGetter.BlockStepVisitor visitor,
        Operation<Boolean> operation,
        @Local AtomicInteger iterations,
        @Local(argsOnly = true) int maxMovementIterations
    ) {
        if (ip_portalCollisionHandler == null || !ip_portalCollisionHandler.hasCollisionEntry()) {
            return operation.call(from, to, deflatedTargetBox, visitor);
        }

        Entity entity = (Entity) (Object) this;
        List<Plane> planes = new ArrayList<>();
        for (Portal portal : ip_portalCollisionHandler.getCollidingPortals()) {
            planes.addAll(portal.getPortalShape().getEntityActiveCollisionPlanes(portal, entity));
        }
        Vec3 travel = to.subtract(from);
        // Vanilla still selects cells with its deflated traversal box. Gate those
        // cells using raw active bounds, so thin partial-block/fluid overlaps are
        // not lost before their less aggressively deflated narrow phase runs.
        ActiveCollisionSweep sweep = new ActiveCollisionSweep(makeBoundingBox(from), travel, planes);
        ActiveCollisionSweep previousSweep = ip_blockEffectSweep;
        Vec3 previousFrom = ip_blockEffectFrom;
        Vec3 previousTo = ip_blockEffectTo;
        ip_blockEffectSweep = sweep;
        ip_blockEffectFrom = from;
        ip_blockEffectTo = to;
        try {
            return operation.call(from, to, deflatedTargetBox, (BlockGetter.BlockStepVisitor) (pos, step) -> {
                // Even suppressed cells consume vanilla's traversal budget. They must
                // not enter its effects visited set, because later segments may expose them.
                if (!entity.isAlive() || step >= maxMovementIterations) {
                    return false;
                }
                iterations.set(step);
                if (!sweep.intersectsWithinRaw(new AABB(pos), 1.0E-7)) {
                    return true;
                }
                return visitor.visit(pos, step);
            });
        }
        finally {
            ip_blockEffectSweep = previousSweep;
            ip_blockEffectFrom = previousFrom;
            ip_blockEffectTo = previousTo;
        }
    }

    @WrapOperation(
        method = "collidedWithShapeMovingFrom(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Ljava/util/List;)Z",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/phys/AABB;collidedAlongVector(Lnet/minecraft/world/phys/Vec3;Ljava/util/List;)Z"
        )
    )
    private boolean ip_checkActiveEffectShape(
        AABB rawBox, Vec3 travel, List<AABB> shape, Operation<Boolean> operation,
        @Local(argsOnly = true, ordinal = 0) Vec3 from,
        @Local(argsOnly = true, ordinal = 1) Vec3 to
    ) {
        boolean vanillaResult = operation.call(rawBox, travel, shape);
        if (!vanillaResult || ip_blockEffectSweep == null
            || !from.equals(ip_blockEffectFrom) || !to.equals(ip_blockEffectTo)) {
            return vanillaResult;
        }
        // Fluid AABBs arrive here already in world coordinates and retain their real
        // height. Partial block shapes use the same undeflated sweep and vanilla epsilon.
        return shape.stream().anyMatch(box -> ip_blockEffectSweep.intersectsWithinRaw(box, 1.0E-7));
    }

    @Redirect(
        method = "lambda$checkInsideBlocks$0",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;intersects(Lnet/minecraft/core/BlockPos;)Z")
    )
    private boolean ip_isInsideActiveTarget(AABB deflatedTargetBox, BlockPos pos) {
        AABB activeTarget = ip_getActiveCollisionBox(deflatedTargetBox);
        return activeTarget != null && activeTarget.intersects(pos);
    }
    
    // avoid suffocation when colliding with a portal on wall
    @Inject(method = "Lnet/minecraft/world/entity/Entity;isInWall()Z", at = @At("HEAD"), cancellable = true)
    private void onIsInsideWall(CallbackInfoReturnable<Boolean> cir) {
        if (ip_isRecentlyCollidingWithPortal()) {
            cir.setReturnValue(false);
        }
    }
    
    // for teleportation debug
    @Inject(
        method = "Lnet/minecraft/world/entity/Entity;setPosRaw(DDD)V",
        at = @At("HEAD")
    )
    private void onSetPos(double nx, double ny, double nz, CallbackInfo ci) {
        Entity this_ = (Entity) (Object) this;
        
        if (this_ instanceof Player) {
            if (IPGlobal.teleportationDebugEnabled) {
                if (Math.abs(getX() - nx) > 10 ||
                    Math.abs(getY() - ny) > 10 ||
                    Math.abs(getZ() - nz) > 10
                ) {
                    Helper.log(String.format(
                        "%s %s teleported from %s %s %s to %s %s %s",
                        getName().getContents(),
                        level.dimension(),
                        (int) getX(), (int) getY(), (int) getZ(),
                        (int) nx, (int) ny, (int) nz
                    ));
                    new Throwable().printStackTrace();
                }
            }
        }
    }
    
    // fix climbing onto ladder cross portal
    @Inject(method = "getInBlockState", at = @At("HEAD"), cancellable = true)
    private void onGetInBlockState(CallbackInfoReturnable<BlockState> cir) {
        Portal collidingPortal = ((IEEntity) this).ip_getCollidingPortal();
        Entity this_ = (Entity) (Object) this;
        if (collidingPortal != null) {
            if (collidingPortal.getNormal().y > 0) {
                BlockPos remoteLandingPos = BlockPos.containing(
                    collidingPortal.transformPoint(this_.position())
                );
                
                Level destinationWorld = collidingPortal.getDestinationWorld();
                
                if (destinationWorld.hasChunkAt(remoteLandingPos)) {
                    BlockState result = destinationWorld.getBlockState(remoteLandingPos);
                    
                    if (!result.isAir()) {
                        cir.setReturnValue(result);
                        cir.cancel();
                    }
                }
            }
        }
    }
    
//    // IDEA's conditional breakpoint hurts performance
//    @Inject(
//        method = "setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V",
//        at = @At("HEAD")
//    )
//    private void debug_onSetDeltaMovement(Vec3 deltaMovement, CallbackInfo ci) {
//        Entity this_ = (Entity) (Object) this;
//        if (this_ instanceof Player && this_.level().isClientSide()) {
//            int i = 0;
//        }
//    }
    
    @Override
    public Portal ip_getCollidingPortal() {
        if (ip_portalCollisionHandler == null) {
            return null;
        }
        if (ip_portalCollisionHandler.portalCollisions.isEmpty()) {
            return null;
        }
        return ip_portalCollisionHandler.portalCollisions.get(0).portal;
    }
    
    // this should be called between the range of updating last tick pos and calculating movement
    // because between these two operations, this tick pos is the same as last tick pos
    // CollisionHelper.getStretchedBoundingBox uses the difference between this tick pos and last tick pos
    @Override
    public void ip_tickCollidingPortal() {
        Entity this_ = (Entity) (Object) this;
        
        if (ip_portalCollisionHandler != null) {
            ip_portalCollisionHandler.update(this_);
        }
        
        if (level.isClientSide()) {
            IPMcHelper.onClientEntityTick(this_);
        }
    }
    
    @Override
    public void ip_notifyCollidingWithPortal(Entity portal) {
        Entity this_ = (Entity) (Object) this;
        
        if (ip_portalCollisionHandler == null) {
            ip_portalCollisionHandler = new PortalCollisionHandler();
        }
        
        ip_portalCollisionHandler.notifyCollidingWithPortal(this_, ((Portal) portal));
    }
    
    @Override
    public boolean ip_isCollidingWithPortal() {
        if (ip_portalCollisionHandler == null) {
            return false;
        }
        return ip_portalCollisionHandler.hasCollisionEntry();
    }
    
    @Override
    public boolean ip_isRecentlyCollidingWithPortal() {
        if (ip_portalCollisionHandler == null) {
            return false;
        }
        return ip_portalCollisionHandler.isRecentlyCollidingWithPortal((Entity) (Object) this);
    }
    
    @Shadow private ImmutableList<Entity> passengers;
    @Shadow protected abstract boolean couldAcceptPassenger();

    @Override
    public boolean ip_canRestorePassengers() {
        return couldAcceptPassenger() && ((Entity) (Object) this).getType().canSerialize();
    }

    @Override
    public void ip_restorePassengerOrder(List<Entity> order) {
        // addPassenger promotes a player ahead of a non-player first rider.
        // Such a mixed order is possible after a previous driver dismounted.
        // Only reorder existing seats, never synthesize a riding relationship.
        if (!passengers.equals(order) && passengers.size() == order.size()
            && order.stream().allMatch(rider -> rider.getVehicle() == (Object) this)) {
            passengers = ImmutableList.copyOf(order);
        }
    }

    @Override
    public void ip_unsetRemoved() {
        unsetRemoved();
    }
    
    /**
     * {@link Entity#setPosRaw(double, double, double)}
     */
    @IPVanillaCopy
    @Override
    public void ip_setPositionWithoutTriggeringCallback(Vec3 newPos) {
        double x = newPos.x;
        double y = newPos.y;
        double z = newPos.z;
        
        if (this.position.x != x || this.position.y != y || this.position.z != z) {
            this.position = new Vec3(x, y, z);
            int bx = Mth.floor(x);
            int by = Mth.floor(y);
            int bz = Mth.floor(z);
            if (bx != this.blockPosition.getX()
                || by != this.blockPosition.getY()
                || bz != this.blockPosition.getZ()
            ) {
                this.blockPosition = new BlockPos(bx, by, bz);
                this.inBlockState = null;
                if (SectionPos.blockToSectionCoord(bx) != this.chunkPosition.x()
                    || SectionPos.blockToSectionCoord(bz) != this.chunkPosition.z()
                ) {
                    this.chunkPosition = ChunkPos.containing(this.blockPosition);
                }
            }
        }
    }
    
    @Override
    public void ip_clearCollidingPortal() {
        ip_portalCollisionHandler = null;
    }
    
    @Nullable
    @Override
    public AABB ip_getActiveCollisionBox(AABB originalBox) {
        Entity this_ = (Entity) (Object) this;
        
        if (ip_portalCollisionHandler == null) {
            return originalBox;
        }
        
        return ip_portalCollisionHandler.getActiveCollisionBox(this_, originalBox);
    }
    
    @Nullable
    @Override
    public PortalCollisionHandler ip_getPortalCollisionHandler() {
        return ip_portalCollisionHandler;
    }
    
    @Override
    public PortalCollisionHandler ip_getOrCreatePortalCollisionHandler() {
        if (ip_portalCollisionHandler == null) {
            ip_portalCollisionHandler = new PortalCollisionHandler();
        }
        return ip_portalCollisionHandler;
    }
    
    @Override
    public void ip_setPortalCollisionHandler(@Nullable PortalCollisionHandler handler) {
        ip_portalCollisionHandler = handler;
    }
    
    @Override
    public void ip_setWorld(Level world) {
        this.level = world;
    }
    
    // don't use game time because client game time may jump due to time synchronization
    private long ip_getStableTiming() {
        return tickCount;
    }
}
