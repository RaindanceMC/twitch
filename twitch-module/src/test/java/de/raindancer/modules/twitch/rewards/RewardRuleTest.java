package de.raindancer.modules.twitch.rewards;

import de.raindancer.core.content.actions.PlayerAction;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RewardRuleTest {

    private static final RewardSettings ON = new RewardSettings(true, "Raindancer118");

    private static RewardBook book(String yaml) throws InvalidConfigurationException {
        YamlConfiguration doc = new YamlConfiguration();
        doc.loadFromString(yaml);
        return RewardBook.read(doc);
    }

    private static final String TWO = """
            rewards:
              no-jump:
                title: No jump
                cost: 500
                cooldown-seconds: 600
                prompt: "{player} cannot jump for 2 minutes."
                actions:
                  - attribute: jump_strength
                    multiply: 0
                    seconds: 120
              shuffle:
                title: Inventory shuffle
                cost: 1000
                enabled: false
                actions:
                  - shuffle-inventory: true
            """;

    @Test
    @DisplayName("installing changes nothing: switched off, nobody named")
    void defaults() {
        assertThat(RewardSettings.DEFAULTS.enabled()).isFalse();
        assertThat(RewardRule.available(RewardSettings.DEFAULTS, true, true)).isFalse();
    }

    @Test
    @DisplayName("both settings of the module share config.yml, so no key may appear in both")
    void keysDoNotCollide() {
        java.util.function.Function<Class<?>, java.util.List<String>> keys = type -> java.util.Arrays.stream(type.getRecordComponents())
                .map(c -> c.getAnnotation(de.raindancer.core.data.settings.Key.class).value()).toList();
        assertThat(keys.apply(RewardSettings.class)).doesNotContainAnyElementsOf(keys.apply(de.raindancer.modules.twitch.TwitchSettings.class));
    }

    @Test
    @DisplayName("the shipped rewards.yml reads without a single problem")
    void shippedTemplate() throws InvalidConfigurationException {
        RewardBook shipped = book(RewardBook.TEMPLATE);
        assertThat(shipped.problems()).isEmpty();
        assertThat(shipped.rewards()).extracting(RewardDef::title)
                .contains("No jump", "Inventory shuffle", "Tiny mode", "Creeper hiss", "Lights out", "Low gravity", "Yeet",
                        "Moon boots", "Freeze", "Drunk mode", "Warden jumpscare", "Fake TNT", "About face", "Tired arms",
                        "Party time", "Blessing", "Snack", "Hands off", "Speed 30")
                .doesNotContain("Speed rush");
        assertThat(shipped.rewards()).allSatisfy(r -> {
            assertThat(r.actions()).isNotEmpty();
            assertThat(r.title().length()).isBetween(1, 45);
        });
    }

    @Test
    @DisplayName("rewards are read from the document with their own switch, cost and actions")
    void reads() throws InvalidConfigurationException {
        RewardBook book = book(TWO);
        assertThat(book.problems()).isEmpty();
        RewardDef noJump = book.find("no jump").orElseThrow();
        assertThat(noJump.id()).isEqualTo("no-jump");
        assertThat(noJump.cost()).isEqualTo(500);
        assertThat(noJump.cooldownSeconds()).isEqualTo(600);
        assertThat(noJump.enabled()).isTrue();
        assertThat(noJump.actions()).containsExactly(new PlayerAction.Attribute("jump_strength", 0.0, 120));
        assertThat(book.find("Inventory shuffle").orElseThrow().enabled()).isFalse();
    }

    @Test
    @DisplayName("a broken reward is left out and said, the others stay")
    void problems() throws InvalidConfigurationException {
        RewardBook book = book(TWO + """
                  broken:
                    title: ""
                    actions:
                      - potion: speed
                        seconds: 5
                  nothing-to-do:
                    title: Nothing
                    actions:
                      - explode: true
                  twin:
                    title: NO JUMP
                    actions:
                      - potion: speed
                        seconds: 5
                """);
        assertThat(book.rewards()).extracting(RewardDef::id).containsExactly("no-jump", "shuffle");
        assertThat(book.problems()).hasSize(4);
        assertThat(String.join("\n", book.problems())).contains("broken").contains("nothing-to-do").contains("twin");
    }

    @Test
    @DisplayName("rewards are offered only while live and while the streamer plays on this server")
    void availability() {
        assertThat(RewardRule.available(ON, true, true)).isTrue();
        assertThat(RewardRule.available(ON, false, true)).isFalse();
        assertThat(RewardRule.available(ON, true, false)).isFalse();
        assertThat(RewardRule.available(new RewardSettings(false, "Raindancer118"), true, true)).isFalse();
        assertThat(RewardRule.available(new RewardSettings(true, " "), true, true)).isFalse();
    }

    @Test
    @DisplayName("on Twitch a reward is enabled only when offered and switched on itself; a removed one is paused")
    void specs() throws InvalidConfigurationException {
        RewardBook book = book(TWO);
        List<RewardSpec> specs = RewardRule.specs(book, ON, true, List.of("No jump", "Old reward"));
        assertThat(specs).extracting(RewardSpec::title, RewardSpec::enabled)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("No jump", true),
                        org.assertj.core.groups.Tuple.tuple("Inventory shuffle", false),
                        org.assertj.core.groups.Tuple.tuple("Old reward", false));
        assertThat(specs.getFirst().prompt()).isEqualTo("Raindancer118 cannot jump for 2 minutes.");
        assertThat(RewardRule.specs(book, ON, false, List.of())).allSatisfy(s -> assertThat(s.enabled()).isFalse());
    }

    @Test
    @DisplayName("a redemption runs its reward when offered and switched on, is refunded otherwise, others are left alone")
    void decide() throws InvalidConfigurationException {
        RewardBook book = book(TWO);
        Redemption noJump = new Redemption("red-1", "rw-1", "ann", "Ann", "No jump");
        assertThat(RewardRule.decide(noJump, book, true)).isEqualTo(new RewardRule.Decision.Run(book.find("No jump").orElseThrow()));
        assertThat(RewardRule.decide(noJump, book, false)).isInstanceOf(RewardRule.Decision.Refund.class);
        assertThat(RewardRule.decide(new Redemption("red-2", "rw-2", "ann", "Ann", "Inventory shuffle"), book, true))
                .isInstanceOf(RewardRule.Decision.Refund.class);
        assertThat(RewardRule.decide(new Redemption("red-3", "rw-9", "ann", "Ann", "Song request"), book, true))
                .isEqualTo(RewardRule.Decision.IGNORE);
    }

    @Test
    @DisplayName("only redemptions with their ids are read from Hush's feed")
    void events() {
        String line = "{\"type\":\"redeem\",\"user\":\"Ann\",\"detail\":\"redeemed No jump\",\"at\":1,"
                + "\"redemption\":{\"id\":\"red-1\",\"rewardId\":\"rw-1\",\"login\":\"ann\",\"title\":\"No jump\",\"input\":\"\"}}";
        assertThat(HushEvents.redemption(line)).contains(new Redemption("red-1", "rw-1", "ann", "Ann", "No jump"));
        assertThat(HushEvents.redemption("{\"type\":\"follow\",\"user\":\"Ann\"}")).isEmpty();
        assertThat(HushEvents.redemption("{\"type\":\"redeem\",\"user\":\"Ann\",\"detail\":\"redeemed No jump\"}")).isEmpty();
        assertThat(HushEvents.redemption("not json")).isEmpty();
    }
}
