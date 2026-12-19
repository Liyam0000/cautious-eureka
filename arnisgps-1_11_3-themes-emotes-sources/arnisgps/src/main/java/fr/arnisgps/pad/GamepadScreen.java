package fr.arnisgps.pad;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Réglage de la manette en jeu (touche F6). Chaque ligne = une entrée de la manette ; elle s'allume en vert
 * quand vous appuyez dessus, ce qui permet de trouver le bon bouton sans deviner. Clic sur la ligne = choisir son action.
 */
public class GamepadScreen extends Screen {
    private static final int ROW_H = 22;
    private final Screen parent;
    private boolean vehicleTab;
    private int page;
    private int perPage = 6;
    private int rowTop = 58;

    public GamepadScreen(Screen parent) {
        super(Component.translatable("screen.arnisgps.pad_title"));
        this.parent = parent;
    }

    private static Component onOff(boolean v) {
        return Component.translatable(v ? "pad.arnisgps.on" : "pad.arnisgps.off");
    }

    @Override
    protected void init() {
        int cx = width / 2;
        PadInput[] all = PadInput.values();
        perPage = Math.max(3, (height - 56 - rowTop) / ROW_H);
        int pages = (all.length + perPage - 1) / perPage;
        page = Math.max(0, Math.min(page, pages - 1));

        // onglets À pied / En véhicule
        addRenderableWidget(Button.builder(tabLabel(false), b -> { vehicleTab = false; page = 0; rebuildWidgets(); })
                .bounds(cx - 160, 30, 100, 20).build());
        addRenderableWidget(Button.builder(tabLabel(true), b -> { vehicleTab = true; page = 0; rebuildWidgets(); })
                .bounds(cx - 56, 30, 100, 20).build());

        // pages
        Button prev = Button.builder(Component.literal("<"), b -> { page--; rebuildWidgets(); })
                .bounds(cx + 92, 30, 20, 20).build();
        Button next = Button.builder(Component.literal(">"), b -> { page++; rebuildWidgets(); })
                .bounds(cx + 140, 30, 20, 20).build();
        prev.active = page > 0;
        next.active = page < pages - 1;
        addRenderableWidget(prev);
        addRenderableWidget(next);

        // lignes
        int from = page * perPage;
        for (int k = 0; k < perPage && from + k < all.length; k++) {
            PadInput in = all[from + k];
            int y = rowTop + k * ROW_H;
            addRenderableWidget(Button.builder(GamepadConfig.action(vehicleTab, in).label(),
                            b -> minecraft.setScreen(new ActionPickerScreen(this, vehicleTab, in)))
                    .bounds(cx + 2, y, 158, 20).build());
        }

        // réglages
        int y1 = height - 50, y2 = height - 26, w = 104;
        addRenderableWidget(Button.builder(Component.translatable("pad.arnisgps.opt.enabled", onOff(GamepadConfig.ENABLED.get())), b -> {
            boolean v = !GamepadConfig.ENABLED.get();
            GamepadConfig.ENABLED.set(v);
            GamepadConfig.ENABLED.save();
            b.setMessage(Component.translatable("pad.arnisgps.opt.enabled", onOff(v)));
        }).bounds(cx - 160, y1, w, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("pad.arnisgps.opt.sens", GamepadConfig.LOOK_SENSITIVITY.get()), b -> {
            int v = GamepadConfig.LOOK_SENSITIVITY.get() % 10 + 1;
            GamepadConfig.LOOK_SENSITIVITY.set(v);
            GamepadConfig.LOOK_SENSITIVITY.save();
            b.setMessage(Component.translatable("pad.arnisgps.opt.sens", v));
        }).bounds(cx - 160 + w + 4, y1, w, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("pad.arnisgps.opt.invert", onOff(GamepadConfig.INVERT_Y.get())), b -> {
            boolean v = !GamepadConfig.INVERT_Y.get();
            GamepadConfig.INVERT_Y.set(v);
            GamepadConfig.INVERT_Y.save();
            b.setMessage(Component.translatable("pad.arnisgps.opt.invert", onOff(v)));
        }).bounds(cx - 160 + 2 * (w + 4), y1, w, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("pad.arnisgps.opt.autorun", onOff(GamepadConfig.AUTO_RUN.get())), b -> {
            boolean v = !GamepadConfig.AUTO_RUN.get();
            GamepadConfig.AUTO_RUN.set(v);
            GamepadConfig.AUTO_RUN.save();
            b.setMessage(Component.translatable("pad.arnisgps.opt.autorun", onOff(v)));
        }).bounds(cx - 160, y2, w, 20).build());
        addRenderableWidget(Button.builder(modeLabel(GamepadConfig.PROFILE_MODE.get()), b -> {
            GamepadConfig.ProfileMode[] v = GamepadConfig.ProfileMode.values();
            GamepadConfig.ProfileMode n = v[(GamepadConfig.PROFILE_MODE.get().ordinal() + 1) % v.length];
            GamepadConfig.PROFILE_MODE.set(n);
            GamepadConfig.PROFILE_MODE.save();
            b.setMessage(modeLabel(n));
        }).bounds(cx - 160 + w + 4, y2, w, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("pad.arnisgps.done"), b -> onClose())
                .bounds(cx - 160 + 2 * (w + 4), y2, w, 20).build());
    }

    private Component tabLabel(boolean vehicle) {
        Component t = Component.translatable(vehicle ? "pad.arnisgps.tab.vehicle" : "pad.arnisgps.tab.foot");
        return vehicle == vehicleTab ? Component.literal("> ").append(t) : t;
    }

    private static Component modeLabel(GamepadConfig.ProfileMode m) {
        return Component.translatable("pad.arnisgps.opt.mode", Component.translatable("pad.arnisgps.mode." + m.name().toLowerCase()));
    }

    @Override
    public void render(GuiGraphics gg, int mx, int my, float pt) {
        renderBackground(gg);
        int cx = width / 2;
        gg.drawCenteredString(font, title, cx, 8, 0xFFFFFFFF);

        // état de la manette
        Component status;
        int color = 0xFFAAAAAA;
        if (GamepadManager.isConnected()) {
            Component prof = Component.translatable(GamepadManager.vehicleProfileActive() ? "pad.arnisgps.tab.vehicle" : "pad.arnisgps.tab.foot");
            status = Component.translatable("pad.arnisgps.status.ok", GamepadManager.padName(), prof);
            color = 0xFF55FF55;
        } else if (!GamepadManager.unmappedName().isEmpty()) {
            status = Component.translatable("pad.arnisgps.status.unmapped", GamepadManager.unmappedName());
            color = 0xFFFFAA00;
        } else {
            status = Component.translatable("pad.arnisgps.status.none");
            color = 0xFFFF7777;
        }
        gg.drawCenteredString(font, status, cx, 19, color);

        // libellés des lignes (verts quand le bouton est appuyé)
        PadInput[] all = PadInput.values();
        int from = page * perPage;
        for (int k = 0; k < perPage && from + k < all.length; k++) {
            PadInput in = all[from + k];
            int y = rowTop + k * ROW_H;
            boolean on = GamepadManager.isDown(in);
            if (on) gg.fill(cx - 162, y - 1, cx, y + 21, 0x6655FF55);
            gg.drawString(font, Component.translatable(in.langKey()), cx - 158, y + 6, on ? 0xFF55FF55 : 0xFFFFFFFF);
        }
        super.render(gg, mx, my, pt);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
