package fr.arnisgps.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import fr.arnisgps.ArnisGpsMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.PriorityBlockingQueue;

/**
 * Tuiles de carte, pensées pour un PC modeste :
 * - AUCUN préchargement : seules les tuiles visibles sont chargées ;
 * - 1 thread de chargement par défaut (config tileThreads) : lecture disque / téléchargement / décodage PNG ou JPEG,
 *   jamais sur le thread de rendu ;
 * - file prioritaire : les tuiles les plus proches du centre de la vue passent en premier ;
 * - les demandes qui ne sont plus visibles (le joueur a bougé) sont abandonnées ;
 * - cache disque 14 jours (le 2e passage au même endroit est quasi instantané) ;
 * - le thread de rendu ne fait que l'envoi GPU : 2 tuiles max par image et 2 ms max.
 */
public final class TileManager {
    public static final TileManager INSTANCE = new TileManager();
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final long DISK_TTL_MS = 14L * 24 * 3600 * 1000;
    private static final long RETRY_MS = 20_000;
    private static final long STALE_MS = 2_000;
    private static final int MAX_PENDING = 24;
    private static final long UPLOAD_BUDGET_NS = 2_000_000L;

    public record Key(int style, int z, int x, int y) {}
    public record Tile(ResourceLocation id, int size, long loadedAt) {}
    private record Job(Key key, double prio, String template, String fallback) implements Comparable<Job> {
        @Override public int compareTo(Job o) { return Double.compare(prio, o.prio); }
    }
    private record Decoded(Key key, NativeImage image) {}

    // thread de rendu uniquement
    private final LinkedHashMap<Key, Tile> textures = new LinkedHashMap<>(256, 0.75f, true);
    private volatile int styleId;
    private volatile String template = "";
    private volatile String fallback;
    private MapStyle lastStyle;
    private String lastCustom;
    private boolean lastRetina;
    private double focusX, focusY;

    // partagé avec les threads de travail
    private final PriorityBlockingQueue<Job> queue = new PriorityBlockingQueue<>();
    private final ConcurrentLinkedQueue<Decoded> ready = new ConcurrentLinkedQueue<>();
    private final Set<Key> pending = ConcurrentHashMap.newKeySet();
    private final Map<Key, Long> lastWanted = new ConcurrentHashMap<>();
    private final Map<Key, Long> failed = new ConcurrentHashMap<>();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private TileManager() {
        int workers = 1;
        try {
            workers = GpsConfig.TILE_THREADS.get();
        } catch (Exception ignored) {
            // config pas encore chargée : 1 thread
        }
        for (int i = 0; i < workers; i++) {
            Thread t = new Thread(this::workerLoop, "arnisgps-tiles-" + i);
            t.setDaemon(true);
            t.start();
        }
    }

    // ------------------------------------------------------------------ thread de rendu

    /** Centre de la vue en coordonnées de tuiles (au zoom courant) : sert à ordonner les demandes. */
    public void setFocus(double tileX, double tileY) { focusX = tileX; focusY = tileY; }

    /** Tuile prête (et la marque utilisée), sinon déclenche son chargement et retourne null. */
    public Tile get(int z, int x, int y) {
        Key k = new Key(styleId, z, x, y);
        Tile t = textures.get(k);
        if (t != null) return t;
        request(k);
        return null;
    }

    /** Tuile déjà en mémoire, sans rien demander (sert au repli sur un zoom inférieur). */
    public Tile peek(int z, int x, int y) {
        return textures.get(new Key(styleId, z, x, y));
    }

    private void request(Key k) {
        long now = System.currentTimeMillis();
        if (pending.contains(k)) { lastWanted.put(k, now); return; }
        if (pending.size() >= MAX_PENDING) return;
        Long f = failed.get(k);
        if (f != null) {
            if (now - f < RETRY_MS) return;
            failed.remove(k);
        }
        if (!pending.add(k)) return;
        lastWanted.put(k, now);
        double dx = k.x() + 0.5 - focusX, dy = k.y() + 0.5 - focusY;
        queue.add(new Job(k, dx * dx + dy * dy, template, fallback));
    }

    /** Relit le style courant ; s'il a changé, vide les textures de l'ancien style. */
    private void refreshStyle() {
        String custom = GpsConfig.CUSTOM_TILE_URL.get();
        MapStyle style = ArnisGpsClient.style();
        boolean retina = GpsConfig.RETINA.get();
        if (style == lastStyle && retina == lastRetina && Objects.equals(custom, lastCustom)) return;
        lastStyle = style;
        lastRetina = retina;
        lastCustom = custom;
        boolean isCustom = custom != null && !custom.isBlank();
        String tpl = isCustom ? custom.trim() : style.url;
        tpl = tpl.replace("{r}", retina ? "@2x" : "").replace("{s}", "a");
        String fb = isCustom ? null : style.fallbackUrl;
        int sid = (tpl + "|" + (fb == null ? "" : fb)).hashCode();
        if (sid != styleId) {
            styleId = sid;
            template = tpl;
            fallback = fb;
            trim(0);
        }
    }

