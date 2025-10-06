package com.bedwarsbot.logging;

import com.bedwarsbot.logging.model.TickSnapshot;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manages logging sessions and coordinates writing tick snapshots to disk.
 */
public class SessionManager {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd");

    private final ConcurrentLinkedQueue<TickSnapshot> queue = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean active = new AtomicBoolean(false);

    private BufferedWriter writer;
    private Path sessionDir;
    private Path sessionFile;

    public boolean isActive() {
        return active.get();
    }

    public void startSession() {
        if (active.compareAndSet(false, true)) {
            try {
                initSessionFiles();
                LOGGER.info("BedwarsBot logging session started: {}", sessionFile);
            } catch (IOException e) {
                LOGGER.error("Failed to initialize logging session", e);
                active.set(false);
            }
        }
    }

    public void stopSession() {
        if (active.compareAndSet(true, false)) {
            flushQueue();
            closeWriter();
            LOGGER.info("BedwarsBot logging session stopped.");
        }
    }

    public void enqueueSnapshot(TickSnapshot snapshot) {
        if (!isActive()) {
            return;
        }
        queue.add(snapshot);
    }

    /**
     * Call each tick to write queued snapshots without blocking the render thread.
     */
    public void pumpSerializer() {
        if (!isActive()) {
            return;
        }
        flushQueue();
    }

    private void flushQueue() {
        if (writer == null) {
            return;
        }
        TickSnapshot snapshot;
        while ((snapshot = queue.poll()) != null) {
            try {
                writer.write(snapshot.toJson());
                writer.newLine();
            } catch (IOException e) {
                LOGGER.error("Failed to write snapshot", e);
                active.set(false);
                break;
            }
        }
        try {
            writer.flush();
        } catch (IOException e) {
            LOGGER.warn("Failed to flush writer", e);
        }
    }

    private void initSessionFiles() throws IOException {
        final String today = DATE_FORMAT.format(new Date());
        final Path logsDir = new File("logs").toPath();
        final Path dayDir = logsDir.resolve(today);
        Files.createDirectories(dayDir);

        final String sessionId = UUID.randomUUID().toString();
        sessionDir = dayDir;
        sessionFile = dayDir.resolve("session_" + System.currentTimeMillis() + "_" + sessionId + ".jsonl");
        writer = new BufferedWriter(new FileWriter(sessionFile.toFile(), true));
    }

    private void closeWriter() {
        if (writer != null) {
            try {
                writer.close();
            } catch (IOException e) {
                LOGGER.warn("Failed to close writer", e);
            }
            writer = null;
        }
    }

    public Optional<Path> getActiveSessionFile() {
        return Optional.ofNullable(isActive() ? sessionFile : null);
    }
}
