package dev.fourwinds.roads;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Presets of the whole network and the five steps of its density: the plain choices the basic settings offer.
 *
 * <p>A preset sets the keys that shape the roads and their roadside ({@link RoadConfig.Kind#WORLD} and
 * {@link RoadConfig.Kind#PLACES}); every such key it does not name goes back to its default, so a preset always gives
 * the same world. The keys that take effect at once (the speed bonus, traders, maps for sale, the rammers) belong to
 * the server, and a preset leaves them alone. The built-in presets come first; players save more as files in
 * {@code config/fourwindsroadworks/presets/<name>.properties}, which a modpack can ship.
 */
final class SettingsPresets {
    /** The built-in presets, by name, each as the keys it sets apart from their defaults. */
    static final Map<String,Map<String,String>> BUILT_IN=new LinkedHashMap<>();
    static {
        BUILT_IN.put("standard",Map.of());
        BUILT_IN.put("sparse",Map.of("crossroadsShare","0","forgottenRoads","0.2"));
        BUILT_IN.put("dense",Map.of("extraLinks","100","forgottenRoads","0.5"));
        BUILT_IN.put("wild",Map.of("crossroadsShare","50","imperialShare","0","roadsideInns","false","crossroadsWells","false",
                "noticeBoards","false","roadLights","false","avenues","false","forgottenRoads","0.7"));
        BUILT_IN.put("imperial",Map.of("extraLinks","65","imperialShare","50","roadLightDensity","1.5"));
        BUILT_IN.put("roadsOnly",Map.of("roadsideInns","false","crossroadsWells","false","noticeBoards","false","waysideShrines","false",
                "passCairns","false","caravanCamps","false","outpostWarnings","false","roadLights","false","avenues","false"));
        BUILT_IN.put("noRoads",Map.of("roads","false"));
    }

    /**
     * The four steps of network density, from very sparse to dense: the share of open country's squares that get a
     * crossroads, and how many links more than the natural neighbours'. Step 2 is the standard network of 0.6.1, which
     * left too many roads ending short of a neighbour; the standard since 0.7.0 is step 3.
     */
    private static final int[][] DENSITY={{50,0},{100,0},{100,65},{100,100}};
    static final int STANDARD_DENSITY=3;

    private static final Pattern NAME=Pattern.compile("[A-Za-z0-9_-]{1,32}");

    private SettingsPresets() {}

    // ---- density ---------------------------------------------------------------------------------------

    /** The density step of the open world (or the file new worlds start with), 1 to 5, or 0 when it is none of them. */
    static int density() {
        int share=RoadConfig.CROSSROADS_SHARE.get(),links=RoadConfig.EXTRA_LINKS.get();
        for (int i=0;i<DENSITY.length;i++) if (DENSITY[i][0]==share && DENSITY[i][1]==links) return i+1;
        return 0;
    }

    /** The keys a density step sets. */
    static Map<String,String> density(int step) {
        int[] d=DENSITY[Math.max(1,Math.min(DENSITY.length,step))-1];
        var out=new LinkedHashMap<String,String>();
        out.put(RoadConfig.CROSSROADS_SHARE.name,String.valueOf(d[0]));
        out.put(RoadConfig.EXTRA_LINKS.name,String.valueOf(d[1]));
        return out;
    }

    static int steps() { return DENSITY.length; }

    // ---- presets ---------------------------------------------------------------------------------------

    /** True when a key belongs in a preset: it shapes the roads or their roadside. */
    static boolean inPreset(RoadConfig.Key<?> key) { return key.kind!=RoadConfig.Kind.NOW; }

    /** Every preset: the built-in ones, then the saved ones, by name. A saved preset never hides a built-in one. */
    static Map<String,Map<String,String>> all() {
        var out=new LinkedHashMap<String,Map<String,String>>(BUILT_IN);
        Path folder=RoadConfig.presetFolder();
        if (!Files.isDirectory(folder)) return out;
        try (Stream<Path> files=Files.list(folder)) {
            for (Path f:(Iterable<Path>)files.sorted()::iterator) {
                String file=f.getFileName().toString();
                if (!file.endsWith(".properties")) continue;
                String name=file.substring(0,file.length()-".properties".length());
                if (out.containsKey(name) || !NAME.matcher(name).matches()) continue;
                try {
                    var read=RoadConfig.properties(Files.readString(f,StandardCharsets.UTF_8));
                    RoadConfig.migrate(read);
                    var values=new LinkedHashMap<String,String>();
                    for (var e:read.entrySet()) {
                        var key=RoadConfig.named(e.getKey());
                        if (key==null || !inPreset(key)) continue;
                        String canon=key.canonical(e.getValue());
                        if (canon==null) RoadConfig.warnOnce("preset "+name+" "+e.getKey(),"The preset "+name+" sets "+e.getKey()+"="+e.getValue()
                                +", which is not "+(key.hint().isEmpty()?"valid":key.hint())+"; it is left out.");
                        else values.put(key.name,canon);
                    }
                    out.put(name,Map.copyOf(values));
                } catch (IOException | RuntimeException e) {
                    RoadConfig.warnOnce("preset "+name,"Could not read the preset "+f+": "+e);
                }
            }
        } catch (IOException e) {
            RoadConfig.warnOnce("presets","Could not list the presets in "+folder+": "+e);
        }
        return out;
    }

    static boolean builtIn(String name) { return BUILT_IN.containsKey(name); }

    /** Every key a preset sets, its default where it names none: the whole state it gives. */
    @SuppressWarnings({"unchecked","rawtypes"})
    static Map<String,String> state(Map<String,String> preset) {
        var out=new LinkedHashMap<String,String>();
        for (RoadConfig.Key key:RoadConfig.all()) {
            if (!inPreset(key)) continue;
            String v=preset.get(key.name);
            out.put(key.name,v!=null?v:key.format(key.fallback));
        }
        return out;
    }

    /** The name of the preset the current values match, or null when they match none. */
    @SuppressWarnings({"unchecked","rawtypes"})
    static String current() {
        var now=new LinkedHashMap<String,String>();
        for (RoadConfig.Key key:RoadConfig.all()) if (inPreset(key)) now.put(key.name,key.format(key.get()));
        for (var e:all().entrySet()) if (state(e.getValue()).equals(now)) return e.getKey();
        return null;
    }

    /** What applying a preset or a density step did: the keys taken, and those a world kept because they are fixed. */
    record Applied(List<String> taken,List<String> fixed,List<String> failed) {
        boolean any() { return !taken.isEmpty(); }
    }

    /**
     * Sets every key of a state: in the open world, following each key's kind, or in the file new worlds start with when
     * {@code template} is true or no world is open.
     */
    @SuppressWarnings({"unchecked","rawtypes"})
    static Applied apply(Map<String,String> state,boolean template) {
        var taken=new ArrayList<String>();
        var fixed=new ArrayList<String>();
        var failed=new ArrayList<String>();
        boolean world=!template && WorldSettings.current()!=null;
        for (var e:state.entrySet()) {
            RoadConfig.Key key=RoadConfig.named(e.getKey());
            if (key==null) continue;
            if (world) {
                var outcome=RoadConfig.set(key,e.getValue(),false);
                if (outcome.done()) taken.add(key.name);
                else if (outcome==RoadConfig.Outcome.FIXED || outcome==RoadConfig.Outcome.CONFIRM) fixed.add(key.name);
                else if (outcome!=RoadConfig.Outcome.UNCHANGED) failed.add(key.name);
            } else {
                if (RoadConfig.template(key).equals(key.canonical(e.getValue()))) continue;
                if (RoadConfig.setTemplate(key,e.getValue())) taken.add(key.name);
                else failed.add(key.name);
            }
        }
        return new Applied(taken,fixed,failed);
    }

    /**
     * Saves the open world's values (or those new worlds start with) as a preset file: every key that shapes the roads
     * or their roadside and is not at its default. Returns the file, or null when the name is not allowed or the file
     * cannot be written.
     */
    @SuppressWarnings({"unchecked","rawtypes"})
    static Path save(String name) {
        if (!NAME.matcher(name).matches() || builtIn(name)) return null;
        var nl=System.lineSeparator();
        var out=new StringBuilder("# A Four Winds Roadworks preset: the keys it sets apart from their defaults. Every other key that").append(nl)
                .append("# shapes the roads or their roadside goes back to its default when the preset is applied.").append(nl);
        for (RoadConfig.Key key:RoadConfig.all()) {
            if (!inPreset(key)) continue;
            Object v=key.get();
            if (v.equals(key.fallback)) continue;
            out.append(key.name).append('=').append(RoadConfig.escape(key.format(v))).append(nl);
        }
        Path file=RoadConfig.presetFolder().resolve(name+".properties");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file,out,StandardCharsets.UTF_8);
            return file;
        } catch (IOException | RuntimeException e) {
            RoadConfig.warnOnce("save preset "+name,"Could not write the preset "+file+": "+e);
            return null;
        }
    }

    /** The lang key of a preset's name; a saved preset is shown by its file name. */
    static String label(String name) { return "fourwindsroadworks.preset."+name.toLowerCase(Locale.ROOT); }
}
