package fr.arnisgps.client;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.arnisgps.geo.GeoMath;
import fr.arnisgps.geo.RouteData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * Affichage du pilote automatique, en haut au centre de l'écran : grande flèche de la prochaine manoeuvre,
 * distance avant de tourner, consigne + nom de la rue, puis distance restante, durée et vitesse.
 * Visible seulement quand la voiture est réellement pilotée.
 */
public final class AutoPilotHud {

    private AutoPilotHud() {}

    public static void render(ForgeGui gui, GuiGraphics gg, float partialTick, int sw, int sh) {
        Minecraft mc = Minecraft.getInstance();
        if (!GpsConfig.SHOW_AUTOPILOT_HUD.get() || !AutoPilot.engaged() || mc.player == null || mc.options.hideGui || mc.options.renderDebug) return;
        Font font = mc.font;
        RouteManager rm = RouteManager.INSTANCE;

        String big, line2;
        float angle = 0f;
        boolean near = false;
        RouteData.Step step = rm.ready() ? rm.nextStep() : null;
        if (!rm.ready()) {
            big = "--";
            line2 = Component.translatable("gui.arnisgps.route_loading").getString();
        } else if (step != null) {
            double d = rm.distanceTo(step);
            big = GeoMath.formatDistance(d);
            String street = step.name() == null ? "" : step.name();
            String instr = Component.translatable(step.langKey()).getString();
            line2 = street.isEmpty() ? instr : instr + " \u00B7 " + street;
            angle = (float) step.angle();
            near = d < 60;
        } else {
            big = GeoMath.formatDistance(rm.remainingMeters());
            line2 = Component.translatable("gui.arnisgps.turn.straight").getString();
        }
        if (font.width(line2) > 190) line2 = font.plainSubstrByWidth(line2, 184) + "...";

        double kmh = AutoPilot.speedBlocksPerTick() * 20.0 * 3.6 * ArnisGpsClient.metersPerBlock();
        StringBuilder bottom = new StringBuilder(Component.translatable("gui.arnisgps.autopilot.title").getString());
        if (rm.ready()) {
            bottom.append(" \u00B7 ").append(GeoMath.formatDistance(rm.remainingMeters()));
            if (rm.remainingSeconds() > 0) bottom.append(" \u00B7 ").append(GeoMath.formatDuration(rm.remainingSeconds()));
        }
        bottom.append(" \u00B7 ").append(Math.round(kmh)).append(" km/h");
        String bottomText = bottom.toString();

        float bigScale = 1.6f;
        int textW = Math.max(Math.max(Math.round(font.width(big) * bigScale), font.width(line2)), font.width(bottomText));
        int w = 46 + textW + 12, h = 46;
        int x = (sw - w) / 2, y = 8;

        GpsDraw.Batch b = GpsDraw.begin(gg);
        b.color(Theme.cur().panel);
        Shapes.roundRect(b, x, y, w, h, 9);
        b.color(near ? Theme.cur().primary : Theme.cur().track);
        Shapes.roundRect(b, x + 5, y + 5, 36, 36, 8);
        b.end();

        // grande flèche (l'icône normale fait ~17 px : on l'agrandit)
        PoseStack ps = gg.pose();
        ps.pushPose();
        ps.translate(x + 23f, y + 23f, 0f);
        ps.scale(1.8f, 1.8f, 1f);
        GpsDraw.turnIcon(gg, 0, 0, angle, 0xFFFFFF);
        ps.popPose();

        ps.pushPose();
        ps.translate(x + 48f, y + 6f, 0f);
        ps.scale(bigScale, bigScale, 1f);
        gg.drawString(font, big, 0, 0, 0xFFFFFFFF, false);
        ps.popPose();
        gg.drawString(font, line2, x + 48, y + 22, Theme.cur().textMain, false);
        gg.drawString(font, bottomText, x + 48, y + 33, Theme.cur().textDim, false);
    }
}
