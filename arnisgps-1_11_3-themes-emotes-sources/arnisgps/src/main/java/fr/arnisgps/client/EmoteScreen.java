package fr.arnisgps.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Roue d'emotes (touche = par défaut) : survolez une emote et cliquez, ou tapez son chiffre (1 à 8).
 * Le centre arrête l'emote en cours. Clic droit / Échap / la même touche : fermer.
 */
public class EmoteScreen extends Screen {
    private static final float RING = 66f, SLOT = 19f, CENTER = 21f;

    public EmoteScreen() {
        super(Component.translatable("screen.arnisgps.emotes"));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private int cx() { return width / 2; }
    private int cy() { return height / 2; }

    private float slotX(int i) { return cx() + (float) Math.sin(Math.toRadians(i * 360.0 / Emotes.LIST.length)) * RING; }
    private float slotY(int i) { return cy() - (float) Math.cos(Math.toRadians(i * 360.0 / Emotes.LIST.length)) * RING; }

    /** -2 = rien, -1 = centre (arrêter), sinon numéro de l'emote sous la souris. */
    private int hover(double mx, double my) {
        double dx = mx - cx(), dy = my - cy();
        double d = Math.hypot(dx, dy);
        if (d <= CENTER + 4) return -1;
        if (d > RING + SLOT + 40) return -2;
        double ang = Math.toDegrees(Math.atan2(dx, -dy));   // degrés horaires depuis le haut
        int n = Emotes.LIST.length;
        return ((int) Math.round(ang / (360.0 / n)) % n + n) % n;
    }

    @Override
    public void render(GuiGraphics gg, int mx, int my, float pt) {
        int h = hover(mx, my);
        int n = Emotes.LIST.length;
        GpsDraw.Batch b = GpsDraw.begin(gg);
        b.disc(cx(), cy(), RING + SLOT + 12f, 0x88000000);
        b.disc(cx(), cy(), CENTER, h == -1 ? Theme.cur().stop : Theme.cur().track);
        for (int i = 0; i < n; i++) {
            boolean on = i == h;
            b.disc(slotX(i), slotY(i), on ? SLOT + 3f : SLOT, on ? Theme.cur().primary : Theme.cur().panel);
        }
        b.end();

        Font f = font;
        String stop = Component.translatable("gui.arnisgps.emote.stop").getString();
        gg.drawString(f, stop, cx() - f.width(stop) / 2, cy() - 4, 0xFFFFFFFF, false);
        for (int i = 0; i < n; i++) {
            float x = slotX(i), y = slotY(i);
            String num = Integer.toString(i + 1);
            gg.drawString(f, num, Math.round(x - f.width(num) / 2f), Math.round(y - 4), 0xFFFFFFFF, false);
            String name = Component.translatable("gui.arnisgps.emote." + Emotes.LIST[i].key).getString();
            int w = f.width(name);
            int tx;
            if (x > cx() + 8) tx = Math.round(x + SLOT + 5);
            else if (x < cx() - 8) tx = Math.round(x - SLOT - 5 - w);
            else tx = Math.round(x - w / 2f);
            int ty = Math.round(y - 4);
            if (Math.abs(x - cx()) <= 8) ty = y < cy() ? Math.round(y - SLOT - 12) : Math.round(y + SLOT + 4);
            gg.drawString(f, name, tx, ty, i == h ? 0xFFFFFFFF : Theme.cur().textDim, false);
        }
        gg.drawCenteredString(f, title, cx(), cy() + (int) RING + (int) SLOT + 24, 0xFF9FB4D6);
        super.render(gg, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 1) {
            onClose();
            return true;
        }
        if (button == 0) {
            int h = hover(mx, my);
            if (h == -1) {
                onClose();
                Emotes.stop(minecraft);
                return true;
            }
            if (h >= 0) {
                onClose();
                Emotes.start(minecraft, h);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key >= 49 && key < 49 + Emotes.LIST.length) {            // touches 1 à 8
            onClose();
            Emotes.start(minecraft, key - 49);
            return true;
        }
        if (ArnisGpsClient.EMOTE_MENU.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
