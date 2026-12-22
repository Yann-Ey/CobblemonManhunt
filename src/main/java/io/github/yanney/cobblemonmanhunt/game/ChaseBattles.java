package io.github.yanney.cobblemonmanhunt.game;

import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.events.battles.BattleStartedEvent;
import com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent;
import com.cobblemon.mod.common.battles.BattleBuilder;
import com.cobblemon.mod.common.battles.BattleFormat;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.battles.BattleStartResult;
import com.cobblemon.mod.common.battles.SuccessfulBattleStart;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import io.github.yanney.cobblemonmanhunt.network.NoticePayload;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les combats de la traque. Un chasseur assez proche défie le chassé, qui ne peut ni refuser ni fuir.
 * Le chassé gagne : il vole un Pokémon et souffle un peu. Il perd : la partie est finie.
 */
public final class ChaseBattles {
    /** Pendant un combat, les deux joueurs restent à cette distance du point de départ. */
    private static final double LEASH = 10;

    private static final Map<UUID, Integer> COOLDOWN = new HashMap<>();
    private static int respite;
    /** Chasseur du défi en cours (en attente ou en combat). */
    private static UUID hunter;
    /** Secondes laissées pour finir un combat sauvage, -1 = pas de défi en attente. */
    private static int pending = -1;
    /** Images restantes de l'écran de duel, -1 = pas de duel sur le point de commencer. */
    private static int startIn = -1;
    private static UUID battleId;
    private static Vec3 anchorPrey, anchorHunter;
    /** Vrai pendant que le mod lance lui-même un combat (les autres combats entre joueurs sont refusés). */
    private static boolean starting;

    private ChaseBattles() {}

    public static void reset() {
        COOLDOWN.clear();
        respite = 0;
        hunter = null;
        pending = -1;
        startIn = -1;
        battleId = null;
    }

    /** Un défi est en attente, en combat, ou le vainqueur choisit son Pokémon : la partie ne peut pas finir maintenant. */
    public static boolean active() {
        return pending >= 0 || startIn >= 0 || battleId != null || StealMenu.pending();
    }

    public static int finishIn() {
        return pending;
    }

    public static int respite() {
        return respite;
    }

    public static int cooldown(ServerPlayer p) {
        return COOLDOWN.getOrDefault(p.getUUID(), 0);
    }

    // ---------------------------------------------------------------- défi

    /** Touche de défi. Le serveur revérifie tout ; renvoie true si le défi est lancé. */
    public static boolean challenge(ServerPlayer from) {
        if (!GameManager.hunting() || GameManager.leaving()) return refuse(from, Say.t("challenge.no_game"));
        MinecraftServer server = from.getServer();
        ManhuntConfig.HuntSettings cfg = ManhuntConfig.get().hunt;
        ServerPlayer prey = Roles.prey(server);
        ServerPlayer h;
        if (prey == null) return refuse(from, Say.t("challenge.no_target"));
        if (GameManager.truceLeft() > 0) return refuse(from, Say.t("challenge.truce"));
        if (active()) return refuse(from, Say.t("challenge.busy"));
        if (Roles.isPrey(from)) {
            if (!Twists.counterHuntActive()) return refuse(from, Say.t("challenge.prey"));
            h = nearestHunter(server, prey, cfg.challengeRange);
            if (h == null) return refuse(from, Say.t("challenge.too_far", cfg.challengeRange));
        } else if (Roles.isHunter(from)) {
            h = from;
            if (respite > 0) return refuse(from, Say.t("challenge.respite", respite));
            if (cooldown(from) > 0) return refuse(from, Say.t("challenge.cooldown", cooldown(from)));
            if (!near(prey, h, cfg.challengeRange)) return refuse(from, Say.t("challenge.too_far", cfg.challengeRange));
        } else {
            return refuse(from, Say.t("challenge.no_role"));
        }
        if (Parties.inBattle(from)) return refuse(from, Say.t("challenge.self_busy"));
        if (!Parties.canFight(prey) || !Parties.canFight(h)) return refuse(from, Say.t("challenge.no_pokemon"));
        hunter = h.getUUID();
        ServerPlayer target = from == prey ? h : prey;
        boolean waiting = Parties.inBattle(target);
        pending = waiting ? cfg.finishWildSeconds : 0;
        String targetName = target.getGameProfile().getName();
        Show.notice(from, Say.t("notice.challenge", targetName).copy().withStyle(ChatFormatting.GOLD),
                Say.t("challenge.sent", from.getDisplayName(), target.getDisplayName()).copy().withStyle(ChatFormatting.GOLD));
        if (waiting) {
            Show.sign(target, Say.t("challenge.title").copy().withStyle(ChatFormatting.RED),
                    Say.t("challenge.finish", cfg.finishWildSeconds));
        }
        Say.sound(prey, SoundEvents.RAID_HORN.value(), 1f);
        Say.sound(h, SoundEvents.RAID_HORN.value(), 1f);
        return true;
    }

