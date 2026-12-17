package dev.fourwinds.roads;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.*; // on demand: 1.16.5 has its own Logger, see ports/README.md

/**
 * The settings of the world the server has open, kept in its folder so that no change to the shared config file, a
 * modpack update or another world can move its roads:
 *
 * <ul>
 * <li>{@code data/fourwindsroadworks/settings.properties}: every key and its value, written when the world first
 *     loads with this version, from the file new worlds start with ({@link RoadConfig#template}). A player may edit
 *     it while the world is closed; {@code /fourwinds config} changes it while it is open.
 * <li>{@code explored.txt}: the squares of land the road feature has decorated, one line each, added as they come.
 * <li>{@code changes.txt}: every value a key "for new places" ({@link RoadConfig.Kind#PLACES}) has had, with the
 *     change it took effect at; see {@link SettingsLedger}.
 * </ul>
 *
 * A world made before settings were kept in the world takes a copy of the shared file the first time it loads, so it
 * keeps the roads it had; its land counts as explored wherever its region files hold chunks. A key a newer version
 * adds takes, in such a world, the value the world had before the key existed ({@link RoadConfig.Key#legacy}).
 *
 * <p>Opened at the start of {@code MinecraftServer.createLevels} and closed when the server stops, through
 * {@code WorldSettingsMixin}, so the gameplay keys hold from the first tick, even in a world where no chunk is
 * generated.
 */
final class WorldSettings {
    static final String FOLDER="fourwindsroadworks", FILE="settings.properties", EXPLORED="explored.txt", CHANGES="changes.txt";
    /** The layout of these files. A later version that changes it reads this to move the old files on. */
    static final int LAYOUT=1;
    private static final String LAYOUT_KEY="fourwinds.layout";
    private static final Logger LOG=LoggerFactory.getLogger("Four Winds Roadworks");
    private static final Pattern REGION=Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
    private static volatile WorldSettings current;
    // The settings the create-world screen chose for the next world this game makes (SettingsLink.forNewWorld).
    private static volatile Map<String,String> forNewWorld;

    private final MinecraftServer server;
    final Path folder;
    final boolean existingSettings;
    final SettingsLedger ledger;
    /** The parsed values of this world, by key; see {@link RoadConfig.Key#get}. */
    final ConcurrentHashMap<RoadConfig.Key<?>,Object> values=new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String,String> texts=new ConcurrentHashMap<>();
    private final Object writing=new Object();

    /** The settings of the world the server has open, or null on a client with no world open. */
    static WorldSettings current() { return current; }

    /** Opens the settings of the server's world; nothing when they are open already. */
    static synchronized WorldSettings open(MinecraftServer server) {
        var open=current;
        if (open!=null && open.server==server) return open;
        RoadConfig.load();
        WorldSettings made;
        try {
            made=new WorldSettings(server);
        } catch (IOException | RuntimeException e) {
            // The world's folder cannot be read or written: the shared file holds for this run, as before 0.7.
            LOG.error("Could not read or write the Four Winds Roadworks settings of this world; the shared settings apply",e);
            current=null;
            return null;
        }
        current=made;
        return made;
    }

    static void forNewWorld(Map<String,String> texts) { forNewWorld=texts==null?null:Map.copyOf(texts); }

    static Map<String,String> forNewWorld() { return forNewWorld; }

    /** Closes the settings of a server that stops, so a client back at the title screen reads the shared file again. */
    static synchronized void close(MinecraftServer server) {
        if (current!=null && current.server==server) current=null;
    }

    /** Marks the land of a chunk the road feature is decorating as explored. Called before any setting is read. */
    static void explored(ServerLevel level,int chunkX,int chunkZ) {
        var world=current;
        if (world==null || world.server!=level.getServer()) world=open(level.getServer());
        if (world!=null) world.ledger.explore(chunkX<<4,chunkZ<<4);
    }

