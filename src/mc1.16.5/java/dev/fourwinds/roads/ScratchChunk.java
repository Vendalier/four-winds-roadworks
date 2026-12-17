package dev.fourwinds.roads;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;

/** The undecorated ground of one chunk, filled from the generator's noise into a chunk nobody else sees. */
final class ScratchChunk {
    private ScratchChunk() {}

    /**
     * The highest block of every column, and the highest block that stops movement (the bed under water).
     * Columns are indexed {@code x|z<<4}. False when the generator is not noise based. A world of 1.16.5 starts at
     * height 0, so {@code from} is not needed.
     */
    static boolean heights(ServerLevel level,int cx,int cz,int from,int[] top,int[] bed) {
        var chunk=new ProtoChunk(new ChunkPos(cx,cz),UpgradeData.EMPTY);
        if (!RoadVersion.fillNoise(level,chunk)) return false;
        for (int i=0;i<256;i++) {
            top[i]=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,i&15,i>>4);
            bed[i]=chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,i&15,i>>4);
        }
        return true;
    }
}
