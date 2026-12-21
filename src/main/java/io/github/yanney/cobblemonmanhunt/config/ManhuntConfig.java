package io.github.yanney.cobblemonmanhunt.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Réglages du mod, lus depuis config/cobblemonmanhunt.json (créé au premier lancement).
 * Tout l'équilibrage vit ici : aucun nombre magique dans le code de jeu.
 */
public class ManhuntConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static ManhuntConfig instance = new ManhuntConfig();

    public GameSettings game = new GameSettings();
    public HuntSettings hunt = new HuntSettings();
    public LegendSettings legends = new LegendSettings();
    public RoleSettings roles = new RoleSettings();
    public TwistSettings twists = new TwistSettings();

    /** Partie : durée, départ, stade. */
    public static class GameSettings {
        public int defaultMinutes = 90;
        public int minMinutes = 10;
        public int maxMinutes = 180;
        /** Début de partie pendant lequel personne ne peut attaquer le chassé. */
        public int truceMinutes = 10;
        public boolean offerStarter = true;
        public boolean giveKit = true;
        public Map<String, Integer> starterKit = new LinkedHashMap<>(Map.of(
                "cobblemon:poke_ball", 16,
                "cobblemon:great_ball", 5,
                "minecraft:bread", 16,
                "minecraft:stone_pickaxe", 1));
        /** Multiplie l'expérience de combat, en plus du réglage de Cobblemon (2 par défaut) : 5 × 2 = 10. */
        public double battleXpMultiplier = 5;
        /** Côté de la zone de jeu, en blocs (0 = pas de bordure). */
        public int borderSize = 3000;
        /** Épée et arc autorisés entre joueurs. Désactivé : seuls les combats Pokémon comptent. */
        public boolean playerDamage = false;
        public boolean endOfGameStats = true;

        // Stade final (repris du mod gambling, recollé dans le ciel au-dessus de 0,0)
        public int arenaLevel = 50;
        public int arenaCountdownSeconds = 10;
        public boolean useArenaStructure = true;
        /** Nom du fichier .nbt (sans extension) dans config/cobblemonmanhunt/arenas/ (ou celui du mod gambling). */
        public String arenaStructure = "arena";
        public int arenaStructureX = 0;
        public int arenaStructureY = -1;
        public int arenaStructureZ = 0;
        public String arenaDimension = "minecraft:overworld";
        public boolean arenaLights = true;
        /** Point d'arène manuel (/manhunt setarena), utilisé si aucun stade n'est disponible. */
        public boolean arenaSet = false;
        public double arenaX, arenaY, arenaZ;
    }

    /** Traque et défis. */
    public static class HuntSettings {
        /** Temps entre deux relevés de la position du chassé. */
        public int trackerSeconds = 30;
        /** Prime : secondes retirées au traqueur par légendaire détenu. */
        public int bountySecondsPerLegend = 3;
        /** Le traqueur ne descend jamais sous ce délai. */
        public int trackerMinSeconds = 5;
        /** Voler sur un Pokémon révèle la position en direct. */
        public boolean flyingReveals = true;
        /** Distance maximale pour lancer un défi. */
        public int challengeRange = 12;
        /** Distance sous laquelle le chassé entend son cœur. */
        public int heartbeatRange = 100;
        /** Temps laissé au chassé pour finir son combat sauvage quand on le défie. */
        public int finishWildSeconds = 60;
        /** Tranquillité du chassé après un combat gagné. */
        public int respiteSeconds = 180;
        /** Un chasseur battu ne peut plus défier pendant ce temps. */
        public int hunterCooldownSeconds = 300;
        /** Temps pour choisir le Pokémon volé (ensuite : le plus haut niveau). */
        public int stealChoiceSeconds = 30;
    }

    /** Légendaires, un seul à la fois. */
    public static class LegendSettings {
        public int goal = 6;
        public int total = 9;
        public int minDistance = 300;
        public int maxDistance = 600;
        /** Avance du chassé : il voit le légendaire avant les chasseurs. */
        public int headStartSeconds = 60;
        /** Un légendaire non capturé s'enfuit après ce temps. */
        public int lifetimeSeconds = 480;
        /** Pause entre deux légendaires. */
        public int pauseSeconds = 90;
        public int firstLevel = 30;
        public int levelStep = 4;
        /** Taux de capture imposé (3 = vrai légendaire, 45 = Pokémon rare, 255 = très facile). */
        public int catchRate = 45;
        public List<String> species = new ArrayList<>(defaultSpecies());

        /** Uniquement des espèces modélisées dans Cobblemon 1.8.4. */
        private static List<String> defaultSpecies() {
            return List.of("articuno", "zapdos", "moltres", "mewtwo", "mew", "lugia", "hooh", "latias", "latios",
                    "rayquaza", "regice", "regirock", "registeel", "regigigas", "regidrago", "regieleki", "xerneas",
                    "eternatus", "zarude");
        }
    }

    /** Pouvoirs des agents de la Team Rocket. */
    public static class RoleSettings {
        /** Pisteur : son traqueur attend ce pourcentage du délai normal. */
        public int trackerPercent = 50;
        /** Braconnier : part de l'avance du chassé qu'il subit (50 = prévenu à la moitié). */
        public int poacherHeadStartPercent = 50;
        /** Costaud : niveau de son Pokémon de départ en plus. */
        public int bruteLevel = 30;
        public List<String> bruteSpecies = new ArrayList<>(List.of("arbok", "weezing", "persian"));
    }

    /** Rebondissements. */
    public static class TwistSettings {
        /** Moment des rebondissements, en pourcentage de la partie écoulée. */
        public int midPercent = 50;
        public boolean traitor = true;
        /** Chance qu'il y ait vraiment un traître. */
        public int traitorChance = 50;
        public boolean counterHunt = true;
        public int counterHuntSeconds = 300;
        public int decoys = 2;
        public int decoySeconds = 60;
    }

    private void sanitize() {
        if (game == null) game = new GameSettings();
        if (hunt == null) hunt = new HuntSettings();
        if (legends == null) legends = new LegendSettings();
        if (roles == null) roles = new RoleSettings();
        if (twists == null) twists = new TwistSettings();
        if (game.starterKit == null) game.starterKit = new LinkedHashMap<>();
        game.minMinutes = Math.max(1, game.minMinutes);
        game.maxMinutes = Math.max(game.minMinutes, game.maxMinutes);
        game.defaultMinutes = clamp(game.defaultMinutes, game.minMinutes, game.maxMinutes);
        game.truceMinutes = clamp(game.truceMinutes, 0, 60);
        game.battleXpMultiplier = clamp(game.battleXpMultiplier, 0, 100);
        game.arenaLevel = clamp(game.arenaLevel, 1, 100);
        if (game.borderSize != 0) game.borderSize = Math.max(500, game.borderSize);
        hunt.trackerMinSeconds = Math.max(1, hunt.trackerMinSeconds);
        hunt.trackerSeconds = Math.max(hunt.trackerMinSeconds, hunt.trackerSeconds);
        hunt.bountySecondsPerLegend = Math.max(0, hunt.bountySecondsPerLegend);
        hunt.challengeRange = clamp(hunt.challengeRange, 3, 64);
        hunt.heartbeatRange = clamp(hunt.heartbeatRange, 0, 500);
        hunt.finishWildSeconds = Math.max(0, hunt.finishWildSeconds);
        hunt.respiteSeconds = Math.max(0, hunt.respiteSeconds);
        hunt.hunterCooldownSeconds = Math.max(0, hunt.hunterCooldownSeconds);
        hunt.stealChoiceSeconds = Math.max(5, hunt.stealChoiceSeconds);
        legends.goal = clamp(legends.goal, 1, 19);
        legends.total = clamp(legends.total, legends.goal, 30);
        legends.minDistance = Math.max(10, legends.minDistance);
        legends.maxDistance = Math.max(legends.minDistance, legends.maxDistance);
        legends.headStartSeconds = Math.max(0, legends.headStartSeconds);
        legends.lifetimeSeconds = Math.max(60, legends.lifetimeSeconds);
        legends.pauseSeconds = Math.max(5, legends.pauseSeconds);
        legends.firstLevel = clamp(legends.firstLevel, 1, 100);
        legends.levelStep = clamp(legends.levelStep, 0, 20);
        legends.catchRate = clamp(legends.catchRate, 1, 255);
        if (legends.species == null || legends.species.isEmpty()) legends.species = new ArrayList<>(LegendSettings.defaultSpecies());
        roles.trackerPercent = clamp(roles.trackerPercent, 10, 100);
        roles.poacherHeadStartPercent = clamp(roles.poacherHeadStartPercent, 0, 100);
        roles.bruteLevel = clamp(roles.bruteLevel, 1, 100);
        if (roles.bruteSpecies == null) roles.bruteSpecies = new ArrayList<>();
        twists.midPercent = clamp(twists.midPercent, 5, 95);
        twists.traitorChance = clamp(twists.traitorChance, 0, 100);
        twists.counterHuntSeconds = Math.max(10, twists.counterHuntSeconds);
        twists.decoys = clamp(twists.decoys, 0, 10);
        twists.decoySeconds = Math.max(5, twists.decoySeconds);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public static ManhuntConfig get() {
        return instance;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(CobblemonManhunt.MOD_ID + ".json");
    }

    public static void load() {
        Path p = path();
        try {
            if (Files.exists(p)) {
                try (Reader r = Files.newBufferedReader(p)) {
                    ManhuntConfig loaded = GSON.fromJson(r, ManhuntConfig.class);
                    if (loaded != null) instance = loaded;
                }
            }
            instance.sanitize();
            save();
        } catch (Exception e) {
            CobblemonManhunt.LOGGER.error("Impossible de lire {}, valeurs par défaut utilisées", p, e);
            instance = new ManhuntConfig();
            instance.sanitize();
        }
    }

    /** Borne les valeurs puis enregistre (après un changement depuis le menu). */
    public static void applyAndSave() {
        instance.sanitize();
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(path().getParent());
            try (Writer w = Files.newBufferedWriter(path())) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            CobblemonManhunt.LOGGER.error("Impossible d'écrire la config", e);
        }
    }
}
