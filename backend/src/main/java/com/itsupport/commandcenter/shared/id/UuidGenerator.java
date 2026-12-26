package com.itsupport.commandcenter.shared.id;

import com.itsupport.commandcenter.shared.error.InvalidStateException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Generates time-ordered UUIDv7 identifiers (RFC 9562, ADR-004) for every entity.
 *
 * <p>Layout: 48-bit Unix epoch milliseconds from the injected {@link Clock}, version 7,
 * 12-bit {@code rand_a}, RFC variant {@code 10}, 62-bit {@code rand_b}. Identifiers from one
 * instance are strictly increasing (RFC 9562 §6.2, method 2): within the same millisecond, or when
 * the clock moves backwards, the 74 random bits are incremented as one counter instead of being
 * redrawn. If that counter overflows, the timestamp is advanced by one millisecond.
 *
 * <p>Thread-safe. Use {@link #next()}; never {@code UUID.randomUUID()} for entity IDs.
 */
@Component
public class UuidGenerator {

    private static final long MAX_TIMESTAMP = (1L << 48) - 1;
    private static final long RAND_A_MASK = (1L << 12) - 1;
    private static final long RAND_B_MASK = (1L << 62) - 1;
    private static final long VERSION_7 = 0x7L << 12;
    private static final long VARIANT_RFC = 0x2L << 62;

    private final Clock clock;
    private final RandomGenerator random;

    private long lastMillis = -1;
    private long randA;
    private long randB;

    @Autowired
    public UuidGenerator(Clock clock) {
        this(clock, new SecureRandom());
    }

    UuidGenerator(Clock clock, RandomGenerator random) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.random = Objects.requireNonNull(random, "random");
    }

    /** Returns a new UUIDv7, greater than every UUID previously returned by this instance. */
    public synchronized UUID next() {
        long now = clock.millis();
        if (now > lastMillis) {
            lastMillis = now;
            randA = random.nextLong() & RAND_A_MASK;
            randB = random.nextLong() & RAND_B_MASK;
        } else {
            incrementCounter();
        }
        if (lastMillis < 0 || lastMillis > MAX_TIMESTAMP) {
            throw new InvalidStateException("id.clock.overflow");
        }
        long mostSignificant = (lastMillis << 16) | VERSION_7 | randA;
        long leastSignificant = VARIANT_RFC | randB;
        return new UUID(mostSignificant, leastSignificant);
    }

    private void incrementCounter() {
        randB = (randB + 1) & RAND_B_MASK;
        if (randB != 0) {
            return;
        }
        randA = (randA + 1) & RAND_A_MASK;
        if (randA == 0) {
            lastMillis++;
        }
    }
}
