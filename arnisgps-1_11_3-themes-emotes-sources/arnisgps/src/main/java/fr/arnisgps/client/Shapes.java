package fr.arnisgps.client;

/**
 * Géométrie 2D pure (aucune dépendance Minecraft) : rectangles arrondis et anneaux,
 * découpés en bandes horizontales fusionnées pour limiter le nombre de quads dessinés.
 */
public final class Shapes {
    private Shapes() {}

    /** Reçoit des rectangles pleins [x0,x1) x [y0,y1). */
    public interface Sink {
        void fill(int x0, int y0, int x1, int y1);
    }

    /** Retrait horizontal (px) de la ligne dy d'un rectangle arrondi de hauteur h et de rayon r. */
    public static int inset(int dy, int h, int r) {
        if (r <= 0) return 0;
        int d = Math.min(dy, h - 1 - dy);
        if (d >= r) return 0;
        double c = r - d - 0.5;
        return r - (int) Math.round(Math.sqrt(Math.max(0.0, (double) r * r - c * c)));
    }

    /** Rectangle arrondi plein. */
    public static void roundRect(Sink s, int x, int y, int w, int h, int r) {
        ring(s, x, y, w, h, r, 0, 0, 0, 0, 0);
    }

    /**
     * Anneau = rectangle arrondi extérieur moins rectangle arrondi intérieur (si iw/ih > 0).
     * Les lignes consécutives de même forme sont fusionnées en un seul rectangle.
     */
    public static void ring(Sink s, int ox, int oy, int ow, int oh, int ro,
                            int ix, int iy, int iw, int ih, int ri) {
        if (ow <= 0 || oh <= 0) return;
        boolean hole = iw > 0 && ih > 0;
        int runStart = 0;
        int pa = 0, pb = 0, pc = 0, pd = 0;
        boolean pHole = false;
        for (int row = 0; row <= oh; row++) {
            int a = 0, b = 0, c = 0, d = 0;
            boolean inHole = false;
            boolean last = row == oh;
            if (!last) {
                int y = oy + row;
                int o = inset(row, oh, ro);
                a = ox + o;
                d = ox + ow - o;
                if (hole && y >= iy && y < iy + ih) {
                    int in = inset(y - iy, ih, ri);
                    b = ix + in;
                    c = ix + iw - in;
                    inHole = true;
                }
            }
            boolean same = !last && row > 0 && a == pa && b == pb && c == pc && d == pd && inHole == pHole;
            if (!same) {
                if (row > 0) flush(s, oy + runStart, oy + row, pa, pb, pc, pd, pHole);
                runStart = row;
                pa = a; pb = b; pc = c; pd = d; pHole = inHole;
            }
        }
    }

    private static void flush(Sink s, int y0, int y1, int a, int b, int c, int d, boolean hole) {
        if (hole) {
            if (b > a) s.fill(a, y0, b, y1);
            if (d > c) s.fill(c, y0, d, y1);
        } else if (d > a) {
            s.fill(a, y0, d, y1);
        }
    }
}
