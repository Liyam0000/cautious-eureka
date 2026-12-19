package fr.arnisgps.perf;

import java.util.ArrayList;
import java.util.List;

/** Choisit les conseils d'optimisation à afficher d'après les mesures (pur Java, testable). */
public final class Recommender {
    private Recommender() {}

    public record Input(double avgFps, double lowFps, int renderDistance, int simDistance, int maxRenderDistance,
                        boolean autoDistance, long maxMemMb, double memUsedFrac, boolean dhLoaded,
                        int modCount, int targetFps, int cores) {}

    /** Clé de traduction + arguments. */
    public record Tip(String key, Object... args) {}

    public static List<Tip> tips(Input in) {
        List<Tip> t = new ArrayList<>();
        boolean measured = in.avgFps() > 0;
        if (in.cores() <= 2 && in.renderDistance() > 8 && (!measured || in.avgFps() < in.targetFps() + 10)) {
            t.add(new Tip("gui.arnisgps.tip.weak_cpu", in.cores(), 8));
        }
        if (in.memUsedFrac() > 0.80) {
            t.add(new Tip("gui.arnisgps.tip.mem_full", in.maxMemMb()));
        }
        if (in.maxMemMb() < 4500 && in.modCount() > 100) {
            t.add(new Tip("gui.arnisgps.tip.low_ram", in.maxMemMb(), in.modCount()));
        }
        if (measured && in.avgFps() < in.targetFps() - 5) {
            if (in.autoDistance() && in.renderDistance() > 8) {
                t.add(new Tip("gui.arnisgps.tip.auto_lowering", in.renderDistance()));
            } else if (in.renderDistance() > 8) {
                t.add(new Tip("gui.arnisgps.tip.lower_rd", Math.max(8, in.renderDistance() - 4)));
            }
            if (in.dhLoaded() && in.renderDistance() > 12) t.add(new Tip("gui.arnisgps.tip.use_dh"));
        }
        if (measured && in.avgFps() > 20 && in.lowFps() < in.avgFps() * 0.5) {
            t.add(new Tip("gui.arnisgps.tip.stutter"));
        }
        if (in.simDistance() > 8) {
            t.add(new Tip("gui.arnisgps.tip.sim_distance", in.simDistance()));
        }
        if (in.dhLoaded() && in.renderDistance() > 16 && !containsKey(t, "gui.arnisgps.tip.use_dh")) {
            t.add(new Tip("gui.arnisgps.tip.use_dh"));
        }
        if (measured && in.avgFps() > in.targetFps() * 2 && in.renderDistance() < in.maxRenderDistance()
                && !in.autoDistance()) {
            t.add(new Tip("gui.arnisgps.tip.can_raise", Math.min(in.maxRenderDistance(), in.renderDistance() + 2)));
        }
        if (t.isEmpty()) t.add(new Tip(measured ? "gui.arnisgps.tip.ok" : "gui.arnisgps.tip.measuring"));
        return t;
    }

    private static boolean containsKey(List<Tip> l, String key) {
        for (Tip x : l) if (x.key().equals(key)) return true;
        return false;
    }
}
