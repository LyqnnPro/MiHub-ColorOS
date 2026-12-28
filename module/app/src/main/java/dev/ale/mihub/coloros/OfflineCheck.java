package dev.ale.mihub.coloros;

import java.util.HashMap;
import java.util.Map;

/** Xiaomi Home calls everything offline for some seconds after its start. So "offline" counts only when it is said twice. */
final class OfflineCheck {
    static final long WAIT_MS = 12_000;

    private final Map<String, Long> firstSaid = new HashMap<>();

    /** Null: not sure yet, keep what is shown and ask again after {@link #WAIT_MS}. */
    Boolean settle(String id, Boolean online, long now) {
        if (!Boolean.FALSE.equals(online)) {
            firstSaid.remove(id);
            return online;
        }
        Long since = firstSaid.putIfAbsent(id, now);
        return since != null && now - since >= WAIT_MS - 1_000 ? false : null;
    }
}
