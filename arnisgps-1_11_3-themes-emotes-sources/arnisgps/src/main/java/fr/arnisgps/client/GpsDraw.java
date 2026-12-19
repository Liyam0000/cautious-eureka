package fr.arnisgps.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/**
 * Dessin 2D groupé : tous les quads d'un {@link Batch} partent en UN SEUL appel de rendu
 * (au lieu d'un appel par fill()), ce qui garde la mini-carte légère même avec un habillage détaillé.
 * Règle : un Batch doit être terminé (end) avant d'en commencer un autre ou d'utiliser blit().
 */
public final class GpsDraw {
    public static final int BLUE = 0x3B82F6;

    private GpsDraw() {}

    public static final class Batch implements Shapes.Sink {
        private final BufferBuilder bb;
        private final Matrix4f m;
        private int quads;
        private int color = 0xFFFFFFFF;

        private Batch(BufferBuilder bb, Matrix4f m) {
            this.bb = bb;
            this.m = m;
        }

        public Batch color(int argb) { this.color = argb; return this; }

        @Override
        public void fill(int x0, int y0, int x1, int y1) { rect(x0, y0, x1, y1, color); }

        public void rect(float x0, float y0, float x1, float y1, int argb) {
            if (x1 <= x0 || y1 <= y0) return;
            int a = argb >>> 24 & 255, r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
            vertex(x0, y0, r, g, b, a);
            vertex(x0, y1, r, g, b, a);
            vertex(x1, y1, r, g, b, a);
            vertex(x1, y0, r, g, b, a);
            quads++;
        }

        private void vertex(float x, float y, int r, int g, int b, int a) {
            ((VertexConsumer) bb).vertex(m, x, y, 0f).color(r, g, b, a).endVertex();
        }

        /** Segment épais (demi-largeur hw). L'ordre des sommets suit celui de fill() de Minecraft. */
        public void line(float x0, float y0, float x1, float y1, float hw, int argb) {
            float dx = x1 - x0, dy = y1 - y0;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len < 1e-3f) return;
            float nx = -dy / len * hw, ny = dx / len * hw;
            int a = argb >>> 24 & 255, r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
            vertex(x1 + nx, y1 + ny, r, g, b, a);
            vertex(x1 - nx, y1 - ny, r, g, b, a);
            vertex(x0 - nx, y0 - ny, r, g, b, a);
            vertex(x0 + nx, y0 + ny, r, g, b, a);
            quads++;
        }

        /** Disque plein, par lignes horizontales (coordonnées de l'espace courant). */
        public void disc(float cx, float cy, float r, int argb) {
            int rows = (int) Math.ceil(r);
            for (int i = -rows; i < rows; i++) {
                double c = i + 0.5;
                double d = (double) r * r - c * c;
                if (d <= 0) continue;
                float hw = (float) Math.sqrt(d);
                rect(cx - hw, cy + i, cx + hw, cy + i + 1, argb);
            }
        }

        /** Triangle isocèle pointe en haut : sommet en (cx, topY), base de largeur 2*halfBase à topY+h. */
        public void triangleUp(float cx, float topY, float h, float halfBase, int argb) {
            int rows = (int) Math.ceil(h);
            for (int i = 0; i < rows; i++) {
                float hw = (i + 0.5f) / h * halfBase;
                rect(cx - hw, topY + i, cx + hw, topY + i + 1, argb);
            }
        }

