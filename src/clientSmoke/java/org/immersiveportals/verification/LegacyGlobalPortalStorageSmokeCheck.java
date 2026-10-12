package org.immersiveportals.verification;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ReportedNbtException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.portal.global_portals.GlobalPortalStorage;
import qouteall.imm_ptl.core.portal.global_portals.WorldWrappingPortal;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Real saved-data IO against isolated world directories, with the live server's registries. */
public final class LegacyGlobalPortalStorageSmokeCheck {
    public static void run(MinecraftServer server) {
        try {
            Method factory = GlobalPortalStorage.class.getDeclaredMethod("createDataType",
                ServerLevel.class, SavedDataStorage.class, Path.class);
            factory.setAccessible(true);
            for (ServerLevel level : server.getAllLevels()) {
                for (boolean relocated : new boolean[]{false, true}) {
                    checkMigration(level, factory, relocated);
                }
            }
            checkUnreadableLegacy(server.overworld(), factory);
        }
        catch (ReflectiveOperationException | IOException e) {
            throw new AssertionError("Could not verify legacy global portal storage", e);
        }
        System.out.println("ImmPtl legacy global portal storage smoke passed: dimension paths, wrapping data, bedrock settings, save/reload, current-file precedence and corrupt-file protection");
    }

    private static void checkMigration(ServerLevel level, Method factory, boolean relocated)
        throws ReflectiveOperationException, IOException {
        Path root = Files.createTempDirectory("immptl-global-storage-");
        try {
            Path dimensionFolder = level.dimension().identifier().resolveAgainst(root.resolve("dimensions"));
            Path oldFolder = level.dimension() == Level.OVERWORLD ? root
                : level.dimension() == Level.NETHER ? root.resolve("DIM-1")
                : level.dimension() == Level.END ? root.resolve("DIM1") : dimensionFolder;
            Path legacyFile = (relocated ? dimensionFolder : oldFolder).resolve("data/global_portal.dat");
            Files.createDirectories(legacyFile.getParent());
            var source = new GlobalPortalStorage(level);
            var portal = new WorldWrappingPortal(WorldWrappingPortal.ENTITY_TYPE, level);
            portal.setPos(10, 64, 20);
            portal.setDestDim(level.dimension());
            portal.setDestination(new Vec3(10, 64, 30));
            portal.setOrientation(new Vec3(1, 0, 0), new Vec3(0, 1, 0));
            portal.setPortalSize(4, 6, 0);
            portal.isInward = false;
            portal.zoneId = 37;
            source.data.add(portal);
            source.bedrockReplacement = Blocks.OBSIDIAN.defaultBlockState();
            var wrapper = new CompoundTag();
            // The original MC 1.21.1 save version exercises the real data-fixer path.
            wrapper.putInt("DataVersion", 3955);
            wrapper.put("data", source.save(level.registryAccess()));
            NbtIo.writeCompressed(wrapper, legacyFile);
            byte[] original = Files.readAllBytes(legacyFile);
            try (var disk = disk(level, dimensionFolder)) {
                var type = type(factory, level, disk, root);
                var imported = disk.computeIfAbsent(type);
                checkContents(imported, 37, Blocks.OBSIDIAN);
                expect(imported.isDirty(), "legacy import must be saved to the current path");
                expect(disk.computeIfAbsent(type) == imported, "repeat lookup must retain the imported instance");
                ((WorldWrappingPortal) imported.data.getFirst()).zoneId = 38;
                imported.bedrockReplacement = Blocks.GOLD_BLOCK.defaultBlockState();
                imported.setDirty();
                disk.saveAndJoin();
            }
            expect(Files.isRegularFile(dimensionFolder.resolve("data/minecraft/global_portal.dat")),
                "import must save at the namespaced dimension path");
            expect(Arrays.equals(original, Files.readAllBytes(legacyFile)), "migration must preserve the legacy file");
            try (var disk = disk(level, dimensionFolder)) {
                checkContents(disk.computeIfAbsent(type(factory, level, disk, root)), 38, Blocks.GOLD_BLOCK);
            }
            // Even an unreadable current file must not fall back to stale legacy data and overwrite it.
            Path currentFile = dimensionFolder.resolve("data/minecraft/global_portal.dat");
            Files.writeString(currentFile, "unreadable current fixture");
            try (var disk = disk(level, dimensionFolder)) {
                try {
                    disk.computeIfAbsent(type(factory, level, disk, root));
                    throw new AssertionError("an unreadable current file must prevent legacy overwrite");
                }
                catch (IllegalStateException expected) {}
            }
            expect(Files.readString(currentFile).equals("unreadable current fixture"),
                "failed loading must preserve the current file");
        }
        finally {
            deleteFixture(root);
        }
    }

    private static void checkUnreadableLegacy(ServerLevel level, Method factory)
        throws IOException, ReflectiveOperationException {
        Path root = Files.createTempDirectory("immptl-global-storage-corrupt-");
        try {
            Path dimensionFolder = level.dimension().identifier().resolveAgainst(root.resolve("dimensions"));
            Files.createDirectories(root.resolve("data"));
            Files.writeString(root.resolve("data/global_portal.dat"), "unreadable legacy fixture");
            try (var disk = disk(level, dimensionFolder)) {
                try {
                    disk.computeIfAbsent(type(factory, level, disk, root));
                    throw new AssertionError("an unreadable legacy file must not create empty storage");
                }
                catch (UncheckedIOException | ReportedNbtException expected) {}
            }
            expect(!Files.exists(dimensionFolder.resolve("data/minecraft/global_portal.dat")),
                "failed import must not save empty storage");
        }
        finally {
            deleteFixture(root);
        }
    }

    private static SavedDataStorage disk(ServerLevel level, Path dimensionFolder) {
        return new SavedDataStorage(dimensionFolder.resolve("data"),
            level.getServer().getFixerUpper(), level.registryAccess());
    }

    @SuppressWarnings("unchecked")
    private static SavedDataType<GlobalPortalStorage> type(Method factory, ServerLevel level,
        SavedDataStorage disk, Path root) throws ReflectiveOperationException {
        return (SavedDataType<GlobalPortalStorage>) factory.invoke(null, level, disk, root);
    }

    private static void checkContents(GlobalPortalStorage storage, int zoneId,
        net.minecraft.world.level.block.Block replacement) {
        expect(storage.data.size() == 1 && storage.data.getFirst() instanceof WorldWrappingPortal,
            "legacy import must retain its global wrapping portal");
        var portal = (WorldWrappingPortal) storage.data.getFirst();
        expect(!portal.isInward && portal.zoneId == zoneId && portal.isGlobalPortal,
            "imported wrapping portal must retain its flags and zone");
        expect(storage.bedrockReplacement != null && storage.bedrockReplacement.is(replacement),
            "import must retain dimension-stack bedrock settings");
    }

    private static void deleteFixture(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
