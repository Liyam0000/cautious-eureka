package fr.arnisgps.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.client.event.MovementInputUpdateEvent;

/**
 * Emotes sans serveur ni mod en plus : chaque emote est une suite de VRAIS gestes du joueur (coup de bras, accroupi,
 * saut), que le serveur renvoie à tous les joueurs. Tout le monde les voit, même sans ce mod.
 *
 * La caméra et l'orientation du personnage ne sont JAMAIS touchées : l'emote ne vous fait plus tourner ni
 * secouer la tête. Elle s'arrête dès que vous bougez, ouvrez un menu, êtes touché ou montez dans un véhicule.
 */
public final class Emotes {
    /** Ordres de l'emote pour un tick. */
    public static final class Ctl {
        boolean sneak, jump, swing;
    }

    private interface Script { void run(int t, Ctl c); }

    public static final class Emote {
        public final String key;
        final int ticks;
        final Script script;
        Emote(String key, int ticks, Script script) {
            this.key = key;
            this.ticks = ticks;
            this.script = script;
        }
    }

    public static final Emote[] LIST = {
            // Salut : le bras balance toutes les demi-secondes
            new Emote("wave", 50, (t, c) -> { if (t % 10 == 0) c.swing = true; }),
            // Danse : on se baisse et on se relève en rythme, le bras marque le temps, petit saut toutes les 2 s
            new Emote("dance", 80, (t, c) -> {
                c.sneak = (t / 4) % 2 == 0;
                if (t % 8 == 0) c.swing = true;
                if (t % 40 == 39) c.jump = true;
            }),
            // Sauts : un saut dès qu'on retouche le sol
            new Emote("jump", 52, (t, c) -> { if (t % 13 == 0) c.jump = true; }),
            // Hochement : s'accroupir puis se relever deux fois de suite (comme un « oui » de tout le corps)
            new Emote("nod", 40, (t, c) -> c.sneak = (t % 20) < 6 || (t % 20) >= 10 && (t % 20) < 16),
            // Applaudir : bras rapide
            new Emote("clap", 40, (t, c) -> { if (t % 3 == 0) c.swing = true; }),
            // Révérence : accroupi maintenu puis relevé
            new Emote("bow", 40, (t, c) -> c.sneak = t > 2 && t < 32),
            // Boxe : coups de bras très rapides
            new Emote("punch", 40, (t, c) -> { if (t % 2 == 0) c.swing = true; }),
            // Victoire : saut + bras en l'air, deux fois
            new Emote("cheer", 50, (t, c) -> {
                if (t % 20 == 0) c.jump = true;
                if (t % 20 == 3) c.swing = true;
            }),
    };

    private static Emote cur;
    private static int tick;
    private static boolean wantSneak, wantJump;
    private static final Ctl CTL = new Ctl();

    private Emotes() {}

    public static boolean playing() { return cur != null; }

    public static void start(Minecraft mc, int index) {
        if (index < 0 || index >= LIST.length || mc.player == null || !GpsConfig.EMOTES_ENABLED.get()) return;
        if (mc.player.getVehicle() != null) return;
        stop(mc);
        cur = LIST[index];
        tick = 0;
    }

    public static void stop(Minecraft mc) {
        cur = null;
        wantSneak = false;
        wantJump = false;
    }

    private static boolean userMoves(Minecraft mc) {
        return mc.options.keyUp.isDown() || mc.options.keyDown.isDown()
                || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown() || mc.options.keyJump.isDown()
                || mc.options.keyShift.isDown();
    }

    /** Appelé à chaque tick client (fin de tick). */
    public static void clientTick(Minecraft mc) {
        wantSneak = false;
        wantJump = false;
        if (cur == null) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.screen != null || p.getVehicle() != null || userMoves(mc)
                || p.hurtTime > 0 || !p.isAlive() || p.isInWater() || p.isFallFlying()
                || !GpsConfig.EMOTES_ENABLED.get()) {
            stop(mc);
            return;
        }
        if (tick >= cur.ticks) {
            stop(mc);
            return;
        }
        CTL.sneak = false;
        CTL.jump = false;
        CTL.swing = false;
        cur.script.run(tick, CTL);

        wantSneak = CTL.sneak;
        wantJump = CTL.jump && p.onGround();
        if (CTL.swing) p.swing(InteractionHand.MAIN_HAND);
        tick++;
    }

    /** Accroupi / saut demandés par l'emote, appliqués juste après la lecture du clavier. */
    public static void onInput(MovementInputUpdateEvent e) {
        if (cur == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (e.getEntity() != mc.player) return;
        Input in = e.getInput();
        if (wantSneak) in.shiftKeyDown = true;
        if (wantJump) in.jumping = true;
    }
}
