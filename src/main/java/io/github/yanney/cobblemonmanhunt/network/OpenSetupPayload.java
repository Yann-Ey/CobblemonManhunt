package io.github.yanney.cobblemonmanhunt.network;

import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** Serveur → client : ouvre le menu de début de partie, avec tous les réglages et les joueurs connectés. */
public record OpenSetupPayload(List<SetupOption> options, List<String> players, boolean running, int secondsLeft)
        implements CustomPacketPayload {
    private static final StreamCodec<RegistryFriendlyByteBuf, List<String>> STRINGS =
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).cast();

    public static final Type<OpenSetupPayload> TYPE = new Type<>(CobblemonManhunt.id("open_setup"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenSetupPayload> CODEC = StreamCodec.composite(
            SetupOption.CODEC.apply(ByteBufCodecs.list()), OpenSetupPayload::options,
            STRINGS, OpenSetupPayload::players,
            ByteBufCodecs.BOOL, OpenSetupPayload::running,
            ByteBufCodecs.VAR_INT, OpenSetupPayload::secondsLeft,
            OpenSetupPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
