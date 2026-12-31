package org.immersiveportals.verification;

import com.google.common.collect.Multimap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.portal.EndPortalEntity;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.PortalManipulation;
import qouteall.imm_ptl.core.portal.custom_portal_gen.CustomPortalGenManager;
import qouteall.imm_ptl.core.portal.custom_portal_gen.CustomPortalGeneration;
import qouteall.imm_ptl.core.portal.custom_portal_gen.PortalGenTrigger;
import qouteall.imm_ptl.core.portal.custom_portal_gen.form.ClassicalForm;
import qouteall.imm_ptl.core.portal.global_portals.GlobalPortalStorage;
import qouteall.imm_ptl.core.portal.global_portals.BorderBarrierFiller;
import qouteall.imm_ptl.core.portal.global_portals.WorldWrappingPortal;
import qouteall.imm_ptl.core.portal.custom_portal_gen.form.FlippingFloorSquareForm;
import qouteall.imm_ptl.core.portal.nether_portal.BlockPortalShape;
import qouteall.imm_ptl.core.portal.nether_portal.NetherPortalGeneration;
import qouteall.imm_ptl.core.portal.shape.BoxPortalShape;
import qouteall.imm_ptl.core.portal.shape.SpecialFlatPortalShape;
import qouteall.imm_ptl.peripheral.alternate_dimension.AlternateDimensions;
import qouteall.imm_ptl.peripheral.alternate_dimension.ErrorTerrainGenerator;
import qouteall.imm_ptl.peripheral.alternate_dimension.NormalSkylandGenerator;
import qouteall.imm_ptl.peripheral.dim_stack.DimStackEntry;
import qouteall.imm_ptl.peripheral.dim_stack.DimStackInfo;
import qouteall.imm_ptl.peripheral.dim_stack.DimStackManagement;
import qouteall.imm_ptl.peripheral.wand.PortalWandInteraction;
import qouteall.q_misc_util.my_util.DQuaternion;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Exercises the audit repairs against the disposable integrated server, restoring all fixtures. */
public final class AuditPeripheralSmokeCheck {
    public static void run(MinecraftServer server, ServerPlayer player) {
        try {
            checkAlternateDimensions(server);
            checkEndPlatformTarget(server, player);
            checkLegacyShape(player);
            checkReverseGeneration(server);
            checkStackTransactions(server);
            checkBoxCopies(player);
            checkSearchAndSculpt(player);
            checkFloorPlacement(server.getLevel(AlternateDimensions.VOID));
            checkBorderScope(player);
            System.out.println("ImmPtl peripheral audit smoke passed: alternate generation, End platform target, legacy shapes, reverse rules, atomic stack rejection and box copies");
        }
        catch (ReflectiveOperationException e) {
            throw new AssertionError("Could not invoke audit regression fixture", e);
        }
    }

    private static void checkAlternateDimensions(MinecraftServer server) {
        for (ResourceKey<Level> key : List.of(AlternateDimensions.SKYLAND, AlternateDimensions.BRIGHT_SKYLAND,
            AlternateDimensions.CHAOS, AlternateDimensions.VOID, AlternateDimensions.BRIGHT_VOID)) {
            ServerLevel level = server.getLevel(key);
            expect(level != null, "Built-in alternate dimension not created: " + key);
            expect(AlternateDimensions.isAlternateDimension(level), "Incorrect alternate dimension type: " + key);
            var generator = level.getChunkSource().getGenerator();
            if (key == AlternateDimensions.CHAOS) expect(generator instanceof ErrorTerrainGenerator, "Chaos generator missing");
            else if (key == AlternateDimensions.SKYLAND || key == AlternateDimensions.BRIGHT_SKYLAND) {
                expect(generator instanceof NormalSkylandGenerator, "Skyland generator missing");
            }
            else expect(generator instanceof FlatLevelSource, "Void generator missing");
            // Loading a real chunk also checks the registered generator codecs and their runtime paths.
            expect(level.getChunk(0, 0) != null, "Alternate dimension could not generate a chunk: " + key);
        }
        expect(server.getLevel(AlternateDimensions.VOID).getBlockState(new BlockPos(0, 0, 0)).isAir(),
            "Void dimension generated solid terrain");
    }

