package fr.arnisgps.geo;

/**
 * Vitesse horizontale mesurée sur l'horloge réelle (pur Java, testable).
 * On cumule la longueur du trajet sur une fenêtre glissante et on la divise par la durée réelle :
 * insensible aux ticks irréguliers, aux rafales de paquets serveur et aux micro-tremblements à l'arrêt.
 */
public final class SpeedTracker {
    private static final int CAP = 128;
    private static final double TELEPORT_BLOCKS = 40.0;   // plus loin qu'un tick : téléportation, on repart de zéro
    private final long[] t = new long[CAP];
    private final double[] x = new double[CAP], z = new double[CAP];
    private int head, size;

    public void reset() { head = 0; size = 0; }

    private int idx(int back) { return (head - 1 - back + CAP * 2) % CAP; } // 0 = le plus récent

    public void add(long nowNs, double px, double pz) {
        if (size > 0) {
            int l = idx(0);
            if (Math.hypot(px - x[l], pz - z[l]) > TELEPORT_BLOCKS) reset();
        }
        t[head] = nowNs;
        x[head] = px;
        z[head] = pz;
        head = (head + 1) % CAP;
        if (size < CAP) size++;
    }

    /** Blocs par seconde sur les dernières windowMs millisecondes ; 0 à l'arrêt. */
    public double blocksPerSecond(long nowNs, long windowMs) {
        if (size < 2) return 0;
        long limit = nowNs - windowMs * 1_000_000L;
        double path = 0;
        int n = 0;
        long newest = t[idx(0)], oldest = newest;
        double ox = x[idx(0)], oz = z[idx(0)];
        for (int i = 0; i < size; i++) {
            int k = idx(i);
            if (t[k] < limit) break;
            oldest = t[k];
            ox = x[k];
            oz = z[k];
            n++;
            if (i + 1 < size) {
                int p = idx(i + 1);
                if (t[p] >= limit) path += Math.hypot(x[k] - x[p], z[k] - z[p]);
            }
        }
        if (n < 2 || newest - oldest <= 0) return 0;
        double v = path / ((newest - oldest) / 1e9);
        // si le dernier échantillon est ancien (jeu en pause / gelé), la vitesse n'a plus de sens
        if (nowNs - newest > windowMs * 1_000_000L / 2) return 0;
        double net = Math.hypot(x[idx(0)] - ox, z[idx(0)] - oz);
        if (net < 0.15 && v < 1.0) return 0;            // simple tremblement de position : à l'arrêt
        return v < 0.08 ? 0 : v;
    }
}
