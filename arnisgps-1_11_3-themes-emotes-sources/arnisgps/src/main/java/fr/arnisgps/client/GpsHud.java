package fr.arnisgps.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.arnisgps.geo.GeoMapper;
import fr.arnisgps.geo.GeoMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.util.Locale;

/**
 * Mini-carte façon GPS, en bas à droite : cadre arrondi, carte qui tourne avec le joueur,
 * point bleu + cône de direction, "N" sur le cadre, destination (épingle / flèche de bord),
 * pastilles de coordonnées et de distance.
 */
public final class GpsHud {
    private static final MapView VIEW = new MapView();

    private static final int MARGIN = 8;
    private static final int BEZEL = 4;
    private static final int R_IN = 8;
    private static final int R_OUT = R_IN + BEZEL;
    private static final int C_DEST = 0xFF5A5F;
    private static final int C_NORTH = 0xEF4444;

    private static int lastBx = Integer.MIN_VALUE, lastBz = Integer.MIN_VALUE;
    private static String coordText = "";
    // textes recalculés 4 fois par seconde seulement (pas d'allocation à chaque image)
    private static long lastInfoMs;
    private static String infoSpeed = "0 km/h";
    private static String infoDest;
    // transitions d'apparition
    private static long destSince, turnSince;
    private static boolean hadDest;
    private static fr.arnisgps.geo.RouteData.Step lastStep;

    private GpsHud() {}

