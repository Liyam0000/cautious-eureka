package fr.arnisgps.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Écran « Mods > ArnisGPS > Configurer » : thème (Hunter x Hunter, Chainsaw Man, Evangelion...) avec aperçu,
 * couleurs perso pour le thème Classique, interfaces à afficher ou cacher, et réglages principaux du mod.
 * Tout est enregistré tout de suite dans config/arnisgps-client.toml.
 */
public class ConfigScreen extends Screen {
    private static final int PAGES = 6;
    private static final int CARD_H = 34, CARD_GAP = 3;
    private static final int[] QUICK = {0x3B82F6, 0xEF4444, 0x22C55E, 0xA855F7, 0xF59E0B, 0xEC4899,
            0x06B6D4, 0xF2F2F2, 0xFF7A1A, 0x84CC16, 0x14B8A6, 0x6366F1};

    private final Screen parent;
    private int page;
    private Theme hover;
    private EditBox primaryBox;

    public ConfigScreen(Screen parent) {
        super(Component.literal("ArnisGPS"));
        this.parent = parent;
        ThemeImage.ensureFolder();
    }

    private int cw() { return Math.min(158, (width - 24) / 2); }
    private int left() { return width / 2 - cw() - 4; }
    private int right() { return width / 2 + 4; }
    private int top() { return 50; }

    // ---------- construction des pages ----------

