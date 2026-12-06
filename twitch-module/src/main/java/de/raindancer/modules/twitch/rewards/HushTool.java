package de.raindancer.modules.twitch.rewards;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.function.Consumer;

/**
 * Hush's stream tool API with the channel's tool key: Hush holds the streamer's Twitch token, so the server never
 * does. Rewards are managed by title; Hush can only touch rewards it created.
 */
public final class HushTool {

    public static final String BASE = "https://hushbot.net/api/twitch/tool";

    private final String key;
    private final HttpClient http;

    public HushTool(String key, HttpClient http) {
        this.key = key;
        this.http = http;
    }

    public static boolean looksLikeKey(String key) {
        return key != null && key.matches("htw_\\d{1,25}_[\\w-]{43}");
    }

    public boolean live() throws IOException, InterruptedException {
        JsonObject body = new JsonObject();
        body.addProperty("action", "stream.status");
        JsonObject answer = call(body, Duration.ofSeconds(10));
        return answer.has("live") && answer.get("live").getAsBoolean();
    }

    /** No text input and kept in Twitch's queue, so a redemption that cannot be carried out can be refunded. */
    public void ensure(RewardSpec spec, Duration timeout) throws IOException, InterruptedException {
        JsonObject body = new JsonObject();
        body.addProperty("action", "reward.ensure");
        body.addProperty("title", spec.title());
        body.addProperty("cost", spec.cost());
        body.addProperty("cooldownS", spec.cooldownSeconds());
        body.addProperty("prompt", spec.prompt());
        body.addProperty("enabled", spec.enabled());
        body.addProperty("input", false);
        body.addProperty("skipQueue", false);
        call(body, timeout);
    }

    public void settle(Redemption redemption, boolean refund) throws IOException, InterruptedException {
        JsonObject body = new JsonObject();
        body.addProperty("action", refund ? "redemption.refund" : "redemption.fulfill");
        body.addProperty("rewardId", redemption.rewardId());
        body.addProperty("redemptionId", redemption.id());
        call(body, Duration.ofSeconds(10));
    }

    /** Blocks while Hush's event feed is open and hands over every {@code data:} line. */
    public void listen(Consumer<String> data, Runnable connected) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + "/events"))
                .header("authorization", "Bearer " + key).header("accept", "text/event-stream").GET().build();
        HttpResponse<java.util.stream.Stream<String>> response = http.send(request, HttpResponse.BodyHandlers.ofLines());
        if (response.statusCode() != 200) {
            response.body().close();
            throw new IOException("Hush answered " + response.statusCode());
        }
        connected.run();
        try (var lines = response.body()) {
            // reading cannot be interrupted, but Hush sends a ping every 25 s: the thread notices at the next line
            lines.takeWhile(l -> !Thread.currentThread().isInterrupted())
                    .filter(l -> l.startsWith("data:")).map(l -> l.substring(5).strip()).forEach(data);
        }
    }

    private JsonObject call(JsonObject body, Duration timeout) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE)).timeout(timeout)
                .header("authorization", "Bearer " + key).header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        JsonObject answer;
        try {
            answer = JsonParser.parseString(response.body()).getAsJsonObject();
        } catch (RuntimeException notJson) {
            answer = new JsonObject();
        }
        if (response.statusCode() != 200) {
            throw new IOException(answer.has("error") ? answer.get("error").getAsString() : "Hush answered " + response.statusCode());
        }
        return answer;
    }
}