    private WorldSettings(MinecraftServer server) throws IOException {
        this.server=server;
        Path root=server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        folder=root.resolve("data").resolve(FOLDER);
        boolean creating=!server.getWorldData().overworldData().isInitialized();
        Files.createDirectories(folder);
        ledger=new SettingsLedger(new Store());

        Path file=folder.resolve(FILE);
        existingSettings=!Files.notExists(file);
        boolean existed=Files.isRegularFile(file);
        var read=new HashMap<String,String>();
        var missing=new ArrayList<RoadConfig.Key<?>>();
        if (existed) {
            read.putAll(RoadConfig.properties(Files.readString(file,StandardCharsets.UTF_8)));
            var moved=RoadConfig.migrate(read);
            for (var key:RoadConfig.all()) if (!read.containsKey(key.name) || moved.contains(key.name)) missing.add(key);
        }
        // A world being made takes the settings its create-world screen chose, if any, in place of the shared file's.
        var chosen=creating && !existed?forNewWorld:null;
        if (chosen!=null) forNewWorld=null;
        for (var key:RoadConfig.all()) {
            String text=read.get(key.name);
            if (text==null && chosen!=null && chosen.containsKey(key.name)) text=key.canonical(chosen.get(key.name));
            // A 0.6.1 save predates per-world settings. Never opt its existing roads into the new layout.
            if (text==null && !creating && key.kind==RoadConfig.Kind.WORLD && !key.legacy().equals(key.fallback))
                text=legacyText(key);
            if (text==null) text=existed && !creating?forOldWorld(key):RoadConfig.template(key);
            texts.put(key.name,text);
        }

        // The land explored so far. A world made before 0.7, or one whose list was lost, counts the land its region
        // files hold, so nothing already built is ever taken for new land.
        Path explored=folder.resolve(EXPLORED);
        if (Files.isRegularFile(explored)) readExplored(explored);
        else if (!creating) seedExplored(root,explored);
        Path changes=folder.resolve(CHANGES);
        if (Files.isRegularFile(changes)) readChanges(changes);

        for (var key:RoadConfig.all()) {
            if (key.kind!=RoadConfig.Kind.PLACES) continue;
            String text=texts.get(key.name);
            String latest=ledger.latest(key.name);
            if (latest==null) {
                // A key new to an explored world: the explored land keeps what it had before the key existed.
                boolean added=existed && !creating && missing.contains(key) && !read.containsKey(key.name);
                if (added) {
                    ledger.begin(key.name,legacyText(key));
                    ledger.change(key.name,text);
                } else ledger.begin(key.name,text);
            } else if (!latest.equals(text)) {
                LOG.info("{}={} was changed in {} while the world was closed; it applies to the land not explored yet",key.name,text,file);
                ledger.change(key.name,text);
            }
        }

        if (!existed) {
            writeAll(file);
            LOG.info(creating?"Settings of this new world written to {}":"Settings of this world (made before they were kept in the world) copied to {}",file);
        } else if (!missing.isEmpty()) append(file,missing);
        LOG.info("Four Winds Roadworks settings of this world: {} squares of land explored, {} changes for new places",
                ledger.exploredCount(),ledger.epoch());
    }

    // The text an existing world gets for a key its file lacks: the value it had before the key existed, for a key
    // that shapes the roads; the shared file's value for the others.
    @SuppressWarnings({"unchecked","rawtypes"})
    private static String forOldWorld(RoadConfig.Key key) {
        return key.kind==RoadConfig.Kind.WORLD?legacyText(key):RoadConfig.template(key);
    }

    @SuppressWarnings({"unchecked","rawtypes"})
    private static String legacyText(RoadConfig.Key key) { return key.format(key.legacy()); }

    // ---- values -----------------------------------------------------------------------------------------

    /** The text of a key in this world. */
    String text(String name) { return texts.get(name); }

    /** The text of a key of the kind PLACES for something covering this box. */
    String textAt(String name,int minX,int minZ,int maxX,int maxZ) {
        String v=ledger.valueAt(name,minX,minZ,maxX,maxZ);
        return v!=null?v:texts.get(name);
    }

