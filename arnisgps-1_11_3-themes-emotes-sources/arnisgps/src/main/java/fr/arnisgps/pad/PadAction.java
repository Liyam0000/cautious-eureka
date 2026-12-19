package fr.arnisgps.pad;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Ce que fait une entrée de la manette. Écrit en texte dans la config :
 * <ul>
 *   <li>{@code none} : rien ;</li>
 *   <li>un nom d'action intégrée : {@code forward}, {@code jump}, {@code open_map}... (voir {@link Builtin}) ;</li>
 *   <li>{@code bind:<nom>} : appuie sur n'importe quelle touche déclarée dans les Contrôles du jeu
 *       (ex. {@code bind:key.forward}, ou la touche d'un autre mod) ;</li>
 *   <li>{@code key:<touche>} : simule une touche du clavier (ex. {@code key:key.keyboard.keypad.8}).</li>
 * </ul>
 */
public final class PadAction {
    public enum Kind { NONE, BUILTIN, BIND, KEY }

    /** Actions intégrées. {@code map == null} : action spéciale exécutée une fois à l'appui. */
    public enum Builtin {
        FORWARD("forward", o -> o.keyUp),
        BACK("back", o -> o.keyDown),
        LEFT("left", o -> o.keyLeft),
        RIGHT("right", o -> o.keyRight),
        JUMP("jump", o -> o.keyJump),
        SNEAK("sneak", o -> o.keyShift),
        SPRINT("sprint", o -> o.keySprint),
        USE("use", o -> o.keyUse),
        ATTACK("attack", o -> o.keyAttack),
        PICK_ITEM("pick_item", o -> o.keyPickItem),
        INVENTORY("inventory", o -> o.keyInventory),
        DROP("drop", o -> o.keyDrop),
        SWAP_HANDS("swap_hands", o -> o.keySwapOffhand),
        CHAT("chat", o -> o.keyChat),
        HOTBAR_PREV("hotbar_prev", null),
        HOTBAR_NEXT("hotbar_next", null),
        PERSPECTIVE("perspective", null),
        PAUSE("pause", null),
        OPEN_MAP("open_map", null),
        TOGGLE_HUD("toggle_hud", null);

        private final String id;
        private final Function<Options, KeyMapping> map;

        Builtin(String id, Function<Options, KeyMapping> map) {
            this.id = id;
            this.map = map;
        }

        public String id() { return id; }

        /** La touche du jeu correspondante, ou null pour une action spéciale. */
        public KeyMapping mapping(Options o) { return map == null ? null : map.apply(o); }

        static Builtin byId(String s) {
            for (Builtin b : values()) if (b.id.equals(s)) return b;
            return null;
        }
    }

    public static final PadAction NONE = new PadAction(Kind.NONE, null, null, null);
    private static final Map<String, PadAction> CACHE = new HashMap<>();

    private final Kind kind;
    private final Builtin builtin;
    private final String name;                 // nom de la touche pour BIND
    private final InputConstants.Key rawKey;   // touche simulée pour KEY

    private PadAction(Kind kind, Builtin builtin, String name, InputConstants.Key rawKey) {
        this.kind = kind;
        this.builtin = builtin;
        this.name = name;
        this.rawKey = rawKey;
    }

    public Kind kind() { return kind; }
    public Builtin builtin() { return builtin; }
    public InputConstants.Key rawKey() { return rawKey; }

    /** Texte tel qu'écrit dans la config. */
    public String serialize() {
        return switch (kind) {
            case NONE -> "none";
            case BUILTIN -> builtin.id();
            case BIND -> "bind:" + name;
            case KEY -> "key:" + rawKey.getName();
        };
    }

    /** Touche du jeu visée par un BIND (null si introuvable : mod retiré, touche renommée...). */
    public KeyMapping findMapping(Options o) {
        if (kind != Kind.BIND) return null;
        for (KeyMapping m : o.keyMappings) if (m.getName().equals(name)) return m;
        return null;
    }

    public Component label() {
        return switch (kind) {
            case NONE -> Component.translatable("pad.arnisgps.action.none");
            case BUILTIN -> Component.translatable("pad.arnisgps.action." + builtin.id());
            case BIND -> Component.translatable(name);
            case KEY -> Component.translatable("pad.arnisgps.action.key", rawKey.getDisplayName());
        };
    }

    /** Lit un texte de config. Tout ce qui est incompréhensible devient NONE (jamais d'erreur). */
    public static PadAction parse(String raw) {
        if (raw == null) return NONE;
        PadAction cached = CACHE.get(raw);
        if (cached != null) return cached;
        PadAction a = parse0(raw.trim());
        CACHE.put(raw, a);
        return a;
    }

    private static PadAction parse0(String s) {
        if (s.isEmpty() || s.equalsIgnoreCase("none")) return NONE;
        if (s.regionMatches(true, 0, "bind:", 0, 5)) {
            String n = s.substring(5).trim();
            return n.isEmpty() ? NONE : new PadAction(Kind.BIND, null, n, null);
        }
        if (s.regionMatches(true, 0, "key:", 0, 4)) {
            try {
                return new PadAction(Kind.KEY, null, null, InputConstants.getKey(s.substring(4).trim()));
            } catch (RuntimeException e) {
                return NONE; // nom de touche inconnu
            }
        }
        Builtin b = Builtin.byId(s.toLowerCase(Locale.ROOT));
        return b == null ? NONE : new PadAction(Kind.BUILTIN, b, null, null);
    }

    public static PadAction ofBuiltin(Builtin b) { return parse(b.id()); }
}
