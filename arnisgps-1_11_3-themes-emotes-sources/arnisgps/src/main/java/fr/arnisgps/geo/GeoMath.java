package fr.arnisgps.geo;

import java.util.Locale;

/** Distances géographiques (pur Java, testable sans Minecraft). */
public final class GeoMath {
    private static final double EARTH_R = 6_371_008.8; // m

    private GeoMath() {}

    /** Distance orthodromique (haversine) en mètres. */
    public static double haversine(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_R * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /** "850 m", "1.2 km", "34 km". */
    public static String formatDistance(double meters) {
        if (meters < 1000) return String.format(Locale.ROOT, "%d m", Math.round(meters));
        if (meters < 10_000) return String.format(Locale.ROOT, "%.1f km", meters / 1000.0);
        return String.format(Locale.ROOT, "%d km", Math.round(meters / 1000.0));
    }

    /** "<1 min", "12 min", "1 h 05". */
    public static String formatDuration(double seconds) {
        long min = Math.round(seconds / 60.0);
        if (min < 1) return "<1 min";
        if (min < 60) return min + " min";
        return String.format(Locale.ROOT, "%d h %02d", min / 60, min % 60);
    }
}
