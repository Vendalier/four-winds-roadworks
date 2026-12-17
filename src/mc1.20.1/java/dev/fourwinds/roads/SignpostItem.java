package dev.fourwinds.roads;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** A signpost to set up: see {@link PlayerSignposts}. */
final class SignpostItem extends Item {
    private static final String TARGET = "fourwindsroadworks_target";

    SignpostItem(Properties properties) { super(properties); }

    @Override public InteractionResult useOn(UseOnContext context) { return PlayerSignposts.useOn(context); }

    /** The name given on an anvil, or null. */
    static String name(ItemStack stack) { return stack.hasCustomHoverName() ? stack.getHoverName().getString() : null; }

    /** The block the signposts point at, or null. */
    static BlockPos target(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(TARGET) ? BlockPos.of(tag.getLong(TARGET)) : null;
    }

    static void aim(ItemStack stack, BlockPos at) {
        if (at != null) stack.getOrCreateTag().putLong(TARGET, at.asLong());
        else if (stack.getTag() != null) stack.getTag().remove(TARGET);
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        BlockPos at = target(stack);
        if (at != null) lines.add(RoadGame.translated("item.fourwindsroadworks.signpost.aimed", at.getX(), at.getZ()).withStyle(ChatFormatting.GRAY));
        for (String part : new String[] {"name", "turn", "aim"})
            lines.add(RoadGame.translated("item.fourwindsroadworks.signpost." + part).withStyle(ChatFormatting.DARK_GRAY));
    }
}
