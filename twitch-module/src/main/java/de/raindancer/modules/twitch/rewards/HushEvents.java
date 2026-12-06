package de.raindancer.modules.twitch.rewards;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Optional;

/** Reads one {@code data:} line of Hush's tool event feed ({@code /api/twitch/tool/events}). */
public final class HushEvents {

    private HushEvents() {
    }

    public static Optional<Redemption> redemption(String json) {
        try {
            JsonObject event = JsonParser.parseString(json).getAsJsonObject();
            if (!"redeem".equals(text(event, "type")) || !event.has("redemption") || !event.get("redemption").isJsonObject()) {
                return Optional.empty();
            }
            JsonObject r = event.getAsJsonObject("redemption");
            String id = text(r, "id");
            String rewardId = text(r, "rewardId");
            if (id.isEmpty() || rewardId.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new Redemption(id, rewardId, text(r, "login"), text(event, "user"), text(r, "title")));
        } catch (RuntimeException notJson) {
            return Optional.empty();
        }
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }
}