    public static void render(ForgeGui gui, GuiGraphics gg, float partialTick, int sw, int sh) {
        Minecraft mc = Minecraft.getInstance();
        if (!ArnisGpsClient.hudVisible || mc.player == null || mc.options.hideGui
                || mc.options.renderDebug || mc.screen instanceof GpsScreen) return;
        GeoMapper m = ArnisGpsClient.mapper();
        if (m == null) return;

        Vec3 p = mc.player.getPosition(partialTick);
        float yaw = mc.player.getViewYRot(partialTick);
        float rot = ArnisGpsClient.rotateMap ? 180f - yaw : 0f; // carte tournée : on regarde toujours vers le haut

        int size = GpsConfig.HUD_SIZE.get();
        int ow = size + 2 * BEZEL;
        int ox = sw - MARGIN - ow, oy = sh - MARGIN - ow; // cadre extérieur
        int mx = ox + BEZEL, my = oy + BEZEL;             // fenêtre de carte

        VIEW.setZoom(DashHud.zoomFor(ArnisGpsClient.hudZoom));
        VIEW.centerLat = m.lat(p.z);
        VIEW.centerLon = m.lon(p.x);
        VIEW.rotation = rot;
        VIEW.setBounds(mx, my, size, size);

        MapStyle style = ArnisGpsClient.style();
        Font font = mc.font;

        // 1) ombre portée douce
        GpsDraw.Batch b = GpsDraw.begin(gg);
        b.color(0x22000000);
        Shapes.roundRect(b, ox - 2, oy - 1, ow + 4, ow + 5, R_OUT + 2);
        b.color(0x30000000);
        Shapes.roundRect(b, ox - 1, oy, ow + 2, ow + 3, R_OUT + 1);
        b.end();

        // 2) carte + surcouches, rognées à la fenêtre carrée (le cadre arrondi masque les coins)
        gg.enableScissor(mx, my, mx + size, my + size);
        gg.fill(mx, my, mx + size, my + size, style.bg);
        VIEW.drawContent(gg, m);
        drawOverlays(gg, mx, my, size, yaw, rot);
        gg.disableScissor();

        // 3) cadre : corps sombre, filet extérieur, filet d'accent intérieur
        b = GpsDraw.begin(gg);
        b.color(Theme.cur().bezel);
        Shapes.ring(b, ox, oy, ow, ow, R_OUT, mx, my, size, size, R_IN);
        b.color(Theme.cur().edge);
        Shapes.ring(b, ox, oy, ow, ow, R_OUT, ox + 1, oy + 1, ow - 2, ow - 2, R_OUT - 1);
        b.color(Theme.cur().accent);
        Shapes.ring(b, mx, my, size, size, R_IN, mx + 1, my + 1, size - 2, size - 2, R_IN - 1);
        b.end();

        // 4) "N" du nord, posé sur le cadre dans la direction du nord
        double t = Math.toRadians(rot);
        double nx = Math.sin(t), ny = -Math.cos(t);
        double ax = Math.abs(nx), ay = Math.abs(ny);
        double half = size / 2.0 + BEZEL / 2.0;
        double k = Math.min(ax, ay) / Math.max(ax, ay);
        double dist = half / Math.max(ax, ay) * (1.0 - 0.07 * k);
        double bx = mx + size / 2.0 + nx * dist, by = my + size / 2.0 + ny * dist;
        GpsDraw.badge(gg, bx, by, 6f, C_NORTH);
        gg.drawString(font, "N", (int) Math.round(bx - font.width("N") / 2.0), (int) Math.round(by - 4), 0xFFFFFFFF, false);

        // 5) attribution des tuiles (obligatoire), discrète, en bas à gauche
        PoseStack ps = gg.pose();
        ps.pushPose();
        ps.translate(mx + 6f, my + size - 8f, 0f);
        ps.scale(0.6f, 0.6f, 1f);
        gg.drawString(font, style.attribution, 0, 0, style.dark ? 0xB0FFFFFF : 0xB0222222, false);
        ps.popPose();

        // pastille de fond de carte (SATELLITE / PLAN), en haut à gauche de la carte
        String tag = style.isSatellite() ? "SATELLITE" : "PLAN";
        int tagW = Math.round(font.width(tag) * 0.65f) + 8;
        GpsDraw.pill(gg, mx + 5, my + 4, tagW, 10, 0x99000000);
        ps.pushPose();
        ps.translate(mx + 9f, my + 6.5f, 0f);
        ps.scale(0.65f, 0.65f, 1f);
        gg.drawString(font, tag, 0, 0, 0xFFFFFFFF, false);
        ps.popPose();

        // 6) pastilles d'information au-dessus du cadre (alignées à droite)
        int bxp = Mth.floor(p.x), bzp = Mth.floor(p.z);
        if (bxp != lastBx || bzp != lastBz) {
            lastBx = bxp;
            lastBz = bzp;
            coordText = String.format(Locale.ROOT, "%.5f, %.5f", m.lat(p.z), m.lon(p.x));
        }
        boolean dest = ArnisGpsClient.hasDestination();
        long now = System.currentTimeMillis();
        if (dest && !hadDest) destSince = now;
        hadDest = dest;
        if (now - lastInfoMs > 250 || dest != (infoDest != null)) {
            lastInfoMs = now;
            infoSpeed = Math.round(ArnisGpsClient.speedMps() * 3.6) + " km/h";
            infoDest = dest ? buildDestText(m, p) : null;
        }
        String destText = dest ? infoDest : null;

        int pillH = 13;
        int right = ox + ow;
        int baseTop = oy - 3;

        // rue + ville, juste au-dessus de la mini-carte
        LocationInfo.Place place = GpsConfig.SHOW_LOCATION.get() ? LocationInfo.INSTANCE.current() : null;
        if (place != null && !place.isEmpty()) {
            String street = place.street(), city = place.city();
            boolean two = !street.isEmpty() && !city.isEmpty();
            int lw = Math.max(font.width(street), font.width(city)) + 16;
            lw = Math.min(lw, Math.max(110, size + 30));
            if (!street.isEmpty() && font.width(street) + 16 > lw) street = font.plainSubstrByWidth(street, lw - 24) + "...";
            if (!city.isEmpty() && font.width(city) + 16 > lw) city = font.plainSubstrByWidth(city, lw - 24) + "...";
            int lh = two ? 24 : 14;
            int ltop = baseTop - lh;
            GpsDraw.Batch lb = GpsDraw.begin(gg);
            lb.color(Theme.cur().pill);
            Shapes.roundRect(lb, right - lw, ltop, lw, lh, 7);
            lb.color(Theme.cur().primary);
            Shapes.roundRect(lb, right - lw + 3, ltop + 3, 2, lh - 6, 1);   // fin liseré d'accent
            lb.end();
            int ty = ltop + (two ? 4 : 3);
            if (!street.isEmpty()) {
                gg.drawString(font, street, right - lw + 9, ty, 0xFFFFFFFF, false);
                ty += 10;
            }
            if (!city.isEmpty()) gg.drawString(font, city, right - lw + 9, ty, Theme.cur().textDim, false);
            baseTop = ltop - 3;
        }
        int py = baseTop - pillH;
        boolean showCoords = GpsConfig.SHOW_COORDS.get(), showSpeed = GpsConfig.SHOW_SPEED_PILL.get();
        int cw = showCoords ? font.width(coordText) + 12 : 0;
        int sw2 = showSpeed ? font.width(infoSpeed) + 12 : 0;
        int gap = showCoords && showSpeed ? 3 : 0;
        int dw = destText == null ? 0 : font.width(destText) + 12;

        if (showCoords) GpsDraw.pill(gg, right - cw, py, cw, pillH, Theme.cur().pill);
        if (showSpeed) GpsDraw.pill(gg, right - cw - gap - sw2, py, sw2, pillH, Theme.cur().pill);
        if (destText != null && GpsConfig.SHOW_DEST_PILL.get()) {
            ps.pushPose();
            ps.translate(slide(destSince, dw + MARGIN), 0f, 0f);
            GpsDraw.pill(gg, right - dw, py - pillH - 3, dw, pillH, Theme.cur().pill);
            gg.drawString(font, destText, right - dw + 6, py - pillH - 3 + 3, 0xFF000000 | 0xFF8A8E, false);
            ps.popPose();
        }
        // prochaine manoeuvre (carte au-dessus des pastilles)
        fr.arnisgps.geo.RouteData.Step step = destText != null ? RouteManager.INSTANCE.nextStep() : null;
        if (step != null) {
            if (!step.equals(lastStep)) {
                lastStep = step;
                turnSince = now;
            }
            ps.pushPose();
            ps.translate(slide(turnSince, 90), 0f, 0f);
            if (GpsConfig.SHOW_MANEUVER.get()) drawTurnCard(gg, font, step, right, py - pillH - 3 - 29);
            ps.popPose();
        }
        if (showCoords) gg.drawString(font, coordText, right - cw + 6, py + 3, Theme.cur().textMain, false);
        if (showSpeed) gg.drawString(font, infoSpeed, right - cw - gap - sw2 + 6, py + 3, Theme.cur().textInfo, false);
    }

