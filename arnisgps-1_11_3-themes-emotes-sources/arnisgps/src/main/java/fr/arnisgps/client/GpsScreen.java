package fr.arnisgps.client;

import fr.arnisgps.geo.Ease;
import fr.arnisgps.geo.GeoMapper;
import fr.arnisgps.geo.GeoMath;
import fr.arnisgps.geo.RouteData;
import fr.arnisgps.geo.RoutePicker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * Grande carte interactive : glisser = déplacer, molette = zoom, clic droit = copier les coordonnées,
 * Maj + clic droit = destination. Interface dessinée sur mesure (cartes et boutons arrondis, bascule Satellite / Plan).
 */
public class GpsScreen extends Screen {
    private static final int M = 8; // marge

    private record Btn(int x, int y, int w, int h, String label, Runnable action, BooleanSupplier visible) {
        boolean hit(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    private static int lastZoom = 16;
    private final MapView view = new MapView();
    private final List<Btn> btns = new ArrayList<>();
    private EditBox searchBox;
    private boolean follow = true;
    private boolean pressedOnUi;
    private int segX, segY, segW, segH;
    private int rightControlsW;
    private Component toast;
    private long toastUntil;
    private long lastInfoMs;
    private String routeInfo = "";

    // menu contextuel (clic droit) et suggestions d'adresses
    private record MenuItem(String label, Runnable action) {}
    private record Sug(String label, double lat, double lon, boolean recent) {}
    private List<MenuItem> menu = List.of();
    private int menuX, menuY, menuW;
    private static final int MENU_ITEM_H = 16;
    private List<Sug> searchResults = List.of();
    private List<Sug> defaultSugs = List.of();
    private long defaultSugsAt;

    // transitions
    private static final int PANEL_W = 176;
    private final long openedAt = System.currentTimeMillis();
    private long menuAt, toastAt, panelSince, sugAt, glideStart;
    private double glideLat, glideLon;
    private float segPos = -1;
    private final float[] switchPos = {-1, -1, -1};

    // panneau "Trajets" : zones cliquables reconstruites à chaque image
    private final List<Btn> routeBtns = new ArrayList<>();
    private int panelX, panelY, panelH;
    private double pressX, pressY;
    private boolean mapPress;
    private RouteData[] labelled = new RouteData[0];
    private RouteData labelledSelected;
    private double[][] labelPts = new double[0][];

    public GpsScreen() {
        super(Component.translatable("screen.arnisgps.title"));
        view.zoom = lastZoom;
        view.showAlternatives = true;
    }

    private static String tr(String key) { return Component.translatable(key).getString(); }

    @Override
    protected void init() {
        btns.clear();
        int goW = 28;
        searchBox = new EditBox(font, width - M - goW - 4 - 190, M, 190, 20, Component.translatable("gui.arnisgps.search"));
        searchBox.setHint(Component.translatable("gui.arnisgps.search_hint"));
        searchBox.setMaxLength(100);
        searchBox.setResponder(txt -> searchResults = List.of());
        addRenderableWidget(searchBox);
        btns.add(new Btn(width - M - goW, M, goW, 20, tr("button.arnisgps.go"), this::doSearch, () -> true));

        int rowY = height - M - 22;
        int recW = 86, clrW = 92;
        btns.add(new Btn(width - M - recW, rowY, recW, 22, tr("button.arnisgps.recenter"), this::recenter, () -> true));
        btns.add(new Btn(width - M - recW - 6 - clrW, rowY, clrW, 22, tr("button.arnisgps.clear_dest"),
                ArnisGpsClient::clearDestination, ArnisGpsClient::hasDestination));
        rightControlsW = recW + 6 + clrW + M;

        segW = 156;
        segH = 22;
        segX = width - M - segW;
        segY = rowY - 8 - segH;

        int zy = segY - 8 - 24;
        btns.add(new Btn(width - M - 24, zy, 24, 24, "-", () -> zoomBy(-1, width / 2.0, height / 2.0), () -> true));
        btns.add(new Btn(width - M - 24, zy - 4 - 24, 24, 24, "+", () -> zoomBy(1, width / 2.0, height / 2.0), () -> true));
    }

    private void doSearch() {
        GeoMapper m = ArnisGpsClient.mapper();
        if (m != null) GeoSearch.INSTANCE.search(searchBox.getValue(), m);
    }

    /** Avancement 0..1 d'une transition (1 immédiatement si les transitions sont désactivées). */
    private static double anim(long since, int ms) {
        return GpsConfig.ANIMATIONS.get() ? Ease.since(since, System.currentTimeMillis(), ms) : 1;
    }

    private static float approach(float current, float target) {
        if (current < 0 || !GpsConfig.ANIMATIONS.get()) return target;
        return current + (target - current) * 0.3f;
    }

    private void recenter() {
        if (follow) return;
        follow = true;
        glideLat = view.centerLat;
        glideLon = view.centerLon;
        glideStart = System.currentTimeMillis();
    }

    private static void push(GuiGraphics gg, double dx, double dy) {
        gg.pose().pushPose();
        gg.pose().translate((float) dx, (float) dy, 0f);
    }

    private static void pop(GuiGraphics gg) { gg.pose().popPose(); }

    private void showToast(Component c) {
        if (toast == null || System.currentTimeMillis() >= toastUntil) toastAt = System.currentTimeMillis();
        toast = c;
        toastUntil = System.currentTimeMillis() + 3000;
    }

    private void zoomBy(int d, double mx, double my) {
        if (follow) { mx = width / 2.0; my = height / 2.0; }
        view.zoomAt(view.zoom + d, mx, my);
        lastZoom = view.zoom;
    }

    private static String f(double v) { return String.format(Locale.ROOT, "%.6f", v); }

    private String clip(String s, int w) {
        if (font.width(s) <= w) return s;
        return font.plainSubstrByWidth(s, Math.max(0, w - 8)) + "...";
    }

    private static void card(GuiGraphics gg, int x, int y, int w, int h, int r, int argb) {
        GpsDraw.Batch b = GpsDraw.begin(gg);
        b.color(argb);
        Shapes.roundRect(b, x, y, w, h, r);
        b.end();
    }

    @Override
    public void render(GuiGraphics gg, int mx, int my, float pt) {
        LocalPlayer p = minecraft.player;
        GeoMapper m = ArnisGpsClient.mapper();
        if (p == null || m == null) { super.render(gg, mx, my, pt); return; }

        Vec3 pos = p.getPosition(pt);
        double plat = m.lat(pos.z), plon = m.lon(pos.x);
        if (follow) {
            double g = anim(glideStart, 350); // recentrage en douceur
            view.centerLat = glideLat + (plat - glideLat) * g;
            view.centerLon = glideLon + (plon - glideLon) * g;
            if (g >= 1) { view.centerLat = plat; view.centerLon = plon; }
        }

        view.setBounds(0, 0, width, height);
        view.draw(gg, m);
        boolean dest = ArnisGpsClient.hasDestination();
        if (dest) {
            double dxs = view.screenX(ArnisGpsClient.destLon()), dys = view.screenY(ArnisGpsClient.destLat());
            if (dxs > -20 && dxs < width + 20 && dys > -20 && dys < height + 20) {
                GpsDraw.pin(gg, dxs, dys, 0xFF5A5F);
            }
        }
        drawRouteLabels(gg);
        drawMarkers(gg, m);
        GpsDraw.playerMarker(gg, view.screenX(plon), view.screenY(plat), p.getYRot(), 0f);

        List<GeoSearch.Result> found = GeoSearch.INSTANCE.takeResults();
        if (found.size() == 1) {
            chooseDestination(found.get(0).name(), found.get(0).lat(), found.get(0).lon());
        } else if (!found.isEmpty()) {
            List<Sug> l = new ArrayList<>();
            for (GeoSearch.Result r : found) l.add(new Sug(r.name(), r.lat(), r.lon(), false));
            searchResults = l;
        } else if (GeoSearch.INSTANCE.takeFailed()) {
            showToast(Component.translatable("gui.arnisgps.not_found"));
        }

        // ---- carte d'informations (haut gauche)
        double clat = view.latAt(my), clon = view.lonAt(mx);
        String l1 = Component.translatable("gui.arnisgps.position", f(plat), f(plon)).getString();
        String l2 = Component.translatable("gui.arnisgps.mc", String.valueOf(Mth.floor(pos.x)),
                String.valueOf(Mth.floor(pos.y)), String.valueOf(Mth.floor(pos.z))).getString();
        String l3 = Component.translatable("gui.arnisgps.cursor", f(clat), f(clon),
                String.valueOf(Mth.floor(m.x(clon))), String.valueOf(Mth.floor(m.z(clat)))).getString();
        boolean outside = !m.inBounds(pos.x, pos.z);
        String l4 = outside ? tr("gui.arnisgps.outside") : null;
        int cw = Math.max(Math.max(font.width(l1), font.width(l2)), Math.max(font.width(l3), l4 == null ? 0 : font.width(l4))) + 18;
        int lines = l4 == null ? 3 : 4;
        double in = 1 - anim(openedAt, 260);
        push(gg, -in * (cw + M), 0);
        card(gg, M, M, cw, 10 + lines * 11, 8, Theme.cur().panel);
        gg.drawString(font, l1, M + 9, M + 6, Theme.cur().textMain, false);
        gg.drawString(font, l2, M + 9, M + 17, Theme.cur().textDim, false);
        gg.drawString(font, l3, M + 9, M + 28, 0xFF9AD1FF, false);
        if (l4 != null) gg.drawString(font, l4, M + 9, M + 39, 0xFFFF7A7A, false);
        pop(gg);

        routeBtns.clear();
        panelH = 0;
        if (dest) drawRoutePanel(gg, mx, my, M + 10 + lines * 11 + 6);
        else panelSince = 0;

        // ---- itinéraire : résumé + prochaine manoeuvre (haut droite, sous la recherche)
        if (dest) {
            long now = System.currentTimeMillis();
            if (now - lastInfoMs > 250) {
                lastInfoMs = now;
                routeInfo = buildRouteInfo(plat, plon);
            }
            int iw = font.width(routeInfo) + 16;
            int ix = width - M - iw, iy = M + 20 + 6;
            card(gg, ix, iy, iw, 15, 7, Theme.cur().panel);
            gg.drawString(font, routeInfo, ix + 8, iy + 4, 0xFF7FB2FF, false);
            RouteData.Step step = RouteManager.INSTANCE.nextStep();
            if (step != null) GpsHud.drawTurnCard(gg, font, step, width - M, iy + 15 + 6);
        }

        // ---- boutons arrondis
        push(gg, in * 90, 0);
        for (Btn b : btns) {
            if (!b.visible().getAsBoolean()) continue;
            boolean hov = b.hit(mx, my);
            card(gg, b.x(), b.y(), b.w(), b.h(), Math.min(b.h() / 2, 11), hov ? Theme.cur().hover() : Theme.cur().panel);
            gg.drawString(font, b.label(), b.x() + (b.w() - font.width(b.label())) / 2, b.y() + (b.h() - 8) / 2, Theme.cur().textMain, false);
        }

        // ---- bascule Satellite | Plan
        boolean sat = ArnisGpsClient.style().isSatellite();
        card(gg, segX, segY, segW, segH, 11, Theme.cur().panel);
        segPos = approach(segPos, sat ? 0f : 1f);
        card(gg, segX + 2 + Math.round(segPos * (segW / 2 - 2)), segY + 2, segW / 2 - 2, segH - 4, 9, Theme.cur().primary);
        String sLabel = tr("button.arnisgps.satellite"), pLabel = tr("button.arnisgps.plan");
        gg.drawString(font, sLabel, segX + (segW / 2 - font.width(sLabel)) / 2, segY + (segH - 8) / 2, sat ? 0xFFFFFFFF : Theme.cur().textDim, false);
        gg.drawString(font, pLabel, segX + segW / 2 + (segW / 2 - font.width(pLabel)) / 2, segY + (segH - 8) / 2, sat ? Theme.cur().textDim : 0xFFFFFFFF, false);

        pop(gg);

        // ---- bas gauche : attribution + aide
        MapStyle style = ArnisGpsClient.style();
        String attrib = style.isSatellite() ? "\u00A9 IGN \u00B7 Esri World Imagery"
                : "\u00A9 OpenStreetMap contributors" + (style == MapStyle.OSM ? "" : " \u00B7 \u00A9 CARTO");
        String hint = clip(tr("gui.arnisgps.help"), Math.max(60, width - rightControlsW - 2 * M - 16));
        card(gg, M, height - M - 15, font.width(hint) + 16, 15, 7, Theme.cur().panel);
        gg.drawString(font, hint, M + 8, height - M - 15 + 4, Theme.cur().textDim, false);
        gg.drawString(font, attrib, M + 2, height - M - 15 - 12, 0xFFFFFFFF, true);

        drawSuggestions(gg, mx, my);
        drawMenu(gg, mx, my);

        if (toast != null && System.currentTimeMillis() < toastUntil) {
            String t = toast.getString();
            int tw = font.width(t) + 20;
            push(gg, 0, (1 - anim(toastAt, 200)) * 14);
            card(gg, (width - tw) / 2, height - M - 50, tw, 17, 8, 0xEE0F2A1A);
            gg.drawString(font, t, (width - tw) / 2 + 10, height - M - 50 + 5, 0xFF7CFC00, false);
            pop(gg);
        }
        super.render(gg, mx, my, pt); // champ de recherche
    }

    private String buildRouteInfo(double plat, double plon) {
        RouteManager rm = RouteManager.INSTANCE;
        if (rm.ready()) {
            return Component.translatable("gui.arnisgps.route_distance", GeoMath.formatDistance(rm.remainingMeters())).getString()
                    + (rm.remainingSeconds() > 0 ? " \u00B7 " + GeoMath.formatDuration(rm.remainingSeconds()) : "")
                    + " \u00B7 " + ArnisGpsClient.routeMode().label;
        }
        if (rm.status() == RouteManager.Status.LOADING) return tr("gui.arnisgps.route_loading");
        return Component.translatable("gui.arnisgps.dest_direct", GeoMath.formatDistance(
                GeoMath.haversine(plat, plon, ArnisGpsClient.destLat(), ArnisGpsClient.destLon()))).getString();
    }

    // ------------------------------------------------------------------ trajets proposés

    private String routeName(RouteData r, List<RouteData> all) {
        if (r.options.preferTowns()) return tr("gui.arnisgps.route.towns");
        if (r.options.avoidHighways()) return tr("gui.arnisgps.route.no_highway");
        RouteData fastest = r;
        for (RouteData o : all) if (o.duration < fastest.duration) fastest = o;
        return tr(fastest == r ? "gui.arnisgps.route.fastest" : "gui.arnisgps.route.alternative");
    }

    private void drawRoutePanel(GuiGraphics gg, int mx, int my, int top) {
        RouteManager rm = RouteManager.INSTANCE;
        boolean car = ArnisGpsClient.routeMode() == RouteMode.CAR;
        if (panelSince == 0) panelSince = System.currentTimeMillis();
        List<RouteData> list = rm.status() == RouteManager.Status.READY ? rm.choices() : List.of();

        int head = 16 + (car ? 3 * 14 : 0) + 4;
        int room = height - top - 44;                       // place au-dessus de l'aide et de l'attribution
        int shown = Math.max(1, Math.min(list.size(), (room - head - 4) / 28));
        String note = null;
        if (rm.busy()) note = tr("gui.arnisgps.route_loading");
        else if (rm.lastFailed() || rm.status() == RouteManager.Status.FAILED) note = tr("gui.arnisgps.route.failed");
        else if (rm.optionsIgnored()) note = tr("gui.arnisgps.route.ignored");

        panelX = M;
        panelY = top;
        panelH = head + (list.isEmpty() ? 0 : shown * 28) + (note == null ? 0 : 12) + 4;
        double off = -(1 - anim(panelSince, 260)) * (PANEL_W + M);
        push(gg, off, 0);
        card(gg, panelX, panelY, PANEL_W, panelH, 8, Theme.cur().panel);

        // ligne de titre : mode de déplacement (clic pour changer)
        int y = panelY + 4;
        String mode = Component.translatable("gui.arnisgps.route.title", ArnisGpsClient.routeMode().label).getString();
        boolean hovMode = inside(mx, my, panelX + 3, y, PANEL_W - 6, 12);
        if (hovMode) card(gg, panelX + 3, y, PANEL_W - 6, 12, 5, Theme.cur().hover());
        gg.drawString(font, mode, panelX + 8, y + 2, Theme.cur().textMain, false);
        routeBtns.add(new Btn(panelX + 3, y, PANEL_W - 6, 12, "", ArnisGpsClient::nextRouteMode, () -> true));
        y += 16;

        if (car) {
            y = drawSwitch(gg, mx, my, y, 0, "gui.arnisgps.route.avoid_highways", GpsConfig.AVOID_HIGHWAYS);
            y = drawSwitch(gg, mx, my, y, 1, "gui.arnisgps.route.avoid_tolls", GpsConfig.AVOID_TOLLS);
            y = drawSwitch(gg, mx, my, y, 2, "gui.arnisgps.route.prefer_towns", GpsConfig.PREFER_TOWNS);
        }
        y += 4;

        RouteData sel = rm.selected();
        for (int i = 0; i < list.size() && i < shown; i++) {
            RouteData r = list.get(i);
            boolean isSel = r == sel;
            boolean hov = inside(mx, my, panelX + 3, y, PANEL_W - 6, 26);
            card(gg, panelX + 3, y, PANEL_W - 6, 26, 6, isSel ? 0xFF1D3A6B : hov ? Theme.cur().hover() : 0x66232B3D);
            if (isSel) card(gg, panelX + 6, y + 4, 2, 18, 1, 0xFF4F9BFF);
            String time = GeoMath.formatDuration(r.duration);
            gg.drawString(font, time, panelX + 12, y + 4, isSel ? 0xFFFFFFFF : Theme.cur().textMain, false);
            String dist = " \u00B7 " + GeoMath.formatDistance(r.total);
            gg.drawString(font, dist, panelX + 12 + font.width(time), y + 4, Theme.cur().textDim, false);

            boolean unwanted = (r.hasHighway && r.options.noHighway()) || (r.hasToll && r.options.avoidTolls());
            StringBuilder sub = new StringBuilder(routeName(r, list));
            if (r.hasHighway) sub.append(" \u00B7 ").append(tr("gui.arnisgps.route.highway"));
            if (r.hasToll) sub.append(" \u00B7 ").append(tr("gui.arnisgps.route.toll"));
            if (!r.via.isEmpty()) sub.append(" \u00B7 ").append(r.via);
            gg.drawString(font, clip(sub.toString(), PANEL_W - 22), panelX + 12, y + 15,
                    unwanted ? 0xFFFFB454 : Theme.cur().textDim, false);
            routeBtns.add(new Btn(panelX + 3, y, PANEL_W - 6, 26, "", () -> rm.select(r), () -> true));
            y += 28;
        }
        if (note != null) gg.drawString(font, clip(note, PANEL_W - 14), panelX + 8, y + 1, 0xFFFFB454, false);
        pop(gg);
    }

    private int drawSwitch(GuiGraphics gg, int mx, int my, int y, int index, String key,
                           net.minecraftforge.common.ForgeConfigSpec.BooleanValue option) {
        boolean on = option.get();
        if (inside(mx, my, panelX + 3, y, PANEL_W - 6, 14)) card(gg, panelX + 3, y, PANEL_W - 6, 14, 5, Theme.cur().hover());
        gg.drawString(font, clip(tr(key), PANEL_W - 40), panelX + 8, y + 3, on ? Theme.cur().textMain : Theme.cur().textDim, false);
        int sx = panelX + PANEL_W - 28;
        card(gg, sx, y + 2, 20, 10, 5, on ? Theme.cur().primary : 0xFF3A4358);
        switchPos[index] = approach(switchPos[index], on ? 1f : 0f);
        card(gg, sx + 1 + Math.round(switchPos[index] * 10), y + 3, 8, 8, 4, 0xFFFFFFFF);
        routeBtns.add(new Btn(panelX + 3, y, PANEL_W - 6, 14, "",
                () -> ArnisGpsClient.toggleRouteOption(option), () -> true));
        return y + 14;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Bulles de durée posées sur chaque trajet, comme sur un GPS de voiture. */
    private void drawRouteLabels(GuiGraphics gg) {
        RouteManager rm = RouteManager.INSTANCE;
        List<RouteData> list = rm.choices();
        RouteData sel = rm.selected();
        if (!rm.ready() || list.size() < 2) return;
        if (sel != labelledSelected || labelled.length != list.size() || labelled[labelled.length - 1] != list.get(list.size() - 1)) {
            labelledSelected = sel;
            labelled = list.toArray(new RouteData[0]);
            labelPts = new double[labelled.length][];
            for (int i = 0; i < labelled.length; i++) {
                RouteData other = labelled[i] == sel ? labelled[i == 0 ? 1 : 0] : sel;
                labelPts[i] = RoutePicker.labelPoint(labelled[i], other);
            }
        }
        for (int i = 0; i < labelled.length; i++) {
            boolean isSel = labelled[i] == sel;
            String t = GeoMath.formatDuration(labelled[i].duration);
            int w = font.width(t) + 10;
            int x = (int) view.screenX(labelPts[i][1]) - w / 2, y = (int) view.screenY(labelPts[i][0]) - 7;
            if (x < -w || x > width || y < -14 || y > height) continue;
            card(gg, x, y, w, 14, 7, isSel ? Theme.cur().primary : Theme.cur().panel);
            gg.drawString(font, t, x + 5, y + 3, 0xFFFFFFFF, false);
        }
    }

    /** Clic (sans glisser) près d'un trajet gris : on le choisit. */
    private void pickRouteAt(double mx, double my) {
        RouteManager rm = RouteManager.INSTANCE;
        RouteData best = null;
        double bestD = 7;
        for (RouteData r : rm.choices()) {
            if (r == rm.selected()) continue;
            double px = view.screenX(r.lon[0]), py = view.screenY(r.lat[0]);
            for (int i = 1; i < r.size(); i++) {
                double x = view.screenX(r.lon[i]), y = view.screenY(r.lat[i]);
                double dx = x - px, dy = y - py, l2 = dx * dx + dy * dy;
                double t = l2 > 0 ? Math.max(0, Math.min(1, ((mx - px) * dx + (my - py) * dy) / l2)) : 0;
                double d = Math.hypot(px + t * dx - mx, py + t * dy - my);
                if (d < bestD) {
                    bestD = d;
                    best = r;
                }
                px = x;
                py = y;
            }
        }
        if (best != null) rm.select(best);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (pressedOnUi) return true;
        if (super.mouseDragged(mx, my, button, dx, dy)) return true;
        if (button == 0) {
            follow = false;
            view.panByGui(dx, dy);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 0 && mapPress && Math.abs(mx - pressX) < 3 && Math.abs(my - pressY) < 3) pickRouteAt(mx, my);
        mapPress = false;
        pressedOnUi = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (delta != 0) zoomBy(delta > 0 ? 1 : -1, mx, my);
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        // 1) menu contextuel ouvert
        if (!menu.isEmpty()) {
            int hit = menuHit(mx, my);
            List<MenuItem> was = menu;
            menu = List.of();
            if (hit >= 0 && button == 0) {
                was.get(hit).action().run();
                return true;
            }
            if (button == 0) return true; // un clic ailleurs ferme simplement le menu
        }
        // 2) suggestions d'adresses
        if (button == 0) {
            List<Sug> sugs = currentSuggestions();
            int sy0 = M + 24;
            for (int i = 0; i < sugs.size(); i++) {
                int y = sy0 + i * 16;
                if (mx >= searchBox.getX() && mx < searchBox.getX() + searchBox.getWidth() && my >= y && my < y + 16) {
                    Sug sg = sugs.get(i);
                    chooseDestination(sg.label(), sg.lat(), sg.lon());
                    return true;
                }
            }
        }
        // 3) panneau des trajets
        if (panelH > 0 && inside(mx, my, panelX, panelY, PANEL_W, panelH)) {
            if (button == 0) {
                pressedOnUi = true;
                for (Btn b : List.copyOf(routeBtns)) {
                    if (b.hit(mx, my)) { b.action().run(); break; }
                }
            }
            return true;
        }
        if (button == 0) {
            for (Btn b : btns) {
                if (b.visible().getAsBoolean() && b.hit(mx, my)) {
                    pressedOnUi = true;
                    b.action().run();
                    return true;
                }
            }
            if (mx >= segX && mx < segX + segW && my >= segY && my < segY + segH) {
                pressedOnUi = true;
                boolean sat = ArnisGpsClient.style().isSatellite();
                if (mx < segX + segW / 2.0) {
                    if (!sat) ArnisGpsClient.applyStyle(minecraft, MapStyle.SATELLITE);
                } else if (sat) {
                    ArnisGpsClient.applyStyle(minecraft, MapStyle.VOYAGER);
                }
                return true;
            }
        }
        if (super.mouseClicked(mx, my, button)) return true;
        if (button == 0) {
            mapPress = true;
            pressX = mx;
            pressY = my;
        }
        if (button == 1) {
            GeoMapper m = ArnisGpsClient.mapper();
            if (m == null) return true;
            if (Screen.hasShiftDown()) {
                ArnisGpsClient.setDestination(view.latAt(my), view.lonAt(mx));
                showToast(Component.translatable("gui.arnisgps.dest_set"));
            } else {
                openMenu(m, mx, my);
            }
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ marqueurs

    private void drawMarkers(GuiGraphics gg, GeoMapper m) {
        for (Waypoints.Waypoint w : Waypoints.INSTANCE.forWorld(ArnisGpsClient.worldKey())) {
            double sx = view.screenX(w.lon()), sy = view.screenY(w.lat());
            if (sx < -30 || sx > width + 30 || sy < -30 || sy > height + 30) continue;
            GpsDraw.waypoint(gg, sx, sy, w.rgb());
            gg.drawString(font, w.name(), (int) sx + 9, (int) sy - 4, 0xFFFFFFFF, true);
        }
        ClientLevel level = minecraft.level;
        if (level == null) return;
        for (AbstractClientPlayer o : level.players()) {
            if (o == minecraft.player) continue;
            double sx = view.screenX(m.lon(o.getX())), sy = view.screenY(m.lat(o.getZ()));
            if (sx < -30 || sx > width + 30 || sy < -30 || sy > height + 30) continue;
            String name = o.getName().getString();
            GpsDraw.playerDot(gg, sx, sy, GpsDraw.colorFor(name));
            gg.drawString(font, name, (int) sx + 8, (int) sy - 4, 0xFFFFFFFF, true);
        }
    }

    // ------------------------------------------------------------------ menu contextuel

    private int surfaceY(int x, int z) {
        ClientLevel level = minecraft.level;
        if (level != null && level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false) != null) {
            return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        }
        return Mth.floor(minecraft.player.getY()); // chunk non chargé : on garde l'altitude actuelle
    }

    private void openMenu(GeoMapper m, double mx, double my) {
        double lat = view.latAt(my), lon = view.lonAt(mx);
        int bx = Mth.floor(m.x(lon)), bz = Mth.floor(m.z(lat));
        List<MenuItem> items = new ArrayList<>();

        // une balise ou un joueur sous le curseur ?
        Waypoints.Waypoint nearWp = null;
        for (Waypoints.Waypoint w : Waypoints.INSTANCE.forWorld(ArnisGpsClient.worldKey())) {
            if (Math.abs(view.screenX(w.lon()) - mx) < 9 && Math.abs(view.screenY(w.lat()) - my) < 9) { nearWp = w; break; }
        }
        AbstractClientPlayer nearPl = null;
        if (minecraft.level != null) {
            for (AbstractClientPlayer o : minecraft.level.players()) {
                if (o == minecraft.player) continue;
                if (Math.abs(view.screenX(m.lon(o.getX())) - mx) < 9 && Math.abs(view.screenY(m.lat(o.getZ())) - my) < 9) { nearPl = o; break; }
            }
        }
        if (nearWp != null) {
            final Waypoints.Waypoint w = nearWp;
            items.add(new MenuItem(Component.translatable("gui.arnisgps.menu.go_wp", w.name()).getString(), () -> chooseDestination(w.name(), w.lat(), w.lon())));
            items.add(new MenuItem(Component.translatable("gui.arnisgps.menu.del_wp", w.name()).getString(), () -> {
                Waypoints.INSTANCE.remove(w);
                showToast(Component.translatable("gui.arnisgps.wp_deleted"));
            }));
        }
        if (nearPl != null) {
            final String pn = nearPl.getName().getString();
            final double plat = m.lat(nearPl.getZ()), plon = m.lon(nearPl.getX());
            items.add(new MenuItem(Component.translatable("gui.arnisgps.menu.go_player", pn).getString(), () -> chooseDestination(pn, plat, plon)));
            items.add(new MenuItem(Component.translatable("gui.arnisgps.menu.tp_player", pn).getString(), () -> {
                minecraft.player.connection.sendCommand("tp @s " + pn);
                showToast(Component.translatable("gui.arnisgps.tp_sent"));
            }));
        }
        items.add(new MenuItem(tr("gui.arnisgps.menu.copy_mc"), () -> {
            String t = bx + " " + surfaceY(bx, bz) + " " + bz;
            minecraft.keyboardHandler.setClipboard(t);
            showToast(Component.translatable("gui.arnisgps.copied", t));
        }));
        items.add(new MenuItem(tr("gui.arnisgps.menu.copy_geo"), () -> {
            String t = f(lat) + ", " + f(lon);
            minecraft.keyboardHandler.setClipboard(t);
            showToast(Component.translatable("gui.arnisgps.copied", t));
        }));
        items.add(new MenuItem(tr("gui.arnisgps.menu.tp"), () -> {
            minecraft.player.connection.sendCommand(String.format(Locale.ROOT, "tp @s %d %d %d", bx, surfaceY(bx, bz), bz));
            showToast(Component.translatable("gui.arnisgps.tp_sent"));
        }));
        items.add(new MenuItem(tr("gui.arnisgps.menu.dest"), () -> {
            ArnisGpsClient.setDestination(lat, lon);
            showToast(Component.translatable("gui.arnisgps.dest_set"));
        }));
        items.add(new MenuItem(tr("gui.arnisgps.menu.add_wp"), () -> minecraft.setScreen(new WaypointScreen(this, lat, lon))));

        int w = 0;
        for (MenuItem it : items) w = Math.max(w, font.width(it.label()));
        menuW = w + 20;
        menuX = (int) Math.min(mx, width - menuW - 4);
        menuY = (int) Math.min(my, height - items.size() * MENU_ITEM_H - 8);
        menu = items;
        menuAt = System.currentTimeMillis();
    }

    private int menuHit(double mx, double my) {
        if (mx < menuX || mx >= menuX + menuW) return -1;
        int i = (int) ((my - menuY - 4) / MENU_ITEM_H);
        return (my >= menuY + 4 && i >= 0 && i < menu.size()) ? i : -1;
    }

    private void drawMenu(GuiGraphics gg, int mx, int my) {
        if (menu.isEmpty()) return;
        int h = menu.size() * MENU_ITEM_H + 8;
        push(gg, 0, (anim(menuAt, 160) - 1) * 8);
        card(gg, menuX, menuY, menuW, h, 8, 0xF00F1420);
        int hov = menuHit(mx, my);
        for (int i = 0; i < menu.size(); i++) {
            int y = menuY + 4 + i * MENU_ITEM_H;
            if (i == hov) card(gg, menuX + 3, y, menuW - 6, MENU_ITEM_H, 6, Theme.cur().hover());
            gg.drawString(font, menu.get(i).label(), menuX + 10, y + 4, Theme.cur().textMain, false);
        }
        pop(gg);
    }

    // ------------------------------------------------------------------ suggestions d'adresses

    private void chooseDestination(String label, double lat, double lon) {
        ArnisGpsClient.setDestination(lat, lon);
        Waypoints.INSTANCE.addRecent(label, lat, lon);
        searchResults = List.of();
        searchBox.setFocused(false);
        follow = false;
        view.centerLat = lat;
        view.centerLon = lon;
        showToast(Component.translatable("gui.arnisgps.found", label));
    }

    /** Résultats de la dernière recherche, sinon (champ actif et vide) adresses récentes + balises. */
    private List<Sug> currentSuggestions() {
        if (!searchResults.isEmpty()) return searchResults;
        if (searchBox == null || !searchBox.isFocused() || !searchBox.getValue().isEmpty()) return List.of();
        long now = System.currentTimeMillis();
        if (now - defaultSugsAt > 500) {
            defaultSugsAt = now;
            List<Sug> l = new ArrayList<>();
            for (Waypoints.Recent r : Waypoints.INSTANCE.recents()) {
                if (l.size() >= 5) break;
                l.add(new Sug(r.name(), r.lat(), r.lon(), true));
            }
            for (Waypoints.Waypoint w : Waypoints.INSTANCE.forWorld(ArnisGpsClient.worldKey())) {
                if (l.size() >= 8) break;
                l.add(new Sug(w.name(), w.lat(), w.lon(), false));
            }
            defaultSugs = l;
        }
        return defaultSugs;
    }

    private void drawSuggestions(GuiGraphics gg, int mx, int my) {
        List<Sug> sugs = currentSuggestions();
        if (sugs.isEmpty() || searchBox == null) { sugAt = 0; return; }
        if (sugAt == 0) sugAt = System.currentTimeMillis();
        push(gg, 0, (anim(sugAt, 160) - 1) * 8);
        int x = searchBox.getX(), w = searchBox.getWidth() + 32, y0 = M + 24;
        card(gg, x, y0 - 2, w, sugs.size() * 16 + 4, 8, 0xEE0F1420);
        for (int i = 0; i < sugs.size(); i++) {
            int y = y0 + i * 16;
            boolean hov = mx >= x && mx < x + w && my >= y && my < y + 16;
            if (hov) card(gg, x + 2, y, w - 4, 16, 6, Theme.cur().hover());
            Sug sg = sugs.get(i);
            gg.drawString(font, "\u2022", x + 7, y + 4, sg.recent() ? Theme.cur().textDim : 0xFF7FB2FF, false);
            gg.drawString(font, clip(sg.label(), w - 28), x + 18, y + 4, Theme.cur().textMain, false);
        }
        pop(gg);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!menu.isEmpty() && key == GLFW.GLFW_KEY_ESCAPE) { menu = List.of(); return true; }
        if (searchBox != null && searchBox.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { doSearch(); return true; }
            if (key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
            return super.keyPressed(key, scan, mods); // on tape : M, C, B, +, - ne doivent pas agir
        }
        if (ArnisGpsClient.OPEN_MAP.matches(key, scan)) { onClose(); return true; }
        if (ArnisGpsClient.CYCLE_STYLE.matches(key, scan)) { ArnisGpsClient.toggleSatellite(minecraft); return true; }
        if (key == GLFW.GLFW_KEY_C || key == GLFW.GLFW_KEY_SPACE) { recenter(); return true; }
        if (key == GLFW.GLFW_KEY_KP_ADD || key == GLFW.GLFW_KEY_EQUAL) { zoomBy(1, width / 2.0, height / 2.0); return true; }
        if (key == GLFW.GLFW_KEY_KP_SUBTRACT || key == GLFW.GLFW_KEY_MINUS) { zoomBy(-1, width / 2.0, height / 2.0); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void removed() {
        TileManager.INSTANCE.trim(32); // libère la mémoire GPU quand la grande carte est fermée
    }
}
