package io.github.yanney.cobblemonmanhunt.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Un objet ramassé est sur le disque en moins de 30 s, sans attendre l'enregistrement de Minecraft (5 min). */
public class PlayerSavesGameTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE, batch = "sauvegarde", timeoutTicks = 800)
    public void itemsAreSavedEveryThirtySeconds(GameTestHelper helper) throws IOException {
        MinecraftServer server = helper.getLevel().getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "Sauvegarde");
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
        player.setInvulnerable(true);
        player.getInventory().setItem(20, new ItemStack(Items.NETHER_STAR, 37));
        String objective = "test" + (System.nanoTime() % 1_000_000);
        server.getScoreboard().addObjective(objective, ObjectiveCriteria.DUMMY, Component.literal(objective),
                ObjectiveCriteria.RenderType.INTEGER, false, null);

        Path world = server.getWorldPath(LevelResource.ROOT);
        Path level = world.resolve("level.dat");
        long before = Files.exists(level) ? Files.getLastModifiedTime(level).toMillis() : 0;
        helper.runAfterDelay(620, () -> {
            String saved = read(world.resolve("playerdata").resolve(player.getStringUUID() + ".dat"));
            helper.assertTrue(saved.contains("nether_star"), "l'objet ramassé doit être enregistré");
            helper.assertTrue(read(world.resolve("data").resolve("scoreboard.dat")).contains(objective), "la progression aussi");
            helper.assertTrue(level.toFile().lastModified() > before, "level.dat (inventaire de l'hôte en solo) aussi");
            server.getScoreboard().removeObjective(server.getScoreboard().getObjective(objective));
            server.getPlayerList().remove(player);
            helper.succeed();
        });
    }

    private static String read(Path file) {
        try {
            return Files.exists(file) ? NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).toString() : "";
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
