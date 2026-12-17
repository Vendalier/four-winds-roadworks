package dev.fourwinds.roads;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;

/** The text of a sign in the world, read and written as this version keeps it. */
final class SignLines {
    private SignLines() {}

    static Component line(SignBlockEntity sign, int i) { return sign.getText(SignTextSlot.FRONT).getMessages(false).get(i); }

    /** Writes the four lines on the front; the sign is waxed, so a click does not open it for editing. */
    static void write(SignBlockEntity sign, List<Component> lines) {
        var text = sign.getText(SignTextSlot.FRONT);
        sign.setText(new SignText(lines, lines, text.getColor(), text.hasGlowingText()), SignTextSlot.FRONT);
        sign.setWaxed(true);
    }
}
