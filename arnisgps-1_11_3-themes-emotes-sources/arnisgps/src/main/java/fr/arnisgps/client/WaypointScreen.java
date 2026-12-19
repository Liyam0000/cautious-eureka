package fr.arnisgps.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Création d'une balise : nom + couleur. */
public class WaypointScreen extends Screen {
    private final Screen parent;
    private final double lat, lon;
    private EditBox nameBox;
    private int colorIdx;
    private int swatchX, swatchY;
    private static final int SW = 18, GAP = 6;

    public WaypointScreen(Screen parent, double lat, double lon) {
        super(Component.translatable("gui.arnisgps.wp_title"));
        this.parent = parent;
        this.lat = lat;
        this.lon = lon;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        nameBox = new EditBox(font, cx - 100, height / 2 - 34, 200, 20, Component.translatable("gui.arnisgps.wp_name"));
        nameBox.setHint(Component.translatable("gui.arnisgps.wp_name_hint"));
        nameBox.setMaxLength(32);
        addRenderableWidget(nameBox);
        setInitialFocus(nameBox);
        swatchX = cx - (Waypoints.PALETTE.length * (SW + GAP) - GAP) / 2;
        swatchY = height / 2 - 6;
        addRenderableWidget(Button.builder(Component.translatable("gui.arnisgps.wp_save"), b -> save())
                .bounds(cx - 100, height / 2 + 26, 98, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.arnisgps.wp_cancel"), b -> onClose())
                .bounds(cx + 2, height / 2 + 26, 98, 20).build());
    }

    private void save() {
        String n = nameBox.getValue().trim();
        if (n.isEmpty()) n = Component.translatable("gui.arnisgps.wp_default", Waypoints.INSTANCE.forWorld(ArnisGpsClient.worldKey()).size() + 1).getString();
        Waypoints.INSTANCE.add(new Waypoints.Waypoint(n, lat, lon, Waypoints.PALETTE[colorIdx], ArnisGpsClient.worldKey()));
        onClose();
    }

    @Override
    public void render(GuiGraphics gg, int mx, int my, float pt) {
        renderBackground(gg);
        gg.drawCenteredString(font, title, width / 2, height / 2 - 60, 0xFFFFFFFF);
        for (int i = 0; i < Waypoints.PALETTE.length; i++) {
            int x = swatchX + i * (SW + GAP);
            gg.fill(x - 2, swatchY - 2, x + SW + 2, swatchY + SW + 2, i == colorIdx ? 0xFFFFFFFF : 0x66000000);
            gg.fill(x, swatchY, x + SW, swatchY + SW, 0xFF000000 | Waypoints.PALETTE[i]);
        }
        super.render(gg, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && my >= swatchY && my < swatchY + SW) {
            for (int i = 0; i < Waypoints.PALETTE.length; i++) {
                int x = swatchX + i * (SW + GAP);
                if (mx >= x && mx < x + SW) {
                    colorIdx = i;
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { save(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
