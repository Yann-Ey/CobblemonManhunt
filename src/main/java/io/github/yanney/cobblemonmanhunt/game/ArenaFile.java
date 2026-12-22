package io.github.yanney.cobblemonmanhunt.game;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagTypes;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Stade lu bloc par bloc et rangé dans des tableaux. La lecture ordinaire crée plusieurs objets par bloc :
 * pour ~4,5 millions de blocs, elle demande plus d'un Go de mémoire juste avant la finale.
 *
 * @param header tout le fichier sauf la liste des blocs (taille, palette, point d'apparition)
 * @param pos    trois valeurs par bloc : x, y, z
 * @param state  numéro de chaque bloc dans la palette
 * @param nbt    contenu des blocs qui en ont un (coffre, panneau…), par numéro de bloc
 */
record ArenaFile(CompoundTag header, short[] pos, short[] state, Map<Integer, CompoundTag> nbt) {

    int size() {
        return state.length;
    }

    static ArenaFile read(Path path) throws IOException {
        NbtAccounter free = NbtAccounter.unlimitedHeap();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new GZIPInputStream(Files.newInputStream(path), 1 << 16), 1 << 16))) {
            if (in.readByte() != Tag.TAG_COMPOUND) throw new IOException("pas une structure : " + path);
            in.readUTF();
            CompoundTag header = new CompoundTag();
            Map<Integer, CompoundTag> nbt = new HashMap<>();
            short[] pos = new short[0], state = new short[0];
            for (byte type; (type = in.readByte()) != Tag.TAG_END; ) {
                String key = in.readUTF();
                if (type != Tag.TAG_LIST || !key.equals("blocks")) {
                    header.put(key, TagTypes.getType(type).load(in, free));
                    continue;
                }
                byte elements = in.readByte();
                int count = in.readInt();
                if (count > 0 && elements != Tag.TAG_COMPOUND) throw new IOException("liste de blocs illisible : " + path);
                pos = new short[count * 3];
                state = new short[count];
                for (int i = 0; i < count; i++) readBlock(in, free, i, pos, state, nbt);
            }
            return new ArenaFile(header, pos, state, nbt);
        }
    }

    private static void readBlock(DataInputStream in, NbtAccounter free, int i, short[] pos, short[] state,
                                  Map<Integer, CompoundTag> nbt) throws IOException {
        for (byte type; (type = in.readByte()) != Tag.TAG_END; ) {
            switch (in.readUTF()) {
                case "pos" -> {
                    if (in.readByte() != Tag.TAG_INT || in.readInt() != 3) throw new IOException("position illisible, bloc " + i);
                    for (int k = 0; k < 3; k++) pos[i * 3 + k] = (short) in.readInt();
                }
                case "state" -> state[i] = (short) in.readInt();
                case "nbt" -> nbt.put(i, (CompoundTag) TagTypes.getType(type).load(in, free));
                default -> TagTypes.getType(type).load(in, free);
            }
        }
    }
}
