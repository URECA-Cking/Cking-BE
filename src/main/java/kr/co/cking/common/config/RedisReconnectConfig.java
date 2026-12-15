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

    @Bean
    ClientResourcesBuilderCustomizer redisReconnectDelay(
            @Value("${cking.redis.reconnect-max-delay:1s}") Duration maxDelay) {
        return builder -> builder.reconnectDelay(
                Delay.exponential(Duration.ZERO, maxDelay, 2, TimeUnit.MILLISECONDS));
    }
}
