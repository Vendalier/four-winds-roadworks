package dev.fourwinds.roads;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;

/** The wandering trader and his llama: from 26.2 on the game keeps its entity types in EntityTypes. */
final class TraderTypes {
    static final EntityType<net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader> WANDERING_TRADER=EntityTypes.WANDERING_TRADER;
    static final EntityType<net.minecraft.world.entity.animal.equine.TraderLlama> TRADER_LLAMA=EntityTypes.TRADER_LLAMA;

    private TraderTypes() {}
}
