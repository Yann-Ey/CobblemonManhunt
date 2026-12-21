# Règles communes à tous les agents (Claude, Gemini, futurs agents)

Source de vérité unique, versionnée dans Git. **Aucune règle technique ni décision ne doit vivre seulement dans la mémoire d'un agent** : si c'est utile au prochain, c'est écrit ici, dans `docs/pitfalls.md` ou dans `docs/decisions.md`.

## Rôles
- **Yann** : idée, direction artistique, équilibrage, validations. Ses décisions sont dans `docs/decisions.md`.
- **Claude** : architecte et orchestrateur strict. Conçoit, code l'infra et les grosses fonctionnalités, découpe en issues, relit, fusionne **uniquement si la CI est verte**.
- **Gemini** : petites fonctionnalités (issues bornées) et relecture antagoniste des PR de Claude, avec preuve obligatoire.
- **La CI** (GitHub Actions) : arbitre impartial. Compilation, parité des traductions, fichiers interdits, périmètre des branches `gemini/*`.

## Stack
Minecraft 1.21.1, Fabric, Java 21, mappings Mojang, Cobblemon 1.8.4. Versions exactes : `gradle.properties`. Conception : `docs/conception.md`. Tests : `docs/tests.md`.

## Règles
- Textes du jeu : toujours une clé dans `fr_fr.json` **et** `en_us.json` (vérifié par la CI).
- Équilibrage : toujours dans la config (`ManhuntConfig`), jamais de nombre magique dans le code.
- Logique de jeu côté serveur. Jamais de classe `net.minecraft.client.*` dans `src/main`.
- Grosses opérations (structures, génération) : par paquets sur plusieurs ticks, jamais de gel.
- Assets non redistribuables (maps téléchargées) : jamais dans Git. Le mod les lit dans `config/cobblemonmanhunt/` (le stade du mod gambling est aussi lu dans `config/cobblemongamble/arenas/`).
- Toute affirmation sur Minecraft/Fabric/Cobblemon est **vérifiée** (code source, MCP) avant d'être écrite. Sinon : « hypothèse à vérifier ».
- 3 échecs sur la même erreur : on arrête, on écrit le problème dans l'issue/PR avec les logs, on passe à la suite.
- Questions à Yann : regroupées, avec une option par défaut. Les choix réversibles avancent sur le défaut.
- Hasard de gameplay : toujours `GameManager.random()`, jamais `new Random()` (rend les parties rejouables avec `/manhunt debug seed`).
- Chaque événement important a une commande `/manhunt debug …` (legendaire, mi-partie, seed) (test rapide + plan de secours en tournage).
- Une fonctionnalité de gameplay arrive avec son test : JUnit (`src/test`) pour la logique pure, GameTest (`src/gametest`) pour le comportement en jeu. Deux tests qui touchent un état global (partie en cours) ont des `batch` différents.
- Entités créées par le mod et nécessaires à la progression : `setPersistenceRequired()` (sinon elles disparaissent et bloquent la partie).

## Organisation sur le PC de Yann
- Le jeu de test se lance avec `tools\run-client.ps1` (verrou : un seul Minecraft, `.locks\minecraft.lock`). Tant que ce fichier existe, **personne ne recompile le dossier principal**.
- Gemini code dans son propre dossier `..\worktrees\CobblemonManhunt-issue-<N>` (créé par `tools\gemini-task.ps1`), jamais dans le dossier principal.
- Gemini n'a pas le droit de tout faire : mode `accept-edits` + bac à sable pour coder (git sans push, gradlew, écriture dans son dossier), mode `plan` (lecture seule) pour relire.

## Pyramide de tests (du moins cher au plus réaliste)
1. `python3 tools/ci/check.py` : traductions, JSON, fichiers interdits, périmètre Gemini.
2. `./gradlew test` : tests unitaires JUnit (réglages, logique pure).
3. `./gradlew runGametest` : tests en jeu sur un vrai serveur sans écran (parties entières simulées).
4. `tools/ci/server-smoke.sh` : un vrai serveur avec le mod démarre sans erreur.

5. Tests en jeu YAMC (`docs/tests.md`) : seulement ce qu'une machine ne peut pas juger (visuel, ressenti).
Les étages 1 à 4 tournent dans la CI à chaque push : **une PR ne se fusionne que si tout est vert.**
