package de.raindancer.modules.twitch.rewards;

import de.raindancer.core.content.actions.ActionRunner;
import de.raindancer.core.data.store.Secrets;
import de.raindancer.core.data.store.YamlStore;
import de.raindancer.core.platform.log.LogChannel;
import de.raindancer.core.platform.util.Scheduling;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Channel point rewards on this server: reads rewards.yml (again on every change), keeps the rewards on Twitch in line
 * through Hush (enabled only while live and while the streamer plays here), and carries out redemptions from Hush's
 * event feed. What cannot be carried out is refunded.
 */
public final class StreamRewards {

    public static final String SECRET = "hush-tool-key";
    private static final int CHECK_SECONDS = 30;

    private final Plugin plugin;
    private final Server server;
    private final LogChannel log;
    private final Supplier<RewardSettings> settings;
    private final YamlStore document;
    private final Secrets secrets;
    private final ActionRunner runner;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private volatile RewardBook book = RewardBook.EMPTY;
    private volatile boolean live;
    private volatile boolean feedUp;
    private volatile String feedError = "";
    private volatile boolean running;
    /** The tool key, read off the server's threads: the secret store is a database. */
    private volatile String key = "";
    private volatile Thread feed;
    private ScheduledTask timer;
    /** What this server last put on Twitch, by title, so only changes are sent. */
    private final Map<String, RewardSpec> pushed = new ConcurrentHashMap<>();

    public StreamRewards(Plugin plugin, Server server, LogChannel log, Supplier<RewardSettings> settings,
                         YamlStore document, Secrets secrets, ActionRunner runner) {
        this.plugin = plugin;
        this.server = server;
        this.log = log;
        this.settings = settings;
        this.document = document;
        this.secrets = secrets;
        this.runner = runner;
    }

    public void start() {
        running = true;
        Scheduling.async(plugin, () -> {
            readKey();
            document.writeTextIfAbsent(RewardBook.TEMPLATE);
            reload();
        });
        timer = Scheduling.asyncTimer(plugin, 5, CHECK_SECONDS, task -> check());
        feed = Thread.ofVirtual().name("rainstwitch-hush-feed").start(this::feedLoop);
    }

    /** Pauses whatever this server enabled on Twitch, so nobody pays for a reward nobody carries out. */
    public void stop() {
        running = false;
        if (timer != null) {
            timer.cancel();
        }
        Thread f = feed;
        if (f != null) {
            f.interrupt();
        }
        runner.finishAll();
        tool().ifPresent(hush -> pushed.values().stream().filter(RewardSpec::enabled).forEach(spec -> {
            try {
                hush.ensure(withEnabled(spec, false), Duration.ofSeconds(3));
            } catch (Exception failed) {
                log.warn("Could not pause '{}' on Twitch while stopping: {}", spec.title(), failed.getMessage());
            }
        }));
    }

    public void reload() {
        var yaml = document.readIfReadable();
        if (yaml.isEmpty()) {
            log.warn("rewards.yml cannot be read; the rewards stay as they were.");
            return;
        }
        RewardBook read = RewardBook.read(yaml.get());
        read.problems().forEach(p -> log.warn("rewards.yml: {}", p));
        book = read;
        Scheduling.async(plugin, this::sync);
    }

    /** Switches one reward in rewards.yml; Twitch follows at once. */
    public boolean setEnabled(String id, boolean on) {
        if (book.byId(id).isEmpty()) {
            return false;
        }
        boolean written = document.update(yaml -> yaml.set("rewards." + book.byId(id).get().id() + ".enabled", on));
        if (written) {
            reload();
        }
        return written;
    }

    /** For a staff test: runs a reward's actions on {@code target}, no points involved. */
    public boolean test(String id, Player target) {
        var reward = book.byId(id);
        reward.ifPresent(r -> runner.run(target, r.actions(), Map.of("player", target.getName(), "viewer", "a test")));
        return reward.isPresent();
    }

    public void streamerMoved() {
        Scheduling.asyncLater(plugin, 1, TimeUnit.SECONDS, this::sync);
    }

    private void readKey() {
        key = secrets.text(SECRET).orElse("");
    }

    /** For commands: database work off the server's threads. */
    public void async(Runnable task) {
        Scheduling.async(plugin, task);
    }

    private void check() {
        readKey();
        var hush = tool();
        if (hush.isEmpty() || !settings.get().enabled()) {
            live = false;
            sync();
            return;
        }
        try {
            live = hush.get().live();
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return;
        } catch (Exception failed) {
            log.warn("Hush could not say whether the channel is live: {}", failed.getMessage());
        }
        sync();
    }

