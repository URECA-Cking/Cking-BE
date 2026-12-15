package kr.co.cking.common.config;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.data.redis.autoconfigure.ClientResourcesBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.lettuce.core.resource.Delay;

@Configuration
public class RedisReconnectConfig {

    private static final Duration MIN_DELAY = Duration.ofMillis(1);

    @Bean
    ClientResourcesBuilderCustomizer redisReconnectDelay(
            @Value("${cking.redis.reconnect-max-delay:1s}") Duration maxDelay) {
        if (maxDelay.compareTo(MIN_DELAY) < 0) {
            throw new IllegalArgumentException(
                    "cking.redis.reconnect-max-delay는 " + MIN_DELAY.toMillis() + "ms 이상이어야 합니다: " + maxDelay);
        }
        return builder -> builder.reconnectDelay(
                Delay.exponential(Duration.ZERO, maxDelay, 2, TimeUnit.MILLISECONDS));
    }
}
