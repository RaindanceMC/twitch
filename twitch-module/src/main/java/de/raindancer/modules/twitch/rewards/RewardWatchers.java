package de.raindancer.modules.twitch.rewards;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.function.Supplier;

/** The streamer joining or leaving this server switches the rewards on Twitch at once, not at the next check. */
public final class RewardWatchers implements Listener {

    private final StreamRewards rewards;
    private final Supplier<RewardSettings> settings;

    public RewardWatchers(StreamRewards rewards, Supplier<RewardSettings> settings) {
        this.rewards = rewards;
        this.settings = settings;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        moved(event.getPlayer().getName());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        moved(event.getPlayer().getName());
    }

    private void moved(String name) {
        if (settings.get().enabled() && name.equalsIgnoreCase(settings.get().playerClean())) {
            rewards.streamerMoved();
        }
    }
}