    /** Décalage horizontal d'un élément qui glisse depuis la droite. */
    private static float slide(long since, int distance) {
        if (!GpsConfig.ANIMATIONS.get()) return 0f;
        return (float) ((1 - fr.arnisgps.geo.Ease.since(since, System.currentTimeMillis(), 260)) * distance);
    }

    private static String buildDestText(GeoMapper m, Vec3 p) {
        RouteManager rm = RouteManager.INSTANCE;
        if (rm.ready()) {
            String eta = rm.remainingSeconds() > 0 ? " \u00B7 " + GeoMath.formatDuration(rm.remainingSeconds()) : "";
            return Component.translatable("gui.arnisgps.route_distance", GeoMath.formatDistance(rm.remainingMeters())).getString()
                    + eta + " \u00B7 " + ArnisGpsClient.routeMode().label;
        }
        if (rm.status() == RouteManager.Status.LOADING) {
            return Component.translatable("gui.arnisgps.route_loading").getString();
        }
        double straight = GeoMath.haversine(m.lat(p.z), m.lon(p.x), ArnisGpsClient.destLat(), ArnisGpsClient.destLon());
        return Component.translatable("gui.arnisgps.dest_direct", GeoMath.formatDistance(straight)).getString();
    }

    /** Destination (pointillés + épingle ou flèche de bord) puis marqueur du joueur, au centre. */
    private static void drawOverlays(GuiGraphics gg, int mx, int my, int size, float yaw, float rot) {
        double cxp = mx + size / 2.0, cyp = my + size / 2.0;
        if (ArnisGpsClient.hasDestination()) {
            double dx = VIEW.offX(ArnisGpsClient.destLat(), ArnisGpsClient.destLon());
            double dy = VIEW.offY(ArnisGpsClient.destLat(), ArnisGpsClient.destLon());
            double half = size / 2.0;
            double lim = half - 10;
            double d = Math.hypot(dx, dy);
            float ang = (float) Math.toDegrees(Math.atan2(dx, -dy)); // degrés horaires depuis le haut
            boolean inside = Math.abs(dx) <= lim && dy >= -(half - 18) && dy <= lim;
            if (d > 16 && !RouteManager.INSTANCE.ready()) { // sans itinéraire : repère en ligne droite
                GpsDraw.dottedLine(gg, cxp, cyp, ang, inside ? d - 10 : half, 0xCCFFFFFF);
            }
            if (inside) {
                GpsDraw.pin(gg, cxp + dx, cyp + dy, C_DEST);
            } else {
                double s = lim / Math.max(Math.abs(dx), Math.abs(dy));
                GpsDraw.edgeArrow(gg, cxp + dx * s, cyp + dy * s, ang, C_DEST);
            }
        }
        // balises
        double halfV = size / 2.0, limV = halfV - 6;
        for (Waypoints.Waypoint w : Waypoints.INSTANCE.forWorld(ArnisGpsClient.worldKey())) {
            double wx = VIEW.offX(w.lat(), w.lon()), wy = VIEW.offY(w.lat(), w.lon());
            if (Math.abs(wx) <= limV && Math.abs(wy) <= limV) GpsDraw.waypoint(gg, cxp + wx, cyp + wy, w.rgb());
        }
        // autres joueurs (ceux que le client connaît : dans la distance de rendu)
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        GeoMapper gm = ArnisGpsClient.mapper();
        if (level != null && gm != null) {
            for (AbstractClientPlayer o : level.players()) {
                if (o == mc.player) continue;
                double px = VIEW.offX(gm.lat(o.getZ()), gm.lon(o.getX())), py2 = VIEW.offY(gm.lat(o.getZ()), gm.lon(o.getX()));
                if (Math.abs(px) <= limV && Math.abs(py2) <= limV) {
                    GpsDraw.playerDot(gg, cxp + px, cyp + py2, GpsDraw.colorFor(o.getName().getString()));
                }
            }
        }
        GpsDraw.playerMarker(gg, cxp, cyp, yaw, rot);
    }

