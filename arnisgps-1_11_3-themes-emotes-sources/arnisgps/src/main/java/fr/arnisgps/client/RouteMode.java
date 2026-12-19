package fr.arnisgps.client;

/** Modes d'itinéraire : profil Valhalla (principal) et URL OSRM de secours, serveurs publics FOSSGIS. */
public enum RouteMode {
    FOOT("A pied", "pedestrian", "https://routing.openstreetmap.de/routed-foot/route/v1/driving/{lon1},{lat1};{lon2},{lat2}?overview=full&geometries=geojson&steps=true"),
    BIKE("Velo", "bicycle", "https://routing.openstreetmap.de/routed-bike/route/v1/driving/{lon1},{lat1};{lon2},{lat2}?overview=full&geometries=geojson&steps=true"),
    CAR("Voiture", "auto", "https://routing.openstreetmap.de/routed-car/route/v1/driving/{lon1},{lat1};{lon2},{lat2}?overview=full&geometries=geojson&steps=true");

    public final String label;
    public final String costing;
    public final String url;

    RouteMode(String label, String costing, String url) {
        this.label = label;
        this.costing = costing;
        this.url = url;
    }
}
