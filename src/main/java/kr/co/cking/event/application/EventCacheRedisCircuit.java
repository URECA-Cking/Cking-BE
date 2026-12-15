package kr.co.cking.event.application;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 이벤트 조회 캐시가 Redis 장애 동안 요청마다 명령 제한 시간을 기다리지 않게 한다.
 * Redis 오류가 나면 {@code skipDuration} 동안 캐시를 건너뛰고, 그 뒤에는 요청 하나만 Redis를 다시 시도한다.
 */
@Component
@Slf4j
public class EventCacheRedisCircuit {

    private static final long CLOSED = 0L;

    private final Clock clock;
    private final long skipMillis;
    private final AtomicLong skipUntil = new AtomicLong(CLOSED);
    private final AtomicBoolean probing = new AtomicBoolean(false);

    public EventCacheRedisCircuit(Clock clock,
                                  @Value("${cking.cache.redis-skip-duration:1s}") Duration skipDuration) {
        this.clock = clock;
        this.skipMillis = skipDuration.toMillis();
    }

    public <T> T call(Supplier<T> action, T fallback) {
        long until = skipUntil.get();
        boolean probe = false;
        if (until != CLOSED) {
            if (clock.millis() < until || !probing.compareAndSet(false, true)) {
                return fallback;
            }
            if (skipUntil.get() != until) {
                probing.set(false);
                return fallback;
            }
            probe = true;
        }
        try {
            T result = action.get();
            if (probe) {
                skipUntil.set(CLOSED);
                log.info("Redis cache recovered, using cache again");
            }
            return result;
        } catch (DataAccessException exception) {
            if (skipUntil.getAndSet(clock.millis() + skipMillis) == CLOSED) {
                log.warn("Redis cache unavailable, skipping cache for {}ms: {}", skipMillis, exception.toString());
            }
            return fallback;
        } finally {
            if (probe) {
                probing.set(false);
            }
        }
    }

    public void run(Runnable action) {
        call(() -> {
            action.run();
            return null;
        }, null);
    }
}
