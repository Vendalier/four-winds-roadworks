package dev.fourwinds.roads.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.IdentityHashMap;
import java.util.Map;
import dev.fourwinds.roads.RoadGame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The settings screen on 1.16.5: {@link SettingsCore} with this version's buttons and text. 1.16.5 has no tooltip on a
 * widget, so the screen draws the one under the mouse, also over a button that is greyed out.
 */
public final class SettingsScreen extends SettingsCore {
    private final Map<AbstractWidget,Component> tips=new IdentityHashMap<>();

    public SettingsScreen(Screen parent,Mode mode) { super(parent,mode); }

    /** The button the create-world screen gets, to choose the settings of the new world. */
    public static AbstractWidget createWorldButton(Screen parent,int x,int y,int w) {
        return new Button(x,y,w,20,RoadGame.translated(T+"create_button"),p -> SettingsGui.show(Minecraft.getInstance(),forNewWorld(parent)));
    }

    @Override
    protected AbstractWidget button(int x,int y,int w,int h,Component text,Runnable press) {
        return new Button(x,y,w,h,text,b -> press.run());
    }

    @Override protected void tooltip(AbstractWidget widget,Component text) { tips.put(widget,text); }
    @Override protected <W extends AbstractWidget> W add(W widget) { return addButton(widget); }

    @Override
    protected void clear() {
        buttons.clear();
        children.clear();
        setFocused(null);
        tips.clear();
    }

    @Override protected void command(String command) { minecraft.player.chat("/"+command); }

    @Override protected void shot(String name) { grab(name); }

    /** Saves a picture of whatever the game shows, for the unattended checks. */
    static void grab(String name) {
        Minecraft minecraft=Minecraft.getInstance();
        Screenshot.grab(minecraft.gameDirectory,name+".png",minecraft.getWindow().getWidth(),minecraft.getWindow().getHeight(),
                minecraft.getMainRenderTarget(),message -> {});
    }

    @Override
    public void render(PoseStack pose,int mouseX,int mouseY,float partialTick) {
        frame();
        renderBackground(pose);
        super.render(pose,mouseX,mouseY,partialTick);
        for (Label l:labels) {
            if (l.centered()) drawCenteredString(pose,font,l.text(),l.x(),l.y(),l.color());
            else drawString(pose,font,l.text(),l.x(),l.y(),l.color());
        }
        for (Map.Entry<AbstractWidget,Component> tip:tips.entrySet()) {
            AbstractWidget w=tip.getKey();
            if (w.visible && mouseX>=w.x && mouseY>=w.y && mouseX<w.x+w.getWidth() && mouseY<w.y+w.getHeight()) {
                renderTooltip(pose,font.split(tip.getValue(),Math.max(width/2-20,170)),mouseX,mouseY);
                break;
            }
        }
    }

    @Override
    public boolean mouseScrolled(double x,double y,double amount) {
        return scrolled(amount) || super.mouseScrolled(x,y,amount);
    }
}
