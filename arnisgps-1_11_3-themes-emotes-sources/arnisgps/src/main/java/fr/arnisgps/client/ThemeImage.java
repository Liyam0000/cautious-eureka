package fr.arnisgps.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Image d'un thème : celle intégrée au mod (assets/arnisgps/textures/gui/themes/), sauf si tu en déposes une autre dans
 * config/arnisgps/themes/ : hunter.png, chainsaw.png, evangelion.png, default.png (ou custom.png pour tous les thèmes).
 * Formats : png, jpg, jpeg. Elle est réduite à 640 px de large maximum pour rester légère en mémoire graphique.
 */
public final class ThemeImage {
    public record Tex(ResourceLocation rl, int w, int h) {}

    private static final Map<String, Tex> CACHE = new HashMap<>();
    private static final Tex NONE = new Tex(null, 0, 0);
    private static final int MAX_W = 640;

    private ThemeImage() {}

    public static Path folder() {
        return FMLPaths.CONFIGDIR.get().resolve("arnisgps").resolve("themes");
    }

    /** Crée le dossier et un petit fichier d'explications au premier appel. */
    public static void ensureFolder() {
        try {
            Path dir = folder();
            Files.createDirectories(dir);
            Path readme = dir.resolve("LISEZMOI.txt");
            if (!Files.exists(readme)) {
                Files.writeString(readme, String.join("\n",
                        "Images perso pour les themes ArnisGPS / Custom images for ArnisGPS themes",
                        "",
                        "Depose ici tes images (png, jpg) avec ces noms / drop your images here with these names:",
                        "  default.png   hunter.png   chainsaw.png   evangelion.png",
                        "  custom.png    (utilisee par tous les themes qui n'ont pas la leur)",
                        "",
                        "Puis Mods > ArnisGPS > Configurer > Theme. L'image s'affiche en fond de cet ecran.",
                        "Utilise des images dont tu as le droit de te servir (le mod n'en fournit aucune).",
                        ""));
            }
        } catch (Exception ignored) {
        }
    }

    private static File find(String base) {
        for (String ext : new String[] {".png", ".jpg", ".jpeg"}) {
            File f = folder().resolve(base + ext).toFile();
            if (f.isFile()) return f;
        }
        return null;
    }

    /** Image du thème (ou custom) ; null s'il n'y en a pas. */
    public static Tex get(Theme t) {
        Tex c = CACHE.get(t.id);
        if (c == null) {
            c = load(t);
            CACHE.put(t.id, c);
        }
        return c == NONE ? null : c;
    }

    /** Oublie les images chargées (après avoir déposé un nouveau fichier). */
    public static void reload() {
        Minecraft mc = Minecraft.getInstance();
        for (Tex t : CACHE.values()) {
            if (t != NONE && t.rl() != null) mc.getTextureManager().release(t.rl());
        }
        CACHE.clear();
    }

    /** Image intégrée au jar : assets/arnisgps/textures/gui/themes/<theme>.png (null s'il n'y en a pas). */
    private static BufferedImage bundled(Theme t) {
        try {
            ResourceLocation rl = new ResourceLocation("arnisgps", "textures/gui/themes/" + t.id.toLowerCase() + ".png");
            var res = Minecraft.getInstance().getResourceManager().getResource(rl);
            if (res.isEmpty()) return null;
            try (java.io.InputStream in = res.get().open()) {
                return ImageIO.read(in);
            }
        } catch (Throwable e) {
            return null;
        }
    }

    private static Tex load(Theme t) {
        try {
            // 1) ton image dans config/arnisgps/themes/  2) l'image intégrée au mod  3) custom.png
            BufferedImage src = null;
            File f = find(t.id.toLowerCase());
            if (f != null) src = ImageIO.read(f);
            if (src == null) src = bundled(t);
            if (src == null) {
                f = find("custom");
                if (f != null) src = ImageIO.read(f);
            }
            if (src == null) return NONE;
            int w = src.getWidth(), h = src.getHeight();
            if (w > MAX_W) {
                int nh = Math.max(1, Math.round(h * (MAX_W / (float) w)));
                BufferedImage dst = new BufferedImage(MAX_W, nh, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = dst.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(src, 0, 0, MAX_W, nh, null);
                g.dispose();
                src = dst;
                w = MAX_W;
                h = nh;
            }
            NativeImage img = new NativeImage(w, h, false);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int argb = src.getRGB(x, y);
                    int a = argb >>> 24, r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
                    img.setPixelRGBA(x, y, a << 24 | b << 16 | g << 8 | r);
                }
            }
            ResourceLocation rl = new ResourceLocation("arnisgps", "theme_img_" + t.id.toLowerCase());
            Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(img));
            return new Tex(rl, w, h);
        } catch (Throwable e) {
            return NONE;
        }
    }
}
