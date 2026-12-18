package dev.fourwinds.roads;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Everything the settings screen shows, as plain text: one line per item, its fields separated by tabs. The screen of a
 * single player world reads it from the world's own server; a client on a dedicated server gets it from the server,
 * through the command suggestions of {@code /fourwinds config sheet} ({@link RoadConfigCommand}), so no network
 * channel of each mod loader is needed and an operator with the mod sees the server's settings.
 *
 * <pre>
 * V  1                                  the version of this layout
 * H  world|template  explored(0|1)  file
 * K  name kind tier type value default min max choices stoppable(0|1) section comment
 * D  share,links;share,links;...  standard-step       the steps of network density
 * P  name builtin(0|1) key=value;key=value             a preset: the keys it sets apart from their defaults
 * S  mod id tags                                       a structure roads lead to; tags: the #tags from either destination filter
 * A  id                                                every structure of the world, for checking an added place
 * </pre>
 *
 * Tabs, line ends and backslashes in a field are written as {@code \t}, {@code \n} and {@code \\}.
 */
final class SettingsSheet {
    static final int VERSION=1;

    private SettingsSheet() {}

    @SuppressWarnings({"unchecked","rawtypes"})
    static String write(Reply out) {
        var lines=new StringBuilder();
        line(lines,"V",String.valueOf(VERSION));
        var world=WorldSettings.current();
        line(lines,"H",world!=null?"world":"template",world!=null && world.explored()?"1":"0",
                (world!=null?world.file():RoadConfig.file()).toAbsolutePath().normalize().toString());
        for (RoadConfig.Key key:RoadConfig.all()) {
            String type,min="",max="";
            if (key instanceof RoadConfig.Flag) type="flag";
            else if (key instanceof RoadConfig.Whole whole) { type="whole"; min=String.valueOf(whole.min); max=String.valueOf(whole.max); }
            else if (key instanceof RoadConfig.Decimal decimal) { type="decimal"; min=String.valueOf(decimal.min); max=String.valueOf(decimal.max); }
            else type="text";
            line(lines,"K",key.name,key.kind.name(),key.tier.name(),type,key.format(key.get()),key.format(key.fallback),min,max,
                    String.join(",",(List<String>)key.choices()),key.stoppable()?"1":"0",RoadConfigCommand.section(key.name),key.comment);
        }
        var steps=new ArrayList<String>();
        for (int i=1;i<=SettingsPresets.steps();i++) {
            var d=SettingsPresets.density(i);
            steps.add(d.get(RoadConfig.CROSSROADS_SHARE.name)+","+d.get(RoadConfig.EXTRA_LINKS.name));
        }
        line(lines,"D",String.join(";",steps),String.valueOf(SettingsPresets.STANDARD_DENSITY));
        for (var e:SettingsPresets.all().entrySet()) {
            var pairs=new ArrayList<String>();
            for (var v:new TreeMap<>(e.getValue()).entrySet()) pairs.add(v.getKey()+"="+v.getValue());
            line(lines,"P",e.getKey(),SettingsPresets.builtIn(e.getKey())?"1":"0",String.join(";",pairs));
        }
        if (out.server()!=null) places(lines,out);
        return lines.toString();
    }

    // The structures roads lead to, by mod, and the filter tags each belongs to.
    private static void places(StringBuilder lines,Reply out) {
        var registry=RoadApi.registry(out.server().registryAccess(),RoadApi.STRUCTURE);
        var tagsOf=new LinkedHashMap<String,List<String>>();
        for (String entry:Places.entries(RoadConfig.PLACES_OFF.get()+","+RoadConfig.PLACES_ALLOWED.get())) {
            if (!entry.startsWith("#")) continue;
            for (var h:Places.named(registry,entry)) h.unwrapKey().map(RoadGame::keyId)
                    .ifPresent(id -> tagsOf.computeIfAbsent(id.toString(),k -> new ArrayList<>()).add(entry));
        }
        for (Map.Entry<String,List<String>> mod:RoadConfigCommand.placesByMod(out).entrySet())
            for (String id:mod.getValue()) line(lines,"S",mod.getKey(),id,String.join(",",tagsOf.getOrDefault(id,List.of())));
        var all=new ArrayList<String>();
        for (Object id:registry.keySet()) all.add(id.toString());
        all.sort(null);
        for (String id:all) line(lines,"A",id);
    }

    private static void line(StringBuilder lines,String... fields) {
        for (int i=0;i<fields.length;i++) {
            if (i>0) lines.append('\t');
            lines.append(escape(fields[i]));
        }
        lines.append('\n');
    }

    static String escape(String text) {
        if (text==null) return "";
        return text.replace("\\","\\\\").replace("\t","\\t").replace("\n","\\n").replace("\r","");
    }
}
