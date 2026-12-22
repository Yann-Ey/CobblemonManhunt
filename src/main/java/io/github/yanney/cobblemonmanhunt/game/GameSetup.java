package io.github.yanney.cobblemonmanhunt.game;

import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import io.github.yanney.cobblemonmanhunt.network.OpenSetupPayload;
import io.github.yanney.cobblemonmanhunt.network.SetupOption;
import io.github.yanney.cobblemonmanhunt.network.StartGamePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;

import static io.github.yanney.cobblemonmanhunt.network.SetupOption.BOOL;
import static io.github.yanney.cobblemonmanhunt.network.SetupOption.MINUTES;
import static io.github.yanney.cobblemonmanhunt.network.SetupOption.NUMBER;
import static io.github.yanney.cobblemonmanhunt.network.SetupOption.PERCENT;
import static io.github.yanney.cobblemonmanhunt.network.SetupOption.PLAYER;
import static io.github.yanney.cobblemonmanhunt.network.SetupOption.SECONDS;

/** Menu de début de partie : chaque réglage est lu dans la config et sait s'y écrire. */
public final class GameSetup {
    /** Un réglage et la façon de l'enregistrer. */
    private record Entry(SetupOption option, IntConsumer apply) {}

    /** Joueurs proposés à la dernière ouverture du menu (la valeur « chassé » est une place dans cette liste). */
    private static List<UUID> offered = List.of();

    private GameSetup() {}

    private static Entry of(String key, String cat, String icon, int kind, int value, int min, int max, int step, IntConsumer apply) {
        return new Entry(new SetupOption(key, cat, icon, kind, value, min, max, step), apply);
    }

    private static Entry on(String key, String cat, String icon, boolean value, java.util.function.Consumer<Boolean> apply) {
        return of(key, cat, icon, BOOL, value ? 1 : 0, 0, 1, 1, v -> apply.accept(v != 0));
    }

