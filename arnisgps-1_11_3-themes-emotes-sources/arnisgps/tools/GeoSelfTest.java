import fr.arnisgps.geo.*;
public class GeoSelfTest {
    static int fail = 0;
    static void check(String n, boolean ok) { System.out.println((ok ? "OK   " : "FAIL ") + n); if (!ok) fail++; }
    static boolean near(double a, double b, double e) { return Math.abs(a - b) <= e; }
    public static void main(String[] a) {
        // metadata.json fourni (web_mercator)
        double s0 = 45.21258879020804, n0 = 46.42566846234424, w0 = 3.80743829113638, e0 = 6.440295708863619;
        GeoMapper m = new GeoMapper(-102016, 102015, -67808, 67087, s0, n0, w0, e0, 0, 0, true);
        check("coin NO", near(m.lat(-67808), n0, 1e-10) && near(m.lon(-102016), w0, 1e-10));
        check("coin SE (bord exterieur du dernier bloc)", near(m.lat(67088), s0, 1e-10) && near(m.lon(102016), e0, 1e-10));
        // points calcules par le code Rust d'Arnis (src/projection/web_mercator.rs), origine 45.819195, 5.123867
        double[][] ref = {
                {0, 0, 45.819195000000, 5.123867000000},
                {-50000.5, -40000.25, 46.177763998802, 4.478653566249},
                {73456, 12345, 45.708063061009, 6.071753480927},
                {-101000, 66000, 45.222478596760, 3.820548897004},
                {99999, -66666, 46.415509700573, 6.414268059223},
                {1, -360, 45.822432463657, 5.123879904140}};
        double worst = 0, back = 0;
        for (double[] r : ref) {
            worst = Math.max(worst, GeoMath.haversine(m.lat(r[1]), m.lon(r[0]), r[2], r[3]));
            back = Math.max(back, Math.hypot(m.x(r[3]) - r[0], m.z(r[2]) - r[1]));
        }
        System.out.printf("ecart max avec Arnis : %.6f m, retour : %.6f bloc%n", worst, back);
        check("Minecraft -> GPS = Arnis (< 1 cm)", worst < 0.01);
        check("GPS -> Minecraft = Arnis (< 0.01 bloc)", back < 0.01);
        check("sud = z croissant, est = x croissant", m.lat(1000) < m.lat(0) && m.lon(1000) > m.lon(0));
        check("inBounds", m.inBounds(-102016, -67808) && m.inBounds(102015.9, 67087.9)
                && !m.inBounds(-102017, 0) && !m.inBounds(102016, 0) && !m.inBounds(0, 67088));
        GeoMapper auto = new GeoMapper(-102016, 102015, -67808, 67087, s0, n0, w0, e0, 0, 0);
        check("projection deduite : web_mercator", auto.webMercator && auto.lat(12345) == m.lat(12345));
        GeoMapper loc = new GeoMapper(0, 106104, 0, 66514, 45.65, 46.25, 4.76, 6.13, 0, 0);
        check("ancienne projection local inchangee", !loc.webMercator && near(loc.lat(33257), 45.95, 1e-12)
                && near(loc.lon(53052), 5.445, 1e-12) && near(loc.z(45.95), 33257, 1e-6));
        GeoMapper off = new GeoMapper(0, 100, 0, 100, 45, 46, 4, 5, 50, -20);
        check("offset", near(off.lon(50), 4, 1e-12) && near(off.lat(-20), 46, 1e-12));
        // Mercator : ancrages independants
        check("(0,0) = centre du monde z5", near(Mercator.lonToPx(0, 5), 4096, 1e-9) && near(Mercator.latToPx(0, 5), 4096, 1e-9));
        int pz = 10;
        int px0 = (int) Math.floor(Mercator.lonToPx(2.3522, pz) / 256), py0 = (int) Math.floor(Mercator.latToPx(48.8566, pz) / 256);
        System.out.println("Paris z10 -> " + px0 + "/" + py0);
        check("tuile Paris z10 = 518/352", px0 == 518 && py0 == 352);
        int lz = 12;
        int lx = (int) Math.floor(Mercator.lonToPx(4.8357, lz) / 256), ly = (int) Math.floor(Mercator.latToPx(45.7640, lz) / 256);
        System.out.println("Lyon z12 -> " + lx + "/" + ly);
        check("tuile Lyon z12 = 2103/1461", lx == 2103 && ly == 1461);
        double px = Mercator.lonToPx(5.1, 17), py = Mercator.latToPx(46.0, 17);
        check("aller-retour Mercator", near(Mercator.pxToLon(px, 17), 5.1, 1e-9) && near(Mercator.pxToLat(py, 17), 46.0, 1e-9));
        try { new GeoMapper(0, 0, 0, 1, 0, 1, 0, 1, 0, 0); check("metadata invalide rejetee", false); }
        catch (IllegalArgumentException e) { check("metadata invalide rejetee", true); }
        System.out.println(fail == 0 ? "TOUS LES TESTS PASSENT" : fail + " ECHEC(S)");
        System.exit(fail);
    }
}
