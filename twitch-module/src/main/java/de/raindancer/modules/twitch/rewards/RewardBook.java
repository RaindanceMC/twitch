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
              yeet:
                title: Yeet
                cost: 400
                cooldown-seconds: 300
                prompt: "Launches {player} into the air. What goes up must come down."
                enabled: true
                actions:
                  - potion: levitation
                    amplifier: 9
                    seconds: 1
                  - title: "<gold>YEET"
                    subtitle: "<gray>by <white>{viewer}"
              speed:
                title: Speed 30
                cost: 400
                cooldown-seconds: 300
                prompt: "{player} runs at Speed 30 for 30 seconds."
                enabled: true
                actions:
                  - attribute: movement_speed
                    multiply: 7
                    seconds: 30
                  - title: "<yellow>Speed 30"
                    subtitle: "<gray>by <white>{viewer}"
              moon-boots:
                title: Moon boots
                cost: 300
                cooldown-seconds: 300
                prompt: "{player} jumps really high for 60 seconds."
                enabled: true
                actions:
                  - attribute: jump_strength
                    multiply: 2.5
                    seconds: 60
                  - attribute: safe_fall_distance
                    multiply: 10
                    seconds: 60
                  - actionbar: "<gray>Moon boots for 60 seconds, by <white>{viewer}</white>."
              freeze:
                title: Freeze
                cost: 400
                cooldown-seconds: 600
                prompt: "{player} cannot move for 8 seconds."
                enabled: true
                actions:
                  - attribute: movement_speed
                    multiply: 0
                    seconds: 8
                  - attribute: jump_strength
                    multiply: 0
                    seconds: 8
                  - sound: block.glass.break
                  - title: "<aqua>Frozen"
                    subtitle: "<gray>by <white>{viewer}"
              drunk:
                title: Drunk mode
                cost: 300
                cooldown-seconds: 300
                prompt: "{player}'s world wobbles for 20 seconds."
                enabled: true
                actions:
                  - potion: nausea
                    seconds: 20
                  - potion: slowness
                    seconds: 20
                  - actionbar: "<gray>Wobbly for 20 seconds, by <white>{viewer}</white>."
              jumpscare:
                title: Warden jumpscare
                cost: 500
                cooldown-seconds: 600
                prompt: "Sudden darkness and a Warden roar behind {player}. Only the sound."
                enabled: true
                actions:
                  - potion: darkness
                    seconds: 5
                  - sound: entity.warden.roar
                    behind: 2
                  - sound: entity.warden.sonic_boom
                    behind: 2
                    volume: 0.6
              fake-tnt:
                title: Fake TNT
                cost: 400
                cooldown-seconds: 600
                prompt: "A lit TNT hisses next to {player}. It goes boom, but breaks nothing."
                enabled: true
                actions:
                  - sound: entity.tnt.primed
                    behind: 1
                  - command:
                      - "execute at {player} run particle minecraft:smoke ~ ~1 ~ 0.3 0.3 0.3 0.01 20"
                    seconds: 4
                    undo:
                      - "execute at {player} run playsound minecraft:entity.generic.explode hostile {player} ~ ~ ~ 1 1"
                      - "execute at {player} run particle minecraft:explosion_emitter ~ ~1 ~ 0 0 0 0 1"
              about-face:
                title: About face
                cost: 150
                cooldown-seconds: 120
                prompt: "Spins {player} around."
                enabled: true
                actions:
                  - command: "execute as {player} at @s run tp @s ~ ~ ~ ~180 ~"
                  - actionbar: "<gray>Turned around by <white>{viewer}</white>."
              tired-arms:
                title: Tired arms
                cost: 300
                cooldown-seconds: 300
                prompt: "{player} mines very slowly for 30 seconds."
                enabled: true
                actions:
                  - potion: mining_fatigue
                    amplifier: 1
                    seconds: 30
                  - actionbar: "<gray>Tired arms for 30 seconds, by <white>{viewer}</white>."
              party:
                title: Party time
                cost: 200
                cooldown-seconds: 120
                prompt: "Confetti and a fanfare around {player}."
                enabled: true
                actions:
                  - command: "execute at {player} run particle minecraft:totem_of_undying ~ ~1 ~ 0.6 0.8 0.6 0.4 80"
                  - sound: ui.toast.challenge_complete
                  - title: "<gold>Party time"
                    subtitle: "<gray>thanks to <white>{viewer}"
              blessing:
                title: Blessing
                cost: 300
                cooldown-seconds: 300
                prompt: "Heals {player} and gives extra hearts for a minute."
                enabled: true
                actions:
                  - potion: regeneration
                    amplifier: 1
                    seconds: 10
                  - potion: absorption
                    amplifier: 1
                    seconds: 60
                  - sound: entity.zombie_villager.cure
                    volume: 0.5
                  - actionbar: "<gray>Blessed by <white>{viewer}</white>."
              snack:
                title: Snack
                cost: 150
                cooldown-seconds: 300
                prompt: "Fills {player}'s hunger bar."
                enabled: true
                actions:
                  - potion: saturation
                    seconds: 1
                  - sound: entity.player.burp
                  - actionbar: "<gray>Snack from <white>{viewer}</white>."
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
