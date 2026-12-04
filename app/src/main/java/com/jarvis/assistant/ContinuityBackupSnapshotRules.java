package com.jarvis.assistant;

import java.util.Map;

/** Pure validation rules for portable memory backup snapshots. */
public final class ContinuityBackupSnapshotRules {
    public static final int SCHEMA_VERSION = 1;
    public static final String FORMAT = "JARVIS_INFINITY_CONTINUITY";

    private static final String[] REQUIRED_FIELDS = {
            "notes", "timeline", "knowledgeGraph", "ideaVersions"
    };

    private ContinuityBackupSnapshotRules() { }

    /**
     * Validates the exact import contract before any local memory can be changed.
     * JSON-array syntax is checked by the Android boundary and supplied as booleans,
     * keeping this decision layer JVM-testable without Android framework classes.
     */
    public static void validate(Object format, Object schemaVersion, Object createdAt,
            Object sourceAppId, String expectedAppId, Map<String, ?> data,
            boolean timelineValid, boolean graphValid, boolean ideasValid) {
        if (!(format instanceof String) || !FORMAT.equals(format)
                || !(schemaVersion instanceof Number)
                || ((Number) schemaVersion).doubleValue() != SCHEMA_VERSION
                || !(createdAt instanceof Number)
                || ((Number) createdAt).doubleValue() <= 0d
                || ((Number) createdAt).doubleValue() != ((Number) createdAt).longValue()
                || !(sourceAppId instanceof String) || expectedAppId == null
                || !expectedAppId.equals(sourceAppId)) {
            throw new IllegalArgumentException("Backup identity or version is not supported.");
        }
        if (data == null || data.size() != REQUIRED_FIELDS.length) {
            throw new IllegalArgumentException("Backup memory fields are incomplete or unexpected.");
        }
        for (String key : REQUIRED_FIELDS) {
            if (!(data.get(key) instanceof String)) {
                throw new IllegalArgumentException("Backup memory fields have an invalid type.");
            }
        }
        if (!timelineValid || !graphValid || !ideasValid) {
            throw new IllegalArgumentException("Backup memory contains invalid structured data.");
        }
    }
}
