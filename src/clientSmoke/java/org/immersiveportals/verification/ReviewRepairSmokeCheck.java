package org.immersiveportals.verification;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import qouteall.imm_ptl.core.McHelper;
import qouteall.imm_ptl.core.portal.PortalPlaceholderBlock;
import qouteall.imm_ptl.core.portal.nether_portal.FastBlockAccess;

/** Review regressions checked on the isolated integrated server's thread. */
public final class ReviewRepairSmokeCheck {
    public static void runIfEnabled(MinecraftServer server, ServerPlayer player) {
        DimStackRejectionSmokeCheck.runIfEnabled(server, player);
        if (!Boolean.getBoolean("immptl.clientSmoke.pr_repairs")) return;
        for (ServerLevel level : server.getAllLevels()) {
            expect(McHelper.getMinSectionY(level) == level.getMinSectionY(),
                "minimum section disagrees with world: " + level.dimension());
            expect(McHelper.getMaxSectionYExclusive(level) == level.getMaxSectionY() + 1,
                "exclusive section bound omits the top section: " + level.dimension());
            expect(McHelper.getYSectionNumber(level) == level.getSectionsCount(),
                "section count disagrees with world: " + level.dimension());
        }
        ServerLevel level = player.level();
        BlockPos top = new BlockPos(player.getBlockX(), level.getMaxY(), player.getBlockZ());
        var previous = level.getBlockState(top);
        try {
            expect(level.setBlock(top, Blocks.GOLD_BLOCK.defaultBlockState(), 2),
                "could not place top-section regression marker");
            int cx = top.getX() >> 4;
            int cz = top.getZ() >> 4;
            FastBlockAccess access = FastBlockAccess.from(level, cx, cx + 1,
                McHelper.getMinSectionY(level), McHelper.getMaxSectionYExclusive(level), cz, cz + 1);
            expect(access.getBlockState(top.getX(), top.getY(), top.getZ()).is(Blocks.GOLD_BLOCK),
                "portal frame search treated the top block as air");
            expect(access.getSection(cx, level.getMaxSectionY(), cz) != null,
                "portal frame search omitted the highest nonempty section");
        }
        finally {
            level.setBlock(top, previous, 2);
        }
        PortalStateSmokeCheck.run(level);
        PlaceholderBlockSmokeCheck.run(PortalPlaceholderBlock.instance.defaultBlockState());
        CommandPermissionSmokeCheck.run(level, player);
        System.out.println("ImmPtl PR repair smoke passed: command permissions, portal persistence/bounds, placeholder state and top-section access");
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
