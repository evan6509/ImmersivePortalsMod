package qouteall.imm_ptl.core;

import net.minecraft.client.ClientClockManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/** Runs on the client thread of the disposable render-scope test. */
public final class RemoteTickSmokeCheck {
    public static void run(Minecraft client, ClientLevel remote) {
        var camera = client.gameRenderer.mainCamera();
        Vec3 original = camera.position();
        Vec3 center = original.add(121, -20, 9);
        var sentinel = new RuntimeException("remote particle failure");
        try {
            ClientWorldLoader.withRemoteCamera(camera, center, () -> {
                if (!camera.position().equals(center)) throw new AssertionError("camera was not switched");
                throw sentinel;
            });
            throw new AssertionError("remote error was swallowed");
        } catch (RuntimeException failure) {
            if (failure != sentinel) throw failure;
        }
        if (!camera.position().equals(original)) throw new AssertionError("remote tick displaced camera");

        long savedTime = remote.getGameTime();
        boolean previous = ClientWorldLoader.isClientRemoteTicking;
        try {
            var field = ClientClockManager.class.getDeclaredField("lastTickGameTime");
            field.setAccessible(true);
            var tick = ClientLevel.class.getDeclaredMethod("tickTime");
            tick.setAccessible(true);
            if (remote.clockManager() != client.level.clockManager()) throw new AssertionError("unshared connection clock");
            long before = field.getLong(remote.clockManager());
            remote.setTimeFromServer(before - 12000);
            ClientWorldLoader.isClientRemoteTicking = true;
            tick.invoke(remote);
            if (remote.getGameTime() != before - 11999 || field.getLong(remote.clockManager()) != before) {
                throw new AssertionError("remote level did not advance independently of shared clock");
            }
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("remote clock probe failed", failure);
        } finally {
            ClientWorldLoader.isClientRemoteTicking = previous;
            remote.setTimeFromServer(savedTime);
        }
    }
}
