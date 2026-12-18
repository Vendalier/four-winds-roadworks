package dev.fourwinds.roads.client;

import dev.fourwinds.roads.RoadGame;
import dev.fourwinds.roads.SettingsLink;
import dev.fourwinds.roads.WorldPreview;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;

/**
 * The settings screen, made of the game's own buttons, sliders and text boxes: the settings of the open world, of the
 * server (for an operator), of the world being created, or those new worlds start with. "Basic" and "Advanced" list
 * the keys by section, with their description and when a change takes effect on hover; "Places" leaves structures out
 * of the roads or adds more. Nothing is sent until Done.
 *
 * <p>Everything that does not depend on the version of the game is here. {@code SettingsScreen}, one per family of
 * versions, makes the buttons, adds the widgets and draws the text.
 */
public abstract class SettingsCore extends Screen {
    /** Whose settings the screen shows. */
    /** Whose settings: the file new worlds start with, the open world, a server, the world the create-world screen
     *  makes, or the new world waiting on its preview (WorldPreview), whose server thread is stopped. */
    public enum Mode { TEMPLATE, WORLD, SERVER, NEW_WORLD, PREVIEW }
    private enum Tab { BASIC, ADVANCED, PLACES }

    static final String T="fourwindsroadworks.settings.", C="commands.fourwindsroadworks.config.";
    private static final List<String> SECTIONS=List.of("roads","network","roadside","lights","travel","maps","rammers","preview","other");
    private static final Set<String> PERCENT=Set.of("crossroadsShare","extraLinks","imperialShare");
    private static final Set<String> SHARE=Set.of("roadSpeedBonus","forgottenRoads");
    private static final Set<String> TIMES=Set.of("roadLightDensity","roadTraderBoost");
    private static final Pattern PRESET_NAME=Pattern.compile("[A-Za-z0-9_-]{1,32}");
    private static final Pattern ID=Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final int ROW=24, LINE=11, HIGH=20, WHITE=0xFFFFFFFF, GREY=0xFFA0A0A0, RED=0xFFFF5555;
    private static final long PATIENCE=15000;

    protected final Screen parent;
    final Mode mode;
    private SettingsData data;
    private SettingsEdits edits;
    private Component problem;
    private boolean asking;
    private long askedAt;
    private Tab tab=Tab.BASIC;
    private int page;
    private String mod;
    private boolean naming;
    private String name="", adding="";
    private Component nameProblem, addProblem;
    private AbstractWidget presetButton;
    private int pages=1;
    private static final String AUTOTEST=System.getProperty("fourwinds.settings.autotest","");
    private int autoStep;
    private long autoAt;
    /** The text the version's screen draws on each frame. */
    protected final List<Label> labels=new ArrayList<>();

    protected record Label(Component text,int x,int y,int color,boolean centered) {}

    private interface Cell { AbstractWidget make(int x,int y,int w); }
    private record Row(Component heading,int color,Cell left,Cell right,Cell wide) {}

    protected SettingsCore(Screen parent,Mode mode) {
        super(RoadGame.translated(T+"title"));
        this.parent=parent;
        this.mode=mode;
    }

    /** The settings screen of whatever is open now: a world, a server or none; {@code parent} comes back after. */
    public static Screen open(Screen parent) {
        return new SettingsScreen(parent,mode(net.minecraft.client.Minecraft.getInstance(),false));
    }

    /** The settings screen of the world being created, from the create-world screen. */
    public static Screen forNewWorld(Screen parent) { return new SettingsScreen(parent,Mode.NEW_WORLD); }

    /** Whose settings a screen opened now would show. */
    static Mode mode(net.minecraft.client.Minecraft mc,boolean creating) {
        if (mc.level==null) return creating?Mode.NEW_WORLD:Mode.TEMPLATE;
        return mc.getSingleplayerServer()!=null?Mode.WORLD:Mode.SERVER;
    }

    // ---- what each family of versions does -----------------------------------------------------------------

