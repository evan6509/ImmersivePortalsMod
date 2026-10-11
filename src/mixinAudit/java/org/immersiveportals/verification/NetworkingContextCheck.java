package org.immersiveportals.verification;

import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.network.CapturedContextTask;
import qouteall.imm_ptl.core.network.DeferredPacketQueue;
import qouteall.imm_ptl.core.network.PacketRedirection;
import qouteall.imm_ptl.core.network.PositionCorrection;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/** Protocol and deferred ownership checks without a window, client, or GPU. */
public final class NetworkingContextCheck {
    private static int assertions;

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        checkCorrections();
        checkDeferredPackets();
        checkCapturedWorlds();
        System.out.println("Networking context verification passed: " + assertions + " assertions");
    }

    private static void checkCorrections() {
        PositionMoveRotation before = state(100, 70, -30, 1, 2, 3, 40, 20);
        PositionMoveRotation change = state(5, 8, -2, 0.25, -0.5, 0.75, 15, -5);
        for (int mask = 0; mask < (1 << Relative.values().length); mask++) {
            Set<Relative> relatives = Relative.unpack(mask);
            ClientboundPlayerPositionPacket packet = ClientboundPlayerPositionPacket.of(173, change, relatives);
            FriendlyByteBuf vanillaBuffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                ClientboundPlayerPositionPacket.STREAM_CODEC.encode(vanillaBuffer, packet);
                expect(packet.equals(ClientboundPlayerPositionPacket.STREAM_CODEC.decode(vanillaBuffer)),
                    "vanilla correction codec must preserve ID, flags, motion, position and rotation");
                expect(!vanillaBuffer.isReadable(), "vanilla correction codec must consume all bytes");
            }
            finally {
                vanillaBuffer.release();
            }
            RegistryFriendlyByteBuf redirectedBuffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            try {
                PacketRedirection.Payload original = new PacketRedirection.Payload(-7, packet);
                PacketRedirection.Payload.CODEC.encode(redirectedBuffer, original);
                expect(original.equals(PacketRedirection.Payload.CODEC.decode(redirectedBuffer)),
                    "existing redirection codec must retain destination and the complete correction");
                expect(!redirectedBuffer.isReadable(), "redirected codec must consume all bytes");
            }
            finally {
                redirectedBuffer.release();
            }
            ClientboundPlayerPositionPacket absolute = PositionCorrection.makeAbsolute(before, packet);
            expect(absolute.id() == packet.id(), "normalization must retain vanilla acknowledgment ID");
            expect(absolute.relatives().isEmpty(), "resolved cross-world corrections must contain no relative offsets");
            expect(absolute.change().equals(PositionMoveRotation.calculateAbsolute(before, change, relatives)),
                "normalization must agree with vanilla for every flag combination");
            PositionMoveRotation afterSwitch = new PositionMoveRotation(
                absolute.change().position(), before.deltaMovement(), before.yRot(), before.xRot()
            );
            expect(absolute.change().equals(PositionMoveRotation.calculateAbsolute(
                afterSwitch, absolute.change(), absolute.relatives()
            )), "vanilla application after a dimension switch must not apply offsets or motion twice");
        }
        ClientboundPlayerPositionPacket mixed = PositionCorrection.makeAbsolute(before,
            ClientboundPlayerPositionPacket.of(9, change, Set.of(Relative.X, Relative.Z,
                Relative.Y_ROT, Relative.DELTA_Y)));
        expect(mixed.change().equals(state(105, 8, -32, 0.25, 1.5, 0.75, 55, -5)),
            "mixed absolute/relative coordinates, velocity and angles must resolve independently");
        PositionMoveRotation rotatingBefore = state(0, 0, 0, 0, 0, 1, 0, 0);
        ClientboundPlayerPositionPacket rotated = PositionCorrection.makeAbsolute(rotatingBefore,
            ClientboundPlayerPositionPacket.of(10, state(0, 0, 0, 0, 0, 0, 90, 0),
                Set.of(Relative.ROTATE_DELTA, Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z)));
        near(rotated.change().deltaMovement().x, -1, "yaw change must rotate relative velocity");
        near(rotated.change().deltaMovement().z, 0, "yaw rotation must not keep the old forward velocity");
        ClientboundPlayerPositionPacket clamped = PositionCorrection.makeAbsolute(before,
            ClientboundPlayerPositionPacket.of(11, state(0, 0, 0, 0, 0, 0, 0, 85), Set.of(Relative.X_ROT)));
        near(clamped.change().xRot(), 90, "relative pitch must retain vanilla clamping");

        for (PositionMoveRotation invalid : List.of(
            state(Double.NaN, 0, 0, 0, 0, 0, 0, 0),
            state(0, Double.POSITIVE_INFINITY, 0, 0, 0, 0, 0, 0),
            state(0, 0, 0, 0, Double.NEGATIVE_INFINITY, 0, 0, 0),
            state(0, 0, 0, 0, 0, 0, Float.NaN, 0),
            state(0, 0, 0, 0, 0, 0, 0, Float.POSITIVE_INFINITY)
        )) {
            expect(!PositionCorrection.isFinite(invalid), "non-finite correction component must be rejected");
            rejects(() -> PositionCorrection.makeAbsolute(before, ClientboundPlayerPositionPacket.of(1, invalid, Set.of())));
            rejects(() -> PositionCorrection.makeAbsolute(invalid, ClientboundPlayerPositionPacket.of(1, change, Set.of())));
        }
        rejects(() -> PositionCorrection.makeAbsolute(state(Double.MAX_VALUE, 0, 0, 0, 0, 0, 0, 0),
            ClientboundPlayerPositionPacket.of(1, state(Double.MAX_VALUE, 0, 0, 0, 0, 0, 0, 0), Set.of(Relative.X))));
        rejects(() -> PositionCorrection.makeAbsolute(state(0, 0, 0, Double.MAX_VALUE, 0, 0, 0, 0),
            ClientboundPlayerPositionPacket.of(1, state(0, 0, 0, Double.MAX_VALUE, 0, 0, 0, 0), Set.of(Relative.DELTA_X))));

        Packet<ClientGamePacketListener> wrapped = asGamePacket(new ClientboundCustomPayloadPacket(
            new PacketRedirection.Payload(42, ClientboundPlayerPositionPacket.of(77, change, Relative.ALL))
        ));
        // Null server/dimension is safe only if the existing wrapper is retained before lookup.
        expect(PacketRedirection.createRedirectedMessage(null, null, wrapped) == wrapped,
            "forced redirection must preserve an already wrapped correction without nesting or replacing destination");
    }

    private static void checkDeferredPackets() {
        DeferredPacketQueue<Integer> queue = new DeferredPacketQueue<>();
        List<Integer> applied = new ArrayList<>();
        queue.add(1);
        queue.add(2);
        expect(!queue.drain(packet -> null), "temporary context must defer the head packet");
        expect(applied.isEmpty(), "later packets must not overtake a deferred correction");
        expect(queue.drain(packet -> () -> {
            applied.add(packet);
            if (packet == 1) {
                queue.add(3);
                expect(!queue.drain(next -> () -> applied.add(next)), "reentrant arrivals must not start a nested drain");
            }
        }), "ready context must drain all queued corrections");
        expect(applied.equals(List.of(1, 2, 3)), "reentrant corrections must retain arrival order");
        expect(!queue.isDraining(), "successful dispatch must release the drain guard");
        queue.add(4);
        expect(!queue.drain(packet -> null), "cleanup case must start with a deferred packet");
        queue.clear();
        queue.add(5);
        expect(queue.drain(packet -> () -> applied.add(packet)), "a new connection must drain after cleanup");
        expect(applied.equals(List.of(1, 2, 3, 5)), "cleanup must discard corrections from the previous connection");
        queue.add(6);
        queue.add(7);
        try {
            queue.drain(packet -> () -> {
                applied.add(packet);
                throw new ExpectedFailure();
            });
            throw new AssertionError("application failure must propagate");
        }
        catch (ExpectedFailure expected) {
            expect(!queue.isDraining(), "failing dispatch must release the drain guard");
        }
        expect(queue.drain(packet -> () -> applied.add(packet)), "packets following a failed application must remain drainable");
        expect(applied.equals(List.of(1, 2, 3, 5, 6, 7)), "a partly applied correction must not be replayed after failure");

        queue.add(8);
        expect(queue.drain(packet -> {
            queue.clear();
            return () -> applied.add(packet);
        }), "cleanup inside preparation must finish without removing an empty queue");
        expect(applied.equals(List.of(1, 2, 3, 5, 6, 7)),
            "cleanup during preparation must cancel the prepared correction");
        Integer samePacket = 1000;
        queue.add(samePacket);
        boolean[] replaced = {false};
        expect(queue.drain(packet -> {
            if (!replaced[0]) {
                replaced[0] = true;
                queue.clear();
                queue.add(samePacket);
                return () -> applied.add(-packet);
            }
            return () -> applied.add(packet);
        }), "replacement during preparation must be prepared and drained independently");
        expect(applied.equals(List.of(1, 2, 3, 5, 6, 7, 1000)),
            "clear and replacement of the same object must cancel the stale application");
        queue.add(9);
        expect(queue.drain(packet -> {
            if (packet == 9) {
                queue.clear();
                queue.add(10);
                return null;
            }
            return () -> applied.add(packet);
        }), "a cancelled wait must not defer a ready replacement packet");
        expect(applied.equals(List.of(1, 2, 3, 5, 6, 7, 1000, 10)),
            "replacement packet must not be removed with the cancelled head");
    }

    private static void checkCapturedWorlds() {
        AtomicReference<String> listenerWorld = new AtomicReference<>("destination");
        List<String> trace = new ArrayList<>();
        List<Runnable> lightQueue = new ArrayList<>();
        for (String operation : List.of("load", "update", "remove")) {
            lightQueue.add(CapturedContextTask.wrap("destination", listenerWorld::get, listenerWorld::set,
                () -> trace.add(operation + ":" + listenerWorld.get())));
        }
        listenerWorld.set("active");
        for (Runnable task : lightQueue) {
            task.run();
            expect(listenerWorld.get().equals("active"), "every light queue owner must restore the current listener world");
        }
        expect(trace.equals(List.of("load:destination", "update:destination", "remove:destination")),
            "load, update and removal must use their captured destination in queue order");
        CapturedContextTask.wrap("outer", listenerWorld::get, listenerWorld::set, () -> {
            expect(listenerWorld.get().equals("outer"), "outer deferred work must see its captured owner");
            CapturedContextTask.wrap("inner", listenerWorld::get, listenerWorld::set,
                () -> expect(listenerWorld.get().equals("inner"), "nested work must see the inner owner")).run();
            expect(listenerWorld.get().equals("outer"), "nested work must restore the outer owner");
        }).run();
        expect(listenerWorld.get().equals("active"), "nested work must restore the active world");
        try {
            CapturedContextTask.wrap("destination", listenerWorld::get, listenerWorld::set, () -> {
                expect(listenerWorld.get().equals("destination"), "failing work must still see its captured owner");
                throw new ExpectedFailure();
            }).run();
            throw new AssertionError("light callback failure must propagate");
        }
        catch (ExpectedFailure expected) {
            expect(listenerWorld.get().equals("active"), "light callback failure must restore the active listener world");
        }
    }

    private static PositionMoveRotation state(double x, double y, double z, double dx, double dy, double dz, float yaw, float pitch) {
        return new PositionMoveRotation(new Vec3(x, y, z), new Vec3(dx, dy, dz), yaw, pitch);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Packet<ClientGamePacketListener> asGamePacket(Packet<?> packet) {
        return (Packet) packet;
    }

    private static void rejects(Runnable task) {
        try {
            task.run();
            throw new AssertionError("non-finite resolution must fail before teleportation");
        }
        catch (IllegalArgumentException expected) {
            assertions++;
        }
    }

    private static void near(double actual, double expected, String message) {
        expect(Math.abs(actual - expected) < 1.0E-5, message + ": " + actual + " != " + expected);
    }

    private static void expect(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static final class ExpectedFailure extends RuntimeException {}
}
