package qouteall.imm_ptl.core.compat.sodium_compatibility;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Supplies chunk readiness even when the optional optimization mixins are not packaged. */
public class ReflectiveSodiumInvoker extends SodiumInterface.Invoker {
    private final Method getTracker;
    private final Method addStatus;
    private final Method removeStatus;
    private final Method markSprite;
    private final int blockDataFlag;

    public ReflectiveSodiumInvoker() throws ReflectiveOperationException {
        Class<?> holder = Class.forName("net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTrackerHolder");
        Class<?> tracker = Class.forName("net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTracker");
        Class<?> status = Class.forName("net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkStatus");
        Class<?> sprites = Class.forName("net.caffeinemc.mods.sodium.client.render.texture.SpriteUtil");
        getTracker = holder.getMethod("get", ClientLevel.class);
        addStatus = tracker.getMethod("onChunkStatusAdded", int.class, int.class, int.class);
        removeStatus = tracker.getMethod("onChunkStatusRemoved", int.class, int.class, int.class);
        markSprite = sprites.getMethod("markSpriteActive", TextureAtlasSprite.class);
        blockDataFlag = status.getField("FLAG_HAS_BLOCK_DATA").getInt(null);
    }

    @Override
    public boolean isSodiumPresent() {
        return true;
    }

    @Override
    public void onClientChunkLoaded(ClientLevel world, int x, int z) {
        invoke(addStatus, invoke(getTracker, null, world), x, z, blockDataFlag);
    }

    @Override
    public void onClientChunkUnloaded(ClientLevel world, int x, int z) {
        invoke(removeStatus, invoke(getTracker, null, world), x, z, blockDataFlag);
    }

    @Override
    public void markSpriteActive(TextureAtlasSprite sprite) {
        invoke(markSprite, null, sprite);
    }

    private static Object invoke(Method method, Object receiver, Object... arguments) {
        try {
            return method.invoke(receiver, arguments);
        }
        catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException exception) {
                throw exception;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("Sodium compatibility callback failed", cause);
        }
        catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Sodium compatibility callback failed", e);
        }
    }
}
