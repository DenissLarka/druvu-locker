package com.druvu.locker.vault;

import java.util.ArrayList;
import java.util.List;

/** A monitor that remembers what it was told, and cancels the copy once that is far enough. */
public final class RecordingMonitor implements CopyMonitor {

    private static final double NEVER = 2;

    private final List<Double> told = new ArrayList<>();
    private final double cancelAt;

    public RecordingMonitor() {
        this(NEVER);
    }

    private RecordingMonitor(double cancelAt) {
        this.cancelAt = cancelAt;
    }

    static RecordingMonitor cancellingAt(double fraction) {
        return new RecordingMonitor(fraction);
    }

    List<Double> told() {
        return List.copyOf(told);
    }

    @Override
    public void progress(double fraction) {
        told.add(fraction);
    }

    @Override
    public boolean isCancelled() {
        return !told.isEmpty() && told.getLast() >= cancelAt;
    }
}
