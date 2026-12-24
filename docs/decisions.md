# Décisions de Yann (source de vérité)

- 2026-12-07 : concept retenu, le Manhunt façon vidéos US (Sirud, Arpus).
- 2026-12-22 (carte) : **une seule défaite du chassé = partie finie**. Il a écarté « les légendaires servent de vies ».
- 2026-12-22 (« vas-y ») : version **Team Rocket contre toi**, avec Pisteur, Braconnier, Costaud et la prime.
- Hérité des autres mods : tout en français, stade du mod gambling, pas de filet de sécurité, pas d'AllTheMons.

2026-12-22, fil « Créer une direction artistique commune aux mods » :
- **Menu** en stand de fête foraine (bois, store, fiches). **En jeu** minimaliste : pas de barre en haut, pas de bois ni de cadre, l'heure et les Poké Balls en bas à droite. La touche H cache tout.
- Grands moments en plein écran : duel façon jeux Pokémon, entrée d'un légendaire, Panthéon à la fin. Les autres annonces sont sur l'enseigne en bois, le reste en petites notifications.
- Images des Pokémon : pixel art de Pokémon Noir et Blanc, **jamais dans Git** (non redistribuable), lues dans le pack de textures privé `pokemon-pixel-art.zip`.

Choix par défaut de Claude (réversibles dans le menu ou la config, à valider en jeu) :
- Chassé = l'hôte, contre 1 à 4 chasseurs ; 90 min ; trêve de 10 min ; pas d'épée ni d'arc entre joueurs ; Nether et End fermés pendant la traque.
- 9 légendaires en tout, niveaux 30 à 62, taux de capture 45. Un légendaire mis K.O. est perdu pour tout le monde.
- Expérience de combat ×5 en plus du ×2 de Cobblemon. Perdre contre un Pokémon sauvage ne coûte rien.
- Battre un chasseur : vol d'un Pokémon au choix, 3 min de répit, 5 min sans défi pour le battu.
- Traître : une chance sur deux, seulement s'il y a au moins 2 chasseurs.
- L'entrée d'un légendaire est montrée à chaque joueur au moment où il a le droit de le voir (le chassé d'abord).
- L'écran de duel d'une traque n'est montré qu'aux deux joueurs et aux spectateurs ; les autres chasseurs ont une notification.
- Une touche s'affiche 10 s quand elle devient utile, puis avec Tab.
- La touche de combat de Cobblemon (R) est libérée toute seule au lancement : les raccourcis d'autres mods (Iris, JEI…) restés par défaut dessus sont retirés.
- Partie gardée dans `<monde>/cobblemonmanhunt/partie.json` (toutes les 10 s). Au retour, elle attend en pause que tout le monde soit là ; `/manhunt resume` repart sans attendre. `/manhunt stop` l'efface.
- Le stade est lu en arrière-plan avec `ArenaFile`, sans tout garder en objets : `NbtIo.readCompressed` faisait planter le jeu à 2,5 Go de mémoire.
- Les grands moments de la partie sont annoncés au mod B-roll s'il est installé (`BrollMarks`, côté client), pour les repères et les plans extérieurs ; ni paquet réseau ni dépendance en plus.