    private static boolean refuse(ServerPlayer p, Component why) {
        p.displayClientMessage(why.copy().withStyle(ChatFormatting.RED), true);
        return false;
    }

    private static boolean near(ServerPlayer a, ServerPlayer b, double range) {
        return a.level() == b.level() && a.distanceTo(b) <= range;
    }

    private static ServerPlayer nearestHunter(MinecraftServer server, ServerPlayer prey, double range) {
        ServerPlayer best = null;
        for (ServerPlayer h : Roles.hunters(server)) {
            if (!near(prey, h, range) || !Parties.canFight(h)) continue;
            if (best == null || prey.distanceTo(h) < prey.distanceTo(best)) best = h;
        }
        return best;
    }

    // ---------------------------------------------------------------- déroulé

    /** Une fois par seconde pendant la traque. */
    public static void second(MinecraftServer server) {
        if (respite > 0) respite--;
        COOLDOWN.replaceAll((id, s) -> Math.max(0, s - 1));
        StealMenu.second(server);
        ServerPlayer prey = Roles.prey(server);
        ServerPlayer h = hunter == null ? null : server.getPlayerList().getPlayer(hunter);
        if (pending >= 0) {
            if (prey == null || h == null) {
                cancel(server);
                return;
            }
            boolean busy = Parties.inBattle(prey) || Parties.inBattle(h);
            if (busy && pending > 0) {
                pending--;
                return;
            }
            if (busy) {
                // Temps écoulé : le combat sauvage s'arrête, le duel part à la seconde suivante.
                stopWild(prey);
                stopWild(h);
                return;
            }
            pending = -1;
            announce(server, prey, h);
            return;
        }
        if (startIn >= 0) {
            leash(prey, anchorPrey);
            leash(h, anchorHunter);
        }
        if (battleId == null) return;
        if (BattleRegistry.getBattle(battleId) == null) {
            // Déconnexion : personne n'a gagné.
            cancel(server);
            respite = ManhuntConfig.get().hunt.respiteSeconds;
            return;
        }
        leash(prey, anchorPrey);
        leash(h, anchorHunter);
    }

    /** À chaque tick de la traque : le combat commence quand l'écran de duel est fini. */
    public static void tick(MinecraftServer server) {
        if (startIn < 0 || --startIn >= 0) return;
        ServerPlayer prey = Roles.prey(server);
        ServerPlayer h = server.getPlayerList().getPlayer(hunter);
        if (prey == null || h == null) {
            cancel(server);
        } else if (Parties.inBattle(prey) || Parties.inBattle(h)) {
            // Un Pokémon sauvage s'en est mêlé pendant l'écran de duel.
            stopWild(prey);
            stopWild(h);
            startIn = 5;
        } else {
            start(server, prey, h);
        }
    }

    private static void cancel(MinecraftServer server) {
        pending = -1;
        startIn = -1;
        battleId = null;
        hunter = null;
        Component text = Say.t("challenge.cancelled");
        Show.notice(server, NoticePayload.BALL, text, text);
    }

    private static void stopWild(ServerPlayer p) {
        PokemonBattle b = BattleRegistry.getBattleByParticipatingPlayer(p);
        if (b != null) b.stop();
    }

    private static void leash(ServerPlayer p, Vec3 anchor) {
        if (p == null || p.position().distanceTo(anchor) <= LEASH) return;
        p.stopRiding();
        p.teleportTo(p.serverLevel(), anchor.x, anchor.y, anchor.z, p.getYRot(), p.getXRot());
        p.displayClientMessage(Say.t("challenge.no_flee").copy().withStyle(ChatFormatting.RED), true);
    }

