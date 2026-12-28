package org.immersiveportals.verification;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import qouteall.imm_ptl.core.portal.PortalPlaceholderBlock;

/** Checks the registered block's state API after normal mod initialization. */
public final class PlaceholderBlockSmokeCheck {
    public static void run(BlockState state) {
        expect(state.is(PortalPlaceholderBlock.instance), "expected the registered portal placeholder block");
        for (Direction.Axis axis : Direction.Axis.values()) {
            BlockState oriented = state.setValue(PortalPlaceholderBlock.AXIS, axis);
            expect(oriented.getRenderShape() == RenderShape.INVISIBLE,
                "placeholder must stay invisible for axis " + axis);
            expect(oriented.propagatesSkylightDown() && oriented.getLightDampening() == 0,
                "placeholder must transmit skylight without dampening for axis " + axis);
            expect(oriented.getLightEmission() == 15,
                "placeholder must retain its emitted light for axis " + axis);
            expect(oriented.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty(),
                "placeholder must retain empty collision for axis " + axis);
            expect(oriented.getOcclusionShape().isEmpty() && !oriented.isSolidRender(),
                "placeholder must retain empty occlusion for axis " + axis);

            AABB expected = switch (axis) {
                case X -> new AABB(0.375, 0, 0, 0.625, 1, 1);
                case Y -> new AABB(0, 0.375, 0, 1, 0.625, 1);
                case Z -> new AABB(0, 0, 0.375, 1, 1, 0.625);
            };
            expect(oriented.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).bounds().equals(expected),
                "placeholder must retain its thin selection shape for axis " + axis);
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
