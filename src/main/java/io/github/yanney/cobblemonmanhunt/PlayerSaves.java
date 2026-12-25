package io.github.yanney.cobblemonmanhunt;

import io.github.yanney.cobblemonmanhunt.mixin.MinecraftServerAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Enregistre les joueurs et la progression toutes les 30 s, au lieu de 5 min : une coupure ne fait presque rien perdre.
 * Les blocs et les coffres n'y sont pas : Minecraft les enregistre déjà en continu, et tout réécrire ferait des à-coups.
 */
public final class PlayerSaves {
    private static final int EVERY_TICKS = 30 * 20;
    /** Au-delà, l'enregistrement est noté dans le journal : un tick dure 50 ms. */
    private static final long SLOW_MS = 25;

    private PlayerSaves() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % EVERY_TICKS == 0 && server.getPlayerCount() > 0) save(server);
        });
    }

    private static void save(MinecraftServer server) {
        long start = System.nanoTime();
        server.getPlayerList().saveAll();
        for (ServerLevel level : server.getAllLevels()) level.getDataStorage().save();
        // En solo, l'inventaire de l'hôte est relu dans level.dat, pas dans playerdata.
        ((MinecraftServerAccessor) server).cobblemonmanhunt$storageSource().saveDataTag(server.registryAccess(), server.getWorldData(),
                server.getPlayerList().getSingleplayerData());
        long ms = (System.nanoTime() - start) / 1_000_000;
        if (ms >= SLOW_MS) CobblemonManhunt.LOGGER.info("Joueurs enregistrés en {} ms", ms);
    }
}
