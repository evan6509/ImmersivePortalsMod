package qouteall.imm_ptl.core.portal;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

import java.util.UUID;

/** Exercise the actual extension reader and writer without opening a world. */
public final class PortalClusterStorageCheck {
    public static void main(String[] args) {
        String[] keys = {"reversePortalId", "flippedPortalId", "parallelPortalId"};
        UUID[] partners = {new UUID(-1, 7), new UUID(4, -9), new UUID(8, 13)};
        CompoundTag data = new CompoundTag();
        for (int i = 0; i < keys.length; i++) {
            data.putIntArray(keys[i], UUIDUtil.uuidToIntArray(partners[i]));
        }
        PortalExtension extension = new PortalExtension();
        for (int round = 0; round < 3; round++) {
            extension.readFromNbt(TagValueInput.create(ProblemReporter.DISCARDING, RegistryAccess.EMPTY, data));
            if (!partners[0].equals(extension.reversePortalId) || !partners[1].equals(extension.flippedPortalId)
                || !partners[2].equals(extension.parallelPortalId)) {
                throw new AssertionError("Cluster partner changed on load " + round);
            }
            var output = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
            extension.writeToNbt(output);
            data = output.buildResult();
            for (int i = 0; i < keys.length; i++) {
                if (!partners[i].toString().equals(data.getStringOr(keys[i], ""))) {
                    throw new AssertionError("Noncanonical UUID for " + keys[i]);
                }
            }
        }
        extension.readFromNbt(TagValueInput.create(ProblemReporter.DISCARDING, RegistryAccess.EMPTY, new CompoundTag()));
        if (extension.reversePortalId != null || extension.flippedPortalId != null || extension.parallelPortalId != null) {
            throw new AssertionError("Removed links survived a reload");
        }
        System.out.println("Portal cluster migration and round trips passed");
    }
}
