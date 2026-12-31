package qouteall.imm_ptl.core.portal.nether_portal;

import com.mojang.serialization.Codec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import qouteall.imm_ptl.core.McHelper;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Destination-local tombstones survive entity unloads and server restarts. */
final class PendingPortalBreaks extends SavedData {
    private static final SavedDataType<PendingPortalBreaks> TYPE = new SavedDataType<>(
        McHelper.newResourceLocation("immersive_portals", "pending_breaks"),
        PendingPortalBreaks::new,
        Codec.STRING.listOf().fieldOf("portals").codec().xmap(
            ids -> {
                var result = new PendingPortalBreaks();
                ids.forEach(id -> result.pending.add(UUID.fromString(id)));
                return result;
            },
            breaks -> breaks.pending.stream().map(UUID::toString).toList()
        ), DataFixTypes.LEVEL
    );

    private final Set<UUID> pending = new HashSet<>();

    static PendingPortalBreaks get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    void request(UUID id) {
        if (pending.add(id)) setDirty();
    }

    boolean contains(UUID id) {
        return pending.contains(id);
    }

    void complete(UUID id) {
        if (pending.remove(id)) setDirty();
    }
}
