package fr.arnisgps.sky;

import java.util.Random;

/** Trajectoires d'étoiles filantes sur la sphère céleste (pur Java, testable). Vecteurs unitaires {x, y, z}, y = haut. */
public final class MeteorMath {
    private MeteorMath() {}

    /** Point de départ : au-dessus de l'horizon (25° à 80° de hauteur), azimut au hasard. */
    public static double[] spawnHead(Random r) {
        double az = r.nextDouble() * Math.PI * 2;
        double el = Math.toRadians(25 + r.nextDouble() * 55);
        return new double[] {Math.cos(el) * Math.cos(az), Math.sin(el), Math.cos(el) * Math.sin(az)};
    }

    /** Direction de déplacement : tangente à la sphère au point head, penchée vers le bas comme une vraie étoile filante. */
    public static double[] spawnTangent(Random r, double[] head) {
        double[] up = {0, 1, 0};
        double[] e1 = normalize(cross(head, up));            // horizontal, perpendiculaire à head
        double[] e2 = cross(e1, head);                         // vers le haut le long du méridien
        double a = r.nextDouble() * Math.PI * 2;
        double[] t = normalize(new double[] {
                Math.cos(a) * e1[0] + Math.sin(a) * e2[0],
                Math.cos(a) * e1[1] + Math.sin(a) * e2[1],
                Math.cos(a) * e1[2] + Math.sin(a) * e2[2]});
        if (t[1] > 0.15) { t[0] = -t[0]; t[1] = -t[1]; t[2] = -t[2]; } // on évite de monter
        return t;
    }

    /** Position après avoir parcouru "angle" radians le long du grand cercle (reste unitaire). */
    public static double[] at(double[] head, double[] tan, double angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return new double[] {head[0] * c + tan[0] * s, head[1] * c + tan[1] * s, head[2] * c + tan[2] * s};
    }

    public static double[] cross(double[] a, double[] b) {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    public static double[] normalize(double[] v) {
        double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        return l < 1e-12 ? new double[] {0, 1, 0} : new double[] {v[0] / l, v[1] / l, v[2] / l};
    }
}
