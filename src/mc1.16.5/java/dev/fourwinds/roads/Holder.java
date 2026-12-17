package dev.fourwinds.roads;

import java.util.Optional;
import net.minecraft.resources.ResourceKey;

/**
 * Minecraft 1.16.5 has no {@code Holder}: this stands in for it, a registry entry with its key, so the shared code
 * asks a biome for its name and its tags the same way on every version.
 */
public final class Holder<T> {
    private final T value;
    private final ResourceKey<T> key;

    Holder(T value, ResourceKey<T> key) {
        this.value = value;
        this.key = key;
    }

    public T value() { return value; }
    public Optional<ResourceKey<T>> unwrapKey() { return Optional.ofNullable(key); }
    public boolean is(TagKey<T> tag) { return key != null && Tags116.has(tag, key.location()); }
    public boolean is(ResourceKey<T> wanted) { return key == wanted; }

    @Override public boolean equals(Object other) { return other instanceof Holder<?> h && h.value == value; }
    @Override public int hashCode() { return System.identityHashCode(value); }
}
