package fr.arnisgps.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.arnisgps.ArnisGpsMod;
import fr.arnisgps.geo.GeoMapper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Cherche metadata.json : dossier du monde solo > config/arnisgps/ > version embarquée. */
public final class MetadataLoader {
    private static final Logger LOGGER = LogUtils.getLogger();

    private MetadataLoader() {}

    public static GeoMapper load(Minecraft mc) {
        List<Path> candidates = new ArrayList<>();
        try {
            IntegratedServer server = mc.getSingleplayerServer();
            if (server != null) {
                candidates.add(server.getWorldPath(LevelResource.ROOT).resolve("metadata.json"));
            }
        } catch (Throwable t) {
            LOGGER.debug("[{}] dossier du monde indisponible", ArnisGpsMod.MODID, t);
        }
        candidates.add(FMLPaths.CONFIGDIR.get().resolve("arnisgps").resolve("metadata.json"));

        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                    GeoMapper m = parse(r);
                    LOGGER.info("[{}] metadata chargé depuis {} ({})", ArnisGpsMod.MODID, p,
                            m.webMercator ? "web_mercator" : "local");
                    return m;
                } catch (Exception e) {
                    LOGGER.warn("[{}] metadata illisible ({}): {}", ArnisGpsMod.MODID, p, e.toString());
                }
            }
        }
        try (InputStream in = MetadataLoader.class.getResourceAsStream("/arnisgps_default_metadata.json")) {
            if (in != null) {
                GeoMapper m = parse(new InputStreamReader(in, StandardCharsets.UTF_8));
                LOGGER.info("[{}] metadata embarqué utilisé (placez le vôtre dans config/arnisgps/metadata.json)", ArnisGpsMod.MODID);
                return m;
            }
        } catch (Exception e) {
            LOGGER.error("[{}] metadata embarqué invalide", ArnisGpsMod.MODID, e);
        }
        return null;
    }

    private static GeoMapper parse(Reader r) {
        JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
        String projection = o.has("projection") ? o.get("projection").getAsString() : "local";
        if (!projection.equals("web_mercator") && !projection.equals("local")) {
            throw new IllegalArgumentException("projection inconnue : " + projection);
        }
        if (o.has("rotation") && o.get("rotation").getAsDouble() != 0) {
            LOGGER.warn("[{}] map générée avec une rotation : non prise en charge, les positions seront décalées",
                    ArnisGpsMod.MODID);
        }
        return new GeoMapper(
                o.get("minMcX").getAsDouble(), o.get("maxMcX").getAsDouble(),
                o.get("minMcZ").getAsDouble(), o.get("maxMcZ").getAsDouble(),
                o.get("minGeoLat").getAsDouble(), o.get("maxGeoLat").getAsDouble(),
                o.get("minGeoLon").getAsDouble(), o.get("maxGeoLon").getAsDouble(),
                GpsConfig.OFFSET_X.get(), GpsConfig.OFFSET_Z.get(),
                projection.equals("web_mercator"));
    }
}