    protected abstract AbstractWidget button(int x,int y,int w,int h,Component text,Runnable press);
    protected abstract void tooltip(AbstractWidget widget,Component text);
    protected abstract <W extends AbstractWidget> W add(W widget);
    /** Removes every widget; the labels are cleared here. */
    protected abstract void clear();
    /** Sends a command to the server the client plays on, without its slash. */
    protected abstract void command(String command);
    /** Saves a picture of the screen in the screenshots folder, for the unattended checks. */
    protected abstract void shot(String name);

    // ---- asking for the sheet ------------------------------------------------------------------------------

    @Override
    protected void init() {
        if (data==null && problem==null && !asking) ask();
        rebuild();
    }

    private void ask() {
        asking=true;
        askedAt=System.currentTimeMillis();
        switch (mode) {
            case TEMPLATE, NEW_WORLD -> loaded(SettingsLink.sheet(null),null);
            case WORLD -> {
                MinecraftServer server=minecraft.getSingleplayerServer();
                server.submit(() -> SettingsLink.sheet(server))
                        .whenComplete((text,error) -> minecraft.execute(() -> loaded(text,error)));
            }
            case SERVER -> SettingsRemote.ask(minecraft).whenComplete((text,error) -> minecraft.execute(() -> loaded(text,error)));
            // The server's thread waits in the preview, so the sheet is read here.
            case PREVIEW -> loaded(WorldPreview.shown==null?null:SettingsLink.sheet(WorldPreview.shown.server),
                    WorldPreview.shown==null?new IllegalStateException("no preview"):null);
        }
    }

    private void loaded(String text,Throwable error) {
        if (!asking) return;
        asking=false;
        if (error!=null) {
            Throwable cause=error.getCause()!=null?error.getCause():error;
            problem=RoadGame.translated(T+"remote."+(cause instanceof SettingsRemote.Refused r?r.reason:"failed"));
        } else try {
            data=SettingsData.parse(text);
            edits=new SettingsEdits(data);
            var chosen=mode==Mode.NEW_WORLD?SettingsLink.chosenForNewWorld():null;
            if (chosen!=null) edits.restore(chosen);
        } catch (RuntimeException e) {
            problem=RoadGame.translated(T+"remote.unreadable");
        }
        rebuild();
    }

    @Override
    public void tick() {
        super.tick();
        if (mode!=Mode.PREVIEW) beat();
    }

    /**
     * Called by the version's screen on each frame. While a new world waits on its preview the game does not tick
     * screens, so the screen does its ticking work from here.
     */
    protected final void frame() {
        if (mode==Mode.PREVIEW) beat();
    }

    private void beat() {
        if (asking && System.currentTimeMillis()-askedAt>PATIENCE) {
            asking=false;
            problem=RoadGame.translated(T+"remote.silent");
            rebuild();
        }
        if (presetButton!=null) presetButton.setMessage(presetText());
        if (!AUTOTEST.isEmpty()) autotest();
    }

