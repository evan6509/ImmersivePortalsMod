package qouteall.imm_ptl.core.render;

import net.minecraft.client.renderer.LightmapRenderStateExtractor;

import java.util.ArrayList;
import java.util.List;

/** Automatic view limits and light ticks, without a render device. */
public final class PortalViewLifecycleCheck {
    public static void main(String[] args) {
        require(path(List.of("A"), 4, 10, 0).equals(List.of("A", "A", "A", "A")), "same-world corridor");
        require(path(List.of("A", "B"), 5, 8, 0).equals(List.of("A", "B", "A", "B", "A")), "facing mirrors");
        require(path(List.of("A"), 5, 3, 0).size() == 3, "draw budget");
        require(path(List.of("A"), 5, 4, 2).size() == 2, "draws reserved for later roots");
        require(path(List.of("A"), 1, 5, 0).size() == 1, "lag depth cap");
        require(!PortalViewLifecycle.expired(10, 10_000_000_010L), "retired at the idle boundary");
        require(PortalViewLifecycle.expired(10, 10_000_000_011L), "kept an idle target");
        require(!PortalViewLifecycle.expired(10_000_000_000L, 10_000_000_011L), "retired a reused target");
        checkRetainedViewReservation();
        checkWorldLights();
        System.out.println("Portal view lifecycle checks passed");
    }

    private static List<String> path(List<String> pattern, int depth, int budget, int reserved) {
        var drawn = new ArrayList<String>();
        while (PortalViewLifecycle.canDescend(drawn.size(), depth, drawn.size(), budget, reserved)) {
            drawn.add(pattern.get(drawn.size() % pattern.size()));
        }
        return drawn;
    }

    private static void checkRetainedViewReservation() {
        // One root and 15 different children filled the entire pool on frame one.
        var pool = new ArrayList<SinglePortalView.RetainedView>();
        for (int i = 0; i < 16; i++) {
            var view = new SinglePortalView.RetainedView(null);
            view.depth = i == 0 ? 1 : 2;
            view.lastFrame = 1;
            pool.add(view);
        }
        pool.getFirst().lastFrame = 2;
        for (int i = 1; i < 15; i++) {
            require(SinglePortalView.RetainedView.canClaim(pool, pool.get(i), 2, 1), "early cache eviction");
            pool.get(i).lastFrame = 2;
        }
        require(!SinglePortalView.RetainedView.canClaim(pool, pool.getLast(), 2, 1),
            "exact child cache hit consumed the newly visible second root's slot");
        require(!SinglePortalView.RetainedView.canClaim(pool, null, 2, 1), "new child consumed reserved slot");
        require(SinglePortalView.RetainedView.canClaim(pool, pool.get(1), 2, 1), "repeated draw required a new slot");
        require(SinglePortalView.RetainedView.canClaim(pool, null, 2, 0), "root could not claim the final slot");
    }

    private static void checkWorldLights() {
        var lights = new PortalViewLifecycle.WorldLights<String>();
        String a = new String("same dimension"), b = new String("same dimension");
        var first = (CountingLight) lights.get(a, CountingLight::new);
        var second = (CountingLight) lights.get(b, CountingLight::new);
        require(first != second, "distinct world instances shared a flicker sequence");
        for (int i = 0; i < 300; i++) {
            require(lights.get(a, CountingLight::new) == first, "a sibling view acquired different flicker");
        }
        require(first.ticks == 0 && second.ticks == 0, "drawing advanced the light clock");
        lights.tick();
        require(first.ticks == 1 && second.ticks == 1, "view count changed the tick rate");
        lights.tick();
        lights.tick();
        require(first.ticks == 3 && second.ticks == 3, "missed ticks between frames");
        lights.remove(a);
        lights.tick();
        require(first.ticks == 3 && second.ticks == 4, "evicted world kept ticking");
        require(lights.get(a, CountingLight::new) != first, "evicted world retained its extractor");
    }

    private static final class CountingLight extends LightmapRenderStateExtractor {
        int ticks;
        CountingLight() { super(null, null); }
        @Override public void tick() { ticks++; }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
