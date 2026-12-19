package fr.arnisgps.route;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.arnisgps.geo.RouteData;
import fr.arnisgps.geo.RouteOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Requêtes et réponses du moteur d'itinéraire Valhalla (serveur public FOSSGIS, données OpenStreetMap).
 * Sans dépendance à Minecraft : testable seul (seul Gson est requis).
 */
public final class ValhallaApi {
    private ValhallaApi() {}

    /** Corps JSON d'une demande. {@code costing} : "auto", "bicycle" ou "pedestrian". */
    public static String request(String costing, double fLat, double fLon, double tLat, double tLon,
                                 RouteOptions o, int alternates) {
        StringBuilder s = new StringBuilder(256);
        s.append(String.format(Locale.ROOT,
                "{\"locations\":[{\"lat\":%.6f,\"lon\":%.6f},{\"lat\":%.6f,\"lon\":%.6f}],\"costing\":\"%s\"",
                fLat, fLon, tLat, tLon, costing));
        if ("auto".equals(costing) && (o.noHighway() || o.avoidTolls())) {
            List<String> c = new ArrayList<>();
            if (o.noHighway()) c.add("\"use_highways\":0");
            if (o.avoidTolls()) c.add("\"use_tolls\":0");
            // vitesse plafonnée : les grands axes rapides perdent leur intérêt, le trajet passe par les villes
            if (o.preferTowns()) c.add("\"top_speed\":70");
            s.append(",\"costing_options\":{\"auto\":{").append(String.join(",", c)).append("}}");
        }
        if (alternates > 0) s.append(",\"alternates\":").append(alternates);
        s.append(",\"units\":\"kilometers\"}");
        return s.toString();
    }

    /** Toutes les routes de la réponse : la principale puis les variantes. */
    public static List<RouteData> parse(String body, RouteOptions options) {
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        List<RouteData> out = new ArrayList<>();
        out.add(trip(root.getAsJsonObject("trip"), options));
        if (root.has("alternates")) {
            for (var alt : root.getAsJsonArray("alternates")) {
                try {
                    out.add(trip(alt.getAsJsonObject().getAsJsonObject("trip"), options));
                } catch (RuntimeException ignored) {
                    // une variante illisible ne doit pas faire perdre la route principale
                }
            }
        }
        return out;
    }

    private static RouteData trip(JsonObject trip, RouteOptions options) {
        JsonObject summary = trip.getAsJsonObject("summary");
        JsonObject leg = trip.getAsJsonArray("legs").get(0).getAsJsonObject();
        double[][] pts = decodePolyline6(leg.get("shape").getAsString());
        if (pts[0].length < 2) throw new IllegalStateException("itinéraire vide");
        RouteData r = new RouteData(pts[0], pts[1], summary.get("time").getAsDouble());
        r.options = options;
        r.hasHighway = flag(summary, "has_highway");
        r.hasToll = flag(summary, "has_toll");

        double longest = 0;
        JsonArray man = leg.getAsJsonArray("maneuvers");
        for (var el : man) {
            JsonObject m = el.getAsJsonObject();
            String name = "";
            if (m.has("street_names")) {
                JsonArray names = m.getAsJsonArray("street_names");
                if (names.size() > 0) name = names.get(0).getAsString();
            }
            double len = m.has("length") ? m.get("length").getAsDouble() : 0;
            if (!name.isEmpty() && len > longest) {
                longest = len;
                r.via = name;
            }
            String[] turn = turn(m.get("type").getAsInt());
            if (turn != null) r.addStepAt(turn[0], turn[1], name, m.get("begin_shape_index").getAsInt());
        }
        return r;
    }

    private static boolean flag(JsonObject o, String key) {
        return o.has(key) && o.get(key).getAsBoolean();
    }

    /** Code de manoeuvre Valhalla vers {type, modificateur} façon OSRM ; null = rien à annoncer. */
    static String[] turn(int type) {
        return switch (type) {
            case 1, 2, 3 -> new String[] {"depart", null};
            case 4, 5, 6 -> new String[] {"arrive", null};
            case 9, 18, 20, 23, 37 -> new String[] {"turn", "slight right"};
            case 10 -> new String[] {"turn", "right"};
            case 11 -> new String[] {"turn", "sharp right"};
            case 12, 13 -> new String[] {"turn", "uturn"};
            case 14 -> new String[] {"turn", "sharp left"};
            case 15 -> new String[] {"turn", "left"};
            case 16, 19, 21, 24, 38 -> new String[] {"turn", "slight left"};
            case 7, 8, 17, 22, 25 -> new String[] {"continue", "straight"};
            case 26 -> new String[] {"roundabout", null};
            default -> null; // sortie de rond-point (déjà annoncé à l'entrée), transports en commun...
        };
    }

    /** Décode une "encoded polyline" à 6 décimales : {latitudes, longitudes}. */
    public static double[][] decodePolyline6(String s) {
        double[] lat = new double[s.length() / 2 + 1], lon = new double[s.length() / 2 + 1];
        int n = 0, i = 0;
        long la = 0, lo = 0;
        while (i < s.length()) {
            for (int axis = 0; axis < 2; axis++) {
                long result = 0;
                int shift = 0, b;
                do {
                    b = s.charAt(i++) - 63;
                    result |= (long) (b & 0x1f) << shift;
                    shift += 5;
                } while (b >= 0x20);
                long delta = (result & 1) != 0 ? ~(result >> 1) : result >> 1;
                if (axis == 0) la += delta;
                else lo += delta;
            }
            lat[n] = la / 1e6;
            lon[n] = lo / 1e6;
            n++;
        }
        return new double[][] {java.util.Arrays.copyOf(lat, n), java.util.Arrays.copyOf(lon, n)};
    }
}
