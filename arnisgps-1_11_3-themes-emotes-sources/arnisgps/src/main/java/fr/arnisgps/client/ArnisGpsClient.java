package fr.arnisgps.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.arnisgps.geo.GeoMapper;
import fr.arnisgps.geo.GeoMath;
import fr.arnisgps.geo.RouteOptions;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.lwjgl.glfw.GLFW;

public final class ArnisGpsClient {
    private static final String CAT = "key.categories.arnisgps";
    public static final KeyMapping OPEN_MAP = new KeyMapping("key.arnisgps.open_map",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, CAT);
    public static final KeyMapping TOGGLE_HUD = new KeyMapping("key.arnisgps.toggle_hud",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, CAT);
    public static final KeyMapping CYCLE_STYLE = new KeyMapping("key.arnisgps.cycle_style",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CAT);
    public static final KeyMapping CYCLE_ROUTE = new KeyMapping("key.arnisgps.cycle_route",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CAT);
    public static final KeyMapping ADD_WAYPOINT = new KeyMapping("key.arnisgps.add_waypoint",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CAT);
    public static final KeyMapping TOGGLE_ROTATE = new KeyMapping("key.arnisgps.toggle_rotate",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CAT);
    public static final KeyMapping TOGGLE_AUTOPILOT = new KeyMapping("key.arnisgps.toggle_autopilot",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CAT);
    public static final KeyMapping RADIO_TOGGLE = new KeyMapping("key.arnisgps.radio_toggle",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_COMMA, CAT);
    public static final KeyMapping RADIO_NEXT = new KeyMapping("key.arnisgps.radio_next",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_PERIOD, CAT);
    public static final KeyMapping RADIO_PREV = new KeyMapping("key.arnisgps.radio_prev",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_SEMICOLON, CAT);
    public static final KeyMapping TRIP_RESET = new KeyMapping("key.arnisgps.trip_reset",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CAT);
    public static final KeyMapping EMOTE_MENU = new KeyMapping("key.arnisgps.emote_menu",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_EQUAL, CAT);
    public static final KeyMapping ZOOM_IN = new KeyMapping("key.arnisgps.zoom_in",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_PAGE_UP, CAT);
    public static final KeyMapping ZOOM_OUT = new KeyMapping("key.arnisgps.zoom_out",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_PAGE_DOWN, CAT);

    public static volatile boolean hudVisible = true;
    public static volatile boolean rotateMap = true;
    public static volatile int hudZoom = 17;

    /** Destination choisie sur la grande carte (NaN = aucune). */
    private static volatile double destLat = Double.NaN, destLon = Double.NaN;
    /** Style choisi en jeu (touche R) ; null = valeur du fichier de config. */
    private static volatile MapStyle styleOverride;
    /** Mode d'itinéraire choisi en jeu (touche G) ; null = config. */
    private static volatile RouteMode routeOverride;

    /** Vitesse lissée du joueur (m/s) et vitesse de croisière (moyenne quand on avance) : sert à l'heure d'arrivée. */
    private static volatile double speed, cruise;
    private static final fr.arnisgps.geo.SpeedTracker TRACK = new fr.arnisgps.geo.SpeedTracker();
    private static double metersPerBlock = 1.0;
    private static long mpbAt;
    private static String worldKeyCache = "default";
    private static long worldKeyAt;

    private static GeoMapper mapper;
    private static boolean loadFailed;
    private static int tickCount;
    private static boolean hudInit;

    private ArnisGpsClient() {}

    public static void init(IEventBus modBus) {
        fr.arnisgps.sky.SkyEffects.init(); // étoiles filantes
        fr.arnisgps.perf.PerfTuner.init(modBus); // FPS / recommandations / heure / optimisation
        fr.arnisgps.pad.GamepadManager.init(modBus); // manette (Switch Pro, Xbox...)
        modBus.addListener(ArnisGpsClient::onKeys);
        modBus.addListener(ArnisGpsClient::onOverlays);
        MinecraftForge.EVENT_BUS.addListener(ArnisGpsClient::onTick);
        MinecraftForge.EVENT_BUS.addListener(ArnisGpsClient::onLogin);
        MinecraftForge.EVENT_BUS.addListener(ArnisGpsClient::onLogout);
        MinecraftForge.EVENT_BUS.addListener(Emotes::onInput); // emotes : accroupi / saut
        MinecraftForge.EVENT_BUS.addListener(AutoPilot::onInput); // pilote auto (voitures Automobility)
    }

    /** Chargement paresseux (le config/monde sont prêts à ce stade). */
    public static GeoMapper mapper() {
        if (mapper == null && !loadFailed) {
            mapper = MetadataLoader.load(Minecraft.getInstance());
            loadFailed = mapper == null;
        }
        if (!hudInit) {
            hudInit = true;
            hudVisible = GpsConfig.HUD_ENABLED.get();
            rotateMap = GpsConfig.HUD_ROTATE.get();
            hudZoom = GpsConfig.HUD_ZOOM.get();
        }
        return mapper;
    }