    @Override
    protected void init() {
        String[] tabs = {Tr.t("Thème", "Theme"), Tr.t("Couleurs", "Colors"), Tr.t("Interface", "Interface"),
                Tr.t("Mini-carte", "Minimap"), Tr.t("Véhicule", "Vehicle"), "Performance"};
        int tw = Math.min(80, (width - 16) / PAGES - 2), x0 = width / 2 - (tw * PAGES + (PAGES - 1) * 2) / 2;
        for (int i = 0; i < PAGES; i++) {
            final int p = i;
            Button b = Button.builder(Component.literal(tabs[i]), btn -> { page = p; rebuild(); })
                    .bounds(x0 + i * (tw + 2), 24, tw, 20).build();
            b.active = i != page;
            addRenderableWidget(b);
        }
        addRenderableWidget(Button.builder(Component.literal(Tr.t("Terminé", "Done")), b -> onClose())
                .bounds(width / 2 - 40, height - 24, 80, 20).build());

        int l = left(), r = right(), w = cw(), y = top(), s = 24;
        primaryBox = null;
        switch (page) {
            case 0 -> {
                int by = top() + 92;
                toggle(r, by, w, Tr.t("Image en fond", "Background image"), GpsConfig.THEME_IMAGE);
                addRenderableWidget(Button.builder(Component.literal(Tr.t("Dossier des images", "Images folder")),
                        b -> Util.getPlatform().openFile(ThemeImage.folder().toFile()))
                        .bounds(r, by + 22, w, 20).build());
                addRenderableWidget(Button.builder(Component.literal(Tr.t("Recharger les images", "Reload images")),
                        b -> ThemeImage.reload()).bounds(r, by + 44, w, 20).build());
            }
            case 1 -> {
                toggle(l, y, w, Tr.t("Couleurs perso", "Custom colors"), GpsConfig.CUSTOM_COLORS);
                primaryBox = colorBox(l + 90, y + s, w - 90, GpsConfig.COLOR_PRIMARY);
                colorBox(l + 90, y + 2 * s, w - 90, GpsConfig.COLOR_PANEL);
                colorBox(l + 90, y + 3 * s, w - 90, GpsConfig.COLOR_EDGE);
                colorBox(l + 90, y + 4 * s, w - 90, GpsConfig.COLOR_TEXT);
                addRenderableWidget(Button.builder(Component.literal(Tr.t("Réinitialiser", "Reset")), b -> {
                    GpsConfig.COLOR_PRIMARY.set("#3B82F6");
                    GpsConfig.COLOR_PANEL.set("#0F1420");
                    GpsConfig.COLOR_EDGE.set("#2C3855");
                    GpsConfig.COLOR_TEXT.set("#E6ECF5");
                    GpsConfig.CUSTOM_COLORS.set(false);
                    GpsConfig.CUSTOM_COLORS.save();
                    rebuild();
                }).bounds(r, y + 4 * s, w, 20).build());
            }
            case 2 -> {
                toggle(l, y, w, Tr.t("Mini-carte", "Minimap"), GpsConfig.HUD_ENABLED, v -> ArnisGpsClient.hudVisible = v);
                toggle(r, y, w, Tr.t("Tableau de bord", "Dashboard"), GpsConfig.DASH_ENABLED);
                toggle(l, y + s, w, Tr.t("Coordonnées", "Coordinates"), GpsConfig.SHOW_COORDS);
                toggle(r, y + s, w, Tr.t("Vitesse (pastille)", "Speed pill"), GpsConfig.SHOW_SPEED_PILL);
                toggle(l, y + 2 * s, w, Tr.t("Destination", "Destination"), GpsConfig.SHOW_DEST_PILL);
                toggle(r, y + 2 * s, w, Tr.t("Prochaine manoeuvre", "Next turn"), GpsConfig.SHOW_MANEUVER);
                toggle(l, y + 3 * s, w, Tr.t("Rue et ville", "Street and city"), GpsConfig.SHOW_LOCATION);
                toggle(r, y + 3 * s, w, Tr.t("Panneau pilote auto", "Autopilot panel"), GpsConfig.SHOW_AUTOPILOT_HUD);
                toggle(l, y + 4 * s, w, Tr.t("Panneau FPS", "FPS panel"), GpsConfig.PERF_HUD);
                toggle(r, y + 4 * s, w, Tr.t("Tableau de bord à pied", "Dashboard on foot"), GpsConfig.DASH_ON_FOOT);
            }
            case 3 -> {
                toggle(l, y, w, Tr.t("Carte qui tourne", "Rotating map"), GpsConfig.HUD_ROTATE, v -> ArnisGpsClient.rotateMap = v);
                toggle(r, y, w, Tr.t("Animations", "Animations"), GpsConfig.ANIMATIONS);
                slider(l, y + s, w, Tr.t("Taille", "Size"), GpsConfig.HUD_SIZE, 80, 256, null);
                slider(r, y + s, w, "Zoom", GpsConfig.HUD_ZOOM, 12, 19, z -> ArnisGpsClient.hudZoom = z);
                toggle(l, y + 2 * s, w, Tr.t("Zoom auto en roulant", "Auto zoom when driving"), GpsConfig.AUTO_ZOOM);
            }
            case 4 -> {
                slider(l, y, w, Tr.t("Limite km/h (0 = off)", "Speed limit (0 = off)"), GpsConfig.SPEED_LIMIT_KMH, 0, 200, null);
                slider(r, y, w, Tr.t("Pilote auto max km/h", "Autopilot max km/h"), GpsConfig.AUTOPILOT_MAX_KMH, 10, 160, null);
                toggle(l, y + s, w, Tr.t("Autoradio", "Car radio"), GpsConfig.RADIO_ENABLED);
                toggle(r, y + s, w, Tr.t("Radio seulement en véhicule", "Radio only in vehicle"), GpsConfig.RADIO_ONLY_IN_VEHICLE);
                toggle(l, y + 2 * s, w, Tr.t("Emotes", "Emotes"), GpsConfig.EMOTES_ENABLED);
            }
            default -> {
                toggle(l, y, w, Tr.t("Panneau à gauche", "Panel on the left"), GpsConfig.PERF_HUD_LEFT);
                toggle(r, y, w, Tr.t("Distance de rendu auto", "Auto render distance"), GpsConfig.AUTO_RENDER_DISTANCE);
                slider(l, y + s, w, Tr.t("FPS visés", "Target FPS"), GpsConfig.TARGET_FPS, 20, 120, null);
                toggle(r, y + s, w, Tr.t("Heure réelle", "Real-time clock"), GpsConfig.SHOW_TIME);
                toggle(l, y + 2 * s, w, Tr.t("Étoiles filantes", "Shooting stars"), GpsConfig.SHOOTING_STARS);
            }
        }
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    private EditBox colorBox(int x, int y, int w, ForgeConfigSpec.ConfigValue<String> cfg) {
        EditBox box = new EditBox(font, x, y, w, 20, Component.empty());
        box.setMaxLength(7);
        box.setValue(cfg.get());
        box.setResponder(txt -> {
            if (Theme.parseOr(txt, -1) >= 0) {
                String v = txt.trim().startsWith("#") ? txt.trim() : "#" + txt.trim();
                cfg.set(v.toUpperCase());
                GpsConfig.CUSTOM_COLORS.set(true);
            }
        });
        addRenderableWidget(box);
        return box;
    }

    private void toggle(int x, int y, int w, String label, ForgeConfigSpec.BooleanValue v) {
        toggle(x, y, w, label, v, null);
    }

    private void toggle(int x, int y, int w, String label, ForgeConfigSpec.BooleanValue v, Consumer<Boolean> after) {
        Button[] self = new Button[1];
        self[0] = Button.builder(toggleText(label, v.get()), b -> {
            boolean nv = !v.get();
            v.set(nv);
            v.save();
            if (after != null) after.accept(nv);
            self[0].setMessage(toggleText(label, nv));
        }).bounds(x, y, w, 20).build();
        addRenderableWidget(self[0]);
    }

    private static Component toggleText(String label, boolean on) {
        return Component.literal(label + " : " + (on ? "ON" : "OFF"));
    }

    private void slider(int x, int y, int w, String label, ForgeConfigSpec.IntValue v, int min, int max, IntConsumer after) {
        addRenderableWidget(new IntSlider(x, y, w, label, v, min, max, after));
    }

    private static final class IntSlider extends AbstractSliderButton {
        private final String label;
        private final ForgeConfigSpec.IntValue cfg;
        private final int min, max;
        private final IntConsumer after;

        IntSlider(int x, int y, int w, String label, ForgeConfigSpec.IntValue cfg, int min, int max, IntConsumer after) {
            super(x, y, w, 20, Component.empty(), (cfg.get() - min) / (double) (max - min));
            this.label = label;
            this.cfg = cfg;
            this.min = min;
            this.max = max;
            this.after = after;
            updateMessage();
        }

        private int val() { return min + (int) Math.round(value * (max - min)); }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + " : " + val()));
        }

        @Override
        protected void applyValue() {
            int v = val();
            cfg.set(v);
            if (after != null) after.accept(v);
        }

        @Override
        public void onRelease(double mx, double my) {
            super.onRelease(mx, my);
            cfg.save();
        }
    }

    // ---------- affichage ----------

    @Override
    public void render(GuiGraphics gg, int mx, int my, float pt) {
        Theme cur = Theme.cur();
        gg.fill(0, 0, width, height, 0xFF000000 | (cur.bezel & 0x00FFFFFF));
        if (GpsConfig.THEME_IMAGE.get()) {
            ThemeImage.Tex t = ThemeImage.get(cur);
            if (t != null) {
                float scale = Math.max(width / (float) t.w(), height / (float) t.h());
                int sw = Math.min(t.w(), Math.round(width / scale)), sh = Math.min(t.h(), Math.round(height / scale));
                gg.blit(t.rl(), 0, 0, width, height, (t.w() - sw) / 2f, (t.h() - sh) / 2f, sw, sh, t.w(), t.h());
                gg.fill(0, 0, width, height, 0xB0000000 | (cur.bezel & 0x00FFFFFF));
            }
        }
        cur.drawPattern(gg, 0, 0, width, height);
        gg.fill(0, 0, width, 20, 0xCC000000 | (cur.bezel & 0x00FFFFFF));
        gg.fill(0, 20, width, 21, cur.edge);
        gg.drawCenteredString(font, Component.literal(Tr.t("ArnisGPS — Configuration", "ArnisGPS — Settings")),
                width / 2, 6, cur.textMain);

        hover = null;
        if (page == 0) drawThemePage(gg, mx, my);
        else if (page == 1) drawColorsPage(gg, cur);
        super.render(gg, mx, my, pt);
    }

    private void drawColorsPage(GuiGraphics gg, Theme cur) {
        int l = left(), y = top(), s = 24;
        String[] names = {Tr.t("Principale", "Main"), Tr.t("Fond", "Background"), Tr.t("Contour", "Outline"),
                Tr.t("Texte", "Text")};
        int[] cols = {cur.primary, cur.panel | 0xFF000000, cur.edge, cur.textMain};
        for (int i = 0; i < 4; i++) {
            gg.drawString(font, names[i], l + 2, y + s * (i + 1) + 6, cur.textMain, false);
            gg.fill(l + 70, y + s * (i + 1) + 4, l + 84, y + s * (i + 1) + 16, cols[i] | 0xFF000000);
        }
        int r = right();
        gg.drawString(font, Tr.t("Couleurs rapides (principale)", "Quick colors (main)"), r, y + 6, cur.textDim, false);
        int sw = Math.min(22, (cw() - 5 * 3) / 6);
        for (int i = 0; i < QUICK.length; i++) {
            int sx = r + (i % 6) * (sw + 3), sy = y + 18 + (i / 6) * (sw + 3);
            gg.fill(sx - 1, sy - 1, sx + sw + 1, sy + sw + 1, cur.edge);
            gg.fill(sx, sy, sx + sw, sy + sw, 0xFF000000 | QUICK[i]);
        }
        if (!"DEFAULT".equals(GpsConfig.THEME.get())) {
            gg.drawString(font, Tr.t("S'applique au thème Classique.", "Applies to the Classic theme."),
                    l, y + 5 * s + 8, cur.amber, false);
        }
        gg.drawString(font, Tr.t("Format #RRGGBB, par ex. #FF7A1A", "Format #RRGGBB, e.g. #FF7A1A"),
                l, y + 5 * s + 20, cur.textDim, false);
    }

    private void drawThemePage(GuiGraphics gg, int mx, int my) {
        Theme cur = Theme.cur();
        int cw = cw();
        int x = left(), y = top();
        for (int i = 0; i < Theme.ALL.length; i++) {
            Theme t = Theme.ALL[i];
            int cy = y + i * (CARD_H + CARD_GAP);
            boolean on = t.id.equals(cur.id);
            boolean hov = mx >= x && mx < x + cw && my >= cy && my < cy + CARD_H;
            if (hov) hover = t;
            gg.fill(x, cy, x + cw, cy + CARD_H, t.bezel | 0xFF000000);
            t.drawPattern(gg, x, cy, cw, CARD_H);
            int border = on ? t.primary : hov ? t.edge : (t.edge & 0x00FFFFFF) | 0x80000000;
            frame(gg, x, cy, cw, CARD_H, border, on ? 2 : 1);
            gg.drawString(font, font.plainSubstrByWidth(t.name(), cw - 24), x + 8, cy + 5, t.textMain, false);
            gg.drawString(font, font.plainSubstrByWidth(t.desc(), cw - 16), x + 8, cy + 16, t.textDim, false);
            int sx = x + 8;
            for (int c : new int[] {t.primary, t.amber, t.red, t.edge, t.textMain}) {
                gg.fill(sx, cy + 26, sx + 12, cy + 30, c | 0xFF000000);
                sx += 15;
            }
            if (on) gg.drawString(font, "*", x + cw - 12, cy + 5, t.primary, false);
        }
        drawPreview(gg, hover != null ? hover : cur, right(), y, cw, 88);
    }

    /** Petit tableau de bord d'exemple aux couleurs du thème. */
    private void drawPreview(GuiGraphics gg, Theme t, int x, int y, int w, int h) {
        gg.fill(x, y, x + w, y + h, t.panel);
        t.drawPattern(gg, x, y, w, h);
        frame(gg, x, y, w, h, t.edge, 1);
        gg.drawString(font, "52", x + 8, y + 7, t.textMain, false);
        gg.drawString(font, "km/h", x + 26, y + 7, t.textDim, false);
        int segs = 14, step = Math.max(4, (w - 16) / segs), bx = x + 8, by = y + 20;
        for (int i = 0; i < segs; i++) {
            int col = i >= 9 ? t.track : i >= 8 ? t.red : i >= 6 ? t.amber : t.primary;
            gg.fill(bx + i * step, by, bx + i * step + step - 2, by + 5, col | 0xFF000000);
        }
        gg.drawString(font, Tr.t("Rue de Rivoli, Paris", "Rivoli Street, Paris"), x + 8, y + 31, t.textMain, false);
        gg.drawString(font, "N 214°  -  36 m", x + 8, y + 42, t.textDim, false);
        gg.drawString(font, "Troll FM", x + 8, y + 53, t.radioOn, false);
        gg.drawString(font, "> 120 m  -  4 min", x + 8, y + 64, t.textInfo, false);
        gg.fill(x + 8, y + 78, x + w - 8, y + 82, t.track | 0xFF000000);
        gg.fill(x + 8, y + 78, x + 8 + (w - 16) * 6 / 10, y + 82, t.primary | 0xFF000000);
    }

    private static void frame(GuiGraphics gg, int x, int y, int w, int h, int color, int th) {
        gg.fill(x, y, x + w, y + th, color);
        gg.fill(x, y + h - th, x + w, y + h, color);
        gg.fill(x, y, x + th, y + h, color);
        gg.fill(x + w - th, y, x + w, y + h, color);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (page == 0 && button == 0) {
            int x = left(), y = top(), cw = cw();
            for (int i = 0; i < Theme.ALL.length; i++) {
                int cy = y + i * (CARD_H + CARD_GAP);
                if (mx >= x && mx < x + cw && my >= cy && my < cy + CARD_H) {
                    Theme.select(Theme.ALL[i]);
                    return true;
                }
            }
        }
        if (page == 1 && button == 0) {
            int r = right(), y = top();
            int sw = Math.min(22, (cw() - 5 * 3) / 6);
            for (int i = 0; i < QUICK.length; i++) {
                int sx = r + (i % 6) * (sw + 3), sy = y + 18 + (i / 6) * (sw + 3);
                if (mx >= sx && mx < sx + sw && my >= sy && my < sy + sw) {
                    String hex = String.format("#%06X", QUICK[i]);
                    GpsConfig.COLOR_PRIMARY.set(hex);
                    GpsConfig.CUSTOM_COLORS.set(true);
                    GpsConfig.CUSTOM_COLORS.save();
                    if (primaryBox != null) primaryBox.setValue(hex);
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void removed() {
        GpsConfig.THEME.save();   // enregistre aussi les couleurs saisies à la main
        super.removed();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
