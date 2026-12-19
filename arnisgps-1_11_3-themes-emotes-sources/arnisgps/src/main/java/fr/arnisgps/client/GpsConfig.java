package fr.arnisgps.client;

import net.minecraftforge.common.ForgeConfigSpec;

public final class GpsConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.EnumValue<MapStyle> MAP_STYLE;
    public static final ForgeConfigSpec.ConfigValue<String> CUSTOM_TILE_URL;
    public static final ForgeConfigSpec.EnumValue<RouteMode> ROUTE_MODE;
    public static final ForgeConfigSpec.ConfigValue<String> CUSTOM_ROUTE_URL;
    public static final ForgeConfigSpec.ConfigValue<String> VALHALLA_URL;
    public static final ForgeConfigSpec.BooleanValue AVOID_HIGHWAYS;
    public static final ForgeConfigSpec.BooleanValue AVOID_TOLLS;
    public static final ForgeConfigSpec.BooleanValue PREFER_TOWNS;
    public static final ForgeConfigSpec.BooleanValue ANIMATIONS;
    public static final ForgeConfigSpec.BooleanValue RETINA;
    public static final ForgeConfigSpec.BooleanValue HUD_ENABLED;
    public static final ForgeConfigSpec.BooleanValue HUD_ROTATE;
    public static final ForgeConfigSpec.IntValue HUD_SIZE;
    public static final ForgeConfigSpec.IntValue HUD_ZOOM;
    public static final ForgeConfigSpec.IntValue MAX_TILES;
    public static final ForgeConfigSpec.IntValue TILE_THREADS;
    public static final ForgeConfigSpec.IntValue UPLOADS_PER_FRAME;
    public static final ForgeConfigSpec.BooleanValue SHOW_LOCATION;
    public static final ForgeConfigSpec.BooleanValue PERF_HUD_LEFT;
    public static final ForgeConfigSpec.BooleanValue SHOOTING_STARS;
    public static final ForgeConfigSpec.IntValue METEOR_INTERVAL;
    public static final ForgeConfigSpec.BooleanValue PERF_HUD;
    public static final ForgeConfigSpec.IntValue PERF_HUD_Y;
    public static final ForgeConfigSpec.BooleanValue SHOW_TIME;
    public static final ForgeConfigSpec.ConfigValue<String> TIME_ZONE;
    public static final ForgeConfigSpec.BooleanValue AUTO_RENDER_DISTANCE;
    public static final ForgeConfigSpec.IntValue TARGET_FPS;
    public static final ForgeConfigSpec.IntValue MIN_RENDER_DISTANCE;
    public static final ForgeConfigSpec.IntValue MAX_RENDER_DISTANCE;
    public static final ForgeConfigSpec.IntValue AUTOPILOT_MAX_KMH;
    public static final ForgeConfigSpec.BooleanValue DASH_ENABLED;
    public static final ForgeConfigSpec.BooleanValue DASH_ON_FOOT;
    public static final ForgeConfigSpec.IntValue SPEED_LIMIT_KMH;
    public static final ForgeConfigSpec.BooleanValue AUTO_ZOOM;
    public static final ForgeConfigSpec.BooleanValue RADIO_ENABLED;
    public static final ForgeConfigSpec.BooleanValue RADIO_ONLY_IN_VEHICLE;
    public static final ForgeConfigSpec.BooleanValue RADIO_VANILLA;
    public static final ForgeConfigSpec.BooleanValue EMOTES_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<String> THEME;
    public static final ForgeConfigSpec.BooleanValue THEME_IMAGE;
    public static final ForgeConfigSpec.BooleanValue CUSTOM_COLORS;
    public static final ForgeConfigSpec.ConfigValue<String> COLOR_PRIMARY, COLOR_PANEL, COLOR_EDGE, COLOR_TEXT;
    public static final ForgeConfigSpec.BooleanValue SHOW_COORDS, SHOW_SPEED_PILL, SHOW_DEST_PILL, SHOW_MANEUVER, SHOW_AUTOPILOT_HUD;
    public static final ForgeConfigSpec.DoubleValue OFFSET_X;
    public static final ForgeConfigSpec.DoubleValue OFFSET_Z;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        MAP_STYLE = b.comment("Fond de carte : SATELLITE (photos aériennes IGN), VOYAGER (plan), DARK (plan sombre), LIGHT, OSM. Touche R ou bouton de la grande carte pour changer en jeu.")
                .defineEnum("basemap", MapStyle.SATELLITE);
        CUSTOM_TILE_URL = b.comment("URL de tuiles personnalisée ({z}/{x}/{y}, optionnel {r} et {s}). Vide = utiliser mapStyle. Respectez la politique d'usage du serveur choisi.")
                .define("customTileUrl", "");
        ROUTE_MODE = b.comment("Type d'itinéraire : FOOT (à pied), BIKE (vélo), CAR (voiture). Service OSRM public de FOSSGIS : connexion internet requise.")
                .defineEnum("routeMode", RouteMode.CAR);
        CUSTOM_ROUTE_URL = b.comment("URL OSRM personnalisée avec {lon1},{lat1};{lon2},{lat2} et ?overview=full&geometries=geojson. Vide = utiliser routeMode.")
                .define("customRouteUrl", "");
        VALHALLA_URL = b.comment("Service Valhalla (trajets proposés, sans autoroute, sans péage). Vide = ancien service OSRM, un seul trajet.")
                .define("valhallaUrl", "https://valhalla1.openstreetmap.de/route");
        AVOID_HIGHWAYS = b.comment("Voiture : éviter les autoroutes (préférence : impossible à garantir sur tous les trajets)")
                .define("avoidHighways", false);
        AVOID_TOLLS = b.comment("Voiture : éviter les péages").define("avoidTolls", false);
        PREFER_TOWNS = b.comment("Voiture : passer par les villes (évite autoroutes et grands axes rapides)")
                .define("preferTowns", false);
        ANIMATIONS = b.comment("Petites transitions (panneaux, zoom, recentrage, tracé)").define("animations", true);
        RETINA = b.comment("Tuiles haute définition (@2x) quand le style les supporte : plus net, mais 4x plus de mémoire GPU et de téléchargement.")
                .define("retinaTiles", false);
        HUD_ENABLED = b.comment("Afficher la mini-carte au démarrage (touche O pour basculer)")
                .define("hudEnabled", true);
        HUD_ROTATE = b.comment("Mini-carte qui tourne avec le joueur (le haut = là où vous regardez), comme un GPS. Touche V pour basculer.")
                .define("hudRotate", true);
        HUD_SIZE = b.comment("Taille de la mini-carte (pixels GUI)").defineInRange("hudSize", 140, 80, 256);
        HUD_ZOOM = b.comment("Zoom de la mini-carte (17 ~ quartier, 19 ~ rue). Page précédente/suivante en jeu.")
                .defineInRange("hudZoom", 17, 12, 19);
        MAX_TILES = b.comment("Nombre max de tuiles gardées en mémoire GPU (256x256x4 octets chacune, x4 en retina)")
                .defineInRange("maxTiles", 64, 24, 1024);
        TILE_THREADS = b.comment("Threads de chargement des tuiles. 1 = le plus léger (PC modeste) ; 2-3 = plus rapide si votre processeur a de la marge.")
                .defineInRange("tileThreads", 1, 1, 4);
        UPLOADS_PER_FRAME = b.comment("Nombre max de tuiles envoyées au GPU par image. Bas = pas de saccade (PC modeste).")
                .defineInRange("uploadsPerFrame", 2, 1, 8);
        SHOW_LOCATION = b.comment("Afficher la rue et la ville au-dessus de la mini-carte (Nominatim/OSM : 1 requête max toutes les 7 s, mise en cache)")
                .define("showLocation", true);
        b.push("sky");
        SHOOTING_STARS = b.comment("Étoiles filantes la nuit (overworld). Coût quasi nul.").define("shootingStars", true);
        METEOR_INTERVAL = b.comment("Temps moyen entre deux étoiles filantes (secondes)").defineInRange("meteorIntervalSeconds", 12, 3, 120);
        b.pop();
        b.push("performance");
        PERF_HUD = b.comment("Afficher FPS + recommandations + heure en haut à droite (touche F9 pour basculer)")
                .define("perfHud", true);
        PERF_HUD_LEFT = b.comment("Panneau FPS en haut à GAUCHE (true) ou à droite (false). A gauche par défaut : la mini-carte de JourneyMap occupe le haut à droite.")
                .define("perfHudLeft", true);
        PERF_HUD_Y = b.comment("Position verticale du panneau (pixels GUI depuis le haut ; augmentez si les effets de potion le chevauchent)")
                .defineInRange("perfHudY", 6, 0, 300);
        SHOW_TIME = b.comment("Afficher l'heure réelle dans le panneau").define("showTime", true);
        TIME_ZONE = b.comment("Fuseau horaire de l'horloge (touche F10 pour parcourir une liste). N'importe quel identifiant Java valide : Europe/Paris, America/New_York, Asia/Tokyo, UTC...")
                .define("timeZone", "Europe/Paris");
        AUTO_RENDER_DISTANCE = b.comment("Distance de rendu automatique : baisse/monte la distance entre minRenderDistance et maxRenderDistance pour tenir targetFps (touche F7 pour basculer)")
                .define("autoRenderDistance", true);
        TARGET_FPS = b.comment("FPS visés par la distance de rendu automatique").defineInRange("targetFps", 30, 20, 120);
        MIN_RENDER_DISTANCE = b.comment("Distance de rendu minimale que l'automatisme peut atteindre (chunks)")
                .defineInRange("minRenderDistance", 4, 2, 32);
        MAX_RENDER_DISTANCE = b.comment("Distance de rendu maximale que l'automatisme peut atteindre (chunks). Mettez 32 si votre PC le supporte ; sur un petit processeur (2 coeurs) 8-12 est réaliste.")
                .defineInRange("maxRenderDistance", 12, 8, 32);
        b.pop();
        AUTOPILOT_MAX_KMH = b.comment("Pilote automatique (voitures Automobility, touche C) : vitesse de croisière max en km/h réels (160 max, accélération réaliste ; selon l'échelle de la map). La voiture ralentit toute seule dans les virages et à l'arrivée.")
                .defineInRange("autopilotMaxKmh", 50, 10, 160);
        b.push("car");
        DASH_ENABLED = b.comment("Tableau de bord (vitesse km/h, cap, heure, compteur journalier, radio, prochaine manoeuvre) quand vous etes dans un vehicule")
                .define("dashboard", true);
        DASH_ON_FOOT = b.comment("Afficher aussi le tableau de bord a pied")
                .define("dashboardOnFoot", false);
        SPEED_LIMIT_KMH = b.comment("Limite de vitesse en km/h : panneau + alerte rouge quand vous la depassez. 0 = desactive.")
                .defineInRange("speedLimitKmh", 0, 0, 200);
        AUTO_ZOOM = b.comment("En vehicule, la mini-carte recule d'un cran au-dela de 80 km/h")
                .define("autoZoom", true);
        RADIO_ENABLED = b.comment("Autoradio (touches virgule / point / point-virgule). Musiques du jeu, volume = curseur Musique des options.")
                .define("radio", true);
        RADIO_ONLY_IN_VEHICLE = b.comment("La radio se coupe quand vous descendez du vehicule et reprend quand vous remontez")
                .define("radioOnlyInVehicle", true);
        RADIO_VANILLA = b.comment("Ajouter aussi les stations Minecraft (Overworld FM, Disques FM, Nether FM...) en plus de Troll FM")
                .define("radioVanillaStations", false);
        EMOTES_ENABLED = b.comment("Panneau d'emotes (touche =) : vrais gestes du joueur (bras, accroupi, saut), visibles par tous les joueurs, sans toucher a la camera")
                .define("emotes", true);
        b.pop();
        b.push("theme");
        THEME = b.comment("Theme de l'interface : DEFAULT, HUNTER (Hunter x Hunter), CHAINSAW (Chainsaw Man), EVANGELION. Plus simple : Mods > ArnisGPS > Configurer.")
                .define("theme", "DEFAULT");
        THEME_IMAGE = b.comment("Afficher ton image perso (config/arnisgps/themes/<theme>.png ou .jpg) en fond de l'ecran de configuration")
                .define("themeImage", true);
        CUSTOM_COLORS = b.comment("Couleurs perso (s'appliquent seulement avec le theme DEFAULT / Classique)")
                .define("customColors", false);
        COLOR_PRIMARY = b.comment("Couleur principale (jauge, boutons, distance proche), format #RRGGBB").define("colorPrimary", "#3B82F6");
        COLOR_PANEL = b.comment("Couleur du fond des cadres et panneaux, format #RRGGBB").define("colorPanel", "#0F1420");
        COLOR_EDGE = b.comment("Couleur des contours, format #RRGGBB").define("colorEdge", "#2C3855");
        COLOR_TEXT = b.comment("Couleur du texte principal, format #RRGGBB").define("colorText", "#E6ECF5");
        b.pop();
        b.push("interface");
        SHOW_COORDS = b.comment("Pastille des coordonnees sous la mini-carte").define("showCoords", true);
        SHOW_SPEED_PILL = b.comment("Pastille de vitesse sous la mini-carte").define("showSpeedPill", true);
        SHOW_DEST_PILL = b.comment("Pastille de destination (distance, duree)").define("showDestination", true);
        SHOW_MANEUVER = b.comment("Carte de la prochaine manoeuvre au-dessus de la mini-carte").define("showManeuver", true);
        SHOW_AUTOPILOT_HUD = b.comment("Panneau du pilote automatique en haut de l'ecran").define("showAutopilotPanel", true);
        b.pop();
        OFFSET_X = b.comment("Décalage X (blocs) si votre map Arnis a été déplacée").defineInRange("offsetX", 0.0, -1.0e7, 1.0e7);
        OFFSET_Z = b.comment("Décalage Z (blocs) si votre map Arnis a été déplacée").defineInRange("offsetZ", 0.0, -1.0e7, 1.0e7);
        SPEC = b.build();
    }

    private GpsConfig() {}
}
