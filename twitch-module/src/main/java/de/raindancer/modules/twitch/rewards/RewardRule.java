package de.raindancer.modules.twitch.rewards;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** When rewards are offered and what a redemption leads to. No I/O. */
public final class RewardRule {

    private RewardRule() {
    }

    public sealed interface Decision {
        Decision IGNORE = new Ignore();

        record Run(RewardDef reward) implements Decision {
        }

        record Refund(String reason) implements Decision {
        }

        /** Not one of ours, e.g. a song request. */
        record Ignore() implements Decision {
        }
    }

    /** Offered only while the channel is live and the streamer plays on this very server. */
    public static boolean available(RewardSettings settings, boolean live, boolean streamerHere) {
        return settings.enabled() && !settings.playerClean().isEmpty() && live && streamerHere;
    }

    /**
     * How every reward should look on Twitch. {@code pushedBefore}: titles this server put on Twitch earlier; one
     * that is no longer in rewards.yml is paused, since Hush cannot delete it.
     */
    public static List<RewardSpec> specs(RewardBook book, RewardSettings settings, boolean available,
                                         Collection<String> pushedBefore) {
        String player = settings.playerClean().isEmpty() ? "the streamer" : settings.playerClean();
        List<RewardSpec> specs = new ArrayList<>();
        for (RewardDef r : book.rewards()) {
            specs.add(new RewardSpec(r.title(), r.cost(), r.cooldownSeconds(),
                    r.prompt().replace("{player}", player), available && r.enabled()));
        }
        for (String gone : pushedBefore) {
            if (book.find(gone).isEmpty()) {
                specs.add(new RewardSpec(gone, 1, 0, "", false));
            }
        }
        return specs;
    }

    public static Decision decide(Redemption redemption, RewardBook book, boolean available) {
        var reward = book.find(redemption.title());
        if (reward.isEmpty()) {
            return Decision.IGNORE;
        }
        if (!available) {
            return new Decision.Refund("not offered right now");
        }
        if (!reward.get().enabled()) {
            return new Decision.Refund("switched off");
        }
        return new Decision.Run(reward.get());
    }

    public static Map<String, String> placeholders(String player, Redemption redemption) {
        return Map.of("player", player, "viewer", redemption.user().isBlank() ? redemption.login() : redemption.user());
    }
}
