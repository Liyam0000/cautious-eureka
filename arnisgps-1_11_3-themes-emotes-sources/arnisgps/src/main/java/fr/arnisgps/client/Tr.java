package fr.arnisgps.client;

import net.minecraft.client.Minecraft;

/** Petit traducteur FR / EN pour les textes de l'écran de configuration. */
public final class Tr {
    private Tr() {}

    public static boolean fr() {
        try {
            return Minecraft.getInstance().options.languageCode.toLowerCase().startsWith("fr");
        } catch (Throwable t) {
            return true;
        }
    }

    public static String t(String fr, String en) { return fr() ? fr : en; }
}
