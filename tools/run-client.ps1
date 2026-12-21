<#
.SYNOPSIS
  Lance le jeu de test (runClient) avec un VERROU : un seul Minecraft à la fois, et personne ne recompile
  le dossier principal pendant qu'il tourne (sinon : jar verrouillé sous Windows, crash NoSuchMethodError).

.DESCRIPTION
  - Verrou système nommé « CobblemonManhunt-Minecraft » + fichier .locks\minecraft.lock (lisible par les IA).
  - Si le verrou est déjà pris, le script s'arrête au lieu de lancer un 2e jeu.
  - Gemini, lui, code et compile dans son propre dossier (git worktree) : il n'est jamais bloqué.

.EXAMPLE
  .\tools\run-client.ps1
  .\tools\run-client.ps1 -Check   # dit seulement si le jeu de test tourne
#>
param([switch]$Check)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$root = (git rev-parse --show-toplevel).Trim()
$lockFile = Join-Path $root ".locks\minecraft.lock"
$mutex = New-Object System.Threading.Mutex($false, "Local\CobblemonManhunt-Minecraft")
$owned = $false
try {
    $owned = $mutex.WaitOne(0)
    if ($Check) {
        if ($owned) { Write-Host "Libre : aucun jeu de test ne tourne." } else { Write-Host "Occupé : $(Get-Content $lockFile -ErrorAction SilentlyContinue)" }
        exit ([int](-not $owned))
    }
    if (-not $owned) { throw "Un jeu de test tourne déjà ($(Get-Content $lockFile -ErrorAction SilentlyContinue)). Ferme-le d'abord." }
    New-Item -ItemType Directory -Force -Path (Split-Path $lockFile) | Out-Null
    "pid=$PID depuis=$(Get-Date -Format s) commit=$(git -C $root rev-parse --short HEAD)" | Set-Content $lockFile -Encoding UTF8
    Push-Location $root
    & .\gradlew.bat runClient
}
finally {
    if ($owned) {
        Remove-Item $lockFile -ErrorAction SilentlyContinue
        $mutex.ReleaseMutex()
        Pop-Location -ErrorAction SilentlyContinue
    }
    $mutex.Dispose()
}