    // -Dfourwinds.settings.autotest=shots|change: pictures of each tab; "change" also changes a few values and presses
    // Done, for the checks of the server's settings file afterwards.
    private void autotest() {
        if (autoStep<0 || data==null && problem==null) return;
        long now=System.currentTimeMillis();
        if (autoAt==0) autoAt=now;
        if (now-autoAt<1500) return;
        autoAt=now;
        String m=mode.name().toLowerCase(Locale.ROOT);
        if (data==null) {
            // The server gave no sheet: a picture of the reason, then back.
            if (autoStep++==0) { shot("settings-"+m+"-0-refused"); return; }
            SettingsLink.log("Settings autotest lines: refused, "+problem.getString());
            onClose();
            autoStep=-1;
            return;
        }
        switch (autoStep++) {
            case 0 -> shot("settings-"+m+"-1-basic");
            case 1 -> { tab=Tab.ADVANCED; page=0; rebuild(); }
            case 2 -> shot("settings-"+m+"-2-advanced");
            case 3 -> { tab=Tab.PLACES; page=0; rebuild(); }
            case 4 -> shot("settings-"+m+"-3-places");
            case 5 -> { if (!data.byMod.isEmpty()) { mod=data.byMod.keySet().iterator().next(); rebuild(); } }
            case 6 -> { if (!data.byMod.isEmpty()) shot("settings-"+m+"-4-mod"); }
            case 7 -> {
                tab=Tab.BASIC; page=0; mod=null;
                if (AUTOTEST.endsWith("change")) {
                    edits.set("roadsideInns","false");
                    edits.set("roadSpeedBonus","0.25");
                    if (!data.explored) edits.density(2);
                    else if (mode==Mode.WORLD || mode==Mode.SERVER) { edits.set("roads","false"); edits.roadsConfirmed=true; }
                }
                rebuild();
            }
            case 8 -> shot("settings-"+m+"-5-changed");
            case 9 -> {
                SettingsLink.log("Settings autotest lines: "+(edits.any()?edits.lines():"none"));
                if (AUTOTEST.endsWith("change")) done(); else onClose();
                autoStep=-1;
            }
            default -> autoStep=-1;
        }
    }

    // ---- the layout ----------------------------------------------------------------------------------------

    protected void rebuild() {
        clear();
        labels.clear();
        presetButton=null;
        layout();
    }

    private void layout() {
        int cx=width/2;
        labels.add(new Label(RoadGame.translated(T+"title."+mode.name().toLowerCase(Locale.ROOT)),cx,8,WHITE,true));
        if (data==null) {
            labels.add(new Label(problem!=null?problem:RoadGame.translated(T+"asking"),cx,height/2-10,problem!=null?RED:GREY,true));
            add(button(cx-75,height-28,150,HIGH,RoadGame.translated("gui.back"),this::onClose));
            return;
        }
        labels.add(new Label(stateLine(),cx,20,GREY,true));

        var tabs=List.of(Tab.BASIC,Tab.ADVANCED,Tab.PLACES);
        int tw=100,tx=cx-(tabs.size()*(tw+4)-4)/2;
        for (Tab t:tabs) {
            var b=add(button(tx,32,tw,HIGH,RoadGame.translated(T+"tab."+t.name().toLowerCase(Locale.ROOT)),() -> {
                tab=t; page=0; mod=null; naming=false; rebuild();
            }));
            b.active=tab!=t;
            tx+=tw+4;
        }

        int col=Math.min(200,(width-40)/2), left=cx-col-5, right=cx+5;
        int top=60, bottom=height-58;
        var rows=naming?namingRows():switch (tab) {
            case BASIC -> basicRows();
            case ADVANCED -> advancedRows();
            case PLACES -> placesRows();
        };
        // A heading wraps to the width of both columns; pages break between rows.
        var lines=new ArrayList<List<Component>>();
        var starts=new ArrayList<Integer>();
        int used=0;
        pages=1;
        for (Row row:rows) {
            var text=new ArrayList<Component>();
            if (row.heading()!=null)
                for (var line:font.getSplitter().splitLines(row.heading(),col*2+10,Style.EMPTY)) text.add(RoadGame.literal(line.getString()));
            int h=row.heading()!=null?text.size()*LINE+4:ROW;
            // A heading stays on the page of the row after it.
            int need=row.heading()!=null?h+ROW:h;
            if (used>0 && used+need>bottom-top) { pages++; used=0; }
            starts.add(pages-1);
            lines.add(text);
            used+=h;
        }
        page=Math.max(0,Math.min(pages-1,page));
        int y=top;
        for (int i=0;i<rows.size();i++) {
            if (starts.get(i)!=page) continue;
            Row row=rows.get(i);
            if (row.heading()!=null) {
                if (y>top) y+=4;
                for (var line:lines.get(i)) { labels.add(new Label(line,cx,y+2,row.color(),true)); y+=LINE; }
                continue;
            }
            if (row.wide()!=null) place(row.wide(),left,y,col*2+10);
            if (row.left()!=null) place(row.left(),left,y,col);
            if (row.right()!=null) place(row.right(),right,y,col);
            y+=ROW;
        }
        if (pages>1) {
            add(button(cx-100,height-52,20,HIGH,RoadGame.literal("<"),() -> { page--; rebuild(); })).active=page>0;
            add(button(cx+80,height-52,20,HIGH,RoadGame.literal(">"),() -> { page++; rebuild(); })).active=page<pages-1;
            labels.add(new Label(RoadGame.translated(T+"page",String.valueOf(page+1),String.valueOf(pages)),cx,height-46,GREY,true));
        }
        add(button(cx-154,height-28,150,HIGH,RoadGame.translated("gui.done"),this::done));
        add(button(cx+4,height-28,150,HIGH,RoadGame.translated("gui.cancel"),this::onClose));
    }