    private static void checkEndPlatformTarget(MinecraftServer server, ServerPlayer player) {
        ServerLevel source = player.level(), end = server.getLevel(Level.END);
        expect(source.dimension() != Level.END && end != null, "End platform fixture requires the Overworld and End");
        Map<BlockPos, BlockState> sourceBlocks = platformBlocks(source), endBlocks = platformBlocks(end);
        Set<UUID> before = portalIds(source);
        IPGlobal.EndPortalMode previousMode = IPGlobal.endPortalMode;
        BlockPos marker = ServerLevel.END_SPAWN_POINT.below(2);
        try {
            source.setBlock(marker, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
            end.setBlock(marker, Blocks.STONE.defaultBlockState(), 2);
            IPGlobal.endPortalMode = IPGlobal.EndPortalMode.normal;
            EndPortalEntity.onEndPortalComplete(source, player.position().add(20, 0, 0));
            expect(source.getBlockState(marker).is(Blocks.GOLD_BLOCK), "End portal destroyed source-dimension marker");
            expect(end.getBlockState(marker).is(Blocks.OBSIDIAN), "End platform was not generated in the End");
        }
        finally {
            IPGlobal.endPortalMode = previousMode;
            sourceBlocks.forEach((pos, state) -> source.setBlock(pos, state, 2));
            endBlocks.forEach((pos, state) -> end.setBlock(pos, state, 2));
            removeNewPortals(source, before);
        }
    }

    private static Map<BlockPos, BlockState> platformBlocks(ServerLevel level) {
        Map<BlockPos, BlockState> result = new HashMap<>();
        BlockPos base = ServerLevel.END_SPAWN_POINT.below();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = -1; y < 3; y++) {
            BlockPos pos = base.offset(x, y, z);
            result.put(pos, level.getBlockState(pos));
        }
        return result;
    }

    private static void checkLegacyShape(ServerPlayer player) {
        for (boolean normalized : List.of(false, true)) {
            Portal portal = template(player);
            var tag = portal.writePortalDataToNbt();
            tag.remove("portalShape");
            tag.putBoolean("shapeNormalized", normalized);
            ListTag triangle = new ListTag();
            double w = normalized ? 1 : 2, h = normalized ? 1 : 3;
            for (double value : new double[]{-w, -h, w, -h, -w, h}) triangle.add(DoubleTag.valueOf(value));
            tag.put("specialShape", triangle);
            portal.readPortalDataFromNbt(tag);
            expect(portal.getPortalShape() instanceof SpecialFlatPortalShape, "Legacy triangle became rectangular");
            expect(portal.getPortalShape().raytracePortalShapeByLocalPos(portal.getThisSideState(),
                new Vec3(1.8, 2.7, 1), new Vec3(1.8, 2.7, -1), 0) == null,
                "Legacy triangle retained rectangular teleportation area");
            expect(portal.getPortalShape().raytracePortalShapeByLocalPos(portal.getThisSideState(),
                new Vec3(-1.8, -2.7, 1), new Vec3(-1.8, -2.7, -1), 0) != null,
                "Legacy triangle lost its interior");
            Portal restored = template(player);
            restored.readPortalDataFromNbt(portal.writePortalDataToNbt());
            expect(restored.getPortalShape() instanceof SpecialFlatPortalShape shape && shape.mesh.getStoredTriangleNum() == 1,
                "Migrated triangle did not survive a second save/load");
        }
    }

    @SuppressWarnings("unchecked")
    private static void checkReverseGeneration(MinecraftServer server) throws ReflectiveOperationException {
        Method addEntry = CustomPortalGenManager.class.getDeclaredMethod("addEntry", MinecraftServer.class,
            ResourceKey.class, CustomPortalGeneration.class);
        addEntry.setAccessible(true);
        for (PortalGenTrigger trigger : List.of(new PortalGenTrigger.UseItemTrigger(Items.STICK, false),
            new PortalGenTrigger.ThrowItemTrigger(Items.STICK), new PortalGenTrigger.ConventionalDimensionChangeTrigger())) {
            var manager = new CustomPortalGenManager();
            var rule = new CustomPortalGeneration(List.of(Level.OVERWORLD), Level.NETHER, 8, 1, true,
                new ClassicalForm(Blocks.OBSIDIAN, Blocks.AIR, Blocks.STONE, false), trigger, List.of(), List.of());
            addEntry.invoke(manager, server, ResourceKey.create(CustomPortalGeneration.REGISTRY_KEY,
                Identifier.parse("audit:reverse_rule")), rule);
            String fieldName = trigger instanceof PortalGenTrigger.UseItemTrigger ? "useItemGen"
                : trigger instanceof PortalGenTrigger.ThrowItemTrigger ? "throwItemGen" : "convGen";
            var field = CustomPortalGenManager.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            Object collection = field.get(manager);
            var rules = collection instanceof Multimap<?, ?> map
                ? ((Multimap<Item, CustomPortalGeneration>) map).values()
                : (List<CustomPortalGeneration>) collection;
            expect(rules.size() == 2 && rules.stream().anyMatch(r -> r.fromDimensions.contains(Level.NETHER)
                && r.toDimension == Level.OVERWORLD && r.spaceRatioFrom == 1 && r.spaceRatioTo == 8),
                "Reverse rule not registered for " + fieldName);
        }
    }

