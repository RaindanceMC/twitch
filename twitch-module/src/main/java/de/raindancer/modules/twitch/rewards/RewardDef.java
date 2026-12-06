package de.raindancer.modules.twitch.rewards;

import de.raindancer.core.content.actions.PlayerAction;

import java.util.List;

/** One reward from rewards.yml: how it shows on Twitch and what it does in the game. */
public record RewardDef(String id, String title, int cost, int cooldownSeconds, String prompt, boolean enabled,
                        List<PlayerAction> actions) {
}
