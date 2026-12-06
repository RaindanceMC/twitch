package de.raindancer.modules.twitch.rewards;

/** How one reward should look on Twitch. */
public record RewardSpec(String title, int cost, int cooldownSeconds, String prompt, boolean enabled) {
}
