package dev.fourwinds.roads.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.fourwinds.roads.WorldPreview;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** The preview of a new world on 1.18.2 and 1.19.2: {@link PreviewCore} with this version's buttons, map and text. */
public final class PreviewScreen extends PreviewCore {
    private static final ResourceLocation MAP=new ResourceLocation("fourwindsroadworks","preview_map");
    private final Map<AbstractWidget,Component> tips=new IdentityHashMap<>();
    private static final ResourceLocation[] TEXTURES=new ResourceLocation[ICONS.length];
    static {
        for (Icon i:ICONS) if (i.path!=null) TEXTURES[i.ordinal()]=new ResourceLocation(i.namespace,i.path);
    }
    private DynamicTexture texture;

    public PreviewScreen(WorldPreview.Session session) { super(session); }

    @Override
    protected AbstractWidget button(int x,int y,int w,int h,Component text,Runnable press) {
        return new Button(x,y,w,h,text,b -> press.run());
    }

    @Override protected void tooltip(AbstractWidget widget,Component text) { tips.put(widget,text); }
    @Override protected <W extends AbstractWidget> W add(W widget) { return addRenderableWidget(widget); }
    @Override protected void clear() { clearWidgets(); tips.clear(); }

    @Override
    protected void upload(int[] pixels,int size,int rows) {
        // The map is drawn at the screen's size, which changes with the window.
        if (texture!=null && (texture.getPixels().getWidth()!=size || texture.getPixels().getHeight()!=rows)) release();
        if (texture==null) {
            texture=new DynamicTexture(new NativeImage(size,rows,false));
            minecraft.getTextureManager().register(MAP,texture);
        }
        NativeImage image=texture.getPixels();
        // NativeImage keeps ABGR.
        for (int z=0;z<rows;z++) for (int x=0;x<size;x++) {
            int argb=pixels[x+z*size];
            image.setPixelRGBA(x,z,argb&0xff00ff00|(argb>>16&0xff)|(argb&0xff)<<16);
        }
        texture.upload();
    }

    @Override
    protected void release() {
        if (texture==null) return;
        minecraft.getTextureManager().release(MAP);
        texture=null;
    }

    @Override protected void leave() { minecraft.clearLevel(new TitleScreen()); }
    @Override protected void shot(String name) { SettingsScreen.grab(name); }

    @Override
    public void render(PoseStack pose,int mouseX,int mouseY,float partialTick) {
        frame(mouseX,mouseY);
        renderBackground(pose);
        if (map!=null && texture!=null) {
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.setShaderTexture(0,MAP);
            RenderSystem.setShaderColor(1,1,1,1);
            blit(pose,map.x(),map.y(),map.width(),map.height(),0,0,map.cols(),map.rows(),map.cols(),map.rows());
        }
        for (Op o:ops) switch (o.kind()) {
            case ICON -> {
                var tex=TEXTURES[o.color()];
                int x=o.x0(),y=o.y0(),size=o.x1();
                RenderSystem.setShader(GameRenderer::getPositionTexShader);
                RenderSystem.setShaderTexture(0,tex);
                RenderSystem.setShaderColor(1,1,1,1);
                blit(pose,x,y,size,size,0,0,16,16,16,16);
            }
            case BUTTON -> {
                var b=widget(o);
                var label=b.getMessage();
                b.setMessage(EMPTY);
                b.render(pose,mouseX,mouseY,partialTick);
                b.setMessage(label);
            }
            case FILL -> fill(pose,o.x0(),o.y0(),o.x1(),o.y1(),o.color());
            case TEXT -> drawString(pose,font,o.text(),o.x0(),o.y0(),o.color());
            case CENTERED -> drawCenteredString(pose,font,o.text(),o.x0(),o.y0(),o.color());
        }
        for (var tip:tips.entrySet()) {
            AbstractWidget w=tip.getKey();
            if (w.visible && mouseX>=w.x && mouseY>=w.y && mouseX<w.x+w.getWidth() && mouseY<w.y+w.getHeight()) {
                renderTooltip(pose,font.split(tip.getValue(),Math.max(width/2-20,170)),mouseX,mouseY);
                break;
            }
        }
    }

    @Override
    public boolean keyPressed(int key,int scan,int modifiers) {
        return key(key,modifiers) || super.keyPressed(key,scan,modifiers);
    }

    @Override
    public boolean mouseClicked(double x,double y,int button) {
        return super.mouseClicked(x,y,button) || pressed(x,y,button);
    }

    @Override
    public boolean mouseReleased(double x,double y,int button) {
        boolean mine=released(x,y,button);
        return super.mouseReleased(x,y,button) || mine;
    }

    @Override
    public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        return dragged(x,y,button) || super.mouseDragged(x,y,button,dx,dy);
    }

    @Override
    public boolean mouseScrolled(double x,double y,double amount) {
        return scrolled(x,y,amount) || super.mouseScrolled(x,y,amount);
    }
}
