package com.gabriel.eclipse.discordpresence;

import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

final class DiscordIpcClient {
    private static final String CLIENT_ID = "413038514616139786";

    private static final int OP_HANDSHAKE = 0;
    private static final int OP_FRAME = 1;
    private static final int OP_CLOSE = 2;
    private static final int OP_PING = 3;
    private static final int OP_PONG = 4;

    private static final int MAX_FRAME_BYTES = 1_000_000;
    private static final long MIN_UPDATE_INTERVAL_MS = 4_000;
    private static final long RECONNECT_DELAY_SECONDS = 2;
    private static final int MAX_REJECTED_RETRIES = 1;

    private final long pid = ProcessHandle.current().pid();
    private final Object writeLock = new Object();
    private final AtomicReference<Activity> desired = new AtomicReference<>();
    private final AtomicInteger rejections = new AtomicInteger();

    private volatile boolean closed;
    private volatile boolean unixSocketsUnsupported;
    private volatile SocketChannel channel;
    private volatile Activity lastSent;
    private volatile long lastSentAt;
    private volatile long lastFailureLogAt;

    private ScheduledExecutorService scheduler;

    void start() {
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "Discord Rich Presence");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(this::tick, 0, RECONNECT_DELAY_SECONDS, TimeUnit.SECONDS);
    }
    void offer(Activity activity) {
        if (!Objects.equals(desired.getAndSet(activity), activity)) {
            rejections.set(0);
        }
    }

    void stop() {
        closed = true;
        ScheduledExecutorService currentScheduler = scheduler;
        if (currentScheduler != null) {
            currentScheduler.shutdownNow();
        }

        SocketChannel current = channel;
        if (current != null && current.isOpen()) {
            send(current, OP_FRAME, setActivityJson(null));
            disconnect(current);
        }
    }

    private void tick() {
        if (closed) {
            return;
        }

        try {
            SocketChannel current = channel;
            if (current == null || !current.isOpen()) {
                connect();
                current = channel;
            }
            if (current != null && current.isOpen()) {
                maybeSend();
            }
        } catch (RuntimeException e) {
            log("Unexpected error: " + e);
            SocketChannel current = channel;
            if (current != null) {
                disconnect(current);
            }
        }
    }

    private void connect() {
        if (unixSocketsUnsupported) {
            return;
        }

        for (Path socket : socketCandidates()) {
            if (!Files.exists(socket)) {
                continue;
            }

            SocketChannel candidate = null;
            try {
                candidate = SocketChannel.open(StandardProtocolFamily.UNIX);
                candidate.connect(UnixDomainSocketAddress.of(socket));
                candidate.configureBlocking(true);

                synchronized (writeLock) {
                    channel = candidate;
                    lastSent = null;
                    lastSentAt = 0;
                }
                rejections.set(0);

                if (!send(candidate, OP_HANDSHAKE, "{\"v\":1,\"client_id\":\"" + CLIENT_ID + "\"}")) {
                    closeQuietly(candidate);
                    continue;
                }

                startReader(candidate);
                log("Connected to " + socket);
                return;
            } catch (UnsupportedOperationException | IllegalArgumentException e) {
                // Windows has no Unix domain sockets; Discord uses named pipes there.
                unixSocketsUnsupported = true;
                closeQuietly(candidate);
                log("Unix domain sockets are unavailable on this platform: rich presence is disabled!");
                return;
            } catch (IOException e) {
                closeQuietly(candidate);
            }
        }

        long now = System.currentTimeMillis();
        if (now - lastFailureLogAt > 60_000) {
            lastFailureLogAt = now;
            log("Discord is not running (no IPC socket found); will keep retrying every few seconds");
        }
    }

    private void startReader(SocketChannel connection) {
        Thread reader = new Thread(() -> readLoop(connection), "Discord Rich Presence reader");
        reader.setDaemon(true);
        reader.start();
    }

    private void readLoop(SocketChannel connection) {
        try {
            ByteBuffer header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
            while (!closed && connection.isOpen()) {
                header.clear();
                if (!readFully(connection, header)) {
                    break;
                }
                header.flip();

                int opcode = header.getInt();
                int length = header.getInt();
                if (length < 0 || length > MAX_FRAME_BYTES) {
                    break;
                }

                ByteBuffer payload = ByteBuffer.allocate(length);
                if (!readFully(connection, payload)) {
                    break;
                }

                String json = new String(payload.array(), StandardCharsets.UTF_8);
                if (opcode == OP_PING) {
                    send(connection, OP_PONG, json);
                } else if (opcode == OP_CLOSE) {
                    break;
                } else if (opcode == OP_FRAME && json.contains("\"evt\":\"ERROR\"")) {
                    handleRejection(json);
                }
            }
        } catch (IOException e) {
            if (!closed) {
                log("Lost connection to Discord: " + e.getMessage());
            }
        } finally {
            disconnect(connection);
        }
    }

    private static boolean readFully(SocketChannel connection, ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) {
            if (connection.read(buffer) < 0) {
                return false;
            }
        }
        return true;
    }

    private void maybeSend() {
        Activity target = desired.get();
        if (Objects.equals(target, lastSent)) {
            return;
        }

        long now = System.currentTimeMillis();
        if (lastSentAt != 0 && now - lastSentAt < MIN_UPDATE_INTERVAL_MS) {
            return;
        }

        SocketChannel current = channel;
        if (current == null || !current.isOpen()) {
            return;
        }

        if (send(current, OP_FRAME, setActivityJson(target))) {
            lastSent = target;
            lastSentAt = now;
        }
    }

    private void handleRejection(String json) {
        if (rejections.getAndIncrement() < MAX_REJECTED_RETRIES) {
            log("Discord rejected an update; retrying once: " + json);
            lastSent = null;
        } else {
            log("Discord rejected an update; keeping the last accepted presence until the editor changes: " + json);
        }
    }

    private String setActivityJson(Activity activity) {
        StringBuilder json = new StringBuilder(256);
        json.append("{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":").append(pid).append(",\"activity\":");
        appendActivity(json, activity);
        json.append("},\"nonce\":\"").append(UUID.randomUUID()).append("\"}");
        return json.toString();
    }

    private static void appendActivity(StringBuilder json, Activity activity) {
        if (activity == null) {
            json.append("null");
            return;
        }

        List<String> fields = new ArrayList<>(4);
        if (activity.details() != null) {
            fields.add("\"details\":" + quote(activity.details()));
        }
        if (activity.state() != null) {
            fields.add("\"state\":" + quote(activity.state()));
        }
        if (activity.startEpochSeconds() > 0) {
            fields.add("\"timestamps\":{\"start\":" + activity.startEpochSeconds() + "}");
        }

        StringBuilder assets = new StringBuilder();
        assets.append("\"assets\":{\"small_image\":\"eclipse-ide-logo\",\"small_text\":\"Eclipse IDE\"");
        if (activity.imageKey() != null) {
            assets.append(",\"large_image\":").append(quote(activity.imageKey()));
            if (activity.imageText() != null) {
                assets.append(",\"large_text\":").append(quote(activity.imageText()));
            }
        }
        assets.append('}');
        fields.add(assets.toString());

        json.append('{').append(String.join(",", fields)).append('}');
    }

    private boolean send(int opcode, String json) {
        SocketChannel current = channel;
        return current != null && send(current, opcode, json);
    }

    private boolean send(SocketChannel connection, int opcode, String json) {
        if (connection == null || !connection.isOpen()) {
            return false;
        }

        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer frame = ByteBuffer.allocate(8 + payload.length).order(ByteOrder.LITTLE_ENDIAN);
        frame.putInt(opcode).putInt(payload.length).put(payload).flip();

        synchronized (writeLock) {
            try {
                while (frame.hasRemaining()) {
                    connection.write(frame);
                }
                return true;
            } catch (IOException e) {
                closeQuietly(connection);
                if (channel == connection) {
                    channel = null;
                    lastSent = null;
                    lastSentAt = 0;
                }
                if (!closed) {
                    log("Could not write to Discord: " + e.getMessage());
                }
                return false;
            }
        }
    }

    private void disconnect(SocketChannel connection) {
        if (connection == null) {
            return;
        }

        synchronized (writeLock) {
            boolean wasCurrent = channel == connection;
            if (wasCurrent) {
                channel = null;
                lastSent = null;
                lastSentAt = 0;
            }
            closeQuietly(connection);
            if (wasCurrent && !closed) {
                log("Disconnected from Discord; will reconnect when it is available.");
            }
        }
    }

    private static void closeQuietly(SocketChannel connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (IOException ignored) {
            // Nothing useful to do.
        }
    }

    private static Set<Path> socketCandidates() {
        Set<Path> directories = new LinkedHashSet<>();
        addDirectory(directories, System.getenv("TMPDIR"));
        addDirectory(directories, System.getenv("XDG_RUNTIME_DIR"));
        addDirectory(directories, System.getenv("TMP"));
        addDirectory(directories, System.getenv("TEMP"));
        addDirectory(directories, System.getProperty("java.io.tmpdir"));
        addDirectory(directories, "/tmp");

        Set<Path> sockets = new LinkedHashSet<>();
        for (Path directory : directories) {
            for (int i = 0; i < 10; i++) {
                sockets.add(directory.resolve("discord-ipc-" + i));
            }
        }
        return sockets;
    }

    private static void addDirectory(Set<Path> directories, String value) {
        if (value != null && !value.isBlank()) {
            directories.add(Path.of(value).toAbsolutePath().normalize());
        }
    }

    private static String quote(String value) {
        StringBuilder quoted = new StringBuilder(value.length() + 2);
        quoted.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> quoted.append("\\\"");
                case '\\' -> quoted.append("\\\\");
                case '\b' -> quoted.append("\\b");
                case '\f' -> quoted.append("\\f");
                case '\n' -> quoted.append("\\n");
                case '\r' -> quoted.append("\\r");
                case '\t' -> quoted.append("\\t");
                default -> {
                    if (c < 0x20) {
                        quoted.append(String.format("\\u%04x", (int) c));
                    } else {
                        quoted.append(c);
                    }
                }
            }
        }
        return quoted.append('"').toString();
    }

    private static void log(String message) {
        System.err.println("[Discord Rich Presence] " + message);
    }
}
