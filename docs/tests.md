# Cahier de tests — Cobblemon Manhunt

Règle : un test est **OK** seulement avec une preuve (capture d'écran ou ligne de log). Sinon il est **KO** ou **NON TESTÉ**.

## Joués par la machine (`./gradlew runGametest`, joueurs simulés)
- Défi pendant un combat sauvage : il est coupé, le chassé perd, la Team Rocket gagne.
- Avec 2, 3 et 4 chasseurs : duel gagné, vol d'un Pokémon, répit, légendaire posé au loin, stade contre tous sauf le traître, victoire du chassé.
- Le leurre trompe le traqueur ; le tableau d'un chasseur ne montre pas les infos du chassé.

## Vus avec deux vrais jeux connectés (2026-12-22, joueurs pilotés par un script)
- **OK** : menu (4 onglets, lancement), titres de rôle, tableau et flèches, faisceau près et à 450 blocs, voile rouge, touches G, V et K, duel, chasseur battu, contre-chasse, leurre, combat final au niveau 50, écrans de victoire et de défaite.
- Le vol a été réglé par le choix automatique après 30 s, pas par un clic.

## Nouveau style, vu dans un vrai jeu (2026-12-22, second joueur simulé)
- **OK** : menu en stand, enseigne du début, entrée d'un légendaire et sa barre, repères du légendaire et des joueurs, touches affichées, touche H, écran de duel suivi du combat, Panthéon à un et deux gagnants (joueurs et scores fictifs).

## À voir en jeu (NON TESTÉ)
- J1. Cliquer sur un Pokémon dans le menu de vol.
- J2. Capture d'un légendaire en combat : ni trop facile ni impossible (environ 2 min visées).
- J3. Stade recollé au-dessus de 0,0, tout le monde face à face (fichier du stade absent du cloud).
- J4. À 3 joueurs ou plus : le traître est le seul à le savoir, puis il change de camp au stade.
- J5. Choix du starter, qui s'ouvre 6 s après le début.
- J7. Nouveau style avec deux vrais joueurs, les sons et un shader.
- J6. Son du battement de cœur, et rythme d'une vraie partie de 90 min.
