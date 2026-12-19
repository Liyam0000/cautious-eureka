package fr.arnisgps.geo;

/**
 * Cerveau du pilote automatique : suit une polyligne (en BLOCS Minecraft) et renvoie les "touches" à appuyer
 * (accélérer / freiner / gauche / droite). Pur Java, sans Minecraft : testable seul.
 *
 * <p>Conventions Minecraft : x vers l'est, z vers le sud, yaw 0 = regarde vers +z, yaw croît vers la droite.
 * Vitesse en blocs par tick (comme Automobility).
 */
public final class AutoPilotCore {
    /** Touches à appuyer ce tick. Jamais accel et brake en même temps (sinon Automobility fait un burnout). */
    public static final class Controls {
        public boolean accel, brake, left, right;
        /** Distance restante sur la route (blocs). */
        public double remaining;
        /** Vitesse visée (blocs/tick). */
        public double targetSpeed;
        /** Écart à la route (blocs). */
        public double offRoute;
        /** Arrivé à destination : on freine tout droit, sans braquer (sinon la voiture tourne en rond autour du point). */
        public boolean arrived;
    }

    private static final double DEAD_ZONE_DEG = 5.0;
    private static final double MIN_SPEED = 0.12;      // vitesse mini en virage (blocs/tick)
    private static final double MOVING = 0.03;         // en dessous : considéré à l'arrêt
    private static final int STUCK_TICKS = 40;
    private static final int REVERSE_TICKS = 35;

    /** Plafond absolu : jamais plus de 160 km/h réels, quoi que dise la config ou la voiture. */
    public static final double HARD_CAP_KMH = 160.0;
    private static final double LEAD = 0.04;            // la consigne ne peut pas dépasser la vitesse réelle de plus que ça (blocs/tick)
    private static final double BRAKE_MPS2 = 7.0;       // décélération de consigne au freinage (m/s²)

    private double ref;           // "vitesse de consigne" qui monte progressivement comme une vraie voiture (blocs/tick)
    private boolean refInit;

    /** Accélération réaliste (m/s²) selon la vitesse (m/s) : ~3 m/s² au départ, de moins en moins vite, ~0-100 km/h en 12 s. */
    static double accelMps2(double vMps) {
        return Math.max(0.8, 3.2 * (1.0 - vMps / 55.0));
    }

    private double[] bx = new double[0], bz = new double[0], cum = new double[0];
    private int idx;
    private int stuck, reverseLeft, reverseDir;

    public boolean hasRoute() { return bx.length >= 2; }

    /** Nouvelle route (coordonnées en blocs). */
    public void setRoute(double[] x, double[] z) {
        int n = Math.min(x.length, z.length);
        bx = new double[n];
        bz = new double[n];
        cum = new double[n];
        System.arraycopy(x, 0, bx, 0, n);
        System.arraycopy(z, 0, bz, 0, n);
        for (int i = 1; i < n; i++) cum[i] = cum[i - 1] + Math.hypot(bx[i] - bx[i - 1], bz[i] - bz[i - 1]);
        idx = 0;
        stuck = 0;
        reverseLeft = 0;
        refInit = false;
    }

    public void reset() {
        refInit = false;
        bx = new double[0];
        bz = new double[0];
        cum = new double[0];
        idx = 0;
        stuck = 0;
        reverseLeft = 0;
    }

    /** Freine seulement si on roule (freiner à l'arrêt = marche arrière dans Automobility). */
    public static Controls hold(double speed) {
        Controls c = new Controls();
        c.brake = speed > MOVING;
        return c;
    }

