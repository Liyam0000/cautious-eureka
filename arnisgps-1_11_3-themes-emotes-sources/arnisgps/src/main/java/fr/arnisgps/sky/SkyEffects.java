package fr.arnisgps.sky;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import fr.arnisgps.client.GpsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Étoiles filantes : quelques traînées lumineuses dessinées dans le ciel la nuit (overworld).
 * Coût négligeable (un seul petit lot de quads, 0 texture, 0 mémoire supplémentaire).
 */
public final class SkyEffects {
    private static final double R = 100.0;          // rayon de la sphère céleste (unités du jeu)
    private static final Random RNG = new Random();
    private static final List<Meteor> METEORS = new ArrayList<>();
    private static long nextSpawnNs;

    private static final class Meteor {
        double[] head, tan;
        double speed, trail, life;
        long startNs;
        float r, g, b;
    }

    private SkyEffects() {}

    public static void init() {
        MinecraftForge.EVENT_BUS.addListener(SkyEffects::onRenderLevel);
    }

    private static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || !GpsConfig.SHOOTING_STARS.get()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || level.dimension() != Level.OVERWORLD) {
            METEORS.clear();
            return;
        }
        float night = Mth.clamp(level.getStarBrightness(e.getPartialTick()) * 2f, 0f, 1f); // 0 = jour, 1 = nuit noire
        long now = System.nanoTime();

        if (night > 0.35f && now >= nextSpawnNs && METEORS.size() < 3) {
            spawn(now);
            double avg = GpsConfig.METEOR_INTERVAL.get();
            nextSpawnNs = now + (long) ((0.4 + RNG.nextDouble() * 1.2) * avg * 1e9);
        }
        METEORS.removeIf(m -> (now - m.startNs) / 1e9 > m.life);
        if (METEORS.isEmpty() || night <= 0.02f) return;

        Matrix4f pose = e.getPoseStack().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE); // additif
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        for (Meteor m : METEORS) {
            double s = (now - m.startNs) / 1e9;
            double frac = Mth.clamp(s / m.life, 0, 1);
            float alpha = (float) Math.sin(Math.PI * frac) * night;     // apparition et disparition en fondu
            double ang = m.speed * s;
            double[] h = MeteorMath.at(m.head, m.tan, ang);
            double[] t = MeteorMath.at(m.head, m.tan, ang - m.trail);
            double[] d = {h[0] - t[0], h[1] - t[1], h[2] - t[2]};
            double[] perp = MeteorMath.normalize(MeteorMath.cross(d, h)); // la bande fait face à la caméra (centre du ciel)
            double wh = 0.45, wt = 0.03;                                   // largeur à la tête / à la queue
            vertex(bb, pose, h, perp, wh, m.r, m.g, m.b, alpha);
            vertex(bb, pose, h, perp, -wh, m.r, m.g, m.b, alpha);
            vertex(bb, pose, t, perp, -wt, m.r, m.g, m.b, 0f);
            vertex(bb, pose, t, perp, wt, m.r, m.g, m.b, 0f);
        }
        BufferUploader.drawWithShader(bb.end());

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void vertex(BufferBuilder bb, Matrix4f pose, double[] p, double[] perp, double w,
                               float r, float g, float b, float a) {
        float x = (float) (p[0] * R + perp[0] * w);
        float y = (float) (p[1] * R + perp[1] * w);
        float z = (float) (p[2] * R + perp[2] * w);
        bb.vertex(pose, x, y, z).color(r, g, b, a).endVertex();
    }

    private static void spawn(long now) {
        Meteor m = new Meteor();
        m.head = MeteorMath.spawnHead(RNG);
        m.tan = MeteorMath.spawnTangent(RNG, m.head);
        m.speed = 0.55 + RNG.nextDouble() * 0.5;       // rad/s (~30 à 60 °/s)
        m.trail = 0.10 + RNG.nextDouble() * 0.10;      // longueur de la traînée (rad)
        m.life = 0.8 + RNG.nextDouble() * 0.9;
        m.startNs = now;
        float tint = RNG.nextFloat();                   // blanc chaud -> blanc bleuté
        m.r = 1.0f - 0.12f * tint;
        m.g = 0.96f - 0.04f * tint;
        m.b = 0.88f + 0.12f * tint;
        METEORS.add(m);
    }
}
