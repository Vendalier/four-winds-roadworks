package dev.fourwinds.roads.client;

import dev.fourwinds.roads.SettingsLink;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.language.I18n;

/**
 * The unattended checks of the settings screen, with {@code -Dfourwinds.settings.autotest=MODE}: "title..." at the
 * title screen, "create..." the create-world walk (Singleplayer, Create New World, Roads..., Done, Create New World),
 * anything else in the world once it has loaded; "...change" changes a few values and presses Done (see
 * {@link SettingsCore}). A button on 26.x is pressed with an input event: the Enter key, as the keyboard presses it.
 */
final class SettingsTest {
    static final String MODE=System.getProperty("fourwinds.settings.autotest","");
    private static int ticks, step;

    private SettingsTest() {}

    static void tick(Minecraft mc) {
        Screen now=SettingsGui.current(mc);
        if (MODE.startsWith("title")) {
            if (mc.level==null && now instanceof TitleScreen && ++ticks==100) SettingsGui.show(mc,SettingsCore.open(now));
        } else if (MODE.startsWith("create")) {
            // Title -> Singleplayer -> Create New World -> Roads... -> Done -> Create New World, by the buttons' texts.
            if (++ticks<60) return;
            if (step==0 && now instanceof TitleScreen) { ticks=0; step=press(now,"menu.singleplayer")?1:0; }
            else if (step==1 && !(now instanceof CreateWorldScreen) && now!=null) { ticks=0; press(now,"selectWorld.create"); }
            else if (step==1 && now instanceof CreateWorldScreen) { ticks=0; step=2; SettingsScreen.grab("settings-create-0-screen"); }
            else if (step==2 && now instanceof CreateWorldScreen) { ticks=0; step=3; SettingsGui.show(mc,SettingsCore.forNewWorld(now)); }
            else if (step==3 && now instanceof CreateWorldScreen) {
                ticks=0; step=4;
                SettingsLink.log("Settings autotest: creating the world with "+SettingsLink.chosenForNewWorld());
                press(now,"selectWorld.create");
            }
            else if (step==4 && now instanceof ConfirmScreen confirm) {
                // Forge 26.3 asks before it makes a world in a development run (experimental settings): say yes.
                ticks=0;
                SettingsLink.log("Settings autotest: confirming "+confirm.getTitle().getString());
                press(now,"gui.yes");
            }
            else if (step==4 && mc.level==null && now!=null && ticks>=200) {
                // Still no world: say which screen holds the walk, and its buttons.
                ticks=0;
                var buttons=new StringBuilder();
                for (GuiEventListener child:now.children())
                    if (child instanceof AbstractButton button) buttons.append(" [").append(button.getMessage().getString()).append(']');
                SettingsLink.log("Settings autotest: waiting on "+now.getClass().getName()+buttons);
            }
        } else if (mc.level!=null && mc.player!=null && now==null && ++ticks==100) {
            SettingsGui.show(mc,SettingsCore.open(null));
        }
    }

    private static boolean press(Screen screen,String key) {
        String text=I18n.get(key);
        for (GuiEventListener child:screen.children())
            if (child instanceof AbstractButton button && button.getMessage().getString().equals(text)) {
                button.onPress(new KeyEvent(257,0,0));
                return true;
            }
        SettingsLink.log("Settings autotest: no button "+text+" on "+screen.getClass().getSimpleName());
        return false;
    }
}
