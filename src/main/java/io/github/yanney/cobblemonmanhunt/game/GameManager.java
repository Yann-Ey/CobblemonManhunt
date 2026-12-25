package io.github.yanney.cobblemonmanhunt.game;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.pokemon.Species;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import io.github.yanney.cobblemonmanhunt.network.HudPayload;
import io.github.yanney.cobblemonmanhunt.network.NoticePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Une partie : trêve, traque des légendaires, rebondissements à mi-partie, puis final au stade.
 * Un seul duel perdu par le chassé, à n'importe quel moment, et la Team Rocket gagne.
 */
public final class GameManager {
    public enum Phase { NONE, HUNT, STADIUM }

    /** Le choix du starter s'ouvre une fois l'enseigne « tu es chassé » lue, sinon il le cache. */
    private static final int STARTER_DELAY_SECONDS = 6;
    /** Le collage progressif du stade commence au plus tard 60 s avant la fin. */
    private static final int ARENA_LEAD_SECONDS = 90;
    /** Un plantage fait perdre au plus 10 s de partie. */
    private static final int SAVE_EVERY_TICKS = 200;
    private static final Gson GSON = new Gson();

    private static MinecraftServer server;
    private static Phase phase = Phase.NONE;
    private static int totalSeconds, secondsLeft, truceLeft;
    /** Décompte avant la téléportation au stade, -1 = pas commencé. */
    private static int countdown = -1;
    private static boolean arenaPrepared;
    private static Random random = new Random();
    private static Long forcedSeed;
    private static final Map<UUID, Vec3> START = new HashMap<>();
    /** Dernière position connue dans le monde normal (retour d'un portail). */
    private static final Map<UUID, Vec3> OVERWORLD = new HashMap<>();
    private static double[] oldBorder;
    private static Boolean lastPreyWon;
    /** Partie coupée au stade ou juste avant, puis reprise : on y retourne tout de suite. */
    private static boolean ending;

    private GameManager() {}

    public static MinecraftServer server() {
        return server;
    }

    public static boolean running() {
        return phase != Phase.NONE;
    }

    public static boolean hunting() {
        return phase == Phase.HUNT;
    }

    /** Le décompte vers le stade a commencé : plus de nouveau duel. */
    public static boolean leaving() {
        return countdown >= 0;
    }

    /** Résultat de la dernière partie finie : vrai si le chassé a gagné, null si aucune. */
    public static Boolean lastPreyWon() {
        return lastPreyWon;
    }

    public static int secondsLeft() {
        return Math.max(0, secondsLeft);
    }

    /** Temps restant avant l'entrée au stade : le chrono, ou le décompte s'il a commencé. */
    static int secondsToStadium() {
        return countdown >= 0 ? countdown : secondsLeft();
    }

    public static int truceLeft() {
        return truceLeft;
    }

    public static Random random() {
        return random;
    }

    /** La prochaine partie utilisera cette graine (rôles, légendaires et traître identiques). */
    public static void forceSeed(Long seed) {
        forcedSeed = seed;
    }

    // ---------------------------------------------------------------- début

