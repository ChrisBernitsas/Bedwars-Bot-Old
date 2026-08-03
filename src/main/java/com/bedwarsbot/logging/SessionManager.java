package com.bedwarsbot.logging;

import com.bedwarsbot.logging.model.TickSnapshot;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Owns session files and a bounded background JSONL writer.
 * Minecraft objects must never be passed to this class as payloads.
 */
public final class SessionManager {
    private static final Logger LOGGER = LogManager.getLogger(SessionManager.class);
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        .withZone(ZoneOffset.UTC);

    public enum WriterState {
        STOPPED,
        STARTING,
        RUNNING,
        STOPPING,
        FAILED
    }

    public static final class Metrics {
        public final WriterState writerState;
        public final int queueSize;
        public final int queueCapacity;
        public final long droppedRecords;
        public final long writtenRecords;
        public final long lastBatchDurationNanos;
        public final String lastError;

        private Metrics(WriterState writerState,
                        int queueSize,
                        int queueCapacity,
                        long droppedRecords,
                        long writtenRecords,
                        long lastBatchDurationNanos,
                        String lastError) {
            this.writerState = writerState;
            this.queueSize = queueSize;
            this.queueCapacity = queueCapacity;
            this.droppedRecords = droppedRecords;
            this.writtenRecords = writtenRecords;
            this.lastBatchDurationNanos = lastBatchDurationNanos;
            this.lastError = lastError;
        }
    }

    private final File gameDirectory;
    private final ArrayBlockingQueue<LogRecord> queue;
    private final int queueCapacity;
    private final String complianceProfile;
    private final String testingContext;
    private final Map<String, Object> sessionConfiguration;
    private final AtomicBoolean active = new AtomicBoolean(false);
    private final AtomicLong nextSequence = new AtomicLong();
    private final AtomicLong droppedRecords = new AtomicLong();
    private final AtomicLong writtenRecords = new AtomicLong();

    private volatile WriterState writerState = WriterState.STOPPED;
    private volatile long lastBatchDurationNanos;
    private volatile String lastError = "";
    private volatile Thread writerThread;
    private volatile BufferedWriter writer;
    private volatile Path sessionFile;
    private volatile Path metadataFile;
    private volatile String sessionId;

    public SessionManager() {
        this(new File("."), 4096, "unapproved-default", "unspecified", Collections.emptyMap());
    }

    public SessionManager(File gameDirectory,
                          int queueCapacity,
                          String complianceProfile,
                          String testingContext) {
        this(gameDirectory, queueCapacity, complianceProfile, testingContext, Collections.emptyMap());
    }

    public SessionManager(File gameDirectory,
                          int queueCapacity,
                          String complianceProfile,
                          String testingContext,
                          Map<String, Object> sessionConfiguration) {
        if (queueCapacity < 16) {
            throw new IllegalArgumentException("queueCapacity must be at least 16");
        }
        this.gameDirectory = gameDirectory == null ? new File(".") : gameDirectory;
        this.queueCapacity = queueCapacity;
        this.queue = new ArrayBlockingQueue<>(queueCapacity);
        this.complianceProfile = complianceProfile == null ? "unapproved-default" : complianceProfile;
        this.testingContext = testingContext == null ? "unspecified" : testingContext;
        this.sessionConfiguration = Collections.unmodifiableMap(new LinkedHashMap<>(
            sessionConfiguration == null ? Collections.<String, Object>emptyMap() : sessionConfiguration
        ));
    }

    public boolean isActive() {
        return active.get();
    }

    public synchronized void startSession() {
        if (active.get() || writerState == WriterState.STARTING || writerState == WriterState.STOPPING) {
            return;
        }
        writerState = WriterState.STARTING;
        queue.clear();
        nextSequence.set(0L);
        droppedRecords.set(0L);
        writtenRecords.set(0L);
        lastError = "";
        try {
            initSessionFiles();
            active.set(true);
            writerThread = new Thread(this::writerLoop, "bedwarsbot-jsonl-writer");
            writerThread.setDaemon(true);
            writerThread.start();
            enqueueEvent("session", "session_started", Collections.emptyMap(), -1L, -1L);
            LOGGER.info("BedwarsBot logging session started: {}", sessionFile);
        } catch (IOException e) {
            fail("Failed to initialize logging session", e);
            closeWriter();
        }
    }

    /** Requests a nonblocking clean stop; the background writer drains the queue. */
    public synchronized void stopSession() {
        if (!active.get()) {
            return;
        }
        offerRecord(newRecord("session", "session_stopped", Collections.emptyMap(), -1L, -1L));
        writerState = WriterState.STOPPING;
        active.set(false);
        Thread currentWriter = writerThread;
        if (currentWriter != null) {
            currentWriter.interrupt();
        }
        LOGGER.info("BedwarsBot logging session stop requested.");
    }

