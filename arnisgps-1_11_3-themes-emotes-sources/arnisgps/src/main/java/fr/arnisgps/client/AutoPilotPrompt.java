package fr.arnisgps.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Petite fenêtre « Démarrer le pilote automatique ? » (Oui / Non), ouverte quand l'itinéraire est prêt. */
public class AutoPilotPrompt extends Screen {
    private static final int W = 190, H = 70;
    private boolean answered;

    public AutoPilotPrompt() {
        super(Component.translatable("screen.arnisgps.autopilot_prompt"));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        int x = width / 2 - W / 2, y = height / 2 - H / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.arnisgps.autopilot.prompt.yes"), b -> answer(true))
                .bounds(x + 10, y + H - 26, 80, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.arnisgps.autopilot.prompt.no"), b -> answer(false))
                .bounds(x + W - 90, y + H - 26, 80, 20).build());
    }

    private void answer(boolean yes) {
        if (answered) return;
        answered = true;
        Minecraft mc = Minecraft.getInstance();
        onClose();
        if (yes) AutoPilot.confirmStart(mc);
        else AutoPilot.declineStart(mc);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 257 || key == 335) { answer(true); return true; }   // Entrée
        if (key == 256) { answer(false); return true; }                // Échap
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics gg, int mx, int my, float pt) {
        int x = width / 2 - W / 2, y = height / 2 - H / 2;
        gg.fill(x, y, x + W, y + H, 0xE0101520);
        gg.renderOutline(x, y, W, H, 0xFF4A90E2);
        String t = title.getString();
        gg.drawString(font, t, width / 2 - font.width(t) / 2, y + 9, 0xFFFFFFFF, false);
        String sub = Component.translatable("gui.arnisgps.autopilot.prompt.sub").getString();
        for (var l : font.split(Component.literal(sub), W - 20)) {
            gg.drawString(font, l, x + 10, y + 24, 0xFFB0B8C8, false);
            break;
        }
        super.render(gg, mx, my, pt);
    }

    /** Fermée par un clic ailleurs / autre cause sans réponse : on considère « Non » pour ne pas laisser un pilote en attente. */
    @Override
    public void removed() {
        if (!answered) {
            answered = true;
            AutoPilot.declineStart(Minecraft.getInstance());
        }
    }
}
