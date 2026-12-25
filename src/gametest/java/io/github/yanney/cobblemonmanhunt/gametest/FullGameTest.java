package io.github.yanney.cobblemonmanhunt.gametest;

import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.battles.ShowdownActionRequest;
import com.cobblemon.mod.common.battles.ai.RandomBattleAI;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.mojang.authlib.GameProfile;
import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import io.github.yanney.cobblemonmanhunt.game.ArenaBattles;
import io.github.yanney.cobblemonmanhunt.game.ArenaStructure;
import io.github.yanney.cobblemonmanhunt.game.ChaseBattles;
import io.github.yanney.cobblemonmanhunt.game.GameManager;
import io.github.yanney.cobblemonmanhunt.game.Legends;
import io.github.yanney.cobblemonmanhunt.game.Parties;
import io.github.yanney.cobblemonmanhunt.game.Roles;
import io.github.yanney.cobblemonmanhunt.game.Tracker;
import io.github.yanney.cobblemonmanhunt.game.Twists;
import io.github.yanney.cobblemonmanhunt.network.HudPayload;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** Des parties entières avec des joueurs simulés, qui jouent leurs combats au hasard jusqu'au bout. */
public class FullGameTest implements FabricGameTest {
    private static final int MAX_TICKS = 60000;

    /** Le monde se ferme en pleine traque : au retour, rôles, légendaires et bordure sont retrouvés. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "reprise", timeoutTicks = 1200)
    public void gameSurvivesRestart(GameTestHelper helper) {
        setup(helper, 6);
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer prey = join(helper, "Chasse", 0), hunter = join(helper, "Rocket", 1);
        give(prey, "magikarp", 5);
        give(hunter, "magikarp", 5);
        double world = server.overworld().getWorldBorder().getSize();
        Roles.choosePrey(prey.getUUID());
        helper.assertTrue(GameManager.start(server, 60), "la partie doit démarrer");
        helper.runAfterDelay(60, () -> {
            int left = GameManager.secondsLeft();
            double hunt = server.overworld().getWorldBorder().getSize();
            Roles.Power power = Roles.power(hunter);
            helper.assertTrue(Legends.force(prey), "un légendaire en cours");
            String legend = Legends.name().getString();
            GameManager.shutdown(server);
            helper.assertFalse(GameManager.running(), "rien ne tourne une fois le monde fermé");
            helper.assertTrue(server.overworld().getWorldBorder().getSize() == world, "bordure du monde rendue");
            server.getPlayerList().remove(hunter);
            GameManager.restore(server);
            helper.assertTrue(GameManager.hunting() && GameManager.secondsLeft() == left, "chrono retrouvé : " + GameManager.secondsLeft());
            helper.assertTrue(Roles.isPrey(prey) && Roles.power(hunter) == power, "rôles retrouvés");
            helper.assertTrue(server.overworld().getWorldBorder().getSize() == hunt, "bordure de la traque remise");
            helper.runAfterDelay(60, () -> {
                helper.assertTrue(GameManager.secondsLeft() == left, "le chrono doit attendre le joueur absent");
                helper.assertTrue(GameManager.resume(server), "reprise sans attendre");
                helper.runAfterDelay(100, () -> {
                    helper.assertTrue(GameManager.secondsLeft() < left, "le chrono doit repartir");
                    helper.assertTrue(Legends.name().getString().equals(legend), "le même légendaire revient");
                    // Coupée pendant le décompte du stade : on y retourne tout de suite.
                    helper.assertTrue(GameManager.skipToStadium(server), "décompte du stade");
                    GameManager.shutdown(server);
                    GameManager.restore(server);
                    GameManager.resume(server);
                    helper.runAfterDelay(40, () -> {
                        helper.assertTrue(GameManager.leaving() || !GameManager.hunting(), "le décompte repart");
                        GameManager.stop(server);
                        helper.assertTrue(server.overworld().getWorldBorder().getSize() == world, "bordure du monde rendue à la fin");
                        GameManager.restore(server);
                        helper.assertFalse(GameManager.running(), "une partie arrêtée ne revient pas");
                        leave(server, prey);
                        helper.succeed();
                    });
                });
            });
        });
    }

    /** Le chassé, en plein combat sauvage, est défié : le combat sauvage est coupé, il perd le duel, tout s'arrête. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "defaite", timeoutTicks = MAX_TICKS)
    public void oneDefeatEndsTheGame(GameTestHelper helper) {
        setup(helper, 6);
        ManhuntConfig.get().hunt.finishWildSeconds = 3;
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer prey = join(helper, "Chasse", 0);
        ServerPlayer hunter = join(helper, "Rocket", 1);
        give(prey, "magikarp", 5);
        give(hunter, "mewtwo", 100);
        Roles.choosePrey(prey.getUUID());
        helper.assertTrue(GameManager.start(server, 60), "la partie doit démarrer");
        PokemonEntity wild = new PokemonEntity(helper.getLevel(), species("shuckle").create(100), CobblemonEntities.POKEMON);
        wild.moveTo(prey.position());
        helper.getLevel().addFreshEntity(wild);
        boolean[] step = new boolean[2];
        helper.onEachTick(() -> {
            tick(prey, hunter);
            if (!step[0]) {
                step[0] = wild.forceBattle(prey);
            } else if (!step[1] && Parties.inBattle(prey)) {
                helper.assertFalse(ChaseBattles.challenge(prey), "le chassé ne peut pas défier hors contre-chasse");
                step[1] = ChaseBattles.challenge(hunter);
                helper.assertTrue(step[1], "le chasseur doit pouvoir défier");
                helper.assertTrue(ChaseBattles.finishIn() == 3, "temps pour finir le combat sauvage");
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(step[1], "défi pas encore lancé");
            helper.assertTrue(Boolean.FALSE.equals(GameManager.lastPreyWon()), "la Team Rocket doit gagner");
            helper.assertFalse(GameManager.running(), "la partie doit être finie");
            leave(server, prey, hunter);
        });
    }

    /** Le chassé gagne un duel, vole un Pokémon, réunit ses légendaires, puis bat la Team Rocket au stade. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "victoire", timeoutTicks = MAX_TICKS)
    public void preyEscapesAndWinsAtTheStadium(GameTestHelper helper) {
        preyBeats(helper, 3, false);
    }

    /** Avec un vrai fichier de stade, collé dans le ciel. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "victoire2", timeoutTicks = MAX_TICKS)
    public void preyBeatsTwoHunters(GameTestHelper helper) {
        preyBeats(helper, 2, true);
    }

    /** Quatre chasseurs pour trois pouvoirs : le dernier en reçoit un en double. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "victoire4", timeoutTicks = MAX_TICKS)
    public void preyBeatsFourHunters(GameTestHelper helper) {
        preyBeats(helper, 4, false);
    }

    private static void preyBeats(GameTestHelper helper, int count, boolean stadium) {
        setup(helper, 1);
        if (stadium) saveStadium(helper);
        ManhuntConfig cfg = ManhuntConfig.get();
        cfg.hunt.stealChoiceSeconds = 5;
        cfg.twists.traitorChance = 100;
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer prey = join(helper, "Chasse", 0);
        List<ServerPlayer> hunters = new ArrayList<>();
        for (int i = 1; i <= count; i++) hunters.add(join(helper, "Rocket" + i, i));
        ServerPlayer h1 = hunters.get(0), h2 = hunters.get(1);
        ServerPlayer[] all = Stream.concat(Stream.of(prey), hunters.stream()).toArray(ServerPlayer[]::new);
        give(prey, "mewtwo", 100);
        for (ServerPlayer h : hunters) {
            give(h, "magikarp", 5);
            give(h, "caterpie", 6);
        }
        Roles.choosePrey(prey.getUUID());
        for (int i = 0; i < Math.min(3, count); i++) Roles.choosePower(hunters.get(i).getUUID(), Roles.Power.values()[i]);
        helper.assertTrue(GameManager.start(server, 60), "la partie doit démarrer");
        for (ServerPlayer h : hunters) {
            int size = Roles.power(h) == Roles.Power.COSTAUD ? 3 : 2;
            helper.assertTrue(Parties.list(h).size() == size, "seul un Costaud reçoit un Pokémon de plus");
        }
        Twists.mid(server);
        helper.assertTrue(Twists.traitor(server) != null, "il doit y avoir un traître");
        helper.assertTrue(ChaseBattles.challenge(h1), "défi du premier chasseur");
        boolean[] caught = new boolean[2];
        int[] duels = new int[1];
        helper.onEachTick(() -> {
            tick(all);
            duels[0] = Math.max(duels[0], ArenaBattles.remaining());
            if (GameManager.running() && !GameManager.hunting()) for (ServerPlayer p : all) fallInBattle(helper, p);
            if (caught[0] || ChaseBattles.active() || Parties.list(h1).size() != 1 || !GameManager.hunting()) return;
            helper.assertTrue(Parties.list(prey).size() == 2, "le chassé a volé un Pokémon");
            if (!caught[1]) {
                caught[1] = true;
                helper.assertTrue(ChaseBattles.cooldown(h1) > 0 && ChaseBattles.respite() > 0, "répit après le duel");
                helper.assertFalse(ChaseBattles.challenge(h2), "pas de défi pendant le répit");
            }
            // Le légendaire est posé au loin, dans un terrain que personne n'a chargé.
            for (PokemonEntity e : helper.getLevel().getEntitiesOfClass(PokemonEntity.class,
                    AABB.ofSize(prey.position(), 1400, 600, 1400))) {
                if (!Legends.isFromThisGame(e.getPokemon())) continue;
                helper.assertTrue(e.distanceTo(prey) >= cfg.legends.minDistance - 30, "le légendaire doit être loin");
                Pokemon legend = e.getPokemon();
                e.discard();
                Parties.of(prey).add(legend);
                caught[0] = true;
                return;
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(caught[0], "légendaire pas encore obtenu");
            helper.assertTrue(Boolean.TRUE.equals(GameManager.lastPreyWon()), "le chassé doit gagner");
            helper.assertTrue(Parties.list(prey).get(0).getLevel() == cfg.game.arenaLevel,
                    "niveau du stade : " + Parties.list(prey).stream().map(p -> p.getSpecies().getName() + " " + p.getLevel()).toList());
            Pokemon first = Parties.list(prey).get(0);
            helper.assertTrue(first.getExperience() == first.getExperienceGroup().getExperience(cfg.game.arenaLevel),
                    "aucune expérience gagnée au stade : " + first.getExperience());
            helper.assertFalse(GameManager.running(), "la partie doit être finie");
            helper.assertTrue(!stadium || prey.getY() > 190, "le combat doit se jouer dans le stade collé : " + prey.position());
            helper.assertTrue(duels[0] == count - 1, "tous les chasseurs sauf le traître au stade : " + duels[0]);
            leave(server, all);
        });
    }

    /** Le stade se prépare dès l'avant-dernier légendaire, en pleine traque, pour être prêt au moment d'y aller. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "stade", timeoutTicks = 1400)
    public void stadiumIsReadyBeforeTheLastLegend(GameTestHelper helper) throws Exception {
        setup(helper, 2);
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer prey = join(helper, "Chasse", 0), hunter = join(helper, "Rocket", 1);
        give(prey, "magikarp", 5);
        give(hunter, "magikarp", 5);
        saveStadium(helper);
        Roles.choosePrey(prey.getUUID());
        helper.assertTrue(GameManager.start(server, 60), "la partie doit démarrer");
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(ArenaStructure.preparedLevel() == null && !ArenaStructure.pasting(), "pas de stade sans légendaire");
            helper.assertTrue(Legends.force(prey), "un légendaire doit apparaître");
        });
        // Le légendaire est posé un peu plus tard, une fois son terrain chargé.
        helper.runAfterDelay(120, () -> {
            for (PokemonEntity e : helper.getLevel().getEntitiesOfClass(PokemonEntity.class, AABB.ofSize(prey.position(), 1400, 600, 1400))) {
                if (!Legends.isFromThisGame(e.getPokemon())) continue;
                Pokemon legend = e.getPokemon();
                e.discard();
                Parties.of(prey).add(legend);
                break;
            }
            helper.assertTrue(Parties.legends(prey).size() == 1, "un légendaire sur deux");
        });
        helper.onEachTick(() -> tick(prey, hunter));
        // La pose est étalée sur 30 s, après le chargement des chunks, pour que l'image ne se fige pas.
        helper.runAfterDelay(1000, () -> {
            boolean ready = ArenaStructure.preparedLevel() != null, hunting = GameManager.hunting() && !GameManager.leaving();
            GameManager.stop(server);
            leave(server, prey, hunter);
            helper.assertTrue(hunting, "la traque doit continuer");
            helper.assertTrue(ready, "le stade doit être prêt avant le dernier légendaire");
            helper.succeed();
        });
    }

    /** Le traqueur montre le leurre plutôt que le chassé, et le tableau d'un chasseur ne trahit rien. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "traqueur", timeoutTicks = 400)
    public void decoyFoolsTheTracker(GameTestHelper helper) {
        setup(helper, 6);
        ManhuntConfig.get().hunt.trackerSeconds = 5;
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer prey = join(helper, "Chasse", 0);
        ServerPlayer hunter = join(helper, "Rocket", 1);
        give(prey, "magikarp", 5);
        give(hunter, "magikarp", 5);
        Roles.choosePrey(prey.getUUID());
        GameManager.start(server, 60);
        Vec3 before = prey.position();
        helper.assertFalse(Twists.useDecoy(hunter), "un chasseur n'a pas de leurre");
        helper.assertTrue(Twists.useDecoy(prey), "le chassé pose un leurre");
        prey.teleportTo(before.x + 40, before.y, before.z);
        helper.assertTrue(Legends.force(prey), "un légendaire doit apparaître");
        helper.onEachTick(() -> tick(prey, hunter));
        helper.runAfterDelay(140, () -> {
            Vec3 seen = Tracker.last(hunter);
            helper.assertTrue(seen != null, "le chasseur doit avoir un relevé");
            helper.assertTrue(seen.distanceTo(before) < 20, "le traqueur doit suivre le leurre : " + seen);
            HudPayload hud = GameManager.hud(server, hunter);
            helper.assertTrue(hud.decoys() == 0 && !hud.counterReady() && hud.heartbeat() == 0, "infos du chassé envoyées au chasseur");
            helper.assertTrue(hud.prey().equals("Chasse"), "le chasseur doit voir la tête du chassé");
            helper.assertTrue(hud.boss().isEmpty(), "le légendaire est montré au chasseur avant la fin de l'avance");
            HudPayload.Boss boss = GameManager.hud(server, prey).boss().orElse(null);
            helper.assertTrue(boss != null && boss.health() == 1000, "barre du légendaire absente ou fausse : " + boss);
            helper.assertTrue(GameManager.hud(server, prey).heartbeat() > 0, "le chassé doit entendre le chasseur");
            GameManager.stop(server);
            leave(server, prey, hunter);
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------- outils

    /** Enregistre un carré de sol de 41 blocs comme fichier de stade. */
    private static void saveStadium(GameTestHelper helper) {
        BlockPos center = helper.absolutePos(new BlockPos(4, 1, 4));
        try {
            ArenaStructure.save(helper.getLevel(), center.offset(-20, -1, -20), center.offset(20, 8, 20), Vec3.atBottomCenterOf(center));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void setup(GameTestHelper helper, int goal) {
        // Un test raté laisse sa partie et ses joueurs : sans ce ménage, tous les suivants échouent avec lui.
        MinecraftServer server = helper.getLevel().getServer();
        if (GameManager.running()) GameManager.stop(server);
        leave(server, server.getPlayerList().getPlayers().toArray(ServerPlayer[]::new));
        ArenaStructure.reset();
        try {
            Files.deleteIfExists(ArenaStructure.file());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        ManhuntConfig cfg = ManhuntConfig.get();
        Vec3 arena = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 1, 4)));
        cfg.game.truceMinutes = 0;
        cfg.game.offerStarter = false;
        cfg.game.arenaCountdownSeconds = 2;
        cfg.game.arenaSet = true;
        cfg.game.arenaX = arena.x;
        cfg.game.arenaY = arena.y;
        cfg.game.arenaZ = arena.z;
        cfg.legends.goal = goal;
        cfg.hunt.trackerSeconds = 30;
    }