    public boolean awaitStopped(long timeoutMillis) throws InterruptedException {
        Thread currentWriter = writerThread;
        if (currentWriter == null) {
            return writerState == WriterState.STOPPED;
        }
        currentWriter.join(Math.max(0L, timeoutMillis));
        return !currentWriter.isAlive() && writerState == WriterState.STOPPED;
    }

    public void enqueueSnapshot(TickSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        enqueueEvent(
            "tick_collector",
            "tick_snapshot",
            snapshot,
            snapshot.getTickIndex(),
            snapshot.getWorldTime()
        );
    }

    public void enqueueEvent(String component,
                             String type,
                             Object payload,
                             long clientTick,
                             long worldTick) {
        if (!active.get()) {
            return;
        }
        offerRecord(newRecord(component, type, payload, clientTick, worldTick));
    }

    /** Retained for source compatibility; serialization is no longer done on the tick thread. */
    public void pumpSerializer() {
        // Intentionally empty.
    }

    public Metrics getMetrics() {
        return new Metrics(
            writerState,
            queue.size(),
            queueCapacity,
            droppedRecords.get(),
            writtenRecords.get(),
            lastBatchDurationNanos,
            lastError
        );
    }

    public Optional<Path> getActiveSessionFile() {
        return Optional.ofNullable(sessionFile);
    }

    public Optional<Path> getMetadataFile() {
        return Optional.ofNullable(metadataFile);
    }

    private LogRecord newRecord(String component,
                                String type,
                                Object payload,
                                long clientTick,
                                long worldTick) {
        return new LogRecord(
            sessionId,
            nextSequence.getAndIncrement(),
            clientTick,
            worldTick,
            System.nanoTime(),
            Instant.now().toString(),
            Thread.currentThread().getName(),
            component == null ? "unknown" : component,
            type == null ? "unknown" : type,
            payload
        );
    }

    private void offerRecord(LogRecord record) {
        if (!queue.offer(record)) {
            droppedRecords.incrementAndGet();
        }
    }

    private void initSessionFiles() throws IOException {
        Instant now = Instant.now();
        Path dayDirectory = gameDirectory.toPath().resolve("logs").resolve(DAY_FORMAT.format(now));
        Files.createDirectories(dayDirectory);
        sessionId = UUID.randomUUID().toString();
        String stem = "session_" + now.toEpochMilli() + "_" + sessionId;
        sessionFile = dayDirectory.resolve(stem + ".jsonl");
        metadataFile = dayDirectory.resolve(stem + ".meta.json");
        writer = new BufferedWriter(new FileWriter(sessionFile.toFile(), true));

        Map<String, Object> configuration = new LinkedHashMap<>(sessionConfiguration);
        configuration.put("eventQueueCapacity", queueCapacity);
        SessionMetadata metadata = new SessionMetadata(
            sessionId,
            now.toString(),
            BuildInfo.buildVersion(),
            BuildInfo.gitCommit(),
            "none",
            BuildInfo.minecraftVersion(),
            BuildInfo.forgeVersion(),
            complianceProfile,
            testingContext,
            configuration
        );
        Files.write(
            metadataFile,
            metadata.toJson().getBytes(StandardCharsets.UTF_8),
            StandardOpenOption.CREATE_NEW,
            StandardOpenOption.WRITE
        );
    }

    private void writerLoop() {
        writerState = WriterState.RUNNING;
        try {
            while (active.get() || !queue.isEmpty()) {
                LogRecord first;
                try {
                    first = queue.poll(250L, TimeUnit.MILLISECONDS);
                } catch (InterruptedException ignored) {
                    first = queue.poll();
                }
                if (first == null) {
                    continue;
                }
                long startNanos = System.nanoTime();
                int batchCount = writeRecord(first);
                LogRecord next;
                while (batchCount < 256 && (next = queue.poll()) != null) {
                    batchCount += writeRecord(next);
                }
                writer.flush();
                lastBatchDurationNanos = System.nanoTime() - startNanos;
            }
        } catch (IOException e) {
            fail("Background log writer failed", e);
        } finally {
            closeWriter();
            if (writerState != WriterState.FAILED) {
                writerState = WriterState.STOPPED;
            }
            writerThread = null;
        }
    }

    private int writeRecord(LogRecord record) throws IOException {
        writer.write(GSON.toJson(record));
        writer.newLine();
        writtenRecords.incrementAndGet();
        return 1;
    }

    private void fail(String message, Exception exception) {
        lastError = message + ": " + exception.getMessage();
        writerState = WriterState.FAILED;
        active.set(false);
        LOGGER.error(message, exception);
    }

    private void closeWriter() {
        BufferedWriter current = writer;
        writer = null;
        if (current == null) {
            return;
        }
        try {
            current.flush();
            current.close();
        } catch (IOException e) {
            LOGGER.warn("Failed to close session writer", e);
        }
    }
}
