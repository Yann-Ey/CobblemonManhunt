package io.github.yanney.cobblemonmanhunt.network;

import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Client → serveur : enregistre les réglages du menu ({@code keys} / {@code values}), puis lance la partie,
 * l'arrête ou ne fait rien de plus selon {@code action}.
 */
public record StartGamePayload(int action, List<String> keys, List<Integer> values) implements CustomPacketPayload {
    public static final int SAVE = 0;
    public static final int START = 1;
    public static final int STOP = 2;

    private static final StreamCodec<RegistryFriendlyByteBuf, List<String>> STRINGS =
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).cast();
    private static final StreamCodec<RegistryFriendlyByteBuf, List<Integer>> INTS =
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()).cast();

    public static final Type<StartGamePayload> TYPE = new Type<>(CobblemonManhunt.id("start_game"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StartGamePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StartGamePayload::action,
            STRINGS, StartGamePayload::keys,
            INTS, StartGamePayload::values,
            StartGamePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
