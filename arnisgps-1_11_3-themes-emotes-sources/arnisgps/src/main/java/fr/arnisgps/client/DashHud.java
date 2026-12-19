package fr.arnisgps.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.arnisgps.geo.GeoMath;
import fr.arnisgps.geo.RouteData;
import fr.arnisgps.perf.TimeZones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.time.Instant;
import java.util.Locale;

/**
 * Tableau de bord de voiture, en bas au centre (au-dessus des barres de vie) quand on est dans un véhicule :
 * compteur de vitesse en km/h avec jauge, panneau de limite de vitesse, cap (boussole), altitude, heure,
 * compteur journalier, autoradio, et prochaine manoeuvre du GPS.
 */
public final class DashHud {
    private static final int C_OFF = 0x40FFFFFF;
    private static final int BASE_W = 190, H = 60, NAV_W = 46, GAUGE_N = 28;

    private static double tripMeters;
    private static int zoomOffset;
    // textes recalculés 4 fois par seconde
    private static long lastMs;
    private static String l1 = "", l2 = "", l3 = "", l4 = "";

    private DashHud() {}

    public static void resetTrip() { tripMeters = 0; }

    /** Compteur journalier : distance parcourue en véhicule (un tick = 0,05 s). */
    public static void tick(Minecraft mc) {
        if (mc.player != null && mc.player.getVehicle() != null) {
            tripMeters += ArnisGpsClient.speedMps() * 0.05;
        }
    }

    /** Zoom de la mini-carte : un cran de moins à vive allure (on voit plus loin), avec hystérésis. */
    public static int zoomFor(int base) {
        Minecraft mc = Minecraft.getInstance();
        if (!GpsConfig.AUTO_ZOOM.get() || mc.player == null || mc.player.getVehicle() == null) {
            zoomOffset = 0;
            return base;
        }
        double kmh = ArnisGpsClient.speedMps() * 3.6;
        if (kmh > 80) zoomOffset = -1;
        else if (kmh < 65) zoomOffset = 0;
        return Mth.clamp(base + zoomOffset, 12, 19);
    }

    private static void refresh(Minecraft mc, Font font, long now, boolean nav) {
        lastMs = now;
        Entity v = mc.player.getVehicle();
        float yaw = v != null ? v.getYRot() : mc.player.getYRot();
        double deg = ((yaw + 180.0) % 360.0 + 360.0) % 360.0;   // 0 = nord, sens horaire
        String[] dirs = Component.translatable("gui.arnisgps.dash.dirs").getString().split(",");
        String dir = dirs.length == 8 ? dirs[(int) Math.round(deg / 45.0) % 8] : "";
        l1 = dir + " " + Math.round(deg) + "\u00B0 \u00B7 Alt " + Mth.floor(mc.player.getY());
        String clock = TimeZones.time(GpsConfig.TIME_ZONE.get(), Instant.now());
        l2 = clock + " \u00B7 " + Component.translatable("gui.arnisgps.dash.trip").getString() + " "
                + String.format(Locale.ROOT, "%.1f km", tripMeters / 1000.0);
        String radio = Radio.line();
        l3 = radio != null ? radio : Component.translatable("gui.arnisgps.dash.radio_off").getString();
        RouteManager rm = RouteManager.INSTANCE;
        if (nav) {
            String eta = rm.remainingSeconds() > 0 ? " \u00B7 " + GeoMath.formatDuration(rm.remainingSeconds()) : "";
            l4 = GeoMath.formatDistance(rm.remainingMeters()) + eta;
        } else {
            l4 = "";
        }
    }

