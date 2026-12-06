package de.raindancer.modules.twitch.rewards;

import de.raindancer.core.data.settings.Describe;
import de.raindancer.core.data.settings.In;
import de.raindancer.core.data.settings.Key;
import de.raindancer.core.data.settings.Settings;
import de.raindancer.core.data.settings.Title;
import de.raindancer.core.data.settings.Topic;
import org.bukkit.Material;

/**
 * Channel point rewards that act on the streamer in the game. The rewards themselves are in rewards.yml. Switch this
 * on on the one server the streamer plays on: a second server with it on would refund what the first one does.
 */
@Settings(id = "twitch-rewards", topics = @Topic(path = "rewards", title = "Channel point rewards", icon = Material.FEATHER))
public record RewardSettings(

        @In("rewards") @Title("Rewards are on")
        @Describe("Whether viewers can act on the streamer in the game with channel points. The rewards show on Twitch "
                + "only while the channel is live and the streamer plays on this server, and are paused otherwise. "
                + "The rewards are in rewards.yml; the Hush stream tool key is set with /twitch hushkey from the console.")
        @Key("rewards-enabled")
        boolean enabled,

        @In("rewards") @Title("The streamer's Minecraft name")
        @Describe("Who the rewards act on. Empty, none are offered.")
        @Key("rewards-player")
        String player) {

    public static final RewardSettings DEFAULTS = new RewardSettings(false, "");

    public String playerClean() {
        String clean = player == null ? "" : player.strip();
        return clean.matches("[A-Za-z0-9_.]{1,16}") ? clean : "";
    }
}