    /** Met les deux joueurs face à face et montre l'écran de duel, à eux et aux spectateurs. */
    private static void announce(MinecraftServer server, ServerPlayer prey, ServerPlayer h) {
        prey.stopRiding();
        h.stopRiding();
        // Le défié a pu s'éloigner en finissant son combat : le chasseur est ramené près de lui.
        if (!near(prey, h, LEASH)) {
            h.teleportTo(prey.serverLevel(), prey.getX(), prey.getY(), prey.getZ(), h.getYRot(), h.getXRot());
        }
        anchorPrey = prey.position();
        anchorHunter = h.position();
        List<ServerPlayer> viewers = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (p == h || !Roles.isHunter(p)) viewers.add(p);
        Show.versus(viewers, prey, h);
        startIn = ScenePayload.VERSUS_TICKS;
    }

    private static void start(MinecraftServer server, ServerPlayer prey, ServerPlayer h) {
        BattleStartResult result = duel(prey, h, true);
        if (result instanceof SuccessfulBattleStart ok) {
            battleId = ok.getBattle().getBattleId();
            GameStats.challenge(h);
        } else {
            CobblemonManhunt.LOGGER.warn("Duel impossible entre {} et {} : {}", prey.getScoreboardName(), h.getScoreboardName(), result);
            cancel(server);
        }
    }

    /** Lance un 1 contre 1 au nom du mod. */
    static BattleStartResult duel(ServerPlayer a, ServerPlayer b, boolean heal) {
        starting = true;
        try {
            return BattleBuilder.INSTANCE.pvp1v1(a, b, null, null, BattleFormat.Companion.getGEN_9_SINGLES(), false, heal);
        } finally {
            starting = false;
        }
    }

    /** Refuse les défis Cobblemon habituels entre joueurs pendant une partie, et les combats contre le leurre. */
    static void onBattleStart(BattleStartedEvent.Pre event) {
        if (!GameManager.running() || starting) return;
        PokemonBattle battle = event.getBattle();
        boolean decoy = false;
        for (BattleActor actor : battle.getActors()) {
            for (var bp : actor.getPokemonList()) if (Twists.isDecoy(bp.getOriginalPokemon())) decoy = true;
        }
        if (!battle.isPvP() && !decoy) return;
        event.setReason(Say.t(decoy ? "decoy.no_battle" : "challenge.use_key").copy().withStyle(ChatFormatting.RED));
        event.cancel();
    }

    static void onVictory(BattleVictoryEvent event) {
        if (battleId == null || !battleId.equals(event.getBattle().getBattleId())) return;
        MinecraftServer server = GameManager.server();
        battleId = null;
        UUID hunterId = hunter;
        hunter = null;
        ServerPlayer prey = Roles.prey(server);
        ServerPlayer h = server.getPlayerList().getPlayer(hunterId);
        boolean preyWon = false;
        for (BattleActor a : event.getWinners()) {
            for (UUID id : a.getPlayerUUIDs()) if (prey != null && id.equals(prey.getUUID())) preyWon = true;
        }
        if (!preyWon) {
            // Une seule défaite : c'est fini.
            GameManager.finish(server, h, false, Say.t("end.caught", h == null ? Component.literal("?") : h.getDisplayName()));
            return;
        }
        ManhuntConfig.HuntSettings cfg = ManhuntConfig.get().hunt;
        respite = cfg.respiteSeconds;
        COOLDOWN.put(hunterId, cfg.hunterCooldownSeconds);
        GameStats.duelWon(prey);
        Show.notice(prey, Say.t("notice.escaped").copy().withStyle(ChatFormatting.AQUA),
                Say.t("challenge.escaped", prey.getDisplayName(), h == null ? "?" : h.getDisplayName())
                        .copy().withStyle(ChatFormatting.AQUA));
        if (h == null) return;
        StealMenu.offer(prey, h);
    }

    /** Une fois le vol réglé, le chasseur battu repart du point de départ. */
    static void sendBack(ServerPlayer h) {
        // Il doit pouvoir s'entraîner tout de suite pendant son temps sans défi.
        Parties.heal(h);
        GameManager.sendToStart(h);
        Show.sign(h, Say.t("hunter.beaten").copy().withStyle(ChatFormatting.RED),
                Say.t("hunter.beaten_sub", cooldown(h) / 60));
    }

    static Pokemon best(ServerPlayer p) {
        Pokemon best = null;
        for (Pokemon pk : Parties.list(p)) {
            boolean legend = Legends.isFromThisGame(pk);
            if (best == null || (legend && !Legends.isFromThisGame(best))
                    || (legend == Legends.isFromThisGame(best) && pk.getLevel() > best.getLevel())) best = pk;
        }
        return best;
    }
}