    private void place(Cell cell,int x,int y,int w) {
        var widget=cell.make(x,y,w);
        if (widget!=null) add(widget);
    }

    /** Turns the page with the mouse wheel; called by the version's screen. */
    protected boolean scrolled(double amount) {
        if (data==null || amount==0) return false;
        int next=Math.max(0,Math.min(pages-1,page+(amount<0?1:-1)));
        if (next==page) return false;
        page=next;
        rebuild();
        return true;
    }

    private Component stateLine() {
        return switch (mode) {
            case TEMPLATE -> RoadGame.translated(T+"state.template");
            case NEW_WORLD -> RoadGame.translated(T+"state.new_world");
            default -> RoadGame.translated(C+(data.explored?"network_fixed":"network_open"));
        };
    }

    // ---- basic and advanced --------------------------------------------------------------------------------

    private List<Row> basicRows() {
        var rows=new ArrayList<Row>();
        Cell save=mode==Mode.NEW_WORLD?null:(x,y,w) -> {
            var b=button(x,y,w,HIGH,edits.saveAs==null?RoadGame.translated(T+"preset.save")
                    :RoadGame.translated(T+"preset.saving",edits.saveAs).withStyle(ChatFormatting.YELLOW),() -> {
                naming=true; name=edits.saveAs==null?"":edits.saveAs; nameProblem=null; rebuild();
            });
            tooltip(b,RoadGame.translated(T+"preset.save.hint"));
            return b;
        };
        rows.add(new Row(null,0,(x,y,w) -> {
            presetButton=button(x,y,w,HIGH,presetText(),this::nextPreset);
            tooltip(presetButton,RoadGame.translated(T+"preset.hint"));
            return presetButton;
        },save,null));
        Cell places=(x,y,w) -> button(x,y,w,HIGH,RoadGame.translated(T+"places.open"),() -> {
            tab=Tab.PLACES; page=0; mod=null; rebuild();
        });
        rows.add(new Row(null,0,this::densityCell,places,null));
        keyRows(rows,true);
        return rows;
    }

    private List<Row> advancedRows() {
        var rows=new ArrayList<Row>();
        rows.add(new Row(RoadGame.translated(C+"advanced_note"),GREY,null,null,null));
        keyRows(rows,false);
        return rows;
    }

    private void keyRows(List<Row> rows,boolean basic) {
        for (String section:SECTIONS) {
            var cells=new ArrayList<Cell>();
            for (var key:data.keys) {
                if (!key.section().equals(section) || key.basic()!=basic) continue;
                var cell=keyCell(key);
                if (cell!=null) cells.add(cell);
            }
            if (cells.isEmpty()) continue;
            rows.add(new Row(RoadGame.translated(T+"section."+section),WHITE,null,null,null));
            for (int i=0;i<cells.size();i+=2) rows.add(new Row(null,0,cells.get(i),i+1<cells.size()?cells.get(i+1):null,null));
        }
    }