    private static com.cobblemon.mod.common.pokemon.Species species(String name) {
        return PokemonSpecies.getByName(name);
    }

    private static void give(ServerPlayer p, String name, int level) {
        Parties.of(p).add(species(name).create(level));
    }

    private static void leave(MinecraftServer server, ServerPlayer... players) {
        for (ServerPlayer p : players) server.getPlayerList().remove(p);
    }

    private static void tick(ServerPlayer... players) {
        for (ServerPlayer p : players) {
            // Un vrai client confirme ses téléportations : sans ça, les chunks autour du joueur ne tournent pas.
            p.serverLevel().getChunkSource().move(p);
            playRandomly(p);
        }
    }

    /** Joue un coup au hasard dès que Cobblemon attend le choix de ce joueur. */
    private static void playRandomly(ServerPlayer player) {
        PokemonBattle battle = BattleRegistry.getBattleByParticipatingPlayer(player);
        if (battle == null || battle.getEnded()) return;
        BattleActor actor = battle.getActor(player);
        if (actor == null || !actor.getMustChoose()) return;
        ShowdownActionRequest request = actor.getRequest();
        if (request == null || request.getWait()) return;
        RandomBattleAI ai = new RandomBattleAI();
        // Cette IA marque les Pokémon qu'elle envoie, et Cobblemon n'efface ces marques que pour ses PNJ. Sans ça, un Pokémon
        // rappelé de force ne peut plus être renvoyé : l'IA passe son tour et le combat se bloque.
        actor.getPokemonList().forEach(p -> p.setWillBeSwitchedIn(false));
        actor.setActionResponses(request.iterate(actor.getActivePokemon(),
                (active, moves, force) -> ai.choose(active, battle, actor.getSide(), moves, force)));
    }

    private static ServerPlayer join(GameTestHelper helper, String name, int index) {
        MinecraftServer server = helper.getLevel().getServer();
        // Le serveur de test ne simule que le chunk du joueur : un Pokémon envoyé juste à côté y resterait figé, et le combat avec lui.
        server.getPlayerList().setViewDistance(5);
        server.getPlayerList().setSimulationDistance(5);
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1 + index * 2 % 6, 1, 2 + index)));
        player.teleportTo(helper.getLevel(), at.x, at.y, at.z, 0f, 0f);
        player.setInvulnerable(true);
        return player;
    }

    /** Une chute mortelle en plein combat du stade ne doit pas tuer : le combat serait coupé. */
    private static void fallInBattle(GameTestHelper helper, ServerPlayer p) {
        if (BattleRegistry.getBattleByParticipatingPlayer(p) == null) return;
        p.setInvulnerable(false);
        p.hurt(p.damageSources().fall(), 1000);
        p.setInvulnerable(true);
        helper.assertTrue(p.isAlive(), "personne ne doit mourir au stade");
    }
}