    /** True once the road feature has decorated a chunk of this world: the network is fixed from then on. */
    boolean explored() { return ledger.anyExplored(); }

    /** The settings file of this world. */
    Path file() { return folder.resolve(FILE); }

    /** Sets one key in this world, following its kind; see {@link RoadConfig#set}. */
    @SuppressWarnings({"unchecked","rawtypes"})
    synchronized RoadConfig.Outcome set(RoadConfig.Key key,String text,boolean confirmed) {
        String canon=key.canonical(text);
        if (canon==null) return RoadConfig.Outcome.INVALID;
        if (canon.equals(texts.get(key.name))) return RoadConfig.Outcome.UNCHANGED;
        RoadConfig.Outcome outcome=switch (key.kind) {
            case NOW -> RoadConfig.Outcome.NOW;
            case PLACES -> RoadConfig.Outcome.NEW_PLACES;
            case WORLD -> !explored()?RoadConfig.Outcome.PLANNED_AGAIN
                    :!key.stoppable()?RoadConfig.Outcome.FIXED:confirmed?RoadConfig.Outcome.STOPPED:RoadConfig.Outcome.CONFIRM;
        };
        if (!outcome.done()) return outcome;
        try {
            writeKey(key,canon);
        } catch (IOException | RuntimeException e) {
            RoadConfig.warnOnce("world set "+key.name,"Could not write "+key.name+" to "+file()+": "+e);
            return RoadConfig.Outcome.FAILED;
        }
        if (key.kind==RoadConfig.Kind.PLACES) ledger.change(key.name,canon);
        texts.put(key.name,canon);
        values.remove(key);
        // Plans worked out with the old value are dropped, and made again as the land is explored.
        if (key.kind!=RoadConfig.Kind.NOW) RoadNetwork.forgetAll();
        return outcome;
    }

    // ---- files ------------------------------------------------------------------------------------------

    @SuppressWarnings({"unchecked","rawtypes"})
    private void writeAll(Path file) throws IOException {
        String nl=System.lineSeparator();
        var out=new StringBuilder();
        out.append("# Four Winds Roadworks: the settings of this world. Change them here while the world is closed, or with").append(nl)
           .append("# /fourwinds config while it is open. Each key says when a change takes effect:").append(nl)
           .append("# - at once;").append(nl)
           .append("# - for the places on land not explored yet: an inn, a well or a light that may already stand in part").append(nl)
           .append("#   keeps the value it was built with (explored.txt and changes.txt keep track of that);").append(nl)
           .append("# - keys that shape the road network are fixed once land is explored: a change here would move the").append(nl)
           .append("#   roads of the land not explored yet, and they would no longer meet the roads already built.").append(nl)
           .append(LAYOUT_KEY).append('=').append(LAYOUT).append(nl);
        for (RoadConfig.Key key:RoadConfig.all()) RoadConfig.entry(out,key,texts.get(key.name));
        replace(file,out.toString());
    }

    @SuppressWarnings({"unchecked","rawtypes"})
    private void append(Path file,List<RoadConfig.Key<?>> keys) throws IOException {
        synchronized (writing) {
            String text=Files.readString(file,StandardCharsets.UTF_8);
            var out=new StringBuilder(text.isEmpty() || text.endsWith("\n")?"":System.lineSeparator());
            for (RoadConfig.Key key:keys) RoadConfig.entry(out,key,texts.get(key.name));
            Files.writeString(file,out,StandardCharsets.UTF_8,StandardOpenOption.APPEND);
        }
    }

    @SuppressWarnings("rawtypes")
    private void writeKey(RoadConfig.Key key,String text) throws IOException {
        synchronized (writing) {
            Path file=file();
            var lines=new ArrayList<String>(Files.isRegularFile(file)?Files.readAllLines(file,StandardCharsets.UTF_8):List.of());
            String line=key.name+"="+RoadConfig.escape(text);
            if (!RoadConfig.replaceLine(lines,key.name,line)) lines.add(line);
            replace(file,String.join(System.lineSeparator(),lines)+System.lineSeparator());
        }
    }