    private Cell keyCell(SettingsData.Key key) {
        return switch (key.type()) {
            case "flag" -> (x,y,w) -> {
                var b=button(x,y,w,HIGH,label(key),() -> flip(key));
                return finish(b,key);
            };
            case "whole", "decimal" -> key.max()>key.min()?(x,y,w) -> {
                var s=new Slider(x,y,w,HIGH,position(key,edits.value(key.name())),
                        t -> label(key,fromSlider(key,t)),t -> edits.set(key.name(),fromSlider(key,t)));
                return finish(s,key);
            }:null;
            default -> key.choices().isEmpty()?null:(x,y,w) -> {
                var b=button(x,y,w,HIGH,label(key),() -> {
                    var choices=key.choices();
                    int i=choices.indexOf(edits.value(key.name()));
                    edits.set(key.name(),choices.get((i+1)%choices.size()));
                    rebuild();
                });
                return finish(b,key);
            };
        };
    }

    private AbstractWidget finish(AbstractWidget widget,SettingsData.Key key) {
        widget.active=!edits.fixed(key);
        tooltip(widget,tip(key));
        return widget;
    }

    private void flip(SettingsData.Key key) {
        String next=String.valueOf(!Boolean.parseBoolean(edits.value(key.name())));
        if (key.stoppable() && data.explored && !next.equals(key.value())) {
            Component title=RoadGame.translated(T+"confirm.title");
            Component text=RoadGame.translated(C+(next.equals("true")?"confirm_resume":"confirm"),key.name(),next);
            SettingsGui.show(minecraft,new ConfirmScreen(yes -> {
                if (yes) {
                    edits.set(key.name(),next);
                    edits.roadsConfirmed=true;
                }
                SettingsGui.show(minecraft,this);
            },title,text));
            return;
        }
        edits.set(key.name(),next);
        if (key.stoppable()) edits.roadsConfirmed=false;
        rebuild();
    }

    // ---- presets and density -------------------------------------------------------------------------------

    private Component presetText() {
        var preset=edits.preset();
        return RoadGame.translated("options.generic_value",RoadGame.translated(T+"preset"),
                preset==null?RoadGame.translated(C+"custom"):presetName(preset));
    }

    private static Component presetName(SettingsData.Preset preset) {
        String key="fourwindsroadworks.preset."+preset.name().toLowerCase(Locale.ROOT);
        return preset.builtIn() && Language.getInstance().has(key)?RoadGame.translated(key):RoadGame.literal(preset.name());
    }

    private void nextPreset() {
        var now=edits.preset();
        int i=now==null?-1:data.presets.indexOf(now);
        edits.apply(data.presets.get((i+1)%data.presets.size()));
        rebuild();
    }

    private AbstractWidget densityCell(int x,int y,int w) {
        int steps=data.density.size();
        int now=edits.density();
        double at=now==0?-1:(now-1)/(double)(steps-1);
        var slider=new Slider(x,y,w,HIGH,Math.max(0,at),t -> {
            // The slider changes the values before it asks for its text, so the values tell the step.
            int step=edits.density();
            MutableComponent value=RoadGame.translated(step==0?C+"custom":C+"density."+step);
            if (step!=densityAtOpen()) value=value.withStyle(ChatFormatting.YELLOW);
            return RoadGame.translated("options.generic_value",RoadGame.translated(T+"density"),value);
        },t -> edits.density(1+(int)Math.round(t*(steps-1))));
        slider.active=!data.explored;
        tooltip(slider,RoadGame.translated(C+"density.hint").append("\n")
                .append(RoadGame.translated(C+"kind."+(data.explored?"fixed":"world")+".hint").withStyle(ChatFormatting.GRAY)));
        return slider;
    }

    private int densityAtOpen() {
        String share=data.byName.containsKey(SettingsEdits.SHARE)?data.byName.get(SettingsEdits.SHARE).value():"";
        String links=data.byName.containsKey(SettingsEdits.LINKS)?data.byName.get(SettingsEdits.LINKS).value():"";
        for (int i=0;i<data.density.size();i++)
            if (String.valueOf(data.density.get(i)[0]).equals(share) && String.valueOf(data.density.get(i)[1]).equals(links)) return i+1;
        return 0;
    }

