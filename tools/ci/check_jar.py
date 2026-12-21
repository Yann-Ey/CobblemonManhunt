#!/usr/bin/env python3
"""Vérifie le .jar final : chaque mixin qui vise Minecraft doit avoir sa traduction dans le refmap.

Sans elle, le mod marche dans le jeu de test (noms lisibles) mais plante dans un vrai jeu
(noms « intermediary ») : c'est arrivé le 21/12 avec WorldOpenFlowsMixin (crash à la création du monde).
Les mixins qui visent Cobblemon (remap = false) n'en ont pas besoin.
"""
import glob, json, re, sys, zipfile

jars = [j for j in glob.glob('build/libs/*.jar') if not j.endswith(('-sources.jar', '-dev.jar'))]
if not jars:
    sys.exit("Aucun .jar dans build/libs : lancer ./gradlew build d'abord")
errors = []
with zipfile.ZipFile(jars[0]) as jar:
    names = set(jar.namelist())
    mod = json.loads(jar.read('fabric.mod.json'))
    for entry in mod.get('mixins', []):
        config_name = entry if isinstance(entry, str) else entry['config']
        config = json.loads(jar.read(config_name))
        refmap_name = config.get('refmap')
        refmap = json.loads(jar.read(refmap_name)).get('mappings', {}) if refmap_name in names else {}
        package = config['package'].replace('.', '/')
        for side in ('mixins', 'client', 'server'):
            for mixin in config.get(side, []):
                cls = f"{package}/{mixin.replace('.', '/')}"
                source = jar.read(cls + '.class').decode('latin-1') if cls + '.class' in names else ''
                if 'remap' in source and re.search(r'com[/.](cobblemon|arnau)', source) and cls not in refmap:
                    continue  # vise Cobblemon (remap = false) : pas de refmap
                if cls not in refmap:
                    errors.append(f"{config_name} : {mixin} absent du refmap {refmap_name}")
for e in errors:
    print("ERREUR:", e)
print("Jar OK : tous les mixins Minecraft ont leur refmap" if not errors else f"{len(errors)} erreur(s)")
sys.exit(1 if errors else 0)
