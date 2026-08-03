package com.bedwarsbot.logging;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;

public class SessionMetadataTest {
    @Test
    public void schemaVersionAndIdentifiersRoundTrip() {
        SessionMetadata metadata = new SessionMetadata(
            "session-1",
            "2026-08-02T00:00:00Z",
            "0.1.0",
            "abc123",
            "none",
            "1.8.9",
            "11.15.1.2318",
            "test-only",
            "offline",
            Collections.<String, Object>singletonMap("queueCapacity", 64)
        );

        SessionMetadata restored = SessionMetadata.fromJson(metadata.toJson());

        assertEquals(SessionMetadata.SCHEMA_VERSION, restored.schemaVersion);
        assertEquals("session-1", restored.sessionId);
        assertEquals("abc123", restored.gitCommit);
        assertEquals("offline", restored.testingContext);
    }
}
