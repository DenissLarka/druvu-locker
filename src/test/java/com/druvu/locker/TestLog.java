package com.druvu.locker;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/** Everything that is logged from its making to its close, on any thread. */
public final class TestLog extends Handler implements AutoCloseable {

    private static final Logger EVERYTHING = Logger.getLogger("");

    private final List<LogRecord> entries = new CopyOnWriteArrayList<>();

    private TestLog() {}

    public static TestLog listen() {
        final TestLog log = new TestLog();
        EVERYTHING.addHandler(log);
        return log;
    }

    public List<LogRecord> entries() {
        return List.copyOf(entries);
    }

    @Override
    public void publish(LogRecord entry) {
        entries.add(entry);
    }

    @Override
    public void flush() {
        // it keeps nothing back
    }

    @Override
    public void close() {
        EVERYTHING.removeHandler(this);
    }
}
