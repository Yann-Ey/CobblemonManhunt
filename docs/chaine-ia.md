# Chaîne Claude + Gemini pour créer les mods

## En gros

```
Idée / vidéo US ──► Claude : fiche du mod + découpage en issues
                         │
                         ▼
        Gemini via agy (ton PC, abonnement) : code une issue ──► PR
                         │
                         ▼
     CI GitHub : compile ──► Claude : relecture stricte, corrections, tests
                         │
                         ▼
                 Fusion dans main ──► test en jeu sur ton PC
```

- **Claude = architecte + gros œuvre + relecteur.** Il cadre le mod (fiche de conception), code lui-même l'infrastructure et les grosses fonctionnalités (structure, réseau client/serveur, config, logique de jeu centrale), puis découpe le reste en petites issues précises avec critères d'acceptation. Il relit chaque PR de Gemini, renvoie la tâche s'il y a un défaut, corrige et fusionne.
- **Gemini = codeur des petites fonctionnalités.** Une fois l'infra en place, il prend une petite issue (un objet, une commande, un texte, un réglage, un écran simple), code en suivant `GEMINI.md`, fait un commit commenté.
- **GitHub = le point central.** Tout passe par issues et PR, donc tout est tracé et réversible.

## Installation (une seule fois, sur ton PC Windows)

1. **Node.js 20+** : https://nodejs.org (version LTS).
2. **Antigravity CLI (`agy`)** : depuis fin 2026, Google a coupé la connexion des comptes perso à Gemini CLI et l'a remplacé par Antigravity CLI. Dans PowerShell : `irm https://antigravity.google/cli/install.ps1 | iex`, nouveau terminal, puis `agy login` avec le compte de ton abonnement. Pas de clé API : c'est ton abonnement qui paie (quota renouvelé toutes les 5 h, plafond hebdomadaire).
3. **GitHub CLI** : `winget install GitHub.cli`, puis `gh auth login`.
4. **Git** configuré (`git config --global user.name` / `user.email`).
5. **Java 21** pour compiler en local (sinon la CI GitHub compile quand même).
6. Optionnel : `npm install -g mcmodding-mcp` puis `npx mcmodding-mcp manage` (docs Fabric + mappings pour que Gemini n'invente pas d'API). Blockbench ouvert avec le plugin MCP pour les modèles.

Les serveurs MCP d'agy s'ajoutent avec `agy mcp add` (ils sont stockés dans `~/.gemini/config/mcp_config.json`). `agy` lit `GEMINI.md` à la racine du dépôt.

## Utilisation

1. Tu dis à Claude l'idée (ou un lien YouTube). Claude écrit les issues.
2. Dans le dossier du dépôt : `.\tools\gemini-task.ps1 -Issue 42`
3. Le script crée la branche `gemini/issue-42`, fait coder Gemini, pousse et ouvre la PR.
4. Tu dis à Claude « relis la PR de l'issue 42 ». Claude relit avec la checklist de la PR, corrige ou renvoie à Gemini, puis fusionne.

## Relecture croisée

Les deux IA se relisent l'une l'autre, sur GitHub, en commentaires de PR :
- **PR de Gemini** (petites fonctionnalités) : Claude relit, corrige ou renvoie la tâche.
- **PR de Claude** (grosses parties) : `.\tools\gemini-review.ps1 -Pr 3` fait relire la PR par Gemini, qui poste son avis en commentaire (bugs, API douteuses, écarts avec la conception). Claude répond à chaque point, corrige ce qui est juste, puis fusionne.

## Analyse de vidéos

- **Gemini** dans Antigravity CLI ne lit pas YouTube (testé le 2026-12-20). L'app Gemini (gemini.google.com) sait résumer un lien YouTube si besoin.
- **Claude** peut aussi regarder une vidéo YouTube (outil vidIQ, 25 crédits par vidéo) pour vérifier et produire la fiche du mod : mécaniques, objets, interfaces, règles, ce qu'on peut améliorer.
