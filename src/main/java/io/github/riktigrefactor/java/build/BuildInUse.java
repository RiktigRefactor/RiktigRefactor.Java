package io.github.riktigrefactor.java.build;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;

/** Keeps a recorded build from being deleted, by this process or another, while it is read. */
final class BuildInUse implements AutoCloseable {
    private static final String LOCK_FILE = "in-use";
    /** What this process reads: a process can lock a file only once. */
    private static final Map<Path, BuildInUse> OPEN = new HashMap<>();

    private final Path entry;
    private final FileChannel channel;
    private int uses;

    private BuildInUse(Path entry, FileChannel channel) {
        this.entry = entry;
        this.channel = channel;
    }

    static BuildInUse of(Path entry) throws IOException {
        synchronized (OPEN) {
            BuildInUse open = OPEN.get(entry);
            if (open == null) {
                FileChannel channel = FileChannel.open(
                        entry.resolve(LOCK_FILE),
                        StandardOpenOption.CREATE,
                        StandardOpenOption.READ,
                        StandardOpenOption.WRITE);
                try {
                    channel.lock(0, Long.MAX_VALUE, true);
                } catch (IOException | RuntimeException e) {
                    channel.close();
                    throw e;
                }
                open = new BuildInUse(entry, channel);
                OPEN.put(entry, open);
            }
            open.uses++;
            return open;
        }
    }

    /** Deletes the build unless something reads it. The caller has the lock without which nothing starts to. */
    static void deleteUnlessInUse(Path entry) throws IOException {
        synchronized (OPEN) {
            if (OPEN.containsKey(entry)) {
                return;
            }
            try (FileChannel channel = FileChannel.open(
                            entry.resolve(LOCK_FILE), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock lock = channel.tryLock()) {
                if (lock == null) {
                    return;
                }
            }
            ProjectFiles.deleteRecursively(entry);
        }
    }

    @Override
    public void close() throws IOException {
        synchronized (OPEN) {
            if (--uses == 0) {
                OPEN.remove(entry);
                channel.close();
            }
        }
    }
}
