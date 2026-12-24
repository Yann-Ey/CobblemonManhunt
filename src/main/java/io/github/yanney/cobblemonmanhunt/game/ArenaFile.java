package io.github.yanney.cobblemonmanhunt.game;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
 * @param order  numéros des blocs dans l'ordre de pose, chunk par chunk
 */
record ArenaFile(CompoundTag header, short[] pos, short[] state, Map<Integer, CompoundTag> nbt, int[] order) {

    int size() {
        return state.length;
    }

    /** Le stade sera centré sur centerX, centerZ. */
    static ArenaFile read(Path path, int centerX, int centerZ) throws IOException {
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
            return new ArenaFile(header, pos, state, nbt, byChunk(pos, header.getList("size", Tag.TAG_INT), centerX, centerZ));
        }
    }

    /**
     * Le fichier range les blocs couche par couche. Posée d'un trait, la première couche fait de l'ombre sur tout
     * le terrain : le jeu de chaque joueur proche recalcule cette lumière d'un coup et l'image se fige. Chunk par
     * chunk, ce calcul est réparti sur toute la pose.
     */
    private static int[] byChunk(short[] pos, ListTag size, int centerX, int centerZ) {
        int shiftX = Math.floorMod(centerX - size.getInt(0) / 2, 16), shiftZ = Math.floorMod(centerZ - size.getInt(2) / 2, 16);
        int rows = (size.getInt(2) + shiftZ >> 4) + 1, chunks = ((size.getInt(0) + shiftX >> 4) + 1) * rows;
        int count = pos.length / 3;
        int[] next = new int[chunks + 1];
        for (int i = 0; i < count; i++) next[chunk(pos, i, shiftX, shiftZ, rows) + 1]++;
        for (int c = 0; c < chunks; c++) next[c + 1] += next[c];
        int[] order = new int[count];
        for (int i = 0; i < count; i++) order[next[chunk(pos, i, shiftX, shiftZ, rows)]++] = i;
        return order;
    }

    private static int chunk(short[] pos, int i, int shiftX, int shiftZ, int rows) {
        return (pos[i * 3] + shiftX >> 4) * rows + (pos[i * 3 + 2] + shiftZ >> 4);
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
