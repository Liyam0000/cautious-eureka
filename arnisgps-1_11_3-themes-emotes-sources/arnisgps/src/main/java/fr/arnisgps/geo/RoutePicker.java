package fr.arnisgps.geo;

/** Comparaison d'itinéraires (doublons) et placement des étiquettes sur la carte. */
public final class RoutePicker {
    private static final int SAMPLES = 24;

    private RoutePicker() {}

    /** Vrai si les deux tracés sont pratiquement le même (longueur proche et points à moins de 60 m). */
    public static boolean similar(RouteData a, RouteData b) {
        if (Math.abs(a.total - b.total) > 0.05 * Math.max(a.total, b.total)) return false;
        return maxGap(a, b) < 60 && maxGap(b, a) < 60;
    }

    private static double maxGap(RouteData from, RouteData to) {
        double worst = 0;
        for (int s = 1; s < SAMPLES; s++) {
            double[] p = from.pointAt(from.total * s / SAMPLES);
            worst = Math.max(worst, to.progress(p[0], p[1])[0]);
        }
        return worst;
    }

    /** Point {lat, lon} de {@code route} le plus éloigné de {@code other} : là où l'étiquette est la plus lisible. */
    public static double[] labelPoint(RouteData route, RouteData other) {
        double[] best = route.pointAt(route.total / 2);
        if (other == null || other == route) return best;
        double worst = 0;
        for (int s = 2; s < SAMPLES - 1; s++) {
            double[] p = route.pointAt(route.total * s / SAMPLES);
            double gap = other.progress(p[0], p[1])[0];
            if (gap > worst + 1) {
                worst = gap;
                best = p;
            }
        }
        return best;
    }
}
