package de.raindancer.modules.twitch.rewards;

/** A channel point redemption as Hush reports it: enough to settle exactly this one afterwards. */
public record Redemption(String id, String rewardId, String login, String user, String title) {
}
