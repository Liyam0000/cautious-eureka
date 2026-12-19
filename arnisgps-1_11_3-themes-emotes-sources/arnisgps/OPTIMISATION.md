# Optimisation — viser 30 FPS avec une grande distance de rendu (Forge 1.20.1)

## Votre PC : Athlon Silver 3050U (2 cœurs), 5,6 Go de RAM — la vérité
Avec cette machine, **32 chunks à 30 FPS avec ce pack n'est pas réaliste**, et aucun mod ni réglage ne changera ça : le processeur n'a que 2 cœurs (le jeu, le serveur intégré, Embeddium et le chargement des chunks s'y battent) et la carte graphique est intégrée (elle partage la RAM, déjà très juste).
Ce qui est réaliste : **6 à 10 chunks à 30 FPS** après avoir allégé le pack, et en 20-25 FPS dès qu'un véhicule ou un train est chargé.

### Les 5 actions qui comptent le plus (dans l'ordre)
1. **RAM Java : 3 Go à 3,5 Go maximum** (`-Xms2G -Xmx3500M`). Windows et le launcher ont besoin de ~2 Go : donner plus fait *swapper* le PC sur le disque et ruine tout. SKlauncher → Paramètres → Mémoire.
2. **Retirez ces mods** (les plus coûteux pour votre config) : **MCEF** (navigateur Chromium, des centaines de Mo de RAM), **Distant Horizons** (calcule les LOD sur le processeur : trop lourd pour 2 cœurs), **Oculus** (shaders : inutilisable sur Vega intégré), **Sinytra Connector + Forgified Fabric API + Fabric Language Kotlin** si vous n'avez pas besoin de mods Fabric, les **packs de contenu Immersive Vehicles** que vous n'utilisez pas.
3. **Un seul mod de gros contenu à la fois** : MTR + addons *ou* Immersive Vehicles, pas les deux dans le même monde si possible.
4. **`F8`** (profil) puis `1` (distance automatique) : le mod fixe alors la distance de rendu à 8 max, la simulation à 5, et baisse tout seul si les FPS tombent.
5. **Fermez tout le reste** (navigateur, Discord, Spotify : le mod SpotiCraft est désactivé, gardez-le ainsi).

### Options Java adaptées à 2 cœurs
```
-Xms2G -Xmx3500M -XX:+UseG1GC -XX:ParallelGCThreads=2 -XX:ConcGCThreads=1
-XX:MaxGCPauseMillis=150 -XX:+DisableExplicitGC -XX:+PerfDisableSharedMem
```
(les gros jeux d'options « Aikar » du reste de ce guide sont prévus pour 4 cœurs et plus : à éviter chez vous.)

### Réglages Minecraft pour cette machine
Distance de rendu 6-8, simulation 5, particules minimales, nuages off, graphismes rapides, VSync off, limite de FPS 30-40 (ça laisse du processeur au chargement des chunks), biome blend 1, ombres d'entités off. Monde solo : créez-le plat/léger ou pré-générez la zone (le chargement de chunks est ce qui coûte le plus à 2 cœurs).

---

## Ce qu'il faut savoir d'abord (machines plus puissantes)
32 chunks de **vraie** distance de rendu coûtent environ 4 200 chunks affichés (contre ~600 à 12 chunks). Avec un gros pack (Immersive Vehicles, MTR, shaders…), les 30 FPS à 32 chunks dépendent surtout de votre processeur et de votre carte graphique : aucun mod ne le garantit sur toutes les machines.
Ce qui marche vraiment : **garder 10-14 chunks vanilla et laisser Distant Horizons (déjà installé) dessiner le lointain**. Vous voyez aussi loin qu'à 32 chunks pour une fraction du coût.

## Ce que fait Arnis GPS (v1.4), sans aucun mixin
| Touche | Effet |
|---|---|
| `F9` | Affiche/masque le panneau en haut à droite : FPS, FPS « bas » (saccades), distance de rendu, heure, conseil du moment |
| `F7` | Distance de rendu **automatique** on/off : elle baisse d'un cran (2 si les FPS s'effondrent) quand la moyenne passe sous `targetFps - 3`, et remonte lentement (après 20 s de marge, jamais dans la minute qui suit une baisse) jusqu'à `maxRenderDistance` |
| `F8` | **Profil d'optimisation** : graphismes rapides, nuages off, particules minimales, fondu des biomes 1, mipmaps 1, distance des entités 75 %, ombres d'entités off, simulation ≤ 8 |
| `F10` | Change le fuseau de l'horloge (Paris par défaut). N'importe quel fuseau Java dans la config : `timeZone = "America/New_York"` |

Le réglage automatique ne bouge pas pendant les 20 premières secondes après l'arrivée dans un monde, ni quand un menu est ouvert, ni quand la fenêtre n'est pas active, ni si votre limiteur de FPS est sous la cible.
Config : `config/arnisgps-client.toml`, section `[performance]` (`targetFps`, `minRenderDistance`, `maxRenderDistance`, `perfHudY`…).

## Réglages à faire une fois
**Minecraft** : distance de rendu 12 (si Distant Horizons), **distance de simulation 6-8** (c'est elle qui fait ramer le solo avec beaucoup de mods), VSync off, limite de FPS 60 ou plus.

**Embeddium** (Options → Performance) : face culling activé, fog occlusion activé, « animer seulement les textures visibles » activé, mises à jour de chunks différées (« always defer »)  si vous préférez la fluidité à la rapidité d'apparition des chunks. Threads de construction de chunks : laissez sur automatique, ou `nombre de cœurs - 2`.

**Distant Horizons** : qualité moyenne (ou basse), distance 64-128 chunks, préréglage de charge CPU bas. Ses premiers calculs sont lourds : laissez-le générer la zone une fois.

**Shaders (Oculus)** : désactivés si vous visez 30 FPS, c'est le plus gros gain possible. Avec Distant Horizons, un shader coûte encore plus cher.

## Mémoire et options Java (SKlauncher → Paramètres → RAM / arguments JVM)
Avec ~150 mods, 4 Go ne suffisent pas. Si votre PC a 16 Go : **-Xms4G -Xmx8G**. Avec 8 Go de RAM au total : `-Xmx5G` maximum. Arguments conseillés (Java 17) :

```
-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=100 -XX:+DisableExplicitGC
-XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1HeapRegionSize=8M
-XX:G1ReservePercent=20 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4
-XX:InitiatingHeapOccupancyPercent=15 -XX:G1MixedGCLiveThresholdPercent=90
-XX:SurvivorRatio=32 -XX:MaxTenuringThreshold=1 -XX:+PerfDisableSharedMem
```
(Il faut `-XX:+UnlockExperimentalVMOptions` en tête de ligne sur certaines versions de Java.) Ça réduit surtout les saccades dues au ramasse-miettes : le panneau affichera moins d'écart entre « FPS » et « bas ».

## Dans votre pack (d'après vos captures — je n'en vois qu'une partie)
- **Déjà bien** : Embeddium + Extra, FerriteCore, ModernFix, ImmediatelyFast, Entity Culling, Dynamic FPS, Memory Leak Fix, Packet Fixer, BlueMap désactivé.
- **À tester en retirant un par un** (se recoupent ou gain douteux) : *GPUBooster*, *BadOptimizations* (recoupe ModernFix/FerriteCore), *Fastload* (ModernFix fait déjà la même chose), *Starlight (Forge)* (peut poser des soucis avec d'autres mods de chunks).
- **Les plus lourds** : *MCEF* (un navigateur Chromium complet en RAM : ne le gardez que si vous utilisez les navigateurs des ordinateurs/appareils *Ultreon, MineChromatic, Omnixerio*), *Immersive Vehicles* + packs de contenu (IFS, OCP, KMW : beaucoup de modèles 3D), *MTR* et ses addons, *TrafficCraft*.
- **Sinytra Connector + Forgified Fabric API + Fabric Language Kotlin** : coûtent du temps de démarrage et un peu de mémoire ; gardez-les seulement pour les mods Fabric dont vous avez besoin.
- Méthode : retirez-en un, relancez, regardez le panneau FPS au même endroit du monde pendant 30 s.

## Ce que cette version ne fait pas
Elle ne peut pas accélérer la construction des chunks (c'est le travail d'Embeddium) ni charger plus vite les chunks du serveur intégré : elle ajuste ce qui peut l'être proprement (distance de rendu, profil de réglages) et vous montre où ça coince.
