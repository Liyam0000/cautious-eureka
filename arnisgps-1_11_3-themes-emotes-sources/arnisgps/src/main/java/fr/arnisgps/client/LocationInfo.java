package fr.arnisgps.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import fr.arnisgps.ArnisGpsMod;
import fr.arnisgps.geo.GeoMath;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Nom de la rue et de la ville sous le joueur (géocodage inverse Nominatim/OpenStreetMap).
 * Très économe, pour respecter la politique d'usage du service : 1 requête max toutes les 7 s,
 * seulement si on a bougé de plus de 25 m, résultats mis en cache (cases d'environ 35 m).
 */
public final class LocationInfo {
    public static final LocationInfo INSTANCE = new LocationInfo();
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String[] STREET_KEYS = {"road", "pedestrian", "footway", "path", "cycleway", "residential", "living_street", "highway"};
    private static final String[] CITY_KEYS = {"city", "town", "village", "municipality", "hamlet", "suburb", "city_district", "county"};

    public record Place(String street, String city) {
        public boolean isEmpty() { return street.isEmpty() && city.isEmpty(); }
    }

    private static final Place EMPTY = new Place("", "");
    private volatile Place place = EMPTY;
    private volatile boolean busy;
    private long lastReqMs;
    private double lastLat = Double.NaN, lastLon;
    private final Map<String, Place> cache = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Place> e) { return size() > 300; }
    });
    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "arnisgps-location");
        t.setDaemon(true);
        return t;
    });
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private LocationInfo() {}

    public Place current() { return place; }

    public void clear() {
        place = EMPTY;
        lastLat = Double.NaN;
    }

    /** Thread client, quelques fois par seconde au plus. */
    public void update(double lat, double lon) {
        if (!GpsConfig.SHOW_LOCATION.get() || busy) return;
        String key = Math.floor(lat * 3000) + "," + Math.floor(lon * 3000);
        Place c = cache.get(key);
        if (c != null) {
            place = c;
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastReqMs < 7_000) return;
        if (!Double.isNaN(lastLat) && !place.isEmpty() && GeoMath.haversine(lastLat, lastLon, lat, lon) < 25) return;
        busy = true;
        lastReqMs = now;
        lastLat = lat;
        lastLon = lon;
        final String lang = langHeader();
        exec.execute(() -> {
            try {
                String url = String.format(Locale.ROOT,
                        "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=17&addressdetails=1&lat=%.6f&lon=%.6f", lat, lon);
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .header("User-Agent", "ArnisGPS-ForgeMod/1.6 (client-side Minecraft mod)")
                        .header("Accept-Language", lang)
                        .timeout(Duration.ofSeconds(8)).GET().build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() != 200) throw new IllegalStateException("HTTP " + resp.statusCode());
                Place p = parse(resp.body());
                cache.put(key, p);
                place = p;
            } catch (Exception e) {
                LOGGER.debug("[{}] géocodage inverse indisponible: {}", ArnisGpsMod.MODID, e.toString());
            } finally {
                busy = false;
            }
        });
    }

    private static String langHeader() {
        try {
            String l = Minecraft.getInstance().options.languageCode;
            int i = l.indexOf('_');
            return (i > 0 ? l.substring(0, i) : l) + ",en;q=0.7";
        } catch (Throwable t) {
            return "fr,en;q=0.7";
        }
    }

    static Place parse(String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        if (!o.has("address")) return EMPTY;
        JsonObject a = o.getAsJsonObject("address");
        return new Place(first(a, STREET_KEYS), first(a, CITY_KEYS));
    }

    private static String first(JsonObject a, String[] keys) {
        for (String k : keys) {
            if (a.has(k) && !a.get(k).isJsonNull()) {
                String v = a.get(k).getAsString().trim();
                if (!v.isEmpty()) return v;
            }
        }
        return "";
    }
}
