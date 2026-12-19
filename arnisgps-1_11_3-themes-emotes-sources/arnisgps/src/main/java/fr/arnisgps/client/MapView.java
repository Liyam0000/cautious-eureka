package fr.arnisgps.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.arnisgps.geo.Ease;
import fr.arnisgps.geo.GeoMapper;
import fr.arnisgps.geo.Mercator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * Vue cartographique : centre lat/lon + zoom (+ rotation optionnelle), dessinée dans un rectangle GUI.
 * Pendant le chargement, une tuile manquante est remplacée par la tuile parente (zoom inférieur) agrandie,
 * puis la vraie tuile apparaît en fondu : jamais de trou noir.
 */
public final class MapView {
    private static final int FADE_MS = 220;
    private static final int ZOOM_MS = 230;
    // transition de zoom : facteur d'échelle de départ et point fixe (décalage par rapport au centre, pixels GUI)
    private double zoomFrom = 1, anchorX, anchorY;
    private long zoomStart;
    /** Dessine aussi les autres trajets proposés (grande carte). */
    public boolean showAlternatives;

    public double centerLat, centerLon;
    public int zoom = 16;
    public int x, y, w, h;
    /** Rotation de la carte en degrés horaires (0 = nord en haut). */
    public float rotation = 0f;

    public static double guiScale() { return Minecraft.getInstance().getWindow().getGuiScale(); }

    private static double gs() { return guiScale(); }

    public void setBounds(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; }

    // ---- conversions écran <-> géo (valables carte non tournée : grande carte)

    /** Échelle d'affichage actuelle : 1 sauf pendant une transition de zoom. */
    private double scale() {
        if (zoomFrom == 1) return 1;
        double e = Ease.since(zoomStart, System.currentTimeMillis(), ZOOM_MS);
        if (e >= 1) {
            zoomFrom = 1;
            anchorX = anchorY = 0;
            return 1;
        }
        return Math.pow(zoomFrom, 1 - e);
    }

    /** Fait glisser visuellement de l'ancien zoom vers le zoom actuel autour du point (ax, ay) relatif au centre. */
    private void animateZoom(double previousScale, int oldZoom, double ax, double ay) {
        if (!GpsConfig.ANIMATIONS.get()) return;
        zoomFrom = Mth.clamp(previousScale * Math.pow(2, oldZoom - zoom), 0.25, 4.0);
        anchorX = ax;
        anchorY = ay;
        zoomStart = System.currentTimeMillis();
    }

    /** Change de zoom avec transition, centre fixe (mini-carte). */
    public void setZoom(int newZoom) {
        if (newZoom == zoom) return;
        double s = scale();
        int old = zoom;
        zoom = newZoom;
        animateZoom(s, old, 0, 0);
    }

    public double screenX(double lon) {
        double raw = (Mercator.lonToPx(lon, zoom) - Mercator.lonToPx(centerLon, zoom)) / gs();
        return x + w / 2.0 + anchorX + (raw - anchorX) * scale();
    }

    public double screenY(double lat) {
        double raw = (Mercator.latToPx(lat, zoom) - Mercator.latToPx(centerLat, zoom)) / gs();
        return y + h / 2.0 + anchorY + (raw - anchorY) * scale();
    }

    public double lonAt(double sx) {
        double raw = anchorX + (sx - (x + w / 2.0) - anchorX) / scale();
        return Mercator.pxToLon(Mercator.lonToPx(centerLon, zoom) + raw * gs(), zoom);
    }

    public double latAt(double sy) {
        double raw = anchorY + (sy - (y + h / 2.0) - anchorY) / scale();
        return Mercator.pxToLat(Mercator.latToPx(centerLat, zoom) + raw * gs(), zoom);
    }

    /** Décalage (pixels GUI) d'un point par rapport au centre de la vue, rotation de la carte comprise. */
    public double offX(double lat, double lon) {
        double dx = (Mercator.lonToPx(lon, zoom) - Mercator.lonToPx(centerLon, zoom)) / gs();
        double dy = (Mercator.latToPx(lat, zoom) - Mercator.latToPx(centerLat, zoom)) / gs();
        double t = Math.toRadians(rotation);
        return (dx * Math.cos(t) - dy * Math.sin(t)) * scale();
    }

