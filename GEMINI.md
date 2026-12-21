# Règles pour Gemini (codeur du projet)

**Lis d'abord `AGENTS.md` (règles communes à Claude et Gemini), puis `docs/pitfalls.md` et `docs/decisions.md`.** Ce fichier ne contient que ce qui est propre à ton rôle.

Tu codes les petites fonctionnalités d'un mod Minecraft. L'infrastructure (structure, réseau, config, logique centrale) est écrite par Claude : appuie-toi dessus, ne la réécris pas. Claude relit chaque PR de façon très stricte avant fusion : un code qui ne respecte pas ces règles est refusé.

## Le projet

- Mod **Cobblemon Manhunt** : **Fabric**, **Minecraft 1.21.1**, **Java 21**, **Cobblemon 1.8.4** (versions exactes dans `gradle.properties` et `build.gradle`).
- La conception du mod est dans `docs/conception.md` : lis-la avant toute tâche.
- Code commun dans `src/main/java`, code client (écrans, rendu) dans `src/client/java`.
- Textes affichés au joueur : jamais en dur, toujours une clé dans `src/main/resources/assets/<modid>/lang/` (fichiers `fr_fr.json` **et** `en_us.json`).
- Réglages : dans la config du mod (`config/`), jamais de valeur magique cachée dans le code.

## Ta mission

1. Lis l'issue en entier, puis les fichiers existants qu'elle touche **avant** d'écrire.
2. Ne fais **que** ce que demande l'issue. Pas de refactorisation au passage, pas de fichier inutile.
3. Si un point est ambigu, choisis l'option la plus simple et écris-le dans le message de commit (section « Choix faits »).
4. Vérifie l'API réelle (sources de Minecraft 1.21.1 / Fabric / Cobblemon, ou le serveur MCP `mcmodding`) au lieu d'inventer une méthode. Les noms changent beaucoup d'une version à l'autre.

## Style de code (obligatoire)

- **Commentaires en français.** Chaque classe et chaque méthode publique a une Javadoc qui dit *à quoi elle sert* et *pourquoi*, pas seulement *ce qu'elle fait*.
- Les passages non évidents (calculs de chance, réseau client/serveur, threads, NBT) ont un commentaire qui explique le raisonnement.
- Noms clairs, méthodes courtes (moins de 40 lignes quand c'est possible).
- Toute décision de jeu (tirage, gain, perte) se fait **côté serveur**. Le client ne fait qu'afficher et envoyer des demandes ; le serveur revérifie tout.
- Pas de `System.out.println` : utilise le logger du mod.
- `Locale.ROOT` pour tout formatage de nombre ou `toLowerCase`.

## Interdits

- Copier du code d'un autre mod (licence souvent ARR). On réécrit la mécanique nous-mêmes.
- Toucher à `.github/workflows/`, à `gradle.properties` ou aux versions des dépendances sans que l'issue le demande.
- Committer des fichiers de `run/`, `build/` ou des secrets.

## Avant de finir

- Lance `.\gradlew.bat build` (Windows) ou `./gradlew build`. Corrige jusqu'à ce que ça compile. Si Java 21 ou le réseau manque, dis-le dans le commit : la CI GitHub compilera.
- Fais **un seul commit** clair : `feat: <résumé> (#<numéro d'issue>)`, avec dans le corps : ce qui a été fait, les choix faits, et comment tester en jeu.
- Ne pousse pas et n'ouvre pas de PR : le script `tools/gemini-task.ps1` s'en charge.
