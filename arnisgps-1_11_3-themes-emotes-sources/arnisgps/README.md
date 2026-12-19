# Arnis GPS — Forge 1.20.1 (client-side)

Mini-carte GPS + grande carte (satellite ou plan) avec votre position en temps réel, calée sur une map générée par Arnis.

## Compiler (une seule commande, tout est téléchargé automatiquement)
Prérequis : **JDK 17** (Forge 1.20.1 / Gradle 8.1.1 ne tournent pas sous Java 21).

    Windows :  gradlew.bat build
    Linux/Mac: ./gradlew build

Le jar est dans `build/libs/arnisgps-forge-1.20.1-1.11.1.jar` → à copier dans `.minecraft/mods/` (Forge 1.20.1, 47.x).

Sans rien installer : poussez ce dossier sur un dépôt GitHub, l'onglet *Actions* → "Build mod" produit le jar en artefact.

## Historique des versions
### 1.11.1 (correctifs + radio)
- **Pilote automatique** : vitesse plafonnée à **160 km/h réels** (la config `autopilotMaxKmh` va de 10 à 160, avec un garde-fou qui freine au-dessus) ; accélération progressive comme une vraie voiture (environ 0 à 100 km/h en 11-12 s, de moins en moins vite ensuite) au lieu du plein gaz permanent qui montait parfois à 500 km/h.
- **Pilote automatique** : mesure de vitesse lissée sur 6 ticks (les rafales de paquets serveur faussaient la vitesse), et ignorée à la téléportation.
- **Pilote automatique** : à l'arrivée la voiture freine tout droit et s'arrête, puis le pilote se coupe (« arrivé à destination ») : fini les tours en rond autour du point d'arrivée.
- **Pilote automatique** : quand l'itinéraire disparaît ou se recalcule, la voiture ne freine plus en continu jusqu'à reculer (freiner à l'arrêt = marche arrière dans Automobility) ; la vitesse est maintenant mesurée vers l'avant uniquement.
- **Pilote automatique** : coupé tout seul si la voiture reste à plus de 40 blocs de la route pendant 5 s (message « trop loin de l'itinéraire »).
- **Manette** : toutes les touches sont relâchées quand on monte ou descend d'un véhicule (le personnage pouvait continuer à marcher tout seul), et une touche que Minecraft a relâchée (fermeture d'un menu) est ré-appuyée si le stick est toujours poussé.
- **Pilote automatique** : `C` ne l'active plus tant qu'il n'y a pas de destination (message « Choisis d'abord une destination »). `Ctrl + C` l'active quand même, en attente. Dès que l'itinéraire est prêt (dans une voiture Automobility, ou pilote en attente), une petite fenêtre demande **« Démarrer le pilote automatique ? » Oui / Non** (Entrée = Oui, Échap = Non), une seule fois par destination.
- **Radio** : nouvelle station **Hits FM** pour les musiques qui ne sont pas des trolls (touche `.` pour changer de station), et 9 nouveaux titres sur Troll FM (voir ci-dessous). Les musiques sont dans deux packs de ressources séparés, *Radio Troll* et *Radio Hits* (aucune musique dans le mod).
- Version portée à 1.11.1 (`build.gradle`, `mods.toml`).

### 1.11.0 (thèmes, config, emotes)
- Écran de configuration (Mods > ArnisGPS > Configurer) avec onglets Thème, Mini-carte, Véhicule, Performance et aperçu en direct.
- 4 thèmes : Classique, Hunter x Hunter, Chainsaw Man, Neon Genesis Evangelion, plus couleurs personnalisées pour le thème Classique et images de fond remplaçables.
- Possibilité de cacher chaque élément de l'interface (mini-carte, tableau de bord, coordonnées, vitesse, destination, manoeuvre, rue et ville, pilote auto, FPS).
- Emotes corrigées : la caméra et l'orientation du personnage ne bougent plus.

### Versions précédentes (résumé)
- **1.10** : emotes (roue `=`).
- **1.9.1** : Troll FM avec tes propres musiques `.ogg`.
- **1.9** : tableau de bord de voiture (vitesse, cap, altitude, heure, compteur, radio) et autoradio.
- **1.8** : touches par défaut revues (aucune sur Z Q S D ni les touches des véhicules MTS).
- **1.7** : choix entre plusieurs trajets, options éviter autoroutes/péages (Valhalla).
- **1.6** : rue et ville, balises, autres joueurs, recherche d'adresses avec suggestions, clic droit menu, vitesse refaite.
- **1.4** : panneau FPS, heure, recommandations et distance de rendu automatique (voir OPTIMISATION.md).

