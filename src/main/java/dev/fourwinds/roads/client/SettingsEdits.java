package dev.fourwinds.roads.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The changes made on the settings screen and not yet sent: new values of the keys, the places left out or added,
 * a confirmed switch of the roads and a preset to save. {@link #lines} turns them into the words of
 * {@code /fourwinds config}.
 */
final class SettingsEdits {
    static final String WHITELIST="placesWhitelist", ALLOWED="placesAllowed";
    static final String PLACES_OFF="placesOff", PLACES_EXTRA="placesExtra", ROADS="roads";
    static final String SHARE="crossroadsShare", LINKS="extraLinks";
    /** The longest line sent: a command of the game takes 256 characters with its slash and "fourwinds config ". */
    private static final int LINE=220;

    final SettingsData data;
    final Map<String,String> values=new LinkedHashMap<>();
    final List<String> off, allowed, extra;
    /** The roads were switched in a world with explored land, after the screen asked. */
    boolean roadsConfirmed;
    String saveAs;

    SettingsEdits(SettingsData data) {
        this.data=data;
        for (var key:data.keys) values.put(key.name(),key.value());
        allowed=new ArrayList<>(entries(values.get(ALLOWED)));
        off=new ArrayList<>(entries(values.get(PLACES_OFF)));
        extra=new ArrayList<>(entries(values.get(PLACES_EXTRA)));
    }

    static List<String> entries(String text) {
        var out=new ArrayList<String>();
        if (text!=null) for (String e:text.split(",")) if (!e.isBlank()) out.add(e.trim());
        return out;
    }

    String value(String name) { return values.get(name); }

    boolean changed(String name) {
        var key=data.byName.get(name);
        return key!=null && !Objects.equals(key.value(),values.get(name));
    }

    /** True when the key cannot change in this world: it shapes the network and land is explored. */
    boolean fixed(SettingsData.Key key) {
        return key.world() && data.explored && !key.stoppable();
    }

    void set(String name,String text) { if (values.containsKey(name)) values.put(name,text); }

    /** Takes back the values chosen for the new world, when the screen opens again from the create-world screen. */
    void restore(Map<String,String> chosen) {
        chosen.forEach(this::set);
        if (chosen.containsKey(ALLOWED)) { allowed.clear(); allowed.addAll(entries(chosen.get(ALLOWED))); }
        if (chosen.containsKey(PLACES_OFF)) { off.clear(); off.addAll(entries(chosen.get(PLACES_OFF))); }
        if (chosen.containsKey(PLACES_EXTRA)) { extra.clear(); extra.addAll(entries(chosen.get(PLACES_EXTRA))); }
    }

    // ---- density and presets -----------------------------------------------------------------------------

    /** The density step of the values, 1 to 5, or 0 when they are none of the steps. */
    int density() {
        String share=values.get(SHARE),links=values.get(LINKS);
        for (int i=0;i<data.density.size();i++) {
            int[] d=data.density.get(i);
            if (String.valueOf(d[0]).equals(share) && String.valueOf(d[1]).equals(links)) return i+1;
        }
        return 0;
    }

    void density(int step) {
        int[] d=data.density.get(Math.max(1,Math.min(data.density.size(),step))-1);
        set(SHARE,String.valueOf(d[0]));
        set(LINKS,String.valueOf(d[1]));
    }

    /** The whole state a preset gives: every key of the roads and their roadside, its default where it names none. */
    Map<String,String> state(SettingsData.Preset preset) {
        var out=new LinkedHashMap<String,String>();
        for (var key:data.keys) if (!key.now()) out.put(key.name(),preset.values().getOrDefault(key.name(),key.fallback()));
        return out;
    }

    /** The preset the values match, or null. */
    SettingsData.Preset preset() {
        for (var p:data.presets) {
            boolean same=true;
            for (var e:state(p).entrySet()) {
                String now=e.getKey().equals(ALLOWED)?String.join(",",allowed):e.getKey().equals(PLACES_OFF)?String.join(",",off):e.getKey().equals(PLACES_EXTRA)?String.join(",",extra)
                        :values.get(e.getKey());
                if (!e.getValue().equals(now)) { same=false; break; }
            }
            if (same) return p;
        }
        return null;
    }

    /** Takes a preset's values, but not those this world keeps: the network of an explored world, and the roads. */
    void apply(SettingsData.Preset preset) {
        for (var e:state(preset).entrySet()) {
            var key=data.byName.get(e.getKey());
            if (key==null || (key.world() && data.explored)) continue;
            if (key.name().equals(PLACES_OFF)) { off.clear(); off.addAll(entries(e.getValue())); }
            else if (key.name().equals(ALLOWED)) { allowed.clear(); allowed.addAll(entries(e.getValue())); }
            else if (key.name().equals(PLACES_EXTRA)) { extra.clear(); extra.addAll(entries(e.getValue())); }
            else values.put(key.name(),e.getValue());
        }
    }

    // ---- places ------------------------------------------------------------------------------------------

    boolean whitelist() { return Boolean.parseBoolean(value(WHITELIST)); }
    List<String> filter() { return whitelist()?allowed:off; }

    /** A whole mod or tag takes precedence over an individual selection. */
    String listedBy(SettingsData.Structure s) {
        var list=filter();
        if (list.contains(s.mod())) return s.mod();
        for (String tag:s.tags()) if (list.contains(tag)) return tag;
        return list.contains(s.id())?s.id():null;
    }

    boolean connects(SettingsData.Structure s) { return (listedBy(s)!=null)==whitelist(); }

    void toggle(String entry) {
        if (!filter().remove(entry)) filter().add(entry);
    }

    private List<String> original(String name) {
        var key=data.byName.get(name);
        return entries(key==null?null:key.value());
    }

    private void changes(List<String> out,boolean include) {
        var before=original(include?ALLOWED:PLACES_OFF);
        var after=include?allowed:off;
        for (String e:before) if (!after.contains(e)) out.add((include?"places off ":"places on ")+e);
        for (String e:after) if (!before.contains(e)) out.add((include?"places on ":"places off ")+e);
    }

    // ---- what to send ------------------------------------------------------------------------------------

    private static boolean list(String name) {
        return name.equals(ALLOWED) || name.equals(PLACES_OFF) || name.equals(PLACES_EXTRA);
    }

    boolean any() {
        if (roadsConfirmed || saveAs!=null) return true;
        for (var key:data.keys) if (!list(key.name()) && changed(key.name())) return true;
        return !off.equals(original(PLACES_OFF)) || !allowed.equals(original(ALLOWED)) || !extra.equals(original(PLACES_EXTRA));
    }

    /** The changes in the words of {@code /fourwinds config}, in the order they are to be made. */
    List<String> lines() {
        var out=new ArrayList<String>();
        // "places on/off" edits the currently active list. Flush the old list before switching modes.
        if (changed(WHITELIST)) changes(out,!whitelist());
        var line=new StringBuilder();
        String confirm=null;
        for (var key:data.keys) {
            String name=key.name();
            if (list(name) || !changed(name)) continue;
            if (name.equals(ROADS) && data.explored) {
                if (roadsConfirmed) confirm="confirm "+ROADS+" "+values.get(ROADS);
                continue;
            }
            String pair=name+"="+values.get(name);
            if (line.length()>0 && line.length()+1+pair.length()>LINE) { out.add("apply "+line); line.setLength(0); }
            if (line.length()>0) line.append(' ');
            line.append(pair);
        }
        if (line.length()>0) out.add("apply "+line);
        if (confirm!=null) out.add(confirm);
        var oldExtra=original(PLACES_EXTRA);
        for (String e:oldExtra) if (!extra.contains(e)) out.add("places remove "+id(e));
        for (String e:extra) if (!oldExtra.contains(e)) out.add("places add "+(e.startsWith("village=")?"village ":"landmark ")+id(e));
        changes(out,whitelist());
        if (saveAs!=null) out.add("preset save "+saveAs);
        return out;
    }

    /** Every value, for the world being created: the places as the screen left them. */
    Map<String,String> all() {
        var out=new LinkedHashMap<>(values);
        if (out.containsKey(ALLOWED)) out.put(ALLOWED,String.join(",",allowed));
        if (out.containsKey(PLACES_OFF)) out.put(PLACES_OFF,String.join(",",off));
        if (out.containsKey(PLACES_EXTRA)) out.put(PLACES_EXTRA,String.join(",",extra));
        return out;
    }

    /** The structure or #tag of an added place, without its village= or landmark=. */
    static String id(String entry) {
        int eq=entry.indexOf('=');
        return eq<0?entry:entry.substring(eq+1);
    }
}
