package dev.fourwinds.roads.client;

import dev.fourwinds.roads.RoadGame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The settings screen on 1.20.1: {@link SettingsCore} with this version's buttons, tooltips and text. */
public final class SettingsScreen extends SettingsCore {
    public SettingsScreen(Screen parent,Mode mode) { super(parent,mode); }

    /** The button the create-world screen gets, to choose the settings of the new world. */
    public static AbstractWidget createWorldButton(Screen parent,int x,int y,int w) {
        var b=Button.builder(RoadGame.translated(T+"create_button"),p -> SettingsGui.show(Minecraft.getInstance(),forNewWorld(parent)))
                .bounds(x,y,w,20).build();
        b.setTooltip(Tooltip.create(RoadGame.translated(T+"create_button.hint")));
        return b;
    }

    @Override
    protected AbstractWidget button(int x,int y,int w,int h,Component text,Runnable press) {
        return Button.builder(text,b -> press.run()).bounds(x,y,w,h).build();
    }

    @Override protected void tooltip(AbstractWidget widget,Component text) { widget.setTooltip(Tooltip.create(text)); }
    @Override protected <W extends AbstractWidget> W add(W widget) { return addRenderableWidget(widget); }
    @Override protected void clear() { clearWidgets(); }
    @Override protected void command(String command) { minecraft.getConnection().sendCommand(command); }

    @Override protected void shot(String name) { grab(name); }

    /** Saves a picture of whatever the game shows, for the unattended checks. */
    static void grab(String name) {
        Minecraft minecraft=Minecraft.getInstance();
        Screenshot.grab(minecraft.gameDirectory,name+".png",minecraft.getMainRenderTarget(),message -> {});
    }

    @Override
    public void render(GuiGraphics g,int mouseX,int mouseY,float partialTick) {
        frame();
        renderBackground(g);
        super.render(g,mouseX,mouseY,partialTick);
        for (Label l:labels) {
            if (l.centered()) g.drawCenteredString(font,l.text(),l.x(),l.y(),l.color());
            else g.drawString(font,l.text(),l.x(),l.y(),l.color());
        }
    }

    @Override
    public boolean mouseScrolled(double x,double y,double amount) {
        return scrolled(amount) || super.mouseScrolled(x,y,amount);
    }
}
