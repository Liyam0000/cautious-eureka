package fr.arnisgps.perf;

import com.mojang.blaze3d.platform.InputConstants;
import fr.arnisgps.client.GpsConfig;
import fr.arnisgps.client.GpsDraw;
import fr.arnisgps.client.Shapes;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import org.lwjgl.glfw.GLFW;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Module performance : FPS / recommandations / heure en haut à droite, distance de rendu automatique
 * (garde ~30 FPS en réglant la distance entre MIN et MAX chunks) et profil d'optimisation en une touche.
 * Uniquement des réglages officiels du jeu (aucun mixin) : compatible avec Embeddium, Oculus, DH, etc.
 */
public final class PerfTuner {
    private static final String CAT = "key.categories.arnisgps";
    public static final KeyMapping TOGGLE_PERF = new KeyMapping("key.arnisgps.toggle_perf",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F9, CAT);
    public static final KeyMapping CYCLE_TZ = new KeyMapping("key.arnisgps.cycle_timezone",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F10, CAT);
    public static final KeyMapping APPLY_PROFILE = new KeyMapping("key.arnisgps.apply_profile",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, CAT);
    public static final KeyMapping TOGGLE_AUTO = new KeyMapping("key.arnisgps.toggle_auto_rd",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F7, CAT);

    private static final FrameStats STATS = new FrameStats(3000);
    private static long lastFrameNs;

    private static boolean init;
    private static boolean perfVisible = true, autoRd = true;
    private static String zone = TimeZones.DEFAULT;

    private static int ticks, sinceLogin;
    private static long lastChangeMs, noUpUntilMs;
    private static int upSeconds;
    private static final double[] MEM = new double[30];
    private static int memIdx, memCount;
    private static boolean dhLoaded;
    private static int modCount;

    // cache de l'overlay (recalculé 2 fois par seconde)
    private static long cacheAt;
    private static double avg, low;
    private static List<Recommender.Tip> tips = List.of();

