package com.itsupport.commandcenter.shared.id;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.support.MutableClock;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class UuidGeneratorTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:15:30.123Z");

    @Test
    void shouldProduceVersion7WithTheRfcVariant() {
        UuidGenerator generator = new UuidGenerator(Clock.fixed(NOW, ZoneOffset.UTC));

        UUID id = generator.next();

        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2);
    }

    @Test
    void shouldEncodeTheClockMillisecondsInTheFirst48Bits() {
        UuidGenerator generator = new UuidGenerator(Clock.fixed(NOW, ZoneOffset.UTC));

        UUID id = generator.next();

        assertThat(id.getMostSignificantBits() >>> 16).isEqualTo(NOW.toEpochMilli());
    }

    @Test
    void shouldBeStrictlyIncreasingWithinTheSameMillisecond() {
        UuidGenerator generator = new UuidGenerator(Clock.fixed(NOW, ZoneOffset.UTC));

        List<UUID> ids = generate(generator, 10_000);

        assertStrictlyIncreasing(ids);
        assertThat(ids).allSatisfy(id -> assertThat(id.getMostSignificantBits() >>> 16).isEqualTo(NOW.toEpochMilli()));
    }

    @Test
    void shouldBeStrictlyIncreasingAcrossMilliseconds() {
        MutableClock clock = new MutableClock(NOW);
        UuidGenerator generator = new UuidGenerator(clock);
        List<UUID> ids = new ArrayList<>();

        for (int i = 0; i < 1_000; i++) {
            ids.add(generator.next());
            clock.advance(Duration.ofMillis(1));
        }

        assertStrictlyIncreasing(ids);
    }

    @Test
    void shouldStayIncreasingWhenTheClockMovesBackwards() {
        MutableClock clock = new MutableClock(NOW);
        UuidGenerator generator = new UuidGenerator(clock);

        UUID before = generator.next();
        clock.set(NOW.minusSeconds(5));
        UUID after = generator.next();

        assertThat(after.toString()).isGreaterThan(before.toString());
        assertThat(after.getMostSignificantBits() >>> 16).isEqualTo(NOW.toEpochMilli());
    }

    @Test
    void shouldCarryIntoRandAWhenRandBOverflows() {
        // The generator draws rand_a first, then rand_b: rand_a = 0, rand_b = all ones.
        long[] draws = {0L, -1L};
        int[] call = {0};
        UuidGenerator generator = new UuidGenerator(Clock.fixed(NOW, ZoneOffset.UTC), () -> draws[call[0]++ % 2]);

        UUID max = generator.next();
        UUID carried = generator.next();

        assertThat(max.getMostSignificantBits() & 0xFFFL).isZero();
        assertThat(max.getLeastSignificantBits() & ((1L << 62) - 1)).isEqualTo((1L << 62) - 1);
        assertThat(carried.getMostSignificantBits() & 0xFFFL).isEqualTo(1);
        assertThat(carried.getLeastSignificantBits() & ((1L << 62) - 1)).isZero();
        assertThat(carried.getMostSignificantBits() >>> 16).isEqualTo(NOW.toEpochMilli());
        assertThat(carried.toString()).isGreaterThan(max.toString());
        assertThat(carried.version()).isEqualTo(7);
        assertThat(carried.variant()).isEqualTo(2);
    }

    @Test
    void shouldAdvanceTheTimestampWhenTheWholeCounterOverflows() {
        UuidGenerator generator = new UuidGenerator(Clock.fixed(NOW, ZoneOffset.UTC), () -> -1L);

        UUID max = generator.next();
        UUID next = generator.next();

        assertThat(next.getMostSignificantBits() >>> 16).isEqualTo(NOW.toEpochMilli() + 1);
        assertThat(next.toString()).isGreaterThan(max.toString());
    }

    @Test
    void shouldRejectAClockBeforeTheUnixEpoch() {
        UuidGenerator generator = new UuidGenerator(Clock.fixed(Instant.parse("1969-12-31T23:59:59Z"), ZoneOffset.UTC));

        assertThatThrownBy(generator::next).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldBeUniqueAndIncreasingPerThreadUnderConcurrency() throws Exception {
        UuidGenerator generator = new UuidGenerator(Clock.systemUTC());
        Set<UUID> all = ConcurrentHashMap.newKeySet();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<List<UUID>>> futures = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                futures.add(pool.submit(() -> generate(generator, 5_000)));
            }
            for (Future<List<UUID>> future : futures) {
                List<UUID> ids = future.get();
                assertStrictlyIncreasing(ids);
                all.addAll(ids);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(all).hasSize(8 * 5_000);
    }

    private static List<UUID> generate(UuidGenerator generator, int count) {
        List<UUID> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(generator.next());
        }
        return ids;
    }

    /** Compares the canonical text form, which sorts like the unsigned bytes the databases index. */
    private static void assertStrictlyIncreasing(List<UUID> ids) {
        for (int i = 1; i < ids.size(); i++) {
            assertThat(ids.get(i).toString())
                    .as("id %d must sort after id %d", i, i - 1)
                    .isGreaterThan(ids.get(i - 1).toString());
        }
    }
}
