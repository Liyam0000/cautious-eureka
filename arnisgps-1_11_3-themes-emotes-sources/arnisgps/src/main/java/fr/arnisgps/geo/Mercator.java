package fr.arnisgps.geo;

/** Projection Web Mercator (tuiles 256 px, schéma OSM/XYZ). */
public final class Mercator {
    public static final int TILE = 256;
    private static final double MAX_LAT = 85.05112878;

    private Mercator() {}

    public static double worldSize(int zoom) { return (double) TILE * (1L << zoom); }

    public static double lonToPx(double lon, int zoom) {
        return (lon + 180.0) / 360.0 * worldSize(zoom);
    }

    public static double latToPx(double lat, int zoom) {
        lat = Math.max(-MAX_LAT, Math.min(MAX_LAT, lat));
        double r = Math.toRadians(lat);
        double y = (1.0 - Math.log(Math.tan(r) + 1.0 / Math.cos(r)) / Math.PI) / 2.0;
        return y * worldSize(zoom);
    }

    public static double pxToLon(double px, int zoom) {
        double lon = px / worldSize(zoom) * 360.0 - 180.0;
        return ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
    }

    public static double pxToLat(double py, int zoom) {
        double n = Math.PI * (1.0 - 2.0 * py / worldSize(zoom));
        double lat = Math.toDegrees(Math.atan(Math.sinh(n)));
        return Math.max(-MAX_LAT, Math.min(MAX_LAT, lat));
    }
}
