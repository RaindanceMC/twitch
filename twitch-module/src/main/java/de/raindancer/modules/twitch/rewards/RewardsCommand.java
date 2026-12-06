package de.raindancer.modules.twitch.rewards;

import de.raindancer.core.ui.messages.Messages;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** {@code /twitch rewards …} and {@code /twitch hushkey …}; the caller has checked the admin permission. */
public final class RewardsCommand {

    private RewardsCommand() {
    }

    public static void rewards(Messages messages, StreamRewards rewards, CommandSender sender, String[] args) {
        String what = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "status";
        String id = args.length > 2 ? args[2] : "";
        switch (what) {
            case "status", "list" -> status(messages, rewards, sender);
            case "on", "off" -> {
                if (id.isEmpty() || rewards.status().book().byId(id).isEmpty()) {
                    messages.send(sender, "twitch.rewards.unknown", "id", id);
                    return;
                }
                rewards.async(() -> messages.send(sender, rewards.setEnabled(id, what.equals("on"))
                        ? "twitch.rewards.switched" : "twitch.rewards.failed", "id", id, "state", what));
            }
            case "test" -> {
                if (!(sender instanceof Player player)) {
                    messages.send(sender, "twitch.rewards.players-only");
                } else if (!rewards.test(id, player)) {
                    messages.send(sender, "twitch.rewards.unknown", "id", id);
                } else {
                    messages.send(sender, "twitch.rewards.tested", "id", id);
                }
            }
            case "reload" -> rewards.async(() -> {
                rewards.reload();
                messages.send(sender, "twitch.rewards.reloaded");
            });
            default -> messages.send(sender, "twitch.rewards.usage");
        }
    }

    private static void status(Messages messages, StreamRewards rewards, CommandSender sender) {
        var s = rewards.status();
        messages.send(sender, "twitch.rewards.status", "enabled", yes(s.enabled()), "key", yes(s.key()),
                "feed", s.feedUp() ? "connected" : s.feedError().isEmpty() ? "not connected" : s.feedError(),
                "live", yes(s.live()), "here", yes(s.streamerHere()), "offered", yes(s.available()));
        for (RewardDef r : s.book().rewards()) {
            messages.send(sender, "twitch.rewards.entry", "id", r.id(), "title", r.title(), "cost", r.cost(),
                    "state", r.enabled() ? "on" : "off");
        }
        if (!s.book().problems().isEmpty()) {
            messages.send(sender, "twitch.rewards.problems", "count", s.book().problems().size());
        }
    }

    /** Console only: a key typed in the game ends up in the server log and the chat history. */
    public static void hushKey(Messages messages, StreamRewards rewards, CommandSender sender, String[] args) {
        if (!(sender instanceof ConsoleCommandSender || sender instanceof RemoteConsoleCommandSender)) {
            messages.send(sender, "twitch.hushkey.console-only");
        } else if (args.length == 2 && args[1].equalsIgnoreCase("clear")) {
            rewards.async(() -> messages.send(sender, rewards.clearKey() ? "twitch.hushkey.cleared" : "twitch.rewards.failed"));
        } else if (args.length != 2 || !HushTool.looksLikeKey(args[1])) {
            messages.send(sender, "twitch.hushkey.invalid");
        } else {
            rewards.async(() -> messages.send(sender, rewards.setKey(args[1]) ? "twitch.hushkey.stored" : "twitch.rewards.failed"));
        }
    }

    public static List<String> suggest(StreamRewards rewards, String[] args) {
        if (args.length == 2) {
            return List.of("status", "on", "off", "test", "reload");
        }
        if (args.length == 3 && List.of("on", "off", "test").contains(args[1].toLowerCase(Locale.ROOT))) {
            return rewards.status().book().rewards().stream().map(RewardDef::id).toList();
        }
        return List.of();
    }

    private static String yes(boolean value) {
        return value ? "yes" : "no";
    }
}
