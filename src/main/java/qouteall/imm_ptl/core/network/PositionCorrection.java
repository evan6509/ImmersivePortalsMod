package qouteall.imm_ptl.core.network;

import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/** Resolves a correction against the player state before changing dimensions. */
public final class PositionCorrection {
    private PositionCorrection() {}

    public static ClientboundPlayerPositionPacket makeAbsolute(
        PositionMoveRotation before, ClientboundPlayerPositionPacket packet
    ) {
        if (!isFinite(before) || !isFinite(packet.change())) {
            throw new IllegalArgumentException("Non-finite position correction");
        }
        PositionMoveRotation absolute = PositionMoveRotation.calculateAbsolute(
            before, packet.change(), packet.relatives()
        );
        if (!isFinite(absolute)) {
            throw new IllegalArgumentException("Non-finite resolved position correction");
        }
        return ClientboundPlayerPositionPacket.of(packet.id(), absolute, Set.of());
    }

    public static boolean isFinite(PositionMoveRotation state) {
        return state != null && isFinite(state.position()) && isFinite(state.deltaMovement())
            && Float.isFinite(state.yRot()) && Float.isFinite(state.xRot());
    }

    private static boolean isFinite(Vec3 vector) {
        return vector != null && Double.isFinite(vector.x) && Double.isFinite(vector.y)
            && Double.isFinite(vector.z);
    }
}