    private List<Row> namingRows() {
        var rows=new ArrayList<Row>();
        rows.add(new Row(RoadGame.translated(T+"preset.name"),WHITE,null,null,null));
        rows.add(new Row(null,0,null,null,(x,y,w) -> {
            var box=new EditBox(font,x,y,w,HIGH,RoadGame.translated(T+"preset.name"));
            box.setMaxLength(32);
            box.setValue(name);
            box.setResponder(text -> name=text);
            return box;
        }));
        rows.add(new Row(null,0,(x,y,w) -> button(x,y,w,HIGH,RoadGame.translated(T+"preset.save.button"),() -> {
            String n=name.trim();
            boolean builtIn=data.presets.stream().anyMatch(p -> p.builtIn() && p.name().equalsIgnoreCase(n));
            if (!PRESET_NAME.matcher(n).matches() || builtIn) {
                nameProblem=RoadGame.translated(C+"preset.save_failed",n);
            } else {
                edits.saveAs=n;
                naming=false;
            }
            rebuild();
        }),(x,y,w) -> button(x,y,w,HIGH,RoadGame.translated("gui.cancel"),() -> { naming=false; rebuild(); }),null));
        if (nameProblem!=null) rows.add(new Row(nameProblem,RED,null,null,null));
        rows.add(new Row(RoadGame.translated(T+"preset.save.hint"),GREY,null,null,null));
        return rows;
    }

    // ---- places --------------------------------------------------------------------------------------------

    private List<Row> placesRows() {
        var rows=new ArrayList<Row>();
        boolean fixed=data.explored;
        if (fixed) rows.add(new Row(RoadGame.translated(C+"kind.fixed.hint"),GREY,null,null,null));
        if (mod!=null) {
            rows.add(new Row(null,0,null,null,(x,y,w) -> button(x,y,w,HIGH,RoadGame.translated(T+"places.back",mod),() -> {
                mod=null; page=0; rebuild();
            })));
            var cells=new ArrayList<Cell>();
            for (var s:data.byMod.getOrDefault(mod,List.of())) cells.add((x,y,w) -> {
                String by=edits.listedBy(s);
                String path=s.id().substring(s.id().indexOf(':')+1);
                var b=button(x,y,w,HIGH,RoadGame.translated("options.generic_value",RoadGame.literal(path),onOff(edits.connects(s))),() -> {
                    edits.toggle(s.id()); rebuild();
                });
                b.active=!fixed && (by==null || by.equals(s.id()));
                tooltip(b,by!=null && !by.equals(s.id())?(edits.whitelist()?RoadGame.literal(s.id()+" ("+by+")")
                        :RoadGame.translated(T+"places.off_by",s.id(),by)):RoadGame.literal(s.id()));
                return b;
            });
            for (int i=0;i<cells.size();i+=2) rows.add(new Row(null,0,cells.get(i),i+1<cells.size()?cells.get(i+1):null,null));
            return rows;
        }
        var mode=data.byName.get(SettingsEdits.WHITELIST);
        if (mode!=null) rows.add(new Row(null,0,null,null,keyCell(mode)));
        if (data.byMod.isEmpty()) rows.add(new Row(RoadGame.translated(T+"places.no_registry"),GREY,null,null,null));
        else rows.add(new Row(RoadGame.translated(C+"places.title"),WHITE,null,null,null));
        for (var e:data.byMod.entrySet()) {
            String m=e.getKey();
            int on=0;
            for (var s:e.getValue()) if (edits.connects(s)) on++;
            int count=on;
            rows.add(new Row(null,0,(x,y,w) -> {
                var b=button(x,y,w,HIGH,RoadGame.literal(m+": ").append(RoadGame.translated(C+"places.count",String.valueOf(count),
                        String.valueOf(e.getValue().size()))),() -> { mod=m; page=0; rebuild(); });
                tooltip(b,RoadGame.translated(C+"places.of",m));
                return b;
            },(x,y,w) -> {
                boolean whole=edits.filter().contains(m)==edits.whitelist();
                var b=button(x,y,w,HIGH,RoadGame.translated("options.generic_value",RoadGame.translated(T+"places.whole"),onOff(whole)),() -> {
                    edits.toggle(m); rebuild();
                });
                b.active=!fixed;
                tooltip(b,RoadGame.translated(T+"places.whole.hint",m));
                return b;
            },null));
        }
        var tags=new ArrayList<String>();
        for (String entry:edits.filter()) if (entry.startsWith("#") || data.byMod.isEmpty()) tags.add(entry);
        if (!tags.isEmpty()) {
            var title=edits.whitelist()?"fourwindsroadworks.setting.placesAllowed":T+"places.tags";
            rows.add(new Row(RoadGame.translated(title),WHITE,null,null,null));
            for (String tag:tags) rows.add(entryRow(tag,() -> edits.filter().remove(tag),fixed));
        }
        if (!edits.extra.isEmpty()) {
            rows.add(new Row(RoadGame.translated(C+"places.added"),WHITE,null,null,null));
            for (String entry:new ArrayList<>(edits.extra)) rows.add(entryRow(entry,() -> {
                edits.extra.remove(entry);
                if (edits.whitelist()) edits.allowed.remove(SettingsEdits.id(entry));
            },fixed));
        }
        if (!fixed) {
            rows.add(new Row(RoadGame.translated(T+"places.add"),WHITE,null,null,null));
            rows.add(new Row(null,0,(x,y,w) -> {
                var box=new EditBox(font,x,y,w,HIGH,RoadGame.translated(T+"places.add"));
                box.setMaxLength(200);
                box.setValue(adding);
                box.setResponder(text -> adding=text);
                return box;
            },(x,y,w) -> {
                int half=(w-4)/2;
                add(button(x+half+4,y,w-half-4,HIGH,RoadGame.translated(T+"places.as_landmark"),() -> addPlace(true)));
                return button(x,y,half,HIGH,RoadGame.translated(T+"places.as_village"),() -> addPlace(false));
            },null));
            if (addProblem!=null) rows.add(new Row(addProblem,RED,null,null,null));
        }
        return rows;
    }

