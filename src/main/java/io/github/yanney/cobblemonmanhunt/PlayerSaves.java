package io.github.yanney.cobblemonmanhunt;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Enregistre les joueurs toutes les 30 s, au lieu de 5 min : une coupure ne fait presque rien perdre.
 * Le jeu ne fait que copier les données, un autre fil écrit les fichiers : écrits par le jeu, ils le freinaient de 40 ms.
 * Les blocs et les coffres n'y sont pas, Minecraft les enregistre déjà en continu.
 */
public final class PlayerSaves {
    private static final int EVERY_TICKS = 30 * 20;
    /** Au-delà, la copie est notée dans le journal : un tick dure 50 ms. */
    private static final long SLOW_MS = 25;
    /** L'écriture en cours, s'il y en a une. */
    private static CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);

    private PlayerSaves() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % EVERY_TICKS == 0 && server.getPlayerCount() > 0 && writing.isDone()) save(server);
        });
        // Avant que Minecraft n'écrive les mêmes fichiers : une copie plus ancienne ne doit pas passer après la sienne.
        ServerLifecycleEvents.BEFORE_SAVE.register((server, flush, force) -> writing.join());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> writing.join());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> writing.join());
    }

    private static void save(MinecraftServer server) {
        long start = System.nanoTime();
        Map<Path, CompoundTag> files = new LinkedHashMap<>();
        CompoundTag host = null;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            CompoundTag tag = player.saveWithoutId(new CompoundTag()).copy();
            files.put(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getStringUUID() + ".dat"), tag);
            if (server.isSingleplayerOwner(player.getGameProfile())) host = tag;
        }
        // En solo, l'inventaire de l'hôte est relu dans level.dat, pas dans playerdata.
        if (host != null) {
            CompoundTag level = new CompoundTag();
            level.put("Data", server.getWorldData().createTag(server.registryAccess(), host).copy());
            files.put(server.getWorldPath(LevelResource.LEVEL_DATA_FILE), level);
        }
        writing = CompletableFuture.runAsync(() -> files.forEach(PlayerSaves::write), Util.ioPool());
        long ms = (System.nanoTime() - start) / 1_000_000;
        if (ms >= SLOW_MS) CobblemonManhunt.LOGGER.info("Copie des joueurs en {} ms", ms);
    }

    /** Comme Minecraft : fichier à part puis renommé, l'ancien gardé en « .dat_old ». Une coupure n'abîme rien. */
    private static void write(Path file, CompoundTag tag) {
        try {
            Files.createDirectories(file.getParent());
            Path part = Files.createTempFile(file.getParent(), "enregistrement-", ".dat");
            NbtIo.writeCompressed(tag, part);
            Util.safeReplaceFile(file, part, file.resolveSibling(file.getFileName() + "_old"));
        } catch (IOException | RuntimeException e) {
            CobblemonManhunt.LOGGER.warn("Enregistrement raté : {}", file, e);
        }
    }
}
