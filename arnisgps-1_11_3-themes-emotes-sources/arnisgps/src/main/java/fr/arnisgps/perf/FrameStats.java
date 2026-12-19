package fr.arnisgps.perf;

import java.util.Arrays;

/** Statistiques d'images (pur Java) : FPS moyen et FPS "bas" (pires images) sur une fenêtre de temps glissante. */
public final class FrameStats {
    private final long[] ns;
    private int head, size;

    public FrameStats(int capacity) { this.ns = new long[capacity]; }

    public void add(long frameNs) {
        ns[head] = frameNs;
        head = (head + 1) % ns.length;
        if (size < ns.length) size++;
    }

    /** Nombre d'images dans les dernières windowMs millisecondes. */
    public int framesIn(long windowMs) {
        long budget = windowMs * 1_000_000L, sum = 0;
        int n = 0;
        for (int i = 1; i <= size && sum < budget; i++) {
            sum += ns[(head - i + ns.length) % ns.length];
            n++;
        }
        return n;
    }

    public double avgFps(long windowMs) {
        long budget = windowMs * 1_000_000L, sum = 0;
        int n = 0;
        for (int i = 1; i <= size && sum < budget; i++) {
            sum += ns[(head - i + ns.length) % ns.length];
            n++;
        }
        return sum <= 0 ? 0 : n * 1e9 / sum;
    }

    /** FPS des 1 % d'images les plus lentes de la fenêtre (révèle les saccades). */
    public double lowFps(long windowMs) {
        long budget = windowMs * 1_000_000L, sum = 0;
        int n = 0;
        long[] tmp = new long[size];
        for (int i = 1; i <= size && sum < budget; i++) {
            long v = ns[(head - i + ns.length) % ns.length];
            tmp[n++] = v;
            sum += v;
        }
        if (n == 0) return 0;
        Arrays.sort(tmp, 0, n);
        int worst = Math.max(1, n / 100);
        long s = 0;
        for (int i = 0; i < worst; i++) s += tmp[n - 1 - i];
        return s <= 0 ? 0 : worst * 1e9 / s;
    }
}