    public static void render(ForgeGui gui, GuiGraphics gg, float partialTick, int sw, int sh) {
        Minecraft mc = Minecraft.getInstance();
        if (!GpsConfig.DASH_ENABLED.get() || mc.player == null || mc.options.hideGui || mc.options.renderDebug) return;
        boolean inCar = mc.player.getVehicle() != null;
        if (!inCar && !GpsConfig.DASH_ON_FOOT.get()) return;
        Font font = mc.font;

        double kmh = ArnisGpsClient.speedMps() * 3.6;
        int limit = GpsConfig.SPEED_LIMIT_KMH.get();
        boolean over = limit > 0 && kmh > limit + 2;

        RouteManager rm = RouteManager.INSTANCE;
        RouteData.Step step = (ArnisGpsClient.hasDestination() && rm.ready()) ? rm.nextStep() : null;
        boolean nav = step != null;

        long now = System.currentTimeMillis();
        if (now - lastMs > 250) refresh(mc, font, now, nav);

        int w = BASE_W + (nav ? NAV_W : 0);
        int x = (sw - w) / 2, y = sh - 56 - H;
        int cx = x + 33, cy = y + 31;
        double max = Math.max(120.0, limit > 0 ? limit * 1.5 : 0.0);
        double frac = Mth.clamp(kmh / max, 0.0, 1.0);

        // 1) fond, jauge, panneau de limite, encart de navigation
        GpsDraw.Batch b = GpsDraw.begin(gg);
        b.color(0x33000000);
        Shapes.roundRect(b, x - 1, y + 1, w + 2, H + 2, 11);
        b.color(Theme.cur().panel);
        Shapes.roundRect(b, x, y, w, H, 10);
        b.color(Theme.cur().edge);
        Shapes.ring(b, x, y, w, H, 10, x + 1, y + 1, w - 2, H - 2, 9);
        for (int i = 0; i < GAUGE_N; i++) {
            double t = (i + 0.5) / GAUGE_N;
            double a = Math.toRadians(-120.0 + 240.0 * t);
            float sn = (float) Math.sin(a), cs = (float) Math.cos(a);
            int col;
            if (t > frac) col = C_OFF;
            else if (limit > 0 ? t * max > limit : t > 0.8) col = Theme.cur().red;
            else if (limit <= 0 && t > 0.62) col = Theme.cur().amber;
            else col = Theme.cur().primary;
            b.line(cx + sn * 20f, cy - cs * 20f, cx + sn * 26f, cy - cs * 26f, 1.3f, col);
        }
        int signX = x + BASE_W - 17, signY = y + 17;
        if (limit > 0) {
            boolean blink = over && (now / 350) % 2 == 0;
            b.disc(signX, signY, 11f, blink ? 0xFF8A1C1C : 0xFFE53935);
            b.disc(signX, signY, 8f, 0xFFFFFFFF);
        }
        int nx = x + BASE_W + 2;
        if (nav) {
            double d = rm.distanceTo(step);
            b.color(d < 60 ? Theme.cur().primary : Theme.cur().track);
            Shapes.roundRect(b, nx, y + 6, NAV_W - 8, 30, 7);
        }
        b.end();

        // 2) vitesse au centre de la jauge
        PoseStack ps = gg.pose();
        String sp = Long.toString(Math.round(kmh));
        ps.pushPose();
        ps.translate(cx, cy - 7f, 0f);
        ps.scale(1.8f, 1.8f, 1f);
        gg.drawString(font, sp, -font.width(sp) / 2, 0, over ? Theme.cur().red : 0xFFFFFFFF, false);
        ps.popPose();
        ps.pushPose();
        ps.translate(cx, cy + 9f, 0f);
        ps.scale(0.7f, 0.7f, 1f);
        gg.drawString(font, "km/h", -font.width("km/h") / 2, 0, over ? Theme.cur().red : Theme.cur().textDim, false);
        ps.popPose();

        // 3) numéro du panneau de limite
        if (limit > 0) {
            String ls = Integer.toString(limit);
            ps.pushPose();
            ps.translate(signX, signY - 3f, 0f);
            ps.scale(0.8f, 0.8f, 1f);
            gg.drawString(font, ls, -font.width(ls) / 2, 0, 0xFF111111, false);
            ps.popPose();
        }

        // 4) lignes de texte : cap, heure + compteur journalier, radio, arrivée
        int tx = x + 68;
        int maxTop = BASE_W - 68 - (limit > 0 ? 34 : 8);
        int maxLow = BASE_W - 68 - 8;
        gg.drawString(font, fit(font, l1, maxTop), tx, y + 7, Theme.cur().textMain, false);
        gg.drawString(font, fit(font, l2, maxTop), tx, y + 18, Theme.cur().textDim, false);
        gg.drawString(font, fit(font, l3, maxLow), tx, y + 29, Radio.isOn() ? Theme.cur().radioOn : 0xFF6B7A95, false);
        if (nav) gg.drawString(font, fit(font, l4, maxLow), tx, y + 41, Theme.cur().textInfo, false);

        // 5) prochaine manoeuvre
        if (nav) {
            GpsDraw.turnIcon(gg, nx + (NAV_W - 8) / 2.0, y + 21, (float) step.angle(), 0xFFFFFF);
            String dist = GeoMath.formatDistance(rm.distanceTo(step));
            ps.pushPose();
            ps.translate(nx + (NAV_W - 8) / 2f, y + 41f, 0f);
            ps.scale(0.85f, 0.85f, 1f);
            gg.drawString(font, dist, -font.width(dist) / 2, 0, 0xFFFFFFFF, false);
            ps.popPose();
        }
    }

    private static String fit(Font font, String s, int maxW) {
        if (font.width(s) <= maxW) return s;
        return font.plainSubstrByWidth(s, Math.max(0, maxW - 8)) + "...";
    }
}
