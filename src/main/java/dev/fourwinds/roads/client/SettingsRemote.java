package dev.fourwinds.roads.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.tree.CommandNode;
import dev.fourwinds.roads.SettingsLink;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;

/**
 * Asks a dedicated server for its settings sheet. The server sends it as the suggestions of
 * {@code /fourwinds config sheet ~}, the way the chat asks for suggestions while a command is typed: the game's own
 * packets, the same on every mod loader, and the server checks the player is an operator as for the command itself.
 */
final class SettingsRemote {
    /** Why the server gives no sheet: it has no Four Winds ("none"), an older one ("old"), or the player is no operator. */
    static final class Refused extends RuntimeException {
        final String reason;
        Refused(String reason) {
            super(reason,null,false,false);
            this.reason=reason;
        }
    }

    private SettingsRemote() {}

    @SuppressWarnings({"unchecked","rawtypes"})
    static CompletableFuture<String> ask(Minecraft mc) {
        var connection=mc.getConnection();
        if (connection==null) return refused("failed");
        CommandDispatcher dispatcher=connection.getCommands();
        CommandNode root=dispatcher.getRoot().getChild("fourwinds");
        if (root==null) return refused("none");
        CommandNode config=root.getChild("config");
        if (config==null) return refused("operator");
        if (config.getChild("sheet")==null) return refused("old");
        ParseResults parse=dispatcher.parse(SettingsLink.COMMAND+"sheet "+SettingsLink.SHEET_ASK,connection.getSuggestionsProvider());
        CompletableFuture<Suggestions> asked=dispatcher.getCompletionSuggestions(parse);
        return asked.thenApply(SettingsRemote::join);
    }

    // The parts come back sorted by their four-digit number.
    private static String join(Suggestions suggestions) {
        var parts=new ArrayList<String>();
        for (Suggestion s:suggestions.getList()) {
            String text=s.getText();
            if (text.length()>5 && text.charAt(4)==';') parts.add(text);
        }
        if (parts.isEmpty()) throw new Refused("failed");
        parts.sort(null);
        var out=new StringBuilder();
        for (String part:parts) out.append(part,5,part.length());
        return out.toString();
    }

    private static CompletableFuture<String> refused(String reason) {
        var out=new CompletableFuture<String>();
        out.completeExceptionally(new Refused(reason));
        return out;
    }
}
