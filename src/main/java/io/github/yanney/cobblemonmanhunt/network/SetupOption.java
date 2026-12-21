package io.github.yanney.cobblemonmanhunt.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Un réglage du menu de début de partie. Les valeurs sont des entiers (les pourcentages en %, les durées
 * dans l'unité affichée) ; {@code kind} dit comment l'afficher (voir les constantes).
 */
public record SetupOption(String key, String category, String icon, int kind, int value, int min, int max, int step) {
    public static final int BOOL = 0;
    public static final int MINUTES = 1;
    public static final int PERCENT = 2;
    public static final int SECONDS = 3;
    public static final int ONE_IN = 4;
    public static final int NUMBER = 5;
    /** La valeur est la place du joueur dans la liste envoyée avec le menu. */
    public static final int PLAYER = 6;

    public static final StreamCodec<RegistryFriendlyByteBuf, SetupOption> CODEC = new StreamCodec<>() {
        @Override
        public SetupOption decode(RegistryFriendlyByteBuf buf) {
            return new SetupOption(ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
                    ByteBufCodecs.STRING_UTF8.decode(buf), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt());
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, SetupOption o) {
            ByteBufCodecs.STRING_UTF8.encode(buf, o.key());
            ByteBufCodecs.STRING_UTF8.encode(buf, o.category());
            ByteBufCodecs.STRING_UTF8.encode(buf, o.icon());
            buf.writeVarInt(o.kind());
            buf.writeVarInt(o.value());
            buf.writeVarInt(o.min());
            buf.writeVarInt(o.max());
            buf.writeVarInt(o.step());
        }
    };

    public SetupOption withValue(int v) {
        return new SetupOption(key, category, icon, kind, Math.max(min, Math.min(max, v)), min, max, step);
    }
}
