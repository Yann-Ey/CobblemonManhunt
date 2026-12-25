package io.github.yanney.cobblemonmanhunt.game;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.entity.SpawnEvent;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Arène « copiée » d'une map : une zone sauvegardée avec /manhunt arena save, recollée centrée en 0,0
 * au début du décompte de chaque fin de partie (elle repart donc toujours intacte).
 * Fichier : config/cobblemonmanhunt/arenas/&lt;nom&gt;.nbt (format structure Minecraft, sans limite de taille).
 */
public final class ArenaStructure {
    /** Plus gros volume accepté (≈ 256 × 128 × 256). */
    public static final long MAX_VOLUME = 256L * 128L * 256L;

    private static ServerLevel preparedLevel;
    private static Vec3 preparedSpawn;

    private ArenaStructure() {}

    /** Personne n'apparaît sur le toit du stade, ni aucune créature dedans : voir {@link ArenaZone}. */
    public static void register() {
        ServerPlayerEvents.AFTER_RESPAWN.register((before, player, alive) -> {
            if (!alive) ArenaZone.afterRespawn(player);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ArenaZone.afterJoin(handler.getPlayer()));
        ServerLifecycleEvents.SERVER_STARTED.register(ArenaZone::load);
        CobblemonEvents.POKEMON_ENTITY_SPAWN.subscribe(Priority.HIGHEST, (Consumer<SpawnEvent<PokemonEntity>>) e -> {
            if (ArenaZone.noSpawn(e.getSpawnablePosition().getWorld(), e.getSpawnablePosition().getPosition())) e.cancel();
        });
    }

    private static String fileName() {
        String name = ManhuntConfig.get().game.arenaStructure;
        if (name == null || name.isBlank()) name = "arena";
        return name + ".nbt";
    }

    /** Emplacement d'enregistrement : dossier config du jeu (celui du launcher utilisé : Lunar, Modrinth…). */
    public static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(CobblemonManhunt.MOD_ID).resolve("arenas").resolve(fileName());
    }

