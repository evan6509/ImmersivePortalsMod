package qouteall.imm_ptl.core.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import org.joml.Matrix4fc;
import org.joml.Vector4fc;

import java.nio.ByteBuffer;

/** Matches the PortalDraw std140 block declared by both composition stages. */
public final class PortalDrawUniforms {
    public static final int SIZE = 160;

    private PortalDrawUniforms() {}

    public static void write(ByteBuffer target, Matrix4fc mvp, Vector4fc clip,
                             Matrix4fc destinationToSource, boolean fuse, boolean zeroToOne) {
        Std140Builder.intoBuffer(target)
            .putMat4f(mvp).putVec4(clip).putMat4f(destinationToSource)
            .putVec4(fuse ? 1 : 0, zeroToOne ? 1 : 0, 0, 0);
    }
}
