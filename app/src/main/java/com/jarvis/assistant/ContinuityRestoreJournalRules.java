package com.jarvis.assistant;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Pure validation and recovery decisions for the M09/M14 portable restore journal. */
public final class ContinuityRestoreJournalRules {
    public static final int VERSION = 1;
    public static final String PREPARED = "PREPARED";
    public static final String COMMITTED = "COMMITTED";

    private static final String[] KEYS = {
            "notes", "jarvis_notes", "memory_timeline_v1",
            "memory_graph_v1", "idea_versions_v1"
    };

    public enum Action { ROLLBACK, CLEANUP, BLOCK }

    public static final class Entry {
        public final boolean present;
        public final String value;

        public Entry(boolean present, String value) {
            this.present = present;
            this.value = value;
        }
    }

    public static final class Plan {
        public final Action action;
        public final Map<String, Entry> before;

        private Plan(Action action, Map<String, Entry> before) {
            this.action = action;
            this.before = Collections.unmodifiableMap(new LinkedHashMap<>(before));
        }
    }

    private ContinuityRestoreJournalRules() { }

    public static String[] keys() { return KEYS.clone(); }

    /**
     * Fail closed: PREPARED requires a complete, exact allowlist snapshot.
     * COMMITTED only needs journal cleanup and must never roll memory back.
     */
    public static Plan evaluate(int version, String state, Map<String, Entry> before) {
        if (version != VERSION || state == null) {
            return new Plan(Action.BLOCK, Collections.<String, Entry>emptyMap());
        }
        if (COMMITTED.equals(state)) {
            return new Plan(Action.CLEANUP, Collections.<String, Entry>emptyMap());
        }
        if (!PREPARED.equals(state) || before == null || before.size() != KEYS.length) {
            return new Plan(Action.BLOCK, Collections.<String, Entry>emptyMap());
        }

        Map<String, Entry> validated = new LinkedHashMap<>();
        for (String key : KEYS) {
            Entry entry = before.get(key);
            if (entry == null || (entry.present && entry.value == null)) {
                return new Plan(Action.BLOCK, Collections.<String, Entry>emptyMap());
            }
            validated.put(key, entry);
        }
        for (String key : before.keySet()) {
            if (!isAllowedKey(key)) {
                return new Plan(Action.BLOCK, Collections.<String, Entry>emptyMap());
            }
        }
        return new Plan(Action.ROLLBACK, validated);
    }

    public static boolean isAllowedKey(String key) {
        if (key == null) return false;
        for (String allowed : KEYS) if (allowed.equals(key)) return true;
        return false;
    }
}
