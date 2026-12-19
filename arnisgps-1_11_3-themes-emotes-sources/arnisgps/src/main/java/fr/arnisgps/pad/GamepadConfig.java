package fr.arnisgps.pad;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Réglages de la manette : fichier {@code config/arnisgps-gamepad.toml} (ou écran en jeu, touche F6). */
public final class GamepadConfig {
    public enum ProfileMode { AUTO, FOOT, VEHICLE }

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.IntValue PAD_INDEX;
    public static final ForgeConfigSpec.EnumValue<ProfileMode> PROFILE_MODE;
    public static final ForgeConfigSpec.IntValue LOOK_SENSITIVITY;
    public static final ForgeConfigSpec.BooleanValue INVERT_Y;
    public static final ForgeConfigSpec.DoubleValue DEADZONE;
    public static final ForgeConfigSpec.DoubleValue STICK_THRESHOLD;
    public static final ForgeConfigSpec.BooleanValue AUTO_RUN;
    public static final ForgeConfigSpec.DoubleValue RUN_THRESHOLD;
    public static final ForgeConfigSpec.BooleanValue POST_KEY_EVENTS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> SDL_MAPPINGS;

    private static final Map<PadInput, ForgeConfigSpec.ConfigValue<String>> FOOT = new EnumMap<>(PadInput.class);
    private static final Map<PadInput, ForgeConfigSpec.ConfigValue<String>> VEHICLE = new EnumMap<>(PadInput.class);

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        ENABLED = b.comment("Manette activée (touche Fin pour basculer en jeu).")
                .define("enabled", true);
        PAD_INDEX = b.comment("Quelle manette utiliser : -1 = la première reconnue, sinon 0 à 15.")
                .defineInRange("padIndex", -1, -1, 15);
        PROFILE_MODE = b.comment("Quel profil de boutons utiliser : AUTO = [vehicle] quand vous êtes assis dans un véhicule (MTS...), sinon [foot] ; FOOT ou VEHICLE = toujours le même.")
                .defineEnum("profile", ProfileMode.AUTO);
        LOOK_SENSITIVITY = b.comment("Vitesse de la caméra avec le stick droit (1 = lent, 10 = très rapide).")
                .defineInRange("lookSensitivity", 5, 1, 10);
        INVERT_Y = b.comment("Inverser le haut/bas de la caméra.").define("invertY", false);
        DEADZONE = b.comment("Zone morte du stick droit (évite que la caméra dérive toute seule). Montez à 0.25 si elle bouge sans y toucher.")
                .defineInRange("deadzone", 0.15, 0.0, 0.8);
        STICK_THRESHOLD = b.comment("Inclinaison du stick (0 à 1) à partir de laquelle une direction compte comme un bouton appuyé (marcher, tourner le volant...).")
                .defineInRange("stickThreshold", 0.30, 0.1, 0.95);
        AUTO_RUN = b.comment("A pied : courir automatiquement quand le stick gauche est poussé presque à fond (comme un vrai jeu console). Poussez moins fort pour marcher.")
                .define("autoRun", true);
        RUN_THRESHOLD = b.comment("Inclinaison du stick gauche à partir de laquelle on court (si autoRun).")
                .defineInRange("runThreshold", 0.85, 0.3, 1.0);
        POST_KEY_EVENTS = b.comment("Quand une entrée simule une touche du clavier (key:...), prévenir aussi les mods qui écoutent les évènements clavier de Forge. Laissez à true.")
                .define("postKeyEvents", true);
        SDL_MAPPINGS = b.comment("Seulement si votre manette est détectée mais « non reconnue » : collez ici sa ligne de mapping SDL (générée avec SDL2 Gamepad Tool). Vide = rien à faire.")
                .defineList("sdlMappings", List.of(), o -> o instanceof String);

        b.comment(
                "BOUTONS A PIED. Une ligne par entrée de la manette. Valeurs possibles :",
                "  none ; forward back left right jump sneak sprint use attack pick_item inventory drop swap_hands chat",
                "  hotbar_prev hotbar_next perspective pause open_map toggle_hud",
                "  bind:<nom d'une touche des Contrôles du jeu>   ex. bind:key.forward ou la touche d'un autre mod",
                "  key:<touche du clavier>                         ex. key:key.keyboard.keypad.8",
                "Le plus simple : touche F6 en jeu, puis cliquer sur une entrée.").push("foot");
        for (PadInput in : PadInput.values()) FOOT.put(in, b.define(in.id(), defaultFor(false, in)));
        b.pop();
        b.comment("BOUTONS EN VEHICULE (quand vous êtes assis dans un véhicule MTS ou autre). Mêmes valeurs que [foot].")
                .push("vehicle");
        for (PadInput in : PadInput.values()) VEHICLE.put(in, b.define(in.id(), defaultFor(true, in)));
        b.pop();
        SPEC = b.build();
    }

    private GamepadConfig() {}

    private static String defaultFor(boolean vehicle, PadInput in) {
        if (!vehicle) {
            return switch (in) {
                case LS_UP -> "forward";
                case LS_DOWN -> "back";
                case LS_LEFT -> "left";
                case LS_RIGHT -> "right";
                case BTN_BOTTOM -> "jump";
                case BTN_RIGHT -> "drop";
                case BTN_LEFT -> "swap_hands";
                case BTN_TOP -> "inventory";
                case L -> "hotbar_prev";
                case R -> "hotbar_next";
                case ZL -> "use";
                case ZR -> "attack";
                case L3 -> "sprint";
                case R3 -> "sneak";
                case MINUS -> "pick_item";
                case PLUS -> "pause";
                case DPAD_UP -> "perspective";
                case DPAD_DOWN -> "open_map";
                case DPAD_LEFT -> "toggle_hud";
                case DPAD_RIGHT -> "chat";
                default -> "none";
            };
        }
        return switch (in) {
            case LS_LEFT -> "left";          // volant
            case LS_RIGHT -> "right";
            case ZR -> "forward";            // accélérateur
            case ZL -> "back";               // frein / marche arrière
            case BTN_BOTTOM -> "jump";       // frein à main selon les mods
            case BTN_RIGHT -> "sneak";       // descendre du véhicule
            case BTN_LEFT -> "use";
            case BTN_TOP -> "inventory";
            case R3 -> "perspective";        // changer de caméra
            case PLUS -> "pause";
            case DPAD_UP -> "perspective";
            case DPAD_DOWN -> "open_map";
            case DPAD_LEFT -> "toggle_hud";
            default -> "none";
        };
    }

    /** Texte de config actuel pour une entrée. */
    public static String raw(boolean vehicle, PadInput in) {
        return (vehicle ? VEHICLE : FOOT).get(in).get();
    }

    public static PadAction action(boolean vehicle, PadInput in) {
        return PadAction.parse(raw(vehicle, in));
    }

    /** Change et sauvegarde l'action d'une entrée. */
    public static void set(boolean vehicle, PadInput in, String value) {
        ForgeConfigSpec.ConfigValue<String> c = (vehicle ? VEHICLE : FOOT).get(in);
        c.set(value);
        c.save();
    }

    public static void reset(boolean vehicle, PadInput in) {
        set(vehicle, in, defaultFor(vehicle, in));
    }
}
