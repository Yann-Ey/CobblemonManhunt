package io.github.yanney.cobblemonmanhunt.game;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Compteurs de la partie, annoncés à la fin. */
public final class GameStats {
    private static final class Stats {
        String name;
        int legends, duelsWon, stolen, challenges;
    }

    private static final Map<UUID, Stats> STATS = new LinkedHashMap<>();

    private GameStats() {}

    static JsonElement save() {
        return new Gson().toJsonTree(STATS);
    }

    static void load(JsonElement saved) {
        STATS.clear();
        STATS.putAll(new Gson().fromJson(saved, new TypeToken<LinkedHashMap<UUID, Stats>>() {}));
    }

    public static void reset() {
        STATS.clear();
    }

    private static Stats of(ServerPlayer p) {
        Stats s = STATS.computeIfAbsent(p.getUUID(), id -> new Stats());
        s.name = p.getGameProfile().getName();
        return s;
    }

    static ScenePayload.Side side(ServerPlayer p) {
        Stats s = of(p);
        return new ScenePayload.Side(s.name, Parties.list(p).size(), s.legends, s.stolen, s.duelsWon);
    }

    static void legend(ServerPlayer p) {
        of(p).legends++;
    }

    static void duelWon(ServerPlayer p) {
        of(p).duelsWon++;
    }

    static void stolen(ServerPlayer p) {
        of(p).stolen++;
    }

    static void challenge(ServerPlayer p) {
        of(p).challenges++;
    }

    public static void announce(MinecraftServer server) {
        if (!ManhuntConfig.get().game.endOfGameStats || STATS.isEmpty()) return;
        Say.chat(server, Say.t("stats.title").copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        for (Stats s : STATS.values()) {
            Say.chat(server, Say.t("stats.line", s.name, s.legends, s.challenges, s.duelsWon, s.stolen)
                    .copy().withStyle(ChatFormatting.YELLOW));
        }
    }
}
