package com.jarvis.assistant;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class ContinuityBackupSnapshotRulesTest {
    private Map<String, Object> validData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("notes", "owner notes");
        data.put("timeline", "[]");
        data.put("knowledgeGraph", "[]");
        data.put("ideaVersions", "[]");
        return data;
    }

    private void validate(Map<String, ?> data) {
        ContinuityBackupSnapshotRules.validate(
                ContinuityBackupSnapshotRules.FORMAT, 1, 1764800000000L,
                "com.jarvis.assistant", "com.jarvis.assistant", data, true, true, true);
    }

    @Test public void acceptsExactSupportedSnapshotContract() {
        validate(validData());
    }

    @Test public void rejectsWrongFormatVersionTimestampAndAppIdentity() {
        Map<String, Object> data = validData();
        Object[][] invalidMetadata = {
                {"OTHER_FORMAT", 1, 1764800000000L, "com.jarvis.assistant"},
                {ContinuityBackupSnapshotRules.FORMAT, 2, 1764800000000L, "com.jarvis.assistant"},
                {ContinuityBackupSnapshotRules.FORMAT, 1, 0L, "com.jarvis.assistant"},
                {ContinuityBackupSnapshotRules.FORMAT, 1, 1764800000000L, "another.app"},
                {ContinuityBackupSnapshotRules.FORMAT, "1", 1764800000000L, "com.jarvis.assistant"},
                {ContinuityBackupSnapshotRules.FORMAT, 1, "1764800000000", "com.jarvis.assistant"}
        };
        for (Object[] fields : invalidMetadata) {
            try {
                ContinuityBackupSnapshotRules.validate(fields[0], fields[1], fields[2],
                        fields[3], "com.jarvis.assistant", data, true, true, true);
                fail("Invalid metadata must be rejected.");
            } catch (IllegalArgumentException expected) { }
        }
    }

    @Test public void rejectsMissingExtraAndWronglyTypedMemoryFields() {
        Map<String, Object> missing = validData();
        missing.remove("timeline");
        assertRejected(missing);

        Map<String, Object> extra = validData();
        extra.put("credentials", "must never be imported");
        assertRejected(extra);

        Map<String, Object> wrongType = validData();
        wrongType.put("notes", 42);
        assertRejected(wrongType);
    }

    @Test public void rejectsMalformedStructuredMemoryPayloads() {
        Map<String, Object> data = validData();
        try {
            ContinuityBackupSnapshotRules.validate(
                    ContinuityBackupSnapshotRules.FORMAT, 1, 1764800000000L,
                    "com.jarvis.assistant", "com.jarvis.assistant", data, false, true, true);
            fail("Malformed timeline must be rejected.");
        } catch (IllegalArgumentException expected) { }

        try {
            ContinuityBackupSnapshotRules.validate(
                    ContinuityBackupSnapshotRules.FORMAT, 1, 1764800000000L,
                    "com.jarvis.assistant", "com.jarvis.assistant", data, true, false, true);
            fail("Malformed graph must be rejected.");
        } catch (IllegalArgumentException expected) { }

        try {
            ContinuityBackupSnapshotRules.validate(
                    ContinuityBackupSnapshotRules.FORMAT, 1, 1764800000000L,
                    "com.jarvis.assistant", "com.jarvis.assistant", data, true, true, false);
            fail("Malformed idea history must be rejected.");
        } catch (IllegalArgumentException expected) { }
    }

    private void assertRejected(Map<String, ?> data) {
        try {
            validate(data);
            fail("Unexpected or invalid fields must be rejected.");
        } catch (IllegalArgumentException expected) { }
    }
}
