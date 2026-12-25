package io.github.yanney.cobblemonmanhunt.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Un objet ramassé est sur le disque en moins de 30 s, sans attendre l'enregistrement de Minecraft (5 min). */
public class PlayerSavesGameTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE, batch = "sauvegarde", timeoutTicks = 1500)
    public void itemsAreSavedEveryThirtySeconds(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "Sauvegarde");
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
        player.setInvulnerable(true);
        player.getInventory().setItem(20, new ItemStack(Items.NETHER_STAR, 37));

        Path world = server.getWorldPath(LevelResource.ROOT);
        Path file = world.resolve("playerdata").resolve(player.getStringUUID() + ".dat");
        helper.succeedWhen(() -> {
            helper.assertTrue(read(file).contains("nether_star"), "l'objet ramassé doit être enregistré");
            server.getPlayerList().remove(player);
        });
    }

    /** Vide si le fichier manque ou est en train d'être remplacé. */
    private static String read(Path file) {
        try {
            return Files.exists(file) ? NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).toString() : "";
        } catch (IOException e) {
            return "";
        }
    }
}
