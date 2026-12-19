package fr.arnisgps.geo;

/**
 * Conversion Minecraft (x, z) <-> GPS (lat, lon) pour une map Arnis. Deux projections :
 * <ul>
 *   <li><b>web_mercator</b> : x linéaire en longitude, z linéaire en ordonnée de Mercator (PAS en latitude).
 *       Les bornes GPS du metadata sont les bords extérieurs des blocs : elles correspondent à
 *       [minMc, maxMc + 1].</li>
 *   <li><b>local</b> (anciennes maps) : interpolation linéaire sur [minMc, maxMc].</li>
 * </ul>
 * Dans les deux cas x croît vers l'est et z croît vers le SUD.
 */
public final class GeoMapper {
    public final double minMcX, maxMcX, minMcZ, maxMcZ;
    public final double minLat, maxLat, minLon, maxLon;
    public final double offsetX, offsetZ;
    public final boolean webMercator;

    private final double spanX, spanZ;   // largeur/hauteur en blocs couvertes par les bornes GPS
    private final double north, south;   // ordonnées de Mercator (radians) des bords

    /** Projection déduite des bornes : "local" d'Arnis commence à 0, "web_mercator" est centrée (minMc négatif). */
    public GeoMapper(double minMcX, double maxMcX, double minMcZ, double maxMcZ,
                     double minLat, double maxLat, double minLon, double maxLon,
                     double offsetX, double offsetZ) {
        this(minMcX, maxMcX, minMcZ, maxMcZ, minLat, maxLat, minLon, maxLon, offsetX, offsetZ,
                minMcX < 0 || minMcZ < 0);
    }

    public GeoMapper(double minMcX, double maxMcX, double minMcZ, double maxMcZ,
                     double minLat, double maxLat, double minLon, double maxLon,
                     double offsetX, double offsetZ, boolean webMercator) {
        if (maxMcX <= minMcX || maxMcZ <= minMcZ || maxLat <= minLat || maxLon <= minLon) {
            throw new IllegalArgumentException("metadata invalide (bornes incohérentes)");
        }
        this.minMcX = minMcX; this.maxMcX = maxMcX; this.minMcZ = minMcZ; this.maxMcZ = maxMcZ;
        this.minLat = minLat; this.maxLat = maxLat; this.minLon = minLon; this.maxLon = maxLon;
        this.offsetX = offsetX; this.offsetZ = offsetZ;
        this.webMercator = webMercator;
        double edge = webMercator ? 1 : 0;
        this.spanX = maxMcX + edge - minMcX;
        this.spanZ = maxMcZ + edge - minMcZ;
        this.north = mercY(maxLat);
        this.south = mercY(minLat);
    }

    private static double mercY(double lat) {
        return Math.log(Math.tan(Math.PI / 4 + Math.toRadians(lat) / 2));
    }

    /** offsetX/offsetZ : position (en blocs) de l'origine Arnis si la map a été décalée. */
    public double lon(double mcX) {
        return minLon + (mcX - offsetX - minMcX) / spanX * (maxLon - minLon);
    }

    public double lat(double mcZ) {
        double t = (mcZ - offsetZ - minMcZ) / spanZ; // 0 = bord nord, 1 = bord sud
        if (!webMercator) return maxLat - t * (maxLat - minLat);
        return Math.toDegrees(2 * Math.atan(Math.exp(north - t * (north - south))) - Math.PI / 2);
    }

    public double x(double lon) {
        return (lon - minLon) / (maxLon - minLon) * spanX + minMcX + offsetX;
    }

    public double z(double lat) {
        double t = webMercator ? (north - mercY(lat)) / (north - south) : (maxLat - lat) / (maxLat - minLat);
        return t * spanZ + minMcZ + offsetZ;
    }

    public boolean inBounds(double mcX, double mcZ) {
        double x = mcX - offsetX - minMcX, z = mcZ - offsetZ - minMcZ;
        double w = webMercator ? spanX : maxMcX - minMcX, h = webMercator ? spanZ : maxMcZ - minMcZ;
        return x >= 0 && z >= 0 && (webMercator ? x < w && z < h : x <= w && z <= h);
    }
}
