<p align="center">
  <img src="docs/logo.png" width="256" alt="Logo de Cobblemon Manhunt">
</p>

# Cobblemon Manhunt

Mod Fabric 1.21.1 pour une vidéo : une **chasse à l'homme Pokémon**. Un joueur doit réunir 6 légendaires pendant que ses amis, la **Team Rocket**, le traquent. **Un seul combat perdu contre un chasseur et c'est fini.**

Requis : Cobblemon 1.8.4, Fabric API, Fabric Language Kotlin (chez tous les joueurs). Facultatif : Mega Showdown.

- `/manhunt menu` : choisir le chassé, tous les réglages, et lancer.
- `/manhunt role <joueur> pisteur|braconnier|costaud` : imposer un pouvoir (sinon tirage au sort).
- `/manhunt stade` : passer tout de suite au final. `/manhunt stop` : tout arrêter.
- Touches : **G** défier, **V** leurre Zoroark, **K** contre-chasse, **H** cacher tout l'affichage. **Tab** : pouvoir et touches utilisables. Sans touche : `/defi`, `/leurre`, `/contrechasse`.
- Tests rapides : `/manhunt debug legendaire|treve|mi-partie|pantheon|seed <graine>`.
- Images des Pokémon en pixel art : pack de textures privé `pokemon-pixel-art.zip`, à activer chez chaque joueur (non redistribuable, donc pas dans ce dépôt). Sans lui, les modèles 3D de Cobblemon sont affichés.

Le stade (`arena.nbt`, non redistribuable) se met dans `config/cobblemonmanhunt/arenas/` ; celui du mod gambling est trouvé tout seul. Sans stade, le final se joue sur place.

Docs : `docs/conception.md`, `docs/decisions.md`, `docs/tests.md`, `AGENTS.md`.

## Logo

Le chasseur derrière sa proie, sous une lune de sang, photographié dans le jeu avec le Studio photo de [BrollStudio](https://github.com/Yann-Ey/BrollStudio). Le chasseur, la Master Ball et la lune ont été faits pour ce mod.
