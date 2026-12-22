<#
.SYNOPSIS
  Fait relire une PR par Gemini (Antigravity CLI « agy ») et poste sa relecture en commentaire sur la PR.

.DESCRIPTION
  Sert dans les deux sens de l'équipe :
    - Gemini relit les grosses PR codées par Claude (deuxième avis, regard neuf) ;
    - Claude lit ensuite ce commentaire, corrige ce qui est juste et répond sur la PR.
  Gemini ne modifie aucun fichier ici : il lit le diff et donne son avis.

.EXAMPLE
  .\tools\gemini-review.ps1 -Pr 3
#>
param(
    [Parameter(Mandatory = $true)][int]$Pr,
    [string]$Model = ""
)

$ErrorActionPreference = "Stop"

# Windows PowerShell 5.1 casse les accents par défaut : on force l'UTF-8 pour Gemini, git et gh.
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

foreach ($tool in @("gh", "agy")) {
    if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
        throw "Outil manquant : $tool. Voir docs/chaine-ia.md (Installation)."
    }
}

# Le diff et la description de la PR sont donnés à Gemini dans un fichier temporaire,
# pour ne pas dépasser la longueur maximale d'une ligne de commande Windows.

# Sécurité : le dépôt est public. On ne donne jamais à Gemini 
# un texte écrit par quelqu'un d'autre que les comptes autorisés (injection de prompt).
$AllowedAuthors = @("Yann-Ey")
$prInfo = gh pr view $Pr --json title,body,author | ConvertFrom-Json
if ($AllowedAuthors -notcontains $prInfo.author.login) { throw "PR #$Pr ouverte par $($prInfo.author.login) : refusée (auteur non autorisé)." }
$diff = gh pr diff $Pr
# Fichier de contexte dans le dépôt (ignoré par git) : Gemini n'a le droit de lire que le dépôt.
$root = (git rev-parse --show-toplevel).Trim()
New-Item -ItemType Directory -Force -Path (Join-Path $root ".gemini-tmp") | Out-Null
$context = Join-Path $root ".gemini-tmp\review-$Pr.md"
@"
# PR #$Pr : $($prInfo.title)

$($prInfo.body)

## Diff
``````diff
$($diff -join "`n")
``````
"@ | Set-Content -Path $context -Encoding UTF8

$prompt = @"
Tu es relecteur de code pour ce mod Minecraft. Respecte AGENTS.md (règles communes), GEMINI.md, docs/pitfalls.md et docs/conception.md.
Lis le fichier $context (description et diff de la PR #$Pr), puis les fichiers du dépôt si besoin.
Ne modifie AUCUN fichier.
Réponds en français, en Markdown. Chaque remarque suit EXACTEMENT ce format, une par ligne :
- [BLOQUANT|MAJEUR|MINEUR] chemin/fichier.java:ligne — le problème — Preuve : ce que tu as lu (code du dépôt, retour du MCP minecraft-modding/mcmodding avec la signature exacte, fichier de Cobblemon).
Une remarque SANS preuve vérifiée commence par [HYPOTHÈSE À VÉRIFIER] au lieu de la sévérité. N'invente aucune API, aucun nom de Pokémon : vérifie ou marque HYPOTHÈSE.
Sections, dans cet ordre :
## Bugs
## API douteuses
## Conception (écarts avec docs/conception.md et docs/decisions.md)
## Tests limites à ajouter (cas que l'auteur n'a pas pensé à tester : mort pendant l'action, inventaire plein, déconnexion, chunk non chargé, sauvegarde/relance)
Si une section est vide, écris « Rien. ». Ne flatte pas.
"@

# Mode « plan » : Gemini lit et réfléchit mais n'écrit rien. Seules des commandes de LECTURE sont permises
# (sans elles, agy s'arrête net : « a tool required the "command" permission… auto-denied »).
$settingsFile = Join-Path $env:TEMP "agy-review-$Pr.json"
@{ permissions = @{
        allow = @("read_file($root)",
            "command(regex:git +(diff|log|show|status|blame|ls-files|grep|rev-parse)( .*)?)",
            "command(regex:(ls|dir|cat|type|findstr|rg|Get-ChildItem|Get-Content|Select-String)( .*)?)",
            "mcp(minecraft-modding/*)", "mcp(mcmodding/*)", "mcp(context7/*)", "mcp(modrinth/*)")
        deny = @("command(regex:git +(push|commit|checkout|reset|clean|merge|rebase).*)", "command(regex:gh .*)",
            "command(regex:.*(>|Remove-Item|rm |del |Set-Content|Out-File).*)")
    } } |
    ConvertTo-Json -Depth 5 | Set-Content -Path $settingsFile -Encoding UTF8
$geminiArgs = @("-p", $prompt, "--mode", "plan", "--settings", $settingsFile)
if ($Model) { $geminiArgs += @("--model", $Model) }
$review = (agy @geminiArgs 2>&1) -join "`n"
Remove-Item $settingsFile -ErrorAction SilentlyContinue
if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($review)) {
    throw "Gemini n'a pas rendu de relecture (code $LASTEXITCODE). Rien n'est posté. Sortie : $review"
}

$body = "### Relecture Gemini`n`n$review`n`n_Relecture automatique par Gemini (Antigravity CLI). Claude y répond avant fusion._"
$body | gh pr comment $Pr --body-file -
Remove-Item $context -ErrorAction SilentlyContinue
Write-Host "Relecture de Gemini postée sur la PR #$Pr."
