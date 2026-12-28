package qouteall.imm_ptl.core.compat;

import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import qouteall.q_misc_util.my_util.DQuaternion;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Adapter for the attribute-based unofficial 26.2 GravityChanger port. */
public class ReflectiveGravityInvoker extends GravityChangerInterface.Invoker {
    private final Method direction;
    private final Method setDirection;
    private final Method playerToWorld;
    private final Method worldToPlayer;
    private final Method worldRotation;
    private final Method decodeDirection;
    private final Holder<Attribute> gravityAttribute;
    private final Field lastMoveDelta;
    private final Field lastMoveMovement;

    @SuppressWarnings("unchecked")
    public ReflectiveGravityInvoker() throws ReflectiveOperationException {
        Class<?> util = Class.forName("com.moigferdsrte.gravitychanger.util.GravityDirectionUtil");
        Class<?> rotation = Class.forName("com.moigferdsrte.gravitychanger.util.RotationUtil");
        direction = util.getMethod("getGravityDirection", Entity.class);
        setDirection = util.getMethod("setGravityDirection", LivingEntity.class, Direction.class);
        playerToWorld = rotation.getMethod("vecPlayerToWorld", Vec3.class, Direction.class);
        worldToPlayer = rotation.getMethod("vecWorldToPlayer", Vec3.class, Direction.class);
        worldRotation = rotation.getMethod("getWorldRotationQuaternion", Direction.class);
        decodeDirection = Class.forName("com.moigferdsrte.gravitychanger.attributes.DirectionalAttribute")
            .getMethod("toDirection", double.class);
        gravityAttribute = (Holder<Attribute>) Class.forName("com.moigferdsrte.gravitychanger.init.ModAttributes")
            .getField("GRAVITY_DIRECTION").get(null);
        lastMoveDelta = Entity.class.getDeclaredField("gravitychanger$lastMoveDelta");
        lastMoveMovement = Entity.class.getDeclaredField("gravitychanger$lastMoveMovement");
        lastMoveDelta.setAccessible(true);
        lastMoveMovement.setAccessible(true);
    }

    @Override
    public boolean isGravityChangerPresent() { return true; }

    @Override
    public Vec3 getEyeOffset(Entity entity) {
        return transformPlayerToWorld(getGravityDirection(entity), new Vec3(0, entity.getEyeHeight(), 0));
    }

    @Override
    public Direction getGravityDirection(Entity entity) { return (Direction) invoke(direction, entity); }

    @Override
    public Direction getBaseGravityDirection(Entity entity) {
        if (entity instanceof LivingEntity living) {
            var attribute = living.getAttribute(gravityAttribute);
            if (attribute != null) return (Direction) invoke(decodeDirection, attribute.getBaseValue());
        }
        return Direction.DOWN;
    }

    @Override
    public void setBaseGravityDirectionServer(Entity entity, Direction value) {
        if (entity instanceof LivingEntity living) invoke(setDirection, living, value);
    }

    @Override
    public void setClientPlayerGravityDirection(Player player, Direction value) {
        setBaseGravityDirectionServer(player, value);
    }

    @Override
    public DQuaternion getExtraCameraRotation(Direction value) {
        return value == Direction.DOWN ? null : DQuaternion.fromMcQuaternion((Quaternionf) invoke(worldRotation, value));
    }

    @Override
    public Vec3 transformPlayerToWorld(Direction value, Vec3 vector) { return (Vec3) invoke(playerToWorld, vector, value); }

    @Override
    public Vec3 transformWorldToPlayer(Direction value, Vec3 vector) { return (Vec3) invoke(worldToPlayer, vector, value); }

    @Override
    public Direction transformDirPlayerToWorld(Direction gravity, Direction value) {
        return Direction.getApproximateNearest(transformPlayerToWorld(gravity, Vec3.atLowerCornerOf(value.getUnitVec3i())));
    }

    @Override
    public Direction transformDirWorldToPlayer(Direction gravity, Direction value) {
        return Direction.getApproximateNearest(transformWorldToPlayer(gravity, Vec3.atLowerCornerOf(value.getUnitVec3i())));
    }

    @Override
    public void recordCollisionMovement(Entity entity, Vec3 attemptedMove, Vec3 collidedMove) {
        // Its Entity.move redirects use these values for ground state, velocity restitution
        // and fall damage. A portal result bypasses its normal collision capture redirect.
        try {
            lastMoveDelta.set(entity, attemptedMove);
            lastMoveMovement.set(entity, collidedMove);
        }
        catch (IllegalAccessException e) {
            throw new IllegalStateException("Could not record GravityChanger collision movement", e);
        }
    }

    // This port stores delta movement in world coordinates, unlike the old API.
    private static Object invoke(Method method, Object... arguments) {
        try { return method.invoke(null, arguments); }
        catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException exception) throw exception;
            if (e.getCause() instanceof Error error) throw error;
            throw new IllegalStateException("GravityChanger callback failed", e.getCause());
        }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("GravityChanger callback failed", e); }
    }
}
