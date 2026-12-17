package dev.fourwinds.roads;

import net.minecraft.world.entity.EntityType;

/** The wandering trader and his llama: on 26.1.2 still in EntityType, with the classes in their 26.x packages. */
final class TraderTypes {
    static final EntityType<net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader> WANDERING_TRADER=EntityType.WANDERING_TRADER;
    static final EntityType<net.minecraft.world.entity.animal.equine.TraderLlama> TRADER_LLAMA=EntityType.TRADER_LLAMA;

    private TraderTypes() {}
}
