package com.mentorhub.support;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import org.jspecify.annotations.Nullable;

/**
 * The application's {@link Clock} in tests (decision 0008): the center's time zone and the real time, until a test
 * fixes the date with {@link #fixDate}. A test that fixes it calls {@link #reset} afterwards.
 */
public final class TestClock extends Clock {

    public static final ZoneId CENTER_ZONE = ZoneId.of("Asia/Yekaterinburg");

    private final ZoneId zone;
    private volatile @Nullable Instant fixed;

    TestClock() {
        this(CENTER_ZONE, null);
    }

    private TestClock(ZoneId zone, @Nullable Instant fixed) {
        this.zone = zone;
        this.fixed = fixed;
    }

    /** Makes "today" the given date of the center, at noon of it. */
    public void fixDate(LocalDate date) {
        fixed = date.atTime(LocalTime.NOON).atZone(CENTER_ZONE).toInstant();
    }

    public void reset() {
        fixed = null;
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return new TestClock(zone, fixed);
    }

    @Override
    public Instant instant() {
        Instant now = fixed;
        return now != null ? now : Instant.now();
    }
}
