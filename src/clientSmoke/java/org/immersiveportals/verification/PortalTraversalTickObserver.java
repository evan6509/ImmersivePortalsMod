package org.immersiveportals.verification;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.phys.Vec3;

/** Captures the live portal-teleport call mode for one specific fixture portal. */
public final class PortalTraversalTickObserver {
    public static volatile boolean enabled;
    public static volatile UUID expectedPortal;
    public static final AtomicInteger tickTeleportations = new AtomicInteger();
    public static final AtomicInteger renderTeleportations = new AtomicInteger();
    public static volatile Vec3 departureFeet;
    public static volatile Vec3 arrivalFeet;

    private PortalTraversalTickObserver() {}

    public static void reset(UUID portal) {
        expectedPortal = portal;
        tickTeleportations.set(0);
        renderTeleportations.set(0);
        departureFeet = null;
        arrivalFeet = null;
    }

    public static void record(boolean ticking, UUID portal) {
        if (!enabled || portal == null || !portal.equals(expectedPortal)) return;
        if (ticking) tickTeleportations.incrementAndGet();
        else renderTeleportations.incrementAndGet();
    }

    public static void recordPosition(UUID portal, Vec3 feet, boolean arrival) {
        if (!enabled || portal == null || !portal.equals(expectedPortal)) return;
        if (arrival) arrivalFeet = feet;
        else departureFeet = feet;
    }
}
