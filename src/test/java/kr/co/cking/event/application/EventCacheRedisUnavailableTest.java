package kr.co.cking.event.application;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import kr.co.cking.event.application.dto.CachedEvent;
import kr.co.cking.event.application.dto.CachedEventPage;
import kr.co.cking.event.application.dto.EventCounts;
import kr.co.cking.event.domain.EventStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class EventCacheRedisUnavailableTest {

    private LettuceConnectionFactory connectionFactory;
    private Clock clock;
    private Instant now;

    @BeforeEach
    void setUp() {
        connectionFactory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("localhost", 1),
                LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(1)).build());
        connectionFactory.afterPropertiesSet();
        now = Instant.parse("2026-09-15T00:00:00Z");
        clock = Clock.fixed(now, ZoneOffset.UTC);
    }

    @AfterEach
    void tearDown() {
        connectionFactory.destroy();
    }

    @Test
    void Redis에_연결할_수_없으면_상세_캐시는_미스로_보고_저장은_건너뛴다() {
        EventCache cache = new EventCache(template(), clock, "cache:event:test:", circuit());

        assertThatCode(() -> cache.save(event())).doesNotThrowAnyException();
        assertThat(cache.find(1L)).isEmpty();
    }

    @Test
    void Redis에_연결할_수_없으면_목록_캐시는_미스로_보고_저장은_건너뛴다() {
        EventListCache cache = new EventListCache(template(), clock, "cache:event:list:test:", circuit());

        assertThatCode(() -> cache.save(null, null, 0, 20, new CachedEventPage(List.of(event()), 1)))
                .doesNotThrowAnyException();
        assertThat(cache.find(null, null, 0, 20)).isEmpty();
    }

    @Test
    void Redis에_연결할_수_없으면_개수_캐시는_미스로_보고_저장은_건너뛴다() {
        StringRedisTemplate template = new StringRedisTemplate(connectionFactory);
        EventCountsCache cache = new EventCountsCache(template, clock, "cache:event:counts:test", circuit());

        assertThatCode(() -> cache.save(new EventCounts(3, 1, 1, 1), null)).doesNotThrowAnyException();
        assertThat(cache.find()).isEmpty();
    }

    private EventCacheRedisCircuit circuit() {
        return new EventCacheRedisCircuit(Clock.systemUTC(), Duration.ofSeconds(1));
    }

    private <V> RedisTemplate<String, V> template() {
        RedisTemplate<String, V> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        template.setKeySerializer(new StringRedisSerializer());
        template.afterPropertiesSet();
        return template;
    }

    private CachedEvent event() {
        return new CachedEvent(1L, 2L, 10L, "여름 이벤트", "설명",
                now, now.plus(Duration.ofDays(5)), 3, "WEIGHTED", EventStatus.OPEN);
    }
}