    /** Renvoie false s'il n'y a pas assez de joueurs. */
    public static boolean start(MinecraftServer srv, int minutes) {
        stop(srv);
        server = srv;
        ManhuntConfig cfg = ManhuntConfig.get();
        long seed = forcedSeed != null ? forcedSeed : new Random().nextLong();
        random = new Random(seed);
        if (!Roles.assign(srv, random)) {
            Say.chat(srv, Say.t("game.need_players").copy().withStyle(ChatFormatting.RED));
            return false;
        }
        int gameId = (int) (System.nanoTime() ^ seed);
        Legends.reset(gameId == 0 ? 1 : gameId, random);
        GameStats.reset();
        Twists.reset();
        totalSeconds = Math.max(cfg.game.minMinutes, Math.min(cfg.game.maxMinutes, minutes)) * 60;
        secondsLeft = totalSeconds;
        truceLeft = Math.min(cfg.game.truceMinutes * 60, totalSeconds / 2);
        phase = Phase.HUNT;
        lastPreyWon = null;
        START.clear();
        OVERWORLD.clear();
        ServerPlayer prey = Roles.prey(srv);
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            if (p.level().dimension() == Level.OVERWORLD) START.put(p.getUUID(), p.position());
        }
        setBorder(srv, prey.position(), cfg.game.borderSize);
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            if (p.isSpectator()) continue;
            if (cfg.game.giveKit) giveKit(p, cfg.game);
            introduce(p, prey);
            if (Roles.power(p) == Roles.Power.COSTAUD) giveBrute(p, cfg.roles);
        }
        CobblemonManhunt.LOGGER.info("Partie lancée : {} min, graine {}, chassé {}", totalSeconds / 60, seed, prey.getScoreboardName());
        warnIfArenaMissing(srv);
        SavedGame.remember(srv);
        save(srv);
        SavedGame.saveWorld(srv);
        return true;
    }

    private static void introduce(ServerPlayer p, ServerPlayer prey) {
        if (p == prey) {
            Show.sign(p, Say.t("start.prey").copy().withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                    Say.t("start.prey_sub", ManhuntConfig.get().legends.goal));
            p.sendSystemMessage(Say.t(truceLeft > 0 ? "start.prey_help" : "start.prey_help_no_truce",
                            ManhuntConfig.get().legends.goal, truceLeft / 60)
                    .copy().withStyle(ChatFormatting.AQUA));
        } else if (Roles.isHunter(p)) {
            Roles.Power power = Roles.power(p);
            Show.sign(p, Say.t("start.rocket").copy().withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                    Say.t("start.rocket_sub", prey.getDisplayName(), power.displayName()));
            p.sendSystemMessage(Component.empty().append(power.displayName()).append(" : ").append(power.description()));
        }
        Say.sound(p, SoundEvents.RAID_HORN.value(), 1f);
    }

    private static void giveKit(ServerPlayer player, ManhuntConfig.GameSettings cfg) {
        for (Map.Entry<String, Integer> e : cfg.starterKit.entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            if (id == null) continue;
            BuiltInRegistries.ITEM.getOptional(id).ifPresent(item ->
                    player.getInventory().placeItemBackInInventory(new ItemStack(item, e.getValue())));
        }
    }

    private static void giveBrute(ServerPlayer p, ManhuntConfig.RoleSettings cfg) {
        List<Species> choices = new ArrayList<>();
        for (String id : cfg.bruteSpecies) {
            Species s = PokemonSpecies.getByName(id);
            if (s != null) choices.add(s);
        }
        if (!choices.isEmpty()) Parties.of(p).add(choices.get(random.nextInt(choices.size())).create(cfg.bruteLevel));
    }

    private static void offerStarter(ServerPlayer player) {
        try {
            Cobblemon.INSTANCE.getStarterHandler().requestStarterChoice(player);
        } catch (Exception e) {
            CobblemonManhunt.LOGGER.warn("Impossible d'ouvrir le choix du starter", e);
        }
    }

    /** Le stade est activé mais son fichier est introuvable : on prévient l'hôte tout de suite. */
    private static void warnIfArenaMissing(MinecraftServer srv) {
        if (!ArenaStructure.missing(srv) || ManhuntConfig.get().game.arenaSet) return;
        Component msg = Say.t("arena.missing", ArenaStructure.file().getParent().toAbsolutePath().normalize().toString())
                .copy().withStyle(ChatFormatting.RED);
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) if (p.hasPermissions(2)) p.sendSystemMessage(msg);
    }

    private static void setBorder(MinecraftServer srv, Vec3 center, int size) {
        if (size <= 0) return;
        WorldBorder border = srv.overworld().getWorldBorder();
        oldBorder = new double[]{border.getCenterX(), border.getCenterZ(), border.getSize()};
        border.setCenter(center.x, center.z);
        border.setSize(size);
    }

    private static void restoreBorder(MinecraftServer srv) {
        if (oldBorder == null) return;
        WorldBorder border = srv.overworld().getWorldBorder();
        border.setCenter(oldBorder[0], oldBorder[1]);
        border.setSize(oldBorder[2]);
        oldBorder = null;
    }

    // ---------------------------------------------------------------- pendant

    public static void tick(MinecraftServer srv) {
        if (phase == Phase.NONE) return;
        server = srv;
        if (SavedGame.paused()) {
            if (SavedGame.everyoneBack(srv)) resume(srv);
            return;
        }
        if (hunting() && srv.getTickCount() % SAVE_EVERY_TICKS == 0) save(srv);
        if (phase == Phase.STADIUM) {
            ArenaBattles.tick(srv);
        } else {
            ChaseBattles.tick(srv);
            if (srv.getTickCount() % 20 == 0) second(srv);
        }
        if (phase != Phase.NONE && srv.getTickCount() % 10 == 0) sendHud(srv);
    }

    /** Fin immédiate de la trêve (tests en jeu). */
    public static void endTruce() {
        truceLeft = Math.min(truceLeft, 1);
    }

    private static void second(MinecraftServer srv) {
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            if (p.level().dimension() == Level.OVERWORLD) OVERWORLD.put(p.getUUID(), p.position());
        }
        ServerPlayer prey = Roles.prey(srv);
        // Le chassé s'est déconnecté : tout est en pause.
        if (prey == null) return;
        ChaseBattles.second(srv);
        if (phase != Phase.HUNT) return;
        if (ending) {
            ending = false;
            beginCountdown(srv, Parties.legends(prey).size() >= ManhuntConfig.get().legends.goal);
        }
        if (countdown >= 0) {
            tickCountdown(srv);
            return;
        }
        // Duel ou vol en cours : le chrono attend, la partie ne peut pas finir au milieu.
        if (ChaseBattles.active() && secondsLeft <= 1) return;
        secondsLeft--;
        if (secondsLeft == totalSeconds - STARTER_DELAY_SECONDS && ManhuntConfig.get().game.offerStarter) {
            for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
                if (!p.isSpectator() && Parties.list(p).isEmpty()) offerStarter(p);
            }
        }
        if (truceLeft > 0) {
            if (--truceLeft == 0) {
                Show.signAll(srv, Say.t("truce.over").copy().withStyle(ChatFormatting.RED), Say.t("truce.over_sub"));
                Say.soundAll(srv, SoundEvents.WITHER_SPAWN, 1.2f);
            }
        } else {
            Tracker.second(srv);
            Legends.second(srv);
            Twists.second(srv);
        }
        int mid = totalSeconds * (100 - ManhuntConfig.get().twists.midPercent) / 100;
        if (!Twists.midDone() && truceLeft == 0 && secondsLeft <= mid) Twists.mid(srv);
        int caught = Parties.legends(prey).size(), goal = ManhuntConfig.get().legends.goal;
        boolean complete = caught >= goal;
        // Le stade se colle petit à petit : il doit être prêt avant le dernier légendaire, sinon le jeu se fige en y entrant.
        if (!arenaPrepared && (secondsLeft <= ARENA_LEAD_SECONDS || caught >= goal - 1)) {
            arenaPrepared = ArenaStructure.startWhenLoaded(srv);
        }
        if ((complete || secondsLeft <= 0) && !ChaseBattles.active()) beginCountdown(srv, complete);
    }

    private static void beginCountdown(MinecraftServer srv, boolean complete) {
        countdown = Math.max(1, ManhuntConfig.get().game.arenaCountdownSeconds);
        Show.notice(srv, NoticePayload.STAR, Say.t(complete ? "notice.complete" : "notice.time_up").copy().withStyle(ChatFormatting.GOLD),
                Say.t(complete ? "arena.complete" : "arena.time_up").copy().withStyle(ChatFormatting.GOLD));
    }

    private static void tickCountdown(MinecraftServer srv) {
        if (!arenaPrepared) arenaPrepared = ArenaStructure.startWhenLoaded(srv);
        if (countdown-- == 0) {
            enterStadium(srv);
            return;
        }
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            Show.count(p, countdown + 1, Say.t("arena.countdown").copy().withStyle(ChatFormatting.GOLD));
            Say.sound(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1f);
        }
    }

    /** /manhunt stade : passe tout de suite au décompte du stade. */
    /** Renvoie false si ce n'est pas possible maintenant (pas de traque, duel ou vol en cours). */
    public static boolean skipToStadium(MinecraftServer srv) {
        if (!hunting() || countdown >= 0 || ChaseBattles.active()) return false;
        beginCountdown(srv, false);
        return true;
    }

    // ---------------------------------------------------------------- stade

    /** Un joueur mort à l'appel du combat réapparaît d'abord : sinon l'écran de combat recouvre l'écran de mort. */
    static void reviveAll(MinecraftServer server) {
        for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
            if (p.isDeadOrDying()) {
                p.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
            }
        }
    }

    private static void enterStadium(MinecraftServer srv) {
        reviveAll(srv);
        ManhuntConfig.GameSettings cfg = ManhuntConfig.get().game;
        ServerPlayer prey = Roles.prey(srv);
        ServerPlayer traitor = Twists.traitor(srv);
        List<ServerPlayer> hunters = Roles.hunters(srv);
        hunters.remove(traitor);
        boolean complete = Parties.legends(prey).size() >= ManhuntConfig.get().legends.goal;
        phase = Phase.STADIUM;
        countdown = -1;
        save(srv);
        cleanHunt(srv);
        restoreBorder(srv);

        if (arenaPrepared) ArenaStructure.finishNow();
        else ArenaStructure.prepare(srv);
        ServerLevel level = prey.serverLevel();
        Vec3 center = prey.position();
        if (ArenaStructure.preparedLevel() != null) {
            level = ArenaStructure.preparedLevel();
            center = ArenaStructure.preparedSpawn();
        } else if (cfg.arenaSet) {
            ResourceLocation dim = ResourceLocation.tryParse(cfg.arenaDimension);
            ServerLevel manual = dim == null ? null : srv.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
            if (manual != null) {
                level = manual;
                center = new Vec3(cfg.arenaX, cfg.arenaY, cfg.arenaZ);
            }
        }
        ArenaStructure.reset();
        arenaPrepared = false;

        // Le chassé d'un côté (avec le traître), la Team Rocket alignée en face.
        place(prey, level, center.add(-4, 0, 0), -90f);
        if (traitor != null) place(traitor, level, center.add(-5, 0, 2), -90f);
        for (int i = 0; i < hunters.size(); i++) {
            place(hunters.get(i), level, center.add(4, 0, (i - (hunters.size() - 1) / 2.0) * 2), 90f);
        }
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            if (p.isSpectator()) {
                p.teleportTo(level, center.x, center.y + 4, center.z, p.getYRot(), p.getXRot());
                continue;
            }
            stopBattle(p);
            Parties.setLevel(p, cfg.arenaLevel);
            Parties.heal(p);
        }
        Show.signAll(srv, Say.t("arena.title").copy().withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                Say.t(complete ? "arena.sub_complete" : "arena.sub", cfg.arenaLevel));
        Say.soundAll(srv, SoundEvents.RAID_HORN, 1f);
        if (traitor != null) {
            Show.notice(traitor, Say.t("notice.traitor").copy().withStyle(ChatFormatting.LIGHT_PURPLE),
                    Say.t("traitor.revealed", traitor.getDisplayName()).copy().withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
        }
        ArenaBattles.begin(hunters, complete);
    }

    private static void stopBattle(ServerPlayer p) {
        var battle = com.cobblemon.mod.common.battles.BattleRegistry.getBattleByParticipatingPlayer(p);
        if (battle != null) battle.stop();
    }

    private static void place(ServerPlayer p, ServerLevel level, Vec3 at, float yaw) {
        p.stopRiding();
        p.teleportTo(level, at.x, at.y, at.z, yaw, 0f);
        p.setYHeadRot(yaw);
        p.fallDistance = 0;
    }

    // ---------------------------------------------------------------- fin

    /** Fin de partie : le chassé (et le traître) ou la Team Rocket gagne ; {@code hero}, qui a gagné le dernier duel, est mis en avant. */
    public static void finish(MinecraftServer srv, ServerPlayer hero, boolean preyWins, Component how) {
        if (phase == Phase.NONE) return;
        lastPreyWon = preyWins;
        ServerPlayer traitor = Twists.traitor(srv);
        Set<ServerPlayer> winners = new LinkedHashSet<>();
        if (hero != null) winners.add(hero);
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            boolean withPrey = Roles.isPrey(p) || p == traitor;
            boolean won = withPrey == preyWins;
            boolean plays = Roles.isPrey(p) || Roles.isHunter(p);
            if (won && plays) winners.add(p);
            Say.sound(p, won || !plays ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.WITHER_DEATH, 1f);
        }
        Show.hall(srv, List.copyOf(winners), Say.t(preyWins ? "end.prey_wins" : "end.rocket_wins"));
        Say.chat(srv, how.copy().withStyle(ChatFormatting.GOLD));
        if (traitor != null && phase == Phase.HUNT) {
            Say.chat(srv, Say.t("traitor.revealed", traitor.getDisplayName()).copy().withStyle(ChatFormatting.DARK_PURPLE));
        }
        GameStats.announce(srv);
        stop(srv);
    }

    private static void cleanHunt(MinecraftServer srv) {
        ChaseBattles.reset();
        StealMenu.reset();
        Tracker.reset();
        Legends.clearCurrent();
        Twists.endHunt();
    }

    /** Arrête tout sans annonce ; la partie ne reviendra pas au prochain lancement du monde. */
    public static void stop(MinecraftServer srv) {
        reset(srv);
        SavedGame.delete(srv);
    }

    /** Le monde se ferme : la partie en cours est gardée pour le prochain lancement. */
    public static void shutdown(MinecraftServer srv) {
        // Au stade, la sauvegarde faite en y entrant reste la bonne.
        if (hunting() && !SavedGame.paused()) save(srv);
        reset(srv);
    }

    private static void save(MinecraftServer srv) {
        // Décompte commencé : à la reprise, il repart aussitôt.
        boolean ending = countdown >= 0 || phase == Phase.STADIUM;
        WorldBorder border = srv.overworld().getWorldBorder();
        JsonObject state = new JsonObject();
        state.addProperty("totalSeconds", totalSeconds);
        state.addProperty("secondsLeft", ending ? 0 : secondsLeft);
        state.addProperty("truceLeft", ending ? 0 : truceLeft);
        state.addProperty("ending", ending);
        if (oldBorder != null) {
            state.add("oldBorder", GSON.toJsonTree(oldBorder));
            state.add("border", GSON.toJsonTree(new double[]{border.getCenterX(), border.getCenterZ(), border.getSize()}));
        }
        JsonObject starts = new JsonObject();
        START.forEach((id, at) -> starts.add(id.toString(), GSON.toJsonTree(new double[]{at.x, at.y, at.z})));
        state.add("start", starts);
        state.add("roles", Roles.save());
        state.add("legends", Legends.save());
        state.add("twists", Twists.save());
        state.add("stats", GameStats.save());
        SavedGame.write(srv, state);
    }

    /** Au lancement du monde : retrouve la partie coupée, en pause jusqu'au retour des joueurs. */
    public static void restore(MinecraftServer srv) {
        reset(srv);
        JsonObject state = SavedGame.read(srv);
        if (state == null) return;
        server = srv;
        random = new Random();
        totalSeconds = state.get("totalSeconds").getAsInt();
        secondsLeft = state.get("secondsLeft").getAsInt();
        truceLeft = state.get("truceLeft").getAsInt();
        ending = state.get("ending").getAsBoolean();
        lastPreyWon = null;
        START.clear();
        OVERWORLD.clear();
        state.getAsJsonObject("start").entrySet().forEach(e -> {
            double[] at = GSON.fromJson(e.getValue(), double[].class);
            START.put(UUID.fromString(e.getKey()), new Vec3(at[0], at[1], at[2]));
        });
        if (state.has("oldBorder")) {
            // La bordure de la traque a pu être enlevée à la fermeture du monde.
            double[] hunt = GSON.fromJson(state.get("border"), double[].class);
            oldBorder = GSON.fromJson(state.get("oldBorder"), double[].class);
            WorldBorder border = srv.overworld().getWorldBorder();
            border.setCenter(hunt[0], hunt[1]);
            border.setSize(hunt[2]);
        }
        Roles.load(state.getAsJsonObject("roles"));
        Legends.load(state.getAsJsonObject("legends"));
        Twists.load(state.getAsJsonObject("twists"));
        GameStats.load(state.get("stats"));
        phase = Phase.HUNT;
        CobblemonManhunt.LOGGER.info("Partie en cours retrouvée : {} s restantes, en attente des joueurs", secondsLeft);
    }

    /** Repart sans attendre les absents ; false si aucune partie n'est en pause. */
    public static boolean resume(MinecraftServer srv) {
        if (!running() || !SavedGame.unpause(srv)) return false;
        Roles.applyTeams(srv);
        return true;
    }

    private static void reset(MinecraftServer srv) {
        boolean was = running();
        SavedGame.clear();
        ending = false;
        phase = Phase.NONE;
        countdown = -1;
        arenaPrepared = false;
        ArenaStructure.cancelLoading();
        cleanHunt(srv);
        ArenaBattles.reset();
        restoreBorder(srv);
        if (!was) return;
        Roles.clear(srv);
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(p, HudPayload.TYPE)) ServerPlayNetworking.send(p, HudPayload.stopped());
        }
    }

    // ---------------------------------------------------------------- déplacements

    static void sendToStart(ServerPlayer p) {
        Vec3 at = START.get(p.getUUID());
        if (at == null) return;
        p.stopRiding();
        p.teleportTo(p.getServer().overworld(), at.x, at.y, at.z, p.getYRot(), p.getXRot());
    }

    static void backToOverworld(ServerPlayer p) {
        Vec3 at = OVERWORLD.getOrDefault(p.getUUID(), START.get(p.getUUID()));
        if (at == null) at = Vec3.atBottomCenterOf(p.getServer().overworld().getSharedSpawnPos());
        p.teleportTo(p.getServer().overworld(), at.x, at.y, at.z, p.getYRot(), p.getXRot());
    }

    // ---------------------------------------------------------------- tableau

    private static void sendHud(MinecraftServer srv) {
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(p, HudPayload.TYPE)) ServerPlayNetworking.send(p, hud(srv, p));
        }
    }

    /** Ce que ce joueur a le droit de savoir, et rien de plus. */
    public static HudPayload hud(MinecraftServer srv, ServerPlayer p) {
        ManhuntConfig cfg = ManhuntConfig.get();
        ServerPlayer prey = Roles.prey(srv);
        boolean isPrey = Roles.isPrey(p);
        boolean isHunter = Roles.isHunter(p);
        int role = isPrey ? HudPayload.PREY : isHunter ? HudPayload.HUNTER : HudPayload.WATCHER;
        int legends = prey == null ? 0 : Parties.legends(prey).size();
        Component preyName = Component.literal(prey == null ? "" : prey.getGameProfile().getName());
        List<HudPayload.Marker> markers = new ArrayList<>();
        int heartbeat = 0;
        if (hunting()) {
            if (Legends.visibleTo(p)) markers.add(marker(HudPayload.LEGEND, Legends.name(), Legends.position()));
            if (isHunter && Tracker.last(p) != null) {
                markers.add(marker(HudPayload.TARGET, preyName, Tracker.last(p)));
            }
            if (isPrey) {
                double nearest = Double.MAX_VALUE;
                for (ServerPlayer h : Roles.hunters(srv)) {
                    if (h.level() != p.level()) continue;
                    nearest = Math.min(nearest, h.distanceTo(p));
                    if (Twists.counterHuntActive()) markers.add(marker(HudPayload.TARGET, Component.literal(h.getGameProfile().getName()), h.position()));
                }
                int range = cfg.hunt.heartbeatRange;
                if (truceLeft == 0 && range > 0 && nearest < range) heartbeat = (int) Math.max(1, 100 - nearest * 100 / range);
            }
        }
        return new HudPayload(phase == Phase.STADIUM ? HudPayload.PHASE_STADIUM : HudPayload.PHASE_HUNT, role,
                isHunter ? Roles.power(p).ordinal() : -1, secondsLeft(), truceLeft, legends, cfg.legends.goal,
                isHunter && truceLeft == 0 ? Tracker.nextIn(p) : -1,
                isHunter ? Math.max(ChaseBattles.cooldown(p), ChaseBattles.respite()) : isPrey ? ChaseBattles.respite() : 0,
                Math.max(0, ChaseBattles.finishIn()), heartbeat,
                isPrey ? Twists.decoysLeft() : 0, isPrey && Twists.counterReady(), Twists.counterLeft(),
                phase == Phase.STADIUM ? ArenaBattles.remaining() : 0, preyName.getString(), markers,
                hunting() ? Legends.bar(p) : Optional.empty());
    }

    private static HudPayload.Marker marker(int kind, Component name, Vec3 at) {
        return new HudPayload.Marker(kind, name, (int) Math.floor(at.x), (int) Math.floor(at.y), (int) Math.floor(at.z));
    }
}