    /** Thread de rendu : envoi GPU des tuiles déjà décodées, dans un budget de temps. */
    public void processReady() {
        refreshStyle();
        TextureManager tm = Minecraft.getInstance().getTextureManager();
        long start = System.nanoTime();
        int n = 0;
        int maxUploads = GpsConfig.UPLOADS_PER_FRAME.get();
        Decoded d;
        while (n < maxUploads && (n == 0 || System.nanoTime() - start < UPLOAD_BUDGET_NS)
                && (d = ready.poll()) != null) {
            Key k = d.key();
            if (k.style() != styleId) { d.image().close(); continue; } // style changé entre-temps
            try {
                int size = d.image().getWidth();
                DynamicTexture tex = new DynamicTexture(d.image()); // la texture possède l'image
                tex.setFilter(true, false);                          // lissage (rotation de la carte)
                GlStateManager._texParameter(3553, 10242, 33071);    // GL_TEXTURE_WRAP_S = CLAMP_TO_EDGE
                GlStateManager._texParameter(3553, 10243, 33071);    // GL_TEXTURE_WRAP_T = CLAMP_TO_EDGE
                ResourceLocation id = new ResourceLocation(ArnisGpsMod.MODID,
                        "tile/" + Integer.toHexString(k.style()) + "/" + k.z() + "/" + k.x() + "/" + k.y());
                tm.register(id, tex);
                textures.put(k, new Tile(id, size, System.currentTimeMillis()));
                n++;
            } catch (Exception e) {
                failed.put(k, System.currentTimeMillis());
            }
        }
        trim(GpsConfig.MAX_TILES.get());
    }

    /** Libère les plus anciennes tuiles au-delà de max. */
    public void trim(int max) {
        if (textures.size() <= max) return;
        TextureManager tm = Minecraft.getInstance().getTextureManager();
        Iterator<Map.Entry<Key, Tile>> it = textures.entrySet().iterator();
        while (textures.size() > max && it.hasNext()) {
            Map.Entry<Key, Tile> e = it.next();
            tm.release(e.getValue().id());
            it.remove();
        }
    }

    public void clear() {
        trim(0);
        queue.clear();
        pending.clear();
        lastWanted.clear();
        Decoded d;
        while ((d = ready.poll()) != null) d.image().close();
    }

    // ------------------------------------------------------------------ threads de travail

    private void workerLoop() {
        while (true) {
            Job j;
            try {
                j = queue.take();
            } catch (InterruptedException e) {
                return;
            }
            Key k = j.key();
            try {
                Long w = lastWanted.get(k);
                if (w == null || System.currentTimeMillis() - w > STALE_MS) continue; // plus visible : on abandonne
                process(j);
            } catch (Throwable t) {
                failed.put(k, System.currentTimeMillis());
            } finally {
                pending.remove(k);
                lastWanted.remove(k);
            }
        }
    }

    private void process(Job j) throws Exception {
        Key k = j.key();
        Path file = cacheDir(k.style()).resolve(k.z() + "/" + k.x() + "/" + k.y() + ".img");
        NativeImage img = null;
        boolean fresh = Files.isRegularFile(file)
                && System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis() < DISK_TTL_MS;
        if (fresh) {
            img = decode(Files.readAllBytes(file));
            if (img == null) Files.deleteIfExists(file); // fichier corrompu
        }
        if (img == null) {
            byte[] net = download(j.template(), k);
            img = decode(net);
            if (img == null && j.fallback() != null) { // serveur principal HS : serveur de secours
                net = download(j.fallback(), k);
                img = decode(net);
            }
            if (img != null) {
                writeCache(file, net); // seulement une fois l'image validée
            } else if (Files.isRegularFile(file)) { // cache périmé > rien
                img = decode(Files.readAllBytes(file));
            }
        }
        if (img == null) {
            failed.put(k, System.currentTimeMillis());
            return;
        }
        ready.add(new Decoded(k, img));
    }

    /** Décode PNG ou JPEG (hors thread de rendu). null si ce n'est pas une image carrée valide. */
    private static NativeImage decode(byte[] data) {
        if (data == null || data.length < 16) return null;
        try {
            NativeImage img = NativeImage.read(new ByteArrayInputStream(data));
            if (img.getWidth() != img.getHeight() || img.getWidth() > 1024) {
                img.close();
                return null;
            }
            return img;
        } catch (Exception e) {
            return null;
        }
    }

    /** Télécharge une tuile (HTTP 200 uniquement) ; null si indisponible. */
    private byte[] download(String tpl, Key k) {
        if (!(tpl.startsWith("http://") || tpl.startsWith("https://"))) return null;
        try {
            String u = tpl.replace("{z}", Integer.toString(k.z()))
                    .replace("{x}", Integer.toString(k.x()))
                    .replace("{y}", Integer.toString(k.y()));
            HttpRequest req = HttpRequest.newBuilder(URI.create(u))
                    .header("User-Agent", "ArnisGPS-ForgeMod/1.3 (client-side Minecraft mod)")
                    .timeout(Duration.ofSeconds(6))
                    .GET().build();
            HttpResponse<byte[]> resp = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() == 200 && resp.body().length > 0) return resp.body();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            LOGGER.debug("[{}] tuile {} indisponible: {}", ArnisGpsMod.MODID, k, e.toString());
        }
        return null;
    }

    private static void writeCache(Path file, byte[] data) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + "." + Thread.currentThread().getId() + ".tmp");
            Files.write(tmp, data);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ignored) {
            // cache disque best-effort
        }
    }

    private static Path cacheDir(int style) {
        return FMLPaths.GAMEDIR.get().resolve("arnisgps_cache").resolve(Integer.toHexString(style));
    }
}
