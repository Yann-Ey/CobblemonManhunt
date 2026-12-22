package io.github.yanney.cobblemonmanhunt.network;

import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → serveur : une touche du mod a été pressée. Le serveur vérifie si l'action est permise. */
public record ActionPayload(int action) implements CustomPacketPayload {
    public static final int CHALLENGE = 0, DECOY = 1, COUNTER_HUNT = 2;

    public static final Type<ActionPayload> TYPE = new Type<>(CobblemonManhunt.id("action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, ActionPayload::action, ActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
