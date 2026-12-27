package com.druvu.locker.ui;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;

/** A clock that goes on only when the test says so. For the FX thread. */
final class TestClock implements InstantSource {

    private Instant now = Instant.parse("2027-01-01T12:00:00Z");

    @Override
    public Instant instant() {
        return now;
    }

    void goOn(Duration time) {
        now = now.plus(time);
    }
}