    /** Copie possible dans le dossier du monde : &lt;monde&gt;/cobblemonmanhunt/arenas/&lt;nom&gt;.nbt (suit le monde partout). */
    public static Path worldFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(CobblemonManhunt.MOD_ID).resolve("arenas").resolve(fileName());
    }

    /** Le stade déjà enregistré par le mod gambling (même format), réutilisé tel quel. */
    public static Path gambleFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("cobblemongamble").resolve("arenas").resolve(fileName());
    }

    /** Le stade à coller : dossier config d'abord, puis celui du mod gambling, sinon celui du monde. */
    public static Path find(MinecraftServer server) {
        Path config = file();
        if (Files.isRegularFile(config)) return config;
        Path gamble = gambleFile();
        if (Files.isRegularFile(gamble)) return gamble;
        if (server != null) {
            Path world = worldFile(server);
            if (Files.isRegularFile(world)) return world;
        }
        return null;
    }

    public static boolean available(MinecraftServer server) {
        return ManhuntConfig.get().game.useArenaStructure && find(server) != null;
    }

    /** Le stade est activé dans les réglages mais son fichier est introuvable (il faut prévenir avant la fin). */
    public static boolean missing(MinecraftServer server) {
        return ManhuntConfig.get().game.useArenaStructure && find(server) == null;
    }

    /** Sauvegarde la zone entre a et b. Le point d'apparition est la position du joueur (relative à la zone). */
    public static String save(ServerLevel level, BlockPos a, BlockPos b, Vec3 spawn) throws Exception {
        BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        Vec3i size = new Vec3i(max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1);
        long volume = (long) size.getX() * size.getY() * size.getZ();
        if (volume > MAX_VOLUME) {
            throw new TooBigException(volume);
        }
        StructureTemplate template = new StructureTemplate();
        // Air compris : la zone recollée remplace tout ce qu'il y avait avant.
        template.fillFromWorld(level, min, size, false, null);
        CompoundTag tag = template.save(new CompoundTag());
        tag.putInt("CobblemonGambleOriginY", min.getY());
        boolean spawnInside = spawn.x >= min.getX() && spawn.x <= max.getX() + 1
                && spawn.z >= min.getZ() && spawn.z <= max.getZ() + 1;
        if (spawnInside) {
            tag.putDouble("CobblemonGambleSpawnX", spawn.x - min.getX());
            tag.putDouble("CobblemonGambleSpawnY", spawn.y - min.getY());
            tag.putDouble("CobblemonGambleSpawnZ", spawn.z - min.getZ());
        }
        Path path = file();
        Files.createDirectories(path.getParent());
        NbtIo.writeCompressed(tag, path);
        return size.getX() + "×" + size.getY() + "×" + size.getZ();
    }

    // ---------------------------------------------------------------- collage progressif
    // Coller d'un coup un stade de ~4,5 millions de blocs figeait le serveur plusieurs secondes.
    // Le collage est donc lancé en avance (start) et avance un peu à chaque tick (tickPaste), avec
    // un budget de temps par tick ; finishNow() termine d'un coup ce qui reste si la fin arrive avant.

    private static ServerLevel pasteLevel;
    private static BlockPos pasteOrigin;
    private static Vec3i pasteSize;
    private static ArenaFile pasteFile;
    private static BlockState[] pastePalette;
    private static int pasteIndex = -1; // -1 = aucun collage en cours
    /** Temps maximum passé à coller par tick (le tick entier en a 50). */
    private static final long PASTE_BUDGET_NS = 15_000_000L;
    /** Ticks gardés entre la fin du collage et la fin du chrono, pour poser les lumières. */
    private static final int LIGHTS_MARGIN_TICKS = 300;
    /** Durée de collage visée quand il reste du temps : plus court, l'image saccade près du stade. */
    private static final int PASTE_TICKS = 600;

    /**
     * Garde les chunks du stade chargés pendant le collage. Sans ça, chaque bloc posé loin des joueurs recharge
     * son chunk et bloque le serveur. Le ticket expire tout seul, une fois les joueurs arrivés.
     */
    private static final TicketType<ChunkPos> HOLD = TicketType.create(CobblemonManhunt.MOD_ID + ":arena",
            Comparator.comparingLong(ChunkPos::toLong), 600);
    private static final int HOLD_RENEW_TICKS = 100;
    private static ServerLevel heldLevel;
    private static List<ChunkPos> held = List.of();

    private static void hold(ServerLevel level, BlockPos origin, Vec3i size) {
        heldLevel = level;
        held = new ArrayList<>();
        for (int x = origin.getX() >> 4; x <= (origin.getX() + size.getX() - 1) >> 4; x++)
            for (int z = origin.getZ() >> 4; z <= (origin.getZ() + size.getZ() - 1) >> 4; z++)
                held.add(new ChunkPos(x, z));
        renewHold();
    }

    private static void renewHold() {
        for (ChunkPos chunk : held) heldLevel.getChunkSource().addRegionTicket(HOLD, chunk, 0, chunk);
    }

    private static void tickHold(MinecraftServer server) {
        if (heldLevel == null) return;
        if (pasteIndex < 0 && pendingLights.isEmpty() && preparedLevel == null) {
            heldLevel = null;
            held = List.of();
        } else if (server.getTickCount() % HOLD_RENEW_TICKS == 0) {
            renewHold();
        }
    }

    private static boolean chunksLoaded() {
        for (ChunkPos chunk : held) if (heldLevel.getChunkSource().getChunkNow(chunk.x, chunk.z) == null) return false;
        return true;
    }

    /** Colle l'arène d'un coup (commandes /manhunt arena build|now). */
    public static boolean prepare(MinecraftServer server) {
        if (!start(server)) return false;
        finishNow();
        return preparedLevel != null;
    }

    /** Fichier du stade en cours de lecture hors du serveur : lire ~4,5 millions de blocs prend environ 2 s. */
    private static CompletableFuture<ArenaFile> loading;

    /**
     * Comme {@link #start}, mais lit d'abord le fichier en arrière-plan. À rappeler tant que la réponse est false :
     * le collage commence au premier appel qui suit la fin de la lecture.
     */
    public static boolean startWhenLoaded(MinecraftServer server) {
        if (loading == null) {
            if (!available(server)) return false;
            Path path = find(server);
            ManhuntConfig.GameSettings cfg = ManhuntConfig.get().game;
            loading = CompletableFuture.supplyAsync(() -> {
                try {
                    return ArenaFile.read(path, cfg.arenaStructureX, cfg.arenaStructureZ);
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }, Util.ioPool());
            return false;
        }
        return loading.isDone() && start(server);
    }

    /** Oublie une lecture en cours (partie arrêtée) : inutile de garder le stade en mémoire. */
    static void cancelLoading() {
        loading = null;
    }

    /** Commence le collage progressif. Renvoie false si aucune arène n'est disponible ou en cas d'erreur. */
    public static boolean start(MinecraftServer server) {
        preparedLevel = null;
        preparedSpawn = null;
        pasteIndex = -1;
        if (!available(server)) return false;
        ManhuntConfig.GameSettings cfg = ManhuntConfig.get().game;
        Path path = find(server);
        try {
            CompletableFuture<ArenaFile> loaded = loading;
            loading = null;
            ArenaFile file = loaded != null ? loaded.join() : ArenaFile.read(path, cfg.arenaStructureX, cfg.arenaStructureZ);
            CompoundTag tag = file.header();
            ResourceLocation dimId = ResourceLocation.tryParse(cfg.arenaDimension);
            ServerLevel level = dimId == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, dimId));
            if (level == null) level = server.overworld();

            ListTag sizeTag = tag.getList("size", Tag.TAG_INT);
            Vec3i size = new Vec3i(sizeTag.getInt(0), sizeTag.getInt(1), sizeTag.getInt(2));
            // Collée dans le ciel au-dessus de 0,0 : l'air de la structure ne détruit ni le spawn ni les bases.
            int y = cfg.arenaStructureY >= 0 ? cfg.arenaStructureY
                    : Math.max(level.getMinBuildHeight(), Math.min(200, level.getMaxBuildHeight() - size.getY() - 1));
            BlockPos origin = new BlockPos(cfg.arenaStructureX - size.getX() / 2, y, cfg.arenaStructureZ - size.getZ() / 2);

            ListTag paletteTag = tag.contains("palettes", Tag.TAG_LIST)
                    ? tag.getList("palettes", Tag.TAG_LIST).getList(0)
                    : tag.getList("palette", Tag.TAG_COMPOUND);
            HolderGetter<Block> blocks = level.holderLookup(Registries.BLOCK);
            BlockState[] palette = new BlockState[paletteTag.size()];
            for (int k = 0; k < palette.length; k++) palette[k] = NbtUtils.readBlockState(blocks, paletteTag.getCompound(k));

            pasteLevel = level;
            pasteOrigin = origin;
            pasteSize = size;
            pasteFile = file;
            pastePalette = palette;
            pasteIndex = 0;
            hold(level, origin, size);
            ArenaZone.write(level, origin, size);
            CobblemonManhunt.LOGGER.info("Arène {} : collage de {} blocs en {} ({}×{}×{})", path,
                    pasteFile.size(), origin.toShortString(), size.getX(), size.getY(), size.getZ());
            return true;
        } catch (Exception e) {
            CobblemonManhunt.LOGGER.error("Impossible de coller l'arène {}", path, e);
            pasteIndex = -1;
            return false;
        }
    }

    public static boolean pasting() {
        return pasteIndex >= 0;
    }

    public static void tickPaste(MinecraftServer server) {
        tickHold(server);
        if (pasteIndex < 0) return;
        if (pasteIndex == 0 && !chunksLoaded()) return; // ils se préparent en arrière-plan
        long until = System.nanoTime() + PASTE_BUDGET_NS;
        long ticks = Math.max(1, GameManager.secondsToStadium() * 20 - LIGHTS_MARGIN_TICKS);
        int stop = (int) Math.min(pasteFile.size(), pasteIndex + Math.max(pasteFile.size() / PASTE_TICKS,
                (pasteFile.size() - pasteIndex) / ticks) + 1);
        try {
            while (pasteIndex < stop) {
                placeOne(pasteIndex++);
                if ((pasteIndex & 255) == 0 && System.nanoTime() > until) return;
            }
            if (pasteIndex >= pasteFile.size()) done();
        } catch (Exception e) {
            CobblemonManhunt.LOGGER.error("Collage de l'arène interrompu", e);
            pasteIndex = -1;
        }
    }

    /** Termine tout de suite le collage en cours (fin du chrono atteinte). */
    public static void finishNow() {
        if (pasteIndex < 0) return;
        try {
            while (pasteIndex < pasteFile.size()) placeOne(pasteIndex++);
            done();
        } catch (Exception e) {
            CobblemonManhunt.LOGGER.error("Collage de l'arène interrompu", e);
            pasteIndex = -1;
        }
    }

    private static void placeOne(int rank) {
        int index = pasteFile.order()[rank];
        short[] p = pasteFile.pos();
        BlockPos pos = pasteOrigin.offset(p[index * 3], p[index * 3 + 1], p[index * 3 + 2]);
        BlockState state = pastePalette[Short.toUnsignedInt(pasteFile.state()[index])];
        CompoundTag content = pasteFile.nbt().get(index);
        boolean hasNbt = content != null;
        if (!hasNbt && pasteLevel.getBlockState(pos) == state) return;
        // Pas de mise à jour des voisins : les formes viennent déjà de la structure.
        pasteLevel.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (hasNbt) {
            BlockEntity be = pasteLevel.getBlockEntity(pos);
            if (be != null) {
                CompoundTag nbt = content.copy();
                nbt.putInt("x", pos.getX());
                nbt.putInt("y", pos.getY());
                nbt.putInt("z", pos.getZ());
                be.loadWithComponents(nbt, pasteLevel.registryAccess());
                be.setChanged();
            }
        }
    }

    private static void done() {
        ServerLevel level = pasteLevel;
        BlockPos origin = pasteOrigin;
        Vec3i size = pasteSize;
        CompoundTag tag = pasteFile.header();
        pasteIndex = -1;
        pasteFile = null;
        pastePalette = null;
        if (ManhuntConfig.get().game.arenaLights) addLights(level, origin, size);
        Vec3 spawn;
        if (tag.contains("CobblemonGambleSpawnX")) {
            spawn = new Vec3(origin.getX() + tag.getDouble("CobblemonGambleSpawnX"),
                    origin.getY() + tag.getDouble("CobblemonGambleSpawnY"),
                    origin.getZ() + tag.getDouble("CobblemonGambleSpawnZ"));
        } else {
            // Par défaut : au centre, sur le bloc le plus haut de la zone.
            int cx = origin.getX() + size.getX() / 2, cz = origin.getZ() + size.getZ() / 2;
            int top = origin.getY() + size.getY();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(cx, top, cz);
            while (pos.getY() > origin.getY() && level.getBlockState(pos.below()).isAir()) pos.move(0, -1, 0);
            spawn = new Vec3(cx + 0.5, pos.getY(), cz + 0.5);
        }
        preparedLevel = level;
        preparedSpawn = spawn;
        CobblemonManhunt.LOGGER.info("Arène collée en {}", origin.toShortString());
    }

    /** Lumières encore à poser, réparties sur plusieurs ticks pour ne pas figer le serveur. */
    private static final java.util.ArrayDeque<BlockPos> pendingLights = new java.util.ArrayDeque<>();
    private static ServerLevel lightLevel;
    private static final int LIGHTS_PER_TICK = 80;

    /**
     * Blocs de lumière invisibles (niveau 11) en grille dans l'air du stade : il est éclairé
     * comme en plein jour, même couvert ou la nuit, sans rien de visible à l'écran.
     * Les poser tous d'un coup figeait le serveur ~20 s (calcul de la lumière) : on les met en file
     * et {@link #tickLights} en pose quelques dizaines par tick (~10 s au total).
     */
    private static void addLights(ServerLevel level, BlockPos origin, Vec3i size) {
        pendingLights.clear();
        lightLevel = level;
        int step = 7;
        for (int dy = 2; dy < size.getY(); dy += 5)
            for (int dx = step / 2; dx < size.getX(); dx += step)
                for (int dz = step / 2; dz < size.getZ(); dz += step)
                    pendingLights.add(origin.offset(dx, dy, dz));
        CobblemonManhunt.LOGGER.info("Arène : {} lumières à poser", pendingLights.size());
    }

    public static void tickLights(MinecraftServer server) {
        if (pendingLights.isEmpty() || lightLevel == null) return;
        // Niveau 11 et pas 15 : au-dessus de 11, la lumière fait fondre la glace (plafond du stade).
        var light = Blocks.LIGHT.defaultBlockState().setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 11);
        for (int n = 0; n < LIGHTS_PER_TICK && !pendingLights.isEmpty(); n++) {
            BlockPos pos = pendingLights.poll();
            if (lightLevel.getBlockState(pos).isAir()) lightLevel.setBlock(pos, light, Block.UPDATE_CLIENTS);
        }
        if (pendingLights.isEmpty()) lightLevel = null;
    }

    public static ServerLevel preparedLevel() {
        return preparedLevel;
    }

    public static Vec3 preparedSpawn() {
        return preparedSpawn;
    }

    public static void reset() {
        preparedLevel = null;
        preparedSpawn = null;
    }

    /** Zone trop grande pour être enregistrée (message traduit par la commande). */
    public static final class TooBigException extends Exception {
        public final long volume;

        TooBigException(long volume) {
            super("too big: " + volume);
            this.volume = volume;
        }
    }
}