    public static MapStyle style() {
        MapStyle s = styleOverride;
        return s != null ? s : GpsConfig.MAP_STYLE.get();
    }

    public static RouteMode routeMode() {
        RouteMode r = routeOverride;
        return r != null ? r : GpsConfig.ROUTE_MODE.get();
    }

    public static double speedMps() { return speed; }

    /** Vitesse de croisière (m/s) si le joueur avance, sinon 0 (on retombe alors sur l'estimation à pied du serveur). */
    public static double cruiseMps() { return cruise > 1.5 ? cruise : 0; }

    /** Mètres réels par bloc (1 si la map Arnis est à l'échelle 1:1), déduit de la projection de la carte. */
    public static double metersPerBlock() { return metersPerBlock; }

    private static void updateSpeed(Minecraft mc) {
        long nowNs = System.nanoTime();
        TRACK.add(nowNs, mc.player.getX(), mc.player.getZ());
        GeoMapper m = mapper;
        long nowMs = nowNs / 1_000_000L;
        if (m != null && nowMs - mpbAt > 3000) {
            mpbAt = nowMs;
            double z = mc.player.getZ(), x = mc.player.getX();
            double d = GeoMath.haversine(m.lat(z), m.lon(x), m.lat(z), m.lon(x + 1));
            metersPerBlock = (d > 0.05 && d < 50) ? d : 1.0;
        }
        double target = TRACK.blocksPerSecond(nowNs, 1200) * metersPerBlock; // m/s réels
        if (target <= 0) speed = 0;
        else speed += (target - speed) * 0.35;                              // affichage stable, réaction rapide
        if (speed > 1.5) cruise = cruise <= 0 ? speed : cruise + (speed - cruise) * 0.02;
    }

