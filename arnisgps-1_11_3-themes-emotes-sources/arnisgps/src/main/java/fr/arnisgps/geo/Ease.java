package fr.arnisgps.geo;

/** Courbe de transition : départ rapide, arrivée douce. */
public final class Ease {
    private Ease() {}

    public static double out(double t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        double u = 1 - t;
        return 1 - u * u * u;
    }

    /** Avancement (0..1, adouci) d'une transition commencée à {@code since} et durant {@code ms}. */
    public static double since(long since, long now, int ms) {
        return ms <= 0 ? 1 : out((now - since) / (double) ms);
    }
}
