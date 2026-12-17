package dev.fourwinds.roads;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;

public final class RoadGame {
    static final Block EARTH_SLAB = Blocks.BRICK_SLAB;
    static final Block EARTH_STAIRS = Blocks.BRICK_STAIRS;
    private static volatile Registry<Biome> biomes;

    static ResourceLocation id(String namespace, String path) { return new ResourceLocation(namespace, path); }
    /** Called when the server opens its first world, before any biome is asked for. */
    static void attach(net.minecraft.server.MinecraftServer server) {
        biomes = server.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY);
        Tags116.attach(server);
    }
    /** A biome of the running server with its name; see {@link Holder}. */
    static Holder<Biome> holder(Biome biome) { return Tags116.biome(biome, biomes); }
    static Holder<Biome> biome(ServerChunkCache chunks, int x, int y, int z) {
        return holder(chunks.getGenerator().getBiomeSource().getNoiseBiome(x, y, z));
    }
    /** Where the world generator looks for the spawn point, worked out from the seed alone. */
    /** Moves the world spawn, before the spawn area is made. */
    static void setSpawn(ServerLevel level, BlockPos pos) { level.setDefaultSpawnPos(pos, 0.0F); }

    static BlockPos spawnTarget(ServerLevel level) {
        var found = level.getChunkSource().getGenerator().getBiomeSource().findBiomeHorizontal(0, level.getSeaLevel(), 0, 256,
                biome -> biome.getMobSettings().playerSpawnFriendly(), new Random(level.getSeed()));
        return found == null ? BlockPos.ZERO : found;
    }
    static int baseHeight(ServerLevel level, int x, int z, Heightmap.Types type) {
        return level.getChunkSource().getGenerator().getBaseHeight(x, z, type);
    }
    public static Random random(long seed) { return new Random(seed); }
    public static MutableComponent translated(String key, Object... args) { return new TranslatableComponent(key, args); }
    public static MutableComponent literal(String text) { return new TextComponent(text); }
    public static String translationKey(Component text) {
        return text instanceof TranslatableComponent tr ? tr.getKey() : "";
    }
    // ---- names that differ between game versions ----------------------------------------------------
    /** The namespace of the mod that registered the chunk generator's type, or "" when unknown. */
    // TerraFirmaCraft, the one generator the shared code asks about, has no release for 1.16.5.
    static String generatorNamespace(ChunkGenerator generator) { return ""; }
    /** A registry key's id. */
    static ResourceLocation keyId(ResourceKey<?> key) { return key.location(); }
    static int chunkX(ChunkPos pos) { return pos.x; }
    static int chunkZ(ChunkPos pos) { return pos.z; }
    static long chunkKey(int x, int z) { return ChunkPos.asLong(x, z); }
    static long chunkKey(ChunkPos pos) { return pos.toLong(); }
    static ChunkPos chunkAt(BlockPos pos) { return new ChunkPos(pos); }
    /** The lowest block height, and one above the highest. */
    static int minY(BlockGetter level) { return 0; }
    static int maxY(BlockGetter level) { return level.getMaxBuildHeight(); }
    static void setBlock(ChunkAccess chunk, BlockPos pos, BlockState state) {
        chunk.setBlockState(pos, state, false);
    }
    static void markUnsaved(ChunkAccess chunk) { chunk.setUnsaved(true); }
    static int intOf(CompoundTag tag, String key) { return tag.getInt(key); }
    static boolean boolOf(CompoundTag tag, String key) { return tag.getBoolean(key); }
    static String stringOf(CompoundTag tag, String key) { return tag.getString(key); }
    static int[] intsOf(CompoundTag tag, String key) { return tag.getIntArray(key); }
    static byte[] bytesOf(CompoundTag tag, String key) { return tag.getByteArray(key); }
    static CompoundTag compoundOf(CompoundTag tag, String key) { return tag.getCompound(key); }
    /** A list of compounds stored under the key, empty when there is none. */
    static ListTag compoundsOf(CompoundTag tag, String key) { return tag.getList(key, 10); }
}