        public void end() {
            if (quads == 0) {
                bb.end().release();
            } else {
                BufferUploader.drawWithShader(bb.end());
            }
            RenderSystem.enableDepthTest();
        }
    }

    /** Commence un lot de quads dans l'espace de la pose courante. */
    public static Batch begin(GuiGraphics gg) {
        gg.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        return new Batch(bb, gg.pose().last().pose());
    }

    /** Pose en pixels PHYSIQUES (1 unité = 1 pixel écran) centrée sur le point GUI (gx, gy). */
    private static PoseStack pushPhys(GuiGraphics gg, double gx, double gy) {
        double g = MapView.guiScale();
        PoseStack ps = gg.pose();
        ps.pushPose();
        ps.translate((float) gx, (float) gy, 0f);
        ps.scale((float) (1.0 / g), (float) (1.0 / g), 1f);
        return ps;
    }

    // ------------------------------------------------------------------ éléments de GPS

    /** Pastille arrondie (fond de texte). */
    public static void pill(GuiGraphics gg, int x, int y, int w, int h, int argb) {
        Batch b = begin(gg);
        b.color(argb);
        Shapes.roundRect(b, x, y, w, h, h / 2);
        b.end();
    }

    /** Position du joueur façon GPS : point bleu cerclé de blanc, halo pulsant, cône de direction. */
    public static void playerMarker(GuiGraphics gg, double sx, double sy, float yaw, float mapRotation) {
        float k = (float) MapView.guiScale();
        PoseStack ps = pushPhys(gg, sx, sy);
        ps.mulPose(Axis.ZP.rotationDegrees(180f + yaw + mapRotation)); // haut = nord si la carte ne tourne pas
        Batch b = begin(gg);

        float ph = (System.currentTimeMillis() % 2200L) / 2200f;
        int haloA = (int) (0x40 * (1f - ph));
        b.disc(0, 0, (7f + 12f * ph) * k, (haloA << 24) | BLUE);

        int len = (int) (26 * k);
        int from = (int) (3 * k);
        for (int i = from; i < len; i++) {
            float f = 1f - (float) i / len;
            int a = (int) (0x90 * f * f);
            float hw = i * 0.62f;
            b.rect(-hw, -i - 1, hw, -i, (a << 24) | BLUE);
        }

        b.disc(0, 0, 7.6f * k, 0x38000000);
        b.disc(0, 0, 6.4f * k, 0xFFFFFFFF);
        b.disc(0, 0, 4.6f * k, 0xFF000000 | BLUE);
        b.end();
        ps.popPose();
    }

    /** Épingle de destination : la pointe est en (sx, sy). */
    public static void pin(GuiGraphics gg, double sx, double sy, int rgb) {
        float k = (float) MapView.guiScale();
        PoseStack ps = pushPhys(gg, sx, sy);
        Batch b = begin(gg);
        int col = 0xFF000000 | rgb;
        b.disc(0, 0, 3.4f * k, 0x44000000);                       // ombre au sol
        b.triangleUp(0, -9f * k, 9f * k, 5.4f * k, 0xFFFFFFFF);  // pointe (bord blanc)
        b.disc(0, -11f * k, 6.6f * k, 0xFFFFFFFF);                // tête (bord blanc)
        b.triangleUp(0, -7.6f * k, 7.4f * k, 3.9f * k, col);
        b.disc(0, -11f * k, 5f * k, col);
        b.disc(0, -11f * k, 2f * k, 0xFFFFFFFF);
        b.end();
        ps.popPose();
    }

    /** Chevron sur le bord de la carte, orienté vers une destination hors champ. */
    public static void edgeArrow(GuiGraphics gg, double sx, double sy, float angleDeg, int rgb) {
        float k = (float) MapView.guiScale();
        PoseStack ps = pushPhys(gg, sx, sy);
        ps.mulPose(Axis.ZP.rotationDegrees(angleDeg));
        Batch b = begin(gg);
        float h = 10f * k, hb = 7f * k;
        b.triangleUp(0, -h * 0.6f, h, hb, 0xFFFFFFFF);
        b.triangleUp(0, -h * 0.6f + 2.4f * k, h - 3.4f * k, hb - 2.6f * k, 0xFF000000 | rgb);
        b.end();
        ps.popPose();
    }

    /** Pointillés du centre vers la destination (angle en degrés horaires depuis le haut). */
    public static void dottedLine(GuiGraphics gg, double sx, double sy, float angleDeg, double lengthGui, int argb) {
        float k = (float) MapView.guiScale();
        PoseStack ps = pushPhys(gg, sx, sy);
        ps.mulPose(Axis.ZP.rotationDegrees(angleDeg));
        Batch b = begin(gg);
        float end = (float) (lengthGui * k);
        float dot = 1.1f * k;
        for (float d = 14f * k; d < end; d += 8f * k) {
            b.rect(-dot, -d - dot, dot, -d + dot, argb);
        }
        b.end();
        ps.popPose();
    }

    /** Pastille ronde avec disque (pour le "N" du nord) : le texte est dessiné ensuite par l'appelant. */
    public static void badge(GuiGraphics gg, double sx, double sy, float radiusGui, int rgb) {
        float k = (float) MapView.guiScale();
        PoseStack ps = pushPhys(gg, sx, sy);
        Batch b = begin(gg);
        b.disc(0, 0, (radiusGui + 1.4f) * k, 0x55000000);
        b.disc(0, 0, (radiusGui + 0.8f) * k, 0xFFFFFFFF);
        b.disc(0, 0, radiusGui * k, 0xFF000000 | rgb);
        b.end();
        ps.popPose();
    }

    /** Flèche de manoeuvre (angle en degrés horaires depuis le haut). */
    public static void turnIcon(GuiGraphics gg, double sx, double sy, float angleDeg, int rgb) {
        float k = (float) MapView.guiScale();
        PoseStack ps = pushPhys(gg, sx, sy);
        ps.mulPose(Axis.ZP.rotationDegrees(angleDeg));
        Batch b = begin(gg);
        int col = 0xFF000000 | rgb;
        b.rect(-2.2f * k, -1.5f * k, 2.2f * k, 8f * k, col);
        b.triangleUp(0, -9f * k, 8.5f * k, 6.5f * k, col);
        b.end();
        ps.popPose();
    }

    /** Balise : losange coloré cerclé de blanc, centré sur le point. */
    public static void waypoint(GuiGraphics gg, double sx, double sy, int rgb) {
        float k = (float) MapView.guiScale();
        PoseStack ps = pushPhys(gg, sx, sy);
        Batch b = begin(gg);
        diamond(b, 6.4f * k, 0xFFFFFFFF);
        diamond(b, 4.6f * k, 0xFF000000 | rgb);
        b.disc(0, 0, 1.4f * k, 0xFFFFFFFF);
        b.end();
        ps.popPose();
    }

    private static void diamond(Batch b, float r, int argb) {
        int rows = (int) Math.ceil(r);
        for (int i = -rows; i < rows; i++) {
            float hw = r - Math.abs(i + 0.5f);
            if (hw > 0) b.rect(-hw, i, hw, i + 1, argb);
        }
    }

    /** Autre joueur : pastille colorée cerclée de blanc. */
    public static void playerDot(GuiGraphics gg, double sx, double sy, int rgb) {
        float k = (float) MapView.guiScale();
        PoseStack ps = pushPhys(gg, sx, sy);
        Batch b = begin(gg);
        b.disc(0, 0, 5.6f * k, 0x55000000);
        b.disc(0, 0, 4.8f * k, 0xFFFFFFFF);
        b.disc(0, 0, 3.4f * k, 0xFF000000 | rgb);
        b.end();
        ps.popPose();
    }

    /** Couleur stable d'un joueur d'après son pseudo. */
    public static int colorFor(String name) {
        int[] pal = Waypoints.PALETTE;
        return pal[(name.hashCode() & 0x7fffffff) % pal.length];
    }
}