    private Row entryRow(String entry,Runnable remove,boolean fixed) {
        return new Row(null,0,(x,y,w) -> {
            var b=button(x,y,w,HIGH,RoadGame.literal(entry),() -> {});
            b.active=false;
            return b;
        },(x,y,w) -> {
            var b=button(x,y,w,HIGH,RoadGame.translated(T+"places.remove"),() -> { remove.run(); rebuild(); });
            b.active=!fixed;
            return b;
        },null);
    }

    private void addPlace(boolean landmark) {
        String id=adding.trim();
        if (id.isEmpty()) return;
        boolean known=id.startsWith("#")?ID.matcher(id.substring(1)).matches()
                :data.allIds.isEmpty()?ID.matcher(id).matches():data.allIds.contains(id);
        if (!known) {
            addProblem=RoadGame.translated(C+"places.unknown",id);
        } else {
            edits.extra.removeIf(e -> SettingsEdits.id(e).equals(id));
            edits.extra.add((landmark?"landmark=":"village=")+id);
            if (edits.whitelist() && !edits.allowed.contains(id)) edits.allowed.add(id);
            adding="";
            addProblem=null;
        }
        rebuild();
    }

    // ---- texts ---------------------------------------------------------------------------------------------

    private static Component onOff(boolean on) { return RoadGame.translated(on?"options.on":"options.off"); }

    static Component name(SettingsData.Key key) {
        String k="fourwindsroadworks.setting."+key.name();
        return Language.getInstance().has(k)?RoadGame.translated(k):RoadGame.literal(key.name());
    }

    private Component label(SettingsData.Key key) { return label(key,edits.value(key.name())); }