    // Writes a file whole, through a file beside it, so a crash never leaves half of it.
    private static void replace(Path file,String text) throws IOException {
        Path next=file.resolveSibling(file.getFileName()+".new");
        Files.writeString(next,text,StandardCharsets.UTF_8);
        try { Files.move(next,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE); }
        catch (IOException e) { Files.move(next,file,StandardCopyOption.REPLACE_EXISTING); }
    }

    private void readExplored(Path file) throws IOException {
        for (String line:Files.readAllLines(file,StandardCharsets.UTF_8)) {
            String[] p=line.trim().split("\\s+");
            if (p.length!=3) continue;
            try { ledger.loadExplored(Integer.parseInt(p[0]),Integer.parseInt(p[1]),Integer.parseInt(p[2])); }
            catch (NumberFormatException ignored) {}
        }
    }

    private void readChanges(Path file) throws IOException {
        for (String line:Files.readAllLines(file,StandardCharsets.UTF_8)) {
            line=line.trim();
            int space=line.indexOf(' '),equals=line.indexOf('=');
            if (line.startsWith("#") || space<1 || equals<space) continue;
            try {
                int at=Integer.parseInt(line.substring(0,space));
                String name=line.substring(space+1,equals).trim();
                var key=RoadConfig.named(name);
                if (key!=null) ledger.loadChange(at,key.name,line.substring(equals+1));
            } catch (NumberFormatException ignored) {}
        }
    }

    // Each region file that holds a chunk covers four squares of land.
    private void seedExplored(Path root,Path file) throws IOException {
        Path region=null;
        for (Path p:new Path[]{root.resolve("region"),root.resolve("dimensions").resolve("minecraft").resolve("overworld").resolve("region")})
            if (Files.isDirectory(p)) { region=p; break; }
        var out=new StringBuilder();
        int per=512/SettingsLedger.CELL;
        if (region!=null) try (Stream<Path> files=Files.list(region)) {
            for (Path f:(Iterable<Path>)files::iterator) {
                var m=REGION.matcher(f.getFileName().toString());
                if (!m.matches() || size(f)==0) continue;
                int rx=Integer.parseInt(m.group(1)),rz=Integer.parseInt(m.group(2));
                for (int dx=0;dx<per;dx++) for (int dz=0;dz<per;dz++) {
                    ledger.loadExplored(rx*per+dx,rz*per+dz,0);
                    out.append(rx*per+dx).append(' ').append(rz*per+dz).append(" 0").append(System.lineSeparator());
                }
            }
        }
        Files.writeString(file,out,StandardCharsets.UTF_8);
        LOG.info("This world was explored before 0.7: {} squares of land counted from its region files",ledger.exploredCount());
    }

    private static long size(Path file) {
        try { return Files.size(file); } catch (IOException e) { return 1; }
    }

    // Appends what the ledger learns, line by line as it comes: a square is written before any chunk of it is saved,
    // so a crash of the game never leaves built land counted as new.
    private final class Store implements SettingsLedger.Store {
        @Override public void explored(int cellX,int cellZ,int epoch) {
            line(EXPLORED,cellX+" "+cellZ+" "+epoch);
        }

        @Override public void changed(int epoch,String key,String value) {
            line(CHANGES,epoch+" "+key+"="+value);
        }

        private void line(String name,String line) {
            synchronized (writing) {
                try {
                    Files.writeString(folder.resolve(name),line+System.lineSeparator(),StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE,StandardOpenOption.APPEND);
                } catch (IOException e) {
                    RoadConfig.warnOnce("ledger "+name,"Could not write "+folder.resolve(name)+": "+e);
                }
            }
        }
    }

    /** Every key and its text in this world, in the order declared. */
    Map<String,String> texts() {
        var out=new java.util.LinkedHashMap<String,String>();
        for (var key:RoadConfig.all()) out.put(key.name,texts.get(key.name));
        return out;
    }
}