    /** Carte "prochaine manoeuvre" : flèche, distance, consigne et nom de la rue. */
    static void drawTurnCard(GuiGraphics gg, Font font, fr.arnisgps.geo.RouteData.Step step, int right, int top) {
        double d = RouteManager.INSTANCE.distanceTo(step);
        String dist = GeoMath.formatDistance(d);
        String instr = Component.translatable(step.langKey()).getString();
        String street = step.name() == null ? "" : step.name();
        String line2 = street.isEmpty() ? instr : instr + " \u00B7 " + street;
        if (font.width(line2) > 150) line2 = font.plainSubstrByWidth(line2, 144) + "...";
        int w = Math.max(font.width(dist) + 8, font.width(line2)) + 34;
        int h = 26;
        int x = right - w;
        GpsDraw.Batch b = GpsDraw.begin(gg);
        b.color(Theme.cur().pill);
        Shapes.roundRect(b, x, top, w, h, 8);
        b.color(d < 30 ? Theme.cur().primary : Theme.cur().track);
        Shapes.roundRect(b, x + 3, top + 3, 20, h - 6, 6);
        b.end();
        GpsDraw.turnIcon(gg, x + 13, top + h / 2.0, (float) step.angle(), 0xFFFFFF);
        gg.drawString(font, dist, x + 30, top + 4, 0xFFFFFFFF, false);
        gg.drawString(font, line2, x + 30, top + 14, Theme.cur().textDim, false);
    }
}