    public double offY(double lat, double lon) {
        double dx = (Mercator.lonToPx(lon, zoom) - Mercator.lonToPx(centerLon, zoom)) / gs();
        double dy = (Mercator.latToPx(lat, zoom) - Mercator.latToPx(centerLat, zoom)) / gs();
        double t = Math.toRadians(rotation);
        return (dx * Math.sin(t) + dy * Math.cos(t)) * scale();
    }

    public void panByGui(double dx, double dy) {
        double g = gs();
        double px = Mercator.lonToPx(centerLon, zoom) - dx * g;
        double py = Mercator.latToPx(centerLat, zoom) - dy * g;
        centerLon = Mercator.pxToLon(px, zoom);
        centerLat = Mercator.pxToLat(py, zoom);
    }

    /** Change le zoom en gardant fixe le point sous (mx, my). */
    public void zoomAt(int newZoom, double mx, double my) {
        newZoom = Mth.clamp(newZoom, 10, 19);
        if (newZoom == zoom) return;
        double lon = lonAt(mx), lat = latAt(my);
        double s = scale();
        int old = zoom;
        zoomFrom = 1;
        anchorX = anchorY = 0;
        zoom = newZoom;
        double g = gs();
        centerLon = Mercator.pxToLon(Mercator.lonToPx(lon, zoom) - (mx - (x + w / 2.0)) * g, zoom);
        centerLat = Mercator.pxToLat(Mercator.latToPx(lat, zoom) - (my - (y + h / 2.0)) * g, zoom);
        animateZoom(s, old, mx - (x + w / 2.0), my - (y + h / 2.0));
    }

    // ---- dessin

    /** Fond + tuiles + cadre de la zone Arnis, rognés au rectangle de la vue. */
    public void draw(GuiGraphics gg, GeoMapper mapper) {
        gg.enableScissor(x, y, x + w, y + h);
        gg.fill(x, y, x + w, y + h, ArnisGpsClient.style().bg);
        drawContent(gg, mapper);
        gg.disableScissor();
    }

    /** Tuiles + cadre de zone, SANS scissor ni fond : l'appelant les gère (mini-carte à coins arrondis). */
    public void drawContent(GuiGraphics gg, GeoMapper mapper) {
        double g = gs();
        TileManager tm = TileManager.INSTANCE;
        tm.processReady();

        boolean rotated = Math.abs(rotation) > 0.01f;
        // carte tournée : on couvre le cercle circonscrit (diagonale) pour ne jamais voir de coin vide
        double span = rotated ? Math.hypot(w, h) : 0;
        double sc = scale();
        double vw = rotated ? span : w, vh = rotated ? span : h;
        // zone visible en coordonnées "sans transition", relative au centre (pixels physiques)
        double left = (anchorX + (-vw / 2 - anchorX) / sc) * g, right = (anchorX + (vw / 2 - anchorX) / sc) * g;
        double top = (anchorY + (-vh / 2 - anchorY) / sc) * g, bottom = (anchorY + (vh / 2 - anchorY) / sc) * g;
        double halfW = Math.max(-left, right), halfH = Math.max(-top, bottom);
        double cx = Mercator.lonToPx(centerLon, zoom), cy = Mercator.latToPx(centerLat, zoom);
        int n = 1 << zoom;
        int tx0 = (int) Math.floor((cx + left) / 256.0), tx1 = (int) Math.floor((cx + right) / 256.0);
        int ty0 = (int) Math.floor((cy + top) / 256.0), ty1 = (int) Math.floor((cy + bottom) / 256.0);
        tm.setFocus(cx / 256.0, cy / 256.0);

        PoseStack ps = gg.pose();
        ps.pushPose();
        ps.translate((float) (x + w / 2.0), (float) (y + h / 2.0), 0f);
        if (sc != 1) {
            ps.translate((float) anchorX, (float) anchorY, 0f);
            ps.scale((float) sc, (float) sc, 1f);
            ps.translate((float) -anchorX, (float) -anchorY, 0f);
        }
        if (rotated) ps.mulPose(Axis.ZP.rotationDegrees(rotation));
        ps.scale((float) (1.0 / g), (float) (1.0 / g), 1f); // 1 unité = 1 pixel physique

        // uniquement les tuiles visibles : aucun préchargement (économie CPU / réseau / mémoire)
        for (int ty = ty0; ty <= ty1; ty++) {
            if (ty < 0 || ty >= n) continue;
            for (int tx = tx0; tx <= tx1; tx++) {
                drawTile(gg, tm, ps, Math.floorMod(tx, n), ty, tx * 256.0 - cx, ty * 256.0 - cy, rotated);
            }
        }
        RouteManager.INSTANCE.draw(gg, zoom, cx, cy, Math.hypot(halfW, halfH), g, showAlternatives);
        if (mapper != null) drawBounds(gg, mapper, cx, cy);
        ps.popPose();
    }

