package fr.arnisgps.client;

/**
 * Fonds de carte. {r} = suffixe retina ("@2x" ou vide), {s} = sous-domaine.
 * SATELLITE : photos aériennes IGN (Géoplateforme, France, sans clé), repli Esri World Imagery.
 * Plans : CARTO (données © OpenStreetMap contributors, style © CARTO) ou OpenStreetMap.
 */
public enum MapStyle {
    SATELLITE("Satellite",
            "https://data.geopf.fr/wmts?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0&LAYER=ORTHOIMAGERY.ORTHOPHOTOS"
                    + "&STYLE=normal&TILEMATRIXSET=PM&TILEMATRIX={z}&TILEROW={y}&TILECOL={x}&FORMAT=image/jpeg",
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
            0xFF1B1D22, true, "\u00A9 IGN \u00B7 Esri"),
    VOYAGER("Plan", "https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png", null,
            0xFFEAE6DF, false, "\u00A9 OSM \u00B7 CARTO"),
    DARK("Plan sombre", "https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png", null,
            0xFF1B1D22, true, "\u00A9 OSM \u00B7 CARTO"),
    LIGHT("Plan clair", "https://{s}.basemaps.cartocdn.com/light_all/{z}/{x}/{y}{r}.png", null,
            0xFFE9E9E9, false, "\u00A9 OSM \u00B7 CARTO"),
    OSM("OpenStreetMap", "https://tile.openstreetmap.org/{z}/{x}/{y}.png", null,
            0xFFF2EFE9, false, "\u00A9 OpenStreetMap");

    public final String label;
    public final String url;
    /** Serveur de secours si le principal ne répond pas (peut être null). */
    public final String fallbackUrl;
    public final int bg;
    public final boolean dark;
    public final String attribution;

    MapStyle(String label, String url, String fallbackUrl, int bg, boolean dark, String attribution) {
        this.label = label;
        this.url = url;
        this.fallbackUrl = fallbackUrl;
        this.bg = bg;
        this.dark = dark;
        this.attribution = attribution;
    }

    public boolean isSatellite() { return this == SATELLITE; }

    /** Touche B : Satellite -> Plan -> Plan sombre -> Satellite (les autres via le fichier de config). */
    public MapStyle next() {
        return switch (this) {
            case SATELLITE -> VOYAGER;
            case VOYAGER -> DARK;
            default -> SATELLITE;
        };
    }

    /** Bouton de la grande carte : bascule satellite <-> plan. */
    public MapStyle toggleSatellite() {
        return isSatellite() ? VOYAGER : SATELLITE;
    }
}
