package com.bedwarsbot.logging;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SessionManagerTest {
    @Rule
    public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void writesMetadataAndDrainsBoundedQueueOnStop() throws Exception {
        SessionManager manager = new SessionManager(
            temporaryFolder.getRoot(),
            16,
            "test-profile",
            "offline-test"
        );

        manager.startSession();
        manager.enqueueEvent("test", "test_event", Collections.singletonMap("value", 1), 7L, 11L);
        manager.stopSession();

        assertTrue(manager.awaitStopped(3_000L));
        Path eventFile = manager.getActiveSessionFile().get();
        Path metadataFile = manager.getMetadataFile().get();
        List<String> records = Files.readAllLines(eventFile, StandardCharsets.UTF_8);
        String metadata = new String(Files.readAllBytes(metadataFile), StandardCharsets.UTF_8);

        assertEquals(SessionManager.WriterState.STOPPED, manager.getMetrics().writerState);
        assertEquals(3, records.size());
        assertTrue(records.get(0).contains("session_started"));
        assertTrue(records.get(1).contains("test_event"));
        assertTrue(records.get(2).contains("session_stopped"));
        assertTrue(metadata.contains("\"schemaVersion\": 1"));
        assertTrue(metadata.contains("\"testingContext\": \"offline-test\""));
    }
}
