package qouteall.imm_ptl.core.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.RotatingSectionStorage;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import qouteall.imm_ptl.core.ClientWorldLoader;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.chunk_loading.ImmPtlClientChunkMap;
import qouteall.imm_ptl.core.ducks.IERenderSection;
import qouteall.imm_ptl.core.ducks.IEWorldRenderer;
import qouteall.imm_ptl.core.miscellaneous.GcMonitor;
import qouteall.q_misc_util.Helper;

@Environment(EnvType.CLIENT)
public class ImmPtlViewArea extends RotatingSectionStorage<RenderSection> {

    public final int minSectionY;
    public final int endSectionY;
    private final Level level;

    private boolean isAlive = true;

    public static void init() {
        ImmPtlClientChunkMap.clientChunkUnloadSignal.connect(section -> {
            ResourceKey<Level> dimension = section.getLevel().dimension();

            LevelRenderer worldRenderer = ClientWorldLoader.WORLD_RENDERER_MAP.get(dimension);

            if (worldRenderer != null) {
                Object viewArea = ((IEWorldRenderer) worldRenderer).ip_getBuiltChunkStorage();
                if (viewArea instanceof ImmPtlViewArea immPtlViewArea) {
                    immPtlViewArea.onChunkUnload(section.getPos().x(), section.getPos().z());
                }
            }
        });

        IPGlobal.POST_CLIENT_TICK_EVENT.register(() -> {
            if (ClientWorldLoader.getIsInitialized()) {
                for (ClientLevel world : ClientWorldLoader.getClientWorlds()) {
                    LevelRenderer worldRenderer =
                        ClientWorldLoader.getWorldRenderer(world.dimension());
                    Object viewArea = ((IEWorldRenderer) worldRenderer).ip_getBuiltChunkStorage();
                    if (viewArea instanceof ImmPtlViewArea immPtlViewArea) {
                        immPtlViewArea.tick();
                    }
                }
            }
        });
    }

    public ImmPtlViewArea(
        SectionRenderDispatcher dispatcher,
        Level world,
        int viewRadius
    ) {
        super(
            viewRadius,
            world.getMinSectionY(),
            world.getMaxSectionY(),
            (index, packedSectionPos) -> dispatcher.new RenderSection(index, packedSectionPos)
        );

        level = world;
        minSectionY = world.getMinSectionY();
        endSectionY = world.getMaxSectionY() + 1;
    }

    public void releaseAllBuffers() {
        forEach(RenderSection::reset);
        isAlive = false;
    }

    public boolean repositionCamera(SectionPos sectionPos) {
        return repositionCenter(sectionPos);
    }

    @Deprecated
    public void setDirty(int cx, int cy, int cz, boolean isImportant) {
    }

    @Nullable
    public RenderSection getRenderSectionAt(BlockPos pos) {
        return getValueAt(pos);
    }

    private void tick() {
        if (!isAlive) {
            return;
        }

        ClientLevel worldClient = Minecraft.getInstance().level;
        if (worldClient != null) {
            if (GcMonitor.isMemoryNotEnough()) {
                if (worldClient.getGameTime() % 3 == 0) {
                    purge();
                }
            } else {
                if (worldClient.getGameTime() % 213 == 66) {
                    purge();
                }
            }
        }
    }

    private void purge() {
        long currentTime = System.nanoTime();
        long dropTime = Helper.secondToNano(GcMonitor.isMemoryNotEnough() ? 3 : 20);

        forEach(section -> {
            long mark = ((IERenderSection) section).portal_getMark();
            if (mark != 0 && currentTime - mark > dropTime) {
                ((IERenderSection) section).portal_fullyReset();
            }
        });
    }

    @Nullable
    public RenderSection rawFetch(int cx, int cy, int cz, long timeMark) {
        if (cy < minSectionY || cy >= endSectionY) {
            return null;
        }

        RenderSection section = getValue(cx, cy, cz);
        if (section != null) {
            ((IERenderSection) section).portal_setMark(timeMark);
        }
        return section;
    }

    @Nullable
    public RenderSection rawGet(int cx, int cy, int cz) {
        if (cy < minSectionY || cy >= endSectionY) {
            return null;
        }

        return getValue(cx, cy, cz);
    }

    public void onChunkUnload(int sectionX, int sectionZ) {
        forEach(section -> {
            long node = section.getSectionNode();
            int sx = SectionPos.x(node);
            int sz = SectionPos.z(node);
            if (sx == sectionX && sz == sectionZ) {
                ((IERenderSection) section).portal_fullyReset();
            }
        });
    }

    public RenderSection getSectionFromRawArray(
        BlockPos sectionOrigin, RenderSection[] sections
    ) {
        int i = Mth.floorDiv(sectionOrigin.getX(), 16);
        int j = Mth.floorDiv(sectionOrigin.getY() - level.getMinY(), 16);
        int k = Mth.floorDiv(sectionOrigin.getZ(), 16);
        int sectionGridSizeXZ = radius() * 2 + 1;
        int sectionGridSizeY = height();
        if (j >= 0 && j < sectionGridSizeY) {
            i = Mth.positiveModulo(i, sectionGridSizeXZ);
            k = Mth.positiveModulo(k, sectionGridSizeXZ);
            return sections[(k * sectionGridSizeY + j) * sectionGridSizeXZ + i];
        } else {
            return null;
        }
    }

    public int getManagedSectionNum() {
        return size();
    }

    public String getDebugString() {
        return String.format(
            "Built Section Storage Columns:%s",
            size()
        );
    }

    public int getRadius() {
        return radius();
    }

    public boolean isRegionActive(int cxStart, int czStart, int cxEnd, int czEnd) {
        SectionPos center = centerSectionPos();
        int cx = center.x();
        int cz = center.z();
        int r = radius();
        return !(cxEnd < cx - r || cxStart > cx + r || czEnd < cz - r || czStart > cz + r);
    }
}