    private synchronized void sync() {
        var hush = tool();
        RewardSettings now = settings.get();
        // never create rewards on Twitch just to pause them
        if (hush.isEmpty() || (!now.enabled() && pushed.isEmpty())) {
            return;
        }
        boolean available = available();
        for (RewardSpec spec : RewardRule.specs(book, now, available, List.copyOf(pushed.keySet()))) {
            if (Objects.equals(pushed.get(spec.title()), spec)) {
                continue;
            }
            try {
                hush.get().ensure(spec, Duration.ofSeconds(10));
                pushed.put(spec.title(), spec);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception failed) {
                log.warn("Could not update '{}' on Twitch: {}", spec.title(), failed.getMessage());
            }
        }
    }

    private boolean available() {
        return RewardRule.available(settings.get(), live, streamer() != null);
    }

    private Player streamer() {
        String name = settings.get().playerClean();
        Player p = name.isEmpty() ? null : server.getPlayerExact(name);
        return p != null && p.isOnline() ? p : null;
    }

    private void feedLoop() {
        int attempt = 0;
        while (running) {
            var hush = tool();
            if (hush.isEmpty() || !settings.get().enabled()) {
                feedUp = false;
                if (!pause(15_000)) {
                    return;
                }
                continue;
            }
            try {
                hush.get().listen(this::onData, () -> {
                    feedUp = true;
                    feedError = "";
                });
                feedError = "the feed ended";
                attempt = 0;
            } catch (InterruptedException stopped) {
                return;
            } catch (Exception failed) {
                feedError = String.valueOf(failed.getMessage());
                attempt++;
            }
            feedUp = false;
            if (!pause(Math.min(60_000L, 2_000L << Math.min(attempt, 5)))) {
                return;
            }
        }
    }

    private boolean pause(long millis) {
        try {
            Thread.sleep(millis);
            return running;
        } catch (InterruptedException stopped) {
            return false;
        }
    }

    private void onData(String json) {
        // an old feed thread still reading after a restart must not carry anything out twice
        if (!running || Thread.currentThread() != feed) {
            return;
        }
        HushEvents.redemption(json).ifPresent(this::redeemed);
    }

    private void redeemed(Redemption redemption) {
        RewardBook current = book;
        switch (RewardRule.decide(redemption, current, available())) {
            case RewardRule.Decision.Ignore ignored -> {
            }
            case RewardRule.Decision.Refund refund -> {
                log.info("Refunding '{}' for {}: {}.", redemption.title(), redemption.login(), refund.reason());
                settle(redemption, true);
            }
            case RewardRule.Decision.Run run -> {
                Player target = streamer();
                if (target == null) {
                    settle(redemption, true);
                    return;
                }
                runner.run(target, run.reward().actions(), RewardRule.placeholders(target.getName(), redemption))
                        .thenAccept(done -> settle(redemption, !done));
            }
        }
    }

    private void settle(Redemption redemption, boolean refund) {
        Scheduling.async(plugin, () -> tool().ifPresent(hush -> {
            try {
                hush.settle(redemption, refund);
            } catch (Exception failed) {
                log.warn("Could not {} '{}' for {}: {}", refund ? "refund" : "complete", redemption.title(),
                        redemption.login(), failed.getMessage());
            }
        }));
    }

    private java.util.Optional<HushTool> tool() {
        String using = key;
        return HushTool.looksLikeKey(using) ? java.util.Optional.of(new HushTool(using, http)) : java.util.Optional.empty();
    }

    public boolean setKey(String key) {
        boolean stored = secrets.putText(SECRET, key.strip());
        if (stored) {
            this.key = key.strip();
            sync();
        }
        if (stored && feed != null) {
            feed.interrupt();
            feed = Thread.ofVirtual().name("rainstwitch-hush-feed").start(this::feedLoop);
        }
        return stored;
    }

    public boolean clearKey() {
        boolean removed = secrets.remove(SECRET);
        if (removed) {
            key = "";
        }
        return removed;
    }

    public Status status() {
        return new Status(settings.get().enabled(), tool().isPresent(), feedUp, feedError, live, streamer() != null,
                available(), book);
    }

    public record Status(boolean enabled, boolean key, boolean feedUp, String feedError, boolean live,
                         boolean streamerHere, boolean available, RewardBook book) {
    }

    private static RewardSpec withEnabled(RewardSpec spec, boolean enabled) {
        return new RewardSpec(spec.title(), spec.cost(), spec.cooldownSeconds(), spec.prompt(), enabled);
    }
}