    private void drawTile(GuiGraphics gg, TileManager tm, PoseStack ps, int wx, int ty,
                          double ox, double oy, boolean rotated) {
        // carte fixe : positions entières en pixels physiques = rendu net ; carte tournée : positions exactes
        float fx = rotated ? (float) ox : (float) Math.round(ox);
        float fy = rotated ? (float) oy : (float) Math.round(oy);
        ps.pushPose();
        ps.translate(fx, fy, 0f);
        TileManager.Tile t = tm.get(zoom, wx, ty);
        if (t == null) {
            drawFallback(gg, tm, wx, ty);
        } else {
            float a = Mth.clamp((System.currentTimeMillis() - t.loadedAt()) / (float) FADE_MS, 0f, 1f);
            if (a < 1f) {
                drawFallback(gg, tm, wx, ty);
                RenderSystem.enableBlend();
                gg.setColor(1f, 1f, 1f, a);
            }
            // 257 px : léger recouvrement pour qu'aucune couture n'apparaisse entre deux tuiles
            gg.blit(t.id(), 0, 0, 257, 257, 0f, 0f, t.size(), t.size(), t.size(), t.size());
            if (a < 1f) gg.setColor(1f, 1f, 1f, 1f);
        }
        ps.popPose();
    }

    /** Remplace une tuile pas encore chargée par la portion correspondante d'une tuile de zoom inférieur. */
    private void drawFallback(GuiGraphics gg, TileManager tm, int wx, int ty) {
        for (int dz = 1; dz <= 3 && zoom - dz >= 0; dz++) {
            TileManager.Tile p = tm.peek(zoom - dz, wx >> dz, ty >> dz);
            if (p == null) continue;
            int region = p.size() >> dz;
            if (region < 1) continue;
            int mask = (1 << dz) - 1;
            int u = (wx & mask) * region, v = (ty & mask) * region;
            gg.blit(p.id(), 0, 0, 257, 257, (float) u, (float) v, region, region, p.size(), p.size());
            return;
        }
    }

    /** Cadre de la zone Arnis (dans l'espace "pixels physiques" centré sur la vue, tourne avec la carte). */
    private void drawBounds(GuiGraphics gg, GeoMapper m, double cx, double cy) {
        int x1 = clamp(Mercator.lonToPx(m.minLon, zoom) - cx), x2 = clamp(Mercator.lonToPx(m.maxLon, zoom) - cx);
        int y1 = clamp(Mercator.latToPx(m.maxLat, zoom) - cy), y2 = clamp(Mercator.latToPx(m.minLat, zoom) - cy);
        int c = 0xCCFF5A5F;
        int t = (int) Math.max(2, Math.round(1.5 * gs()));
        gg.fill(x1, y1, x2, y1 + t, c);
        gg.fill(x1, y2 - t, x2, y2, c);
        gg.fill(x1, y1, x1 + t, y2, c);
        gg.fill(x2 - t, y1, x2, y2, c);
    }

    private static int clamp(double v) { return (int) Mth.clamp(v, -200000, 200000); }
}
