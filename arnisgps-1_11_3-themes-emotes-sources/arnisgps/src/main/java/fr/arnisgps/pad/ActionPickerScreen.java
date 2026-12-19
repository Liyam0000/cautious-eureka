package fr.arnisgps.pad;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Choix de l'action d'une entrée de la manette : aucune, une action intégrée, n'importe quelle touche
 * des Contrôles du jeu (y compris celles des autres mods) ou une touche du clavier à simuler.
 */
public class ActionPickerScreen extends Screen {
    private record Entry(String value, Component label) {}

    private final Screen parent;
    private final boolean vehicle;
    private final PadInput input;
    private final List<Entry> all = new ArrayList<>();
    private List<Entry> shown = new ArrayList<>();
    private Button[] rows = new Button[0];
    private EditBox filter;
    private Button keyBtn;
    private Button prevBtn;
    private Button nextBtn;
    private int page;
    private int perPage = 6;
    private boolean listening;
    private String filterText = "";

    public ActionPickerScreen(Screen parent, boolean vehicle, PadInput input) {
        super(Component.translatable("pad.arnisgps.picker.title"));
        this.parent = parent;
        this.vehicle = vehicle;
        this.input = input;
    }

    @Override
    protected void init() {
        all.clear();
        all.add(new Entry("none", Component.translatable("pad.arnisgps.action.none")));
        for (PadAction.Builtin b : PadAction.Builtin.values()) {
            all.add(new Entry(b.id(), Component.translatable("pad.arnisgps.action." + b.id())));
        }
        KeyMapping[] maps = Arrays.copyOf(minecraft.options.keyMappings, minecraft.options.keyMappings.length);
        Arrays.sort(maps, Comparator.comparing((KeyMapping m) -> m.getCategory()).thenComparing(KeyMapping::getName));
        for (KeyMapping m : maps) {
            all.add(new Entry("bind:" + m.getName(),
                    Component.translatable(m.getName()).append(Component.literal("  (")
                            .append(Component.translatable(m.getCategory())).append(Component.literal(")")))));
        }

        int cx = width / 2;
        filter = new EditBox(font, cx - 150, 30, 300, 18, Component.translatable("pad.arnisgps.picker.filter"));
        filter.setHint(Component.translatable("pad.arnisgps.picker.filter"));
        filter.setValue(filterText);
        filter.setResponder(s -> { filterText = s; page = 0; refresh(); });
        addRenderableWidget(filter);

        keyBtn = Button.builder(keyLabel(), b -> {
            listening = !listening;
            filter.setFocused(false);
            b.setMessage(keyLabel());
        }).bounds(cx - 150, 52, 300, 20).build();
        addRenderableWidget(keyBtn);

        int top = 76;
        perPage = Math.max(3, (height - 34 - top) / 22);
        rows = new Button[perPage];
        for (int i = 0; i < perPage; i++) {
            final int idx = i;
            rows[i] = Button.builder(Component.empty(), b -> {
                int n = page * perPage + idx;
                if (n < shown.size()) choose(shown.get(n).value());
            }).bounds(cx - 150, top + i * 22, 300, 20).build();
            addRenderableWidget(rows[i]);
        }

        prevBtn = Button.builder(Component.literal("<"), b -> { page--; refresh(); })
                .bounds(cx - 150, height - 26, 20, 20).build();
        nextBtn = Button.builder(Component.literal(">"), b -> { page++; refresh(); })
                .bounds(cx + 130, height - 26, 20, 20).build();
        addRenderableWidget(prevBtn);
        addRenderableWidget(nextBtn);
        addRenderableWidget(Button.builder(Component.translatable("pad.arnisgps.back"), b -> onClose())
                .bounds(cx - 100, height - 26, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("pad.arnisgps.reset"), b -> {
            GamepadConfig.reset(vehicle, input);
            minecraft.setScreen(parent);
        }).bounds(cx + 2, height - 26, 98, 20).build());
        refresh();
    }

    private Component keyLabel() {
        return Component.translatable(listening ? "pad.arnisgps.picker.key_listening" : "pad.arnisgps.picker.key");
    }

    private void refresh() {
        String q = filterText.toLowerCase(Locale.ROOT).trim();
        shown = new ArrayList<>();
        for (Entry e : all) {
            if (q.isEmpty() || e.label().getString().toLowerCase(Locale.ROOT).contains(q)) shown.add(e);
        }
        int pages = Math.max(1, (shown.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        String current = GamepadConfig.raw(vehicle, input).trim();
        for (int i = 0; i < rows.length; i++) {
            int n = page * perPage + i;
            if (n < shown.size()) {
                Entry e = shown.get(n);
                rows[i].visible = true;
                rows[i].setMessage(e.value().equalsIgnoreCase(current) ? Component.literal("> ").append(e.label()) : e.label());
            } else {
                rows[i].visible = false;
            }
        }
        prevBtn.active = page > 0;
        nextBtn.active = page < pages - 1;
    }

    private void choose(String value) {
        GamepadConfig.set(vehicle, input, value);
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics gg, int mx, int my, float pt) {
        renderBackground(gg);
        gg.drawCenteredString(font, Component.translatable("pad.arnisgps.picker.for",
                Component.translatable(input.langKey()),
                Component.translatable(vehicle ? "pad.arnisgps.tab.vehicle" : "pad.arnisgps.tab.foot")), width / 2, 12, 0xFFFFFFFF);
        super.render(gg, mx, my, pt);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (listening) {
            listening = false;
            keyBtn.setMessage(keyLabel());
            if (key == GLFW.GLFW_KEY_ESCAPE) return true; // annuler l'écoute
            choose("key:" + InputConstants.getKey(key, scan).getName());
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (listening) return true; // ne pas écrire la touche dans le filtre
        return super.charTyped(c, mods);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
