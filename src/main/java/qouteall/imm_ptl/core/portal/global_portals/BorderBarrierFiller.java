package qouteall.imm_ptl.core.portal.global_portals;

import com.google.common.collect.Streams;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.mc_utils.ServerTaskList;
import qouteall.q_misc_util.my_util.MyTaskList;
import qouteall.q_misc_util.my_util.IntBox;

import java.util.List;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public class BorderBarrierFiller {
    private record Scope(ServerLevel level, int id, boolean inward, BlockPos low, BlockPos high,
                         List<WorldWrappingPortal> faces) {
        static Scope of(WorldWrappingPortal.WrappingZone zone) {
            IntBox box = zone.getBorderBox();
            return new Scope(zone.world, zone.id, zone.isInwardZone, box.l, box.h, List.copyOf(zone.portals));
        }

        boolean stillValid() {
            return WorldWrappingPortal.getWrappingZones(level).stream()
                .anyMatch(z -> z.isValid() && equals(of(z)));
        }
    }

    private record Warning(Scope scope, long expires) {}

    private static final WeakHashMap<ServerPlayer, Warning> warnedPlayers
        = new WeakHashMap<>();
    
    static {
        qouteall.imm_ptl.core.IPGlobal.SERVER_CLEANUP_EVENT.register(server ->
            warnedPlayers.values().removeIf(warning -> warning.scope.level.getServer() == server));
    }

    public static void onCommandExecuted(
        ServerPlayer player
    ) {
        ServerLevel world = (ServerLevel) player.level();
        Vec3 playerPos = player.position();
        
        List<WorldWrappingPortal.WrappingZone> wrappingZones =
            WorldWrappingPortal.getWrappingZones(world);
        
        WorldWrappingPortal.WrappingZone zone = wrappingZones.stream().filter(
            wrappingZone -> wrappingZone.getArea().contains(playerPos)
        ).findFirst().orElse(null);
        
        if (zone == null) {
            warnedPlayers.remove(player);
            player.sendSystemMessage(Component.translatable("imm_ptl.cannot_find_zone"));
            return;
        }
        
        doInvoke(player, world, zone);
    }
    
    public static void onCommandExecuted(
        ServerPlayer player,
        int zoneId
    ) {
        ServerLevel world = (ServerLevel) player.level();
        
        List<WorldWrappingPortal.WrappingZone> wrappingZones =
            WorldWrappingPortal.getWrappingZones(world);
        
        WorldWrappingPortal.WrappingZone zone = wrappingZones.stream().filter(
            wrappingZone -> wrappingZone.id == zoneId
        ).findFirst().orElse(null);
        
        if (zone == null) {
            warnedPlayers.remove(player);
            player.sendSystemMessage(Component.translatable("imm_ptl.cannot_find_zone"));
            return;
        }
        
        doInvoke(player, world, zone);
    }
    
    private static void doInvoke(
        ServerPlayer player,
        ServerLevel world,
        WorldWrappingPortal.WrappingZone zone
    ) {
        IntBox borderBox = zone.getBorderBox();
        
        Warning previous = warnedPlayers.remove(player);
        if (!zone.isValid()) {
            warnedPlayers.remove(player);
            player.sendSystemMessage(Component.translatable("imm_ptl.cannot_find_zone"));
            return;
        }
        Scope scope = Scope.of(zone);
        long now = world.getGameTime();
        if (previous == null || !previous.scope.equals(scope) || now >= previous.expires) {
            warnedPlayers.put(player, new Warning(scope, now + 600));
            player.sendSystemMessage(Component.literal(
                "Zone " + zone.id + " in " + world.dimension().identifier() + " " +
                    borderBox.l + " to " + borderBox.h + " (repeat within 600 ticks)"
            ));
            
            BlockPos size = borderBox.getSize();
            int totalColumns = size.getX() * 2 + size.getZ() * 2;
            
            // according to my test 80000 columns increase world saving by 465 MB
            double sizeEstimationGB = (totalColumns / 80000.0) * 0.5;
            
            player.sendSystemMessage(
                Component.translatable(
                    "imm_ptl.clear_border_warning",
                    sizeEstimationGB < 0.01 ? 0 : sizeEstimationGB
                )
            );
        }
        else {
            
            player.sendSystemMessage(
                Component.translatable("imm_ptl.start_clearing_border")
            );
            
            
            startFillingBorder(world, borderBox, player, scope);
        }
    }
    
    private static void startFillingBorder(
        ServerLevel world,
        IntBox borderBox,
        ServerPlayer player, Scope scope
    ) {
        Supplier<IntStream> xStream = () -> IntStream.range(
            borderBox.l.getX(), borderBox.h.getX() + 1
        );
        Supplier<IntStream> zStream = () -> IntStream.range(
            borderBox.l.getZ(), borderBox.h.getZ() + 1
        );
        BlockPos.MutableBlockPos temp = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos temp1 = new BlockPos.MutableBlockPos();
        Stream<BlockPos.MutableBlockPos> stream = Streams.concat(
            xStream.get().mapToObj(x -> temp.set(x, 0, borderBox.l.getZ())),
            xStream.get().mapToObj(x -> temp.set(x, 0, borderBox.h.getZ())),
            zStream.get().mapToObj(z -> temp.set(borderBox.l.getX(), 0, z)),
            zStream.get().mapToObj(z -> temp.set(borderBox.h.getX(), 0, z))
        );
        
        BlockPos size = borderBox.getSize();
        int totalColumns = size.getX() * 2 + size.getZ() * 2;
    
        int minY = McHelper.getMinY(world);
        int maxYEx = McHelper.getMaxYExclusive(world);
        
        var columns = stream.iterator();
        var server = world.getServer();
        ServerTaskList.of(server).addTask(new MyTaskList.MyTask() {
            int done;

            @Override
            public boolean runAndGetIsFinished() {
                try {
                    if (!server.isRunning() || server.getLevel(world.dimension()) != world ||
                        player.isRemoved() || !scope.stillValid()) {
                        player.sendSystemMessage(Component.literal("Border clearing cancelled after " + done + " columns"));
                        return true;
                    }
                    // A column is completed synchronously, with no chunk references across ticks.
                    for (int i = 0; i < 4 && columns.hasNext(); i++) {
                        BlockPos column = columns.next();
                        world.getChunk(column);
                        for (int y = minY; y < maxYEx; y++) {
                            temp1.set(column.getX(), y, column.getZ());
                            if (!world.isEmptyBlock(temp1) &&
                                !world.setBlock(temp1, Blocks.AIR.defaultBlockState(), 2)) {
                                throw new IllegalStateException("Cannot clear " + temp1);
                            }
                        }
                        done++;
                    }
                    if (!columns.hasNext()) {
                        player.sendSystemMessage(Component.translatable("imm_ptl.finished_clearing_border"));
                        return true;
                    }
                    if (world.getGameTime() % 20 == 0) {
                        player.sendSystemMessage(Component.literal("Progress: " + done + " / " + totalColumns));
                    }
                    return false;
                }
                catch (RuntimeException failure) {
                    player.sendSystemMessage(Component.literal("Border clearing failed after " + done + " columns"));
                    throw failure;
                }
            }
        });
    }
}