    /**
     * @param px,pz  position de la voiture (blocs)
     * @param yaw    yaw de la voiture (degrés, convention Minecraft)
     * @param speed  vitesse actuelle (blocs/tick, >= 0)
     * @param vmax   vitesse de croisière max voulue (blocs/tick)
     * @param mpb    mètres réels par bloc (échelle de la map)
     */
    public Controls step(double px, double pz, double yaw, double speed, double vmax, double mpb) {
        Controls c = new Controls();
        mpb = Math.max(0.05, mpb);
        double vcap = HARD_CAP_KMH / 3.6 / mpb / 20.0;   // 160 km/h en blocs/tick
        vmax = Math.min(vmax, vcap * 0.95);               // marge : la voiture a de l'inertie, on lâche le gaz avant 160
        int n = bx.length;
        if (n < 2) return c;

        // ---- progression sur la route (recherche locale, globale si on est perdu)
        double[] pr = nearest(px, pz, Math.max(0, idx - 3), Math.min(n - 2, idx + 80));
        if (pr[0] > 25) pr = nearest(px, pz, 0, n - 2);
        idx = (int) pr[2];
        double along = pr[1];
        double total = cum[n - 1];
        c.offRoute = pr[0];
        c.remaining = Math.max(0, total - along);

        // ---- arrivée : à moins de ~5 m du bout (ou bout dépassé) on ne braque plus, on s'arrête tout droit
        double arriveR = Math.max(2.0, 5.0 / mpb);
        if (c.remaining <= arriveR) {
            c.arrived = true;
            c.targetSpeed = 0;
            c.brake = speed > MOVING;
            reverseLeft = 0;
            stuck = 0;
            ref = 0;
            return c;
        }

        // ---- cible à viser : plus loin quand on va vite
        double look = clamp(5 + speed * 10, 5, 18);
        double[] t = pointAt(Math.min(total, along + look));
        double offset = wrap(Math.toDegrees(Math.atan2(-(t[0] - px), t[1] - pz)) - yaw);

        boolean left = offset < -DEAD_ZONE_DEG, right = offset > DEAD_ZONE_DEG;

        // ---- vitesse visée : on ralentit avant les virages et à l'arrivée
        double brakeDist = 12 + speed * speed * 40;
        double h0 = heading(along + 2, along + 10);
        double worst = 0;
        for (int k = 1; k <= 4; k++) {
            double s = along + 2 + brakeDist * k / 4.0;
            if (s > total) break;
            worst = Math.max(worst, Math.abs(wrap(heading(s, s + 8) - h0)));
        }
        double target = vmax * clamp(1 - worst / 70.0, 0.25, 1.0);
        target = Math.max(Math.min(vmax, MIN_SPEED), target);
        if (Math.abs(offset) > 35) target = Math.min(target, Math.min(vmax, 0.2));
        if (c.remaining < brakeDist) target = Math.min(target, c.remaining * 0.04);
        c.targetSpeed = target;

        // ---- accélération réaliste : la consigne monte au rythme d'une vraie voiture (et jamais plus vite que la voiture),
        // la voiture n'a droit au plein gaz que tant qu'elle est sous la consigne (gaz par impulsions).
        if (!refInit) {
            ref = speed;
            refInit = true;
        }
        double a = accelMps2(speed * 20.0 * mpb) / mpb / 400.0;      // blocs/tick²
        double d = BRAKE_MPS2 / mpb / 400.0;
        if (target > ref) ref = Math.min(target, ref + a);
        else ref = Math.max(target, ref - d);
        ref = Math.min(ref, speed + LEAD);
        ref = Math.max(ref, 0);

        boolean accel = speed < ref - 0.005 && speed < target - 0.03 && speed < vcap * 0.95;
        boolean brake = !accel && speed > target + 0.12 && speed > MOVING;
        if (speed > vcap) {            // garde-fou : au-dessus de 160 km/h on lâche le gaz et on freine
            accel = false;
            brake = true;
        }

        // ---- coincé (mur, bordure) : petite marche arrière en braquant dans l'autre sens
        if (reverseLeft > 0) {
            reverseLeft--;
            c.accel = false;
            c.brake = true;
            c.left = reverseDir < 0;   // en marche arrière on braque à l'inverse
            c.right = reverseDir > 0;
            if (reverseLeft == 0) stuck = 0;
            return c;
        }
        if (accel && speed < 0.01) stuck++;
        else stuck = Math.max(0, stuck - 2);
        if (stuck > STUCK_TICKS) {
            reverseLeft = REVERSE_TICKS;
            reverseDir = left ? -1 : (right ? 1 : 1);
            stuck = 0;
        }

        c.accel = accel;
        c.brake = brake;
        c.left = left;
        c.right = right;
        return c;
    }

    // ------------------------------------------------------------------ géométrie

    /** {écart, distance le long de la route, indice du segment} sur les segments [from..to]. */
    private double[] nearest(double px, double pz, int from, int to) {
        double best = Double.MAX_VALUE, along = 0;
        int bi = from;
        for (int i = from; i <= to; i++) {
            double ax = bx[i], az = bz[i], dx = bx[i + 1] - ax, dz = bz[i + 1] - az;
            double l2 = dx * dx + dz * dz;
            double u = l2 > 0 ? clamp(((px - ax) * dx + (pz - az) * dz) / l2, 0, 1) : 0;
            double qx = ax + u * dx - px, qz = az + u * dz - pz, d2 = qx * qx + qz * qz;
            if (d2 < best) {
                best = d2;
                bi = i;
                along = cum[i] + u * (cum[i + 1] - cum[i]);
            }
        }
        return new double[] {Math.sqrt(best), along, bi};
    }

    /** Point {x, z} à s blocs du départ. */
    private double[] pointAt(double s) {
        int n = bx.length;
        s = clamp(s, 0, cum[n - 1]);
        int i = Math.min(idx, n - 2);
        while (i > 0 && cum[i] > s) i--;
        while (i < n - 2 && cum[i + 1] < s) i++;
        double seg = cum[i + 1] - cum[i];
        double u = seg > 0 ? clamp((s - cum[i]) / seg, 0, 1) : 0;
        return new double[] {bx[i] + u * (bx[i + 1] - bx[i]), bz[i] + u * (bz[i + 1] - bz[i])};
    }

    /** Cap (yaw Minecraft) du point à s1 vers le point à s2. */
    private double heading(double s1, double s2) {
        double[] a = pointAt(s1), b = pointAt(s2);
        if (Math.abs(b[0] - a[0]) + Math.abs(b[1] - a[1]) < 1e-6) return 0;
        return Math.toDegrees(Math.atan2(-(b[0] - a[0]), b[1] - a[1]));
    }

    private static double clamp(double v, double lo, double hi) { return v < lo ? lo : Math.min(v, hi); }

    private static double wrap(double deg) {
        deg %= 360.0;
        if (deg >= 180.0) deg -= 360.0;
        if (deg < -180.0) deg += 360.0;
        return deg;
    }
}
