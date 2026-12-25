# Pièges connus (à lire avant de coder)

## Hérités du One Block (même stack)
- **Cobblemon 1.8 en dev** : il faut GraalVM en `localRuntime` (sinon le jeu se fige au chargement, `NoClassDefFoundError: org/graalvm/polyglot/HostAccess`).
- **Serveur de dev** : icu4j (bibliothèque client de Minecraft) est retiré par Loom ; GraalVM en a besoin → `devServerExtra` dans build.gradle. Testé par `tools/ci/server-smoke.sh` en CI.
- **Fonctions Kotlin de Cobblemon depuis Java** : compagnon → `PokemonProperties.Companion.parse(...)` ; paramètres par défaut non générés → les passer tous ; observables → `subscribe(Priority.NORMAL, (Consumer<Event>) Classe::methode)` (le cast évite l'ambiguïté avec la surcharge Kotlin).
- **Ne jamais recompiler pendant qu'un jeu de test tourne** (jar verrouillé sous Windows, crash).
- Noms français des Pokémon : vérifier (ex. Lewsor = Elgyem, Neitram = Beheeyem).
- **Mixin client sans refmap = crash dans le vrai jeu** : les mixins client vont dans `src/client/resources/<modid>.client.mixins.json`. `tools/ci/check_jar.py` le vérifie.
- **GameTest** : deux tests qui touchent le même état global doivent avoir des `batch` différents.

## Propres au Manhunt
- **Terrain au loin** : ne jamais demander la hauteur d'un chunk non chargé (gel du serveur). `Legends` pose un ticket, attend que le terrain soit prêt, puis fait apparaître le Pokémon.
- **Duels** : `ChaseBattles.duel` est le seul endroit qui lance un combat entre joueurs ; tout autre combat entre joueurs est refusé pendant une partie.
- **Fuite** : Cobblemon coupe un combat entre joueurs trop éloignés (32 blocs) ; `ChaseBattles.leash` les ramène avant.
- **Secrets** : tout ce qui est envoyé au client peut être lu. `GameManager.hud` n'envoie à chacun que ce qu'il a le droit de voir ; le traître n'y est jamais.

## Français partout
`en_us.json` contient volontairement les textes français (choix de Yann) : modifier les deux fichiers à la fois.

## Joueurs
Un spectateur ou un joueur sans Pokémon ne doit jamais être mis dans un combat (`Parties.canFight`).

## Stade
- **Chunks gardés chargés** : sans ticket (`ArenaStructure.HOLD`), chaque bloc posé loin des joueurs recharge son chunk et fige le serveur.
- **Pose chunk par chunk** (`ArenaFile.order`) : couche par couche, la première fait de l'ombre sur tout le terrain et l'image se fige chez les joueurs proches.
- **Toit** : le stade est au-dessus du point de départ du monde. `ArenaZone` redescend sur le terrain un joueur sans lit qui réapparaît.

## Coupures et morts (essais du 25/12)

- Le mod enregistre sa partie toutes les 10 s, Minecraft le monde et les joueurs toutes les 5 min. Le monde est donc enregistré au lancement (`SavedGame.saveWorld`), sinon une coupure au début rend la partie sans le kit.
- Une mort coupe un combat Cobblemon : pas de dégâts pendant la finale (`ALLOW_DAMAGE`), sauf `/kill` et le vide.
- `getHeight` donne le toit du stade une fois celui-ci collé : passer par `ArenaZone.groundUnder` pour poser quelque chose au sol.
- Le stade est sombre par endroits : `ArenaZone.noSpawn` y bloque les apparitions de Minecraft (mixin) et de Cobblemon.
- Un joueur mort à l'appel du combat final réapparaît avant (`GameManager.reviveAll`), sinon le combat démarre par-dessus son écran de mort.

## Enregistrement toutes les 30 s (2026-12-25)
- Minecraft n'enregistre les joueurs que toutes les 5 min, mais les blocs et coffres en continu. `PlayerSaves` enregistre donc les joueurs toutes les 30 s, comme Cobblemon ses équipes.
- Les fichiers sont écrits hors du fil du jeu : sur le PC de Yann, `PlayerList.saveAll()` y prenait 41 ms en général, une fois 1,1 s. Attendre la fin de l'écriture (`writing.join()`) avant que Minecraft n'écrive les mêmes.
- Ne pas appeler `saveEverything` à la place : il réécrit aussi les entités et les chunks.
- En solo, l'inventaire de l'hôte est relu dans `level.dat`, pas dans `playerdata`.
- Restent à 5 min : succès, statistiques, objets posés au sol et autres entités. Mettre le jeu en pause en solo enregistre tout.