    private Component label(SettingsData.Key key,String value) {
        MutableComponent shown=value(key,value);
        if (!value.equals(key.value())) shown=shown.withStyle(ChatFormatting.YELLOW);
        return RoadGame.translated("options.generic_value",name(key),shown);
    }

    private static MutableComponent value(SettingsData.Key key,String value) {
        switch (key.type()) {
            case "flag": return RoadGame.translated(value.equals("true")?"options.on":"options.off");
            case "whole": return RoadGame.literal(PERCENT.contains(key.name())?value+"%":value);
            case "decimal":
                try {
                    double d=Double.parseDouble(value);
                    if (SHARE.contains(key.name())) return RoadGame.literal(Math.round(d*100)+"%");
                    if (TIMES.contains(key.name())) return RoadGame.literal("×"+value);
                } catch (NumberFormatException ignored) {}
                return RoadGame.literal(value);
            default: return RoadGame.literal(value.isEmpty()?"-":value);
        }
    }

    private Component tip(SettingsData.Key key) {
        String k="fourwindsroadworks.setting."+key.name()+".desc";
        MutableComponent tip=Language.getInstance().has(k)?RoadGame.translated(k):RoadGame.literal(key.comment());
        String kind=key.now()?"now":!key.world()?"places":!data.explored?"world":key.stoppable()?"stoppable":"fixed";
        tip.append("\n").append(RoadGame.translated(C+"kind."+kind+".hint").withStyle(ChatFormatting.GRAY));
        tip.append("\n").append(RoadGame.translated(T+"default",value(key,key.fallback())).withStyle(ChatFormatting.GRAY));
        return tip;
    }

    // ---- sliders -------------------------------------------------------------------------------------------

    private static double step(SettingsData.Key key) {
        double range=key.max()-key.min();
        if (key.type().equals("whole")) return range>1000?100:range>=100?5:1;
        return range<=1?0.05:0.1;
    }

    private static double position(SettingsData.Key key,String text) {
        try {
            return Math.max(0,Math.min(1,(Double.parseDouble(text)-key.min())/(key.max()-key.min())));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String fromSlider(SettingsData.Key key,double t) {
        double step=step(key);
        double v=key.min()+Math.round(t*(key.max()-key.min())/step)*step;
        v=Math.max(key.min(),Math.min(key.max(),v));
        if (key.type().equals("whole")) return String.valueOf((int)Math.round(v));
        return String.valueOf(Math.round(v*100)/100.0);
    }

    private final class Slider extends AbstractSliderButton {
        private final DoubleFunction<Component> text;
        private final DoubleConsumer change;

        Slider(int x,int y,int w,int h,double value,DoubleFunction<Component> text,DoubleConsumer change) {
            super(x,y,w,h,text.apply(value),value);
            this.text=text;
            this.change=change;
        }

        @Override protected void updateMessage() { setMessage(text.apply(value)); }
        @Override protected void applyValue() { change.accept(value); }
    }

    // ---- done ----------------------------------------------------------------------------------------------

    private void done() {
        if (edits!=null && edits.any()) {
            var lines=edits.lines();
            switch (mode) {
                case NEW_WORLD -> SettingsLink.forNewWorld(edits.all());
                case TEMPLATE -> SettingsLink.run(null,null,lines);
                case WORLD -> {
                    MinecraftServer server=minecraft.getSingleplayerServer();
                    UUID player=minecraft.player.getUUID();
                    if (server!=null) server.execute(() -> SettingsLink.run(server,player,lines));
                }
                case SERVER -> { for (String line:lines) command(SettingsLink.COMMAND+line); }
                case PREVIEW -> {
                    var session=WorldPreview.shown;
                    if (session!=null) {
                        SettingsLink.run(session.server,null,lines);
                        session.settingsChanged();
                    }
                }
            }
        }
        onClose();
    }

    @Override
    public void onClose() { SettingsGui.show(minecraft,parent); }
}
