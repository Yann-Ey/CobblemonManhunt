# Conception — Cobblemon Manhunt

Doc complet : https://claude.ai/artifact/Gswe3rWWZZ3Z2RXqQgqGWf — décisions dans `docs/decisions.md`.

## En une phrase
Un cache-cache géant où se faire attraper veut dire un combat Pokémon : le chassé réunit 6 légendaires, la Team Rocket le traque, une seule défaite et c'est fini.

## Déroulé
1. Trêve de 10 min : starter, équipe, personne ne peut défier.
2. Les légendaires apparaissent un par un, à 300-600 blocs du chassé : lui le voit 60 s avant les autres (le Braconnier 30 s).
3. Le traqueur donne sa position toutes les 30 s, plus souvent avec la prime (légendaires détenus) et en direct s'il vole.
4. Défi à moins de 12 blocs, impossible à refuser ni à fuir. Équipes soignées avant. Gagné : il vole un Pokémon. Perdu : fin.
5. Mi-partie : un traître (une chance sur deux) et une contre-chasse de 5 min.
6. 6 légendaires ou fin du temps : stade, niveau 50, chasseurs l'un après l'autre. Soin entre les combats seulement avec les 6.

## Architecture (`src/main/java/io/github/yanney/cobblemonmanhunt`)
- `config/ManhuntConfig` : tout l'équilibrage (`config/cobblemonmanhunt.json`).
- `game/GameManager` : phases, chrono, bordure, passage au stade, fin, et `hud()` (ce que chaque joueur a le droit de savoir).
- `game/Roles` : chassé, chasseurs et pouvoirs. `game/Tracker` : relevés de position.
- `game/Legends` : tirage, chargement du terrain au loin, apparition, capture. `game/ChaseBattles` : défis et duels. `game/StealMenu` : choix du Pokémon volé.
- `game/Twists` : traître, contre-chasse, leurre. `game/ArenaBattles`, `game/ArenaStructure` : final et stade.
- `game/GameEvents` : branchement sur les événements Cobblemon et Fabric. `game/GameSetup` + `client/SetupScreen` : menu.
- Client : `ManhuntHud` (heure, Poké Balls, repères, barre du légendaire), `Scenes` (duel, légendaire, Panthéon, enseigne ; envoyés par `game/Show`), `Notices` (notifications), `LegendBeam` (faisceau), `Heartbeat` (son et voile rouge).

## Prochaines petites tâches (pour Gemini)
- Écran de bilan de fin (au lieu du chat).
- Tenue ou particules « Team Rocket » pour les chasseurs.
- Musique de tension quand un chasseur est tout près.
