package fr.arnisgps.pad;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import fr.arnisgps.client.ArnisGpsClient;
import fr.arnisgps.client.GpsScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.event.TickEvent;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Manette (Switch Pro, Joy-Con, Xbox, PlayStation... tout ce que GLFW reconnaît comme « gamepad »).
 * <p>
 * Principe : chaque entrée de la manette déclenche une action (voir {@link PadAction}). Les actions de type
 * « touche » appuient sur la vraie touche du jeu (ou d'un mod), donc tout ce qui lit les touches Minecraft/Forge
 * (marcher, courir, sauter, véhicules MTS...) réagit comme au clavier. Le stick droit tourne la caméra.
 * Deux profils : à pied et en véhicule (choisi automatiquement quand on est assis).
 */
public final class GamepadManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String CAT = "key.categories.arnisgps";
    public static final KeyMapping OPEN_SETTINGS = new KeyMapping("key.arnisgps.pad_settings",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F6, CAT);
    public static final KeyMapping TOGGLE_PAD = new KeyMapping("key.arnisgps.pad_toggle",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_END, CAT);

    private static final PadInput[] INPUTS = PadInput.values();
    private static final boolean[] down = new boolean[INPUTS.length];
    private static final boolean[] prev = new boolean[INPUTS.length];
    private static final float[] axes = new float[6];

    private static int jid = -1;
    private static String padName = "";
    private static String unmappedName = "";
    private static long nextScanMs;
    private static boolean mappingsApplied;
    private static boolean connected;
    private static boolean vehicleProfile;
    private static boolean lastVeh;
    private static long lastNs;
    private static boolean errorLogged;

    private static final Set<KeyMapping> heldMaps = new HashSet<>();
    private static final Set<InputConstants.Key> heldKeys = new HashSet<>();

    private GamepadManager() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(GamepadManager::onKeys);
        MinecraftForge.EVENT_BUS.addListener(GamepadManager::onRender);
        MinecraftForge.EVENT_BUS.addListener(GamepadManager::onTick);
    }

    // ---- état lisible par l'écran de réglage

    public static boolean isConnected() { return connected; }
    public static String padName() { return padName; }
    /** Nom d'une manette branchée mais non reconnue comme « gamepad » (vide sinon). */
    public static String unmappedName() { return unmappedName; }
    public static boolean isDown(PadInput in) { return down[in.ordinal()]; }
    public static boolean vehicleProfileActive() { return vehicleProfile; }

    // ---- évènements

    private static void onKeys(RegisterKeyMappingsEvent e) {
        e.register(OPEN_SETTINGS);
        e.register(TOGGLE_PAD);
    }

    private static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        while (OPEN_SETTINGS.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new GamepadScreen(null));
        }
        while (TOGGLE_PAD.consumeClick()) {
            boolean on = !GamepadConfig.ENABLED.get();
            GamepadConfig.ENABLED.set(on);
            GamepadConfig.ENABLED.save();
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.translatable(on ? "gui.arnisgps.pad_on" : "gui.arnisgps.pad_off"), true);
            }
        }
    }

    private static void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        try {
            frame();
        } catch (Throwable t) {
            // la manette ne doit jamais faire planter le jeu
            releaseAll();
            if (!errorLogged) {
                errorLogged = true;
                LOGGER.error("Arnis GPS : erreur manette (désactivée pour cette image, message affiché une seule fois)", t);
            }
        }
    }

    // ---- boucle principale (une fois par image affichée : caméra fluide)

    private static void frame() {
        Minecraft mc = Minecraft.getInstance();
        long nowNs = System.nanoTime();
        double dt = lastNs == 0 ? 0 : Math.min(0.1, (nowNs - lastNs) / 1.0e9);
        lastNs = nowNs;

        boolean got = poll();
        if (got != connected) {
            connected = got;
            if (got && mc.player != null) {
                mc.player.displayClientMessage(Component.translatable("gui.arnisgps.pad_connected", padName), true);
            }
        }
        if (!got) {
            releaseAll();
            Arrays.fill(down, false);
            Arrays.fill(prev, false);
            return;
        }

        boolean active = GamepadConfig.ENABLED.get() && mc.player != null && mc.level != null
                && mc.screen == null && mc.isWindowActive();
        if (!active) {
            releaseAll();
            System.arraycopy(down, 0, prev, 0, down.length); // pas d'appui « fantôme » au retour en jeu
            return;
        }

        GamepadConfig.ProfileMode pm = GamepadConfig.PROFILE_MODE.get();
        boolean veh = pm == GamepadConfig.ProfileMode.VEHICLE
                || (pm == GamepadConfig.ProfileMode.AUTO && mc.player.getVehicle() != null);
        if (veh != lastVeh) {
            // on vient de monter / descendre : on lâche tout (sinon un stick ou une gâchette gardé(e) enfoncé(e) fait marcher le perso tout seul)
            releaseAll();
            lastVeh = veh;
        }
        vehicleProfile = veh;

        Options o = mc.options;
        Set<KeyMapping> wantMaps = new HashSet<>();
        Set<InputConstants.Key> wantKeys = new HashSet<>();
        for (PadInput in : INPUTS) {
            int i = in.ordinal();
            if (!down[i]) continue;
            PadAction a = GamepadConfig.action(veh, in);
            switch (a.kind()) {
                case BUILTIN -> {
                    KeyMapping m = a.builtin().mapping(o);
                    if (m != null) wantMaps.add(m);
                    else if (!prev[i]) special(mc, a.builtin()); // une seule fois, à l'appui
                }
                case BIND -> {
                    KeyMapping m = a.findMapping(o);
                    if (m != null) wantMaps.add(m);
                }
                case KEY -> wantKeys.add(a.rawKey());
                default -> { }
            }
        }

        // A pied : courir en poussant le stick gauche à fond
        if (!veh && GamepadConfig.AUTO_RUN.get() && wantMaps.contains(o.keyUp)) {
            double mag = Math.hypot(axes[GLFW.GLFW_GAMEPAD_AXIS_LEFT_X], axes[GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y]);
            if (mag >= GamepadConfig.RUN_THRESHOLD.get()) wantMaps.add(o.keySprint);
        }

        apply(wantMaps, wantKeys);
        System.arraycopy(down, 0, prev, 0, down.length);
        look(mc, dt);
    }

    // ---- lecture de la manette

    private static boolean poll() {
        long now = System.currentTimeMillis();
        if (!mappingsApplied) {
            mappingsApplied = true;
            applyMappings();
        }
        if (jid >= 0 && !(GLFW.glfwJoystickPresent(jid) && GLFW.glfwJoystickIsGamepad(jid))) jid = -1;
        if (jid < 0) {
            if (now < nextScanMs) return false; // on ne cherche qu'une fois par seconde
            nextScanMs = now + 1000;
            scan();
            if (jid < 0) return false;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            GLFWGamepadState st = GLFWGamepadState.malloc(stack);
            if (!GLFW.glfwGetGamepadState(jid, st)) {
                jid = -1;
                return false;
            }
            double thr = GamepadConfig.STICK_THRESHOLD.get();
            for (PadInput in : INPUTS) down[in.ordinal()] = in.read(st, thr);
            for (int i = 0; i < axes.length; i++) axes[i] = st.axes(i);
        }
        return true;
    }

    private static void scan() {
        int want = GamepadConfig.PAD_INDEX.get();
        unmappedName = "";
        for (int i = GLFW.GLFW_JOYSTICK_1; i <= GLFW.GLFW_JOYSTICK_LAST; i++) {
            if (want >= 0 && i != want) continue;
            if (!GLFW.glfwJoystickPresent(i)) continue;
            if (GLFW.glfwJoystickIsGamepad(i)) {
                String n = GLFW.glfwGetGamepadName(i);
                padName = n != null ? n : "?";
                jid = i;
                return;
            }
            String n = GLFW.glfwGetJoystickName(i);
            if (n != null) unmappedName = n;
        }
    }

    private static void applyMappings() {
        List<? extends String> l = GamepadConfig.SDL_MAPPINGS.get();
        if (l.isEmpty()) return;
        ByteBuffer buf = MemoryUtil.memUTF8(String.join("\n", l));
        try {
            if (!GLFW.glfwUpdateGamepadMappings(buf)) {
                LOGGER.warn("Arnis GPS : sdlMappings invalide, ignoré");
            }
        } finally {
            MemoryUtil.memFree(buf);
        }
    }

    // ---- application des actions

    private static void apply(Set<KeyMapping> wantMaps, Set<InputConstants.Key> wantKeys) {
        for (KeyMapping m : wantMaps) {
            if (heldMaps.add(m)) pressMap(m);
            else if (!m.isDown()) m.setDown(true);   // Minecraft a resynchronisé les touches (fermeture de menu...) : on re-appuie
        }
        for (Iterator<KeyMapping> it = heldMaps.iterator(); it.hasNext(); ) {
            KeyMapping m = it.next();
            if (!wantMaps.contains(m)) {
                m.setDown(false);
                it.remove();
            }
        }
        for (InputConstants.Key k : wantKeys) {
            if (heldKeys.add(k)) pressKey(k);
        }
        for (Iterator<InputConstants.Key> it = heldKeys.iterator(); it.hasNext(); ) {
            InputConstants.Key k = it.next();
            if (!wantKeys.contains(k)) {
                releaseKey(k);
                it.remove();
            }
        }
    }

    private static void releaseAll() {
        if (heldMaps.isEmpty() && heldKeys.isEmpty()) return;
        for (KeyMapping m : heldMaps) m.setDown(false);
        heldMaps.clear();
        for (InputConstants.Key k : heldKeys) releaseKey(k);
        heldKeys.clear();
    }

    private static void pressMap(KeyMapping m) {
        m.setDown(true);
        if (!m.isUnbound()) KeyMapping.click(m.getKey()); // pour les actions « un clic » (inventaire, lâcher...)
    }

    private static void pressKey(InputConstants.Key k) {
        KeyMapping.set(k, true);
        KeyMapping.click(k);
        fire(k, GLFW.GLFW_PRESS);
    }

    private static void releaseKey(InputConstants.Key k) {
        KeyMapping.set(k, false);
        fire(k, GLFW.GLFW_RELEASE);
    }

    private static void fire(InputConstants.Key k, int action) {
        if (!GamepadConfig.POST_KEY_EVENTS.get() || k.getType() != InputConstants.Type.KEYSYM) return;
        MinecraftForge.EVENT_BUS.post(new InputEvent.Key(k.getValue(), 0, action, 0));
    }

    private static void special(Minecraft mc, PadAction.Builtin b) {
        switch (b) {
            case HOTBAR_PREV -> scrollHotbar(mc, -1);
            case HOTBAR_NEXT -> scrollHotbar(mc, 1);
            case PERSPECTIVE -> mc.options.setCameraType(mc.options.getCameraType().cycle());
            case PAUSE -> mc.pauseGame(false);
            case OPEN_MAP -> mc.setScreen(new GpsScreen());
            case TOGGLE_HUD -> ArnisGpsClient.hudVisible = !ArnisGpsClient.hudVisible;
            default -> { }
        }
    }

    private static void scrollHotbar(Minecraft mc, int d) {
        Inventory inv = mc.player.getInventory();
        inv.selected = Math.floorMod(inv.selected + d, 9);
    }

    /** Caméra : stick droit, zone morte puis courbe douce (précis au centre, rapide au bout). */
    private static void look(Minecraft mc, double dt) {
        double rx = axes[GLFW.GLFW_GAMEPAD_AXIS_RIGHT_X];
        double ry = axes[GLFW.GLFW_GAMEPAD_AXIS_RIGHT_Y];
        double dz = GamepadConfig.DEADZONE.get();
        double mag = Math.hypot(rx, ry);
        if (mag <= dz || dt <= 0) return;
        double s = Math.min(1.0, (mag - dz) / (1.0 - dz));
        s = s * s;
        double degPerSec = GamepadConfig.LOOK_SENSITIVITY.get() * 45.0;
        double units = degPerSec * dt / 0.15; // Entity.turn() : 1 unité = 0,15 degré
        double sign = GamepadConfig.INVERT_Y.get() ? -1.0 : 1.0;
        mc.player.turn(rx / mag * s * units, ry / mag * s * units * sign);
    }
}
