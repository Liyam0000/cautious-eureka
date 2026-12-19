package fr.arnisgps.client;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Thèmes d'interface du mod (mini-carte, tableau de bord, pilote auto, roue d'emotes, écran de configuration).
 * Les couleurs et les motifs sont dessinés par le mod lui-même (aucune image de série incluse) : chaque thème
 * reprend l'ambiance de couleurs d'un anime. Une image perso peut être ajoutée par le joueur (voir ThemeImage).
 */
public final class Theme {
    public enum Pattern { NONE, DIAMONDS, HALFTONE, STRIPES }

    public final String id;
    public final String nameFr, nameEn;
    public final String descFr, descEn;
    public final Pattern pattern;
    /** Fond des cadres / panneaux. */
    public final int bezel, panel, pill;
    /** Contour des cadres. */
    public final int edge;
    /** Halo de la mini-carte (ARGB avec transparence). */
    public final int accent;
    /** Couleur principale (jauge, distance proche, survol) / fond de jauge / orange / rouge. */
    public final int primary, track, amber, red;
    /** Textes : principal, atténué, info. */
    public final int textMain, textDim, textInfo, radioOn;
    /** Roue d'emotes : bouton Stop au centre. */
    public final int stop;

    private Theme(String id, String nameFr, String nameEn, String descFr, String descEn, Pattern pattern,
                  int bezel, int panel, int pill, int edge, int accent, int primary, int track, int amber, int red,
                  int textMain, int textDim, int textInfo, int radioOn, int stop) {
        this.id = id;
        this.nameFr = nameFr;
        this.nameEn = nameEn;
        this.descFr = descFr;
        this.descEn = descEn;
        this.pattern = pattern;
        this.bezel = bezel;
        this.panel = panel;
        this.pill = pill;
        this.edge = edge;
        this.accent = accent;
        this.primary = primary;
        this.track = track;
        this.amber = amber;
        this.red = red;
        this.textMain = textMain;
        this.textDim = textDim;
        this.textInfo = textInfo;
        this.radioOn = radioOn;
        this.stop = stop;
    }

    public static final Theme DEFAULT = new Theme("DEFAULT", "Classique", "Classic",
            "Bleu nuit, le style d'origine.", "Midnight blue, the original look.", Pattern.NONE,
            0xFF111723, 0xDD0F1420, 0xDD0F1420, 0xFF2C3855, 0x993B82F6,
            0xFF3B82F6, 0xFF1E293B, 0xFFF5B83D, 0xFFFF5A5A,
            0xFFE6ECF5, 0xFF9FB4D6, 0xFF9FD0FF, 0xFFFFD27A, 0xFFB23A48);

    /** Hunter x Hunter : vert forêt profond et or. */
    public static final Theme HUNTER = new Theme("HUNTER", "Hunter x Hunter", "Hunter x Hunter",
            "Vert forêt, or et losanges : l'esprit d'une licence de Hunter.",
            "Forest green, gold and diamonds: the feel of a Hunter licence.", Pattern.DIAMONDS,
            0xFF0B2A1E, 0xE60A2218, 0xE60A2218, 0xFFC9A227, 0x9946D37B,
            0xFF46D37B, 0xFF123826, 0xFFE8B923, 0xFFE0523A,
            0xFFF2EBCB, 0xFFA9C9A4, 0xFFE8D27A, 0xFFE8B923, 0xFF9C2F1E);

    /** Chainsaw Man : noir, blanc cassé et rouge-orangé, trame de points façon manga. */
    public static final Theme CHAINSAW = new Theme("CHAINSAW", "Chainsaw Man", "Chainsaw Man",
            "Noir, blanc cassé et rouge sang, trame de points de manga.",
            "Black, off-white and blood red, manga halftone dots.", Pattern.HALFTONE,
            0xFF140B0B, 0xEE140B0B, 0xEE1A0E0E, 0xFFEFE6DC, 0x99F2441D,
            0xFFF2441D, 0xFF2A1A1A, 0xFFFFA23A, 0xFFFF2E2E,
            0xFFF5EEE6, 0xFFC9B8AA, 0xFFFF9C73, 0xFFFFA23A, 0xFF7A1010);

    /** Neon Genesis Evangelion : violet, vert fluo et orange d'alerte, bandes de danger. */
    public static final Theme EVANGELION = new Theme("EVANGELION", "Neon Genesis Evangelion", "Neon Genesis Evangelion",
            "Violet, vert fluo et orange d'alerte, bandes de danger façon centre de commandement.",
            "Purple, neon green and warning orange, command-centre hazard stripes.", Pattern.STRIPES,
            0xFF1A0F2B, 0xEE160B26, 0xEE1C1030, 0xFF8A4FD6, 0x9962F26E,
            0xFF62F26E, 0xFF2B1A47, 0xFFFF7A1A, 0xFFFF3B3B,
            0xFFEDE3FF, 0xFFB7A3D9, 0xFF9CF7A8, 0xFFFF7A1A, 0xFFB5321F);

    public static final Theme[] ALL = { DEFAULT, HUNTER, CHAINSAW, EVANGELION };

    private static Theme cache = DEFAULT;
    private static String cacheKey = "DEFAULT";

    public static Theme cur() {
        String id, key;
        boolean custom;
        try {
            id = GpsConfig.THEME.get();
            custom = DEFAULT.id.equalsIgnoreCase(id) && GpsConfig.CUSTOM_COLORS.get();
            key = custom ? "C|" + GpsConfig.COLOR_PRIMARY.get() + GpsConfig.COLOR_PANEL.get()
                    + GpsConfig.COLOR_EDGE.get() + GpsConfig.COLOR_TEXT.get() : id;
        } catch (Throwable t) {
            return cache;
        }
        if (!cacheKey.equals(key)) {
            cacheKey = key;
            cache = custom ? custom() : byId(id);
        }
        return cache;
    }

