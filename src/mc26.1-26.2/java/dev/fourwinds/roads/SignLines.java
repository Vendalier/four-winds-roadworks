package dev.fourwinds.roads;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/** The text of a sign in the world, read and written as this version keeps it. */
final class SignLines {
    private SignLines() {}

    static Component line(SignBlockEntity sign, int i) { return sign.getText(true).getMessage(i, false); }

    /** Writes the four lines on the front; the sign is waxed, so a click does not open it for editing. */
    static void write(SignBlockEntity sign, List<Component> lines) {
        var text = sign.getText(true);
        for (int i = 0; i < 4; i++) text = text.setMessage(i, lines.get(i));
        sign.setText(text, true);
        sign.setWaxed(true);
    }
}