    private PerfTuner() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(PerfTuner::onKeys);
        modBus.addListener(PerfTuner::onOverlays);
        MinecraftForge.EVENT_BUS.addListener(PerfTuner::onTick);
        MinecraftForge.EVENT_BUS.addListener(PerfTuner::onRender);
        MinecraftForge.EVENT_BUS.addListener(PerfTuner::onLogin);
    }

    private static void ensureInit() {
        if (init) return;
        init = true;
        perfVisible = GpsConfig.PERF_HUD.get();
        autoRd = GpsConfig.AUTO_RENDER_DISTANCE.get();
        zone = GpsConfig.TIME_ZONE.get();
        try {
            dhLoaded = ModList.get().isLoaded("distanthorizons");
            modCount = ModList.get().size();
        } catch (Throwable ignored) {
            // sans importance : seulement pour les conseils
        }
    }

    private static void onKeys(RegisterKeyMappingsEvent e) {
        e.register(TOGGLE_PERF);
        e.register(CYCLE_TZ);
        e.register(APPLY_PROFILE);
        e.register(TOGGLE_AUTO);
    }

    private static void onOverlays(RegisterGuiOverlaysEvent e) {
        e.registerAboveAll("perf", PerfTuner::renderHud);
    }

    private static void onLogin(ClientPlayerNetworkEvent.LoggingIn e) {
        sinceLogin = 0;
        upSeconds = 0;
    }

    /** Une mesure par image affichée (les arrêts > 1,5 s : chargement, alt-tab… sont ignorés). */
    private static void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        long now = System.nanoTime();
        if (lastFrameNs != 0) {
            long dt = now - lastFrameNs;
            if (dt > 0 && dt < 1_500_000_000L) STATS.add(dt);
        }
        lastFrameNs = now;
    }

    private static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        ensureInit();
        Minecraft mc = Minecraft.getInstance();
        sinceLogin++;
        while (TOGGLE_PERF.consumeClick()) {
            perfVisible = !perfVisible;
            persist(() -> { GpsConfig.PERF_HUD.set(perfVisible); GpsConfig.PERF_HUD.save(); });
        }
        while (CYCLE_TZ.consumeClick()) {
            zone = TimeZones.next(zone);
            persist(() -> { GpsConfig.TIME_ZONE.set(zone); GpsConfig.TIME_ZONE.save(); });
            toast(mc, Component.translatable("gui.arnisgps.timezone", TimeZones.label(zone)));
        }
        while (TOGGLE_AUTO.consumeClick()) {
            autoRd = !autoRd;
            upSeconds = 0;
            persist(() -> { GpsConfig.AUTO_RENDER_DISTANCE.set(autoRd); GpsConfig.AUTO_RENDER_DISTANCE.save(); });
            toast(mc, Component.translatable(autoRd ? "gui.arnisgps.auto_rd_on" : "gui.arnisgps.auto_rd_off"));
        }
        while (APPLY_PROFILE.consumeClick()) applyProfile(mc);

        if (++ticks % 20 == 0) {
            sampleMemory();
            tune(mc);
        }
    }

    private static void persist(Runnable r) {
        try {
            r.run();
        } catch (Exception ignored) {
            // le réglage reste actif pour cette session
        }
    }

    private static void toast(Minecraft mc, Component c) {
        if (mc.player != null) mc.player.displayClientMessage(c, true);
    }

    // ------------------------------------------------------------------ distance de rendu automatique

    private static void sampleMemory() {
        Runtime r = Runtime.getRuntime();
        double used = (r.totalMemory() - r.freeMemory()) / (double) r.maxMemory();
        MEM[memIdx] = used;
        memIdx = (memIdx + 1) % MEM.length;
        if (memCount < MEM.length) memCount++;
    }

    /** Plus bas niveau d'occupation de la mémoire sur 30 s ~ ce qui reste après nettoyage (vraie pression mémoire). */
    private static double memoryFloor() {
        if (memCount < 10) return 0;
        double min = 1;
        for (int i = 0; i < memCount; i++) min = Math.min(min, MEM[i]);
        return min;
    }

    private static void tune(Minecraft mc) {
        if (!autoRd || mc.player == null || mc.level == null || mc.isPaused() || !mc.isWindowActive()
                || mc.screen != null || sinceLogin < 400) { // 20 s de répit après l'arrivée : les chunks se chargent
            upSeconds = 0;
            return;
        }
        int target = GpsConfig.TARGET_FPS.get();
        int fl = mc.options.framerateLimit().get();
        if (fl < 260 && fl < target + 5) return;       // limiteur de FPS sous la cible : mesure faussée
        if (STATS.framesIn(5000) < 60) return;
        double a = STATS.avgFps(5000);
        int rd = mc.options.renderDistance().get();
        int min = GpsConfig.MIN_RENDER_DISTANCE.get();
        int max = Math.max(min, GpsConfig.MAX_RENDER_DISTANCE.get());
        long now = System.currentTimeMillis();

        if (rd > max) {
            setRenderDistance(mc, max, now);
        } else if (a < target - 3) {
            upSeconds = 0;
            if (rd > min && now - lastChangeMs > 8_000) {
                int step = a < target * 0.6 ? 2 : 1;
                setRenderDistance(mc, Math.max(min, rd - step), now);
                noUpUntilMs = now + 60_000; // pas de yo-yo : on attend une minute avant de remonter
            }
        } else if (a > target + 18 && rd < max) {
            if (++upSeconds >= 20 && now > noUpUntilMs && now - lastChangeMs > 8_000) {
                setRenderDistance(mc, rd + 1, now);
                upSeconds = 0;
            }
        } else {
            upSeconds = 0;
        }
    }

    private static void setRenderDistance(Minecraft mc, int rd, long now) {
        mc.options.renderDistance().set(rd);
        lastChangeMs = now;
        toast(mc, Component.translatable("gui.arnisgps.auto_rd", rd));
    }

    // ------------------------------------------------------------------ profil d'optimisation (touche J)

    private static void applyProfile(Minecraft mc) {
        Options o = mc.options;
        o.graphicsMode().set(GraphicsStatus.FAST);
        o.cloudStatus().set(CloudStatus.OFF);
        o.particles().set(ParticleStatus.MINIMAL);
        o.biomeBlendRadius().set(1);
        o.mipmapLevels().set(1);
        o.entityDistanceScaling().set(0.75);
        o.entityShadows().set(false);
        o.simulationDistance().set(Math.min(o.simulationDistance().get(), Runtime.getRuntime().availableProcessors() <= 2 ? 5 : 8));
        if (Runtime.getRuntime().availableProcessors() <= 2) { // petit processeur : distance de rendu plafonnée
            o.renderDistance().set(Math.min(o.renderDistance().get(), 8));
        }
        o.save();
        toast(mc, Component.translatable("gui.arnisgps.profile_applied"));
    }

    // ------------------------------------------------------------------ overlay en haut à droite

    private static void refresh(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now - cacheAt < 500) return;
        cacheAt = now;
        avg = STATS.framesIn(5000) >= 20 ? STATS.avgFps(5000) : 0;
        low = STATS.framesIn(10000) >= 60 ? STATS.lowFps(10000) : 0;
        Runtime r = Runtime.getRuntime();
        tips = Recommender.tips(new Recommender.Input(avg, low,
                mc.options.renderDistance().get(), mc.getSingleplayerServer() != null ? mc.options.simulationDistance().get() : 0,
                GpsConfig.MAX_RENDER_DISTANCE.get(), autoRd, r.maxMemory() / (1024 * 1024), memoryFloor(),
                dhLoaded, modCount, GpsConfig.TARGET_FPS.get(), Runtime.getRuntime().availableProcessors()));
    }

    public static void renderHud(ForgeGui gui, GuiGraphics gg, float partialTick, int sw, int sh) {
        Minecraft mc = Minecraft.getInstance();
        ensureInit();
        if (!perfVisible || mc.options.hideGui || mc.options.renderDebug) return;
        refresh(mc);
        Font font = mc.font;
        int target = GpsConfig.TARGET_FPS.get();

        String fps = avg > 0
                ? String.format(Locale.ROOT, "%d FPS", Math.round(avg)) + (low > 0 ? String.format(Locale.ROOT, "  \u00B7  bas %d", Math.round(low)) : "")
                : "-- FPS";
        int fpsColor = avg <= 0 ? 0xFFCBD5E1 : avg >= target + 10 ? 0xFF4ADE80 : avg >= target ? 0xFFFACC15 : 0xFFF87171;
        String dist = Component.translatable("gui.arnisgps.perf_dist", mc.options.renderDistance().get(),
                GpsConfig.MAX_RENDER_DISTANCE.get(),
                mc.getSingleplayerServer() != null ? Integer.toString(mc.options.simulationDistance().get()) : "--",
                Component.translatable(autoRd ? "gui.arnisgps.auto" : "gui.arnisgps.manual").getString()).getString();
        String time = GpsConfig.SHOW_TIME.get()
                ? TimeZones.label(zone) + "  " + TimeZones.time(zone, Instant.now()) : null;

        Recommender.Tip tip = tips.get((int) ((System.currentTimeMillis() / 7000) % tips.size()));
        boolean ok = tip.key().endsWith(".ok") || tip.key().endsWith(".measuring");
        List<FormattedCharSequence> tipLines = font.split(Component.translatable(tip.key(), tip.args()), 176);
        int nTip = Math.min(2, tipLines.size());

        int w = Math.max(font.width(fps), Math.max(font.width(dist), time == null ? 0 : font.width(time)));
        for (int i = 0; i < nTip; i++) w = Math.max(w, font.width(tipLines.get(i)));
        w += 14;
        int lines = 2 + (time != null ? 1 : 0) + nTip;
        int h = lines * 10 + 8;
        int x = GpsConfig.PERF_HUD_LEFT.get() ? 6 : sw - w - 6, y = GpsConfig.PERF_HUD_Y.get();

        GpsDraw.Batch b = GpsDraw.begin(gg);
        b.color(0xCC0F1420);
        Shapes.roundRect(b, x, y, w, h, 7);
        b.color(0xFF2C3855);
        Shapes.ring(b, x, y, w, h, 7, x + 1, y + 1, w - 2, h - 2, 6);
        b.end();

        int ty = y + 5;
        gg.drawString(font, fps, x + 7, ty, fpsColor, false);
        ty += 10;
        gg.drawString(font, dist, x + 7, ty, 0xFFCBD5E1, false);
        ty += 10;
        if (time != null) {
            gg.drawString(font, time, x + 7, ty, 0xFF7FB2FF, false);
            ty += 10;
        }
        for (int i = 0; i < nTip; i++) {
            gg.drawString(font, tipLines.get(i), x + 7, ty, ok ? 0xFF86EFAC : 0xFFFDE68A, false);
            ty += 10;
        }
    }
}
