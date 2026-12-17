package dev.fourwinds.roads;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * What Minecraft 1.16.5 does differently from every later version: blocks it lacks and calls it spells another way.
 * Here each is the game's own, as it is from 1.18.2 on. The 1.16.5 projects leave this file out and take the class of
 * the same name in {@code src/mc1.16.5}, which answers each for that version.
 */
final class RoadCompat {
    private RoadCompat() {}

    // ---- blocks ---------------------------------------------------------------------------------------------

    static final Block DIRT_PATH = Blocks.DIRT_PATH, ROOTED_DIRT = Blocks.ROOTED_DIRT, MOSS_BLOCK = Blocks.MOSS_BLOCK,
            MOSS_CARPET = Blocks.MOSS_CARPET, TUFF = Blocks.TUFF, COBBLED_DEEPSLATE = Blocks.COBBLED_DEEPSLATE,
            COBBLED_DEEPSLATE_SLAB = Blocks.COBBLED_DEEPSLATE_SLAB, COBBLED_DEEPSLATE_STAIRS = Blocks.COBBLED_DEEPSLATE_STAIRS,
            POLISHED_DEEPSLATE = Blocks.POLISHED_DEEPSLATE;

    /** A cauldron full of water. */
    static BlockState fullCauldron() { return Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3); }

    /** A lantern hanging from the block above it. */
    static BlockState hangingLantern() { return Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true); }

    /** A cluster of lit candles. */
    static BlockState candles(int count) {
        return Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, count).setValue(BlockStateProperties.LIT, true);
    }

    static boolean hasBlockEntity(BlockState state) { return state.hasBlockEntity(); }
    static BlockState withPropertiesOf(Block block, BlockState template) { return block.withPropertiesOf(template); }
    static BlockEntity newBlockEntity(BlockState state, BlockPos pos) { return ((EntityBlock) state.getBlock()).newBlockEntity(pos, state); }

    // ---- positions ------------------------------------------------------------------------------------------

    /** Moves the position to this height and returns it. */
    static BlockPos.MutableBlockPos atY(BlockPos.MutableBlockPos pos, int y) { return pos.setY(y); }
    static BlockPos atY(BlockPos pos, int y) { return pos.atY(y); }
    /** The chunk being decorated. */
    static ChunkPos center(WorldGenRegion region) { return region.getCenter(); }
    static int midX(ChunkPos pos) { return pos.getMiddleBlockX(); }
    static int midZ(ChunkPos pos) { return pos.getMiddleBlockZ(); }
    static int blockX(ChunkPos pos, int offset) { return pos.getBlockX(offset); }
    static int blockZ(ChunkPos pos, int offset) { return pos.getBlockZ(offset); }

    // ---- structures -----------------------------------------------------------------------------------------

    static int minX(BoundingBox box) { return box.minX(); }
    static int minY(BoundingBox box) { return box.minY(); }
    static int minZ(BoundingBox box) { return box.minZ(); }
    static int maxX(BoundingBox box) { return box.maxX(); }
    static int maxY(BoundingBox box) { return box.maxY(); }
    static int maxZ(BoundingBox box) { return box.maxZ(); }
    static BoundingBox box(StructurePiece piece) { return piece.getBoundingBox(); }
    /** The box round every piece of a structure that has pieces. */
    static BoundingBox bounds(StructureStart start) {
        return BoundingBox.encapsulatingBoxes(start.getPieces().stream().map(p -> p.getBoundingBox()).toList()).orElseThrow();
    }
    /** A village street: a piece that follows the ground instead of standing on it. */
    static boolean street(StructurePiece piece) {
        return piece instanceof PoolElementStructurePiece pool
                && pool.getElement().getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING;
    }
    /** How far apart, in chunks, a placement spreads its structures; 0 for a placement that is not a spread grid. */
    static int spacing(Object placement) { return placement instanceof RandomSpreadStructurePlacement spread ? spread.spacing() : 0; }
    /** The chunk of a spread placement's grid cell where a structure may start. */
    static ChunkPos potential(Object placement, long seed, int x, int z) {
        return VillageAccess.potential((RandomSpreadStructurePlacement) placement, seed, x, z);
    }

    // ---- biomes ---------------------------------------------------------------------------------------------

    static Holder<Biome> biome(BiomeManager biomes, BlockPos pos) { return biomes.getBiome(pos); }
    static Holder<Biome> noiseBiome(WorldGenRegion level, int x, int y, int z) { return level.getNoiseBiome(x, y, z); }
    /** The region's biomes, with the generator's own answer beyond the chunks next to the one being decorated. */
    static BiomeManager shoreBiomes(WorldGenRegion level, ChunkPos chunk, ServerChunkCache source) {
        return level.getBiomeManager().withDifferentSource((x, y, z) -> {
            if (Math.abs((x >> 2) - RoadGame.chunkX(chunk)) <= 1 && Math.abs((z >> 2) - RoadGame.chunkZ(chunk)) <= 1) return level.getNoiseBiome(x, y, z);
            return RoadGame.biome(source, x, y, z);
        });
    }

    // ---- players and items ----------------------------------------------------------------------------------

    static boolean is(ItemStack stack, TagKey<Item> tag) { return stack.is(tag); }
    static boolean removed(ServerPlayer player) { return player.isRemoved(); }
    static float yaw(ServerPlayer player) { return player.getYRot(); }
    static boolean flying(Player player) { return player.getAbilities().flying; }
    static float walkingSpeed(Player player) { return player.getAbilities().getWalkingSpeed(); }
    static boolean scoping(Player player) { return player.isScoping(); }
    /** Puts the stack in the player's inventory; false when it does not all fit. */
    static boolean give(ServerPlayer player, ItemStack stack) { return player.getInventory().add(stack); }
}
