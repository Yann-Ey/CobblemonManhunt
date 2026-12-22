package io.github.yanney.cobblemonmanhunt.game;

import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.battles.BattleStartResult;
import com.cobblemon.mod.common.battles.SuccessfulBattleStart;
import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

/**
 * Le final au stade : le chassé affronte les chasseurs l'un après l'autre. Il doit tous les battre.
 * Il n'est soigné entre deux combats que s'il est arrivé avec tous ses légendaires.
 */
public final class ArenaBattles {
    /** Pause avant chaque combat, pour que les joueurs se voient arriver. */
    private static final int DELAY_TICKS = 100;

    private static final Deque<UUID> WAITING = new ArrayDeque<>();
    private static boolean healBetween;
    private static UUID battleId;
    private static UUID opponent;
    private static int startIn = -1;
    /** Ticks restants de l'écran de duel, -1 = pas affiché. */
    private static int fightIn = -1;

    private ArenaBattles() {}

    public static void reset() {
        WAITING.clear();
        battleId = null;
        opponent = null;
        startIn = -1;
        fightIn = -1;
    }

    public static void begin(List<ServerPlayer> hunters, boolean heal) {
        reset();
        healBetween = heal;
        for (ServerPlayer h : hunters) WAITING.add(h.getUUID());
        startIn = DELAY_TICKS;
    }

    public static int remaining() {
        return WAITING.size() + (battleId != null || fightIn >= 0 ? 1 : 0);
    }

    public static void tick(MinecraftServer server) {
        if (battleId != null) {
            if (server.getTickCount() % 20 == 0 && BattleRegistry.getBattle(battleId) == null) {
                // Combat coupé (déconnexion) : il est rejoué si l'adversaire est encore là.
                CobblemonManhunt.LOGGER.info("Combat du stade sans vainqueur, on le relance");
                battleId = null;
                WAITING.addFirst(opponent);
                startIn = DELAY_TICKS;
            }
            return;
        }
        if (fightIn >= 0) {
            if (--fightIn < 0) fight(server);
            return;
        }
        if (startIn < 0 || startIn-- > 0) return;
        next(server);
    }

    private static void next(MinecraftServer server) {
        ServerPlayer prey = Roles.prey(server);
        if (prey == null) {
            // Le chassé est parti : on attend son retour.
            startIn = DELAY_TICKS;
            return;
        }
        ServerPlayer h = null;
        while (h == null && !WAITING.isEmpty()) {
            opponent = WAITING.poll();
            h = server.getPlayerList().getPlayer(opponent);
            if (h != null && !Parties.canFight(h)) h = null;
        }
        if (h == null) {
            GameManager.finish(server, prey, true, Say.t("end.escaped", prey.getDisplayName()));
            return;
        }
        Parties.heal(h);
        if (healBetween) Parties.heal(prey);
        Show.versus(server.getPlayerList().getPlayers(), prey, h);
        Say.soundAll(server, SoundEvents.RAID_HORN, 1.2f);
        startIn = -1;
        fightIn = ScenePayload.VERSUS_TICKS;
    }

    /** L'écran de duel est fini : le combat commence. */
    private static void fight(MinecraftServer server) {
        ServerPlayer prey = Roles.prey(server);
        ServerPlayer h = server.getPlayerList().getPlayer(opponent);
        if (prey == null || h == null) {
            // Parti entre-temps : on recommence, avec le suivant si c'est le chasseur.
            if (h != null) WAITING.addFirst(opponent);
            startIn = DELAY_TICKS;
            return;
        }
        BattleStartResult result = ChaseBattles.duel(prey, h, false);
        if (result instanceof SuccessfulBattleStart ok) {
            battleId = ok.getBattle().getBattleId();
        } else {
            CobblemonManhunt.LOGGER.warn("Combat du stade impossible : {}", result);
            WAITING.addFirst(opponent);
            startIn = DELAY_TICKS;
        }
    }

    static void onVictory(BattleVictoryEvent event) {
        if (battleId == null || !battleId.equals(event.getBattle().getBattleId())) return;
        MinecraftServer server = GameManager.server();
        battleId = null;
        ServerPlayer prey = Roles.prey(server);
        boolean preyWon = false;
        for (BattleActor a : event.getWinners()) {
            for (UUID id : a.getPlayerUUIDs()) if (prey != null && id.equals(prey.getUUID())) preyWon = true;
        }
        ServerPlayer h = server.getPlayerList().getPlayer(opponent);
        if (!preyWon) {
            GameManager.finish(server, h, false, Say.t("end.caught", h == null ? "?" : h.getDisplayName()));
            return;
        }
        GameStats.duelWon(prey);
        if (!WAITING.isEmpty()) {
            Show.notice(prey, Say.t("notice.next", WAITING.size()).copy().withStyle(ChatFormatting.YELLOW),
                    Say.t("arena.next", prey.getDisplayName(), WAITING.size()).copy().withStyle(ChatFormatting.YELLOW));
        }
        startIn = DELAY_TICKS;
    }
}
