package io.github.yanney.cobblemonmanhunt.network;

import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Serveur → client : petite notification à droite, une image et deux ou trois mots.
 *
 * @param icon   {@link #SPARKLE}, {@link #BALL}, {@link #STAR} ou {@link #FACE} (tête de {@code player})
 * @param player nom du joueur dont on montre la tête, vide sinon
 */
public record NoticePayload(int icon, String player, Component text) implements CustomPacketPayload {
    public static final int SPARKLE = 0, BALL = 1, STAR = 2, FACE = 3;
    public static final Type<NoticePayload> TYPE = new Type<>(CobblemonManhunt.id("notice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NoticePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, NoticePayload::icon,
            ByteBufCodecs.STRING_UTF8, NoticePayload::player,
            ComponentSerialization.STREAM_CODEC, NoticePayload::text,
            NoticePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
