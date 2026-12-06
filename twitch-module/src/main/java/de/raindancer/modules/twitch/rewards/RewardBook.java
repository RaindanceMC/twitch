package de.raindancer.modules.twitch.rewards;

import de.raindancer.core.content.actions.PlayerActions;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** The rewards of rewards.yml, read again whenever the document changes. A broken reward is left out and named. */
public record RewardBook(List<RewardDef> rewards, List<String> problems) {

    public static final RewardBook EMPTY = new RewardBook(List.of(), List.of());

    public static final String TEMPLATE = """
            # Channel point rewards that act on the streamer in the game. Changes apply without a restart: Twitch is
            # updated within a minute. Pause a reward with enabled: false rather than deleting it, so Twitch hides it too.
            # Text knows {player} (the streamer) and {viewer} (who redeemed). Actions: attribute (multiply, seconds),
            # potion (amplifier, seconds), sound (volume, pitch, behind), shuffle-inventory, message, actionbar,
            # title (subtitle), command (one or a list, run by the console; with seconds and undo, the undo list runs
            # when the time is up, and at once if the server stops before). A crash skips undo, so keep undos to
            # things that may be left behind once. The adventure example below shows a chain with undo.
            rewards:
              no-jump:
                title: No jump
                cost: 500
                cooldown-seconds: 600
                prompt: "{player} cannot jump for 2 minutes."
                enabled: true
                actions:
                  - attribute: jump_strength
                    multiply: 0
                    seconds: 120
                  - actionbar: "<gray>No jumping for 2 minutes. Thanks, <white>{viewer}</white>."
              shuffle:
                title: Inventory shuffle
                cost: 1000
                cooldown-seconds: 900
                prompt: "Mixes up {player}'s inventory. Nothing is lost."
                enabled: true
                actions:
                  - shuffle-inventory: true
                  - title: "<light_purple>Shuffled"
                    subtitle: "<gray>by <white>{viewer}"
              tiny:
                title: Tiny mode
                cost: 500
                cooldown-seconds: 600
                prompt: "{player} shrinks for 2 minutes."
                enabled: true
                actions:
                  - attribute: scale
                    multiply: 0.4
                    seconds: 120
                  - actionbar: "<gray>Tiny for 2 minutes, by <white>{viewer}</white>."
              creeper:
                title: Creeper hiss
                cost: 200
                cooldown-seconds: 300
                prompt: "A creeper hisses right behind {player}. Only the sound."
                enabled: true
                actions:
                  - sound: entity.creeper.primed
                    behind: 1.5
              lights-out:
                title: Lights out
                cost: 300
                cooldown-seconds: 300
                prompt: "Darkness for {player} for 15 seconds."
                enabled: true
                actions:
                  - potion: darkness
                    seconds: 15
                  - actionbar: "<gray>Lights out, by <white>{viewer}</white>."
              low-gravity:
                title: Low gravity
                cost: 300
                cooldown-seconds: 300
                prompt: "{player} floats for 30 seconds."
                enabled: true
                actions:
                  - attribute: gravity
                    multiply: 0.3
                    seconds: 30
                  - attribute: safe_fall_distance
                    multiply: 10
                    seconds: 30
                  - actionbar: "<gray>Low gravity for 30 seconds, by <white>{viewer}</white>."
              speed:
                title: Speed rush
                cost: 200
                cooldown-seconds: 300
                prompt: "{player} runs much faster for 30 seconds."
                enabled: true
                actions:
                  - potion: speed
                    amplifier: 2
                    seconds: 30
                  - actionbar: "<gray>Speed rush, by <white>{viewer}</white>."
              adventure:
                title: Hands off
                cost: 800
                cooldown-seconds: 900
                prompt: "{player} cannot break or place blocks for 60 seconds."
                enabled: false
                actions:
                  - command:
                      - "gamemode adventure {player}"
                    seconds: 60
                    undo:
                      - "gamemode survival {player}"
                  - actionbar: "<gray>Hands off for 60 seconds, by <white>{viewer}</white>."
            """;

    public static RewardBook read(YamlConfiguration doc) {
        ConfigurationSection section = doc.getConfigurationSection("rewards");
        if (section == null) {
            return EMPTY;
        }
        List<RewardDef> rewards = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        Set<String> titles = new HashSet<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection r = section.getConfigurationSection(id);
            if (r == null) {
                problems.add(id + ": not a reward");
                continue;
            }
            String title = r.getString("title", "").strip();
            if (title.isEmpty() || title.length() > 45) {
                problems.add(id + ": needs a title of 1 to 45 characters");
                continue;
            }
            if (!titles.add(title.toLowerCase(Locale.ROOT))) {
                problems.add(id + ": another reward already has the title '" + title + "'");
                continue;
            }
            var parsed = PlayerActions.parse(r.getMapList("actions"));
            parsed.problems().forEach(p -> problems.add(id + ": " + p));
            if (parsed.actions().isEmpty()) {
                problems.add(id + ": does nothing (no working actions)");
                continue;
            }
            rewards.add(new RewardDef(id, title, Math.clamp(r.getInt("cost", 100), 1, 1_000_000),
                    Math.clamp(r.getInt("cooldown-seconds", 300), 0, 604_800), r.getString("prompt", "").strip(),
                    r.getBoolean("enabled", true), parsed.actions()));
        }
        return new RewardBook(List.copyOf(rewards), List.copyOf(problems));
    }

    public Optional<RewardDef> find(String title) {
        String wanted = title == null ? "" : title.strip().toLowerCase(Locale.ROOT);
        return rewards.stream().filter(r -> r.title().toLowerCase(Locale.ROOT).equals(wanted)).findFirst();
    }

    public Optional<RewardDef> byId(String id) {
        return rewards.stream().filter(r -> r.id().equalsIgnoreCase(id)).findFirst();
    }
}
