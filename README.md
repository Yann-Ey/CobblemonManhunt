# Cobblemon Manhunt

Mod Fabric 1.21.1 pour une vidéo : une **chasse à l'homme Pokémon**. Un joueur doit réunir 6 légendaires pendant que ses amis, la **Team Rocket**, le traquent. **Un seul combat perdu contre un chasseur et c'est fini.**

Requis : Cobblemon 1.8.4, Fabric API, Fabric Language Kotlin (chez tous les joueurs). Facultatif : Mega Showdown.

- `/manhunt menu` : choisir le chassé, tous les réglages, et lancer.
- `/manhunt role <joueur> pisteur|braconnier|costaud` : imposer un pouvoir (sinon tirage au sort).
- `/manhunt stade` : passer tout de suite au final. `/manhunt stop` : tout arrêter.
- Touches : **G** défier, **V** leurre Zoroark, **K** contre-chasse, **H** cacher le tableau. Sans touche : `/defi`, `/leurre`, `/contrechasse`.
- Tests rapides : `/manhunt debug legendaire|treve|mi-partie|seed <graine>`.

Le stade (`arena.nbt`, non redistribuable) se met dans `config/cobblemonmanhunt/arenas/` ; celui du mod gambling est trouvé tout seul. Sans stade, le final se joue sur place.

Docs : `docs/conception.md`, `docs/decisions.md`, `docs/tests.md`, `AGENTS.md`.
