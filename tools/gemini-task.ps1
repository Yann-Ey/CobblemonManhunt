<#
.SYNOPSIS
  Fait coder une issue GitHub par Gemini (Antigravity CLI « agy »), puis ouvre la PR que Claude relira.

.DESCRIPTION
  Étapes :
    1. Crée un dossier de travail séparé (git worktree) ..\worktrees\CobblemonManhunt-issue-<N>,
       sur une branche gemini/issue-<N> partie de main. Le dossier principal (et le jeu de test qui tourne
       peut-être dedans) n'est jamais touché : Gemini peut compiler pendant qu'un test en jeu tourne.
    2. Donne à Gemini le texte de l'issue (seulement s'il vient d'un compte autorisé).
    3. Compile. En cas d'échec, renvoie l'erreur à Gemini, 3 essais maximum (« disjoncteur ») ;
       au-delà, l'issue reçoit le journal + l'étiquette status:escalated et Claude prend le relais.
    4. Pousse la branche et ouvre une PR « Closes #<N> ».

  Permissions de Gemini : PAS de « tout autoriser ». Mode accept-edits + bac à sable, et seulement
  git (sans push), gradlew, l'écriture dans le dossier de travail et les MCP de documentation.
  -Unsafe remet l'ancien mode (--dangerously-skip-permissions) si les règles bloquent tout.

.EXAMPLE
  .\tools\gemini-task.ps1 -Issue 42
#>
param(
    [Parameter(Mandatory = $true)][int]$Issue,
    [string]$Model = "",
    [int]$MaxAttempts = 3,
    [switch]$Unsafe
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

foreach ($tool in @("git", "gh", "agy")) {
    if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
        throw "Outil manquant : $tool. Voir docs/chaine-ia.md (Installation)."
    }
}

# Sécurité : le dépôt est public. Gemini ne reçoit jamais un texte écrit par un compte non autorisé
# (injection de prompt).
$AllowedAuthors = @("Yann-Ey")
$data = gh issue view $Issue --json title,body,author,comments | ConvertFrom-Json
if ($AllowedAuthors -notcontains $data.author.login) { throw "Issue #$Issue écrite par $($data.author.login) : refusée (auteur non autorisé)." }
$foreign = @($data.comments | Where-Object { $AllowedAuthors -notcontains $_.author.login })
if ($foreign.Count -gt 0) { Write-Warning "Commentaires d'autres comptes ignorés : ils ne sont pas transmis à Gemini." }
$title = $data.title

# 1. Dossier de travail séparé.
$root = (git rev-parse --show-toplevel).Trim()
$worktrees = Join-Path (Split-Path $root -Parent) "worktrees"
$wt = Join-Path $worktrees "CobblemonManhunt-issue-$Issue"
$branch = "gemini/issue-$Issue"
git -C $root fetch origin main
if (Test-Path $wt) { git -C $root worktree remove --force $wt }
New-Item -ItemType Directory -Force -Path $worktrees | Out-Null
git -C $root worktree add -B $branch $wt origin/main
if ($LASTEXITCODE -ne 0) { throw "Impossible de créer le dossier de travail $wt." }
Push-Location $wt
try {
    # 2. Permissions limitées de Gemini, valables pour cette session seulement.
    $settingsFile = Join-Path $env:TEMP "agy-task-$Issue.json"
    @{
        permissions = @{
            allow = @(
                "command(regex:git( .*)?)",
                "command(regex:(\.\\)?gradlew(\.bat)?( .*)?)",
                "read_file($wt)", "write_file($wt)",
                "mcp(minecraft-modding/*)", "mcp(mcmodding/*)", "mcp(context7/*)", "mcp(modrinth/*)"
            )
            deny = @("command(regex:git +push.*)", "command(regex:gh .*)")
        }
    } | ConvertTo-Json -Depth 5 | Set-Content -Path $settingsFile -Encoding UTF8

    $baseArgs = if ($Unsafe) { @("--dangerously-skip-permissions") } else { @("--mode", "accept-edits", "--sandbox", "--settings", $settingsFile) }
    if ($Model) { $baseArgs += @("--model", $Model) }

    $prompt = @"
Tu es le codeur du projet. Respecte strictement AGENTS.md, GEMINI.md et docs/pitfalls.md.
Ta tâche est l'issue GitHub #$Issue. Ne touche qu'aux fichiers autorisés par l'issue.

Titre : $title

$($data.body)

Quand tu as fini : compile (.\gradlew.bat build), corrige les erreurs, puis fais UN commit
« feat: <résumé> (#$Issue) » avec ce qui a été fait, les choix faits et comment tester en jeu.
Ne pousse pas et n'ouvre pas de PR.
"@

    $before = git rev-parse HEAD
    $built = $false
    $buildLog = ""
    for ($attempt = 1; $attempt -le $MaxAttempts; $attempt++) {
        $p = $prompt
        if ($attempt -gt 1) {
            $p = "La compilation échoue encore (essai $attempt sur $MaxAttempts). Corrige UNIQUEMENT ces erreurs, puis commite :`n``````n$buildLog`n``````"
        }
        $output = (agy -p $p @baseArgs 2>&1) -join "`n"
        if ($LASTEXITCODE -ne 0) {
            if ($output -match "403|PERMISSION_DENIED|quota|RESOURCE_EXHAUSTED") {
                throw "Gemini (agy) refusé ou quota atteint : $($output.Substring([Math]::Max(0, $output.Length - 400)))"
            }
            Write-Warning "agy a terminé avec le code $LASTEXITCODE (essai $attempt)."
        }
        & .\gradlew.bat build -q --no-daemon 2>&1 | Tee-Object -Variable buildOut | Out-Null
        if ($LASTEXITCODE -eq 0) { $built = $true; break }
        $buildLog = (($buildOut | Select-Object -Last 60) -join "`n")
    }

    # 3. Disjoncteur : on n'insiste pas au-delà de $MaxAttempts essais.
    if (-not $built) {
        gh label create "status:escalated" --color B60205 --description "Gemini bloqué : Claude prend le relais" 2>$null
        $comment = "Gemini n'arrive pas à compiler après $MaxAttempts essais. Claude prend le relais (dossier $wt, branche $branch).`n`n``````n$buildLog`n``````"
        $comment | gh issue comment $Issue --body-file -
        gh issue edit $Issue --add-label "status:escalated" | Out-Null
        throw "Compilation impossible après $MaxAttempts essais : issue #$Issue escaladée."
    }

    if (git status --porcelain) {
        git add -A
        git commit -m "feat: $title (#$Issue)" -m "Commit de secours : Gemini n'a pas commité lui-même."
    }
    if ((git rev-parse HEAD) -eq $before) { throw "Gemini n'a rien produit. Rien n'est poussé." }

    # 4. Publication.
    git push -u origin $branch
    if ($LASTEXITCODE -ne 0) { throw "Push refusé." }
    $body = @"
Closes #$Issue

Code écrit par **Gemini (Antigravity CLI)**, à relire par **Claude** avant fusion.

$(git log -1 --format=%b)
"@
    gh pr create --base main --head $branch --title "$title (#$Issue)" --body $body
    Write-Host "PR ouverte (dossier de travail : $wt). Dis à Claude : « relis la PR de l'issue #$Issue »."
}
finally {
    Pop-Location
    Remove-Item (Join-Path $env:TEMP "agy-task-$Issue.json") -ErrorAction SilentlyContinue
}