## Touches par défaut (v1.8)
Aucune touche par défaut n'utilise Z Q S D ni I K J L U P B N Y H (pour ne pas gêner la marche et les véhicules MTS), et aucune ne demande de pavé numérique. Tout reste modifiable dans Options → Contrôles → Arnis GPS.

| Touche | Action |
|---|---|
| `M` | Grande carte |
| `O` | Mini-carte : afficher/masquer |
| `R` | Fond de carte (satellite / plan / sombre) |
| `X` | Ajouter une balise ici |
| `C` | Pilote automatique (voiture Automobility) : activer/désactiver, **seulement si une destination est choisie** |
| `Ctrl` + `C` | Pilote automatique : activer **sans itinéraire** (il attend, et propose de démarrer dès que l'itinéraire est prêt) |
| `=` | Roue d'emotes (clic ou touches 1 à 8) |
| `,` / `.` / `;` | Radio : allumer-éteindre / station suivante / station précédente |
| (non assignée) | Compteur journalier : remise à zéro (Options → Contrôles → Arnis GPS) |
| `G` / `V` | Mode d'itinéraire / mini-carte qui tourne |
| Page précédente / suivante | Zoom de la mini-carte |
| `F9` / `F10` / `F8` / `F7` | Panneau FPS / fuseau horaire / profil d'optimisation / distance de rendu auto |
| `F6` / `Fin` | Manette : réglages / activer-désactiver |

(Sur un portable, les touches F et Page demandent parfois la touche Fn.) 

Si vous aviez déjà lancé le jeu avec une ancienne version, Minecraft garde vos anciennes touches : Options → Contrôles → touche « Réinitialiser » (ou « Tout réinitialiser »).

## Pilote automatique (voitures Automobility)
1. Choisissez une destination sur la grande carte (`M`), l'itinéraire se calcule.
2. Montez dans une voiture Automobility (vous devez être au volant). Sans destination, `C` ne fait rien ; `Ctrl + C` active le pilote en attente.
3. Une petite fenêtre « Démarrer le pilote automatique ? » s'ouvre dès que l'itinéraire est prêt : **Oui** et la voiture suit l'itinéraire toute seule, ralentit dans les virages et s'arrête à l'arrivée.
4. `C` de nouveau, ou descendre de la voiture (Maj), coupe le pilote. Vous pouvez ouvrir la carte pendant que la voiture roule.
5. Pendant le pilote, un panneau en haut au centre de l'écran montre la flèche de la prochaine manoeuvre, la distance avant de tourner, la rue, puis la distance restante, la durée et la vitesse.

Réglage : `autopilotMaxKmh` dans `config/arnisgps-client.toml` (50 km/h par défaut, 160 km/h maximum, accélération progressive). Tout est côté client : rien à installer sur le serveur, et Automobility n'est pas modifié (ArnisGPS reconnaît la voiture par son identifiant `automobility:automobile`).

## Manette (Switch Pro, Joy-Con, Xbox, PlayStation...)
Branchez la manette (USB ou Bluetooth) : elle est détectée toute seule (message « Manette connectée »). **`F6`** ouvre l'écran de réglage : chaque ligne est un bouton de la manette, elle s'allume en vert quand vous appuyez dessus, un clic permet de choisir son action.

Deux profils de boutons, choisis automatiquement : **À pied** et **En véhicule** (dès que vous êtes assis dans un véhicule, MTS compris).

| Manette | À pied | En véhicule |
|---|---|---|
| Stick gauche | marcher (poussé à fond = **courir**) | volant (gauche/droite) |
| Stick droit | caméra | caméra |
| ZR / ZL | attaquer / utiliser | accélérer / frein-marche arrière |
| Bouton bas (Switch B) | sauter | sauter (frein à main selon le mod) |
| Bouton droite (Switch A) | lâcher | se baisser / descendre |
| L / R | objet précédent / suivant | rien |
| L3 / R3 | courir / se baisser | rien / changer de caméra |
| Croix | caméra, carte GPS, mini-carte, chat | caméra, carte GPS, mini-carte |
| + | menu pause | menu pause |

Pour chaque bouton, l'action peut être : une action prévue (avancer, sauter, inventaire...), **n'importe quelle touche des Contrôles du jeu** (y compris celles d'un autre mod comme MTS) ou **une touche du clavier simulée** (cliquer « Simuler une touche du clavier » puis appuyer sur la touche voulue). Pour piloter une voiture MTS, réglez donc d'abord les touches dans MTS, puis associez chaque bouton de la manette à la touche correspondante dans l'onglet « En véhicule ».

Fichier de config : `config/arnisgps-gamepad.toml` (sensibilité, zone morte, seuil de course, inversion Y, tous les boutons des deux profils). Si la manette est détectée mais « non reconnue », collez sa ligne de mapping SDL dans `sdlMappings`, ou passez par Steam Input.

Limites : la manette ne pilote que le jeu en vue normale (pas les menus ni l'inventaire : utilisez la souris pour les menus), et les véhicules dont le mod lit directement le clavier sans passer par les touches de Minecraft/Forge peuvent ignorer les touches simulées : utilisez alors le réglage manette intégré de ce mod.

## Utilisation
- `M` : grande carte (glisser = déplacer, molette = zoom, clic droit = copier lat/lon, **Maj + clic droit = définir une destination**, `C`/Espace = recentrer)
- `O` : afficher/masquer la mini-carte (bas à droite)
- `R` : fond de carte **Satellite → Plan → Plan sombre** (sur la grande carte : bouton Satellite | Plan en bas à droite)
- `V` : mini-carte qui tourne avec vous (comme un GPS) ou nord toujours en haut
- `Page précédente` / `Page suivante` : zoom de la mini-carte
- metadata.json : lu dans le dossier du monde solo, sinon `config/arnisgps/metadata.json`, sinon la version embarquée (celle fournie).
- Config : `config/arnisgps-client.toml` (style, taille, zoom, rotation, retina, URL de tuiles perso, décalage X/Z, cache).

## Mini-carte GPS
- Cadre arrondi sombre avec ombre, point bleu + cône de direction, halo pulsant, "N" posé sur le cadre.
- Pastille de coordonnées ; avec une destination : pointillés + épingle (ou flèche sur le bord si hors champ) et distance. La destination s'efface toute seule à moins de 6 m.
- Chargement léger : aucune tuile préchargée, 1 thread, file prioritaire (centre d'abord), décodage hors du thread de rendu, cache disque 14 jours, tuile parente agrandie en attendant la vraie, puis fondu.
- Pastilles : fond de carte (SATELLITE/PLAN), coordonnées, vitesse (km/h), distance + heure d'arrivée estimée à *votre* vitesse.

## Itinéraire sur les rues
Maj + clic droit sur la grande carte : l'itinéraire est calculé (service OSRM public de FOSSGIS, basé sur OpenStreetMap, **connexion internet requise**) et tracé en bleu sur la mini-carte et la grande carte. La pastille affiche la distance restante le long de la route ; si vous vous écartez de plus de 45 m, il est recalculé. En cas d'échec du service : repli sur la ligne droite. Mode (`FOOT`/`BIKE`/`CAR`) ou URL OSRM perso dans la config (`routeMode`, `customRouteUrl`). Le serveur public est gratuit mais sans garantie : usage raisonnable.

## GPS complet
- **Recherche** : champ en haut de la grande carte (`M`) : tapez un lieu/une adresse + Entrée (Nominatim/OSM, limité à la zone de la carte) → destination + itinéraire.
- **Guidage** : carte « prochaine manoeuvre » (flèche, distance, consigne, nom de rue) au-dessus de la mini-carte, distance restante + durée estimée, tracé qui se « consomme » au fil du trajet.
- `G` : mode d'itinéraire à pied / vélo / voiture (recalcul immédiat).

## Version 1.7 — choix du trajet
- Sur la grande carte (`M`), dès qu'une destination est définie, le panneau **Trajets** propose plusieurs itinéraires (durée, distance, autoroute, péage, route principale). Cliquez sur une carte du panneau ou sur un tracé gris pour le suivre.
- Interrupteurs **Éviter les autoroutes**, **Éviter les péages**, **Passer par les villes** (mémorisés). Ce sont des préférences : le moteur peut quand même emprunter une autoroute s'il ne trouve pas d'autre passage ; le trajet est alors signalé en orange. Les interrupteurs ne concernent que la voiture.
- Moteur : Valhalla (serveur public FOSSGIS, 1 requête par seconde au maximum). S'il est indisponible, repli sur OSRM avec un seul trajet, options ignorées (signalé dans le panneau). Une `customRouteUrl` renseignée désactive Valhalla.
- Durée et distance affichées : estimations du moteur pour le monde réel, sans trafic.
- Transitions sur les panneaux, le zoom, le recentrage et le tracé (`animations = false` pour les couper).

## Version 1.6 — carte « façon JourneyMap »
- **Rue et ville** sous le joueur, au-dessus de la mini-carte (géocodage inverse Nominatim/OSM, mis en cache : 1 requête max toutes les 7 s, désactivable avec `showLocation = false`).
- **Vitesse (km/h) refaite** : mesurée sur l'horloge réelle (fenêtre glissante de 1,2 s), indépendante des ticks irréguliers et des paquets serveur, à 0 à l'arrêt, corrigée par l'échelle de la map (mètres réels par bloc).
- **Panneau FPS / conseils / heure en haut à GAUCHE** (la mini-carte de JourneyMap occupe le haut à droite) ; `perfHudLeft = false` pour le remettre à droite.
- **Clic droit sur la grande carte** = menu : copier les coordonnées Minecraft (X Y Z), copier lat/lon, **se téléporter ici** (`/tp`, droits opérateur requis), définir comme destination, **ajouter une balise**. Sur une balise : aller à / supprimer ; sur un joueur : aller vers / se téléporter vers.
- **Balises** (`X` pour en poser une à vos pieds) : nom + 8 couleurs, affichées sur la mini-carte et la grande carte, sauvegardées par monde/serveur dans `config/arnisgps/waypoints.json`.
- **Autres joueurs** : points colorés avec pseudo sur les deux cartes. Le client ne connaît que les joueurs chargés autour de vous (votre distance de rendu) : pour voir *tous* vos amis quel que soit l'éloignement, il faudrait un mod côté serveur.
- **Recommandations d'adresses** : la recherche renvoie jusqu'à 5 suggestions à choisir ; champ vide et sélectionné = adresses récentes + vos balises.
- **Sens uniques, sens interdits, interdictions de tourner** : gérés par le moteur d'itinéraire (OSRM/OpenStreetMap) pour les modes **voiture** et **vélo** (désormais voiture par défaut, `G` pour changer). A pied, les sens uniques ne s'appliquent pas, c'est normal. Non gérés : trafic en direct, travaux/fermetures temporaires, limites de hauteur/poids.
- **Étoiles filantes** la nuit (`[sky]` dans la config) ; le pack de textures `ArnisGPS-Sky-Water-Pack.zip` (soleil, lune, nuages, ombres douces, eau animée) se met dans `resourcepacks/`.

## Performances et FPS (v1.4)
Panneau en haut à droite (`F9`) : FPS, FPS « bas », distance de rendu/simulation, **heure** (Paris par défaut, `F10` pour changer de fuseau) et **recommandations** qui s'adaptent à vos mesures. `F7` : distance de rendu automatique (vise `targetFps`, 30 par défaut, entre `minRenderDistance` et `maxRenderDistance`). `F8` : profil d'optimisation en une touche. Détails, réglages Embeddium / Distant Horizons / Java et conseils pour votre pack : voir **OPTIMISATION.md**.

## Performances (PC modeste)
Le préchargement a été **supprimé** : seules les tuiles visibles sont chargées, une par une. Réglages dans `config/arnisgps-client.toml` :

- `tileThreads` (1 par défaut) : threads de chargement ; montez à 2-3 si votre processeur a de la marge ;
- `uploadsPerFrame` (2) : tuiles envoyées au GPU par image ;
- `maxTiles` (64) : tuiles gardées en mémoire graphique ;
- `retinaTiles` (false) : à laisser désactivé sur un PC sans carte graphique dédiée.

## Fonds de carte
Par défaut **Satellite** : photos aériennes de l'IGN (Géoplateforme, France, gratuit, sans clé), avec repli automatique sur Esri World Imagery. `Plan` = CARTO Voyager, `Plan sombre` = CARTO Dark Matter (données © OpenStreetMap contributors, style © CARTO) ; `LIGHT` et `OSM` restent disponibles via `basemap` dans la config. Les attributions sont affichées : à conserver. Pour une diffusion large, prenez un fournisseur dédié et renseignez `customTileUrl`.

## Conversion
`projection = web_mercator` (maps actuelles) : les bornes GPS sont les bords extérieurs des blocs.

    Y(lat) = ln(tan(45° + lat/2))
    lon = minGeoLon + (x - minMcX) / (maxMcX + 1 - minMcX) * (maxGeoLon - minGeoLon)
    Y   = Y(maxGeoLat) - (z - minMcZ) / (maxMcZ + 1 - minMcZ) * (Y(maxGeoLat) - Y(minGeoLat))

`projection = local` (anciennes maps) : interpolation linéaire sur `[minMc, maxMc]`. Dans les deux cas z croît vers le sud.

Après une nouvelle génération, inutile de recompiler : copiez le nouveau `metadata.json` dans `config/arnisgps/`.

Test autonome (sans Minecraft) :

    javac -d out src/main/java/fr/arnisgps/geo/*.java tools/GeoSelfTest.java && java -cp out GeoSelfTest

## Tableau de bord de voiture (v1.9)
Dès que vous êtes assis dans un véhicule (Automobility, MTS / Immersive Vehicles, n'importe quelle monture), un tableau de bord apparaît en bas au centre :
- **vitesse en km/h** au centre d'une jauge (bleue, puis orange/rouge), calculée sur le déplacement réel et l'échelle de la map Arnis ;
- **panneau de limite de vitesse** (rond rouge) si `speedLimitKmh` > 0 dans la config : le chiffre et la jauge passent au rouge quand vous dépassez ;
- **cap** (N, NE, E...) en degrés, **altitude**, **heure** (fuseau du panneau FPS) et **compteur journalier** en km (remis à zéro à chaque connexion, ou via la touche dédiée) ;
- **autoradio** : station et titre en cours ;
- **prochaine manoeuvre du GPS** (flèche + distance, puis distance restante et durée) dès qu'une destination est choisie.

La mini-carte recule d'un cran au-delà de 80 km/h (`autoZoom`).

## Troll FM : tes propres musiques (v1.9.1)
La radio joue maintenant **Troll FM**, avec TES fichiers (le mod ne contient aucune musique). Format obligatoire : **.ogg (Vorbis)**. Les fichiers vont dans un pack de ressources (modèle fourni : dossier `Radio Troll`) :
`resourcepacks/Radio Troll/assets/arnisgps/sounds/radio/`

Noms attendus (en minuscules) :
- `sommet_du_chaos.ogg` : joué EN PREMIER à chaque allumage de Troll FM ;
- `hey_its_me_verity.ogg`, `get_a_job.ogg`, `sybau.ogg` ;
- `perso_01.ogg` ... `perso_20.ogg` : n'importe quelle autre musique (affichée « Troll perso N »).

Puis : Options → Packs de ressources → activer « Radio Troll » (ou F3+T pour recharger). Conversion mp3 → ogg : Audacity (Exporter en Ogg Vorbis) ou `ffmpeg -i morceau.mp3 -c:a libvorbis -q:a 4 morceau.ogg` (le .bat du dossier le fait pour tous les mp3 d'un dossier). Seuls les fichiers présents sont joués. `radioVanillaStations = true` ajoute aussi les stations Minecraft.

## Hits FM (v1.11.1)
Musiques non troll, fichiers dans le pack *Radio Hits* : `modjo_lady`, `lmfao_party_rock_anthem`, `fex_subways_of_your_mind`, `daft_punk_one_more_time`, `pitbull_give_me_everything` (.ogg). Troll FM a aussi : `nokia_3310`, `brainrot_gigachads_drill`, `never_gonna_give_you_up`, `axel_f`, `the_troll_song`, `outro_2026`, `ben_la_pen`, `brainrotz_troll_song`, `party_troll_song`. Pour en ajouter : fichier dans le pack, entrée dans `sounds.json`, ligne dans `TROLL` ou `HITS` de `Radio.java`.

## Autoradio
`,` allume/éteint, `.` station suivante, `;` station précédente. Stations : Troll FM, Hits FM, puis (si `radioVanillaStations`) Overworld FM, Disques FM (les 16 disques avec leur titre), Nether FM, End FM, Menu FM. Tout passe par le son de Minecraft : volume = curseur **Musique** des options, aucune connexion, rien à ouvrir. La radio se coupe quand vous descendez du véhicule et reprend quand vous remontez (`radioOnlyInVehicle`).

Réglages dans la section `[car]` de `config/arnisgps-client.toml` : `dashboard`, `dashboardOnFoot`, `speedLimitKmh`, `autoZoom`, `radio`, `radioOnlyInVehicle`.

## Emotes (v1.10, corrigées en v1.11)
`=` ouvre la roue : Salut, Danse, Sauts, Hochement, Applaudir, Révérence, Boxe, Victoire. Clic sur une emote ou touche 1 à 8 ; le centre arrête l'emote ; clic droit / Échap ferme.
Ce sont de VRAIS gestes du joueur : coup de bras, accroupi, saut. Le serveur les renvoie à tout le monde : **tous les joueurs les voient, sans mod ni port à ouvrir**. **Depuis la 1.11, la caméra et l'orientation du personnage ne bougent plus du tout** (plus de toupie ni de tête qui secoue). L'emote s'arrête dès que vous bougez, ouvrez un menu, êtes touché, nagez ou montez dans un véhicule. Désactivable : `emotes = false` (section `[car]` de la config).
Limite : de vraies animations de corps entier (bras levés, danse complète) vues par les autres demanderaient le mod chez eux et sur le serveur, donc on s'en tient aux gestes vanilla.

## Thèmes et écran de configuration (v1.11)
**Mods > ArnisGPS > Configurer** (menu des mods de Forge) ouvre l'écran de réglages : onglets Thème, Mini-carte, Véhicule, Performance, avec aperçu en direct.
Thèmes : **Classique**, **Hunter x Hunter** (vert forêt, or, losanges), **Chainsaw Man** (noir, blanc cassé, rouge, trame de points manga), **Neon Genesis Evangelion** (violet, vert fluo, orange d'alerte, bandes de danger). Ils changent les couleurs de la mini-carte, du tableau de bord, du pilote automatique, de la grande carte et de la roue d'emotes. Config : `theme = "HUNTER"` etc. (section `[theme]`).
**Couleurs perso (thème Classique)** : onglet *Couleurs* de l'écran Configurer : couleur principale, fond, contour et texte en `#RRGGBB`, 12 couleurs rapides, bouton Réinitialiser (section `[theme]` de la config : `customColors`, `colorPrimary`, `colorPanel`, `colorEdge`, `colorText`).
**Cacher des interfaces** : onglet *Interface* : mini-carte, tableau de bord (et à pied), coordonnées, pastille de vitesse, destination, prochaine manoeuvre, rue et ville, panneau du pilote auto, panneau FPS (section `[interface]` de la config). Les mentions de source des cartes restent affichées.
Images : les 3 thèmes d'anime ont chacun une image intégrée au mod (`assets/arnisgps/textures/gui/themes/`), affichée en fond de l'écran de configuration. Pour la remplacer, dépose la tienne dans `config/arnisgps/themes/` (`hunter.png`, `chainsaw.png`, `evangelion.png`, `default.png`, ou `custom.png` pour tous) : elle passe avant. Ces images sont des œuvres protégées fournies par toi : garde le mod pour un usage perso et ne le publie pas tel quel.

### 1.12.0 (balade autour de Lyon + lieux iconiques)
- **Balade** : `C` sans destination active maintenant le pilote en mode balade. Dans une voiture Automobility, elle enchaîne toute seule des destinations **uniquement dans Lyon et ses alentours** (zone `roam` du metadata, 25 km autour du centre de Lyon, et dans les limites de la map) : un lieu iconique (de préférence pas encore découvert) ou un point au hasard. Si tu choisis toi-même une destination sur la carte, la balade s'arrête et la voiture va là où tu as dit. `C` (ou descendre de la voiture) coupe tout. Désactivable : `autopilotWander = false`.
- **Lieux iconiques** : le `metadata.json` du mod (`arnisgps_default_metadata.json`, ou `config/arnisgps/metadata.json`) contient une liste `landmarks` (nom, ville, lat, lon, rayon en mètres). Quand tu passes à moins du rayon d'un lieu, une notification **« X découvert »** s'affiche avec la progression de la ville (ex. `Lyon · 3/16`). Les lieux découverts sont mémorisés par monde dans `config/arnisgps/discovered.json`. Désactivable : `landmarkNotifications = false`.
- Pour ajouter tes lieux : copie le metadata dans `config/arnisgps/metadata.json` et ajoute des entrées `{"name":"...","city":"...","lat":..., "lon":..., "radius":120}` dans `landmarks`.
- Version portée à 1.12.0.