    private static List<Entry> entries(int preyIndex, int players) {
        ManhuntConfig c = ManhuntConfig.get();
        ManhuntConfig.GameSettings g = c.game;
        ManhuntConfig.HuntSettings h = c.hunt;
        ManhuntConfig.LegendSettings l = c.legends;
        ManhuntConfig.TwistSettings t = c.twists;
        List<Entry> e = new ArrayList<>();
        // Partie
        e.add(of("prey", "game", "minecraft:player_head", PLAYER, preyIndex, 0, Math.max(0, players - 1), 1,
                v -> { if (v < offered.size()) Roles.choosePrey(offered.get(v)); }));
        e.add(of("duration", "game", "minecraft:clock", MINUTES, g.defaultMinutes, g.minMinutes, g.maxMinutes, 5, v -> g.defaultMinutes = v));
        e.add(of("truce", "game", "minecraft:white_banner", MINUTES, g.truceMinutes, 0, 30, 1, v -> g.truceMinutes = v));
        e.add(on("offer_starter", "game", "cobblemon:poke_ball", g.offerStarter, v -> g.offerStarter = v));
        e.add(on("kit", "game", "minecraft:bread", g.giveKit, v -> g.giveKit = v));
        e.add(of("border", "game", "minecraft:barrier", NUMBER, g.borderSize, 0, 10000, 500, v -> g.borderSize = v));
        e.add(on("player_damage", "game", "minecraft:iron_sword", g.playerDamage, v -> g.playerDamage = v));
        e.add(on("end_stats", "game", "minecraft:writable_book", g.endOfGameStats, v -> g.endOfGameStats = v));
        // Traque
        e.add(of("tracker", "hunt", "minecraft:recovery_compass", SECONDS, h.trackerSeconds, 5, 180, 5, v -> h.trackerSeconds = v));
        e.add(of("bounty", "hunt", "minecraft:gold_ingot", SECONDS, h.bountySecondsPerLegend, 0, 20, 1, v -> h.bountySecondsPerLegend = v));
        e.add(on("flying", "hunt", "minecraft:elytra", h.flyingReveals, v -> h.flyingReveals = v));
        e.add(of("range", "hunt", "minecraft:spyglass", NUMBER, h.challengeRange, 3, 64, 1, v -> h.challengeRange = v));
        e.add(of("heartbeat", "hunt", "minecraft:sculk_sensor", NUMBER, h.heartbeatRange, 0, 300, 10, v -> h.heartbeatRange = v));
        e.add(of("respite", "hunt", "minecraft:white_bed", SECONDS, h.respiteSeconds, 0, 900, 30, v -> h.respiteSeconds = v));
        e.add(of("cooldown", "hunt", "minecraft:iron_bars", SECONDS, h.hunterCooldownSeconds, 0, 1800, 30, v -> h.hunterCooldownSeconds = v));
        // Légendaires
        e.add(of("goal", "legends", "cobblemon:master_ball", NUMBER, l.goal, 1, 19, 1, v -> l.goal = v));
        e.add(of("total", "legends", "minecraft:beacon", NUMBER, l.total, 1, 19, 1, v -> l.total = v));
        e.add(of("head_start", "legends", "minecraft:feather", SECONDS, l.headStartSeconds, 0, 300, 10, v -> l.headStartSeconds = v));
        e.add(of("lifetime", "legends", "minecraft:clock", SECONDS, l.lifetimeSeconds, 60, 1800, 60, v -> l.lifetimeSeconds = v));
        e.add(of("legend_level", "legends", "minecraft:experience_bottle", NUMBER, l.firstLevel, 1, 100, 5, v -> l.firstLevel = v));
        e.add(of("catch_rate", "legends", "cobblemon:ultra_ball", NUMBER, l.catchRate, 1, 255, 5, v -> l.catchRate = v));
        // Rebondissements
        e.add(of("mid", "twists", "minecraft:clock", PERCENT, t.midPercent, 10, 90, 5, v -> t.midPercent = v));
        e.add(on("traitor", "twists", "minecraft:ender_eye", t.traitor, v -> t.traitor = v));
        e.add(of("traitor_chance", "twists", "minecraft:ender_pearl", PERCENT, t.traitorChance, 0, 100, 10, v -> t.traitorChance = v));
        e.add(on("counter", "twists", "minecraft:target", t.counterHunt, v -> t.counterHunt = v));
        e.add(of("decoys", "twists", "minecraft:armor_stand", NUMBER, t.decoys, 0, 10, 1, v -> t.decoys = v));
        e.add(of("arena_level", "twists", "minecraft:diamond_sword", NUMBER, g.arenaLevel, 1, 100, 5, v -> g.arenaLevel = v));
        e.add(on("arena_structure", "twists", "minecraft:bricks", g.useArenaStructure, v -> g.useArenaStructure = v));
        return e;
    }

    public static void open(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        MinecraftServer server = player.getServer();
        List<String> names = new ArrayList<>();
        List<UUID> ids = new ArrayList<>();
        ServerPlayer prey = Roles.nextPrey(server);
        int index = 0;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator()) continue;
            if (p == prey) index = ids.size();
            ids.add(p.getUUID());
            names.add(p.getGameProfile().getName());
        }
        offered = ids;
        List<SetupOption> options = entries(index, ids.size()).stream().map(Entry::option).toList();
        ServerPlayNetworking.send(player, new OpenSetupPayload(options, names, GameManager.running(), GameManager.secondsLeft()));
    }

    /** Réception du menu : enregistre les réglages puis lance ou arrête la partie. Réservé aux opérateurs. */
    public static void receive(ServerPlayer player, StartGamePayload payload) {
        if (!player.hasPermissions(2)) return;
        List<Entry> entries = entries(0, offered.size());
        int n = Math.min(payload.keys().size(), payload.values().size());
        for (int i = 0; i < n; i++) {
            for (Entry e : entries) {
                // withValue borne la valeur reçue.
                if (e.option().key().equals(payload.keys().get(i))) e.apply().accept(e.option().withValue(payload.values().get(i)).value());
            }
        }
        ManhuntConfig.applyAndSave();
        MinecraftServer server = player.getServer();
        switch (payload.action()) {
            case StartGamePayload.START -> GameManager.start(server, ManhuntConfig.get().game.defaultMinutes);
            case StartGamePayload.STOP -> {
                GameManager.stop(server);
                Say.chat(server, Say.t("game.stopped").copy().withStyle(ChatFormatting.YELLOW));
            }
            default -> {}
        }
    }
}
