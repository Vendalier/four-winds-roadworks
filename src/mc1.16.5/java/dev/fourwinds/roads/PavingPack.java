package dev.fourwinds.roads;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * A pack for paving: it holds up to {@link Paving#CAPACITY} blocks of paving and nothing else, and a rammer takes its
 * paving from a pack in the player's inventory when there is none loose. It is filled and emptied like a bundle:
 * right-click the pack with paving, or paving with the pack, to put it in; right-click with an empty hand to take a
 * stack out. What goes in and out is {@link Paving}'s.
 *
 * <p>Minecraft 1.16.5 has no bundle, so the game does not ask an item about such clicks: {@code PackClickMixin} does.
 * A pack burnt in lava or blown up drops what it held ({@code PackEntityMixin}); how full it is shows as a bar
 * ({@code PackBarMixin}).
 */
final class PavingPack extends Item {
    static final int BAR_COLOUR = 0x9c7a48;

    PavingPack(Properties properties) { super(properties.stacksTo(1)); }

    // No bundle sounds either: a pack rustles like leather.
    private static void sound(Player player, boolean in) {
        player.playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 0.8f, 0.8f + player.level.getRandom().nextFloat() * 0.4f);
    }

    /** A right-click in an inventory screen: true when the pack took it. Both sides run it, as the screen does. */
    static boolean click(Slot slot, Player player) {
        ItemStack carried = player.inventory.getCarried();
        if (carried.getItem() instanceof PavingPack) return onSlot(carried, slot, player);
        if (slot.getItem().getItem() instanceof PavingPack) return onPack(slot.getItem(), carried, slot, player);
        return false;
    }

    // The pack carried on the cursor, right-clicked on a slot.
    private static boolean onSlot(ItemStack pack, Slot slot, Player player) {
        if (pack.getCount() != 1) return false;
        ItemStack other = slot.getItem();
        if (other.isEmpty()) {
            Paving.removeOne(pack).ifPresent(out -> {
                Paving.putBack(pack, insert(slot, out));
                sound(player, false);
            });
        } else if (Paving.fits(other)) {
            int room = Paving.CAPACITY - Paving.contents(pack).total();
            if (room > 0) {
                ItemStack taken = take(slot, other.getCount(), room, player);
                Paving.insert(pack, taken);
                if (!taken.isEmpty()) insert(slot, taken);   // never happens: what was taken fitted
                sound(player, true);
            }
        }
        return true;
    }

    // Something carried on the cursor, right-clicked on the pack in its slot.
    private static boolean onPack(ItemStack pack, ItemStack other, Slot slot, Player player) {
        if (pack.getCount() != 1 || !mayModify(slot, player)) return false;
        if (other.isEmpty()) {
            Paving.removeOne(pack).ifPresent(out -> {
                player.inventory.setCarried(out);
                sound(player, false);
            });
            return true;
        }
        if (!Paving.fits(other)) return false;
        if (Paving.insert(pack, other) > 0) sound(player, true);
        return true;
    }

    // ---- a slot's safeInsert, safeTake and allowModification, which came with 1.17 ---------------------------

    private static boolean mayModify(Slot slot, Player player) { return slot.mayPickup(player) && slot.mayPlace(slot.getItem()); }

    private static ItemStack insert(Slot slot, ItemStack stack) {
        if (stack.isEmpty() || !slot.mayPlace(stack)) return stack;
        ItemStack here = slot.getItem();
        int n = Math.min(stack.getCount(), slot.getMaxStackSize(stack) - here.getCount());
        if (here.isEmpty()) slot.set(stack.split(n));
        else if (ItemStack.isSame(here, stack) && ItemStack.tagMatches(here, stack) && n > 0) {
            stack.shrink(n);
            here.grow(n);
            slot.set(here);
        }
        return stack;
    }

    private static ItemStack take(Slot slot, int count, int max, Player player) {
        if (!slot.mayPickup(player)) return ItemStack.EMPTY;
        if (!mayModify(slot, player) && count < slot.getItem().getCount()) return ItemStack.EMPTY;
        ItemStack taken = slot.remove(Math.min(count, max));
        if (taken.isEmpty()) return taken;
        if (slot.getItem().isEmpty()) slot.set(ItemStack.EMPTY);
        slot.onTake(player, taken);
        return taken;
    }

    /** Burnt or blown up: what it held falls out where it was. */
    static void destroyed(ItemEntity entity) {
        for (ItemStack stack : Paving.emptyOut(entity.getItem()))
            entity.level.addFreshEntity(new ItemEntity(entity.level, entity.getX(), entity.getY(), entity.getZ(), stack));
    }

    /** How full the pack is, 0 to 13 pixels of the bar under it, or -1 for no bar. */
    static int bar(ItemStack pack) {
        int total = Paving.contents(pack).total();
        return total <= 0 ? -1 : Math.min(13, (int)Math.ceil(13f * total / Paving.CAPACITY));
    }

    @Override public void appendHoverText(ItemStack pack, Level level, List<Component> lines, TooltipFlag flag) {
        Paving.Contents contents = Paving.contents(pack);
        for (Paving.Stored s : contents.stored())
            lines.add(RoadGame.translated("item.fourwindsroadworks.paving_pack.holds", s.count(),
                    RoadGame.translated(s.item().getDescriptionId())).withStyle(ChatFormatting.GRAY));
        lines.add(RoadGame.translated("item.fourwindsroadworks.paving_pack.fullness", contents.total(), Paving.CAPACITY)
                .withStyle(ChatFormatting.GRAY));
        lines.add(RoadGame.translated("item.fourwindsroadworks.paving_pack.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