    /** Identifiant du monde courant (solo : nom du monde, multi : adresse du serveur) pour ranger les balises. */
    public static String worldKey() {
        long now = System.currentTimeMillis();
        if (now - worldKeyAt < 2000) return worldKeyCache;
        worldKeyAt = now;
        String k = "default";
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getSingleplayerServer() != null) k = "sp:" + mc.getSingleplayerServer().getWorldData().getLevelName();
            else if (mc.getCurrentServer() != null) k = "mp:" + mc.getCurrentServer().ip;
        } catch (Throwable ignored) {
            // on garde "default"
        }
        worldKeyCache = k;
        return k;
    }

    // ---- destination

    public static boolean hasDestination() { return !Double.isNaN(destLat); }
    public static double destLat() { return destLat; }
    public static double destLon() { return destLon; }
    public static void setDestination(double lat, double lon) {
        if (lat != destLat || lon != destLon) RouteManager.INSTANCE.clear(); // pas de trajets de l'ancienne destination
        destLat = lat;
        destLon = lon;
        Minecraft mc = Minecraft.getInstance();
        GeoMapper m = mapper();
        if (mc.player != null && m != null) {
            RouteManager.INSTANCE.request(m.lat(mc.player.getZ()), m.lon(mc.player.getX()), lat, lon);
        }
    }

    public static RouteOptions routeOptions() {
        return new RouteOptions(GpsConfig.AVOID_HIGHWAYS.get(), GpsConfig.AVOID_TOLLS.get(), GpsConfig.PREFER_TOWNS.get());
    }

    /** Interrupteur du panneau "Trajets" : mémorise la préférence et recalcule. */
    public static void toggleRouteOption(ForgeConfigSpec.BooleanValue option) {
        option.set(!option.get());
        option.save();
        if (hasDestination()) setDestination(destLat, destLon);
    }

    public static void nextRouteMode() { cycleRoute(Minecraft.getInstance()); }

    public static void clearDestination() {
        destLat = Double.NaN;
        destLon = Double.NaN;
        RouteManager.INSTANCE.clear();
    }

    // ---- évènements

    private static void onKeys(RegisterKeyMappingsEvent e) {
        e.register(OPEN_MAP);
        e.register(TOGGLE_HUD);
        e.register(CYCLE_STYLE);
        e.register(CYCLE_ROUTE);
        e.register(ADD_WAYPOINT);
        e.register(TOGGLE_AUTOPILOT);
        e.register(TOGGLE_ROTATE);
        e.register(RADIO_TOGGLE);
        e.register(RADIO_NEXT);
        e.register(RADIO_PREV);
        e.register(TRIP_RESET);
        e.register(EMOTE_MENU);
        e.register(ZOOM_IN);
        e.register(ZOOM_OUT);
    }

    private static void onOverlays(RegisterGuiOverlaysEvent e) {
        e.registerAboveAll("minimap", GpsHud::render);
        e.registerAboveAll("autopilot", AutoPilotHud::render);
        e.registerAboveAll("dashboard", DashHud::render);
    }

    private static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) updateSpeed(mc);
        while (OPEN_MAP.consumeClick()) {
            if (mc.player != null && mc.screen == null) mc.setScreen(new GpsScreen());
        }
        while (TOGGLE_HUD.consumeClick()) hudVisible = !hudVisible;
        while (TOGGLE_ROTATE.consumeClick()) rotateMap = !rotateMap;
        while (TOGGLE_AUTOPILOT.consumeClick()) AutoPilot.toggle(mc, net.minecraft.client.gui.screens.Screen.hasControlDown());
        AutoPilot.clientTick(mc);
        while (RADIO_TOGGLE.consumeClick()) Radio.toggle(mc);
        while (RADIO_NEXT.consumeClick()) Radio.next(mc, 1);
        while (RADIO_PREV.consumeClick()) Radio.next(mc, -1);
        while (TRIP_RESET.consumeClick()) DashHud.resetTrip();
        DashHud.tick(mc);
        while (EMOTE_MENU.consumeClick()) {
            if (mc.player != null && mc.screen == null && GpsConfig.EMOTES_ENABLED.get()) mc.setScreen(new EmoteScreen());
        }
        Emotes.clientTick(mc);
        Radio.tick(mc);
        while (ZOOM_IN.consumeClick()) hudZoom = Mth.clamp(hudZoom + 1, 12, 19);
        while (ZOOM_OUT.consumeClick()) hudZoom = Mth.clamp(hudZoom - 1, 12, 19);
        while (CYCLE_STYLE.consumeClick()) cycleStyle(mc);
        while (CYCLE_ROUTE.consumeClick()) cycleRoute(mc);
        while (ADD_WAYPOINT.consumeClick()) {
            GeoMapper wm = mapper();
            if (wm != null && mc.player != null && mc.screen == null) {
                mc.setScreen(new WaypointScreen(null, wm.lat(mc.player.getZ()), wm.lon(mc.player.getX())));
            }
        }
        if (mc.player != null && tickCount % 10 == 0) {
            GeoMapper lm = mapper;
            if (lm != null) LocationInfo.INSTANCE.update(lm.lat(mc.player.getZ()), lm.lon(mc.player.getX()));
        }
        tickCount++;

        // itinéraire : progression / recalcul, puis arrivée à destination
        if (hasDestination() && mc.player != null) {
            GeoMapper m = mapper();
            if (m != null) {
                if (tickCount % 5 == 0) {
                    RouteManager.INSTANCE.update(m.lat(mc.player.getZ()), m.lon(mc.player.getX()));
                }
                double d = GeoMath.haversine(m.lat(mc.player.getZ()), m.lon(mc.player.getX()), destLat, destLon);
                if (d < 6.0) {
                    clearDestination();
                    mc.player.displayClientMessage(Component.translatable("gui.arnisgps.arrived"), true);
                }
            }
        }
    }

    private static void cycleStyle(Minecraft mc) { applyStyle(mc, style().next()); }

    /** Bouton "Satellite / Plan" de la grande carte. */
    public static void toggleSatellite(Minecraft mc) { applyStyle(mc, style().toggleSatellite()); }

    public static void applyStyle(Minecraft mc, MapStyle next) {
        styleOverride = next;
        try {
            GpsConfig.MAP_STYLE.set(next); // mémorisé pour le prochain lancement
            GpsConfig.MAP_STYLE.save();
        } catch (Exception ignored) {
            // pas grave : le style reste actif pour cette session
        }
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.translatable("gui.arnisgps.style", next.label), true);
        }
    }

    private static void cycleRoute(Minecraft mc) {
        RouteMode cur = routeMode();
        RouteMode[] v = RouteMode.values();
        RouteMode next = v[(cur.ordinal() + 1) % v.length];
        routeOverride = next;
        try {
            GpsConfig.ROUTE_MODE.set(next);
            GpsConfig.ROUTE_MODE.save();
        } catch (Exception ignored) {
            // pas grave : actif pour cette session
        }
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.translatable("gui.arnisgps.route_mode", next.label), true);
            if (hasDestination()) setDestination(destLat, destLon); // recalcul avec le nouveau mode
        }
    }

    private static void onLogin(ClientPlayerNetworkEvent.LoggingIn e) {
        mapper = null;
        loadFailed = false;
        LocationInfo.INSTANCE.clear();
        TRACK.reset();
        DashHud.resetTrip();
    }

    private static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        mapper = null;
        TRACK.reset();
        speed = 0;
        Radio.stop(Minecraft.getInstance());
        Emotes.stop(Minecraft.getInstance());
        AutoPilot.reset();
        clearDestination();
        TileManager.INSTANCE.clear();
    }
}
