package dev.debrisbot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Finds every ancient debris block in the loaded chunks around you (2 times a second).
 * Shared by the miner (what to go after) and the ESP renderer (what to draw).
 */
final class DebrisTracker {
    private DebrisTracker() {}

    private static final int RADIUS_CHUNKS = 8;   // 128 blocks
    private static final int MAX_RESULTS = 256;

    private static volatile List<BlockPos> found = List.of();
    private static int cooldown = 0;

    static List<BlockPos> positions() {
        return found;
    }

    static void clear() {
        found = List.of();
        cooldown = 0;
    }

    static BlockPos nearest(LocalPlayer p, Set<BlockPos> ignored) {
        BlockPos origin = p.blockPosition();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos b : found) {
            if (ignored.contains(b)) continue;
            double d = origin.distSqr(b);
            if (d < bestD) {
                bestD = d;
                best = b;
            }
        }
        return best;
    }

    static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        LocalPlayer p = mc.player;
        if (level == null || p == null) {
            clear();
            return;
        }
        if (--cooldown > 0) return;
        cooldown = 10;

        BlockPos pp = p.blockPosition();
        int pcx = pp.getX() >> 4;
        int pcz = pp.getZ() >> 4;
        List<BlockPos> out = new ArrayList<>();

        for (int cx = pcx - RADIUS_CHUNKS; cx <= pcx + RADIUS_CHUNKS; cx++) {
            for (int cz = pcz - RADIUS_CHUNKS; cz <= pcz + RADIUS_CHUNKS; cz++) {
                ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection s = sections[i];
                    if (s == null || s.hasOnlyAir() || !s.maybeHas(st -> st.is(Blocks.ANCIENT_DEBRIS))) continue;
                    int baseY = chunk.getMinY() + i * 16;
                    for (int x = 0; x < 16; x++) {
                        for (int y = 0; y < 16; y++) {
                            for (int z = 0; z < 16; z++) {
                                if (s.getBlockState(x, y, z).is(Blocks.ANCIENT_DEBRIS)) {
                                    out.add(new BlockPos((cx << 4) + x, baseY + y, (cz << 4) + z));
                                }
                            }
                        }
                    }
                }
            }
        }

        if (out.size() > MAX_RESULTS) {
            out.sort(Comparator.comparingDouble(b -> pp.distSqr(b)));
            out = new ArrayList<>(out.subList(0, MAX_RESULTS));
        }
        found = out;
    }
}
