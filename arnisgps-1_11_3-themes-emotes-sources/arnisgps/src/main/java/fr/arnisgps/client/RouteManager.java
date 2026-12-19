package fr.arnisgps.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import fr.arnisgps.ArnisGpsMod;
import fr.arnisgps.geo.Ease;
import fr.arnisgps.geo.RouteData;
import fr.arnisgps.geo.RouteOptions;
import fr.arnisgps.geo.RoutePicker;
import fr.arnisgps.route.ValhallaApi;
import net.minecraft.client.gui.GuiGraphics;
import org.slf4j.Logger;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Itinéraire sur les rues : calcul asynchrone via un service OSRM (jamais sur le thread de rendu),
 * suivi de progression (distance restante), recalcul si on s'écarte, et tracé sur la carte.
 */
public final class RouteManager {
    public static final RouteManager INSTANCE = new RouteManager();
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long REROUTE_MIN_MS = 8_000;
    private static final double REROUTE_DIST_M = 45.0;

    public enum Status { IDLE, LOADING, READY, FAILED }

    private static final long SERVER_GAP_MS = 1_100; // le serveur public demande au plus 1 requête par seconde
    private static final int MAX_CHOICES = 4;
    private static final int REVEAL_MS = 700;

    private volatile Status status = Status.IDLE;
    private volatile RouteData route;
    private volatile List<RouteData> choices = List.of();
    private volatile double remaining, offRoute, along;
    private volatile int passedIdx;
    private volatile int reqId, doneId;
    private volatile long lastRequestMs, shownAt;
    private volatile double toLat, toLon;
    private volatile boolean optionsIgnored, lastFailed;
    private long lastServerCallMs; // thread de routage uniquement

    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "arnisgps-route");
        t.setDaemon(true);
        return t;
    });
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private RouteManager() {}

    public Status status() { return status; }
    public boolean ready() { return status == Status.READY && route != null; }
    public double remainingMeters() { return remaining; }
    public RouteData selected() { return route; }
    /** Trajets proposés (le trajet suivi en fait partie). */
    public List<RouteData> choices() { return choices; }
    /** Vrai si le serveur de secours a dû être utilisé : les options demandées ne sont pas appliquées. */
    public boolean optionsIgnored() { return optionsIgnored; }
    /** Vrai pendant qu'un calcul est en cours ou a échoué alors qu'un ancien tracé reste affiché. */
    public boolean lastFailed() { return lastFailed; }

    /**
     * Temps restant estimé (s). Si le joueur avance, on se base sur sa vitesse réelle (dans Minecraft on va bien plus
     * vite qu'à pied) ; sinon sur la durée calculée par le serveur, proportionnelle à la distance restante.
     */
    public double remainingSeconds() {
        RouteData r = route;
        if (r == null || r.total <= 0) return 0;
        double v = ArnisGpsClient.cruiseMps();
        return v > 0 ? remaining / v : r.duration * remaining / r.total;
    }

    /** Prochaine manoeuvre, ou null. */
    public RouteData.Step nextStep() {
        RouteData r = route;
        return (r == null || status != Status.READY) ? null : r.nextStep(along);
    }

    public double distanceTo(RouteData.Step s) { return Math.max(0, s.along() - along); }

    public void clear() {
        doneId = ++reqId;
        route = null;
        choices = List.of();
        optionsIgnored = false;
        lastFailed = false;
        status = Status.IDLE;
    }

    /** Calcul en cours. */
    public boolean busy() { return doneId != reqId; }

    /** Suit un autre des trajets proposés. */
    public void select(RouteData r) {
        if (r == null || r == route || !choices.contains(r)) return;
        show(r);
    }

    private void show(RouteData r) {
        route = r;
        remaining = r.total;
        along = 0;
        passedIdx = 0;
        offRoute = 0;
        shownAt = System.currentTimeMillis();
    }

    /** Nouveau calcul avec plusieurs propositions. Appelable depuis le thread client. */
    public void request(double fromLat, double fromLon, double toLat, double toLon) {
        this.toLat = toLat;
        this.toLon = toLon;
        compute(fromLat, fromLon, ArnisGpsClient.routeOptions(), true);
    }

    private void compute(double fromLat, double fromLon, RouteOptions options, boolean proposeChoices) {
        final int id = ++reqId;
        final double tLat = toLat, tLon = toLon;
        final RouteMode mode = ArnisGpsClient.routeMode();
        final String custom = GpsConfig.CUSTOM_ROUTE_URL.get();
        final String valhalla = GpsConfig.VALHALLA_URL.get();
        lastRequestMs = System.currentTimeMillis();
        lastFailed = false;
        if (route == null) status = Status.LOADING; // en recalcul, on garde l'ancien tracé affiché
        exec.execute(() -> {
            if (id != reqId) return; // demande déjà remplacée : inutile de solliciter le serveur
            boolean useOsrm = (custom != null && !custom.isBlank()) || valhalla == null || valhalla.isBlank();
            List<RouteData> found = null;
            boolean ignored = false;
            if (!useOsrm) {
                try {
                    found = valhalla(valhalla.trim(), mode, fromLat, fromLon, tLat, tLon, options,
                            proposeChoices ? 2 : 0);
                } catch (Exception e) {
                    LOGGER.warn("[{}] Valhalla indisponible, secours OSRM: {}", ArnisGpsMod.MODID, e.toString());
                }
            }
            if (found == null) {
                try {
                    String tpl = (custom != null && !custom.isBlank()) ? custom.trim() : mode.url;
                    found = List.of(osrm(tpl, fromLat, fromLon, tLat, tLon));
                    ignored = mode == RouteMode.CAR && !options.equals(RouteOptions.NONE);
                } catch (Exception e) {
                    LOGGER.warn("[{}] itinéraire indisponible: {}", ArnisGpsMod.MODID, e.toString());
                    if (id == reqId) {
                        status = route != null ? Status.READY : Status.FAILED;
                        lastFailed = true;
                        doneId = id;
                    }
                    return;
                }
                useOsrm = true;
            }
            if (id != reqId) return;
            List<RouteData> list = new ArrayList<>();
            for (RouteData r : found) addIfNew(list, r);
            optionsIgnored = ignored;
            choices = List.copyOf(list);
            show(list.get(0));
            status = Status.READY;
            doneId = id;

            // comme sur un GPS : si le plus rapide prend l'autoroute, proposer aussi sans
            if (!proposeChoices || useOsrm || mode != RouteMode.CAR || options.noHighway()
                    || !list.get(0).hasHighway) return;
            try {
                List<RouteData> other = valhalla(valhalla.trim(), mode, fromLat, fromLon, tLat, tLon,
                        options.withoutHighways(), 0);
                if (id != reqId) return;
                addIfNew(list, other.get(0));
                choices = List.copyOf(list);
            } catch (Exception e) {
                LOGGER.debug("[{}] variante sans autoroute indisponible: {}", ArnisGpsMod.MODID, e.toString());
            }
        });
    }

    private static void addIfNew(List<RouteData> list, RouteData r) {
        if (list.size() >= MAX_CHOICES) return;
        for (RouteData o : list) if (RoutePicker.similar(o, r)) return;
        list.add(r);
    }

    private String send(HttpRequest.Builder b) throws Exception {
        long wait = lastServerCallMs + SERVER_GAP_MS - System.currentTimeMillis();
        if (wait > 0) Thread.sleep(wait);
        lastServerCallMs = System.currentTimeMillis();
        HttpRequest req = b.header("User-Agent", "ArnisGPS-ForgeMod/1.7 (client-side Minecraft mod)")
                .timeout(Duration.ofSeconds(12))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) throw new IllegalStateException("HTTP " + resp.statusCode());
        return resp.body();
    }

    private List<RouteData> valhalla(String url, RouteMode mode, double fLat, double fLon, double tLat, double tLon,
                                     RouteOptions options, int alternates) throws Exception {
        String json = ValhallaApi.request(mode.costing, fLat, fLon, tLat, tLon, options, alternates);
        String body = send(HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)));
        return ValhallaApi.parse(body, options);
    }

    private RouteData osrm(String tpl, double fLat, double fLon, double tLat, double tLon) throws Exception {
        String url = tpl
                .replace("{lon1}", String.format(Locale.ROOT, "%.6f", fLon))
                .replace("{lat1}", String.format(Locale.ROOT, "%.6f", fLat))
                .replace("{lon2}", String.format(Locale.ROOT, "%.6f", tLon))
                .replace("{lat2}", String.format(Locale.ROOT, "%.6f", tLat));
        JsonObject o = JsonParser.parseString(send(HttpRequest.newBuilder(URI.create(url)).GET())).getAsJsonObject();
        if (!"Ok".equals(o.get("code").getAsString())) throw new IllegalStateException("code " + o.get("code"));
        JsonObject route0 = o.getAsJsonArray("routes").get(0).getAsJsonObject();
        double duration = route0.has("duration") ? route0.get("duration").getAsDouble() : 0;
        JsonArray c = route0.getAsJsonObject("geometry").getAsJsonArray("coordinates");
        int n = c.size();
        if (n < 2) throw new IllegalStateException("itinéraire vide");
        double[] lat = new double[n], lon = new double[n];
        for (int i = 0; i < n; i++) {
            JsonArray p = c.get(i).getAsJsonArray();
            lon[i] = p.get(0).getAsDouble();
            lat[i] = p.get(1).getAsDouble();
        }
        RouteData data = new RouteData(lat, lon, duration);
        try {
            if (route0.has("legs")) {
                for (var legEl : route0.getAsJsonArray("legs")) {
                    JsonObject leg = legEl.getAsJsonObject();
                    if (!leg.has("steps")) continue;
                    for (var stEl : leg.getAsJsonArray("steps")) {
                        JsonObject st = stEl.getAsJsonObject();
                        JsonObject mv = st.getAsJsonObject("maneuver");
                        JsonArray loc = mv.getAsJsonArray("location");
                        data.addStep(mv.get("type").getAsString(),
                                mv.has("modifier") ? mv.get("modifier").getAsString() : null,
                                st.has("name") ? st.get("name").getAsString() : "",
                                loc.get(1).getAsDouble(), loc.get(0).getAsDouble());
                    }
                }
            }
        } catch (Exception e) {
            data.steps.clear(); // pas de manoeuvres : le tracé et la distance restent utilisables
        }
        return data;
    }

    /** Thread client (toutes les quelques ticks) : distance restante, et recalcul si on s'est écarté. */
    public void update(double pLat, double pLon) {
        RouteData r = route;
        if (r == null || status != Status.READY) return;
        double[] pr = r.progress(pLat, pLon);
        offRoute = pr[0];
        along = pr[1];
        passedIdx = (int) pr[2];
        remaining = Math.max(0, r.total - pr[1]);
        if (offRoute > REROUTE_DIST_M && System.currentTimeMillis() - lastRequestMs > REROUTE_MIN_MS) {
            compute(pLat, pLon, r.options, false); // on garde le type de trajet choisi
        }
    }

    // ------------------------------------------------------------------ rendu

    /**
     * Trace l'itinéraire. À appeler DANS la pose "pixels physiques centrés sur la vue" de MapView
     * (donc tourne avec la carte). halfExtent = rayon visible en pixels physiques.
     * withAlternatives : dessine aussi, en gris, les autres trajets proposés (grande carte).
     */
    public void draw(GuiGraphics gg, int zoom, double cx, double cy, double halfExtent, double g,
                     boolean withAlternatives) {
        RouteData r = route;
        if (r == null || status != Status.READY || r.size() < 2) return;
        r.ensureProjected(zoom);
        float k = (float) g;
        double lim = halfExtent + 10 * k;
        // le trajet choisi se "déroule" depuis le départ
        double upTo = GpsConfig.ANIMATIONS.get()
                ? r.total * Ease.since(shownAt, System.currentTimeMillis(), REVEAL_MS) : r.total;
        GpsDraw.Batch b = GpsDraw.begin(gg);
        if (withAlternatives) {
            for (RouteData o : choices) {
                if (o == r || o.size() < 2) continue;
                o.ensureProjected(zoom);
                pass(b, o, cx, cy, lim, 3.4f * k, 0xFF3A4358, k, 0, o.total);
                pass(b, o, cx, cy, lim, 2.1f * k, 0xFF9AA6BD, k, 0, o.total);
            }
        }
        pass(b, r, cx, cy, lim, 3.9f * k, 0xFF0B1B3A, k, passedIdx, upTo);
        pass(b, r, cx, cy, lim, 2.5f * k, 0xFF4F9BFF, k, passedIdx, upTo);
        b.end();
    }

    private void pass(GpsDraw.Batch b, RouteData r, double cx, double cy, double lim,
                      float halfW, int color, float k, int from, double upTo) {
        int n = r.size();
        int i0 = Math.min(Math.max(0, from), n - 2);
        double px = r.wx[i0] - cx, py = r.wy[i0] - cy;
        for (int i = i0 + 1; i < n && r.cum[i - 1] <= upTo; i++) {
            double x = r.wx[i] - cx, y = r.wy[i] - cy;
            if (i < n - 1 && (x - px) * (x - px) + (y - py) * (y - py) < 9.0 * k * k) continue; // points trop proches : inutiles
            boolean out = Math.max(px, x) < -lim || Math.min(px, x) > lim
                    || Math.max(py, y) < -lim || Math.min(py, y) > lim;
            if (!out) {
                b.line((float) px, (float) py, (float) x, (float) y, halfW, color);
                b.disc((float) x, (float) y, halfW, color); // jointure arrondie
            }
            px = x;
            py = y;
        }
    }
}
