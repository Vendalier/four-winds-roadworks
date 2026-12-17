package dev.fourwinds.roads;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/** The text of a sign in the world, read and written as this version keeps it. */
final class SignLines {
    private SignLines() {}

    static Component line(SignBlockEntity sign, int i) { return sign.getMessage(i, false); }

    /** Writes the four lines; the sign takes no more editing. */
    static void write(SignBlockEntity sign, List<Component> lines) {
        for (int i = 0; i < 4; i++) sign.setMessage(i, lines.get(i));
        sign.setEditable(false);
    }
}
