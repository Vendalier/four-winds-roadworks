package dev.fourwinds.roads.client;

import java.util.List;
import java.util.Map;

/** Round trips between the Places tab, commands, preview and presets, without a running client. */
public final class SettingsEditsCheck {
    private SettingsEditsCheck() {}

    public static void check() {
        var sheet="V\t1\nH\tworld\t0\ttest\n";
        for (String name:List.of("placesWhitelist","placesAllowed","placesOff","placesExtra")) {
            boolean flag=name.equals("placesWhitelist");
            String value=flag?"false":"";
            sheet+="K\t"+name+"\tWORLD\tBASIC\t"+(flag?"flag":"text")+"\t"+value+"\t"+value+"\t\t\t\t0\tnetwork\t\n";
        }
        var data=SettingsData.parse(sheet);
        var a=new SettingsData.Structure("pack","pack:inn",List.of("#pack:stops"));
        var b=new SettingsData.Structure("pack","pack:tower",List.of());
        var edits=new SettingsEdits(data);
        assert !edits.any() && edits.connects(a);
        edits.toggle(a.id());
        assert !edits.connects(a) && edits.connects(b);
        edits.set("placesWhitelist","true");
        assert !edits.connects(a) && !edits.connects(b);
        edits.toggle("#pack:stops");
        assert edits.connects(a) && !edits.connects(b);
        assert edits.lines().equals(List.of("places off pack:inn","apply placesWhitelist=true","places on #pack:stops"));
        var next=new SettingsEdits(data);
        next.restore(edits.all());
        assert next.whitelist() && next.connects(a) && !next.connects(b);
        next.toggle("pack");
        assert next.connects(a) && next.connects(b);
        next.set("placesWhitelist","false");
        assert !next.connects(a) && next.connects(b);
        next.apply(new SettingsData.Preset("only",false,Map.of("placesWhitelist","true","placesAllowed",b.id())));
        assert !next.connects(a) && next.connects(b);
        assert next.all().get("placesAllowed").equals(b.id());
        next.apply(new SettingsData.Preset("normal",true,Map.of()));
        assert !next.whitelist() && next.connects(a) && !next.any();
    }
}
