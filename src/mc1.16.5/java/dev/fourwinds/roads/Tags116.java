package dev.fourwinds.roads;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.fourwinds.roads.mixin.ServerResourcesAccess;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.biome.Biome;

/**
 * The biome and structure tags of Minecraft 1.16.5, which has neither. They are read from the same datapack folders
 * the later versions use, {@code tags/worldgen/biome} and {@code tags/worldgen/structure}, so the mod's own lists and
 * a datapack's additions work as they do there. A list names biomes and structures as the later versions do:
 *
 * <ul>
 * <li>a vanilla or common biome tag that has no file, such as {@code #minecraft:is_jungle}, is answered from the
 * biome's category, the grouping 1.16.5 has instead of tags, so the biomes of other mods fall in place;</li>
 * <li>a biome 1.18 renamed or merged also names the biomes of 1.16.5 it was made from;</li>
 * <li>a structure tag names structure types, {@code minecraft:village}, where later versions name each variant.</li>
 * </ul>
 *
 * Names that are not in the game are passed over. The lists are read again after a datapack reload.
 */
final class Tags116 {
    private static final String BIOMES = "tags/worldgen/biome", STRUCTURES = "tags/worldgen/structure";
    private static volatile MinecraftServer server;
    private static volatile Lists lists;
    private static volatile ConcurrentHashMap<Biome,Holder<Biome>> biomes = new ConcurrentHashMap<>();

    private Tags116() {}

    /** The lists of one set of datapacks. */
    private static final class Lists {
        final ResourceManager manager;
        final ConcurrentHashMap<String,Set<ResourceLocation>> members = new ConcurrentHashMap<>();
        Lists(ResourceManager manager) { this.manager = manager; }
    }

    /** Called when the server opens its first world. */
    static void attach(MinecraftServer opened) {
        if (server == opened) return;
        server = opened;
        lists = null;
        biomes = new ConcurrentHashMap<>();
    }

    private static Lists lists() {
        var running = server;
        if (running == null) return null;
        var manager = ((ServerResourcesAccess) running).fourwinds$resources().getResourceManager();
        var known = lists;
        if (known == null || known.manager != manager) lists = known = new Lists(manager);
        return known;
    }

    /** A biome with its name, the same object each time it is asked for. */
    static Holder<Biome> biome(Biome biome, Registry<Biome> registry) {
        var known = biomes.get(biome);
        if (known != null) return known;
        var made = new Holder<>(biome, RoadApi.key(registry, biome).orElse(null));
        var raced = biomes.putIfAbsent(biome, made);
        return raced == null ? made : raced;
    }

    static boolean has(TagKey<?> tag, ResourceLocation id) { return members(tag).contains(id); }

    /** Every entry of the registry the tag names, or empty when the tag names nothing in this game. */
    static <T> Optional<List<Holder<T>>> holders(Registry<T> registry, TagKey<T> tag) {
        var found = new ArrayList<Holder<T>>();
        for (var id : members(tag)) {
            var value = registry.get(id);
            if (value != null && id.equals(registry.getKey(value))) found.add(new Holder<>(value, ResourceKey.create(registry.key(), id)));
        }
        return found.isEmpty() ? Optional.empty() : Optional.of(found);
    }

    private static Set<ResourceLocation> members(TagKey<?> tag) {
        var known = lists();
        if (known == null) return Set.of();
        String folder = tag.registry() == (Object) Registry.BIOME_REGISTRY ? BIOMES : tag.registry() == (Object) RoadApi.STRUCTURE ? STRUCTURES : null;
        if (folder == null) return Set.of();
        String name = folder + "|" + tag.location();
        var members = known.members.get(name);
        if (members != null) return members;
        // Not computeIfAbsent: reading a list reads the lists it names, which would enter the map again.
        members = Set.copyOf(read(known.manager, folder, tag.location(), new HashSet<>()));
        known.members.put(name, members);
        return members;
    }

    private static Set<ResourceLocation> read(ResourceManager manager, String folder, ResourceLocation tag, Set<ResourceLocation> walking) {
        var result = new LinkedHashSet<ResourceLocation>();
        if (!walking.add(tag)) return result;
        boolean found = false;
        try {
            for (var resource : manager.getResources(new ResourceLocation(tag.getNamespace(), folder + "/" + tag.getPath() + ".json"))) {
                try (var in = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
                    JsonObject json = new JsonParser().parse(in).getAsJsonObject();
                    if (json.has("replace") && json.get("replace").getAsBoolean()) result.clear();
                    for (JsonElement entry : json.getAsJsonArray("values")) {
                        String name = entry.isJsonObject() ? entry.getAsJsonObject().get("id").getAsString() : entry.getAsString();
                        if (name.startsWith("#")) {
                            var named = ResourceLocation.tryParse(name.substring(1));
                            if (named != null) result.addAll(read(manager, folder, named, walking));
                        } else {
                            var id = ResourceLocation.tryParse(name);
                            if (id == null) continue;
                            result.add(id);
                            if (folder.equals(BIOMES)) for (String old : FORMERLY.getOrDefault(name, List.of())) result.add(new ResourceLocation(old));
                        }
                    }
                    found = true;
                } catch (RuntimeException e) {
                    RoadLog.failed("Reading the list " + tag + " in " + folder, e);
                }
            }
        } catch (IOException none) {
            // No datapack has this list.
        }
        if (!found && folder.equals(BIOMES)) result.addAll(byCategory(tag));
        if (!found && folder.equals(STRUCTURES) && tag.getNamespace().equals("minecraft") && Registry.STRUCTURE_FEATURE.getOptional(tag).isPresent())
            result.add(tag);
        walking.remove(tag);
        return result;
    }

