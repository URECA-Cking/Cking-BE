package kr.co.cking.event.application;

import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventCacheRedisCircuitTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-09-15T00:00:00Z"));
    private final EventCacheRedisCircuit circuit = new EventCacheRedisCircuit(clock, Duration.ofSeconds(1));
    private final AtomicInteger calls = new AtomicInteger();

    @Test
    void Redis_오류가_나면_대체값을_돌려주고_건너뛰는_동안은_Redis를_부르지_않는다() {
        assertThat(circuit.call(failing(), "miss")).isEqualTo("miss");

        clock.advance(Duration.ofMillis(999));
        assertThat(circuit.call(counting("hit"), "miss")).isEqualTo("miss");
        assertThat(calls).hasValue(1);
    }

    @Test
    void 건너뛰는_시간이_지나면_다시_시도해_성공하면_캐시를_다시_쓴다() {
        circuit.call(failing(), "miss");

        clock.advance(Duration.ofSeconds(1));
        assertThat(circuit.call(counting("hit"), "miss")).isEqualTo("hit");
        assertThat(circuit.call(counting("hit"), "miss")).isEqualTo("hit");
        assertThat(calls).hasValue(3);
    }

    @Test
    void 다시_시도도_실패하면_다시_건너뛴다() {
        circuit.call(failing(), "miss");

        clock.advance(Duration.ofSeconds(1));
        assertThat(circuit.call(failing(), "miss")).isEqualTo("miss");
        assertThat(circuit.call(counting("hit"), "miss")).isEqualTo("miss");
        assertThat(calls).hasValue(2);
    }

    @Test
    void Redis_오류가_아닌_예외는_그대로_던지고_다시_시도를_막지_않는다() {
        circuit.call(failing(), "miss");
        clock.advance(Duration.ofSeconds(1));

        assertThatThrownBy(() -> circuit.call(() -> {
            throw new IllegalStateException("boom");
        }, "miss")).isInstanceOf(IllegalStateException.class);
        assertThat(circuit.call(counting("hit"), "miss")).isEqualTo("hit");
    }

    @Test
    void 명령_시간_초과도_Redis_오류로_보고_건너뛴다() {
        assertThat(circuit.call(() -> {
            throw new QueryTimeoutException("timeout");
        }, "miss")).isEqualTo("miss");

        assertThat(circuit.call(counting("hit"), "miss")).isEqualTo("miss");
        assertThat(calls).hasValue(0);
    }

    @Test
    void 다시_시도하는_동안_다른_요청은_Redis를_부르지_않는다() throws Exception {
        circuit.call(failing(), "miss");
        clock.advance(Duration.ofSeconds(1));
        CountDownLatch probing = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<String> probe = CompletableFuture.supplyAsync(() -> circuit.call(() -> {
            probing.countDown();
            await(release);
            return "hit";
        }, "miss"));
        assertThat(probing.await(5, TimeUnit.SECONDS)).isTrue();

        assertThat(circuit.call(counting("hit"), "miss")).isEqualTo("miss");
        release.countDown();
        assertThat(probe.get(5, TimeUnit.SECONDS)).isEqualTo("hit");
        assertThat(calls).hasValue(1);
    }

    @Test
    void 저장처럼_값이_없는_호출도_Redis_오류를_삼킨다() {
        assertThatCode(() -> circuit.run(() -> {
            throw new RedisConnectionFailureException("down");
        })).doesNotThrowAnyException();
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private Supplier<String> failing() {
        return () -> {
            calls.incrementAndGet();
            throw new RedisConnectionFailureException("down");
        };
    }

    private Supplier<String> counting(String value) {
        return () -> {
            calls.incrementAndGet();
            return value;
        };
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
