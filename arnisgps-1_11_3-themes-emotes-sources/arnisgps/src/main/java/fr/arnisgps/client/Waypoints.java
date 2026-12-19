package fr.arnisgps.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import fr.arnisgps.ArnisGpsMod;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Balises (waypoints) par monde/serveur + adresses récentes, sauvegardées dans config/arnisgps/waypoints.json. */
public final class Waypoints {
    public static final Waypoints INSTANCE = new Waypoints();
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Couleurs proposées pour les balises. */
    public static final int[] PALETTE = {0xFF5A5F, 0xFF9F43, 0xFACC15, 0x4ADE80, 0x22D3EE, 0x3B82F6, 0xA78BFA, 0xF472B6};

    public record Waypoint(String name, double lat, double lon, int rgb, String world) {}
    public record Recent(String name, double lat, double lon) {}

    private final List<Waypoint> all = new ArrayList<>();
    private final List<Recent> recents = new ArrayList<>();
    private boolean loaded;
    private List<Waypoint> cached = List.of();
    private String cachedWorld = "";

    private Waypoints() {}

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("arnisgps").resolve("waypoints.json");
    }

    private void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        Path p = file();
        if (!Files.isRegularFile(p)) return;
        try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            if (root.has("waypoints")) {
                for (var el : root.getAsJsonArray("waypoints")) {
                    JsonObject o = el.getAsJsonObject();
                    all.add(new Waypoint(o.get("name").getAsString(), o.get("lat").getAsDouble(),
                            o.get("lon").getAsDouble(), o.get("color").getAsInt(),
                            o.has("world") ? o.get("world").getAsString() : "default"));
                }
            }
            if (root.has("recent")) {
                for (var el : root.getAsJsonArray("recent")) {
                    JsonObject o = el.getAsJsonObject();
                    recents.add(new Recent(o.get("name").getAsString(), o.get("lat").getAsDouble(), o.get("lon").getAsDouble()));
                }
            }
        } catch (Exception e) {
            LOGGER.warn("[{}] waypoints.json illisible: {}", ArnisGpsMod.MODID, e.toString());
        }
    }

    private void save() {
        try {
            JsonObject root = new JsonObject();
            JsonArray wa = new JsonArray();
            for (Waypoint w : all) {
                JsonObject o = new JsonObject();
                o.addProperty("name", w.name());
                o.addProperty("lat", w.lat());
                o.addProperty("lon", w.lon());
                o.addProperty("color", w.rgb());
                o.addProperty("world", w.world());
                wa.add(o);
            }
            JsonArray ra = new JsonArray();
            for (Recent r : recents) {
                JsonObject o = new JsonObject();
                o.addProperty("name", r.name());
                o.addProperty("lat", r.lat());
                o.addProperty("lon", r.lon());
                ra.add(o);
            }
            root.add("waypoints", wa);
            root.add("recent", ra);
            Path p = file();
            Files.createDirectories(p.getParent());
            Files.writeString(p, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception e) {
            LOGGER.warn("[{}] sauvegarde des balises impossible: {}", ArnisGpsMod.MODID, e.toString());
        }
    }

    /** Balises du monde courant (liste mise en cache : sans allocation à chaque image). */
    public List<Waypoint> forWorld(String world) {
        ensureLoaded();
        if (!world.equals(cachedWorld)) {
            cachedWorld = world;
            cached = null;
        }
        if (cached == null) {
            List<Waypoint> l = new ArrayList<>();
            for (Waypoint w : all) if (w.world().equals(world)) l.add(w);
            cached = l;
        }
        return cached;
    }

    public void add(Waypoint w) {
        ensureLoaded();
        all.add(w);
        cached = null;
        save();
    }

    public void remove(Waypoint w) {
        ensureLoaded();
        all.remove(w);
        cached = null;
        save();
    }

    public List<Recent> recents() {
        ensureLoaded();
        return recents;
    }

    /** Mémorise une adresse récente (les 8 dernières, sans doublon). */
    public void addRecent(String name, double lat, double lon) {
        ensureLoaded();
        recents.removeIf(r -> r.name().equalsIgnoreCase(name));
        recents.add(0, new Recent(name, lat, lon));
        while (recents.size() > 8) recents.remove(recents.size() - 1);
        save();
    }
}