    /** Thème Classique avec les couleurs choisies par le joueur (#RRGGBB, valeur invalide = couleur d'origine). */
    private static Theme custom() {
        int primary = parse(GpsConfig.COLOR_PRIMARY.get(), 0x3B82F6);
        int panel = parse(GpsConfig.COLOR_PANEL.get(), 0x0F1420);
        int edge = parse(GpsConfig.COLOR_EDGE.get(), 0x2C3855);
        int text = parse(GpsConfig.COLOR_TEXT.get(), 0xE6ECF5);
        return new Theme("DEFAULT", DEFAULT.nameFr, DEFAULT.nameEn, DEFAULT.descFr, DEFAULT.descEn, Pattern.NONE,
                0xFF000000 | panel, 0xDD000000 | panel, 0xDD000000 | panel, 0xFF000000 | edge,
                0x99000000 | primary, 0xFF000000 | primary, 0xFF000000 | mix(panel, edge, 60),
                DEFAULT.amber, DEFAULT.red, 0xFF000000 | text, 0xFF000000 | mix(text, panel, 65),
                0xFF000000 | mix(primary, 0xFFFFFF, 55), DEFAULT.radioOn, DEFAULT.stop);
    }

    /** "#RRGGBB" ou "RRGGBB" vers un entier RGB ; null-safe. */
    public static int parse(String s, int fallback) {
        int v = parseOr(s, -1);
        return v < 0 ? fallback : v;
    }

    /** Comme parse, mais renvoie `bad` (négatif) si le texte n'est pas une couleur valide. */
    public static int parseOr(String s, int bad) {
        if (s == null) return bad;
        String h = s.trim();
        if (h.startsWith("#")) h = h.substring(1);
        if (h.length() != 6) return bad;
        try {
            return Integer.parseInt(h, 16);
        } catch (NumberFormatException e) {
            return bad;
        }
    }

    /** Mélange a (pct %) et b (reste), RGB sans alpha. */
    private static int mix(int a, int b, int pctA) {
        int r = ((a >> 16 & 255) * pctA + (b >> 16 & 255) * (100 - pctA)) / 100;
        int g = ((a >> 8 & 255) * pctA + (b >> 8 & 255) * (100 - pctA)) / 100;
        int bl = ((a & 255) * pctA + (b & 255) * (100 - pctA)) / 100;
        return r << 16 | g << 8 | bl;
    }

    public static Theme byId(String id) {
        for (Theme t : ALL) if (t.id.equalsIgnoreCase(id)) return t;
        return DEFAULT;
    }

    public static void select(Theme t) {
        GpsConfig.THEME.set(t.id);
        GpsConfig.THEME.save();
    }

    /** Fond d'un élément survolé. */
    public int hover() {
        int r = ((bezel >> 16 & 255) * 65 + (edge >> 16 & 255) * 35) / 100;
        int g = ((bezel >> 8 & 255) * 65 + (edge >> 8 & 255) * 35) / 100;
        int b = ((bezel & 255) * 65 + (edge & 255) * 35) / 100;
        return 0xEE000000 | r << 16 | g << 8 | b;
    }

    public String name() { return Tr.fr() ? nameFr : nameEn; }
    public String desc() { return Tr.fr() ? descFr : descEn; }

    /** Motif décoratif du thème dans un rectangle (fond d'écran de configuration, cartes d'aperçu). */
    public void drawPattern(GuiGraphics gg, int x, int y, int w, int h) {
        gg.enableScissor(x, y, x + w, y + h);
        switch (pattern) {
            case DIAMONDS -> {
                int c = (edge & 0x00FFFFFF) | 0x26000000;
                for (int yy = y - 8; yy < y + h + 8; yy += 12) {
                    int off = ((yy - y) / 12 & 1) == 0 ? 0 : 10;
                    for (int xx = x - 10 + off; xx < x + w + 10; xx += 20) diamond(gg, xx, yy, 4, c);
                }
            }
            case HALFTONE -> {
                int c = (edge & 0x00FFFFFF) | 0x22000000;
                for (int yy = y; yy < y + h; yy += 6) {
                    int off = ((yy - y) / 6 & 1) == 0 ? 0 : 3;
                    // les points grossissent vers le bas, comme une trame de manga
                    int s = 1 + Math.min(2, (yy - y) * 3 / Math.max(1, h));
                    for (int xx = x + off; xx < x + w; xx += 6) gg.fill(xx, yy, xx + s, yy + s, c);
                }
            }
            case STRIPES -> {
                int c = (amber & 0x00FFFFFF) | 0x30000000;
                for (int xx = x - h; xx < x + w; xx += 24) {
                    for (int k = 0; k < h; k += 2) gg.fill(xx + k, y + k, xx + k + 8, y + k + 2, c);
                }
                int c2 = (primary & 0x00FFFFFF) | 0x18000000;
                for (int yy = y + 14; yy < y + h; yy += 22) gg.fill(x, yy, x + w, yy + 1, c2);
            }
            default -> { }
        }
        gg.disableScissor();
    }

    private static void diamond(GuiGraphics gg, int cx, int cy, int r, int color) {
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            gg.fill(cx - half, cy + i, cx + half + 1, cy + i + 1, color);
        }
    }
}
