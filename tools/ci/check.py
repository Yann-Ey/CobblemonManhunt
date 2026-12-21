"""Contrôles déterministes de la CI (aucune IA) : traductions, fichiers interdits, périmètre des branches gemini/*."""
import json, os, subprocess, sys

errors = []
lang = "src/main/resources/assets/cobblemonmanhunt/lang"
fr = json.load(open(f"{lang}/fr_fr.json", encoding="utf-8"))
en = json.load(open(f"{lang}/en_us.json", encoding="utf-8"))
for k in sorted(set(fr) ^ set(en)):
    errors.append(f"Clé de traduction présente d'un seul côté : {k}")

# Tous les fichiers JSON doivent être valides.
for root, _, files in os.walk("src"):
    for f in files:
        if f.endswith(".json"):
            try:
                json.load(open(os.path.join(root, f), encoding="utf-8"))
            except Exception as e:
                errors.append(f"JSON invalide : {os.path.join(root, f)} ({e})")

# Fichiers interdits ou trop gros (maps non redistribuables, archives).
tracked = subprocess.run(["git", "ls-files"], capture_output=True, text=True).stdout.split()
for path in tracked:
    if path.lower().endswith((".nbt", ".rar", ".zip", ".schem", ".schematic", ".litematic", ".mca")):
        errors.append(f"Fichier interdit dans Git : {path}")
    elif os.path.isfile(path) and os.path.getsize(path) > 5 * 1024 * 1024 and not path.endswith(".jar"):
        errors.append(f"Fichier de plus de 5 Mo : {path}")

# Code client interdit dans src/main (crash en serveur dédié).
for root, _, files in os.walk("src/main/java"):
    for f in files:
        text = open(os.path.join(root, f), encoding="utf-8").read()
        if "import net.minecraft.client." in text:
            errors.append(f"Classe client importée dans le code commun : {os.path.join(root, f)}")

# Branches gemini/* : interdiction de toucher à l'infra.
branch = os.environ.get("GITHUB_HEAD_REF") or os.environ.get("GITHUB_REF_NAME", "")
if branch.startswith("gemini/"):
    subprocess.run(["git", "fetch", "-q", "origin", "main"], check=False)
    changed = subprocess.run(["git", "diff", "--name-only", "origin/main...HEAD"], capture_output=True, text=True).stdout.split()
    forbidden = ("build.gradle", "settings.gradle", "gradle.properties", ".github/", "gradle/", "src/main/java/io/github/yanney/cobblemonmanhunt/mixin/", "AGENTS.md", "tools/")
    for path in changed:
        if path.startswith(forbidden):
            errors.append(f"Branche gemini/* : fichier d'infra modifié interdit : {path}")

for e in errors:
    print("ERREUR:", e)
print("Contrôles OK" if not errors else f"{len(errors)} erreur(s)")
sys.exit(1 if errors else 0)