    // ---- biomes ---------------------------------------------------------------------------------------------

    /** What the biomes of 1.18 were on 1.16.5: the old name where it changed, and the variants 1.18 merged in. */
    private static final Map<String,List<String>> FORMERLY = Map.ofEntries(
            Map.entry("minecraft:snowy_plains", List.of("minecraft:snowy_tundra", "minecraft:snowy_mountains")),
            Map.entry("minecraft:snowy_slopes", List.of("minecraft:snowy_mountains", "minecraft:snowy_taiga_mountains")),
            Map.entry("minecraft:snowy_taiga", List.of("minecraft:snowy_taiga_hills", "minecraft:snowy_taiga_mountains")),
            Map.entry("minecraft:old_growth_pine_taiga", List.of("minecraft:giant_tree_taiga", "minecraft:giant_tree_taiga_hills")),
            Map.entry("minecraft:old_growth_spruce_taiga", List.of("minecraft:giant_spruce_taiga", "minecraft:giant_spruce_taiga_hills")),
            Map.entry("minecraft:old_growth_birch_forest", List.of("minecraft:tall_birch_forest", "minecraft:tall_birch_hills")),
            Map.entry("minecraft:windswept_hills", List.of("minecraft:mountains", "minecraft:mountain_edge")),
            Map.entry("minecraft:windswept_gravelly_hills", List.of("minecraft:gravelly_mountains", "minecraft:modified_gravelly_mountains")),
            Map.entry("minecraft:windswept_forest", List.of("minecraft:wooded_mountains")),
            Map.entry("minecraft:windswept_savanna", List.of("minecraft:shattered_savanna", "minecraft:shattered_savanna_plateau")),
            Map.entry("minecraft:savanna_plateau", List.of("minecraft:modified_savanna_plateau")),
            Map.entry("minecraft:sparse_jungle", List.of("minecraft:jungle_edge", "minecraft:modified_jungle_edge")),
            Map.entry("minecraft:jungle", List.of("minecraft:jungle_hills", "minecraft:modified_jungle")),
            Map.entry("minecraft:bamboo_jungle", List.of("minecraft:bamboo_jungle_hills")),
            Map.entry("minecraft:stony_shore", List.of("minecraft:stone_shore")),
            Map.entry("minecraft:badlands", List.of("minecraft:badlands_plateau", "minecraft:modified_badlands_plateau")),
            Map.entry("minecraft:wooded_badlands", List.of("minecraft:wooded_badlands_plateau", "minecraft:modified_wooded_badlands_plateau")),
            Map.entry("minecraft:desert", List.of("minecraft:desert_hills", "minecraft:desert_lakes")),
            Map.entry("minecraft:swamp", List.of("minecraft:swamp_hills")),
            Map.entry("minecraft:dark_forest", List.of("minecraft:dark_forest_hills")),
            Map.entry("minecraft:taiga", List.of("minecraft:taiga_hills", "minecraft:taiga_mountains")),
            Map.entry("minecraft:forest", List.of("minecraft:wooded_hills")),
            Map.entry("minecraft:birch_forest", List.of("minecraft:birch_forest_hills")));

    // The vanilla and common biome tags of later versions, by the last word of their name.
    private static Set<ResourceLocation> byCategory(ResourceLocation tag) {
        String path = tag.getPath().toLowerCase(Locale.ROOT);
        String word = path.startsWith("is_") ? path.substring(3) : path;
        Predicate<Biome> wanted;
        switch (word) {
            case "ocean": wanted = category(Biome.BiomeCategory.OCEAN); break;
            case "beach": wanted = category(Biome.BiomeCategory.BEACH); break;
            case "river": wanted = category(Biome.BiomeCategory.RIVER); break;
            case "forest": wanted = category(Biome.BiomeCategory.FOREST); break;
            case "taiga": wanted = category(Biome.BiomeCategory.TAIGA); break;
            case "jungle": wanted = category(Biome.BiomeCategory.JUNGLE); break;
            case "savanna": wanted = category(Biome.BiomeCategory.SAVANNA); break;
            case "badlands": case "mesa": wanted = category(Biome.BiomeCategory.MESA); break;
            case "desert": wanted = category(Biome.BiomeCategory.DESERT); break;
            case "swamp": wanted = category(Biome.BiomeCategory.SWAMP); break;
            case "plains": wanted = category(Biome.BiomeCategory.PLAINS); break;
            case "mushroom": wanted = category(Biome.BiomeCategory.MUSHROOM); break;
            case "mountain": case "hill": wanted = category(Biome.BiomeCategory.EXTREME_HILLS); break;
            case "snowy_plains": case "icy": wanted = category(Biome.BiomeCategory.ICY); break;
            // The frozen seas are open water, not snow country.
            case "snowy": wanted = biome -> biome.getPrecipitation() == Biome.Precipitation.SNOW
                    && biome.getBiomeCategory() != Biome.BiomeCategory.OCEAN; break;
            default: return Set.of();
        }
        var running = server;
        if (running == null) return Set.of();
        var result = new LinkedHashSet<ResourceLocation>();
        for (var entry : running.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY).entrySet())
            if (wanted.test(entry.getValue())) result.add(entry.getKey().location());
        return result;
    }

    private static Predicate<Biome> category(Biome.BiomeCategory category) { return biome -> biome.getBiomeCategory() == category; }
}