    private record SavedPortals(List<Portal> portals, BlockState replacement) {}

    private static void checkStackTransactions(MinecraftServer server) {
        Map<GlobalPortalStorage, SavedPortals> saved = new HashMap<>();
        for (ServerLevel level : server.getAllLevels()) {
            GlobalPortalStorage storage = GlobalPortalStorage.get(level);
            saved.put(storage, new SavedPortals(new ArrayList<>(storage.data), storage.bedrockReplacement));
        }
        var replacementMap = DimStackManagement.bedrockReplacementMap;
        try {
            DimStackInfo valid = stack();
            expect(valid.apply(server, true).successful(), "Valid stack did not apply");
            Map<GlobalPortalStorage, SavedPortals> established = new HashMap<>();
            saved.keySet().forEach(storage -> established.put(storage,
                new SavedPortals(new ArrayList<>(storage.data), storage.bedrockReplacement)));
            var activeMap = new HashMap<>(DimStackManagement.bedrockReplacementMap);
            List<DimStackInfo> invalid = new ArrayList<>();
            for (double scale : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY, Double.MIN_VALUE, 1.0e-308}) {
                DimStackInfo candidate = stack();
                candidate.entries.getFirst().scale = scale;
                invalid.add(candidate);
            }
            DimStackInfo missing = stack();
            missing.entries.getLast().dimensionIdStr = "audit:missing";
            invalid.add(missing);
            DimStackInfo conflict = stack();
            conflict.entries.addAll(List.of(new DimStackEntry(AlternateDimensions.VOID), new DimStackEntry(AlternateDimensions.BRIGHT_VOID)));
            invalid.add(conflict);
            DimStackInfo nullEntries = new DimStackInfo();
            nullEntries.entries = null;
            invalid.add(nullEntries);
            DimStackInfo rotationOverflow = stack();
            rotationOverflow.entries.getFirst().horizontalRotation = -Double.MAX_VALUE;
            rotationOverflow.entries.getLast().horizontalRotation = Double.MAX_VALUE;
            invalid.add(rotationOverflow);
            DimStackInfo invalidFloor = stack();
            invalidFloor.entries.getFirst().bottomY = -200;
            invalid.add(invalidFloor);
            for (DimStackInfo candidate : invalid) {
                expect(candidate.validateConfiguration(server) != null,
                    "Invalid stack would install bedrock replacement before portal validation");
                expect(!candidate.apply(server, true).successful(), "Invalid stack settings were accepted");
                established.forEach((storage, state) -> expect(storage.data.equals(state.portals())
                    && storage.bedrockReplacement == state.replacement(), "Failed stack edit destroyed saved portal data"));
                expect(DimStackManagement.bedrockReplacementMap.equals(activeMap), "Failed stack edit changed bedrock replacement map");
            }
        }
        finally {
            saved.forEach((storage, state) -> {
                storage.removePortals(p -> !state.portals().contains(p));
                state.portals().forEach(Portal::myUnsetRemoved);
                storage.data = new ArrayList<>(state.portals());
                storage.bedrockReplacement = state.replacement();
                storage.onDataChanged();
            });
            DimStackManagement.bedrockReplacementMap = replacementMap;
        }
    }

    private static DimStackInfo stack() {
        return new DimStackInfo(new ArrayList<>(List.of(new DimStackEntry(AlternateDimensions.VOID),
            new DimStackEntry(AlternateDimensions.BRIGHT_VOID))), false, false);
    }

    private static void checkBoxCopies(ServerPlayer player) throws ReflectiveOperationException {
        Method paste = PortalWandInteraction.class.getDeclaredMethod("handleConfirmCopyCut", ServerPlayer.class,
            Vec3.class, DQuaternion.class);
        paste.setAccessible(true);
        ServerLevel level = player.level();
        Set<UUID> before = portalIds(level);
        try {
            for (boolean cut : List.of(false, true)) {
                Portal box = template(player);
                box.setThickness(8);
                box.setPortalShape(BoxPortalShape.FACING_OUTWARDS);
                box.setCommandsOnTeleported(List.of("say original"));
                for (int mask = 0; mask < 16; mask++) {
                    box.setInteractable((mask & 1) != 0);
                    box.setDoRenderPlayer((mask & 2) != 0);
                    box.setFuseView((mask & 4) != 0);
                    box.renderingMergable = (mask & 8) != 0;
                    Portal copy = PortalManipulation.copyPortal(box, Portal.ENTITY_TYPE);
                    expect(copy.getThickness() == 8 && copy.isInteractable() == box.isInteractable() &&
                        copy.getDoRenderPlayer() == box.getDoRenderPlayer() && copy.isFuseView() == box.isFuseView() &&
                        copy.renderingMergable == box.renderingMergable, "Portal API copy lost flags " + mask);
                    copy.getCommandsOnTeleported().add("say copy");
                    copy.getCommandsOnTeleported().set(0, "say changed");
                    copy.getCommandsOnTeleported().remove(1);
                    expect(box.getCommandsOnTeleported().equals(List.of("say original")), "command lists aliased");
                }
                box.setCommandsOnTeleported(null);
                box.setFuseView(false);
                box.renderingMergable = false;
                level.addFreshEntity(box);
                PortalWandInteraction.handleCopyCutPortal(player, box.getUUID(), cut);
                paste.invoke(null, player, player.position().add(128, 0, 0), DQuaternion.identity);
                expect(!box.isRemoved(), "Rejected wand placement removed the original");
                Vec3 target = player.position().add(cut ? 12 : 10, 0, 0);
                paste.invoke(null, player, target, DQuaternion.identity);
                boolean found = false;
                for (Entity entity : level.getAllEntities()) {
                    if (entity instanceof Portal p && p != box && p.getOriginPos().equals(target)) {
                        expect(p.getThickness() == 8 && p.getPortalShape() instanceof BoxPortalShape,
                            "Wand paste collapsed the box volume");
                        found = true;
                    }
                }
                expect(found, "Wand paste did not produce a portal");
                expect(box.isRemoved() == cut, "Wand removed the wrong original after retry");
            }
        }
        finally {
            removeNewPortals(level, before);
        }
    }

    private static void checkFloorPlacement(ServerLevel level) {
        BlockPos base = new BlockPos(4, level.getMinY() + 10, 4);
        BlockPos size = new BlockPos(3, 1, 3);
        Map<BlockPos, BlockState> saved = new HashMap<>();
        try {
            for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
                var support = base.offset(x, -1, z);
                saved.put(support, level.getBlockState(support));
                level.setBlock(support, Blocks.STONE.defaultBlockState(), 2);
            }
            var found = FlippingFloorSquareForm.findPortalPlacement(level, size, base);
            expect(found != null && found.l.equals(base), "Floor search missed the only platform");
            BlockPos protectedRing = base.offset(1, 1, 0);
            saved.put(protectedRing, level.getBlockState(protectedRing));
            level.setBlock(protectedRing, Blocks.CHEST.defaultBlockState(), 2);
            expect(FlippingFloorSquareForm.findPortalPlacement(level, size, base) == null &&
                level.getBlockEntity(protectedRing) != null, "Unsafe floor fallback or ring overwrite");

            var config = qouteall.imm_ptl.core.platform_specific.IPConfig.getConfig();
            boolean loading = config.enableImmPtlChunkLoading;
            try {
                config.enableImmPtlChunkLoading = false;
                var shape = new BlockPortalShape(Set.of(base), net.minecraft.core.Direction.Axis.Y);
                expect(!NetherPortalGeneration.tryStartGeneratingPortal(level, level, shape, base, 16,
                    state -> false, ignored -> {}, ignored -> {}, () -> null, () -> true,
                    (region, x, y, z) -> null), "Disabled chunk loading accepted a generation");
                expect(!NetherPortalGeneration.isOtherGenerationRunning(level, shape.innerAreaBox.getCenterVec()),
                    "Disabled generation left an indicator");
            }
            finally {
                config.enableImmPtlChunkLoading = loading;
            }
        }
        finally {
            saved.forEach((pos, state) -> level.setBlock(pos, state, 2));
        }
    }

    private static void checkBorderScope(ServerPlayer player) throws ReflectiveOperationException {
        ServerLevel level = player.level();
        int id = WorldWrappingPortal.getAvailableId(WorldWrappingPortal.getWrappingZones(level));
        var field = BorderBarrierFiller.class.getDeclaredField("warnedPlayers");
        field.setAccessible(true);
        var warnings = (Map<?, ?>) field.get(null);
        try {
            WorldWrappingPortal.invokeAddWrappingZone(level, 40, 40, 44, 44, true, ignored -> {});
            WorldWrappingPortal.invokeAddWrappingZone(level, 50, 50, 54, 54, false, ignored -> {});
            BorderBarrierFiller.onCommandExecuted(player, id);
            Object first = warnings.get(player);
            BorderBarrierFiller.onCommandExecuted(player, id + 1);
            expect(first != null && warnings.get(player) != null && !first.equals(warnings.get(player)),
                "One zone authorized another border");
            WorldWrappingPortal.getWrappingZones(level).stream().filter(z -> z.id == id + 1)
                .forEach(WorldWrappingPortal.WrappingZone::removeFromWorld);
            WorldWrappingPortal.invokeAddWrappingZone(level, 50, 50, 54, 54, false, ignored -> {});
            BorderBarrierFiller.onCommandExecuted(player, id + 1);
            expect(warnings.containsKey(player), "Replacement zone inherited confirmation");
        }
        finally {
            warnings.remove(player);
            WorldWrappingPortal.getWrappingZones(level).stream().filter(z -> z.id >= id)
                .forEach(WorldWrappingPortal.WrappingZone::removeFromWorld);
        }
    }

    private static void checkSearchAndSculpt(ServerPlayer player) {
        var center = new net.minecraft.world.level.ChunkPos(-2, -3);
        var access = qouteall.imm_ptl.core.portal.nether_portal.FastBlockAccess.from(player.level(), center, 1);
        expect(access.chunkPoses().count() == 9 && access.minSectionX() == -3 &&
            access.maxSectionXInclusive() == -1 && access.minSectionZ() == -4 &&
            access.maxSectionZInclusive() == -2, "Asymmetric frame search padding");
        Portal portal = template(player);
        var contacts = new qouteall.imm_ptl.core.collision.PortalCollisionHandler();
        var faces = java.util.stream.IntStream.range(0, 7).mapToObj(i -> template(player)).toList();
        for (int tick = 1; tick <= 10; tick++) {
            portal.tickCount = tick;
            for (Portal face : faces) contacts.notifyCollidingWithPortal(portal, face);
            expect(contacts.lastActiveTime == tick && contacts.getCollidingPortals().equals(faces.subList(0, 6)),
                "Full portal contact list stopped refreshing");
        }
        long first = portal.beginSculpt();
        long second = portal.beginSculpt();
        expect(!portal.isCurrentSculpt(first) && portal.isCurrentSculpt(second), "Superseded sculpt");
        portal.setWidth(portal.getWidth() + 1);
        expect(!portal.isCurrentSculpt(second), "Geometry edit kept pending sculpt valid");
        var config = qouteall.imm_ptl.core.platform_specific.IPConfig.getConfig();
        int previous = config.scaleLimit;
        try {
            for (int limit : new int[]{4, 7, 8}) {
                config.scaleLimit = limit;
                config.onConfigChanged();
                expect(IPGlobal.scaleLimit == limit, "Scale limit changed during config application");
            }
        }
        finally {
            config.scaleLimit = previous;
            config.onConfigChanged();
        }
    }

    private static Portal template(ServerPlayer player) {
        Portal portal = Portal.ENTITY_TYPE.create(player.level(), EntitySpawnReason.COMMAND);
        expect(portal != null, "Could not create portal fixture");
        portal.setOriginPos(player.position().add(5, 0, 0));
        portal.setDestination(player.position().add(30, 0, 0));
        portal.setDestDim(player.level().dimension());
        portal.setOrientationAndSize(new Vec3(1, 0, 0), new Vec3(0, 1, 0), 4, 6);
        return portal;
    }

    private static Set<UUID> portalIds(ServerLevel level) {
        Set<UUID> result = new HashSet<>();
        for (Entity entity : level.getAllEntities()) if (entity instanceof Portal) result.add(entity.getUUID());
        return result;
    }

    private static void removeNewPortals(ServerLevel level, Set<UUID> before) {
        List<Entity> created = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof Portal && !before.contains(entity.getUUID())) created.add(entity);
        }
        created.forEach(entity -> entity.remove(Entity.RemovalReason.KILLED));
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
