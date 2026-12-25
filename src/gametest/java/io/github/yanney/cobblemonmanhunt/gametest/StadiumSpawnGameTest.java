package io.github.yanney.cobblemonmanhunt.gametest;

import com.mojang.authlib.GameProfile;
import io.github.yanney.cobblemonmanhunt.game.ArenaZone;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/** Apparition des joueurs quand le stade est collé au-dessus du point de départ. */
public class StadiumSpawnGameTest implements FabricGameTest {
    /** Le stade est collé au-dessus du point de départ : personne n'apparaît sur son toit. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "toit", timeoutTicks = 200)
    public void nobodySpawnsOnTheStadiumRoof(GameTestHelper helper) throws IOException {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos corner = helper.absolutePos(new BlockPos(0, 0, 0)), oldSpawn = level.getSharedSpawnPos();
        float oldAngle = level.getSharedSpawnAngle();
        int radius = level.getGameRules().getInt(GameRules.RULE_SPAWN_RADIUS);
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                level.setBlockAndUpdate(corner.offset(x, 0, z), Blocks.STONE.defaultBlockState());
                // Le plafond de barrières de la structure de test servirait de sol.
                for (int y = 1; y < 30; y++) level.setBlockAndUpdate(corner.offset(x, y, z), Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(corner.offset(x, 30, z), Blocks.STONE.defaultBlockState());
            }
        }
        level.setDefaultSpawnPos(corner.offset(4, 1, 4), 0);
        level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(0, server);
        Path zone = server.getWorldPath(LevelResource.ROOT).resolve("cobblemonmanhunt").resolve("stade.json");
        double roof = corner.getY() + 31, ground = corner.getY() + 1;
        try {
            Files.deleteIfExists(zone);
            ServerPlayer before = connect(helper, "SansStade");
            helper.assertTrue(before.getY() == roof, "Minecraft choisit le bloc le plus haut : " + before.getY());

            Files.createDirectories(zone.getParent());
            Files.writeString(zone, "{\"dimension\":\"minecraft:overworld\",\"x\":" + corner.getX() + ",\"y\":" + (corner.getY() + 20)
                    + ",\"z\":" + corner.getZ() + ",\"sizeX\":8,\"sizeY\":11,\"sizeZ\":8}");
            ServerPlayer first = connect(helper, "Nouveau");
            helper.assertTrue(first.getY() == ground, "première arrivée sous le stade : " + first.getY());

            UUID id = before.getUUID();
            before.setInvulnerable(false);
            before.kill();
            before.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
            ServerPlayer back = server.getPlayerList().getPlayer(id);
            helper.assertTrue(back.isAlive() && back.getY() == ground, "réapparition sous le stade : " + back.getY());
            Vec3 under = ArenaZone.groundUnder(level, corner.offset(4, 31, 4));
            helper.assertTrue(under != null && under.y == ground, "un légendaire va sous le stade, pas sur son toit : " + under);
            helper.assertTrue(ArenaZone.groundUnder(level, corner.offset(20, 31, 4)) == null, "à côté du stade, rien ne change");
            ArenaZone.load(server);
            helper.assertTrue(ArenaZone.noSpawn(level, corner.offset(4, 25, 4)), "rien n'apparaît dans le stade");
            helper.assertFalse(ArenaZone.noSpawn(level, corner.offset(4, 1, 4)), "sous le stade, les apparitions continuent");
            for (ServerPlayer p : List.of(first, back)) server.getPlayerList().remove(p);
        } finally {
            Files.deleteIfExists(zone);
            ArenaZone.load(server);
            level.setDefaultSpawnPos(oldSpawn, oldAngle);
            level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(radius, server);
        }
        helper.succeed();
    }

    /** Un joueur jamais venu entre dans le monde, au point de départ. */
    private static ServerPlayer connect(GameTestHelper helper, String name) {
        MinecraftServer server = helper.getLevel().getServer();
        // Le serveur de test ne simule que le chunk du joueur : un Pokémon envoyé juste à côté y resterait figé, et le combat avec lui.
        server.getPlayerList().setViewDistance(5);
        server.getPlayerList().setSimulationDistance(5);
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
        return player;
    }
}
