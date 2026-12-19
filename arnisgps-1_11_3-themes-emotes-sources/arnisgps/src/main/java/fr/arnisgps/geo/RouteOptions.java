package fr.arnisgps.geo;

/** Préférences d'un itinéraire en voiture (sans effet à pied / à vélo). */
public record RouteOptions(boolean avoidHighways, boolean avoidTolls, boolean preferTowns) {
    public static final RouteOptions NONE = new RouteOptions(false, false, false);

    /** « Par les villes » implique d'éviter les autoroutes. */
    public boolean noHighway() { return avoidHighways || preferTowns; }

    public RouteOptions withoutHighways() { return new RouteOptions(true, avoidTolls, preferTowns); }
}
