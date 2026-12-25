package io.github.yanney.cobblemonmanhunt.game;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Place du stade dans ce monde (cobblemonmanhunt/stade.json). Minecraft fait apparaître un joueur sans lit sur le
 * bloc le plus haut du point de départ : une fois le stade collé au-dessus, c'est son toit. Ce joueur est
 * redescendu sur le terrain, sous le stade.
 */
public record ArenaZone(String dimension, BlockPos min, Vec3i size) {
    /** Distance de recherche d'un sol autour du point d'apparition. */
    private static final int SEARCH_RADIUS = 16;
    /** Le stade du monde ouvert, gardé en mémoire : consulté à chaque apparition de créature. */
    private static ArenaZone current;

    /** Au lancement du monde. */
    public static void load(MinecraftServer server) {
        current = read(server);
    }

    /** Aucune créature ni Pokémon sauvage n'apparaît dans le stade : ils gêneraient la finale. */
    public static boolean noSpawn(ServerLevel level, BlockPos at) {
        return current != null && current.contains(level, at);
    }

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(CobblemonManhunt.MOD_ID).resolve("stade.json");
    }

    static void write(ServerLevel level, BlockPos min, Vec3i size) {
        JsonObject o = new JsonObject();
        o.addProperty("dimension", level.dimension().location().toString());
        o.addProperty("x", min.getX());
        o.addProperty("y", min.getY());
        o.addProperty("z", min.getZ());
        o.addProperty("sizeX", size.getX());
        o.addProperty("sizeY", size.getY());
        o.addProperty("sizeZ", size.getZ());
        current = new ArenaZone(level.dimension().location().toString(), min, size);
        Path file = file(level.getServer());
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, o.toString());
        } catch (IOException e) {
            CobblemonManhunt.LOGGER.warn("Place du stade non enregistrée", e);
        }
    }

    /** null si aucun stade n'a été collé dans ce monde, ou si le fichier est illisible. */
    private static ArenaZone read(MinecraftServer server) {
        Path file = file(server);
        if (!Files.isRegularFile(file)) return null;
        try {
            JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            return new ArenaZone(o.get("dimension").getAsString(),
                    new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()),
                    new Vec3i(o.get("sizeX").getAsInt(), o.get("sizeY").getAsInt(), o.get("sizeZ").getAsInt()));
        } catch (IOException | RuntimeException e) {
            CobblemonManhunt.LOGGER.warn("Place du stade illisible : {}", file, e);
            return null;
        }
    }

    /** Réapparition après une mort : un lit ou une ancre garde la priorité. */
    static void afterRespawn(ServerPlayer player) {
        if (player.getRespawnPosition() == null) moveBelow(player);
    }

    /** Arrivée dans le monde : seulement un joueur jamais venu, les autres reviennent là où ils étaient. */
    static void afterJoin(ServerPlayer player) {
        Path data = player.server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getStringUUID() + ".dat");
        if (!Files.exists(data)) moveBelow(player);
    }

    private static void moveBelow(ServerPlayer player) {
        Vec3 ground = groundUnder(player.serverLevel(), player.blockPosition());
        if (ground == null) return;
        // Pendant une réapparition, la connexion tient encore l'ancien joueur : teleportTo ne déplacerait que lui.
        player.moveTo(ground.x, ground.y, ground.z, player.getYRot(), player.getXRot());
        player.connection.teleport(ground.x, ground.y, ground.z, player.getYRot(), player.getXRot());
        player.fallDistance = 0;
    }

    /** Le sol sous le stade si ce point est dans le stade ou sur son toit ; null sinon, ou s'il n'y a pas de sol sec. */
    public static Vec3 groundUnder(ServerLevel level, BlockPos at) {
        ArenaZone zone = read(level.getServer());
        return zone == null || !zone.contains(level, at) ? null : zone.groundNear(level, at);
    }

    private boolean contains(ServerLevel level, BlockPos at) {
        ResourceLocation id = ResourceLocation.tryParse(dimension);
        if (id == null || level.dimension() != ResourceKey.create(Registries.DIMENSION, id)) return false;
        return at.getY() >= min.getY()
                && at.getX() >= min.getX() && at.getX() < min.getX() + size.getX()
                && at.getZ() >= min.getZ() && at.getZ() < min.getZ() + size.getZ();
    }

    /** Le sol sec le plus proche sous le stade, null s'il n'y en a pas (océan, vide, stade posé au sol). */
    private Vec3 groundNear(ServerLevel level, BlockPos center) {
        for (int radius = 0; radius <= SEARCH_RADIUS; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    Vec3 ground = groundIn(level, center.getX() + dx, center.getZ() + dz);
                    if (ground != null) return ground;
                }
            }
        }
        return null;
    }

    private Vec3 groundIn(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, min.getY() - 1, z);
        int free = 0;
        for (; pos.getY() >= level.getMinBuildHeight(); pos.move(0, -1, 0)) {
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) return null;
            if (state.getCollisionShape(level, pos).isEmpty()) {
                free++;
                continue;
            }
            boolean standable = free >= 2 && state.isCollisionShapeFullBlock(level, pos);
            return standable ? new Vec3(x + 0.5, pos.getY() + 1, z + 0.5) : null;
        }
        return null;
    }
}
