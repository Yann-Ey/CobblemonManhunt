package io.github.yanney.cobblemonmanhunt.game;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Titres, messages et sons envoyés aux joueurs. */
public final class Say {
    private Say() {}

    public static Component t(String key, Object... args) {
        return Component.translatable(key.replaceFirst("\\.", ".cobblemonmanhunt."), args);
    }

    public static void title(ServerPlayer p, Component title, Component subtitle) {
        title(p, title, subtitle, 10, 50, 15);
    }

    public static void title(ServerPlayer p, Component title, Component subtitle, int in, int stay, int out) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
        p.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        p.connection.send(new ClientboundSetTitleTextPacket(title));
    }

    public static void titleAll(MinecraftServer server, Component title, Component subtitle) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) title(p, title, subtitle);
    }

    public static void chat(MinecraftServer server, Component message) {
        server.getPlayerList().broadcastSystemMessage(message, false);
    }

    public static void sound(ServerPlayer p, SoundEvent sound, float pitch) {
        p.playNotifySound(sound, SoundSource.MASTER, 1f, pitch);
    }

    public static void soundAll(MinecraftServer server, SoundEvent sound, float pitch) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sound(p, sound, pitch);
    }

    public static void soundAll(MinecraftServer server, Holder<SoundEvent> sound, float pitch) {
        soundAll(server, sound.value(), pitch);
    }
}
